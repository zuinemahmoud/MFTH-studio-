package com.example.pulseforge.ui.live

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Piano
import androidx.compose.material.icons.filled.SlowMotionVideo
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.pulseforge.audio.AudioTelemetrySnapshot
import com.example.pulseforge.model.ChannelData
import com.example.pulseforge.model.PulseForgeProject
import com.example.ui.theme.ConsoleSlate
import com.example.ui.theme.CyberAmber
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.NeonCoral
import com.example.ui.theme.NeonMint
import com.example.ui.theme.RackBorder
import com.example.ui.theme.RackBorderSubtle
import com.example.ui.theme.RackSurface
import com.example.ui.theme.RackSurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VoidBlack

private data class LiveScene(val id: String, val label: String, val activeChannels: Set<String>)

@Composable
fun LiveScreen(
    project: PulseForgeProject,
    telemetry: AudioTelemetrySnapshot,
    midiConnectedName: String?,
    onAuditionChannel: (ChannelData) -> Unit,
    onToggleMute: (String) -> Unit,
    onApplySceneMutes: (Set<String>) -> Unit,
    onSetStutter: (Boolean, Float) -> Unit,
    onSetTapeStop: (Boolean) -> Unit,
    onSetXyFilter: (enabled: Boolean, x: Float, y: Float, mode: Int) -> Unit,
    onTriggerAiVariation: () -> Unit,
    onOpenMidiDialog: () -> Unit,
    modifier: Modifier = Modifier
) {
    val allIds = remember(project.channels) { project.channels.map { it.id }.toSet() }
    val scenes = remember(allIds) {
        listOf(
            LiveScene("intro", "INTRO", setOf("chat", "rim", "ohat")),
            LiveScene("verse", "COUPLET", setOf("kick", "chat", "rim", "snare")),
            LiveScene("break", "BREAK", setOf("clap", "ohat", "rim")),
            LiveScene("drop", "DROP FULL", allIds)
        )
    }

    var activeSceneId by remember { mutableStateOf("drop") }
    var quantizeLabel by remember { mutableStateOf("1 mes") }
    var stutterOn by remember { mutableStateOf(false) }
    var stutterDiv by remember { mutableFloatStateOf(0.25f) } // 1/16
    var tapeStopOn by remember { mutableStateOf(false) }
    var xyEnabled by remember { mutableStateOf(false) }
    var xyX by remember { mutableFloatStateOf(0.75f) }
    var xyY by remember { mutableFloatStateOf(0.32f) }
    var xyMode by remember { mutableIntStateOf(0) } // 0=LP, 1=HP, 2=BP

    Row(
        modifier = modifier
            .fillMaxSize()
            .padding(8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // LEFT: Scene × Track Matrix + Live Performance FX + Quick Pads
        Column(
            modifier = Modifier
                .weight(1.35f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(10.dp))
                .background(ConsoleSlate)
                .border(1.dp, RackBorder, RoundedCornerShape(10.dp))
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Live toolbar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "MODE LIVE",
                    style = MaterialTheme.typography.labelLarge.copy(
                        color = CyberAmber,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp
                    )
                )
                listOf("1 mes", "1/2", "1/4").forEach { q ->
                    val sel = quantizeLabel == q
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .height(32.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (sel) ElectricCyan.copy(alpha = 0.2f) else RackSurface)
                            .border(1.dp, if (sel) ElectricCyan else RackBorderSubtle, RoundedCornerShape(6.dp))
                            .clickable { quantizeLabel = q }
                            .padding(horizontal = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(q, style = MaterialTheme.typography.labelSmall.copy(color = if (sel) ElectricCyan else TextSecondary, fontFamily = JetBrainsMonoFontFamily, fontSize = 10.sp))
                    }
                }
                Spacer(Modifier.weight(1f))
                // MIDI Controller Status pill
                Row(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .height(36.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(if (midiConnectedName != null) NeonMint.copy(alpha = 0.18f) else RackSurface)
                        .border(1.dp, if (midiConnectedName != null) NeonMint else RackBorder, RoundedCornerShape(7.dp))
                        .clickable(onClick = onOpenMidiDialog)
                        .padding(horizontal = 8.dp)
                        .testTag("live_midi_button"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(Icons.Filled.Piano, contentDescription = "Contrôleur MIDI", tint = if (midiConnectedName != null) NeonMint else TextSecondary, modifier = Modifier.size(14.dp))
                    Text(
                        text = midiConnectedName ?: "MIDI",
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = if (midiConnectedName != null) NeonMint else TextSecondary,
                            fontWeight = FontWeight.Bold
                        ),
                        maxLines = 1
                    )
                }
                // Background AI variation button (never stops audio)
                Row(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .height(36.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(ElectricCyan.copy(alpha = 0.16f))
                        .border(1.dp, ElectricCyan, RoundedCornerShape(7.dp))
                        .clickable(onClick = onTriggerAiVariation)
                        .padding(horizontal = 8.dp)
                        .testTag("live_ai_variation_button"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(Icons.Filled.AutoAwesome, contentDescription = "Variation IA", tint = ElectricCyan, modifier = Modifier.size(14.dp))
                    Text("Variation IA", style = MaterialTheme.typography.labelSmall.copy(color = ElectricCyan, fontWeight = FontWeight.Bold))
                }
            }

            // Scenes × Tracks matrix
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                scenes.forEach { scene ->
                    val isCurrent = activeSceneId == scene.id
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .width(102.dp)
                                .minimumInteractiveComponentSize()
                                .height(48.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (isCurrent) CyberAmber.copy(alpha = 0.25f) else RackSurface)
                                .border(1.5.dp, if (isCurrent) CyberAmber else RackBorderSubtle, RoundedCornerShape(8.dp))
                                .clickable {
                                    activeSceneId = scene.id
                                    onApplySceneMutes(scene.activeChannels)
                                }
                                .padding(horizontal = 8.dp)
                                .testTag("live_scene_${scene.id}"),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            Text(
                                text = scene.label,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    color = if (isCurrent) CyberAmber else TextPrimary,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = JetBrainsMonoFontFamily
                                )
                            )
                        }

                        project.channels.forEach { ch ->
                            val included = ch.id in scene.activeChannels
                            val livePlaying = included && !ch.muted && telemetry.isPlaying
                            val accent = Color(ch.colorHex)
                            Box(
                                modifier = Modifier
                                    .width(56.dp)
                                    .minimumInteractiveComponentSize()
                                    .height(48.dp)
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(
                                        when {
                                            isCurrent && livePlaying -> accent.copy(alpha = 0.34f)
                                            included -> accent.copy(alpha = 0.14f)
                                            else -> VoidBlack
                                        }
                                    )
                                    .border(
                                        1.dp,
                                        when {
                                            isCurrent && included -> accent
                                            included -> accent.copy(alpha = 0.45f)
                                            else -> RackBorderSubtle
                                        },
                                        RoundedCornerShape(7.dp)
                                    )
                                    .clickable {
                                        if (isCurrent) onToggleMute(ch.id)
                                        else {
                                            activeSceneId = scene.id
                                            onApplySceneMutes(scene.activeChannels)
                                        }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = ch.drumType.shortLabel,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = if (included && (!isCurrent || !ch.muted)) accent else TextMuted,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 10.sp
                                    )
                                )
                            }
                        }
                    }
                }
            }

            // Live finger-drumming pads row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                project.channels.take(6).forEach { ch ->
                    val accent = Color(ch.colorHex)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .height(54.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .background(
                                Brush.verticalGradient(
                                    listOf(accent.copy(alpha = 0.25f), RackSurfaceElevated)
                                )
                            )
                            .border(1.5.dp, accent.copy(alpha = 0.8f), RoundedCornerShape(9.dp))
                            .clickable { onAuditionChannel(ch) }
                            .testTag("live_pad_${ch.id}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = ch.drumType.shortLabel,
                            style = MaterialTheme.typography.labelLarge.copy(
                                color = accent,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold
                            )
                        )
                    }
                }
            }
        }

        // RIGHT: Assignable XY Filter Pad + Stutter + Tape-Stop
        Column(
            modifier = Modifier
                .weight(0.9f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(10.dp))
                .background(ConsoleSlate)
                .border(1.dp, RackBorder, RoundedCornerShape(10.dp))
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "PAD XY FILTRE",
                    style = MaterialTheme.typography.labelSmall.copy(color = ElectricCyan, fontWeight = FontWeight.Bold)
                )
                Spacer(Modifier.weight(1f))
                listOf("LP", "HP", "BP").forEachIndexed { idx, label ->
                    val sel = xyMode == idx
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .height(30.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(if (sel) ElectricCyan.copy(alpha = 0.22f) else RackSurface)
                            .border(1.dp, if (sel) ElectricCyan else RackBorderSubtle, RoundedCornerShape(5.dp))
                            .clickable {
                                xyMode = idx
                                if (xyEnabled) onSetXyFilter(true, xyX, xyY, idx)
                            }
                            .padding(horizontal = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(label, style = MaterialTheme.typography.labelSmall.copy(color = if (sel) ElectricCyan else TextSecondary, fontWeight = FontWeight.Bold))
                    }
                }
            }

            // Interactive XY Surface
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(VoidBlack)
                    .border(1.5.dp, if (xyEnabled) ElectricCyan else RackBorder, RoundedCornerShape(10.dp))
                    .pointerInput(xyMode) {
                        detectTapGestures { pos ->
                            val x = (pos.x / size.width).coerceIn(0f, 1f)
                            val y = (1f - pos.y / size.height).coerceIn(0f, 0.88f)
                            xyX = x; xyY = y; xyEnabled = !xyEnabled
                            onSetXyFilter(xyEnabled, x, y, xyMode)
                        }
                    }
                    .pointerInput(xyMode) {
                        detectDragGestures(
                            onDragStart = { start ->
                                val x = (start.x / size.width).coerceIn(0f, 1f)
                                val y = (1f - start.y / size.height).coerceIn(0f, 0.88f)
                                xyX = x; xyY = y; xyEnabled = true
                                onSetXyFilter(true, x, y, xyMode)
                            },
                            onDrag = { change, _ ->
                                change.consume()
                                val x = (change.position.x / size.width).coerceIn(0f, 1f)
                                val y = (1f - change.position.y / size.height).coerceIn(0f, 0.88f)
                                xyX = x; xyY = y; xyEnabled = true
                                onSetXyFilter(true, x, y, xyMode)
                            },
                            onDragEnd = {
                                xyEnabled = false
                                onSetXyFilter(false, xyX, xyY, xyMode)
                            },
                            onDragCancel = {
                                xyEnabled = false
                                onSetXyFilter(false, xyX, xyY, xyMode)
                            }
                        )
                    }
                    .testTag("live_xy_pad")
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height
                    for (i in 1..3) {
                        drawLine(RackBorderSubtle, Offset(w * i / 4f, 0f), Offset(w * i / 4f, h), 1f)
                        drawLine(RackBorderSubtle, Offset(0f, h * i / 4f), Offset(w, h * i / 4f), 1f)
                    }
                    val cx = xyX * w
                    val cy = (1f - (xyY / 0.88f).coerceIn(0f, 1f)) * h
                    drawLine(ElectricCyan.copy(alpha = if (xyEnabled) 0.7f else 0.25f), Offset(cx, 0f), Offset(cx, h), 1.5f)
                    drawLine(CyberAmber.copy(alpha = if (xyEnabled) 0.7f else 0.25f), Offset(0f, cy), Offset(w, cy), 1.5f)
                    drawCircle(
                        color = if (xyEnabled) ElectricCyan else TextMuted,
                        radius = if (xyEnabled) 14f else 9f,
                        center = Offset(cx, cy)
                    )
                }
                Text(
                    text = if (xyEnabled) "ACTIF · Fréq ${(xyX * 100).toInt()}% / Rés ${(xyY * 100).toInt()}%" else "Glissez pour balayer le filtre",
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = if (xyEnabled) ElectricCyan else TextMuted,
                        fontSize = 10.sp
                    ),
                    modifier = Modifier.align(Alignment.BottomCenter).padding(6.dp)
                )
            }

            // Stutter & Tape-Stop Controls
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("1/8" to 0.5f, "1/16" to 0.25f, "1/32" to 0.125f).forEach { (label, div) ->
                    val sel = stutterDiv == div
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .height(34.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (sel) CyberAmber.copy(alpha = 0.2f) else RackSurface)
                            .border(1.dp, if (sel) CyberAmber else RackBorderSubtle, RoundedCornerShape(6.dp))
                            .clickable {
                                stutterDiv = div
                                if (stutterOn) onSetStutter(true, div)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(label, style = MaterialTheme.typography.labelSmall.copy(color = if (sel) CyberAmber else TextSecondary, fontFamily = JetBrainsMonoFontFamily))
                    }
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .height(50.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (stutterOn) CyberAmber else RackSurfaceElevated)
                        .border(1.5.dp, CyberAmber, RoundedCornerShape(9.dp))
                        .clickable {
                            stutterOn = !stutterOn
                            onSetStutter(stutterOn, stutterDiv)
                        }
                        .testTag("live_stutter_button"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(Icons.Filled.Bolt, contentDescription = "Stutter", tint = if (stutterOn) VoidBlack else CyberAmber, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("STUTTER", style = MaterialTheme.typography.labelMedium.copy(color = if (stutterOn) VoidBlack else CyberAmber, fontWeight = FontWeight.Bold))
                }

                Row(
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .height(50.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (tapeStopOn) NeonCoral else RackSurfaceElevated)
                        .border(1.5.dp, NeonCoral, RoundedCornerShape(9.dp))
                        .clickable {
                            tapeStopOn = !tapeStopOn
                            onSetTapeStop(tapeStopOn)
                        }
                        .testTag("live_tapestop_button"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(Icons.Filled.SlowMotionVideo, contentDescription = "Tape-Stop", tint = if (tapeStopOn) VoidBlack else NeonCoral, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("TAPE-STOP", style = MaterialTheme.typography.labelMedium.copy(color = if (tapeStopOn) VoidBlack else NeonCoral, fontWeight = FontWeight.Bold))
                }
            }
        }
    }
}
