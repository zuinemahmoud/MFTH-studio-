package com.example.pulseforge.ui

import androidx.compose.animation.animateColorAsState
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.pulseforge.audio.AudioTelemetrySnapshot
import com.example.pulseforge.audio.SampleClock
import com.example.pulseforge.model.PlaybackScope
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalStudioPalette
import kotlin.math.roundToInt

@Composable
fun TransportBar(
    projectName: String,
    bpm: Float,
    metronomeEnabled: Boolean,
    canUndo: Boolean,
    canRedo: Boolean,
    telemetry: AudioTelemetrySnapshot,
    onPlayPause: () -> Unit,
    onStop: () -> Unit,
    onToggleMetronome: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onAdjustBpm: (Float) -> Unit,
    onTapTempo: () -> Unit,
    onOpenDiagnostic: () -> Unit,
    onOpenProject: () -> Unit,
    onRecordInfoClick: () -> Unit,
    onOpenQuickAccess: () -> Unit = {},
    playbackScope: PlaybackScope = PlaybackScope.PATTERN,
    songSectionCount: Int = 1,
    onTogglePlaybackScope: () -> Unit = {},
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    val palette = LocalStudioPalette.current

    val playBg by animateColorAsState(
        targetValue = if (telemetry.isPlaying) palette.secondary else palette.surfaceElevated,
        label = "play_bg"
    )
    val playTint by animateColorAsState(
        targetValue = if (telemetry.isPlaying) palette.background else palette.secondary,
        label = "play_tint"
    )
    val metroBg by animateColorAsState(
        targetValue = if (metronomeEnabled) palette.primary.copy(alpha = 0.2f) else palette.surface,
        label = "metro_bg"
    )

    val scrollState = rememberScrollState()

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = palette.console,
        tonalElevation = 4.dp
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(scrollState)
                    .padding(horizontal = 8.dp, vertical = if (compact) 2.dp else 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 8.dp)
            ) {
                // Brand + Project button
                Row(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .height(48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.surface)
                        .border(1.dp, palette.border, RoundedCornerShape(10.dp))
                        .clickable(onClick = onOpenProject)
                        .padding(horizontal = 10.dp)
                        .testTag("project_button"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.linearGradient(listOf(palette.primary, palette.secondary))
                            )
                    )
                    Column(verticalArrangement = Arrangement.Center) {
                        Text(
                            text = "PULSEFORGE",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                color = palette.primary,
                                letterSpacing = 1.2.sp
                            ),
                            maxLines = 1
                        )
                        Text(
                            text = projectName,
                            style = MaterialTheme.typography.titleSmall.copy(
                                color = palette.textPrimary,
                                fontSize = 12.sp
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Icon(
                        imageVector = Icons.Filled.FolderOpen,
                        contentDescription = stringResource(R.string.menu_project_desc),
                        tint = palette.textSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                }

                // Transport buttons: Play, Stop, Record (Samples), Metronome
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.background.copy(alpha = 0.6f))
                        .border(1.dp, palette.border, RoundedCornerShape(10.dp))
                        .padding(horizontal = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .padding(4.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(playBg)
                            .border(
                                width = 1.dp,
                                color = if (telemetry.isPlaying) palette.secondary else palette.secondary.copy(alpha = 0.45f),
                                shape = RoundedCornerShape(8.dp)
                            )
                            .clickable(onClick = onPlayPause)
                            .testTag("play_pause_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (telemetry.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            contentDescription = stringResource(
                                if (telemetry.isPlaying) R.string.transport_pause else R.string.transport_play
                            ),
                            tint = playTint,
                            modifier = Modifier.size(24.dp)
                        )
                    }

                    IconButton(
                        onClick = onStop,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("stop_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Stop,
                            contentDescription = stringResource(R.string.transport_stop),
                            tint = palette.textPrimary,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    IconButton(
                        onClick = onRecordInfoClick,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("record_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.FiberManualRecord,
                            contentDescription = stringResource(R.string.transport_record),
                            tint = palette.danger.copy(alpha = 0.55f),
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .padding(4.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(metroBg)
                            .border(
                                1.dp,
                                if (metronomeEnabled) palette.primary else Color.Transparent,
                                RoundedCornerShape(8.dp)
                            )
                            .clickable(onClick = onToggleMetronome)
                            .testTag("metronome_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Timer,
                            contentDescription = stringResource(R.string.transport_metronome),
                            tint = if (metronomeEnabled) palette.primary else palette.textSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .height(48.dp)
                            .padding(4.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(
                                if (playbackScope == PlaybackScope.SONG) palette.secondary.copy(alpha = 0.22f)
                                else palette.surface
                            )
                            .border(
                                1.dp,
                                if (playbackScope == PlaybackScope.SONG) palette.secondary else palette.borderSubtle,
                                RoundedCornerShape(8.dp)
                            )
                            .clickable(onClick = onTogglePlaybackScope)
                            .padding(horizontal = 8.dp)
                            .testTag("playback_scope_toggle"),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = if (playbackScope == PlaybackScope.SONG) "SONG" else "PAT",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = if (playbackScope == PlaybackScope.SONG) palette.secondary else palette.textPrimary,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.sp
                                )
                            )
                            Text(
                                text = if (playbackScope == PlaybackScope.SONG) "${songSectionCount}s" else "1p",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = palette.textMuted,
                                    fontSize = 8.sp
                                )
                            )
                        }
                    }
                }

                // Position Clock Display (Sample-accurate 96 PPQ)
                Column(
                    modifier = Modifier
                        .height(48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.background)
                        .border(1.dp, palette.primary.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 12.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "BAR · BEAT · TICK",
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = palette.textMuted,
                            fontSize = 8.sp,
                            letterSpacing = 0.8.sp
                        )
                    )
                    Text(
                        text = SampleClock.formatPosition(telemetry.currentTick),
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            color = palette.primary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        modifier = Modifier.testTag("clock_display")
                    )
                }

                // BPM stepper + Tap Tempo
                Row(
                    modifier = Modifier
                        .height(48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.surface)
                        .border(1.dp, palette.border, RoundedCornerShape(10.dp)),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { onAdjustBpm(-1f) },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("bpm_minus_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Remove,
                            contentDescription = stringResource(R.string.transport_bpm_minus),
                            tint = palette.textPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    Column(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .height(48.dp)
                            .clickable(onClick = onTapTempo)
                            .padding(horizontal = 4.dp)
                            .testTag("bpm_tap_button"),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "${bpm.roundToInt()}",
                            style = MaterialTheme.typography.labelLarge.copy(
                                color = palette.secondary,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold
                            )
                        )
                        Text(
                            text = "BPM · TAP",
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = palette.textMuted,
                                fontSize = 8.sp
                            )
                        )
                    }

                    IconButton(
                        onClick = { onAdjustBpm(1f) },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("bpm_plus_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = stringResource(R.string.transport_bpm_plus),
                            tint = palette.textPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                // Undo / Redo (fully live via CommandManager)
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.surface)
                        .border(1.dp, palette.border, RoundedCornerShape(10.dp)),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onUndo,
                        enabled = canUndo,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("undo_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Undo,
                            contentDescription = stringResource(R.string.transport_undo),
                            tint = if (canUndo) palette.textPrimary else palette.textMuted.copy(alpha = 0.4f),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(
                        onClick = onRedo,
                        enabled = canRedo,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("redo_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Redo,
                            contentDescription = stringResource(R.string.transport_redo),
                            tint = if (canRedo) palette.textPrimary else palette.textMuted.copy(alpha = 0.4f),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                // Quick Access Hub / Themes button
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.secondary.copy(alpha = 0.14f))
                        .border(1.dp, palette.secondary.copy(alpha = 0.65f), RoundedCornerShape(10.dp))
                        .clickable(onClick = onOpenQuickAccess)
                        .testTag("quick_access_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Bolt,
                        contentDescription = "Accès rapide et thèmes",
                        tint = palette.secondary,
                        modifier = Modifier.size(22.dp)
                    )
                }

                // Stereo VU Meter + Diagnostic button
                Row(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .height(48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.background)
                        .border(
                            1.dp,
                            if (telemetry.underrunCount == 0) palette.border else palette.danger.copy(alpha = 0.7f),
                            RoundedCornerShape(10.dp)
                        )
                        .clickable(onClick = onOpenDiagnostic)
                        .padding(horizontal = 10.dp)
                        .testTag("diagnostic_button"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StereoVuMeter(
                        peakL = telemetry.peakLeft,
                        peakR = telemetry.peakRight,
                        rmsL = telemetry.rmsLeft,
                        rmsR = telemetry.rmsRight,
                        primary = palette.primary,
                        secondary = palette.secondary,
                        danger = palette.danger,
                        trackBg = palette.surfaceElevated,
                        peakColor = palette.textPrimary,
                        modifier = Modifier
                            .width(68.dp)
                            .height(18.dp)
                    )
                    Column(verticalArrangement = Arrangement.Center) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(if (telemetry.underrunCount == 0) palette.positive else palette.danger)
                            )
                            Text(
                                text = "${telemetry.cpuLoadPercent.roundToInt()}%",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = palette.textPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                        }
                        Text(
                            text = if (telemetry.isBluetoothOutput) "${telemetry.estimatedLatencyMs.roundToInt()}ms BT" else "${telemetry.estimatedLatencyMs.roundToInt()}ms",
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = if (telemetry.isBluetoothOutput) palette.secondary else palette.textMuted,
                                fontSize = 9.sp
                            )
                        )
                    }
                    Icon(
                        imageVector = Icons.Filled.GraphicEq,
                        contentDescription = stringResource(R.string.transport_diag),
                        tint = palette.primary,
                        modifier = Modifier.size(16.dp)
                    )
                }

                Spacer(modifier = Modifier.width(2.dp))
            }

            // Crisp neon divider line under transport
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(
                        Brush.horizontalGradient(
                            listOf(
                                palette.primary.copy(alpha = 0.55f),
                                palette.border,
                                palette.secondary.copy(alpha = 0.45f)
                            )
                        )
                    )
            )
        }
    }
}

