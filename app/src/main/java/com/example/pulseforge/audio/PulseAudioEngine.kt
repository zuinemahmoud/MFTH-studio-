package com.example.pulseforge.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Process
import com.example.pulseforge.model.DrumType
import com.example.pulseforge.model.PulseForgeProject
import com.example.pulseforge.sequencer.PatternSnapshot
import com.example.pulseforge.synth.DrumVoicePool
import com.example.pulseforge.synth.FastDspMath
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Snapshot of real-time audio telemetry exposed to the UI monitor.
 */
data class AudioTelemetrySnapshot(
    val isPlaying: Boolean = false,
    val sampleRateHz: Int = 48000,
    val burstFrames: Int = 192,
    val bufferFrames: Int = 384,
    val estimatedLatencyMs: Float = 8.0f,
    val cpuLoadPercent: Float = 0f,
    val underrunCount: Int = 0,
    val activeVoices: Int = 0,
    val currentStep: Int = 0,
    val currentTick: Double = 0.0,
    val peakLeft: Float = 0f,
    val peakRight: Float = 0f,
    val rmsLeft: Float = 0f,
    val rmsRight: Float = 0f,
    val uptimeSeconds: Long = 0L,
    val engineModeLabel: String = "AudioTrack Low-Latency Float"
)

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
    private val running = AtomicBoolean(false)
    private var audioThread: Thread? = null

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
    @Volatile var engineUptimeSeconds: Long = 0L
        private set
    @Volatile var engineModeLabel: String = "Initialisation…"
        private set

    // Initial state cached for thread startup
    @Volatile private var pendingBpm: Float = initialProject.bpm
    @Volatile private var pendingSwing: Float = initialProject.swing
    @Volatile private var pendingMasterVol: Float = initialProject.masterVolume
    @Volatile private var pendingMetronome: Boolean = initialProject.metronomeEnabled

    private val probSeedLock = 0x51F7D29B

    fun startEngine() {
        if (running.getAndSet(true)) return
        val thread = Thread(::runAudioLoop, "PulseForgeAudioThread")
        thread.isDaemon = true
        thread.priority = Thread.MAX_PRIORITY
        audioThread = thread
        thread.start()
    }

    fun stopEngine() {
        if (!running.getAndSet(false)) return
        try {
            audioThread?.join(500)
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
        }
        audioThread = null
    }

    fun play() {
        commandQueue.enqueue(AudioCommandQueue.CMD_PLAY)
    }

    fun pause() {
        commandQueue.enqueue(AudioCommandQueue.CMD_PAUSE)
    }

    fun stop() {
        commandQueue.enqueue(AudioCommandQueue.CMD_STOP)
    }

    fun setBpm(bpm: Float) {
        pendingBpm = bpm
        commandQueue.enqueue(AudioCommandQueue.CMD_SET_BPM, fa0 = bpm)
    }

    fun setSwing(swing: Float) {
        pendingSwing = swing
        commandQueue.enqueue(AudioCommandQueue.CMD_SET_SWING, fa0 = swing)
    }

    fun setMasterVolume(volume: Float) {
        pendingMasterVol = volume
        commandQueue.enqueue(AudioCommandQueue.CMD_SET_MASTER_VOL, fa0 = volume)
    }

    fun setMetronomeEnabled(enabled: Boolean) {
        pendingMetronome = enabled
        commandQueue.enqueue(AudioCommandQueue.CMD_SET_METRONOME, a0 = if (enabled) 1 else 0)
    }

    fun triggerDrum(drumType: DrumType, velocity: Float = 0.92f, channelVolume: Float = 0.9f, pan: Float = 0f) {
        val panQuantized = ((pan.coerceIn(-1f, 1f) + 1f) * 10000f).toInt()
        commandQueue.enqueue(
            AudioCommandQueue.CMD_TRIGGER_DRUM,
            a0 = drumType.ordinal,
            a1 = panQuantized,
            fa0 = velocity,
            fa1 = channelVolume
        )
    }

    fun publishPattern(project: PulseForgeProject) {
        patternRef.set(PatternSnapshot.fromProject(project))
    }

    fun readTelemetry(): AudioTelemetrySnapshot {
        val sr = sampleRateHz.coerceAtLeast(8000)
        val latencyMs = (currentBufferFrames.toFloat() / sr.toFloat()) * 1000f
        return AudioTelemetrySnapshot(
            isPlaying = isPlaying,
            sampleRateHz = sr,
            burstFrames = burstFrames,
            bufferFrames = currentBufferFrames,
            estimatedLatencyMs = latencyMs,
            cpuLoadPercent = cpuLoadPercent,
            underrunCount = underrunCount,
            activeVoices = activeVoices,
            currentStep = currentStep,
            currentTick = currentTick,
            peakLeft = peakLeft,
            peakRight = peakRight,
            rmsLeft = rmsLeft,
            rmsRight = rmsRight,
            uptimeSeconds = engineUptimeSeconds,
            engineModeLabel = engineModeLabel
        )
    }

    private fun queryNativeAudioParams(): Pair<Int, Int> {
        val audioManager = context?.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val sr = audioManager?.getProperty(AudioManager.PROPERTY_OUTPUT_SAMPLE_RATE)?.toIntOrNull()
            ?.takeIf { it in 16000..192000 } ?: 48000
        val fpb = audioManager?.getProperty(AudioManager.PROPERTY_OUTPUT_FRAMES_PER_BUFFER)?.toIntOrNull()
            ?.takeIf { it in 32..4096 } ?: 192
        return sr to fpb
    }

    private fun createAudioTrack(sampleRate: Int, bufferFrames: Int): AudioTrack? {
        val minBytes = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_STEREO,
            AudioFormat.ENCODING_PCM_FLOAT
        )
        if (minBytes <= 0) return null

        val bytesPerFrame = 2 * 4 // stereo float32
        val targetBytes = maxOf(minBytes, bufferFrames * bytesPerFrame)

        return try {
            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                        .build()
                )
                .setTransferMode(AudioTrack.MODE_STREAM)
                .setBufferSizeInBytes(targetBytes)
                .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
                .build()
            if (track.state == AudioTrack.STATE_INITIALIZED) {
                engineModeLabel = "PCM Float · Basse latence"
                track
            } else {
                track.release()
                null
            }
        } catch (_: Throwable) {
            // Fallback without low-latency hint on older emulators/ROMs
            try {
                val track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                            .build()
                    )
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .setBufferSizeInBytes(maxOf(minBytes * 2, bufferFrames * bytesPerFrame * 2))
                    .build()
                if (track.state == AudioTrack.STATE_INITIALIZED) {
                    engineModeLabel = "PCM Float · Standard"
                    track
                } else {
                    track.release()
                    null
                }
            } catch (_: Throwable) {
                engineModeLabel = "AudioTrack indisponible"
                null
            }
        }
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

        var bufferMultiplier = 2
        val maxBufferMultiplier = 8
        val initialBufferFrames = nativeBurst * bufferMultiplier

        val track = createAudioTrack(nativeSr, initialBufferFrames)
        val actualBufFrames = track?.bufferSizeInFrames ?: initialBufferFrames
        currentBufferFrames = actualBufFrames

        val blockFrames = nativeBurst.coerceIn(128, 512)
        val renderBuffer = FloatArray(blockFrames * 2)

        val clock = SampleClock(
            sampleRate = nativeSr.toDouble(),
            bpm = pendingBpm.toDouble(),
            swing = pendingSwing,
            stepCount = patternRef.get().stepCount
        )
        val voices = DrumVoicePool(maxVoices = 64, sampleRate = nativeSr.toFloat())
        val limiter = MasterLimiter(sampleRate = nativeSr.toFloat())
        val cmdSlot = AudioCommandQueue.CommandSlot()

        var playing = false
        var masterVol = pendingMasterVol
        var metronome = pendingMetronome
        var probSeed = probSeedLock
        var lastUnderruns = track?.underrunCount ?: 0
        var totalFramesRendered = 0L
        var peakLDecay = 0f
        var peakRDecay = 0f

        val blockDurationNanos = (blockFrames.toDouble() / nativeSr.toDouble()) * 1_000_000_000.0
        var smoothedCpu = 0f

        track?.play()

        try {
            while (running.get()) {
                val loopStart = System.nanoTime()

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
                        }
                        AudioCommandQueue.CMD_STOP -> {
                            playing = false
                            isPlaying = false
                            clock.reset()
                            voices.resetAll()
                            limiter.reset()
                            currentStep = 0
                            currentTick = 0.0
                        }
                        AudioCommandQueue.CMD_SET_BPM -> clock.setBpm(cmdSlot.fArg0.toDouble())
                        AudioCommandQueue.CMD_SET_SWING -> clock.setSwing(cmdSlot.fArg0)
                        AudioCommandQueue.CMD_SET_MASTER_VOL -> masterVol = cmdSlot.fArg0.coerceIn(0f, 1.25f)
                        AudioCommandQueue.CMD_SET_METRONOME -> metronome = cmdSlot.arg0 != 0
                        AudioCommandQueue.CMD_TRIGGER_DRUM -> {
                            val pan = (cmdSlot.arg1 / 10000f) - 1f
                            voices.trigger(
                                drumTypeOrdinal = cmdSlot.arg0,
                                vel = cmdSlot.fArg0,
                                channelVolume = cmdSlot.fArg1,
                                pan = pan.coerceIn(-1f, 1f)
                            )
                        }
                    }
                }

                // 2. Render exact block using shared DSP engine method
                val snapshot = patternRef.get()
                probSeed = renderBlock(
                    outStereo = renderBuffer,
                    frameCount = blockFrames,
                    snapshot = snapshot,
                    clock = clock,
                    voices = voices,
                    limiter = limiter,
                    playing = playing,
                    metronomeEnabled = metronome,
                    masterVolume = masterVol,
                    probSeedIn = probSeed
                )

                // 3. Compute metering without allocating
                var blkPeakL = 0f
                var blkPeakR = 0f
                var sumSqL = 0f
                var sumSqR = 0f
                var i = 0
                val n = blockFrames * 2
                while (i < n) {
                    val l = renderBuffer[i]
                    val r = renderBuffer[i + 1]
                    val al = abs(l)
                    val ar = abs(r)
                    if (al > blkPeakL) blkPeakL = al
                    if (ar > blkPeakR) blkPeakR = ar
                    sumSqL += l * l
                    sumSqR += r * r
                    i += 2
                }

                peakLDecay = if (blkPeakL >= peakLDecay) blkPeakL else peakLDecay * 0.88f
                peakRDecay = if (blkPeakR >= peakRDecay) blkPeakR else peakRDecay * 0.88f
                peakLeft = peakLDecay
                peakRight = peakRDecay
                rmsLeft = sqrt(sumSqL / blockFrames)
                rmsRight = sqrt(sumSqR / blockFrames)
                activeVoices = voices.lastActiveVoices
                currentStep = clock.currentStepIndex
                currentTick = clock.currentTick

                val renderElapsed = System.nanoTime() - loopStart
                val instantCpu = ((renderElapsed / blockDurationNanos) * 100.0).toFloat().coerceIn(0f, 100f)
                smoothedCpu = smoothedCpu * 0.85f + instantCpu * 0.15f
                cpuLoadPercent = smoothedCpu

                // 4. Write float PCM to AudioTrack (blocking provides exact hardware pacing)
                if (track != null) {
                    val written = track.write(renderBuffer, 0, blockFrames * 2, AudioTrack.WRITE_BLOCKING)
                    if (written < 0) {
                        // Recover silently if device audio route changed
                        continue
                    }

                    // Auto-adjust buffer size on underruns
                    val currentUnderruns = track.underrunCount
                    if (currentUnderruns != lastUnderruns) {
                        lastUnderruns = currentUnderruns
                        underrunCount = currentUnderruns
                        if (bufferMultiplier < maxBufferMultiplier) {
                            bufferMultiplier++
                            val desired = nativeBurst * bufferMultiplier
                            val applied = track.setBufferSizeInFrames(desired)
                            if (applied > 0) {
                                currentBufferFrames = applied
                            }
                        }
                    }
                } else {
                    // Without AudioTrack (should never happen on real Android), pace cleanly to avoid spin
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
         *
         * Returns updated PRNG seed.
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
            probSeedIn: Int
        ): Int {
            // Clear buffer cleanly
            val totalFloats = frameCount * 2
            var z = 0
            while (z < totalFloats) {
                outStereo[z] = 0f
                z++
            }

            var seed = probSeedIn
            clock.setStepCount(snapshot.stepCount)

            if (!playing) {
                voices.renderAdditive(outStereo, 0, frameCount, snapshot.channelMutedEffective, snapshot.channelCount)
                limiter.processBlock(outStereo, frameCount, masterVolume)
                return seed
            }

            // Sample-accurate sub-block rendering: whenever a step triggers, flush voices up to that sample
            var segmentStart = 0
            for (f in 0 until frameCount) {
                val triggeredStep = clock.advanceOneSample()
                if (triggeredStep >= 0) {
                    if (f > segmentStart) {
                        voices.renderAdditive(
                            outStereo,
                            segmentStart,
                            f - segmentStart,
                            snapshot.channelMutedEffective,
                            snapshot.channelCount
                        )
                        segmentStart = f
                    }

                    // Metronome click on quarter notes (steps 0, 4, 8, 12, ...)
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

                    // Trigger all active channels at triggeredStep (honoring step probability)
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
                            channelIndex = c
                        )
                    }
                }
            }

            if (frameCount > segmentStart) {
                voices.renderAdditive(
                    outStereo,
                    segmentStart,
                    frameCount - segmentStart,
                    snapshot.channelMutedEffective,
                    snapshot.channelCount
                )
            }

            limiter.processBlock(outStereo, frameCount, masterVolume)
            return seed
        }

        /**
         * Offline renderer using the exact same DSP path as the live engine.
         * Ideal for export, resampling (Phase 5), and deterministic DSP unit tests.
         */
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
            val voices = DrumVoicePool(maxVoices = 64, sampleRate = sampleRate.toFloat())
            val limiter = MasterLimiter(sampleRate = sampleRate.toFloat())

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
                    probSeedIn = seed
                )
                System.arraycopy(block, 0, out, framesDone * 2, n * 2)
                framesDone += n
            }
            return out
        }
    }
}
