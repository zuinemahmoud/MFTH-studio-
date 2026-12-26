package com.example.pulseforge.ui.mastering

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.pulseforge.mastering.LoudnessMetrics
import com.example.pulseforge.mastering.SpectrumMetrics
import com.example.pulseforge.mastering.StereoMetrics
import com.example.ui.theme.CyberAmber
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ElectricCyanDim
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.NeonCoral
import com.example.ui.theme.NeonMint
import com.example.ui.theme.RackBorder
import com.example.ui.theme.RackBorderSubtle
import com.example.ui.theme.RackSurface
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VoidBlack

@Composable
fun MetricCard(
    label: String,
    value: String,
    subLabel: String = "",
    accent: Color = ElectricCyan,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(RackSurface)
            .border(1.dp, RackBorderSubtle, RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                color = TextSecondary,
                fontSize = 10.sp
            ),
            maxLines = 1
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.copy(
                color = accent,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold
            ),
            maxLines = 1
        )
        if (subLabel.isNotBlank()) {
            Text(
                text = subLabel,
                style = MaterialTheme.typography.labelSmall.copy(
                    color = TextMuted,
                    fontSize = 9.sp
                ),
                maxLines = 1
            )
        }
    }
}

@Composable
fun LoudnessCurveChart(
    loudness: LoudnessMetrics,
    targetLufs: Double,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(VoidBlack)
            .border(1.dp, RackBorder, RoundedCornerShape(10.dp))
            .padding(8.dp)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val minDb = -48f
            val maxDb = 0f
            fun yFor(db: Float): Float {
                val frac = ((db - minDb) / (maxDb - minDb)).coerceIn(0f, 1f)
                return size.height * (1f - frac)
            }

            // Grid lines (-36, -24, -14, -6 dB)
            listOf(-36f, -24f, -12f, -6f).forEach { db ->
                val y = yFor(db)
                drawLine(RackBorderSubtle, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
            }

            // Target line (-14 LUFS default)
            val targetY = yFor(targetLufs.toFloat())
            drawLine(
                color = NeonMint.copy(alpha = 0.8f),
                start = Offset(0f, targetY),
                end = Offset(size.width, targetY),
                strokeWidth = 2f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 6f))
            )

            val mCurve = loudness.momentaryCurveLufs
            val stCurve = loudness.shortTermCurveLufs
            if (mCurve.size >= 2) {
                val mPath = Path()
                val stPath = Path()
                mCurve.forEachIndexed { idx, v ->
                    val x = (idx.toFloat() / (mCurve.size - 1)) * size.width
                    val y = yFor(v)
                    if (idx == 0) mPath.moveTo(x, y) else mPath.lineTo(x, y)
                }
                stCurve.forEachIndexed { idx, v ->
                    val x = (idx.toFloat() / (stCurve.size - 1)) * size.width
                    val y = yFor(v)
                    if (idx == 0) stPath.moveTo(x, y) else stPath.lineTo(x, y)
                }
                drawPath(mPath, ElectricCyan.copy(alpha = 0.65f), style = Stroke(width = 2f, cap = StrokeCap.Round))
                drawPath(stPath, CyberAmber, style = Stroke(width = 2.6f, cap = StrokeCap.Round))
            }
        }
        Row(
            modifier = Modifier.align(Alignment.TopStart),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Momentané", color = ElectricCyan, fontSize = 9.sp, fontWeight = FontWeight.Bold)
            Text("Court terme (3s)", color = CyberAmber, fontSize = 9.sp, fontWeight = FontWeight.Bold)
            Text("Cible ${targetLufs.toInt()} LUFS", color = NeonMint, fontSize = 9.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun SpectrumAnalyzerCanvas(
    spectrum: SpectrumMetrics,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(VoidBlack)
            .border(1.dp, RackBorder, RoundedCornerShape(10.dp))
            .padding(8.dp)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val minDb = -72f
            val maxDb = 0f
            fun yFor(db: Float): Float = size.height * (1f - ((db - minDb) / (maxDb - minDb)).coerceIn(0f, 1f))

            listOf(-60f, -48f, -36f, -24f, -12f).forEach { db ->
                val y = yFor(db)
                drawLine(RackBorderSubtle, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
            }

            // 1/3-octave ISO bars in subtle background
            val bars = spectrum.thirdOctaveDb
            if (bars.isNotEmpty()) {
                val barW = size.width / bars.size.toFloat()
                bars.forEachIndexed { idx, db ->
                    val y = yFor(db)
                    drawRect(
                        color = ElectricCyan.copy(alpha = 0.22f),
                        topLeft = Offset(idx * barW + 1f, y),
                        size = Size((barW - 2f).coerceAtLeast(1f), size.height - y)
                    )
                }
            }

            // High-res averaged spectral curve
            val curve = spectrum.spectrumDisplayDb
            if (curve.size >= 2) {
                val linePath = Path()
                val fillPath = Path()
                curve.forEachIndexed { idx, db ->
                    val x = (idx.toFloat() / (curve.size - 1)) * size.width
                    val y = yFor(db)
                    if (idx == 0) {
                        linePath.moveTo(x, y)
                        fillPath.moveTo(x, size.height)
                        fillPath.lineTo(x, y)
                    } else {
                        linePath.lineTo(x, y)
                        fillPath.lineTo(x, y)
                    }
                }
                fillPath.lineTo(size.width, size.height)
                fillPath.close()
                drawPath(
                    fillPath,
                    Brush.verticalGradient(listOf(ElectricCyan.copy(alpha = 0.28f), Color.Transparent))
                )
                drawPath(linePath, ElectricCyan, style = Stroke(width = 2.4f, cap = StrokeCap.Round))
            }
        }
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            listOf("25Hz", "100Hz", "500Hz", "2kHz", "8kHz", "20kHz").forEach { lbl ->
                Text(lbl, color = TextMuted, fontSize = 8.sp, fontFamily = JetBrainsMonoFontFamily)
            }
        }
    }
}

