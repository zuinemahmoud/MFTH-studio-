package com.example.pulseforge.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack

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
    val isBluetoothOutput: Boolean = false,
    val arrangerModeActive: Boolean = false,
    val arrangerTick: Double = 0.0,
    val arrangerBar: Int = 0,
    val arrangerTotalBars: Int = 16,
    val arrangerPositionSeconds: Double = 0.0,
    val arrangerDurationSeconds: Double = 0.0
)

internal object AudioTrackFactory {

    data class CreatedTrack(
        val track: AudioTrack?,
        val modeLabel: String
    )

    fun computeBlockFrames(nativeBurst: Int, stable: Boolean, bluetoothActive: Boolean): Int = when {
        bluetoothActive -> 1024 // ~21.3 ms @ 48k: headroom for Bluetooth A2DP
        stable -> 512 // ~10.7 ms @ 48k: smooth on phone speakers/wired
        else -> nativeBurst.coerceIn(256, 512)
    }

    fun computeTargetAndCapacity(nativeBurst: Int, stable: Boolean, bluetoothActive: Boolean): Pair<Int, Int> = when {
        bluetoothActive -> 8192 to 12288 // ~170 ms target, 256 ms ceiling
        stable -> 4096 to 8192 // ~85 ms target, 170 ms ceiling
        else -> (nativeBurst * 6).coerceIn(1536, 3072) to (nativeBurst * 10).coerceIn(3072, 6144)
    }

    fun createAudioTrack(
        sampleRate: Int,
        targetBufferFrames: Int,
        capacityBufferFrames: Int,
        stableMode: Boolean,
        bluetoothActive: Boolean
    ): CreatedTrack {
        val minBytes = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_STEREO,
            AudioFormat.ENCODING_PCM_FLOAT
        )
        if (minBytes <= 0) return CreatedTrack(null, "AudioTrack indisponible")

        val bytesPerFrame = 2 * 4 // stereo float32
        val desiredCapacityBytes = maxOf(minBytes, capacityBufferFrames * bytesPerFrame)
        val useLowLatency = !stableMode && !bluetoothActive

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
                .setBufferSizeInBytes(desiredCapacityBytes)
                .setPerformanceMode(
                    if (useLowLatency) AudioTrack.PERFORMANCE_MODE_LOW_LATENCY
                    else AudioTrack.PERFORMANCE_MODE_NONE
                )
                .build()

