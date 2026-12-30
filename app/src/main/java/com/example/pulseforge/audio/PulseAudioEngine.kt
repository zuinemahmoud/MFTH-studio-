package com.example.pulseforge.audio

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Build
import android.os.Process
import com.example.pulseforge.core.ErrorJournal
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
    val channelPeaks: FloatArray = FloatArray(0),
    val channelRms: FloatArray = FloatArray(0),
    val channelGrDb: FloatArray = FloatArray(0),
    val masterGrDb: Float = 0f,
    val liveBpm: Float = 122f,
    val uptimeSeconds: Long = 0L,
    val engineModeLabel: String = "AudioTrack Low-Latency Float",
    val testToneActive: Boolean = false,
    val stableBufferMode: Boolean = true,
    val renderTimeUs: Float = 0f,
    val usedMemoryMb: Int = 0,
    val maxMemoryMb: Int = 0,
    val isBluetoothOutput: Boolean = false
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
    private var focusRequest: AudioFocusRequest? = null
    private var deviceCallback: AudioDeviceCallback? = null
    private var noisyReceiver: BroadcastReceiver? = null

    private val focusListener = AudioManager.OnAudioFocusChangeListener { change ->
        when (change) {
            AudioManager.AUDIOFOCUS_LOSS,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                if (isPlaying) {
                    ErrorJournal.logInfo("AudioFocus", "Pause auto suite perte AudioFocus ($change)")
                    commandQueue.enqueue(AudioCommandQueue.CMD_PAUSE)
                }
            }
        }
    }

    fun startEngine() {
        if (running.getAndSet(true)) return
        registerSystemAudioObservers()
        val thread = Thread(::runAudioLoop, "PulseForgeAudioThread")
        thread.isDaemon = true
        thread.priority = Thread.MAX_PRIORITY
        audioThread = thread
        thread.start()
    }

    fun stopEngine() {
        if (!running.getAndSet(false)) return
        unregisterSystemAudioObservers()
        abandonAudioFocus()
        try {
            audioThread?.join(500)
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
        }
        audioThread = null
    }

    fun play() {
        if (!requestAudioFocus()) {
            ErrorJournal.logWarn("AudioFocus", "Focus audio refusé par le système")
            return
        }
        commandQueue.enqueue(AudioCommandQueue.CMD_PLAY)
    }

    fun pause() {
        commandQueue.enqueue(AudioCommandQueue.CMD_PAUSE)
    }

    fun stop() {
        commandQueue.enqueue(AudioCommandQueue.CMD_STOP)
        abandonAudioFocus()
    }

    private fun requestAudioFocus(): Boolean {
        val am = context?.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return true
        return try {
            val req = focusRequest ?: AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                .setAcceptsDelayedFocusGain(true)
                .setOnAudioFocusChangeListener(focusListener)
                .build()
                .also { focusRequest = it }
            am.requestAudioFocus(req) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        } catch (t: Throwable) {
            ErrorJournal.logWarn("AudioFocus", "Exception AudioFocus (${t.message})")
            true
        }
    }

    private fun abandonAudioFocus() {
        val am = context?.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        val req = focusRequest ?: return
        try {
            am.abandonAudioFocusRequest(req)
        } catch (_: Throwable) {
        }
    }

    private fun registerSystemAudioObservers() {
        val ctx = context ?: return
        val am = ctx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        if (am != null && deviceCallback == null) {
            val cb = object : AudioDeviceCallback() {
                override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
                    routeDirty = true
                }

                override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
                    routeDirty = true
                }
            }
            try {
                am.registerAudioDeviceCallback(cb, null)
                deviceCallback = cb
            } catch (_: Throwable) {
            }
        }
        if (noisyReceiver == null) {
            val receiver = object : BroadcastReceiver() {
                override fun onReceive(c: Context?, intent: Intent?) {
                    if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY && isPlaying) {
                        ErrorJournal.logInfo("AudioRoute", "Casque débranché — pause auto sécurisée")
                        commandQueue.enqueue(AudioCommandQueue.CMD_PAUSE)
                    }
                }
            }
            try {
                val filter = IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    ctx.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
                } else {
                    @Suppress("DEPRECATION")
                    ctx.registerReceiver(receiver, filter)
                }
                noisyReceiver = receiver
            } catch (_: Throwable) {
            }
        }
    }

    private fun unregisterSystemAudioObservers() {
        val ctx = context ?: return
        val am = ctx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        deviceCallback?.let { cb ->
            try {
                am?.unregisterAudioDeviceCallback(cb)
            } catch (_: Throwable) {
            }
            deviceCallback = null
        }
        noisyReceiver?.let { recv ->
            try {
                ctx.unregisterReceiver(recv)
            } catch (_: Throwable) {
            }
            noisyReceiver = null
        }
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

    fun panic() {
        commandQueue.enqueue(AudioCommandQueue.CMD_PANIC)
    }

    fun setTestToneEnabled(enabled: Boolean) {
        testToneActive = enabled
        commandQueue.enqueue(AudioCommandQueue.CMD_SET_TEST_TONE, a0 = if (enabled) 1 else 0)
    }

    fun resetUnderruns() {
        commandQueue.enqueue(AudioCommandQueue.CMD_RESET_UNDERRUNS)
    }

    fun setStableBufferMode(stable: Boolean) {
        pendingStableMode = stable
        stableBufferMode = stable
        commandQueue.enqueue(AudioCommandQueue.CMD_SET_BUFFER_MODE, a0 = if (stable) 1 else 0)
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
        val count = telemetryChannelCount.coerceIn(0, MixerRuntime.MAX_MIX_CHANNELS)
        val rt = Runtime.getRuntime()
        val usedMb = ((rt.totalMemory() - rt.freeMemory()) / (1024L * 1024L)).toInt().coerceAtLeast(0)
        val maxMb = (rt.maxMemory() / (1024L * 1024L)).toInt().coerceAtLeast(1)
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
            channelPeaks = telemetryChPeaks.copyOf(count),
            channelRms = telemetryChRms.copyOf(count),
            channelGrDb = telemetryChGrDb.copyOf(count),
            masterGrDb = masterGrDb,
            liveBpm = liveBpm,
            uptimeSeconds = engineUptimeSeconds,
            engineModeLabel = engineModeLabel,
            testToneActive = testToneActive,
            stableBufferMode = stableBufferMode,
            renderTimeUs = lastRenderTimeUs,
            usedMemoryMb = usedMb,
            maxMemoryMb = maxMb,
            isBluetoothOutput = isBluetoothOutput
        )
    }

    private fun isBtAudioDevice(dev: AudioDeviceInfo?): Boolean {
        if (dev == null) return false
        return when (dev.type) {
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
            AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
            AudioDeviceInfo.TYPE_BLE_HEADSET,
            AudioDeviceInfo.TYPE_BLE_SPEAKER,
            AudioDeviceInfo.TYPE_BLE_BROADCAST,
            AudioDeviceInfo.TYPE_HEARING_AID -> true
            else -> false
        }
    }

    private fun detectBluetoothOutput(track: AudioTrack? = null): Boolean {
        val routed = try { track?.routedDevice } catch (_: Throwable) { null }
        if (routed != null) {
            return isBtAudioDevice(routed)
        }
        val am = context?.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return false
        return try {
            am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).any { isBtAudioDevice(it) }
        } catch (_: Throwable) {
            false
        }
    }

    private fun queryNativeAudioParams(): Pair<Int, Int> {
        val audioManager = context?.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val sr = audioManager?.getProperty(AudioManager.PROPERTY_OUTPUT_SAMPLE_RATE)?.toIntOrNull()
            ?.takeIf { it in 16000..192000 } ?: 48000
        val fpb = audioManager?.getProperty(AudioManager.PROPERTY_OUTPUT_FRAMES_PER_BUFFER)?.toIntOrNull()
            ?.takeIf { it in 32..4096 } ?: 192
        return sr to fpb
    }

    private fun createAudioTrack(
        sampleRate: Int,
        targetBufferFrames: Int,
        capacityBufferFrames: Int,
        stableMode: Boolean,
        bluetoothActive: Boolean
    ): AudioTrack? {
        val minBytes = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_STEREO,
            AudioFormat.ENCODING_PCM_FLOAT
        )
        if (minBytes <= 0) return null

        val bytesPerFrame = 2 * 4 // stereo float32
        val desiredCapacityBytes = maxOf(minBytes, capacityBufferFrames * bytesPerFrame)
        val useLowLatency = !stableMode && !bluetoothActive

        return try {
            val builder = AudioTrack.Builder()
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
                .setBufferSizeInBytes(desiredCapacityBytes)
                .setPerformanceMode(
                    if (useLowLatency) AudioTrack.PERFORMANCE_MODE_LOW_LATENCY
                    else AudioTrack.PERFORMANCE_MODE_NONE
                )

            val track = builder.build()
            if (track.state == AudioTrack.STATE_INITIALIZED) {
                track.setBufferSizeInFrames(targetBufferFrames.coerceAtLeast(minBytes / bytesPerFrame))
                engineModeLabel = when {
                    bluetoothActive && stableMode -> "PCM Float · Stable · Bluetooth"
                    bluetoothActive -> "PCM Float · Tampon BT auto"
                    stableMode -> "PCM Float · Stable"
                    else -> "PCM Float · Basse latence"
                }
                track
            } else {
                track.release()
                null
            }
        } catch (_: Throwable) {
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
                    .setBufferSizeInBytes(maxOf(minBytes * 2, capacityBufferFrames * bytesPerFrame))
                    .build()
                if (track.state == AudioTrack.STATE_INITIALIZED) {
                    engineModeLabel = if (bluetoothActive) "PCM Float · Standard · Bluetooth" else "PCM Float · Standard"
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

        var activeStableMode = pendingStableMode
        var activeBluetooth = detectBluetoothOutput()
        isBluetoothOutput = activeBluetooth
        stableBufferMode = activeStableMode

        fun computeBlockFrames(stable: Boolean, bt: Boolean): Int = when {
            bt -> 1024 // ~21.3 ms @ 48k: huge headroom for Bluetooth A2DP
            stable -> 512 // ~10.7 ms @ 48k: silky smooth on phone speakers/wired
            else -> nativeBurst.coerceIn(256, 512) // crisp low-latency without 4ms thrashing
        }

        fun computeTargetAndCapacity(stable: Boolean, bt: Boolean): Pair<Int, Int> = when {
            bt -> 8192 to 12288 // ~170 ms target, 256 ms ceiling
            stable -> 4096 to 8192 // ~85 ms target, 170 ms ceiling
            else -> (nativeBurst * 6).coerceIn(1536, 3072) to (nativeBurst * 10).coerceIn(3072, 6144)
        }

        var (targetBufFrames, capacityBufFrames) = computeTargetAndCapacity(activeStableMode, activeBluetooth)
        var track: AudioTrack? = createAudioTrack(nativeSr, targetBufFrames, capacityBufFrames, activeStableMode, activeBluetooth)
        currentBufferFrames = track?.bufferSizeInFrames ?: targetBufFrames

        val maxBlockFrames = 1024
        var blockFrames = computeBlockFrames(activeStableMode, activeBluetooth)
        val renderBuffer = FloatArray(maxBlockFrames * 2)

        val clock = SampleClock(
            sampleRate = nativeSr.toDouble(),
            bpm = pendingBpm.toDouble(),
            swing = pendingSwing,
            stepCount = patternRef.get().stepCount
        )
        val voices = DrumVoicePool(maxVoices = 32, sampleRate = nativeSr.toFloat())
        val limiter = MasterLimiter(sampleRate = nativeSr.toFloat())
        val mixerRuntime = MixerRuntime(sampleRate = nativeSr.toFloat(), maxBlockFrames = maxBlockFrames)
        val liveFx = LiveFxProcessor(sampleRate = nativeSr.toFloat())
        val cmdSlot = AudioCommandQueue.CommandSlot()

        var playing = false
        var masterVol = pendingMasterVol
        var metronome = pendingMetronome
        var testTone = false
        var testTonePhase = 0.0
        var testToneGain = 0f
        val testToneInc = (2.0 * kotlin.math.PI * 440.0) / nativeSr.toDouble()
        val testToneRamp = 1f / (nativeSr * 0.006f).coerceAtLeast(1f)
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
            val (tgt, cap) = computeTargetAndCapacity(activeStableMode, activeBluetooth)
            targetBufFrames = tgt
            capacityBufFrames = cap
            blockFrames = computeBlockFrames(activeStableMode, activeBluetooth)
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
                        }
                        AudioCommandQueue.CMD_STOP -> {
                            playing = false
                            isPlaying = false
                            clock.reset()
                            voices.resetAll()
                            mixerRuntime.reset()
                            liveFx.reset()
                            limiter.reset()
                            currentStep = 0
                            currentTick = 0.0
                        }
                        AudioCommandQueue.CMD_SET_BPM -> clock.setBpm(cmdSlot.fArg0.toDouble())
                        AudioCommandQueue.CMD_SET_SWING -> clock.setSwing(cmdSlot.fArg0)
                        AudioCommandQueue.CMD_SET_MASTER_VOL -> masterVol = cmdSlot.fArg0.coerceIn(0f, 1.25f)
                        AudioCommandQueue.CMD_SET_METRONOME -> metronome = cmdSlot.arg0 != 0
                        AudioCommandQueue.CMD_PANIC -> {
                            voices.resetAll()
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
                        AudioCommandQueue.CMD_TRIGGER_DRUM -> {
                            val pan = (cmdSlot.arg1 / 10000f) - 1f
                            val snap = patternRef.get()
                            var matchedCh = -1
                            if (cmdSlot.arg0 != METRO_ORDINAL) {
                                for (idx in 0 until snap.channelCount) {
                                    if (snap.channelTypeOrdinals[idx] == cmdSlot.arg0) {
                                        matchedCh = idx
                                        break
                                    }
                                }
                            }
                            voices.trigger(
                                drumTypeOrdinal = cmdSlot.arg0,
                                vel = cmdSlot.fArg0,
                                channelVolume = cmdSlot.fArg1,
                                pan = pan.coerceIn(-1f, 1f),
                                channelIndex = matchedCh
                            )
                        }
                    }
                }

                if (needRecreateTrack) {
                    recreateTrackNow()
                }

                // 2. Render exact block (or skip DSP/FX overhead when fully idle & silent)
                val isIdleSilent = !playing && !testTone && testToneGain <= 0.0001f && voices.lastActiveVoices == 0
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
                        probSeedIn = probSeed,
                        mixerRuntime = mixerRuntime,
                        liveFxProcessor = liveFx,
                        liveFxState = liveFxState
                    )

                    // Optional pure 440 Hz sine test tone (-12 dBFS, smooth fade in/out, zero alloc)
                    if (testTone || testToneGain > 0.0001f) {
                        val targetGain = if (testTone) 0.25f else 0f
                        var fi = 0
                        while (fi < blockFrames) {
                            if (testToneGain < targetGain) {
                                testToneGain = (testToneGain + testToneRamp).coerceAtMost(targetGain)
                            } else if (testToneGain > targetGain) {
                                testToneGain = (testToneGain - testToneRamp).coerceAtLeast(targetGain)
                            }
                            val sample = (kotlin.math.sin(testTonePhase).toFloat() * testToneGain)
                            testTonePhase += testToneInc
                            if (testTonePhase >= 2.0 * kotlin.math.PI) testTonePhase -= 2.0 * kotlin.math.PI
                            val idx = fi * 2
                            renderBuffer[idx] = FastDspMath.sanitize(renderBuffer[idx] + sample).coerceIn(-0.98f, 0.98f)
                            renderBuffer[idx + 1] = FastDspMath.sanitize(renderBuffer[idx + 1] + sample).coerceIn(-0.98f, 0.98f)
                            fi++
                        }
                    }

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
                    val chTelemetryCount = minOf(snapshot.channelCount, MixerRuntime.MAX_MIX_CHANNELS)
                    telemetryChannelCount = chTelemetryCount
                    for (c in 0 until chTelemetryCount) {
                        telemetryChPeaks[c] = mixerRuntime.channelPeakDecay[c]
                        telemetryChRms[c] = mixerRuntime.channelRms[c]
                        telemetryChGrDb[c] = mixerRuntime.channelGrDb[c]
                    }
                    masterGrDb = mixerRuntime.masterGrDb
                    liveBpm = clock.bpm.toFloat()
                    activeVoices = voices.lastActiveVoices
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
            probSeedIn: Int,
            mixerRuntime: MixerRuntime? = null,
            liveFxProcessor: LiveFxProcessor? = null,
            liveFxState: LiveFxState? = null
        ): Int {
            // Clear output buffer cleanly
            val totalFloats = frameCount * 2
            var z = 0
            while (z < totalFloats) {
                outStereo[z] = 0f
                z++
            }

            var seed = probSeedIn
            clock.setStepCount(snapshot.stepCount)

            if (mixerRuntime == null) {
                // Legacy flat render path
                if (!playing) {
                    voices.renderAdditive(outStereo, 0, frameCount, snapshot.channelMutedEffective, snapshot.channelCount)
                    limiter.processBlock(outStereo, frameCount, masterVolume)
                    return seed
                }
                var segmentStart = 0
                for (f in 0 until frameCount) {
                    val triggeredStep = clock.advanceOneSample()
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
                }
                if (frameCount > segmentStart) {
                    voices.renderAdditive(outStereo, segmentStart, frameCount - segmentStart, snapshot.channelMutedEffective, snapshot.channelCount)
                }
                limiter.processBlock(outStereo, frameCount, masterVolume)
                return seed
            }

            // Full per-channel mixer, FX, sidechain, send buses & automation path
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
                mixerRuntime.processAndSum(outStereo, frameCount, snapshot, clock.bpm.toFloat())
                limiter.processBlock(outStereo, frameCount, masterVolume)
                return seed
            }

            var segmentStart = 0
            for (f in 0 until frameCount) {
                val triggeredStep = clock.advanceOneSample()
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
                    channelIndex = c
                )
            }
            return seed
        }

        /**
         * Offline renderer using the exact same DSP path (including mixer, FX & automations)
         * as the live engine.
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
            val voices = DrumVoicePool(maxVoices = 32, sampleRate = sampleRate.toFloat())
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
                    mixerRuntime = mixerRuntime
                )
                System.arraycopy(block, 0, out, framesDone * 2, n * 2)
                framesDone += n
            }
            return out
        }

        /**
         * Block-by-block streaming offline renderer reusing the exact same DSP path
         * (mixer, FX & automations) without allocating the full song in memory.
         */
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
                    mixerRuntime = mixerRuntime
                )
                onBlock(block, n, framesDone + n, totalFrames)
                framesDone += n
            }
        }

        /**
         * Continuous offline renderer for multi-pattern Song Mode arrangements.
         * Keeps a single voice pool, limiter, and mixer FX bus alive across section
         * boundaries so reverb/delay tails carry naturally between patterns.
         */
        fun renderOfflineSong(
            project: PulseForgeProject,
            sampleRate: Int = 48000,
            blockSize: Int = 256
        ): FloatArray {
            val totalFrames = com.example.pulseforge.sequencer.SongRenderPlan.totalSongFrames(project, sampleRate)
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
            val totalFrames = com.example.pulseforge.sequencer.SongRenderPlan.totalSongFrames(project, sampleRate)
            val tailFrames = com.example.pulseforge.sequencer.SongRenderPlan.tailFrameCount(project, sampleRate)

            val voices = DrumVoicePool(maxVoices = 32, sampleRate = sampleRate.toFloat())
            val limiter = MasterLimiter(sampleRate = sampleRate.toFloat())
            val mixerRuntime = MixerRuntime(sampleRate = sampleRate.toFloat(), maxBlockFrames = safeBlock)

            var framesDone = 0
            var seed = 0x51F7D29B
            for (section in sections) {
                if (isCancelled() || framesDone >= totalFrames) break
                val sectionProj = project.copy(activePatternId = section.id)
                val snapshot = PatternSnapshot.fromProject(sectionProj)
                val clock = SampleClock(
                    sampleRate = sampleRate.toDouble(),
                    bpm = project.bpm.toDouble(),
                    swing = project.swing,
                    stepCount = snapshot.stepCount
                )
                val sectionFrames = com.example.pulseforge.sequencer.SongRenderPlan
                    .sectionFrameCount(snapshot.stepCount, project.bpm, sampleRate)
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
                        mixerRuntime = mixerRuntime
                    )
                    framesDone += n
                    sectionDone += n
                    onBlock(block, n, framesDone, totalFrames)
                }
            }

            // Render reverb/delay tail silently without triggering new steps
            val tailRemaining = minOf(tailFrames, totalFrames - framesDone)
            if (tailRemaining > 0 && !isCancelled()) {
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
                        mixerRuntime = mixerRuntime
                    )
                    framesDone += n
                    tailDone += n
                    onBlock(block, n, framesDone, totalFrames)
                }
            }
        }
    }
}
