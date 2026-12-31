package com.example.pulseforge.files

import android.content.Context
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import com.example.pulseforge.model.SampleBuffer
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteOrder
import java.security.MessageDigest

internal object FlacAndM4aCodec {

    private fun crc8(data: ByteArray, offset: Int, length: Int): Int {
        var crc = 0
        for (i in offset until offset + length) {
            crc = crc xor (data[i].toInt() and 0xFF)
            repeat(8) {
                crc = if ((crc and 0x80) != 0) ((crc shl 1) xor 0x07) and 0xFF else (crc shl 1) and 0xFF
            }
        }
        return crc
    }

    private fun crc16(data: ByteArray, offset: Int, length: Int): Int {
        var crc = 0
        for (i in offset until offset + length) {
            crc = crc xor ((data[i].toInt() and 0xFF) shl 8)
            repeat(8) {
                crc = if ((crc and 0x8000) != 0) ((crc shl 1) xor 0x8005) and 0xFFFF else (crc shl 1) and 0xFFFF
            }
        }
        return crc
    }

    fun encodeFlacVerbatim(buffer: SampleBuffer): ByteArray {
        val stereo = buffer.ensureStereo()
        val sr = stereo.sampleRate
        val totalFrames = stereo.frameCount
        require(totalFrames > 0) { "Buffer audio vide pour l'export FLAC." }
        val pcm = stereo.interleavedPcm
        val blockSize = 4096

        val md5 = MessageDigest.getInstance("MD5")
        val pcmBytes = ByteArray(totalFrames * 4)
        var bi = 0
        for (i in 0 until totalFrames * 2) {
            val s = (pcm[i].coerceIn(-1f, 1f) * 32767f).toInt().toShort()
            pcmBytes[bi++] = (s.toInt() and 0xFF).toByte()
            pcmBytes[bi++] = ((s.toInt() shr 8) and 0xFF).toByte()
        }
        val md5Digest = md5.digest(pcmBytes)

        val out = ByteArrayOutputStream(pcmBytes.size + 4096)
        out.write(byteArrayOf('f'.code.toByte(), 'L'.code.toByte(), 'a'.code.toByte(), 'C'.code.toByte()))
        out.write(byteArrayOf(0x80.toByte(), 0x00, 0x00, 34))

        val info = ByteArray(34)
        info[0] = ((blockSize shr 8) and 0xFF).toByte()
        info[1] = (blockSize and 0xFF).toByte()
        info[2] = ((blockSize shr 8) and 0xFF).toByte()
        info[3] = (blockSize and 0xFF).toByte()
        val bpsMinus1 = 15
        val chMinus1 = 1
        val totalL = totalFrames.toLong()
        info[10] = ((sr shr 12) and 0xFF).toByte()
        info[11] = ((sr shr 4) and 0xFF).toByte()
        info[12] = (((sr and 0x0F) shl 4) or (chMinus1 shl 1) or ((bpsMinus1 shr 4) and 0x01)).toByte()
        info[13] = (((bpsMinus1 and 0x0F) shl 4) or ((totalL shr 32) and 0x0F).toInt()).toByte()
        info[14] = ((totalL shr 24) and 0xFF).toByte()
        info[15] = ((totalL shr 16) and 0xFF).toByte()
        info[16] = ((totalL shr 8) and 0xFF).toByte()
        info[17] = (totalL and 0xFF).toByte()
        System.arraycopy(md5Digest, 0, info, 18, 16)
        out.write(info)

        var frameOffset = 0
        var frameIndex = 0
        while (frameOffset < totalFrames) {
            val n = minOf(blockSize, totalFrames - frameOffset)
            val frameOut = ByteArrayOutputStream(n * 4 + 32)

            val header = ByteArrayOutputStream(16)
            header.write(0xFF)
            header.write(0xF8)
            header.write(0x70)
            header.write(0x18)
            writeUtf8Int(header, frameIndex)
            val bsM1 = n - 1
            header.write((bsM1 shr 8) and 0xFF)
            header.write(bsM1 and 0xFF)

            val hBytes = header.toByteArray()
            val c8 = crc8(hBytes, 0, hBytes.size)
            frameOut.write(hBytes)
            frameOut.write(c8)

            frameOut.write(0x02)
            for (i in 0 until n) {
                val s = (pcm[(frameOffset + i) * 2].coerceIn(-1f, 1f) * 32767f).toInt().toShort()
                frameOut.write((s.toInt() shr 8) and 0xFF)
                frameOut.write(s.toInt() and 0xFF)
            }
            frameOut.write(0x02)
            for (i in 0 until n) {
                val s = (pcm[(frameOffset + i) * 2 + 1].coerceIn(-1f, 1f) * 32767f).toInt().toShort()
                frameOut.write((s.toInt() shr 8) and 0xFF)
                frameOut.write(s.toInt() and 0xFF)
            }

            val fBytes = frameOut.toByteArray()
            val c16 = crc16(fBytes, 0, fBytes.size)
            out.write(fBytes)
            out.write((c16 shr 8) and 0xFF)
            out.write(c16 and 0xFF)

            frameOffset += n
            frameIndex++
        }
        return out.toByteArray()
    }

