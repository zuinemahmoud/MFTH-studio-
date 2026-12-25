package com.example.pulseforge.mastering

import com.example.pulseforge.model.SampleBuffer
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random

/**
 * Personal Direct-Sequence Spread Spectrum (DSSS) audio watermark (M5).
 * - Embeds an owner ID (up to 10 ASCII bytes) + CRC-8 error check using a secret key PRNG
 * - Added ONLY on explicit export request (never applied silently, never removes 3rd-party watermarks)
 * - Designed as a technical indicator, NOT legal proof
 * - Includes an optional discrete audible preview tag marker for demo/preview protection
 */
object MasteringWatermark {

    private const val MAGIC_BYTE: Byte = 0x50 // 'P'
    private const val PAYLOAD_MAX_ID_BYTES = 10
    private const val TOTAL_PAYLOAD_BYTES = 1 + PAYLOAD_MAX_ID_BYTES + 1 // magic + 10-byte id + crc8
    private const val TOTAL_BITS = TOTAL_PAYLOAD_BYTES * 8 // 96 bits
    private const val CHIPS_PER_BIT = 256 // 96 * 256 = 24,576 samples (~0.51 s @ 48 kHz)

    /**
     * Embeds the personal spread-spectrum watermark repeated across the buffer.
     */
    fun embed(source: SampleBuffer, settings: WatermarkSettings): SampleBuffer {
        if (!settings.enabledOnExport || settings.ownerId.isBlank() || settings.secretKey.isBlank()) {
            return source
        }
        val orig = source.ensureStereo()
        val pcm = orig.interleavedPcm.copyOf()
        val frames = orig.frameCount
        val payload = encodePayload(settings.ownerId)
        val seed = seedFromKey(settings.secretKey)
        val amp = settings.strength.coerceIn(0.002, 0.025).toFloat()

        // Generate secret bipolar PN sequence (one chip per sample frame across TOTAL_BITS)
        val patternLen = TOTAL_BITS * CHIPS_PER_BIT
        val pn = generatePnSequence(seed, patternLen)

        for (f in 0 until frames) {
            val patIdx = f % patternLen
            val bitIdx = patIdx / CHIPS_PER_BIT
            val bitVal = ((payload[bitIdx / 8].toInt() ushr (7 - (bitIdx % 8))) and 1)
            val sign = if (bitVal == 1) 1f else -1f
            // Subtle band-limited alternating modulation for higher robustness against DC/low-cut
            val delta = pn[patIdx] * sign * amp
            pcm[f * 2] = (pcm[f * 2] + delta).coerceIn(-1f, 1f)
            pcm[f * 2 + 1] = (pcm[f * 2 + 1] + delta).coerceIn(-1f, 1f)
        }
        return SampleBuffer(orig.sampleRate, 2, pcm)
    }

