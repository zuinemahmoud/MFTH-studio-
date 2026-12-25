package com.example.pulseforge.mastering

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * Pure Kotlin Double-precision Biquad filter (RBJ cookbook, Direct Form II Transposed).
 */
class DoubleBiquad {
    private var b0 = 1.0
    private var b1 = 0.0
    private var b2 = 0.0
    private var a1 = 0.0
    private var a2 = 0.0
    private var z1L = 0.0
    private var z2L = 0.0
    private var z1R = 0.0
    private var z2R = 0.0

    fun reset() {
        z1L = 0.0; z2L = 0.0; z1R = 0.0; z2R = 0.0
    }

    fun configure(sampleRate: Double, type: EqBandType, freqHz: Double, gainDb: Double, q: Double) {
        val fs = sampleRate.coerceAtLeast(8000.0)
        val f = freqHz.coerceIn(18.0, fs * 0.46)
        val safeQ = q.coerceIn(0.2, 12.0)
        val w0 = 2.0 * PI * f / fs
        val cosW0 = cos(w0)
        val sinW0 = sin(w0)
        val alpha = sinW0 / (2.0 * safeQ)
        val a = 10.0.pow(gainDb.coerceIn(-18.0, 18.0) / 40.0)

        val rawB0: Double
        val rawB1: Double
        val rawB2: Double
        val rawA0: Double
        val rawA1: Double
        val rawA2: Double

        when (type) {
            EqBandType.PEAK -> {
                rawB0 = 1.0 + alpha * a
                rawB1 = -2.0 * cosW0
                rawB2 = 1.0 - alpha * a
                rawA0 = 1.0 + alpha / a
                rawA1 = -2.0 * cosW0
                rawA2 = 1.0 - alpha / a
            }
            EqBandType.LOW_SHELF -> {
                val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha
                rawB0 = a * ((a + 1.0) - (a - 1.0) * cosW0 + twoSqrtAAlpha)
                rawB1 = 2.0 * a * ((a - 1.0) - (a + 1.0) * cosW0)
                rawB2 = a * ((a + 1.0) - (a - 1.0) * cosW0 - twoSqrtAAlpha)
                rawA0 = (a + 1.0) + (a - 1.0) * cosW0 + twoSqrtAAlpha
                rawA1 = -2.0 * ((a - 1.0) + (a + 1.0) * cosW0)
                rawA2 = (a + 1.0) + (a - 1.0) * cosW0 - twoSqrtAAlpha
            }
            EqBandType.HIGH_SHELF -> {
                val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha
                rawB0 = a * ((a + 1.0) + (a - 1.0) * cosW0 + twoSqrtAAlpha)
                rawB1 = -2.0 * a * ((a - 1.0) + (a + 1.0) * cosW0)
                rawB2 = a * ((a + 1.0) + (a - 1.0) * cosW0 - twoSqrtAAlpha)
                rawA0 = (a + 1.0) - (a - 1.0) * cosW0 + twoSqrtAAlpha
                rawA1 = 2.0 * ((a - 1.0) - (a + 1.0) * cosW0)
                rawA2 = (a + 1.0) - (a - 1.0) * cosW0 - twoSqrtAAlpha
            }
            EqBandType.LOW_CUT -> {
                rawB0 = (1.0 + cosW0) * 0.5
                rawB1 = -(1.0 + cosW0)
                rawB2 = (1.0 + cosW0) * 0.5
                rawA0 = 1.0 + alpha
                rawA1 = -2.0 * cosW0
                rawA2 = 1.0 - alpha
            }
            EqBandType.HIGH_CUT -> {
                rawB0 = (1.0 - cosW0) * 0.5
                rawB1 = 1.0 - cosW0
                rawB2 = (1.0 - cosW0) * 0.5
                rawA0 = 1.0 + alpha
                rawA1 = -2.0 * cosW0
                rawA2 = 1.0 - alpha
            }
        }
        val invA0 = 1.0 / rawA0
        b0 = rawB0 * invA0
        b1 = rawB1 * invA0
        b2 = rawB2 * invA0
        a1 = rawA1 * invA0
        a2 = rawA2 * invA0
    }

