package com.example.pulseforge.sequencer

import android.content.Context
import android.net.Uri
import com.example.pulseforge.audio.ArrangerClock
import com.example.pulseforge.audio.PulseAudioEngine
import com.example.pulseforge.commands.AddArrangerClipCommand
import com.example.pulseforge.commands.AddArrangerSectionCommand
import com.example.pulseforge.commands.AddArrangerTrackCommand
import com.example.pulseforge.commands.BootstrapArrangerCommand
import com.example.pulseforge.commands.CommandManager
import com.example.pulseforge.commands.DeleteArrangerSectionCommand
import com.example.pulseforge.commands.DoubleArrangerSectionCommand
import com.example.pulseforge.commands.DuplicateArrangerClipCommand
import com.example.pulseforge.commands.DuplicateArrangerSectionCommand
import com.example.pulseforge.commands.InsertArrangerBarsCommand
import com.example.pulseforge.commands.MoveArrangerClipCommand
import com.example.pulseforge.commands.RemoveArrangerClipCommand
import com.example.pulseforge.commands.RenameArrangerSectionCommand
import com.example.pulseforge.commands.ResizeArrangerClipCommand
import com.example.pulseforge.commands.ResizeArrangerSectionCommand
import com.example.pulseforge.commands.SetArrangerLoopCommand
import com.example.pulseforge.commands.SetArrangerPlayheadCommand
import com.example.pulseforge.commands.SetPlaybackScopeCommand
import com.example.pulseforge.commands.SplitArrangerClipCommand
import com.example.pulseforge.commands.UnlinkArrangerClipCommand
import com.example.pulseforge.commands.DeleteArrangerVersionCommand
import com.example.pulseforge.commands.ResetArrangerTrackMixCommand
import com.example.pulseforge.commands.SaveArrangerVersionCommand
import com.example.pulseforge.commands.SwitchArrangerVersionCommand
import com.example.pulseforge.commands.UpdateArrangerTrackMixCommand
import com.example.pulseforge.commands.UpdateTrackLinkedChannelFxCommand
import com.example.pulseforge.files.AudioFileDecoder
import com.example.pulseforge.files.MidiFileImporter
import com.example.pulseforge.files.ProjectLoadResult
import com.example.pulseforge.files.SampleRepository
import com.example.pulseforge.model.ArrangerClip
import com.example.pulseforge.model.ArrangerClipKind
import com.example.pulseforge.model.ArrangerSection
import com.example.pulseforge.model.ArrangerState
import com.example.pulseforge.model.ArrangerTrack
import com.example.pulseforge.model.NoteEvent
import com.example.pulseforge.model.PlaybackScope
import com.example.pulseforge.model.PulseForgeProject
import com.example.pulseforge.model.SampleBuffer
import com.example.pulseforge.model.SampleSource
import com.example.pulseforge.ai.ArrangerAiPlan
import com.example.pulseforge.commands.ApplyArrangerArrangementCommand
import com.example.pulseforge.commands.ApplyTransitionCommand
import com.example.pulseforge.commands.ClearAutomationLaneCommand
import com.example.pulseforge.commands.MuteTrackInSectionCommand
import com.example.pulseforge.commands.UpsertAutomationLaneCommand
import com.example.pulseforge.model.ArrangerTransitionSuggestion
import com.example.pulseforge.model.AutomationLane
import com.example.pulseforge.model.GeneratedArrangementPreview
import com.example.pulseforge.model.SectionKind
import com.example.pulseforge.model.TrackRole
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

/**
 * Coordinates Arranger engine sync, seek/loop commands, sample buffer cache,
 * crash recovery, clip & section editing, and audio BPM alerts.
 */
