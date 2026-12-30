package com.example.pulseforge

import com.example.pulseforge.ai.LocalAlgorithmicGenerator
import com.example.pulseforge.ai.QuickActionsRegistry
import com.example.pulseforge.ai.SmartSuggestionEngine
import com.example.pulseforge.ai.SuggestionKind
import com.example.pulseforge.audio.AudioTelemetrySnapshot
import com.example.pulseforge.audio.StudioPresets
import com.example.pulseforge.commands.CommandManager
import com.example.pulseforge.commands.SetChannelStepsCommand
import com.example.pulseforge.files.CustomStudioPreset
import com.example.pulseforge.files.PortableProfileManager
import com.example.pulseforge.files.PresetCategory
import com.example.pulseforge.files.UserPresetRepository
import com.example.pulseforge.model.PulseForgeProject
import com.example.pulseforge.model.StepData
import com.example.pulseforge.providers.AiRoutingMode
import com.example.pulseforge.ui.InteractiveWikiCatalog
import com.example.ui.theme.StudioThemePreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase458HardeningTest {

    @Test
    fun newLocalQuickActionsExecuteAndUndoCleanly() {
        val proj = PulseForgeProject.createDefault()
        val manager = CommandManager(proj)
        val byId = QuickActionsRegistry.allActions.associateBy { it.id }

        // Ensure hats have active steps before clear_hats
        val activeSteps = List(proj.activePattern.stepCount.coerceAtLeast(16)) { i ->
            StepData(active = i % 2 == 0, velocity = 0.8f, probability = 1f)
        }
        manager.execute(SetChannelStepsCommand(proj.activePatternId, "chat", activeSteps), recordUndo = false)
        manager.execute(SetChannelStepsCommand(proj.activePatternId, "ohat", activeSteps), recordUndo = false)
        val originalSwing = manager.project.value.swing

        val clearHatsCmd = byId.getValue("clear_hats").buildLocalCommand!!.invoke(manager.project.value)
        manager.execute(clearHatsCmd, recordUndo = true)
        assertTrue(manager.project.value.activePattern.channelSteps["chat"].orEmpty().none { it.active })
        assertTrue(manager.project.value.activePattern.channelSteps["ohat"].orEmpty().none { it.active })
        manager.undo()
        assertTrue(manager.project.value.activePattern.channelSteps["chat"].orEmpty().any { it.active })

        val swingCmd = byId.getValue("groove_boost").buildLocalCommand!!.invoke(manager.project.value)
        manager.execute(swingCmd, recordUndo = true)
        assertTrue(manager.project.value.swing > originalSwing)
        assertTrue(manager.project.value.swing <= 0.55f)
        manager.undo()
        assertEquals(originalSwing, manager.project.value.swing, 0.001f)

        val resetMixCmd = byId.getValue("reset_mix").buildLocalCommand!!.invoke(manager.project.value)
        manager.execute(resetMixCmd, recordUndo = true)
        assertEquals(0f, manager.project.value.masterFx.reverbMix, 0.001f)
        assertEquals(0f, manager.project.value.masterFx.delayMix, 0.001f)
        assertFalse(manager.project.value.masterFx.compEnabled)
    }

    @Test
    fun localAlgorithmicGeneratorSupportsDubFunkAndDnb() {
        val proj = PulseForgeProject.createDefault()
        val dub = LocalAlgorithmicGenerator.generateFromPrompt("groove dub spatial", proj)
        assertTrue(dub.resume.contains("Dub", ignoreCase = true))
        assertTrue(dub.commands.isNotEmpty())

        val funk = LocalAlgorithmicGenerator.generateFromPrompt("groove funk syncopé", proj)
        assertTrue(funk.resume.contains("Funk", ignoreCase = true))
        assertTrue(funk.commands.isNotEmpty())

        val dnb = LocalAlgorithmicGenerator.generateFromPrompt("drum and bass liquid 174", proj)
        assertTrue(dnb.resume.contains("Drum & Bass", ignoreCase = true))
        assertTrue(dnb.commands.isNotEmpty())

        assertTrue(StudioPresets.aiChainPresets.size >= 12)
        assertTrue(StudioPresets.aiChainPresets.any { it.id == "chain_dub_space" })
        assertTrue(StudioPresets.aiChainPresets.any { it.id == "chain_dnb_liquid" })
    }

    @Test
    fun presetRepositorySanitizesBoundsAndRoundTripsSinglePreset() {
        val repo = UserPresetRepository(context = null)
        val seeds = UserPresetRepository.builtInSeeds()
        assertTrue(seeds.size >= 18)
        assertEquals(seeds.size, seeds.map { it.id }.distinct().size)

        val corrupted = CustomStudioPreset(
            id = "   ",
            name = "   ",
            category = PresetCategory.HYBRID,
            bpm = 999f,
            swing = -2f,
            masterReverbMix = Float.NaN,
            masterDelayMix = 5f,
            kickGainDb = 42f,
            hatHighDb = -99f
        )
        val clean = repo.sanitize(corrupted)
        assertTrue(clean.id.startsWith("usr_"))
        assertEquals("Preset Studio", clean.name)
        assertEquals(PulseForgeProject.MAX_BPM, clean.bpm, 0.01f)
        assertEquals(0f, clean.swing, 0.01f)
        assertEquals(0.16f, clean.masterReverbMix, 0.01f)
        assertEquals(0.8f, clean.masterDelayMix, 0.01f)
        assertEquals(6f, clean.kickGainDb, 0.01f)
        assertEquals(-12f, clean.hatHighDb, 0.01f)

        val singleJson = repo.exportSinglePresetJson(seeds.last())
        val (_, mergedSame) = repo.importSinglePresetJson(seeds, singleJson).getOrThrow()
        assertEquals(seeds.size, mergedSame.size)

        val novel = seeds.last().copy(id = "custom_single_new", name = "Mon Dub Custom")
        val novelJson = repo.exportSinglePresetJson(novel)
        val (inserted, mergedNew) = repo.importSinglePresetJson(seeds, novelJson).getOrThrow()
        assertEquals("custom_single_new", inserted.id)
        assertEquals(seeds.size + 1, mergedNew.size)
    }

    @Test
    fun portableProfilePreservesExactQuickActionOrder() {
        val customOrder = listOf("ai_dnb", "clear_hats", "groove_boost", "humanize", "clear_hats")
        val raw = PortableProfileManager.exportProfileJsonOrdered(
            theme = StudioThemePreset.CYBER_AMBER,
            stableBufferMode = true,
            lowPowerMode = false,
            routingMode = AiRoutingMode.CLOUD_FIRST,
            autoSwitchAiMode = true,
            customSystemGuidance = "Test",
            pinnedQuickActionOrder = customOrder,
            providers = emptyList()
        )
        val parsed = PortableProfileManager.parseAndValidate(raw).getOrThrow()
        assertEquals(
            listOf("ai_dnb", "clear_hats", "groove_boost", "humanize"),
            parsed.pinnedQuickActionIds
        )
    }

    @Test
    fun smartSuggestionEngineEmitsCpuLocalCommandAndOpenPresets() {
        val baseProj = PulseForgeProject.createDefault()
        val cpuTelemetry = AudioTelemetrySnapshot(
            cpuLoadPercent = 82f,
            underrunCount = 0,
            isBluetoothOutput = false,
            stableBufferMode = false
        )
        val cpuSugs = SmartSuggestionEngine.buildSuggestions(
            project = baseProj,
            telemetry = cpuTelemetry,
            activeTabId = "rack",
            routingMode = AiRoutingMode.CLOUD_FIRST,
            providers = emptyList()
        )
        assertTrue(cpuSugs.any { it.id == "sug_cpu_stable" && it.kind == SuggestionKind.ENABLE_STABLE_AUDIO })

        val flatSteps = List(16) { i -> StepData(active = i % 2 == 0, velocity = 0.75f, probability = 1f) }
        val flatProj = baseProj.copy(
            swing = 0.04f,
            automations = emptyList(),
            patterns = listOf(
                baseProj.activePattern.copy(
                    channelSteps = mapOf("kick" to flatSteps, "snare" to flatSteps)
                )
            )
        )
        val rackSugs = SmartSuggestionEngine.buildSuggestions(
            project = flatProj,
            telemetry = AudioTelemetrySnapshot(stableBufferMode = true, cpuLoadPercent = 20f),
            activeTabId = "rack",
            routingMode = AiRoutingMode.CLOUD_FIRST,
            providers = emptyList()
        )
        assertTrue(rackSugs.any { it.kind == SuggestionKind.LOCAL_COMMAND && it.payload == "humanize" })
        assertTrue(rackSugs.any { it.kind == SuggestionKind.OPEN_PRESETS })
    }

    @Test
    fun interactiveWikiSearchIgnoresDiacritics() {
        val matches = InteractiveWikiCatalog.search("bibliotheque")
        assertTrue(matches.any { it.id == "presets_library" })
        val ecoMatches = InteractiveWikiCatalog.search("economie")
        assertTrue(ecoMatches.any { it.id == "audio_diag" })
    }
}
