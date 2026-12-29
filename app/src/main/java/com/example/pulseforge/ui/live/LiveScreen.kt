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
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BluetoothAudio
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Piano
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SlowMotionVideo
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.pulseforge.audio.AudioTelemetrySnapshot
import com.example.pulseforge.model.ChannelData
import com.example.pulseforge.model.PulseForgeProject
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalStudioPalette
import java.util.Locale
import kotlin.math.floor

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
    var stutterDiv by remember { mutableFloatStateOf(0.25f) } // 1/16
    var tapeStopOn by remember { mutableStateOf(false) }
    var xyEnabled by remember { mutableStateOf(false) }
    var xyLatch by remember { mutableStateOf(false) }
    var xyX by remember { mutableFloatStateOf(0.75f) }
    var xyY by remember { mutableFloatStateOf(0.32f) }
    var xyMode by remember { mutableIntStateOf(0) } // 0=LP, 1=HP, 2=BP
    var portraitShowFx by remember { mutableStateOf(false) }

    // Quantized scene transition synced to 96 PPQ beat grid when playing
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

    val scenePane: @Composable (Modifier) -> Unit = { paneModifier ->
        Column(
            modifier = paneModifier
                .clip(RoundedCornerShape(10.dp))
                .background(palette.console)
                .border(1.dp, palette.border, RoundedCornerShape(10.dp))
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Live toolbar (scroll-safe for compact widths)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "MODE LIVE",
                    style = MaterialTheme.typography.labelLarge.copy(
                        color = palette.secondary,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp
                    ),
                    modifier = Modifier.semantics { heading() }
                )
                listOf("1 mes", "1/2", "1/4").forEach { q ->
                    val sel = quantizeLabel == q
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .height(48.dp)
                            .padding(vertical = 8.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (sel) palette.primary.copy(alpha = 0.2f) else palette.surface)
                            .border(1.dp, if (sel) palette.primary else palette.borderSubtle, RoundedCornerShape(6.dp))
                            .clickable { quantizeLabel = q }
                            .semantics {
                                stateDescription = if (sel) "Quantification active" else "Inactif"
                                contentDescription = "Quantifier transitions de scène à $q"
                            }
                            .padding(horizontal = 9.dp)
                            .testTag("live_quantize_$q"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = q,
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = if (sel) palette.primary else palette.textSecondary,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.sp
                            )
                        )
                    }
                }
                // MIDI Controller Status pill
                Row(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .height(48.dp)
                        .padding(vertical = 6.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(if (midiConnectedName != null) palette.positive.copy(alpha = 0.18f) else palette.surface)
                        .border(1.dp, if (midiConnectedName != null) palette.positive else palette.border, RoundedCornerShape(7.dp))
                        .clickable(onClick = onOpenMidiDialog)
                        .padding(horizontal = 9.dp)
                        .testTag("live_midi_button"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        Icons.Filled.Piano,
                        contentDescription = "Ouvrir contrôleur MIDI et MIDI Learn",
                        tint = if (midiConnectedName != null) palette.positive else palette.textSecondary,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = midiConnectedName ?: "MIDI",
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = if (midiConnectedName != null) palette.positive else palette.textSecondary,
                            fontWeight = FontWeight.Bold
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                // Background AI variation button (never stops audio)
                Row(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .height(48.dp)
                        .padding(vertical = 6.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(palette.primary.copy(alpha = 0.16f))
                        .border(1.dp, palette.primary, RoundedCornerShape(7.dp))
                        .clickable(onClick = onTriggerAiVariation)
                        .padding(horizontal = 9.dp)
                        .testTag("live_ai_variation_button"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        Icons.Filled.AutoAwesome,
                        contentDescription = "Lancer variation IA en arrière-plan",
                        tint = palette.primary,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        "Variation IA",
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = palette.primary,
                            fontWeight = FontWeight.Bold
                        )
                    )
                }
            }

            // Bluetooth latency & buffer stability guardrail strip
            val needsGuardrail = telemetry.isBluetoothOutput && !telemetry.stableBufferMode || telemetry.underrunCount > 0
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(
                        when {
                            telemetry.underrunCount > 0 -> palette.danger.copy(alpha = 0.15f)
                            telemetry.isBluetoothOutput -> palette.secondary.copy(alpha = 0.14f)
                            else -> palette.surface
                        }
                    )
                    .border(
                        1.dp,
                        when {
                            telemetry.underrunCount > 0 -> palette.danger.copy(alpha = 0.65f)
                            telemetry.isBluetoothOutput -> palette.secondary.copy(alpha = 0.55f)
                            else -> palette.borderSubtle
                        },
                        RoundedCornerShape(8.dp)
                    )
                    .padding(horizontal = 10.dp, vertical = 5.dp)
                    .testTag("live_audio_guardrail_bar"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = if (telemetry.isBluetoothOutput) Icons.Filled.BluetoothAudio else Icons.Filled.GraphicEq,
                    contentDescription = if (telemetry.isBluetoothOutput) "Sortie audio Bluetooth" else "Sortie audio locale",
                    tint = when {
                        telemetry.underrunCount > 0 -> palette.danger
                        telemetry.isBluetoothOutput -> palette.secondary
                        else -> palette.positive
                    },
                    modifier = Modifier.size(16.dp)
                )
                val latLabel = String.format(Locale.US, "%.1f ms", telemetry.estimatedLatencyMs)
                val bufLabel = if (telemetry.stableBufferMode) "Stable" else "Basse latence"
                Text(
                    text = buildString {
                        append(if (telemetry.isBluetoothOutput) "BT · " else "Audio · ")
                        append("$latLabel · $bufLabel")
                        if (telemetry.underrunCount > 0) append(" · ${telemetry.underrunCount} coupure(s)")
                    },
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = palette.textPrimary,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (needsGuardrail && !telemetry.stableBufferMode) {
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(6.dp))
                            .background(palette.secondary)
                            .clickable(onClick = onEnableStableBuffer)
                            .padding(horizontal = 9.dp, vertical = 5.dp)
                            .testTag("live_enable_stable_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Activer Stable",
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = palette.background,
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.sp
                            )
                        )
                    }
                }
            }

            // Beat phase progress bar for queued scene transitions
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(palette.surfaceElevated)
            ) {
                if (telemetry.isPlaying) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawRect(
                            color = if (pendingSceneId != null) palette.secondary else palette.primary,
                            size = Size(size.width * beatPhase, size.height)
                        )
                    }
                }
            }

            // Scenes × Tracks matrix
            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                scenes.forEach { scene ->
                    val isCurrent = activeSceneId == scene.id
                    val isQueued = pendingSceneId == scene.id
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .width(114.dp)
                                .minimumInteractiveComponentSize()
                                .height(48.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    when {
                                        isCurrent -> palette.secondary.copy(alpha = 0.24f)
                                        isQueued -> palette.primary.copy(alpha = 0.22f)
                                        else -> palette.surface
                                    }
                                )
                                .border(
                                    1.5.dp,
                                    when {
                                        isCurrent -> palette.secondary
                                        isQueued -> palette.primary
                                        else -> palette.borderSubtle
                                    },
                                    RoundedCornerShape(8.dp)
                                )
                                .clickable { requestScene(scene) }
                                .semantics {
                                    stateDescription = when {
                                        isCurrent -> "Scène active"
                                        isQueued -> "En attente sur $quantizeLabel"
                                        else -> "Inactive"
                                    }
                                }
                                .padding(horizontal = 8.dp)
                                .testTag("live_scene_${scene.id}"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = scene.label,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    color = when {
                                        isCurrent -> palette.secondary
                                        isQueued -> palette.primary
                                        else -> palette.textPrimary
                                    },
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = JetBrainsMonoFontFamily
                                ),
                                maxLines = 1
                            )
                            if (isQueued) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(palette.primary)
                                )
                            }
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
                                            else -> palette.background
                                        }
                                    )
                                    .border(
                                        1.dp,
                                        when {
                                            isCurrent && included -> accent
                                            included -> accent.copy(alpha = 0.45f)
                                            else -> palette.borderSubtle
                                        },
                                        RoundedCornerShape(7.dp)
                                    )
                                    .clickable {
                                        if (isCurrent) onToggleMute(ch.id) else requestScene(scene)
                                    }
                                    .semantics {
                                        contentDescription = "${ch.name} dans ${scene.label}"
                                        stateDescription = if (included && (!isCurrent || !ch.muted)) "Actif" else "Coupé"
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = ch.drumType.shortLabel,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = if (included && (!isCurrent || !ch.muted)) {
                                            if (palette.isLight) palette.textPrimary else accent
                                        } else {
                                            palette.textMuted
                                        },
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
                            .height(52.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .background(
                                Brush.verticalGradient(
                                    listOf(accent.copy(alpha = 0.25f), palette.surfaceElevated)
                                )
                            )
                            .border(1.5.dp, accent.copy(alpha = 0.85f), RoundedCornerShape(9.dp))
                            .clickable { onAuditionChannel(ch) }
                            .semantics { contentDescription = "Pad live ${ch.name}" }
                            .testTag("live_pad_${ch.id}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = ch.drumType.shortLabel,
                            style = MaterialTheme.typography.labelLarge.copy(
                                color = if (palette.isLight) palette.textPrimary else accent,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold
                            )
                        )
                    }
                }
            }
        }
    }

    val fxPane: @Composable (Modifier) -> Unit = { paneModifier ->
        Column(
            modifier = paneModifier
                .clip(RoundedCornerShape(10.dp))
                .background(palette.console)
                .border(1.dp, palette.border, RoundedCornerShape(10.dp))
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text(
                    text = "PAD XY",
                    style = MaterialTheme.typography.labelSmall.copy(color = palette.primary, fontWeight = FontWeight.Bold),
                    modifier = Modifier.semantics { heading() }
                )
                listOf("LP", "HP", "BP").forEachIndexed { idx, label ->
                    val sel = xyMode == idx
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .height(48.dp)
                            .padding(vertical = 9.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(if (sel) palette.primary.copy(alpha = 0.22f) else palette.surface)
                            .border(1.dp, if (sel) palette.primary else palette.borderSubtle, RoundedCornerShape(5.dp))
                            .clickable {
                                xyMode = idx
                                if (xyEnabled) onSetXyFilter(true, xyX, xyY, idx)
                            }
                            .padding(horizontal = 8.dp)
                            .testTag("live_xy_mode_$label"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            label,
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = if (sel) palette.primary else palette.textSecondary,
                                fontWeight = FontWeight.Bold
                            )
                        )
                    }
                }
                // XY Latch toggle (keeps filter engaged after lifting finger)
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .height(48.dp)
                        .padding(vertical = 9.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(if (xyLatch) palette.secondary.copy(alpha = 0.22f) else palette.surface)
                        .border(1.dp, if (xyLatch) palette.secondary else palette.borderSubtle, RoundedCornerShape(5.dp))
                        .clickable { xyLatch = !xyLatch }
                        .semantics {
                            contentDescription = "Maintien du filtre XY"
                            stateDescription = if (xyLatch) "Activé" else "Désactivé"
                        }
                        .padding(horizontal = 7.dp)
                        .testTag("live_xy_latch_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (xyLatch) Icons.Filled.Lock else Icons.Filled.LockOpen,
                        contentDescription = null,
                        tint = if (xyLatch) palette.secondary else palette.textSecondary,
                        modifier = Modifier.size(15.dp)
                    )
                }
                // Reset XY button
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .height(48.dp)
                        .padding(vertical = 9.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(palette.surface)
                        .border(1.dp, palette.borderSubtle, RoundedCornerShape(5.dp))
                        .clickable {
                            xyX = 0.75f
                            xyY = 0.32f
                            xyEnabled = false
                            onSetXyFilter(false, xyX, xyY, xyMode)
                        }
                        .semantics { contentDescription = "Réinitialiser le pad XY" }
                        .padding(horizontal = 7.dp)
                        .testTag("live_xy_reset_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Filled.Refresh,
                        contentDescription = null,
                        tint = palette.textSecondary,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }

            // Interactive XY Surface
            val borderSubtleColor = palette.borderSubtle
            val primaryColor = palette.primary
            val secondaryColor = palette.secondary
            val mutedColor = palette.textMuted
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(palette.background)
                    .border(1.5.dp, if (xyEnabled) palette.primary else palette.border, RoundedCornerShape(10.dp))
                    .pointerInput(xyMode, xyLatch) {
                        detectTapGestures { pos ->
                            val x = (pos.x / size.width).coerceIn(0f, 1f)
                            val y = (1f - pos.y / size.height).coerceIn(0f, 0.88f)
                            xyX = x; xyY = y; xyEnabled = !xyEnabled
                            onSetXyFilter(xyEnabled, x, y, xyMode)
                        }
                    }
                    .pointerInput(xyMode, xyLatch) {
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
                                if (!xyLatch) {
                                    xyEnabled = false
                                    onSetXyFilter(false, xyX, xyY, xyMode)
                                }
                            },
                            onDragCancel = {
                                if (!xyLatch) {
                                    xyEnabled = false
                                    onSetXyFilter(false, xyX, xyY, xyMode)
                                }
                            }
                        )
                    }
                    .semantics {
                        contentDescription = "Pad XY de filtre audio"
                        stateDescription = if (xyEnabled) {
                            "Actif, fréquence ${(xyX * 100).toInt()}%, résonance ${(xyY * 100).toInt()}%"
                        } else {
                            "Inactif"
                        }
                    }
                    .testTag("live_xy_pad")
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height
                    for (i in 1..3) {
                        drawLine(borderSubtleColor, Offset(w * i / 4f, 0f), Offset(w * i / 4f, h), 1f)
                        drawLine(borderSubtleColor, Offset(0f, h * i / 4f), Offset(w, h * i / 4f), 1f)
                    }
                    val cx = xyX * w
                    val cy = (1f - (xyY / 0.88f).coerceIn(0f, 1f)) * h
                    drawLine(primaryColor.copy(alpha = if (xyEnabled) 0.7f else 0.25f), Offset(cx, 0f), Offset(cx, h), 1.5f)
                    drawLine(secondaryColor.copy(alpha = if (xyEnabled) 0.7f else 0.25f), Offset(0f, cy), Offset(w, cy), 1.5f)
                    drawCircle(
                        color = if (xyEnabled) primaryColor else mutedColor,
                        radius = if (xyEnabled) 14f else 9f,
                        center = Offset(cx, cy)
                    )
                }
                Text(
                    text = if (xyEnabled) {
                        "${if (xyLatch) "VERROU" else "ACTIF"} · Fréq ${(xyX * 100).toInt()}% / Rés ${(xyY * 100).toInt()}%"
                    } else {
                        "Glissez pour balayer le filtre"
                    },
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = if (xyEnabled) palette.primary else palette.textMuted,
                        fontSize = 10.sp,
                        fontWeight = if (xyEnabled) FontWeight.Bold else FontWeight.Normal
                    ),
                    modifier = Modifier.align(Alignment.BottomCenter).padding(6.dp)
                )
            }

            // Stutter division selector (1/4, 1/8, 1/16, 1/32)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                listOf("1/4" to 1.0f, "1/8" to 0.5f, "1/16" to 0.25f, "1/32" to 0.125f).forEach { (label, div) ->
                    val sel = stutterDiv == div
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .height(48.dp)
                            .padding(vertical = 7.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (sel) palette.secondary.copy(alpha = 0.2f) else palette.surface)
                            .border(1.dp, if (sel) palette.secondary else palette.borderSubtle, RoundedCornerShape(6.dp))
                            .clickable {
                                stutterDiv = div
                                if (stutterOn) onSetStutter(true, div)
                            }
                            .testTag("live_stutter_div_$label"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            label,
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = if (sel) palette.secondary else palette.textSecondary,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold
                            )
                        )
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
                        .background(if (stutterOn) palette.secondary else palette.surfaceElevated)
                        .border(1.5.dp, palette.secondary, RoundedCornerShape(9.dp))
                        .clickable {
                            stutterOn = !stutterOn
                            onSetStutter(stutterOn, stutterDiv)
                        }
                        .semantics {
                            stateDescription = if (stutterOn) "Actif" else "Inactif"
                        }
                        .testTag("live_stutter_button"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        Icons.Filled.Bolt,
                        contentDescription = "Stutter",
                        tint = if (stutterOn) palette.background else palette.secondary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        "STUTTER",
                        style = MaterialTheme.typography.labelMedium.copy(
                            color = if (stutterOn) palette.background else palette.secondary,
                            fontWeight = FontWeight.Bold
                        )
                    )
                }

                Row(
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .height(50.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (tapeStopOn) palette.danger else palette.surfaceElevated)
                        .border(1.5.dp, palette.danger, RoundedCornerShape(9.dp))
                        .clickable {
                            tapeStopOn = !tapeStopOn
                            onSetTapeStop(tapeStopOn)
                        }
                        .semantics {
                            stateDescription = if (tapeStopOn) "Actif" else "Inactif"
                        }
                        .testTag("live_tapestop_button"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        Icons.Filled.SlowMotionVideo,
                        contentDescription = "Tape-Stop",
                        tint = if (tapeStopOn) palette.background else palette.danger,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        "TAPE-STOP",
                        style = MaterialTheme.typography.labelMedium.copy(
                            color = if (tapeStopOn) palette.background else palette.danger,
                            fontWeight = FontWeight.Bold
                        )
                    )
                }
            }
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
                scenePane(Modifier.weight(1.35f).fillMaxHeight())
                fxPane(Modifier.weight(0.95f).fillMaxHeight())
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
                    fxPane(Modifier.fillMaxWidth().weight(1f))
                } else {
                    scenePane(
                        Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                    )
                }
            }
        }
    }
}
