package com.example.pulseforge.mastering

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pure Kotlin Double-precision Radix-2 FFT + spectral & musical analysis utilities
 * (1/3-octave ISO bands, centroid, slope, resonances, Krumhansl-Schmuckler key, BPM).
 */
class MasteringFft(val size: Int = 2048) {
    private val bits: Int = Integer.numberOfTrailingZeros(size)
    private val hannWindow = DoubleArray(size)
    private val windowSum: Double
    private val bitRev = IntArray(size)
    private val cosTable = DoubleArray(size / 2)
    private val sinTable = DoubleArray(size / 2)

    init {
        require(size > 0 && (size and (size - 1)) == 0) { "FFT size must be a power of 2" }
        var wSum = 0.0
        for (i in 0 until size) {
            val w = 0.5 * (1.0 - cos(2.0 * PI * i / size))
            hannWindow[i] = w
            wSum += w
            var x = i
            var r = 0
            for (b in 0 until bits) {
                r = (r shl 1) or (x and 1)
                x = x ushr 1
            }
            bitRev[i] = r
        }
        windowSum = wSum
        for (i in 0 until size / 2) {
            val angle = -2.0 * PI * i / size
            cosTable[i] = cos(angle)
            sinTable[i] = sin(angle)
        }
    }

    /**
     * Computes power spectrum (magnitude^2 normalized for Hann window) in [outPower] (size/2 + 1 bins).
     */
    fun computePowerSpectrum(timeSamples: DoubleArray, outPower: DoubleArray, real: DoubleArray, imag: DoubleArray) {
        for (i in 0 until size) {
            val j = bitRev[i]
            real[i] = timeSamples[j] * hannWindow[j]
            imag[i] = 0.0
        }

        var len = 2
        while (len <= size) {
            val half = len / 2
            val step = size / len
            var start = 0
            while (start < size) {
                var k = 0
                for (j in 0 until half) {
                    val idx1 = start + j
                    val idx2 = idx1 + half
                    val c = cosTable[k]
                    val s = sinTable[k]
                    val tr = c * real[idx2] - s * imag[idx2]
                    val ti = s * real[idx2] + c * imag[idx2]
                    real[idx2] = real[idx1] - tr
                    imag[idx2] = imag[idx1] - ti
                    real[idx1] += tr
                    imag[idx1] += ti
                    k += step
                }
                start += len
            }
            len = len shl 1
        }

        val scale = 2.0 / windowSum
        val bins = size / 2 + 1
        for (b in 0 until bins) {
            val re = real[b]
            val im = imag[b]
            val mag = sqrt(re * re + im * im) * scale
            outPower[b] = if (b == 0 || b == size / 2) (mag * 0.5) * (mag * 0.5) else mag * mag
        }
    }

