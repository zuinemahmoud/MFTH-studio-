package com.example.pulseforge.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BatterySaver
import androidx.compose.material.icons.filled.BluetoothAudio
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Piano
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.pulseforge.audio.AudioTelemetrySnapshot
import com.example.ui.theme.LocalStudioPalette
import com.example.ui.theme.StudioThemePreset
import com.example.ui.theme.paletteForTheme
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ColumnScope.FloatingSmartMenuStudioControlsSection(
    activeTabId: String,
    bpm: Float,
    telemetry: AudioTelemetrySnapshot,
    activeTheme: StudioThemePreset,
    compactWorkspace: Boolean,
    canUndo: Boolean,
    canRedo: Boolean,
    lowPowerMode: Boolean,
    onDismiss: () -> Unit,
    onNavigateTab: (String) -> Unit,
    onTogglePlayPause: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onAdjustBpm: (Float) -> Unit,
    onSetBpmPreset: (Float) -> Unit,
    onSelectStableMode: (Boolean) -> Unit,
    onToggleCompactWorkspace: () -> Unit,
    onSelectTheme: (StudioThemePreset) -> Unit,
    onSaveNow: () -> Unit,
    onOpenDiagnostic: () -> Unit,
    onOpenExport: () -> Unit,
    onOpenMidi: () -> Unit,
    onOpenAiTab: () -> Unit,
    onOpenProvidersTab: () -> Unit,
    onOpenHelp: () -> Unit,
    onOpenWiki: () -> Unit,
    onOpenAbout: () -> Unit,
    onOpenPresetLibrary: () -> Unit,
    onToggleLowPower: (Boolean) -> Unit,
    onPanicAudio: () -> Unit
) {
    val palette = LocalStudioPalette.current

    MenuSectionTitle("CONTRÔLES RAPIDES STUDIO", Icons.Filled.Speed, palette.primary)
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .height(48.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(if (telemetry.isPlaying) palette.secondary else palette.surfaceElevated)
                .border(1.dp, palette.secondary, RoundedCornerShape(10.dp))
                .clickable(onClick = onTogglePlayPause)
                .padding(horizontal = 12.dp)
                .testTag("smart_play_pause_button"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = if (telemetry.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                contentDescription = if (telemetry.isPlaying) "Pause" else "Lecture",
                tint = if (telemetry.isPlaying) palette.background else palette.secondary,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = if (telemetry.isPlaying) "Pause" else "Lire",
                style = MaterialTheme.typography.labelSmall.copy(
                    color = if (telemetry.isPlaying) palette.background else palette.textPrimary,
                    fontWeight = FontWeight.Bold
                )
            )
        }

        Row(
            modifier = Modifier
                .weight(1f)
                .height(48.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(palette.surface)
                .border(1.dp, palette.border, RoundedCornerShape(10.dp)),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(onClick = { onAdjustBpm(-2f) }) {
                Icon(Icons.Filled.Remove, contentDescription = "BPM -2", tint = palette.textPrimary, modifier = Modifier.size(16.dp))
            }
            Text(
                text = "${bpm.roundToInt()} BPM",
                style = MaterialTheme.typography.labelMedium.copy(
                    color = palette.primary,
                    fontWeight = FontWeight.Bold
                ),
                maxLines = 1
            )
            IconButton(onClick = { onAdjustBpm(2f) }) {
                Icon(Icons.Filled.Add, contentDescription = "BPM +2", tint = palette.textPrimary, modifier = Modifier.size(16.dp))
            }
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        IconButton(
            onClick = onUndo,
            enabled = canUndo,
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(palette.surface)
                .border(1.dp, if (canUndo) palette.border else palette.borderSubtle, RoundedCornerShape(10.dp))
                .testTag("smart_undo_button")
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.Undo,
                contentDescription = "Annuler (Undo)",
                tint = if (canUndo) palette.textPrimary else palette.textMuted,
                modifier = Modifier.size(18.dp)
            )
        }
        IconButton(
            onClick = onRedo,
            enabled = canRedo,
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(palette.surface)
                .border(1.dp, if (canRedo) palette.border else palette.borderSubtle, RoundedCornerShape(10.dp))
                .testTag("smart_redo_button")
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.Redo,
                contentDescription = "Rétablir (Redo)",
                tint = if (canRedo) palette.textPrimary else palette.textMuted,
                modifier = Modifier.size(18.dp)
            )
        }
        Row(
            modifier = Modifier
                .weight(1f)
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(95f, 113f, 124f, 128f, 140f, 145f).forEach { preset ->
                val isAct = kotlin.math.abs(bpm - preset) < 1f
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .height(48.dp)
                        .padding(vertical = 6.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (isAct) palette.primary else palette.surface)
                        .border(1.dp, if (isAct) palette.primary else palette.border, RoundedCornerShape(8.dp))
                        .clickable { onSetBpmPreset(preset) }
                        .padding(horizontal = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "${preset.toInt()}",
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = if (isAct) palette.background else palette.textPrimary,
                            fontWeight = FontWeight.Bold
                        ),
                        maxLines = 1
                    )
                }
            }
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        val stable = telemetry.stableBufferMode
        Row(
            modifier = Modifier
                .weight(1f)
                .minimumInteractiveComponentSize()
                .height(48.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(if (stable) palette.positive.copy(alpha = 0.16f) else palette.surface)
                .border(1.dp, if (stable) palette.positive else palette.border, RoundedCornerShape(10.dp))
                .clickable { onSelectStableMode(!stable) }
                .padding(horizontal = 8.dp)
                .testTag("smart_audio_mode_toggle"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = if (telemetry.isBluetoothOutput) Icons.Filled.BluetoothAudio else Icons.Filled.GraphicEq,
                contentDescription = "Mode audio",
                tint = if (stable) palette.positive else palette.secondary,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = if (stable) "Audio Stable" else "Basse latence",
                style = MaterialTheme.typography.labelSmall.copy(
                    color = if (stable) palette.positive else palette.textPrimary,
                    fontWeight = FontWeight.Bold
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Row(
            modifier = Modifier
                .weight(1f)
                .minimumInteractiveComponentSize()
                .height(48.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(if (compactWorkspace) palette.primary.copy(alpha = 0.18f) else palette.surface)
                .border(1.dp, if (compactWorkspace) palette.primary else palette.border, RoundedCornerShape(10.dp))
                .clickable { onToggleCompactWorkspace() }
                .padding(horizontal = 8.dp)
                .testTag("smart_compact_toggle"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = if (compactWorkspace) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen,
                contentDescription = "Mode confort",
                tint = if (compactWorkspace) palette.primary else palette.textSecondary,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = if (compactWorkspace) "Barre masquée" else "Mode confort",
                style = MaterialTheme.typography.labelSmall.copy(
                    color = if (compactWorkspace) palette.primary else palette.textPrimary,
                    fontWeight = FontWeight.Bold
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }

    MenuSectionTitle("THÈME STUDIO (${StudioThemePreset.entries.size})", Icons.Filled.Palette, palette.secondary)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        StudioThemePreset.entries.forEach { preset ->
            val p = paletteForTheme(preset)
            val selected = preset == activeTheme
            Row(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .height(48.dp)
                    .padding(vertical = 5.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (selected) p.primary.copy(alpha = 0.22f) else palette.surface)
                    .border(
                        width = if (selected) 2.dp else 1.dp,
                        color = if (selected) p.primary else palette.border,
                        shape = RoundedCornerShape(10.dp)
                    )
                    .clickable { onSelectTheme(preset) }
                    .padding(horizontal = 10.dp)
                    .testTag("smart_theme_${preset.id}"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(p.primary))
                Box(Modifier.size(10.dp).clip(CircleShape).background(p.secondary))
                Text(
                    text = preset.label,
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = if (selected) p.primary else palette.textPrimary,
                        fontWeight = FontWeight.Bold
                    )
                )
            }
        }
    }

    MenuSectionTitle("ALLER À L'ONGLET", Icons.Filled.GridView, palette.primary)
    val quickTabs = listOf(
        "rack" to "Rack",
        "mixer" to "Mixeur",
        "samples" to "Samples",
        "auto" to "Auto",
        "live" to "Live",
        "score" to "Partition",
        "mastering" to "Mastering",
        "ai" to "IA",
        "providers" to "Fournisseurs"
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        quickTabs.forEach { (tabId, tabLabel) ->
            val isActiveTab = tabId == activeTabId
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .height(48.dp)
                    .padding(vertical = 6.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (isActiveTab) palette.primary.copy(alpha = 0.22f) else palette.surface)
                    .border(
                        1.dp,
                        if (isActiveTab) palette.primary else palette.border,
                        RoundedCornerShape(8.dp)
                    )
                    .clickable {
                        onNavigateTab(tabId)
                        onDismiss()
                    }
                    .padding(horizontal = 10.dp)
                    .testTag("smart_tab_$tabId"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = tabLabel,
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = if (isActiveTab) palette.primary else palette.textPrimary,
                        fontWeight = FontWeight.Bold
                    ),
                    maxLines = 1
                )
            }
        }
    }

    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        SmartToolChip("Sauver", Icons.Filled.Save, palette.positive) {
            onSaveNow(); onDismiss()
        }
        SmartToolChip("Presets", Icons.Filled.LibraryMusic, palette.secondary) {
            onDismiss(); onOpenPresetLibrary()
        }
        SmartToolChip("Diag & 5 min", Icons.Filled.GraphicEq, palette.positive) {
            onDismiss(); onOpenDiagnostic()
        }
        SmartToolChip("Exporter", Icons.Filled.Download, palette.secondary) {
            onDismiss(); onOpenExport()
        }
        SmartToolChip("MIDI", Icons.Filled.Piano, palette.primary) {
            onDismiss(); onOpenMidi()
        }
        SmartToolChip("Chat IA", Icons.Filled.AutoAwesome, palette.primary) {
            onDismiss(); onOpenAiTab()
        }
        SmartToolChip("Fournisseurs", Icons.Filled.Hub, palette.textSecondary) {
            onDismiss(); onOpenProvidersTab()
        }
        SmartToolChip("Wiki IA", Icons.Filled.MenuBook, palette.secondary) {
            onDismiss(); onOpenWiki()
        }
        SmartToolChip("À propos MFTH", Icons.Filled.Info, palette.primary) {
            onDismiss(); onOpenAbout()
        }
        SmartToolChip(
            label = if (lowPowerMode) "Éco ON" else "Éco OFF",
            icon = Icons.Filled.BatterySaver,
            tint = if (lowPowerMode) palette.positive else palette.textSecondary
        ) {
            onToggleLowPower(!lowPowerMode)
        }
        SmartToolChip("Aide", Icons.AutoMirrored.Filled.HelpOutline, palette.secondary) {
            onDismiss(); onOpenHelp()
        }
        SmartToolChip("Panic Audio", Icons.Filled.PowerSettingsNew, palette.danger) {
            onPanicAudio(); onDismiss()
        }
    }

    Spacer(modifier = Modifier.height(4.dp))
}

@Composable
internal fun MenuSectionTitle(title: String, icon: ImageVector, color: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(13.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall.copy(
                color = color,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.7.sp,
                fontSize = 10.sp
            )
        )
    }
}

@Composable
private fun SmartToolChip(
    label: String,
    icon: ImageVector,
    tint: Color,
    onClick: () -> Unit
) {
    val palette = LocalStudioPalette.current
    Row(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .height(48.dp)
            .padding(vertical = 5.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(palette.surface)
            .border(1.dp, tint.copy(alpha = 0.55f), RoundedCornerShape(9.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(15.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                color = palette.textPrimary,
                fontWeight = FontWeight.Bold
            ),
            maxLines = 1
        )
    }
}
