package com.example.pulseforge.ui.samples

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Loop
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.pulseforge.model.SampleItem
import com.example.pulseforge.model.SampleSlice
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalStudioPalette
import kotlin.math.roundToInt

@Composable
internal fun SampleEditorPanel(
    item: SampleItem,
    canUndo: Boolean,
    canRedo: Boolean,
    onUpdateItem: ((SampleItem) -> SampleItem) -> Unit,
    onTrim: (Float, Float) -> Unit,
    onNormalize: () -> Unit,
    onFade: () -> Unit,
    onReverse: () -> Unit,
    onApplyPitch: (Float) -> Unit,
    onApplyStretch: (Float) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onSaveCopy: () -> Unit,
    onOverwrite: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalStudioPalette.current
    var pitchPending by remember(item.id) { mutableFloatStateOf(0f) }
    var stretchRatio by remember(item.id) { mutableFloatStateOf(1.0f) }

    Column(
        modifier = modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SampleToolChip("Rogner", Icons.Filled.ContentCut, palette.secondary) {
                onTrim(item.trimStartFrac, item.trimEndFrac)
            }
            SampleToolChip("Normaliser", Icons.Filled.GraphicEq, palette.primary, onNormalize)
            SampleToolChip("Fondus", Icons.Filled.SwapHoriz, palette.positive, onFade)
            SampleToolChip("Inverser", Icons.Filled.SwapHoriz, palette.primary, onReverse)
            SampleToolChip("Annuler", Icons.AutoMirrored.Filled.Undo, if (canUndo) palette.secondary else palette.textMuted) {
                if (canUndo) onUndo()
            }
            SampleToolChip("Rétablir", Icons.AutoMirrored.Filled.Redo, if (canRedo) palette.primary else palette.textMuted) {
                if (canRedo) onRedo()
            }
            SampleToolChip("Copie WAV", Icons.Filled.Save, palette.positive, onSaveCopy)
            if (!item.isFactory) {
                SampleToolChip("Écraser", Icons.Filled.Save, palette.secondary, onOverwrite)
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(modifier = Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).background(palette.surface).padding(8.dp)) {
                Text(
                    "ROGNAGE (${(item.trimStartFrac * 100).toInt()}% → ${(item.trimEndFrac * 100).toInt()}%)",
                    style = MaterialTheme.typography.labelSmall.copy(color = palette.secondary, fontWeight = FontWeight.Bold)
                )
                Slider(
                    value = item.trimStartFrac,
                    onValueChange = { s -> onUpdateItem { it.copy(trimStartFrac = s.coerceAtMost(it.trimEndFrac - 0.05f)) } },
                    valueRange = 0f..0.95f,
                    colors = SliderDefaults.colors(thumbColor = palette.secondary, activeTrackColor = palette.secondary),
                    modifier = Modifier.height(24.dp)
                )
                Slider(
                    value = item.trimEndFrac,
                    onValueChange = { e -> onUpdateItem { it.copy(trimEndFrac = e.coerceAtLeast(it.trimStartFrac + 0.05f)) } },
                    valueRange = 0.05f..1f,
                    colors = SliderDefaults.colors(thumbColor = palette.secondary, activeTrackColor = palette.secondary),
                    modifier = Modifier.height(24.dp)
                )
            }

            Column(modifier = Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).background(palette.surface).padding(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Filled.Loop, contentDescription = null, tint = palette.positive, modifier = Modifier.size(14.dp))
                    Text("BOUCLE", style = MaterialTheme.typography.labelSmall.copy(color = palette.positive, fontWeight = FontWeight.Bold))
                    Spacer(Modifier.weight(1f))
                    Switch(
                        checked = item.loopEnabled,
                        onCheckedChange = { en -> onUpdateItem { it.copy(loopEnabled = en) } },
                        colors = SwitchDefaults.colors(checkedThumbColor = palette.positive, checkedTrackColor = palette.positive.copy(alpha = 0.4f))
                    )
                }
                Slider(
                    value = item.loopStartFrac,
                    onValueChange = { s -> onUpdateItem { it.copy(loopStartFrac = s.coerceAtMost(it.loopEndFrac - 0.05f)) } },
                    valueRange = 0f..0.95f,
                    colors = SliderDefaults.colors(thumbColor = palette.positive, activeTrackColor = palette.positive),
                    modifier = Modifier.height(24.dp)
                )
                Slider(
                    value = item.loopEndFrac,
                    onValueChange = { e -> onUpdateItem { it.copy(loopEndFrac = e.coerceAtLeast(it.loopStartFrac + 0.05f)) } },
                    valueRange = 0.05f..1f,
                    colors = SliderDefaults.colors(thumbColor = palette.positive, activeTrackColor = palette.positive),
                    modifier = Modifier.height(24.dp)
                )
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).background(palette.surface).padding(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "PITCH : ${if (pitchPending > 0) "+" else ""}${pitchPending.roundToInt()} st",
                        style = MaterialTheme.typography.labelSmall.copy(color = palette.primary, fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold)
                    )
                    Slider(
                        value = pitchPending,
                        onValueChange = { pitchPending = it },
                        valueRange = -12f..12f,
                        colors = SliderDefaults.colors(thumbColor = palette.primary, activeTrackColor = palette.primary),
                        modifier = Modifier.height(24.dp)
                    )
                }
                OutlinedButton(
                    onClick = { onApplyPitch(pitchPending); pitchPending = 0f },
                    modifier = Modifier.height(48.dp)
                ) {
                    Text("Appliquer", fontSize = 11.sp)
                }
            }

            Row(
                modifier = Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).background(palette.surface).padding(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "TIME-STRETCH : ×${"%.2f".format(stretchRatio)}",
                        style = MaterialTheme.typography.labelSmall.copy(color = palette.secondary, fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold)
                    )
                    Slider(
                        value = stretchRatio,
                        onValueChange = { stretchRatio = it },
                        valueRange = 0.5f..2.0f,
                        colors = SliderDefaults.colors(thumbColor = palette.secondary, activeTrackColor = palette.secondary),
                        modifier = Modifier.height(24.dp)
                    )
                }
                OutlinedButton(
                    onClick = { onApplyStretch(stretchRatio); stretchRatio = 1.0f },
                    modifier = Modifier.height(48.dp)
                ) {
                    Text("Appliquer", fontSize = 11.sp)
                }
            }
        }
    }
}

