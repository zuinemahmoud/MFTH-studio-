package com.example.pulseforge

import com.example.pulseforge.ai.AiActionParser
import com.example.pulseforge.ai.AiTransportAdapter
import com.example.pulseforge.ai.FallbackBudget
import com.example.pulseforge.ai.FallbackOrchestrator
import com.example.pulseforge.model.PulseForgeProject
import com.example.pulseforge.providers.ProviderConfig
import com.example.pulseforge.providers.ProviderHttpResult
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FallbackOrchestratorTest {

    private val validJson = """{"resume":"Beat 100 BPM","actions":[{"op":"set_tempo","bpm":100}]}"""

    private class FakeTransport(
        private val discoverHandler: (ProviderConfig) -> Result<List<String>> = { Result.success(listOf("model-a")) },
        private val sendHandler: (ProviderConfig, String, String) -> ProviderHttpResult
    ) : AiTransportAdapter {
        var calls = mutableListOf<Pair<String, String>>()
        override suspend fun discoverModels(provider: ProviderConfig, apiKey: String?): Result<List<String>> =
            discoverHandler(provider)

        override suspend fun sendCompletion(
            provider: ProviderConfig,
            apiKey: String?,
            modelId: String,
            systemPrompt: String,
            userPrompt: String
        ): ProviderHttpResult {
            calls.add(provider.id to modelId)
            return sendHandler(provider, modelId, userPrompt)
        }
    }

    @Test
    fun `429 pauses provider with Retry-After and falls back to next provider`() = runTest {
        var now = 1_000L
        val fake = FakeTransport { p, _, _ ->
            if (p.id == "p1") ProviderHttpResult(429, "rate limited", retryAfterSeconds = 12L)
            else ProviderHttpResult(200, validJson, latencyMs = 85L)
        }
        val orch = FallbackOrchestrator(fake, AiActionParser(), clockMs = { now }, sleeper = { now += it })
        val providers = listOf(
            ProviderConfig("p1", "P1", "https://p1.example/v1", modelId = "m1", enabled = true, cachedModels = listOf("m1"), modelsCachedAtMs = now),
            ProviderConfig("p2", "P2", "https://p2.example/v1", modelId = "m2", enabled = true, cachedModels = listOf("m2"), modelsCachedAtMs = now)
        )

        val res = orch.executeWithFallback("beat", PulseForgeProject.createDefault(), "{}", providers, { "k" })
        assertEquals("p2", res.usedProviderId)
        assertFalse(res.proposal.usedLocalFallback)
        assertTrue(res.updatedProviders[0].cooldownUntilMs >= now + 12_000L)
    }

    @Test
    fun `401 disables invalid key provider and succeeds on next`() = runTest {
        val now = 5_000L
        val fake = FakeTransport { p, _, _ ->
            if (p.id == "p1") ProviderHttpResult(401, "unauthorized")
            else ProviderHttpResult(200, validJson)
        }
        val orch = FallbackOrchestrator(fake, AiActionParser(), clockMs = { now }, sleeper = {})
        val providers = listOf(
            ProviderConfig("p1", "BadKey", "https://p1.example/v1", modelId = "m1", enabled = true, cachedModels = listOf("m1"), modelsCachedAtMs = now),
            ProviderConfig("p2", "GoodKey", "https://p2.example/v1", modelId = "m2", enabled = true, cachedModels = listOf("m2"), modelsCachedAtMs = now)
        )

        val res = orch.executeWithFallback("beat", PulseForgeProject.createDefault(), "{}", providers, { "k" })
        assertEquals("p2", res.usedProviderId)
        assertFalse("401 provider must be auto-disabled", res.updatedProviders[0].enabled)
    }

    @Test
    fun `404 rediscovers model once and retries cleanly`() = runTest {
        val now = 5_000L
        val fake = FakeTransport(
            discoverHandler = { Result.success(listOf("new-model-v2")) },
            sendHandler = { _, model, _ ->
                if (model == "old-model") ProviderHttpResult(404, "not found")
                else ProviderHttpResult(200, validJson)
            }
        )
        val orch = FallbackOrchestrator(fake, AiActionParser(), clockMs = { now }, sleeper = {})
        val providers = listOf(
            ProviderConfig("p1", "P1", "https://p1.example/v1", modelId = "old-model", enabled = true, cachedModels = listOf("old-model"), modelsCachedAtMs = now)
        )

        val res = orch.executeWithFallback("beat", PulseForgeProject.createDefault(), "{}", providers, { "k" })
        assertEquals("p1", res.usedProviderId)
        assertEquals("new-model-v2", res.updatedProviders[0].modelId)
    }

    @Test
    fun `broken JSON retries once with validation error then succeeds`() = runTest {
        val now = 5_000L
        var attempt = 0
        val fake = FakeTransport { _, _, userPrompt ->
            attempt++
            if (attempt == 1) {
                ProviderHttpResult(200, "Je ne sais pas renvoyer du JSON")
            } else {
                assertTrue("Retry must include previous validation error", userPrompt.contains("ERREUR PRÉCÉDENTE"))
                ProviderHttpResult(200, validJson)
            }
        }
        val orch = FallbackOrchestrator(fake, AiActionParser(), clockMs = { now }, sleeper = {})
        val providers = listOf(
            ProviderConfig("p1", "P1", "https://p1.example/v1", modelId = "m1", enabled = true, cachedModels = listOf("m1"), modelsCachedAtMs = now)
        )

        val res = orch.executeWithFallback("beat", PulseForgeProject.createDefault(), "{}", providers, { "k" })
        assertEquals(2, attempt)
        assertFalse(res.proposal.usedLocalFallback)
    }

    @Test
    fun `exhausted budget falls back explicitly to local algorithmic generator`() = runTest {
        var now = 0L
        val fake = FakeTransport { _, _, _ -> ProviderHttpResult(503, "down") }
        val orch = FallbackOrchestrator(
            transport = fake,
            parser = AiActionParser(),
            clockMs = { now },
            sleeper = { now += it }
        )
        val providers = listOf(
            ProviderConfig("p1", "Down", "https://p1.example/v1", modelId = "m1", enabled = true, cachedModels = listOf("m1"), modelsCachedAtMs = 0L)
        )

        val res = orch.executeWithFallback(
            userPrompt = "fais un beat raï à 100 BPM",
            project = PulseForgeProject.createDefault(),
            compactContextJson = "{}",
            providers = providers,
            apiKeyLookup = { "k" },
            budget = FallbackBudget.LIVE_10S
        )
        assertTrue(res.proposal.usedLocalFallback)
        assertEquals("Secours algorithmique local", res.proposal.sourceLabel)
        assertTrue(res.proposal.resume.contains("Raï", ignoreCase = true))
    }
}
