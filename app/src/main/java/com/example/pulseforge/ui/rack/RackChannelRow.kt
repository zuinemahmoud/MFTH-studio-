package com.example.pulseforge.ui.rack

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.pulseforge.model.ChannelData
import com.example.pulseforge.model.StepData
import com.example.ui.theme.LocalStudioPalette
import kotlinx.coroutines.delay

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ChannelRackRow(
    channel: ChannelData,
    stepCount: Int,
    steps: List<StepData>,
    effectiveMuted: Boolean,
    totalMatrixWidth: Dp,
    cellWidthPx: Float,
    pitchPx: Float,
    stripWidth: Dp,
    cellHeight: Dp,
    showInlineVolume: Boolean,
    scrollState: ScrollState,
    currentStepProvider: () -> Int,
    isPlayingProvider: () -> Boolean,
    onAudition: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleSolo: () -> Unit,
    onBeginSliderEdit: () -> Unit,
    onVolumeChange: (Float) -> Unit,
    onToggleStep: (Int) -> Unit,
    onLongPressStep: (Int, StepData) -> Unit,
    onEditChannel: () -> Unit = {}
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
                    .combinedClickable(
                        onClick = {
                            padFlash++
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onAudition()
                        },
                        onLongClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onEditChannel()
                        }
                    )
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

            if (showInlineVolume) {
                IconButton(
                    onClick = onEditChannel,
                    modifier = Modifier.testTag("edit_channel_${channel.id}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Tune,
                        contentDescription = "Régler ${channel.name}",
                        tint = accentColor,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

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

    val latestSteps by androidx.compose.runtime.rememberUpdatedState(steps)
    val latestOnToggle by androidx.compose.runtime.rememberUpdatedState(onToggleStep)
    val latestOnLongPress by androidx.compose.runtime.rememberUpdatedState(onLongPressStep)

    Box(
            modifier = Modifier
                .weight(1f)
                .horizontalScroll(scrollState)
        ) {
            Canvas(
                modifier = Modifier
                    .width(totalMatrixWidth)
                    .height(cellHeight)
                    .pointerInput(channel.id, stepCount, pitchPx) {
                        detectTapGestures(
                            onTap = { offset ->
                                val idx = (offset.x / pitchPx).toInt().coerceIn(0, stepCount - 1)
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                latestOnToggle(idx)
                            },
                            onLongPress = { offset ->
                                val idx = (offset.x / pitchPx).toInt().coerceIn(0, stepCount - 1)
                                val st = latestSteps.getOrNull(idx) ?: StepData()
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                latestOnLongPress(idx, st)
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

                        drawRoundRect(
                            color = if (isHead) Color.White else Color.White.copy(alpha = 0.65f),
                            topLeft = Offset(x + (cellWidthPx - ledW) * 0.5f, ledTop),
                            size = Size(ledW, ledH),
                            cornerRadius = ledCorner
                        )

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
