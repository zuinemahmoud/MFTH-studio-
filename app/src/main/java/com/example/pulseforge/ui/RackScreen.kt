package com.example.pulseforge.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.pulseforge.model.ChannelData
import com.example.pulseforge.model.PulseForgeProject
import com.example.pulseforge.model.StepData
import com.example.ui.theme.LocalStudioPalette
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

private val CHANNEL_STRIP_WIDTH = 212.dp
private val STEP_CELL_WIDTH = 48.dp
private val STEP_CELL_GAP = 3.dp
private val STEP_CELL_HEIGHT = 50.dp

@Composable
fun RackScreen(
    project: PulseForgeProject,
    currentStep: Int,
    isPlaying: Boolean,
    onToggleStep: (channelId: String, stepIndex: Int) -> Unit,
    onLongPressStep: (channel: ChannelData, stepIndex: Int, stepData: StepData) -> Unit,
    onAuditionChannel: (ChannelData) -> Unit,
    onToggleMute: (String) -> Unit,
    onToggleSolo: (String) -> Unit,
    onVolumeChange: (String, Float) -> Unit,
    onBeginSliderEdit: () -> Unit,
    onSwingChange: (Float) -> Unit,
    onMasterVolumeChange: (Float) -> Unit,
    onStepCountChange: (Int) -> Unit,
    onClearPattern: () -> Unit,
    currentStepProvider: () -> Int = { currentStep },
    isPlayingProvider: () -> Boolean = { isPlaying },
    onOpenContextualActions: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val palette = LocalStudioPalette.current
    val pattern = project.activePattern
    val stepCount = pattern.stepCount
    val stepScrollState = rememberScrollState()
    val anySolo = remember(project.channels) { project.channels.any { it.solo } }

    val density = LocalDensity.current
    val totalMatrixWidth = remember(stepCount) {
        (STEP_CELL_WIDTH + STEP_CELL_GAP) * stepCount
    }
    val cellWidthPx = remember(density) { with(density) { STEP_CELL_WIDTH.toPx() } }
    val cellGapPx = remember(density) { with(density) { STEP_CELL_GAP.toPx() } }
    val pitchPx = cellWidthPx + cellGapPx

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isPortrait = maxWidth < 600.dp
        val isShortLandscape = maxHeight < 320.dp
        val stripWidth = if (isPortrait) 152.dp else 206.dp
        val cellHeight = if (isShortLandscape) 44.dp else STEP_CELL_HEIGHT

        Column(modifier = Modifier.fillMaxSize()) {
            // Rack Control Strip: 16/32/64 selector, bar quick jump, swing, master vol, contextual actions, clear
            RackToolbar(
                stepCount = stepCount,
                swing = project.swing,
                masterVolume = project.masterVolume,
                barCount = pattern.barsCount(),
                activeBar = (currentStepProvider() / 16) + 1,
                stepScrollState = stepScrollState,
                onStepCountChange = onStepCountChange,
                onBeginSliderEdit = onBeginSliderEdit,
                onSwingChange = onSwingChange,
                onMasterVolumeChange = onMasterVolumeChange,
                onClearPattern = onClearPattern,
                onOpenContextualActions = onOpenContextualActions
            )

            // Canvas Step Ruler Header (draw-phase playhead, zero per-step composable overhead)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.console.copy(alpha = 0.85f))
                    .border(width = 1.dp, color = palette.borderSubtle)
                    .padding(start = 8.dp, end = 8.dp, top = 3.dp, bottom = 3.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .width(stripWidth)
                        .padding(end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (isPortrait) "CANAL" else "CANAL · 60 FPS",
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = palette.primary,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.7.sp
                        )
                    )
                Text(
                    text = "$stepCount PAS",
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = palette.textMuted
                    )
                )
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(stepScrollState)
            ) {
                StepRulerCanvas(
                    stepCount = stepCount,
                    cellWidthPx = cellWidthPx,
                    pitchPx = pitchPx,
                    currentStepProvider = currentStepProvider,
                    isPlayingProvider = isPlayingProvider,
                    modifier = Modifier
                        .width(totalMatrixWidth)
                        .height(22.dp)
                )
            }
        }

        // Scrollable list of channels with single-Canvas step matrices
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentPadding = PaddingValues(start = 8.dp, end = 8.dp, top = 6.dp, bottom = 84.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(project.channels, key = { it.id }) { channel ->
                val steps = pattern.channelSteps[channel.id].orEmpty()
                val effectiveMuted = channel.muted || (anySolo && !channel.solo)
                ChannelRackRow(
                    channel = channel,
                    stepCount = stepCount,
                    steps = steps,
                    effectiveMuted = effectiveMuted,
                    totalMatrixWidth = totalMatrixWidth,
                    cellWidthPx = cellWidthPx,
                    pitchPx = pitchPx,
                    stripWidth = stripWidth,
                    cellHeight = cellHeight,
                    showInlineVolume = !isPortrait,
                    scrollState = stepScrollState,
                    currentStepProvider = currentStepProvider,
                    isPlayingProvider = isPlayingProvider,
                    onAudition = { onAuditionChannel(channel) },
                    onToggleMute = { onToggleMute(channel.id) },
                    onToggleSolo = { onToggleSolo(channel.id) },
                    onBeginSliderEdit = onBeginSliderEdit,
                    onVolumeChange = { onVolumeChange(channel.id, it) },
                    onToggleStep = { idx -> onToggleStep(channel.id, idx) },
                    onLongPressStep = { idx, stepData -> onLongPressStep(channel, idx, stepData) }
                )
            }
        }
        }
    }
}

