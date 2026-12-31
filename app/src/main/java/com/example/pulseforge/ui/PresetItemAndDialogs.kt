package com.example.pulseforge.ui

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.pulseforge.files.CustomStudioPreset
import com.example.pulseforge.files.PresetCategory
import com.example.pulseforge.model.PulseForgeProject
import com.example.ui.theme.LocalStudioPalette
import kotlin.math.roundToInt

@Composable
internal fun PresetRowCard(
    preset: CustomStudioPreset,
    onApply: () -> Unit,
    onToggleFavorite: () -> Unit,
    onExportSingle: (() -> Unit)?,
    onDuplicate: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val palette = LocalStudioPalette.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(palette.surface)
            .border(
                1.dp,
                if (preset.isFavorite) palette.secondary.copy(alpha = 0.65f) else palette.border,
                RoundedCornerShape(12.dp)
            )
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                IconButton(
                    onClick = onToggleFavorite,
                    modifier = Modifier.testTag("preset_fav_${preset.id}")
                ) {
                    Icon(
                        imageVector = if (preset.isFavorite) Icons.Filled.Star else Icons.Filled.StarOutline,
                        contentDescription = if (preset.isFavorite) "Retirer des favoris" else "Ajouter aux favoris",
                        tint = if (preset.isFavorite) palette.secondary else palette.textMuted,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = preset.name,
                        style = MaterialTheme.typography.titleSmall.copy(
                            color = palette.textPrimary,
                            fontWeight = FontWeight.Bold
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${preset.category.label} · ${preset.bpm.roundToInt()} BPM · Swing ${(preset.swing * 100).roundToInt()}% · Rev ${(preset.masterReverbMix * 100).roundToInt()}%",
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = palette.primary,
                            fontSize = 10.sp
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Button(
                onClick = onApply,
                colors = ButtonDefaults.buttonColors(
                    containerColor = palette.secondary,
                    contentColor = palette.background
                ),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("preset_apply_${preset.id}")
            ) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(3.dp))
                Text("Appliquer", fontWeight = FontWeight.Bold, fontSize = 11.sp)
            }
        }

        if (preset.description.isNotBlank()) {
            Text(
                text = preset.description,
                style = MaterialTheme.typography.bodySmall.copy(
                    color = palette.textSecondary,
                    fontSize = 11.sp
                ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 12.dp)
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (onExportSingle != null) {
                IconButton(
                    onClick = onExportSingle,
                    modifier = Modifier.testTag("preset_export_single_${preset.id}")
                ) {
                    Icon(
                        Icons.Filled.Download,
                        contentDescription = "Exporter ${preset.name} en JSON",
                        tint = palette.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            IconButton(
                onClick = onDuplicate,
                modifier = Modifier.testTag("preset_duplicate_${preset.id}")
            ) {
                Icon(Icons.Filled.ContentCopy, contentDescription = "Dupliquer", tint = palette.primary, modifier = Modifier.size(18.dp))
            }
            IconButton(
                onClick = onEdit,
                modifier = Modifier.testTag("preset_edit_${preset.id}")
            ) {
                Icon(Icons.Filled.Edit, contentDescription = "Modifier", tint = palette.secondary, modifier = Modifier.size(18.dp))
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier.testTag("preset_delete_${preset.id}")
            ) {
                Icon(Icons.Filled.Delete, contentDescription = "Supprimer", tint = palette.danger, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
internal fun CapturePresetDialog(
    defaultName: String,
    defaultDescription: String,
    onConfirm: (String, PresetCategory, String) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalStudioPalette.current
    var name by remember { mutableStateOf(defaultName) }
    var desc by remember { mutableStateOf(defaultDescription) }
    var category by remember { mutableStateOf(PresetCategory.HYBRID) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = palette.console,
                modifier = Modifier
                    .fillMaxWidth(0.92f)
                    .widthIn(max = 500.dp)
                    .border(1.dp, palette.primary, RoundedCornerShape(16.dp))
            ) {
                Column(
                    modifier = Modifier
                        .padding(14.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Capturer le réglage actuel",
                        style = MaterialTheme.typography.titleMedium.copy(color = palette.textPrimary, fontWeight = FontWeight.Bold)
                    )
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Nom du preset") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = desc,
                        onValueChange = { desc = it },
                        label = { Text("Notes / description") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        PresetCategory.entries.forEach { cat ->
                            val sel = category == cat
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .height(48.dp)
                                    .padding(vertical = 7.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (sel) palette.primary else palette.surface)
                                    .border(1.dp, if (sel) palette.primary else palette.border, RoundedCornerShape(8.dp))
                                    .clickable { category = cat }
                                    .padding(horizontal = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    cat.label,
                                    color = if (sel) palette.background else palette.textPrimary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f).height(48.dp)) {
                            Text("Annuler", color = palette.textSecondary)
                        }
                        Button(
                            onClick = { onConfirm(name, category, desc) },
                            colors = ButtonDefaults.buttonColors(containerColor = palette.primary, contentColor = palette.background),
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Text("Enregistrer", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun EditPresetDialog(
    preset: CustomStudioPreset,
    onSave: (CustomStudioPreset) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalStudioPalette.current
    var name by remember(preset.id) { mutableStateOf(preset.name) }
    var desc by remember(preset.id) { mutableStateOf(preset.description) }
    var category by remember(preset.id) { mutableStateOf(preset.category) }
    var bpm by remember(preset.id) { mutableStateOf(preset.bpm) }
    var swing by remember(preset.id) { mutableStateOf(preset.swing) }
    var reverbMix by remember(preset.id) { mutableStateOf(preset.masterReverbMix) }
    var compEnabled by remember(preset.id) { mutableStateOf(preset.masterCompEnabled) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            contentAlignment = Alignment.Center
        ) {
            val maxH = (maxHeight - 16.dp).coerceAtLeast(280.dp)
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = palette.console,
                modifier = Modifier
                    .fillMaxWidth(0.94f)
                    .widthIn(max = 540.dp)
                    .heightIn(max = maxH)
                    .border(1.dp, palette.secondary, RoundedCornerShape(16.dp))
            ) {
                Column(
                    modifier = Modifier
                        .padding(14.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Modifier le preset",
                        style = MaterialTheme.typography.titleMedium.copy(color = palette.textPrimary, fontWeight = FontWeight.Bold)
                    )
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Nom") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = desc,
                        onValueChange = { desc = it },
                        label = { Text("Description") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        PresetCategory.entries.forEach { cat ->
                            val sel = category == cat
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .height(48.dp)
                                    .padding(vertical = 7.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (sel) palette.secondary else palette.surface)
                                    .border(1.dp, if (sel) palette.secondary else palette.border, RoundedCornerShape(8.dp))
                                    .clickable { category = cat }
                                    .padding(horizontal = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    cat.label,
                                    color = if (sel) palette.background else palette.textPrimary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    Text("Tempo : ${bpm.roundToInt()} BPM", style = MaterialTheme.typography.labelSmall.copy(color = palette.primary))
                    Slider(
                        value = bpm,
                        onValueChange = { bpm = it },
                        valueRange = PulseForgeProject.MIN_BPM..PulseForgeProject.MAX_BPM,
                        colors = SliderDefaults.colors(thumbColor = palette.primary, activeTrackColor = palette.primary)
                    )

                    Text("Swing : ${(swing * 100).roundToInt()} %", style = MaterialTheme.typography.labelSmall.copy(color = palette.secondary))
                    Slider(
                        value = swing,
                        onValueChange = { swing = it },
                        valueRange = 0f..0.75f,
                        colors = SliderDefaults.colors(thumbColor = palette.secondary, activeTrackColor = palette.secondary)
                    )

                    Text("Réverbe Master : ${(reverbMix * 100).roundToInt()} %", style = MaterialTheme.typography.labelSmall.copy(color = palette.primary))
                    Slider(
                        value = reverbMix,
                        onValueChange = { reverbMix = it },
                        valueRange = 0f..0.8f,
                        colors = SliderDefaults.colors(thumbColor = palette.primary, activeTrackColor = palette.primary)
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Compresseur Master", style = MaterialTheme.typography.labelMedium.copy(color = palette.textPrimary))
                        Switch(
                            checked = compEnabled,
                            onCheckedChange = { compEnabled = it },
                            colors = SwitchDefaults.colors(checkedThumbColor = palette.background, checkedTrackColor = palette.positive)
                        )
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f).height(48.dp)) {
                            Text("Annuler", color = palette.textSecondary)
                        }
                        Button(
                            onClick = {
                                onSave(
                                    preset.copy(
                                        name = name,
                                        description = desc,
                                        category = category,
                                        bpm = bpm.roundToInt().toFloat(),
                                        swing = swing,
                                        masterReverbMix = reverbMix,
                                        masterCompEnabled = compEnabled
                                    )
                                )
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = palette.secondary, contentColor = palette.background),
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Text("Enregistrer", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}
