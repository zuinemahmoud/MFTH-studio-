package com.example.pulseforge.audio

import com.example.pulseforge.model.DrumType
import com.example.pulseforge.model.PulseForgeProject
import com.example.pulseforge.model.SampleBuffer
import com.example.pulseforge.sequencer.ArrangerSnapshot
import com.example.pulseforge.synth.DrumVoicePool
import com.example.pulseforge.synth.FastDspMath
import kotlin.math.cos
import kotlin.math.sin

/**
 * Zero-allocation, lock-free Arranger renderer shared by both real-time [PulseAudioEngine]
 * and offline WAV/FLAC/M4A export so exported audio is identical to live playback.
 */
class ArrangerAudioRenderer(
    private val sampleRate: Float = 48000f
) {
    private val stepResult = ArrangerClock.StepResult()
    private var nextStepIdx = 0
    private var lastNoteTick = -1L

    fun syncToTick(snapshot: ArrangerSnapshot, tick: Double) {
        var idx = 0
        val count = snapshot.stepEventCount
        val ticks = snapshot.stepEventTick
        while (idx < count && ticks[idx] < tick - 1e-4) {
            idx++
        }
        nextStepIdx = idx
        lastNoteTick = tick.toLong() - 1L
    }

    fun reset() {
        nextStepIdx = 0
        lastNoteTick = -1L
    }

    /**
     * Renders one interleaved stereo block using [ArrangerClock] and [ArrangerSnapshot].
     * Zero allocations and zero locks.
     */
    fun renderBlock(
        outStereo: FloatArray,
        frameCount: Int,
        snapshot: ArrangerSnapshot,
        clock: ArrangerClock,
        voices: DrumVoicePool,
        limiter: MasterLimiter,
        playing: Boolean,
        metronomeEnabled: Boolean,
        masterVolume: Float,
        probSeedIn: Int,
        mixerRuntime: MixerRuntime,
        melodicRenderer: MelodicTrackRenderer,
        liveFxProcessor: LiveFxProcessor? = null,
        liveFxState: LiveFxState? = null
    ): Int {
        val totalFloats = frameCount * 2
        var z = 0
        while (z < totalFloats) {
            outStereo[z] = 0f
            z++
        }

        val base = snapshot.baseSnapshot
        val chCount = minOf(base.channelCount, mixerRuntime.maxChannels)
        mixerRuntime.clearBlockBuffers(frameCount, chCount)
        mixerRuntime.evaluateAutomations(base, clock.currentTick, snapshot.totalTicks.toDouble())
        val autoBpm = mixerRuntime.autoBpmOverride
        if (!autoBpm.isNaN()) {
            clock.setBpm(autoBpm.toDouble())
        }

        clock.configureTimeline(
            newTotalTicks = snapshot.totalTicks,
            newTicksPerBeat = snapshot.ticksPerBeat,
            newTicksPerBar = snapshot.ticksPerBar,
            newLoopEnabled = snapshot.loopEnabled,
            newLoopStartTick = snapshot.loopStartTick,
            newLoopEndTick = snapshot.loopEndTick
        )

        if (!playing) {
            voices.renderAdditiveAllChannels(
                mixerRuntime.channelBufs, mixerRuntime.metroBuf, mixerRuntime.channelActive,
                0, frameCount, base.channelMutedEffective, chCount
            )
            melodicRenderer.renderSegment(base, outStereo, mixerRuntime, 0, frameCount)
            mixerRuntime.processAndSum(outStereo, frameCount, base, clock.bpm.toFloat())
            limiter.processBlock(outStereo, frameCount, masterVolume)
            return probSeedIn
        }

        var seed = probSeedIn
        var segmentStart = 0
        val stepTicks = snapshot.stepEventTick
        val stepCount = snapshot.stepEventCount
        val metroOrd = DrumType.METRONOME.ordinal

        // Keep pointer valid if snapshot changed length
        if (nextStepIdx > stepCount || (nextStepIdx > 0 && stepCount > 0 && stepTicks[nextStepIdx - 1] > clock.currentTick + 0.5)) {
            syncToTick(snapshot, clock.currentTick)
        }

        for (f in 0 until frameCount) {
            clock.advanceOneSample(stepResult)
            val tickBefore = stepResult.tickBefore
            val tickAfter = stepResult.tickAfter

            // Mix any active pre-decoded AUDIO clips sample-accurately
            if (snapshot.audioClipCount > 0) {
                mixAudioClipsForSample(snapshot, clock, tickBefore, f, mixerRuntime)
            }

            var needFlush = stepResult.triggeredBeat && metronomeEnabled
            if (nextStepIdx < stepCount && tickBefore >= stepTicks[nextStepIdx] - 1e-6) {
                needFlush = true
            }
            val currIntTick = tickBefore.toLong()
            val checkNotes = snapshot.noteEventCount > 0 && (stepResult.wrapped || currIntTick != lastNoteTick)
            if (checkNotes) {
                needFlush = true
            }

            if (needFlush && f > segmentStart) {
                val segLen = f - segmentStart
                voices.renderAdditiveAllChannels(
                    mixerRuntime.channelBufs, mixerRuntime.metroBuf, mixerRuntime.channelActive,
                    segmentStart, segLen, base.channelMutedEffective, chCount
                )
                melodicRenderer.renderSegment(base, outStereo, mixerRuntime, segmentStart, segLen)
                segmentStart = f
            }

            if (stepResult.triggeredBeat && metronomeEnabled) {
                voices.trigger(
                    drumTypeOrdinal = metroOrd,
                    vel = if (stepResult.isBarDownbeat) 0.92f else 0.56f,
                    channelVolume = 0.72f,
                    pan = 0f,
                    channelIndex = -1,
                    accent = stepResult.isBarDownbeat
                )
            }

            while (nextStepIdx < stepCount && tickBefore >= stepTicks[nextStepIdx] - 1e-6) {
                val prob = snapshot.stepEventProbability[nextStepIdx]
                var fire = true
                if (prob < 0.999f) {
                    seed = FastDspMath.nextSeed(seed)
                    fire = FastDspMath.seedToUnit(seed) <= prob
                }
                if (fire) {
                    voices.trigger(
                        drumTypeOrdinal = snapshot.stepEventDrumOrdinal[nextStepIdx],
                        vel = snapshot.stepEventVelocity[nextStepIdx],
                        channelVolume = snapshot.stepEventVolume[nextStepIdx],
                        pan = snapshot.stepEventPan[nextStepIdx],
                        channelIndex = snapshot.stepEventChannelIdx[nextStepIdx],
                        pitchSemitones = snapshot.stepEventPitch[nextStepIdx],
                        decayScale = snapshot.stepEventDecay[nextStepIdx]
                    )
                }
                nextStepIdx++
            }

            if (checkNotes) {
                val fromTick = if (lastNoteTick < 0L) 0L else lastNoteTick + 1L
                fireNotesInRange(snapshot, fromTick, currIntTick, melodicRenderer)
                lastNoteTick = currIntTick
            }

            if (stepResult.wrapped) {
                melodicRenderer.releasePlayingNotes()
                syncToTick(snapshot, tickAfter)
            }
        }

        if (frameCount > segmentStart) {
            val segLen = frameCount - segmentStart
            voices.renderAdditiveAllChannels(
                mixerRuntime.channelBufs, mixerRuntime.metroBuf, mixerRuntime.channelActive,
                segmentStart, segLen, base.channelMutedEffective, chCount
            )
            melodicRenderer.renderSegment(base, outStereo, mixerRuntime, segmentStart, segLen)
        }

        mixerRuntime.processAndSum(outStereo, frameCount, base, clock.bpm.toFloat())
        if (liveFxProcessor != null && liveFxState != null) {
            liveFxProcessor.processBlock(outStereo, frameCount, clock.bpm.toFloat(), liveFxState)
        }
        limiter.processBlock(outStereo, frameCount, masterVolume)
        return seed
    }

    private fun fireNotesInRange(
        snapshot: ArrangerSnapshot,
        fromInclusive: Long,
        toInclusive: Long,
        melodicRenderer: MelodicTrackRenderer
    ) {
        if (toInclusive < fromInclusive) return
        val n = snapshot.noteEventCount
        val starts = snapshot.noteStartTick
        val ends = snapshot.noteEndTick
        val midis = snapshot.noteMidi
        val vels = snapshot.noteVelocity
        val tracks = snapshot.noteTrackIdx
        val base = snapshot.baseSnapshot

        for (i in 0 until n) {
            val endT = ends[i]
            if (endT in fromInclusive..toInclusive) {
                melodicRenderer.triggerTrackNoteOff(tracks[i], midis[i])
            }
        }
        for (i in 0 until n) {
            val startT = starts[i]
            if (startT > toInclusive) break
            if (startT in fromInclusive..toInclusive) {
                val t = tracks[i]
                if (t in 0 until base.noteTrackCount && !base.noteTrackMuted[t]) {
                    melodicRenderer.triggerTrackNoteOn(
                        trackIdx = t,
                        midiNote = midis[i],
                        velocity = vels[i],
                        channelVolume = base.noteTrackVolumes[t],
                        pan = base.noteTrackPans[t],
                        params = base.noteTrackParams[t]
                    )
                }
            }
        }
    }

    private fun mixAudioClipsForSample(
        snapshot: ArrangerSnapshot,
        clock: ArrangerClock,
        tick: Double,
        frameOffset: Int,
        mixerRuntime: MixerRuntime
    ) {
        val outIdx = frameOffset * 2
        val sr = sampleRate.toDouble()
        val bpm = clock.bpm
        for (c in 0 until snapshot.audioClipCount) {
            val startT = snapshot.audioClipStartTick[c].toDouble()
            val endT = snapshot.audioClipEndTick[c].toDouble()
            if (tick < startT || tick >= endT) continue
            val bar = (tick / snapshot.ticksPerBar.coerceAtLeast(1L).toDouble()).toInt()
            val mutedBars = snapshot.audioClipMutedBars[c]
            if (bar in mutedBars.indices && mutedBars[bar]) continue
            val frames = snapshot.audioClipFrameCount[c]
            if (frames <= 0) continue
            val clipSr = snapshot.audioClipSampleRate[c].toDouble()
            val relSec = ((tick - startT) * 60.0) / (bpm * PulseForgeProject.TICKS_PER_QUARTER.toDouble())
            val srcPosDouble = relSec * clipSr
            val srcFrame = if (snapshot.audioClipLoop[c]) {
                ((srcPosDouble.toLong() % frames) + frames).toInt() % frames
            } else {
                val raw = srcPosDouble.toInt()
                if (raw >= frames) continue else raw
            }
            val pcm = snapshot.audioClipPcm[c]
            val gain = snapshot.audioClipGain[c]
            val panAngle = ((snapshot.audioClipPan[c].coerceIn(-1f, 1f) + 1f) * 0.25f * Math.PI.toFloat())
            val gL = gain * cos(panAngle)
            val gR = gain * sin(panAngle)
            val sL = pcm[srcFrame * 2] * gL
            val sR = pcm[srcFrame * 2 + 1] * gR
            val chIdx = snapshot.audioClipChannelIdx[c]
            if (chIdx in 0 until mixerRuntime.maxChannels) {
                val buf = mixerRuntime.channelBufs[chIdx]
                mixerRuntime.channelActive[chIdx] = true
                buf[outIdx] += sL
                buf[outIdx + 1] += sR
            } else {
                mixerRuntime.metroBuf[outIdx] += sL
                mixerRuntime.metroBuf[outIdx + 1] += sR
            }
        }
        // Suppress unused warning on sr (kept for future linear interpolation)
        @Suppress("UNUSED_EXPRESSION")
        sr
    }

    companion object {
        fun renderOfflineArranger(
            project: PulseForgeProject,
            sampleRate: Int = 48000,
            blockSize: Int = 512,
            sampleCache: Map<String, SampleBuffer> = emptyMap(),
            startBar: Int = 0
        ): FloatArray {
            val snapshot = ArrangerSnapshot.fromProject(project, sampleCache)
            val totalFrames = ArrangerClock.totalSongFrames(snapshot.totalTicks, project.bpm.toDouble(), sampleRate)
                .coerceAtMost(sampleRate.toLong() * 600L) // cap 10 min safety
                .toInt()
            val out = FloatArray(totalFrames * 2)
            renderOfflineArrangerStreaming(
                project = project,
                sampleRate = sampleRate,
                blockSize = blockSize,
                sampleCache = sampleCache,
                startBar = startBar,
                onBlock = { block, n, framesDone, _ ->
                    val dst = (framesDone - n) * 2
                    val len = minOf(n * 2, out.size - dst)
                    if (len > 0) System.arraycopy(block, 0, out, dst, len)
                }
            )
            return out
        }

        fun renderOfflineArrangerStreaming(
            project: PulseForgeProject,
            sampleRate: Int = 48000,
            blockSize: Int = 2048,
            sampleCache: Map<String, SampleBuffer> = emptyMap(),
            startBar: Int = 0,
            isCancelled: () -> Boolean = { false },
            onBlock: (interleavedStereo: FloatArray, frameCount: Int, framesDone: Int, totalFrames: Int) -> Unit
        ) {
            val safeBlock = blockSize.coerceIn(64, 4096)
            val snapshot = ArrangerSnapshot.fromProject(project, sampleCache)
            val startTick = (startBar.coerceAtLeast(0).toLong() * snapshot.ticksPerBar)
                .coerceIn(0L, (snapshot.totalTicks - snapshot.ticksPerBar).coerceAtLeast(0L))
            val remainingTicks = (snapshot.totalTicks - startTick).coerceAtLeast(snapshot.ticksPerBar)
            val totalFrames = ArrangerClock.totalSongFrames(remainingTicks, project.bpm.toDouble(), sampleRate)
                .coerceAtMost(sampleRate.toLong() * 600L)
                .toInt()

            val block = FloatArray(safeBlock * 2)
            val clock = ArrangerClock(
                sampleRate = sampleRate.toDouble(),
                bpm = project.bpm.toDouble(),
                ticksPerBeat = snapshot.ticksPerBeat,
                ticksPerBar = snapshot.ticksPerBar,
                totalTicks = snapshot.totalTicks
            )
            clock.seekToTick(startTick.toDouble())

            val renderer = ArrangerAudioRenderer(sampleRate.toFloat())
            renderer.syncToTick(snapshot, startTick.toDouble())
            val voices = DrumVoicePool(maxVoices = 32, sampleRate = sampleRate.toFloat())
            val melodic = MelodicTrackRenderer(sampleRate = sampleRate.toFloat())
            val limiter = MasterLimiter(sampleRate = sampleRate.toFloat())
            val mixer = MixerRuntime(sampleRate = sampleRate.toFloat(), maxBlockFrames = safeBlock)

            var framesDone = 0
            var seed = 0x51F7D29B
            while (framesDone < totalFrames && !isCancelled()) {
                val n = minOf(safeBlock, totalFrames - framesDone)
                seed = renderer.renderBlock(
                    outStereo = block,
                    frameCount = n,
                    snapshot = snapshot,
                    clock = clock,
                    voices = voices,
                    limiter = limiter,
                    playing = true,
                    metronomeEnabled = project.metronomeEnabled,
                    masterVolume = project.masterVolume,
                    probSeedIn = seed,
                    mixerRuntime = mixer,
                    melodicRenderer = melodic
                )
                framesDone += n
                onBlock(block, n, framesDone, totalFrames)
            }
        }
    }
}
