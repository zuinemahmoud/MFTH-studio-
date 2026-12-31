package com.example.pulseforge.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Composable
internal fun StereoVuMeter(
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
