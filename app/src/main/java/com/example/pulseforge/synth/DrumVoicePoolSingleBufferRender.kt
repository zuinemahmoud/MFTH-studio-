package com.example.pulseforge.synth

import kotlin.math.sin

/**
 * Single-buffer legacy renderer extension extracted from [DrumVoicePool]
 * keeping zero-allocation primitive loops.
 */
internal fun DrumVoicePool.renderAdditiveSingleBuffer(
    outBuffer: FloatArray,
    startFrame: Int,
    frameCount: Int,
    channelMutedFlags: BooleanArray?,
    channelCount: Int,
    targetChannelFilter: Int = -99
) {
    val twoPi = FastDspMath.TWO_PI
    val invSr = invSampleRate
    val endFrame = startFrame + frameCount
    var activeCount = 0

    for (v in 0 until maxVoices) {
        if (!active[v]) continue
        val ch = channelIdx[v]
        if (targetChannelFilter != -99) {
            val match = if (targetChannelFilter == -1) (ch < 0 || ch >= channelCount) else (ch == targetChannelFilter)
            if (!match) {
                activeCount++
                continue
            }
        }
        val muted = channelMutedFlags != null && ch in 0 until channelCount && channelMutedFlags[ch]
        val vGainL = if (muted) 0f else gainL[v]
        val vGainR = if (muted) 0f else gainR[v]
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

            val outIdx = frame * 2
            outBuffer[outIdx] += sampleL * vGainL
            outBuffer[outIdx + 1] += sampleR * vGainR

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
}
