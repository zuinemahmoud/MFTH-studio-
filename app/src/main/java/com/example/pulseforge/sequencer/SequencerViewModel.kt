package com.example.pulseforge.sequencer

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.pulseforge.audio.AudioTelemetrySnapshot
import com.example.pulseforge.audio.MidiControllerManager
import com.example.pulseforge.audio.MidiDeviceSummary
import com.example.pulseforge.audio.PulseAudioEngine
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
import com.example.pulseforge.files.ProjectRepository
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
            when (cc) {
                7 -> setMasterVolume(norm * 1.1f, recordUndo = false)
                1, 74 -> setLiveXy(enabled = true, x = norm, y = engine.liveFxState.xyY, mode = engine.liveFxState.xyMode)
            }
        }
    )

    val midiDevices: StateFlow<List<MidiDeviceSummary>> = midiManager.devices
    val midiConnectedName: StateFlow<String?> = midiManager.connectedName
    val midiLastEvent: StateFlow<String> = midiManager.lastEventText

    private var saveJob: Job? = null
    private var tapTimestamps = ArrayDeque<Long>()

    init {
        engine.startEngine()
        midiManager.refreshDevices()
        viewModelScope.launch {
            while (isActive) {
                _telemetry.value = engine.readTelemetry()
                delay(33L) // ~30 Hz UI telemetry polling; audio clock is strictly sample-based
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        saveJob?.cancel()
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

    fun encodeProjectJson(): String = repository.encodeToJson(project.value)
}
