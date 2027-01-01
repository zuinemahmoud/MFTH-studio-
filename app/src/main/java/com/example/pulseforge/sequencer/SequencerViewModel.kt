package com.example.pulseforge.sequencer

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.pulseforge.audio.AudioTelemetrySnapshot
import com.example.pulseforge.audio.AutoCurvePreset
import com.example.pulseforge.audio.MidiCcMapping
import com.example.pulseforge.audio.MidiControllerManager
import com.example.pulseforge.audio.MidiDeviceSummary
import com.example.pulseforge.audio.MidiMappingCodec
import com.example.pulseforge.audio.MidiMappingStore
import com.example.pulseforge.audio.MidiTarget
import com.example.pulseforge.audio.MixerConsolePreset
import com.example.pulseforge.audio.PulseAudioEngine
import com.example.pulseforge.audio.StudioPresets
import com.example.pulseforge.commands.AddChannelCommand
import com.example.pulseforge.commands.AddPatternToSongCommand
import com.example.pulseforge.commands.ClearAutomationLaneCommand
import com.example.pulseforge.commands.ClearPatternCommand
import com.example.pulseforge.commands.ClearSongArrangementCommand
import com.example.pulseforge.commands.CommandManager
import com.example.pulseforge.commands.DeleteAutomationLaneCommand
import com.example.pulseforge.commands.DeleteChannelCommand
import com.example.pulseforge.commands.DeletePatternCommand
import com.example.pulseforge.commands.DuplicatePatternCommand
import com.example.pulseforge.commands.MoveSongSectionCommand
import com.example.pulseforge.commands.PulseCommand
import com.example.pulseforge.commands.RecordAutomationPointCommand
import com.example.pulseforge.commands.RemoveSongSectionCommand
import com.example.pulseforge.commands.RenamePatternCommand
import com.example.pulseforge.commands.RenameProjectCommand
import com.example.pulseforge.commands.ReplaceProjectCommand
import com.example.pulseforge.commands.ResetMixerChannelCommand
import com.example.pulseforge.commands.SelectActivePatternCommand
import com.example.pulseforge.commands.SetChannelPanCommand
import com.example.pulseforge.commands.SetChannelVolumeCommand
import com.example.pulseforge.commands.SetMasterVolumeCommand
import com.example.pulseforge.commands.SetMetronomeCommand
import com.example.pulseforge.commands.SetPatternStepCountCommand
import com.example.pulseforge.commands.SetPlaybackScopeCommand
import com.example.pulseforge.commands.SetStepDetailsCommand
import com.example.pulseforge.commands.SetSwingCommand
import com.example.pulseforge.commands.SetTempoCommand
import com.example.pulseforge.commands.ToggleAutomationLaneEnabledCommand
import com.example.pulseforge.commands.ToggleChannelMuteCommand
import com.example.pulseforge.commands.ToggleChannelSoloCommand
import com.example.pulseforge.commands.ToggleStepCommand
import com.example.pulseforge.commands.UpdateChannelInstrumentCommand
import com.example.pulseforge.commands.UpdateMasterFxCommand
import com.example.pulseforge.commands.UpdateMixerChannelCommand
import com.example.pulseforge.commands.UpsertAutomationLaneCommand
import com.example.pulseforge.files.CustomStudioPreset
import com.example.pulseforge.files.PresetCategory
import com.example.pulseforge.files.ProjectRepository
import com.example.pulseforge.model.AutomationLane
import com.example.pulseforge.model.ChannelData
import com.example.pulseforge.model.ChannelKind
import com.example.pulseforge.model.DrumType
import com.example.pulseforge.model.MasterFxData
import com.example.pulseforge.model.MixerChannelData
import com.example.pulseforge.model.PlaybackScope
import com.example.pulseforge.model.PulseForgeProject
import com.example.pulseforge.model.SynthParams
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Coordinates CommandManager, ProjectRepository autosave, and PulseAudioEngine.
 * Keeps UI responsive while the audio engine runs uninterrupted on its URGENT_AUDIO thread.
 */
class SequencerViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = ProjectRepository(application)
    private val loadResult = repository.loadWithRecovery()
    private val initialProject = loadResult.project
    private val engine = PulseAudioEngine(application, initialProject)
    private val commandManager: CommandManager = CommandManager(
        initialProject = initialProject,
        onProjectChanged = { updated ->
            syncEngineWithProject(updated)
            scheduleAutoSave(updated)
        }
    )
    internal val arrangerCoordinator = ArrangerSessionCoordinator(loadResult, engine, commandManager)
    val recoveryNotice: StateFlow<String?> = arrangerCoordinator.recoveryNotice
    val bpmAudioWarning: StateFlow<String?> = arrangerCoordinator.bpmAudioWarning

    val project: StateFlow<PulseForgeProject> = commandManager.project
    val canUndo: StateFlow<Boolean> = commandManager.canUndo
    val canRedo: StateFlow<Boolean> = commandManager.canRedo

    private val _telemetry = MutableStateFlow(AudioTelemetrySnapshot())
    val telemetry: StateFlow<AudioTelemetrySnapshot> = _telemetry.asStateFlow()

    private val _lastSavedEpochMs = MutableStateFlow(initialProject.updatedAtEpochMs)
    val lastSavedEpochMs: StateFlow<Long> = _lastSavedEpochMs.asStateFlow()

    private val _recordingAutomation = MutableStateFlow(false)
    val recordingAutomation: StateFlow<Boolean> = _recordingAutomation.asStateFlow()

    private val midiMappingStore = MidiMappingStore(application)
    private val _midiMappings = MutableStateFlow(midiMappingStore.load())
    val midiMappings: StateFlow<List<MidiCcMapping>> = _midiMappings.asStateFlow()

    val midiManager = MidiControllerManager(
        context = application,
        onNoteOn = { note, vel ->
            val channels = project.value.channels
            if (channels.isNotEmpty()) {
                val ch = channels[(note % channels.size).coerceIn(0, channels.lastIndex)]
                engine.triggerDrum(ch.drumType, vel, ch.volume, ch.pan)
            }
        },
        onControlChange = { cc, norm ->
            dispatchMidiCc(cc, norm)
        },
        onLearnedCc = { target, cc ->
            val updated = MidiMappingCodec.assign(_midiMappings.value, cc, target)
            _midiMappings.value = updated
            midiMappingStore.save(updated)
        }
    )

    val midiDevices: StateFlow<List<MidiDeviceSummary>> = midiManager.devices
    val midiConnectedName: StateFlow<String?> = midiManager.connectedName
    val midiLastEvent: StateFlow<String> = midiManager.lastEventText
    val midiLearningTarget: StateFlow<MidiTarget?> = midiManager.learningTarget

    private val stressTestController = StressTestController(engine, viewModelScope)
    val stressTest: StateFlow<StressTestState> = stressTestController.state

    private val _activeSongSectionIndex = MutableStateFlow(0)
    val activeSongSectionIndex: StateFlow<Int> = _activeSongSectionIndex.asStateFlow()

    private val audioPrefs = application.getSharedPreferences("pulseforge_audio", android.content.Context.MODE_PRIVATE)
    private val _lowPowerMode = MutableStateFlow(audioPrefs.getBoolean("low_power_mode", false))
    val lowPowerMode: StateFlow<Boolean> = _lowPowerMode.asStateFlow()

    private val presetController = CustomPresetController(application)
    val userPresets: StateFlow<List<CustomStudioPreset>> = presetController.userPresets

    private var saveJob: Job? = null
    private var lastObservedTick: Double = 0.0
    private val tapTempoTracker = TapTempoTracker()

    init {
        repository.markSessionActive()
        val savedStable = audioPrefs.getBoolean("stable_buffer_mode", true)
        engine.setStableBufferMode(savedStable)
        engine.startEngine()
        midiManager.refreshDevices()
        viewModelScope.launch {
            var idleTickCounter = 0
            while (isActive) {
                val active = engine.isPlaying || engine.testToneActive || engine.activeVoices > 0 || engine.peakLeft > 0.002f || engine.peakRight > 0.002f
                val lowPower = _lowPowerMode.value
                if (active || idleTickCounter == 0) {
                    val snap = engine.readTelemetry()
                    _telemetry.value = snap
                    handleSongSectionAdvance(snap.isPlaying, snap.currentTick)
                }
                idleTickCounter = if (active) 0 else (idleTickCounter + 1) % 6
                val nextDelay = when {
                    lowPower && active -> 75L
                    lowPower -> 400L
                    active -> 33L
                    else -> 180L
                }
                delay(nextDelay)
            }
        }
    }

    private fun handleSongSectionAdvance(playing: Boolean, currentTick: Double) {
        val proj = project.value
        val sections = proj.resolvedSongPatterns()
        if (!playing || proj.playbackScope != PlaybackScope.SONG || sections.size <= 1) {
            lastObservedTick = currentTick
            return
        }
        if (currentTick + 24.0 < lastObservedTick) {
            val nextIdx = (_activeSongSectionIndex.value + 1) % sections.size
            _activeSongSectionIndex.value = nextIdx
            val nextPattern = sections[nextIdx]
            engine.publishPattern(proj.copy(activePatternId = nextPattern.id))
        }
        lastObservedTick = currentTick
    }

    override fun onCleared() {
        super.onCleared()
        saveJob?.cancel()
        stressTestController.cancel()
        midiManager.disconnect()
        repository.save(project.value, cleanExit = true)
        engine.stopEngine()
    }

    private fun syncEngineWithProject(proj: PulseForgeProject) {
        engine.publishPattern(proj)
        arrangerCoordinator.syncWithProject(proj)
        engine.setBpm(proj.bpm)
        engine.setSwing(proj.swing)
        engine.setMasterVolume(proj.masterVolume)
        engine.setMetronomeEnabled(proj.metronomeEnabled)
    }

    fun dismissRecoveryNotice() = arrangerCoordinator.dismissRecoveryNotice()
    fun dismissBpmAudioWarning() = arrangerCoordinator.dismissBpmAudioWarning()
    fun setArrangerScope(enabled: Boolean) = arrangerCoordinator.setArrangerScope(enabled)
    fun seekArrangerToBar(barIndex: Int) = arrangerCoordinator.seekToBar(barIndex)
    fun setArrangerLoop(enabled: Boolean, startBar: Int? = null, endBar: Int? = null) =
        arrangerCoordinator.setLoopRegion(enabled, startBar, endBar)
    fun updateArrangerSampleCache(cache: Map<String, com.example.pulseforge.model.SampleBuffer>) =
        arrangerCoordinator.updateSampleCache(cache)

    private fun scheduleAutoSave(proj: PulseForgeProject) {
        saveJob?.cancel()
        saveJob = viewModelScope.launch(Dispatchers.IO) {
            delay(350L)
            repository.save(proj).onSuccess {
                _lastSavedEpochMs.value = System.currentTimeMillis()
            }
        }
    }

    fun execute(command: PulseCommand, recordUndo: Boolean = true) {
        commandManager.execute(command, recordUndo)
    }

    fun saveNow() {
        val current = project.value
        viewModelScope.launch(Dispatchers.IO) {
            repository.save(current).onSuccess {
                _lastSavedEpochMs.value = System.currentTimeMillis()
            }
        }
    }

    fun togglePlayPause() {
        if (engine.isPlaying) {
            engine.pause()
        } else {
            engine.play()
        }
        _telemetry.value = engine.readTelemetry()
    }

    fun stopPlayback() {
        engine.stop()
        lastObservedTick = 0.0
        _activeSongSectionIndex.value = 0
        val proj = project.value
        if (proj.playbackScope == PlaybackScope.SONG && proj.resolvedSongPatterns().isNotEmpty()) {
            engine.publishPattern(proj.copy(activePatternId = proj.resolvedSongPatterns().first().id))
        }
        _telemetry.value = engine.readTelemetry()
    }

    fun panicAudio() {
        engine.panic()
        _telemetry.value = engine.readTelemetry()
    }

    fun toggleTestTone() {
        engine.setTestToneEnabled(!engine.testToneActive)
        _telemetry.value = engine.readTelemetry()
    }

    fun setStableBufferMode(stable: Boolean) {
        audioPrefs.edit().putBoolean("stable_buffer_mode", stable).apply()
        engine.setStableBufferMode(stable)
        _telemetry.value = engine.readTelemetry()
    }

    fun isStableBufferModeEnabled(): Boolean = audioPrefs.getBoolean("stable_buffer_mode", true)

    fun setLowPowerMode(enabled: Boolean) {
        audioPrefs.edit().putBoolean("low_power_mode", enabled).apply()
        _lowPowerMode.value = enabled
    }

    fun onAppBackgrounded() {
        saveJob?.cancel()
        val current = project.value
        viewModelScope.launch(Dispatchers.IO) {
            repository.save(current).onSuccess {
                _lastSavedEpochMs.value = System.currentTimeMillis()
            }
        }
    }

    fun resetUnderruns() {
        engine.resetUnderruns()
        _telemetry.value = engine.readTelemetry()
    }

    fun startStressTest(targetSeconds: Int = 300) = stressTestController.start(targetSeconds)

    fun stopStressTest() = stressTestController.stop()

    fun applyMixerPreset(preset: MixerConsolePreset) {
        execute(StudioPresets.buildMixerPresetCommand(project.value, preset), recordUndo = true)
    }

    fun applyAutomationCurvePreset(targetParam: String, preset: AutoCurvePreset) {
        val loopTicks = (project.value.activePattern.stepCount * PulseForgeProject.TICKS_PER_STEP)
            .toLong()
            .coerceAtLeast(96L)
        execute(StudioPresets.buildAutomationCurveCommand(targetParam, loopTicks, preset), recordUndo = true)
    }

    fun undo() {
        commandManager.undo()
    }

    fun redo() {
        commandManager.redo()
    }

    fun toggleMetronome() = execute(SetMetronomeCommand(!project.value.metronomeEnabled))
    fun setBpm(bpm: Float, recordUndo: Boolean = true) {
        arrangerCoordinator.checkBpmAudioWarning(project.value.bpm, bpm)
        execute(SetTempoCommand(bpm), recordUndo)
    }

    fun adjustBpm(delta: Float) {
        setBpm(project.value.bpm + delta)
    }

    fun tapTempo() {
        tapTempoTracker.recordTap()?.let { estimatedBpm ->
            setBpm(estimatedBpm)
        }
    }

    fun beginSliderEdit() {
        commandManager.pushUndoCheckpoint()
    }

    fun setSwing(swing: Float, recordUndo: Boolean = false) {
        execute(SetSwingCommand(swing), recordUndo)
    }

    fun setMasterVolume(volume: Float, recordUndo: Boolean = false) {
        execute(SetMasterVolumeCommand(volume), recordUndo)
    }

    fun toggleStep(channelId: String, stepIndex: Int) {
        val pat = project.value.activePattern
        val wasActive = pat.getStep(channelId, stepIndex).active
        execute(ToggleStepCommand(pat.id, channelId, stepIndex))
        // Tactile audition feedback when enabling a step
        if (!wasActive) {
            val channel = project.value.channels.firstOrNull { it.id == channelId }
            if (channel != null && !engine.isPlaying) {
                engine.triggerDrum(channel.drumType, 0.85f, channel.volume, channel.pan)
            }
        }
    }

    fun setStepDetails(channelId: String, stepIndex: Int, active: Boolean, velocity: Float, probability: Float) {
        val pat = project.value.activePattern
        execute(SetStepDetailsCommand(pat.id, channelId, stepIndex, active, velocity, probability))
    }

    fun setPatternStepCount(stepCount: Int) {
        val pat = project.value.activePattern
        execute(SetPatternStepCountCommand(pat.id, stepCount))
    }

    fun clearActivePattern() {
        execute(ClearPatternCommand(project.value.activePattern.id))
    }

    fun selectPattern(patternId: String) {
        execute(SelectActivePatternCommand(patternId))
    }

    fun duplicateActivePattern() {
        execute(DuplicatePatternCommand(project.value.activePattern.id))
    }

    fun renamePattern(patternId: String, newName: String) {
        execute(RenamePatternCommand(patternId, newName))
    }

    fun deletePattern(patternId: String) {
        execute(DeletePatternCommand(patternId))
    }

    fun addPatternToSong(patternId: String = project.value.activePattern.id) {
        execute(AddPatternToSongCommand(patternId))
    }

    fun removeSongSection(index: Int) {
        execute(RemoveSongSectionCommand(index))
        val maxIdx = (project.value.resolvedSongPatterns().size - 1).coerceAtLeast(0)
        if (_activeSongSectionIndex.value > maxIdx) _activeSongSectionIndex.value = 0
    }

    fun moveSongSection(fromIndex: Int, toIndex: Int) {
        execute(MoveSongSectionCommand(fromIndex, toIndex))
    }

    fun clearSongArrangement() {
        execute(ClearSongArrangementCommand())
        _activeSongSectionIndex.value = 0
    }

    fun setPlaybackScope(scope: PlaybackScope) {
        execute(SetPlaybackScopeCommand(scope))
        _activeSongSectionIndex.value = 0
        lastObservedTick = engine.currentTick
        val proj = project.value
        val targetPat = if (scope == PlaybackScope.SONG) {
            proj.resolvedSongPatterns().firstOrNull() ?: proj.activePattern
        } else {
            proj.activePattern
        }
        engine.publishPattern(proj.copy(activePatternId = targetPat.id))
    }

    fun togglePlaybackScope() {
        val next = if (project.value.playbackScope == PlaybackScope.PATTERN) {
            PlaybackScope.SONG
        } else {
            PlaybackScope.PATTERN
        }
        setPlaybackScope(next)
    }

    fun setChannelVolume(channelId: String, volume: Float, recordUndo: Boolean = false) {
        execute(SetChannelVolumeCommand(channelId, volume), recordUndo)
    }

    fun setChannelPan(channelId: String, pan: Float, recordUndo: Boolean = false) {
        execute(SetChannelPanCommand(channelId, pan), recordUndo)
    }

    fun toggleChannelMute(channelId: String) {
        execute(ToggleChannelMuteCommand(channelId))
    }

    fun toggleChannelSolo(channelId: String) = execute(ToggleChannelSoloCommand(channelId))

    fun addChannel(name: String, kind: ChannelKind, drumType: DrumType = DrumType.KICK, colorHex: Long = drumType.colorHex, synthParams: SynthParams? = null) =
        execute(AddChannelCommand(name, kind, drumType, colorHex, synthParams))

    fun deleteChannel(channelId: String) = execute(DeleteChannelCommand(channelId))

    fun updateChannelInstrument(
        channelId: String, name: String? = null, drumType: DrumType? = null,
        pitchSemitones: Float? = null, decayScale: Float? = null, synthParams: SynthParams? = null,
        volume: Float? = null, pan: Float? = null, recordUndo: Boolean = false
    ) = execute(UpdateChannelInstrumentCommand(channelId, name, drumType, pitchSemitones, decayScale, synthParams, volume, pan), recordUndo)

    fun auditionChannel(channel: ChannelData, velocity: Float = 0.92f) {
        if (channel.kind == com.example.pulseforge.model.ChannelKind.POLY_SYNTH) {
            auditionNote(if ("bass" in channel.id.lowercase()) 45 else 60, channel.id, velocity)
        } else {
            engine.triggerDrum(channel.drumType, velocity, channel.volume, channel.pan)
        }
    }

    fun auditionNote(midiNote: Int, channelId: String = "melody", velocity: Float = 0.88f) {
        val proj = project.value
        val trackIdx = proj.channels.filter {
            it.kind == com.example.pulseforge.model.ChannelKind.POLY_SYNTH ||
                proj.activePattern.channelNotes.containsKey(it.id)
        }.indexOfFirst { it.id == channelId }
        val ch = proj.channels.firstOrNull { it.id == channelId }
        engine.triggerNote(midiNote, velocity, ch?.volume ?: 0.85f, ch?.pan ?: 0f, trackIdx)
    }

    fun renameProject(name: String) {
        execute(RenameProjectCommand(name))
    }

    fun resetToDefaultProject() {
        execute(ReplaceProjectCommand(PulseForgeProject.createDefault()))
    }

    // --- Phase 4: Mixer, FX & Send Buses ---

    fun updateMixerChannel(channelId: String, recordUndo: Boolean = false, transform: (MixerChannelData) -> MixerChannelData) =
        execute(UpdateMixerChannelCommand(channelId, transform), recordUndo)

    fun resetMixerChannel(channelId: String) = execute(ResetMixerChannelCommand(channelId), recordUndo = true)

    fun updateMasterFx(recordUndo: Boolean = false, transform: (MasterFxData) -> MasterFxData) =
        execute(UpdateMasterFxCommand(transform), recordUndo)

    // --- Phase 4: Automations & Live Recording ---

    fun setRecordingAutomation(armed: Boolean) { _recordingAutomation.value = armed }
    fun toggleRecordingAutomation() { _recordingAutomation.value = !_recordingAutomation.value }

    fun recordAutomationIfArmed(targetParam: String, normalizedValue: Float) {
        if (!_recordingAutomation.value || !engine.isPlaying) return
        val loopTicks = (project.value.activePattern.stepCount * PulseForgeProject.TICKS_PER_STEP).toLong().coerceAtLeast(24L)
        val tick = (engine.currentTick.toLong() % loopTicks + loopTicks) % loopTicks
        execute(RecordAutomationPointCommand(targetParam, tick, normalizedValue), recordUndo = false)
    }

    fun upsertAutomationLane(lane: AutomationLane, recordUndo: Boolean = true) = execute(UpsertAutomationLaneCommand(lane), recordUndo)
    fun deleteAutomationLane(targetParam: String) = execute(DeleteAutomationLaneCommand(targetParam), recordUndo = true)
    fun clearAutomationLane(targetParam: String) = execute(ClearAutomationLaneCommand(targetParam), recordUndo = true)
    fun toggleAutomationLaneEnabled(targetParam: String, enabled: Boolean) =
        execute(ToggleAutomationLaneEnabledCommand(targetParam, enabled), recordUndo = true)

    // --- Phase 6: Live Performance FX & Hardware MIDI ---

    fun setLiveStutter(active: Boolean, divisionBeats: Float = 0.25f) {
        engine.liveFxState.stutterDivisionBeats = divisionBeats
        engine.liveFxState.stutterActive = active
    }

    fun toggleLiveStutter(divisionBeats: Float = 0.25f) {
        engine.liveFxState.stutterDivisionBeats = divisionBeats
        engine.liveFxState.stutterActive = !engine.liveFxState.stutterActive
    }

    fun setLiveTapeStop(active: Boolean) {
        engine.liveFxState.tapeStopActive = active
    }

    fun setLiveXy(enabled: Boolean, x: Float, y: Float, mode: Int) {
        engine.liveFxState.xyMode = mode
        engine.liveFxState.xyX = x.coerceIn(0f, 1f)
        engine.liveFxState.xyY = y.coerceIn(0f, 0.88f)
        engine.liveFxState.xyEnabled = enabled
    }

    fun refreshMidiDevices() = midiManager.refreshDevices()
    fun connectMidiDevice(deviceId: Int) = midiManager.connect(deviceId)
    fun disconnectMidiDevice() = midiManager.disconnect()
    fun startMidiLearn(target: MidiTarget) = midiManager.startLearn(target)
    fun cancelMidiLearn() = midiManager.cancelLearn()

    fun removeMidiMapping(cc: Int) {
        val updated = MidiMappingCodec.removeCc(_midiMappings.value, cc)
        _midiMappings.value = updated
        midiMappingStore.save(updated)
    }

    fun resetMidiMappings() {
        _midiMappings.value = midiMappingStore.reset()
    }

    fun importMidiMappings(mappings: List<MidiCcMapping>) {
        val clean = mappings.filter { it.cc in 0..127 }.distinctBy { it.cc }.sortedBy { it.cc }
        if (clean.isEmpty()) return
        _midiMappings.value = clean
        midiMappingStore.save(clean)
    }

    private fun dispatchMidiCc(cc: Int, norm: Float) {
        MidiCcDispatcher.dispatch(
            mappings = _midiMappings.value,
            cc = cc,
            norm = norm,
            engine = engine,
            onMasterVolume = { setMasterVolume(it, recordUndo = false) },
            onSwing = { setSwing(it, recordUndo = false) },
            onLiveXy = { enabled, x, y, mode -> setLiveXy(enabled, x, y, mode) },
            onLiveStutter = { active, div -> setLiveStutter(active, div) },
            onLiveTapeStop = { setLiveTapeStop(it) },
            onTogglePlayPause = { togglePlayPause() }
        )
    }

    fun encodeProjectJson(): String = repository.encodeToJson(project.value)

    // --- Phase 5: Customizable Studio Preset Library ---

    fun applyCustomPreset(preset: CustomStudioPreset) {
        execute(preset.buildApplyCommand(project.value), recordUndo = true)
    }

    fun saveCurrentAsPreset(name: String, category: PresetCategory, description: String) =
        presetController.captureFromProject(project.value, name, category, description)

    fun updateCustomPreset(preset: CustomStudioPreset) = presetController.upsert(preset)
    fun duplicateCustomPreset(id: String) = presetController.duplicate(id)
    fun deleteCustomPreset(id: String) = presetController.delete(id)
    fun togglePresetFavorite(id: String) = presetController.toggleFavorite(id)
    fun exportPresetsBackupJson(): String = presetController.exportBackupJson()
    fun exportSinglePresetJson(preset: CustomStudioPreset): String = presetController.exportSinglePresetJson(preset)
    fun importPresetsBackupJson(raw: String): Result<Int> = presetController.importBackupJson(raw)
}
