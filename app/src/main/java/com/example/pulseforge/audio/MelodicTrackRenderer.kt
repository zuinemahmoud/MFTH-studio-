package com.example.pulseforge.audio

import com.example.pulseforge.sequencer.PatternSnapshot
import com.example.pulseforge.synth.PolySynthVoicePool
import com.example.pulseforge.synth.SynthParams

/**
 * Zero-allocation polyphonic synth renderer for sequenced [PatternSnapshot] notes
 * and immediate piano-roll / rack note auditioning.
 */
class MelodicTrackRenderer(
    sampleRate: Float = 48000f
) {
    private val trackPools = Array(MAX_MELODIC_TRACKS) {
        PolySynthVoicePool(maxVoices = 8, sampleRate = sampleRate)
    }
    private val auditionPool = PolySynthVoicePool(maxVoices = 8, sampleRate = sampleRate)
    private var auditionParams = SynthParams()
    private val auditionNoteQueue = IntArray(8)
    private val auditionFramesLeft = IntArray(8)
    private var auditionHoldFrames: Int = (sampleRate * 0.28f).toInt().coerceAtLeast(1024)
    private var lastTriggerTick: Long = -1L

    fun setSampleRate(sr: Float) {
        val safeSr = sr.coerceAtLeast(8000f)
        auditionHoldFrames = (safeSr * 0.28f).toInt().coerceAtLeast(1024)
        for (i in 0 until MAX_MELODIC_TRACKS) {
            trackPools[i].setSampleRate(safeSr)
        }
        auditionPool.setSampleRate(safeSr)
    }

    fun releasePlayingNotes() {
        for (i in 0 until MAX_MELODIC_TRACKS) {
            trackPools[i].allNotesOff()
        }
        lastTriggerTick = -1L
    }

    fun resetAll() {
        for (i in 0 until MAX_MELODIC_TRACKS) {
            trackPools[i].resetAll()
        }
        auditionPool.resetAll()
        for (i in auditionFramesLeft.indices) {
            auditionFramesLeft[i] = 0
        }
        lastTriggerTick = -1L
    }

    fun activeVoiceCount(): Int {
        var total = auditionPool.activeVoiceCount()
        for (i in 0 until MAX_MELODIC_TRACKS) {
            total += trackPools[i].activeVoiceCount()
        }
        return total
    }

    fun triggerTrackNoteOn(
        trackIdx: Int,
        midiNote: Int,
        velocity: Float,
        channelVolume: Float,
        pan: Float,
        params: SynthParams
    ) {
        if (trackIdx in 0 until MAX_MELODIC_TRACKS) {
            trackPools[trackIdx].noteOn(midiNote, velocity, channelVolume, pan, params)
        }
    }

    fun triggerTrackNoteOff(trackIdx: Int, midiNote: Int) {
        if (trackIdx in 0 until MAX_MELODIC_TRACKS) {
            trackPools[trackIdx].noteOff(midiNote)
        }
    }

    fun triggerAuditionNote(
        midiNote: Int,
        velocity: Float,
        channelVolume: Float,
        pan: Float,
        params: SynthParams
    ) {
        auditionParams = params
        auditionPool.noteOn(midiNote, velocity, channelVolume, pan, params)
        // Track auto-release slot
        var freeIdx = 0
        var minLeft = Int.MAX_VALUE
        for (i in auditionFramesLeft.indices) {
            if (auditionFramesLeft[i] <= 0) {
                freeIdx = i
                break
            }
            if (auditionFramesLeft[i] < minLeft) {
                minLeft = auditionFramesLeft[i]
                freeIdx = i
            }
        }
        auditionNoteQueue[freeIdx] = midiNote
        auditionFramesLeft[freeIdx] = auditionHoldFrames
    }

    /**
     * Advances note events across [tickBefore] -> [tickAfter] on sample [sampleIndex].
     * Zero allocations; O(1) fast path when tick integer has not changed.
     */
    fun processSampleTick(
        snapshot: PatternSnapshot,
        tickBefore: Double,
        tickAfter: Double,
        sampleIndex: Int,
        outStereo: FloatArray,
        mixerRuntime: MixerRuntime?,
        segmentStartFrame: Int
    ): Int {
        val totalNotes = snapshot.noteCount
        if (totalNotes == 0) return segmentStartFrame

        val wrapped = tickAfter < tickBefore
        val currInt = tickAfter.toLong()
        if (!wrapped && currInt == lastTriggerTick && lastTriggerTick >= 0L) {
            return segmentStartFrame
        }

        // Flush audio generated so far before triggering new envelopes at exact sample offset
        var segStart = segmentStartFrame
        if (sampleIndex > segStart) {
            renderSegment(snapshot, outStereo, mixerRuntime, segStart, sampleIndex - segStart)
            segStart = sampleIndex
        }

        if (wrapped) {
            val loopEndTick = (snapshot.stepCount * 24).toLong()
            if (lastTriggerTick < loopEndTick) {
                fireEventsInRange(snapshot, lastTriggerTick + 1L, loopEndTick, includeStartZero = false)
            }
            for (t in 0 until snapshot.noteTrackCount) {
                trackPools[t].allNotesOff()
            }
            lastTriggerTick = -1L
            fireEventsInRange(snapshot, 0L, currInt, includeStartZero = true)
            lastTriggerTick = currInt
        } else {
            val fromTick = if (lastTriggerTick < 0L) 0L else lastTriggerTick + 1L
            fireEventsInRange(snapshot, fromTick, currInt, includeStartZero = (lastTriggerTick < 0L))
            lastTriggerTick = currInt
        }

        return segStart
    }

    private fun fireEventsInRange(
        snapshot: PatternSnapshot,
        fromInclusive: Long,
        toInclusive: Long,
        includeStartZero: Boolean
    ) {
        if (toInclusive < fromInclusive && !includeStartZero) return
        val n = snapshot.noteCount
        val starts = snapshot.noteStartTick
        val ends = snapshot.noteEndTick
        val midis = snapshot.noteMidi
        val vels = snapshot.noteVelocity
        val tracks = snapshot.noteTrackIdx
        val trackVols = snapshot.noteTrackVolumes
        val trackPans = snapshot.noteTrackPans
        val trackMuted = snapshot.noteTrackMuted
        val trackParams = snapshot.noteTrackParams

        // Release noteOff events first so re-triggered same notes articulate cleanly
        for (i in 0 until n) {
            val endT = ends[i]
            if (endT in fromInclusive..toInclusive) {
                val t = tracks[i]
                if (t in 0 until MAX_MELODIC_TRACKS) {
                    trackPools[t].noteOff(midis[i])
                }
            }
        }

        // Trigger noteOn events
        for (i in 0 until n) {
            val startT = starts[i]
            if (startT > toInclusive) break // Sorted by startTick ascending
            if (startT in fromInclusive..toInclusive) {
                val t = tracks[i]
                if (t in 0 until MAX_MELODIC_TRACKS && !trackMuted[t]) {
                    trackPools[t].noteOn(
                        note = midis[i],
                        velocity = vels[i],
                        channelVolume = trackVols[t],
                        pan = trackPans[t],
                        params = trackParams[t]
                    )
                }
            }
        }
    }

    fun renderSegment(
        snapshot: PatternSnapshot,
        outStereo: FloatArray,
        mixerRuntime: MixerRuntime?,
        startFrame: Int,
        frameCount: Int
    ) {
        if (frameCount <= 0) return
        val fallbackBuf = mixerRuntime?.metroBuf ?: outStereo
        val tracks = minOf(snapshot.noteTrackCount, MAX_MELODIC_TRACKS)
        for (t in 0 until tracks) {
            if (snapshot.noteTrackMuted[t]) continue
            val pool = trackPools[t]
            if (pool.activeVoiceCount() == 0) continue
            val chIdx = snapshot.noteTrackChannelIdx[t]
            val targetBuf = if (mixerRuntime != null && chIdx in 0 until mixerRuntime.maxChannels) {
                mixerRuntime.channelActive[chIdx] = true
                mixerRuntime.channelBufs[chIdx]
            } else {
                fallbackBuf
            }
            pool.renderAdditive(
                outBuffer = targetBuf,
                startFrame = startFrame,
                frameCount = frameCount,
                params = snapshot.noteTrackParams[t]
            )
        }

        // Audition voices render directly into stereo bus or unmapped master path
        if (auditionPool.activeVoiceCount() > 0) {
            for (i in auditionFramesLeft.indices) {
                val rem = auditionFramesLeft[i]
                if (rem > 0) {
                    val next = rem - frameCount
                    if (next <= 0) {
                        auditionFramesLeft[i] = 0
                        auditionPool.noteOff(auditionNoteQueue[i])
                    } else {
                        auditionFramesLeft[i] = next
                    }
                }
            }
            auditionPool.renderAdditive(
                outBuffer = fallbackBuf,
                startFrame = startFrame,
                frameCount = frameCount,
                params = auditionParams
            )
        }
    }

    companion object {
        const val MAX_MELODIC_TRACKS = 8
    }
}
