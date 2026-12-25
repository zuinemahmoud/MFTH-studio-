package com.example.pulseforge.synth

import com.example.pulseforge.model.SampleBuffer
import com.example.pulseforge.model.SampleSlice
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Pure Kotlin offline waveform editor & transient/grid slicer.
 */
object SampleDspEditor {

    fun trim(buffer: SampleBuffer, startFrac: Float, endFrac: Float): SampleBuffer {
        val stereo = buffer.ensureStereo()
        val frames = stereo.frameCount
        if (frames <= 2) return stereo.copy()
        val s = (startFrac.coerceIn(0f, 0.99f) * frames).toInt()
        val e = (endFrac.coerceIn(startFrac + 0.01f, 1f) * frames).toInt().coerceAtLeast(s + 2).coerceAtMost(frames)
        val out = stereo.interleavedPcm.copyOfRange(s * 2, e * 2)
        return SampleBuffer(stereo.sampleRate, 2, out)
    }

    fun normalize(buffer: SampleBuffer, targetPeak: Float = 0.96f): SampleBuffer {
        val stereo = buffer.ensureStereo()
        val pcm = stereo.interleavedPcm.copyOf()
        var maxAbs = 0f
        for (v in pcm) {
            val a = abs(v)
            if (a > maxAbs) maxAbs = a
        }
        if (maxAbs > 0.0005f) {
            val gain = targetPeak.coerceIn(0.1f, 1f) / maxAbs
            for (i in pcm.indices) {
                pcm[i] = (pcm[i] * gain).coerceIn(-1f, 1f)
            }
        }
        return SampleBuffer(stereo.sampleRate, 2, pcm)
    }

    fun applyFades(buffer: SampleBuffer, fadeInFrac: Float, fadeOutFrac: Float): SampleBuffer {
        val stereo = buffer.ensureStereo()
        val pcm = stereo.interleavedPcm.copyOf()
        val frames = stereo.frameCount
        if (frames <= 1) return SampleBuffer(stereo.sampleRate, 2, pcm)

        val inFrames = (fadeInFrac.coerceIn(0f, 0.5f) * frames).toInt()
        val outFrames = (fadeOutFrac.coerceIn(0f, 0.5f) * frames).toInt()

        for (i in 0 until inFrames) {
            val g = i.toFloat() / inFrames.coerceAtLeast(1).toFloat()
            pcm[i * 2] *= g
            pcm[i * 2 + 1] *= g
        }
        for (i in 0 until outFrames) {
            val idx = frames - 1 - i
            if (idx < 0) break
            val g = i.toFloat() / outFrames.coerceAtLeast(1).toFloat()
            pcm[idx * 2] *= g
            pcm[idx * 2 + 1] *= g
        }
        return SampleBuffer(stereo.sampleRate, 2, pcm)
    }

    fun reverse(buffer: SampleBuffer): SampleBuffer {
        val stereo = buffer.ensureStereo()
        val frames = stereo.frameCount
        val src = stereo.interleavedPcm
        val out = FloatArray(src.size)
        for (i in 0 until frames) {
            val dst = frames - 1 - i
            out[dst * 2] = src[i * 2]
            out[dst * 2 + 1] = src[i * 2 + 1]
        }
        return SampleBuffer(stereo.sampleRate, 2, out)
    }

    /**
     * Resamples with linear interpolation to shift pitch by [semitones] (-12..+12).
     */
    fun pitchShift(buffer: SampleBuffer, semitones: Float): SampleBuffer {
        val clamped = semitones.coerceIn(-24f, 24f)
        if (abs(clamped) < 0.05f) return buffer.ensureStereo().copy()
        val stereo = buffer.ensureStereo()
        val src = stereo.interleavedPcm
        val srcFrames = stereo.frameCount
        if (srcFrames < 2) return stereo.copy()

        val ratio = 2.0.pow(clamped.toDouble() / 12.0)
        val outFrames = (srcFrames / ratio).toInt().coerceIn(64, stereo.sampleRate * 30)
        val out = FloatArray(outFrames * 2)
        for (i in 0 until outFrames) {
            val pos = i * ratio
            val idx0 = pos.toInt().coerceIn(0, srcFrames - 1)
            val idx1 = (idx0 + 1).coerceAtMost(srcFrames - 1)
            val frac = (pos - idx0).toFloat()
            out[i * 2] = src[idx0 * 2] + (src[idx1 * 2] - src[idx0 * 2]) * frac
            out[i * 2 + 1] = src[idx0 * 2 + 1] + (src[idx1 * 2 + 1] - src[idx0 * 2 + 1]) * frac
        }
        return SampleBuffer(stereo.sampleRate, 2, out)
    }

