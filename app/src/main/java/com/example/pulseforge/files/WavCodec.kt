package com.example.pulseforge.files

import com.example.pulseforge.model.SampleBuffer
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Optional RIFF LIST/INFO metadata appended cleanly after the PCM `data` chunk.
 * Remains 100% compatible with strict PCM readers expecting `fmt ` and `data` first.
 */
data class WavMetadata(
    val title: String = "",
    val artist: String = "",
    val software: String = "PulseForge MFTH Studio",
    val comment: String = ""
) {
    fun hasAnyContent(): Boolean =
        title.isNotBlank() || artist.isNotBlank() || software.isNotBlank() || comment.isNotBlank()
}

/**
 * Pure Kotlin WAV encoder/decoder supporting PCM 16-bit, 24-bit, IEEE Float 32-bit,
 * and optional RIFF LIST/INFO metadata chunks.
 */
object WavCodec {

    private const val MAX_DECODE_BYTES = 48 * 1024 * 1024 // 48 MB safety cap (~4 min stereo 48k)

    fun encodePcm16(buffer: SampleBuffer, metadata: WavMetadata? = null): ByteArray {
        val stereo = buffer.ensureStereo()
        val sampleCount = stereo.interleavedPcm.size
        val dataSize = sampleCount * 2
        val infoChunk = buildRiffInfoChunk(metadata)
        val riffPayloadSize = 36 + dataSize + infoChunk.size
        val totalSize = 8 + riffPayloadSize
        val bb = ByteBuffer.allocate(totalSize).order(ByteOrder.LITTLE_ENDIAN)

        // RIFF header
        bb.put('R'.code.toByte())
        bb.put('I'.code.toByte())
        bb.put('F'.code.toByte())
        bb.put('F'.code.toByte())
        bb.putInt(riffPayloadSize)
        bb.put('W'.code.toByte())
        bb.put('A'.code.toByte())
        bb.put('V'.code.toByte())
        bb.put('E'.code.toByte())

        // fmt chunk
        bb.put('f'.code.toByte())
        bb.put('m'.code.toByte())
        bb.put('t'.code.toByte())
        bb.put(' '.code.toByte())
        bb.putInt(16) // PCM fmt chunk size
        bb.putShort(1) // PCM format tag
        bb.putShort(2) // stereo
        bb.putInt(stereo.sampleRate)
        bb.putInt(stereo.sampleRate * 2 * 2) // byteRate
        bb.putShort(4) // blockAlign
        bb.putShort(16) // bitsPerSample

        // data chunk
        bb.put('d'.code.toByte())
        bb.put('a'.code.toByte())
        bb.put('t'.code.toByte())
        bb.put('a'.code.toByte())
        bb.putInt(dataSize)

        val pcm = stereo.interleavedPcm
        for (i in 0 until sampleCount) {
            val clamped = pcm[i].coerceIn(-1f, 1f)
            val s = (clamped * 32767f).toInt().toShort()
            bb.putShort(s)
        }
        if (infoChunk.isNotEmpty()) {
            bb.put(infoChunk)
        }
        return bb.array()
    }

    fun encodePcm24(buffer: SampleBuffer, metadata: WavMetadata? = null): ByteArray {
        val stereo = buffer.ensureStereo()
        val sampleCount = stereo.interleavedPcm.size
        val dataSize = sampleCount * 3
        val infoChunk = buildRiffInfoChunk(metadata)
        val riffPayloadSize = 36 + dataSize + infoChunk.size
        val totalSize = 8 + riffPayloadSize
        val bb = ByteBuffer.allocate(totalSize).order(ByteOrder.LITTLE_ENDIAN)

        bb.put('R'.code.toByte()); bb.put('I'.code.toByte()); bb.put('F'.code.toByte()); bb.put('F'.code.toByte())
        bb.putInt(riffPayloadSize)
        bb.put('W'.code.toByte()); bb.put('A'.code.toByte()); bb.put('V'.code.toByte()); bb.put('E'.code.toByte())

        bb.put('f'.code.toByte()); bb.put('m'.code.toByte()); bb.put('t'.code.toByte()); bb.put(' '.code.toByte())
        bb.putInt(16)
        bb.putShort(1) // PCM
        bb.putShort(2) // stereo
        bb.putInt(stereo.sampleRate)
        bb.putInt(stereo.sampleRate * 2 * 3) // byteRate
        bb.putShort(6) // blockAlign
        bb.putShort(24) // bitsPerSample

        bb.put('d'.code.toByte()); bb.put('a'.code.toByte()); bb.put('t'.code.toByte()); bb.put('a'.code.toByte())
        bb.putInt(dataSize)

        val pcm = stereo.interleavedPcm
        for (i in 0 until sampleCount) {
            val clamped = pcm[i].coerceIn(-1f, 1f)
            val v = (clamped * 8388607f).toInt().coerceIn(-8388608, 8388607)
            bb.put((v and 0xFF).toByte())
            bb.put(((v shr 8) and 0xFF).toByte())
            bb.put(((v shr 16) and 0xFF).toByte())
        }
        if (infoChunk.isNotEmpty()) {
            bb.put(infoChunk)
        }
        return bb.array()
    }