            if (track.state == AudioTrack.STATE_INITIALIZED) {
                track.setBufferSizeInFrames(targetBufferFrames.coerceAtLeast(minBytes / bytesPerFrame))
                val label = when {
                    bluetoothActive && stableMode -> "PCM Float · Stable · Bluetooth"
                    bluetoothActive -> "PCM Float · Tampon BT auto"
                    stableMode -> "PCM Float · Stable"
                    else -> "PCM Float · Basse latence"
                }
                CreatedTrack(track, label)
            } else {
                track.release()
                CreatedTrack(null, "AudioTrack non initialisé")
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
                    val label = if (bluetoothActive) "PCM Float · Standard · Bluetooth" else "PCM Float · Standard"
                    CreatedTrack(track, label)
                } else {
                    track.release()
                    CreatedTrack(null, "AudioTrack indisponible")
                }
            } catch (_: Throwable) {
                CreatedTrack(null, "AudioTrack indisponible")
            }
        }
    }

    fun applyTestTone(
        renderBuffer: FloatArray,
        blockFrames: Int,
        testTone: Boolean,
        testToneGainIn: Float,
        testTonePhaseIn: Double,
        testToneInc: Double,
        testToneRamp: Float,
        outPhaseAndGain: DoubleArray
    ) {
        var gain = testToneGainIn
        var phase = testTonePhaseIn
        val targetGain = if (testTone) 0.25f else 0f
        var fi = 0
        while (fi < blockFrames) {
            if (gain < targetGain) {
                gain = (gain + testToneRamp).coerceAtMost(targetGain)
            } else if (gain > targetGain) {
                gain = (gain - testToneRamp).coerceAtLeast(targetGain)
            }
            val sample = (kotlin.math.sin(phase).toFloat() * gain)
            phase += testToneInc
            if (phase >= 2.0 * kotlin.math.PI) phase -= 2.0 * kotlin.math.PI
            val idx = fi * 2
            renderBuffer[idx] = com.example.pulseforge.synth.FastDspMath.sanitize(renderBuffer[idx] + sample).coerceIn(-0.98f, 0.98f)
            renderBuffer[idx + 1] = com.example.pulseforge.synth.FastDspMath.sanitize(renderBuffer[idx + 1] + sample).coerceIn(-0.98f, 0.98f)
            fi++
        }
        outPhaseAndGain[0] = phase
        outPhaseAndGain[1] = gain.toDouble()
    }

    fun measureStereoPeaksAndRms(renderBuffer: FloatArray, blockFrames: Int, outFour: FloatArray) {
        var blkPeakL = 0f
        var blkPeakR = 0f
        var sumSqL = 0f
        var sumSqR = 0f
        var i = 0
        val n = blockFrames * 2
        while (i < n) {
            val l = renderBuffer[i]
            val r = renderBuffer[i + 1]
            val al = kotlin.math.abs(l)
            val ar = kotlin.math.abs(r)
            if (al > blkPeakL) blkPeakL = al
            if (ar > blkPeakR) blkPeakR = ar
            sumSqL += l * l
            sumSqR += r * r
            i += 2
        }
        outFour[0] = blkPeakL
        outFour[1] = blkPeakR
        outFour[2] = kotlin.math.sqrt(sumSqL / blockFrames)
        outFour[3] = kotlin.math.sqrt(sumSqR / blockFrames)
    }

    fun buildTelemetrySnapshot(
        isPlaying: Boolean,
        sampleRateHz: Int,
        burstFrames: Int,
        currentBufferFrames: Int,
        cpuLoadPercent: Float,
        underrunCount: Int,
        activeVoices: Int,
        currentStep: Int,
        currentTick: Double,
        peakLeft: Float,
        peakRight: Float,
        rmsLeft: Float,
        rmsRight: Float,
        telemetryChPeaks: FloatArray,
        telemetryChRms: FloatArray,
        telemetryChGrDb: FloatArray,
        telemetryChannelCount: Int,
        masterGrDb: Float,
        liveBpm: Float,
        engineUptimeSeconds: Long,
        engineModeLabel: String,
        testToneActive: Boolean,
        stableBufferMode: Boolean,
        lastRenderTimeUs: Float,
        isBluetoothOutput: Boolean,
        arrangerModeActive: Boolean = false,
        arrangerTick: Double = 0.0,
        arrangerBar: Int = 0,
        arrangerTotalBars: Int = 16,
        arrangerPositionSeconds: Double = 0.0,
        arrangerDurationSeconds: Double = 0.0
    ): AudioTelemetrySnapshot {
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
            isBluetoothOutput = isBluetoothOutput,
            arrangerModeActive = arrangerModeActive,
            arrangerTick = arrangerTick,
            arrangerBar = arrangerBar,
            arrangerTotalBars = arrangerTotalBars,
            arrangerPositionSeconds = arrangerPositionSeconds,
            arrangerDurationSeconds = arrangerDurationSeconds
        )
    }

    fun triggerDrumFromCommand(
        voices: com.example.pulseforge.synth.DrumVoicePool,
        snap: com.example.pulseforge.sequencer.PatternSnapshot,
        cmdSlot: AudioCommandQueue.CommandSlot,
        metroOrdinal: Int
    ) {
        val pan = (cmdSlot.arg1 / 10000f) - 1f
        var matchedCh = -1
        if (cmdSlot.arg0 != metroOrdinal) {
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
            channelIndex = matchedCh,
            pitchSemitones = if (matchedCh in snap.channelPitchSemitones.indices) snap.channelPitchSemitones[matchedCh] else 0f,
            decayScale = if (matchedCh in snap.channelDecayScale.indices) snap.channelDecayScale[matchedCh] else 1.0f
        )
    }

    fun triggerNoteFromCommand(
        melodicRenderer: MelodicTrackRenderer,
        snap: com.example.pulseforge.sequencer.PatternSnapshot,
        cmdSlot: AudioCommandQueue.CommandSlot
    ) {
        val midi = cmdSlot.arg0.coerceIn(0, 127)
        val packed = cmdSlot.arg1
        val channelIdx = packed shr 16
        val panQuantized = packed and 0xFFFF
        val pan = ((panQuantized / 10000f) - 1f).coerceIn(-1f, 1f)
        val synthParams = if (channelIdx in 0 until snap.noteTrackCount) {
            snap.noteTrackParams[channelIdx]
        } else if (snap.noteTrackCount > 0) {
            snap.noteTrackParams[0]
        } else {
            com.example.pulseforge.synth.SynthParams()
        }
        melodicRenderer.triggerAuditionNote(
            midiNote = midi,
            velocity = cmdSlot.fArg0.coerceIn(0.05f, 1f),
            channelVolume = cmdSlot.fArg1.coerceIn(0f, 1.25f),
            pan = pan,
            params = synthParams
        )
    }
}
