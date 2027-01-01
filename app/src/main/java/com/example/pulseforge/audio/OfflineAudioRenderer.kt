package com.example.pulseforge.audio

import com.example.pulseforge.model.DrumType
import com.example.pulseforge.model.PulseForgeProject
import com.example.pulseforge.sequencer.PatternSnapshot
import com.example.pulseforge.sequencer.SongRenderPlan
import com.example.pulseforge.synth.DrumVoicePool
import com.example.pulseforge.synth.FastDspMath

/**
 * Shared real-time / offline DSP block and song arrangement renderer extracted from [PulseAudioEngine].
 */
internal object OfflineAudioRenderer {
    private val METRO_ORDINAL = DrumType.METRONOME.ordinal

    fun renderBlock(
        outStereo: FloatArray,
        frameCount: Int,
        snapshot: PatternSnapshot,
        clock: SampleClock,
        voices: DrumVoicePool,
        limiter: MasterLimiter,
        playing: Boolean,
        metronomeEnabled: Boolean,
        masterVolume: Float,
        probSeedIn: Int,
        mixerRuntime: MixerRuntime? = null,
        liveFxProcessor: LiveFxProcessor? = null,
        liveFxState: LiveFxState? = null,
        melodicRenderer: MelodicTrackRenderer? = null
    ): Int {
        val totalFloats = frameCount * 2
        var z = 0
        while (z < totalFloats) {
            outStereo[z] = 0f
            z++
        }

        var seed = probSeedIn
        clock.setStepCount(snapshot.stepCount)

        if (mixerRuntime == null) {
            if (!playing) {
                voices.renderAdditive(outStereo, 0, frameCount, snapshot.channelMutedEffective, snapshot.channelCount)
                melodicRenderer?.renderSegment(snapshot, outStereo, null, 0, frameCount)
                limiter.processBlock(outStereo, frameCount, masterVolume)
                return seed
            }
            var segmentStart = 0
            var noteSegStart = 0
            for (f in 0 until frameCount) {
                val tickBefore = clock.currentTick
                val triggeredStep = clock.advanceOneSample()
                val tickAfter = clock.currentTick
                if (triggeredStep >= 0) {
                    if (f > segmentStart) {
                        voices.renderAdditive(outStereo, segmentStart, f - segmentStart, snapshot.channelMutedEffective, snapshot.channelCount)
                        segmentStart = f
                    }
                    if (metronomeEnabled && (triggeredStep % 4 == 0)) {
                        voices.trigger(METRO_ORDINAL, if (triggeredStep % 16 == 0) 0.9f else 0.55f, 0.72f, 0f, -1, triggeredStep % 16 == 0)
                    }
                    seed = triggerStepChannels(snapshot, triggeredStep, voices, seed)
                }
                if (melodicRenderer != null && snapshot.noteCount > 0) {
                    noteSegStart = melodicRenderer.processSampleTick(snapshot, tickBefore, tickAfter, f, outStereo, null, noteSegStart)
                }
            }
            if (frameCount > segmentStart) {
                voices.renderAdditive(outStereo, segmentStart, frameCount - segmentStart, snapshot.channelMutedEffective, snapshot.channelCount)
            }
            if (melodicRenderer != null && frameCount > noteSegStart) {
                melodicRenderer.renderSegment(snapshot, outStereo, null, noteSegStart, frameCount - noteSegStart)
            }
            limiter.processBlock(outStereo, frameCount, masterVolume)
            return seed
        }

        val chCount = minOf(snapshot.channelCount, mixerRuntime.maxChannels)
        mixerRuntime.clearBlockBuffers(frameCount, chCount)
        mixerRuntime.evaluateAutomations(snapshot, clock.currentTick)
        val autoBpm = mixerRuntime.autoBpmOverride
        if (!autoBpm.isNaN()) {
            clock.setBpm(autoBpm.toDouble())
        }

        if (!playing) {
            voices.renderAdditiveAllChannels(
                channelBufs = mixerRuntime.channelBufs,
                metroBuf = mixerRuntime.metroBuf,
                channelActiveFlags = mixerRuntime.channelActive,
                startFrame = 0,
                frameCount = frameCount,
                channelMutedFlags = snapshot.channelMutedEffective,
                channelCount = chCount
            )
            melodicRenderer?.renderSegment(snapshot, outStereo, mixerRuntime, 0, frameCount)
            mixerRuntime.processAndSum(outStereo, frameCount, snapshot, clock.bpm.toFloat())
            limiter.processBlock(outStereo, frameCount, masterVolume)
            return seed
        }

        var segmentStart = 0
        var noteSegStart = 0
        for (f in 0 until frameCount) {
            val tickBefore = clock.currentTick
            val triggeredStep = clock.advanceOneSample()
            val tickAfter = clock.currentTick
            if (triggeredStep >= 0) {
                if (f > segmentStart) {
                    val segLen = f - segmentStart
                    voices.renderAdditiveAllChannels(
                        channelBufs = mixerRuntime.channelBufs,
                        metroBuf = mixerRuntime.metroBuf,
                        channelActiveFlags = mixerRuntime.channelActive,
                        startFrame = segmentStart,
                        frameCount = segLen,
                        channelMutedFlags = snapshot.channelMutedEffective,
                        channelCount = chCount
                    )
                    segmentStart = f
                }

                if (metronomeEnabled && (triggeredStep % 4 == 0)) {
                    voices.trigger(
                        drumTypeOrdinal = METRO_ORDINAL,
                        vel = if (triggeredStep % 16 == 0) 0.9f else 0.55f,
                        channelVolume = 0.72f,
                        pan = 0f,
                        channelIndex = -1,
                        accent = (triggeredStep % 16 == 0)
                    )
                }

                seed = triggerStepChannels(snapshot, triggeredStep, voices, seed)
            }
            if (melodicRenderer != null && snapshot.noteCount > 0) {
                noteSegStart = melodicRenderer.processSampleTick(snapshot, tickBefore, tickAfter, f, outStereo, mixerRuntime, noteSegStart)
            }
        }

        if (frameCount > segmentStart) {
            val segLen = frameCount - segmentStart
            voices.renderAdditiveAllChannels(
                channelBufs = mixerRuntime.channelBufs,
                metroBuf = mixerRuntime.metroBuf,
                channelActiveFlags = mixerRuntime.channelActive,
                startFrame = segmentStart,
                frameCount = segLen,
                channelMutedFlags = snapshot.channelMutedEffective,
                channelCount = chCount
            )
        }
        if (melodicRenderer != null && frameCount > noteSegStart) {
            melodicRenderer.renderSegment(snapshot, outStereo, mixerRuntime, noteSegStart, frameCount - noteSegStart)
        }

        mixerRuntime.processAndSum(outStereo, frameCount, snapshot, clock.bpm.toFloat())
        if (liveFxProcessor != null && liveFxState != null) {
            liveFxProcessor.processBlock(outStereo, frameCount, clock.bpm.toFloat(), liveFxState)
        }
        limiter.processBlock(outStereo, frameCount, masterVolume)
        return seed
    }