    fun processLeft(x: Double): Double {
        val y = b0 * x + z1L
        z1L = b1 * x - a1 * y + z2L
        z2L = b2 * x - a2 * y
        return y
    }

    fun processRight(x: Double): Double {
        val y = b0 * x + z1R
        z1R = b1 * x - a1 * y + z2R
        z2R = b2 * x - a2 * y
        return y
    }
}

/**
 * 4th-order Linkwitz-Riley stereo crossover (cascaded Butterworth biquads) in Double precision.
 */
private class DoubleLr4Crossover {
    private val lp1 = DoubleBiquad()
    private val lp2 = DoubleBiquad()
    private val hp1 = DoubleBiquad()
    private val hp2 = DoubleBiquad()

    fun configure(sampleRate: Double, freqHz: Double) {
        val q = 0.7071067811865475
        lp1.configure(sampleRate, EqBandType.HIGH_CUT, freqHz, 0.0, q)
        lp2.configure(sampleRate, EqBandType.HIGH_CUT, freqHz, 0.0, q)
        hp1.configure(sampleRate, EqBandType.LOW_CUT, freqHz, 0.0, q)
        hp2.configure(sampleRate, EqBandType.LOW_CUT, freqHz, 0.0, q)
    }

    fun reset() {
        lp1.reset(); lp2.reset(); hp1.reset(); hp2.reset()
    }

    fun splitLeft(x: Double): Pair<Double, Double> {
        val lo = lp2.processLeft(lp1.processLeft(x))
        val hi = hp2.processLeft(hp1.processLeft(x))
        return lo to hi
    }

    fun splitRight(x: Double): Pair<Double, Double> {
        val lo = lp2.processRight(lp1.processRight(x))
        val hi = hp2.processRight(hp1.processRight(x))
        return lo to hi
    }
}

/**
 * Complete M2 Mastering DSP Chain (pure Kotlin, Double filter states, latency-compensated lookahead limiter).
 * Supports lightweight preview mode and full-quality export mode (4x oversampled True Peak ceiling detection).
 */
