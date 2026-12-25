package com.example.pulseforge.audio

import com.example.pulseforge.synth.ChannelFilter
import com.example.pulseforge.synth.FastDspMath
import com.example.pulseforge.synth.MixerMath

/**
 * Lock-free live performance parameter container published from UI to the audio thread.
 * Zero allocations during [LiveFxProcessor.processBlock].
 */
class LiveFxState {
    @Volatile var stutterActive: Boolean = false
    @Volatile var stutterDivisionBeats: Float = 0.25f // 1/16 note default
    @Volatile var tapeStopActive: Boolean = false
    @Volatile var xyEnabled: Boolean = false
    @Volatile var xyX: Float = 1.0f // cutoff norm (0..1)
    @Volatile var xyY: Float = 0.15f // resonance norm (0..1)
    @Volatile var xyMode: Int = 0 // 0=LP Sweep, 1=HP Sweep, 2=BP Sweep
}

/**
 * Zero-allocation real-time performance effects applied on the master bus before the limiter:
 * - Beat-repeat Stutter (buffer capture + loop at 1/8, 1/16, 1/32)
 * - Tape-Stop (smooth pitch/speed slowdown to complete silence)
 * - XY Filter Sweep (multimode LP/HP/BP resonant sweep)
 */
class LiveFxProcessor(private var sampleRate: Float = 48000f) {
    private val maxLoopFrames = maxOf(48000, (sampleRate * 1.2f).toInt())
    private val stutterBufL = FloatArray(maxLoopFrames)
    private val stutterBufR = FloatArray(maxLoopFrames)
    private var stutterWritePos = 0
    private var stutterReadPos = 0
    private var wasStuttering = false

    private val tapeBufL = FloatArray(maxLoopFrames)
    private val tapeBufR = FloatArray(maxLoopFrames)
    private var tapeWritePos = 0
    private var tapeReadPos = 0.0
    private var tapeSpeed = 1.0
    private var wasTapeStopped = false

    private val xyFilter = ChannelFilter(sampleRate)

    fun setSampleRate(sr: Float) {
        sampleRate = sr.coerceAtLeast(8000f)
        xyFilter.setSampleRate(sampleRate)
    }

    fun reset() {
        stutterBufL.fill(0f)
        stutterBufR.fill(0f)
        stutterWritePos = 0
        stutterReadPos = 0
        wasStuttering = false
        tapeBufL.fill(0f)
        tapeBufR.fill(0f)
        tapeWritePos = 0
        tapeReadPos = 0.0
        tapeSpeed = 1.0
        wasTapeStopped = false
        xyFilter.reset()
    }

    fun processBlock(
        interleavedStereo: FloatArray,
        frameCount: Int,
        bpm: Float,
        state: LiveFxState
    ) {
        val len = frameCount * 2
        val stutterOn = state.stutterActive
        val tapeOn = state.tapeStopActive

        // 1. Stutter (beat repeat)
        val beatSec = 60f / bpm.coerceIn(40f, 240f)
        val stutterFrames = (beatSec * state.stutterDivisionBeats.coerceIn(0.0625f, 1.0f) * sampleRate)
            .toInt()
            .coerceIn(256, maxLoopFrames - 1)

        var i = 0
        while (i < len) {
            val inL = interleavedStereo[i]
            val inR = interleavedStereo[i + 1]

            if (stutterOn) {
                if (!wasStuttering) {
                    wasStuttering = true
                    stutterReadPos = (stutterWritePos - stutterFrames + maxLoopFrames) % maxLoopFrames
                }
                val outL = stutterBufL[stutterReadPos]
                val outR = stutterBufR[stutterReadPos]
                interleavedStereo[i] = outL
                interleavedStereo[i + 1] = outR
                val loopEnd = (stutterWritePos - 1 + maxLoopFrames) % maxLoopFrames
                stutterReadPos++
                if (stutterReadPos >= maxLoopFrames) stutterReadPos = 0
                val distFromStart = (stutterReadPos - ((stutterWritePos - stutterFrames + maxLoopFrames) % maxLoopFrames) + maxLoopFrames) % maxLoopFrames
                if (distFromStart >= stutterFrames || stutterReadPos == loopEnd) {
                    stutterReadPos = (stutterWritePos - stutterFrames + maxLoopFrames) % maxLoopFrames
                }
            } else {
                wasStuttering = false
                stutterBufL[stutterWritePos] = inL
                stutterBufR[stutterWritePos] = inR
                stutterWritePos++
                if (stutterWritePos >= maxLoopFrames) stutterWritePos = 0
            }
            i += 2
        }

        // 2. Tape-Stop slowdown
        var t = 0
        val decelPerSample = 1.0 / (sampleRate * 0.42) // ~0.42 s full stop
        while (t < len) {
            val curL = interleavedStereo[t]
            val curR = interleavedStereo[t + 1]

            if (tapeOn) {
                if (!wasTapeStopped) {
                    wasTapeStopped = true
                    tapeSpeed = 1.0
                    tapeReadPos = tapeWritePos.toDouble()
                }
                tapeSpeed = (tapeSpeed - decelPerSample).coerceAtLeast(0.0)
                if (tapeSpeed > 0.005) {
                    val idx0 = ((tapeReadPos.toInt() % maxLoopFrames) + maxLoopFrames) % maxLoopFrames
                    val idx1 = (idx0 + 1) % maxLoopFrames
                    val frac = (tapeReadPos - kotlin.math.floor(tapeReadPos)).toFloat()
                    val sL = tapeBufL[idx0] + (tapeBufL[idx1] - tapeBufL[idx0]) * frac
                    val sR = tapeBufR[idx0] + (tapeBufR[idx1] - tapeBufR[idx0]) * frac
                    val fade = tapeSpeed.toFloat().coerceIn(0f, 1f)
                    interleavedStereo[t] = FastDspMath.sanitize(sL * fade)
                    interleavedStereo[t + 1] = FastDspMath.sanitize(sR * fade)
                    tapeReadPos = (tapeReadPos + tapeSpeed) % maxLoopFrames
                } else {
                    interleavedStereo[t] = 0f
                    interleavedStereo[t + 1] = 0f
                }
            } else {
                wasTapeStopped = false
                tapeSpeed = 1.0
                tapeBufL[tapeWritePos] = curL
                tapeBufR[tapeWritePos] = curR
                tapeWritePos++
                if (tapeWritePos >= maxLoopFrames) tapeWritePos = 0
            }
            t += 2
        }

        // 3. XY Performance Filter Sweep
        if (state.xyEnabled) {
            val modeName = when (state.xyMode) {
                1 -> "HP"
                2 -> "BP"
                else -> "LP"
            }
            val cutoffHz = MixerMath.normalizedToCutoffHz(state.xyX.coerceIn(0f, 1f))
            val res = state.xyY.coerceIn(0f, 0.88f)
            xyFilter.configure(cutoffHz, res, modeName)
            xyFilter.processBlock(interleavedStereo, frameCount)
        }
    }
}
