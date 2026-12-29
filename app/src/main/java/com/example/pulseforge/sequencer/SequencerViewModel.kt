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
import com.example.pulseforge.commands.ClearAutomationLaneCommand
import com.example.pulseforge.commands.ClearPatternCommand
import com.example.pulseforge.commands.CommandManager
import com.example.pulseforge.commands.DeleteAutomationLaneCommand
import com.example.pulseforge.commands.PulseCommand
import com.example.pulseforge.commands.RecordAutomationPointCommand
import com.example.pulseforge.commands.RenameProjectCommand
import com.example.pulseforge.commands.ReplaceProjectCommand
import com.example.pulseforge.commands.ResetMixerChannelCommand
import com.example.pulseforge.commands.SetChannelPanCommand
import com.example.pulseforge.commands.SetChannelVolumeCommand
import com.example.pulseforge.commands.SetMasterVolumeCommand
import com.example.pulseforge.commands.SetMetronomeCommand
import com.example.pulseforge.commands.SetPatternStepCountCommand
import com.example.pulseforge.commands.SetStepDetailsCommand
import com.example.pulseforge.commands.SetSwingCommand
import com.example.pulseforge.commands.SetTempoCommand
import com.example.pulseforge.commands.ToggleAutomationLaneEnabledCommand
import com.example.pulseforge.commands.ToggleChannelMuteCommand
import com.example.pulseforge.commands.ToggleChannelSoloCommand
import com.example.pulseforge.commands.ToggleStepCommand
import com.example.pulseforge.commands.UpdateMasterFxCommand
import com.example.pulseforge.commands.UpdateMixerChannelCommand
import com.example.pulseforge.commands.UpsertAutomationLaneCommand
import com.example.pulseforge.files.CustomStudioPreset
import com.example.pulseforge.files.PresetCategory
import com.example.pulseforge.files.ProjectRepository
import com.example.pulseforge.files.UserPresetRepository
import com.example.pulseforge.model.AutomationLane
import com.example.pulseforge.model.ChannelData
import com.example.pulseforge.model.MasterFxData
import com.example.pulseforge.model.MixerChannelData
import com.example.pulseforge.model.PulseForgeProject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class StressTestVerdict(val label: String) {
    IDLE("Inactif"),
    RUNNING("Test en cours…"),
    PASS("Réussi (0 décrochage, < 50 %)"),
    WARN("À optimiser (charge > 50 % ou décrochages)")
}

data class StressTestState(
    val isRunning: Boolean = false,
    val elapsedSec: Int = 0,
    val targetSec: Int = 300,
    val avgCpuPct: Float = 0f,
    val maxCpuPct: Float = 0f,
    val startUnderruns: Int = 0,
    val underrunsDuringTest: Int = 0,
    val maxVoices: Int = 0,
    val peakMemoryMb: Int = 0,
    val verdict: StressTestVerdict = StressTestVerdict.IDLE
)

/**
 * Coordinates CommandManager, ProjectRepository autosave, and PulseAudioEngine.
 * Keeps UI responsive while the audio engine runs uninterrupted on its URGENT_AUDIO thread.
 */
class SequencerViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = ProjectRepository(application)
    private val initialProject = repository.loadOrDefault()

    private val engine = PulseAudioEngine(application, initialProject)

    private val commandManager = CommandManager(
        initialProject = initialProject,
        onProjectChanged = { updated ->
            syncEngineWithProject(updated)
            scheduleAutoSave(updated)
        }
    )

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

    private val _stressTest = MutableStateFlow(StressTestState())
    val stressTest: StateFlow<StressTestState> = _stressTest.asStateFlow()

    private val audioPrefs = application.getSharedPreferences("pulseforge_audio", android.content.Context.MODE_PRIVATE)
    private val _lowPowerMode = MutableStateFlow(audioPrefs.getBoolean("low_power_mode", false))
    val lowPowerMode: StateFlow<Boolean> = _lowPowerMode.asStateFlow()

    private val presetRepository = UserPresetRepository(application)
    private val _userPresets = MutableStateFlow(presetRepository.loadOrSeed())
    val userPresets: StateFlow<List<CustomStudioPreset>> = _userPresets.asStateFlow()

    private var saveJob: Job? = null
    private var stressJob: Job? = null
    private var tapTimestamps = ArrayDeque<Long>()

    init {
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
                    _telemetry.value = engine.readTelemetry()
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

    override fun onCleared() {
        super.onCleared()
        saveJob?.cancel()
        stressJob?.cancel()
        midiManager.disconnect()
        val current = project.value
        repository.save(current)
        engine.stopEngine()
    }

    private fun syncEngineWithProject(proj: PulseForgeProject) {
        engine.publishPattern(proj)
        engine.setBpm(proj.bpm)
        engine.setSwing(proj.swing)
        engine.setMasterVolume(proj.masterVolume)
        engine.setMetronomeEnabled(proj.metronomeEnabled)
    }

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

    fun startStressTest(targetSeconds: Int = 300) {
        stressJob?.cancel()
        val startSnapshot = engine.readTelemetry()
        val baselineUnderruns = startSnapshot.underrunCount
        if (!engine.isPlaying) {
            engine.play()
        }
        _stressTest.value = StressTestState(
            isRunning = true,
            elapsedSec = 0,
            targetSec = targetSeconds,
            startUnderruns = baselineUnderruns,
            verdict = StressTestVerdict.RUNNING
        )
        stressJob = viewModelScope.launch {
            var samples = 0
            var cpuSum = 0.0
            var maxCpu = 0f
            var maxVoices = 0
            var peakMem = 0
            for (sec in 1..targetSeconds) {
                delay(1000L)
                val snap = engine.readTelemetry()
                samples++
                cpuSum += snap.cpuLoadPercent
                if (snap.cpuLoadPercent > maxCpu) maxCpu = snap.cpuLoadPercent
                if (snap.activeVoices > maxVoices) maxVoices = snap.activeVoices
                if (snap.usedMemoryMb > peakMem) peakMem = snap.usedMemoryMb
                val deltaUnderruns = (snap.underrunCount - baselineUnderruns).coerceAtLeast(0)
                _stressTest.value = StressTestState(
                    isRunning = true,
                    elapsedSec = sec,
                    targetSec = targetSeconds,
                    avgCpuPct = (cpuSum / samples).toFloat(),
                    maxCpuPct = maxCpu,
                    startUnderruns = baselineUnderruns,
                    underrunsDuringTest = deltaUnderruns,
                    maxVoices = maxVoices,
                    peakMemoryMb = peakMem,
                    verdict = StressTestVerdict.RUNNING
                )
            }
            val finalState = _stressTest.value
            val passed = finalState.underrunsDuringTest == 0 && finalState.avgCpuPct < 50f
            _stressTest.value = finalState.copy(
                isRunning = false,
                verdict = if (passed) StressTestVerdict.PASS else StressTestVerdict.WARN
            )
        }
    }

    fun stopStressTest() {
        stressJob?.cancel()
        stressJob = null
        val cur = _stressTest.value
        if (cur.isRunning) {
            val passed = cur.underrunsDuringTest == 0 && cur.avgCpuPct < 50f
            _stressTest.value = cur.copy(
                isRunning = false,
                verdict = if (cur.elapsedSec >= 5 && passed) StressTestVerdict.PASS
                else if (cur.elapsedSec >= 5) StressTestVerdict.WARN
                else StressTestVerdict.IDLE
            )
        }
    }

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

    fun toggleMetronome() {
        execute(SetMetronomeCommand(!project.value.metronomeEnabled))
    }

    fun setBpm(bpm: Float, recordUndo: Boolean = true) {
        execute(SetTempoCommand(bpm), recordUndo)
    }

    fun adjustBpm(delta: Float) {
        setBpm(project.value.bpm + delta)
    }

    fun tapTempo() {
        val now = System.currentTimeMillis()
        if (tapTimestamps.isNotEmpty() && now - tapTimestamps.last() > 2500L) {
            tapTimestamps.clear()
        }
        tapTimestamps.addLast(now)
        if (tapTimestamps.size > 5) {
            tapTimestamps.removeFirst()
        }
        if (tapTimestamps.size >= 2) {
            var totalDiff = 0L
            for (i in 1 until tapTimestamps.size) {
                totalDiff += tapTimestamps[i] - tapTimestamps[i - 1]
            }
            val avgMs = totalDiff.toFloat() / (tapTimestamps.size - 1)
            if (avgMs > 200f) {
                val estimatedBpm = (60000f / avgMs).coerceIn(PulseForgeProject.MIN_BPM, PulseForgeProject.MAX_BPM)
                setBpm(kotlin.math.round(estimatedBpm))
            }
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

    fun setChannelVolume(channelId: String, volume: Float, recordUndo: Boolean = false) {
        execute(SetChannelVolumeCommand(channelId, volume), recordUndo)
    }

    fun setChannelPan(channelId: String, pan: Float, recordUndo: Boolean = false) {
        execute(SetChannelPanCommand(channelId, pan), recordUndo)
    }

    fun toggleChannelMute(channelId: String) {
        execute(ToggleChannelMuteCommand(channelId))
    }

    fun toggleChannelSolo(channelId: String) {
        execute(ToggleChannelSoloCommand(channelId))
    }

    fun auditionChannel(channel: ChannelData, velocity: Float = 0.92f) {
        engine.triggerDrum(channel.drumType, velocity, channel.volume, channel.pan)
    }

    fun renameProject(name: String) {
        execute(RenameProjectCommand(name))
    }

    fun resetToDefaultProject() {
        execute(ReplaceProjectCommand(PulseForgeProject.createDefault()))
    }

    // --- Phase 4: Mixer, FX & Send Buses ---

    fun updateMixerChannel(
        channelId: String,
        recordUndo: Boolean = false,
        transform: (MixerChannelData) -> MixerChannelData
    ) {
        execute(UpdateMixerChannelCommand(channelId, transform), recordUndo)
    }

    fun resetMixerChannel(channelId: String) {
        execute(ResetMixerChannelCommand(channelId), recordUndo = true)
    }

    fun updateMasterFx(
        recordUndo: Boolean = false,
        transform: (MasterFxData) -> MasterFxData
    ) {
        execute(UpdateMasterFxCommand(transform), recordUndo)
    }

    // --- Phase 4: Automations & Live Recording ---

    fun setRecordingAutomation(armed: Boolean) {
        _recordingAutomation.value = armed
    }

    fun toggleRecordingAutomation() {
        _recordingAutomation.value = !_recordingAutomation.value
    }

    fun recordAutomationIfArmed(targetParam: String, normalizedValue: Float) {
        if (!_recordingAutomation.value || !engine.isPlaying) return
        val loopTicks = (project.value.activePattern.stepCount * PulseForgeProject.TICKS_PER_STEP).toLong().coerceAtLeast(24L)
        val tick = (engine.currentTick.toLong() % loopTicks + loopTicks) % loopTicks
        execute(
            RecordAutomationPointCommand(
                targetParam = targetParam,
                tick = tick,
                normalizedValue = normalizedValue
            ),
            recordUndo = false
        )
    }

    fun upsertAutomationLane(lane: AutomationLane, recordUndo: Boolean = true) {
        execute(UpsertAutomationLaneCommand(lane), recordUndo)
    }

    fun deleteAutomationLane(targetParam: String) {
        execute(DeleteAutomationLaneCommand(targetParam), recordUndo = true)
    }

    fun clearAutomationLane(targetParam: String) {
        execute(ClearAutomationLaneCommand(targetParam), recordUndo = true)
    }

    fun toggleAutomationLaneEnabled(targetParam: String, enabled: Boolean) {
        execute(ToggleAutomationLaneEnabledCommand(targetParam, enabled), recordUndo = true)
    }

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

    private fun dispatchMidiCc(cc: Int, norm: Float) {
        val target = MidiMappingCodec.targetForCc(_midiMappings.value, cc) ?: return
        when (target) {
            MidiTarget.MASTER_VOLUME -> setMasterVolume(norm * 1.1f, recordUndo = false)
            MidiTarget.SWING -> setSwing(norm * 0.6f, recordUndo = false)
            MidiTarget.XY_X -> setLiveXy(enabled = true, x = norm, y = engine.liveFxState.xyY, mode = engine.liveFxState.xyMode)
            MidiTarget.XY_Y -> setLiveXy(enabled = true, x = engine.liveFxState.xyX, y = norm * 0.88f, mode = engine.liveFxState.xyMode)
            MidiTarget.STUTTER_TOGGLE -> if (norm >= 0.5f) {
                setLiveStutter(true, engine.liveFxState.stutterDivisionBeats)
            } else {
                setLiveStutter(false, engine.liveFxState.stutterDivisionBeats)
            }
            MidiTarget.TAPE_STOP_TOGGLE -> setLiveTapeStop(norm >= 0.5f)
            MidiTarget.PLAY_PAUSE -> if (norm >= 0.5f) togglePlayPause()
        }
    }

    fun encodeProjectJson(): String = repository.encodeToJson(project.value)

    // --- Phase 5: Customizable Studio Preset Library ---

    fun applyCustomPreset(preset: CustomStudioPreset) {
        execute(preset.buildApplyCommand(project.value), recordUndo = true)
    }

    fun saveCurrentAsPreset(name: String, category: PresetCategory, description: String) {
        _userPresets.value = presetRepository.captureFromProject(
            existing = _userPresets.value,
            project = project.value,
            name = name,
            category = category,
            description = description
        )
    }

    fun updateCustomPreset(preset: CustomStudioPreset) {
        _userPresets.value = presetRepository.upsert(_userPresets.value, preset)
    }

    fun duplicateCustomPreset(id: String) {
        _userPresets.value = presetRepository.duplicate(_userPresets.value, id)
    }

    fun deleteCustomPreset(id: String) {
        _userPresets.value = presetRepository.delete(_userPresets.value, id)
    }

    fun togglePresetFavorite(id: String) {
        _userPresets.value = presetRepository.toggleFavorite(_userPresets.value, id)
    }

    fun exportPresetsBackupJson(): String = presetRepository.exportBackupJson(_userPresets.value)

    fun exportSinglePresetJson(preset: CustomStudioPreset): String = presetRepository.exportSinglePresetJson(preset)

    fun importPresetsBackupJson(raw: String): Result<Int> {
        val prevCount = _userPresets.value.size
        return presetRepository.importBackupJson(_userPresets.value, raw).map { merged ->
            _userPresets.value = merged
            (merged.size - prevCount).coerceAtLeast(0)
        }
    }
}
