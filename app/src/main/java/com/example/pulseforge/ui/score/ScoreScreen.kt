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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.example.pulseforge.audio.AudioTelemetrySnapshot
import com.example.pulseforge.model.NoteEvent
import com.example.pulseforge.model.PulseForgeProject
import com.example.pulseforge.ui.pianoroll.ScaleHelper
import com.example.ui.theme.LocalStudioPalette
import kotlin.math.roundToInt
import kotlin.math.roundToLong

private enum class ScoreViewMode(val label: String) {
    PIANO_ROLL("Piano Roll"),
    STAFF("Portée")
}

private val NOTE_NAMES = arrayOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")
private val BLACK_KEYS = setOf(1, 3, 6, 8, 10)

/**
 * Dual-mode ultra-fluid Canvas Piano Roll + Grand Staff score editor.
 * Reads playback tick exclusively inside the DrawScope lambda so the playhead
 * glides smoothly without recomposing the screen.
 */
@Composable
fun ScoreScreen(
    project: PulseForgeProject,
    telemetry: AudioTelemetrySnapshot,
    onSetChannelNotes: (channelId: String, notes: List<NoteEvent>) -> Unit,
    onOpenExport: () -> Unit,
    currentTickProvider: () -> Double = { telemetry.currentTick },
    onOpenContextualActions: () -> Unit = {},
    canUndo: Boolean = false,
    canRedo: Boolean = false,
    onUndo: () -> Unit = {},
    onRedo: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val palette = LocalStudioPalette.current
    val pattern = project.activePattern
    val noteChannelIds = remember(project.channels, pattern.channelNotes) {
        (pattern.channelNotes.keys + listOf("melody", "bass")).distinct()
    }
    var selectedChannelId by remember(noteChannelIds) {
        mutableStateOf(noteChannelIds.first())
    }
    var noteDurationTicks by remember { mutableLongStateOf(48L) } // 1/8 note default
    var viewMode by remember { mutableStateOf(ScoreViewMode.PIANO_ROLL) }
    var showTemplatesDialog by remember { mutableStateOf(false) }
    var scaleIndex by remember { mutableIntStateOf(0) } // 0 = Chromatique (no highlight filter)
    val activeScale = ScaleHelper.scales[scaleIndex.coerceIn(0, ScaleHelper.scales.lastIndex)]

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
        return octave * 7 + (midiToDiatonic[pc] ?: 0) - (4 * 7)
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
                .horizontalScroll(rememberScrollState())
                .clip(RoundedCornerShape(10.dp))
                .background(palette.console)
                .border(1.dp, palette.border, RoundedCornerShape(10.dp))
                .padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(Icons.Filled.MusicNote, contentDescription = null, tint = palette.primary, modifier = Modifier.size(18.dp))

            // Mode toggle: Piano Roll vs Grand Staff
            ScoreViewMode.entries.forEach { mode ->
                val active = viewMode == mode
                Row(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .height(48.dp)
                        .padding(vertical = 6.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (active) palette.primary.copy(alpha = 0.22f) else palette.surface)
                        .border(1.dp, if (active) palette.primary else palette.borderSubtle, RoundedCornerShape(6.dp))
                        .clickable { viewMode = mode }
                        .padding(horizontal = 10.dp)
                        .testTag("score_mode_${mode.name.lowercase()}"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = if (mode == ScoreViewMode.PIANO_ROLL) Icons.Filled.GridView else Icons.Filled.MusicNote,
                        contentDescription = mode.label,
                        tint = if (active) palette.primary else palette.textSecondary,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = mode.label,
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = if (active) palette.primary else palette.textSecondary,
                            fontWeight = FontWeight.Bold
                        )
                    )
                }
            }

            // Channel pills
            noteChannelIds.forEach { chId ->
                val sel = chId == selectedChannelId
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .height(48.dp)
                        .padding(vertical = 6.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (sel) palette.secondary.copy(alpha = 0.22f) else palette.surface)
                        .border(1.dp, if (sel) palette.secondary else palette.borderSubtle, RoundedCornerShape(6.dp))
                        .clickable { selectedChannelId = chId }
                        .padding(horizontal = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        chId,
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = if (sel) palette.secondary else palette.textSecondary,
                            fontWeight = FontWeight.Bold
                        )
                    )
                }
            }

            // Duration pills
            listOf("1/2" to 192L, "1/4" to 96L, "1/8" to 48L, "1/16" to 24L).forEach { (label, dur) ->
                val sel = noteDurationTicks == dur
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .height(48.dp)
                        .padding(vertical = 6.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (sel) palette.positive.copy(alpha = 0.2f) else palette.surface)
                        .border(1.dp, if (sel) palette.positive else palette.borderSubtle, RoundedCornerShape(6.dp))
                        .clickable { noteDurationTicks = dur }
                        .padding(horizontal = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        label,
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = if (sel) palette.positive else palette.textSecondary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    )
                }
            }

            // Undo / Redo
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .height(48.dp)
                    .padding(vertical = 6.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(palette.surfaceElevated)
                    .border(1.dp, if (canUndo) palette.primary.copy(alpha = 0.6f) else palette.borderSubtle, RoundedCornerShape(7.dp))
                    .clickable(enabled = canUndo, onClick = onUndo)
                    .padding(horizontal = 8.dp)
                    .testTag("score_undo_button"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.Undo,
                    contentDescription = "Annuler partition",
                    tint = if (canUndo) palette.primary else palette.textMuted.copy(alpha = 0.4f),
                    modifier = Modifier.size(16.dp)
                )
            }
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .height(48.dp)
                    .padding(vertical = 6.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(palette.surfaceElevated)
                    .border(1.dp, if (canRedo) palette.primary.copy(alpha = 0.6f) else palette.borderSubtle, RoundedCornerShape(7.dp))
                    .clickable(enabled = canRedo, onClick = onRedo)
                    .padding(horizontal = 8.dp)
                    .testTag("score_redo_button"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.Redo,
                    contentDescription = "Rétablir partition",
                    tint = if (canRedo) palette.primary else palette.textMuted.copy(alpha = 0.4f),
                    modifier = Modifier.size(16.dp)
                )
            }

            // Quick note actions (-1 oct, +1 oct, -1 st, +1 st, Quantifier, Humanizer, Doubler)
            listOf(
                "-8ve" to {
                    if (notes.isNotEmpty()) {
                        onSetChannelNotes(selectedChannelId, notes.map { it.copy(midiNote = (it.midiNote - 12).coerceIn(24, 96)) })
                    }
                },
                "+8ve" to {
                    if (notes.isNotEmpty()) {
                        onSetChannelNotes(selectedChannelId, notes.map { it.copy(midiNote = (it.midiNote + 12).coerceIn(24, 96)) })
                    }
                },
                "-1st" to {
                    if (notes.isNotEmpty()) {
                        onSetChannelNotes(selectedChannelId, notes.map { it.copy(midiNote = (it.midiNote - 1).coerceIn(24, 96)) })
                    }
                },
                "+1st" to {
                    if (notes.isNotEmpty()) {
                        onSetChannelNotes(selectedChannelId, notes.map { it.copy(midiNote = (it.midiNote + 1).coerceIn(24, 96)) })
                    }
                },
                "Quant." to {
                    if (notes.isNotEmpty()) {
                        val grid = noteDurationTicks.coerceAtLeast(24L)
                        onSetChannelNotes(selectedChannelId, notes.map {
                            val snapped = ((it.startTick.toDouble() / grid).roundToLong() * grid)
                                .coerceIn(0L, (loopTicks - it.durationTicks).coerceAtLeast(0L))
                            it.copy(startTick = snapped)
                        })
                    }
                },
                "Human." to {
                    if (notes.isNotEmpty()) {
                        val offsets = intArrayOf(-12, 8, -5, 14, -9, 10, -4, 6)
                        onSetChannelNotes(
                            selectedChannelId,
                            notes.mapIndexed { idx, n ->
                                val delta = offsets[idx % offsets.size]
                                n.copy(velocity = (n.velocity + delta).coerceIn(36, 127))
                            }
                        )
                    }
                },
                "×2" to {
                    if (notes.isNotEmpty()) {
                        val half = (loopTicks / 2L).coerceAtLeast(96L)
                        val doubled = notes + notes.mapNotNull { n ->
                            val shifted = n.startTick + half
                            if (shifted < loopTicks) n.copy(startTick = shifted) else null
                        }
                        onSetChannelNotes(selectedChannelId, doubled.distinctBy { it.midiNote to it.startTick })
                    }
                }
            ).forEach { (label, action) ->
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .height(48.dp)
                        .padding(vertical = 6.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(palette.surface)
                        .border(1.dp, palette.borderSubtle, RoundedCornerShape(6.dp))
                        .clickable(enabled = notes.isNotEmpty(), onClick = action)
                        .padding(horizontal = 8.dp)
                        .testTag("score_quick_${label.lowercase().replace("+", "plus").replace("-", "minus").replace(".", "").replace("×", "x")}"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        label,
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = if (notes.isNotEmpty()) palette.textPrimary else palette.textMuted,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.sp
                        )
                    )
                }
            }

            // Score Templates Library button
            Row(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .height(48.dp)
                    .padding(vertical = 6.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(palette.primary.copy(alpha = 0.16f))
                    .border(1.dp, palette.primary.copy(alpha = 0.7f), RoundedCornerShape(7.dp))
                    .clickable { showTemplatesDialog = true }
                    .padding(horizontal = 8.dp)
                    .testTag("score_templates_button"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(Icons.Filled.LibraryMusic, contentDescription = "Modèles de partitions", tint = palette.primary, modifier = Modifier.size(14.dp))
                Text("Modèles", style = MaterialTheme.typography.labelSmall.copy(color = palette.primary, fontWeight = FontWeight.Bold))
            }

            // Scale highlight cycle chip
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .height(48.dp)
                    .padding(vertical = 6.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(if (scaleIndex > 0) palette.positive.copy(alpha = 0.18f) else palette.surface)
                    .border(1.dp, if (scaleIndex > 0) palette.positive else palette.borderSubtle, RoundedCornerShape(7.dp))
                    .clickable { scaleIndex = (scaleIndex + 1) % ScaleHelper.scales.size }
                    .padding(horizontal = 8.dp)
                    .testTag("score_scale_chip"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (scaleIndex == 0) "Gamme: Off" else activeScale.first,
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = if (scaleIndex > 0) palette.positive else palette.textSecondary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp
                    )
                )
            }

            // Contextual Quick Actions
            Row(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .height(48.dp)
                    .padding(vertical = 6.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(palette.secondary.copy(alpha = 0.16f))
                    .border(1.dp, palette.secondary.copy(alpha = 0.65f), RoundedCornerShape(7.dp))
                    .clickable(onClick = onOpenContextualActions)
                    .padding(horizontal = 8.dp)
                    .testTag("score_contextual_actions_button"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Icon(Icons.Filled.Bolt, contentDescription = "Actions rapides Partition", tint = palette.secondary, modifier = Modifier.size(14.dp))
                Text("Actions", style = MaterialTheme.typography.labelSmall.copy(color = palette.secondary, fontWeight = FontWeight.Bold))
            }

            // Clear notes
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .height(48.dp)
                    .padding(vertical = 6.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(palette.surfaceElevated)
                    .border(1.dp, palette.border, RoundedCornerShape(7.dp))
                    .clickable { onSetChannelNotes(selectedChannelId, emptyList()) }
                    .padding(horizontal = 8.dp)
                    .testTag("score_clear_notes_button"),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Filled.DeleteSweep, contentDescription = "Effacer notes", tint = palette.danger, modifier = Modifier.size(16.dp))
            }

            // Export MusicXML
            Row(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .height(48.dp)
                    .padding(vertical = 6.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(palette.primary.copy(alpha = 0.16f))
                    .border(1.dp, palette.primary, RoundedCornerShape(7.dp))
                    .clickable(onClick = onOpenExport)
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(Icons.Filled.Download, contentDescription = "Export MusicXML", tint = palette.primary, modifier = Modifier.size(14.dp))
                Text("MusicXML", style = MaterialTheme.typography.labelSmall.copy(color = palette.primary, fontWeight = FontWeight.Bold))
            }
        }

        // Main Canvas area
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(palette.background)
                .border(1.dp, palette.border, RoundedCornerShape(10.dp))
        ) {
            if (viewMode == ScoreViewMode.PIANO_ROLL) {
                PianoRollCanvas(
                    notes = notes,
                    stepCount = pattern.stepCount,
                    loopTicks = loopTicks,
                    noteDurationTicks = noteDurationTicks,
                    scaleIntervals = if (scaleIndex > 0) activeScale.second else null,
                    currentTickProvider = currentTickProvider,
                    onToggleNote = { midi, startTick ->
                        val existing = notes.firstOrNull {
                            it.midiNote == midi && kotlin.math.abs(it.startTick - startTick) < 24L
                        }
                        val nextNotes = if (existing != null) {
                            notes - existing
                        } else {
                            notes + NoteEvent(
                                midiNote = midi,
                                startTick = startTick.coerceIn(0L, (loopTicks - noteDurationTicks).coerceAtLeast(0L)),
                                durationTicks = noteDurationTicks,
                                velocity = 108
                            )
                        }
                        onSetChannelNotes(selectedChannelId, nextNotes)
                    },
                    modifier = Modifier.fillMaxSize()
                )
            } else {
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

                    for (step in intArrayOf(2, 4, 6, 8, 10)) {
                        val y = midY - step * halfStep
                        drawLine(palette.border.copy(alpha = 0.9f), Offset(20f, y), Offset(size.width - padR, y), strokeWidth = 1.6f)
                    }
                    for (step in intArrayOf(-10, -8, -6, -4, -2)) {
                        val y = midY - step * halfStep
                        drawLine(palette.border.copy(alpha = 0.9f), Offset(20f, y), Offset(size.width - padR, y), strokeWidth = 1.6f)
                    }

                    val bars = (pattern.stepCount / 16).coerceAtLeast(1)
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

                    // Draw-phase playhead
                    val tick = currentTickProvider()
                    val playFrac = (((tick % loopTicks) + loopTicks) % loopTicks / loopTicks.toDouble()).toFloat()
                    val playX = padL + playFrac * w
                    drawLine(palette.secondary, Offset(playX, midY - 11 * halfStep), Offset(playX, midY + 11 * halfStep), strokeWidth = 2.5f)
                }

                Text("𝄞", fontSize = 36.sp, color = palette.primary, modifier = Modifier.align(Alignment.CenterStart).padding(start = 24.dp, bottom = 78.dp))
                Text("𝄢", fontSize = 32.sp, color = palette.secondary, modifier = Modifier.align(Alignment.CenterStart).padding(start = 26.dp, top = 80.dp))
            }

            Text(
                text = "${if (viewMode == ScoreViewMode.PIANO_ROLL) "Piano Roll Canvas" else "Portée"} · ${notes.size} note(s) · Touchez pour ajouter/retirer",
                style = MaterialTheme.typography.labelSmall.copy(color = palette.textMuted, fontSize = 10.sp),
                modifier = Modifier.align(Alignment.BottomCenter).padding(6.dp)
            )
        }
    }

    if (showTemplatesDialog) {
        ScoreTemplatesDialog(
            channelId = selectedChannelId,
            loopTicks = loopTicks,
            onApplyTemplate = { templateNotes, merge ->
                val nextNotes = if (merge) {
                    (notes + templateNotes).distinctBy { it.midiNote to it.startTick }
                } else {
                    templateNotes
                }
                onSetChannelNotes(selectedChannelId, nextNotes)
            },
            onDismiss = { showTemplatesDialog = false }
        )
    }
}