    private fun triggerStepChannels(
        snapshot: PatternSnapshot,
        triggeredStep: Int,
        voices: DrumVoicePool,
        seedIn: Int
    ): Int {
        var seed = seedIn
        val chCount = snapshot.channelCount
        for (c in 0 until chCount) {
            if (snapshot.channelMutedEffective[c]) continue
            val flatIdx = snapshot.stepIndex(c, triggeredStep)
            if (!snapshot.stepActive[flatIdx]) continue
            val prob = snapshot.stepProbability[flatIdx]
            if (prob < 0.999f) {
                seed = FastDspMath.nextSeed(seed)
                if (FastDspMath.seedToUnit(seed) > prob) continue
            }
            voices.trigger(
                drumTypeOrdinal = snapshot.channelTypeOrdinals[c],
                vel = snapshot.stepVelocity[flatIdx],
                channelVolume = snapshot.channelVolumes[c],
                pan = snapshot.channelPans[c],
                channelIndex = c,
                pitchSemitones = if (c < snapshot.channelPitchSemitones.size) snapshot.channelPitchSemitones[c] else 0f,
                decayScale = if (c < snapshot.channelDecayScale.size) snapshot.channelDecayScale[c] else 1.0f
            )
        }
        return seed
    }

    fun renderOffline(
        project: PulseForgeProject,
        totalFrames: Int,
        sampleRate: Int = 48000,
        blockSize: Int = 256
    ): FloatArray {
        val out = FloatArray(totalFrames * 2)
        val block = FloatArray(blockSize * 2)
        val snapshot = PatternSnapshot.fromProject(project)
        val clock = SampleClock(
            sampleRate = sampleRate.toDouble(),
            bpm = project.bpm.toDouble(),
            swing = project.swing,
            stepCount = snapshot.stepCount
        )
        val voices = DrumVoicePool(maxVoices = 32, sampleRate = sampleRate.toFloat())
        val melodicRenderer = MelodicTrackRenderer(sampleRate = sampleRate.toFloat())
        val limiter = MasterLimiter(sampleRate = sampleRate.toFloat())
        val mixerRuntime = MixerRuntime(sampleRate = sampleRate.toFloat(), maxBlockFrames = blockSize)

        var framesDone = 0
        var seed = 0x51F7D29B
        while (framesDone < totalFrames) {
            val n = minOf(blockSize, totalFrames - framesDone)
            seed = renderBlock(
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
                mixerRuntime = mixerRuntime,
                melodicRenderer = melodicRenderer
            )
            System.arraycopy(block, 0, out, framesDone * 2, n * 2)
            framesDone += n
        }
        return out
    }

