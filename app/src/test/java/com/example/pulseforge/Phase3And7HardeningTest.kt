package com.example.pulseforge

import com.example.pulseforge.ai.AiActionParser
import com.example.pulseforge.ai.AiTransportAdapter
import com.example.pulseforge.ai.FallbackBudget
import com.example.pulseforge.ai.FallbackOrchestrator
import com.example.pulseforge.files.ExportFormat
import com.example.pulseforge.files.ExportMetadata
import com.example.pulseforge.files.ProjectExporter
import com.example.pulseforge.files.WavCodec
import com.example.pulseforge.files.WavMetadata
import com.example.pulseforge.model.NoteEvent
import com.example.pulseforge.model.PulseForgeProject
import com.example.pulseforge.model.SampleBuffer
import com.example.pulseforge.providers.AiRoutingMode
import com.example.pulseforge.providers.LocalLlmDetector
import com.example.pulseforge.providers.LocalServerStatus
import com.example.pulseforge.providers.OpenAiCompatibleClient
import com.example.pulseforge.providers.ProviderConfig
import com.example.pulseforge.providers.ProviderHttpResult
import com.example.ui.theme.StudioThemePreset
import com.example.ui.theme.paletteForTheme
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.net.InetSocketAddress
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.TimeUnit
import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sin

class Phase3And7HardeningTest {

    private fun startLoopbackServer(handler: (HttpServer) -> Unit): HttpServer {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        handler(server)
        server.start()
        return server
    }

    private fun makeTestBuffer(frames: Int = 1024, sr: Int = 48000): SampleBuffer {
        val pcm = FloatArray(frames * 2)
        for (i in 0 until frames) {
            val s = (sin(2.0 * PI * 440.0 * i / sr) * 0.4).toFloat()
            pcm[i * 2] = s
            pcm[i * 2 + 1] = -s
        }
        return SampleBuffer(sr, 2, pcm)
    }

