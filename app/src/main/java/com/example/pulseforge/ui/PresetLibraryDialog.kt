package com.example.pulseforge.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.pulseforge.files.CustomStudioPreset
import com.example.pulseforge.files.PresetCategory
import com.example.ui.theme.LocalStudioPalette
import java.text.Normalizer

private fun normalizePresetQuery(raw: String): String {
    val decomposed = Normalizer.normalize(raw.trim(), Normalizer.Form.NFD)
    return decomposed.replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "").lowercase()
}

private enum class PresetFilterChip(val label: String) {
    ALL("Tous"),
    FAVORITES("Favoris"),
    GROOVE("Groove"),
    MIX_FX("Mix & FX"),
    MASTER("Master"),
    HYBRID("Hybride")
}

@Composable
fun PresetLibraryDialog(
    presets: List<CustomStudioPreset>,
    projectName: String,
    currentBpm: Float,
    onApplyPreset: (CustomStudioPreset) -> Unit,
    onSaveCurrentProject: (name: String, category: PresetCategory, description: String) -> Unit,
    onUpdatePreset: (CustomStudioPreset) -> Unit,
    onDuplicatePreset: (String) -> Unit,
    onDeletePreset: (String) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onExportBackupJson: () -> String,
    onImportBackupJson: (String) -> Result<Int>,
    onDismiss: () -> Unit,
    onExportSinglePresetJson: ((CustomStudioPreset) -> String)? = null
) {
    val palette = LocalStudioPalette.current
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current

    var query by remember { mutableStateOf("") }
    var activeFilter by remember { mutableStateOf(PresetFilterChip.ALL) }
    var statusText by remember { mutableStateOf<String?>(null) }
    var statusIsError by remember { mutableStateOf(false) }
    var editingPreset by remember { mutableStateOf<CustomStudioPreset?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var pendingSingleExport by remember { mutableStateOf<CustomStudioPreset?>(null) }

    fun showStatus(message: String, isError: Boolean = false) {
        statusText = message
        statusIsError = isError
    }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            runCatching {
                val stream = context.contentResolver.openOutputStream(uri)
                    ?: error("Flux de sortie indisponible.")
                stream.use { out ->
                    out.write(onExportBackupJson().toByteArray(Charsets.UTF_8))
                }
            }.onSuccess {
                showStatus("Bibliothèque exportée (${presets.size} presets).")
            }.onFailure { err ->
                showStatus("Export échoué : ${err.message}", isError = true)
            }
        }
    }

    val exportSingleLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        val targetPreset = pendingSingleExport
        pendingSingleExport = null
        if (uri != null && targetPreset != null && onExportSinglePresetJson != null) {
            runCatching {
                val stream = context.contentResolver.openOutputStream(uri)
                    ?: error("Flux de sortie indisponible.")
                stream.use { out ->
                    out.write(onExportSinglePresetJson(targetPreset).toByteArray(Charsets.UTF_8))
                }
            }.onSuccess {
                showStatus("Preset « ${targetPreset.name} » exporté en JSON.")
            }.onFailure { err ->
                showStatus("Export du preset échoué : ${err.message}", isError = true)
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val readResult = runCatching {
                val stream = context.contentResolver.openInputStream(uri)
                    ?: error("Impossible d'ouvrir le fichier sélectionné.")
                stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            }
            readResult
                .onSuccess { raw ->
                    onImportBackupJson(raw)
                        .onSuccess { added ->
                            val msg = if (added > 0) "$added nouveau(x) preset(s) importé(s) sans doublon."
                            else "Bibliothèque synchronisée sans doublon."
                            showStatus(msg)
                        }
                        .onFailure { err ->
                            showStatus("Import refusé : ${err.message}", isError = true)
                        }
                }
                .onFailure { err ->
                    showStatus("Lecture du fichier échouée : ${err.message}", isError = true)
                }
        }
    }

    val filtered = remember(presets, query, activeFilter) {
        val q = normalizePresetQuery(query)
        presets
            .filter { preset ->
                val matchesCat = when (activeFilter) {
                    PresetFilterChip.ALL -> true
                    PresetFilterChip.FAVORITES -> preset.isFavorite
                    PresetFilterChip.GROOVE -> preset.category == PresetCategory.GROOVE
                    PresetFilterChip.MIX_FX -> preset.category == PresetCategory.MIX_FX
                    PresetFilterChip.MASTER -> preset.category == PresetCategory.MASTER
                    PresetFilterChip.HYBRID -> preset.category == PresetCategory.HYBRID
                }
                val matchesSearch = q.isEmpty() ||
                    normalizePresetQuery(preset.name).contains(q) ||
                    normalizePresetQuery(preset.description).contains(q) ||
                    normalizePresetQuery(preset.category.label).contains(q)
                matchesCat && matchesSearch
            }
            .sortedWith(compareByDescending<CustomStudioPreset> { it.isFavorite }.thenBy { it.isBuiltIn })
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            val maxH = (maxHeight - 16.dp).coerceAtLeast(300.dp)
            val listMaxH = (maxH - 250.dp).coerceIn(140.dp, 420.dp)
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = palette.console,
                modifier = Modifier
                    .fillMaxWidth(0.95f)
                    .widthIn(max = 780.dp)
                    .heightIn(max = maxH)
                    .border(
                        1.5.dp,
                        Brush.linearGradient(listOf(palette.primary, palette.secondary)),
                        RoundedCornerShape(18.dp)
                    )
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.LibraryMusic, contentDescription = null, tint = palette.primary)
                            Column {
                                Text(
                                    text = "Bibliothèque de Presets (${presets.size})",
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        color = palette.textPrimary,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Favoris, duplication, édition & sauvegarde JSON",
                                    style = MaterialTheme.typography.labelSmall.copy(color = palette.textSecondary)
                                )
                            }
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("preset_library_close_button")
                        ) {
                            Icon(Icons.Filled.Close, contentDescription = "Fermer", tint = palette.textSecondary)
                        }
                    }

                    statusText?.let { msg ->
                        val tint = if (statusIsError) palette.danger else palette.positive
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = tint,
                                fontWeight = FontWeight.Bold
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(tint.copy(alpha = 0.14f))
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                                .testTag("preset_status_banner")
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = query,
                            onValueChange = { query = it },
                            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = palette.textMuted) },
                            placeholder = { Text("Rechercher un preset…", fontSize = 12.sp) },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = palette.primary,
                                unfocusedBorderColor = palette.border,
                                focusedTextColor = palette.textPrimary,
                                unfocusedTextColor = palette.textPrimary
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("preset_search_input")
                        )
                        Button(
                            onClick = { showCreateDialog = true },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = palette.primary,
                                contentColor = palette.background
                            ),
                            modifier = Modifier
                                .height(52.dp)
                                .testTag("preset_create_from_project_button")
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = "Sauver projet comme preset", modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Capturer", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        PresetFilterChip.entries.forEach { chip ->
                            val selected = activeFilter == chip
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .height(48.dp)
                                    .padding(vertical = 7.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (selected) palette.secondary.copy(alpha = 0.22f) else palette.surface)
                                    .border(
                                        1.dp,
                                        if (selected) palette.secondary else palette.border,
                                        RoundedCornerShape(8.dp)
                                    )
                                    .clickable { activeFilter = chip }
                                    .padding(horizontal = 10.dp)
                                    .testTag("preset_filter_${chip.name.lowercase()}"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = chip.label,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = if (selected) palette.secondary else palette.textPrimary,
                                        fontWeight = FontWeight.Bold
                                    )
                                )
                            }
                        }
                    }

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = listMaxH),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (filtered.isEmpty()) {
                            item {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(palette.surface)
                                        .padding(16.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "Aucun preset correspondant. Effacez le filtre ou capturez votre réglage actuel.",
                                        style = MaterialTheme.typography.bodySmall.copy(color = palette.textSecondary)
                                    )
                                }
                            }
                        } else {
                            items(filtered, key = { it.id }) { preset ->
                                PresetRowCard(
                                    preset = preset,
                                    onApply = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        onApplyPreset(preset)
                                        showStatus("Preset « ${preset.name} » appliqué (annulable via Undo).")
                                    },
                                    onToggleFavorite = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onToggleFavorite(preset.id)
                                    },
                                    onExportSingle = if (onExportSinglePresetJson != null) {
                                        {
                                            pendingSingleExport = preset
                                            val slug = normalizePresetQuery(preset.name)
                                                .replace(Regex("[^a-z0-9]+"), "_")
                                                .trim('_')
                                                .ifEmpty { "preset" }
                                            exportSingleLauncher.launch("pulseforge_${slug}.json")
                                        }
                                    } else null,
                                    onDuplicate = {
                                        onDuplicatePreset(preset.id)
                                        showStatus("Copie créée à partir de « ${preset.name} ».")
                                    },
                                    onEdit = { editingPreset = preset },
                                    onDelete = {
                                        onDeletePreset(preset.id)
                                        showStatus("Preset « ${preset.name} » supprimé.")
                                    }
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { exportLauncher.launch("pulseforge_presets_backup.json") },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("preset_export_json_button")
                        ) {
                            Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp), tint = palette.primary)
                            Spacer(Modifier.width(4.dp))
                            Text("Exporter JSON", color = palette.primary, fontSize = 12.sp)
                        }
                        OutlinedButton(
                            onClick = { importLauncher.launch(arrayOf("application/json", "*/*")) },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("preset_import_json_button")
                        ) {
                            Icon(Icons.Filled.FileUpload, contentDescription = null, modifier = Modifier.size(16.dp), tint = palette.secondary)
                            Spacer(Modifier.width(4.dp))
                            Text("Importer JSON", color = palette.secondary, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        CapturePresetDialog(
            defaultName = "$projectName Preset",
            defaultDescription = "${currentBpm.toInt()} BPM · réglage personnalisé",
            onConfirm = { name, cat, desc ->
                onSaveCurrentProject(name, cat, desc)
                showStatus("Preset « $name » ajouté aux favoris.")
                showCreateDialog = false
            },
            onDismiss = { showCreateDialog = false }
        )
    }

    editingPreset?.let { target ->
        EditPresetDialog(
            preset = target,
            onSave = { updated ->
                onUpdatePreset(updated)
                showStatus("Preset « ${updated.name} » mis à jour.")
                editingPreset = null
            },
            onDismiss = { editingPreset = null }
        )
    }
}
