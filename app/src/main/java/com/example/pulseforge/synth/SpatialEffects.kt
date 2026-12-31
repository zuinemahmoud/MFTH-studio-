package com.example.pulseforge.synth

import kotlin.math.PI
import kotlin.math.abs

/**
 * Stereo tempo-synced ping-pong/dual delay with low-pass tone control and feedback safety limiter.
 */
class TempoSyncedDelay(private var sampleRate: Float = 48000f) {
    private val maxFrames = maxOf(48000, (sampleRate * 2.2f).toInt())
    private var bufL = FloatArray(maxFrames)
    private var bufR = FloatArray(maxFrames)
    private var writePos = 0
    private var currentDelaySamples = (sampleRate * 0.375f).toFloat()
    private var lpL = 0f
    private var lpR = 0f

    fun setSampleRate(sr: Float) {
        val safe = sr.coerceAtLeast(8000f)
        if (abs(safe - sampleRate) > 1f) {
            sampleRate = safe
            val newMax = (safe * 2.2f).toInt()
            if (newMax != bufL.size) {
                bufL = FloatArray(newMax)
                bufR = FloatArray(newMax)
                writePos = 0
            }
        }
    }

    fun reset() {
        bufL.fill(0f)
        bufR.fill(0f)
        writePos = 0
        lpL = 0f
        lpR = 0f
    }

    fun computeDelayFrames(bpm: Float, division: String): Float {
        val beatSec = 60f / bpm.coerceIn(40f, 240f)
        val mult = when (division) {
            "1/4" -> 1.0f
            "1/8" -> 0.5f
            "1/8D" -> 0.75f
            "1/16" -> 0.25f
            "1/8T" -> 1f / 3f
            else -> 0.75f
        }
        val maxSafe = (bufL.size - 4).toFloat()
        return (beatSec * mult * sampleRate).coerceIn(64f, maxSafe)
    }

    /**
     * Processes [sendStereo] send bus and adds wet signal into [masterOutStereo].
     */
    fun processSendToMaster(
        sendStereo: FloatArray,
        masterOutStereo: FloatArray,
        frameCount: Int,
        enabled: Boolean,
        bpm: Float,
        division: String,
        feedback: Float,
        mix: Float,
        toneHz: Float
    ) {
        if (!enabled || mix <= 0.001f) return
        val targetDelay = computeDelayFrames(bpm, division)
        val fb = feedback.coerceIn(0f, 0.88f)
        val wetMix = mix.coerceIn(0f, 1f)
        val toneCoeff = (1f - kotlin.math.exp(-2.0 * PI * toneHz.coerceIn(400f, 14000f) / sampleRate)).toFloat()
            .coerceIn(0.05f, 0.99f)
        val size = bufL.size
        var w = writePos
        var curDel = currentDelaySamples
        var fL = lpL
        var fR = lpR

        val len = frameCount * 2
        var i = 0
        while (i < len) {
            curDel += (targetDelay - curDel) * 0.002f
            val delayInt = curDel.toInt()
            var rPos = w - delayInt
            if (rPos < 0) rPos += size

            val dL = bufL[rPos]
            val dR = bufR[rPos]

            fL = FastDspMath.sanitize(fL + toneCoeff * (dL - fL))
            fR = FastDspMath.sanitize(fR + toneCoeff * (dR - fR))

            val inL = sendStereo[i]
            val inR = sendStereo[i + 1]

            bufL[w] = FastDspMath.tanhApprox(inL + fR * fb * 0.92f)
            bufR[w] = FastDspMath.tanhApprox(inR + fL * fb * 0.92f)

            masterOutStereo[i] += fL * wetMix
            masterOutStereo[i + 1] += fR * wetMix

            w++
            if (w >= size) w = 0
            i += 2
        }

        writePos = w
        currentDelaySamples = curDel
        lpL = fL
        lpR = fR
    }
}

/**
 * Lightweight stereo Schroeder/Freeverb-style algorithmic reverb.
 * Pre-allocated 4 parallel damped combs + 2 series allpass filters per channel.
 * Zero allocations inside [processSendToMaster].
 */
class FreeverbLite(private var sampleRate: Float = 48000f) {
    private val baseComb = intArrayOf(1116, 1188, 1277, 1356)
    private val baseAllpass = intArrayOf(556, 441)
    private val stereoSpread = 23

    private lateinit var combL: Array<FloatArray>
    private lateinit var combR: Array<FloatArray>
    private val combIdxL = IntArray(4)
    private val combIdxR = IntArray(4)
    private val combFiltL = FloatArray(4)
    private val combFiltR = FloatArray(4)

