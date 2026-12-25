package com.example.pulseforge.sequencer

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.pulseforge.audio.AudioTelemetrySnapshot
import com.example.pulseforge.audio.PulseAudioEngine
import com.example.pulseforge.commands.ClearPatternCommand
import com.example.pulseforge.commands.CommandManager
import com.example.pulseforge.commands.PulseCommand
import com.example.pulseforge.commands.RenameProjectCommand
import com.example.pulseforge.commands.ReplaceProjectCommand
import com.example.pulseforge.commands.SetChannelPanCommand
import com.example.pulseforge.commands.SetChannelVolumeCommand
import com.example.pulseforge.commands.SetMasterVolumeCommand
import com.example.pulseforge.commands.SetMetronomeCommand
import com.example.pulseforge.commands.SetPatternStepCountCommand
import com.example.pulseforge.commands.SetStepDetailsCommand
import com.example.pulseforge.commands.SetSwingCommand
import com.example.pulseforge.commands.SetTempoCommand
import com.example.pulseforge.commands.ToggleChannelMuteCommand
import com.example.pulseforge.commands.ToggleChannelSoloCommand
import com.example.pulseforge.commands.ToggleStepCommand
import com.example.pulseforge.files.ProjectRepository
import com.example.pulseforge.model.ChannelData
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

    private var saveJob: Job? = null
    private var tapTimestamps = ArrayDeque<Long>()

    init {
        engine.startEngine()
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

    fun encodeProjectJson(): String = repository.encodeToJson(project.value)
}
