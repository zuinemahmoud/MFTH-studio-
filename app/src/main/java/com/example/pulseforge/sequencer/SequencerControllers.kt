package com.example.pulseforge.sequencer

import android.content.Context
import com.example.pulseforge.audio.MidiCcMapping
import com.example.pulseforge.audio.MidiMappingCodec
import com.example.pulseforge.audio.MidiTarget
import com.example.pulseforge.audio.PulseAudioEngine
import com.example.pulseforge.files.CustomStudioPreset
import com.example.pulseforge.files.PresetCategory
import com.example.pulseforge.files.UserPresetRepository
import com.example.pulseforge.model.PulseForgeProject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Runs real-time audio stability stress tests independently from [SequencerViewModel].
 */
internal class StressTestController(
    private val engine: PulseAudioEngine,
    private val scope: CoroutineScope
) {
    private val _state = MutableStateFlow(StressTestState())
    val state: StateFlow<StressTestState> = _state.asStateFlow()

    private var job: Job? = null

    fun start(targetSeconds: Int = 300) {
        job?.cancel()
        val startSnapshot = engine.readTelemetry()
        val baselineUnderruns = startSnapshot.underrunCount
        if (!engine.isPlaying) {
            engine.play()
        }
        _state.value = StressTestState(
            isRunning = true,
            elapsedSec = 0,
            targetSec = targetSeconds,
            startUnderruns = baselineUnderruns,
            verdict = StressTestVerdict.RUNNING
        )
        job = scope.launch {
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
                _state.value = StressTestState(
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
            val finalState = _state.value
            val passed = finalState.underrunsDuringTest == 0 && finalState.avgCpuPct < 50f
            _state.value = finalState.copy(
                isRunning = false,
                verdict = if (passed) StressTestVerdict.PASS else StressTestVerdict.WARN
            )
        }
    }

    fun stop() {
        job?.cancel()
        job = null
        val cur = _state.value
        if (cur.isRunning) {
            val passed = cur.underrunsDuringTest == 0 && cur.avgCpuPct < 50f
            _state.value = cur.copy(
                isRunning = false,
                verdict = if (cur.elapsedSec >= 5 && passed) StressTestVerdict.PASS
                else if (cur.elapsedSec >= 5) StressTestVerdict.WARN
                else StressTestVerdict.IDLE
            )
        }
    }

    fun cancel() {
        job?.cancel()
        job = null
    }
}

/**
 * Pure dispatcher translating normalized hardware MIDI CC messages into live engine actions.
 */
internal object MidiCcDispatcher {
    fun dispatch(
        mappings: List<MidiCcMapping>,
        cc: Int,
        norm: Float,
        engine: PulseAudioEngine,
        onMasterVolume: (Float) -> Unit,
        onSwing: (Float) -> Unit,
        onLiveXy: (Boolean, Float, Float, Int) -> Unit,
        onLiveStutter: (Boolean, Float) -> Unit,
        onLiveTapeStop: (Boolean) -> Unit,
        onTogglePlayPause: () -> Unit
    ) {
        val target = MidiMappingCodec.targetForCc(mappings, cc) ?: return
        when (target) {
            MidiTarget.MASTER_VOLUME -> onMasterVolume(norm * 1.1f)
            MidiTarget.SWING -> onSwing(norm * 0.6f)
            MidiTarget.XY_X -> onLiveXy(true, norm, engine.liveFxState.xyY, engine.liveFxState.xyMode)
            MidiTarget.XY_Y -> onLiveXy(true, engine.liveFxState.xyX, norm * 0.88f, engine.liveFxState.xyMode)
            MidiTarget.STUTTER_TOGGLE -> onLiveStutter(norm >= 0.5f, engine.liveFxState.stutterDivisionBeats)
            MidiTarget.TAPE_STOP_TOGGLE -> onLiveTapeStop(norm >= 0.5f)
            MidiTarget.PLAY_PAUSE -> if (norm >= 0.5f) onTogglePlayPause()
        }
    }
}

/**
 * Manages the user-authored studio preset library state and backup serialization.
 */
internal class CustomPresetController(context: Context) {
    private val repository = UserPresetRepository(context)
    private val _userPresets = MutableStateFlow(repository.loadOrSeed())
    val userPresets: StateFlow<List<CustomStudioPreset>> = _userPresets.asStateFlow()

    fun captureFromProject(
        project: PulseForgeProject,
        name: String,
        category: PresetCategory,
        description: String
    ) {
        _userPresets.value = repository.captureFromProject(
            existing = _userPresets.value,
            project = project,
            name = name,
            category = category,
            description = description
        )
    }

    fun upsert(preset: CustomStudioPreset) {
        _userPresets.value = repository.upsert(_userPresets.value, preset)
    }

    fun duplicate(id: String) {
        _userPresets.value = repository.duplicate(_userPresets.value, id)
    }

    fun delete(id: String) {
        _userPresets.value = repository.delete(_userPresets.value, id)
    }

    fun toggleFavorite(id: String) {
        _userPresets.value = repository.toggleFavorite(_userPresets.value, id)
    }

    fun exportBackupJson(): String = repository.exportBackupJson(_userPresets.value)

    fun exportSinglePresetJson(preset: CustomStudioPreset): String = repository.exportSinglePresetJson(preset)

    fun importBackupJson(raw: String): Result<Int> {
        val prevCount = _userPresets.value.size
        return repository.importBackupJson(_userPresets.value, raw).map { merged ->
            _userPresets.value = merged
            (merged.size - prevCount).coerceAtLeast(0)
        }
    }
}

/**
 * Estimates BPM from recent tap timestamps.
 */
internal class TapTempoTracker {
    private val timestamps = ArrayDeque<Long>()

    fun recordTap(nowMs: Long = System.currentTimeMillis()): Float? {
        if (timestamps.isNotEmpty() && nowMs - timestamps.last() > 2500L) {
            timestamps.clear()
        }
        timestamps.addLast(nowMs)
        if (timestamps.size > 5) {
            timestamps.removeFirst()
        }
        if (timestamps.size < 2) return null
        var totalDiff = 0L
        for (i in 1 until timestamps.size) {
            totalDiff += timestamps[i] - timestamps[i - 1]
        }
        val avgMs = totalDiff.toFloat() / (timestamps.size - 1)
        if (avgMs <= 200f) return null
        return kotlin.math.round((60000f / avgMs).coerceIn(PulseForgeProject.MIN_BPM, PulseForgeProject.MAX_BPM))
    }
}