    private fun writeUtf8Int(out: ByteArrayOutputStream, value: Int) {
        when {
            value < 0x80 -> out.write(value)
            value < 0x800 -> {
                out.write(0xC0 or (value shr 6))
                out.write(0x80 or (value and 0x3F))
            }
            value < 0x10000 -> {
                out.write(0xE0 or (value shr 12))
                out.write(0x80 or ((value shr 6) and 0x3F))
                out.write(0x80 or (value and 0x3F))
            }
            else -> {
                out.write(0xF0 or (value shr 18))
                out.write(0x80 or ((value shr 12) and 0x3F))
                out.write(0x80 or ((value shr 6) and 0x3F))
                out.write(0x80 or (value and 0x3F))
            }
        }
    }

    fun encodeM4aAac(context: Context, buffer: SampleBuffer): ByteArray {
        val stereo = buffer.ensureStereo()
        val tempFile = File.createTempFile("pf_export_", ".m4a", context.cacheDir)
        var codec: MediaCodec? = null
        var muxer: MediaMuxer? = null
        var muxerStarted = false

        try {
            val sr = stereo.sampleRate
            val format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sr, 2).apply {
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_BIT_RATE, 192_000)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384)
            }
            codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            codec.start()

            muxer = MediaMuxer(tempFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            var trackIndex = -1
            val info = MediaCodec.BufferInfo()

            val pcm = stereo.interleavedPcm
            val totalSamples = pcm.size
            var sampleCursor = 0
            var inputDone = false
            var outputDone = false
            var ptsUs = 0L

            while (!outputDone) {
                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(10_000L)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx)!!
                        inBuf.clear()
                        val maxShorts = inBuf.remaining() / 2
                        val toWrite = minOf(maxShorts, totalSamples - sampleCursor)
                        if (toWrite <= 0) {
                            codec.queueInputBuffer(inIdx, 0, 0, ptsUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            val shortBuf = inBuf.order(ByteOrder.LITTLE_ENDIAN)
                            for (i in 0 until toWrite) {
                                val s = (pcm[sampleCursor + i].coerceIn(-1f, 1f) * 32767f).toInt().toShort()
                                shortBuf.putShort(s)
                            }
                            val framesChunk = toWrite / 2
                            codec.queueInputBuffer(inIdx, 0, toWrite * 2, ptsUs, 0)
                            ptsUs += (framesChunk * 1_000_000L) / sr
                            sampleCursor += toWrite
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
                        if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            outputDone = true
                        }
                    }
                }
            }

            if (muxerStarted) muxer.stop()
            muxer.release()
            muxer = null
            codec.stop()
            codec.release()
            codec = null

            val result = tempFile.readBytes()
            require(result.isNotEmpty()) { "Encodeur AAC vide sur cet appareil." }
            return result
        } finally {
            try { codec?.stop() } catch (_: Throwable) {}
            try { codec?.release() } catch (_: Throwable) {}
            try { if (muxerStarted) muxer?.stop() } catch (_: Throwable) {}
            try { muxer?.release() } catch (_: Throwable) {}
            try { tempFile.delete() } catch (_: Throwable) {}
        }
    }
}
