package com.example.pulseforge.mastering

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import com.example.pulseforge.files.ProjectExporter
import com.example.pulseforge.files.WavCodec
import com.example.pulseforge.model.SampleBuffer
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.max
import kotlin.random.Random

/**
 * Pure Kotlin M2 mastering exporter supporting:
 * - WAV 16-bit with TPDF dithering + 1st-order noise shaping
 * - WAV 24-bit
 * - FLAC 16-bit (via pure Kotlin verbatim encoder)
 * - M4A AAC 256 kbps (Android MediaCodec + MediaMuxer)
 * - 44.1 kHz / 48 kHz resampling
 * - Codec preview (AAC encode -> decode -> re-measure True Peak)
 */
object MasteringExporter {

    fun resampleStereo(buffer: SampleBuffer, targetSampleRate: Int): SampleBuffer {
        val stereo = buffer.ensureStereo()
        if (stereo.sampleRate == targetSampleRate || stereo.frameCount < 2) return stereo
        val srcFrames = stereo.frameCount
        val ratio = stereo.sampleRate.toDouble() / targetSampleRate.toDouble()
        val dstFrames = kotlin.math.round((srcFrames.toDouble() * targetSampleRate) / stereo.sampleRate)
            .toInt()
            .coerceAtLeast(1)
        val out = FloatArray(dstFrames * 2)
        val src = stereo.interleavedPcm
        for (i in 0 until dstFrames) {
            val pos = i * ratio
            val i0 = pos.toInt().coerceIn(0, srcFrames - 1)
            val i1 = (i0 + 1).coerceAtMost(srcFrames - 1)
            val frac = (pos - i0).toFloat()
            out[i * 2] = src[i0 * 2] + (src[i1 * 2] - src[i0 * 2]) * frac
            out[i * 2 + 1] = src[i0 * 2 + 1] + (src[i1 * 2 + 1] - src[i0 * 2 + 1]) * frac
        }
        return SampleBuffer(targetSampleRate, 2, out)
    }

    /**
     * Encodes stereo float32 PCM to 16-bit PCM WAV with TPDF dithering and 1st-order noise shaping.
     */
    fun encodeWav16WithTpdfDither(buffer: SampleBuffer, seed: Int = 20261224): ByteArray {
        val stereo = buffer.ensureStereo()
        val sampleCount = stereo.interleavedPcm.size
        val dataSize = sampleCount * 2
        val bb = ByteBuffer.allocate(44 + dataSize).order(ByteOrder.LITTLE_ENDIAN)

        bb.put('R'.code.toByte()); bb.put('I'.code.toByte()); bb.put('F'.code.toByte()); bb.put('F'.code.toByte())
        bb.putInt(36 + dataSize)
        bb.put('W'.code.toByte()); bb.put('A'.code.toByte()); bb.put('V'.code.toByte()); bb.put('E'.code.toByte())

        bb.put('f'.code.toByte()); bb.put('m'.code.toByte()); bb.put('t'.code.toByte()); bb.put(' '.code.toByte())
        bb.putInt(16)
        bb.putShort(1) // PCM
        bb.putShort(2) // stereo
        bb.putInt(stereo.sampleRate)
        bb.putInt(stereo.sampleRate * 4)
        bb.putShort(4)
        bb.putShort(16)

        bb.put('d'.code.toByte()); bb.put('a'.code.toByte()); bb.put('t'.code.toByte()); bb.put('a'.code.toByte())
        bb.putInt(dataSize)

        val rng = Random(seed)
        val pcm = stereo.interleavedPcm
        var errL = 0.0
        var errR = 0.0
        val scale = 32767.0
        val coeff = 0.65 // gentle 1st-order noise shaping feedback

        for (i in 0 until sampleCount step 2) {
            val ditherL = (rng.nextDouble() - rng.nextDouble()) // TPDF [-1, +1] LSB
            val shapedL = pcm[i].toDouble().coerceIn(-1.0, 1.0) * scale - errL * coeff + ditherL
            val qL = kotlin.math.round(shapedL).coerceIn(-32768.0, 32767.0)
            errL = qL - (pcm[i].toDouble().coerceIn(-1.0, 1.0) * scale)
            bb.putShort(qL.toInt().toShort())

            val ditherR = (rng.nextDouble() - rng.nextDouble())
            val shapedR = pcm[i + 1].toDouble().coerceIn(-1.0, 1.0) * scale - errR * coeff + ditherR
            val qR = kotlin.math.round(shapedR).coerceIn(-32768.0, 32767.0)
            errR = qR - (pcm[i + 1].toDouble().coerceIn(-1.0, 1.0) * scale)
            bb.putShort(qR.toInt().toShort())
        }
        return bb.array()
    }

