package com.example.pulseforge.ui.arranger

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.pulseforge.model.ArrangerState
import com.example.ui.theme.LocalStudioPalette

/**
 * Interactive overview minimap displaying all colored sections, track clip density,
 * loop region, playhead, and active viewport rectangle. Tap or drag to jump instantly.
 */
@Composable
fun ArrangerMinimap(
    arrangement: ArrangerState,
    totalBars: Int,
    playheadBarFloat: Float,
    visibleStartFrac: Float,
    visibleWidthFrac: Float,
    onJumpToBarFraction: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalStudioPalette.current
    val safeBars = totalBars.coerceAtLeast(1).toFloat()
    val normLoop = arrangement.loopRegion.normalized(totalBars.coerceAtLeast(1))

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(palette.console)
            .border(1.dp, palette.borderSubtle, RoundedCornerShape(8.dp))
            .semantics { contentDescription = "Mini-carte du morceau sur $totalBars mesures. Touchez pour naviguer." }
            .testTag("arranger_minimap")
            .pointerInput(totalBars) {
                detectTapGestures { offset ->
                    val frac = (offset.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                    onJumpToBarFraction(frac)
                }
            }
            .pointerInput(totalBars) {
                detectHorizontalDragGestures { change, _ ->
                    change.consume()
                    val frac = (change.position.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                    onJumpToBarFraction(frac)
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val sectionStripH = 11f

            // 1. Colored section header strip
            arrangement.sections.forEach { sec ->
                val sx = (sec.startBar / safeBars) * w
                val sw = ((sec.endBar - sec.startBar) / safeBars * w).coerceAtLeast(2f)
                val secColor = Color(sec.colorHex)
                drawRect(
                    color = secColor.copy(alpha = 0.72f),
                    topLeft = Offset(sx, 0f),
                    size = Size(sw, sectionStripH)
                )
                drawRect(
                    color = secColor.copy(alpha = 0.08f),
                    topLeft = Offset(sx, sectionStripH),
                    size = Size(sw, h - sectionStripH)
                )
            }

            // 2. Clips density drawn per track row
            val tracks = arrangement.tracks
            val trackCount = tracks.size.coerceAtLeast(1)
            val bodyTop = sectionStripH + 2f
            val bodyH = (h - bodyTop - 2f).coerceAtLeast(1f)
            val rowH = (bodyH / trackCount.toFloat()).coerceAtLeast(1.5f)
            val trackIndexMap = HashMap<String, Int>(trackCount)
            tracks.forEachIndexed { idx, t -> trackIndexMap[t.id] = idx }

            arrangement.clips.forEach { clip ->
                val rowIdx = trackIndexMap[clip.trackId] ?: return@forEach
                val cx = (clip.startBar / safeBars) * w
                val cw = ((clip.endBar - clip.startBar) / safeBars * w).coerceAtLeast(1.5f)
                val cy = bodyTop + rowIdx * rowH
                val baseColor = Color(clip.colorHex ?: tracks[rowIdx].colorHex)
                drawRect(
                    color = baseColor.copy(alpha = if (clip.muted) 0.25f else 0.85f),
                    topLeft = Offset(cx, cy),
                    size = Size(cw, (rowH - 0.8f).coerceAtLeast(1f))
                )
            }

            // 3. Loop region highlight
            if (normLoop.enabled) {
                val lx = (normLoop.startBar / safeBars) * w
                val lw = ((normLoop.endBar - normLoop.startBar) / safeBars * w).coerceAtLeast(2f)
                drawRect(
                    color = palette.secondary.copy(alpha = 0.16f),
                    topLeft = Offset(lx, 0f),
                    size = Size(lw, h)
                )
                drawRect(
                    color = palette.secondary.copy(alpha = 0.85f),
                    topLeft = Offset(lx, 0f),
                    size = Size(lw, 3f)
                )
            }

            // 4. Current viewport window rectangle
            val vx = (visibleStartFrac.coerceIn(0f, 1f)) * w
            val vw = (visibleWidthFrac.coerceIn(0.02f, 1f) * w).coerceAtMost(w - vx)
            drawRect(
                color = palette.primary.copy(alpha = 0.12f),
                topLeft = Offset(vx, 0f),
                size = Size(vw, h)
            )
            drawRect(
                color = palette.primary,
                topLeft = Offset(vx + 0.75f, 0.75f),
                size = Size((vw - 1.5f).coerceAtLeast(1f), (h - 1.5f).coerceAtLeast(1f)),
                style = Stroke(width = 1.6f)
            )

            // 5. Playhead line
            val px = (playheadBarFloat / safeBars).coerceIn(0f, 1f) * w
            drawLine(
                color = palette.textPrimary,
                start = Offset(px, 0f),
                end = Offset(px, h),
                strokeWidth = 2.2f
            )
        }
    }
}
