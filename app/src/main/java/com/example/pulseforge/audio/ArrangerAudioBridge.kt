package com.example.pulseforge.audio

import com.example.pulseforge.model.PlaybackScope
import com.example.pulseforge.model.PulseForgeProject
import com.example.pulseforge.model.SampleBuffer
import com.example.pulseforge.sequencer.ArrangerSnapshot
import com.example.pulseforge.synth.DrumVoicePool
import java.util.concurrent.atomic.AtomicReference

/**
 * Lock-free bridge connecting [PulseAudioEngine] with [ArrangerSnapshot], [ArrangerClock],
 * and [ArrangerAudioRenderer] without bloating the core engine loop.
 */
internal class ArrangerAudioBridge(initialProject: PulseForgeProject) {
    private val snapshotRef = AtomicReference(ArrangerSnapshot.fromProject(initialProject))
    private val clock = ArrangerClock(
        sampleRate = 48000.0,
        bpm = initialProject.bpm.toDouble(),
        ticksPerBeat = snapshotRef.get().ticksPerBeat,
        ticksPerBar = snapshotRef.get().ticksPerBar,
        totalTicks = snapshotRef.get().totalTicks
    )
    private val renderer = ArrangerAudioRenderer(sampleRate = 48000f)

    @Volatile var modeActive: Boolean = initialProject.playbackScope == PlaybackScope.ARRANGER
    @Volatile var currentTick: Double = initialProject.arrangement.playheadStartTick.toDouble()
        private set
    @Volatile var currentBar: Int = 0
        private set
    @Volatile var totalBars: Int = snapshotRef.get().totalBars
        private set
    @Volatile var positionSeconds: Double = 0.0
        private set
    @Volatile var durationSeconds: Double = ArrangerClock.durationSeconds(
        snapshotRef.get().totalTicks,
        initialProject.bpm.toDouble()
    )
        private set

    fun publish(project: PulseForgeProject, sampleCache: Map<String, SampleBuffer> = emptyMap()) {
        val snap = ArrangerSnapshot.fromProject(project, sampleCache)
        snapshotRef.set(snap)
        totalBars = snap.totalBars
        durationSeconds = ArrangerClock.durationSeconds(snap.totalTicks, project.bpm.toDouble())
    }

    fun initForAudioThread(sampleRate: Int, bpm: Float) {
        clock.setSampleRate(sampleRate.toDouble())
        clock.setBpm(bpm.toDouble())
        val snap = snapshotRef.get()
        clock.configureTimeline(
            snap.totalTicks, snap.ticksPerBeat, snap.ticksPerBar,
            snap.loopEnabled, snap.loopStartTick, snap.loopEndTick
        )
        renderer.syncToTick(snap, clock.currentTick)
        totalBars = snap.totalBars
        durationSeconds = ArrangerClock.durationSeconds(snap.totalTicks, bpm.toDouble())
    }

    fun setBpm(bpm: Double) {
        clock.setBpm(bpm)
        val snap = snapshotRef.get()
        durationSeconds = ArrangerClock.durationSeconds(snap.totalTicks, clock.bpm)
    }

    fun seekToTick(targetTick: Double, melodicRenderer: MelodicTrackRenderer) {
        val snap = snapshotRef.get()
        clock.configureTimeline(
            snap.totalTicks, snap.ticksPerBeat, snap.ticksPerBar,
            snap.loopEnabled, snap.loopStartTick, snap.loopEndTick
        )
        clock.seekToTick(targetTick)
        melodicRenderer.releasePlayingNotes()
        renderer.syncToTick(snap, clock.currentTick)
        updateTelemetry(snap)
    }

    fun reset(melodicRenderer: MelodicTrackRenderer) {
        clock.reset(0.0)
        melodicRenderer.releasePlayingNotes()
        renderer.reset()
        updateTelemetry(snapshotRef.get())
    }

    fun renderBlock(
        outStereo: FloatArray,
        frameCount: Int,
        voices: DrumVoicePool,
        limiter: MasterLimiter,
        playing: Boolean,
        metronomeEnabled: Boolean,
        masterVolume: Float,
        probSeedIn: Int,
        mixerRuntime: MixerRuntime,
        liveFxProcessor: LiveFxProcessor,
        liveFxState: LiveFxState,
        melodicRenderer: MelodicTrackRenderer
    ): Int {
        val snap = snapshotRef.get()
        val seed = renderer.renderBlock(
            outStereo = outStereo,
            frameCount = frameCount,
            snapshot = snap,
            clock = clock,
            voices = voices,
            limiter = limiter,
            playing = playing,
            metronomeEnabled = metronomeEnabled,
            masterVolume = masterVolume,
            probSeedIn = probSeedIn,
            mixerRuntime = mixerRuntime,
            melodicRenderer = melodicRenderer,
            liveFxProcessor = liveFxProcessor,
            liveFxState = liveFxState
        )
        updateTelemetry(snap)
        return seed
    }

    fun snapshot(): ArrangerSnapshot = snapshotRef.get()

    private fun updateTelemetry(snap: ArrangerSnapshot) {
        val tick = clock.currentTick
        currentTick = tick
        currentBar = (tick / snap.ticksPerBar.coerceAtLeast(1L).toDouble()).toInt().coerceIn(0, (snap.totalBars - 1).coerceAtLeast(0))
        totalBars = snap.totalBars
        positionSeconds = ArrangerClock.durationSeconds(tick.toLong(), clock.bpm)
        durationSeconds = ArrangerClock.durationSeconds(snap.totalTicks, clock.bpm)
    }
}
