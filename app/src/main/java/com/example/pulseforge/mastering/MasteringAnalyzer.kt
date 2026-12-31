package com.example.pulseforge.mastering

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Pure Kotlin streaming Double-precision audio analyzer implementing:
 * - ITU-R BS.1770-5 K-weighting & integrated/momentary/short-term loudness with -70 / -10 LU gates
 * - EBU Tech 3342 Loudness Range (LRA, 3 s windows, -70 / -20 LU gates, P95 - P10)
 * - 4× polyphase FIR True Peak, sample peak, RMS, crest, PLR, PSR, clips, DC offset, headroom
 * - FFT 2048 averaged spectrum, ISO 1/3-octave, spectrogram, centroid, slope, resonances
 * - Stereo correlation, M/S balance, 4-band width, mono loss, Lissajous goniometer
 * - Defects (noise floor, SNR, Goertzel 50/60 Hz hum + harmonics, clicks, silences)
 * - Musical estimates (BPM, key, transient density, energy-based sections)
 */
class MasteringAnalyzer(
    val sampleRate: Int,
    private val sourceName: String,
    private val target: MasteringTarget = MasteringTarget.STREAMING_DEFAULT
) {
    private val sr = sampleRate.coerceAtLeast(8000)
    private val srD = sr.toDouble()

    // ITU-R BS.1770-5 K-weighting filters (Double precision)
    private val kFilterL = KWeightingFilter(srD)
    private val kFilterR = KWeightingFilter(srD)

    // 4x True Peak detectors (Double precision)
    private val tpL = TruePeakDetector()
    private val tpR = TruePeakDetector()

    // 100 ms sub-block accumulator (75% overlap for 400 ms momentary; 30x for 3 s short-term)
    private val hopFrames = (srD * 0.100).roundToInt().coerceAtLeast(1)
    private var subFrames = 0
    private var subKSumL = 0.0
    private var subKSumR = 0.0
    private var subRawSqSum = 0.0

    // Sub-block histories (Double mean-square sums & sample counts)
    private val subKMeanSq = ArrayList<Double>(1024)
    private val subRawRmsDb = ArrayList<Double>(1024)

    // Global level accumulators
    private var totalFrames = 0L
    private var sumSqL = 0.0
    private var sumSqR = 0.0
    private var sumL = 0.0
    private var sumR = 0.0
    private var peakL = 0.0
    private var peakR = 0.0
    private var clippedCount = 0L

    // Stereo global accumulators
    private var sumLR = 0.0
    private var sumMidSq = 0.0
    private var sumSideSq = 0.0

    // Lightweight 1-pole band splitters for stereo width per band (sub/low/mid/high)
    private var lp80M = 0.0; private var lp80S = 0.0
    private var lp250M = 0.0; private var lp250S = 0.0
    private var lp4kM = 0.0; private var lp4kS = 0.0
    private val a80 = 1.0 - kotlin.math.exp(-2.0 * kotlin.math.PI * 80.0 / srD)
    private val a250 = 1.0 - kotlin.math.exp(-2.0 * kotlin.math.PI * 250.0 / srD)
    private val a4k = 1.0 - kotlin.math.exp(-2.0 * kotlin.math.PI * 4000.0 / srD)
    private var subMSq = 0.0; private var subSSq = 0.0
    private var lowMSq = 0.0; private var lowSSq = 0.0
    private var midMSq = 0.0; private var midSSq = 0.0
    private var highMSq = 0.0; private var highSSq = 0.0

    // Goniometer decimation buffer (max 360 pairs)
    private val goniometerPoints = ArrayList<Float>(720)
    private val goniometerStep = max(1, (sr / 40))
    private var goniometerCounter = 0

    // Click detector state (2nd-order finite difference spike)
    private var prevMono1 = 0.0
    private var prevMono2 = 0.0
    private var clickCount = 0L
    private var clickCooldown = 0

    // Goertzel accumulators for accurate 50/60 Hz hum + harmonics vs reference frequencies
    private val goertzelFreqs = doubleArrayOf(42.0, 50.0, 55.0, 60.0, 68.0, 100.0, 120.0, 150.0, 180.0)
    private val goertzelCoeff = DoubleArray(goertzelFreqs.size) { idx ->
        2.0 * kotlin.math.cos(2.0 * kotlin.math.PI * goertzelFreqs[idx] / srD)
    }
    private val gQ1 = DoubleArray(goertzelFreqs.size)
    private val gQ2 = DoubleArray(goertzelFreqs.size)
    private var gSamples = 0
    private val gWindowSize = (srD * 0.5).roundToInt().coerceAtLeast(1024)
    private val gPowerAcc = DoubleArray(goertzelFreqs.size)
    private var gWindows = 0

    // FFT 2048 analyzer (hop 1024)
    private val fftSize = 2048
    private val fftHop = 1024
    private val fft = MasteringFft(fftSize)
    private val fftRing = DoubleArray(fftSize)
    private var fftFill = 0
    private val fftReal = DoubleArray(fftSize)
    private val fftImag = DoubleArray(fftSize)
    private val fftPower = DoubleArray(fftSize / 2 + 1)
    private val avgPower = DoubleArray(fftSize / 2 + 1)
    private var prevPower = DoubleArray(fftSize / 2 + 1)
    private var fftFrameCount = 0
    private val chroma = DoubleArray(12)
    private val onsetEnvelope = ArrayList<Double>(2048)
    private var transientHits = 0
    private var lastOnsetFlux = 0.0
    private var onsetCooldownFrames = 0

    // Raw spectrogram slices (downsampled to fixed 48x32 at finalize)
    private val specCols = 32
    private val rawSpecSlices = ArrayList<FloatArray>(256)
    private val specBandBounds: Array<IntRange> = Array(specCols) { c ->
        val fMin = 25.0 * Math.pow(800.0, c.toDouble() / specCols)
        val fMax = 25.0 * Math.pow(800.0, (c + 1).toDouble() / specCols)
        val df = srD / fftSize
        val lo = (fMin / df).toInt().coerceIn(1, fftSize / 2)
        val hi = (fMax / df).toInt().coerceIn(lo, fftSize / 2)
        lo..hi
    }

    fun processBlock(interleavedStereo: FloatArray, frameCount: Int) {
        val count = frameCount.coerceAtLeast(0)
        var i = 0
        while (i < count) {
            val lRaw = interleavedStereo[i * 2].toDouble()
            val rRaw = interleavedStereo[i * 2 + 1].toDouble()
            val l = if (lRaw.isFinite()) lRaw else 0.0
            val r = if (rRaw.isFinite()) rRaw else 0.0

            // Peaks, clips, DC & RMS
            val al = abs(l)
            val ar = abs(r)
            if (al > peakL) peakL = al
            if (ar > peakR) peakR = ar
            if (al >= 0.9999 || ar >= 0.9999) clippedCount++
            sumL += l
            sumR += r
            sumSqL += l * l
            sumSqR += r * r
            sumLR += l * r

            // True Peak (4x oversampled polyphase FIR)
            tpL.processSample(l)
            tpR.processSample(r)

            // K-weighted BS.1770-5 sub-block accumulation
            val kl = kFilterL.processSample(l)
            val kr = kFilterR.processSample(r)
            subKSumL += kl * kl
            subKSumR += kr * kr
            val mono = 0.5 * (l + r)
            subRawSqSum += mono * mono
            subFrames++
            if (subFrames >= hopFrames) {
                val z = (subKSumL + subKSumR) / subFrames.toDouble()
                subKMeanSq.add(z)
                val rms = sqrt((subRawSqSum / subFrames.toDouble()).coerceAtLeast(1e-18))
                subRawRmsDb.add(MasteringFft.linearToDb(rms))
                subFrames = 0
                subKSumL = 0.0
                subKSumR = 0.0
                subRawSqSum = 0.0
            }

            // Stereo Mid/Side & 4-band split
            val invSqrt2 = 0.7071067811865475
            val mid = (l + r) * invSqrt2
            val side = (l - r) * invSqrt2
            sumMidSq += mid * mid
            sumSideSq += side * side

            lp80M += a80 * (mid - lp80M); lp80S += a80 * (side - lp80S)
            lp250M += a250 * (mid - lp250M); lp250S += a250 * (side - lp250S)
            lp4kM += a4k * (mid - lp4kM); lp4kS += a4k * (side - lp4kS)
            val mSub = lp80M; val sSub = lp80S
            val mLow = lp250M - lp80M; val sLow = lp250S - lp80S
            val mMid = lp4kM - lp250M; val sMid = lp4kS - lp250S
            val mHigh = mid - lp4kM; val sHigh = side - lp4kS
            subMSq += mSub * mSub; subSSq += sSub * sSub
            lowMSq += mLow * mLow; lowSSq += sLow * sLow
            midMSq += mMid * mMid; midSSq += sMid * sMid
            highMSq += mHigh * mHigh; highSSq += sHigh * sHigh

            // Goniometer point capture (bounded)
            goniometerCounter++
            if (goniometerCounter >= goniometerStep) {
                goniometerCounter = 0
                if (goniometerPoints.size < 720) {
                    goniometerPoints.add(side.coerceIn(-1.0, 1.0).toFloat())
                    goniometerPoints.add(mid.coerceIn(-1.0, 1.0).toFloat())
                } else if ((totalFrames % (goniometerStep * 4L)) == 0L) {
                    val slot = ((totalFrames / goniometerStep) % 360L).toInt() * 2
                    goniometerPoints[slot] = side.coerceIn(-1.0, 1.0).toFloat()
                    goniometerPoints[slot + 1] = mid.coerceIn(-1.0, 1.0).toFloat()
                }
            }

            // Click detector (sharp 2nd difference relative to local quiet baseline)
            val d2 = abs(mono - 2.0 * prevMono1 + prevMono2)
            if (clickCooldown > 0) {
                clickCooldown--
            } else if (d2 > 0.65 && abs(mono - prevMono1) > 0.35) {
                clickCount++
                clickCooldown = (sr / 200).coerceAtLeast(16)
            }
            prevMono2 = prevMono1
            prevMono1 = mono

            // Goertzel hum bank
            for (g in goertzelFreqs.indices) {
                val q0 = goertzelCoeff[g] * gQ1[g] - gQ2[g] + mono
                gQ2[g] = gQ1[g]
                gQ1[g] = q0
            }
            gSamples++
            if (gSamples >= gWindowSize) {
                val invN2 = 1.0 / (gWindowSize.toDouble() * gWindowSize.toDouble())
                for (g in goertzelFreqs.indices) {
                    val magSq = (gQ1[g] * gQ1[g] + gQ2[g] * gQ2[g] - gQ1[g] * gQ2[g] * goertzelCoeff[g]) * invN2
                    gPowerAcc[g] += max(0.0, magSq)
                    gQ1[g] = 0.0
                    gQ2[g] = 0.0
                }
                gSamples = 0
                gWindows++
            }

            // FFT ring buffer
            fftRing[fftFill++] = mono
            if (fftFill >= fftSize) {
                runFftFrame()
                // Shift by hop (50% overlap)
                System.arraycopy(fftRing, fftHop, fftRing, 0, fftSize - fftHop)
                fftFill = fftSize - fftHop
            }

            totalFrames++
            i++
        }
    }

    private fun runFftFrame() {
        fft.computePowerSpectrum(fftRing, fftPower, fftReal, fftImag)
        val bins = fftPower.size
        val df = srD / fftSize
        var flux = 0.0
        for (b in 0 until bins) {
            val p = fftPower[b]
            avgPower[b] += p
            if (fftFrameCount > 0) {
                val diff = sqrt(p.coerceAtLeast(0.0)) - sqrt(prevPower[b].coerceAtLeast(0.0))
                if (diff > 0.0) flux += diff
            }
            prevPower[b] = p
            if (b in 2..bins - 1 && p > 1e-10) {
                val pc = MasteringFft.midiPitchClassFromFreq(b * df)
                if (pc >= 0) chroma[pc] += p
            }
        }
        onsetEnvelope.add(flux)
        if (onsetCooldownFrames > 0) {
            onsetCooldownFrames--
        } else if (fftFrameCount > 2 && flux > 1.8 && flux > lastOnsetFlux * 1.65) {
            transientHits++
            onsetCooldownFrames = 3
        }
        lastOnsetFlux = flux

        // Capture normalized spectrogram slice (capped at 256 slices, decimated if longer)
        if (rawSpecSlices.size < 256 || (fftFrameCount % 2 == 0 && rawSpecSlices.size < 512)) {
            val slice = FloatArray(specCols) { c ->
                val range = specBandBounds[c]
                var s = 0.0
                for (b in range) s += fftPower[b]
                val db = MasteringFft.powerToDb(s / (range.last - range.first + 1).coerceAtLeast(1))
                ((db + 84.0) / 84.0).coerceIn(0.0, 1.0).toFloat()
            }
            rawSpecSlices.add(slice)
        }
        fftFrameCount++
    }

    fun finalizeAnalysis(): MasteringAnalysis {
        // Flush partial final sub-block if significant (> 20 ms)
        if (subFrames >= hopFrames / 5) {
            val z = (subKSumL + subKSumR) / subFrames.toDouble()
            subKMeanSq.add(z)
            val rms = sqrt((subRawSqSum / subFrames.toDouble()).coerceAtLeast(1e-18))
            subRawRmsDb.add(MasteringFft.linearToDb(rms))
        }

        val durationSec = if (sr > 0) totalFrames.toDouble() / srD else 0.0
        val loudness = computeLoudness(durationSec)
        val levels = computeLevels(loudness)
        val spectrum = computeSpectrum()
        val stereo = computeStereo()
        val defects = computeDefects()
        val music = computeMusic(durationSec)
        val diagnostics = MasteringDiagnostics.evaluate(
            loudness = loudness,
            levels = levels,
            spectrum = spectrum,
            stereo = stereo,
            defects = defects,
            target = target
        )

        return MasteringAnalysis(
            sourceName = sourceName,
            analyzedAtEpochMs = System.currentTimeMillis(),
            sampleRate = sr,
            channels = 2,
            durationSeconds = durationSec,
            loudness = loudness,
            levels = levels,
            spectrum = spectrum,
            stereo = stereo,
            defects = defects,
            music = music,
            diagnostics = diagnostics
        )
    }

    private fun computeLoudness(durationSec: Double): LoudnessMetrics =
        MasteringMetricsCalculators.computeLoudnessMetrics(sr, durationSec, subKMeanSq)



    private fun computeLevels(loudness: LoudnessMetrics): LevelMetrics {
        val frames = totalFrames.coerceAtLeast(1L).toDouble()
        val samplePeak = max(peakL, peakR)
        val samplePeakDb = MasteringFft.linearToDb(samplePeak)
        val samplePeakLDb = MasteringFft.linearToDb(peakL)
        val samplePeakRDb = MasteringFft.linearToDb(peakR)

        val tpLinL = max(tpL.maxTruePeakLinear, peakL)
        val tpLinR = max(tpR.maxTruePeakLinear, peakR)
        val tpLin = max(tpLinL, tpLinR)
        val tpDb = MasteringFft.linearToDb(tpLin)
        val tpLDb = MasteringFft.linearToDb(tpLinL)
        val tpRDb = MasteringFft.linearToDb(tpLinR)

        val rmsLin = sqrt(((sumSqL + sumSqR) / (2.0 * frames)).coerceAtLeast(1e-18))
        val rmsDb = MasteringFft.linearToDb(rmsLin)
        val crestDb = (samplePeakDb - rmsDb).coerceAtLeast(0.0)

        val plr = if (loudness.integratedLufs > -69.5) (tpDb - loudness.integratedLufs).coerceAtLeast(0.0) else 0.0
        val psr = if (loudness.shortTermMaxLufs > -69.5) (tpDb - loudness.shortTermMaxLufs).coerceAtLeast(0.0) else 0.0

        return LevelMetrics(
            samplePeakDb = samplePeakDb,
            samplePeakLeftDb = samplePeakLDb,
            samplePeakRightDb = samplePeakRDb,
            truePeakDbTp = tpDb,
            truePeakLeftDbTp = tpLDb,
            truePeakRightDbTp = tpRDb,
            rmsDb = rmsDb,
            crestFactorDb = crestDb,
            plrDb = plr,
            psrDb = psr,
            clippedSamples = clippedCount,
            dcOffsetLeft = sumL / frames,
            dcOffsetRight = sumR / frames,
            headroomDb = (0.0 - tpDb).coerceAtLeast(-24.0)
        )
    }

    private fun computeSpectrum(): SpectrumMetrics =
        MasteringMetricsCalculators.computeSpectrumMetrics(
            sr = sr,
            fftSize = fftSize,
            fftFrameCount = fftFrameCount,
            avgPower = avgPower,
            rawSpecSlices = rawSpecSlices,
            specCols = specCols
        )

    private fun computeStereo(): StereoMetrics {
        val frames = totalFrames.coerceAtLeast(1L).toDouble()
        val den = sqrt(sumSqL * sumSqR)
        val corr = if (den > 1e-12) (sumLR / den).coerceIn(-1.0, 1.0) else 1.0
        val midDb = MasteringFft.powerToDb(sumMidSq / frames)
        val sideDb = MasteringFft.powerToDb(sumSideSq / frames)
        val stereoEnergy = (sumSqL + sumSqR) * 0.5 / frames
        val monoLossDb = if (stereoEnergy > 1e-12) {
            (MasteringFft.powerToDb(sumMidSq / (2.0 * frames)) - MasteringFft.powerToDb(stereoEnergy))
                .coerceAtMost(0.0)
        } else 0.0

        fun width(m: Double, s: Double): Double =
            if (m + s > 1e-12) (sqrt(s) / (sqrt(m) + sqrt(s))).coerceIn(0.0, 1.0) else 0.0

        return StereoMetrics(
            correlation = corr,
            widthSub = width(subMSq, subSSq),
            widthLow = width(lowMSq, lowSSq),
            widthMid = width(midMSq, midSSq),
            widthHigh = width(highMSq, highSSq),
            midDb = midDb,
            sideDb = sideDb,
            midSideBalanceDb = (sideDb - midDb).coerceIn(-60.0, 60.0),
            monoLossDb = monoLossDb,
            goniometerPoints = goniometerPoints.toList()
        )
    }

    private fun computeDefects(): DefectMetrics =
        MasteringMetricsCalculators.computeDefectMetrics(
            totalFrames = totalFrames,
            sumSqL = sumSqL,
            sumSqR = sumSqR,
            subRawRmsDb = subRawRmsDb,
            gWindows = gWindows,
            gPowerAcc = gPowerAcc,
            clickCount = clickCount
        )

    private fun computeMusic(durationSec: Double): MusicMetrics =
        MasteringMetricsCalculators.computeMusicMetrics(
            durationSec = durationSec,
            hopSec = fftHop.toDouble() / srD,
            onsetEnvelope = onsetEnvelope,
            chroma = chroma,
            transientHits = transientHits,
            subRawRmsDb = subRawRmsDb
        )
}
