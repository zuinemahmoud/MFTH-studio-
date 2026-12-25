package com.example.pulseforge.mastering

import com.example.pulseforge.model.SampleBuffer
import kotlinx.coroutines.delay
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Base64
import java.util.concurrent.TimeUnit
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pure Kotlin Chromaprint-inspired audio fingerprinting engine (M5):
 * - Resamples stereo/mono input to 11 025 Hz mono
 * - 4096-sample Hann-windowed frames with 2/3 overlap (hop = 1365 samples)
 * - 12 log-spaced chroma pitch-class bands
 * - 32-bit sub-fingerprint hashes via temporal/spectral energy differences
 * Note: to be cross-validated against official fpcalc when targeting production AcoustID lookups.
 *
 * Includes real OkHttp clients for AcoustID (max 3 req/s) and MusicBrainz (max 1 req/s, mandatory User-Agent).
 */
object MasteringFingerprintAndLookup {

    const val TARGET_SR = 11025
    const val FRAME_SIZE = 4096
    const val HOP_SIZE = 1365 // 2/3 overlap (4096 / 3 ≈ 1365)
    private const val CHROMA_BANDS = 12
    private const val USER_AGENT = "PulseForge/1.0 (Android DAW Mastering; https://github.com/pulseforge)"

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val http = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    @Volatile private var lastAcoustIdReqMs = 0L
    @Volatile private var lastMusicBrainzReqMs = 0L

    fun computeFingerprint(buffer: SampleBuffer): AcousticFingerprint {
        val st = buffer.ensureStereo()
        val monoSrc = FloatArray(st.frameCount) { i ->
            0.5f * (st.interleavedPcm[i * 2] + st.interleavedPcm[i * 2 + 1])
        }
        val mono = resampleMonoLinear(monoSrc, st.sampleRate, TARGET_SR)
        val durationSec = mono.size.toDouble() / TARGET_SR

        if (mono.size < FRAME_SIZE) {
            return AcousticFingerprint(durationSec, TARGET_SR, 0, IntArray(0), "")
        }

        val fft = MasteringFft(FRAME_SIZE)
        val timeSamples = DoubleArray(FRAME_SIZE)
        val power = DoubleArray(FRAME_SIZE / 2 + 1)
        val re = DoubleArray(FRAME_SIZE)
        val im = DoubleArray(FRAME_SIZE)
        val binToChroma = IntArray(FRAME_SIZE / 2) { bin ->
            if (bin == 0) -1 else {
                val freq = bin.toDouble() * TARGET_SR / FRAME_SIZE
                if (freq < 28.0 || freq > 3520.0) -1 else {
                    val midi = 69.0 + 12.0 * (ln(freq / 440.0) / ln(2.0))
                    ((midi.roundToInt() % 12) + 12) % 12
                }
            }
        }

        val numFrames = ((mono.size - FRAME_SIZE) / HOP_SIZE) + 1
        val chromaSeq = Array(numFrames) { DoubleArray(CHROMA_BANDS) }

        for (f in 0 until numFrames) {
            val offset = f * HOP_SIZE
            for (n in 0 until FRAME_SIZE) {
                timeSamples[n] = mono[offset + n].toDouble()
            }
            fft.computePowerSpectrum(timeSamples, power, re, im)
            val chroma = chromaSeq[f]
            for (bin in 1 until FRAME_SIZE / 2) {
                val c = binToChroma[bin]
                if (c >= 0) {
                    chroma[c] += power[bin]
                }
            }
        }

        // Convert temporal/frequency chroma differences into 32-bit sub-fingerprints
        val hashes = mutableListOf<Int>()
        for (f in 2 until numFrames) {
            var h = 0
            var bit = 0
            for (c in 0 until CHROMA_BANDS) {
                val dTime = (chromaSeq[f][c] + chromaSeq[f - 1][c]) - (chromaSeq[f - 1][c] + chromaSeq[f - 2][c])
                if (dTime > 0.0 && bit < 32) h = h or (1 shl bit)
                bit++
                val nextC = (c + 1) % CHROMA_BANDS
                val dFreq = chromaSeq[f][c] - chromaSeq[f][nextC]
                if (dFreq > 0.0 && bit < 32) h = h or (1 shl bit)
                bit++
                if (bit < 32 && c < 8) {
                    val dDiag = chromaSeq[f][c] - chromaSeq[f - 1][nextC]
                    if (dDiag > 0.0) h = h or (1 shl bit)
                    bit++
                }
            }
            hashes += h
        }

        val arr = hashes.toIntArray()
        val bb = ByteBuffer.allocate(arr.size * 4).order(ByteOrder.BIG_ENDIAN)
        for (h in arr) bb.putInt(h)
        val encoded = Base64.getUrlEncoder().withoutPadding().encodeToString(bb.array())
        return AcousticFingerprint(durationSec, TARGET_SR, numFrames, arr, encoded)
    }