    /**
     * Pure Kotlin overlap-add (OLA) Hann-windowed time-stretch preserving pitch.
     * [durationRatio] > 1.0 makes the sample longer/slower; < 1.0 makes it shorter/faster.
     */
    fun timeStretch(buffer: SampleBuffer, durationRatio: Float): SampleBuffer {
        val ratio = durationRatio.coerceIn(0.4f, 2.5f)
        if (abs(ratio - 1f) < 0.03f) return buffer.ensureStereo().copy()
        val stereo = buffer.ensureStereo()
        val src = stereo.interleavedPcm
        val srcFrames = stereo.frameCount
        val winSize = minOf(2048, max(256, srcFrames / 4))
        if (srcFrames < winSize * 2) {
            // Very short one-shot fallback: smooth linear stretch
            val outFrames = (srcFrames * ratio).toInt().coerceIn(64, stereo.sampleRate * 30)
            val out = FloatArray(outFrames * 2)
            val step = srcFrames.toFloat() / outFrames.toFloat()
            for (i in 0 until outFrames) {
                val p = (i * step).toInt().coerceIn(0, srcFrames - 1)
                out[i * 2] = src[p * 2]
                out[i * 2 + 1] = src[p * 2 + 1]
            }
            return SampleBuffer(stereo.sampleRate, 2, out)
        }

        val synthesisHop = winSize / 2
        val analysisHop = (synthesisHop / ratio).coerceAtLeast(32f)
        val outFrames = (srcFrames * ratio).toInt().coerceIn(winSize, stereo.sampleRate * 30)
        val outL = FloatArray(outFrames)
        val outR = FloatArray(outFrames)
        val norm = FloatArray(outFrames)

        val window = FloatArray(winSize) { i ->
            (0.5 * (1.0 - cos(2.0 * PI * i / (winSize - 1)))).toFloat()
        }

        var inPos = 0f
        var outPos = 0
        while (outPos + winSize <= outFrames && inPos.toInt() + winSize <= srcFrames) {
            val baseIn = inPos.toInt()
            for (k in 0 until winSize) {
                val w = window[k]
                outL[outPos + k] += src[(baseIn + k) * 2] * w
                outR[outPos + k] += src[(baseIn + k) * 2 + 1] * w
                norm[outPos + k] += w
            }
            inPos += analysisHop
            outPos += synthesisHop
        }

        val interleaved = FloatArray(outFrames * 2)
        for (i in 0 until outFrames) {
            val d = norm[i]
            val l = if (d > 0.001f) outL[i] / d else 0f
            val r = if (d > 0.001f) outR[i] / d else 0f
            interleaved[i * 2] = l.coerceIn(-1f, 1f)
            interleaved[i * 2 + 1] = r.coerceIn(-1f, 1f)
        }
        return SampleBuffer(stereo.sampleRate, 2, interleaved)
    }

    /**
     * Local energy-jump transient detector producing up to 16 playable slices.
     */
    fun detectTransientSlices(
        buffer: SampleBuffer,
        sensitivity: Float = 0.55f,
        maxSlices: Int = 16
    ): List<SampleSlice> {
        val stereo = buffer.ensureStereo()
        val frames = stereo.frameCount
        if (frames < 512) return listOf(SampleSlice(0, 0, frames))

        val win = max(128, stereo.sampleRate / 100) // ~10 ms window
        val numWins = frames / win
        val energy = FloatArray(numWins)
        val pcm = stereo.interleavedPcm

        for (w in 0 until numWins) {
            var sumSq = 0.0
            val start = w * win
            for (i in start until start + win) {
                val mono = 0.5f * (pcm[i * 2] + pcm[i * 2 + 1])
                sumSq += mono * mono
            }
            energy[w] = sqrt(sumSq / win).toFloat()
        }

        val maxEnergy = energy.maxOrNull() ?: 0f
        if (maxEnergy < 0.005f) return createGridSlices(stereo, 4)

        val sens = sensitivity.coerceIn(0.1f, 0.95f)
        val threshold = (1.15f + (1f - sens) * 2.2f)
        val minEnergyFloor = maxEnergy * (0.18f - sens * 0.12f).coerceAtLeast(0.03f)
        val minGapWins = max(4, (stereo.sampleRate * 0.07f / win).toInt()) // >= 70 ms

        val markers = mutableListOf(0)
        var lastMarkerWin = 0
        for (w in 2 until numWins - 1) {
            if (w - lastMarkerWin < minGapWins) continue
            val prevAvg = (energy[w - 2] + energy[w - 1]) * 0.5f + 0.001f
            val cur = energy[w]
            if (cur > minEnergyFloor && cur / prevAvg >= threshold && cur > energy[w + 1] * 0.85f) {
                markers += w * win
                lastMarkerWin = w
                if (markers.size >= maxSlices) break
            }
        }

        if (markers.size == 1) {
            return createGridSlices(stereo, 4)
        }
        return markers.mapIndexed { idx, startFrame ->
            val endFrame = if (idx < markers.lastIndex) markers[idx + 1] else frames
            SampleSlice(idx, startFrame, endFrame.coerceAtLeast(startFrame + 64).coerceAtMost(frames))
        }
    }

    fun createGridSlices(buffer: SampleBuffer, sliceCount: Int): List<SampleSlice> {
        val count = sliceCount.coerceIn(2, 16)
        val frames = buffer.frameCount.coerceAtLeast(count)
        return List(count) { i ->
            val start = (i.toLong() * frames / count).toInt()
            val end = ((i + 1).toLong() * frames / count).toInt().coerceAtLeast(start + 1).coerceAtMost(frames)
            SampleSlice(i, start, end)
        }
    }

    /**
     * Downsamples stereo buffer into normalized [0f..1f] peak bins for fast Canvas waveform drawing.
     */
    fun computeWaveformPeaks(buffer: SampleBuffer, binCount: Int = 220): FloatArray {
        val stereo = buffer.ensureStereo()
        val frames = stereo.frameCount
        if (frames == 0 || binCount <= 0) return FloatArray(binCount.coerceAtLeast(1))
        val out = FloatArray(binCount)
        val pcm = stereo.interleavedPcm
        val step = max(1, frames / binCount)
        for (b in 0 until binCount) {
            val start = (b.toLong() * frames / binCount).toInt()
            val end = minOf(frames, start + step)
            var peak = 0f
            var i = start
            while (i < end) {
                val a = max(abs(pcm[i * 2]), abs(pcm[i * 2 + 1]))
                if (a > peak) peak = a
                i++
            }
            out[b] = peak.coerceIn(0f, 1f)
        }
        return out
    }
}
