package com.example.pulseforge.audio

import com.example.pulseforge.sequencer.CompiledAutomation
import com.example.pulseforge.sequencer.PatternSnapshot
import com.example.pulseforge.synth.BiquadEq3Band
import com.example.pulseforge.synth.ChannelFilter
import com.example.pulseforge.synth.FastDspMath
import com.example.pulseforge.synth.FreeverbLite
import com.example.pulseforge.synth.MixerMath
import com.example.pulseforge.synth.SoftSaturator
import com.example.pulseforge.synth.StereoCompressor
import com.example.pulseforge.synth.TempoSyncedDelay
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Pre-allocated zero-allocation mixer & FX DSP bank owned exclusively by one audio thread
 * (or one offline render pass).
 */
class MixerRuntime(
    val sampleRate: Float = 48000f,
    val maxBlockFrames: Int = 512,
    val maxChannels: Int = MAX_MIX_CHANNELS
) {
    val channelBufs: Array<FloatArray> = Array(maxChannels) { FloatArray(maxBlockFrames * 2) }
    val metroBuf: FloatArray = FloatArray(maxBlockFrames * 2)
    val delaySendBuf: FloatArray = FloatArray(maxBlockFrames * 2)
    val reverbSendBuf: FloatArray = FloatArray(maxBlockFrames * 2)

    val eqs: Array<BiquadEq3Band> = Array(maxChannels) { BiquadEq3Band(sampleRate) }
    val filters: Array<ChannelFilter> = Array(maxChannels) { ChannelFilter(sampleRate) }
    val comps: Array<StereoCompressor> = Array(maxChannels) { StereoCompressor(sampleRate) }

    val masterFilter = ChannelFilter(sampleRate)
    val masterComp = StereoCompressor(sampleRate)
    val masterDelay = TempoSyncedDelay(sampleRate)
    val masterReverb = FreeverbLite(sampleRate)

    // Real-time sidechain detector envelopes & UI metering (written by audio thread)
    val channelActive = BooleanArray(maxChannels)
    val sidechainEnvs = FloatArray(maxChannels)
    val channelPeakDecay = FloatArray(maxChannels)
    val channelRms = FloatArray(maxChannels)
    val channelGrDb = FloatArray(maxChannels)
    var masterGrDb: Float = 0f

    // Send FX tail countdowns (in frames) so Delay/Reverb are fully bypassed when idle
    private var delayTailFramesLeft = 0
    private var reverbTailFramesLeft = 0
    private var lastAnyMasterEnergy = false
    private val maxDelayTailFrames = (sampleRate * 2.8f).toInt()
    private val maxReverbTailFrames = (sampleRate * 2.4f).toInt()

    // Reusable per-block automation override scratch arrays (zero allocation)
    private val autoChVolNorm = FloatArray(maxChannels)
    private val autoChPanNorm = FloatArray(maxChannels)
    private val autoChCutoffNorm = FloatArray(maxChannels)
    private val autoChEqLowNorm = FloatArray(maxChannels)
    private val autoChEqMidNorm = FloatArray(maxChannels)
    private val autoChEqHighNorm = FloatArray(maxChannels)
    private val autoChSatNorm = FloatArray(maxChannels)
    private val autoChSendDelayNorm = FloatArray(maxChannels)
    private val autoChSendReverbNorm = FloatArray(maxChannels)
    private var autoMasterCutoffNorm = Float.NaN
    private var autoMasterDelayMixNorm = Float.NaN
    private var autoMasterReverbMixNorm = Float.NaN
    private var autoMasterSatNorm = Float.NaN
    var autoBpmOverride: Float = Float.NaN
        private set

    fun reset() {
        for (c in 0 until maxChannels) {
            eqs[c].reset()
            filters[c].reset()
            comps[c].reset()
            channelActive[c] = false
            sidechainEnvs[c] = 0f
            channelPeakDecay[c] = 0f
            channelRms[c] = 0f
            channelGrDb[c] = 0f
        }
        masterFilter.reset()
        masterComp.reset()
        masterDelay.reset()
        masterReverb.reset()
        delayTailFramesLeft = 0
        reverbTailFramesLeft = 0
        lastAnyMasterEnergy = false
        masterGrDb = 0f
    }

    fun clearBlockBuffers(frameCount: Int, channelCount: Int) {
        val len = frameCount * 2
        val count = minOf(channelCount, maxChannels)
        for (c in 0 until count) {
            channelActive[c] = false
            val buf = channelBufs[c]
            var i = 0
            while (i < len) {
                buf[i] = 0f
                i++
            }
        }
        var i = 0
        while (i < len) {
            metroBuf[i] = 0f
            delaySendBuf[i] = 0f
            reverbSendBuf[i] = 0f
            i++
        }
    }

    /**
     * Evaluates all compiled automation lanes once per block into primitive scratch arrays.
     */
    fun evaluateAutomations(
        snapshot: PatternSnapshot,
        currentTick: Double,
        overrideLoopTicks: Double = 0.0
    ) {
        val count = minOf(snapshot.channelCount, maxChannels)
        for (c in 0 until count) {
            autoChVolNorm[c] = Float.NaN
            autoChPanNorm[c] = Float.NaN
            autoChCutoffNorm[c] = Float.NaN
            autoChEqLowNorm[c] = Float.NaN
            autoChEqMidNorm[c] = Float.NaN
            autoChEqHighNorm[c] = Float.NaN
            autoChSatNorm[c] = Float.NaN
            autoChSendDelayNorm[c] = Float.NaN
            autoChSendReverbNorm[c] = Float.NaN
        }
        autoMasterCutoffNorm = Float.NaN
        autoMasterDelayMixNorm = Float.NaN
        autoMasterReverbMixNorm = Float.NaN
        autoMasterSatNorm = Float.NaN
        autoBpmOverride = Float.NaN

        val lanes = snapshot.compiledAutomations
        if (lanes.isEmpty()) return

        val loopTicks = if (overrideLoopTicks > 0.0) overrideLoopTicks else (snapshot.stepCount * 24).toDouble()
        for (k in lanes.indices) {
            val ca = lanes[k]
            val v = AutomationEvaluator.evaluateLane(ca.lane, currentTick, loopTicks)
            if (v.isNaN()) continue
            val ch = ca.channelIndex
            when (ca.targetKind) {
                CompiledAutomation.KIND_TEMPO -> autoBpmOverride = 40f + v * 200f
                CompiledAutomation.KIND_MASTER_CUTOFF -> autoMasterCutoffNorm = v
                CompiledAutomation.KIND_MASTER_DELAY_MIX -> autoMasterDelayMixNorm = v
                CompiledAutomation.KIND_MASTER_REVERB_MIX -> autoMasterReverbMixNorm = v
                CompiledAutomation.KIND_MASTER_SATURATION -> autoMasterSatNorm = v
                CompiledAutomation.KIND_CH_VOLUME -> if (ch in 0 until maxChannels) autoChVolNorm[ch] = v
                CompiledAutomation.KIND_CH_PAN -> if (ch in 0 until maxChannels) autoChPanNorm[ch] = v
                CompiledAutomation.KIND_CH_CUTOFF -> if (ch in 0 until maxChannels) autoChCutoffNorm[ch] = v
                CompiledAutomation.KIND_CH_EQ_LOW -> if (ch in 0 until maxChannels) autoChEqLowNorm[ch] = v
                CompiledAutomation.KIND_CH_EQ_MID -> if (ch in 0 until maxChannels) autoChEqMidNorm[ch] = v
                CompiledAutomation.KIND_CH_EQ_HIGH -> if (ch in 0 until maxChannels) autoChEqHighNorm[ch] = v
                CompiledAutomation.KIND_CH_SATURATION -> if (ch in 0 until maxChannels) autoChSatNorm[ch] = v
                CompiledAutomation.KIND_CH_SEND_DELAY -> if (ch in 0 until maxChannels) autoChSendDelayNorm[ch] = v
                CompiledAutomation.KIND_CH_SEND_REVERB -> if (ch in 0 until maxChannels) autoChSendReverbNorm[ch] = v
            }
        }
    }

    /**
     * Runs per-channel FX chains, sidechain ducking, metering, send bus accumulation,
     * tempo-synced delay, stereo reverb, and master bus FX into [outStereo].
     */
    fun processAndSum(
        outStereo: FloatArray,
        frameCount: Int,
        snapshot: PatternSnapshot,
        bpm: Float
    ) {
        val chCount = minOf(snapshot.channelCount, maxChannels)
        val len = frameCount * 2

        // 1. Update sidechain detector envelopes only for active channel buffers (skip silent channels)
        for (c in 0 until chCount) {
            if (!channelActive[c]) {
                sidechainEnvs[c] *= 0.78f
                if (sidechainEnvs[c] < 0.0002f) sidechainEnvs[c] = 0f
                continue
            }
            val buf = channelBufs[c]
            var blkPeak = 0f
            var i = 0
            while (i < len) {
                val al = abs(buf[i])
                val ar = abs(buf[i + 1])
                val p = if (al > ar) al else ar
                if (p > blkPeak) blkPeak = p
                i += 2
            }
            val prev = sidechainEnvs[c]
            sidechainEnvs[c] = if (blkPeak > prev) blkPeak else prev * 0.78f + blkPeak * 0.22f
        }

        // 2. Process active channel strips, meter, send to delay/reverb buses, and sum into outStereo
        var anyDelaySendInput = false
        var anyReverbSendInput = false
        var anyMasterSignal = false

        for (c in 0 until chCount) {
            if (!channelActive[c]) {
                channelPeakDecay[c] *= 0.86f
                if (channelPeakDecay[c] < 0.0002f) channelPeakDecay[c] = 0f
                channelRms[c] = 0f
                channelGrDb[c] = 0f
                continue
            }
            anyMasterSignal = true
            val buf = channelBufs[c]

            val eqLow = if (!autoChEqLowNorm[c].isNaN()) (autoChEqLowNorm[c] * 30f) - 15f else snapshot.mixEqLowDb[c]
            val eqMid = if (!autoChEqMidNorm[c].isNaN()) (autoChEqMidNorm[c] * 30f) - 15f else snapshot.mixEqMidDb[c]
            val eqHigh = if (!autoChEqHighNorm[c].isNaN()) (autoChEqHighNorm[c] * 30f) - 15f else snapshot.mixEqHighDb[c]
            eqs[c].updateGains(eqLow, eqMid, eqHigh)
            eqs[c].processBlock(buf, frameCount)

            val filterAuto = !autoChCutoffNorm[c].isNaN()
            if (snapshot.mixFilterEnabled[c] || filterAuto) {
                val cutoff = if (filterAuto) {
                    MixerMath.normalizedToCutoffHz(autoChCutoffNorm[c])
                } else snapshot.mixFilterCutoffHz[c]
                filters[c].configure(cutoff, snapshot.mixFilterResonance[c], snapshot.mixFilterMode[c])
                filters[c].processBlock(buf, frameCount)
            }

            val sat = if (!autoChSatNorm[c].isNaN()) autoChSatNorm[c] else snapshot.mixSaturation[c]
            SoftSaturator.processBlock(buf, frameCount, sat)

            val scSrc = snapshot.mixSidechainSourceIdx[c]
            val scLevel = if (scSrc in 0 until chCount) sidechainEnvs[scSrc] else 0f
            comps[c].processBlock(
                interleavedStereo = buf,
                frameCount = frameCount,
                enabled = snapshot.mixCompEnabled[c],
                thresholdDb = snapshot.mixCompThresholdDb[c],
                ratio = snapshot.mixCompRatio[c],
                attackMs = snapshot.mixCompAttackMs[c],
                releaseMs = snapshot.mixCompReleaseMs[c],
                sidechainLevel = scLevel,
                sidechainAmount = snapshot.mixSidechainAmount[c]
            )
            channelGrDb[c] = comps[c].lastGainReductionDb

            val gainDb = if (!autoChVolNorm[c].isNaN()) {
                MixerMath.normalizedToDb(autoChVolNorm[c])
            } else snapshot.mixGainDb[c]
            val gainLin = MixerMath.fastDbToLinear(gainDb)

            val mixPan = if (!autoChPanNorm[c].isNaN()) {
                (autoChPanNorm[c] * 2f) - 1f
            } else snapshot.mixPan[c]
            val gainL = gainLin * if (mixPan > 0f) (1f - mixPan).coerceIn(0f, 1f) else 1f
            val gainR = gainLin * if (mixPan < 0f) (1f + mixPan).coerceIn(0f, 1f) else 1f

            val sDelay = if (!autoChSendDelayNorm[c].isNaN()) autoChSendDelayNorm[c] else snapshot.mixSendDelay[c]
            val sReverb = if (!autoChSendReverbNorm[c].isNaN()) autoChSendReverbNorm[c] else snapshot.mixSendReverb[c]
            val useDelaySend = sDelay > 0.001f
            val useReverbSend = sReverb > 0.001f

            var blkPeak = 0f
            var sumSq = 0f
            var i = 0
            while (i < len) {
                val l = FastDspMath.sanitize(buf[i] * gainL)
                val r = FastDspMath.sanitize(buf[i + 1] * gainR)

                val al = abs(l)
                val ar = abs(r)
                val p = if (al > ar) al else ar
                if (p > blkPeak) blkPeak = p
                sumSq += 0.5f * (l * l + r * r)

                outStereo[i] += l
                outStereo[i + 1] += r

                if (useDelaySend) {
                    delaySendBuf[i] += l * sDelay
                    delaySendBuf[i + 1] += r * sDelay
                }
                if (useReverbSend) {
                    reverbSendBuf[i] += l * sReverb
                    reverbSendBuf[i + 1] += r * sReverb
                }
                i += 2
            }

            if (useDelaySend && blkPeak > 0.0005f) anyDelaySendInput = true
            if (useReverbSend && blkPeak > 0.0005f) anyReverbSendInput = true

            val prevPeak = channelPeakDecay[c]
            channelPeakDecay[c] = if (blkPeak >= prevPeak) blkPeak else prevPeak * 0.86f
            channelRms[c] = sqrt(sumSq / frameCount)
        }

        // 3. Add unassigned/metronome voices directly to master output (dry)
        var m = 0
        var anyMetro = false
        while (m < len) {
            val s = metroBuf[m]
            if (s != 0f) {
                outStereo[m] += s
                anyMetro = true
            }
            m++
        }

        // 4. Send FX buses — completely bypassed when send inputs AND tails are idle
        val mfx = snapshot.masterFx
        val delayMix = if (!autoMasterDelayMixNorm.isNaN()) autoMasterDelayMixNorm else mfx.delayMix
        if (mfx.delayEnabled && delayMix > 0.001f) {
            if (anyDelaySendInput) {
                delayTailFramesLeft = maxDelayTailFrames
            }
            if (delayTailFramesLeft > 0) {
                masterDelay.processSendToMaster(
                    sendStereo = delaySendBuf,
                    masterOutStereo = outStereo,
                    frameCount = frameCount,
                    enabled = true,
                    bpm = bpm,
                    division = mfx.delayDivision,
                    feedback = mfx.delayFeedback,
                    mix = delayMix,
                    toneHz = mfx.delayToneHz
                )
                anyMasterSignal = true
                if (!anyDelaySendInput) {
                    delayTailFramesLeft = (delayTailFramesLeft - frameCount).coerceAtLeast(0)
                }
            }
        } else {
            delayTailFramesLeft = 0
        }

        val reverbMix = if (!autoMasterReverbMixNorm.isNaN()) autoMasterReverbMixNorm else mfx.reverbMix
        if (mfx.reverbEnabled && reverbMix > 0.001f) {
            if (anyReverbSendInput) {
                reverbTailFramesLeft = maxReverbTailFrames
            }
            if (reverbTailFramesLeft > 0) {
                masterReverb.processSendToMaster(
                    sendStereo = reverbSendBuf,
                    masterOutStereo = outStereo,
                    frameCount = frameCount,
                    enabled = true,
                    roomSize = mfx.reverbSize,
                    damping = mfx.reverbDamping,
                    mix = reverbMix
                )
                anyMasterSignal = true
                if (!anyReverbSendInput) {
                    reverbTailFramesLeft = (reverbTailFramesLeft - frameCount).coerceAtLeast(0)
                }
            }
        } else {
            reverbTailFramesLeft = 0
        }

        // 5. Master bus filter, saturation, compressor (skipped when fully silent)
        val hasEnergy = anyMasterSignal || anyMetro || lastAnyMasterEnergy
        lastAnyMasterEnergy = anyMasterSignal || anyMetro
        if (!hasEnergy) {
            masterGrDb = 0f
            return
        }

        val masterFilterAuto = !autoMasterCutoffNorm.isNaN()
        if (mfx.filterEnabled || masterFilterAuto) {
            val cutoff = if (masterFilterAuto) {
                MixerMath.normalizedToCutoffHz(autoMasterCutoffNorm)
            } else mfx.filterCutoffHz
            masterFilter.configure(cutoff, mfx.filterResonance, "LP")
            masterFilter.processBlock(outStereo, frameCount)
        }

        val masterSat = if (!autoMasterSatNorm.isNaN()) autoMasterSatNorm else mfx.saturation
        SoftSaturator.processBlock(outStereo, frameCount, masterSat)

        masterComp.processBlock(
            interleavedStereo = outStereo,
            frameCount = frameCount,
            enabled = mfx.compEnabled,
            thresholdDb = mfx.compThresholdDb,
            ratio = mfx.compRatio,
            attackMs = mfx.compAttackMs,
            releaseMs = mfx.compReleaseMs,
            sidechainLevel = 0f,
            sidechainAmount = 0f
        )
        masterGrDb = masterComp.lastGainReductionDb
    }

    companion object {
        const val MAX_MIX_CHANNELS = 16
    }
}
