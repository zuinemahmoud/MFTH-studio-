package com.example.pulseforge

import com.example.pulseforge.commands.ClearPatternCommand
import com.example.pulseforge.commands.CommandManager
import com.example.pulseforge.commands.SetPatternStepCountCommand
import com.example.pulseforge.commands.SetStepDetailsCommand
import com.example.pulseforge.commands.SetSwingCommand
import com.example.pulseforge.commands.SetTempoCommand
import com.example.pulseforge.commands.ToggleChannelMuteCommand
import com.example.pulseforge.commands.ToggleChannelSoloCommand
import com.example.pulseforge.commands.ToggleStepCommand
import com.example.pulseforge.files.ProjectRepository
import com.example.pulseforge.model.PROJECT_SCHEMA_VERSION
import com.example.pulseforge.model.PulseForgeProject
import com.example.pulseforge.sequencer.PatternSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.io.path.createTempDirectory

class ProjectCommandsAndJsonTest {

    @Test
    fun `command manager applies edits with full undo redo support`() {
        val initial = PulseForgeProject.createDefault()
        val manager = CommandManager(initial)

        val wasActive = initial.activePattern.getStep("kick", 1).active
        manager.execute(ToggleStepCommand("p1", "kick", 1))
        assertEquals(!wasActive, manager.project.value.activePattern.getStep("kick", 1).active)
        assertTrue(manager.canUndo.value)

        manager.execute(SetStepDetailsCommand("p1", "kick", 1, true, 0.42f, 0.65f))
        val detail = manager.project.value.activePattern.getStep("kick", 1)
        assertEquals(0.42f, detail.velocity, 0.001f)
        assertEquals(0.65f, detail.probability, 0.001f)

        manager.execute(SetTempoCommand(999f))
        assertEquals(PulseForgeProject.MAX_BPM, manager.project.value.bpm, 0.001f)

        manager.execute(SetSwingCommand(2f))
        assertEquals(PulseForgeProject.MAX_SWING, manager.project.value.swing, 0.001f)

        manager.execute(SetPatternStepCountCommand("p1", 32))
        assertEquals(32, manager.project.value.activePattern.stepCount)

        manager.execute(ClearPatternCommand("p1"))
        assertFalse(manager.project.value.activePattern.getStep("kick", 0).active)

        // Undo clear -> restores active kick
        manager.undo()
        assertTrue(manager.project.value.activePattern.getStep("kick", 0).active)
        assertTrue(manager.canRedo.value)

        // Redo clear
        manager.redo()
        assertFalse(manager.project.value.activePattern.getStep("kick", 0).active)
    }

    @Test
    fun `solo and mute reflect accurately in PatternSnapshot`() {
        val initial = PulseForgeProject.createDefault()
        val manager = CommandManager(initial)

        manager.execute(ToggleChannelSoloCommand("snare"))
        val snapSolo = PatternSnapshot.fromProject(manager.project.value)
        assertTrue("Kick should be effectively muted when snare is soloed", snapSolo.channelMutedEffective[0])
        assertFalse("Snare should remain audible when soloed", snapSolo.channelMutedEffective[1])

        manager.execute(ToggleChannelMuteCommand("snare"))
        val snapMutedSolo = PatternSnapshot.fromProject(manager.project.value)
        assertTrue("Muted snare stays muted even if soloed", snapMutedSolo.channelMutedEffective[1])
    }

    @Test
    fun `project repository saves and reloads versioned JSON atomically`() {
        val tempDir = createTempDirectory("pulseforge_test").toFile()
        try {
            val repo = ProjectRepository(tempDir)
            val original = PulseForgeProject.createDefault("Test Beat").copy(bpm = 134f, swing = 0.22f)
            val saveResult = repo.save(original)
            assertTrue(saveResult.isSuccess)

            val loaded = repo.loadOrDefault()
            assertEquals(PROJECT_SCHEMA_VERSION, loaded.schemaVersion)
            assertEquals("Test Beat", loaded.name)
            assertEquals(134f, loaded.bpm, 0.001f)
            assertEquals(0.22f, loaded.swing, 0.001f)
            assertEquals(original.channels.size, loaded.channels.size)
            assertEquals(original.activePattern.stepCount, loaded.activePattern.stepCount)
            assertEquals(
                original.activePattern.getStep("kick", 0),
                loaded.activePattern.getStep("kick", 0)
            )
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
