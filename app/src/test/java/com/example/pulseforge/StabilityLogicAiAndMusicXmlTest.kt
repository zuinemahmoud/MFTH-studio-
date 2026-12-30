package com.example.pulseforge

import com.example.pulseforge.ai.AiActionParser
import com.example.pulseforge.ai.AiTransportAdapter
import com.example.pulseforge.ai.FallbackBudget
import com.example.pulseforge.ai.FallbackOrchestrator
import com.example.pulseforge.files.ProjectExporter
import com.example.pulseforge.files.RemoteSampleDownloader
import com.example.pulseforge.model.NoteEvent
import com.example.pulseforge.model.PulseForgeProject
import com.example.pulseforge.providers.AiRoutingMode
import com.example.pulseforge.providers.ProviderConfig
import com.example.pulseforge.providers.ProviderHttpResult
import com.example.pulseforge.ui.mixer.MeterPeakHold
import com.example.pulseforge.ui.mixer.MeterPeakHoldState
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class StabilityLogicAiAndMusicXmlTest {

    @Test
    fun meterPeakHold_decaysToZeroWhenPeakDrops() {
        var state = MeterPeakHold.step(MeterPeakHoldState(), currentPeak = 0.9f, nowMs = 1_000L)
        assertEquals(0.9f, state.heldPeak, 0.001f)

        // Still inside hold window
        state = MeterPeakHold.step(state, currentPeak = 0f, nowMs = 1_000L + MeterPeakHold.DEFAULT_HOLD_MS)
        assertEquals(0.9f, state.heldPeak, 0.001f)

        // Well past hold window with live peak = 0 -> decays cleanly all the way to 0
        state = MeterPeakHold.step(state, currentPeak = 0f, nowMs = 1_000L + MeterPeakHold.DEFAULT_HOLD_MS + 3_000L)
        assertEquals(0f, state.heldPeak, 0.001f)
    }

    @Test
    fun musicXmlExport_emitsMultipleMeasuresRestsAndChords() {
        val base = PulseForgeProject.createDefault()
        val notes = listOf(
            // Leading 96-tick rest in measure 1, then C4+E4 chord at tick 96
            NoteEvent(midiNote = 60, startTick = 96L, durationTicks = 96L, velocity = 100),
            NoteEvent(midiNote = 64, startTick = 96L, durationTicks = 96L, velocity = 98),
            // Note in measure 2 (tick 384+)
            NoteEvent(midiNote = 67, startTick = 480L, durationTicks = 96L, velocity = 105)
        )
        val updatedPattern = base.activePattern.copy(
            channelNotes = mapOf("melody" to notes)
        )
        val project = base.copy(patterns = listOf(updatedPattern), activePatternId = updatedPattern.id)

        val xml = ProjectExporter.encodeMusicXml(project)
        assertTrue("Expected measure 1", xml.contains("""<measure number="1">"""))
        assertTrue("Expected measure 2", xml.contains("""<measure number="2">"""))
        assertTrue("Expected chord tag for simultaneous notes", xml.contains("<chord/>"))
        assertTrue("Expected rest tags for gaps", xml.contains("<rest/>"))
        assertTrue("Expected trailing measure closing tag", xml.contains("</score-partwise>"))
    }

    @Test
    fun fallbackOrchestrator_recordsLatencyAndClearsErrorOnJsonRepairRetry() = runTest {
        var callCount = 0
        val fakeTransport = object : AiTransportAdapter {
            override suspend fun discoverModels(provider: ProviderConfig, apiKey: String?): Result<List<String>> =
                Result.success(listOf("test-model"))

            override suspend fun sendCompletion(
                provider: ProviderConfig,
                apiKey: String?,
                modelId: String,
                systemPrompt: String,
                userPrompt: String
            ): ProviderHttpResult {
                callCount++
                return if (callCount == 1) {
                    // First call returns invalid JSON
                    ProviderHttpResult(
                        statusCode = 200,
                        body = "not valid json at all",
                        latencyMs = 120L
                    )
                } else {
                    // Repair retry succeeds with higher latency
                    ProviderHttpResult(
                        statusCode = 200,
                        body = """{"resume":"Beat prêt","actions":[{"op":"set_tempo","bpm":124}]}""",
                        latencyMs = 345L
                    )
                }
            }
        }

        val provider = ProviderConfig(
            id = "prov_test",
            name = "Test Cloud",
            baseUrl = "https://api.example.com/v1",
            modelId = "test-model",
            enabled = true,
            lastError = "Ancienne erreur"
        )
        var fakeNowMs = 10_000L
        val orchestrator = FallbackOrchestrator(
            transport = fakeTransport,
            parser = AiActionParser(),
            clockMs = { fakeNowMs },
            sleeper = { fakeNowMs += it.coerceAtLeast(1_000L) }
        )
        val result = orchestrator.executeWithFallback(
            userPrompt = "mets à 124 BPM",
            project = PulseForgeProject.createDefault(),
            compactContextJson = "{}",
            providers = listOf(provider),
            apiKeyLookup = { "sk-test" },
            budget = FallbackBudget.STANDARD_60S,
            routingMode = AiRoutingMode.CLOUD_ONLY,
            allowAutoSwitch = false
        )

        assertEquals("prov_test", result.usedProviderId)
        val updated = result.updatedProviders.first()
        assertEquals(345L, updated.lastLatencyMs)
        assertNull(updated.lastError)
    }

    @Test
    fun remoteSampleDownloader_handlesUrlEdgeCases() {
        assertTrue(RemoteSampleDownloader.validateUrl("  HTTPS://cdn.example.org/snare.wav?dl=1  ").isSuccess)
        assertFalse(RemoteSampleDownloader.validateUrl("https://[::1]/loop.wav").isSuccess)
        assertFalse(RemoteSampleDownloader.validateUrl("https://10.0.0.5/loop.wav").isSuccess)
        assertFalse(RemoteSampleDownloader.validateUrl("https://demo.local/loop.wav").isSuccess)
        assertEquals("snare", RemoteSampleDownloader.inferDisplayName("https://cdn.example.org/snare.wav?dl=1"))
    }
}