@Composable
internal fun SampleSlicerPanel(
    slices: List<SampleSlice>,
    sampleName: String,
    transientMode: Boolean,
    sensitivity: Float,
    gridCount: Int,
    onToggleMode: (Boolean) -> Unit,
    onSensitivityChange: (Float) -> Unit,
    onGridCountChange: (Int) -> Unit,
    onPlaySlice: (SampleSlice) -> Unit,
    onSendToRack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalStudioPalette.current
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            SampleToolChip("Transitoires", Icons.Filled.GraphicEq, if (transientMode) palette.primary else palette.textSecondary) {
                onToggleMode(true)
            }
            SampleToolChip("Grille", Icons.Filled.ContentCut, if (!transientMode) palette.secondary else palette.textSecondary) {
                onToggleMode(false)
            }
            if (transientMode) {
                Text("Sensibilité", style = MaterialTheme.typography.labelSmall.copy(color = palette.textSecondary))
                Slider(
                    value = sensitivity,
                    onValueChange = onSensitivityChange,
                    valueRange = 0.1f..0.95f,
                    colors = SliderDefaults.colors(thumbColor = palette.primary, activeTrackColor = palette.primary),
                    modifier = Modifier.width(120.dp).height(24.dp)
                )
            } else {
                listOf(4, 8, 16).forEach { count ->
                    val sel = gridCount == count
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .height(48.dp)
                            .padding(vertical = 7.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (sel) palette.secondary.copy(alpha = 0.24f) else palette.surface)
                            .border(1.dp, if (sel) palette.secondary else palette.borderSubtle, RoundedCornerShape(6.dp))
                            .clickable { onGridCountChange(count) }
                            .padding(horizontal = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "$count",
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = if (sel) palette.secondary else palette.textSecondary,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold
                            )
                        )
                    }
                }
            }
            Spacer(Modifier.width(8.dp))
            OutlinedButton(
                onClick = onSendToRack,
                modifier = Modifier.height(48.dp)
            ) {
                Text("Vers Pattern (${slices.size})", fontSize = 11.sp, color = palette.positive)
            }
        }

        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 72.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.weight(1f)
        ) {
            items(slices, key = { it.index }) { slice ->
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .height(52.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(palette.surfaceElevated)
                        .border(
                            1.5.dp,
                            if (slice.index % 2 == 0) palette.primary.copy(alpha = 0.7f) else palette.secondary.copy(alpha = 0.7f),
                            RoundedCornerShape(8.dp)
                        )
                        .clickable { onPlaySlice(slice) }
                        .testTag("slice_pad_${slice.index}"),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "PAD ${slice.index + 1}",
                            style = MaterialTheme.typography.labelMedium.copy(
                                color = if (slice.index % 2 == 0) palette.primary else palette.secondary,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold
                            )
                        )
                        Text(
                            text = "${((slice.endFrame - slice.startFrame) / 48)} ms",
                            style = MaterialTheme.typography.labelSmall.copy(color = palette.textMuted, fontSize = 9.sp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun SampleInfoPanel(
    item: SampleItem,
    onRename: (String) -> Unit,
    onToggleTag: (String) -> Unit,
    onToggleFavorite: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalStudioPalette.current
    var draftName by remember(item.id) { mutableStateOf(item.name) }
    Column(
        modifier = modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = draftName,
                onValueChange = { draftName = it },
                label = { Text("Nom du sample") },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = palette.primary,
                    unfocusedBorderColor = palette.border,
                    focusedTextColor = palette.textPrimary,
                    unfocusedTextColor = palette.textPrimary
                ),
                modifier = Modifier.weight(1f)
            )
            OutlinedButton(
                onClick = { onRename(draftName.trim().ifBlank { item.name }) },
                modifier = Modifier.height(48.dp)
            ) {
                Text("Renommer")
            }
            IconButton(onClick = onToggleFavorite) {
                Icon(
                    imageVector = if (item.favorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                    contentDescription = "Favori",
                    tint = if (item.favorite) palette.danger else palette.textSecondary
                )
            }
        }

        Text(
            text = "Source : ${item.source.label} · ${item.sampleRate} Hz · Stéréo · ${item.frameCount} trames · ${item.durationMs} ms",
            style = MaterialTheme.typography.labelMedium.copy(color = palette.textSecondary, fontFamily = JetBrainsMonoFontFamily)
        )

        Text("Tags", style = MaterialTheme.typography.labelMedium.copy(color = palette.primary, fontWeight = FontWeight.Bold))
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            SampleItem.ALL_PRESET_TAGS.forEach { tag ->
                val active = tag in item.tags
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .height(48.dp)
                        .padding(vertical = 6.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(if (active) palette.secondary.copy(alpha = 0.24f) else palette.surface)
                        .border(1.dp, if (active) palette.secondary else palette.borderSubtle, RoundedCornerShape(7.dp))
                        .clickable { onToggleTag(tag) }
                        .padding(horizontal = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        tag,
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = if (active) palette.secondary else palette.textSecondary,
                            fontWeight = FontWeight.Bold
                        )
                    )
                }
            }
        }

        if (!item.isFactory) {
            Spacer(Modifier.height(4.dp))
            OutlinedButton(
                onClick = onDelete,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = palette.danger),
                modifier = Modifier.height(48.dp)
            ) {
                Icon(Icons.Filled.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Supprimer ce sample")
            }
        }
    }
}

