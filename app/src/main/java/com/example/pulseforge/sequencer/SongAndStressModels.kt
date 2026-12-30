package com.example.pulseforge.sequencer

import com.example.pulseforge.model.PulseForgeProject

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
 * Pure helper computing cumulative section duration in frames for multi-pattern Song Mode renders.
 */
object SongRenderPlan {
    const val DEFAULT_TAIL_SECONDS = 0.45
    const val SHORT_TAIL_SECONDS = 0.05

    fun sectionFrameCount(stepCount: Int, bpm: Float, sampleRate: Int): Int {
        val safeBpm = bpm.coerceIn(40f, 240f).toDouble()
        val secPerStep = 60.0 / safeBpm / 4.0
        val steps = stepCount.coerceIn(1, PulseForgeProject.MAX_STEPS)
        return (steps * secPerStep * sampleRate).toInt().coerceAtLeast(1)
    }

    fun tailFrameCount(project: PulseForgeProject, sampleRate: Int): Int {
        val tailSec = if (project.masterFx.reverbEnabled || project.masterFx.delayEnabled) {
            DEFAULT_TAIL_SECONDS
        } else {
            SHORT_TAIL_SECONDS
        }
        return (tailSec * sampleRate).toInt().coerceAtLeast(0)
    }

    fun totalSongFrames(project: PulseForgeProject, sampleRate: Int): Int {
        val sectionFrames = project.resolvedSongPatterns()
            .sumOf { sectionFrameCount(it.stepCount, project.bpm, sampleRate) }
        return (sectionFrames + tailFrameCount(project, sampleRate))
            .coerceIn(sampleRate / 2, sampleRate * 180)
    }

    fun estimateSongDurationSeconds(project: PulseForgeProject): Double {
        val safeBpm = project.bpm.coerceIn(40f, 240f).toDouble()
        val secPerStep = 60.0 / safeBpm / 4.0
        val tail = if (project.masterFx.reverbEnabled || project.masterFx.delayEnabled) {
            DEFAULT_TAIL_SECONDS
        } else {
            SHORT_TAIL_SECONDS
        }
        return (project.totalSongSteps() * secPerStep + tail).coerceIn(0.5, 180.0)
    }
}
