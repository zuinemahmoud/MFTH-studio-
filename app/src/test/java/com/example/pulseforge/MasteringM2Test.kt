package com.example.pulseforge

import com.example.pulseforge.mastering.InMemoryStereoStream
import com.example.pulseforge.mastering.MasteringAnalyzer
import com.example.pulseforge.mastering.MasteringChain
import com.example.pulseforge.mastering.MasteringDspChain
import com.example.pulseforge.mastering.MasteringExporter
import com.example.pulseforge.mastering.MasteringStylesCatalog
import com.example.pulseforge.mastering.MasteringTarget
import com.example.pulseforge.mastering.MasteringTargetsRepository
import com.example.pulseforge.mastering.PlatformCheckStatus
import com.example.pulseforge.mastering.TruePeakLimiterParams
import com.example.pulseforge.model.SampleBuffer
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

class MasteringM2Test {

    private val testJson = Json { ignoreUnknownKeys = true }

    @Test
    fun targetsJson_containsAllRequiredPlatformsAndValidBounds() {
        val file = File("src/main/assets/mastering_targets.json")
        assertTrue("assets/mastering_targets.json must exist", file.exists())
        val targets = testJson.decodeFromString<List<MasteringTarget>>(file.readText())
        assertTrue("Must contain at least 20 standards, got ${targets.size}", targets.size >= 20)
        val ids = targets.map { it.id }.toSet()
        listOf(
            "spotify", "apple_music", "youtube", "tidal", "amazon_music",
            "deezer", "soundcloud_tiktok", "apple_podcasts", "aes_td1008",
            "ebu_r128", "ebu_r128_s1", "atsc_a85", "arib_tr_b32", "op_59",
            "gyt_282", "portaria_354", "netflix", "sony_aswg_r001_living",
            "acx_audiobook", "cd_club", "vinyl"
        ).forEach { expected ->
            assertTrue("Missing target $expected", expected in ids)
        }
        // Check Spotify -2 dBTP hot-track rule
        val spotify = targets.first { it.id == "spotify" }
        assertEquals(-1.0, spotify.effectiveMaxTruePeak(-15.0), 0.001)
        assertEquals(-2.0, spotify.effectiveMaxTruePeak(-12.0), 0.001)
    }

    @Test
    fun stylesCatalog_containsAll13RequestedStyles() {
        val styles = MasteringStylesCatalog.BUILT_IN_STYLES
        assertEquals(13, styles.size)
        val names = styles.map { it.name.lowercase() }
        assertTrue(names.any { it.contains("universel") })
        assertTrue(names.any { it.contains("raï") })
        assertTrue(names.any { it.contains("trap") })
        assertTrue(names.any { it.contains("bande chaude") })
        assertTrue(names.any { it.contains("club") })
    }

    @Test
    fun dspChain_lookaheadLimiterEnforcesCeilingAndFiniteOutput() {
        val sr = 48000
        val frames = 9600
        val pcm = FloatArray(frames * 2)
        for (i in 0 until frames) {
            val s = (sin(2.0 * PI * 440.0 * i / sr) * 1.4).toFloat() // intentionally hot > 0 dBFS
            pcm[i * 2] = s
            pcm[i * 2 + 1] = s
        }
        val chain = MasteringChain(
            inputGainDb = 0.0,
            compressor = com.example.pulseforge.mastering.BusCompressorParams(enabled = false),
            limiter = TruePeakLimiterParams(enabled = true, ceilingDbTp = -1.0, lookaheadMs = 3.0, releaseMs = 60.0)
        )
        val dsp = MasteringDspChain(sr, highQuality = true).apply { configure(chain) }
        val latency = dsp.latencyFrames
        assertTrue("Lookahead limiter must expose positive latency for A/B alignment", latency > 0)

        val padded = FloatArray((frames + latency) * 2)
        System.arraycopy(pcm, 0, padded, 0, pcm.size)
        dsp.processBlock(padded, frames + latency)

        val aligned = FloatArray(frames * 2)
        System.arraycopy(padded, latency * 2, aligned, 0, frames * 2)

        assertTrue(aligned.all { it.isFinite() })
        val maxSample = aligned.maxOf { abs(it) }
        // -1.0 dBTP ≈ 0.891 linear
        assertTrue("Limiter ceiling must hold around -1 dBTP (0.891), got $maxSample", maxSample <= 0.91f)
        assertTrue("Limiter must report positive gain reduction on hot signal", dsp.maxLimiterReductionDb > 2.0)
    }

    @Test
    fun wav16TpdfDither_hasValidHeaderAndExactSize() {
        val sr = 44100
        val frames = 4410
        val pcm = FloatArray(frames * 2) { idx ->
            (sin(2.0 * PI * 1000.0 * (idx / 2) / sr) * 0.4).toFloat()
        }
        val wav = MasteringExporter.encodeWav16WithTpdfDither(SampleBuffer(sr, 2, pcm))
        assertEquals(44 + frames * 4, wav.size)
        assertEquals("RIFF", String(wav, 0, 4, Charsets.US_ASCII))
        assertEquals("WAVE", String(wav, 8, 4, Charsets.US_ASCII))
        assertEquals("data", String(wav, 36, 4, Charsets.US_ASCII))
    }

    @Test
    fun platformEvaluation_flagsHotTrackOnSpotifyWithNegativeGain() {
        val sr = 48000
        val frames = sr * 3
        val pcm = FloatArray(frames * 2)
        for (i in 0 until frames) {
            val s = (sin(2.0 * PI * 1000.0 * i / sr) * 0.95).toFloat() // very loud ~ -0.4 LUFS
            pcm[i * 2] = s
            pcm[i * 2 + 1] = s
        }
        val analyzer = MasteringAnalyzer(sr, "Hot Master", MasteringTarget.STREAMING_DEFAULT)
        analyzer.processBlock(pcm, frames)
        val analysis = analyzer.finalizeAnalysis()

        val rows = MasteringTargetsRepository.evaluateAllPlatforms(
            analysis,
            listOf(MasteringTarget.STREAMING_DEFAULT, MasteringTarget.EBU_R128)
        )
        val spotify = rows.first { it.target.id == "spotify" }
        assertTrue("Hot track must trigger negative platform gain", spotify.platformGainDb < -5.0)
        assertEquals(PlatformCheckStatus.RED, spotify.status) // TP > -2 dBTP
    }

    @Test
    fun resampler_48kTo441k_producesExpectedFrameCount() {
        val src = SampleBuffer(48000, 2, FloatArray(48000 * 2) { 0.25f })
        val dst = MasteringExporter.resampleStereo(src, 44100)
        assertEquals(44100, dst.sampleRate)
        assertEquals(44100, dst.frameCount)
    }
}
