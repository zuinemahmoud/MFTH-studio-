package com.example.pulseforge.ui.score

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.pulseforge.model.NoteEvent
import com.example.pulseforge.model.PulseForgeProject
import com.example.pulseforge.ui.pianoroll.ScaleHelper
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalStudioPalette
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong

private val NOTE_NAMES = arrayOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")
private val BLACK_KEYS = setOf(1, 3, 6, 8, 10)

private enum class NoteDragMode {
    NONE,
    RESIZE_DURATION,
    MOVE_NOTE
}

/**
 * Interactive Piano Roll Canvas + Velocity Lane:
 * - Tap grid cell to add/remove notes
 * - Drag right edge handle of any note to resize durationTicks (snapped to 24 ticks / 1/16)
 * - Drag body of any note to move pitch + startTick
 * - Drag or tap inside the bottom Velocity Lane to sculpt note velocities (16..127)
 */
@Composable
fun PianoRollCanvas(
    notes: List<NoteEvent>,
    stepCount: Int,
    loopTicks: Long,
    noteDurationTicks: Long,
    scaleIntervals: List<Int>?,
    showVelocityLane: Boolean,
    currentTickProvider: () -> Double,
    onToggleNote: (midi: Int, startTick: Long) -> Unit,
    onReplaceNotes: (List<NoteEvent>) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalStudioPalette.current
    val textMeasurer = rememberTextMeasurer()
    val minMidi = 36 // C2
    val maxMidi = 72 // C5
    val rowCount = maxMidi - minMidi + 1
    val keyColWidthDp = 44.dp
    val labelStyle = remember(palette.textMuted) {
        TextStyle(color = palette.textMuted, fontSize = 8.sp, fontWeight = FontWeight.Bold)
    }

    val latestNotes by rememberUpdatedState(notes)
    val latestLoopTicks by rememberUpdatedState(loopTicks)
    val latestStepCount by rememberUpdatedState(stepCount)

    var draftNotes by remember { mutableStateOf<List<NoteEvent>?>(null) }
    var activeNoteIndex by remember { mutableIntStateOf(-1) }
    var dragMode by remember { mutableStateOf(NoteDragMode.NONE) }
    var dragOriginTick by remember { mutableStateOf(0L) }
    var dragOriginMidi by remember { mutableIntStateOf(60) }
    var dragVelocityTargetIdx by remember { mutableIntStateOf(-1) }

    val displayedNotes = draftNotes ?: notes

    Column(modifier = modifier.fillMaxSize()) {
        Canvas(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .pointerInput(stepCount, loopTicks, noteDurationTicks) {
                    detectTapGestures { offset ->
                        val keyW = keyColWidthDp.toPx()
                        if (offset.x < keyW) return@detectTapGestures
                        val gridW = (size.width - keyW).coerceAtLeast(1f)
                        val rowH = size.height / rowCount.toFloat()
                        val rowIdx = (offset.y / rowH).toInt().coerceIn(0, rowCount - 1)
                        val midi = maxMidi - rowIdx
                        val stepW = gridW / latestStepCount.toFloat()
                        val stepIdx = ((offset.x - keyW) / stepW).toInt().coerceIn(0, latestStepCount - 1)
                        val startTick = stepIdx.toLong() * PulseForgeProject.TICKS_PER_STEP.toLong()
                        onToggleNote(midi, startTick)
                    }
                }
                .pointerInput(stepCount, loopTicks) {
                    detectDragGestures(
                        onDragStart = { start ->
                            val currentList = latestNotes
                            val keyW = keyColWidthDp.toPx()
                            val gridW = (size.width - keyW).coerceAtLeast(1f)
                            val rowH = size.height / rowCount.toFloat()
                            val stepW = gridW / latestStepCount.toFloat()
                            val hitIdx = currentList.indexOfFirst { n ->
                                if (n.midiNote !in minMidi..maxMidi) return@indexOfFirst false
                                val r = maxMidi - n.midiNote
                                val ny = r * rowH
                                val nx = keyW + (n.startTick.toFloat() / latestLoopTicks.toFloat()) * gridW
                                val nw = ((n.durationTicks.toFloat() / latestLoopTicks.toFloat()) * gridW)
                                    .coerceAtLeast(stepW * 0.7f)
                                start.x in (nx - 8f)..(nx + nw + 16f) &&
                                    start.y in (ny - 6f)..(ny + rowH + 6f)
                            }
                            if (hitIdx >= 0) {
                                val n = currentList[hitIdx]
                                val nx = keyW + (n.startTick.toFloat() / latestLoopTicks.toFloat()) * gridW
                                val nw = ((n.durationTicks.toFloat() / latestLoopTicks.toFloat()) * gridW)
                                    .coerceAtLeast(stepW * 0.7f)
                                val handleThreshold = (nw * 0.35f).coerceIn(10f, 26f)
                                dragMode = if (start.x >= nx + nw - handleThreshold) {
                                    NoteDragMode.RESIZE_DURATION
                                } else {
                                    NoteDragMode.MOVE_NOTE
                                }
                                activeNoteIndex = hitIdx
                                dragOriginTick = n.startTick
                                dragOriginMidi = n.midiNote
                                draftNotes = currentList
                            } else {
                                activeNoteIndex = -1
                                dragMode = NoteDragMode.NONE
                            }
                        },
                        onDrag = { change, _ ->
                            val list = draftNotes ?: return@detectDragGestures
                            val idx = activeNoteIndex
                            if (idx !in list.indices || dragMode == NoteDragMode.NONE) return@detectDragGestures
                            change.consume()

                            val keyW = keyColWidthDp.toPx()
                            val gridW = (size.width - keyW).coerceAtLeast(1f)
                            val rowH = size.height / rowCount.toFloat()
                            val ticksSnap = PulseForgeProject.TICKS_PER_STEP.toLong()
                            val n = list[idx]

                            val updatedNote = when (dragMode) {
                                NoteDragMode.RESIZE_DURATION -> {
                                    val xStart = keyW + (n.startTick.toFloat() / latestLoopTicks.toFloat()) * gridW
                                    val rawW = (change.position.x - xStart).coerceAtLeast(4f)
                                    val rawTicks = (rawW / gridW) * latestLoopTicks.toFloat()
                                    val snappedDur = ((rawTicks / ticksSnap).roundToLong() * ticksSnap)
                                        .coerceIn(ticksSnap, (latestLoopTicks - n.startTick).coerceAtLeast(ticksSnap))
                                    n.copy(durationTicks = snappedDur)
                                }
                                NoteDragMode.MOVE_NOTE -> {
                                    val rowIdx = (change.position.y / rowH).toInt().coerceIn(0, rowCount - 1)
                                    val newMidi = (maxMidi - rowIdx).coerceIn(minMidi, maxMidi)
                                    val frac = ((change.position.x - keyW) / gridW).coerceIn(0f, 1f)
                                    val rawStart = frac * latestLoopTicks.toFloat()
                                    val snappedStart = ((rawStart / ticksSnap).roundToLong() * ticksSnap)
                                        .coerceIn(0L, (latestLoopTicks - n.durationTicks).coerceAtLeast(0L))
                                    n.copy(midiNote = newMidi, startTick = snappedStart)
                                }
                                NoteDragMode.NONE -> n
                            }
                            val mutable = list.toMutableList()
                            mutable[idx] = updatedNote
                            draftNotes = mutable
                        },
                        onDragEnd = {
                            draftNotes?.let { committed ->
                                onReplaceNotes(committed.distinctBy { it.midiNote to it.startTick })
                            }
                            draftNotes = null
                            activeNoteIndex = -1
                            dragMode = NoteDragMode.NONE
                        },
                        onDragCancel = {
                            draftNotes = null
                            activeNoteIndex = -1
                            dragMode = NoteDragMode.NONE
                        }
                    )
                }
                .testTag("piano_roll_canvas")
        ) {
            val keyW = keyColWidthDp.toPx()
            val gridW = (size.width - keyW).coerceAtLeast(1f)
            val rowH = size.height / rowCount.toFloat()
            val stepW = gridW / stepCount.toFloat()
            val corner = CornerRadius(4.dp.toPx(), 4.dp.toPx())
            val stroke = Stroke(width = 1.dp.toPx())

            // Draw rows & piano keys
            for (r in 0 until rowCount) {
                val midi = maxMidi - r
                val pc = ((midi % 12) + 12) % 12
                val isBlack = pc in BLACK_KEYS
                val isC = pc == 0
                val inScale = scaleIntervals == null || ScaleHelper.isNoteInScale(midi, 0, scaleIntervals)
                val y = r * rowH

                drawRect(
                    color = when {
                        isC -> palette.primary.copy(alpha = 0.08f)
                        scaleIntervals != null && inScale -> palette.positive.copy(alpha = 0.08f)
                        isBlack -> palette.background
                        else -> palette.stepOdd.copy(alpha = 0.72f)
                    },
                    topLeft = Offset(keyW, y),
                    size = Size(gridW, rowH)
                )
                drawLine(
                    color = if (isC) palette.primary.copy(alpha = 0.35f) else palette.borderSubtle.copy(alpha = 0.6f),
                    start = Offset(0f, y + rowH),
                    end = Offset(size.width, y + rowH),
                    strokeWidth = if (isC) 1.4f else 0.7f
                )

                drawRect(
                    color = if (isBlack) palette.console else palette.surfaceElevated,
                    topLeft = Offset(0f, y),
                    size = Size(keyW - 1f, rowH)
                )
                if (isC || (rowH >= 14f && pc in intArrayOf(0, 4, 7))) {
                    val oct = (midi / 12) - 1
                    val measured = textMeasurer.measure("${NOTE_NAMES[pc]}$oct", labelStyle)
                    if (measured.size.height <= rowH + 2f) {
                        drawText(
                            measured,
                            topLeft = Offset(6f, y + (rowH - measured.size.height) * 0.5f)
                        )
                    }
                }
            }

            // Vertical beat/bar grid lines
            for (s in 0..stepCount) {
                val x = keyW + s * stepW
                val isBar = s % 16 == 0
                val isBeat = s % 4 == 0
                drawLine(
                    color = when {
                        isBar -> palette.primary.copy(alpha = 0.55f)
                        isBeat -> palette.border
                        else -> palette.borderSubtle.copy(alpha = 0.45f)
                    },
                    start = Offset(x, 0f),
                    end = Offset(x, size.height),
                    strokeWidth = if (isBar) 1.8f else if (isBeat) 1.1f else 0.6f
                )
            }

            // Draw notes + resize handle tick
            displayedNotes.forEachIndexed { idx, n ->
                if (n.midiNote in minMidi..maxMidi) {
                    val r = maxMidi - n.midiNote
                    val y = r * rowH + 1.dp.toPx()
                    val x = keyW + (n.startTick.toFloat() / loopTicks.toFloat()) * gridW
                    val w = ((n.durationTicks.toFloat() / loopTicks.toFloat()) * gridW).coerceAtLeast(stepW * 0.7f)
                    val h = (rowH - 2.dp.toPx()).coerceAtLeast(4f)
                    val velAlpha = (0.45f + (n.velocity / 127f) * 0.55f).coerceIn(0.45f, 1f)
                    val isDragging = idx == activeNoteIndex || idx == dragVelocityTargetIdx
                    val fill = when {
                        isDragging -> palette.positive
                        n.midiNote >= 60 -> palette.primary
                        else -> palette.secondary
                    }
                    drawRoundRect(
                        color = fill.copy(alpha = velAlpha),
                        topLeft = Offset(x, y),
                        size = Size(w, h),
                        cornerRadius = corner
                    )
                    drawRoundRect(
                        color = if (isDragging) palette.textPrimary else Color.White.copy(alpha = 0.55f),
                        topLeft = Offset(x, y),
                        size = Size(w, h),
                        cornerRadius = corner,
                        style = stroke
                    )
                    // Right-edge resize grip indicator
                    val gripX = (x + w - 4.dp.toPx()).coerceAtLeast(x + 2f)
                    drawLine(
                        color = if (isDragging) palette.textPrimary else palette.background.copy(alpha = 0.85f),
                        start = Offset(gripX, y + 2.dp.toPx()),
                        end = Offset(gripX, y + h - 2.dp.toPx()),
                        strokeWidth = 2.dp.toPx()
                    )
                }
            }

            // Draw-phase playhead
            val tick = currentTickProvider()
            val playFrac = (((tick % loopTicks) + loopTicks) % loopTicks / loopTicks.toDouble()).toFloat()
            val playX = keyW + playFrac * gridW
            drawLine(
                color = palette.secondary,
                start = Offset(playX, 0f),
                end = Offset(playX, size.height),
                strokeWidth = 2.6f
            )
            drawRect(
                color = palette.secondary.copy(alpha = 0.14f),
                topLeft = Offset((playX - stepW * 0.1f).coerceAtLeast(keyW), 0f),
                size = Size(stepW * 0.25f, size.height)
            )
        }

        if (showVelocityLane) {
            HorizontalDivider(thickness = 1.dp, color = palette.border)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(68.dp)
                    .background(palette.console)
                    .testTag("piano_roll_velocity_lane"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .padding(horizontal = 4.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(palette.surface)
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    contentAlignment = Alignment.Center
                ) {
                    val activeVel = displayedNotes.getOrNull(dragVelocityTargetIdx)?.velocity
                    Text(
                        text = if (activeVel != null) "VEL\n$activeVel" else "VEL",
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = palette.secondary,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold
                        )
                    )
                }

                Canvas(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize()
                        .pointerInput(loopTicks) {
                            fun updateVelocityAt(xPos: Float, yPos: Float, commitImmediately: Boolean) {
                                val list = draftNotes ?: latestNotes
                                if (list.isEmpty()) return
                                val gridW = size.width.toFloat().coerceAtLeast(1f)
                                val fracX = (xPos / gridW).coerceIn(0f, 1f)
                                val targetTick = fracX * latestLoopTicks.toFloat()
                                val nearestIdx = list.indices.minByOrNull { i ->
                                    abs(list[i].startTick.toFloat() - targetTick)
                                } ?: return
                                val distPx = abs((list[nearestIdx].startTick.toFloat() / latestLoopTicks.toFloat()) * gridW - xPos)
                                if (distPx > 42f && dragVelocityTargetIdx < 0) return
                                val chosenIdx = if (dragVelocityTargetIdx in list.indices) dragVelocityTargetIdx else nearestIdx
                                dragVelocityTargetIdx = chosenIdx
                                val vel = ((1f - (yPos / size.height.toFloat()).coerceIn(0f, 1f)) * 127f)
                                    .roundToInt()
                                    .coerceIn(16, 127)
                                val mut = list.toMutableList()
                                mut[chosenIdx] = mut[chosenIdx].copy(velocity = vel)
                                if (commitImmediately) {
                                    onReplaceNotes(mut)
                                    draftNotes = null
                                    dragVelocityTargetIdx = -1
                                } else {
                                    draftNotes = mut
                                }
                            }
                            detectTapGestures { offset ->
                                updateVelocityAt(offset.x, offset.y, commitImmediately = true)
                            }
                        }
                        .pointerInput(loopTicks) {
                            detectDragGestures(
                                onDragStart = { start ->
                                    val list = latestNotes
                                    if (list.isEmpty()) return@detectDragGestures
                                    val gridW = size.width.toFloat().coerceAtLeast(1f)
                                    val targetTick = ((start.x / gridW).coerceIn(0f, 1f)) * latestLoopTicks.toFloat()
                                    dragVelocityTargetIdx = list.indices.minByOrNull { i ->
                                        abs(list[i].startTick.toFloat() - targetTick)
                                    } ?: -1
                                    if (dragVelocityTargetIdx >= 0) {
                                        draftNotes = list
                                    }
                                },
                                onDrag = { change, _ ->
                                    val list = draftNotes ?: return@detectDragGestures
                                    val idx = dragVelocityTargetIdx
                                    if (idx !in list.indices) return@detectDragGestures
                                    change.consume()
                                    val vel = ((1f - (change.position.y / size.height.toFloat()).coerceIn(0f, 1f)) * 127f)
                                        .roundToInt()
                                        .coerceIn(16, 127)
                                    val mut = list.toMutableList()
                                    mut[idx] = mut[idx].copy(velocity = vel)
                                    draftNotes = mut
                                },
                                onDragEnd = {
                                    draftNotes?.let { onReplaceNotes(it) }
                                    draftNotes = null
                                    dragVelocityTargetIdx = -1
                                },
                                onDragCancel = {
                                    draftNotes = null
                                    dragVelocityTargetIdx = -1
                                }
                            )
                        }
                        .testTag("piano_roll_velocity_canvas")
                ) {
                    val w = size.width.coerceAtLeast(1f)
                    val h = size.height.coerceAtLeast(1f)
                    // 50% and 75% reference lines
                    drawLine(palette.borderSubtle, Offset(0f, h * 0.5f), Offset(w, h * 0.5f), strokeWidth = 0.8f)
                    drawLine(palette.borderSubtle.copy(alpha = 0.5f), Offset(0f, h * 0.25f), Offset(w, h * 0.25f), strokeWidth = 0.6f)

                    displayedNotes.forEachIndexed { idx, n ->
                        val x = (n.startTick.toFloat() / loopTicks.toFloat()) * w
                        val barH = ((n.velocity / 127f) * (h - 8f)).coerceAtLeast(6f)
                        val isTarget = idx == dragVelocityTargetIdx || idx == activeNoteIndex
                        val color = when {
                            isTarget -> palette.positive
                            n.midiNote >= 60 -> palette.primary
                            else -> palette.secondary
                        }
                        drawLine(
                            color = color,
                            start = Offset(x, h - 2f),
                            end = Offset(x, h - 2f - barH),
                            strokeWidth = 3.5.dp.toPx()
                        )
                        drawCircle(
                            color = color,
                            radius = if (isTarget) 5.dp.toPx() else 3.5.dp.toPx(),
                            center = Offset(x, h - 2f - barH)
                        )
                    }
                }
            }
        }
    }
}
