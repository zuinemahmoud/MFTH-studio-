package com.example.pulseforge.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.example.pulseforge.model.SampleBuffer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.pow

/**
 * Lightweight AudioTrack PCM float preview player for sample audition, slice pads,
 * and looped playback with real-time position feedback.
 */
class SamplePlayer {
    private val playingFlag = AtomicBoolean(false)
    private var playThread: Thread? = null

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _playheadFrac = MutableStateFlow(0f)
    val playheadFrac: StateFlow<Float> = _playheadFrac.asStateFlow()

    fun play(
        buffer: SampleBuffer,
        startFrac: Float = 0f,
        endFrac: Float = 1f,
        loop: Boolean = false,
        loopStartFrac: Float = 0f,
        loopEndFrac: Float = 1f,
        pitchSemitones: Float = 0f
    ) {
        stop()
        val stereo = buffer.ensureStereo()
        val frames = stereo.frameCount
        if (frames < 2) return

        val sFrame = (startFrac.coerceIn(0f, 0.99f) * frames).toInt()
        val eFrame = (endFrac.coerceIn(startFrac + 0.01f, 1f) * frames).toInt().coerceIn(sFrame + 1, frames)
        val lStart = (loopStartFrac.coerceIn(0f, 0.98f) * frames).toInt().coerceIn(sFrame, eFrame - 1)
        val lEnd = (loopEndFrac.coerceIn(loopStartFrac + 0.02f, 1f) * frames).toInt().coerceIn(lStart + 1, eFrame)
        val effectiveRate = (stereo.sampleRate * 2.0.pow(pitchSemitones.coerceIn(-12f, 12f).toDouble() / 12.0))
            .toInt()
            .coerceIn(8000, 192000)

        playingFlag.set(true)
        _isPlaying.value = true

        val thread = Thread({
            var track: AudioTrack? = null
            try {
                val minBytes = AudioTrack.getMinBufferSize(
                    effectiveRate,
                    AudioFormat.CHANNEL_OUT_STEREO,
                    AudioFormat.ENCODING_PCM_FLOAT
                ).coerceAtLeast(2048)

                track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
                            .setSampleRate(effectiveRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                            .build()
                    )
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .setBufferSizeInBytes(maxOf(minBytes, 4096))
                    .build()

                track.play()
                val pcm = stereo.interleavedPcm
                val chunkFrames = 512
                val chunk = FloatArray(chunkFrames * 2)
                var pos = sFrame

                while (playingFlag.get()) {
                    var written = 0
                    while (written < chunkFrames) {
                        if (pos >= eFrame) {
                            if (loop) {
                                pos = lStart
                            } else {
                                break
                            }
                        }
                        if (loop && pos >= lEnd) {
                            pos = lStart
                        }
                        chunk[written * 2] = pcm[pos * 2]
                        chunk[written * 2 + 1] = pcm[pos * 2 + 1]
                        pos++
                        written++
                    }
                    if (written > 0) {
                        track.write(chunk, 0, written * 2, AudioTrack.WRITE_BLOCKING)
                        _playheadFrac.value = pos.toFloat() / frames.toFloat()
                    }
                    if (pos >= eFrame && !loop) break
                }
            } catch (_: Throwable) {
                // Gracefully exit on emulator audio route hiccup
            } finally {
                try { track?.pause(); track?.flush(); track?.release() } catch (_: Throwable) {}
                playingFlag.set(false)
                _isPlaying.value = false
                _playheadFrac.value = 0f
            }
        }, "PulseForgeSamplePreview")
        thread.isDaemon = true
        playThread = thread
        thread.start()
    }

    fun playSlice(buffer: SampleBuffer, startFrame: Int, endFrame: Int) {
        val total = buffer.frameCount.coerceAtLeast(1)
        play(
            buffer = buffer,
            startFrac = (startFrame.toFloat() / total).coerceIn(0f, 0.99f),
            endFrac = (endFrame.toFloat() / total).coerceIn(0.01f, 1f),
            loop = false
        )
    }

    fun stop() {
        playingFlag.set(false)
        val t = playThread
        playThread = null
        if (t != null && t.isAlive) {
            try { t.join(250) } catch (_: InterruptedException) { Thread.currentThread().interrupt() }
        }
        _isPlaying.value = false
        _playheadFrac.value = 0f
    }
}