@Composable
private fun StereoVuMeter(
    peakL: Float,
    peakR: Float,
    rmsL: Float,
    rmsR: Float,
    primary: Color,
    secondary: Color,
    danger: Color,
    trackBg: Color,
    peakColor: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val barH = (size.height - 4.dp.toPx()) / 2f
        val radius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
        val meterBrush = Brush.horizontalGradient(
            0.0f to primary,
            0.68f to secondary,
            1.0f to danger
        )

        // Track backgrounds
        drawRoundRect(
            color = trackBg,
            topLeft = Offset(0f, 0f),
            size = Size(size.width, barH),
            cornerRadius = radius
        )
        drawRoundRect(
            color = trackBg,
            topLeft = Offset(0f, barH + 4.dp.toPx()),
            size = Size(size.width, barH),
            cornerRadius = radius
        )

        // RMS fills
        val wRmsL = (rmsL.coerceIn(0f, 1f) * size.width)
        val wRmsR = (rmsR.coerceIn(0f, 1f) * size.width)
        if (wRmsL > 0f) {
            drawRoundRect(
                brush = meterBrush,
                topLeft = Offset(0f, 0f),
                size = Size(wRmsL, barH),
                cornerRadius = radius,
                alpha = 0.9f
            )
        }
        if (wRmsR > 0f) {
            drawRoundRect(
                brush = meterBrush,
                topLeft = Offset(0f, barH + 4.dp.toPx()),
                size = Size(wRmsR, barH),
                cornerRadius = radius,
                alpha = 0.9f
            )
        }

        // Peak hold markers
        val peakLX = (peakL.coerceIn(0f, 1f) * (size.width - 2.dp.toPx()))
        val peakRX = (peakR.coerceIn(0f, 1f) * (size.width - 2.dp.toPx()))
        if (peakL > 0.02f) {
            drawRect(
                color = if (peakL > 0.88f) danger else peakColor,
                topLeft = Offset(peakLX, 0f),
                size = Size(2.dp.toPx(), barH)
            )
        }
        if (peakR > 0.02f) {
            drawRect(
                color = if (peakR > 0.88f) danger else peakColor,
                topLeft = Offset(peakRX, barH + 4.dp.toPx()),
                size = Size(2.dp.toPx(), barH)
            )
        }
    }
}
