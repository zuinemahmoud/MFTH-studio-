package com.example.pulseforge.audio

import com.example.pulseforge.model.PulseForgeProject

/**
 * Sample-accurate musical clock at 96 PPQ (ticks per quarter note).
 * Never uses delay(), Handler, or Timer — driven strictly by sample count.
 */
class SampleClock(
    sampleRate: Double = 48000.0,
    bpm: Double = 122.0,
    swing: Float = 0.08f,
    stepCount: Int = 16
) {
    var sampleRate: Double = sampleRate.coerceAtLeast(8000.0)
        private set

    var bpm: Double = bpm.coerceIn(PulseForgeProject.MIN_BPM.toDouble(), PulseForgeProject.MAX_BPM.toDouble())
        private set

    var swing: Float = swing.coerceIn(0f, PulseForgeProject.MAX_SWING)
        private set

    var stepCount: Int = stepCount.coerceIn(1, PulseForgeProject.MAX_STEPS)
        private set

    /**
     * Exact continuous position in ticks inside the current pattern loop.
     */
    var currentTick: Double = 0.0
        private set

    /**
     * Monotonic sample counter since last stop/reset.
     */
    var totalSamplesPlayed: Long = 0L
        private set

    var currentStepIndex: Int = 0
        private set

    private var ticksPerSample: Double = computeTicksPerSample(this.bpm, this.sampleRate)
    private var totalPatternTicks: Double = (this.stepCount * TICKS_PER_STEP).toDouble()

    // Pre-allocated trigger times (in ticks) for every step in the loop (zero alloc on change)
    private val stepTriggerTicks = DoubleArray(PulseForgeProject.MAX_STEPS)
    private var nextStepToFire: Int = 0

    init {
        recomputeSwingTable()
    }

    fun setSampleRate(newSampleRate: Double) {
        sampleRate = newSampleRate.coerceAtLeast(8000.0)
        ticksPerSample = computeTicksPerSample(bpm, sampleRate)
    }

    fun setBpm(newBpm: Double) {
        bpm = newBpm.coerceIn(PulseForgeProject.MIN_BPM.toDouble(), PulseForgeProject.MAX_BPM.toDouble())
        ticksPerSample = computeTicksPerSample(bpm, sampleRate)
    }

    fun setSwing(newSwing: Float) {
        swing = newSwing.coerceIn(0f, PulseForgeProject.MAX_SWING)
        recomputeSwingTable()
    }

    fun setStepCount(newCount: Int) {
        val clamped = newCount.coerceIn(1, PulseForgeProject.MAX_STEPS)
        if (clamped != stepCount) {
            stepCount = clamped
            totalPatternTicks = (stepCount * TICKS_PER_STEP).toDouble()
            if (currentTick >= totalPatternTicks) {
                currentTick %= totalPatternTicks
            }
            recomputeSwingTable()
            resyncNextStep()
        }
    }

    fun reset() {
        currentTick = 0.0
        totalSamplesPlayed = 0L
        currentStepIndex = 0
        nextStepToFire = 0
    }

    /**
     * Advances the clock by exactly ONE audio sample.
     * Returns the step index to trigger on this sample (0..stepCount-1), or -1 if none.
     */
    fun advanceOneSample(): Int {
        var triggeredStep = -1

        if (nextStepToFire < stepCount) {
            val targetTick = stepTriggerTicks[nextStepToFire]
            if (currentTick >= targetTick) {
                triggeredStep = nextStepToFire
                currentStepIndex = nextStepToFire
                nextStepToFire++
            }
        }

        currentTick += ticksPerSample
        totalSamplesPlayed++

        if (currentTick >= totalPatternTicks) {
            currentTick -= totalPatternTicks
            nextStepToFire = 0
        }

        return triggeredStep
    }

    /**
     * Returns the scheduled trigger tick for [stepIndex] including swing offset.
     */
    fun triggerTickForStep(stepIndex: Int): Double {
        return stepTriggerTicks[stepIndex.coerceIn(0, stepCount - 1)]
    }

    private fun recomputeSwingTable() {
        // Odd 16th notes delay up to half a step (12 ticks at swing=1.0, 9 ticks at max 0.75)
        val swingDelayTicks = swing * 0.5 * TICKS_PER_STEP
        for (i in 0 until PulseForgeProject.MAX_STEPS) {
            val base = (i * TICKS_PER_STEP).toDouble()
            stepTriggerTicks[i] = if ((i and 1) == 1) base + swingDelayTicks else base
        }
    }

    private fun resyncNextStep() {
        var found = 0
        for (i in 0 until stepCount) {
            if (stepTriggerTicks[i] > currentTick) {
                found = i
                break
            }
        }
        nextStepToFire = found
    }

    companion object {
        const val TICKS_PER_QUARTER = PulseForgeProject.TICKS_PER_QUARTER // 96 PPQ
        const val TICKS_PER_STEP = PulseForgeProject.TICKS_PER_STEP       // 24 ticks per 16th

        fun computeTicksPerSample(bpm: Double, sampleRate: Double): Double {
            return (bpm * TICKS_PER_QUARTER) / (60.0 * sampleRate)
        }

        fun formatPosition(tick: Double): String {
            val totalTicks = tick.toInt().coerceAtLeast(0)
            val bar = (totalTicks / (TICKS_PER_QUARTER * 4)) + 1
            val beatInBar = ((totalTicks / TICKS_PER_QUARTER) % 4) + 1
            val tickInBeat = totalTicks % TICKS_PER_QUARTER
            return "%03d : %02d : %02d".format(bar, beatInBar, tickInBeat)
        }
    }
}
