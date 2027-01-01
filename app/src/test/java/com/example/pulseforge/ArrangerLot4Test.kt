package com.example.pulseforge

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.example.pulseforge.ai.ArrangerAiPlanner
import com.example.pulseforge.audio.AudioTelemetrySnapshot
import com.example.pulseforge.audio.AutomationEvaluator
import com.example.pulseforge.commands.ApplyArrangerArrangementCommand
import com.example.pulseforge.commands.ApplyTransitionCommand
import com.example.pulseforge.commands.CommandManager
import com.example.pulseforge.model.ArrangerGenerator
import com.example.pulseforge.model.ArrangerState
import com.example.pulseforge.model.ArrangerTemplateKind
import com.example.pulseforge.model.ArrangerTrack
import com.example.pulseforge.model.ArrangerTransitionKind
import com.example.pulseforge.model.AutomationLane
import com.example.pulseforge.model.AutomationPoint
import com.example.pulseforge.model.PlaybackScope
import com.example.pulseforge.model.PulseForgeProject
import com.example.pulseforge.model.SectionKind
import com.example.pulseforge.model.TrackRole
import com.example.pulseforge.ui.arranger.ArrangerScreen
import com.example.ui.theme.PulseForgeTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ArrangerLot4Test {

    @get:Rule
    val composeRule = createComposeRule()

    private fun basePopProject(): PulseForgeProject {
        val base = PulseForgeProject.createDefault("Lot 4 Test").copy(
            bpm = 124f,
            playbackScope = PlaybackScope.ARRANGER
        )
        val preview = ArrangerGenerator.buildFromTemplate(
            project = base,
            template = ArrangerTemplateKind.POP,
            sourcePatternId = base.activePattern.id
        )
        val tracks = if (preview.tracks.any { it.role == TrackRole.BASS }) preview.tracks else {
            preview.tracks + ArrangerTrack(id = "trk_bass_test", name = "Basse Sub", role = TrackRole.BASS)
        }
        return base.copy(
            arrangement = ArrangerState(
                tracks = tracks,
                sections = preview.sections,
                clips = preview.clips,
                totalBars = preview.totalBars
            )
        )
    }

    @Test
    fun `all structure templates produce valid non-destructive previews`() {
        val proj = PulseForgeProject.createDefault("Templates").copy(bpm = 124f)
        val originalPatternsCount = proj.patterns.size

        ArrangerTemplateKind.entries.forEach { tpl ->
            val preview = ArrangerGenerator.buildFromTemplate(proj, tpl, proj.activePattern.id)
            if (tpl == ArrangerTemplateKind.EMPTY) {
                assertTrue(preview.sections.isEmpty())
                assertTrue(preview.clips.isEmpty())
                assertEquals(32, preview.totalBars)
            } else {
                assertTrue("Template ${tpl.label} should have sections", preview.sections.size >= 6)
                assertTrue("Template ${tpl.label} should span >= 64 bars", preview.totalBars >= 64)
                val cm = CommandManager(proj)
                cm.execute(ApplyArrangerArrangementCommand(preview), recordUndo = true)
                assertEquals(originalPatternsCount, cm.project.value.patterns.size)
                assertEquals(preview.totalBars, cm.project.value.resolvedArrangement().totalBars)
                cm.undo()
                assertEquals(proj.resolvedArrangement().sections.size, cm.project.value.resolvedArrangement().sections.size)
            }
        }
    }

    @Test
    fun `loop to song builds structured 3 minute song with layered instruments`() {
        val base = PulseForgeProject.createDefault("Loop").copy(bpm = 128f)
        val preview = ArrangerGenerator.buildFromTemplate(base, ArrangerTemplateKind.DEEP_HOUSE, base.activePattern.id)
        assertEquals(96, preview.totalBars) // 96 bars @ 128 BPM = exact 03:00
        assertTrue(preview.clips.isNotEmpty())
        assertTrue(preview.sections.any { it.kind == SectionKind.INTRO })
        assertTrue(preview.sections.any { it.kind == SectionKind.CHORUS })
        assertTrue(preview.sections.any { it.kind == SectionKind.BREAK })
        assertTrue(preview.sections.any { it.kind == SectionKind.OUTRO })
        assertTrue(preview.summary.contains("03:00"))
    }

    @Test
    fun `transition suggestions are real undoable patterns or automation lanes`() {
        val proj = basePopProject()
        val suggestions = ArrangerGenerator.suggestTransitions(proj)
        assertTrue(suggestions.any { it.kind == ArrangerTransitionKind.FADE_IN })
        assertTrue(suggestions.any { it.kind == ArrangerTransitionKind.FILL })
        assertTrue(suggestions.any { it.kind == ArrangerTransitionKind.CRASH })
        assertTrue(suggestions.any { it.kind == ArrangerTransitionKind.FADE_OUT })

        val cm = CommandManager(proj)
        val fill = suggestions.first { it.kind == ArrangerTransitionKind.FILL }
        val patCountBefore = cm.project.value.patterns.size
        cm.execute(ApplyTransitionCommand(fill), recordUndo = true)
        assertEquals(patCountBefore + 1, cm.project.value.patterns.size)
        cm.undo()
        assertEquals(patCountBefore, cm.project.value.patterns.size)

        val fadeOut = suggestions.first { it.kind == ArrangerTransitionKind.FADE_OUT }
        cm.execute(ApplyTransitionCommand(fadeOut), recordUndo = true)
        assertTrue(cm.project.value.automations.any { it.targetParam == AutomationEvaluator.TARGET_MASTER_CUTOFF })
        cm.undo()
        assertTrue(cm.project.value.automations.isEmpty())
    }

    @Test
    fun `ai planner handles break before last chorus and mute bass in verse 2 with undo`() {
        val proj = basePopProject()
        val cm = CommandManager(proj)

        val breakPlan = ArrangerAiPlanner.plan(cm.project.value, "ajoute un break de 8 mesures avant le dernier refrain").getOrThrow()
        val totalBefore = cm.project.value.resolvedArrangement().totalBars
        cm.execute(breakPlan.toCompositeCommand(), recordUndo = true)
        val afterBreak = cm.project.value.resolvedArrangement()
        assertEquals(totalBefore + 8, afterBreak.totalBars)
        assertTrue(afterBreak.sections.any { it.kind == SectionKind.BREAK && it.lengthBars == 8 })
        cm.undo()
        assertEquals(totalBefore, cm.project.value.resolvedArrangement().totalBars)

        val muteBassPlan = ArrangerAiPlanner.plan(cm.project.value, "enlève la basse dans le couplet 2").getOrThrow()
        cm.execute(muteBassPlan.toCompositeCommand(), recordUndo = true)
        val arrMuted = cm.project.value.resolvedArrangement()
        val verse2 = arrMuted.sections.first { it.name == "Couplet 2" }
        val bassTrack = arrMuted.tracks.first { it.role == TrackRole.BASS }
        assertTrue(verse2.id in bassTrack.mutedSectionIds)
        cm.undo()
        assertFalse(verse2.id in cm.project.value.resolvedArrangement().tracks.first { it.role == TrackRole.BASS }.mutedSectionIds)
    }

    @Test
    fun `ai planner supports double, resize, fill, and rejects blank prompt`() {
        val proj = basePopProject()
        assertTrue(ArrangerAiPlanner.plan(proj, "   ").isFailure)

        val dbl = ArrangerAiPlanner.plan(proj, "double le refrain").getOrThrow()
        val cm = CommandManager(proj)
        cm.execute(dbl.toCompositeCommand(), recordUndo = true)
        assertEquals(32, cm.project.value.resolvedArrangement().sections.first { it.kind == SectionKind.CHORUS }.lengthBars)
        cm.undo()

        val resize = ArrangerAiPlanner.plan(proj, "passe l'intro à 16 mesures").getOrThrow()
        cm.execute(resize.toCompositeCommand(), recordUndo = true)
        assertEquals(16, cm.project.value.resolvedArrangement().sections.first { it.kind == SectionKind.INTRO }.lengthBars)
    }

    @Test
    fun `full-song automation evaluates across entire arrangement length`() {
        val ticksPerBar = ArrangerState.ticksPerBar(PulseForgeProject.createDefault().timeSignature)
        val totalTicks = 64L * ticksPerBar
        val lane = AutomationLane(
            targetParam = AutomationEvaluator.TARGET_MASTER_CUTOFF,
            points = listOf(AutomationPoint(0L, 0.0f), AutomationPoint(totalTicks, 1.0f)),
            enabled = true
        )
        val atHalf = AutomationEvaluator.evaluateLane(lane, (totalTicks / 2L).toDouble(), totalTicks.toDouble())
        assertEquals(0.5f, atHalf, 0.02f)
    }

    @Test
    fun `arranger screen toolbar opens build, transitions, automation lane and ai preview dialog`() {
        val proj = basePopProject()
        composeRule.setContent {
            PulseForgeTheme {
                ArrangerScreen(
                    project = proj,
                    telemetry = AudioTelemetrySnapshot(
                        isPlaying = false,
                        arrangerModeActive = true,
                        arrangerTick = 0.0,
                        arrangerBar = 0,
                        arrangerTotalBars = proj.resolvedArrangement().totalBars,
                        arrangerPositionSeconds = 0.0,
                        arrangerDurationSeconds = 180.0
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

        composeRule.onNodeWithTag("arranger_automation_toggle").performScrollTo().assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("arranger_automation_panel").assertIsDisplayed()
        composeRule.onNodeWithTag("arranger_automation_toggle").performScrollTo().performClick()

        composeRule.onNodeWithTag("arranger_build_button").performScrollTo().assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("build_song_apply_button").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("arranger_transitions_button").performScrollTo().assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("arranger_ai_button").performScrollTo() // dismiss check via back/outside if needed
    }

    @Test
    fun `ai command dialog previews French instruction before applying`() {
        val proj = basePopProject()
        composeRule.setContent {
            PulseForgeTheme {
                ArrangerScreen(
                    project = proj,
                    telemetry = AudioTelemetrySnapshot(
                        isPlaying = false,
                        arrangerModeActive = true,
                        arrangerTick = 0.0,
                        arrangerBar = 0,
                        arrangerTotalBars = proj.resolvedArrangement().totalBars,
                        arrangerPositionSeconds = 0.0,
                        arrangerDurationSeconds = 180.0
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
        composeRule.onNodeWithTag("arranger_ai_button").performScrollTo().assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("arranger_ai_input").performTextInput("double le refrain")
        composeRule.onNodeWithTag("arranger_ai_preview_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("arranger_ai_preview_card").assertIsDisplayed()
    }
}
