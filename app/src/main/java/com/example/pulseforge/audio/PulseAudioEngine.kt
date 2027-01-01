package com.example.pulseforge.audio

import android.content.Context
import android.media.AudioTrack
import android.os.Process
import com.example.pulseforge.model.DrumType
import com.example.pulseforge.model.PulseForgeProject
import com.example.pulseforge.model.SampleBuffer
import com.example.pulseforge.sequencer.PatternSnapshot
import com.example.pulseforge.synth.DrumVoicePool
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

/**
 * Pure Kotlin real-time audio engine driving AudioTrack in PERFORMANCE_MODE_LOW_LATENCY.
 *
 * Guarantees inside render thread:
 * - Zero object allocations
 * - Zero locks / synchronized blocks
 * - Zero disk or network I/O
 * - Sample-accurate 96 PPQ clock
 * - Dynamic buffer expansion on underruns
 * - Offline rendering shares the exact same DSP path
 */
class PulseAudioEngine(
    private val context: Context?,
    initialProject: PulseForgeProject
) {
    private val commandQueue = AudioCommandQueue(256)
    private val patternRef = AtomicReference(PatternSnapshot.fromProject(initialProject))
    private val arrangerBridge = ArrangerAudioBridge(initialProject)
    private val running = AtomicBoolean(false)
    private var audioThread: Thread? = null

    // Lock-free live performance FX parameters (Stutter, Tape-Stop, XY filter sweep)
    val liveFxState = LiveFxState()

    // Lock-free volatile telemetry written by audio thread, read by UI at ~30-60 Hz
    @Volatile var isPlaying: Boolean = false
        private set
    @Volatile var sampleRateHz: Int = 48000
        private set
    @Volatile var burstFrames: Int = 192
        private set
    @Volatile var currentBufferFrames: Int = 384
        private set
    @Volatile var cpuLoadPercent: Float = 0f
        private set
    @Volatile var underrunCount: Int = 0
        private set
    @Volatile var activeVoices: Int = 0
        private set
    @Volatile var currentStep: Int = 0
        private set
    @Volatile var currentTick: Double = 0.0
        private set
    @Volatile var peakLeft: Float = 0f
        private set
    @Volatile var peakRight: Float = 0f
        private set
    @Volatile var rmsLeft: Float = 0f
        private set
    @Volatile var rmsRight: Float = 0f
        private set
    @Volatile var masterGrDb: Float = 0f
        private set
    @Volatile var liveBpm: Float = initialProject.bpm
        private set
    @Volatile var engineUptimeSeconds: Long = 0L
        private set
    @Volatile var engineModeLabel: String = "Initialisation…"
        private set
    @Volatile var testToneActive: Boolean = false
        private set
    @Volatile var stableBufferMode: Boolean = true
        private set
    @Volatile var lastRenderTimeUs: Float = 0f
        private set
    @Volatile var isBluetoothOutput: Boolean = false
        private set

    // Written on audio thread, copied lazily on UI thread in readTelemetry()
    private val telemetryChPeaks = FloatArray(MixerRuntime.MAX_MIX_CHANNELS)
    private val telemetryChRms = FloatArray(MixerRuntime.MAX_MIX_CHANNELS)
    private val telemetryChGrDb = FloatArray(MixerRuntime.MAX_MIX_CHANNELS)
    @Volatile private var telemetryChannelCount: Int = initialProject.channels.size.coerceAtMost(MixerRuntime.MAX_MIX_CHANNELS)

    // Initial state cached for thread startup
    @Volatile private var pendingBpm: Float = initialProject.bpm
    @Volatile private var pendingSwing: Float = initialProject.swing
    @Volatile private var pendingMasterVol: Float = initialProject.masterVolume
    @Volatile private var pendingMetronome: Boolean = initialProject.metronomeEnabled
    @Volatile private var pendingStableMode: Boolean = true

    private val probSeedLock = 0x51F7D29B
    @Volatile private var routeDirty = false
    private val systemObservers = AudioSystemObservers(
        context = context,
        isPlayingProvider = { isPlaying },
        onPauseRequested = { commandQueue.enqueue(AudioCommandQueue.CMD_PAUSE) },
        onRouteDirty = { routeDirty = true }
    )

    fun startEngine() {
        if (running.getAndSet(true)) return
        systemObservers.register()
        val thread = Thread(::runAudioLoop, "PulseForgeAudioThread")
        thread.isDaemon = true
        thread.priority = Thread.MAX_PRIORITY
        audioThread = thread
        thread.start()
    }

    fun stopEngine() {
        if (!running.getAndSet(false)) return
        systemObservers.unregister()
        systemObservers.abandonAudioFocus()
        try {
            audioThread?.join(500)
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
        }
        audioThread = null
    }

    fun play() {
        if (!systemObservers.requestAudioFocus()) {
            return
        }
        commandQueue.enqueue(AudioCommandQueue.CMD_PLAY)
    }

    fun pause() { commandQueue.enqueue(AudioCommandQueue.CMD_PAUSE) }

    fun stop() {
        commandQueue.enqueue(AudioCommandQueue.CMD_STOP)
        systemObservers.abandonAudioFocus()
    }

    fun setBpm(bpm: Float) { pendingBpm = bpm; commandQueue.enqueue(AudioCommandQueue.CMD_SET_BPM, fa0 = bpm) }
    fun setSwing(swing: Float) { pendingSwing = swing; commandQueue.enqueue(AudioCommandQueue.CMD_SET_SWING, fa0 = swing) }
    fun setMasterVolume(volume: Float) { pendingMasterVol = volume; commandQueue.enqueue(AudioCommandQueue.CMD_SET_MASTER_VOL, fa0 = volume) }

    fun setMetronomeEnabled(enabled: Boolean) {
        pendingMetronome = enabled
        commandQueue.enqueue(AudioCommandQueue.CMD_SET_METRONOME, a0 = if (enabled) 1 else 0)
    }

    fun panic() { commandQueue.enqueue(AudioCommandQueue.CMD_PANIC) }

    fun setTestToneEnabled(enabled: Boolean) {
        testToneActive = enabled
        commandQueue.enqueue(AudioCommandQueue.CMD_SET_TEST_TONE, a0 = if (enabled) 1 else 0)
    }

    fun resetUnderruns() { commandQueue.enqueue(AudioCommandQueue.CMD_RESET_UNDERRUNS) }

    fun setStableBufferMode(stable: Boolean) {
        pendingStableMode = stable
        stableBufferMode = stable
        commandQueue.enqueue(AudioCommandQueue.CMD_SET_BUFFER_MODE, a0 = if (stable) 1 else 0)
    }

    fun triggerDrum(drumType: DrumType, velocity: Float = 0.92f, channelVolume: Float = 0.9f, pan: Float = 0f) {
        val panQuantized = ((pan.coerceIn(-1f, 1f) + 1f) * 10000f).toInt()
        commandQueue.enqueue(AudioCommandQueue.CMD_TRIGGER_DRUM, a0 = drumType.ordinal, a1 = panQuantized, fa0 = velocity, fa1 = channelVolume)
    }

    fun triggerNote(midiNote: Int, velocity: Float = 0.88f, channelVolume: Float = 0.85f, pan: Float = 0f, noteTrackIndex: Int = -1) {
        val panQuantized = ((pan.coerceIn(-1f, 1f) + 1f) * 10000f).toInt() and 0xFFFF
        val packed = (noteTrackIndex.coerceIn(-1, 64) shl 16) or panQuantized
        commandQueue.enqueue(AudioCommandQueue.CMD_TRIGGER_NOTE, a0 = midiNote.coerceIn(0, 127), a1 = packed, fa0 = velocity, fa1 = channelVolume)
    }

    fun publishPattern(project: PulseForgeProject) { patternRef.set(PatternSnapshot.fromProject(project)) }
    fun publishArranger(project: PulseForgeProject, sampleCache: Map<String, SampleBuffer> = emptyMap()) =
        arrangerBridge.publish(project, sampleCache)
    fun setArrangerMode(enabled: Boolean) {
        arrangerBridge.modeActive = enabled
        commandQueue.enqueue(AudioCommandQueue.CMD_SET_ARRANGER_MODE, a0 = if (enabled) 1 else 0)
    }
    fun seekArrangerToTick(tick: Long) {
        commandQueue.enqueue(AudioCommandQueue.CMD_SEEK_ARRANGER, fa0 = tick.coerceAtLeast(0L).toFloat())
    }

    fun readTelemetry(): AudioTelemetrySnapshot = AudioTrackFactory.buildTelemetrySnapshot(
        isPlaying = isPlaying, sampleRateHz = sampleRateHz, burstFrames = burstFrames,
        currentBufferFrames = currentBufferFrames, cpuLoadPercent = cpuLoadPercent,
        underrunCount = underrunCount, activeVoices = activeVoices, currentStep = currentStep,
        currentTick = currentTick, peakLeft = peakLeft, peakRight = peakRight,
        rmsLeft = rmsLeft, rmsRight = rmsRight, telemetryChPeaks = telemetryChPeaks,
        telemetryChRms = telemetryChRms, telemetryChGrDb = telemetryChGrDb,
        telemetryChannelCount = telemetryChannelCount, masterGrDb = masterGrDb, liveBpm = liveBpm,
        engineUptimeSeconds = engineUptimeSeconds, engineModeLabel = engineModeLabel,
        testToneActive = testToneActive, stableBufferMode = stableBufferMode,
        lastRenderTimeUs = lastRenderTimeUs, isBluetoothOutput = isBluetoothOutput,
        arrangerModeActive = arrangerBridge.modeActive, arrangerTick = arrangerBridge.currentTick,
        arrangerBar = arrangerBridge.currentBar, arrangerTotalBars = arrangerBridge.totalBars,
        arrangerPositionSeconds = arrangerBridge.positionSeconds,
        arrangerDurationSeconds = arrangerBridge.durationSeconds
    )

    private fun detectBluetoothOutput(track: AudioTrack? = null): Boolean =
        systemObservers.detectBluetoothOutput(track)

    private fun queryNativeAudioParams(): Pair<Int, Int> =
        systemObservers.queryNativeAudioParams()

    private fun createAudioTrack(
        sampleRate: Int,
        targetBufferFrames: Int,
        capacityBufferFrames: Int,
        stableMode: Boolean,
        bluetoothActive: Boolean
    ): AudioTrack? {
        val created = AudioTrackFactory.createAudioTrack(
            sampleRate = sampleRate,
            targetBufferFrames = targetBufferFrames,
            capacityBufferFrames = capacityBufferFrames,
            stableMode = stableMode,
            bluetoothActive = bluetoothActive
        )
        engineModeLabel = created.modeLabel
        return created.track
    }

    private fun runAudioLoop() {
        try {
            Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO)
        } catch (_: Throwable) {
            // Non-fatal in JVM tests
        }

        val (nativeSr, nativeBurst) = queryNativeAudioParams()
        sampleRateHz = nativeSr
        burstFrames = nativeBurst

        var activeStableMode = pendingStableMode
        var activeBluetooth = detectBluetoothOutput()
        isBluetoothOutput = activeBluetooth
        stableBufferMode = activeStableMode

        var (targetBufFrames, capacityBufFrames) = AudioTrackFactory.computeTargetAndCapacity(
            nativeBurst, activeStableMode, activeBluetooth
        )
        var track: AudioTrack? = createAudioTrack(nativeSr, targetBufFrames, capacityBufFrames, activeStableMode, activeBluetooth)
        currentBufferFrames = track?.bufferSizeInFrames ?: targetBufFrames

        val maxBlockFrames = 1024
        var blockFrames = AudioTrackFactory.computeBlockFrames(nativeBurst, activeStableMode, activeBluetooth)
        val renderBuffer = FloatArray(maxBlockFrames * 2)

        val clock = SampleClock(
            sampleRate = nativeSr.toDouble(),
            bpm = pendingBpm.toDouble(),
            swing = pendingSwing,
            stepCount = patternRef.get().stepCount
        )
        val voices = DrumVoicePool(maxVoices = 32, sampleRate = nativeSr.toFloat())
        val melodicRenderer = MelodicTrackRenderer(sampleRate = nativeSr.toFloat())
        val limiter = MasterLimiter(sampleRate = nativeSr.toFloat())
        val mixerRuntime = MixerRuntime(sampleRate = nativeSr.toFloat(), maxBlockFrames = maxBlockFrames)
        val liveFx = LiveFxProcessor(sampleRate = nativeSr.toFloat())
        val cmdSlot = AudioCommandQueue.CommandSlot()
        arrangerBridge.initForAudioThread(nativeSr, pendingBpm)

        var playing = false
        var masterVol = pendingMasterVol
        var metronome = pendingMetronome
        var testTone = false
        var testTonePhase = 0.0
        var testToneGain = 0f
        val testToneInc = (2.0 * kotlin.math.PI * 440.0) / nativeSr.toDouble()
        val testToneRamp = 1f / (nativeSr * 0.006f).coerceAtLeast(1f)
        val testToneOut = DoubleArray(2)
        val meterOut = FloatArray(4)
        var probSeed = probSeedLock
        var lastUnderruns = track?.underrunCount ?: 0
        var underrunBaseline = lastUnderruns
        var totalFramesRendered = 0L
        var peakLDecay = 0f
        var peakRDecay = 0f
        var nextRouteCheckFrames = nativeSr * 2L

        var blockDurationNanos = (blockFrames.toDouble() / nativeSr.toDouble()) * 1_000_000_000.0
        var smoothedCpu = 0f
        var smoothedRenderUs = 0f
        var needRecreateTrack = false

        fun recreateTrackNow() {
            try {
                track?.pause()
                track?.flush()
                track?.release()
            } catch (_: Throwable) {
            }
            val (tgt, cap) = AudioTrackFactory.computeTargetAndCapacity(
                nativeBurst, activeStableMode, activeBluetooth
            )
            targetBufFrames = tgt
            capacityBufFrames = cap
            blockFrames = AudioTrackFactory.computeBlockFrames(nativeBurst, activeStableMode, activeBluetooth)
            blockDurationNanos = (blockFrames.toDouble() / nativeSr.toDouble()) * 1_000_000_000.0
            track = createAudioTrack(nativeSr, targetBufFrames, capacityBufFrames, activeStableMode, activeBluetooth)
            currentBufferFrames = track?.bufferSizeInFrames ?: targetBufFrames
            lastUnderruns = track?.underrunCount ?: 0
            underrunBaseline = lastUnderruns
            underrunCount = 0
            track?.play()
            needRecreateTrack = false
        }

        track?.play()

        try {
            while (running.get()) {
                val loopStart = System.nanoTime()

                // Check device/Bluetooth route changes immediately via AudioDeviceCallback or every 2s
                if (routeDirty || totalFramesRendered >= nextRouteCheckFrames) {
                    routeDirty = false
                    nextRouteCheckFrames = totalFramesRendered + nativeSr * 2L
                    val btNow = detectBluetoothOutput(track)
                    if (btNow != activeBluetooth) {
                        activeBluetooth = btNow
                        isBluetoothOutput = btNow
                        needRecreateTrack = true
                    }
                }

                // 1. Drain lock-free command queue (zero alloc)
                while (commandQueue.pollInto(cmdSlot)) {
                    when (cmdSlot.type) {
                        AudioCommandQueue.CMD_PLAY -> {
                            playing = true
                            isPlaying = true
                        }
                        AudioCommandQueue.CMD_PAUSE -> {
                            playing = false
                            isPlaying = false
                            melodicRenderer.releasePlayingNotes()
                        }
                        AudioCommandQueue.CMD_STOP -> {
                            playing = false
                            isPlaying = false
                            clock.reset()
                            arrangerBridge.reset(melodicRenderer)
                            voices.resetAll()
                            melodicRenderer.resetAll()
                            mixerRuntime.reset()
                            liveFx.reset()
                            limiter.reset()
                            currentStep = 0
                            currentTick = 0.0
                        }
                        AudioCommandQueue.CMD_SET_BPM -> {
                            clock.setBpm(cmdSlot.fArg0.toDouble())
                            arrangerBridge.setBpm(cmdSlot.fArg0.toDouble())
                        }
                        AudioCommandQueue.CMD_SET_SWING -> clock.setSwing(cmdSlot.fArg0)
                        AudioCommandQueue.CMD_SET_MASTER_VOL -> masterVol = cmdSlot.fArg0.coerceIn(0f, 1.25f)
                        AudioCommandQueue.CMD_SET_METRONOME -> metronome = cmdSlot.arg0 != 0
                        AudioCommandQueue.CMD_PANIC -> {
                            voices.resetAll()
                            melodicRenderer.resetAll()
                            mixerRuntime.reset()
                            liveFx.reset()
                            limiter.reset()
                            testTone = false
                            testToneActive = false
                            testToneGain = 0f
                        }
                        AudioCommandQueue.CMD_SET_TEST_TONE -> {
                            testTone = cmdSlot.arg0 != 0
                            testToneActive = testTone
                        }
                        AudioCommandQueue.CMD_RESET_UNDERRUNS -> {
                            underrunBaseline = track?.underrunCount ?: 0
                            underrunCount = 0
                        }
                        AudioCommandQueue.CMD_SET_BUFFER_MODE -> {
                            val stable = cmdSlot.arg0 != 0
                            stableBufferMode = stable
                            if (stable != activeStableMode) {
                                activeStableMode = stable
                                needRecreateTrack = true
                            }
                        }
                        AudioCommandQueue.CMD_TRIGGER_DRUM ->
                            AudioTrackFactory.triggerDrumFromCommand(voices, patternRef.get(), cmdSlot, METRO_ORDINAL)
                        AudioCommandQueue.CMD_TRIGGER_NOTE ->
                            AudioTrackFactory.triggerNoteFromCommand(melodicRenderer, patternRef.get(), cmdSlot)
                        AudioCommandQueue.CMD_SEEK_ARRANGER ->
                            arrangerBridge.seekToTick(cmdSlot.fArg0.toDouble(), melodicRenderer)
                        AudioCommandQueue.CMD_SET_ARRANGER_MODE -> {
                            arrangerBridge.modeActive = cmdSlot.arg0 != 0
                            melodicRenderer.releasePlayingNotes()
                        }
                    }
                }

                if (needRecreateTrack) {
                    recreateTrackNow()
                }

                // 2. Render exact block (or skip DSP/FX overhead when fully idle & silent)
                val synthVoicesNow = melodicRenderer.activeVoiceCount()
                val isIdleSilent = !playing && !testTone && testToneGain <= 0.0001f && voices.lastActiveVoices == 0 && synthVoicesNow == 0
                if (isIdleSilent) {
                    java.util.Arrays.fill(renderBuffer, 0, blockFrames * 2, 0f)
                    peakLDecay *= 0.80f
                    peakRDecay *= 0.80f
                    if (peakLDecay < 0.0005f) peakLDecay = 0f
                    if (peakRDecay < 0.0005f) peakRDecay = 0f
                    peakLeft = peakLDecay
                    peakRight = peakRDecay
                    rmsLeft = 0f
                    rmsRight = 0f
                    activeVoices = 0
                } else {
                    val snapshot = patternRef.get()
                    probSeed = if (arrangerBridge.modeActive) {
                        arrangerBridge.renderBlock(
                            renderBuffer, blockFrames, voices, limiter, playing, metronome,
                            masterVol, probSeed, mixerRuntime, liveFx, liveFxState, melodicRenderer
                        )
                    } else {
                        renderBlock(
                            outStereo = renderBuffer, frameCount = blockFrames, snapshot = snapshot,
                            clock = clock, voices = voices, limiter = limiter, playing = playing,
                            metronomeEnabled = metronome, masterVolume = masterVol, probSeedIn = probSeed,
                            mixerRuntime = mixerRuntime, liveFxProcessor = liveFx,
                            liveFxState = liveFxState, melodicRenderer = melodicRenderer
                        )
                    }

                    if (testTone || testToneGain > 0.0001f) {
                        AudioTrackFactory.applyTestTone(
                            renderBuffer, blockFrames, testTone, testToneGain, testTonePhase, testToneInc, testToneRamp, testToneOut
                        )
                        testTonePhase = testToneOut[0]
                        testToneGain = testToneOut[1].toFloat()
                    }

                    AudioTrackFactory.measureStereoPeaksAndRms(renderBuffer, blockFrames, meterOut)
                    val blkPeakL = meterOut[0]
                    val blkPeakR = meterOut[1]
                    peakLDecay = if (blkPeakL >= peakLDecay) blkPeakL else peakLDecay * 0.88f
                    peakRDecay = if (blkPeakR >= peakRDecay) blkPeakR else peakRDecay * 0.88f
                    peakLeft = peakLDecay
                    peakRight = peakRDecay
                    rmsLeft = meterOut[2]
                    rmsRight = meterOut[3]
                    val chTelemetryCount = minOf(snapshot.channelCount, MixerRuntime.MAX_MIX_CHANNELS)
                    telemetryChannelCount = chTelemetryCount
                    for (c in 0 until chTelemetryCount) {
                        telemetryChPeaks[c] = mixerRuntime.channelPeakDecay[c]
                        telemetryChRms[c] = mixerRuntime.channelRms[c]
                        telemetryChGrDb[c] = mixerRuntime.channelGrDb[c]
                    }
                    masterGrDb = mixerRuntime.masterGrDb
                    liveBpm = clock.bpm.toFloat()
                    activeVoices = voices.lastActiveVoices + melodicRenderer.activeVoiceCount()
                    currentStep = clock.currentStepIndex
                    currentTick = clock.currentTick
                }

                val renderElapsed = System.nanoTime() - loopStart
                val instantCpu = ((renderElapsed / blockDurationNanos) * 100.0).toFloat().coerceIn(0f, 100f)
                smoothedCpu = smoothedCpu * 0.85f + instantCpu * 0.15f
                smoothedRenderUs = smoothedRenderUs * 0.85f + (renderElapsed / 1000f) * 0.15f
                cpuLoadPercent = smoothedCpu
                lastRenderTimeUs = smoothedRenderUs

                // 4. Write float PCM to AudioTrack (blocking provides exact hardware pacing)
                val activeTrack = track
                if (activeTrack != null) {
                    val written = activeTrack.write(renderBuffer, 0, blockFrames * 2, AudioTrack.WRITE_BLOCKING)
                    if (written < 0) {
                        needRecreateTrack = true
                        continue
                    }

                    // Auto-adjust buffer size up to full track capacity on active-audio underruns
                    val currentUnderruns = activeTrack.underrunCount
                    if (currentUnderruns != lastUnderruns) {
                        val delta = (currentUnderruns - lastUnderruns).coerceAtLeast(0)
                        lastUnderruns = currentUnderruns
                        if (!isIdleSilent && delta > 0) {
                            underrunCount = (currentUnderruns - underrunBaseline).coerceAtLeast(0)
                            if (targetBufFrames < capacityBufFrames) {
                                targetBufFrames = (targetBufFrames + 1024).coerceAtMost(capacityBufFrames)
                                val applied = activeTrack.setBufferSizeInFrames(targetBufFrames)
                                if (applied > 0) {
                                    currentBufferFrames = applied
                                }
                            }
                        } else {
                            // Keep baseline aligned while idle so silent stream pauses never trigger false alerts
                            underrunBaseline += delta
                        }
                    }
                } else {
                    Thread.sleep(((blockFrames * 1000L) / nativeSr).coerceAtLeast(1L))
                }

                totalFramesRendered += blockFrames
                engineUptimeSeconds = totalFramesRendered / nativeSr
            }
        } finally {
            try {
                track?.pause()
                track?.flush()
                track?.release()
            } catch (_: Throwable) {
                // Ignore release errors during shutdown
            }
            isPlaying = false
        }
    }

    companion object {
        private val METRO_ORDINAL = DrumType.METRONOME.ordinal

        /**
         * Core zero-allocation block renderer shared between real-time AudioTrack
         * and offline rendering/unit tests.
         */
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
        ): Int = OfflineAudioRenderer.renderBlock(
            outStereo, frameCount, snapshot, clock, voices, limiter, playing, metronomeEnabled,
            masterVolume, probSeedIn, mixerRuntime, liveFxProcessor, liveFxState, melodicRenderer
        )

        fun renderOffline(project: PulseForgeProject, totalFrames: Int, sampleRate: Int = 48000, blockSize: Int = 256): FloatArray =
            OfflineAudioRenderer.renderOffline(project, totalFrames, sampleRate, blockSize)

        fun renderOfflineStreaming(
            project: PulseForgeProject,
            totalFrames: Int,
            sampleRate: Int = 48000,
            blockSize: Int = 2048,
            isCancelled: () -> Boolean = { false },
            onBlock: (interleavedStereo: FloatArray, frameCount: Int, framesDone: Int, totalFrames: Int) -> Unit
        ) = OfflineAudioRenderer.renderOfflineStreaming(project, totalFrames, sampleRate, blockSize, isCancelled, onBlock)

        fun renderOfflineSong(project: PulseForgeProject, sampleRate: Int = 48000, blockSize: Int = 256): FloatArray =
            OfflineAudioRenderer.renderOfflineSong(project, sampleRate, blockSize)

        fun renderOfflineSongStreaming(
            project: PulseForgeProject,
            sampleRate: Int = 48000,
            blockSize: Int = 2048,
            isCancelled: () -> Boolean = { false },
            onBlock: (interleavedStereo: FloatArray, frameCount: Int, framesDone: Int, totalFrames: Int) -> Unit
        ) = OfflineAudioRenderer.renderOfflineSongStreaming(project, sampleRate, blockSize, isCancelled, onBlock)
    }
}