    fun renderOfflineStreaming(
        project: PulseForgeProject,
        totalFrames: Int,
        sampleRate: Int = 48000,
        blockSize: Int = 2048,
        isCancelled: () -> Boolean = { false },
        onBlock: (interleavedStereo: FloatArray, frameCount: Int, framesDone: Int, totalFrames: Int) -> Unit
    ) {
        val safeBlock = blockSize.coerceIn(64, 4096)
        val block = FloatArray(safeBlock * 2)
        val snapshot = PatternSnapshot.fromProject(project)
        val clock = SampleClock(
            sampleRate = sampleRate.toDouble(),
            bpm = project.bpm.toDouble(),
            swing = project.swing,
            stepCount = snapshot.stepCount
        )
        val voices = DrumVoicePool(maxVoices = 32, sampleRate = sampleRate.toFloat())
        val melodicRenderer = MelodicTrackRenderer(sampleRate = sampleRate.toFloat())
        val limiter = MasterLimiter(sampleRate = sampleRate.toFloat())
        val mixerRuntime = MixerRuntime(sampleRate = sampleRate.toFloat(), maxBlockFrames = safeBlock)

        var framesDone = 0
        var seed = 0x51F7D29B
        while (framesDone < totalFrames && !isCancelled()) {
            val n = minOf(safeBlock, totalFrames - framesDone)
            seed = renderBlock(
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
                mixerRuntime = mixerRuntime,
                melodicRenderer = melodicRenderer
            )
            onBlock(block, n, framesDone + n, totalFrames)
            framesDone += n
        }
    }