    /**
     * Detects and decodes the personal watermark using the owner's secret key.
     */
    fun detect(buffer: SampleBuffer, secretKey: String): WatermarkDetectionResult {
        if (secretKey.isBlank()) {
            return WatermarkDetectionResult(false, "", 0.0, false, "Clé secrète requise pour la détection.")
        }
        val st = buffer.ensureStereo()
        val frames = st.frameCount
        val patternLen = TOTAL_BITS * CHIPS_PER_BIT
        if (frames < patternLen) {
            return WatermarkDetectionResult(false, "", 0.0, false, "Audio trop court (minimum ~${patternLen / st.sampleRate.coerceAtLeast(1)} s).")
        }

        val pn = generatePnSequence(seedFromKey(secretKey), patternLen)
        val accum = DoubleArray(TOTAL_BITS)
        val energy = DoubleArray(TOTAL_BITS)

        for (f in 0 until frames) {
            val patIdx = f % patternLen
            val bitIdx = patIdx / CHIPS_PER_BIT
            val sample = 0.5 * (st.interleavedPcm[f * 2] + st.interleavedPcm[f * 2 + 1])
            val chip = pn[patIdx].toDouble()
            accum[bitIdx] += sample * chip
            energy[bitIdx] += abs(sample)
        }

        val decoded = ByteArray(TOTAL_PAYLOAD_BYTES)
        var confidenceSum = 0.0
        for (b in 0 until TOTAL_BITS) {
            val bit = if (accum[b] >= 0.0) 1 else 0
            if (bit == 1) {
                decoded[b / 8] = (decoded[b / 8].toInt() or (1 shl (7 - (b % 8)))).toByte()
            }
            val norm = abs(accum[b]) / (energy[b] + 1e-9)
            confidenceSum += norm.coerceIn(0.0, 1.0)
        }
        val confidence = (confidenceSum / TOTAL_BITS).coerceIn(0.0, 1.0)
        val magicOk = decoded[0] == MAGIC_BYTE
        val expectedCrc = crc8(decoded, 0, 1 + PAYLOAD_MAX_ID_BYTES)
        val crcOk = decoded[1 + PAYLOAD_MAX_ID_BYTES] == expectedCrc
        val ownerRaw = String(decoded, 1, PAYLOAD_MAX_ID_BYTES, StandardCharsets.US_ASCII)
            .trimEnd('\u0000')
            .filter { it.code in 32..126 }

        val detected = magicOk && crcOk && ownerRaw.isNotEmpty()
        val msg = when {
            detected -> "Watermark personnel détecté (« $ownerRaw », CRC-8 valide). Indice technique, non preuve juridique."
            magicOk -> "Signature partielle détectée (CRC invalide ou audio fortement altéré)."
            else -> "Aucun watermark correspondant à cette clé secrète."
        }
        return WatermarkDetectionResult(detected, if (detected) ownerRaw else "", confidence, crcOk, msg)
    }

    /**
     * Optional subtle audible preview tag marker (periodic soft two-tone chime every 5 s, never applied to final export).
     */
    fun applyAudiblePreviewTag(source: SampleBuffer): SampleBuffer {
        val st = source.ensureStereo()
        val sr = st.sampleRate
        val pcm = st.interleavedPcm.copyOf()
        val interval = sr * 5
        val burstLen = (sr * 0.14).toInt()
        var start = sr // first marker at 1 s
        while (start < st.frameCount) {
            val end = minOf(st.frameCount, start + burstLen)
            for (i in start until end) {
                val t = (i - start).toDouble() / sr
                val env = sin(PI * (i - start).toDouble() / burstLen)
                val freq = if (t < 0.07) 1046.5 else 1318.5
                val chime = (sin(2.0 * PI * freq * t) * env * 0.07).toFloat()
                pcm[i * 2] = (pcm[i * 2] + chime).coerceIn(-1f, 1f)
                pcm[i * 2 + 1] = (pcm[i * 2 + 1] + chime).coerceIn(-1f, 1f)
            }
            start += interval
        }
        return SampleBuffer(sr, 2, pcm)
    }

    private fun encodePayload(ownerId: String): ByteArray {
        val out = ByteArray(TOTAL_PAYLOAD_BYTES)
        out[0] = MAGIC_BYTE
        val idBytes = ownerId.trim().take(PAYLOAD_MAX_ID_BYTES).toByteArray(StandardCharsets.US_ASCII)
        System.arraycopy(idBytes, 0, out, 1, idBytes.size)
        out[1 + PAYLOAD_MAX_ID_BYTES] = crc8(out, 0, 1 + PAYLOAD_MAX_ID_BYTES)
        return out
    }

    private fun seedFromKey(key: String): Long {
        val digest = MessageDigest.getInstance("SHA-256").digest(key.toByteArray(StandardCharsets.UTF_8))
        var seed = 0L
        for (i in 0 until 8) seed = (seed shl 8) or (digest[i].toLong() and 0xFFL)
        return seed
    }

    private fun generatePnSequence(seed: Long, len: Int): FloatArray {
        val rng = Random(seed)
        return FloatArray(len) { if (rng.nextBoolean()) 1f else -1f }
    }

    private fun crc8(data: ByteArray, offset: Int, length: Int): Byte {
        var crc = 0x00
        for (i in offset until offset + length) {
            crc = crc xor (data[i].toInt() and 0xFF)
            repeat(8) {
                crc = if ((crc and 0x80) != 0) ((crc shl 1) xor 0x07) and 0xFF else (crc shl 1) and 0xFF
            }
        }
        return crc.toByte()
    }
}
