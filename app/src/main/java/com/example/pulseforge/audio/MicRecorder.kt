package com.example.pulseforge.audio

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import com.example.pulseforge.model.SampleBuffer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs

/**
 * Real Android microphone recorder using AudioRecord PCM 16-bit mono.
 * Caller MUST verify RECORD_AUDIO runtime permission before invoking [start].
 */
class MicRecorder {
    private val recordingFlag = AtomicBoolean(false)
    private var recordThread: Thread? = null
    private var recordedBuffer: SampleBuffer? = null

    private val _isRecording = MutableStateFlow(false)
    val isRecording: StateFlow<Boolean> = _isRecording.asStateFlow()

    private val _inputLevel = MutableStateFlow(0f)
    val inputLevel: StateFlow<Float> = _inputLevel.asStateFlow()

    private val _elapsedMs = MutableStateFlow(0L)
    val elapsedMs: StateFlow<Long> = _elapsedMs.asStateFlow()

    @SuppressLint("MissingPermission")
    fun start(
        sampleRate: Int = 48000,
        maxSeconds: Int = 20,
        onError: (String) -> Unit
    ) {
        if (recordingFlag.getAndSet(true)) return
        recordedBuffer = null
        _isRecording.value = true
        _inputLevel.value = 0f
        _elapsedMs.value = 0L

        val thread = Thread({
            var recorder: AudioRecord? = null
            try {
                val sr = listOf(sampleRate, 44100, 16000).firstOrNull { candidate ->
                    AudioRecord.getMinBufferSize(
                        candidate,
                        AudioFormat.CHANNEL_IN_MONO,
                        AudioFormat.ENCODING_PCM_16BIT
                    ) > 0
                } ?: throw IllegalStateException("Aucun format microphone compatible.")

                val minBytes = AudioRecord.getMinBufferSize(
                    sr,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                )
                recorder = AudioRecord(
                    MediaRecorder.AudioSource.MIC,
                    sr,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    maxOf(minBytes * 2, 4096)
                )
                if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                    throw IllegalStateException("Impossible d'initialiser le microphone.")
                }

                val maxFrames = sr * maxSeconds
                val pcmOut = FloatArray(maxFrames * 2) // stereo duplicate
                val readShort = ShortArray(1024)
                var framesWritten = 0

                recorder.startRecording()
                while (recordingFlag.get() && framesWritten < maxFrames) {
                    val read = recorder.read(readShort, 0, readShort.size)
                    if (read > 0) {
                        var peak = 0f
                        for (i in 0 until read) {
                            if (framesWritten >= maxFrames) break
                            val s = readShort[i].toFloat() / 32768f
                            val a = abs(s)
                            if (a > peak) peak = a
                            pcmOut[framesWritten * 2] = s
                            pcmOut[framesWritten * 2 + 1] = s
                            framesWritten++
                        }
                        _inputLevel.value = peak
                        _elapsedMs.value = (framesWritten * 1000L) / sr
                    }
                }
                if (framesWritten > 0) {
                    recordedBuffer = SampleBuffer(sr, 2, pcmOut.copyOf(framesWritten * 2))
                }
            } catch (e: SecurityException) {
                onError("Permission microphone refusée.")
            } catch (e: Throwable) {
                onError(e.message ?: "Erreur d'enregistrement micro.")
            } finally {
                try { recorder?.stop() } catch (_: Throwable) {}
                try { recorder?.release() } catch (_: Throwable) {}
                recordingFlag.set(false)
                _isRecording.value = false
                _inputLevel.value = 0f
            }
        }, "PulseForgeMicRecorder")
        thread.isDaemon = true
        recordThread = thread
        thread.start()
    }

    fun stopAndRetrieve(): SampleBuffer? {
        recordingFlag.set(false)
        val t = recordThread
        recordThread = null
        if (t != null && t.isAlive) {
            try { t.join(800) } catch (_: InterruptedException) { Thread.currentThread().interrupt() }
        }
        val out = recordedBuffer
        recordedBuffer = null
        return out
    }
}