    fun renderOfflineSong(
        project: PulseForgeProject,
        sampleRate: Int = 48000,
        blockSize: Int = 256
    ): FloatArray {
        val totalFrames = SongRenderPlan.totalSongFrames(project, sampleRate)
        val out = FloatArray(totalFrames * 2)
        renderOfflineSongStreaming(
            project = project,
            sampleRate = sampleRate,
            blockSize = blockSize,
            onBlock = { block, n, framesDone, _ ->
                val dstStart = (framesDone - n) * 2
                val copyLen = minOf(n * 2, out.size - dstStart)
                if (copyLen > 0) {
                    System.arraycopy(block, 0, out, dstStart, copyLen)
                }
            }
        )
        return out
    }

    fun renderOfflineSongStreaming(
        project: PulseForgeProject,
        sampleRate: Int = 48000,
        blockSize: Int = 2048,
        isCancelled: () -> Boolean = { false },
        onBlock: (interleavedStereo: FloatArray, frameCount: Int, framesDone: Int, totalFrames: Int) -> Unit
    ) {
        val safeBlock = blockSize.coerceIn(64, 4096)
        val block = FloatArray(safeBlock * 2)
        val sections = project.resolvedSongPatterns()
        val totalFrames = SongRenderPlan.totalSongFrames(project, sampleRate)
        val tailFrames = SongRenderPlan.tailFrameCount(project, sampleRate)

        val voices = DrumVoicePool(maxVoices = 32, sampleRate = sampleRate.toFloat())
        val melodicRenderer = MelodicTrackRenderer(sampleRate = sampleRate.toFloat())
        val limiter = MasterLimiter(sampleRate = sampleRate.toFloat())
        val mixerRuntime = MixerRuntime(sampleRate = sampleRate.toFloat(), maxBlockFrames = safeBlock)

        var framesDone = 0
        var seed = 0x51F7D29B
        for (section in sections) {
            if (isCancelled() || framesDone >= totalFrames) break
            melodicRenderer.releasePlayingNotes()
            val sectionProj = project.copy(activePatternId = section.id)
            val snapshot = PatternSnapshot.fromProject(sectionProj)
            val clock = SampleClock(
                sampleRate = sampleRate.toDouble(),
                bpm = project.bpm.toDouble(),
                swing = project.swing,
                stepCount = snapshot.stepCount
            )
            val sectionFrames = SongRenderPlan.sectionFrameCount(snapshot.stepCount, project.bpm, sampleRate)
            var sectionDone = 0
            while (sectionDone < sectionFrames && framesDone < totalFrames && !isCancelled()) {
                val n = minOf(safeBlock, minOf(sectionFrames - sectionDone, totalFrames - framesDone))
                seed = renderBlock(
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
                    mixerRuntime = mixerRuntime,
                    melodicRenderer = melodicRenderer
                )
                framesDone += n
                sectionDone += n
                onBlock(block, n, framesDone, totalFrames)
            }
        }

        val tailRemaining = minOf(tailFrames, totalFrames - framesDone)
        if (tailRemaining > 0 && !isCancelled()) {
            melodicRenderer.releasePlayingNotes()
            val lastSnapshot = PatternSnapshot.fromProject(project.copy(activePatternId = sections.last().id))
            val tailClock = SampleClock(
                sampleRate = sampleRate.toDouble(),
                bpm = project.bpm.toDouble(),
                swing = project.swing,
                stepCount = lastSnapshot.stepCount
            )
            var tailDone = 0
            while (tailDone < tailRemaining && !isCancelled()) {
                val n = minOf(safeBlock, tailRemaining - tailDone)
                seed = renderBlock(
                    outStereo = block,
                    frameCount = n,
                    snapshot = lastSnapshot,
                    clock = tailClock,
                    voices = voices,
                    limiter = limiter,
                    playing = false,
                    metronomeEnabled = false,
                    masterVolume = project.masterVolume,
                    probSeedIn = seed,
                    mixerRuntime = mixerRuntime,
                    melodicRenderer = melodicRenderer
                )
                framesDone += n
                tailDone += n
                onBlock(block, n, framesDone, totalFrames)
            }
        }
    }
}
