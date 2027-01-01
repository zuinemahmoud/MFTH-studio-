package com.example.pulseforge.ui.arranger

import com.example.pulseforge.audio.ArrangerClock
import com.example.pulseforge.model.ArrangerClip
import com.example.pulseforge.model.ArrangerState
import com.example.pulseforge.model.TimeSignature
import kotlin.math.ceil
import kotlin.math.floor

/**
 * Pure, testable math helpers for the Arranger timeline viewport, pinch zoom,
 * playhead tracking, and O(visible) clip culling (smooth at 200+ clips).
 */
object ArrangerTimelineMath {
    const val BASE_BAR_WIDTH_DP = 56f
    const val MIN_ZOOM = 0.08f
    const val MAX_ZOOM = 4.0f

    fun clampZoom(zoom: Float, minZoom: Float = MIN_ZOOM): Float =
        zoom.coerceIn(minZoom.coerceAtLeast(0.02f), MAX_ZOOM)

    /**
     * Computes the exact zoom factor that fits [totalBars] cleanly into [viewportWidthPx].
     */
    fun computeFitZoom(viewportWidthPx: Float, totalBars: Int, baseBarWidthPx: Float): Float {
        if (viewportWidthPx <= 1f || baseBarWidthPx <= 1f || totalBars <= 0) return 1f
        val idealBarPx = viewportWidthPx / totalBars.toFloat()
        return (idealBarPx / baseBarWidthPx).coerceIn(0.02f, MAX_ZOOM)
    }

    /**
     * Returns the inclusive bar range [startBar..endBar] visible in the current horizontal viewport,
     * with a small 1-bar margin on each side to eliminate popping during fast scroll.
     */
    fun visibleBarRange(
        scrollPx: Float,
        viewportWidthPx: Float,
        barWidthPx: Float,
        totalBars: Int
    ): IntRange {
        if (totalBars <= 0 || barWidthPx <= 0.1f) return IntRange.EMPTY
        val start = (floor(scrollPx / barWidthPx).toInt() - 1).coerceIn(0, totalBars - 1)
        val end = (ceil((scrollPx + viewportWidthPx) / barWidthPx).toInt() + 1).coerceIn(start, totalBars - 1)
        return start..end
    }

    fun isClipVisible(clip: ArrangerClip, visibleRange: IntRange): Boolean {
        if (visibleRange.isEmpty()) return false
        return clip.endBar > visibleRange.first && clip.startBar <= visibleRange.last
    }

    fun barAtViewportX(
        xPx: Float,
        scrollPx: Float,
        barWidthPx: Float,
        totalBars: Int
    ): Int {
        if (totalBars <= 0 || barWidthPx <= 0.1f) return 0
        return floor((xPx + scrollPx) / barWidthPx).toInt().coerceIn(0, totalBars - 1)
    }

    /**
     * Computes the bar label stride so ruler labels never overlap at any zoom level.
     */
    fun rulerLabelStride(barWidthPx: Float): Int = when {
        barWidthPx >= 52f -> 1
        barWidthPx >= 28f -> 2
        barWidthPx >= 14f -> 4
        barWidthPx >= 7f -> 8
        else -> 16
    }

    /**
     * Returns a target scroll offset (in px) to keep the playhead comfortably inside the viewport.
     * Returns null when the playhead is already visible inside the safe band.
     */
    fun followPlayheadScrollPx(
        playheadBarFloat: Float,
        currentScrollPx: Float,
        viewportWidthPx: Float,
        barWidthPx: Float,
        totalBars: Int
    ): Float? {
        if (viewportWidthPx <= 1f || barWidthPx <= 0.1f || totalBars <= 0) return null
        val contentWidth = totalBars * barWidthPx
        val maxScroll = (contentWidth - viewportWidthPx).coerceAtLeast(0f)
        if (maxScroll <= 0.5f) return if (currentScrollPx > 0.5f) 0f else null
        val playheadX = playheadBarFloat * barWidthPx
        val leftMargin = viewportWidthPx * 0.10f
        val rightThreshold = viewportWidthPx * 0.85f
        return when {
            playheadX < currentScrollPx + leftMargin -> (playheadX - viewportWidthPx * 0.18f).coerceIn(0f, maxScroll)
            playheadX > currentScrollPx + rightThreshold -> (playheadX - viewportWidthPx * 0.25f).coerceIn(0f, maxScroll)
            else -> null
        }
    }

    fun formatTotalDuration(totalBars: Int, timeSignature: TimeSignature, bpm: Float): String {
        val ticksPerBar = ArrangerState.ticksPerBar(timeSignature)
        val totalSec = ArrangerClock.durationSeconds(totalBars.coerceAtLeast(1).toLong() * ticksPerBar, bpm.toDouble())
        return ArrangerClock.formatTimeMmSs(totalSec)
    }
}
