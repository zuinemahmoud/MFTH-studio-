package com.example.pulseforge.synth

import com.example.pulseforge.model.DrumType
import kotlin.math.pow
import kotlin.math.sin

/**
 * Pre-allocated 64-voice pure Kotlin drum synthesizer pool.
 * Implements the "Modern Hybrid Kit" (punchy kick, crisp snare, stereo clap,
 * 808 closed/open hats with mutual choke, woody rimshot, and metronome click).
 *
 * ZERO allocations occur inside [trigger], [renderSample], or [chokeType].
 */
class DrumVoicePool(
    val maxVoices: Int = 32,
    private var sampleRate: Float = 48000f
) {
    // Structure-of-Arrays (SoA) layout for cache friendliness and zero object indirection
    internal val active = BooleanArray(maxVoices)
    internal val typeOrd = IntArray(maxVoices)
    internal val ageSamples = IntArray(maxVoices)
    internal val channelIdx = IntArray(maxVoices)

    internal val gainL = FloatArray(maxVoices)
    internal val gainR = FloatArray(maxVoices)
    internal val velocity = FloatArray(maxVoices)
    internal val pitchScale = FloatArray(maxVoices)

    // Primary oscillators & phases
    internal val phase1 = FloatArray(maxVoices)
    internal val phase2 = FloatArray(maxVoices)
    internal val phase3 = FloatArray(maxVoices)
    internal val phase4 = FloatArray(maxVoices)
    internal val phase5 = FloatArray(maxVoices)
    internal val phase6 = FloatArray(maxVoices)

    // Envelopes
    internal val ampEnv = FloatArray(maxVoices)
    internal val ampEnv2 = FloatArray(maxVoices)
    internal val pitchEnv = FloatArray(maxVoices)
    internal val clickEnv = FloatArray(maxVoices)
    internal val ampDecay = FloatArray(maxVoices)
    internal val ampDecay2 = FloatArray(maxVoices)
    internal val pitchDecay = FloatArray(maxVoices)
    internal val clickDecay = FloatArray(maxVoices)
    internal val chokeRelease = FloatArray(maxVoices)
    internal val choking = BooleanArray(maxVoices)

    // Filters (one-pole HP / simple SVF LP-BP)
    internal val hpInPrev = FloatArray(maxVoices)
    internal val hpOutPrev = FloatArray(maxVoices)
    internal val svfLow = FloatArray(maxVoices)
    internal val svfBand = FloatArray(maxVoices)
    internal val svfLowR = FloatArray(maxVoices)
    internal val svfBandR = FloatArray(maxVoices)
    internal val filterF = FloatArray(maxVoices)
    internal val filterQ = FloatArray(maxVoices)

    // Per-voice noise PRNG state
    internal val noiseSeed = IntArray(maxVoices)
    internal val noiseSeedR = IntArray(maxVoices)
    private var globalSeedCounter = 0x1A2B3C4D

    // Clap multi-burst timing
    internal val burstCounter = IntArray(maxVoices)
    internal val burstStage = IntArray(maxVoices)

    // Output accumulator written by renderInto()
    var lastActiveVoices: Int = 0
        internal set

    // Cached 808 inharmonic metallic square frequencies
    internal val hatFreq1 = 205.3f
    internal val hatFreq2 = 304.4f
    internal val hatFreq3 = 369.6f
    internal val hatFreq4 = 522.7f
    internal val hatFreq5 = 540.0f
    internal val hatFreq6 = 800.0f

    // Track per-channel constants
    internal var invSampleRate: Float = 1f / sampleRate

    internal val typeKick = DrumType.KICK.ordinal
    internal val typeSnare = DrumType.SNARE.ordinal
    internal val typeClap = DrumType.CLAP.ordinal
    internal val typeClosedHat = DrumType.CLOSED_HAT.ordinal
    internal val typeOpenHat = DrumType.OPEN_HAT.ordinal
    internal val typeRim = DrumType.RIM.ordinal
    internal val typeMetronome = DrumType.METRONOME.ordinal

    // Cached decay multipliers recomputed when sampleRate changes
    private var kickAmpDec = 0f
    private var kickPitchDec = 0f
    private var kickClickDec = 0f
    private var snareBodyDec = 0f
    private var snareNoiseDec = 0f
    private var clapTailDec = 0f
    private var clapBurstDec = 0f
    private var cHatDec = 0f
    private var oHatDec = 0f
    private var rimBodyDec = 0f
    private var rimClickDec = 0f
    private var metroDec = 0f
    internal var chokeDec = 0f
    internal var clapBurstInterval = 528

    init {
        setSampleRate(sampleRate)
    }

    fun setSampleRate(newSampleRate: Float) {
        sampleRate = newSampleRate.coerceAtLeast(8000f)
        invSampleRate = 1f / sampleRate
        kickAmpDec = FastDspMath.expDecayPerSample(0.24f, sampleRate)
        kickPitchDec = FastDspMath.expDecayPerSample(0.032f, sampleRate)
        kickClickDec = FastDspMath.expDecayPerSample(0.0028f, sampleRate)
        snareBodyDec = FastDspMath.expDecayPerSample(0.068f, sampleRate)
        snareNoiseDec = FastDspMath.expDecayPerSample(0.145f, sampleRate)
        clapTailDec = FastDspMath.expDecayPerSample(0.165f, sampleRate)
        clapBurstDec = FastDspMath.expDecayPerSample(0.011f, sampleRate)
        cHatDec = FastDspMath.expDecayPerSample(0.042f, sampleRate)
        oHatDec = FastDspMath.expDecayPerSample(0.32f, sampleRate)
        rimBodyDec = FastDspMath.expDecayPerSample(0.022f, sampleRate)
        rimClickDec = FastDspMath.expDecayPerSample(0.003f, sampleRate)
        metroDec = FastDspMath.expDecayPerSample(0.024f, sampleRate)
        chokeDec = FastDspMath.expDecayPerSample(0.006f, sampleRate)
        clapBurstInterval = (sampleRate * 0.011f).toInt().coerceAtLeast(64)
    }

    fun resetAll() {
        for (i in 0 until maxVoices) {
            active[i] = false
            choking[i] = false
            ampEnv[i] = 0f
            ampEnv2[i] = 0f
        }
        lastActiveVoices = 0
    }

    fun trigger(
        drumTypeOrdinal: Int,
        vel: Float,
        channelVolume: Float,
        pan: Float,
        channelIndex: Int = -1,
        accent: Boolean = false,
        pitchSemitones: Float = 0f,
        decayScale: Float = 1.0f
    ) {
        val clampedVel = vel.coerceIn(0.05f, 1.0f)
        val totalGain = clampedVel * channelVolume.coerceIn(0f, 1.25f)
        if (totalGain <= 0.0005f) return

        // Closed hat chokes any active open hat cleanly (zero pop)
        if (drumTypeOrdinal == typeClosedHat) {
            chokeType(typeOpenHat)
        }

        val slot = allocateVoiceSlot(drumTypeOrdinal)
        active[slot] = true
        choking[slot] = false
        typeOrd[slot] = drumTypeOrdinal
        ageSamples[slot] = 0
        channelIdx[slot] = channelIndex
        velocity[slot] = clampedVel
        gainL[slot] = totalGain * FastDspMath.panLeft(pan)
        gainR[slot] = totalGain * FastDspMath.panRight(pan)
        val pMul = if (accent) 1.5f else 2f.pow(pitchSemitones.coerceIn(-12f, 12f) / 12f)
        pitchScale[slot] = pMul
        val dScale = decayScale.coerceIn(0.35f, 2.5f)
        val unitDecay = dScale in 0.99f..1.01f

        phase1[slot] = 0f
        phase2[slot] = 0f
        phase3[slot] = 0f
        phase4[slot] = 0f
        phase5[slot] = 0f
        phase6[slot] = 0f
        hpInPrev[slot] = 0f
        hpOutPrev[slot] = 0f
        svfLow[slot] = 0f
        svfBand[slot] = 0f
        svfLowR[slot] = 0f
        svfBandR[slot] = 0f

        globalSeedCounter = FastDspMath.nextSeed(globalSeedCounter)
        noiseSeed[slot] = globalSeedCounter
        globalSeedCounter = FastDspMath.nextSeed(globalSeedCounter)
        noiseSeedR[slot] = globalSeedCounter

        when (drumTypeOrdinal) {
            typeKick -> {
                ampEnv[slot] = 1.0f
                ampEnv2[slot] = 0.35f
                pitchEnv[slot] = 1.0f
                clickEnv[slot] = 0.55f + 0.45f * clampedVel
                ampDecay[slot] = if (unitDecay) kickAmpDec else FastDspMath.expDecayPerSample(0.24f * dScale, sampleRate)
                ampDecay2[slot] = FastDspMath.expDecayPerSample(0.085f * dScale, sampleRate)
                pitchDecay[slot] = kickPitchDec
                clickDecay[slot] = kickClickDec
            }
            typeSnare -> {
                ampEnv[slot] = 1.0f
                ampEnv2[slot] = 1.0f
                pitchEnv[slot] = 1.0f
                clickEnv[slot] = 1.0f
                ampDecay[slot] = if (unitDecay) snareBodyDec else FastDspMath.expDecayPerSample(0.068f * dScale, sampleRate)
                ampDecay2[slot] = if (unitDecay) snareNoiseDec else FastDspMath.expDecayPerSample(0.145f * dScale, sampleRate)
                pitchDecay[slot] = FastDspMath.expDecayPerSample(0.018f, sampleRate)
                clickDecay[slot] = FastDspMath.expDecayPerSample(0.004f, sampleRate)
                filterF[slot] = (2.0 * kotlin.math.sin(kotlin.math.PI * ((2400.0 + 1800.0 * clampedVel) * pMul) / sampleRate)).toFloat().coerceIn(0.05f, 0.95f)
                filterQ[slot] = 0.65f
            }
            typeClap -> {
                ampEnv[slot] = 0.95f
                ampEnv2[slot] = 0.72f
                burstCounter[slot] = 0
                burstStage[slot] = 0
                ampDecay[slot] = if (unitDecay) clapBurstDec else FastDspMath.expDecayPerSample(0.011f * dScale, sampleRate)
                ampDecay2[slot] = if (unitDecay) clapTailDec else FastDspMath.expDecayPerSample(0.165f * dScale, sampleRate)
                filterF[slot] = (2.0 * kotlin.math.sin(kotlin.math.PI * (1350.0 * pMul) / sampleRate)).toFloat().coerceIn(0.05f, 0.85f)
                filterQ[slot] = 0.42f
            }
            typeClosedHat -> {
                ampEnv[slot] = 1.0f
                ampDecay[slot] = if (unitDecay) cHatDec else FastDspMath.expDecayPerSample(0.042f * dScale, sampleRate)
                filterF[slot] = (2.0 * kotlin.math.sin(kotlin.math.PI * (7600.0 * pMul) / sampleRate)).toFloat().coerceIn(0.1f, 1.15f)
                filterQ[slot] = 0.72f
            }
            typeOpenHat -> {
                ampEnv[slot] = 1.0f
                ampDecay[slot] = if (unitDecay) oHatDec else FastDspMath.expDecayPerSample(0.32f * dScale, sampleRate)
                filterF[slot] = (2.0 * kotlin.math.sin(kotlin.math.PI * (6800.0 * pMul) / sampleRate)).toFloat().coerceIn(0.1f, 1.15f)
                filterQ[slot] = 0.68f
                chokeRelease[slot] = chokeDec
            }
            typeRim -> {
                ampEnv[slot] = 1.0f
                ampEnv2[slot] = 1.0f
                clickEnv[slot] = 1.0f
                ampDecay[slot] = if (unitDecay) rimBodyDec else FastDspMath.expDecayPerSample(0.022f * dScale, sampleRate)
                ampDecay2[slot] = FastDspMath.expDecayPerSample(0.008f * dScale, sampleRate)
                clickDecay[slot] = rimClickDec
                filterF[slot] = (2.0 * kotlin.math.sin(kotlin.math.PI * (1950.0 * pMul) / sampleRate)).toFloat().coerceIn(0.05f, 0.9f)
                filterQ[slot] = 0.25f
            }
            typeMetronome -> {
                ampEnv[slot] = if (accent) 0.9f else 0.58f
                ampDecay[slot] = metroDec
            }
            else -> {
                ampEnv[slot] = 1.0f
                ampDecay[slot] = if (unitDecay) kickAmpDec else FastDspMath.expDecayPerSample(0.24f * dScale, sampleRate)
            }
        }
    }

    private fun chokeType(targetOrdinal: Int) {
        for (i in 0 until maxVoices) {
            if (active[i] && typeOrd[i] == targetOrdinal) {
                choking[i] = true
            }
        }
    }

    private fun allocateVoiceSlot(incomingType: Int): Int {
        var bestSlot = 0
        var lowestScore = Float.MAX_VALUE
        for (i in 0 until maxVoices) {
            if (!active[i]) return i
            // Protect kicks slightly longer when stealing voices
            val weight = if (typeOrd[i] == typeKick && incomingType != typeKick) 2.5f else 1.0f
            val envLevel = (ampEnv[i] + ampEnv2[i]) * weight
            // Prefer stealing quieter, older voices
            val score = envLevel - ageSamples[i] * 0.000002f
            if (score < lowestScore) {
                lowestScore = score
                bestSlot = i
            }
        }
        return bestSlot
    }

    /**
     * Renders [frameCount] stereo interleaved frames into [outBuffer],
     * starting at frame offset [startFrame]. Additive into cleared buffer.
     *
     * @param targetChannelFilter `-99` renders all voices (default), `-1` renders unassigned/metronome,
     *                            `>= 0` renders only voices belonging to that channel index.
     */
    /**
     * Single-pass voice renderer routing every active voice directly to its channel buffer
     * (or [metroBuf] when unassigned/metronome). Also marks [channelActiveFlags] for downstream
     * silence bypass inside MixerRuntime.
     */
    fun renderAdditiveAllChannels(
        channelBufs: Array<FloatArray>,
        metroBuf: FloatArray,
        channelActiveFlags: BooleanArray,
        startFrame: Int,
        frameCount: Int,
        channelMutedFlags: BooleanArray?,
        channelCount: Int
    ): Boolean {
        val twoPi = FastDspMath.TWO_PI
        val invSr = invSampleRate
        val endFrame = startFrame + frameCount
        val maxCh = channelBufs.size
        var activeCount = 0
        var anyMetro = false

        for (v in 0 until maxVoices) {
            if (!active[v]) continue
            val ch = channelIdx[v]
            val isMetro = ch < 0 || ch >= channelCount || ch >= maxCh
            val outBuffer = if (isMetro) metroBuf else channelBufs[ch]
            val muted = !isMetro && channelMutedFlags != null && channelMutedFlags[ch]
            val vGainL = if (muted) 0f else gainL[v]
            val vGainR = if (muted) 0f else gainR[v]
            if (!muted) {
                if (isMetro) anyMetro = true else channelActiveFlags[ch] = true
            }
            val type = typeOrd[v]

            var p1 = phase1[v]; var p2 = phase2[v]; var p3 = phase3[v]
            var p4 = phase4[v]; var p5 = phase5[v]; var p6 = phase6[v]
            var env = ampEnv[v]; var env2 = ampEnv2[v]
            var pEnv = pitchEnv[v]; var cEnv = clickEnv[v]
            val dec1 = if (choking[v]) chokeDec else ampDecay[v]
            val dec2 = ampDecay2[v]; val pDec = pitchDecay[v]; val cDec = clickDecay[v]
            var hpIn = hpInPrev[v]; var hpOut = hpOutPrev[v]
            var lowL = svfLow[v]; var bandL = svfBand[v]
            var lowR = svfLowR[v]; var bandR = svfBandR[v]
            val f = filterF[v]; val q = filterQ[v]
            var sL = noiseSeed[v]; var sR = noiseSeedR[v]
            var bCnt = burstCounter[v]; var bStg = burstStage[v]
            val vel = velocity[v]; val pScale = pitchScale[v]; var age = ageSamples[v]

            var frame = startFrame
            while (frame < endFrame) {
                var sampleL = 0f
                var sampleR = 0f

                when (type) {
                    typeKick -> {
                        val freq = (44f + 138f * pEnv * pEnv) * pScale
                        p1 += twoPi * freq * invSr
                        if (p1 > twoPi) p1 -= twoPi
                        val body = sin(p1) * env
                        val sub = FastDspMath.tanhApprox((body * 1.45f) + sin(p1 * 2f) * env2 * 0.16f)
                        sL = FastDspMath.nextSeed(sL)
                        val click = (sin(p1 * 4.5f) * 0.45f + FastDspMath.seedToNoise(sL) * 0.35f) * cEnv
                        val mono = (sub * 0.92f + click * 0.32f)
                        sampleL = mono; sampleR = mono
                        pEnv *= pDec; env *= dec1; env2 *= dec2; cEnv *= cDec
                    }
                    typeSnare -> {
                        val freqA = (184f + 62f * pEnv) * pScale
                        val freqB = (332f + 95f * pEnv) * pScale
                        p1 += twoPi * freqA * invSr; p2 += twoPi * freqB * invSr
                        if (p1 > twoPi) p1 -= twoPi; if (p2 > twoPi) p2 -= twoPi
                        val body = (sin(p1) * 0.65f + sin(p2) * 0.35f) * env
                        sL = FastDspMath.nextSeed(sL)
                        val n = FastDspMath.seedToNoise(sL)
                        val hp = 0.86f * (hpOut + n - hpIn)
                        hpIn = n; hpOut = hp
                        val lowTmp = lowL + f * bandL
                        val highTmp = hp - lowTmp - q * bandL
                        bandL += f * highTmp; lowL = lowTmp
                        val snap = (bandL * 0.55f + hp * 0.45f) * env2
                        val mono = FastDspMath.tanhApprox((body * 0.62f + snap * (0.75f + 0.35f * vel)) * 1.15f)
                        sampleL = mono; sampleR = mono
                        env *= dec1; env2 *= dec2; pEnv *= pDec
                    }
                    typeClap -> {
                        bCnt++
                        if (bStg < 3 && bCnt >= clapBurstInterval) {
                            bCnt = 0; bStg++; env = 0.85f + 0.08f * bStg
                        }
                        sL = FastDspMath.nextSeed(sL); sR = FastDspMath.nextSeed(sR)
                        val nL = FastDspMath.seedToNoise(sL); val nR = FastDspMath.seedToNoise(sR)
                        val highL = nL - lowL - q * bandL
                        bandL += f * highL; lowL += f * bandL
                        val highR = nR - lowR - q * bandR
                        bandR += f * highR; lowR += f * bandR
                        val tailEnv = if (bStg >= 3) env2 else env2 * 0.25f
                        val gainEnv = env * 0.85f + tailEnv * 0.72f
                        sampleL = FastDspMath.tanhApprox(bandL * gainEnv * 1.4f)
                        sampleR = FastDspMath.tanhApprox(bandR * gainEnv * 1.4f)
                        env *= dec1
                        if (bStg >= 3) env2 *= dec2
                    }
                    typeClosedHat, typeOpenHat -> {
                        val invSrP = invSr * pScale
                        p1 += hatFreq1 * invSrP; if (p1 >= 1f) p1 -= 1f
                        p2 += hatFreq2 * invSrP; if (p2 >= 1f) p2 -= 1f
                        p3 += hatFreq3 * invSrP; if (p3 >= 1f) p3 -= 1f
                        p4 += hatFreq4 * invSrP; if (p4 >= 1f) p4 -= 1f
                        p5 += hatFreq5 * invSrP; if (p5 >= 1f) p5 -= 1f
                        p6 += hatFreq6 * invSrP; if (p6 >= 1f) p6 -= 1f
                        var osc = 0f
                        osc += if (p1 < 0.5f) 1f else -1f
                        osc += if (p2 < 0.5f) 1f else -1f
                        osc += if (p3 < 0.5f) 1f else -1f
                        osc += if (p4 < 0.5f) 1f else -1f
                        osc += if (p5 < 0.5f) 1f else -1f
                        osc += if (p6 < 0.5f) 1f else -1f
                        osc *= (1f / 6f)
                        sL = FastDspMath.nextSeed(sL)
                        val metal = osc * 0.72f + FastDspMath.seedToNoise(sL) * 0.28f
                        val hp = 0.91f * (hpOut + metal - hpIn)
                        hpIn = metal; hpOut = hp
                        val bpHigh = hp - lowL - q * bandL
                        bandL += f * bpHigh; lowL += f * bandL
                        val out = (bpHigh * 0.65f + bandL * 0.45f) * env * 0.85f
                        sampleL = out
                        sampleR = if (type == typeOpenHat) out * 0.96f else out
                        env *= dec1
                    }
                    typeRim -> {
                        p1 += twoPi * (485f * pScale) * invSr; p2 += twoPi * (1690f * pScale) * invSr
                        if (p1 > twoPi) p1 -= twoPi; if (p2 > twoPi) p2 -= twoPi
                        val wood = (sin(p1) * 0.62f + sin(p2) * 0.48f) * env
                        sL = FastDspMath.nextSeed(sL)
                        val click = FastDspMath.seedToNoise(sL) * cEnv * 0.35f
                        val mono = FastDspMath.tanhApprox((wood + click) * 1.2f)
                        sampleL = mono; sampleR = mono
                        env *= dec1; cEnv *= cDec
                    }
                    typeMetronome -> {
                        p1 += twoPi * (980f * pScale) * invSr
                        if (p1 > twoPi) p1 -= twoPi
                        val tick = sin(p1) * env * 0.45f
                        sampleL = tick; sampleR = tick
                        env *= dec1
                    }
                }

                if (!muted) {
                    val outIdx = frame * 2
                    outBuffer[outIdx] += sampleL * vGainL
                    outBuffer[outIdx + 1] += sampleR * vGainR
                }

                age++
                frame++

                val maxEnv = if (env > env2) env else env2
                if (maxEnv < 0.0004f && cEnv < 0.0004f && !(type == typeClap && bStg < 3)) {
                    active[v] = false
                    choking[v] = false
                    break
                }
            }

            if (active[v]) {
                activeCount++
                phase1[v] = p1; phase2[v] = p2; phase3[v] = p3
                phase4[v] = p4; phase5[v] = p5; phase6[v] = p6
                ampEnv[v] = env; ampEnv2[v] = env2; pitchEnv[v] = pEnv; clickEnv[v] = cEnv
                hpInPrev[v] = hpIn; hpOutPrev[v] = hpOut
                svfLow[v] = lowL; svfBand[v] = bandL; svfLowR[v] = lowR; svfBandR[v] = bandR
                noiseSeed[v] = sL; noiseSeedR[v] = sR
                burstCounter[v] = bCnt; burstStage[v] = bStg
                ageSamples[v] = age
            }
        }
        lastActiveVoices = activeCount
        return anyMetro
    }

    fun renderAdditive(
        outBuffer: FloatArray,
        startFrame: Int,
        frameCount: Int,
        channelMutedFlags: BooleanArray?,
        channelCount: Int,
        targetChannelFilter: Int = -99
    ) = renderAdditiveSingleBuffer(
        outBuffer = outBuffer,
        startFrame = startFrame,
        frameCount = frameCount,
        channelMutedFlags = channelMutedFlags,
        channelCount = channelCount,
        targetChannelFilter = targetChannelFilter
    )
}
