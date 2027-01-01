package com.example.pulseforge.audio

import com.example.pulseforge.model.PulseForgeProject

/**
 * Sample-accurate, zero-drift timeline clock for the Arranger (96 PPQ).
 *
 * Instead of accumulating floating-point deltas sample by sample (which drifts over long songs),
 * every tick position is computed directly from the exact monotonic sample offset since the last
 * tempo/seek/loop anchor:
 *   tick = anchorTick + ((currentSample - anchorSample) * bpm * 96.0) / (60.0 * sampleRate)
 *
 * Guarantees exact bar starts over arbitrary song durations with zero cumulative drift.
 */
class ArrangerClock(
    sampleRate: Double = 48000.0,
    bpm: Double = 122.0,
    ticksPerBeat: Long = PulseForgeProject.TICKS_PER_QUARTER.toLong(),
    ticksPerBar: Long = PulseForgeProject.TICKS_PER_QUARTER * 4L,
    totalTicks: Long = PulseForgeProject.TICKS_PER_QUARTER * 4L * 16L
) {
    var sampleRate: Double = sampleRate.coerceAtLeast(8000.0)
        private set

    var bpm: Double = bpm.coerceIn(PulseForgeProject.MIN_BPM.toDouble(), PulseForgeProject.MAX_BPM.toDouble())
        private set

    var ticksPerBeat: Long = ticksPerBeat.coerceAtLeast(1L)
        private set

    var ticksPerBar: Long = ticksPerBar.coerceAtLeast(1L)
        private set

    var totalTicks: Long = totalTicks.coerceAtLeast(ticksPerBar)
        private set

    var loopEnabled: Boolean = false
        private set
    var loopStartTick: Long = 0L
        private set
    var loopEndTick: Long = this.totalTicks
        private set

    var totalSamplesPlayed: Long = 0L
        private set

    var currentTick: Double = 0.0
        private set

    private var anchorSample: Long = 0L
    private var anchorTick: Double = 0.0
    private var ticksPerSample: Double = SampleClock.computeTicksPerSample(this.bpm, this.sampleRate)
    private var lastBeatIndex: Long = -1L
    private var lastBarIndex: Long = -1L

    fun configureTimeline(
        newTotalTicks: Long,
        newTicksPerBeat: Long,
        newTicksPerBar: Long,
        newLoopEnabled: Boolean,
        newLoopStartTick: Long,
        newLoopEndTick: Long
    ) {
        ticksPerBeat = newTicksPerBeat.coerceAtLeast(1L)
        ticksPerBar = newTicksPerBar.coerceAtLeast(ticksPerBeat)
        totalTicks = newTotalTicks.coerceAtLeast(ticksPerBar)
        loopEnabled = newLoopEnabled
        loopStartTick = newLoopStartTick.coerceIn(0L, (totalTicks - ticksPerBar).coerceAtLeast(0L))
        loopEndTick = newLoopEndTick.coerceIn(loopStartTick + 1L, totalTicks)
        if (currentTick >= totalTicks) {
            seekToTick(currentTick % totalTicks)
        }
    }

    fun setSampleRate(newSampleRate: Double) {
        rebaseAnchor()
        sampleRate = newSampleRate.coerceAtLeast(8000.0)
        ticksPerSample = SampleClock.computeTicksPerSample(bpm, sampleRate)
    }

    fun setBpm(newBpm: Double) {
        val clamped = newBpm.coerceIn(PulseForgeProject.MIN_BPM.toDouble(), PulseForgeProject.MAX_BPM.toDouble())
        if (clamped == bpm) return
        rebaseAnchor()
        bpm = clamped
        ticksPerSample = SampleClock.computeTicksPerSample(bpm, sampleRate)
    }

    fun seekToTick(targetTick: Double) {
        val safeTick = targetTick.coerceIn(0.0, (totalTicks - 1e-6).coerceAtLeast(0.0))
        anchorSample = totalSamplesPlayed
        anchorTick = safeTick
        currentTick = safeTick
        lastBeatIndex = -1L
        lastBarIndex = -1L
    }

    fun seekToBar(barIndex: Int) {
        seekToTick((barIndex.coerceAtLeast(0) * ticksPerBar).toDouble())
    }

    fun reset(startTick: Double = 0.0) {
        totalSamplesPlayed = 0L
        anchorSample = 0L
        val safeTick = startTick.coerceIn(0.0, (totalTicks - 1e-6).coerceAtLeast(0.0))
        anchorTick = safeTick
        currentTick = safeTick
        lastBeatIndex = -1L
        lastBarIndex = -1L
    }

    /**
     * Current beat/bar transition result written into caller-owned primitive fields
     * to guarantee zero allocations inside the audio callback.
     */
    class StepResult {
        var tickBefore: Double = 0.0
        var tickAfter: Double = 0.0
        var wrapped: Boolean = false
        var triggeredBeat: Boolean = false
        var isBarDownbeat: Boolean = false
        var barIndex: Long = 0L
    }

    /**
     * Advances the clock by exactly ONE audio sample with zero cumulative floating-point drift.
     */
    fun advanceOneSample(out: StepResult) {
        val tickBefore = currentTick
        val beatBefore = (tickBefore / ticksPerBeat.toDouble()).toLong()
        val barBefore = (tickBefore / ticksPerBar.toDouble()).toLong()

        var wrapped = false
        var triggeredBeat = false
        var isDownbeat = false

        if (beatBefore != lastBeatIndex) {
            lastBeatIndex = beatBefore
            triggeredBeat = true
            if (barBefore != lastBarIndex) {
                lastBarIndex = barBefore
                isDownbeat = true
            }
        }

        out.tickBefore = tickBefore
        out.wrapped = false
        out.triggeredBeat = triggeredBeat
        out.isBarDownbeat = isDownbeat
        out.barIndex = barBefore

        totalSamplesPlayed++
        var nextTick = anchorTick + (totalSamplesPlayed - anchorSample).toDouble() * ticksPerSample

        val wrapEnd = if (loopEnabled) loopEndTick.toDouble() else totalTicks.toDouble()
        val wrapStart = if (loopEnabled) loopStartTick.toDouble() else 0.0
        if (nextTick >= wrapEnd) {
            val span = (wrapEnd - wrapStart).coerceAtLeast(1.0)
            val overflow = (nextTick - wrapEnd) % span
            nextTick = wrapStart + overflow
            anchorSample = totalSamplesPlayed
            anchorTick = nextTick
            lastBeatIndex = -1L
            lastBarIndex = -1L
            wrapped = true
        }

        currentTick = nextTick
        out.tickAfter = nextTick
        out.wrapped = wrapped
    }

    private fun rebaseAnchor() {
        anchorTick = currentTick
        anchorSample = totalSamplesPlayed
    }

    companion object {
        /**
         * Exact sample index for a given bar boundary at constant [bpm] and [sampleRate].
         */
        fun sampleIndexForTick(tick: Double, bpm: Double, sampleRate: Double): Double {
            return (tick * 60.0 * sampleRate) / (bpm * PulseForgeProject.TICKS_PER_QUARTER.toDouble())
        }

        fun totalSongFrames(totalTicks: Long, bpm: Double, sampleRate: Int): Long {
            val safeBpm = bpm.coerceIn(PulseForgeProject.MIN_BPM.toDouble(), PulseForgeProject.MAX_BPM.toDouble())
            val frames = sampleIndexForTick(totalTicks.toDouble(), safeBpm, sampleRate.toDouble())
            return kotlin.math.ceil(frames).toLong().coerceAtLeast(1L)
        }

        fun durationSeconds(totalTicks: Long, bpm: Double): Double {
            val safeBpm = bpm.coerceIn(PulseForgeProject.MIN_BPM.toDouble(), PulseForgeProject.MAX_BPM.toDouble())
            return (totalTicks.toDouble() * 60.0) / (safeBpm * PulseForgeProject.TICKS_PER_QUARTER.toDouble())
        }

        fun formatTimeMmSs(seconds: Double): String {
            val totalSec = seconds.toInt().coerceAtLeast(0)
            val min = totalSec / 60
            val sec = totalSec % 60
            return "%02d:%02d".format(min, sec)
        }

        fun formatBarBeat(tick: Double, ticksPerBar: Long, ticksPerBeat: Long): String {
            val t = tick.toLong().coerceAtLeast(0L)
            val bar = (t / ticksPerBar.coerceAtLeast(1L)) + 1L
            val beat = ((t % ticksPerBar.coerceAtLeast(1L)) / ticksPerBeat.coerceAtLeast(1L)) + 1L
            return "M%03d·T%d".format(bar, beat)
        }
    }
}
