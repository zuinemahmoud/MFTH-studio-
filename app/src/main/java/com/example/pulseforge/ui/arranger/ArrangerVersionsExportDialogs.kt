package com.example.pulseforge.ui.arranger

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.pulseforge.audio.ArrangerClock
import com.example.pulseforge.files.ArrangerExporter
import com.example.pulseforge.files.ExportFormat
import com.example.pulseforge.files.ExportMetadata
import com.example.pulseforge.files.ProjectExporter
import com.example.pulseforge.model.ArrangerState
import com.example.pulseforge.model.PulseForgeProject
import com.example.pulseforge.model.SampleBuffer
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalStudioPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/**
 * Lot 5: A/B/C... arrangement version manager dialog for instant comparison & Undo.
 */
@Composable
internal fun ArrangerVersionsDialog(
    arr: ArrangerState,
    onDismiss: () -> Unit,
    onSaveVersion: (String) -> Unit,
    onSwitchVersion: (String) -> Unit,
    onDeleteVersion: (String) -> Unit
) {
    val palette = LocalStudioPalette.current
    var labelInput by remember(arr.activeVersionLabel) {
        mutableStateOf(if (arr.activeVersionLabel == "A") "B" else "A")
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.console,
        title = {
            Text(
                "Versions du morceau (${arr.activeVersionLabel})",
                style = MaterialTheme.typography.titleMedium.copy(color = palette.textPrimary, fontWeight = FontWeight.Bold)
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp)
                    .verticalScroll(rememberScrollState())
                    .testTag("arranger_versions_dialog"),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Comparez plusieurs arrangements (A, B, C…). Basculer sauvegarde automatiquement la version active.",
                    style = MaterialTheme.typography.bodySmall.copy(color = palette.textSecondary)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("A", "B", "C", "Club").forEach { preset ->
                        ArrangerChip(
                            label = preset,
                            active = labelInput == preset,
                            accent = palette.primary,
                            testTag = "arranger_version_preset_$preset",
                            onClick = { labelInput = preset }
                        )
                    }
                }
                OutlinedTextField(
                    value = labelInput,
                    onValueChange = { labelInput = it.take(16) },
                    label = { Text("Nom de version") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("arranger_version_input")
                )
                Button(
                    onClick = { onSaveVersion(labelInput.trim().ifBlank { "B" }) },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.primary, contentColor = Color.Black),
                    modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("arranger_save_version_btn")
                ) {
                    Text("Sauvegarder la version « ${labelInput.ifBlank { "B" }} »", fontWeight = FontWeight.Bold)
                }

                if (arr.versions.isEmpty()) {
                    Text(
                        text = "Aucune version enregistrée. Sauvegardez A puis B pour comparer deux structures.",
                        style = MaterialTheme.typography.labelSmall.copy(color = palette.textMuted)
                    )
                } else {
                    arr.versions.forEach { ver ->
                        val isActive = ver.label.equals(arr.activeVersionLabel, ignoreCase = true)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (isActive) palette.primary.copy(alpha = 0.16f) else palette.surface)
                                .border(1.dp, if (isActive) palette.primary else palette.borderSubtle, RoundedCornerShape(8.dp))
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (isActive) "● Version ${ver.label} (active)" else "Version ${ver.label}",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        color = if (isActive) palette.primary else palette.textPrimary,
                                        fontWeight = FontWeight.Bold
                                    )
                                )
                                Text(
                                    text = "${ver.totalBars} mes. · ${ver.clips.size} blocs · ${ver.sections.size} sections",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = palette.textSecondary,
                                        fontFamily = JetBrainsMonoFontFamily
                                    )
                                )
                            }
                            if (!isActive) {
                                OutlinedButton(
                                    onClick = { onSwitchVersion(ver.id) },
                                    modifier = Modifier.minimumInteractiveComponentSize().testTag("arranger_switch_version_${ver.label}")
                                ) {
                                    Text("Activer")
                                }
                            }
                            IconButton(
                                onClick = { onDeleteVersion(ver.id) },
                                modifier = Modifier.testTag("arranger_delete_version_${ver.label}")
                            ) {
                                Icon(Icons.Filled.Delete, "Supprimer version ${ver.label}", tint = Color(0xFFFF5252))
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.minimumInteractiveComponentSize()) {
                Text("Fermer", color = palette.primary)
            }
        }
    )
}

/**
 * Lot 5: Full-song & separated stems exporter (WAV, FLAC, AAC, MIDI) + Master Studio handoff.
 */