    fun exportToBytes(
        context: Context,
        buffer: SampleBuffer,
        format: MasteringExportFormat,
        targetSampleRate: Int = 48000
    ): Result<ByteArray> = runCatching {
        val sr = if (targetSampleRate == 44100) 44100 else 48000
        val prepared = resampleStereo(buffer, sr)
        when (format) {
            MasteringExportFormat.WAV_16 -> encodeWav16WithTpdfDither(prepared)
            MasteringExportFormat.WAV_24 -> WavCodec.encodePcm24(prepared)
            MasteringExportFormat.FLAC -> ProjectExporter.encodeFlacVerbatim(prepared)
            MasteringExportFormat.M4A_AAC -> encodeAacM4a(context, prepared, bitRate = 256_000)
        }
    }

    /**
     * Codec preview: encodes buffer to M4A/AAC, decodes it back via MediaCodec,
     * and re-measures True Peak (4× oversampling) to detect inter-sample codec overshoot.
     */
    fun runAacCodecPreview(context: Context, buffer: SampleBuffer): Result<CodecPreviewResult> = runCatching {
        val origTp = measureTruePeakDbTp(buffer)
        val aacBytes = encodeAacM4a(context, buffer, bitRate = 192_000)
        val temp = File.createTempFile("pf_codec_prev_", ".m4a", context.cacheDir)
        try {
            temp.writeBytes(aacBytes)
            val decoded = decodeM4aToStereo(temp)
            val postTp = measureTruePeakDbTp(decoded)
            val delta = postTp - origTp
            val clipped = postTp > 0.0
            CodecPreviewResult(
                codecLabel = "AAC-LC 192 kbps",
                originalTruePeakDbTp = origTp,
                decodedTruePeakDbTp = postTp,
                deltaDb = delta,
                clippedAfterCodec = clipped,
                message = if (clipped) {
                    "Alerte : le décodage AAC dépasse 0 dBTP (${fmt2(postTp)} dBTP). Baissez le plafond limiteur."
                } else {
                    "Codec sûr : True Peak après AAC = ${fmt2(postTp)} dBTP (variation ${if (delta >= 0) "+" else ""}${fmt2(delta)} dB)."
                }
            )
        } finally {
            temp.delete()
        }
    }

    private fun measureTruePeakDbTp(buffer: SampleBuffer): Double {
        val tpL = TruePeakDetector()
        val tpR = TruePeakDetector()
        val pcm = buffer.ensureStereo().interleavedPcm
        var peak = 0.0
        var i = 0
        while (i + 1 < pcm.size) {
            val pl = tpL.processSample(pcm[i].toDouble())
            val pr = tpR.processSample(pcm[i + 1].toDouble())
            peak = max(peak, max(pl, pr))
            peak = max(peak, max(abs(pcm[i].toDouble()), abs(pcm[i + 1].toDouble())))
            i += 2
        }
        return MasteringFft.linearToDb(peak)
    }

