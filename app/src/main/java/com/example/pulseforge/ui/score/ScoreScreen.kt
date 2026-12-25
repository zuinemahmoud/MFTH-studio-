package com.example.pulseforge.ui.score

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.pulseforge.audio.AudioTelemetrySnapshot
import com.example.pulseforge.model.NoteEvent
import com.example.pulseforge.model.PulseForgeProject
import com.example.ui.theme.ConsoleSlate
import com.example.ui.theme.CyberAmber
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.NeonMint
import com.example.ui.theme.RackBorder
import com.example.ui.theme.RackBorderSubtle
import com.example.ui.theme.RackSurface
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VoidBlack
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/**
 * Synchronized grand staff score viewer & simple tap editor (treble + bass clefs).
 * Directly reads and mutates activePattern.channelNotes via the unified command layer.
 */
@Composable
fun ScoreScreen(
    project: PulseForgeProject,
    telemetry: AudioTelemetrySnapshot,
    onSetChannelNotes: (channelId: String, notes: List<NoteEvent>) -> Unit,
    onOpenExport: () -> Unit,
    modifier: Modifier = Modifier
) {
    val pattern = project.activePattern
    val noteChannelIds = remember(project.channels, pattern.channelNotes) {
        (pattern.channelNotes.keys + listOf("melody")).distinct()
    }
    var selectedChannelId by remember(noteChannelIds) {
        mutableStateOf(noteChannelIds.first())
    }
    var noteDurationTicks by remember { mutableLongStateOf(96L) } // quarter note default

    val notes = pattern.channelNotes[selectedChannelId].orEmpty()
    val loopTicks = (pattern.stepCount * PulseForgeProject.TICKS_PER_STEP).toLong().coerceAtLeast(384L)

    // Diatonic staff mapping helper (MIDI -> staff vertical slot around C4 middle line)
    val midiToDiatonic = remember {
        mapOf(
            0 to 0, 1 to 0, 2 to 1, 3 to 1, 4 to 2, 5 to 3, 6 to 3,
            7 to 4, 8 to 4, 9 to 5, 10 to 5, 11 to 6
        )
    }

    fun midiToStaffStep(midi: Int): Int {
        val octave = (midi / 12) - 1
        val pc = ((midi % 12) + 12) % 12
        return octave * 7 + (midiToDiatonic[pc] ?: 0) - (4 * 7) // 0 = C4
    }

    val whiteScale = intArrayOf(0, 2, 4, 5, 7, 9, 11)
    fun staffStepToMidi(stepFromC4: Int): Int {
        val total = 4 * 7 + stepFromC4
        val oct = kotlin.math.floor(total / 7.0).toInt()
        val degree = ((total % 7) + 7) % 7
        return ((oct + 1) * 12 + whiteScale[degree]).coerceIn(36, 84)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Header & tools
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(ConsoleSlate)
                .border(1.dp, RackBorder, RoundedCornerShape(10.dp))
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(Icons.Filled.MusicNote, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(18.dp))
            Text(
                text = "PARTITION · ${project.timeSignature.numerator}/${project.timeSignature.denominator}",
                style = MaterialTheme.typography.labelLarge.copy(color = ElectricCyan, fontWeight = FontWeight.Bold)
            )
            Row(
                modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                noteChannelIds.forEach { chId ->
                    val sel = chId == selectedChannelId
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .height(34.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (sel) CyberAmber.copy(alpha = 0.22f) else RackSurface)
                            .border(1.dp, if (sel) CyberAmber else RackBorderSubtle, RoundedCornerShape(6.dp))
                            .clickable { selectedChannelId = chId }
                            .padding(horizontal = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(chId, style = MaterialTheme.typography.labelSmall.copy(color = if (sel) CyberAmber else TextSecondary, fontWeight = FontWeight.Bold))
                    }
                }
            }

            listOf("Blanche" to 192L, "Noire" to 96L, "Croche" to 48L).forEach { (label, dur) ->
                val sel = noteDurationTicks == dur
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .height(34.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (sel) NeonMint.copy(alpha = 0.2f) else RackSurface)
                        .border(1.dp, if (sel) NeonMint else RackBorderSubtle, RoundedCornerShape(6.dp))
                        .clickable { noteDurationTicks = dur }
                        .padding(horizontal = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(label, style = MaterialTheme.typography.labelSmall.copy(color = if (sel) NeonMint else TextSecondary, fontSize = 10.sp))
                }
            }

            Row(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .height(36.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(ElectricCyan.copy(alpha = 0.16f))
                    .border(1.dp, ElectricCyan, RoundedCornerShape(7.dp))
                    .clickable(onClick = onOpenExport)
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(Icons.Filled.Download, contentDescription = "Export MusicXML", tint = ElectricCyan, modifier = Modifier.size(14.dp))
                Text("MusicXML", style = MaterialTheme.typography.labelSmall.copy(color = ElectricCyan, fontWeight = FontWeight.Bold))
            }
        }

        // Grand Staff Canvas (Treble + Bass)
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(VoidBlack)
                .border(1.dp, RackBorder, RoundedCornerShape(10.dp))
        ) {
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
                                kotlin.math.abs(it.startTick - snappedTick) <= 24L && kotlin.math.abs(it.midiNote - targetMidi) <= 1
                            }
                            val nextNotes = if (existing != null) {
                                notes - existing
                            } else {
                                notes + NoteEvent(
                                    midiNote = targetMidi,
                                    startTick = snappedTick.coerceIn(0L, loopTicks - 48L),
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

                // Treble staff lines (E4..F5 -> steps +2, +4, +6, +8, +10 from C4)
                for (step in intArrayOf(2, 4, 6, 8, 10)) {
                    val y = midY - step * halfStep
                    drawLine(RackBorder.copy(alpha = 0.9f), Offset(20f, y), Offset(size.width - padR, y), strokeWidth = 1.6f)
                }
                // Bass staff lines (G2..A3 -> steps -10, -8, -6, -4, -2 from C4)
                for (step in intArrayOf(-10, -8, -6, -4, -2)) {
                    val y = midY - step * halfStep
                    drawLine(RackBorder.copy(alpha = 0.9f), Offset(20f, y), Offset(size.width - padR, y), strokeWidth = 1.6f)
                }

                // Vertical barlines
                val bars = (pattern.stepCount / 16).coerceAtLeast(1)
                for (b in 0..bars) {
                    val x = padL + (b.toFloat() / bars.toFloat()) * w
                    drawLine(ElectricCyan.copy(alpha = 0.35f), Offset(x, midY - 10 * halfStep), Offset(x, midY + 10 * halfStep), strokeWidth = 2f)
                }

                // Notes
                notes.forEach { n ->
                    val step = midiToStaffStep(n.midiNote)
                    val x = padL + (n.startTick.toFloat() / loopTicks.toFloat()) * w
                    val y = midY - step * halfStep
                    val noteColor = if (step >= 0) ElectricCyan else CyberAmber

                    // Ledger line for Middle C4
                    if (step == 0) {
                        drawLine(TextSecondary, Offset(x - 14f, y), Offset(x + 14f, y), strokeWidth = 1.5f)
                    }

                    // Notehead oval
                    drawOval(
                        color = noteColor,
                        topLeft = Offset(x - 9f, y - 6.5f),
                        size = Size(18f, 13f)
                    )
                    // Stem
                    val stemDir = if (step >= 6) 1f else -1f
                    val stemX = if (stemDir < 0) x + 8.5f else x - 8.5f
                    drawLine(
                        color = noteColor,
                        start = Offset(stemX, y),
                        end = Offset(stemX, y + stemDir * lineGap * 2.2f),
                        strokeWidth = 2.2f
                    )
                }

                // Synchronized Playhead
                val playFrac = (((telemetry.currentTick % loopTicks) + loopTicks) % loopTicks / loopTicks.toDouble()).toFloat()
                val playX = padL + playFrac * w
                drawLine(CyberAmber, Offset(playX, midY - 11 * halfStep), Offset(playX, midY + 11 * halfStep), strokeWidth = 2.5f)
            }

            // Clef indicators on left margin
            Text("𝄞", fontSize = 36.sp, color = ElectricCyan, modifier = Modifier.align(Alignment.CenterStart).padding(start = 24.dp, bottom = 78.dp))
            Text("𝄢", fontSize = 32.sp, color = CyberAmber, modifier = Modifier.align(Alignment.CenterStart).padding(start = 26.dp, top = 80.dp))
            Text(
                text = "Touchez la portée pour ajouter / supprimer une note · ${notes.size} note(s)",
                style = MaterialTheme.typography.labelSmall.copy(color = TextMuted, fontSize = 10.sp),
                modifier = Modifier.align(Alignment.BottomCenter).padding(6.dp)
            )
        }
    }
}
