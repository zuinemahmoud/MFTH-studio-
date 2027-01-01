package com.example.pulseforge

import com.example.pulseforge.commands.AddChannelCommand
import com.example.pulseforge.commands.CommandManager
import com.example.pulseforge.commands.DeleteChannelCommand
import com.example.pulseforge.commands.UpdateChannelInstrumentCommand
import com.example.pulseforge.model.AutomationLane
import com.example.pulseforge.model.ChannelKind
import com.example.pulseforge.model.DrumType
import com.example.pulseforge.model.PulseForgeProject
import com.example.pulseforge.model.SynthParams
import com.example.pulseforge.sequencer.PatternSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChannelEditorCommandsTest {

    @Test
    fun `addChannel and deleteChannel support undo redo and clean up steps notes mixer and automation`() {
        val base = PulseForgeProject.createDefault()
        val initialCount = base.channels.size
        val mgr = CommandManager(base) {}

        mgr.execute(
            AddChannelCommand(
                name = "Lead Forge",
                kind = ChannelKind.POLY_SYNTH,
                colorHex = 0xFF00E5FFL,
                synthParams = SynthParams(presetName = "Lead Cyber", osc1Wave = "saw", cutoffHz = 3200f),
                idOverride = "synth_lead"
            )
        )
        val afterAdd = mgr.project.value
        assertEquals(initialCount + 1, afterAdd.channels.size)
        assertNotNull(afterAdd.mixer.firstOrNull { it.channelId == "synth_lead" })
        assertEquals(afterAdd.activePattern.stepCount, afterAdd.activePattern.channelSteps["synth_lead"]?.size)
        assertTrue(afterAdd.activePattern.channelNotes.containsKey("synth_lead"))

        // Undo removes added channel
        mgr.undo()
        assertEquals(initialCount, mgr.project.value.channels.size)
        mgr.redo()
        assertEquals(initialCount + 1, mgr.project.value.channels.size)

        // Add channel-scoped automation and delete channel
        val withAuto = mgr.project.value.copy(
            automations = listOf(AutomationLane(targetParam = "mix.synth_lead.volume"))
        )
        val delMgr = CommandManager(withAuto) {}
        delMgr.execute(DeleteChannelCommand("synth_lead"))
        val afterDel = delMgr.project.value
        assertNull(afterDel.channels.firstOrNull { it.id == "synth_lead" })
        assertNull(afterDel.mixer.firstOrNull { it.channelId == "synth_lead" })
        assertNull(afterDel.activePattern.channelSteps["synth_lead"])
        assertTrue(afterDel.automations.isEmpty())

        delMgr.undo()
        assertNotNull(delMgr.project.value.channels.firstOrNull { it.id == "synth_lead" })
    }

    @Test
    fun `deleteChannel refuses to remove last remaining channel`() {
        val base = PulseForgeProject.createDefault()
        val single = base.copy(channels = listOf(base.channels.first()))
        val after = DeleteChannelCommand(single.channels.first().id).apply(single)
        assertEquals(1, after.channels.size)
    }

    @Test
    fun `updateChannelInstrument clamps pitch and decay and propagates to PatternSnapshot`() {
        val base = PulseForgeProject.createDefault()
        val kickId = base.channels.first().id
        val updated = UpdateChannelInstrumentCommand(
            channelId = kickId,
            name = "Kick Heavy",
            drumType = DrumType.KICK,
            pitchSemitones = 20f,
            decayScale = 4.0f
        ).apply(base)
        val ch = updated.channels.first()
        assertEquals("Kick Heavy", ch.name)
        assertEquals(12f, ch.pitchSemitones, 0.001f)
        assertEquals(2.5f, ch.decayScale, 0.001f)

        val snap = PatternSnapshot.fromProject(updated)
        assertEquals(12f, snap.channelPitchSemitones[0], 0.001f)
        assertEquals(2.5f, snap.channelDecayScale[0], 0.001f)
    }
}
