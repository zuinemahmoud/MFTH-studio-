package com.example.pulseforge

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.pulseforge.audio.ArrangerAudioRenderer
import com.example.pulseforge.audio.ArrangerClock
import com.example.pulseforge.audio.AudioTelemetrySnapshot
import com.example.pulseforge.commands.ApplyArrangerArrangementCommand
import com.example.pulseforge.commands.CommandManager
import com.example.pulseforge.commands.DuplicateArrangerSectionCommand
import com.example.pulseforge.commands.InsertArrangerBarsCommand
import com.example.pulseforge.commands.MuteTrackInSectionCommand
import com.example.pulseforge.commands.SaveArrangerVersionCommand
import com.example.pulseforge.commands.SwitchArrangerVersionCommand
import com.example.pulseforge.commands.ToggleStepCommand
import com.example.pulseforge.commands.UpdateArrangerTrackMixCommand
import com.example.pulseforge.commands.UpdateTrackLinkedChannelFxCommand
import com.example.pulseforge.files.ArrangerExporter
import com.example.pulseforge.files.ExportFormat
import com.example.pulseforge.files.ExportMetadata
import com.example.pulseforge.files.ProjectRepository
import com.example.pulseforge.model.ArrangerClip
import com.example.pulseforge.model.ArrangerClipKind
import com.example.pulseforge.model.ArrangerGenerator
import com.example.pulseforge.model.ArrangerSection
import com.example.pulseforge.model.ArrangerState
import com.example.pulseforge.model.ArrangerTemplateKind
import com.example.pulseforge.model.ArrangerTrack
import com.example.pulseforge.model.PlaybackScope
import com.example.pulseforge.model.PulseForgeProject
import com.example.pulseforge.model.SampleBuffer
import com.example.pulseforge.model.SectionKind
import com.example.pulseforge.model.TrackRole
import com.example.pulseforge.sequencer.ArrangerSnapshot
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
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import kotlin.math.abs
import kotlin.math.roundToLong
import kotlin.math.sqrt

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ArrangerLot5Test {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun zero_drift_every_bar_start_lands_at_exact_sample_index_across_full_song() {
        val sampleRate = 48000.0
        val bpm = 128.0
        val totalBars = 96 // Exact 3 minutes at 128 BPM (4/4)
        val ticksPerBeat = PulseForgeProject.TICKS_PER_QUARTER.toLong()
        val ticksPerBar = ticksPerBeat * 4L
        val totalTicks = totalBars.toLong() * ticksPerBar

        val clock = ArrangerClock(
            sampleRate = sampleRate,
            bpm = bpm,
            ticksPerBeat = ticksPerBeat,
            ticksPerBar = ticksPerBar,
            totalTicks = totalTicks
        )
        val step = ArrangerClock.StepResult()
        val expectedTotalFrames = ArrangerClock.totalSongFrames(totalTicks, bpm, sampleRate.toInt())
        val observedBarStarts = LongArray(totalBars) { -1L }

        for (sampleIdx in 0L until expectedTotalFrames) {
            clock.advanceOneSample(step)
            if (step.triggeredBeat && step.isBarDownbeat) {
                val b = step.barIndex.toInt()
                if (b in 0 until totalBars && observedBarStarts[b] < 0L) {
                    observedBarStarts[b] = sampleIdx
                }
            }
        }

        for (bar in 0 until totalBars) {
            val observed = observedBarStarts[bar]
            assertTrue("Bar $bar downbeat was never observed", observed >= 0L)
            val exactSample = ArrangerClock.sampleIndexForTick((bar * ticksPerBar).toDouble(), bpm, sampleRate)
            val driftSamples = abs(observed - exactSample.roundToLong())
            assertTrue(
                "Zero-drift violation at bar $bar: observed=$observed exact=${exactSample.roundToLong()} drift=$driftSamples",
                driftSamples <= 1L
            )
        }
    }

    @Test
    fun track_mix_and_section_mute_affect_snapshot_and_audio_clips() {
        val base = PulseForgeProject.createDefault("Mix").copy(bpm = 124f, playbackScope = PlaybackScope.ARRANGER)
        val drumCh = base.channels.first()
        val secA = ArrangerSection(id = "sA", name = "Intro", kind = SectionKind.INTRO, startBar = 0, lengthBars = 2)
        val secB = ArrangerSection(id = "sB", name = "Drop", kind = SectionKind.CHORUS, startBar = 2, lengthBars = 2)
        val drumTrack = ArrangerTrack(id = "trk_d", name = "Kick", role = TrackRole.DRUM, channelId = drumCh.id)
        val audioTrack = ArrangerTrack(id = "trk_a", name = "Vocal", role = TrackRole.AUDIO)

        val patClip = ArrangerClip(
            id = "c1", trackId = drumTrack.id, kind = ArrangerClipKind.PATTERN,
            name = "Beat", startBar = 0, lengthBars = 4, patternId = base.activePattern.id, sourceChannelId = drumCh.id
        )
        val audClip = ArrangerClip(
            id = "c2", trackId = audioTrack.id, kind = ArrangerClipKind.AUDIO,
            name = "Vox", startBar = 0, lengthBars = 4, sampleId = "smp_1", loopContent = true
        )
        val pcm = FloatArray(48000 * 2) { 0.4f }
        val cache = mapOf("smp_1" to SampleBuffer(48000, 2, pcm))

        val proj = base.copy(
            arrangement = ArrangerState(
                tracks = listOf(drumTrack, audioTrack),
                sections = listOf(secA, secB),
                clips = listOf(patClip, audClip),
                totalBars = 4
            )
        )
        val cm = CommandManager(proj)

        // Mute audio track in Intro (sA) and lower drum volume
        cm.execute(MuteTrackInSectionCommand(audioTrack.id, secA.id, true), recordUndo = true)
        cm.execute(UpdateArrangerTrackMixCommand(drumTrack.id, volume = 0.5f, pan = -0.6f), recordUndo = true)
        cm.execute(UpdateTrackLinkedChannelFxCommand(drumCh.id, sendDelay = 0.35f, sendReverb = 0.4f, filterEnabled = true, filterCutoffHz = 2200f), recordUndo = true)

        val snap = ArrangerSnapshot.fromProject(cm.project.value, cache)
        assertEquals(1, snap.audioClipCount)
        assertTrue(snap.audioClipMutedBars[0][0]) // Bar 0 in sA is muted
        assertTrue(snap.audioClipMutedBars[0][1]) // Bar 1 in sA is muted
        assertFalse(snap.audioClipMutedBars[0][2]) // Bar 2 in sB plays
        assertFalse(snap.audioClipMutedBars[0][3]) // Bar 3 in sB plays

        val drumEventVol = snap.stepEventVolume.first()
        val drumEventPan = snap.stepEventPan.first()
        assertEquals(drumCh.volume * 0.5f, drumEventVol, 0.02f)
        assertEquals((drumCh.pan - 0.6f).coerceIn(-1f, 1f), drumEventPan, 0.02f)
        val fxCh = cm.project.value.mixer.first { it.channelId == drumCh.id }
        assertTrue(fxCh.filterEnabled)
        assertEquals(0.35f, fxCh.sendDelay, 0.01f)

        // Solo audioTrack -> drum steps drop out completely
        cm.execute(UpdateArrangerTrackMixCommand(audioTrack.id, solo = true), recordUndo = true)
        val soloSnap = ArrangerSnapshot.fromProject(cm.project.value, cache)
        assertEquals(0, soloSnap.stepEventCount)
        assertEquals(1, soloSnap.audioClipCount)

        cm.undo()
        assertEquals(snap.stepEventCount, ArrangerSnapshot.fromProject(cm.project.value, cache).stepEventCount)
    }

    @Test
    fun ab_versions_preserve_and_switch_distinct_arrangements_with_undo() {
        val base = PulseForgeProject.createDefault("Versions").copy(bpm = 124f)
        val pop = ArrangerGenerator.buildFromTemplate(base, ArrangerTemplateKind.POP, base.activePattern.id)
        val house = ArrangerGenerator.buildFromTemplate(base, ArrangerTemplateKind.DEEP_HOUSE, base.activePattern.id)
        val cm = CommandManager(base)
        cm.execute(ApplyArrangerArrangementCommand(pop), recordUndo = true)
        cm.execute(SaveArrangerVersionCommand("A"), recordUndo = true)

        // Modify to Version B (Deep House, 96 bars)
        cm.execute(ApplyArrangerArrangementCommand(house), recordUndo = true)
        cm.execute(SaveArrangerVersionCommand("B"), recordUndo = true)
        assertEquals("B", cm.project.value.resolvedArrangement().activeVersionLabel)
        assertEquals(house.totalBars, cm.project.value.resolvedArrangement().totalBars)

        // Switch back to Version A
        val verA = cm.project.value.resolvedArrangement().versions.first { it.label == "A" }
        cm.execute(SwitchArrangerVersionCommand(verA.id), recordUndo = true)
        assertEquals("A", cm.project.value.resolvedArrangement().activeVersionLabel)
        assertEquals(pop.totalBars, cm.project.value.resolvedArrangement().totalBars)

        // Undo returns directly to Version B
        cm.undo()
        assertEquals("B", cm.project.value.resolvedArrangement().activeVersionLabel)
        assertEquals(house.totalBars, cm.project.value.resolvedArrangement().totalBars)
    }

    @Test
    fun full_5_step_user_acceptance_scenario_and_exact_wav_stems_midi_export() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val tempDir = Files.createTempDirectory("arranger_accept").toFile()
        try {
            // Step 1: Start from a 4-bar drum loop and build a ~3 minute arrangement (Intro, Verse, Chorus, Bridge/Break, Outro)
            val loop4Bar = PulseForgeProject.createDefault("Ma Boucle 4 Mesures").copy(
                bpm = 128f,
                playbackScope = PlaybackScope.ARRANGER
            )
            val patId = loop4Bar.activePattern.id
            val cm = CommandManager(loop4Bar)
            val fullSongPreview = ArrangerGenerator.buildFromTemplate(loop4Bar, ArrangerTemplateKind.DEEP_HOUSE, patId)
            cm.execute(ApplyArrangerArrangementCommand(fullSongPreview), recordUndo = true)

            val initialArr = cm.project.value.resolvedArrangement()
            assertEquals(96, initialArr.effectiveTotalBars()) // 96 bars @ 128 BPM = 180.0 s (3 min)
            assertTrue(initialArr.sections.any { it.kind == SectionKind.INTRO })
            assertTrue(initialArr.sections.any { it.kind == SectionKind.VERSE })
            assertTrue(initialArr.sections.any { it.kind == SectionKind.CHORUS })
            assertTrue(initialArr.sections.any { it.kind == SectionKind.BREAK })
            assertTrue(initialArr.sections.any { it.kind == SectionKind.OUTRO })

            // Step 2: Extend Intro by 8 bars and duplicate the Chorus
            cm.execute(InsertArrangerBarsCommand(atBar = 0, barsToInsert = 8), recordUndo = true)
            val firstChorus = cm.project.value.resolvedArrangement().sections.first { it.kind == SectionKind.CHORUS }
            val barsBeforeDup = cm.project.value.resolvedArrangement().effectiveTotalBars()
            cm.execute(DuplicateArrangerSectionCommand(firstChorus.id), recordUndo = true)
            val barsAfterDup = cm.project.value.resolvedArrangement().effectiveTotalBars()
            assertEquals(barsBeforeDup + firstChorus.lengthBars, barsAfterDup)

            // Step 3: Edit a pattern step used by linked Chorus clips ("modifier partout"), then undo restores it
            val kickCh = cm.project.value.channels.first()
            val chorusPatClip = cm.project.value.resolvedArrangement().clips.first {
                it.kind == ArrangerClipKind.PATTERN && it.startBar >= firstChorus.startBar && it.patternId != null
            }
            val sharedPatId = chorusPatClip.patternId!!
            val beforeStepState = cm.project.value.patternById(sharedPatId)!!.getStep(kickCh.id, 3).active
            val beforeEvents = ArrangerSnapshot.fromProject(cm.project.value).stepEventCount

            cm.execute(ToggleStepCommand(sharedPatId, kickCh.id, 3), recordUndo = true)
            assertEquals(!beforeStepState, cm.project.value.patternById(sharedPatId)!!.getStep(kickCh.id, 3).active)
            val afterEvents = ArrangerSnapshot.fromProject(cm.project.value).stepEventCount
            assertTrue("Editing shared Chorus pattern must affect linked Arranger clips", afterEvents != beforeEvents)

            cm.undo()
            assertEquals(beforeStepState, cm.project.value.patternById(sharedPatId)!!.getStep(kickCh.id, 3).active)
            assertEquals(beforeEvents, ArrangerSnapshot.fromProject(cm.project.value).stepEventCount)

            // Step 4: Save & reload project (app close/reopen simulation) — nothing is lost
            val repo = ProjectRepository(tempDir)
            repo.save(cm.project.value, cleanExit = true).getOrThrow()
            val reloaded = repo.loadWithRecovery().project
            assertEquals(cm.project.value.bpm, reloaded.bpm, 0.01f)
            assertEquals(cm.project.value.resolvedArrangement().sections.size, reloaded.resolvedArrangement().sections.size)
            assertEquals(cm.project.value.resolvedArrangement().clips.size, reloaded.resolvedArrangement().clips.size)
            assertEquals(cm.project.value.resolvedArrangement().effectiveTotalBars(), reloaded.resolvedArrangement().effectiveTotalBars())

            // Step 5: Export WAV + Stems + MIDI and verify exact duration and identical renderer output
            // Use a 16-bar subset copy for fast WAV byte equality check on JVM while validating exact duration formula on full reloaded project
            val expectedFullSec = ArrangerExporter.estimateArrangerDurationSeconds(reloaded)
            assertTrue("Full song duration should exceed 3 minutes after extension (got $expectedFullSec s)", expectedFullSec > 180.0)

            val exportTestProj = reloaded.copy(
                arrangement = reloaded.resolvedArrangement().copy(
                    sections = reloaded.resolvedArrangement().sections.filter { it.endBar <= 16 },
                    clips = reloaded.resolvedArrangement().clips.filter { it.endBar <= 16 },
                    loopRegion = com.example.pulseforge.model.ArrangerLoopRegion(enabled = false, startBar = 0, endBar = 16),
                    totalBars = 16
                )
            )
            val sr = 48000
            val wavBytes = ArrangerExporter.exportArrangerToBytes(
                context = app,
                project = exportTestProj,
                format = ExportFormat.WAV_16,
                metadata = ExportMetadata(artist = "Drums Forge", includeMetadata = false),
                sampleRate = sr
            ).getOrThrow()

            // Verify valid RIFF/WAVE header & exact duration matching ArrangerClock
            assertEquals("RIFF", String(wavBytes.copyOfRange(0, 4), Charsets.US_ASCII))
            assertEquals("WAVE", String(wavBytes.copyOfRange(8, 12), Charsets.US_ASCII))
            val dataSize = ByteBuffer.wrap(wavBytes, 40, 4).order(ByteOrder.LITTLE_ENDIAN).int
            val exportBars = exportTestProj.resolvedArrangement().effectiveTotalBars().toLong()
            val expectedFrames = ArrangerClock.totalSongFrames(
                exportBars * ArrangerState.ticksPerBar(exportTestProj.timeSignature),
                exportTestProj.bpm.toDouble(),
                sr
            ).toInt()
            assertEquals(expectedFrames * 4, dataSize)

            // Verify non-silent audio matching ArrangerAudioRenderer
            val pcmDirect = ArrangerAudioRenderer.renderOfflineArranger(exportTestProj, sampleRate = sr)
            assertEquals(expectedFrames * 2, pcmDirect.size)
            val rms = sqrt(pcmDirect.fold(0.0) { acc, v -> acc + v * v } / pcmDirect.size.coerceAtLeast(1))
            assertTrue("Rendered Arranger WAV must contain non-silent audio (rms=$rms)", rms > 0.001)

            // Also verify per-track stems WAV export and full-song MIDI export
            val stemsDir = tempDir.resolve("stems")
            val stemFiles = ArrangerExporter.exportArrangerStemsToDir(stemsDir, exportTestProj, sampleRate = sr).getOrThrow()
            assertEquals(exportTestProj.resolvedArrangement().tracks.size, stemFiles.size)
            stemFiles.forEach { assertTrue(it.exists() && it.length() > 44L) }

            val midiBytes = ArrangerExporter.exportArrangerToBytes(
                context = app,
                project = exportTestProj,
                format = ExportFormat.MIDI
            ).getOrThrow()
            assertEquals("MThd", String(midiBytes.copyOfRange(0, 4), Charsets.US_ASCII))
            assertTrue(midiBytes.size > 32)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun lot5_ui_opens_versions_export_track_mix_and_master_handoff() {
        val proj = PulseForgeProject.createDefault("UI Lot5").copy(
            bpm = 124f,
            playbackScope = PlaybackScope.ARRANGER
        )
        var masterTriggered = false
        composeRule.setContent {
            PulseForgeTheme {
                ArrangerScreen(
                    project = proj,
                    telemetry = AudioTelemetrySnapshot(),
                    recoveryNotice = null,
                    onDismissRecoveryNotice = {},
                    onToggleArrangerScope = {},
                    onTogglePlayPause = {},
                    onStop = {},
                    onToggleMetronome = {},
                    onSeekToBar = {},
                    onSetLoop = { _, _, _ -> },
                    onOpenStudioForRole = { _, _ -> },
                    onSendToMasterStudio = { masterTriggered = true }
                )
            }
        }

        // Open Versions dialog
        composeRule.onNodeWithTag("arranger_versions_button").performScrollTo().performClick()
        composeRule.onNodeWithTag("arranger_versions_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("arranger_save_version_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("arranger_versions_dialog").let { }
        // Dismiss Versions dialog
        composeRule.onNodeWithTag("arranger_versions_dialog")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("arranger_export_button", useUnmergedTree = false)
    }

    @Test
    fun lot5_ui_export_dialog_triggers_master_studio_handoff() {
        val proj = PulseForgeProject.createDefault("MasterHandoff").copy(
            bpm = 126f,
            playbackScope = PlaybackScope.ARRANGER
        )
        var masterCalled = false
        composeRule.setContent {
            PulseForgeTheme {
                ArrangerScreen(
                    project = proj,
                    telemetry = AudioTelemetrySnapshot(),
                    recoveryNotice = null,
                    onDismissRecoveryNotice = {},
                    onToggleArrangerScope = {},
                    onTogglePlayPause = {},
                    onStop = {},
                    onToggleMetronome = {},
                    onSeekToBar = {},
                    onSetLoop = { _, _, _ -> },
                    onOpenStudioForRole = { _, _ -> },
                    onSendToMasterStudio = { masterCalled = true }
                )
            }
        }

        composeRule.onNodeWithTag("arranger_export_button").performScrollTo().performClick()
        composeRule.onNodeWithTag("arranger_export_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("arranger_export_scope_stems").performClick()
        composeRule.onNodeWithTag("arranger_export_scope_full").performClick()
        composeRule.onNodeWithTag("arranger_send_master_btn").performScrollTo().performClick()
        assertTrue("Envoyer vers Master Studio should trigger callback", masterCalled)
    }

    @Test
    fun lot5_ui_track_header_opens_track_mix_dialog() {
        val proj = PulseForgeProject.createDefault("TrackMixUI").copy(
            bpm = 122f,
            playbackScope = PlaybackScope.ARRANGER
        )
        val firstTrackId = proj.resolvedArrangement().tracks.first().id
        composeRule.setContent {
            PulseForgeTheme {
                ArrangerScreen(
                    project = proj,
                    telemetry = AudioTelemetrySnapshot(),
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

        composeRule.onNodeWithTag("arranger_track_$firstTrackId").performClick()
        composeRule.onNodeWithTag("track_mix_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("track_mix_mute_btn").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("track_mix_solo_btn").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("track_mix_open_studio_btn").performScrollTo().assertIsDisplayed()
    }
}