@Composable
internal fun WaveformDisplay(
    peaks: FloatArray,
    trimStart: Float,
    trimEnd: Float,
    loopEnabled: Boolean,
    loopStart: Float,
    loopEnd: Float,
    playheadFrac: Float,
    slices: List<SampleSlice>,
    totalFrames: Int,
    modifier: Modifier = Modifier
) {
    val palette = LocalStudioPalette.current
    Canvas(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(palette.background)
            .border(1.dp, palette.borderSubtle, RoundedCornerShape(8.dp))
    ) {
        val w = size.width
        val h = size.height
        val midY = h * 0.5f

        drawLine(palette.border, Offset(0f, midY), Offset(w, midY), strokeWidth = 1f)

        if (loopEnabled) {
            drawRect(
                color = palette.positive.copy(alpha = 0.14f),
                topLeft = Offset(w * loopStart, 0f),
                size = Size(w * (loopEnd - loopStart).coerceAtLeast(0.01f), h)
            )
        }

        if (peaks.isNotEmpty()) {
            val barW = (w / peaks.size.toFloat()).coerceAtLeast(1.5f)
            peaks.forEachIndexed { idx, peak ->
                val frac = idx.toFloat() / peaks.size.toFloat()
                val inTrim = frac in trimStart..trimEnd
                val x = frac * w
                val ampH = (peak * h * 0.44f).coerceAtLeast(1.5f)
                drawRoundRect(
                    color = if (inTrim) palette.primary else palette.textMuted.copy(alpha = 0.35f),
                    topLeft = Offset(x, midY - ampH),
                    size = Size((barW * 0.78f).coerceAtLeast(1f), ampH * 2f),
                    cornerRadius = CornerRadius(1f)
                )
            }
        }

        drawLine(palette.secondary, Offset(w * trimStart, 0f), Offset(w * trimStart, h), strokeWidth = 2.5f)
        drawLine(palette.secondary, Offset(w * trimEnd, 0f), Offset(w * trimEnd, h), strokeWidth = 2.5f)

        if (slices.isNotEmpty() && totalFrames > 0) {
            slices.forEach { sl ->
                val x = (sl.startFrame.toFloat() / totalFrames.toFloat()) * w
                drawLine(palette.danger.copy(alpha = 0.85f), Offset(x, 0f), Offset(x, h), strokeWidth = 2f)
            }
        }

        if (playheadFrac in 0f..1f) {
            drawLine(palette.positive, Offset(w * playheadFrac, 0f), Offset(w * playheadFrac, h), strokeWidth = 3f)
        }
    }
}

@Composable
internal fun SampleActionPill(
    label: String,
    icon: ImageVector,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .height(48.dp)
            .padding(vertical = 3.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(accent.copy(alpha = 0.16f))
            .border(1.dp, accent.copy(alpha = 0.7f), RoundedCornerShape(7.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(icon, contentDescription = label, tint = accent, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(4.dp))
        Text(label, style = MaterialTheme.typography.labelSmall.copy(color = accent, fontWeight = FontWeight.Bold), maxLines = 1)
    }
}

@Composable
internal fun SampleToolChip(
    label: String,
    icon: ImageVector,
    accent: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .height(48.dp)
            .padding(vertical = 6.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(accent.copy(alpha = 0.14f))
            .border(1.dp, accent.copy(alpha = 0.6f), RoundedCornerShape(7.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(icon, contentDescription = label, tint = accent, modifier = Modifier.size(14.dp))
        Text(label, style = MaterialTheme.typography.labelSmall.copy(color = accent, fontWeight = FontWeight.Bold))
    }
}