@Composable
fun SpectrogramCanvas(
    spectrum: SpectrumMetrics,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(VoidBlack)
            .border(1.dp, RackBorder, RoundedCornerShape(10.dp))
            .padding(4.dp)
    ) {
        if (spectrum.spectrogramRows == 0 || spectrum.spectrogramCols == 0) {
            Text(
                "Spectrogramme indisponible",
                color = TextMuted,
                fontSize = 10.sp,
                modifier = Modifier.align(Alignment.Center)
            )
        } else {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val rows = spectrum.spectrogramRows
                val cols = spectrum.spectrogramCols
                val cellW = size.width / rows.toFloat()
                val cellH = size.height / cols.toFloat()
                val vals = spectrum.spectrogramValues
                for (r in 0 until rows) {
                    for (c in 0 until cols) {
                        val v = vals.getOrElse(r * cols + c) { 0f }.coerceIn(0f, 1f)
                        val color = when {
                            v < 0.35f -> lerp(VoidBlack, ElectricCyanDim, v / 0.35f)
                            v < 0.7f -> lerp(ElectricCyanDim, ElectricCyan, (v - 0.35f) / 0.35f)
                            else -> lerp(ElectricCyan, CyberAmber, (v - 0.7f) / 0.3f)
                        }
                        val y = size.height - (c + 1) * cellH
                        drawRect(color, Offset(r * cellW, y), Size(cellW + 0.5f, cellH + 0.5f))
                    }
                }
            }
        }
        Text(
            "Spectrogramme",
            color = TextPrimary.copy(alpha = 0.75f),
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.align(Alignment.TopStart).padding(4.dp)
        )
    }
}

@Composable
fun GoniometerCanvas(
    stereo: StereoMetrics,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(VoidBlack)
            .border(1.dp, RackBorder, RoundedCornerShape(10.dp))
            .padding(6.dp)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width * 0.5f
            val cy = size.height * 0.5f
            val r = minOf(cx, cy) * 0.9f
            drawCircle(RackBorderSubtle, radius = r, center = Offset(cx, cy), style = Stroke(1.2f))
            drawLine(RackBorderSubtle, Offset(cx - r, cy), Offset(cx + r, cy), 1f)
            drawLine(RackBorderSubtle, Offset(cx, cy - r), Offset(cx, cy + r), 1f)
            drawLine(RackBorderSubtle, Offset(cx - r * 0.7f, cy - r * 0.7f), Offset(cx + r * 0.7f, cy + r * 0.7f), 1f)
            drawLine(RackBorderSubtle, Offset(cx + r * 0.7f, cy - r * 0.7f), Offset(cx - r * 0.7f, cy + r * 0.7f), 1f)

            val pts = stereo.goniometerPoints
            var i = 0
            while (i + 1 < pts.size) {
                val sx = pts[i]
                val my = pts[i + 1]
                drawCircle(
                    color = ElectricCyan.copy(alpha = 0.55f),
                    radius = 2.6f,
                    center = Offset(cx + sx * r, cy - my * r)
                )
                i += 2
            }
        }
        Text("L", color = TextMuted, fontSize = 9.sp, modifier = Modifier.align(Alignment.TopStart).padding(4.dp))
        Text("R", color = TextMuted, fontSize = 9.sp, modifier = Modifier.align(Alignment.TopEnd).padding(4.dp))
        Text("M", color = CyberAmber, fontSize = 9.sp, modifier = Modifier.align(Alignment.TopCenter).padding(2.dp))
    }
}

@Composable
fun LabeledBarMeter(
    label: String,
    valueText: String,
    fraction: Float,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = TextSecondary, fontSize = 10.sp)
            Text(valueText, color = TextPrimary, fontSize = 10.sp, fontFamily = JetBrainsMonoFontFamily)
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(VoidBlack)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction.coerceIn(0f, 1f))
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(accent)
            )
        }
    }
}

@Composable
fun CorrelationBar(correlation: Double, modifier: Modifier = Modifier) {
    val norm = ((correlation + 1.0) * 0.5).coerceIn(0.0, 1.0).toFloat()
    val color = when {
        correlation < 0.0 -> NeonCoral
        correlation < 0.25 -> CyberAmber
        else -> NeonMint
    }
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("-1", color = NeonCoral, fontSize = 9.sp, fontFamily = JetBrainsMonoFontFamily)
            Text(
                "Corrélation ${String.format(java.util.Locale.FRANCE, "%+.2f", correlation)}",
                color = color,
                fontSize = 11.sp,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold
            )
            Text("+1", color = NeonMint, fontSize = 9.sp, fontFamily = JetBrainsMonoFontFamily)
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp)
                .clip(RoundedCornerShape(5.dp))
                .background(VoidBlack)
                .border(1.dp, RackBorderSubtle, RoundedCornerShape(5.dp))
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .height(10.dp)
                    .padding(horizontal = 0.dp)
                    .background(RackBorder)
            )
            Canvas(modifier = Modifier.fillMaxSize()) {
                val midX = size.width * 0.5f
                val valX = size.width * norm
                drawLine(RackBorder, Offset(midX, 0f), Offset(midX, size.height), strokeWidth = 2f)
                drawRect(
                    color = color,
                    topLeft = Offset(minOf(midX, valX), 0f),
                    size = Size(kotlin.math.abs(valX - midX).coerceAtLeast(3f), size.height)
                )
            }
        }
    }
}
