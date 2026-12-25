package com.example.pulseforge.mastering

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.example.pulseforge.model.SampleBuffer
import kotlin.math.pow

/**
 * Latency-compensated stereo A/B player for instant switching between Original (A) and Mastered (B),
 * plus optional platform playback normalization gain preview.
 */
class MasteringAbPlayer {
    @Volatile private var playThread: Thread? = null
    @Volatile private var running = false
    @Volatile var listenMaster: Boolean = true
    @Volatile var playbackGainDb: Double = 0.0

    @Volatile var isPlaying: Boolean = false
        private set

    fun start(original: SampleBuffer, mastered: SampleBuffer, onStopped: () -> Unit = {}) {
        stop()
        val orig = original.ensureStereo()
        val mast = mastered.ensureStereo()
        val sr = orig.sampleRate
        val totalFrames = minOf(orig.frameCount, mast.frameCount)
        if (totalFrames <= 0) return

        running = true
        isPlaying = true
        playThread = Thread({
            var track: AudioTrack? = null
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
                    val src = if (listenMaster) mast.interleavedPcm else orig.interleavedPcm
                    val gain = 10.0.pow(playbackGainDb.coerceIn(-24.0, 12.0) / 20.0).toFloat()
                    val off = pos * 2
                    for (i in 0 until n * 2) {
                        scratch[i] = (src[off + i] * gain).coerceIn(-1f, 1f)
                    }
                    track.write(scratch, 0, n * 2, AudioTrack.WRITE_BLOCKING)
                    pos += n
                    if (pos >= totalFrames) pos = 0 // seamless loop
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