class ArrangerSessionCoordinator(
    loadResult: ProjectLoadResult,
    private val engine: PulseAudioEngine,
    private val commandManager: CommandManager
) {
    private val _recoveryNotice = MutableStateFlow(
        if (loadResult.recoveredFromCrash) loadResult.recoveryReason else null
    )
    val recoveryNotice: StateFlow<String?> = _recoveryNotice.asStateFlow()

    private val _bpmAudioWarning = MutableStateFlow<String?>(null)
    val bpmAudioWarning: StateFlow<String?> = _bpmAudioWarning.asStateFlow()

    @Volatile
    private var sampleCache: Map<String, SampleBuffer> = emptyMap()

    fun dismissRecoveryNotice() {
        _recoveryNotice.value = null
    }

    fun dismissBpmAudioWarning() {
        _bpmAudioWarning.value = null
    }

    fun checkBpmAudioWarning(oldBpm: Float, newBpm: Float) {
        if (kotlin.math.abs(oldBpm - newBpm) < 0.2f) return
        val audioClipsCount = commandManager.project.value.resolvedArrangement().clips.count {
            it.kind == ArrangerClipKind.AUDIO
        }
        if (audioClipsCount > 0) {
            _bpmAudioWarning.value = "Le tempo est passé de ${oldBpm.toInt()} à ${newBpm.toInt()} BPM. Les patterns et notes MIDI s'adaptent automatiquement, mais vos $audioClipsCount prise(s) audio enregistrées conservent leur vitesse d'origine."
        }
    }

    fun currentSampleCache(): Map<String, SampleBuffer> = sampleCache

    fun updateSampleCache(cache: Map<String, SampleBuffer>) {
        sampleCache = cache
        val proj = commandManager.project.value
        engine.publishArranger(proj, cache)
    }

    fun syncWithProject(project: PulseForgeProject) {
        engine.publishArranger(project, sampleCache)
        engine.setArrangerMode(project.playbackScope == PlaybackScope.ARRANGER)
    }

    fun setArrangerScope(enabled: Boolean) {
        val next = if (enabled) PlaybackScope.ARRANGER else PlaybackScope.PATTERN
        if (enabled) {
            commandManager.execute(BootstrapArrangerCommand(), recordUndo = false)
        }
        commandManager.execute(SetPlaybackScopeCommand(next), recordUndo = true)
    }

    fun seekToBar(barIndex: Int) {
        val proj = commandManager.project.value
        val arr = proj.resolvedArrangement()
        val maxBar = (arr.effectiveTotalBars() - 1).coerceAtLeast(0)
        val clampedBar = barIndex.coerceIn(0, maxBar)
        val tick = clampedBar.toLong() * ArrangerState.ticksPerBar(proj.timeSignature)
        engine.seekArrangerToTick(tick)
        commandManager.execute(SetArrangerPlayheadCommand(tick), recordUndo = false)
    }

    fun setLoopRegion(enabled: Boolean, startBar: Int? = null, endBar: Int? = null) {
        commandManager.execute(SetArrangerLoopCommand(enabled, startBar, endBar), recordUndo = true)
    }

    // --- Clip Operations (Lot 3) ---

    fun moveClip(clipId: String, targetStartBar: Int, targetTrackId: String? = null) {
        commandManager.execute(MoveArrangerClipCommand(clipId, targetStartBar, targetTrackId), recordUndo = true)
    }

    fun duplicateClip(clipId: String, newStartBar: Int? = null) {
        commandManager.execute(DuplicateArrangerClipCommand(clipId, newStartBar), recordUndo = true)
    }

    fun splitClip(clipId: String, splitBar: Int) {
        commandManager.execute(SplitArrangerClipCommand(clipId, splitBar), recordUndo = true)
    }

    fun resizeClip(clipId: String, newLengthBars: Int) {
        commandManager.execute(ResizeArrangerClipCommand(clipId, newLengthBars), recordUndo = true)
    }

    fun unlinkClip(clipId: String) {
        commandManager.execute(UnlinkArrangerClipCommand(clipId), recordUndo = true)
    }

    fun removeClip(clipId: String) {
        commandManager.execute(RemoveArrangerClipCommand(clipId), recordUndo = true)
    }

    fun addClip(clip: ArrangerClip) {
        commandManager.execute(AddArrangerClipCommand(clip), recordUndo = true)
    }

    // --- Section Operations (Lot 3) ---

    fun addSection(name: String, kind: SectionKind, startBar: Int, lengthBars: Int) {
        val sec = ArrangerSection(
            id = "sec_${UUID.randomUUID().toString().take(6)}",
            name = name.trim().ifBlank { kind.label },
            kind = kind,
            startBar = startBar.coerceAtLeast(0),
            lengthBars = lengthBars.coerceIn(1, 128),
            colorHex = kind.colorHex
        )
        commandManager.execute(AddArrangerSectionCommand(sec), recordUndo = true)
    }

    fun renameSection(sectionId: String, newName: String, newKind: SectionKind? = null) {
        commandManager.execute(RenameArrangerSectionCommand(sectionId, newName, newKind), recordUndo = true)
    }

    fun duplicateSection(sectionId: String) {
        commandManager.execute(DuplicateArrangerSectionCommand(sectionId), recordUndo = true)
    }

    fun doubleSection(sectionId: String) {
        commandManager.execute(DoubleArrangerSectionCommand(sectionId), recordUndo = true)
    }

    fun resizeSection(sectionId: String, targetBars: Int) {
        commandManager.execute(ResizeArrangerSectionCommand(sectionId, targetBars), recordUndo = true)
    }

    fun deleteSection(sectionId: String, removeContainedClips: Boolean = false) {
        commandManager.execute(DeleteArrangerSectionCommand(sectionId, removeContainedClips), recordUndo = true)
    }

    fun insertBars(atBar: Int, barsToInsert: Int) {
        commandManager.execute(InsertArrangerBarsCommand(atBar, barsToInsert), recordUndo = true)
    }

    // --- File Import (Lot 3: WAV, MP3, MIDI) ---

    fun importAudioFileToArranger(
        context: Context,
        uri: Uri,
        sampleRepo: SampleRepository,
        targetBar: Int
    ): Result<String> = runCatching {
        val buffer = AudioFileDecoder.decodeFromUri(context, uri).getOrThrow()
        val displayName = AudioFileDecoder.queryDisplayName(context, uri)
        val sampleItem = sampleRepo.saveNewSample(
            name = displayName,
            buffer = buffer,
            source = SampleSource.IMPORTED,
            tags = listOf("Import", "Arranger")
        )
        updateSampleCache(sampleCache + (sampleItem.id to buffer))

        val proj = commandManager.project.value
        val arr = proj.resolvedArrangement()
        var audioTrack = arr.tracks.firstOrNull { it.role == TrackRole.AUDIO }
        if (audioTrack == null) {
            audioTrack = ArrangerTrack(
                id = "trk_audio_${UUID.randomUUID().toString().take(6)}",
                name = "Piste Audio",
                role = TrackRole.AUDIO,
                colorHex = TrackRole.AUDIO.colorHex
            )
            commandManager.execute(AddArrangerTrackCommand(audioTrack), recordUndo = false)
        }

        val ticksPerBar = ArrangerState.ticksPerBar(proj.timeSignature)
        val secPerBar = (ticksPerBar.toDouble() * 60.0) / (proj.bpm.toDouble() * PulseForgeProject.TICKS_PER_QUARTER.toDouble())
        val durSec = buffer.durationMs / 1000.0
        val clipBars = kotlin.math.ceil(durSec / secPerBar).toInt().coerceIn(1, 64)

        val clip = ArrangerClip(
            id = "c_aud_${UUID.randomUUID().toString().take(8)}",
            trackId = audioTrack.id,
            kind = ArrangerClipKind.AUDIO,
            name = displayName,
            startBar = targetBar.coerceAtLeast(0),
            lengthBars = clipBars,
            sampleId = sampleItem.id,
            audioFileName = sampleItem.fileName,
            audioSourceBpm = proj.bpm,
            loopContent = false,
            colorHex = TrackRole.AUDIO.colorHex
        )
        commandManager.execute(AddArrangerClipCommand(clip), recordUndo = true)
        displayName
    }

    fun importMidiFileToArranger(
        context: Context,
        uri: Uri,
        targetBar: Int
    ): Result<String> = runCatching {
        val proj = commandManager.project.value
        val ticksPerBar = ArrangerState.ticksPerBar(proj.timeSignature)
        val maxImportTicks = 64L * ticksPerBar
        val importRes = MidiFileImporter.importFromUri(context, uri, maxImportTicks).getOrThrow()
        require(importRes.notes.isNotEmpty()) { "Le fichier MIDI ne contient aucune note." }

        val trackName = importRes.trackName ?: "Mélodie MIDI"
        val arr = proj.resolvedArrangement()
        var midiTrack = arr.tracks.firstOrNull { it.role == TrackRole.SYNTH || it.role == TrackRole.BASS }
        if (midiTrack == null) {
            midiTrack = ArrangerTrack(
                id = "trk_synth_${UUID.randomUUID().toString().take(6)}",
                name = "Synthé MIDI",
                role = TrackRole.SYNTH,
                colorHex = TrackRole.SYNTH.colorHex
            )
            commandManager.execute(AddArrangerTrackCommand(midiTrack), recordUndo = false)
        }

        val maxNoteTick = importRes.notes.maxOf { it.startTick + it.durationTicks.coerceAtLeast(1L) }
        val clipBars = ((maxNoteTick + ticksPerBar - 1L) / ticksPerBar).toInt().coerceIn(1, 64)

        val clip = ArrangerClip(
            id = "c_mid_${UUID.randomUUID().toString().take(8)}",
            trackId = midiTrack.id,
            kind = ArrangerClipKind.MIDI,
            name = trackName,
            startBar = targetBar.coerceAtLeast(0),
            lengthBars = clipBars,
            notes = importRes.notes,
            colorHex = TrackRole.SYNTH.colorHex
        )
        commandManager.execute(AddArrangerClipCommand(clip), recordUndo = true)
        trackName
    }

    // --- Lot 4: Construire vite (templates, loop-to-song, transitions, automation, AI) ---

    fun applyArrangementPreview(preview: GeneratedArrangementPreview) {
        commandManager.execute(ApplyArrangerArrangementCommand(preview), recordUndo = true)
    }

    fun applyTransition(suggestion: ArrangerTransitionSuggestion) {
        commandManager.execute(ApplyTransitionCommand(suggestion), recordUndo = true)
    }

    fun muteTrackInSection(trackId: String, sectionId: String, muted: Boolean) {
        commandManager.execute(MuteTrackInSectionCommand(trackId, sectionId, muted), recordUndo = true)
    }

    fun upsertAutomationLane(lane: AutomationLane) {
        commandManager.execute(UpsertAutomationLaneCommand(lane, "Automation Arrangeur"), recordUndo = true)
    }

    fun clearAutomationLane(targetParam: String) {
        commandManager.execute(ClearAutomationLaneCommand(targetParam, "Effacer automation Arrangeur"), recordUndo = true)
    }

    fun executeAiPlan(plan: ArrangerAiPlan) {
        commandManager.execute(plan.toCompositeCommand(), recordUndo = true)
    }

    // --- Lot 5: Per-track Mix, FX, and A/B Versions ---

    fun updateTrackMix(
        trackId: String,
        volume: Float? = null,
        pan: Float? = null,
        muted: Boolean? = null,
        solo: Boolean? = null,
        recordUndo: Boolean = true
    ) {
        commandManager.execute(
            UpdateArrangerTrackMixCommand(trackId = trackId, volume = volume, pan = pan, muted = muted, solo = solo),
            recordUndo = recordUndo
        )
    }

    fun resetTrackMix(trackId: String) {
        commandManager.execute(ResetArrangerTrackMixCommand(trackId), recordUndo = true)
    }

    fun updateTrackChannelFx(
        channelId: String,
        sendDelay: Float? = null,
        sendReverb: Float? = null,
        filterEnabled: Boolean? = null,
        filterCutoffHz: Float? = null,
        recordUndo: Boolean = true
    ) {
        commandManager.execute(
            UpdateTrackLinkedChannelFxCommand(
                channelId = channelId,
                sendDelay = sendDelay,
                sendReverb = sendReverb,
                filterEnabled = filterEnabled,
                filterCutoffHz = filterCutoffHz
            ),
            recordUndo = recordUndo
        )
    }

    fun saveVersion(label: String) {
        commandManager.execute(SaveArrangerVersionCommand(label), recordUndo = true)
    }

    fun switchVersion(versionId: String) {
        commandManager.execute(SwitchArrangerVersionCommand(versionId), recordUndo = true)
    }

    fun deleteVersion(versionId: String) {
        commandManager.execute(DeleteArrangerVersionCommand(versionId), recordUndo = true)
    }
}
