package com.example.pulseforge.ui.export

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Piano
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.pulseforge.audio.MidiCcMapping
import com.example.pulseforge.audio.MidiDeviceSummary
import com.example.pulseforge.audio.MidiMappingCodec
import com.example.pulseforge.audio.MidiTarget
import com.example.pulseforge.files.ExportFolderManager
import com.example.pulseforge.files.ExportFormat
import com.example.pulseforge.files.ExportMetadata
import com.example.pulseforge.files.ProjectExporter
import com.example.pulseforge.model.PulseForgeProject
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalStudioPalette
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

@Composable
fun ExportDialog(
    project: PulseForgeProject,
    onDismiss: () -> Unit
) {
    val palette = LocalStudioPalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var selectedFormat by remember { mutableStateOf(ExportFormat.WAV_24) }
    var exportBars by remember { mutableIntStateOf(2) }
    var includeMetadata by remember { mutableStateOf(true) }
    var artistName by remember { mutableStateOf("") }
    var isExporting by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf<String?>(null) }
    var activeExportJob by remember { mutableStateOf<Job?>(null) }
    var savedFolder by remember { mutableStateOf(ExportFolderManager.loadFolder(context)) }

    val hasSongArrangement = project.songArrangement.isNotEmpty()
    var renderSong by remember(hasSongArrangement, project.playbackScope) {
        mutableStateOf(hasSongArrangement && project.playbackScope == com.example.pulseforge.model.PlaybackScope.SONG)
    }

    val estDuration = remember(project, exportBars, renderSong) {
        ProjectExporter.estimateDurationSeconds(project, exportBars, renderSong = renderSong)
    }
    val estBytes = remember(project, selectedFormat, exportBars, renderSong) {
        ProjectExporter.estimateBytes(project, selectedFormat, exportBars, renderSong = renderSong)
    }
    val estSizeLabel = remember(estBytes) {
        if (estBytes >= 1024L * 1024L) {
            String.format(Locale.US, "%.1f Mo", estBytes / (1024.0 * 1024.0))
        } else {
            "${(estBytes / 1024L).coerceAtLeast(1L)} Ko"
        }
    }
    val safeBaseName = remember(project.name) {
        ProjectExporter.sanitizeFileName(project.name, fallback = "pulseforge")
    }

    // Zero-permission SAF CreateDocument launcher for audio/MIDI/MusicXML/pforge
    val saveLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(selectedFormat.mimeType)
    ) { uri ->
        if (uri != null) {
            isExporting = true
            statusText = "Export ${selectedFormat.label} en cours…"
            val meta = ExportMetadata(artist = artistName, includeMetadata = includeMetadata)
            activeExportJob = scope.launch(Dispatchers.IO) {
                try {
                    val res = ProjectExporter.exportToBytes(
                        context = context,
                        project = project,
                        format = selectedFormat,
                        bars = exportBars,
                        metadata = meta,
                        renderSong = renderSong
                    )
                    ensureActive()
                    val finalMsg = res.fold(
                        onSuccess = { bytes ->
                            runCatching {
                                context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                                    ?: error("Flux de sortie indisponible")
                                "Export réussi : ${bytes.size / 1024} Ko (${selectedFormat.label})"
                            }.getOrElse { "Écriture impossible : ${it.message}" }
                        },
                        onFailure = { "Export échoué : ${it.message}" }
                    )
                    withContext(Dispatchers.Main) {
                        statusText = finalMsg
                    }
                } catch (_: CancellationException) {
                    withContext(Dispatchers.Main) {
                        statusText = "Export annulé."
                    }
                } finally {
                    withContext(Dispatchers.Main) {
                        isExporting = false
                        activeExportJob = null
                    }
                }
            }
        }
    }

    // Persistent SAF export folder picker (zero storage permissions)
    val folderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        if (treeUri != null) {
            val saved = ExportFolderManager.saveFolder(context, treeUri)
            savedFolder = saved
            statusText = "Dossier d'export enregistré : ${saved.displayName}"
        }
    }

    fun exportToTargetFolder(folder: ExportFolderManager.SavedExportFolder) {
        isExporting = true
        statusText = "Export ${selectedFormat.label} vers ${folder.displayName}…"
        val meta = ExportMetadata(artist = artistName, includeMetadata = includeMetadata)
        val fileName = "${safeBaseName}.${selectedFormat.extension}"
        activeExportJob = scope.launch(Dispatchers.IO) {
            try {
                val res = ProjectExporter.exportToBytes(
                    context = context,
                    project = project,
                    format = selectedFormat,
                    bars = exportBars,
                    metadata = meta,
                    renderSong = renderSong
                )
                ensureActive()
                val finalMsg = res.fold(
                    onSuccess = { bytes ->
                        ExportFolderManager.writeFileToFolder(
                            context = context,
                            treeUri = folder.treeUri,
                            fileName = fileName,
                            mimeType = selectedFormat.mimeType,
                            bytes = bytes
                        ).fold(
                            onSuccess = { "Export réussi : $fileName (${bytes.size / 1024} Ko) → ${folder.displayName}" },
                            onFailure = { "Écriture dans le dossier impossible : ${it.message}" }
                        )
                    },
                    onFailure = { "Export échoué : ${it.message}" }
                )
                withContext(Dispatchers.Main) {
                    statusText = finalMsg
                }
            } catch (_: CancellationException) {
                withContext(Dispatchers.Main) {
                    statusText = "Export annulé."
                }
            } finally {
                withContext(Dispatchers.Main) {
                    isExporting = false
                    activeExportJob = null
                }
            }
        }
    }

    // Companion JSON metadata manifest launcher
    val manifestLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            val meta = ExportMetadata(artist = artistName, includeMetadata = includeMetadata)
            val jsonText = ProjectExporter.buildExportMetadataManifest(
                project = project,
                format = selectedFormat,
                bars = exportBars,
                metadata = meta,
                renderSong = renderSong
            )
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { it.write(jsonText.toByteArray(Charsets.UTF_8)) }
                    ?: error("Flux de sortie indisponible")
            }.onSuccess {
                statusText = "Fiche métadonnées JSON enregistrée."
            }.onFailure { err ->
                statusText = "Fiche échouée : ${err.message}"
            }
        }
    }

    Dialog(
        onDismissRequest = {
            if (!isExporting) onDismiss()
        },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            val isWide = maxWidth >= 560.dp
            val maxDialogH = (maxHeight - 16.dp).coerceAtLeast(260.dp)
            Surface(
                modifier = Modifier
                    .fillMaxWidth(if (isWide) 0.95f else 0.94f)
                    .widthIn(max = 820.dp)
                    .heightIn(max = maxDialogH)
                    .clip(RoundedCornerShape(16.dp))
                    .border(1.5.dp, palette.primary.copy(alpha = 0.7f), RoundedCornerShape(16.dp)),
                color = palette.console
            ) {
                Column(
                    modifier = Modifier
                        .padding(14.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Exporter · ${project.name} (aucun MP3)",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    color = palette.primary,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                            Text(
                                text = String.format(
                                    Locale.US,
                                    "Durée ~%.1f s · Taille estimée ~%s · %s.%s",
                                    estDuration,
                                    estSizeLabel,
                                    safeBaseName,
                                    selectedFormat.extension
                                ),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = palette.secondary,
                                    fontFamily = JetBrainsMonoFontFamily
                                )
                            )
                        }
                        IconButton(
                            onClick = {
                                activeExportJob?.cancel()
                                onDismiss()
                            },
                            modifier = Modifier.testTag("export_close_button")
                        ) {
                            Icon(Icons.Filled.Close, contentDescription = "Fermer", tint = palette.textPrimary)
                        }
                    }

                    val optionsColumn: @Composable () -> Unit = {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (hasSongArrangement) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text("Portée :", style = MaterialTheme.typography.labelMedium.copy(color = palette.textSecondary))
                                    listOf(
                                        false to "Pattern actif",
                                        true to "Song (${project.songArrangement.size}s · ${project.totalSongBars()}m)"
                                    ).forEach { (isSongOpt, label) ->
                                        val sel = renderSong == isSongOpt
                                        Box(
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .height(48.dp)
                                                .padding(vertical = 6.dp)
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(if (sel) palette.primary.copy(alpha = 0.22f) else palette.surface)
                                                .border(1.dp, if (sel) palette.primary else palette.borderSubtle, RoundedCornerShape(6.dp))
                                                .clickable(enabled = !isExporting) { renderSong = isSongOpt }
                                                .padding(horizontal = 10.dp)
                                                .testTag(if (isSongOpt) "export_scope_song" else "export_scope_pattern"),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                label,
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    color = if (sel) palette.primary else palette.textSecondary,
                                                    fontFamily = JetBrainsMonoFontFamily,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            )
                                        }
                                    }
                                }
                            }

                            // Length selector (used when exporting active pattern)
                            if (!renderSong) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text("Longueur :", style = MaterialTheme.typography.labelMedium.copy(color = palette.textSecondary))
                                    listOf(1, 2, 4, 8).forEach { bars ->
                                        val sel = exportBars == bars
                                        Box(
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .height(48.dp)
                                                .padding(vertical = 6.dp)
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(if (sel) palette.secondary.copy(alpha = 0.22f) else palette.surface)
                                                .border(1.dp, if (sel) palette.secondary else palette.borderSubtle, RoundedCornerShape(6.dp))
                                                .clickable(enabled = !isExporting) { exportBars = bars }
                                                .padding(horizontal = 10.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                "$bars m.",
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    color = if (sel) palette.secondary else palette.textSecondary,
                                                    fontFamily = JetBrainsMonoFontFamily,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            )
                                        }
                                    }
                                }
                            }

                            // Metadata card (WAV RIFF INFO, MIDI Title, MusicXML Identification)
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(palette.surface)
                                    .border(1.dp, palette.borderSubtle, RoundedCornerShape(10.dp))
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            "Inclure métadonnées",
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                color = palette.textPrimary,
                                                fontWeight = FontWeight.Bold
                                            )
                                        )
                                        Text(
                                            "Titre, BPM, logiciel (WAV INFO / MIDI / MusicXML)",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                color = palette.textMuted,
                                                fontSize = 10.sp
                                            )
                                        )
                                    }
                                    Switch(
                                        checked = includeMetadata,
                                        onCheckedChange = { includeMetadata = it },
                                        enabled = !isExporting,
                                        colors = SwitchDefaults.colors(
                                            checkedThumbColor = palette.background,
                                            checkedTrackColor = palette.positive
                                        ),
                                        modifier = Modifier.testTag("export_metadata_switch")
                                    )
                                }

                                if (includeMetadata) {
                                    OutlinedTextField(
                                        value = artistName,
                                        onValueChange = { artistName = it.take(80) },
                                        label = { Text("Artiste / Auteur (optionnel)") },
                                        singleLine = true,
                                        enabled = !isExporting,
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedBorderColor = palette.primary,
                                            unfocusedBorderColor = palette.border,
                                            focusedTextColor = palette.textPrimary,
                                            unfocusedTextColor = palette.textPrimary,
                                            focusedLabelColor = palette.primary
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("export_artist_input")
                                    )
                                }

                                OutlinedButton(
                                    enabled = !isExporting,
                                    onClick = {
                                        val meta = ExportMetadata(artist = artistName, includeMetadata = includeMetadata)
                                        val folder = savedFolder
                                        if (folder != null) {
                                            val jsonBytes = ProjectExporter.buildExportMetadataManifest(
                                                project = project,
                                                format = selectedFormat,
                                                bars = exportBars,
                                                metadata = meta,
                                                renderSong = renderSong
                                            ).toByteArray(Charsets.UTF_8)
                                            scope.launch(Dispatchers.IO) {
                                                val res = ExportFolderManager.writeFileToFolder(
                                                    context = context,
                                                    treeUri = folder.treeUri,
                                                    fileName = "${safeBaseName}_meta.json",
                                                    mimeType = "application/json",
                                                    bytes = jsonBytes
                                                )
                                                withContext(Dispatchers.Main) {
                                                    res.onSuccess {
                                                        statusText = "Fiche JSON enregistrée → ${folder.displayName}"
                                                    }.onFailure {
                                                        manifestLauncher.launch("${safeBaseName}_meta.json")
                                                    }
                                                }
                                            }
                                        } else {
                                            manifestLauncher.launch("${safeBaseName}_meta.json")
                                        }
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("export_manifest_button")
                                ) {
                                    Icon(Icons.Filled.Description, contentDescription = null, modifier = Modifier.size(16.dp), tint = palette.primary)
                                    Spacer(Modifier.width(6.dp))
                                    Text("Exporter fiche JSON (.meta.json)", color = palette.primary, fontSize = 12.sp)
                                }
                            }

                            // Persistent SAF export folder card
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(palette.surface)
                                    .border(
                                        1.dp,
                                        if (savedFolder != null) palette.positive.copy(alpha = 0.6f) else palette.borderSubtle,
                                        RoundedCornerShape(10.dp)
                                    )
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            "Dossier d'exportation",
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                color = palette.textPrimary,
                                                fontWeight = FontWeight.Bold
                                            )
                                        )
                                        Text(
                                            text = savedFolder?.displayName ?: "Aucun (choix manuel à chaque export)",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                color = if (savedFolder != null) palette.positive else palette.textMuted,
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontSize = 10.sp
                                            ),
                                            modifier = Modifier.testTag("export_folder_label")
                                        )
                                    }
                                    if (savedFolder != null) {
                                        IconButton(
                                            enabled = !isExporting,
                                            onClick = {
                                                ExportFolderManager.clearFolder(context)
                                                savedFolder = null
                                                statusText = "Dossier d'export réinitialisé."
                                            },
                                            modifier = Modifier.testTag("export_clear_folder_button")
                                        ) {
                                            Icon(
                                                Icons.Filled.Close,
                                                contentDescription = "Retirer le dossier d'export",
                                                tint = palette.textSecondary
                                            )
                                        }
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    OutlinedButton(
                                        enabled = !isExporting,
                                        onClick = { folderLauncher.launch(savedFolder?.treeUri) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("export_pick_folder_button")
                                    ) {
                                        Icon(
                                            Icons.Filled.FolderOpen,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                            tint = palette.secondary
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            if (savedFolder != null) "Changer dossier" else "Choisir dossier",
                                            color = palette.secondary,
                                            fontSize = 12.sp
                                        )
                                    }
                                    if (savedFolder != null) {
                                        OutlinedButton(
                                            enabled = !isExporting,
                                            onClick = {
                                                saveLauncher.launch("${safeBaseName}.${selectedFormat.extension}")
                                            },
                                            modifier = Modifier
                                                .height(48.dp)
                                                .testTag("export_pick_file_fallback_button")
                                        ) {
                                            Text("Autre…", color = palette.textSecondary, fontSize = 12.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    val formatListColumn: @Composable () -> Unit = {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            ExportFormat.entries.forEach { fmt ->
                                val sel = fmt == selectedFormat
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .minimumInteractiveComponentSize()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (sel) palette.primary.copy(alpha = 0.16f) else palette.surface)
                                        .border(1.dp, if (sel) palette.primary else palette.borderSubtle, RoundedCornerShape(8.dp))
                                        .clickable(enabled = !isExporting) { selectedFormat = fmt }
                                        .padding(horizontal = 12.dp, vertical = 8.dp)
                                        .testTag("export_fmt_${fmt.name.lowercase()}"),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            fmt.label,
                                            style = MaterialTheme.typography.labelLarge.copy(
                                                color = if (sel) palette.primary else palette.textPrimary,
                                                fontWeight = FontWeight.Bold
                                            )
                                        )
                                        Text(
                                            fmt.detail,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                color = palette.textMuted,
                                                fontSize = 10.sp
                                            )
                                        )
                                    }
                                    Text(
                                        ".${fmt.extension}",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            color = palette.secondary,
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.Bold
                                        )
                                    )
                                }
                            }
                        }
                    }

                    if (isWide) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Box(modifier = Modifier.weight(1.1f)) { formatListColumn() }
                            Box(modifier = Modifier.weight(0.9f)) { optionsColumn() }
                        }
                    } else {
                        optionsColumn()
                        formatListColumn()
                    }

                    if (isExporting) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = palette.primary)
                    }

                    statusText?.let { msg ->
                        val isError = msg.contains("échoué") || msg.contains("impossible")
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.labelMedium.copy(
                                color = if (isError) palette.danger else palette.positive
                            )
                        )
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (isExporting) {
                            OutlinedButton(
                                onClick = { activeExportJob?.cancel() },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("export_cancel_button")
                            ) {
                                Text("Annuler l'export", color = palette.danger, fontWeight = FontWeight.Bold)
                            }
                        } else {
                            OutlinedButton(
                                enabled = !isExporting,
                                onClick = {
                                    isExporting = true
                                    statusText = "Génération des stems (${project.channels.size} pistes)…"
                                    val meta = ExportMetadata(artist = artistName, includeMetadata = includeMetadata)
                                    activeExportJob = scope.launch(Dispatchers.IO) {
                                        try {
                                            val folder = savedFolder
                                            val finalMsg = if (folder != null) {
                                                ProjectExporter.exportStemsToFolder(
                                                    context = context,
                                                    project = project,
                                                    treeUri = folder.treeUri,
                                                    bars = exportBars,
                                                    metadata = meta,
                                                    renderSong = renderSong
                                                ).fold(
                                                    onSuccess = { uris -> "${uris.size} stems WAV enregistrés → ${folder.displayName}" },
                                                    onFailure = { "Stems échoués : ${it.message}" }
                                                )
                                            } else {
                                                ProjectExporter.exportStems(
                                                    context = context,
                                                    project = project,
                                                    bars = exportBars,
                                                    metadata = meta,
                                                    renderSong = renderSong
                                                ).fold(
                                                    onSuccess = { files -> "${files.size} stems WAV générés dans files/exports/" },
                                                    onFailure = { "Stems échoués : ${it.message}" }
                                                )
                                            }
                                            withContext(Dispatchers.Main) {
                                                statusText = finalMsg
                                            }
                                        } catch (_: CancellationException) {
                                            withContext(Dispatchers.Main) { statusText = "Export stems annulé." }
                                        } finally {
                                            withContext(Dispatchers.Main) {
                                                isExporting = false
                                                activeExportJob = null
                                            }
                                        }
                                    }
                                },
                                modifier = Modifier.weight(1f).height(48.dp)
                            ) {
                                Text("Stems WAV (${project.channels.size})", color = palette.textPrimary)
                            }
                        }

                        Button(
                            enabled = !isExporting,
                            onClick = {
                                val folder = savedFolder
                                if (folder != null) {
                                    exportToTargetFolder(folder)
                                } else {
                                    saveLauncher.launch("${safeBaseName}.${selectedFormat.extension}")
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = palette.primary,
                                contentColor = palette.background
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("export_confirm_button")
                        ) {
                            Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                if (savedFolder != null) "Enregistrer ${selectedFormat.extension.uppercase()}" else "Exporter ${selectedFormat.extension.uppercase()}",
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MidiControllerDialog(
    isSupported: Boolean,
    devices: List<MidiDeviceSummary>,
    connectedName: String?,
    lastEventText: String,
    onRefresh: () -> Unit,
    onConnect: (Int) -> Unit,
    onDisconnect: () -> Unit,
    onDismiss: () -> Unit,
    mappings: List<MidiCcMapping> = MidiMappingCodec.defaultMappings,
    learningTarget: MidiTarget? = null,
    onStartLearn: (MidiTarget) -> Unit = {},
    onCancelLearn: () -> Unit = {},
    onRemoveMapping: (Int) -> Unit = {},
    onResetMappings: () -> Unit = {}
) {
    val palette = LocalStudioPalette.current
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            val maxDialogH = (maxHeight - 16.dp).coerceAtLeast(220.dp)
            Surface(
                modifier = Modifier
                    .fillMaxWidth(0.92f)
                    .widthIn(max = 560.dp)
                    .heightIn(max = maxDialogH)
                    .clip(RoundedCornerShape(16.dp))
                    .border(1.5.dp, palette.positive.copy(alpha = 0.7f), RoundedCornerShape(16.dp)),
                color = palette.console
            ) {
                Column(
                    modifier = Modifier
                        .padding(16.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Filled.Piano, contentDescription = null, tint = palette.positive)
                            Text(
                                "Contrôleur MIDI",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    color = palette.textPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                        }
                        Row {
                            IconButton(onClick = onRefresh) {
                                Icon(Icons.Filled.Refresh, contentDescription = "Actualiser", tint = palette.primary)
                            }
                            IconButton(onClick = onDismiss) {
                                Icon(Icons.Filled.Close, contentDescription = "Fermer", tint = palette.textPrimary)
                            }
                        }
                    }

                    if (!isSupported) {
                        Text(
                            "Ce périphérique Android ne déclare pas la fonctionnalité android.software.midi.",
                            color = palette.danger,
                            style = MaterialTheme.typography.bodySmall
                        )
                    } else if (devices.isEmpty()) {
                        Text(
                            "Aucun contrôleur MIDI USB/Bluetooth détecté. Branchez un clavier ou contrôleur puis appuyez sur Actualiser.",
                            color = palette.textSecondary,
                            style = MaterialTheme.typography.bodySmall
                        )
                    } else {
                        devices.forEach { dev ->
                            val isConn = connectedName == dev.name
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (isConn) palette.positive.copy(alpha = 0.2f) else palette.surface)
                                    .border(1.dp, if (isConn) palette.positive else palette.borderSubtle, RoundedCornerShape(8.dp))
                                    .clickable { if (isConn) onDisconnect() else onConnect(dev.id) }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        dev.name,
                                        color = palette.textPrimary,
                                        fontWeight = FontWeight.Bold,
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                    Text(
                                        dev.manufacturer.ifBlank { "MIDI USB/BLE" },
                                        color = palette.textMuted,
                                        fontSize = 10.sp
                                    )
                                }
                                Text(
                                    if (isConn) "Connecté" else "Connecter",
                                    color = if (isConn) palette.positive else palette.primary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(6.dp))
                            .background(palette.background)
                            .padding(8.dp)
                    ) {
                        Text(
                            text = if (learningTarget != null) {
                                "⏳ Apprentissage actif : « ${learningTarget.label} » — bougez un potentiomètre ou bouton CC."
                            } else {
                                "Dernier signal : $lastEventText"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = if (learningTarget != null) palette.secondary else palette.primary,
                                fontFamily = JetBrainsMonoFontFamily
                            )
                        )
                    }

                    // Interactive MIDI Learn & Persistent CC Mapping
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "MIDI Learn · Mapping CC persistant",
                            style = MaterialTheme.typography.labelMedium.copy(
                                color = palette.secondary,
                                fontWeight = FontWeight.Bold
                            )
                        )
                        OutlinedButton(
                            onClick = {
                                onCancelLearn()
                                onResetMappings()
                            },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("midi_reset_mappings_button")
                        ) {
                            Text("Défaut", color = palette.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    MidiTarget.entries.forEach { target ->
                        val assignedCc = mappings.filter { it.target == target }.map { it.cc }
                        val isLearning = learningTarget == target
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (isLearning) palette.secondary.copy(alpha = 0.16f) else palette.surface)
                                .border(
                                    1.dp,
                                    if (isLearning) palette.secondary else palette.borderSubtle,
                                    RoundedCornerShape(8.dp)
                                )
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = target.label,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        color = palette.textPrimary,
                                        fontWeight = FontWeight.Bold
                                    )
                                )
                                Text(
                                    text = if (assignedCc.isEmpty()) "Non assigné" else assignedCc.joinToString(" · ") { "CC #$it" },
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = if (assignedCc.isEmpty()) palette.textMuted else palette.positive,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 10.sp
                                    )
                                )
                            }
                            if (assignedCc.isNotEmpty() && !isLearning) {
                                IconButton(
                                    onClick = { assignedCc.forEach(onRemoveMapping) },
                                    modifier = Modifier.testTag("midi_clear_${target.id}")
                                ) {
                                    Icon(
                                        Icons.Filled.Close,
                                        contentDescription = "Effacer CC pour ${target.label}",
                                        tint = palette.textMuted,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                            Button(
                                onClick = {
                                    if (isLearning) onCancelLearn() else onStartLearn(target)
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (isLearning) palette.danger else palette.primary,
                                    contentColor = palette.background
                                ),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("midi_learn_${target.id}")
                            ) {
                                Text(
                                    text = if (isLearning) "Stop" else "Learn",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