@Composable
internal fun ArrangerExportDialog(
    project: PulseForgeProject,
    sampleCache: Map<String, SampleBuffer>,
    onDismiss: () -> Unit,
    onSendToMasterStudio: () -> Unit
) {
    val palette = LocalStudioPalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val arr = project.resolvedArrangement()
    val durSec = remember(project) { ArrangerExporter.estimateArrangerDurationSeconds(project) }
    val durLabel = ArrangerClock.formatTimeMmSs(durSec)
    val safeName = remember(project.name) { ProjectExporter.sanitizeFileName(project.name, "morceau") }

    var exportStems by remember { mutableStateOf(false) }
    var selectedFormat by remember { mutableStateOf(ExportFormat.WAV_16) }
    var includeMetadata by remember { mutableStateOf(true) }
    var artist by remember { mutableStateOf("") }
    var exporting by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf<String?>(null) }

    val availableFormats = remember {
        listOf(ExportFormat.WAV_16, ExportFormat.WAV_24, ExportFormat.FLAC, ExportFormat.M4A_AAC, ExportFormat.MIDI)
    }

    val createFileLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("*/*")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        exporting = true
        statusText = "Rendu du morceau via le moteur natif…"
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                ArrangerExporter.exportArrangerToBytes(
                    context = context,
                    project = project,
                    format = selectedFormat,
                    metadata = ExportMetadata(artist = artist, includeMetadata = includeMetadata),
                    sampleCache = sampleCache
                ).map { bytes ->
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(bytes)
                        out.flush()
                    } ?: error("Impossible d'écrire le fichier")
                    bytes.size
                }
            }
            exporting = false
            statusText = res.fold(
                onSuccess = { size -> "Export réussi (${selectedFormat.label} · ${size / 1024} Ko)." },
                onFailure = { err -> "Erreur d'export : ${err.message}" }
            )
        }
    }

    val stemsTreeLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        if (treeUri == null) return@rememberLauncherForActivityResult
        exporting = true
        statusText = "Export de ${arr.tracks.size} pistes séparées (WAV)…"
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                ArrangerExporter.exportArrangerStemsToFolder(
                    context = context,
                    treeUri = treeUri,
                    project = project,
                    metadata = ExportMetadata(artist = artist, includeMetadata = includeMetadata),
                    sampleCache = sampleCache
                )
            }
            exporting = false
            statusText = res.fold(
                onSuccess = { uris -> "${uris.size} pistes séparées exportées en WAV." },
                onFailure = { err -> "Erreur export stems : ${err.message}" }
            )
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.console,
        title = {
            Text(
                "Exporter l'Arrangeur",
                style = MaterialTheme.typography.titleMedium.copy(color = palette.textPrimary, fontWeight = FontWeight.Bold)
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState())
                    .testTag("arranger_export_dialog"),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Durée exacte : $durLabel · ${arr.effectiveTotalBars()} mes. · ${project.bpm.roundToInt()} BPM · Moteur identique à la lecture",
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = palette.secondary,
                        fontFamily = JetBrainsMonoFontFamily
                    )
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ArrangerChip(
                        label = "Morceau complet",
                        active = !exportStems,
                        accent = palette.primary,
                        testTag = "arranger_export_scope_full",
                        onClick = { exportStems = false },
                        modifier = Modifier.weight(1f)
                    )
                    ArrangerChip(
                        label = "Pistes séparées (${arr.tracks.size})",
                        active = exportStems,
                        accent = palette.primary,
                        testTag = "arranger_export_scope_stems",
                        onClick = { exportStems = true },
                        modifier = Modifier.weight(1f)
                    )
                }

                if (!exportStems) {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        availableFormats.forEach { fmt ->
                            ArrangerChip(
                                label = fmt.label,
                                active = selectedFormat == fmt,
                                accent = palette.secondary,
                                testTag = "arranger_export_fmt_${fmt.name.lowercase()}",
                                onClick = { selectedFormat = fmt }
                            )
                        }
                    }
                    Text(selectedFormat.detail, style = MaterialTheme.typography.labelSmall.copy(color = palette.textSecondary))
                } else {
                    Text(
                        "Chaque piste (${arr.tracks.joinToString { it.name }}) sera rendue séparément en WAV 48 kHz.",
                        style = MaterialTheme.typography.labelSmall.copy(color = palette.textSecondary)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Inclure métadonnées (titre, artiste, BPM)", style = MaterialTheme.typography.labelSmall.copy(color = palette.textPrimary))
                    Switch(checked = includeMetadata, onCheckedChange = { includeMetadata = it })
                }
                if (includeMetadata) {
                    OutlinedTextField(
                        value = artist,
                        onValueChange = { artist = it.take(64) },
                        label = { Text("Artiste / Producteur") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (exporting) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = palette.primary)
                }
                statusText?.let { msg ->
                    Text(msg, style = MaterialTheme.typography.labelSmall.copy(color = palette.primary), modifier = Modifier.testTag("arranger_export_status"))
                }

                OutlinedButton(
                    onClick = {
                        onSendToMasterStudio()
                        onDismiss()
                    },
                    enabled = !exporting,
                    modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("arranger_send_master_btn")
                ) {
                    Icon(Icons.Filled.Equalizer, "Master Studio")
                    Text("  Envoyer vers Master Studio", fontWeight = FontWeight.Bold)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (exportStems) {
                        stemsTreeLauncher.launch(null)
                    } else {
                        createFileLauncher.launch("${safeName}_arranger.${selectedFormat.extension}")
                    }
                },
                enabled = !exporting,
                colors = ButtonDefaults.buttonColors(containerColor = palette.primary, contentColor = Color.Black),
                modifier = Modifier.minimumInteractiveComponentSize().testTag("arranger_export_confirm_btn")
            ) {
                Text(if (exportStems) "Choisir dossier Stems" else "Exporter ${selectedFormat.extension.uppercase()}", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.minimumInteractiveComponentSize()) {
                Text("Fermer", color = palette.textSecondary)
            }
        }
    )
}