    private fun buildRiffInfoChunk(metadata: WavMetadata?): ByteArray {
        if (metadata == null || !metadata.hasAnyContent()) return ByteArray(0)
        val entries = buildList {
            if (metadata.title.isNotBlank()) add("INAM" to metadata.title.trim().take(120))
            if (metadata.artist.isNotBlank()) add("IART" to metadata.artist.trim().take(120))
            if (metadata.software.isNotBlank()) add("ISFT" to metadata.software.trim().take(120))
            if (metadata.comment.isNotBlank()) add("ICMT" to metadata.comment.trim().take(240))
        }
        if (entries.isEmpty()) return ByteArray(0)

        val listBody = ByteArrayOutputStream()
        listBody.write("INFO".toByteArray(Charsets.US_ASCII))
        for ((tag, value) in entries) {
            val raw = value.toByteArray(Charsets.UTF_8) + byteArrayOf(0)
            val sizeBuf = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(raw.size).array()
            listBody.write(tag.toByteArray(Charsets.US_ASCII))
            listBody.write(sizeBuf)
            listBody.write(raw)
            if ((raw.size and 1) != 0) {
                listBody.write(0) // RIFF 2-byte word alignment pad
            }
        }
        val bodyBytes = listBody.toByteArray()
        val header = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN)
        header.put('L'.code.toByte()); header.put('I'.code.toByte()); header.put('S'.code.toByte()); header.put('T'.code.toByte())
        header.putInt(bodyBytes.size)
        return header.array() + bodyBytes
    }

    fun writeWavAtomic(file: File, buffer: SampleBuffer, metadata: WavMetadata? = null) {
        val parent = file.parentFile
        if (parent != null && !parent.exists()) parent.mkdirs()
        val bytes = encodePcm16(buffer, metadata)
        val tmp = File(file.parentFile, "${file.name}.tmp")
        try {
            FileOutputStream(tmp).use { it.write(bytes) }
            if (!tmp.renameTo(file)) {
                file.writeBytes(bytes)
                tmp.delete()
            }
        } catch (t: Throwable) {
            runCatching { tmp.delete() }
            throw t
        }
    }

    fun readWav(file: File): Result<SampleBuffer> = runCatching {
        require(file.exists()) { "Fichier introuvable" }
        require(file.length() <= MAX_DECODE_BYTES) { "Fichier WAV trop volumineux" }
        file.inputStream().use { decode(it).getOrThrow() }
    }

    fun decode(inputStream: InputStream): Result<SampleBuffer> = runCatching {
        val out = ByteArrayOutputStream()
        val chunk = ByteArray(16384)
        var total = 0
        while (true) {
            val n = inputStream.read(chunk)
            if (n <= 0) break
            total += n
            require(total <= MAX_DECODE_BYTES) { "Fichier WAV supérieur à 48 Mo" }
            out.write(chunk, 0, n)
        }
        val bytes = out.toByteArray()
        require(bytes.size >= 44) { "En-tête WAV invalide" }

        val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val riff = String(bytes, 0, 4, Charsets.US_ASCII)
        val wave = String(bytes, 8, 4, Charsets.US_ASCII)
        require(riff == "RIFF" && wave == "WAVE") { "Format RIFF/WAVE invalide" }

        var audioFormat = 1
        var numChannels = 2
        var sampleRate = 48000
        var bitsPerSample = 16
        var dataOffset = -1
        var dataLength = 0

        var pos = 12
        while (pos + 8 <= bytes.size) {
            val chunkId = String(bytes, pos, 4, Charsets.US_ASCII)
            val chunkSize = bb.getInt(pos + 4)
            val payloadStart = pos + 8
            if (chunkSize < 0 || payloadStart + chunkSize > bytes.size) break

            when (chunkId) {
                "fmt " -> {
                    require(chunkSize >= 16) { "Bloc fmt WAV invalide" }
                    audioFormat = bb.getShort(payloadStart).toInt() and 0xFFFF
                    numChannels = (bb.getShort(payloadStart + 2).toInt() and 0xFFFF).coerceIn(1, 2)
                    sampleRate = bb.getInt(payloadStart + 4).coerceIn(8000, 192000)
                    bitsPerSample = bb.getShort(payloadStart + 14).toInt() and 0xFFFF
                }
                "data" -> {
                    dataOffset = payloadStart
                    dataLength = chunkSize
                    break
                }
            }
            pos = payloadStart + chunkSize + (chunkSize and 1)
        }

        require(dataOffset >= 0 && dataLength > 0) { "Aucune donnée audio WAV trouvée" }

        val bytesPerSample = when (bitsPerSample) {
            16 -> 2
            24 -> 3
            32 -> 4
            else -> throw IllegalArgumentException("Profondeur WAV non supportée : $bitsPerSample bits")
        }
        val frameBytes = bytesPerSample * numChannels
        val frames = dataLength / frameBytes
        require(frames > 0) { "Fichier WAV vide" }

        val stereo = FloatArray(frames * 2)
        var readPos = dataOffset
        for (f in 0 until frames) {
            var left = 0f
            var right = 0f
            for (ch in 0 until numChannels) {
                val sample = when {
                    audioFormat == 3 && bitsPerSample == 32 -> {
                        bb.getFloat(readPos).coerceIn(-1f, 1f)
                    }
                    bitsPerSample == 16 -> {
                        bb.getShort(readPos).toFloat() / 32768f
                    }
                    bitsPerSample == 24 -> {
                        val b0 = bytes[readPos].toInt() and 0xFF
                        val b1 = bytes[readPos + 1].toInt() and 0xFF
                        val b2 = bytes[readPos + 2].toInt()
                        val int24 = (b2 shl 16) or (b1 shl 8) or b0
                        int24.toFloat() / 8388608f
                    }
                    bitsPerSample == 32 -> {
                        bb.getInt(readPos).toFloat() / 2147483648f
                    }
                    else -> 0f
                }
                readPos += bytesPerSample
                if (ch == 0) left = sample else right = sample
            }
            if (numChannels == 1) right = left
            stereo[f * 2] = if (left.isFinite()) left else 0f
            stereo[f * 2 + 1] = if (right.isFinite()) right else 0f
        }

        SampleBuffer(sampleRate, 2, stereo)
    }
}
