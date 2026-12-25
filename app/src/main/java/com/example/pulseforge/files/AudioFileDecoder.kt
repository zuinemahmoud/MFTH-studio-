package com.example.pulseforge.files

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.provider.OpenableColumns
import com.example.pulseforge.model.SampleBuffer
import java.nio.ByteOrder

/**
 * Decodes WAV (pure Kotlin) and MP3, M4A, OGG, FLAC (Android MediaExtractor + MediaCodec)
 * from a zero-permission Storage Access Framework Uri into stereo float32 PCM.
 */
object AudioFileDecoder {

    private const val MAX_DURATION_SEC = 45
    private const val DECODE_TIMEOUT_US = 10_000L

    fun queryDisplayName(context: Context, uri: Uri): String {
        return try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            } ?: uri.lastPathSegment ?: "Sample importé"
        } catch (_: Throwable) {
            "Sample importé"
        }.substringBeforeLast('.').ifBlank { "Sample importé" }
    }

    fun decodeFromUri(context: Context, uri: Uri): Result<SampleBuffer> {
        val mime = context.contentResolver.getType(uri)?.lowercase().orEmpty()
        val name = queryDisplayName(context, uri).lowercase()

        // Fast pure-Kotlin lossless path for WAV files
        if (mime.contains("wav") || name.endsWith(".wav") || uri.toString().lowercase().endsWith(".wav")) {
            val wavRes = context.contentResolver.openInputStream(uri)?.use { WavCodec.decode(it) }
            if (wavRes != null && wavRes.isSuccess) return wavRes
        }

        // MediaExtractor + MediaCodec for MP3, M4A/AAC, OGG/Vorbis/Opus, FLAC, and fallback WAV
        return decodeWithMediaCodec(context, uri)
    }

    private fun decodeWithMediaCodec(context: Context, uri: Uri): Result<SampleBuffer> = runCatching {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(context, uri, null)
            var audioTrack = -1
            var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val tf = extractor.getTrackFormat(i)
                val m = tf.getString(MediaFormat.KEY_MIME).orEmpty()
                if (m.startsWith("audio/")) {
                    audioTrack = i
                    format = tf
                    break
                }
            }
            require(audioTrack >= 0 && format != null) { "Aucune piste audio trouvée dans ce fichier." }

            extractor.selectTrack(audioTrack)
            val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
            var sampleRate = if (format.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            } else 48000
            var channelCount = if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            } else 2
            var pcmEncoding = AudioFormat.ENCODING_PCM_16BIT

            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(format, null, null, 0)
            codec.start()

            val info = MediaCodec.BufferInfo()
            val maxFrames = sampleRate * MAX_DURATION_SEC
            val collected = FloatArray(minOf(maxFrames * 2, 48000 * 10 * 2))
            var outBuf = collected
            var framesWritten = 0
            var sawInputEos = false
            var sawOutputEos = false

            while (!sawOutputEos && framesWritten < maxFrames) {
                if (!sawInputEos) {
                    val inIdx = codec.dequeueInputBuffer(DECODE_TIMEOUT_US)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx)
                        if (inBuf != null) {
                            val read = extractor.readSampleData(inBuf, 0)
                            if (read < 0) {
                                codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                sawInputEos = true
                            } else {
                                codec.queueInputBuffer(inIdx, 0, read, extractor.sampleTime, 0)
                                extractor.advance()
                            }
                        }
                    }
                }

                val outIdx = codec.dequeueOutputBuffer(info, DECODE_TIMEOUT_US)
                when {
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val outFmt = codec.outputFormat
                        if (outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                            sampleRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceIn(8000, 192000)
                        }
                        if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                            channelCount = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceIn(1, 8)
                        }
                        if (outFmt.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                            pcmEncoding = outFmt.getInteger(MediaFormat.KEY_PCM_ENCODING)
                        }
                    }
                    outIdx >= 0 -> {
                        val decodedBuf = codec.getOutputBuffer(outIdx)
                        if (decodedBuf != null && info.size > 0) {
                            decodedBuf.position(info.offset)
                            decodedBuf.limit(info.offset + info.size)
                            val chunk = decodedBuf.order(ByteOrder.LITTLE_ENDIAN)

                            val isFloat = pcmEncoding == AudioFormat.ENCODING_PCM_FLOAT
                            val bytesPerSample = if (isFloat) 4 else 2
                            val totalSamples = info.size / bytesPerSample
                            val chunkFrames = totalSamples / channelCount.coerceAtLeast(1)

                            val neededFloats = (framesWritten + chunkFrames) * 2
                            if (neededFloats > outBuf.size) {
                                val grown = minOf(maxFrames * 2, maxOf(outBuf.size * 2, neededFloats))
                                outBuf = outBuf.copyOf(grown)
                            }

                            var f = 0
                            while (f < chunkFrames && framesWritten < maxFrames) {
                                var l = 0f
                                var r = 0f
                                for (c in 0 until channelCount) {
                                    val s = if (isFloat) {
                                        chunk.float.coerceIn(-1f, 1f)
                                    } else {
                                        chunk.short.toFloat() / 32768f
                                    }
                                    if (c == 0) l = s else if (c == 1) r = s
                                }
                                if (channelCount == 1) r = l
                                outBuf[framesWritten * 2] = if (l.isFinite()) l else 0f
                                outBuf[framesWritten * 2 + 1] = if (r.isFinite()) r else 0f
                                framesWritten++
                                f++
                            }
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            sawOutputEos = true
                        }
                    }
                }
            }

            require(framesWritten > 0) { "Décodage audio vide." }
            SampleBuffer(sampleRate, 2, outBuf.copyOf(framesWritten * 2))
        } finally {
            try { codec?.stop() } catch (_: Throwable) {}
            try { codec?.release() } catch (_: Throwable) {}
            try { extractor.release() } catch (_: Throwable) {}
        }
    }
}
