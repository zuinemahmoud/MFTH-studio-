package com.example.pulseforge.ui.live

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.pulseforge.audio.AudioTelemetrySnapshot
import com.example.pulseforge.model.ChannelData
import com.example.pulseforge.model.PulseForgeProject
import com.example.ui.theme.LocalStudioPalette
import kotlin.math.floor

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
    onEnableStableBuffer: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val palette = LocalStudioPalette.current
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
    var pendingSceneId by remember { mutableStateOf<String?>(null) }
    var queuedBoundaryIndex by remember { mutableLongStateOf(-1L) }
    var quantizeLabel by remember { mutableStateOf("1 mes") }
    var stutterOn by remember { mutableStateOf(false) }
    var stutterDiv by remember { mutableFloatStateOf(0.25f) }
    var tapeStopOn by remember { mutableStateOf(false) }
    var xyEnabled by remember { mutableStateOf(false) }
    var xyLatch by remember { mutableStateOf(false) }
    var xyX by remember { mutableFloatStateOf(0.75f) }
    var xyY by remember { mutableFloatStateOf(0.32f) }
    var xyMode by remember { mutableIntStateOf(0) }
    var portraitShowFx by remember { mutableStateOf(false) }

    val quantizeTicks = when (quantizeLabel) {
        "1/4" -> 96.0
        "1/2" -> 192.0
        else -> 384.0
    }
    val currentBoundaryIndex = floor(telemetry.currentTick / quantizeTicks).toLong()
    val beatPhase = ((telemetry.currentTick % quantizeTicks) / quantizeTicks).toFloat().coerceIn(0f, 1f)

    LaunchedEffect(telemetry.isPlaying, currentBoundaryIndex, pendingSceneId) {
        val targetId = pendingSceneId ?: return@LaunchedEffect
        val scene = scenes.firstOrNull { it.id == targetId } ?: run {
            pendingSceneId = null
            return@LaunchedEffect
        }
        if (!telemetry.isPlaying || (queuedBoundaryIndex >= 0 && currentBoundaryIndex != queuedBoundaryIndex)) {
            activeSceneId = scene.id
            pendingSceneId = null
            queuedBoundaryIndex = -1L
            onApplySceneMutes(scene.activeChannels)
        }
    }

    val requestScene: (LiveScene) -> Unit = { scene ->
        if (!telemetry.isPlaying) {
            activeSceneId = scene.id
            pendingSceneId = null
            queuedBoundaryIndex = -1L
            onApplySceneMutes(scene.activeChannels)
        } else if (scene.id == activeSceneId) {
            pendingSceneId = null
            queuedBoundaryIndex = -1L
        } else {
            pendingSceneId = scene.id
            queuedBoundaryIndex = currentBoundaryIndex
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .padding(8.dp)
    ) {
        val isWide = maxWidth >= 600.dp
        if (isWide) {
            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LiveScenesPane(
                    project = project,
                    telemetry = telemetry,
                    midiConnectedName = midiConnectedName,
                    scenes = scenes,
                    activeSceneId = activeSceneId,
                    pendingSceneId = pendingSceneId,
                    quantizeLabel = quantizeLabel,
                    beatPhase = beatPhase,
                    onSelectQuantize = { quantizeLabel = it },
                    onRequestScene = requestScene,
                    onToggleMute = onToggleMute,
                    onAuditionChannel = onAuditionChannel,
                    onTriggerAiVariation = onTriggerAiVariation,
                    onOpenMidiDialog = onOpenMidiDialog,
                    onEnableStableBuffer = onEnableStableBuffer,
                    modifier = Modifier.weight(1.35f).fillMaxHeight()
                )
                LiveFxPane(
                    xyEnabled = xyEnabled,
                    xyLatch = xyLatch,
                    xyX = xyX,
                    xyY = xyY,
                    xyMode = xyMode,
                    stutterOn = stutterOn,
                    stutterDiv = stutterDiv,
                    tapeStopOn = tapeStopOn,
                    onSelectXyMode = { idx ->
                        xyMode = idx
                        if (xyEnabled) onSetXyFilter(true, xyX, xyY, idx)
                    },
                    onToggleXyLatch = { xyLatch = !xyLatch },
                    onResetXy = {
                        xyX = 0.75f
                        xyY = 0.32f
                        xyEnabled = false
                        onSetXyFilter(false, xyX, xyY, xyMode)
                    },
                    onUpdateXy = { en, x, y ->
                        xyX = x; xyY = y; xyEnabled = en
                        onSetXyFilter(en, x, y, xyMode)
                    },
                    onSelectStutterDiv = { div ->
                        stutterDiv = div
                        if (stutterOn) onSetStutter(true, div)
                    },
                    onToggleStutter = {
                        stutterOn = !stutterOn
                        onSetStutter(stutterOn, stutterDiv)
                    },
                    onToggleTapeStop = {
                        tapeStopOn = !tapeStopOn
                        onSetTapeStop(tapeStopOn)
                    },
                    modifier = Modifier.weight(0.95f).fillMaxHeight()
                )
            }
        } else {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(false to "Scènes & Pads", true to "FX XY & Stutter").forEach { (fxTab, label) ->
                        val selected = portraitShowFx == fxTab
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(if (selected) palette.primary.copy(alpha = 0.2f) else palette.surface)
                                .border(1.dp, if (selected) palette.primary else palette.border, RoundedCornerShape(9.dp))
                                .clickable { portraitShowFx = fxTab }
                                .testTag(if (fxTab) "live_portrait_tab_fx" else "live_portrait_tab_scenes"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    color = if (selected) palette.primary else palette.textSecondary,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                        }
                    }
                }
                if (portraitShowFx) {
                    LiveFxPane(
                        xyEnabled = xyEnabled,
                        xyLatch = xyLatch,
                        xyX = xyX,
                        xyY = xyY,
                        xyMode = xyMode,
                        stutterOn = stutterOn,
                        stutterDiv = stutterDiv,
                        tapeStopOn = tapeStopOn,
                        onSelectXyMode = { idx ->
                            xyMode = idx
                            if (xyEnabled) onSetXyFilter(true, xyX, xyY, idx)
                        },
                        onToggleXyLatch = { xyLatch = !xyLatch },
                        onResetXy = {
                            xyX = 0.75f
                            xyY = 0.32f
                            xyEnabled = false
                            onSetXyFilter(false, xyX, xyY, xyMode)
                        },
                        onUpdateXy = { en, x, y ->
                            xyX = x; xyY = y; xyEnabled = en
                            onSetXyFilter(en, x, y, xyMode)
                        },
                        onSelectStutterDiv = { div ->
                            stutterDiv = div
                            if (stutterOn) onSetStutter(true, div)
                        },
                        onToggleStutter = {
                            stutterOn = !stutterOn
                            onSetStutter(stutterOn, stutterDiv)
                        },
                        onToggleTapeStop = {
                            tapeStopOn = !tapeStopOn
                            onSetTapeStop(tapeStopOn)
                        },
                        modifier = Modifier.fillMaxWidth().weight(1f)
                    )
                } else {
                    LiveScenesPane(
                        project = project,
                        telemetry = telemetry,
                        midiConnectedName = midiConnectedName,
                        scenes = scenes,
                        activeSceneId = activeSceneId,
                        pendingSceneId = pendingSceneId,
                        quantizeLabel = quantizeLabel,
                        beatPhase = beatPhase,
                        onSelectQuantize = { quantizeLabel = it },
                        onRequestScene = requestScene,
                        onToggleMute = onToggleMute,
                        onAuditionChannel = onAuditionChannel,
                        onTriggerAiVariation = onTriggerAiVariation,
                        onOpenMidiDialog = onOpenMidiDialog,
                        onEnableStableBuffer = onEnableStableBuffer,
                        modifier = Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState())
                    )
                }
            }
        }
    }
}
