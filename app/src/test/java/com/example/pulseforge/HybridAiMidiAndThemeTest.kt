package com.example.pulseforge

import androidx.compose.ui.graphics.Color
import com.example.pulseforge.audio.MidiCcMapping
import com.example.pulseforge.audio.MidiMappingCodec
import com.example.pulseforge.audio.MidiTarget
import com.example.pulseforge.providers.AiRoutingMode
import com.example.pulseforge.providers.LocalLlmDetector
import com.example.pulseforge.providers.LocalServerProbeResult
import com.example.pulseforge.providers.LocalServerStatus
import com.example.pulseforge.providers.ProviderConfig
import com.example.pulseforge.ui.InteractiveWikiCatalog
import com.example.pulseforge.ui.WikiCategory
import com.example.ui.theme.StudioThemePreset
import com.example.ui.theme.paletteForTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

class HybridAiMidiAndThemeTest {

    private fun relativeLuminance(c: Color): Double {
        fun channel(v: Float): Double =
            if (v <= 0.03928f) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
        return 0.2126 * channel(c.red) + 0.7152 * channel(c.green) + 0.0722 * channel(c.blue)
    }

    private fun contrastRatio(a: Color, b: Color): Double {
        val la = relativeLuminance(a)
        val lb = relativeLuminance(b)
        return (max(la, lb) + 0.05) / (min(la, lb) + 0.05)
    }

    @Test
    fun `all 11 studio theme palettes pass WCAG contrast audit`() {
        assertEquals(11, StudioThemePreset.entries.size)
        for (preset in StudioThemePreset.entries) {
            val p = paletteForTheme(preset)
            val label = preset.name
            assertTrue("$label textPrimary/surface < 7.0", contrastRatio(p.textPrimary, p.surface) >= 7.0)
            assertTrue("$label textSecondary/surface < 4.5", contrastRatio(p.textSecondary, p.surface) >= 4.5)
            assertTrue("$label textMuted/surfaceElevated < 3.5", contrastRatio(p.textMuted, p.surfaceElevated) >= 3.5)
            assertTrue("$label primary/console < 4.5", contrastRatio(p.primary, p.console) >= 4.5)
            assertTrue("$label secondary/console < 4.5", contrastRatio(p.secondary, p.console) >= 4.5)
            assertTrue("$label positive/surface < 4.5", contrastRatio(p.positive, p.surface) >= 4.5)
            assertTrue("$label danger/surface < 4.0", contrastRatio(p.danger, p.surface) >= 4.0)
            val onButton = if (p.isLight) Color.White else p.background
            assertTrue("$label onPrimary/primary < 4.5", contrastRatio(onButton, p.primary) >= 4.5)
            assertTrue("$label onSecondary/secondary < 4.5", contrastRatio(onButton, p.secondary) >= 4.5)
        }
    }

    @Test
    fun `local host normalization and config builder distinguish loopback vs LAN`() {
        assertEquals("127.0.0.1", LocalLlmDetector.normalizeLocalHost("   "))
        assertEquals("192.168.1.42", LocalLlmDetector.normalizeLocalHost("http://192.168.1.42:11434/v1"))
        assertEquals("10.0.2.2", LocalLlmDetector.normalizeLocalHost("10.0.2.2/api"))

        val loopbackProbe = LocalServerProbeResult(
            host = "127.0.0.1",
            port = 11434,
            baseUrl = "http://127.0.0.1:11434/v1",
            status = LocalServerStatus.RUNNING,
            models = listOf("qwen2.5:3b"),
            latencyMs = 18L
        )
        val loopbackCfg = LocalLlmDetector.buildLocalProviderConfig(loopbackProbe)
        assertEquals("local_11434", loopbackCfg.id)
        assertTrue(loopbackCfg.isLocalServer)

        val lanProbe = loopbackProbe.copy(
            host = "192.168.1.25",
            baseUrl = "http://192.168.1.25:11434/v1"
        )
        val lanCfg = LocalLlmDetector.buildLocalProviderConfig(lanProbe)
        assertEquals("local_192_168_1_25_11434", lanCfg.id)
        assertTrue(lanCfg.name.contains("192.168.1.25"))
        assertTrue(lanCfg.looksLocal())
    }

