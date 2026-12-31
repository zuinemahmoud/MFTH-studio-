package com.example.pulseforge.mastering

import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Pure statistical & spectral metric finalizers extracted from [MasteringAnalyzer].
 */
internal object MasteringMetricsCalculators {

    fun computeLoudnessMetrics(
        sr: Int,
        durationSec: Double,
        subKMeanSq: List<Double>
    ): LoudnessMetrics {
        val n = subKMeanSq.size
        if (n == 0) return LoudnessMetrics(sampleRate = sr, durationSeconds = durationSec)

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

    fun computeSpectrumMetrics(
        sr: Int,
        fftSize: Int,
        fftFrameCount: Int,
        avgPower: DoubleArray,
        rawSpecSlices: List<FloatArray>,
        specCols: Int
    ): SpectrumMetrics {
        if (fftFrameCount == 0) return SpectrumMetrics()
        val srD = sr.toDouble()
        val normAvg = DoubleArray(avgPower.size) { avgPower[it] / fftFrameCount.toDouble() }
        val df = srD / fftSize

        val thirdFreqs = MasteringFft.THIRD_OCTAVE_CENTERS.map { it.toFloat() }
        val thirdDb = MasteringFft.THIRD_OCTAVE_CENTERS.map { fc ->
            val (lo, hi) = MasteringFft.thirdOctaveBounds(fc)
            MasteringFft.bandEnergyDb(normAvg, sr, fftSize, lo, hi).toFloat()
        }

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

    fun computeDefectMetrics(
        totalFrames: Long,
        sumSqL: Double,
        sumSqR: Double,
        subRawRmsDb: List<Double>,
        gWindows: Int,
        gPowerAcc: DoubleArray,
        clickCount: Long
    ): DefectMetrics {
        val sortedRms = subRawRmsDb.sorted()
        val noiseFloorDb = if (sortedRms.isNotEmpty()) percentile(sortedRms, 0.05) else -120.0
        val frames = totalFrames.coerceAtLeast(1L).toDouble()
        val globalRmsDb = MasteringFft.linearToDb(sqrt(((sumSqL + sumSqR) / (2.0 * frames)).coerceAtLeast(1e-18)))
        val snrDb = (globalRmsDb - noiseFloorDb).coerceAtLeast(0.0)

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

        val silenceThresholdDb = -60.0
        val silences = ArrayList<SilenceSegment>()
        var runStart = -1
        for (idx in subRawRmsDb.indices) {
            val quiet = subRawRmsDb[idx] < silenceThresholdDb
            if (quiet && runStart < 0) runStart = idx
            if (!quiet && runStart >= 0) {
                if (idx - runStart >= 4) silences.add(SilenceSegment(runStart * 0.1, idx * 0.1))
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

    fun computeMusicMetrics(
        durationSec: Double,
        hopSec: Double,
        onsetEnvelope: List<Double>,
        chroma: DoubleArray,
        transientHits: Int,
        subRawRmsDb: List<Double>
    ): MusicMetrics {
        val bpm = MasteringFft.estimateBpm(onsetEnvelope, hopSec)
        val (key, conf) = MasteringFft.estimateKey(chroma)
        val transientDensity = if (durationSec > 0.2) transientHits / durationSec else 0.0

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
