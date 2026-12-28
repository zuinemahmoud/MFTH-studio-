package com.example.pulseforge

import com.example.pulseforge.audio.PulseAudioEngine
import com.example.pulseforge.core.ErrorJournal
import com.example.pulseforge.files.PortableProfileManager
import com.example.pulseforge.model.PulseForgeProject
import com.example.pulseforge.providers.AiRoutingMode
import com.example.pulseforge.providers.ProviderConfig
import com.example.pulseforge.ui.InteractiveWikiCatalog
import com.example.ui.theme.StudioThemePreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase3And6CoreTest {

    @Test
    fun portableProfileRoundTripsAndScrubsSecrets() {
        val cloudWithFlag = ProviderConfig(
            id = "cloud_1",
            name = "Groq",
            baseUrl = "https://api.groq.com/openai/v1",
            modelId = "llama-3.3-70b-versatile",
            enabled = true,
            hasApiKey = true,
            isLocalServer = false
        )
        val localNode = ProviderConfig(
            id = "local_1",
            name = "Ollama",
            baseUrl = "http://127.0.0.1:11434/v1",
            modelId = "qwen2.5:3b",
            enabled = true,
            requiresKey = false,
            hasApiKey = false,
            isLocalServer = true
        )

        val rawJson = PortableProfileManager.exportProfileJson(
            theme = StudioThemePreset.DAYLIGHT_STUDIO,
            stableBufferMode = true,
            lowPowerMode = true,
            routingMode = AiRoutingMode.LOCAL_FIRST,
            autoSwitchAiMode = true,
            customSystemGuidance = "Test guidance",
            pinnedQuickActionIds = setOf("humanize", "fill_local"),
            providers = listOf(cloudWithFlag, localNode)
        )

        val parsed = PortableProfileManager.parseAndValidate(rawJson).getOrThrow()
        assertEquals(StudioThemePreset.DAYLIGHT_STUDIO.id, parsed.themeId)
        assertTrue(parsed.stableBufferMode)
        assertTrue(parsed.lowPowerMode)
        assertEquals(AiRoutingMode.LOCAL_FIRST.id, parsed.routingModeId)
        assertEquals(2, parsed.nonSecretProviders.size)
        assertTrue("All exported providers must strip hasApiKey flag", parsed.nonSecretProviders.all { !it.hasApiKey })
    }

    @Test
    fun portableProfileRejectsInvalidJsonAndForeignAppId() {
        assertTrue(PortableProfileManager.parseAndValidate("").isFailure)
        assertTrue(PortableProfileManager.parseAndValidate("not-json").isFailure)
        val foreign = """{"mfthStudioSchema":1,"appId":"other_app","themeId":"cyber"}"""
        assertTrue(PortableProfileManager.parseAndValidate(foreign).isFailure)
    }

    @Test
    fun aiRoutingModeOrdersLocalAndCloudAndRespectsAutoSwitch() {
        val cloud = ProviderConfig(
            id = "c1",
            name = "Cloud",
            baseUrl = "https://api.openai.com/v1",
            enabled = true,
            isLocalServer = false
        )
        val local = ProviderConfig(
            id = "l1",
            name = "Local",
            baseUrl = "http://127.0.0.1:11434/v1",
            enabled = true,
            isLocalServer = true
        )
        val disabledLocal = local.copy(id = "l_off", enabled = false)
        val list = listOf(cloud, local, disabledLocal)

        assertEquals(listOf("c1", "l1"), AiRoutingMode.CLOUD_FIRST.orderProviders(list, allowAutoSwitch = true).map { it.id })
        assertEquals(listOf("l1", "c1"), AiRoutingMode.LOCAL_FIRST.orderProviders(list, allowAutoSwitch = true).map { it.id })
        assertEquals(listOf("l1"), AiRoutingMode.LOCAL_FIRST.orderProviders(list, allowAutoSwitch = false).map { it.id })
        assertEquals(listOf("c1"), AiRoutingMode.CLOUD_FIRST.orderProviders(list, allowAutoSwitch = false).map { it.id })
        assertEquals(listOf("l1"), AiRoutingMode.LOCAL_ONLY.orderProviders(list, allowAutoSwitch = true).map { it.id })
        assertEquals(listOf("c1"), AiRoutingMode.CLOUD_ONLY.orderProviders(list, allowAutoSwitch = true).map { it.id })
    }

    @Test
    fun errorJournalCapsAt120AndRedactsSecrets() {
        ErrorJournal.clear()
        for (i in 1..150) {
            ErrorJournal.logInfo("Test", "Event #$i Bearer abcdef1234567890 sk-secret1234567890 gsk_topsecretkey12345")
        }
        val snap = ErrorJournal.snapshot()
        assertEquals(120, snap.size)
        val report = ErrorJournal.exportReport("1.0")
        assertFalse(report.contains("abcdef1234567890"))
        assertFalse(report.contains("sk-secret1234567890"))
        assertFalse(report.contains("gsk_topsecretkey12345"))
        assertTrue(report.contains("Bearer ***"))
        ErrorJournal.clear()
    }

    @Test
    fun interactiveWikiSearchFindsRelevantTabs() {
        val btMatches = InteractiveWikiCatalog.search("bluetooth")
        assertTrue(btMatches.any { it.id == "audio_diag" })

        val localMatches = InteractiveWikiCatalog.search("ollama")
        assertTrue(localMatches.any { it.tabId == "ai" })

        val mixerMatches = InteractiveWikiCatalog.search("sidechain")
        assertTrue(mixerMatches.any { it.tabId == "mixer" })
    }

    @Test
    fun offlineRenderProducesFiniteSamplesAndNonZeroAudio() {
        val project = PulseForgeProject.createDefault()
        val samples = PulseAudioEngine.renderOffline(project, totalFrames = 4096, sampleRate = 48000, blockSize = 256)
        assertEquals(4096 * 2, samples.size)
        assertTrue("Offline render must not contain NaN or Inf", samples.all { it.isFinite() })
        assertTrue("Default project render should produce audible signal", samples.any { kotlin.math.abs(it) > 0.001f })
    }
}
