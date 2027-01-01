package com.example.pulseforge.ui.score

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.pulseforge.audio.AudioTelemetrySnapshot
import com.example.pulseforge.files.MidiFileImporter
import com.example.pulseforge.model.NoteEvent
import com.example.pulseforge.model.PulseForgeProject
import com.example.pulseforge.ui.pianoroll.ScaleHelper
import com.example.ui.theme.LocalStudioPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToLong

private enum class ScoreViewMode(val label: String) {
    PIANO_ROLL("Piano Roll"),
    STAFF("Portée")
}

/**
 * Dual-mode ultra-fluid Canvas Piano Roll (with drag-resize, move, velocity lane, MIDI import)
 * + Grand Staff score editor.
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
    onApplyBpm: (Float) -> Unit = {},
    onAuditionNote: (midiNote: Int, channelId: String) -> Unit = { _, _ -> },
    onEditSynthChannel: (channelId: String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val palette = LocalStudioPalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pattern = project.activePattern
    val noteChannelIds = remember(project.channels, pattern.channelNotes) {
        val synthIds = project.channels
            .filter { it.kind == com.example.pulseforge.model.ChannelKind.POLY_SYNTH }
            .map { it.id }
        (synthIds + pattern.channelNotes.keys + listOf("melody", "bass")).distinct()
    }
    var selectedChannelId by rememberSaveable {
        mutableStateOf(noteChannelIds.first())
    }
    LaunchedEffect(noteChannelIds) {
        if (selectedChannelId !in noteChannelIds) {
            selectedChannelId = noteChannelIds.first()
        }
    }
    var noteDurationTicks by remember { mutableLongStateOf(48L) } // 1/8 note default
    var viewMode by remember { mutableStateOf(ScoreViewMode.PIANO_ROLL) }
    var showTemplatesDialog by remember { mutableStateOf(false) }
    var showVelocityLane by remember { mutableStateOf(true) }
    var scaleIndex by remember { mutableIntStateOf(0) } // 0 = Chromatique (no highlight filter)
    var midiStatusBanner by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    var detectedImportedBpm by remember { mutableStateOf<Float?>(null) }
    val activeScale = ScaleHelper.scales[scaleIndex.coerceIn(0, ScaleHelper.scales.lastIndex)]

    val notes = pattern.channelNotes[selectedChannelId].orEmpty()
    val loopTicks = (pattern.stepCount * PulseForgeProject.TICKS_PER_STEP).toLong().coerceAtLeast(384L)

    // Zero-permission SAF MIDI (.mid) importer
    val midiImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch(Dispatchers.IO) {
                val res = MidiFileImporter.importFromUri(context, uri, loopTicks)
                withContext(Dispatchers.Main) {
                    res.fold(
                        onSuccess = { imported ->
                            onSetChannelNotes(selectedChannelId, imported.notes)
                            detectedImportedBpm = imported.detectedBpm
                            val bpmInfo = imported.detectedBpm?.let { " · ${it.toInt()} BPM" } ?: ""
                            midiStatusBanner = ("${imported.notes.size} note(s) MIDI importées$bpmInfo" to false)
                        },
                        onFailure = { err ->
                            detectedImportedBpm = null
                            midiStatusBanner = ("Import MIDI échoué : ${err.message}" to true)
                        }
                    )
                }
            }
        }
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
                        .height(48.dp)
                        .clickable { viewMode = mode }
                        .testTag("score_mode_${mode.name.lowercase()}")
                        .padding(vertical = 6.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (active) palette.primary.copy(alpha = 0.22f) else palette.surface)
                        .border(1.dp, if (active) palette.primary else palette.borderSubtle, RoundedCornerShape(6.dp))
                        .padding(horizontal = 10.dp),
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
                        .height(48.dp)
                        .clickable { selectedChannelId = chId }
                        .padding(vertical = 6.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (sel) palette.secondary.copy(alpha = 0.22f) else palette.surface)
                        .border(1.dp, if (sel) palette.secondary else palette.borderSubtle, RoundedCornerShape(6.dp))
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
            Box(
                modifier = Modifier
                    .height(48.dp)
                    .clickable { onEditSynthChannel(selectedChannelId) }
                    .testTag("score_edit_synth_button")
                    .padding(vertical = 6.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(palette.primary.copy(alpha = 0.16f))
                    .border(1.dp, palette.primary, RoundedCornerShape(6.dp))
                    .padding(horizontal = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("Synthé", style = MaterialTheme.typography.labelSmall.copy(color = palette.primary, fontWeight = FontWeight.Bold))
            }

            // Duration pills
            listOf("1/2" to 192L, "1/4" to 96L, "1/8" to 48L, "1/16" to 24L).forEach { (label, dur) ->
                val sel = noteDurationTicks == dur
                Box(
                    modifier = Modifier
                        .height(48.dp)
                        .clickable { noteDurationTicks = dur }
                        .padding(vertical = 6.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (sel) palette.positive.copy(alpha = 0.2f) else palette.surface)
                        .border(1.dp, if (sel) palette.positive else palette.borderSubtle, RoundedCornerShape(6.dp))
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

            // Velocity lane toggle (Piano Roll)
            if (viewMode == ScoreViewMode.PIANO_ROLL) {
                Row(
                    modifier = Modifier
                        .height(48.dp)
                        .clickable { showVelocityLane = !showVelocityLane }
                        .testTag("score_velocity_toggle")
                        .padding(vertical = 6.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(if (showVelocityLane) palette.secondary.copy(alpha = 0.2f) else palette.surface)
                        .border(1.dp, if (showVelocityLane) palette.secondary else palette.borderSubtle, RoundedCornerShape(7.dp))
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(Icons.Filled.GraphicEq, contentDescription = "Afficher piste Vélocité", tint = if (showVelocityLane) palette.secondary else palette.textSecondary, modifier = Modifier.size(14.dp))
                    Text("Vélocité", style = MaterialTheme.typography.labelSmall.copy(color = if (showVelocityLane) palette.secondary else palette.textSecondary, fontWeight = FontWeight.Bold, fontSize = 10.sp))
                }
            }

            // Undo / Redo
            Box(
                modifier = Modifier
                    .height(48.dp)
                    .clickable(enabled = canUndo, onClick = onUndo)
                    .testTag("score_undo_button")
                    .padding(vertical = 6.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(palette.surfaceElevated)
                    .border(1.dp, if (canUndo) palette.primary.copy(alpha = 0.6f) else palette.borderSubtle, RoundedCornerShape(7.dp))
                    .padding(horizontal = 8.dp),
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
                    .height(48.dp)
                    .clickable(enabled = canRedo, onClick = onRedo)
                    .testTag("score_redo_button")
                    .padding(vertical = 6.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(palette.surfaceElevated)
                    .border(1.dp, if (canRedo) palette.primary.copy(alpha = 0.6f) else palette.borderSubtle, RoundedCornerShape(7.dp))
                    .padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.Redo,
                    contentDescription = "Rétablir partition",
                    tint = if (canRedo) palette.primary else palette.textMuted.copy(alpha = 0.4f),
                    modifier = Modifier.size(16.dp)
                )
            }

            // Quick note actions (-8ve, +8ve, -1st, +1st, Quant., Human., ×2)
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
                        .height(48.dp)
                        .clickable(enabled = notes.isNotEmpty(), onClick = action)
                        .testTag("score_quick_${label.lowercase().replace("+", "plus").replace("-", "minus").replace(".", "").replace("×", "x")}")
                        .padding(vertical = 6.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(palette.surface)
                        .border(1.dp, palette.borderSubtle, RoundedCornerShape(6.dp))
                        .padding(horizontal = 8.dp),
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

            // Import MIDI (.mid)
            Row(
                modifier = Modifier
                    .height(48.dp)
                    .clickable { midiImportLauncher.launch(arrayOf("audio/midi", "audio/x-midi", "application/x-midi", "*/*")) }
                    .testTag("score_import_midi_button")
                    .padding(vertical = 6.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(palette.positive.copy(alpha = 0.16f))
                    .border(1.dp, palette.positive.copy(alpha = 0.7f), RoundedCornerShape(7.dp))
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(Icons.Filled.FileOpen, contentDescription = "Importer fichier MIDI", tint = palette.positive, modifier = Modifier.size(14.dp))
                Text("Import MIDI", style = MaterialTheme.typography.labelSmall.copy(color = palette.positive, fontWeight = FontWeight.Bold))
            }

            // Score Templates Library button
            Row(
                modifier = Modifier
                    .height(48.dp)
                    .clickable { showTemplatesDialog = true }
                    .testTag("score_templates_button")
                    .padding(vertical = 6.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(palette.primary.copy(alpha = 0.16f))
                    .border(1.dp, palette.primary.copy(alpha = 0.7f), RoundedCornerShape(7.dp))
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(Icons.Filled.LibraryMusic, contentDescription = "Modèles de partitions", tint = palette.primary, modifier = Modifier.size(14.dp))
                Text("Modèles", style = MaterialTheme.typography.labelSmall.copy(color = palette.primary, fontWeight = FontWeight.Bold))
            }

            // Scale highlight cycle chip
            Box(
                modifier = Modifier
                    .height(48.dp)
                    .clickable { scaleIndex = (scaleIndex + 1) % ScaleHelper.scales.size }
                    .testTag("score_scale_chip")
                    .padding(vertical = 6.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(if (scaleIndex > 0) palette.positive.copy(alpha = 0.18f) else palette.surface)
                    .border(1.dp, if (scaleIndex > 0) palette.positive else palette.borderSubtle, RoundedCornerShape(7.dp))
                    .padding(horizontal = 8.dp),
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
                    .height(48.dp)
                    .clickable(onClick = onOpenContextualActions)
                    .testTag("score_contextual_actions_button")
                    .padding(vertical = 6.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(palette.secondary.copy(alpha = 0.16f))
                    .border(1.dp, palette.secondary.copy(alpha = 0.65f), RoundedCornerShape(7.dp))
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Icon(Icons.Filled.Bolt, contentDescription = "Actions rapides Partition", tint = palette.secondary, modifier = Modifier.size(14.dp))
                Text("Actions", style = MaterialTheme.typography.labelSmall.copy(color = palette.secondary, fontWeight = FontWeight.Bold))
            }

            // Clear notes
            Box(
                modifier = Modifier
                    .height(48.dp)
                    .clickable { onSetChannelNotes(selectedChannelId, emptyList()) }
                    .testTag("score_clear_notes_button")
                    .padding(vertical = 6.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(palette.surfaceElevated)
                    .border(1.dp, palette.border, RoundedCornerShape(7.dp))
                    .padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Filled.DeleteSweep, contentDescription = "Effacer notes", tint = palette.danger, modifier = Modifier.size(16.dp))
            }

            // Export MusicXML
            Row(
                modifier = Modifier
                    .height(48.dp)
                    .clickable(onClick = onOpenExport)
                    .testTag("score_export_button")
                    .padding(vertical = 6.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(palette.primary.copy(alpha = 0.16f))
                    .border(1.dp, palette.primary, RoundedCornerShape(7.dp))
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(Icons.Filled.Download, contentDescription = "Exporter MusicXML ou MIDI", tint = palette.primary, modifier = Modifier.size(14.dp))
                Text("Export", style = MaterialTheme.typography.labelSmall.copy(color = palette.primary, fontWeight = FontWeight.Bold))
            }
        }

        midiStatusBanner?.let { (msg, isError) ->
            ScoreMidiBanner(
                message = msg,
                isError = isError,
                detectedBpm = detectedImportedBpm,
                onApplyBpm = onApplyBpm,
                onDismiss = {
                    midiStatusBanner = null
                    detectedImportedBpm = null
                }
            )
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
                    showVelocityLane = showVelocityLane,
                    currentTickProvider = currentTickProvider,
                    onToggleNote = { midi, startTick ->
                        val existing = notes.firstOrNull {
                            it.midiNote == midi && abs(it.startTick - startTick) < 24L
                        }
                        val nextNotes = if (existing != null) {
                            notes - existing
                        } else {
                            onAuditionNote(midi, selectedChannelId)
                            notes + NoteEvent(
                                midiNote = midi,
                                startTick = startTick.coerceIn(0L, (loopTicks - noteDurationTicks).coerceAtLeast(0L)),
                                durationTicks = noteDurationTicks,
                                velocity = 108
                            )
                        }
                        onSetChannelNotes(selectedChannelId, nextNotes)
                    },
                    onReplaceNotes = { updated -> onSetChannelNotes(selectedChannelId, updated) },
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                GrandStaffCanvas(
                    selectedChannelId = selectedChannelId,
                    notes = notes,
                    stepCount = pattern.stepCount,
                    loopTicks = loopTicks,
                    noteDurationTicks = noteDurationTicks,
                    currentTickProvider = currentTickProvider,
                    onSetChannelNotes = onSetChannelNotes,
                    modifier = Modifier.fillMaxSize()
                )
            }

            if (viewMode == ScoreViewMode.STAFF) {
                Text(
                    text = "Portée · ${notes.size} note(s) · Touchez pour ajouter/retirer",
                    style = MaterialTheme.typography.labelSmall.copy(color = palette.textMuted, fontSize = 10.sp),
                    modifier = Modifier.align(Alignment.BottomCenter).padding(6.dp)
                )
            }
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