    companion object {
        // 30 ISO 1/3-octave center frequencies (25 Hz to 20 kHz)
        val THIRD_OCTAVE_CENTERS = doubleArrayOf(
            25.0, 31.5, 40.0, 50.0, 63.0, 80.0, 100.0, 125.0, 160.0, 200.0,
            250.0, 315.0, 400.0, 500.0, 630.0, 800.0, 1000.0, 1250.0, 1600.0, 2000.0,
            2500.0, 3150.0, 4000.0, 5000.0, 6300.0, 8000.0, 10000.0, 12500.0, 16000.0, 20000.0
        )

        private val KEY_NAMES = arrayOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")
        private val MAJOR_PROFILE = doubleArrayOf(6.35, 2.23, 3.48, 2.33, 4.38, 4.09, 2.52, 5.19, 2.39, 3.66, 2.29, 2.88)
        private val MINOR_PROFILE = doubleArrayOf(6.33, 2.68, 3.52, 5.38, 2.60, 3.53, 2.54, 4.75, 3.98, 2.69, 3.34, 3.17)

        fun powerToDb(power: Double): Double =
            if (power > 1e-12) (10.0 * log10(power)).coerceAtLeast(-120.0) else -120.0

        fun linearToDb(linear: Double): Double =
            if (linear > 1e-6) (20.0 * log10(linear)).coerceAtLeast(-120.0) else -120.0

        fun bandEnergyDb(avgPower: DoubleArray, sampleRate: Int, fftSize: Int, lowHz: Double, highHz: Double): Double {
            val df = sampleRate.toDouble() / fftSize
            val lo = (lowHz / df).toInt().coerceIn(1, avgPower.lastIndex)
            val hi = (highHz / df).toInt().coerceIn(lo, avgPower.lastIndex)
            var sum = 0.0
            for (b in lo..hi) sum += avgPower[b]
            return powerToDb(sum)
        }

        fun computeCentroidHz(avgPower: DoubleArray, sampleRate: Int, fftSize: Int): Double {
            val df = sampleRate.toDouble() / fftSize
            var num = 0.0
            var den = 0.0
            for (b in 1 until avgPower.size) {
                val mag = sqrt(avgPower[b].coerceAtLeast(0.0))
                val f = b * df
                num += f * mag
                den += mag
            }
            return if (den > 1e-12) num / den else 0.0
        }

        /** Linear regression slope of dB power vs log2(freq) across 80 Hz..12 kHz */
        fun computeSlopeDbPerOct(avgPower: DoubleArray, sampleRate: Int, fftSize: Int): Double {
            val df = sampleRate.toDouble() / fftSize
            var sumX = 0.0
            var sumY = 0.0
            var sumXX = 0.0
            var sumXY = 0.0
            var count = 0
            for (b in 1 until avgPower.size) {
                val f = b * df
                if (f < 80.0 || f > 12000.0) continue
                val p = avgPower[b]
                if (p <= 1e-11) continue
                val x = ln(f) / ln(2.0)
                val y = 10.0 * log10(p)
                sumX += x
                sumY += y
                sumXX += x * x
                sumXY += x * y
                count++
            }
            if (count < 4) return 0.0
            val denom = count * sumXX - sumX * sumX
            return if (kotlin.math.abs(denom) > 1e-9) (count * sumXY - sumX * sumY) / denom else 0.0
        }

        fun detectResonances(avgPower: DoubleArray, sampleRate: Int, fftSize: Int, maxPeaks: Int = 5): List<ResonancePeak> {
            val df = sampleRate.toDouble() / fftSize
            val dbArr = DoubleArray(avgPower.size) { powerToDb(avgPower[it]) }
            val candidates = mutableListOf<ResonancePeak>()
            val loBin = (120.0 / df).toInt().coerceAtLeast(4)
            val hiBin = (10000.0 / df).toInt().coerceAtMost(dbArr.size - 5)
            for (b in loBin..hiBin) {
                val cur = dbArr[b]
                if (cur < -55.0) continue
                if (cur <= dbArr[b - 1] || cur <= dbArr[b + 1]) continue
                var neighborSum = 0.0
                var cnt = 0
                for (k in (b - 4)..(b + 4)) {
                    if (kotlin.math.abs(k - b) >= 2 && k in dbArr.indices) {
                        neighborSum += dbArr[k]
                        cnt++
                    }
                }
                if (cnt == 0) continue
                val prom = cur - (neighborSum / cnt)
                if (prom >= 6.5) {
                    candidates += ResonancePeak(b * df, prom)
                }
            }
            return candidates.sortedByDescending { it.prominenceDb }.take(maxPeaks)
        }

        /** Krumhansl-Schmuckler key estimation from accumulated 12-bin chroma energies */
        fun estimateKey(chroma: DoubleArray): Pair<String, Double> {
            val total = chroma.sum()
            if (total <= 1e-9) return "Indéterminée" to 0.0
            val meanC = chroma.average()
            var bestScore = -2.0
            var bestName = "C majeur"
            for (root in 0 until 12) {
                val majCorr = pearsonShifted(chroma, meanC, MAJOR_PROFILE, root)
                if (majCorr > bestScore) {
                    bestScore = majCorr
                    bestName = "${KEY_NAMES[root]} majeur"
                }
                val minCorr = pearsonShifted(chroma, meanC, MINOR_PROFILE, root)
                if (minCorr > bestScore) {
                    bestScore = minCorr
                    bestName = "${KEY_NAMES[root]} mineur"
                }
            }
            return bestName to bestScore.coerceIn(0.0, 1.0)
        }

        private fun pearsonShifted(x: DoubleArray, meanX: Double, profile: DoubleArray, shift: Int): Double {
            val meanY = profile.average()
            var num = 0.0
            var dx = 0.0
            var dy = 0.0
            for (i in 0 until 12) {
                val a = x[(i + shift) % 12] - meanX
                val b = profile[i] - meanY
                num += a * b
                dx += a * a
                dy += b * b
            }
            val den = sqrt(dx * dy)
            return if (den > 1e-12) num / den else 0.0
        }

        /** Estimates BPM via autocorrelation of frame energy onset envelope */
        fun estimateBpm(onsetEnvelope: List<Double>, hopSeconds: Double): Double {
            if (onsetEnvelope.size < 40 || hopSeconds <= 0.0) return 0.0
            val minLag = (60.0 / 190.0 / hopSeconds).roundToInt().coerceAtLeast(2)
            val maxLag = (60.0 / 65.0 / hopSeconds).roundToInt().coerceAtMost(onsetEnvelope.size / 2)
            if (maxLag <= minLag) return 0.0

            val n = onsetEnvelope.size
            val mean = onsetEnvelope.average()
            var bestLag = minLag
            var bestScore = Double.NEGATIVE_INFINITY
            for (lag in minLag..maxLag) {
                var sum = 0.0
                val count = n - lag
                for (i in 0 until count) {
                    sum += (onsetEnvelope[i] - mean) * (onsetEnvelope[i + lag] - mean)
                }
                val norm = sum / count.coerceAtLeast(1)
                // Gentle preference for 90-140 BPM to avoid half/double-time traps
                val candidateBpm = 60.0 / (lag * hopSeconds)
                val weight = if (candidateBpm in 85.0..150.0) 1.1 else 1.0
                val score = norm * weight
                if (score > bestScore) {
                    bestScore = score
                    bestLag = lag
                }
            }
            if (bestScore <= 1e-9) return 0.0
            return (60.0 / (bestLag * hopSeconds)).coerceIn(60.0, 200.0)
        }

        fun midiPitchClassFromFreq(freqHz: Double): Int {
            if (freqHz < 45.0 || freqHz > 4000.0) return -1
            val midi = 69.0 + 12.0 * (ln(freqHz / 440.0) / ln(2.0))
            return (((midi.roundToInt() % 12) + 12) % 12)
        }

        fun thirdOctaveBounds(centerHz: Double): Pair<Double, Double> {
            val ratio = 2.0.pow(1.0 / 6.0)
            return (centerHz / ratio) to (centerHz * ratio)
        }
    }
}
