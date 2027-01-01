package com.example.pulseforge.ui.arranger

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.pulseforge.model.ArrangerClip
import com.example.pulseforge.model.ArrangerClipKind
import com.example.pulseforge.model.ArrangerSection
import com.example.pulseforge.model.ArrangerState
import com.example.pulseforge.model.ArrangerTrack
import com.example.pulseforge.model.TrackRole
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalStudioPalette

/**
 * High-performance virtualized Canvas timeline built for 200+ clips at 60 FPS:
 * - Pinned left track headers (adaptive portrait/landscape width)
 * - Synchronized colored section header strip & measure ruler
 * - Viewport-culled Canvas rendering for PATTERN, MIDI, and AUDIO clips
 * - Two-finger pinch-to-zoom + tap-to-seek on ruler or grid
 */
@Composable
fun ArrangerTimelineView(
    arrangement: ArrangerState,
    totalBars: Int,
    playheadBarFloat: Float,
    zoom: Float,
    headerWidth: Dp,
    rowHeight: Dp,
    viewportWidthPx: Float,
    horizontalScroll: ScrollState,
    onZoomChange: (Float) -> Unit,
    onSeekToBar: (Int) -> Unit,
    onOpenStudioForRole: (TrackRole, String?) -> Unit,
    onClipTap: (ArrangerClip, ArrangerTrack) -> Unit = { _, track -> onOpenStudioForRole(track.role, track.channelId) },
    onClipLongPress: (ArrangerClip, ArrangerTrack) -> Unit = { _, _ -> },
    onSectionTap: (ArrangerSection) -> Unit = {},
    onSectionLongPress: (Int) -> Unit = {},
    onTrackHeaderTap: (ArrangerTrack) -> Unit = { track -> onOpenStudioForRole(track.role, track.channelId) },
    modifier: Modifier = Modifier
) {
    val palette = LocalStudioPalette.current
    val density = LocalDensity.current
    val textMeasurer = rememberTextMeasurer()
    val verticalScroll = rememberScrollState()

    val barWidthDp = (ArrangerTimelineMath.BASE_BAR_WIDTH_DP * zoom).dp
    val barWidthPx = with(density) { barWidthDp.toPx() }.coerceAtLeast(1f)
    val contentWidthDp = (ArrangerTimelineMath.BASE_BAR_WIDTH_DP * zoom * totalBars.coerceAtLeast(1)).dp
    val rulerHeight = 46.dp
    val tracks = arrangement.tracks
    val contentHeightDp = rowHeight * tracks.size.coerceAtLeast(1)
    val normLoop = arrangement.loopRegion.normalized(totalBars.coerceAtLeast(1))

    // Pre-index clips by trackId once per state change so Canvas draws O(visible) with zero allocations
    val clipsByTrack = remember(arrangement.clips) {
        arrangement.clips.groupBy { it.trackId }
    }

    val rulerLabelStyle = remember(palette.textSecondary) {
        TextStyle(color = palette.textSecondary, fontSize = 10.sp, fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Medium)
    }
    val sectionLabelStyle = remember(palette.textPrimary) {
        TextStyle(color = palette.textPrimary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
    }
    val clipLabelStyle = remember(palette.textPrimary) {
        TextStyle(color = palette.textPrimary, fontSize = 9.sp, fontWeight = FontWeight.Bold)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(palette.background)
            .border(1.dp, palette.borderSubtle, RoundedCornerShape(10.dp))
            .pointerInput(Unit) {
                // Two-finger pinch zoom only — lets 1-finger scroll pan natively!
                awaitEachGesture {
                    while (true) {
                        val event = awaitPointerEvent()
                        if (event.changes.size >= 2) {
                            val zoomChange = event.calculateZoom()
                            if (zoomChange != 1f && zoomChange.isFinite()) {
                                onZoomChange(ArrangerTimelineMath.clampZoom(zoom * zoomChange))
                                event.changes.forEach { it.consume() }
                            }
                        }
                        if (event.changes.none { it.pressed }) break
                    }
                }
            }
            .testTag("arranger_timeline_container")
    ) {
        Row(modifier = Modifier.fillMaxSize()) {
            // LEFT: Pinned Track Headers column
            Column(
                modifier = Modifier
                    .width(headerWidth)
                    .fillMaxHeight()
                    .background(palette.console)
                    .border(1.dp, palette.borderSubtle)
            ) {
                // Top-left corner cell above tracks
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(rulerHeight)
                        .background(palette.console)
                        .border(0.5.dp, palette.borderSubtle),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "${tracks.size} pistes",
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = palette.textMuted,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 10.sp
                        )
                    )
                }

                // Scrollable track headers synchronized with canvas vertical scroll
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(verticalScroll)
                ) {
                    tracks.forEach { track ->
                        TrackHeaderRow(
                            track = track,
                            rowHeight = rowHeight,
                            onClick = { onTrackHeaderTap(track) }
                        )
                    }
                }
            }

            // RIGHT: Horizontally scrollable Ruler + Tracks Canvas
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .horizontalScroll(horizontalScroll)
            ) {
                // Ruler & Colored Sections strip
                Canvas(
                    modifier = Modifier
                        .width(contentWidthDp)
                        .height(rulerHeight)
                        .background(palette.console)
                        .pointerInput(totalBars, barWidthPx, arrangement.sections) {
                            detectTapGestures(
                                onTap = { offset ->
                                    val bar = ArrangerTimelineMath.barAtViewportX(offset.x, 0f, barWidthPx, totalBars)
                                    if (offset.y <= 24f) {
                                        val sec = arrangement.sections.firstOrNull { bar >= it.startBar && bar < it.endBar }
                                        if (sec != null) onSectionTap(sec) else onSeekToBar(bar)
                                    } else {
                                        onSeekToBar(bar)
                                    }
                                },
                                onLongPress = { offset ->
                                    val bar = ArrangerTimelineMath.barAtViewportX(offset.x, 0f, barWidthPx, totalBars)
                                    val sec = arrangement.sections.firstOrNull { bar >= it.startBar && bar < it.endBar }
                                    if (sec != null) onSectionTap(sec) else onSectionLongPress(bar)
                                }
                            )
                        }
                        .testTag("arranger_ruler_canvas")
                ) {
                    val visRange = ArrangerTimelineMath.visibleBarRange(
                        horizontalScroll.value.toFloat(), viewportWidthPx, barWidthPx, totalBars
                    )
                    val secH = 22f
                    // Loop highlight on ruler
                    if (normLoop.enabled) {
                        val lx = normLoop.startBar * barWidthPx
                        val lw = (normLoop.endBar - normLoop.startBar) * barWidthPx
                        drawRect(palette.secondary.copy(alpha = 0.24f), Offset(lx, secH), Size(lw, size.height - secH))
                        drawRect(palette.secondary, Offset(lx, secH), Size(lw, 3f))
                    }
                    // Colored sections
                    arrangement.sections.forEach { sec ->
                        if (sec.endBar <= visRange.first || sec.startBar > visRange.last) return@forEach
                        val sx = sec.startBar * barWidthPx
                        val sw = (sec.endBar - sec.startBar) * barWidthPx
                        val col = Color(sec.colorHex)
                        drawRect(col.copy(alpha = 0.28f), Offset(sx, 0f), Size(sw - 1f, secH))
                        drawRect(col, Offset(sx, 0f), Size(sw - 1f, 3.5f))
                        if (sw > 30f) {
                            drawClampedText(textMeasurer, sec.name, sectionLabelStyle, sx + 6f, 4f, (sw - 10f).toInt())
                        }
                    }
                    // Bar ticks & numbers (auto-strided to prevent overlap)
                    val stride = ArrangerTimelineMath.rulerLabelStride(barWidthPx)
                    for (bar in visRange) {
                        val x = bar * barWidthPx
                        val isMajor = (bar % stride) == 0
                        drawLine(
                            color = if (isMajor) palette.border else palette.borderSubtle.copy(alpha = 0.6f),
                            start = Offset(x, secH),
                            end = Offset(x, size.height),
                            strokeWidth = if (isMajor) 1.4f else 0.8f
                        )
                        if (isMajor && barWidthPx * stride >= 24f) {
                            drawClampedText(textMeasurer, "M${bar + 1}", rulerLabelStyle, x + 3f, secH + 4f, (barWidthPx * stride - 4f).toInt())
                        }
                    }
                    // Playhead triangle on ruler
                    val px = playheadBarFloat * barWidthPx
                    drawLine(palette.primary, Offset(px, 0f), Offset(px, size.height), strokeWidth = 2.6f)
                    drawCircle(palette.primary, radius = 4.5f, center = Offset(px, size.height - 4f))
                }

                // Tracks body with single virtualized Canvas (60 FPS even with 200+ clips)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .width(contentWidthDp)
                        .verticalScroll(verticalScroll)
                ) {
                    Canvas(
                        modifier = Modifier
                            .width(contentWidthDp)
                            .height(contentHeightDp)
                            .pointerInput(totalBars, barWidthPx, tracks, arrangement.clips) {
                                detectTapGestures(
                                    onTap = { offset ->
                                        val bar = ArrangerTimelineMath.barAtViewportX(offset.x, 0f, barWidthPx, totalBars)
                                        val rowH = if (tracks.isNotEmpty()) size.height.toFloat() / tracks.size else 0f
                                        val rowIdx = if (rowH > 0f) (offset.y / rowH).toInt().coerceIn(0, tracks.lastIndex) else -1
                                        val track = if (rowIdx in tracks.indices) tracks[rowIdx] else null
                                        val touchedClip = if (track != null) {
                                            clipsByTrack[track.id]?.firstOrNull { bar >= it.startBar && bar < it.endBar }
                                        } else null

                                        if (touchedClip != null && track != null) {
                                            onClipTap(touchedClip, track)
                                        } else {
                                            onSeekToBar(bar)
                                        }
                                    },
                                    onLongPress = { offset ->
                                        val bar = ArrangerTimelineMath.barAtViewportX(offset.x, 0f, barWidthPx, totalBars)
                                        val rowH = if (tracks.isNotEmpty()) size.height.toFloat() / tracks.size else 0f
                                        val rowIdx = if (rowH > 0f) (offset.y / rowH).toInt().coerceIn(0, tracks.lastIndex) else -1
                                        val track = if (rowIdx in tracks.indices) tracks[rowIdx] else null
                                        val touchedClip = if (track != null) {
                                            clipsByTrack[track.id]?.firstOrNull { bar >= it.startBar && bar < it.endBar }
                                        } else null

                                        if (touchedClip != null && track != null) {
                                            onClipLongPress(touchedClip, track)
                                        } else {
                                            onSeekToBar(bar)
                                        }
                                    }
                                )
                            }
                            .testTag("arranger_clips_canvas")
                    ) {
                        val rowH = size.height / tracks.size.coerceAtLeast(1)
                        val visRange = ArrangerTimelineMath.visibleBarRange(
                            horizontalScroll.value.toFloat(), viewportWidthPx, barWidthPx, totalBars
                        )
                        val totalW = size.width

                        // 1. Soft colored section background bands
                        arrangement.sections.forEach { sec ->
                            if (sec.endBar <= visRange.first || sec.startBar > visRange.last) return@forEach
                            val sx = sec.startBar * barWidthPx
                            val sw = (sec.endBar - sec.startBar) * barWidthPx
                            drawRect(Color(sec.colorHex).copy(alpha = 0.055f), Offset(sx, 0f), Size(sw, size.height))
                        }

                        // 2. Vertical bar grid lines (visible range only)
                        for (bar in visRange) {
                            val x = bar * barWidthPx
                            val is4 = (bar % 4) == 0
                            drawLine(
                                color = if (is4) palette.border.copy(alpha = 0.55f) else palette.borderSubtle.copy(alpha = 0.35f),
                                start = Offset(x, 0f),
                                end = Offset(x, size.height),
                                strokeWidth = if (is4) 1.3f else 0.7f
                            )
                        }

                        // 3. Loop overlay band
                        if (normLoop.enabled) {
                            val lx = normLoop.startBar * barWidthPx
                            val lw = (normLoop.endBar - normLoop.startBar) * barWidthPx
                            drawRect(palette.secondary.copy(alpha = 0.09f), Offset(lx, 0f), Size(lw, size.height))
                        }

                        // 4. Track lanes + culled clips
                        tracks.forEachIndexed { rowIdx, track ->
                            val topY = rowIdx * rowH
                            // Lane bottom divider
                            drawLine(palette.borderSubtle.copy(alpha = 0.7f), Offset(0f, topY + rowH), Offset(totalW, topY + rowH), 1f)
                            val rowClips = clipsByTrack[track.id] ?: return@forEachIndexed
                            for (clip in rowClips) {
                                if (!ArrangerTimelineMath.isClipVisible(clip, visRange)) continue
                                drawClipBlock(
                                    clip = clip,
                                    track = track,
                                    topY = topY + 4f,
                                    clipH = (rowH - 8f).coerceAtLeast(10f),
                                    barWidthPx = barWidthPx,
                                    textMeasurer = textMeasurer,
                                    labelStyle = clipLabelStyle
                                )
                            }
                        }

                        // 5. Playhead line across all tracks
                        val px = playheadBarFloat * barWidthPx
                        drawLine(palette.primary, Offset(px, 0f), Offset(px, size.height), strokeWidth = 2.4f)
                    }
                }
            }
        }
    }
}

