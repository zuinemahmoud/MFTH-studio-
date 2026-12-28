package com.example.pulseforge

import com.example.pulseforge.ai.QuickActionsRegistry
import com.example.pulseforge.ai.SmartSuggestionEngine
import com.example.pulseforge.ai.SuggestionKind
import com.example.pulseforge.audio.AudioTelemetrySnapshot
import com.example.pulseforge.commands.CommandManager
import com.example.pulseforge.files.CustomStudioPreset
import com.example.pulseforge.files.PresetCategory
import com.example.pulseforge.files.UserPresetRepository
import com.example.pulseforge.model.PulseForgeProject
import com.example.pulseforge.providers.AiRoutingMode
import com.example.pulseforge.providers.ProviderConfig
import com.example.pulseforge.ui.InteractiveWikiCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase4And5CoreTest {

    @Test
    fun userPresetRepositorySeedsUniquePresetsAndDuplicatesSafely() {
        val repo = UserPresetRepository(context = null)
        val seeds = UserPresetRepository.builtInSeeds()
        assertTrue(seeds.size >= 6)
        assertEquals(seeds.size, seeds.map { it.id }.distinct().size)
        assertEquals(seeds.size, seeds.map { it.name.lowercase() }.distinct().size)

        val firstId = seeds.first().id
        val withDup = repo.duplicate(seeds, firstId)
        assertEquals(seeds.size + 1, withDup.size)
        assertTrue(withDup.first().name.endsWith("(2)"))
        assertEquals(withDup.size, withDup.map { it.name.lowercase() }.distinct().size)
    }

    @Test
    fun userPresetRepositoryBackupAndDeduplicatedImportRoundTrips() {
        val repo = UserPresetRepository(context = null)
        val initial = UserPresetRepository.builtInSeeds()
        val toggled = repo.toggleFavorite(initial, initial.last().id)
        assertTrue(toggled.last().isFavorite)

        val jsonBackup = repo.exportBackupJson(toggled)
        // Re-importing same backup should add 0 duplicates
        val mergedSame = repo.importBackupJson(toggled, jsonBackup).getOrThrow()
        assertEquals(toggled.size, mergedSame.size)
        assertEquals(mergedSame.size, mergedSame.map { it.id }.distinct().size)

        // Importing a conflicting name under a new ID gets deduplicated safely
        val conflict = CustomStudioPreset(
            id = "custom_conflict_1",
            name = toggled.first().name,
            category = PresetCategory.MASTER,
            bpm = 128f
        )
        val mergedConflict = repo.mergeWithoutDuplicates(toggled, listOf(conflict))
        assertEquals(toggled.size + 1, mergedConflict.size)
        assertEquals(mergedConflict.size, mergedConflict.map { it.name.lowercase() }.distinct().size)

        // Foreign appId rejected
        assertTrue(repo.importBackupJson(toggled, """{"schemaVersion":1,"appId":"other","presets":[]}""").isFailure)
        assertTrue(repo.importBackupJson(toggled, "").isFailure)
    }

    @Test
    fun customPresetAppliesAtomicallyInSingleUndo() {
        val initialProject = PulseForgeProject.createDefault()
        val originalBpm = initialProject.bpm
        val manager = CommandManager(initialProject)
        val preset = CustomStudioPreset(
            id = "test_preset",
            name = "Club Test",
            category = PresetCategory.MASTER,
            bpm = 136f,
            swing = 0.22f,
            masterReverbMix = 0.30f,
            masterDelayMix = 0.14f,
            masterCompEnabled = true
        )

        manager.execute(preset.buildApplyCommand(manager.project.value), recordUndo = true)
        assertEquals(136f, manager.project.value.bpm, 0.01f)
        assertEquals(0.22f, manager.project.value.swing, 0.01f)
        assertTrue(manager.canUndo.value)

        manager.undo()
        assertEquals(originalBpm, manager.project.value.bpm, 0.01f)
    }

    @Test
    fun smartSuggestionEngineAdaptsToTelemetryTabAndRoutingMode() {
        val proj = PulseForgeProject.createDefault()
        val btTelemetry = AudioTelemetrySnapshot(isBluetoothOutput = true, stableBufferMode = false, underrunCount = 2)
        val localProvider = ProviderConfig(
            id = "local_ollama",
            name = "Ollama",
            baseUrl = "http://127.0.0.1:11434/v1",
            enabled = true,
            isLocalServer = true
        )

        val btSuggestions = SmartSuggestionEngine.buildSuggestions(
            project = proj,
            telemetry = btTelemetry,
            activeTabId = "rack",
            routingMode = AiRoutingMode.LOCAL_FIRST,
            providers = listOf(localProvider)
        )
        assertTrue(btSuggestions.isNotEmpty())
        assertEquals(SuggestionKind.ENABLE_STABLE_AUDIO, btSuggestions.first().kind)

        val mixerNoComp = proj.copy(masterFx = proj.masterFx.copy(compEnabled = false))
        val mixSuggestions = SmartSuggestionEngine.buildSuggestions(
            project = mixerNoComp,
            telemetry = AudioTelemetrySnapshot(stableBufferMode = true),
            activeTabId = "mixer",
            routingMode = AiRoutingMode.LOCAL_FIRST,
            providers = listOf(localProvider)
        )
        assertTrue(mixSuggestions.any { it.payload == "ai_master_polish" && it.badge.contains("Mode B") })
    }

    @Test
    fun quickActionsRegistryAndWikiAreConsistentAndComplete() {
        val all = QuickActionsRegistry.allActions
        assertEquals(all.size, all.map { it.id }.distinct().size)
        assertEquals(all.size, all.map { it.label }.distinct().size)
        assertTrue(QuickActionsRegistry.defaultPinnedOrder.isNotEmpty())
        val validIds = all.map { it.id }.toSet()
        assertTrue(QuickActionsRegistry.defaultPinnedOrder.all { it in validIds })
        assertFalse(InteractiveWikiCatalog.search("preset").isEmpty())
        assertFalse(InteractiveWikiCatalog.search("raccourci").isEmpty())
    }
}
