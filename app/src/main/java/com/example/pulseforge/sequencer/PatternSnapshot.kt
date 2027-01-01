package com.example.pulseforge.sequencer

import com.example.pulseforge.audio.AutomationEvaluator
import com.example.pulseforge.audio.MelodicTrackRenderer
import com.example.pulseforge.model.AutomationLane
import com.example.pulseforge.model.ChannelKind
import com.example.pulseforge.model.MasterFxData
import com.example.pulseforge.model.PulseForgeProject
import com.example.pulseforge.model.SynthParams
import com.example.pulseforge.synth.SynthParams as DspSynthParams

/**
 * Pre-resolved automation target published off the audio thread so real-time DSP
 * never compares strings or allocates.
 */
class CompiledAutomation(
    val lane: AutomationLane,
    val targetKind: Int,
    val channelIndex: Int
) {
    companion object {
        const val KIND_TEMPO = 1
        const val KIND_MASTER_CUTOFF = 2
        const val KIND_MASTER_DELAY_MIX = 3
        const val KIND_MASTER_REVERB_MIX = 4
        const val KIND_MASTER_SATURATION = 5
        const val KIND_CH_VOLUME = 10
        const val KIND_CH_PAN = 11
        const val KIND_CH_CUTOFF = 12
        const val KIND_CH_EQ_LOW = 13
        const val KIND_CH_EQ_MID = 14
        const val KIND_CH_EQ_HIGH = 15
        const val KIND_CH_SATURATION = 16
        const val KIND_CH_SEND_DELAY = 17
        const val KIND_CH_SEND_REVERB = 18
    }
}

/**
 * Lock-free flat primitive snapshot of the active pattern, channel states,
 * mixer strip settings, master FX, and pre-compiled automations.
 * Built off the audio thread and atomically published via AtomicReference.
 */
