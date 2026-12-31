package com.example.pulseforge.ui.automation

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.example.pulseforge.audio.AutomationEvaluator
import com.example.pulseforge.model.AutomationLane
import com.example.pulseforge.model.AutomationLfoShape
import com.example.ui.theme.LocalStudioPalette
import kotlin.math.hypot
import kotlin.math.roundToLong

@Composable
fun AutomationCurveCanvas(
    lane: AutomationLane,
    loopTicks: Long,
    stepCount: Int,
    currentTickProvider: () -> Double,
    selectedPointIdx: Int,
    onSelectPoint: (Int) -> Unit,
    onAddPoint: (tick: Long, value: Float) -> Unit,
    onBeginDrag: () -> Unit,
    onMovePoint: (index: Int, tick: Long, value: Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalStudioPalette.current
    var draggingIdx by remember { mutableIntStateOf(-1) }
    val padX = 24f
    val padY = 20f

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(palette.background)
            .border(1.dp, palette.borderSubtle, RoundedCornerShape(8.dp))
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(lane.points, loopTicks) {
                    detectTapGestures { offset ->
                        val w = (size.width - padX * 2f).coerceAtLeast(1f)
                        val h = (size.height - padY * 2f).coerceAtLeast(1f)
                        val hit = lane.points.indexOfFirst { pt ->
                            val px = padX + (pt.tick.toFloat() / loopTicks.toFloat()) * w
                            val py = padY + (1f - pt.value) * h
                            hypot(offset.x - px, offset.y - py) <= 36f
                        }
                        if (hit >= 0) {
                            onSelectPoint(hit)
                        } else {
                            val tNorm = ((offset.x - padX) / w).coerceIn(0f, 1f)
                            val vNorm = (1f - ((offset.y - padY) / h)).coerceIn(0f, 1f)
                            val snappedTick = ((tNorm * loopTicks) / 6f).roundToLong() * 6L
                            onAddPoint(snappedTick.coerceIn(0L, loopTicks), vNorm)
                        }
                    }
                }
                .pointerInput(lane.points, loopTicks) {
                    detectDragGestures(
                        onDragStart = { start ->
                            val w = (size.width - padX * 2f).coerceAtLeast(1f)
                            val h = (size.height - padY * 2f).coerceAtLeast(1f)
                            val hit = lane.points.indexOfFirst { pt ->
                                val px = padX + (pt.tick.toFloat() / loopTicks.toFloat()) * w
                                val py = padY + (1f - pt.value) * h
                                hypot(start.x - px, start.y - py) <= 44f
                            }
                            if (hit >= 0) {
                                draggingIdx = hit
                                onSelectPoint(hit)
                                onBeginDrag()
                            }
                        },
                        onDrag = { change, _ ->
                            if (draggingIdx >= 0) {
                                change.consume()
                                val w = (size.width - padX * 2f).coerceAtLeast(1f)
                                val h = (size.height - padY * 2f).coerceAtLeast(1f)
                                val tNorm = ((change.position.x - padX) / w).coerceIn(0f, 1f)
                                val vNorm = (1f - ((change.position.y - padY) / h)).coerceIn(0f, 1f)
                                val tick = (tNorm * loopTicks).roundToLong().coerceIn(0L, loopTicks)
                                onMovePoint(draggingIdx, tick, vNorm)
                            }
                        },
                        onDragEnd = { draggingIdx = -1 },
                        onDragCancel = { draggingIdx = -1 }
                    )
                }
        ) {
            val w = (size.width - padX * 2f).coerceAtLeast(1f)
            val h = (size.height - padY * 2f).coerceAtLeast(1f)

            for (row in 0..4) {
                val y = padY + (row / 4f) * h
                drawLine(
                    color = palette.borderSubtle,
                    start = Offset(padX, y),
                    end = Offset(padX + w, y),
                    strokeWidth = if (row == 2) 1.4f else 0.9f
                )
            }

            val beats = (stepCount / 4).coerceAtLeast(1)
            for (b in 0..beats) {
                val x = padX + (b.toFloat() / beats.toFloat()) * w
                drawLine(
                    color = if (b % 4 == 0) palette.border else palette.borderSubtle,
                    start = Offset(x, padY),
                    end = Offset(x, padY + h),
                    strokeWidth = if (b % 4 == 0) 2f else 1f
                )
            }

            val samples = 160
            val curvePath = Path()
            val fillPath = Path()
            var started = false

            for (s in 0..samples) {
                val frac = s.toFloat() / samples.toFloat()
                val tick = frac * loopTicks.toDouble()
                val v = AutomationEvaluator.evaluateLane(lane.copy(enabled = true), tick, loopTicks.toDouble())
                if (v.isNaN()) continue
                val x = padX + frac * w
                val y = padY + (1f - v) * h
                if (!started) {
                    curvePath.moveTo(x, y)
                    fillPath.moveTo(x, padY + h)
                    fillPath.lineTo(x, y)
                    started = true
                } else {
                    curvePath.lineTo(x, y)
                    fillPath.lineTo(x, y)
                }
            }
            if (started) {
                fillPath.lineTo(padX + w, padY + h)
                fillPath.close()
                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            palette.primary.copy(alpha = if (lane.enabled) 0.28f else 0.08f),
                            palette.primary.copy(alpha = 0.0f)
                        ),
                        startY = padY,
                        endY = padY + h
                    )
                )
                drawPath(
                    path = curvePath,
                    color = if (lane.enabled) palette.primary else palette.textMuted,
                    style = Stroke(width = 3f, cap = StrokeCap.Round)
                )
            }

            if (lane.points.size >= 2 && lane.lfoShape != AutomationLfoShape.NONE) {
                val skel = Path()
                lane.points.forEachIndexed { i, pt ->
                    val x = padX + (pt.tick.toFloat() / loopTicks.toFloat()) * w
                    val y = padY + (1f - pt.value) * h
                    if (i == 0) skel.moveTo(x, y) else skel.lineTo(x, y)
                }
                drawPath(
                    path = skel,
                    color = palette.secondary.copy(alpha = 0.45f),
                    style = Stroke(width = 1.5f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f)))
                )
            }

            lane.points.forEachIndexed { idx, pt ->
                val x = padX + (pt.tick.toFloat() / loopTicks.toFloat()) * w
                val y = padY + (1f - pt.value) * h
                val selected = idx == selectedPointIdx
                if (selected) {
                    drawCircle(color = palette.secondary.copy(alpha = 0.28f), radius = 18f, center = Offset(x, y))
                }
                drawCircle(color = palette.background, radius = if (selected) 10f else 8f, center = Offset(x, y))
                drawCircle(
                    color = if (selected) palette.secondary else palette.primary,
                    radius = if (selected) 10f else 8f,
                    center = Offset(x, y),
                    style = Stroke(width = 2.5f)
                )
            }

            val tickNow = currentTickProvider()
            val playFrac = (((tickNow % loopTicks) + loopTicks) % loopTicks / loopTicks.toDouble()).toFloat()
            val playX = padX + playFrac * w
            drawLine(
                color = palette.secondary.copy(alpha = 0.85f),
                start = Offset(playX, padY),
                end = Offset(playX, padY + h),
                strokeWidth = 2f
            )
            val playVal = AutomationEvaluator.evaluateLane(lane, tickNow, loopTicks.toDouble())
            if (!playVal.isNaN()) {
                val playY = padY + (1f - playVal) * h
                drawCircle(color = palette.secondary, radius = 6.5f, center = Offset(playX, playY))
            }
        }
    }
}