@Composable
private fun StepRulerCanvas(
    stepCount: Int,
    cellWidthPx: Float,
    pitchPx: Float,
    currentStepProvider: () -> Int,
    isPlayingProvider: () -> Boolean,
    modifier: Modifier = Modifier
) {
    val palette = LocalStudioPalette.current
    val textMeasurer = rememberTextMeasurer()
    val beatStyle = remember(palette.textPrimary) {
        TextStyle(color = palette.textPrimary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
    }
    val barStyle = remember(palette.primary) {
        TextStyle(color = palette.primary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
    }
    val headStyle = remember(palette.background) {
        TextStyle(color = palette.background, fontSize = 10.sp, fontWeight = FontWeight.Bold)
    }
    val dotStyle = remember(palette.textMuted) {
        TextStyle(color = palette.textMuted, fontSize = 10.sp)
    }

    Canvas(modifier = modifier) {
        val activeStep = currentStepProvider()
        val playing = isPlayingProvider()
        val corner = CornerRadius(4.dp.toPx(), 4.dp.toPx())
        for (i in 0 until stepCount) {
            val isHead = playing && i == activeStep
            val isBar = i % 16 == 0
            val isBeat = i % 4 == 0
            val x = i * pitchPx
            val bg = when {
                isHead -> palette.secondary
                isBar -> palette.primary.copy(alpha = 0.25f)
                isBeat -> palette.surfaceElevated
                else -> Color.Transparent
            }
            if (bg != Color.Transparent) {
                drawRoundRect(
                    color = bg,
                    topLeft = Offset(x, 0f),
                    size = Size(cellWidthPx, size.height),
                    cornerRadius = corner
                )
            }
            val label = if (isBeat) "${(i / 4) + 1}" else "·"
            val style = when {
                isHead -> headStyle
                isBar -> barStyle
                isBeat -> beatStyle
                else -> dotStyle
            }
            val measured = textMeasurer.measure(label, style)
            drawText(
                textLayoutResult = measured,
                topLeft = Offset(
                    x + (cellWidthPx - measured.size.width) * 0.5f,
                    (size.height - measured.size.height) * 0.5f
                )
            )
        }
    }
}

@Composable
private fun RackToolbar(
    stepCount: Int,
    swing: Float,
    masterVolume: Float,
    barCount: Int,
    activeBar: Int,
    stepScrollState: androidx.compose.foundation.ScrollState,
    onStepCountChange: (Int) -> Unit,
    onBeginSliderEdit: () -> Unit,
    onSwingChange: (Float) -> Unit,
    onMasterVolumeChange: (Float) -> Unit,
    onClearPattern: () -> Unit,
    onOpenContextualActions: () -> Unit
) {
    val palette = LocalStudioPalette.current
    var swingDragging by remember { mutableStateOf(false) }
    var masterDragging by remember { mutableStateOf(false) }
    val barScrollTrigger = remember { mutableIntStateOf(-1) }
    val density = LocalDensity.current
    LaunchedEffect(barScrollTrigger.intValue) {
        val barIdx = barScrollTrigger.intValue
        if (barIdx >= 0) {
            val pxPerStep = with(density) { (STEP_CELL_WIDTH + STEP_CELL_GAP).toPx() }
            stepScrollState.animateScrollTo((barIdx * 16 * pxPerStep).roundToInt())
            barScrollTrigger.intValue = -1
        }
    }

    val toolbarScroll = rememberScrollState()

    Surface(
        color = palette.surface.copy(alpha = 0.72f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(toolbarScroll)
                .padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Badge
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(palette.primary.copy(alpha = 0.14f))
                    .border(1.dp, palette.primary.copy(alpha = 0.45f), RoundedCornerShape(6.dp))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(palette.primary)
                )
                Text(
                    text = stringResource(R.string.phase_badge_rack),
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = palette.primary,
                        fontWeight = FontWeight.Bold
                    )
                )
            }

            // Dynamic 16 / 32 / 64 step selector
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(palette.background.copy(alpha = 0.7f))
                    .border(1.dp, palette.border, RoundedCornerShape(8.dp)),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PulseForgeProject.SUPPORTED_STEP_COUNTS.forEach { count ->
                    val selected = stepCount == count
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .height(48.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(if (selected) palette.primary else Color.Transparent)
                            .clickable { onStepCountChange(count) }
                            .padding(horizontal = 12.dp)
                            .testTag("step_count_${count}_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "$count",
                            style = MaterialTheme.typography.labelMedium.copy(
                                color = if (selected) palette.background else palette.textSecondary,
                                fontWeight = FontWeight.Bold
                            )
                        )
                    }
                }
            }

            // Quick bar jump pills when pattern > 16 steps
            if (barCount > 1) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    for (b in 1..barCount) {
                        val isCurrent = b == activeBar
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .height(48.dp)
                                .padding(vertical = 8.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (isCurrent) palette.secondary.copy(alpha = 0.25f) else palette.surfaceElevated)
                                .border(
                                    1.dp,
                                    if (isCurrent) palette.secondary else palette.border,
                                    RoundedCornerShape(6.dp)
                                )
                                .clickable { barScrollTrigger.intValue = b - 1 }
                                .padding(horizontal = 10.dp)
                                .testTag("jump_bar_${b}_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "M$b",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = if (isCurrent) palette.secondary else palette.textPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                        }
                    }
                }
            }

            // Swing control
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "${stringResource(R.string.rack_swing_label).uppercase()} ${(swing * 100f).roundToInt()}%",
                    style = MaterialTheme.typography.labelSmall.copy(color = palette.secondary),
                    modifier = Modifier.width(74.dp)
                )
                Slider(
                    value = swing,
                    onValueChange = {
                        if (!swingDragging) {
                            onBeginSliderEdit()
                            swingDragging = true
                        }
                        onSwingChange(it)
                    },
                    onValueChangeFinished = { swingDragging = false },
                    valueRange = 0f..PulseForgeProject.MAX_SWING,
                    modifier = Modifier
                        .width(106.dp)
                        .testTag("swing_slider"),
                    colors = SliderDefaults.colors(
                        thumbColor = palette.secondary,
                        activeTrackColor = palette.secondary,
                        inactiveTrackColor = palette.border
                    )
                )
            }

            // Master volume control
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.VolumeUp,
                    contentDescription = "Master",
                    tint = palette.primary,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "${(masterVolume * 100f).roundToInt()}%",
                    style = MaterialTheme.typography.labelSmall.copy(color = palette.primary),
                    modifier = Modifier.width(34.dp)
                )
                Slider(
                    value = masterVolume,
                    onValueChange = {
                        if (!masterDragging) {
                            onBeginSliderEdit()
                            masterDragging = true
                        }
                        onMasterVolumeChange(it)
                    },
                    onValueChangeFinished = { masterDragging = false },
                    valueRange = 0f..1.25f,
                    modifier = Modifier
                        .width(100.dp)
                        .testTag("master_volume_slider"),
                    colors = SliderDefaults.colors(
                        thumbColor = palette.primary,
                        activeTrackColor = palette.primary,
                        inactiveTrackColor = palette.border
                    )
                )
            }

            // Contextual Quick Actions button
            Row(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .height(48.dp)
                    .padding(vertical = 6.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(palette.secondary.copy(alpha = 0.16f))
                    .border(1.dp, palette.secondary.copy(alpha = 0.65f), RoundedCornerShape(8.dp))
                    .clickable(onClick = onOpenContextualActions)
                    .padding(horizontal = 10.dp)
                    .testTag("rack_contextual_actions_button"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Bolt,
                    contentDescription = "Actions rapides Rack",
                    tint = palette.secondary,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "Actions",
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = palette.secondary,
                        fontWeight = FontWeight.Bold
                    )
                )
            }

            // Clear pattern button
            Row(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .height(48.dp)
                    .padding(vertical = 6.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(palette.surfaceElevated)
                    .border(1.dp, palette.border, RoundedCornerShape(8.dp))
                    .clickable(onClick = onClearPattern)
                    .padding(horizontal = 10.dp)
                    .testTag("clear_pattern_button"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.DeleteSweep,
                    contentDescription = stringResource(R.string.rack_clear_pattern),
                    tint = palette.danger,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = stringResource(R.string.rack_clear_pattern),
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = palette.textPrimary,
                        fontWeight = FontWeight.Bold
                    )
                )
            }
        }
    }
}