    @Test
    fun `smart provider ordering prefers healthy low latency and defers cooldown`() {
        val now = 100_000L
        val cloudSlow = ProviderConfig(
            id = "c_slow", name = "Cloud Slow", baseUrl = "https://api.a.example/v1",
            lastLatencyMs = 950L, isLocalServer = false
        )
        val cloudFast = ProviderConfig(
            id = "c_fast", name = "Cloud Fast", baseUrl = "https://api.b.example/v1",
            lastLatencyMs = 210L, isLocalServer = false
        )
        val cloudCooldown = ProviderConfig(
            id = "c_cool", name = "Cloud Cool", baseUrl = "https://api.c.example/v1",
            lastLatencyMs = 90L, cooldownUntilMs = now + 30_000L, lastError = "429", isLocalServer = false
        )
        val localFast = ProviderConfig(
            id = "l_fast", name = "Local Fast", baseUrl = "http://127.0.0.1:11434/v1",
            lastLatencyMs = 45L, isLocalServer = true
        )
        val localSlow = ProviderConfig(
            id = "l_slow", name = "LAN Slow", baseUrl = "http://192.168.1.10:11434/v1",
            lastLatencyMs = 140L, isLocalServer = true
        )
        val input = listOf(cloudCooldown, cloudSlow, localSlow, cloudFast, localFast)

        val cloudFirst = AiRoutingMode.CLOUD_FIRST.orderProvidersSmart(input, allowAutoSwitch = true, nowMs = now)
        assertEquals(listOf("c_fast", "c_slow", "l_fast", "l_slow", "c_cool"), cloudFirst.map { it.id })

        val localFirst = AiRoutingMode.LOCAL_FIRST.orderProvidersSmart(input, allowAutoSwitch = true, nowMs = now)
        assertEquals(listOf("l_fast", "l_slow", "c_fast", "c_slow", "c_cool"), localFirst.map { it.id })

        val localOnly = AiRoutingMode.LOCAL_ONLY.orderProvidersSmart(input, allowAutoSwitch = false, nowMs = now)
        assertEquals(listOf("l_fast", "l_slow"), localOnly.map { it.id })
    }

    @Test
    fun `midi mapping codec handles learn overwrite removal and persistence`() {
        val defaults = MidiMappingCodec.defaultMappings
        assertEquals(MidiTarget.MASTER_VOLUME, MidiMappingCodec.targetForCc(defaults, 7))
        assertEquals(MidiTarget.XY_X, MidiMappingCodec.targetForCc(defaults, 1))

        val assigned = MidiMappingCodec.assign(defaults, cc = 20, target = MidiTarget.SWING)
        assertEquals(MidiTarget.SWING, MidiMappingCodec.targetForCc(assigned, 20))
        assertEquals(20, MidiMappingCodec.ccForTarget(assigned, MidiTarget.SWING))

        // Re-assigning CC 20 to STUTTER_TOGGLE clears previous SWING mapping cleanly
        val overwritten = MidiMappingCodec.assign(assigned, cc = 20, target = MidiTarget.STUTTER_TOGGLE)
        assertEquals(MidiTarget.STUTTER_TOGGLE, MidiMappingCodec.targetForCc(overwritten, 20))
        assertNull(MidiMappingCodec.ccForTarget(overwritten, MidiTarget.SWING))

        val removed = MidiMappingCodec.removeCc(overwritten, 20)
        assertNull(MidiMappingCodec.targetForCc(removed, 20))

        val roundTrip = MidiMappingCodec.decode(MidiMappingCodec.encode(overwritten))
        assertEquals(overwritten, roundTrip)

        // Corrupt or empty payloads gracefully fall back to defaults
        assertEquals(defaults, MidiMappingCodec.decode("{invalid json"))
        assertEquals(defaults, MidiMappingCodec.decode(""))
        assertFalse(MidiMappingCodec.decode(MidiMappingCodec.encode(listOf(MidiCcMapping(15, MidiTarget.PLAY_PAUSE)))).isEmpty())
    }

    @Test
    fun `interactive wiki filters by category and matches diacritic-insensitive queries`() {
        val lanHits = InteractiveWikiCatalog.search("sante lan", WikiCategory.AI_LOCAL)
        assertTrue(lanHits.any { it.id == "local_lan_llm" })

        val midiHits = InteractiveWikiCatalog.search("midi learn", WikiCategory.MIDI_LIVE)
        assertTrue(midiHits.any { it.id == "midi_learn" })

        val btHits = InteractiveWikiCatalog.search("bluetooth", WikiCategory.AUDIO_BT)
        assertTrue(btHits.any { it.id == "audio_diag" })

        val themeHits = InteractiveWikiCatalog.search("theme clair", WikiCategory.MIX_PRESETS)
        assertTrue(themeHits.any { it.id == "themes_accessibility" })

        val emptyScoped = InteractiveWikiCatalog.search("zzzz_inexistant", WikiCategory.MIDI_LIVE)
        assertTrue(emptyScoped.isEmpty())
    }
}