@Composable
private fun PianoRollCanvas(
    notes: List<NoteEvent>,
    stepCount: Int,
    loopTicks: Long,
    noteDurationTicks: Long,
    scaleIntervals: List<Int>?,
    currentTickProvider: () -> Double,
    onToggleNote: (midi: Int, startTick: Long) -> Unit,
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

    Canvas(
        modifier = modifier
            .pointerInput(notes, stepCount, loopTicks, noteDurationTicks) {
                detectTapGestures { offset ->
                    val keyW = keyColWidthDp.toPx()
                    if (offset.x < keyW) return@detectTapGestures
                    val gridW = (size.width - keyW).coerceAtLeast(1f)
                    val rowH = size.height / rowCount.toFloat()
                    val rowIdx = (offset.y / rowH).toInt().coerceIn(0, rowCount - 1)
                    val midi = maxMidi - rowIdx
                    val stepW = gridW / stepCount.toFloat()
                    val stepIdx = ((offset.x - keyW) / stepW).toInt().coerceIn(0, stepCount - 1)
                    val startTick = stepIdx.toLong() * PulseForgeProject.TICKS_PER_STEP.toLong()
                    onToggleNote(midi, startTick)
                }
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

            // Row background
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
            // Horizontal row separator
            drawLine(
                color = if (isC) palette.primary.copy(alpha = 0.35f) else palette.borderSubtle.copy(alpha = 0.6f),
                start = Offset(0f, y + rowH),
                end = Offset(size.width, y + rowH),
                strokeWidth = if (isC) 1.4f else 0.7f
            )

            // Piano key rectangle on left
            drawRect(
                color = if (isBlack) palette.console else palette.surfaceElevated,
                topLeft = Offset(0f, y),
                size = Size(keyW - 1f, rowH)
            )
            if (isC || rowH >= 14f && pc in intArrayOf(0, 4, 7)) {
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

        // Draw notes
        notes.forEach { n ->
            if (n.midiNote in minMidi..maxMidi) {
                val r = maxMidi - n.midiNote
                val y = r * rowH + 1.dp.toPx()
                val x = keyW + (n.startTick.toFloat() / loopTicks.toFloat()) * gridW
                val w = ((n.durationTicks.toFloat() / loopTicks.toFloat()) * gridW).coerceAtLeast(stepW * 0.7f)
                val h = (rowH - 2.dp.toPx()).coerceAtLeast(4f)
                val velAlpha = (0.45f + (n.velocity / 127f) * 0.55f).coerceIn(0.45f, 1f)
                val fill = if (n.midiNote >= 60) palette.primary else palette.secondary
                drawRoundRect(
                    color = fill.copy(alpha = velAlpha),
                    topLeft = Offset(x, y),
                    size = Size(w, h),
                    cornerRadius = corner
                )
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.55f),
                    topLeft = Offset(x, y),
                    size = Size(w, h),
                    cornerRadius = corner,
                    style = stroke
                )
            }
        }

        // Draw-phase playhead (zero recomposition!)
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
}
