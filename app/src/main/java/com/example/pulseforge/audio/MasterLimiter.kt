package com.example.pulseforge.audio

import com.example.pulseforge.synth.FastDspMath
import kotlin.math.abs

/**
 * Stereo linked peak limiter with gentle tanh saturation ceiling.
 * Zero allocations; keeps output safe below 0 dBFS.
 */
class MasterLimiter(sampleRate: Float = 48000f) {
    private var envelope = 1.0f
    private var releaseCoeff = FastDspMath.expDecayPerSample(0.085f, sampleRate)
    private val ceiling = 0.94f

    fun setSampleRate(sampleRate: Float) {
        releaseCoeff = FastDspMath.expDecayPerSample(0.085f, sampleRate.coerceAtLeast(8000f))
    }

    fun reset() {
        envelope = 1.0f
    }

    fun processBlock(interleavedStereo: FloatArray, frameCount: Int, masterGain: Float) {
        val len = frameCount * 2
        var env = envelope
        val rel = releaseCoeff
        var i = 0
        while (i < len) {
            var l = FastDspMath.sanitize(interleavedStereo[i] * masterGain)
            var r = FastDspMath.sanitize(interleavedStereo[i + 1] * masterGain)

            val peak = maxOf(abs(l), abs(r))
            val desiredGain = if (peak > ceiling) ceiling / peak else 1.0f

            if (desiredGain < env) {
                // Fast attack to stop clipping immediately
                env = desiredGain
            } else {
                // Smooth release
                env = desiredGain + rel * (env - desiredGain)
            }

            l = FastDspMath.tanhApprox(l * env * 1.04f) * 0.96f
            r = FastDspMath.tanhApprox(r * env * 1.04f) * 0.96f

            interleavedStereo[i] = l
            interleavedStereo[i + 1] = r
            i += 2
        }
        envelope = env
    }
}