    private fun encodeAacM4a(context: Context, buffer: SampleBuffer, bitRate: Int): ByteArray {
        val stereo = buffer.ensureStereo()
        val tempFile = File.createTempFile("pf_m2_aac_", ".m4a", context.cacheDir)
        var codec: MediaCodec? = null
        var muxer: MediaMuxer? = null
        var muxerStarted = false
        try {
            val sr = stereo.sampleRate
            val format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sr, 2).apply {
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_BIT_RATE, bitRate)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384)
            }
            codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            codec.start()
            muxer = MediaMuxer(tempFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            var trackIndex = -1
            val info = MediaCodec.BufferInfo()
            val pcm = stereo.interleavedPcm
            var cursor = 0
            var inDone = false
            var outDone = false
            var ptsUs = 0L

            while (!outDone) {
                if (!inDone) {
                    val inIdx = codec.dequeueInputBuffer(10_000L)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx)!!
                        inBuf.clear()
                        val toWrite = minOf(inBuf.remaining() / 2, pcm.size - cursor)
                        if (toWrite <= 0) {
                            codec.queueInputBuffer(inIdx, 0, 0, ptsUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inDone = true
                        } else {
                            val le = inBuf.order(ByteOrder.LITTLE_ENDIAN)
                            for (i in 0 until toWrite) {
                                le.putShort((pcm[cursor + i].coerceIn(-1f, 1f) * 32767f).toInt().toShort())
                            }
                            codec.queueInputBuffer(inIdx, 0, toWrite * 2, ptsUs, 0)
                            ptsUs += ((toWrite / 2) * 1_000_000L) / sr
                            cursor += toWrite
                        }
                    }
                }
                val outIdx = codec.dequeueOutputBuffer(info, 10_000L)
                when {
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        trackIndex = muxer.addTrack(codec.outputFormat)
                        muxer.start()
                        muxerStarted = true
                    }
                    outIdx >= 0 -> {
                        val outBuf = codec.getOutputBuffer(outIdx)
                        if (outBuf != null && info.size > 0 && muxerStarted && (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                            outBuf.position(info.offset)
                            outBuf.limit(info.offset + info.size)
                            muxer.writeSampleData(trackIndex, outBuf, info)
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) outDone = true
                    }
                }
            }
            if (muxerStarted) muxer.stop()
            muxer.release(); muxer = null
            codec.stop(); codec.release(); codec = null
            return tempFile.readBytes()
        } finally {
            try { codec?.stop() } catch (_: Throwable) {}
            try { codec?.release() } catch (_: Throwable) {}
            try { if (muxerStarted) muxer?.stop() } catch (_: Throwable) {}
            try { muxer?.release() } catch (_: Throwable) {}
            try { tempFile.delete() } catch (_: Throwable) {}
        }
    }

    private fun decodeM4aToStereo(file: File): SampleBuffer {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(file.absolutePath)
            var track = -1
            var fmt: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val tf = extractor.getTrackFormat(i)
                if (tf.getString(MediaFormat.KEY_MIME).orEmpty().startsWith("audio/")) {
                    track = i; fmt = tf; break
                }
            }
            require(track >= 0 && fmt != null) { "Piste AAC absente." }
            extractor.selectTrack(track)
            val sr = if (fmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE) else 48000
            var ch = if (fmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT) else 2
            var pcmEnc = AudioFormat.ENCODING_PCM_16BIT
            codec = MediaCodec.createDecoderByType(fmt.getString(MediaFormat.KEY_MIME).orEmpty())
            codec.configure(fmt, null, null, 0)
            codec.start()
            val info = MediaCodec.BufferInfo()
            var out = FloatArray(sr * 4)
            var framesWritten = 0
            var inDone = false
            var outDone = false
            while (!outDone) {
                if (!inDone) {
                    val inIdx = codec.dequeueInputBuffer(10_000L)
                    if (inIdx >= 0) {
                        val ib = codec.getInputBuffer(inIdx)!!
                        val r = extractor.readSampleData(ib, 0)
                        if (r < 0) {
                            codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inDone = true
                        } else {
                            codec.queueInputBuffer(inIdx, 0, r, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
                val outIdx = codec.dequeueOutputBuffer(info, 10_000L)
                when {
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val of = codec.outputFormat
                        if (of.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) ch = of.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        if (of.containsKey(MediaFormat.KEY_PCM_ENCODING)) pcmEnc = of.getInteger(MediaFormat.KEY_PCM_ENCODING)
                    }
                    outIdx >= 0 -> {
                        val ob = codec.getOutputBuffer(outIdx)
                        if (ob != null && info.size > 0) {
                            ob.position(info.offset); ob.limit(info.offset + info.size)
                            val le = ob.order(ByteOrder.LITTLE_ENDIAN)
                            val isFloat = pcmEnc == AudioFormat.ENCODING_PCM_FLOAT
                            val frames = (info.size / if (isFloat) 4 else 2) / ch.coerceAtLeast(1)
                            val needed = (framesWritten + frames) * 2
                            if (needed > out.size) out = out.copyOf(max(out.size * 2, needed))
                            for (f in 0 until frames) {
                                var l = 0f; var r = 0f
                                for (c in 0 until ch) {
                                    val s = if (isFloat) le.float else le.short.toFloat() / 32768f
                                    if (c == 0) l = s else if (c == 1) r = s
                                }
                                if (ch == 1) r = l
                                out[framesWritten * 2] = l
                                out[framesWritten * 2 + 1] = r
                                framesWritten++
                            }
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) outDone = true
                    }
                }
            }
            return SampleBuffer(sr, 2, out.copyOf(framesWritten * 2))
        } finally {
            try { codec?.stop() } catch (_: Throwable) {}
            try { codec?.release() } catch (_: Throwable) {}
            try { extractor.release() } catch (_: Throwable) {}
        }
    }

    private fun fmt2(v: Double): String = String.format(java.util.Locale.FRANCE, "%.2f", v)
}