@Composable
private fun ChannelRackRow(
    channel: ChannelData,
    stepCount: Int,
    steps: List<StepData>,
    effectiveMuted: Boolean,
    totalMatrixWidth: androidx.compose.ui.unit.Dp,
    cellWidthPx: Float,
    pitchPx: Float,
    stripWidth: androidx.compose.ui.unit.Dp,
    cellHeight: androidx.compose.ui.unit.Dp,
    showInlineVolume: Boolean,
    scrollState: androidx.compose.foundation.ScrollState,
    currentStepProvider: () -> Int,
    isPlayingProvider: () -> Boolean,
    onAudition: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleSolo: () -> Unit,
    onBeginSliderEdit: () -> Unit,
    onVolumeChange: (Float) -> Unit,
    onToggleStep: (Int) -> Unit,
    onLongPressStep: (Int, StepData) -> Unit
) {
    val palette = LocalStudioPalette.current
    val accentColor = Color(channel.colorHex)
    var padFlash by remember { mutableIntStateOf(0) }
    var volDragging by remember { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current

    LaunchedEffect(padFlash) {
        if (padFlash > 0) {
            delay(110L)
            padFlash = 0
        }
    }

    val padBg by animateColorAsState(
        targetValue = if (padFlash > 0) accentColor.copy(alpha = 0.35f) else palette.surfaceElevated,
        label = "pad_flash"
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(palette.surface)
            .border(1.dp, palette.borderSubtle, RoundedCornerShape(10.dp))
            .padding(horizontal = 4.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Left Channel Header Strip: Audition Pad + M/S + optional Volume Slider
        Row(
            modifier = Modifier
                .width(stripWidth)
                .padding(end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(cellHeight)
                    .clip(RoundedCornerShape(8.dp))
                    .background(padBg)
                    .border(
                        1.dp,
                        if (effectiveMuted) palette.borderSubtle else accentColor.copy(alpha = 0.45f),
                        RoundedCornerShape(8.dp)
                    )
                    .clickable {
                        padFlash++
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onAudition()
                    }
                    .padding(horizontal = 5.dp)
                    .testTag("audition_${channel.id}"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Box(
                    modifier = Modifier
                        .width(4.dp)
                        .height(26.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(if (effectiveMuted) palette.textMuted else accentColor)
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = channel.name,
                        style = MaterialTheme.typography.titleSmall.copy(
                            color = if (effectiveMuted) palette.textMuted else palette.textPrimary,
                            fontSize = if (showInlineVolume) 11.sp else 10.sp
                        ),
                        maxLines = if (showInlineVolume) 1 else 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (showInlineVolume) {
                        Slider(
                            value = channel.volume,
                            onValueChange = {
                                if (!volDragging) {
                                    onBeginSliderEdit()
                                    volDragging = true
                                }
                                onVolumeChange(it)
                            },
                            onValueChangeFinished = { volDragging = false },
                            valueRange = 0f..1.25f,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(18.dp),
                            colors = SliderDefaults.colors(
                                thumbColor = if (effectiveMuted) palette.textMuted else accentColor,
                                activeTrackColor = if (effectiveMuted) palette.textMuted else accentColor.copy(alpha = 0.85f),
                                inactiveTrackColor = palette.background
                            )
                        )
                    }
                }
            }

            // Mute button (48dp touch area)
            Box(
                modifier = Modifier
                    .size(width = 48.dp, height = 48.dp)
                    .padding(horizontal = 3.dp, vertical = 6.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (channel.muted) palette.danger.copy(alpha = 0.88f) else palette.surfaceElevated)
                    .border(
                        1.dp,
                        if (channel.muted) palette.danger else palette.border,
                        RoundedCornerShape(6.dp)
                    )
                    .clickable(onClick = onToggleMute)
                    .testTag("mute_${channel.id}"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.rack_mute_short),
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = if (channel.muted) palette.background else palette.textSecondary,
                        fontWeight = FontWeight.Bold
                    )
                )
            }

            // Solo button (48dp touch area)
            Box(
                modifier = Modifier
                    .size(width = 48.dp, height = 48.dp)
                    .padding(horizontal = 3.dp, vertical = 6.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (channel.solo) palette.secondary else palette.surfaceElevated)
                    .border(
                        1.dp,
                        if (channel.solo) palette.secondary else palette.border,
                        RoundedCornerShape(6.dp)
                    )
                    .clickable(onClick = onToggleSolo)
                    .testTag("solo_${channel.id}"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.rack_solo_short),
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = if (channel.solo) palette.background else palette.textSecondary,
                        fontWeight = FontWeight.Bold
                    )
                )
            }
        }

        // Single-Canvas Step Matrix (zero per-step recomposition, draw-phase playhead)
        Box(
            modifier = Modifier
                .weight(1f)
                .horizontalScroll(scrollState)
        ) {
            Canvas(
                modifier = Modifier
                    .width(totalMatrixWidth)
                    .height(cellHeight)
                    .pointerInput(channel.id, stepCount, steps, pitchPx) {
                        detectTapGestures(
                            onTap = { offset ->
                                val idx = (offset.x / pitchPx).toInt().coerceIn(0, stepCount - 1)
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onToggleStep(idx)
                            },
                            onLongPress = { offset ->
                                val idx = (offset.x / pitchPx).toInt().coerceIn(0, stepCount - 1)
                                val st = steps.getOrNull(idx) ?: StepData()
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onLongPressStep(idx, st)
                            }
                        )
                    }
                    .testTag("step_matrix_${channel.id}")
            ) {
                val playhead = currentStepProvider()
                val playing = isPlayingProvider()
                val corner = CornerRadius(7.dp.toPx(), 7.dp.toPx())
                val ledCorner = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                val stroke1 = Stroke(width = 1.dp.toPx())
                val stroke2 = Stroke(width = 2.dp.toPx())
                val cellH = size.height
                val ledW = 20.dp.toPx()
                val ledH = 3.dp.toPx()
                val ledTop = 4.dp.toPx()
                val dotRadius = 3.dp.toPx()

                for (stepIdx in 0 until stepCount) {
                    val step = steps.getOrNull(stepIdx)
                    val active = step?.active == true
                    val vel = (step?.velocity ?: 0f).coerceIn(0.15f, 1.0f)
                    val prob = step?.probability ?: 1.0f
                    val isHead = playing && stepIdx == playhead
                    val isEvenBeatGroup = ((stepIdx / 4) % 2) == 0
                    val x = stepIdx * pitchPx

                    val baseColor = when {
                        active && effectiveMuted -> accentColor.copy(alpha = 0.22f)
                        active -> palette.surface
                        isEvenBeatGroup -> palette.stepEven
                        else -> palette.stepOdd
                    }
                    drawRoundRect(
                        color = baseColor,
                        topLeft = Offset(x, 0f),
                        size = Size(cellWidthPx, cellH),
                        cornerRadius = corner
                    )

                    if (active) {
                        val fillH = cellH * vel
                        val topY = cellH - fillH
                        drawRoundRect(
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    accentColor.copy(alpha = if (effectiveMuted) 0.25f else 0.95f),
                                    accentColor.copy(alpha = if (effectiveMuted) 0.12f else 0.52f)
                                ),
                                startY = topY,
                                endY = cellH
                            ),
                            topLeft = Offset(x, topY),
                            size = Size(cellWidthPx, fillH),
                            cornerRadius = corner
                        )

                        // Top LED highlight
                        drawRoundRect(
                            color = if (isHead) Color.White else Color.White.copy(alpha = 0.65f),
                            topLeft = Offset(x + (cellWidthPx - ledW) * 0.5f, ledTop),
                            size = Size(ledW, ledH),
                            cornerRadius = ledCorner
                        )

                        // Probability badge dot if < 100%
                        if (prob < 0.99f) {
                            drawCircle(
                                color = palette.secondary,
                                radius = dotRadius,
                                center = Offset(x + cellWidthPx - 6.dp.toPx(), 6.dp.toPx())
                            )
                        }
                    } else if (isHead) {
                        drawRoundRect(
                            color = palette.secondary.copy(alpha = 0.16f),
                            topLeft = Offset(x, 0f),
                            size = Size(cellWidthPx, cellH),
                            cornerRadius = corner
                        )
                    }

                    val borderColor = when {
                        isHead && active -> Color.White
                        isHead -> palette.secondary
                        active && !effectiveMuted -> accentColor.copy(alpha = 0.9f)
                        active -> accentColor.copy(alpha = 0.4f)
                        else -> palette.borderSubtle
                    }
                    drawRoundRect(
                        color = borderColor,
                        topLeft = Offset(x, 0f),
                        size = Size(cellWidthPx, cellH),
                        cornerRadius = corner,
                        style = if (isHead) stroke2 else stroke1
                    )
                }
            }
        }
    }
}