    private lateinit var apL: Array<FloatArray>
    private lateinit var apR: Array<FloatArray>
    private val apIdxL = IntArray(2)
    private val apIdxR = IntArray(2)

    init {
        allocateBuffers(sampleRate)
    }

    private fun allocateBuffers(sr: Float) {
        val scale = (sr / 44100f).coerceIn(0.25f, 4.0f)
        combL = Array(4) { i -> FloatArray((baseComb[i] * scale).toInt().coerceAtLeast(16)) }
        combR = Array(4) { i -> FloatArray(((baseComb[i] + stereoSpread) * scale).toInt().coerceAtLeast(16)) }
        apL = Array(2) { i -> FloatArray((baseAllpass[i] * scale).toInt().coerceAtLeast(16)) }
        apR = Array(2) { i -> FloatArray(((baseAllpass[i] + stereoSpread) * scale).toInt().coerceAtLeast(16)) }
        combIdxL.fill(0); combIdxR.fill(0)
        combFiltL.fill(0f); combFiltR.fill(0f)
        apIdxL.fill(0); apIdxR.fill(0)
    }

    fun setSampleRate(sr: Float) {
        val safe = sr.coerceAtLeast(8000f)
        if (abs(safe - sampleRate) > 1f) {
            sampleRate = safe
            allocateBuffers(safe)
        }
    }

    fun reset() {
        for (i in 0 until 4) {
            combL[i].fill(0f)
            combR[i].fill(0f)
            combIdxL[i] = 0
            combIdxR[i] = 0
            combFiltL[i] = 0f
            combFiltR[i] = 0f
        }
        for (i in 0 until 2) {
            apL[i].fill(0f)
            apR[i].fill(0f)
            apIdxL[i] = 0
            apIdxR[i] = 0
        }
    }

    fun processSendToMaster(
        sendStereo: FloatArray,
        masterOutStereo: FloatArray,
        frameCount: Int,
        enabled: Boolean,
        roomSize: Float,
        damping: Float,
        mix: Float
    ) {
        if (!enabled || mix <= 0.001f) return
        val feedback = (0.68f + roomSize.coerceIn(0.05f, 0.96f) * 0.27f).coerceIn(0.5f, 0.94f)
        val damp1 = damping.coerceIn(0.05f, 0.95f) * 0.45f
        val damp2 = 1f - damp1
        val wetMix = mix.coerceIn(0f, 1f) * 0.34f
        val len = frameCount * 2

        var i = 0
        while (i < len) {
            val monoIn = (sendStereo[i] + sendStereo[i + 1]) * 0.5f * 0.45f
            var outL = 0f
            var outR = 0f

            for (c in 0 until 4) {
                val bL = combL[c]
                val pL = combIdxL[c]
                val yL = bL[pL]
                val fl = yL * damp2 + combFiltL[c] * damp1
                combFiltL[c] = FastDspMath.sanitize(fl)
                bL[pL] = FastDspMath.sanitize(monoIn + fl * feedback)
                combIdxL[c] = if (pL + 1 >= bL.size) 0 else pL + 1
                outL += yL

                val bR = combR[c]
                val pR = combIdxR[c]
                val yR = bR[pR]
                val fr = yR * damp2 + combFiltR[c] * damp1
                combFiltR[c] = FastDspMath.sanitize(fr)
                bR[pR] = FastDspMath.sanitize(monoIn + fr * feedback)
                combIdxR[c] = if (pR + 1 >= bR.size) 0 else pR + 1
                outR += yR
            }

            for (a in 0 until 2) {
                val aL = apL[a]
                val pL = apIdxL[a]
                val bufOutL = aL[pL]
                aL[pL] = FastDspMath.sanitize(outL + bufOutL * 0.5f)
                outL = bufOutL - outL * 0.5f
                apIdxL[a] = if (pL + 1 >= aL.size) 0 else pL + 1

                val aR = apR[a]
                val pR = apIdxR[a]
                val bufOutR = aR[pR]
                aR[pR] = FastDspMath.sanitize(outR + bufOutR * 0.5f)
                outR = bufOutR - outR * 0.5f
                apIdxR[a] = if (pR + 1 >= aR.size) 0 else pR + 1
            }

            masterOutStereo[i] += outL * wetMix
            masterOutStereo[i + 1] += outR * wetMix
            i += 2
        }
    }
}
