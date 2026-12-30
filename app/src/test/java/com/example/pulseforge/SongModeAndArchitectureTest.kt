package com.example.pulseforge

import com.example.pulseforge.audio.MidiCcMapping
import com.example.pulseforge.audio.MidiTarget
import com.example.pulseforge.audio.PulseAudioEngine
import com.example.pulseforge.commands.AddPatternToSongCommand
import com.example.pulseforge.commands.ClearSongArrangementCommand
import com.example.pulseforge.commands.DeletePatternCommand
import com.example.pulseforge.commands.DuplicatePatternCommand
import com.example.pulseforge.commands.MoveSongSectionCommand
import com.example.pulseforge.commands.RemoveSongSectionCommand
import com.example.pulseforge.commands.RenamePatternCommand
import com.example.pulseforge.commands.SelectActivePatternCommand
import com.example.pulseforge.commands.SetPlaybackScopeCommand
import com.example.pulseforge.files.PORTABLE_PROFILE_SCHEMA
import com.example.pulseforge.files.PortableProfileManager
import com.example.pulseforge.model.PlaybackScope
import com.example.pulseforge.model.PulseForgeProject
import com.example.pulseforge.providers.AiRoutingMode
import com.example.pulseforge.sequencer.SongRenderPlan
import com.example.pulseforge.ui.mixer.MeterPeakHold
import com.example.pulseforge.ui.mixer.MeterPeakHoldState
import com.example.ui.theme.StudioThemePreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class SongModeAndArchitectureTest {

    @Test
    fun songResolutionFallsBackToActivePatternWhenEmpty() {
        val proj = PulseForgeProject.createDefault()
        assertTrue(proj.songArrangement.isEmpty())
        val resolved = proj.resolvedSongPatterns()
        assertEquals(1, resolved.size)
        assertEquals(proj.activePattern.id, resolved.first().id)
        assertEquals(proj.activePattern.stepCount, proj.totalSongSteps())
        assertEquals(proj.activePattern.barsCount(), proj.totalSongBars())
    }

    @Test
    fun patternAndSongCommandsLifecycleAndGuards() {
        var proj = PulseForgeProject.createDefault()
        val firstId = proj.activePatternId

        // Last remaining pattern cannot be deleted
        val afterDeleteSingle = DeletePatternCommand(firstId).apply(proj)
        assertEquals(1, afterDeleteSingle.patterns.size)

        // Duplicate, rename, and switch
        proj = DuplicatePatternCommand(firstId, newPatternId = "p_drop").apply(proj)
        assertEquals(2, proj.patterns.size)
        assertEquals("p_drop", proj.activePatternId)

        proj = RenamePatternCommand("p_drop", "Drop Brut").apply(proj)
        assertEquals("Drop Brut", proj.patternById("p_drop")?.name)

        // Build Song timeline: [p1, p_drop, p1]
        proj = AddPatternToSongCommand(firstId).apply(proj)
        proj = AddPatternToSongCommand("p_drop").apply(proj)
        proj = AddPatternToSongCommand(firstId).apply(proj)
        assertEquals(listOf(firstId, "p_drop", firstId), proj.songArrangement)
        assertEquals(3, proj.resolvedSongPatterns().size)
        assertEquals(48, proj.totalSongSteps())
        assertEquals(3, proj.totalSongBars())

        // Reorder and remove
        proj = MoveSongSectionCommand(fromIndex = 1, toIndex = 0).apply(proj)
        assertEquals(listOf("p_drop", firstId, firstId), proj.songArrangement)
        proj = RemoveSongSectionCommand(2).apply(proj)
        assertEquals(listOf("p_drop", firstId), proj.songArrangement)

        // Switch playback scope
        proj = SetPlaybackScopeCommand(PlaybackScope.SONG).apply(proj)
        assertEquals(PlaybackScope.SONG, proj.playbackScope)

        // Deleting pattern removes references from songArrangement and updates activePatternId
        proj = SelectActivePatternCommand("p_drop").apply(proj)
        proj = DeletePatternCommand("p_drop").apply(proj)
        assertEquals(1, proj.patterns.size)
        assertEquals(firstId, proj.activePatternId)
        assertEquals(listOf(firstId), proj.songArrangement)

        // Clear timeline
        proj = ClearSongArrangementCommand().apply(proj)
        assertTrue(proj.songArrangement.isEmpty())
    }

    @Test
    fun renderOfflineSongProducesContinuousFiniteNonSilentAudio() {
        var proj = PulseForgeProject.createDefault().copy(bpm = 180f)
        val p1Id = proj.activePatternId
        proj = DuplicatePatternCommand(p1Id, newPatternId = "p_b").apply(proj)
        proj = AddPatternToSongCommand(p1Id).apply(proj)
        proj = AddPatternToSongCommand("p_b").apply(proj)
        proj = SetPlaybackScopeCommand(PlaybackScope.SONG).apply(proj)

        val sr = 24000
        val expectedFrames = SongRenderPlan.totalSongFrames(proj, sr)
        val pcm = PulseAudioEngine.renderOfflineSong(proj, sampleRate = sr, blockSize = 256)

        assertEquals(expectedFrames * 2, pcm.size)
        var maxAmp = 0f
        var nonFinite = 0
        for (sample in pcm) {
            if (!sample.isFinite()) nonFinite++
            val a = abs(sample)
            if (a > maxAmp) maxAmp = a
        }
        assertEquals(0, nonFinite)
        assertTrue("Expected audible song render output, maxAmp=$maxAmp", maxAmp > 0.05f)
        assertTrue("Expected peak limited output, maxAmp=$maxAmp", maxAmp <= 1.05f)
    }

    @Test
    fun portableProfileV2RoundTripAndV1BackwardsCompatibility() {
        val mappings = listOf(
            MidiCcMapping(cc = 11, target = MidiTarget.SWING),
            MidiCcMapping(cc = 21, target = MidiTarget.STUTTER_TOGGLE)
        )
        val exported = PortableProfileManager.exportProfileJsonOrdered(
            theme = StudioThemePreset.CYBER_AMBER,
            stableBufferMode = true,
            lowPowerMode = true,
            routingMode = AiRoutingMode.LOCAL_FIRST,
            autoSwitchAiMode = true,
            customSystemGuidance = "Concise tips",
            pinnedQuickActionOrder = listOf("ai_trap"),
            providers = emptyList(),
            localLlmHost = "192.168.1.42",
            midiMappings = mappings
        )
        val parsed = PortableProfileManager.parseAndValidate(exported).getOrThrow()
        assertEquals(PORTABLE_PROFILE_SCHEMA, parsed.mfthStudioSchema)
        assertEquals("192.168.1.42", parsed.localLlmHost)
        assertEquals(mappings, parsed.midiMappings)
        assertTrue(parsed.lowPowerMode)

        // Legacy schema v1 JSON without localLlmHost / midiMappings must still validate with defaults
        val legacyV1 = """
            {
              "mfthStudioSchema": 1,
              "appId": "pulseforge",
              "themeId": "cyber_amber",
              "stableBufferMode": true,
              "lowPowerMode": false
            }
        """.trimIndent()
        val legacyParsed = PortableProfileManager.parseAndValidate(legacyV1).getOrThrow()
        assertEquals("127.0.0.1", legacyParsed.localLlmHost)
        assertTrue(legacyParsed.midiMappings.isEmpty())
        assertFalse(legacyParsed.lowPowerMode)
    }

    @Test
    fun meterPeakHoldHoldsThenDecaysAndJumpsOnNewMax() {
        var st = MeterPeakHoldState()
        st = MeterPeakHold.step(st, currentPeak = 0.8f, nowMs = 1000L)
        assertEquals(0.8f, st.heldPeak, 0.001f)

        // Within holdMs (1100ms): stays pinned at 0.8
        st = MeterPeakHold.step(st, currentPeak = 0.1f, nowMs = 1800L)
        assertEquals(0.8f, st.heldPeak, 0.001f)

        // 500ms after hold expires (1000 + 1100 + 500 = 2600): decays by 0.5 * 0.85 = 0.425
        st = MeterPeakHold.step(st, currentPeak = 0.05f, nowMs = 2600L)
        assertTrue("Expected decay below 0.8, got ${st.heldPeak}", st.heldPeak < 0.79f)
        assertTrue("Expected decay above floor, got ${st.heldPeak}", st.heldPeak > 0.05f)

        // New higher peak immediately resets hold
        st = MeterPeakHold.step(st, currentPeak = 0.95f, nowMs = 2700L)
        assertEquals(0.95f, st.heldPeak, 0.001f)
        assertEquals(2700L, st.lastPeakTimeMs)
    }
}
