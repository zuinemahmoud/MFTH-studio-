package com.example.pulseforge

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.example.pulseforge.audio.AudioTelemetrySnapshot
import com.example.pulseforge.model.ArrangerClip
import com.example.pulseforge.model.ArrangerClipKind
import com.example.pulseforge.model.ArrangerSection
import com.example.pulseforge.model.ArrangerState
import com.example.pulseforge.model.ArrangerTrack
import com.example.pulseforge.model.PlaybackScope
import com.example.pulseforge.model.PulseForgeProject
import com.example.pulseforge.model.SectionKind
import com.example.pulseforge.model.TimeSignature
import com.example.pulseforge.model.TrackRole
import com.example.pulseforge.ui.arranger.ArrangerScreen
import com.example.pulseforge.ui.arranger.ArrangerTimelineMath
import com.example.ui.theme.PulseForgeTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ArrangerLot2Test {

    @get:Rule
    val composeRule = createComposeRule()

    private fun buildProjectWithClips(clipCount: Int, totalBars: Int = 96): PulseForgeProject {
        val base = PulseForgeProject.createDefault("Morceau 200").copy(
            bpm = 128f,
            playbackScope = PlaybackScope.ARRANGER
        )
        val tracks = (0 until 8).map { i ->
            val role = TrackRole.entries[i % TrackRole.entries.size]
            ArrangerTrack(id = "t_$i", name = "Piste ${i + 1}", role = role, colorHex = role.colorHex)
        }
        val sectionKinds = listOf(
            SectionKind.INTRO, SectionKind.VERSE, SectionKind.BUILD,
            SectionKind.CHORUS, SectionKind.BREAK, SectionKind.BRIDGE, SectionKind.OUTRO
        )
        val secLen = totalBars / sectionKinds.size
        val sections = sectionKinds.mapIndexed { idx, kind ->
            ArrangerSection(
                id = "s_$idx",
                name = kind.label,
                kind = kind,
                startBar = idx * secLen,
                lengthBars = if (idx == sectionKinds.lastIndex) totalBars - idx * secLen else secLen,
                colorHex = kind.colorHex
            )
        }
        val clips = (0 until clipCount).map { i ->
            val track = tracks[i % tracks.size]
            val startBar = ((i / tracks.size) * 4) % totalBars
            val kind = ArrangerClipKind.entries[i % ArrangerClipKind.entries.size]
            ArrangerClip(
                id = "c_$i",
                trackId = track.id,
                kind = kind,
                name = "Bloc ${i + 1}",
                startBar = startBar,
                lengthBars = 4.coerceAtMost(totalBars - startBar).coerceAtLeast(1)
            )
        }
        return base.copy(
            arrangement = ArrangerState(
                tracks = tracks,
                clips = clips,
                sections = sections,
                totalBars = totalBars
            )
        )
    }

    @Test
    fun `viewport culling draws only visible subset of 200 clips`() {
        val proj = buildProjectWithClips(clipCount = 200, totalBars = 100)
        val visible = ArrangerTimelineMath.visibleBarRange(
            scrollPx = 0f,
            viewportWidthPx = 600f,
            barWidthPx = 60f,
            totalBars = 100
        )
        val drawn = proj.arrangement.clips.count { ArrangerTimelineMath.isClipVisible(it, visible) }
        assertTrue("Expected strict culling well below 200 clips, got $drawn", drawn in 1..40)
    }

    @Test
    fun `fit zoom duration and ruler stride compute accurate values`() {
        val fitZoom = ArrangerTimelineMath.computeFitZoom(viewportWidthPx = 960f, totalBars = 96, baseBarWidthPx = 56f)
        val resultingTotalPx = 96 * 56f * fitZoom
        assertEquals(960f, resultingTotalPx, 1.0f)

        assertEquals("03:00", ArrangerTimelineMath.formatTotalDuration(96, TimeSignature(4, 4), 128f))
        assertTrue(ArrangerTimelineMath.rulerLabelStride(8f) >= 8)
        assertEquals(1, ArrangerTimelineMath.rulerLabelStride(60f))

        // Playhead inside safe window returns null (no jitter)
        assertNull(ArrangerTimelineMath.followPlayheadScrollPx(3f, 0f, 600f, 60f, 96))
        // Playhead past 85% threshold scrolls forward
        val nextScroll = ArrangerTimelineMath.followPlayheadScrollPx(12f, 0f, 600f, 60f, 96)
        assertNotNull(nextScroll)
        assertTrue((nextScroll ?: 0f) > 0f)
    }

    @Test
    fun `arranger screen renders 200 clips with minimap fit-all and duration`() {
        val proj = buildProjectWithClips(clipCount = 200, totalBars = 96)
        var seekCalls = 0
        composeRule.setContent {
            PulseForgeTheme {
                ArrangerScreen(
                    project = proj,
                    telemetry = AudioTelemetrySnapshot(
                        isPlaying = false,
                        arrangerModeActive = true,
                        arrangerTick = 0.0,
                        arrangerBar = 0,
                        arrangerTotalBars = 96,
                        arrangerPositionSeconds = 0.0,
                        arrangerDurationSeconds = 180.0
                    ),
                    recoveryNotice = null,
                    onDismissRecoveryNotice = {},
                    onToggleArrangerScope = {},
                    onTogglePlayPause = {},
                    onStop = {},
                    onToggleMetronome = {},
                    onSeekToBar = { seekCalls++ },
                    onSetLoop = { _, _, _ -> },
                    onOpenStudioForRole = { _, _ -> }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("arranger_minimap").assertIsDisplayed()
        composeRule.onNodeWithTag("arranger_timeline_container").assertIsDisplayed()
        composeRule.onNodeWithTag("arranger_total_duration").assertTextContains("03:00", substring = true)
        composeRule.onNodeWithTag("arranger_summary_counts").assertTextContains("200 blocs", substring = true)
        composeRule.onNodeWithTag("arranger_fit_all_button").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("arranger_follow_toggle").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertEquals(0, seekCalls)
    }
}
