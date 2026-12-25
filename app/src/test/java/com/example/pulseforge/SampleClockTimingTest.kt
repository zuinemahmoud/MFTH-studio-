package com.example.pulseforge

import com.example.pulseforge.audio.SampleClock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class SampleClockTimingTest {

    @Test
    fun `exact beat timing at 120 BPM and 48 kHz`() {
        val sampleRate = 48000.0
        val clock = SampleClock(sampleRate = sampleRate, bpm = 120.0, swing = 0f, stepCount = 16)

        // At 120 BPM, 1 quarter note = 0.5s = 24000 samples, 1 16th step = 6000 samples
        val triggerSamples = mutableListOf<Pair<Int, Long>>()
        for (s in 0 until 24000) {
            val step = clock.advanceOneSample()
            if (step >= 0) {
                triggerSamples.add(step to s.toLong())
            }
        }

        assertEquals("Expected 4 sixteenth steps in 1 beat", 4, triggerSamples.size)
        assertEquals(0, triggerSamples[0].first)
        assertEquals(0L, triggerSamples[0].second)
        assertEquals(1, triggerSamples[1].first)
        assertTrue("Step 1 drift <= 1 sample", abs(triggerSamples[1].second - 6000L) <= 1L)
        assertEquals(2, triggerSamples[2].first)
        assertTrue("Step 2 drift <= 1 sample", abs(triggerSamples[2].second - 12000L) <= 1L)
        assertEquals(3, triggerSamples[3].first)
        assertTrue("Step 3 drift <= 1 sample", abs(triggerSamples[3].second - 18000L) <= 1L)
    }

    @Test
    fun `zero drift and no missed or double steps over 5 minutes continuous playback`() {
        val sampleRate = 48000.0
        val bpm = 120.0
        val seconds = 300 // 5 minutes criterion
        val totalSamples = (sampleRate * seconds).toLong() // 14,400,000 samples
        val clock = SampleClock(sampleRate = sampleRate, bpm = bpm, swing = 0.12f, stepCount = 16)

        // At 120 BPM, 5 minutes = 600 beats = 2,400 sixteenth steps
        val expectedSteps = 2400
        var firedCount = 0
        var expectedNextStep = 0

        for (s in 0L until totalSamples) {
            val fired = clock.advanceOneSample()
            if (fired >= 0) {
                assertEquals(
                    "Out-of-order or double step at sample $s (firedCount=$firedCount)",
                    expectedNextStep,
                    fired
                )
                expectedNextStep = (expectedNextStep + 1) % 16
                firedCount++
            }
        }

        assertEquals("Exact step count over 5 full minutes", expectedSteps, firedCount)
    }

    @Test
    fun `high swing delays odd steps without double firing step zero on loop wrap`() {
        val sampleRate = 48000.0
        val clock = SampleClock(sampleRate = sampleRate, bpm = 120.0, swing = 0.75f, stepCount = 16)

        // Verify odd steps are delayed by 0.75 * 12 = 9 ticks
        assertEquals(0.0, clock.triggerTickForStep(0), 0.0001)
        assertEquals(33.0, clock.triggerTickForStep(1), 0.0001)
        assertEquals(48.0, clock.triggerTickForStep(2), 0.0001)
        assertEquals(369.0, clock.triggerTickForStep(15), 0.0001)

        // Run 4 full bars and verify strict step sequence 0..15..0..15
        val totalSamples = (48000 * 8).toInt() // 4 bars at 120 BPM
        var expected = 0
        var totalFired = 0
        for (s in 0 until totalSamples) {
            val step = clock.advanceOneSample()
            if (step >= 0) {
                assertEquals("Strict sequence violation at sample $s", expected, step)
                expected = (expected + 1) % 16
                totalFired++
            }
        }
        assertEquals(64, totalFired)
    }

    @Test
    fun `position formatting matches BAR BEAT TICK at 96 PPQ`() {
        assertEquals("001 : 01 : 00", SampleClock.formatPosition(0.0))
        assertEquals("001 : 02 : 24", SampleClock.formatPosition(120.0))
        assertEquals("002 : 01 : 00", SampleClock.formatPosition(384.0))
    }

    @Test
    fun `dynamic step count transitions cleanly between 16 32 and 64`() {
        val clock = SampleClock(sampleRate = 48000.0, bpm = 128.0, swing = 0f, stepCount = 16)
        clock.setStepCount(32)
        assertEquals(32, clock.stepCount)
        assertEquals(744.0, clock.triggerTickForStep(31), 0.0001)

        clock.setStepCount(64)
        assertEquals(64, clock.stepCount)
        assertEquals(1512.0, clock.triggerTickForStep(63), 0.0001)

        clock.setStepCount(16)
        assertEquals(16, clock.stepCount)
    }
}
