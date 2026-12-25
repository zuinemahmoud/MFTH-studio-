package com.example.pulseforge.synth

import kotlin.math.PI

/**
 * Pure Kotlin zero-allocation DSP math helpers for the real-time audio loop.
 */
object FastDspMath {
    const val TWO_PI = (2.0 * PI).toFloat()

    /**
     * Fast Padé approximation of tanh(x), accurate and safe for soft saturation/limiting.
     */
    fun tanhApprox(x: Float): Float {
        if (x > 3.5f) return 1f
        if (x < -3.5f) return -1f
        val x2 = x * x
        return x * (27f + x2) / (27f + 9f * x2)
    }

    /**
     * Guards against NaN / Infinity propagating through filters or AudioTrack.
     */
    fun sanitize(x: Float): Float {
        return if (x.isFinite()) x else 0f
    }

    /**
     * Deterministic xorshift32 PRNG returning [-1f, +1f] without allocating.
     */
    fun nextNoiseSample(seed: Int): Pair<Int, Float> {
        var s = if (seed == 0) 0x6D2B79F5 else seed
        s = s xor (s shl 13)
        s = s xor (s ushr 17)
        s = s xor (s shl 5)
        val norm = (s ushr 8) * (1f / 8388608f) - 1f
        return s to norm
    }

    /**
     * Inline xorshift32 returning next integer state (caller converts to float to avoid Pair boxing).
     */
    fun nextSeed(seed: Int): Int {
        var s = if (seed == 0) 0x6D2B79F5 else seed
        s = s xor (s shl 13)
        s = s xor (s ushr 17)
        s = s xor (s shl 5)
        return s
    }

    fun seedToNoise(seed: Int): Float {
        return (seed ushr 8) * (1f / 8388608f) - 1f
    }

    /**
     * Returns a deterministic float in [0f, 1f) from a PRNG seed.
     */
    fun seedToUnit(seed: Int): Float {
        return (seed ushr 8) * (1f / 16777216f)
    }

    fun expDecayPerSample(decaySeconds: Float, sampleRate: Float): Float {
        val safeDecay = if (decaySeconds < 0.001f) 0.001f else decaySeconds
        return kotlin.math.exp(-1.0 / (safeDecay * sampleRate)).toFloat()
    }

    /**
     * Equal-power stereo panning gains. Writes into caller-owned result arrays or helper.
     */
    fun panLeft(pan: Float): Float {
        val angle = (pan.coerceIn(-1f, 1f) + 1f) * 0.25f * PI.toFloat()
        return kotlin.math.cos(angle)
    }

    fun panRight(pan: Float): Float {
        val angle = (pan.coerceIn(-1f, 1f) + 1f) * 0.25f * PI.toFloat()
        return kotlin.math.sin(angle)
    }
}
