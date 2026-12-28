package com.example.pulseforge

import com.example.pulseforge.ai.LocalAlgorithmicGenerator
import com.example.pulseforge.audio.AutoCurvePreset
import com.example.pulseforge.audio.AutomationEvaluator
import com.example.pulseforge.audio.MixerConsolePreset
import com.example.pulseforge.audio.StudioPresets
import com.example.pulseforge.commands.CommandManager
import com.example.pulseforge.model.PulseForgeProject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StudioPresetsAndStressTest {

    @Test
    fun allMixerPresetsExecuteAndUndoCleanly() {
        val initial = PulseForgeProject.createDefault()
        val manager = CommandManager(initial)

        MixerConsolePreset.entries.forEach { preset ->
            val before = manager.project.value
            val cmd = StudioPresets.buildMixerPresetCommand(before, preset)
            manager.execute(cmd, recordUndo = true)
            val after = manager.project.value
            assertEquals("Channels count preserved for ${preset.id}", before.channels.size, after.channels.size)

            manager.undo()
            assertEquals("Undo restores state for ${preset.id}", before.masterFx, manager.project.value.masterFx)
        }
    }

    @Test
    fun allAutomationCurvePresetsProduceNormalizedPoints() {
        val loopTicks = 384L
        val manager = CommandManager(PulseForgeProject.createDefault())

        AutoCurvePreset.entries.forEach { preset ->
            val cmd = StudioPresets.buildAutomationCurveCommand(
                targetParam = AutomationEvaluator.TARGET_MASTER_CUTOFF,
                loopTicks = loopTicks,
                preset = preset
            )
            manager.execute(cmd, recordUndo = true)
            val lane = manager.project.value.automations
                .firstOrNull { it.targetParam == AutomationEvaluator.TARGET_MASTER_CUTOFF }

            assertTrue("Lane exists for ${preset.id}", lane != null && lane.enabled)
            assertTrue("Points non-empty for ${preset.id}", lane!!.points.isNotEmpty())
            assertTrue(
                "All points inside [0..loopTicks] and [0..1] for ${preset.id}",
                lane.points.all { it.tick in 0L..loopTicks && it.value in 0f..1f }
            )
        }
    }

    @Test
    fun allAiChainPresetsGenerateValidSingleStepProposals() {
        val project = PulseForgeProject.createDefault()

        assertTrue("Expected 6 mixer presets", MixerConsolePreset.entries.size >= 6)
        assertTrue("Expected 10 chained AI presets", StudioPresets.aiChainPresets.size >= 10)
        StudioPresets.aiChainPresets.forEach { preset ->
            val proposal = LocalAlgorithmicGenerator.generateChainWorkflow(preset, project)
            assertTrue("Commands non-empty for ${preset.id}", proposal.commands.isNotEmpty())
            assertTrue("Action summaries non-empty for ${preset.id}", proposal.actionSummaries.isNotEmpty())

            val manager = CommandManager(project)
            manager.execute(proposal.toCompositeCommand(), recordUndo = true)
            assertTrue("Single undo available for ${preset.id}", manager.canUndo.value)
            manager.undo()
            assertEquals("Single undo restores BPM for ${preset.id}", project.bpm, manager.project.value.bpm, 0.01f)
        }
    }

    @Test
    fun allElevenStudioThemesRoundTripById() {
        val entries = com.example.ui.theme.StudioThemePreset.entries
        assertEquals("Expected 11 studio themes", 11, entries.size)
        entries.forEach { theme ->
            val parsed = com.example.ui.theme.StudioThemePreset.fromId(theme.id)
            assertEquals(theme, parsed)
            val palette = com.example.ui.theme.paletteForTheme(theme)
            assertEquals(theme, palette.preset)
        }
    }

    @Test
    fun localGeneratorHandlesAllExtendedStylesWithoutFallback() {
        val project = PulseForgeProject.createDefault()
        val cases = listOf(
            "gnawa chaabi groove" to "Gnawa",
            "reggaeton dembow" to "Reggaeton",
            "techno sombre 4/4" to "Techno",
            "boom bap old school" to "Boom Bap",
            "synthwave retro 80s" to "Synthwave",
            "drill sombre contretemps" to "Drill",
            "lo-fi detendu swing" to "Lo-Fi",
            "roulements rapides de charlestons" to "Roulements",
            "groove minimal épuré" to "Minimal"
        )
        cases.forEach { (prompt, expectedKeyword) ->
            val proposal = LocalAlgorithmicGenerator.generateFromPrompt(prompt, project)
            assertTrue("Proposal for '$prompt' must have commands", proposal.commands.isNotEmpty())
            assertTrue(
                "Proposal for '$prompt' should match '$expectedKeyword', got '${proposal.resume}'",
                proposal.resume.contains(expectedKeyword, ignoreCase = true)
            )
        }
    }
}
