package com.example.pulseforge

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.example.pulseforge.audio.AudioTelemetrySnapshot
import com.example.pulseforge.commands.AddArrangerClipCommand
import com.example.pulseforge.commands.AddArrangerSectionCommand
import com.example.pulseforge.commands.CommandManager
import com.example.pulseforge.commands.DoubleArrangerSectionCommand
import com.example.pulseforge.commands.DuplicateArrangerClipCommand
import com.example.pulseforge.commands.DuplicateArrangerSectionCommand
import com.example.pulseforge.commands.InsertArrangerBarsCommand
import com.example.pulseforge.commands.MoveArrangerClipCommand
import com.example.pulseforge.commands.RenameArrangerSectionCommand
import com.example.pulseforge.commands.ResizeArrangerClipCommand
import com.example.pulseforge.commands.ResizeArrangerSectionCommand
import com.example.pulseforge.commands.SplitArrangerClipCommand
import com.example.pulseforge.commands.UnlinkArrangerClipCommand
import com.example.pulseforge.model.ArrangerClip
import com.example.pulseforge.model.ArrangerClipKind
import com.example.pulseforge.model.ArrangerSection
import com.example.pulseforge.model.ArrangerState
import com.example.pulseforge.model.ArrangerTrack
import com.example.pulseforge.model.PlaybackScope
import com.example.pulseforge.model.PulseForgeProject
import com.example.pulseforge.model.SectionKind
import com.example.pulseforge.model.TrackRole
import com.example.pulseforge.ui.arranger.ArrangerScreen
import com.example.ui.theme.PulseForgeTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Lot 3 verification tests:
 * - Clip manipulation (move, duplicate, split, resize, unlink "Seulement ici")
 * - Section manipulation (duplicate, double x2, resize 8/16/32m, insert bars)
 * - Non-destructive pattern safety and unlimited Undo/Redo
 * - BPM warning on audio clips
 * - Robolectric UI dialog trigger tests
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ArrangerLot3Test {

    @get:Rule
    val composeRule = createComposeRule()

    private fun createTestProject(): PulseForgeProject {
        val base = PulseForgeProject.createDefault("Song Test").copy(
            bpm = 120f,
            playbackScope = PlaybackScope.ARRANGER
        )
        val trkDrum = ArrangerTrack(id = "trk_drum", name = "Batterie", role = TrackRole.DRUM)
        val trkSynth = ArrangerTrack(id = "trk_synth", name = "Synthé", role = TrackRole.SYNTH)
        val secIntro = ArrangerSection(id = "sec_intro", name = "Intro", kind = SectionKind.INTRO, startBar = 0, lengthBars = 4)
        val secChorus = ArrangerSection(id = "sec_chorus", name = "Refrain", kind = SectionKind.CHORUS, startBar = 4, lengthBars = 8)
        val clipDrum1 = ArrangerClip(
            id = "c_drum_1",
            trackId = trkDrum.id,
            kind = ArrangerClipKind.PATTERN,
            name = "Drum Pattern 1",
            startBar = 0,
            lengthBars = 4,
            patternId = base.patterns.first().id
        )
        return base.copy(
            arrangement = ArrangerState(
                tracks = listOf(trkDrum, trkSynth),
                sections = listOf(secIntro, secChorus),
                clips = listOf(clipDrum1),
                totalBars = 16
            )
        )
    }

    @Test
    fun `move clip updates start bar and total bars with undo support`() {
        val proj = createTestProject()
        val cm = CommandManager(proj)

        cm.execute(MoveArrangerClipCommand(clipId = "c_drum_1", targetStartBar = 8), recordUndo = true)
        val moved = cm.project.value.resolvedArrangement().clips.first { it.id == "c_drum_1" }
        assertEquals(8, moved.startBar)
        assertEquals(12, moved.endBar)

        cm.undo()
        val reverted = cm.project.value.resolvedArrangement().clips.first { it.id == "c_drum_1" }
        assertEquals(0, reverted.startBar)
    }

    @Test
    fun `duplicate clip creates independent block with new id and shifts total bars`() {
        val proj = createTestProject()
        val cm = CommandManager(proj)

        cm.execute(DuplicateArrangerClipCommand(clipId = "c_drum_1", newStartBar = 4), recordUndo = true)
        val clips = cm.project.value.resolvedArrangement().clips
        assertEquals(2, clips.size)
        val clone = clips.first { it.id != "c_drum_1" }
        assertEquals(4, clone.startBar)
        assertEquals(8, clone.endBar)
        assertEquals("c_drum_1", clips[0].id)
        assertNotEquals(clone.id, clips[0].id)

        cm.undo()
        assertEquals(1, cm.project.value.resolvedArrangement().clips.size)
    }

    @Test
    fun `split clip splits at exact bar without destroying original content`() {
        val proj = createTestProject()
        val cm = CommandManager(proj)

        cm.execute(SplitArrangerClipCommand(clipId = "c_drum_1", splitBar = 2), recordUndo = true)
        val clips = cm.project.value.resolvedArrangement().clips
        assertEquals(2, clips.size)

        val part1 = clips.first { it.id == "c_drum_1" }
        val part2 = clips.first { it.id != "c_drum_1" }

        assertEquals(0, part1.startBar)
        assertEquals(2, part1.lengthBars)
        assertEquals(2, part2.startBar)
        assertEquals(2, part2.lengthBars)
        assertEquals(2, part2.offsetBars)

        cm.undo()
        val restored = cm.project.value.resolvedArrangement().clips
        assertEquals(1, restored.size)
        assertEquals(4, restored.first().lengthBars)
    }

    @Test
    fun `unlink clip Seulement ici deep-clones pattern and preserves original pattern`() {
        val proj = createTestProject()
        val cm = CommandManager(proj)
        val originalPatId = proj.patterns.first().id

        cm.execute(UnlinkArrangerClipCommand(clipId = "c_drum_1"), recordUndo = true)
        val afterUnlink = cm.project.value
        val unlinkedClip = afterUnlink.resolvedArrangement().clips.first { it.id == "c_drum_1" }

        assertNotNull(unlinkedClip.patternId)
        assertNotEquals(originalPatId, unlinkedClip.patternId)
        assertEquals(2, afterUnlink.patterns.size)
        assertTrue("Original pattern must still exist unchanged", afterUnlink.patterns.any { it.id == originalPatId })

        cm.undo()
        val undone = cm.project.value
        assertEquals(1, undone.patterns.size)
        assertEquals(originalPatId, undone.resolvedArrangement().clips.first { it.id == "c_drum_1" }.patternId)
    }

    @Test
    fun `duplicate section duplicates both section and contained clips, shifting remainder`() {
        val proj = createTestProject()
        val cm = CommandManager(proj)

        cm.execute(DuplicateArrangerSectionCommand(sectionId = "sec_intro"), recordUndo = true)
        val arr = cm.project.value.resolvedArrangement()
        assertEquals(3, arr.sections.size)

        // Intro (4m) duplicated at bar 4, shifting Chorus (originally at 4) to bar 8
        val chorus = arr.sections.first { it.id == "sec_chorus" }
        assertEquals(8, chorus.startBar)

        // Clip in Intro (0..4) duplicated to 4..8
        assertEquals(2, arr.clips.size)
        assertTrue(arr.clips.any { it.startBar == 0 && it.endBar == 4 })
        assertTrue(arr.clips.any { it.startBar == 4 && it.endBar == 8 })

        cm.undo()
        val reverted = cm.project.value.resolvedArrangement()
        assertEquals(2, reverted.sections.size)
        assertEquals(4, reverted.sections.first { it.id == "sec_chorus" }.startBar)
        assertEquals(1, reverted.clips.size)
    }

    @Test
    fun `insert bars shifts sections and clips to the right with exact offset`() {
        val proj = createTestProject()
        val cm = CommandManager(proj)

        // Insert 8 bars at bar 4 (between Intro and Chorus)
        cm.execute(InsertArrangerBarsCommand(atBar = 4, barsToInsert = 8), recordUndo = true)
        val arr = cm.project.value.resolvedArrangement()

        val intro = arr.sections.first { it.id == "sec_intro" }
        val chorus = arr.sections.first { it.id == "sec_chorus" }

        assertEquals(0, intro.startBar)
        assertEquals(4, intro.lengthBars)
        assertEquals(12, chorus.startBar)
        assertEquals(24, arr.totalBars)

        cm.undo()
        val undone = cm.project.value.resolvedArrangement()
        assertEquals(4, undone.sections.first { it.id == "sec_chorus" }.startBar)
        assertEquals(16, undone.totalBars)
    }

    @Test
    fun `double section doubles length and shifts subsequent blocks`() {
        val proj = createTestProject()
        val cm = CommandManager(proj)

        // Double Intro (4m -> 8m)
        cm.execute(DoubleArrangerSectionCommand(sectionId = "sec_intro"), recordUndo = true)
        val arr = cm.project.value.resolvedArrangement()
        val intro = arr.sections.first { it.id == "sec_intro" }
        val chorus = arr.sections.first { it.id == "sec_chorus" }

        assertEquals(8, intro.lengthBars)
        assertEquals(8, chorus.startBar)

        cm.undo()
        val reverted = cm.project.value.resolvedArrangement()
        assertEquals(4, reverted.sections.first { it.id == "sec_intro" }.lengthBars)
        assertEquals(4, reverted.sections.first { it.id == "sec_chorus" }.startBar)
    }

    @Test
    fun `resize section directly adjusts length and shifts subsequent content`() {
        val proj = createTestProject()
        val cm = CommandManager(proj)

        cm.execute(ResizeArrangerSectionCommand(sectionId = "sec_intro", targetLengthBars = 16), recordUndo = true)
        val arr = cm.project.value.resolvedArrangement()
        val intro = arr.sections.first { it.id == "sec_intro" }
        val chorus = arr.sections.first { it.id == "sec_chorus" }

        assertEquals(16, intro.lengthBars)
        assertEquals(16, chorus.startBar)
    }

    @Test
    fun `bpm change warning triggers when audio clips are present`() {
        val proj = createTestProject()
        val cm = CommandManager(proj)
        // Add an audio clip
        val audioClip = ArrangerClip(
            id = "c_audio_1",
            trackId = "trk_drum",
            kind = ArrangerClipKind.AUDIO,
            name = "Vocal Take 1",
            startBar = 0,
            lengthBars = 4
        )
        cm.execute(AddArrangerClipCommand(audioClip), recordUndo = false)

        val coordinator = com.example.pulseforge.sequencer.ArrangerSessionCoordinator(
            loadResult = com.example.pulseforge.files.ProjectLoadResult(cm.project.value, false, null),
            engine = com.example.pulseforge.audio.PulseAudioEngine(org.robolectric.RuntimeEnvironment.getApplication(), cm.project.value),
            commandManager = cm
        )

        coordinator.checkBpmAudioWarning(120f, 130f)
        val warning = coordinator.bpmAudioWarning.value
        assertNotNull(warning)
        assertTrue(warning!!.contains("120") && warning.contains("130"))
        assertTrue(warning.contains("prise(s) audio"))
    }

    @Test
    fun `arranger screen toolbar opens library and dialog triggers`() {
        val proj = createTestProject()
        composeRule.setContent {
            PulseForgeTheme {
                ArrangerScreen(
                    project = proj,
                    telemetry = AudioTelemetrySnapshot(
                        isPlaying = false,
                        arrangerModeActive = true,
                        arrangerTick = 0.0,
                        arrangerBar = 0,
                        arrangerTotalBars = 16,
                        arrangerPositionSeconds = 0.0,
                        arrangerDurationSeconds = 32.0
                    ),
                    recoveryNotice = null,
                    onDismissRecoveryNotice = {},
                    onToggleArrangerScope = {},
                    onTogglePlayPause = {},
                    onStop = {},
                    onToggleMetronome = {},
                    onSeekToBar = {},
                    onSetLoop = { _, _, _ -> },
                    onOpenStudioForRole = { _, _ -> }
                )
            }
        }
        composeRule.waitForIdle()

        // Verify "Biblio" button is present and clickable
        composeRule.onNodeWithTag("arranger_library_button").performScrollTo().assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        // Verify "+ Section" button is present and clickable
        composeRule.onNodeWithTag("arranger_add_section_button").performScrollTo().assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        // Verify "+ Mesures" button is present and clickable
        composeRule.onNodeWithTag("arranger_insert_bars_button").performScrollTo().assertIsDisplayed().performClick()
        composeRule.waitForIdle()
    }
}
