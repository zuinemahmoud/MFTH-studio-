package com.example.pulseforge.sequencer

import com.example.pulseforge.audio.MelodicTrackRenderer
import com.example.pulseforge.model.ArrangerClipKind
import com.example.pulseforge.model.ArrangerState
import com.example.pulseforge.model.ChannelKind
import com.example.pulseforge.model.PulseForgeProject
import com.example.pulseforge.model.SampleBuffer

/**
 * Lock-free flat primitive snapshot of the entire Arranger timeline.
 * Compiled strictly off the audio thread and published via AtomicReference.
 * Zero allocations and zero locks when read inside the real-time audio callback.
 */
class ArrangerSnapshot(
    val baseSnapshot: PatternSnapshot,
    val ticksPerBeat: Long,
    val ticksPerBar: Long,
    val totalBars: Int,
    val totalTicks: Long,
    val loopEnabled: Boolean,
    val loopStartTick: Long,
    val loopEndTick: Long,
    // Sorted drum/step trigger events across the entire arrangement
    val stepEventCount: Int,
    val stepEventTick: DoubleArray,
    val stepEventChannelIdx: IntArray,
    val stepEventDrumOrdinal: IntArray,
    val stepEventVelocity: FloatArray,
    val stepEventProbability: FloatArray,
    val stepEventVolume: FloatArray,
    val stepEventPan: FloatArray,
    val stepEventPitch: FloatArray,
    val stepEventDecay: FloatArray,
    // Sorted melodic note events across the entire arrangement (mapped to noteTrackIdx in baseSnapshot)
    val noteEventCount: Int,
    val noteStartTick: LongArray,
    val noteEndTick: LongArray,
    val noteMidi: IntArray,
    val noteVelocity: FloatArray,
    val noteTrackIdx: IntArray,
    // Pre-decoded audio clip buffers (zero disk I/O in callback)
    val audioClipCount: Int,
    val audioClipStartTick: LongArray,
    val audioClipEndTick: LongArray,
    val audioClipGain: FloatArray,
    val audioClipPan: FloatArray,
    val audioClipChannelIdx: IntArray,
    val audioClipLoop: BooleanArray,
    val audioClipPcm: Array<FloatArray>,
    val audioClipFrameCount: IntArray,
    val audioClipSampleRate: IntArray,
    val audioClipMutedBars: Array<BooleanArray>
) {
    companion object {
        fun fromProject(
            project: PulseForgeProject,
            sampleCache: Map<String, SampleBuffer> = emptyMap()
        ): ArrangerSnapshot {
            val base = PatternSnapshot.fromProject(project)
            val arr = project.resolvedArrangement()
            val ticksPerBeat = ArrangerState.ticksPerBeat(project.timeSignature)
            val ticksPerBar = ArrangerState.ticksPerBar(project.timeSignature)
            val totalBars = arr.effectiveTotalBars()
            val totalTicks = (totalBars.toLong() * ticksPerBar).coerceAtLeast(ticksPerBar)
            val normLoop = arr.loopRegion.normalized(totalBars)

            val chIdToIdx = HashMap<String, Int>(project.channels.size)
            for (i in project.channels.indices) {
                chIdToIdx[project.channels[i].id] = i
            }

            // Build note track lookup matching PatternSnapshot order (up to MAX_MELODIC_TRACKS)
            val noteKeys = LinkedHashSet<String>(MelodicTrackRenderer.MAX_MELODIC_TRACKS)
            for (ch in project.channels) {
                if (ch.kind == ChannelKind.POLY_SYNTH || project.activePattern.channelNotes.containsKey(ch.id)) {
                    noteKeys.add(ch.id)
                }
            }
            for (pat in project.patterns) {
                for (k in pat.channelNotes.keys) noteKeys.add(k)
            }
            val noteTrackList = noteKeys.take(MelodicTrackRenderer.MAX_MELODIC_TRACKS)
            val noteTrackMap = HashMap<String, Int>(noteTrackList.size)
            noteTrackList.forEachIndexed { idx, id -> noteTrackMap[id] = idx }

            val anyTrackSolo = arr.tracks.any { it.solo }
            val trackMap = arr.tracks.associateBy { it.id }
            val swingDelayTicks = project.swing.coerceIn(0f, PulseForgeProject.MAX_SWING) * 0.5 * PulseForgeProject.TICKS_PER_STEP

            data class RawStep(
                val tick: Double,
                val chIdx: Int,
                val drumOrd: Int,
                val vel: Float,
                val prob: Float,
                val vol: Float,
                val pan: Float,
                val pitch: Float,
                val decay: Float
            )
            data class RawNote(val start: Long, val end: Long, val midi: Int, val vel: Float, val trackIdx: Int)
            data class RawAudio(
                val startTick: Long,
                val endTick: Long,
                val gain: Float,
                val pan: Float,
                val chIdx: Int,
                val loop: Boolean,
                val pcm: FloatArray,
                val frames: Int,
                val sr: Int,
                val mutedBars: BooleanArray
            )

            val rawSteps = ArrayList<RawStep>(256)
            val rawNotes = ArrayList<RawNote>(128)
            val rawAudios = ArrayList<RawAudio>(8)

            val sectionsByBar = HashMap<Int, String>(arr.sections.size * 8)
            for (sec in arr.sections) {
                for (b in sec.startBar until sec.endBar) {
                    sectionsByBar[b] = sec.id
                }
            }

            fun isBarMuted(trackId: String, bar: Int): Boolean {
                val track = trackMap[trackId] ?: return false
                if (track.muted || (anyTrackSolo && !track.solo)) return true
                val secId = sectionsByBar[bar]
                return secId != null && secId in track.mutedSectionIds
            }

            for (clip in arr.clips) {
                if (clip.muted) continue
                val track = trackMap[clip.trackId] ?: continue
                if (track.muted || (anyTrackSolo && !track.solo)) continue
                val clipStartTick = clip.startBar.toLong() * ticksPerBar
                val clipEndTick = clip.endBar.toLong() * ticksPerBar
                val clipGain = (clip.gain * track.volume).coerceIn(0f, 1.5f)
                val clipPan = track.pan.coerceIn(-1f, 1f)

                when (clip.kind) {
                    ArrangerClipKind.PATTERN -> {
                        val pat = clip.patternId?.let { project.patternById(it) } ?: continue
                        val patStepCount = pat.stepCount.coerceIn(1, PulseForgeProject.MAX_STEPS)
                        val patLoopTicks = (patStepCount.toLong() * PulseForgeProject.TICKS_PER_STEP).coerceAtLeast(PulseForgeProject.TICKS_PER_STEP.toLong())
                        val targetChannels = if (clip.sourceChannelId != null) {
                            listOfNotNull(project.channels.firstOrNull { it.id == clip.sourceChannelId })
                        } else if (track.channelId != null) {
                            listOfNotNull(project.channels.firstOrNull { it.id == track.channelId })
                        } else {
                            project.channels
                        }

                        // Expand step events across clip duration (repeating pattern if clip is stretched)
                        val offsetTicks = clip.offsetBars.toLong() * ticksPerBar
                        var repeatBaseTick = clipStartTick - (offsetTicks % patLoopTicks)
                        while (repeatBaseTick < clipEndTick) {
                            for (s in 0 until patStepCount) {
                                val baseStepTick = repeatBaseTick + s.toLong() * PulseForgeProject.TICKS_PER_STEP
                                val swingOffset = if ((s and 1) == 1) swingDelayTicks else 0.0
                                val evTick = baseStepTick.toDouble() + swingOffset
                                if (evTick < clipStartTick.toDouble() - 0.001 || evTick >= clipEndTick.toDouble() - 0.001) continue
                                val evBar = (baseStepTick / ticksPerBar).toInt()
                                if (isBarMuted(track.id, evBar)) continue

                                for (ch in targetChannels) {
                                    val chIdx = chIdToIdx[ch.id] ?: continue
                                    if (base.channelMutedEffective[chIdx]) continue
                                    val st = pat.getStep(ch.id, s)
                                    if (!st.active) continue
                                    rawSteps.add(
                                        RawStep(
                                            tick = evTick,
                                            chIdx = chIdx,
                                            drumOrd = ch.drumType.ordinal,
                                            vel = st.velocity,
                                            prob = st.probability,
                                            vol = (ch.volume * clipGain).coerceIn(0f, 1.5f),
                                            pan = (ch.pan + clipPan).coerceIn(-1f, 1f),
                                            pitch = ch.pitchSemitones.coerceIn(-12f, 12f),
                                            decay = ch.decayScale.coerceIn(0.35f, 2.5f)
                                        )
                                    )
                                }
                            }
                            // Expand melodic notes embedded inside the pattern
                            for (ch in targetChannels) {
                                val tIdx = noteTrackMap[ch.id] ?: continue
                                if (tIdx < base.noteTrackMuted.size && base.noteTrackMuted[tIdx]) continue
                                val notes = pat.channelNotes[ch.id].orEmpty()
                                for (ev in notes) {
                                    val st = repeatBaseTick + ev.startTick.coerceAtLeast(0L)
                                    val en = (st + ev.durationTicks.coerceAtLeast(1L)).coerceAtMost(clipEndTick)
                                    if (st < clipStartTick || st >= clipEndTick) continue
                                    val evBar = (st / ticksPerBar).toInt()
                                    if (isBarMuted(track.id, evBar)) continue
                                    rawNotes.add(RawNote(st, en, ev.midiNote.coerceIn(0, 127), ((ev.velocity / 127f) * clipGain).coerceIn(0.05f, 1f), tIdx))
                                }
                            }
                            if (!clip.loopContent) break
                            repeatBaseTick += patLoopTicks
                        }
                    }

                    ArrangerClipKind.MIDI -> {
                        val channelId = clip.sourceChannelId ?: track.channelId ?: continue
                        val tIdx = noteTrackMap[channelId] ?: continue
                        if (tIdx < base.noteTrackMuted.size && base.noteTrackMuted[tIdx]) continue
                        val notes = clip.notes
                        if (notes.isEmpty()) continue
                        val maxNoteEnd = notes.maxOf { it.startTick + it.durationTicks.coerceAtLeast(1L) }
                        val loopBars = ((maxNoteEnd + ticksPerBar - 1L) / ticksPerBar).coerceAtLeast(1L)
                        val loopTicks = loopBars * ticksPerBar
                        var repeatBase = clipStartTick
                        while (repeatBase < clipEndTick) {
                            for (ev in notes) {
                                val st = repeatBase + ev.startTick.coerceAtLeast(0L)
                                val en = (st + ev.durationTicks.coerceAtLeast(1L)).coerceAtMost(clipEndTick)
                                if (st < clipStartTick || st >= clipEndTick) continue
                                val evBar = (st / ticksPerBar).toInt()
                                if (isBarMuted(track.id, evBar)) continue
                                rawNotes.add(RawNote(st, en, ev.midiNote.coerceIn(0, 127), ((ev.velocity / 127f) * clipGain).coerceIn(0.05f, 1f), tIdx))
                            }
                            if (!clip.loopContent) break
                            repeatBase += loopTicks
                        }
                    }

                    ArrangerClipKind.AUDIO -> {
                        val sId = clip.sampleId ?: continue
                        val buf = sampleCache[sId]?.ensureStereo() ?: continue
                        if (buf.frameCount <= 0) continue
                        val chIdx = track.channelId?.let { chIdToIdx[it] } ?: -1
                        val mutedBars = BooleanArray(totalBars) { b ->
                            val secId = sectionsByBar[b]
                            secId != null && secId in track.mutedSectionIds
                        }
                        rawAudios.add(
                            RawAudio(
                                startTick = clipStartTick,
                                endTick = clipEndTick,
                                gain = clipGain,
                                pan = clipPan,
                                chIdx = chIdx,
                                loop = clip.loopContent,
                                pcm = buf.interleavedPcm,
                                frames = buf.frameCount,
                                sr = buf.sampleRate.coerceAtLeast(8000),
                                mutedBars = mutedBars
                            )
                        )
                    }
                }
            }

            rawSteps.sortBy { it.tick }
            rawNotes.sortBy { it.start }

            val sc = rawSteps.size
            val sTick = DoubleArray(sc)
            val sCh = IntArray(sc)
            val sDrum = IntArray(sc)
            val sVel = FloatArray(sc)
            val sProb = FloatArray(sc)
            val sVol = FloatArray(sc)
            val sPan = FloatArray(sc)
            val sPitch = FloatArray(sc)
            val sDecay = FloatArray(sc)
            for (i in 0 until sc) {
                val r = rawSteps[i]
                sTick[i] = r.tick
                sCh[i] = r.chIdx
                sDrum[i] = r.drumOrd
                sVel[i] = r.vel
                sProb[i] = r.prob
                sVol[i] = r.vol
                sPan[i] = r.pan
                sPitch[i] = r.pitch
                sDecay[i] = r.decay
            }

            val nc = rawNotes.size
            val nStart = LongArray(nc)
            val nEnd = LongArray(nc)
            val nMidi = IntArray(nc)
            val nVel = FloatArray(nc)
            val nTrack = IntArray(nc)
            for (i in 0 until nc) {
                val r = rawNotes[i]
                nStart[i] = r.start
                nEnd[i] = r.end
                nMidi[i] = r.midi
                nVel[i] = r.vel
                nTrack[i] = r.trackIdx
            }

            val ac = rawAudios.size
            val aStart = LongArray(ac)
            val aEnd = LongArray(ac)
            val aGain = FloatArray(ac)
            val aPan = FloatArray(ac)
            val aCh = IntArray(ac)
            val aLoop = BooleanArray(ac)
            val aPcm = Array(ac) { FloatArray(0) }
            val aFrames = IntArray(ac)
            val aSr = IntArray(ac)
            val aMutedBars = Array(ac) { BooleanArray(0) }
            for (i in 0 until ac) {
                val r = rawAudios[i]
                aStart[i] = r.startTick
                aEnd[i] = r.endTick
                aGain[i] = r.gain
                aPan[i] = r.pan
                aCh[i] = r.chIdx
                aLoop[i] = r.loop
                aPcm[i] = r.pcm
                aFrames[i] = r.frames
                aSr[i] = r.sr
                aMutedBars[i] = r.mutedBars
            }

            return ArrangerSnapshot(
                baseSnapshot = base,
                ticksPerBeat = ticksPerBeat,
                ticksPerBar = ticksPerBar,
                totalBars = totalBars,
                totalTicks = totalTicks,
                loopEnabled = arr.loopRegion.enabled,
                loopStartTick = normLoop.startBar.toLong() * ticksPerBar,
                loopEndTick = normLoop.endBar.toLong() * ticksPerBar,
                stepEventCount = sc,
                stepEventTick = sTick,
                stepEventChannelIdx = sCh,
                stepEventDrumOrdinal = sDrum,
                stepEventVelocity = sVel,
                stepEventProbability = sProb,
                stepEventVolume = sVol,
                stepEventPan = sPan,
                stepEventPitch = sPitch,
                stepEventDecay = sDecay,
                noteEventCount = nc,
                noteStartTick = nStart,
                noteEndTick = nEnd,
                noteMidi = nMidi,
                noteVelocity = nVel,
                noteTrackIdx = nTrack,
                audioClipCount = ac,
                audioClipStartTick = aStart,
                audioClipEndTick = aEnd,
                audioClipGain = aGain,
                audioClipPan = aPan,
                audioClipChannelIdx = aCh,
                audioClipLoop = aLoop,
                audioClipPcm = aPcm,
                audioClipFrameCount = aFrames,
                audioClipSampleRate = aSr,
                audioClipMutedBars = aMutedBars
            )
        }
    }
}
