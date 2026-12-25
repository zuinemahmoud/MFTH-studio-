package com.example.pulseforge.mastering

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.tan

/**
 * Exact ITU-R BS.1770-5 K-weighting filter with Double precision state,
 * analytically derived for ANY real sample rate (44.1 kHz, 48 kHz, 88.2 kHz, 96 kHz, etc.).
 */
class KWeightingFilter(sampleRate: Double) {
    // Stage 1: Acoustic head-model high-shelf pre-filter
    private val s1b0: Double
    private val s1b1: Double
    private val s1b2: Double
    private val s1a1: Double
    private val s1a2: Double

    // Stage 2: RLB high-pass weighting filter
    private val s2b0: Double
    private val s2b1: Double
    private val s2b2: Double
    private val s2a1: Double
    private val s2a2: Double

    // Direct Form II Transposed filter states (Double precision)
    private var s1z1 = 0.0
    private var s1z2 = 0.0
    private var s2z1 = 0.0
    private var s2z2 = 0.0

    init {
        val fs = sampleRate.coerceAtLeast(8000.0)

        // Stage 1 coefficients (ITU-R BS.1770-5 / De Man analytical derivation)
        val f0Shelf = 1681.974450955533
        val gDb = 3.999843853973347
        val qShelf = 0.7071752369554196
        val k1 = tan(PI * f0Shelf / fs)
        val vh = 10.0.pow(gDb / 20.0)
        val vb = vh.pow(0.4996667741545416)
        val a0Shelf = 1.0 + k1 / qShelf + k1 * k1
        s1b0 = (vh + vb * k1 / qShelf + k1 * k1) / a0Shelf
        s1b1 = 2.0 * (k1 * k1 - vh) / a0Shelf
        s1b2 = (vh - vb * k1 / qShelf + k1 * k1) / a0Shelf
        s1a1 = 2.0 * (k1 * k1 - 1.0) / a0Shelf
        s1a2 = (1.0 - k1 / qShelf + k1 * k1) / a0Shelf

        // Stage 2 coefficients (RLB high-pass)
        val f0Hp = 38.13547087602444
        val qHp = 0.5003270373238773
        val k2 = tan(PI * f0Hp / fs)
        val a0Hp = 1.0 + k2 / qHp + k2 * k2
        s2b0 = 1.0 / a0Hp
        s2b1 = -2.0 / a0Hp
        s2b2 = 1.0 / a0Hp
        s2a1 = 2.0 * (k2 * k2 - 1.0) / a0Hp
        s2a2 = (1.0 - k2 / qHp + k2 * k2) / a0Hp
    }

    fun reset() {
        s1z1 = 0.0
        s1z2 = 0.0
        s2z1 = 0.0
        s2z2 = 0.0
    }

    fun processSample(input: Double): Double {
        val x = if (input.isFinite()) input else 0.0
        // Stage 1
        val y1 = s1b0 * x + s1z1
        s1z1 = s1b1 * x - s1a1 * y1 + s1z2
        s1z2 = s1b2 * x - s1a2 * y1
        // Stage 2
        val y2 = s2b0 * y1 + s2z1
        s2z1 = s2b1 * y1 - s2a1 * y2 + s2z2
        s2z2 = s2b2 * y1 - s2a2 * y2
        return y2
    }
}

/**
 * ITU-R BS.1770-5 4x oversampling polyphase FIR True Peak detector (48 taps = 4 phases × 12 taps).
 * Designed with a Kaiser-windowed sinc low-pass filter (beta = 6.5) with exact unity DC gain per phase.
 * All internal state and accumulation use Double precision.
 */
class TruePeakDetector {
    private val phases = 4
    private val tapsPerPhase = 12
    private val coeffs = Array(phases) { DoubleArray(tapsPerPhase) }
    private val history = DoubleArray(tapsPerPhase)
    private var writePos = 0

    var maxTruePeakLinear: Double = 0.0
        private set

    init {
        val totalTaps = phases * tapsPerPhase
        val center = (totalTaps - 1) / 2.0
        val beta = 6.5
        val i0Beta = besselI0(beta)
        val cutoff = 0.45 / phases // 0.90 * base Nyquist (base Nyquist = 0.5 / phases)

        val proto = DoubleArray(totalTaps)
        for (i in 0 until totalTaps) {
            val n = i - center
            val sinc = if (abs(n) < 1e-12) {
                2.0 * cutoff
            } else {
                sin(2.0 * PI * cutoff * n) / (PI * n)
            }
            val u = (2.0 * i) / (totalTaps - 1) - 1.0
            val arg = (1.0 - u * u).coerceAtLeast(0.0)
            val window = besselI0(beta * kotlin.math.sqrt(arg)) / i0Beta
            proto[i] = sinc * window
        }

        // Decompose into polyphase branches and normalize each phase sum to 1.0
        for (p in 0 until phases) {
            var sum = 0.0
            for (k in 0 until tapsPerPhase) {
                val c = proto[k * phases + p]
                coeffs[p][k] = c
                sum += c
            }
            if (abs(sum) > 1e-12) {
                for (k in 0 until tapsPerPhase) {
                    coeffs[p][k] /= sum
                }
            }
        }
    }

    fun reset() {
        history.fill(0.0)
        writePos = 0
        maxTruePeakLinear = 0.0
    }

    fun processSample(sample: Double): Double {
        val s = if (sample.isFinite()) sample else 0.0
        history[writePos] = s

        var localMax = abs(s)
        for (p in 0 until phases) {
            var acc = 0.0
            val phaseCoeffs = coeffs[p]
            var idx = writePos
            for (k in 0 until tapsPerPhase) {
                acc += history[idx] * phaseCoeffs[k]
                idx--
                if (idx < 0) idx = tapsPerPhase - 1
            }
            val a = abs(acc)
            if (a > localMax) localMax = a
        }

        writePos++
        if (writePos >= tapsPerPhase) writePos = 0
        if (localMax > maxTruePeakLinear) maxTruePeakLinear = localMax
        return localMax
    }

    companion object {
        private fun besselI0(x: Double): Double {
            var sum = 1.0
            var term = 1.0
            val halfX = x * 0.5
            for (k in 1..25) {
                term *= (halfX / k) * (halfX / k)
                sum += term
                if (term < 1e-15 * sum) break
            }
            return sum
        }
    }
}