class MasteringDspChain(
    sampleRate: Int,
    private val highQuality: Boolean = true
) {
    private val sr = sampleRate.coerceAtLeast(8000).toDouble()
    private var chain: MasteringChain = MasteringChain()

    // Quick 3-band tone EQ (low/mid/high)
    private val qLow = DoubleBiquad()
    private val qMid = DoubleBiquad()
    private val qHigh = DoubleBiquad()

    // 8-band Parametric + Dynamic EQ (Stereo or Mid/Side)
    private val eqFilters = Array(8) { DoubleBiquad() }
    private val eqSidechainEnv = DoubleArray(8)
    private val eqDetectFilters = Array(8) { DoubleBiquad() }

    // Tilt EQ (low shelf + high shelf pivoted at 1 kHz)
    private val tiltLow = DoubleBiquad()
    private val tiltHigh = DoubleBiquad()

    // Match EQ (coarse 5-band smooth approximation derived from 30 ISO deltas, clamped ±6 dB)
    private val matchBands = Array(5) { DoubleBiquad() }
    private val matchFreqs = doubleArrayOf(63.0, 250.0, 1000.0, 4000.0, 12000.0)

    // Stereo sub-mono high-pass on Side channel
    private val monoSubFilter = DoubleBiquad()

    // Bus Compressor state
    private var compEnv = 0.0

    // Linkwitz-Riley 4th-order 3-band Multiband Compressor
    private val lrLow = DoubleLr4Crossover()
    private val lrHigh = DoubleLr4Crossover()
    private val mbEnv = DoubleArray(3)

    // Transient shaper (fast vs slow envelope followers)
    private var trFastEnv = 0.0
    private var trSlowEnv = 0.0

    // Lookahead True Peak Limiter
    private val maxLookahead = max(64, (sr * 0.012).toInt())
    private val lookBufL = DoubleArray(maxLookahead)
    private val lookBufR = DoubleArray(maxLookahead)
    private var lookWrite = 0
    private var lookFrames = (sr * 0.003).toInt().coerceIn(8, maxLookahead - 1)
    private var limGain = 1.0
    private val tpDetectL = TruePeakDetector()
    private val tpDetectR = TruePeakDetector()

    var latencyFrames: Int = lookFrames
        private set
    var maxLimiterReductionDb: Double = 0.0
        private set
    var lastBusGainReductionDb: Double = 0.0
        private set

    init {
        configure(MasteringChain())
    }

    fun reset() {
        qLow.reset(); qMid.reset(); qHigh.reset()
        eqFilters.forEach { it.reset() }
        eqDetectFilters.forEach { it.reset() }
        eqSidechainEnv.fill(0.0)
        tiltLow.reset(); tiltHigh.reset()
        matchBands.forEach { it.reset() }
        monoSubFilter.reset()
        compEnv = 0.0
        lrLow.reset(); lrHigh.reset()
        mbEnv.fill(0.0)
        trFastEnv = 0.0; trSlowEnv = 0.0
        lookBufL.fill(0.0); lookBufR.fill(0.0)
        lookWrite = 0
        limGain = 1.0
        tpDetectL.reset(); tpDetectR.reset()
        maxLimiterReductionDb = 0.0
        lastBusGainReductionDb = 0.0
    }

    fun configure(next: MasteringChain) {
        chain = next
        // Quick 3-band tone
        qLow.configure(sr, EqBandType.LOW_SHELF, 110.0, next.quickTone.lowDb.coerceIn(-9.0, 9.0), 0.7)
        qMid.configure(sr, EqBandType.PEAK, 1200.0, next.quickTone.midDb.coerceIn(-9.0, 9.0), 0.9)
        qHigh.configure(sr, EqBandType.HIGH_SHELF, 7500.0, next.quickTone.highDb.coerceIn(-9.0, 9.0), 0.7)

        // 8-band EQ
        for (i in 0 until 8) {
            val b = next.eqBands.getOrNull(i) ?: EqBandParam(i)
            eqFilters[i].configure(sr, b.type, b.freqHz, b.gainDb, b.q)
            eqDetectFilters[i].configure(sr, EqBandType.PEAK, b.freqHz, 6.0, b.q.coerceAtLeast(1.0))
        }

        // Tilt EQ pivoted at 1 kHz
        val tiltDb = next.tiltAndMatch.tiltDb.coerceIn(-4.0, 4.0)
        tiltLow.configure(sr, EqBandType.LOW_SHELF, 700.0, -tiltDb, 0.55)
        tiltHigh.configure(sr, EqBandType.HIGH_SHELF, 1400.0, tiltDb, 0.55)

        // Match EQ (±6 dB hard clamp)
        val deltas = next.tiltAndMatch.matchDeltasDb
        val amt = next.tiltAndMatch.matchAmount.coerceIn(0.0, 1.0)
        for (i in matchBands.indices) {
            val g = if (deltas.isNotEmpty()) {
                val start = i * (deltas.size / matchBands.size)
                val end = min(deltas.size, (i + 1) * (deltas.size / matchBands.size)).coerceAtLeast(start + 1)
                val avg = deltas.subList(start, end).average()
                (avg * amt).coerceIn(-6.0, 6.0)
            } else 0.0
            matchBands[i].configure(sr, EqBandType.PEAK, matchFreqs[i], g, 0.85)
        }

        // Mono Sub HP on Side
        monoSubFilter.configure(sr, EqBandType.LOW_CUT, next.monoSubHz.coerceIn(20.0, 250.0), 0.0, 0.707)

        // Multiband LR4 crossovers
        lrLow.configure(sr, next.multiband.lowCrossHz.coerceIn(60.0, 400.0))
        lrHigh.configure(sr, next.multiband.highCrossHz.coerceIn(1000.0, 8000.0))

        // Lookahead delay length
        lookFrames = if (next.limiter.enabled) {
            val ms = if (highQuality) next.limiter.lookaheadMs.coerceIn(1.0, 8.0) else 2.0
            (sr * ms / 1000.0).toInt().coerceIn(8, maxLookahead - 1)
        } else {
            0
        }
        latencyFrames = lookFrames
    }

    /**
     * Processes [frameCount] interleaved stereo float frames in place.
     * Note: intensity scales EQ/dynamic deviation smoothly across 11 levels (0..10).
     */
    fun processBlock(interleavedStereo: FloatArray, frameCount: Int) {
        if (chain.bypassAll) return
        val intensityScale = (chain.intensity.coerceIn(0, 10) / 10.0)
        val inputGain = dbToLin(chain.inputGainDb.coerceIn(-18.0, 18.0))
        val invSqrt2 = 0.7071067811865475

        val comp = chain.compressor
        val compAtk = exp(-1.0 / (sr * (comp.attackMs.coerceIn(0.5, 150.0) / 1000.0)))
        val compRel = exp(-1.0 / (sr * (comp.releaseMs.coerceIn(20.0, 1000.0) / 1000.0)))
        val compMakeup = dbToLin(comp.makeupDb.coerceIn(-6.0, 18.0))
        val compMix = comp.parallelMix.coerceIn(0.0, 1.0)

        val mb = chain.multiband
        val mbAtk = exp(-1.0 / (sr * 0.015))
        val mbRel = exp(-1.0 / (sr * 0.140))

        val tr = chain.transient
        val trFastC = exp(-1.0 / (sr * 0.004))
        val trSlowC = exp(-1.0 / (sr * 0.060))

        val clip = chain.softClipper
        val clipDrive = dbToLin(clip.driveDb.coerceIn(0.0, 12.0))
        val clipCeil = dbToLin(clip.ceilingDb.coerceIn(-6.0, 0.0))

        val lim = chain.limiter
        val limCeil = dbToLin(lim.ceilingDbTp.coerceIn(-6.0, -0.1))
        val limRel = exp(-1.0 / (sr * (lim.releaseMs.coerceIn(10.0, 400.0) / 1000.0)))

        val width = 1.0 + (chain.stereoWidth.coerceIn(0.5, 1.5) - 1.0) * intensityScale
        val hasQuickTone = abs(chain.quickTone.lowDb) > 0.05 || abs(chain.quickTone.midDb) > 0.05 || abs(chain.quickTone.highDb) > 0.05

        for (f in 0 until frameCount) {
            var l = sanitize(interleavedStereo[f * 2].toDouble()) * inputGain
            var r = sanitize(interleavedStereo[f * 2 + 1].toDouble()) * inputGain

            // 1. Quick 3-band tone
            if (hasQuickTone) {
                l = qHigh.processLeft(qMid.processLeft(qLow.processLeft(l)))
                r = qHigh.processRight(qMid.processRight(qLow.processRight(r)))
            }

            // 2. 8-band Parametric + Dynamic EQ (Stereo or Mid/Side)
            for (bIdx in 0 until min(8, chain.eqBands.size)) {
                val band = chain.eqBands[bIdx]
                if (!band.enabled) continue
                val effStatic = band.gainDb * intensityScale
                if (band.type != EqBandType.LOW_CUT && band.type != EqBandType.HIGH_CUT &&
                    abs(effStatic) < 0.05 && abs(band.dynamicRangeDb) < 0.1
                ) continue

                val dryL = l
                val dryR = r
                val dynGainReduction = if (band.dynamicRangeDb < -0.1 && highQuality) {
                    val dSig = 0.5 * (eqDetectFilters[bIdx].processLeft(l) + eqDetectFilters[bIdx].processRight(r))
                    val det = abs(dSig)
                    val prev = eqSidechainEnv[bIdx]
                    eqSidechainEnv[bIdx] = if (det > prev) prev * 0.85 + det * 0.15 else prev * 0.998 + det * 0.002
                    val dbEnv = linToDb(eqSidechainEnv[bIdx])
                    val over = (dbEnv - band.dynamicThresholdDb).coerceAtLeast(0.0)
                    (over * 0.5).coerceAtMost(abs(band.dynamicRangeDb)) * intensityScale
                } else 0.0

                val flt = eqFilters[bIdx]
                if (dynGainReduction > 0.15) {
                    flt.configure(sr, band.type, band.freqHz, effStatic - dynGainReduction, band.q)
                }

                when (band.mode) {
                    EqChannelMode.STEREO -> {
                        val wl = flt.processLeft(l)
                        val wr = flt.processRight(r)
                        l = dryL + (wl - dryL) * intensityScale
                        r = dryR + (wr - dryR) * intensityScale
                    }
                    EqChannelMode.MID -> {
                        val m = (l + r) * invSqrt2
                        val s = (l - r) * invSqrt2
                        val wm = flt.processLeft(m)
                        val nm = m + (wm - m) * intensityScale
                        l = (nm + s) * invSqrt2
                        r = (nm - s) * invSqrt2
                    }
                    EqChannelMode.SIDE -> {
                        val m = (l + r) * invSqrt2
                        val s = (l - r) * invSqrt2
                        val ws = flt.processRight(s)
                        val ns = s + (ws - s) * intensityScale
                        l = (m + ns) * invSqrt2
                        r = (m - ns) * invSqrt2
                    }
                }
            }

            // 3. Tilt EQ
            if (chain.tiltAndMatch.tiltEnabled && abs(chain.tiltAndMatch.tiltDb) > 0.05) {
                val tl = tiltHigh.processLeft(tiltLow.processLeft(l))
                val trr = tiltHigh.processRight(tiltLow.processRight(r))
                l += (tl - l) * intensityScale
                r += (trr - r) * intensityScale
            }

            // 4. Match EQ (±6 dB smooth)
            if (chain.tiltAndMatch.matchEnabled && chain.tiltAndMatch.matchDeltasDb.isNotEmpty() && chain.tiltAndMatch.matchAmount > 0.01) {
                var ml = l; var mr = r
                for (mbIdx in matchBands.indices) {
                    ml = matchBands[mbIdx].processLeft(ml)
                    mr = matchBands[mbIdx].processRight(mr)
                }
                l = ml; r = mr
            }

            // 5. Mono Sub & Stereo Width
            run {
                val m = (l + r) * invSqrt2
                var s = (l - r) * invSqrt2
                s = monoSubFilter.processRight(s) * width
                l = (m + s) * invSqrt2
                r = (m - s) * invSqrt2
            }

            // 6. Transient Shaper
            if (tr.enabled && (abs(tr.attackAmount) > 0.02 || abs(tr.sustainAmount) > 0.02)) {
                val det = max(abs(l), abs(r))
                trFastEnv = trFastC * trFastEnv + (1.0 - trFastC) * det
                trSlowEnv = trSlowC * trSlowEnv + (1.0 - trSlowC) * det
                val diff = trFastEnv - trSlowEnv
                val mod = if (diff > 0.0) {
                    1.0 + diff * tr.attackAmount.coerceIn(-1.0, 1.0) * 2.5 * intensityScale
                } else {
                    1.0 + (-diff) * tr.sustainAmount.coerceIn(-1.0, 1.0) * 1.5 * intensityScale
                }
                val g = mod.coerceIn(0.45, 2.0)
                l *= g; r *= g
            }

            // 7. Multiband LR4 Compressor (3 bands)
            if (mb.enabled) {
                val (loL, restL) = lrLow.splitLeft(l)
                val (midL, hiL) = lrHigh.splitLeft(restL)
                val (loR, restR) = lrLow.splitRight(r)
                val (midR, hiR) = lrHigh.splitRight(restR)

                val g0 = compBandGain(0, max(abs(loL), abs(loR)), mb.low, mbAtk, mbRel, intensityScale)
                val g1 = compBandGain(1, max(abs(midL), abs(midR)), mb.mid, mbAtk, mbRel, intensityScale)
                val g2 = compBandGain(2, max(abs(hiL), abs(hiR)), mb.high, mbAtk, mbRel, intensityScale)
                l = loL * g0 + midL * g1 + hiL * g2
                r = loR * g0 + midR * g1 + hiR * g2
            }

            // 8. Bus Compressor with parallel mix
            if (comp.enabled) {
                val det = max(abs(l), abs(r))
                compEnv = if (det > compEnv) compAtk * compEnv + (1.0 - compAtk) * det else compRel * compEnv + (1.0 - compRel) * det
                val envDb = linToDb(compEnv)
                val grDb = softKneeGainReduction(envDb, comp.thresholdDb, comp.ratio.coerceIn(1.0, 12.0), comp.kneeDb) * intensityScale
                lastBusGainReductionDb = grDb
                val wetG = dbToLin(-grDb) * compMakeup
                val dryL = l; val dryR = r
                l = dryL * (1.0 - compMix) + (dryL * wetG) * compMix
                r = dryR * (1.0 - compMix) + (dryR * wetG) * compMix
            } else {
                lastBusGainReductionDb = 0.0
            }

            // 9. Soft Clipper
            if (clip.enabled && clip.driveDb > 0.05) {
                l = softClip(l * clipDrive, clipCeil)
                r = softClip(r * clipDrive, clipCeil)
            }

            // 10. Lookahead True Peak Limiter (latency compensated)
            if (lim.enabled && lookFrames > 0) {
                val detPeak = if (highQuality) {
                    max(tpDetectL.processSample(l), tpDetectR.processSample(r))
                } else {
                    max(abs(l), abs(r))
                }
                val targetGain = if (detPeak > limCeil && detPeak > 1e-9) (limCeil / detPeak).coerceIn(0.05, 1.0) else 1.0
                limGain = if (targetGain < limGain) {
                    targetGain // instant attack via lookahead buffer
                } else {
                    limRel * limGain + (1.0 - limRel) * targetGain
                }
                val redDb = (-linToDb(limGain)).coerceAtLeast(0.0)
                if (redDb > maxLimiterReductionDb) maxLimiterReductionDb = redDb

                val readIdx = (lookWrite - lookFrames + maxLookahead) % maxLookahead
                val dL = lookBufL[readIdx]
                val dR = lookBufR[readIdx]
                lookBufL[lookWrite] = l
                lookBufR[lookWrite] = r
                lookWrite++
                if (lookWrite >= maxLookahead) lookWrite = 0

                l = (dL * limGain).coerceIn(-limCeil * 1.001, limCeil * 1.001)
                r = (dR * limGain).coerceIn(-limCeil * 1.001, limCeil * 1.001)
            }

            interleavedStereo[f * 2] = sanitize(l).toFloat()
            interleavedStereo[f * 2 + 1] = sanitize(r).toFloat()
        }
    }

    private fun compBandGain(
        idx: Int,
        det: Double,
        params: MultibandBandParams,
        atk: Double,
        rel: Double,
        intensityScale: Double
    ): Double {
        val prev = mbEnv[idx]
        mbEnv[idx] = if (det > prev) atk * prev + (1.0 - atk) * det else rel * prev + (1.0 - rel) * det
        val envDb = linToDb(mbEnv[idx])
        val grDb = softKneeGainReduction(envDb, params.thresholdDb, params.ratio.coerceIn(1.0, 10.0), 4.0) * intensityScale
        return dbToLin(params.gainDb * intensityScale - grDb)
    }

    private fun softKneeGainReduction(envDb: Double, threshDb: Double, ratio: Double, kneeDb: Double): Double {
        if (ratio <= 1.01) return 0.0
        val halfKnee = kneeDb.coerceAtLeast(0.0) * 0.5
        val diff = envDb - threshDb
        return when {
            diff <= -halfKnee -> 0.0
            diff >= halfKnee -> diff * (1.0 - 1.0 / ratio)
            else -> {
                val x = diff + halfKnee
                (1.0 - 1.0 / ratio) * (x * x) / (2.0 * kneeDb.coerceAtLeast(0.001))
            }
        }.coerceAtLeast(0.0)
    }

    private fun softClip(x: Double, ceil: Double): Double =
        if (ceil <= 1e-6) 0.0 else tanh(x / ceil) * ceil

    private fun sanitize(v: Double): Double = if (v.isFinite()) v else 0.0
    private fun dbToLin(db: Double): Double = 10.0.pow(db / 20.0)
    private fun linToDb(lin: Double): Double = if (lin > 1e-9) 20.0 * log10(lin) else -120.0
}
