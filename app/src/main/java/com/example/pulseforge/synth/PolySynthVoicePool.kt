package com.example.pulseforge.synth

import kotlin.math.sin

/**
 * Pool de voix polyphoniques 3 oscillateurs PolyBLEP avec filtre SVF résonant et ADSR.
 * Zéro allocation dans la boucle de rendu audio.
 */
class PolySynthVoicePool(
    val maxVoices: Int = 16,
    private var sampleRate: Float = 48000f
) {
    private val active = BooleanArray(maxVoices)
    private val midiNote = IntArray(maxVoices)
    private val ageSamples = IntArray(maxVoices)

    private val phase1 = FloatArray(maxVoices)
    private val phase2 = FloatArray(maxVoices)
    private val phase3 = FloatArray(maxVoices)

    private val gainL = FloatArray(maxVoices)
    private val gainR = FloatArray(maxVoices)

    // ADSR Envelopes (0 = idle, 1 = attack, 2 = decay, 3 = sustain, 4 = release, 5 = dead)
    private val envState = IntArray(maxVoices)
    private val envLevel = FloatArray(maxVoices)
    private val attackRate = FloatArray(maxVoices)
    private val decayRate = FloatArray(maxVoices)
    private val sustainLevel = FloatArray(maxVoices)
    private val releaseRate = FloatArray(maxVoices)

    // SVF Filter state
    private val svfLow = FloatArray(maxVoices)
    private val svfBand = FloatArray(maxVoices)
    private var invSampleRate: Float = 1f / sampleRate

    init {
        setSampleRate(sampleRate)
    }

    fun setSampleRate(sr: Float) {
        sampleRate = sr.coerceAtLeast(8000f)
        invSampleRate = 1f / sampleRate
    }

    fun noteOn(note: Int, velocity: Float, channelVolume: Float, pan: Float, params: SynthParams) {
        val slot = allocateSlot()
        active[slot] = true
        midiNote[slot] = note
        ageSamples[slot] = 0
        envState[slot] = 1 // Attack
        envLevel[slot] = 0f

        val freq = PolyBlep.midiToFreq(note)
        phase1[slot] = 0f
        phase2[slot] = 0f
        phase3[slot] = 0f

        val totalGain = velocity.coerceIn(0.05f, 1.0f) * channelVolume.coerceIn(0f, 1.25f) * 0.45f
        gainL[slot] = totalGain * FastDspMath.panLeft(pan)
        gainR[slot] = totalGain * FastDspMath.panRight(pan)

        attackRate[slot] = 1f / (params.attackSec.coerceAtLeast(0.001f) * sampleRate)
        decayRate[slot] = 1f / (params.decaySec.coerceAtLeast(0.01f) * sampleRate)
        sustainLevel[slot] = params.sustain.coerceIn(0f, 1f)
        releaseRate[slot] = 1f / (params.releaseSec.coerceAtLeast(0.01f) * sampleRate)

        svfLow[slot] = 0f
        svfBand[slot] = 0f
    }

    fun noteOff(note: Int) {
        for (i in 0 until maxVoices) {
            if (active[i] && midiNote[i] == note && envState[i] < 4) {
                envState[i] = 4 // Release
            }
        }
    }

    fun allNotesOff() {
        for (i in 0 until maxVoices) {
            if (active[i] && envState[i] < 4) {
                envState[i] = 4
            }
        }
    }

    fun resetAll() {
        for (i in 0 until maxVoices) {
            active[i] = false
            envState[i] = 0
            envLevel[i] = 0f
            svfLow[i] = 0f
            svfBand[i] = 0f
            ageSamples[i] = 0
        }
    }

    fun activeVoiceCount(): Int {
        var count = 0
        for (i in 0 until maxVoices) {
            if (active[i]) count++
        }
        return count
    }

    private fun allocateSlot(): Int {
        var oldest = 0
        var maxAge = -1
        for (i in 0 until maxVoices) {
            if (!active[i]) return i
            if (ageSamples[i] > maxAge) {
                maxAge = ageSamples[i]
                oldest = i
            }
        }
        return oldest
    }

    fun renderAdditive(
        outBuffer: FloatArray,
        startFrame: Int,
        frameCount: Int,
        params: SynthParams
    ) {
        val twoPi = FastDspMath.TWO_PI
        val freqCutoff = params.cutoffHz.coerceIn(80f, 18000f)
        val f = (2.0 * sin(kotlin.math.PI * freqCutoff / sampleRate)).toFloat().coerceIn(0.01f, 0.95f)
        val q = (1.0f - params.resonance.coerceIn(0.05f, 0.9f)).coerceIn(0.1f, 0.99f)

        val endFrame = startFrame + frameCount

        for (v in 0 until maxVoices) {
            if (!active[v]) continue
            val vGainL = gainL[v]
            val vGainR = gainR[v]
            val freq = PolyBlep.midiToFreq(midiNote[v])
            val dt = freq * invSampleRate

            var p1 = phase1[v]
            var p2 = phase2[v]
            var p3 = phase3[v]
            var env = envLevel[v]
            var state = envState[v]
            var low = svfLow[v]
            var band = svfBand[v]
            var age = ageSamples[v]

            val aRate = attackRate[v]
            val dRate = decayRate[v]
            val sust = sustainLevel[v]
            val rRate = releaseRate[v]

            var frame = startFrame
            while (frame < endFrame) {
                // ADSR Envelope calculation
                when (state) {
                    1 -> { // Attack
                        env += aRate
                        if (env >= 1.0f) {
                            env = 1.0f
                            state = 2 // Decay
                        }
                    }
                    2 -> { // Decay
                        env -= dRate
                        if (env <= sust) {
                            env = sust
                            state = 3 // Sustain
                        }
                    }
                    3 -> { // Sustain
                        env = sust
                    }
                    4 -> { // Release
                        env -= rRate
                        if (env <= 0.0001f) {
                            env = 0f
                            state = 5 // Dead
                            break
                        }
                    }
                }

                // Oscillator 1
                p1 += dt
                if (p1 >= 1f) p1 -= 1f
                val osc1 = when (params.osc1Wave.lowercase()) {
                    "sine" -> sin(twoPi * p1)
                    "triangle" -> if (p1 < 0.5f) -1f + 4f * p1 else 3f - 4f * p1
                    "square" -> (if (p1 < 0.5f) 1f else -1f) + PolyBlep.polyBlep(p1, dt) - PolyBlep.polyBlep((p1 + 0.5f) % 1f, dt)
                    else -> 2f * p1 - 1f - PolyBlep.polyBlep(p1, dt) // saw
                }

                // Oscillator 2
                p2 += dt * 1.0015f // subtle detune
                if (p2 >= 1f) p2 -= 1f
                val osc2 = when (params.osc2Wave.lowercase()) {
                    "sine" -> sin(twoPi * p2)
                    "triangle" -> if (p2 < 0.5f) -1f + 4f * p2 else 3f - 4f * p2
                    "saw" -> 2f * p2 - 1f - PolyBlep.polyBlep(p2, dt)
                    else -> (if (p2 < 0.5f) 1f else -1f) + PolyBlep.polyBlep(p2, dt) - PolyBlep.polyBlep((p2 + 0.5f) % 1f, dt)
                }

                // Oscillator 3 (sub-octave harmonic layer)
                val dt3 = dt * 0.5f
                p3 += dt3
                if (p3 >= 1f) p3 -= 1f
                val osc3 = when (params.osc3Wave.lowercase()) {
                    "triangle" -> if (p3 < 0.5f) -1f + 4f * p3 else 3f - 4f * p3
                    "saw" -> 2f * p3 - 1f - PolyBlep.polyBlep(p3, dt3)
                    "square" -> (if (p3 < 0.5f) 1f else -1f) + PolyBlep.polyBlep(p3, dt3) - PolyBlep.polyBlep((p3 + 0.5f) % 1f, dt3)
                    else -> sin(twoPi * p3)
                }

                val rawMix = (osc1 * 0.48f + osc2 * 0.30f + osc3 * 0.22f)

                // SVF Lowpass Filter
                val lowTmp = low + f * band
                val high = rawMix - lowTmp - q * band
                band += f * high
                low = lowTmp

                val filtered = FastDspMath.tanhApprox(low * env * 1.4f)

                val outIdx = frame * 2
                outBuffer[outIdx] += filtered * vGainL
                outBuffer[outIdx + 1] += filtered * vGainR

                age++
                frame++
            }

            if (state == 5) {
                active[v] = false
            } else {
                phase1[v] = p1
                phase2[v] = p2
                phase3[v] = p3
                envLevel[v] = env
                envState[v] = state
                svfLow[v] = low
                svfBand[v] = band
                ageSamples[v] = age
            }
        }
    }
}
