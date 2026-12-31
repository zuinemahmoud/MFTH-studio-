package com.example.pulseforge.ui.export

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.pulseforge.files.ExportFolderManager
import com.example.pulseforge.files.ExportFormat
import com.example.pulseforge.files.ExportMetadata
import com.example.pulseforge.files.ProjectExporter
import com.example.pulseforge.model.PlaybackScope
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
        mutableStateOf(hasSongArrangement && project.playbackScope == PlaybackScope.SONG)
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
                    withContext(Dispatchers.Main) { statusText = finalMsg }
                } catch (_: CancellationException) {
                    withContext(Dispatchers.Main) { statusText = "Export annulé." }
                } finally {
                    withContext(Dispatchers.Main) {
                        isExporting = false
                        activeExportJob = null
                    }
                }
            }
        }
    }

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
                withContext(Dispatchers.Main) { statusText = finalMsg }
            } catch (_: CancellationException) {
                withContext(Dispatchers.Main) { statusText = "Export annulé." }
            } finally {
                withContext(Dispatchers.Main) {
                    isExporting = false
                    activeExportJob = null
                }
            }
        }
    }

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
        onDismissRequest = { if (!isExporting) onDismiss() },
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
                            modifier = Modifier.size(48.dp).testTag("export_close_button")
                        ) {
                            Icon(Icons.Filled.Close, contentDescription = "Fermer", tint = palette.textPrimary)
                        }
                    }

                    val optionsBlock: @Composable () -> Unit = {
                        ExportOptionsColumn(
                            project = project,
                            hasSongArrangement = hasSongArrangement,
                            renderSong = renderSong,
                            exportBars = exportBars,
                            includeMetadata = includeMetadata,
                            artistName = artistName,
                            isExporting = isExporting,
                            savedFolder = savedFolder,
                            onSelectRenderSong = { renderSong = it },
                            onSelectBars = { exportBars = it },
                            onToggleMetadata = { includeMetadata = it },
                            onArtistChange = { artistName = it },
                            onExportManifest = {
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
                            onPickFolder = { folderLauncher.launch(savedFolder?.treeUri) },
                            onClearFolder = {
                                ExportFolderManager.clearFolder(context)
                                savedFolder = null
                                statusText = "Dossier d'export réinitialisé."
                            },
                            onPickFileFallback = {
                                saveLauncher.launch("${safeBaseName}.${selectedFormat.extension}")
                            }
                        )
                    }

                    val formatBlock: @Composable () -> Unit = {
                        ExportFormatListColumn(
                            selectedFormat = selectedFormat,
                            isExporting = isExporting,
                            onSelectFormat = { selectedFormat = it }
                        )
                    }

                    if (isWide) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Box(modifier = Modifier.weight(1.1f)) { formatBlock() }
                            Box(modifier = Modifier.weight(0.9f)) { optionsBlock() }
                        }
                    } else {
                        optionsBlock()
                        formatBlock()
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
                                            withContext(Dispatchers.Main) { statusText = finalMsg }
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
