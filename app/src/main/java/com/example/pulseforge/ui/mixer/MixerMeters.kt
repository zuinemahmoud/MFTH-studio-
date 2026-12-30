package com.example.pulseforge.ui.mixer

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.example.pulseforge.synth.MixerMath
import com.example.ui.theme.LocalStudioPalette
import kotlinx.coroutines.delay
import kotlin.math.abs

/**
 * Pure JVM-testable peak-hold ballistics tracker for VU meters.
 * Holds any new maximum for [holdMs], then decays linearly at [decayPerSec].
 */
data class MeterPeakHoldState(
    val heldPeak: Float = 0f,
    val lastPeakTimeMs: Long = 0L
)

object MeterPeakHold {
    const val DEFAULT_HOLD_MS = 1100L
    const val DEFAULT_DECAY_PER_SEC = 0.85f

    fun step(
        state: MeterPeakHoldState,
        currentPeak: Float,
        nowMs: Long,
        holdMs: Long = DEFAULT_HOLD_MS,
        decayPerSec: Float = DEFAULT_DECAY_PER_SEC
    ): MeterPeakHoldState {
        val clamped = currentPeak.coerceIn(0f, 1f)
        if (clamped >= state.heldPeak) {
            return MeterPeakHoldState(heldPeak = clamped, lastPeakTimeMs = nowMs)
        }
        val elapsedMs = (nowMs - state.lastPeakTimeMs).coerceAtLeast(0L)
        if (elapsedMs <= holdMs) {
            return state
        }
        val decaySec = (elapsedMs - holdMs) / 1000f
        val decayed = (state.heldPeak - decaySec * decayPerSec).coerceAtLeast(clamped)
        return state.copy(heldPeak = decayed)
    }
}

@Composable
internal fun VerticalVuMeter(
    peak: Float,
    rms: Float,
    accentColor: Color,
    gainReductionDb: Float,
    modifier: Modifier = Modifier
) {
    val palette = LocalStudioPalette.current
    val currentPeak by rememberUpdatedState(peak)
    var heldPeak by remember { mutableFloatStateOf(0f) }
    var lastPeakMs by remember { mutableLongStateOf(0L) }

    LaunchedEffect(peak) {
        val now = System.currentTimeMillis()
        val next = MeterPeakHold.step(MeterPeakHoldState(heldPeak, lastPeakMs), peak, now)
        heldPeak = next.heldPeak
        lastPeakMs = next.lastPeakTimeMs
    }

    LaunchedEffect(heldPeak > 0.01f) {
        while (heldPeak > 0.01f) {
            delay(50L)
            val now = System.currentTimeMillis()
            val next = MeterPeakHold.step(MeterPeakHoldState(heldPeak, lastPeakMs), currentPeak, now)
            heldPeak = next.heldPeak
            lastPeakMs = next.lastPeakTimeMs
        }
    }

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        drawRoundRect(
            color = palette.background,
            cornerRadius = CornerRadius(4.dp.toPx())
        )
        val segments = 16
        val gap = 2.dp.toPx()
        val segH = ((h - gap * (segments + 1)) / segments).coerceAtLeast(1f)

        val rmsLevel = rms.coerceIn(0f, 1f)
        val peakLevel = peak.coerceIn(0f, 1f)
        val holdLevel = heldPeak.coerceIn(0f, 1f)

        for (s in 0 until segments) {
            val frac = (s + 1).toFloat() / segments
            val y = h - gap - (s + 1) * segH - s * gap
            val color = when {
                frac > 0.88f -> palette.danger
                frac > 0.72f -> palette.primary
                frac > 0.45f -> palette.secondary
                else -> palette.positive
            }
            val lit = rmsLevel >= frac * 0.85f
            val peakDot = peakLevel >= frac && peakLevel < frac + (1f / segments) * 1.4f
            drawRoundRect(
                color = when {
                    lit -> color
                    peakDot -> color.copy(alpha = 0.95f)
                    else -> color.copy(alpha = 0.12f)
                },
                topLeft = Offset(2.dp.toPx(), y),
                size = Size(w - 4.dp.toPx(), segH),
                cornerRadius = CornerRadius(1.5.dp.toPx())
            )
        }

        // Decayed peak-hold horizontal marker bar
        if (holdLevel > 0.02f) {
            val holdY = (h - gap - holdLevel * (h - gap * 2f)).coerceIn(gap, h - gap - 2.dp.toPx())
            drawRect(
                color = if (holdLevel > 0.90f) palette.danger else palette.textPrimary,
                topLeft = Offset(1.dp.toPx(), holdY),
                size = Size(w - 2.dp.toPx(), 2.dp.toPx())
            )
        }

        // Top gain reduction indicator bar
        if (gainReductionDb < -0.5f) {
            val grFrac = (abs(gainReductionDb) / 18f).coerceIn(0f, 1f)
            drawRoundRect(
                color = accentColor.copy(alpha = 0.85f),
                topLeft = Offset(0f, 0f),
                size = Size(w, h * grFrac * 0.4f),
                cornerRadius = CornerRadius(2.dp.toPx())
            )
        }
    }
}

@Composable
internal fun VerticalDbFader(
    gainDb: Float,
    accentColor: Color,
    onDragStart: () -> Unit,
    onGainDbChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalStudioPalette.current
    val norm = MixerMath.dbToNormalized(gainDb)
    var currentNorm by remember(gainDb) { mutableStateOf(norm) }

    Box(
        modifier = modifier
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragStart = { onDragStart() },
                    onVerticalDrag = { _, dragAmount ->
                        val delta = -dragAmount / size.height.toFloat().coerceAtLeast(1f)
                        currentNorm = (currentNorm + delta).coerceIn(0f, 1f)
                        onGainDbChange(MixerMath.normalizedToDb(currentNorm))
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width * 0.5f
            val padY = 12.dp.toPx()
            val trackH = (size.height - padY * 2f).coerceAtLeast(10f)

            drawRoundRect(
                color = palette.background,
                topLeft = Offset(cx - 3.dp.toPx(), padY),
                size = Size(6.dp.toPx(), trackH),
                cornerRadius = CornerRadius(3.dp.toPx())
            )
            val zeroNorm = MixerMath.dbToNormalized(0f)
            val zeroY = padY + (1f - zeroNorm) * trackH
            drawLine(
                color = palette.textMuted.copy(alpha = 0.7f),
                start = Offset(cx - 12.dp.toPx(), zeroY),
                end = Offset(cx + 12.dp.toPx(), zeroY),
                strokeWidth = 1.dp.toPx()
            )
            val thumbY = padY + (1f - currentNorm) * trackH
            drawRoundRect(
                color = accentColor.copy(alpha = 0.75f),
                topLeft = Offset(cx - 2.5.dp.toPx(), thumbY),
                size = Size(5.dp.toPx(), (padY + trackH) - thumbY),
                cornerRadius = CornerRadius(3.dp.toPx())
            )
            val capW = 30.dp.toPx()
            val capH = 16.dp.toPx()
            drawRoundRect(
                color = palette.surfaceElevated,
                topLeft = Offset(cx - capW / 2f, thumbY - capH / 2f),
                size = Size(capW, capH),
                cornerRadius = CornerRadius(4.dp.toPx())
            )
            drawRoundRect(
                color = accentColor,
                topLeft = Offset(cx - capW / 2f + 4.dp.toPx(), thumbY - 1.5.dp.toPx()),
                size = Size(capW - 8.dp.toPx(), 3.dp.toPx()),
                cornerRadius = CornerRadius(1.5.dp.toPx())
            )
        }
    }
}