@Composable
private fun TrackHeaderRow(
    track: ArrangerTrack,
    rowHeight: Dp,
    onClick: () -> Unit
) {
    val palette = LocalStudioPalette.current
    val accent = Color(track.colorHex)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(rowHeight)
            .background(palette.surface.copy(alpha = 0.85f))
            .border(0.5.dp, palette.borderSubtle)
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp)
            .testTag("arranger_track_${track.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(width = 4.dp, height = (rowHeight - 14.dp).coerceAtLeast(16.dp))
                .clip(RoundedCornerShape(2.dp))
                .background(accent)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.name,
                style = MaterialTheme.typography.labelSmall.copy(
                    color = if (track.muted) palette.textMuted else palette.textPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${track.role.label} · ${track.role.studioHint}",
                style = MaterialTheme.typography.labelSmall.copy(color = palette.textMuted, fontSize = 9.sp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (track.muted || track.solo) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp), horizontalAlignment = Alignment.End) {
                if (track.muted) {
                    Text(
                        text = "M",
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = Color(0xFFFF5252),
                            fontWeight = FontWeight.Bold,
                            fontSize = 9.sp
                        )
                    )
                }
                if (track.solo) {
                    Text(
                        text = "S",
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = Color(0xFFFFD600),
                            fontWeight = FontWeight.Bold,
                            fontSize = 9.sp
                        )
                    )
                }
            }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawClipBlock(
    clip: ArrangerClip,
    track: ArrangerTrack,
    topY: Float,
    clipH: Float,
    barWidthPx: Float,
    textMeasurer: TextMeasurer,
    labelStyle: TextStyle
) {
    val cx = clip.startBar * barWidthPx + 1.5f
    val cw = ((clip.endBar - clip.startBar) * barWidthPx - 3f).coerceAtLeast(4f)
    val accent = Color(clip.colorHex ?: track.colorHex)
    val alpha = if (clip.muted || track.muted) 0.22f else 0.72f
    val r = CornerRadius(6f, 6f)

    drawRoundRect(color = accent.copy(alpha = alpha * 0.45f), topLeft = Offset(cx, topY), size = Size(cw, clipH), cornerRadius = r)
    drawRoundRect(color = accent.copy(alpha = alpha), topLeft = Offset(cx, topY), size = Size(cw, 4f), cornerRadius = r)
    drawRoundRect(color = accent.copy(alpha = alpha), topLeft = Offset(cx, topY), size = Size(cw, clipH), cornerRadius = r, style = Stroke(width = 1.2f))

    // Visual content hint depending on clip kind
    if (cw > 18f) {
        val glyphTop = topY + clipH * 0.55f
        val glyphBottom = topY + clipH - 4f
        val glyphH = (glyphBottom - glyphTop).coerceAtLeast(3f)
        when (clip.kind) {
            ArrangerClipKind.PATTERN -> {
                val bars = (cw / 9f).toInt().coerceIn(2, 16)
                val stepW = (cw - 8f) / bars
                for (i in 0 until bars) {
                    val bh = if (i % 4 == 0) glyphH else glyphH * 0.55f
                    drawRect(accent.copy(alpha = alpha * 0.85f), Offset(cx + 4f + i * stepW, glyphBottom - bh), Size((stepW * 0.55f).coerceAtLeast(1.5f), bh))
                }
            }
            ArrangerClipKind.MIDI -> {
                val notes = (cw / 14f).toInt().coerceIn(2, 12)
                val stepW = (cw - 8f) / notes
                for (i in 0 until notes) {
                    val yOff = ((i * 7) % 4) * (glyphH * 0.2f)
                    drawRect(accent.copy(alpha = alpha * 0.9f), Offset(cx + 4f + i * stepW, glyphTop + yOff), Size((stepW * 0.72f).coerceAtLeast(2f), 2.5f))
                }
            }
            ArrangerClipKind.AUDIO -> {
                val bars = (cw / 5f).toInt().coerceIn(3, 28)
                val stepW = (cw - 6f) / bars
                val midY = glyphTop + glyphH * 0.5f
                for (i in 0 until bars) {
                    val amp = ((kotlin.math.sin(i * 1.1) * 0.5 + 0.5).toFloat() * glyphH * 0.45f).coerceAtLeast(1f)
                    drawLine(accent.copy(alpha = alpha * 0.85f), Offset(cx + 3f + i * stepW, midY - amp), Offset(cx + 3f + i * stepW, midY + amp), 1.6f)
                }
            }
        }
    }

    if (cw > 34f && clipH > 20f) {
        drawClampedText(textMeasurer, clip.name, labelStyle, cx + 5f, topY + 5f, (cw - 10f).toInt())
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawClampedText(
    measurer: TextMeasurer,
    text: String,
    style: TextStyle,
    x: Float,
    y: Float,
    maxWidthPx: Int
) {
    if (maxWidthPx <= 8) return
    val layout = measurer.measure(
        text = text,
        style = style,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        constraints = androidx.compose.ui.unit.Constraints(maxWidth = maxWidthPx)
    )
    drawText(layout, topLeft = Offset(x, y))
}