class PatternSnapshot(
    val channelCount: Int,
    val stepCount: Int,
    val baseBpm: Float,
    val channelTypeOrdinals: IntArray,
    val channelVolumes: FloatArray,
    val channelPans: FloatArray,
    val channelMutedEffective: BooleanArray,
    val channelPitchSemitones: FloatArray = EMPTY_FLOAT,
    val channelDecayScale: FloatArray = EMPTY_FLOAT,
    val stepActive: BooleanArray,
    val stepVelocity: FloatArray,
    val stepProbability: FloatArray,
    // Per-channel Mixer / FX parameters
    val mixGainDb: FloatArray,
    val mixPan: FloatArray,
    val mixEqLowDb: FloatArray,
    val mixEqMidDb: FloatArray,
    val mixEqHighDb: FloatArray,
    val mixFilterEnabled: BooleanArray,
    val mixFilterCutoffHz: FloatArray,
    val mixFilterResonance: FloatArray,
    val mixFilterMode: Array<String>,
    val mixSaturation: FloatArray,
    val mixCompEnabled: BooleanArray,
    val mixCompThresholdDb: FloatArray,
    val mixCompRatio: FloatArray,
    val mixCompAttackMs: FloatArray,
    val mixCompReleaseMs: FloatArray,
    val mixSidechainSourceIdx: IntArray,
    val mixSidechainAmount: FloatArray,
    val mixSendDelay: FloatArray,
    val mixSendReverb: FloatArray,
    // Master / send FX bus settings
    val masterFx: MasterFxData,
    // Pre-compiled automations
    val compiledAutomations: Array<CompiledAutomation>,
    // Pre-compiled melodic tracks & sorted notes (zero-alloc real-time/offline poly-synth)
    val noteTrackCount: Int = 0,
    val noteTrackChannelIdx: IntArray = EMPTY_INT,
    val noteTrackVolumes: FloatArray = EMPTY_FLOAT,
    val noteTrackPans: FloatArray = EMPTY_FLOAT,
    val noteTrackMuted: BooleanArray = EMPTY_BOOL,
    val noteTrackParams: Array<DspSynthParams> = EMPTY_PARAMS,
    val noteCount: Int = 0,
    val noteStartTick: LongArray = EMPTY_LONG,
    val noteEndTick: LongArray = EMPTY_LONG,
    val noteMidi: IntArray = EMPTY_INT,
    val noteVelocity: FloatArray = EMPTY_FLOAT,
    val noteTrackIdx: IntArray = EMPTY_INT
) {
    fun stepIndex(channelIdx: Int, stepIdx: Int): Int = channelIdx * PulseForgeProject.MAX_STEPS + stepIdx

    companion object {
        fun fromProject(project: PulseForgeProject): PatternSnapshot {
            val channels = project.channels
            val pattern = project.activePattern
            val chCount = channels.size
            val stepCount = pattern.stepCount.coerceIn(1, PulseForgeProject.MAX_STEPS)
            val anySolo = channels.any { it.solo }

            val types = IntArray(chCount)
            val vols = FloatArray(chCount)
            val pans = FloatArray(chCount)
            val mutedEff = BooleanArray(chCount)
            val pitchSt = FloatArray(chCount)
            val decaySc = FloatArray(chCount) { 1.0f }

            val flatSize = chCount * PulseForgeProject.MAX_STEPS
            val active = BooleanArray(flatSize)
            val vel = FloatArray(flatSize)
            val prob = FloatArray(flatSize)

            val mixGainDb = FloatArray(chCount)
            val mixPan = FloatArray(chCount)
            val mixEqLow = FloatArray(chCount)
            val mixEqMid = FloatArray(chCount)
            val mixEqHigh = FloatArray(chCount)
            val mixFilterEn = BooleanArray(chCount)
            val mixFilterCut = FloatArray(chCount)
            val mixFilterRes = FloatArray(chCount)
            val mixFilterMode = Array(chCount) { "LP" }
            val mixSat = FloatArray(chCount)
            val mixCompEn = BooleanArray(chCount)
            val mixCompThr = FloatArray(chCount)
            val mixCompRatio = FloatArray(chCount)
            val mixCompAtk = FloatArray(chCount)
            val mixCompRel = FloatArray(chCount)
            val mixScSrc = IntArray(chCount) { -1 }
            val mixScAmt = FloatArray(chCount)
            val mixSendDelay = FloatArray(chCount)
            val mixSendReverb = FloatArray(chCount)

            val idToIdx = HashMap<String, Int>(chCount)
            for (c in 0 until chCount) {
                idToIdx[channels[c].id] = c
            }

            for (c in 0 until chCount) {
                val ch = channels[c]
                types[c] = ch.drumType.ordinal
                vols[c] = ch.volume
                pans[c] = ch.pan
                mutedEff[c] = ch.muted || (anySolo && !ch.solo)
                pitchSt[c] = ch.pitchSemitones.coerceIn(-12f, 12f)
                decaySc[c] = ch.decayScale.coerceIn(0.35f, 2.5f)

                val steps = pattern.channelSteps[ch.id]
                val base = c * PulseForgeProject.MAX_STEPS
                for (s in 0 until stepCount) {
                    val st = steps?.getOrNull(s)
                    if (st != null && st.active) {
                        active[base + s] = true
                        vel[base + s] = st.velocity
                        prob[base + s] = st.probability
                    } else {
                        prob[base + s] = 1f
                    }
                }

                val mx = project.mixerFor(ch.id)
                mixGainDb[c] = mx.gainDb
                mixPan[c] = mx.pan
                mixEqLow[c] = mx.eqLowDb
                mixEqMid[c] = mx.eqMidDb
                mixEqHigh[c] = mx.eqHighDb
                mixFilterEn[c] = mx.filterEnabled
                mixFilterCut[c] = mx.filterCutoffHz
                mixFilterRes[c] = mx.filterResonance
                mixFilterMode[c] = mx.filterMode
                mixSat[c] = mx.saturation
                mixCompEn[c] = mx.compEnabled
                mixCompThr[c] = mx.compThresholdDb
                mixCompRatio[c] = mx.compRatio
                mixCompAtk[c] = mx.compAttackMs
                mixCompRel[c] = mx.compReleaseMs
                mixScSrc[c] = mx.sidechainSourceId?.let { idToIdx[it] } ?: -1
                mixScAmt[c] = mx.sidechainAmount
                mixSendDelay[c] = mx.sendDelay
                mixSendReverb[c] = mx.sendReverb
            }

            // Compile active automations into integer targets for zero-alloc audio evaluation
            val compiled = ArrayList<CompiledAutomation>(project.automations.size)
            for (lane in project.automations) {
                if (!lane.enabled) continue
                val p = lane.targetParam
                val entry = when {
                    p == AutomationEvaluator.TARGET_TEMPO ->
                        CompiledAutomation(lane, CompiledAutomation.KIND_TEMPO, -1)
                    p == AutomationEvaluator.TARGET_MASTER_CUTOFF ->
                        CompiledAutomation(lane, CompiledAutomation.KIND_MASTER_CUTOFF, -1)
                    p == AutomationEvaluator.TARGET_MASTER_DELAY_MIX ->
                        CompiledAutomation(lane, CompiledAutomation.KIND_MASTER_DELAY_MIX, -1)
                    p == AutomationEvaluator.TARGET_MASTER_REVERB_MIX ->
                        CompiledAutomation(lane, CompiledAutomation.KIND_MASTER_REVERB_MIX, -1)
                    p == AutomationEvaluator.TARGET_MASTER_SATURATION ->
                        CompiledAutomation(lane, CompiledAutomation.KIND_MASTER_SATURATION, -1)
                    p.startsWith("mix.") -> {
                        val parts = p.split('.')
                        if (parts.size == 3) {
                            val chIdx = idToIdx[parts[1]] ?: -1
                            if (chIdx >= 0) {
                                val kind = when (parts[2]) {
                                    "volume" -> CompiledAutomation.KIND_CH_VOLUME
                                    "pan" -> CompiledAutomation.KIND_CH_PAN
                                    "cutoff" -> CompiledAutomation.KIND_CH_CUTOFF
                                    "eqLow" -> CompiledAutomation.KIND_CH_EQ_LOW
                                    "eqMid" -> CompiledAutomation.KIND_CH_EQ_MID
                                    "eqHigh" -> CompiledAutomation.KIND_CH_EQ_HIGH
                                    "saturation" -> CompiledAutomation.KIND_CH_SATURATION
                                    "sendDelay" -> CompiledAutomation.KIND_CH_SEND_DELAY
                                    "sendReverb" -> CompiledAutomation.KIND_CH_SEND_REVERB
                                    else -> 0
                                }
                                if (kind != 0) CompiledAutomation(lane, kind, chIdx) else null
                            } else null
                        } else null
                    }
                    else -> null
                }
                if (entry != null) compiled.add(entry)
            }

            // Compile melodic tracks & notes sorted by startTick ascending
            val noteKeys = LinkedHashSet<String>(MelodicTrackRenderer.MAX_MELODIC_TRACKS)
            for (c in 0 until chCount) {
                val ch = channels[c]
                if (ch.kind == ChannelKind.POLY_SYNTH || pattern.channelNotes.containsKey(ch.id)) {
                    noteKeys.add(ch.id)
                }
            }
            for (k in pattern.channelNotes.keys) {
                noteKeys.add(k)
            }
            val trackList = noteKeys.take(MelodicTrackRenderer.MAX_MELODIC_TRACKS)
            val noteTrackCount = trackList.size
            val nChIdx = IntArray(noteTrackCount) { -1 }
            val nVol = FloatArray(noteTrackCount)
            val nPan = FloatArray(noteTrackCount)
            val nMuted = BooleanArray(noteTrackCount)
            val nParams = Array(noteTrackCount) { DspSynthParams() }
            val loopEndTick = (stepCount * PulseForgeProject.TICKS_PER_STEP).toLong()

            data class RawNote(val start: Long, val end: Long, val midi: Int, val vel: Float, val track: Int)
            val rawNotes = ArrayList<RawNote>()

            for (t in 0 until noteTrackCount) {
                val id = trackList[t]
                val chIdx = idToIdx[id] ?: -1
                nChIdx[t] = chIdx
                if (chIdx >= 0) {
                    val ch = channels[chIdx]
                    nVol[t] = ch.volume
                    nPan[t] = ch.pan
                    nMuted[t] = mutedEff[chIdx]
                    nParams[t] = toDspParams(ch.synthParams ?: defaultSynthForId(id))
                } else {
                    nVol[t] = 0.82f
                    nPan[t] = 0f
                    nMuted[t] = anySolo
                    nParams[t] = toDspParams(defaultSynthForId(id))
                }
                val evs = pattern.channelNotes[id].orEmpty()
                for (ev in evs) {
                    val st = ev.startTick.coerceIn(0L, loopEndTick - 1L)
                    val en = (st + ev.durationTicks.coerceAtLeast(1L)).coerceAtMost(loopEndTick)
                    rawNotes.add(RawNote(st, en, ev.midiNote.coerceIn(0, 127), (ev.velocity / 127f).coerceIn(0.05f, 1f), t))
                }
            }
            rawNotes.sortBy { it.start }
            val totalNotes = rawNotes.size
            val nStart = LongArray(totalNotes)
            val nEnd = LongArray(totalNotes)
            val nMidi = IntArray(totalNotes)
            val nVel = FloatArray(totalNotes)
            val nTrack = IntArray(totalNotes)
            for (i in 0 until totalNotes) {
                val r = rawNotes[i]
                nStart[i] = r.start
                nEnd[i] = r.end
                nMidi[i] = r.midi
                nVel[i] = r.vel
                nTrack[i] = r.track
            }

            return PatternSnapshot(
                channelCount = chCount,
                stepCount = stepCount,
                baseBpm = project.bpm,
                channelTypeOrdinals = types,
                channelVolumes = vols,
                channelPans = pans,
                channelMutedEffective = mutedEff,
                channelPitchSemitones = pitchSt,
                channelDecayScale = decaySc,
                stepActive = active,
                stepVelocity = vel,
                stepProbability = prob,
                mixGainDb = mixGainDb,
                mixPan = mixPan,
                mixEqLowDb = mixEqLow,
                mixEqMidDb = mixEqMid,
                mixEqHighDb = mixEqHigh,
                mixFilterEnabled = mixFilterEn,
                mixFilterCutoffHz = mixFilterCut,
                mixFilterResonance = mixFilterRes,
                mixFilterMode = mixFilterMode,
                mixSaturation = mixSat,
                mixCompEnabled = mixCompEn,
                mixCompThresholdDb = mixCompThr,
                mixCompRatio = mixCompRatio,
                mixCompAttackMs = mixCompAtk,
                mixCompReleaseMs = mixCompRel,
                mixSidechainSourceIdx = mixScSrc,
                mixSidechainAmount = mixScAmt,
                mixSendDelay = mixSendDelay,
                mixSendReverb = mixSendReverb,
                masterFx = project.masterFx,
                compiledAutomations = compiled.toTypedArray(),
                noteTrackCount = noteTrackCount,
                noteTrackChannelIdx = nChIdx,
                noteTrackVolumes = nVol,
                noteTrackPans = nPan,
                noteTrackMuted = nMuted,
                noteTrackParams = nParams,
                noteCount = totalNotes,
                noteStartTick = nStart,
                noteEndTick = nEnd,
                noteMidi = nMidi,
                noteVelocity = nVel,
                noteTrackIdx = nTrack
            )
        }

        private fun defaultSynthForId(id: String): SynthParams {
            val low = id.lowercase()
            return if ("bass" in low || "sub" in low) {
                SynthParams(
                    presetName = "Auto Bass",
                    osc1Wave = "saw",
                    osc2Wave = "square",
                    osc3Wave = "sine",
                    cutoffHz = 820f,
                    resonance = 0.34f,
                    attackSec = 0.008f,
                    decaySec = 0.22f,
                    sustain = 0.45f,
                    releaseSec = 0.14f
                )
            } else {
                SynthParams(
                    presetName = "Auto Synth",
                    osc1Wave = "saw",
                    osc2Wave = "triangle",
                    osc3Wave = "sine",
                    cutoffHz = 2800f,
                    resonance = 0.22f,
                    attackSec = 0.008f,
                    decaySec = 0.24f,
                    sustain = 0.55f,
                    releaseSec = 0.22f
                )
            }
        }

        private fun toDspParams(src: SynthParams): DspSynthParams = DspSynthParams(
            presetName = src.presetName,
            osc1Wave = src.osc1Wave,
            osc2Wave = src.osc2Wave,
            osc3Wave = src.osc3Wave,
            cutoffHz = src.cutoffHz,
            resonance = src.resonance,
            attackSec = src.attackSec,
            decaySec = src.decaySec,
            sustain = src.sustain,
            releaseSec = src.releaseSec
        )

        private val EMPTY_INT = IntArray(0)
        private val EMPTY_FLOAT = FloatArray(0)
        private val EMPTY_BOOL = BooleanArray(0)
        private val EMPTY_LONG = LongArray(0)
        private val EMPTY_PARAMS = emptyArray<DspSynthParams>()
    }
}
