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
import com.example.ui.theme.ConsoleSlate
import com.example.ui.theme.CyberAmber
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.NeonCoral
import com.example.ui.theme.NeonMint
import com.example.ui.theme.RackBorder
import com.example.ui.theme.RackSurface
import com.example.ui.theme.RackSurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VoidBlack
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
    modifier: Modifier = Modifier
) {
    val playBg by animateColorAsState(
        targetValue = if (telemetry.isPlaying) CyberAmber else RackSurfaceElevated,
        label = "play_bg"
    )
    val playTint by animateColorAsState(
        targetValue = if (telemetry.isPlaying) VoidBlack else CyberAmber,
        label = "play_tint"
    )
    val metroBg by animateColorAsState(
        targetValue = if (metronomeEnabled) ElectricCyan.copy(alpha = 0.2f) else RackSurface,
        label = "metro_bg"
    )

    val scrollState = rememberScrollState()

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = ConsoleSlate,
        tonalElevation = 4.dp
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(scrollState)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Brand + Project button
                Row(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .height(48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(RackSurface)
                        .border(1.dp, RackBorder, RoundedCornerShape(10.dp))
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
                                Brush.linearGradient(listOf(ElectricCyan, CyberAmber))
                            )
                    )
                    Column(verticalArrangement = Arrangement.Center) {
                        Text(
                            text = "PULSEFORGE",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                color = ElectricCyan,
                                letterSpacing = 1.2.sp
                            ),
                            maxLines = 1
                        )
                        Text(
                            text = projectName,
                            style = MaterialTheme.typography.titleSmall.copy(
                                color = TextPrimary,
                                fontSize = 12.sp
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Icon(
                        imageVector = Icons.Filled.FolderOpen,
                        contentDescription = stringResource(R.string.menu_project_desc),
                        tint = TextSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                }

                // Transport buttons: Play, Stop, Record (Phase 2 notice), Metronome
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(VoidBlack.copy(alpha = 0.6f))
                        .border(1.dp, RackBorder, RoundedCornerShape(10.dp))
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
                                color = if (telemetry.isPlaying) CyberAmber else CyberAmber.copy(alpha = 0.45f),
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
                            tint = TextPrimary,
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
                            tint = NeonCoral.copy(alpha = 0.45f),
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
                                if (metronomeEnabled) ElectricCyan else Color.Transparent,
                                RoundedCornerShape(8.dp)
                            )
                            .clickable(onClick = onToggleMetronome)
                            .testTag("metronome_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Timer,
                            contentDescription = stringResource(R.string.transport_metronome),
                            tint = if (metronomeEnabled) ElectricCyan else TextSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                // Position Clock Display (Sample-accurate 96 PPQ)
                Column(
                    modifier = Modifier
                        .height(48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(VoidBlack)
                        .border(1.dp, ElectricCyan.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 12.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "BAR · BEAT · TICK",
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = TextMuted,
                            fontSize = 8.sp,
                            letterSpacing = 0.8.sp
                        )
                    )
                    Text(
                        text = SampleClock.formatPosition(telemetry.currentTick),
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            color = ElectricCyan,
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
                        .background(RackSurface)
                        .border(1.dp, RackBorder, RoundedCornerShape(10.dp)),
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
                            tint = TextPrimary,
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
                                color = CyberAmber,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold
                            )
                        )
                        Text(
                            text = "BPM · TAP",
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = TextMuted,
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
                            tint = TextPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                // Undo / Redo (fully live via CommandManager)
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(RackSurface)
                        .border(1.dp, RackBorder, RoundedCornerShape(10.dp)),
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
                            tint = if (canUndo) TextPrimary else TextMuted.copy(alpha = 0.4f),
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
                            tint = if (canRedo) TextPrimary else TextMuted.copy(alpha = 0.4f),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                // Stereo VU Meter + Diagnostic button
                Row(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .height(48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(VoidBlack)
                        .border(
                            1.dp,
                            if (telemetry.underrunCount == 0) RackBorder else NeonCoral.copy(alpha = 0.7f),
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
                                    .background(if (telemetry.underrunCount == 0) NeonMint else NeonCoral)
                            )
                            Text(
                                text = "${telemetry.cpuLoadPercent.roundToInt()}%",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = TextPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                        }
                        Text(
                            text = "${telemetry.estimatedLatencyMs.roundToInt()}ms",
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = TextMuted,
                                fontSize = 9.sp
                            )
                        )
                    }
                    Icon(
                        imageVector = Icons.Filled.GraphicEq,
                        contentDescription = stringResource(R.string.transport_diag),
                        tint = ElectricCyan,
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
                                ElectricCyan.copy(alpha = 0.55f),
                                RackBorder,
                                CyberAmber.copy(alpha = 0.45f)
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
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val barH = (size.height - 4.dp.toPx()) / 2f
        val radius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
        val meterBrush = Brush.horizontalGradient(
            0.0f to ElectricCyan,
            0.68f to CyberAmber,
            1.0f to NeonCoral
        )

        // Track backgrounds
        drawRoundRect(
            color = Color(0xFF1A2438),
            topLeft = Offset(0f, 0f),
            size = Size(size.width, barH),
            cornerRadius = radius
        )
        drawRoundRect(
            color = Color(0xFF1A2438),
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
                color = if (peakL > 0.88f) NeonCoral else TextPrimary,
                topLeft = Offset(peakLX, 0f),
                size = Size(2.dp.toPx(), barH)
            )
        }
        if (peakR > 0.02f) {
            drawRect(
                color = if (peakR > 0.88f) NeonCoral else TextPrimary,
                topLeft = Offset(peakRX, barH + 4.dp.toPx()),
                size = Size(2.dp.toPx(), barH)
            )
        }
    }
}
