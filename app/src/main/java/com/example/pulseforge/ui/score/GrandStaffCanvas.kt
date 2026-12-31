package com.example.pulseforge.ui.score

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.pulseforge.model.NoteEvent
import com.example.ui.theme.LocalStudioPalette
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.roundToLong

@Composable
fun GrandStaffCanvas(
    selectedChannelId: String,
    notes: List<NoteEvent>,
    stepCount: Int,
    loopTicks: Long,
    noteDurationTicks: Long,
    currentTickProvider: () -> Double,
    onSetChannelNotes: (channelId: String, notes: List<NoteEvent>) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalStudioPalette.current
    val midiToDiatonic = remember {
        mapOf(
            0 to 0, 1 to 0, 2 to 1, 3 to 1, 4 to 2, 5 to 3, 6 to 3,
            7 to 4, 8 to 4, 9 to 5, 10 to 5, 11 to 6
        )
    }

    fun midiToStaffStep(midi: Int): Int {
        val octave = (midi / 12) - 1
        val pc = ((midi % 12) + 12) % 12
        return octave * 7 + (midiToDiatonic[pc] ?: 0) - (4 * 7)
    }

    val whiteScale = remember { intArrayOf(0, 2, 4, 5, 7, 9, 11) }
    fun staffStepToMidi(stepFromC4: Int): Int {
        val total = 4 * 7 + stepFromC4
        val oct = floor(total / 7.0).toInt()
        val degree = ((total % 7) + 7) % 7
        return ((oct + 1) * 12 + whiteScale[degree]).coerceIn(36, 84)
    }

    Box(modifier = modifier.fillMaxSize()) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(selectedChannelId, notes, loopTicks, noteDurationTicks) {
                    detectTapGestures { offset ->
                        val padL = 70f
                        val padR = 24f
                        val w = (size.width - padL - padR).coerceAtLeast(1f)
                        val midY = size.height * 0.5f
                        val lineGap = (size.height / 18f).coerceIn(14f, 26f)
                        val halfStep = lineGap * 0.5f

                        val tNorm = ((offset.x - padL) / w).coerceIn(0f, 1f)
                        val snappedTick = ((tNorm * loopTicks) / 48f).roundToLong() * 48L
                        val stepFromC4 = ((midY - offset.y) / halfStep).roundToInt().coerceIn(-12, 12)
                        val targetMidi = staffStepToMidi(stepFromC4)

                        val existing = notes.firstOrNull {
                            abs(it.startTick - snappedTick) <= 24L && abs(it.midiNote - targetMidi) <= 1
                        }
                        val nextNotes = if (existing != null) {
                            notes - existing
                        } else {
                            notes + NoteEvent(
                                midiNote = targetMidi,
                                startTick = snappedTick.coerceIn(0L, (loopTicks - 48L).coerceAtLeast(0L)),
                                durationTicks = noteDurationTicks,
                                velocity = 104
                            )
                        }
                        onSetChannelNotes(selectedChannelId, nextNotes)
                    }
                }
                .testTag("score_staff_canvas")
        ) {
            val padL = 70f
            val padR = 24f
            val w = (size.width - padL - padR).coerceAtLeast(1f)
            val midY = size.height * 0.5f
            val lineGap = (size.height / 18f).coerceIn(14f, 26f)
            val halfStep = lineGap * 0.5f

            for (step in intArrayOf(2, 4, 6, 8, 10)) {
                val y = midY - step * halfStep
                drawLine(palette.border.copy(alpha = 0.9f), Offset(20f, y), Offset(size.width - padR, y), strokeWidth = 1.6f)
            }
            for (step in intArrayOf(-10, -8, -6, -4, -2)) {
                val y = midY - step * halfStep
                drawLine(palette.border.copy(alpha = 0.9f), Offset(20f, y), Offset(size.width - padR, y), strokeWidth = 1.6f)
            }

            val bars = (stepCount / 16).coerceAtLeast(1)
            for (b in 0..bars) {
                val x = padL + (b.toFloat() / bars.toFloat()) * w
                drawLine(palette.primary.copy(alpha = 0.35f), Offset(x, midY - 10 * halfStep), Offset(x, midY + 10 * halfStep), strokeWidth = 2f)
            }

            notes.forEach { n ->
                val step = midiToStaffStep(n.midiNote)
                val x = padL + (n.startTick.toFloat() / loopTicks.toFloat()) * w
                val y = midY - step * halfStep
                val noteColor = if (step >= 0) palette.primary else palette.secondary
                if (step == 0) {
                    drawLine(palette.textSecondary, Offset(x - 14f, y), Offset(x + 14f, y), strokeWidth = 1.5f)
                }
                drawOval(
                    color = noteColor,
                    topLeft = Offset(x - 9f, y - 6.5f),
                    size = Size(18f, 13f)
                )
                val stemDir = if (step >= 6) 1f else -1f
                val stemX = if (stemDir < 0) x + 8.5f else x - 8.5f
                drawLine(
                    color = noteColor,
                    start = Offset(stemX, y),
                    end = Offset(stemX, y + stemDir * lineGap * 2.2f),
                    strokeWidth = 2.2f
                )
            }

            val tick = currentTickProvider()
            val playFrac = (((tick % loopTicks) + loopTicks) % loopTicks / loopTicks.toDouble()).toFloat()
            val playX = padL + playFrac * w
            drawLine(palette.secondary, Offset(playX, midY - 11 * halfStep), Offset(playX, midY + 11 * halfStep), strokeWidth = 2.5f)
        }

        Text("𝄞", fontSize = 36.sp, color = palette.primary, modifier = Modifier.align(Alignment.CenterStart).padding(start = 24.dp, bottom = 78.dp))
        Text("𝄢", fontSize = 32.sp, color = palette.secondary, modifier = Modifier.align(Alignment.CenterStart).padding(start = 26.dp, top = 80.dp))
    }
}