    /**
     * Normalized bitwise Hamming similarity (0.0 .. 1.0) between two fingerprints.
     * Values >= 0.85 strongly indicate duplicate or near-identical audio.
     */
    fun similarity(a: AcousticFingerprint, b: AcousticFingerprint): Double {
        val len = minOf(a.subFingerprints.size, b.subFingerprints.size)
        if (len == 0) return 0.0
        var matchingBits = 0L
        val totalBits = len.toLong() * 32L
        for (i in 0 until len) {
            val xor = a.subFingerprints[i] xor b.subFingerprints[i]
            matchingBits += (32 - Integer.bitCount(xor))
        }
        return matchingBits.toDouble() / totalBits.toDouble()
    }

    /**
     * Queries AcoustID API (max 3 req/s) using a user-provided key from https://acoustid.org/new-application
     * and enriches top match via MusicBrainz (max 1 req/s, mandatory User-Agent).
     */
    suspend fun lookupAcoustIdAndMusicBrainz(
        fingerprint: AcousticFingerprint,
        apiKey: String
    ): Result<List<AudioLookupMatch>> = runCatching {
        val cleanKey = apiKey.trim()
        require(cleanKey.isNotEmpty()) {
            "Clé AcoustID requise (gratuite non commerciale sur https://acoustid.org/new-application)."
        }
        require(fingerprint.encodedBase64.isNotEmpty()) {
            "Audio trop court pour calculer une empreinte fiable."
        }

        // Rate limit: AcoustID max 3 req/s (>= 340 ms spacing)
        val waitAc = 340L - (System.currentTimeMillis() - lastAcoustIdReqMs)
        if (waitAc > 0L) delay(waitAc)
        lastAcoustIdReqMs = System.currentTimeMillis()

        val form = FormBody.Builder()
            .add("client", cleanKey)
            .add("meta", "recordings+releasegroups+isrcs")
            .add("duration", fingerprint.durationSec.roundToInt().coerceAtLeast(1).toString())
            .add("fingerprint", fingerprint.encodedBase64)
            .build()
        val req = Request.Builder()
            .url("https://api.acoustid.org/v2/lookup")
            .header("User-Agent", USER_AGENT)
            .post(form)
            .build()

        val matches = mutableListOf<AudioLookupMatch>()
        http.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            require(resp.isSuccessful) { "AcoustID HTTP ${resp.code} : ${body.take(120)}" }
            val root = json.parseToJsonElement(body).jsonObject
            val results = root["results"]?.jsonArray ?: return@use
            for (r in results.take(5)) {
                val obj = r.jsonObject
                val id = obj["id"]?.jsonPrimitive?.content.orEmpty()
                val score = obj["score"]?.jsonPrimitive?.doubleOrNull ?: 0.0
                val rec = obj["recordings"]?.jsonArray?.firstOrNull()?.jsonObject
                val recId = rec?.get("id")?.jsonPrimitive?.content.orEmpty()
                var title = rec?.get("title")?.jsonPrimitive?.content.orEmpty()
                var artist = rec?.get("artists")?.jsonArray?.firstOrNull()?.jsonObject?.get("name")?.jsonPrimitive?.content.orEmpty()
                val release = rec?.get("releasegroups")?.jsonArray?.firstOrNull()?.jsonObject?.get("title")?.jsonPrimitive?.content.orEmpty()
                val isrc = rec?.get("isrcs")?.jsonArray?.firstOrNull()?.jsonPrimitive?.content.orEmpty()

                if (title.isBlank() && recId.isNotBlank()) {
                    // MusicBrainz fallback enrichment (max 1 req/s, mandatory User-Agent)
                    val mbWait = 1050L - (System.currentTimeMillis() - lastMusicBrainzReqMs)
                    if (mbWait > 0L) delay(mbWait)
                    lastMusicBrainzReqMs = System.currentTimeMillis()
                    runCatching {
                        val mbReq = Request.Builder()
                            .url("https://musicbrainz.org/ws/2/recording/$recId?fmt=json&inc=artists")
                            .header("User-Agent", USER_AGENT)
                            .get()
                            .build()
                        http.newCall(mbReq).execute().use { mbResp ->
                            if (mbResp.isSuccessful) {
                                val mbJson = json.parseToJsonElement(mbResp.body?.string().orEmpty()).jsonObject
                                title = mbJson["title"]?.jsonPrimitive?.content.orEmpty()
                                artist = mbJson["artist-credit"]?.jsonArray?.firstOrNull()?.jsonObject?.get("name")?.jsonPrimitive?.content.orEmpty()
                            }
                        }
                    }
                }
                matches += AudioLookupMatch(id, score, recId, title, artist, release, isrc)
            }
        }
        matches
    }

    private fun resampleMonoLinear(src: FloatArray, srcSr: Int, dstSr: Int): FloatArray {
        if (srcSr == dstSr || src.isEmpty()) return src
        val ratio = srcSr.toDouble() / dstSr.toDouble()
        val outLen = (src.size / ratio).toInt().coerceAtLeast(1)
        val out = FloatArray(outLen)
        for (i in 0 until outLen) {
            val pos = i * ratio
            val idx = pos.toInt().coerceIn(0, src.lastIndex)
            val next = (idx + 1).coerceAtMost(src.lastIndex)
            val frac = (pos - idx).toFloat()
            out[i] = src[idx] + (src[next] - src[idx]) * frac
        }
        return out
    }
}
