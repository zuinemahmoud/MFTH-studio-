package com.example.pulseforge.mastering

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.example.pulseforge.model.SampleBuffer
import kotlin.math.pow

enum class AbMonitorSource {
    ORIGINAL,
    MASTER,
    REFERENCE,
    DIFFERENCE
}

/**
 * Latency-compensated stereo A/B player supporting:
 * - Instant switching between Original (A), Master (B), Reference (loudness-matched), and Difference (B - A)
 * - Playback-only MonitorSimulator (Phone, Earbuds, Car, Club, Mono) — NEVER applied to exports.
 */
class MasteringAbPlayer {
    @Volatile private var playThread: Thread? = null
    @Volatile private var running = false
    @Volatile var monitorSource: AbMonitorSource = AbMonitorSource.MASTER
    @Volatile var playbackGainDb: Double = 0.0
    @Volatile var referenceGainDb: Double = 0.0
    @Volatile var monitorSimMode: MonitorSimMode = MonitorSimMode.OFF

    // Kept for backward compatibility with M2 callers
    var listenMaster: Boolean
        get() = monitorSource == AbMonitorSource.MASTER
        set(value) {
            monitorSource = if (value) AbMonitorSource.MASTER else AbMonitorSource.ORIGINAL
        }

    @Volatile var isPlaying: Boolean = false
        private set

    fun start(
        original: SampleBuffer,
        mastered: SampleBuffer,
        reference: SampleBuffer? = null,
        onStopped: () -> Unit = {}
    ) {
        stop()
        val orig = original.ensureStereo()
        val mast = mastered.ensureStereo()
        val ref = reference?.ensureStereo()
        val sr = orig.sampleRate
        val totalFrames = minOf(orig.frameCount, mast.frameCount)
        if (totalFrames <= 0) return

        running = true
        isPlaying = true
        playThread = Thread({
            var track: AudioTrack? = null
            val sim = MonitorSimulator(sr)
            try {
                val minBuf = AudioTrack.getMinBufferSize(
                    sr,
                    AudioFormat.CHANNEL_OUT_STEREO,
                    AudioFormat.ENCODING_PCM_FLOAT
                ).coerceAtLeast(4096)
                track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setSampleRate(sr)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                            .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
                            .build()
                    )
                    .setBufferSizeInBytes(minBuf * 2)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()
                track.play()

                val chunkFrames = 1024
                val scratch = FloatArray(chunkFrames * 2)
                var pos = 0
                while (running) {
                    val n = minOf(chunkFrames, totalFrames - pos)
                    val mode = monitorSource
                    val gainDb = if (mode == AbMonitorSource.REFERENCE) referenceGainDb else playbackGainDb
                    val gain = 10.0.pow(gainDb.coerceIn(-24.0, 12.0) / 20.0).toFloat()
                    val off = pos * 2

                    when (mode) {
                        AbMonitorSource.ORIGINAL -> {
                            for (i in 0 until n * 2) scratch[i] = orig.interleavedPcm[off + i] * gain
                        }
                        AbMonitorSource.MASTER -> {
                            for (i in 0 until n * 2) scratch[i] = mast.interleavedPcm[off + i] * gain
                        }
                        AbMonitorSource.DIFFERENCE -> {
                            for (i in 0 until n * 2) {
                                scratch[i] = (mast.interleavedPcm[off + i] - orig.interleavedPcm[off + i]) * gain
                            }
                        }
                        AbMonitorSource.REFERENCE -> {
                            val rBuf = ref?.interleavedPcm
                            if (rBuf != null && rBuf.size >= 2) {
                                val rFrames = rBuf.size / 2
                                for (f in 0 until n) {
                                    val rf = (pos + f) % rFrames
                                    scratch[f * 2] = rBuf[rf * 2] * gain
                                    scratch[f * 2 + 1] = rBuf[rf * 2 + 1] * gain
                                }
                            } else {
                                scratch.fill(0f)
                            }
                        }
                    }

                    sim.configure(monitorSimMode)
                    sim.processInPlace(scratch, n)
                    for (i in 0 until n * 2) scratch[i] = scratch[i].coerceIn(-1f, 1f)

                    track.write(scratch, 0, n * 2, AudioTrack.WRITE_BLOCKING)
                    pos += n
                    if (pos >= totalFrames) pos = 0
                }
            } catch (_: Throwable) {
            } finally {
                running = false
                isPlaying = false
                try { track?.stop() } catch (_: Throwable) {}
                try { track?.release() } catch (_: Throwable) {}
                onStopped()
            }
        }, "PulseForge-MasteringAB").apply { start() }
    }

    fun stop() {
        running = false
        isPlaying = false
        val t = playThread
        playThread = null
        if (t != null && t !== Thread.currentThread()) {
            try { t.join(250L) } catch (_: Throwable) {}
        }
    }
}