    private fun relativeLuminance(argb: Int): Double {
        fun channel(v: Int): Double {
            val s = (v and 0xFF) / 255.0
            return if (s <= 0.03928) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * channel(argb shr 16) + 0.7152 * channel(argb shr 8) + 0.0722 * channel(argb)
    }

    private fun contrastRatio(c1: androidx.compose.ui.graphics.Color, c2: androidx.compose.ui.graphics.Color): Double {
        fun toArgb(c: androidx.compose.ui.graphics.Color): Int {
            val r = (c.red * 255f).toInt().coerceIn(0, 255)
            val g = (c.green * 255f).toInt().coerceIn(0, 255)
            val b = (c.blue * 255f).toInt().coerceIn(0, 255)
            return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }
        val l1 = relativeLuminance(toArgb(c1))
        val l2 = relativeLuminance(toArgb(c2))
        val hi = maxOf(l1, l2)
        val lo = minOf(l1, l2)
        return (hi + 0.05) / (lo + 0.05)
    }

    // ---- Phase 3: Real Loopback HTTP Tests for Mode A/B AI ----

    @Test
    fun openAiClient_discoversModelsAndFiltersNonText() = runTest {
        val server = startLoopbackServer { s ->
            s.createContext("/v1/models") { ex ->
                val body = """{"data":[{"id":"qwen2.5:3b"},{"id":"whisper-large-v3"},{"id":"text-embedding-3-small"},{"id":"llama-3.2:1b"}]}"""
                val bytes = body.toByteArray(Charsets.UTF_8)
                ex.responseHeaders.add("Content-Type", "application/json")
                ex.sendResponseHeaders(200, bytes.size.toLong())
                ex.responseBody.use { it.write(bytes) }
            }
        }
        try {
            val port = server.address.port
            val client = OpenAiCompatibleClient(
                OkHttpClient.Builder().connectTimeout(2, TimeUnit.SECONDS).readTimeout(2, TimeUnit.SECONDS).build()
            )
            val cfg = ProviderConfig("local_t", "Local", "http://127.0.0.1:$port/v1", isLocalServer = true, requiresKey = false)
            val res = client.discoverModels(cfg, null)
            assertTrue(res.isSuccess)
            assertEquals(listOf("qwen2.5:3b", "llama-3.2:1b"), res.getOrThrow())
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun openAiClient_parsesSseStreamAndPreservesSmallMaxTokens() = runTest {
        var capturedRequestBody = ""
        val server = startLoopbackServer { s ->
            s.createContext("/v1/chat/completions") { ex ->
                capturedRequestBody = ex.requestBody.bufferedReader(Charsets.UTF_8).use { it.readText() }
                val sse = buildString {
                    append("data: {\"choices\":[{\"delta\":{\"content\":\"{\\\"ok\\\":\"}}]}\n\n")
                    append("data: {\"choices\":[{\"delta\":{\"content\":\"true}\"}}]}\n\n")
                    append("data: [DONE]\n\n")
                }.toByteArray(Charsets.UTF_8)
                ex.responseHeaders.add("Content-Type", "text/event-stream; charset=utf-8")
                ex.sendResponseHeaders(200, sse.size.toLong())
                ex.responseBody.use { it.write(sse) }
            }
        }
        try {
            val port = server.address.port
            val client = OpenAiCompatibleClient(
                OkHttpClient.Builder().connectTimeout(2, TimeUnit.SECONDS).readTimeout(2, TimeUnit.SECONDS).build()
            )
            val cfg = ProviderConfig("local_s", "Local", "http://127.0.0.1:$port/v1", modelId = "m1", isLocalServer = true, requiresKey = false)
            val partials = mutableListOf<String>()
            val res = client.sendChatCompletion(
                provider = cfg,
                apiKey = null,
                modelId = "m1",
                systemPrompt = "sys",
                userPrompt = "test",
                temperature = 0.0,
                maxTokens = 64,
                onStreamDelta = { partials.add(it) }
            )
            assertEquals(200, res.statusCode)
            assertEquals("{\"ok\":true}", res.body)
            assertTrue("Expected incremental SSE chunks", partials.size >= 2)
            assertTrue("max_tokens=64 must not be overridden to 128", capturedRequestBody.contains("\"max_tokens\":64"))
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun openAiClient_fallsBackFromStreamingOnHttp400() = runTest {
        var callCount = 0
        val server = startLoopbackServer { s ->
            s.createContext("/v1/chat/completions") { ex ->
                callCount++
                val body = ex.requestBody.bufferedReader(Charsets.UTF_8).use { it.readText() }
                if (body.contains("\"stream\":true")) {
                    val err = """{"error":"stream unsupported"}""".toByteArray(Charsets.UTF_8)
                    ex.sendResponseHeaders(400, err.size.toLong())
                    ex.responseBody.use { it.write(err) }
                } else {
                    val ok = """{"choices":[{"message":{"content":"{\"ok\":true}"}}]}""".toByteArray(Charsets.UTF_8)
                    ex.responseHeaders.add("Content-Type", "application/json")
                    ex.sendResponseHeaders(200, ok.size.toLong())
                    ex.responseBody.use { it.write(ok) }
                }
            }
        }
        try {
            val port = server.address.port
            val client = OpenAiCompatibleClient()
            val cfg = ProviderConfig("local_400", "Local", "http://127.0.0.1:$port/v1", modelId = "m1", isLocalServer = true)
            val res = client.sendChatCompletion(cfg, null, "m1", "s", "u", onStreamDelta = {})
            assertEquals(2, callCount)
            assertEquals(200, res.statusCode)
            assertEquals("{\"ok\":true}", res.body)
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun localLlmDetector_probesOllamaTagsSafelyAndRejectsInvalidPorts() = runTest {
        val server = startLoopbackServer { s ->
            s.createContext("/v1/models") { ex ->
                ex.sendResponseHeaders(404, 0)
                ex.responseBody.close()
            }
            s.createContext("/api/tags") { ex ->
                val body = """{"models":[{"name":"qwen2.5:1.5b"},{"bad":123},{"name":""},{"name":"gemma2:2b"}]}""".toByteArray(Charsets.UTF_8)
                ex.responseHeaders.add("Content-Type", "application/json")
                ex.sendResponseHeaders(200, body.size.toLong())
                ex.responseBody.use { it.write(body) }
            }
        }
        try {
            val detector = LocalLlmDetector()
            val invalid = detector.probePort("127.0.0.1", 99999)
            assertEquals(LocalServerStatus.STOPPED, invalid.status)

            val probe = detector.probePort("127.0.0.1", server.address.port)
            assertEquals(LocalServerStatus.RUNNING, probe.status)
            assertEquals(listOf("qwen2.5:1.5b", "gemma2:2b"), probe.models)
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun fallbackOrchestrator_switchesLocalToCloudAndRejectsBlank200() = runTest {
        val calls = mutableListOf<String>()
        val fake = object : AiTransportAdapter {
            override suspend fun discoverModels(provider: ProviderConfig, apiKey: String?) = Result.success(listOf("m1"))
            override suspend fun sendCompletion(
                provider: ProviderConfig,
                apiKey: String?,
                modelId: String,
                systemPrompt: String,
                userPrompt: String
            ): ProviderHttpResult {
                calls.add(provider.id)
                return if (provider.id == "local_1") ProviderHttpResult(200, "   ") // blank 200
                else ProviderHttpResult(200, "Réponse cloud valide")
            }
        }
        val orch = FallbackOrchestrator(fake, AiActionParser(), clockMs = { 1000L }, sleeper = {})
        val providers = listOf(
            ProviderConfig("local_1", "Local", "http://127.0.0.1:11434/v1", modelId = "m1", isLocalServer = true, enabled = true),
            ProviderConfig("cloud_1", "Cloud", "https://api.example.com/v1", modelId = "m1", isLocalServer = false, enabled = true)
        )
        val res = orch.executeRawCompletionWithFallback(
            systemPrompt = "sys",
            userPrompt = "question",
            providers = providers,
            apiKeyLookup = { "k" },
            budget = FallbackBudget.LIVE_10S,
            routingMode = AiRoutingMode.LOCAL_FIRST,
            allowAutoSwitch = true
        )
        assertTrue(res.isSuccess)
        assertEquals(listOf("local_1", "cloud_1"), calls)
        assertEquals("Réponse cloud valide", res.getOrThrow().body)
    }

    // ---- Phase 6: Theme Contrast Check ----

    @Test
    fun daylightPalette_maintainsWcagContrastForTextAndButtons() {
        val p = paletteForTheme(StudioThemePreset.DAYLIGHT_STUDIO)
        assertTrue("Primary text on surface >= 7:1", contrastRatio(p.textPrimary, p.surface) >= 7.0)
        assertTrue("Secondary text on surface >= 5:1", contrastRatio(p.textSecondary, p.surface) >= 5.0)
        assertTrue("Muted text on surface >= 4.5:1", contrastRatio(p.textMuted, p.surface) >= 4.5)
        assertTrue("Button text on primary >= 4.5:1", contrastRatio(p.background, p.primary) >= 4.5)
        assertTrue("Button text on secondary >= 4.5:1", contrastRatio(p.background, p.secondary) >= 4.5)
        assertTrue("Button text on danger >= 4.5:1", contrastRatio(p.background, p.danger) >= 4.5)
    }

    // ---- Phase 7: Export, Metadata & Sanitization ----

    @Test
    fun wavWithRiffInfoMetadata_roundTripsCleanlyThroughDecoder() {
        val buf = makeTestBuffer(frames = 512, sr = 48000)
        val meta = WavMetadata(
            title = "Raï", // odd UTF-8 length test
            artist = "MFTH",
            software = "PulseForge Studio",
            comment = "100 BPM · 4/4"
        )
        val wav16 = WavCodec.encodePcm16(buf, meta)
        val wav24 = WavCodec.encodePcm24(buf, meta)

        // Verify RIFF size matches actual bytes - 8
        val bb16 = ByteBuffer.wrap(wav16).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(wav16.size - 8, bb16.getInt(4))
        assertTrue(String(wav16, Charsets.ISO_8859_1).contains("LIST"))
        assertTrue(String(wav16, Charsets.ISO_8859_1).contains("INFO"))
        assertTrue(String(wav16, Charsets.ISO_8859_1).contains("INAM"))
        assertTrue(String(wav16, Charsets.ISO_8859_1).contains("IART"))

        val bb24 = ByteBuffer.wrap(wav24).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(wav24.size - 8, bb24.getInt(4))

        // Verify decoder cleanly skips trailing LIST/INFO metadata and restores exact frame count
        val dec16 = WavCodec.decode(ByteArrayInputStream(wav16)).getOrThrow()
        assertEquals(512, dec16.frameCount)
        assertEquals(48000, dec16.sampleRate)
        assertTrue(dec16.interleavedPcm.all { it.isFinite() })

        val dec24 = WavCodec.decode(ByteArrayInputStream(wav24)).getOrThrow()
        assertEquals(512, dec24.frameCount)
    }

    @Test
    fun sanitizeFileName_stripsDiacriticsAndHandlesEdgeCases() {
        assertEquals("rai_electro_2026", ProjectExporter.sanitizeFileName("Raï Électro · 2026!"))
        assertEquals("pulseforge", ProjectExporter.sanitizeFileName("   ???   "))
        assertTrue(ProjectExporter.sanitizeFileName("A".repeat(80)).length <= 32)
    }

    @Test
    fun midiAndMusicXmlAndManifest_includeRichMetadataAndEscapeQuotes() {
        val manyNotes = (0 until 45).map { i ->
            NoteEvent(60 + (i % 12), i * 24L, 24L, 100)
        }
        val base = PulseForgeProject.createDefault().copy(name = "Session \"Live\" d'Été", bpm = 124f)
        val withNotes = base.copy(
            patterns = base.patterns.map { p ->
                if (p.id == base.activePatternId) p.copy(channelNotes = mapOf("lead" to manyNotes)) else p
            }
        )
        val meta = ExportMetadata(artist = "DJ \"Test\" & Co", includeMetadata = true)

        val midi = ProjectExporter.encodeMidiSmf(withNotes, bars = 2, includeMetadata = true)
        assertTrue("MIDI Track 0 must include FF 03 track name meta event", midi.indices.any { i ->
            i + 1 < midi.size && (midi[i].toInt() and 0xFF) == 0xFF && (midi[i + 1].toInt() and 0xFF) == 0x03
        })

        val xml = ProjectExporter.encodeMusicXml(withNotes, meta)
        assertTrue(xml.contains("&quot;Live&quot;"))
        assertTrue(xml.contains("d&apos;Été"))
        assertTrue(xml.contains("<creator type=\"composer\">DJ &quot;Test&quot; &amp; Co</creator>"))
        assertTrue(xml.contains("<sound tempo=\"124\"/>"))
        val noteCount = Regex("<pitch>").findAll(xml).count()
        assertEquals("All 45 notes should be exported (no silent 32-note truncation)", 45, noteCount)

        val manifestRaw = ProjectExporter.buildExportMetadataManifest(withNotes, ExportFormat.WAV_24, bars = 4, metadata = meta)
        val manifest = Json.parseToJsonElement(manifestRaw).jsonObject
        assertEquals(124, manifest["bpm"]?.jsonPrimitive?.int)
        assertEquals(4, manifest["bars"]?.jsonPrimitive?.int)
        assertFalse(manifestRaw.contains("apiKey", ignoreCase = true))
        assertFalse(manifestRaw.contains("Bearer", ignoreCase = true))
    }

    @Test(expected = IllegalArgumentException::class)
    fun flacEncoder_rejectsZeroFrameBufferCleanly() {
        ProjectExporter.encodeFlacVerbatim(SampleBuffer(48000, 2, FloatArray(0)))
    }
}
