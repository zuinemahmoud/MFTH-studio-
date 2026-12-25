package com.example.pulseforge.synth

import kotlin.math.pow

/**
 * Pure Kotlin PolyBLEP (Polynomial Band-Limited Step) anti-aliasing math helper
 * for oscillator transitions (sawtooth, square, pulse).
 */
object PolyBlep {
    fun polyBlep(t: Float, dt: Float): Float {
        if (dt <= 0.00001f) return 0f
        if (t < dt) {
            val tc = t / dt
            return tc + tc - tc * tc - 1f
        } else if (t > 1f - dt) {
            val tc = (t - 1f) / dt
            return tc * tc + tc + tc + 1f
        }
        return 0f
    }

    /**
     * Converts MIDI note number (0..127) to frequency in Hertz.
     */
    fun midiToFreq(midiNote: Int): Float {
        return (440.0 * 2.0.pow((midiNote - 69) / 12.0)).toFloat()
    }
}
