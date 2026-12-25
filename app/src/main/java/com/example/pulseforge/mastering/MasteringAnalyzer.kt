package com.example.pulseforge.mastering

import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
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

    private fun computeLoudness(durationSec: Double): LoudnessMetrics {
        val n = subKMeanSq.size
        if (n == 0) return LoudnessMetrics(sampleRate = sr, durationSeconds = durationSec)

        // 400 ms momentary blocks (4 consecutive 100 ms sub-blocks, 75% overlap)
        val blockZ = ArrayList<Double>(n)
        val blockLufs = ArrayList<Double>(n)
        if (n >= 4) {
            for (end in 3 until n) {
                val z = 0.25 * (subKMeanSq[end - 3] + subKMeanSq[end - 2] + subKMeanSq[end - 1] + subKMeanSq[end])
                blockZ.add(z)
                blockLufs.add(energyToLufs(z))
            }
        } else {
            val z = subKMeanSq.average()
            blockZ.add(z)
            blockLufs.add(energyToLufs(z))
        }

        val momentaryMax = blockLufs.maxOrNull() ?: -70.0

        // ITU-R BS.1770-5 Gate 1: absolute threshold -70 LUFS
        var absSum = 0.0
        var absCount = 0
        for (idx in blockZ.indices) {
            if (blockLufs[idx] > -70.0) {
                absSum += blockZ[idx]
                absCount++
            }
        }

        val integratedLufs: Double
        val relGatedCount: Int
        if (absCount == 0) {
            integratedLufs = -70.0
            relGatedCount = 0
        } else {
            val gammaR = energyToLufs(absSum / absCount) - 10.0
            var relSum = 0.0
            var relCnt = 0
            for (idx in blockZ.indices) {
                if (blockLufs[idx] > -70.0 && blockLufs[idx] > gammaR) {
                    relSum += blockZ[idx]
                    relCnt++
                }
            }
            relGatedCount = relCnt
            integratedLufs = if (relCnt > 0) energyToLufs(relSum / relCnt) else -70.0
        }

        // 3.0 s short-term loudness (30 × 100 ms sub-blocks) + EBU Tech 3342 LRA
        val stZ = ArrayList<Double>(n)
        val stLufs = ArrayList<Double>(n)
        val stWin = 30
        if (n >= stWin) {
            var running = 0.0
            for (k in 0 until stWin) running += subKMeanSq[k]
            stZ.add(running / stWin)
            stLufs.add(energyToLufs(running / stWin))
            for (end in stWin until n) {
                running += subKMeanSq[end] - subKMeanSq[end - stWin]
                val z = max(0.0, running / stWin)
                stZ.add(z)
                stLufs.add(energyToLufs(z))
            }
        } else {
            val z = subKMeanSq.average()
            stZ.add(z)
            stLufs.add(energyToLufs(z))
        }
        val shortTermMax = stLufs.maxOrNull() ?: integratedLufs

        // LRA: absolute gate -70 LUFS, relative gate -20 LU, P95 - P10
        var lraAbsSum = 0.0
        var lraAbsCnt = 0
        for (idx in stZ.indices) {
            if (stLufs[idx] > -70.0) {
                lraAbsSum += stZ[idx]
                lraAbsCnt++
            }
        }
        val lraLu = if (lraAbsCnt >= 2) {
            val lraGamma = energyToLufs(lraAbsSum / lraAbsCnt) - 20.0
            val gatedSt = ArrayList<Double>()
            for (idx in stLufs.indices) {
                if (stLufs[idx] > -70.0 && stLufs[idx] > lraGamma) {
                    gatedSt.add(stLufs[idx])
                }
            }
            if (gatedSt.size >= 2) {
                gatedSt.sort()
                (percentile(gatedSt, 0.95) - percentile(gatedSt, 0.10)).coerceAtLeast(0.0)
            } else 0.0
        } else 0.0

        // Downsample curve points to max ~120 samples for compact UI & JSON
        val curvePoints = min(120, blockLufs.size)
        val times = ArrayList<Float>(curvePoints)
        val mCurve = ArrayList<Float>(curvePoints)
        val stCurve = ArrayList<Float>(curvePoints)
        if (curvePoints > 0) {
            for (p in 0 until curvePoints) {
                val frac = if (curvePoints == 1) 0.0 else p.toDouble() / (curvePoints - 1)
                val bIdx = (frac * (blockLufs.size - 1)).roundToInt().coerceIn(0, blockLufs.lastIndex)
                val sIdx = (frac * (stLufs.size - 1)).roundToInt().coerceIn(0, stLufs.lastIndex)
                times.add((frac * durationSec).toFloat())
                mCurve.add(blockLufs[bIdx].coerceIn(-70.0, 6.0).toFloat())
                stCurve.add(stLufs[sIdx].coerceIn(-70.0, 6.0).toFloat())
            }
        }

        return LoudnessMetrics(
            integratedLufs = integratedLufs,
            momentaryMaxLufs = momentaryMax,
            shortTermMaxLufs = shortTermMax,
            lraLu = lraLu,
            sampleRate = sr,
            durationSeconds = durationSec,
            curveTimesSec = times,
            momentaryCurveLufs = mCurve,
            shortTermCurveLufs = stCurve,
            gatedBlocksCount = relGatedCount,
            totalBlocksCount = blockLufs.size
        )
    }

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

    private fun computeSpectrum(): SpectrumMetrics {
        if (fftFrameCount == 0) return SpectrumMetrics()
        val normAvg = DoubleArray(avgPower.size) { avgPower[it] / fftFrameCount.toDouble() }
        val df = srD / fftSize

        val thirdFreqs = MasteringFft.THIRD_OCTAVE_CENTERS.map { it.toFloat() }
        val thirdDb = MasteringFft.THIRD_OCTAVE_CENTERS.map { fc ->
            val (lo, hi) = MasteringFft.thirdOctaveBounds(fc)
            MasteringFft.bandEnergyDb(normAvg, sr, fftSize, lo, hi).toFloat()
        }

        // Display curve: 72 log-spaced points from 25 Hz to 20 kHz
        val pts = 72
        val dispFreqs = ArrayList<Float>(pts)
        val dispDb = ArrayList<Float>(pts)
        for (i in 0 until pts) {
            val f = 25.0 * Math.pow(800.0, i.toDouble() / (pts - 1))
            val bin = (f / df).toInt().coerceIn(1, normAvg.lastIndex)
            val lo = (bin - 1).coerceAtLeast(1)
            val hi = (bin + 1).coerceAtMost(normAvg.lastIndex)
            var sum = 0.0
            for (b in lo..hi) sum += normAvg[b]
            dispFreqs.add(f.toFloat())
            dispDb.add(MasteringFft.powerToDb(sum / (hi - lo + 1)).toFloat())
        }

        // Resample spectrogram to 48 rows × 32 cols
        val targetRows = min(48, rawSpecSlices.size.coerceAtLeast(1))
        val flatSpec = ArrayList<Float>(targetRows * specCols)
        if (rawSpecSlices.isNotEmpty()) {
            for (r in 0 until targetRows) {
                val srcIdx = ((r.toDouble() / targetRows.coerceAtLeast(1)) * rawSpecSlices.size)
                    .toInt().coerceIn(0, rawSpecSlices.lastIndex)
                val row = rawSpecSlices[srcIdx]
                for (c in 0 until specCols) flatSpec.add(row[c])
            }
        }

        return SpectrumMetrics(
            thirdOctaveFreqsHz = thirdFreqs,
            thirdOctaveDb = thirdDb,
            spectrumDisplayFreqsHz = dispFreqs,
            spectrumDisplayDb = dispDb,
            spectrogramRows = if (rawSpecSlices.isNotEmpty()) targetRows else 0,
            spectrogramCols = if (rawSpecSlices.isNotEmpty()) specCols else 0,
            spectrogramValues = flatSpec,
            centroidHz = MasteringFft.computeCentroidHz(normAvg, sr, fftSize),
            slopeDbPerOct = MasteringFft.computeSlopeDbPerOct(normAvg, sr, fftSize),
            subDb = MasteringFft.bandEnergyDb(normAvg, sr, fftSize, 20.0, 60.0),
            bassDb = MasteringFft.bandEnergyDb(normAvg, sr, fftSize, 60.0, 200.0),
            mudDb = MasteringFft.bandEnergyDb(normAvg, sr, fftSize, 200.0, 500.0),
            midDb = MasteringFft.bandEnergyDb(normAvg, sr, fftSize, 500.0, 2000.0),
            harshnessDb = MasteringFft.bandEnergyDb(normAvg, sr, fftSize, 2000.0, 5000.0),
            sibilanceDb = MasteringFft.bandEnergyDb(normAvg, sr, fftSize, 5000.0, 9000.0),
            airDb = MasteringFft.bandEnergyDb(normAvg, sr, fftSize, 9000.0, 20000.0),
            resonances = MasteringFft.detectResonances(normAvg, sr, fftSize)
        )
    }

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

    private fun computeDefects(): DefectMetrics {
        val sortedRms = subRawRmsDb.sorted()
        val noiseFloorDb = if (sortedRms.isNotEmpty()) {
            percentile(sortedRms, 0.05)
        } else -120.0
        val frames = totalFrames.coerceAtLeast(1L).toDouble()
        val globalRmsDb = MasteringFft.linearToDb(sqrt(((sumSqL + sumSqR) / (2.0 * frames)).coerceAtLeast(1e-18)))
        val snrDb = (globalRmsDb - noiseFloorDb).coerceAtLeast(0.0)

        // Goertzel hum prominence for 50 Hz (100/150) and 60 Hz (120/180) vs neighbors (42/55/68 Hz)
        val hum50Prom: Double
        val hum60Prom: Double
        if (gWindows > 0) {
            val avgG = DoubleArray(gPowerAcc.size) { gPowerAcc[it] / gWindows.toDouble() }
            val refDb = MasteringFft.powerToDb((avgG[0] + avgG[2] + avgG[4]) / 3.0)
            val p50Db = MasteringFft.powerToDb(avgG[1] + avgG[5] * 0.5 + avgG[7] * 0.25)
            val p60Db = MasteringFft.powerToDb(avgG[3] + avgG[6] * 0.5 + avgG[8] * 0.25)
            hum50Prom = if (p50Db > -72.0) (p50Db - refDb).coerceAtLeast(0.0) else 0.0
            hum60Prom = if (p60Db > -72.0) (p60Db - refDb).coerceAtLeast(0.0) else 0.0
        } else {
            hum50Prom = 0.0
            hum60Prom = 0.0
        }

        // Silence segments (< -60 dBFS for >= 0.35 s => >= 4 sub-blocks of 100 ms)
        val silenceThresholdDb = -60.0
        val silences = ArrayList<SilenceSegment>()
        var runStart = -1
        for (idx in subRawRmsDb.indices) {
            val quiet = subRawRmsDb[idx] < silenceThresholdDb
            if (quiet && runStart < 0) runStart = idx
            if (!quiet && runStart >= 0) {
                val len = idx - runStart
                if (len >= 4) silences.add(SilenceSegment(runStart * 0.1, idx * 0.1))
                runStart = -1
            }
        }
        if (runStart >= 0 && subRawRmsDb.size - runStart >= 4) {
            silences.add(SilenceSegment(runStart * 0.1, subRawRmsDb.size * 0.1))
        }
        val leading = silences.firstOrNull()?.takeIf { it.startSec <= 0.05 }?.endSec ?: 0.0
        val totalDur = subRawRmsDb.size * 0.1
        val trailing = silences.lastOrNull()?.takeIf { it.endSec >= totalDur - 0.15 }?.let { it.endSec - it.startSec } ?: 0.0

        return DefectMetrics(
            noiseFloorDb = noiseFloorDb,
            estimatedSnrDb = snrDb,
            hum50HzProminenceDb = hum50Prom,
            hum60HzProminenceDb = hum60Prom,
            clickCount = clickCount,
            silences = silences,
            leadingSilenceSec = leading,
            trailingSilenceSec = trailing
        )
    }

    private fun computeMusic(durationSec: Double): MusicMetrics {
        val hopSec = fftHop.toDouble() / srD
        val bpm = MasteringFft.estimateBpm(onsetEnvelope, hopSec)
        val (key, conf) = MasteringFft.estimateKey(chroma)
        val transientDensity = if (durationSec > 0.2) transientHits / durationSec else 0.0

        // Coarse energy-based section segmentation (up to 4 sections)
        val sections = ArrayList<SectionEstimate>()
        if (subRawRmsDb.size >= 8) {
            val bucketCount = min(4, max(2, subRawRmsDb.size / 15))
            val bucketSize = subRawRmsDb.size / bucketCount
            val bucketRms = (0 until bucketCount).map { b ->
                val start = b * bucketSize
                val end = if (b == bucketCount - 1) subRawRmsDb.size else (b + 1) * bucketSize
                subRawRmsDb.subList(start, end).average()
            }
            val maxRms = bucketRms.maxOrNull() ?: -24.0
            for (b in 0 until bucketCount) {
                val startSec = b * bucketSize * 0.1
                val endSec = if (b == bucketCount - 1) durationSec else (b + 1) * bucketSize * 0.1
                val rms = bucketRms[b]
                val label = when {
                    b == 0 && rms < maxRms - 2.5 -> "Intro"
                    b == bucketCount - 1 && rms < maxRms - 2.5 -> "Outro"
                    rms >= maxRms - 1.5 -> "Drop / Refrain"
                    else -> "Couplet"
                }
                sections.add(SectionEstimate(label, startSec, endSec, rms))
            }
        }

        return MusicMetrics(
            estimatedBpm = bpm,
            estimatedKey = key,
            keyConfidence = conf,
            transientDensityPerSec = transientDensity,
            sections = sections
        )
    }

    private fun energyToLufs(meanSquare: Double): Double =
        if (meanSquare > 1e-10) (-0.691 + 10.0 * log10(meanSquare)) else -70.0

    private fun percentile(sorted: List<Double>, q: Double): Double {
        if (sorted.isEmpty()) return 0.0
        if (sorted.size == 1) return sorted[0]
        val pos = q.coerceIn(0.0, 1.0) * (sorted.size - 1)
        val lo = pos.toInt()
        val hi = min(lo + 1, sorted.lastIndex)
        val frac = pos - lo
        return sorted[lo] + (sorted[hi] - sorted[lo]) * frac
    }
}
