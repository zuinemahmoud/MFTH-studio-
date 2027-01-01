package com.example.pulseforge

import com.example.pulseforge.audio.ArrangerAudioRenderer
import com.example.pulseforge.audio.ArrangerClock
import com.example.pulseforge.commands.AddArrangerClipCommand
import com.example.pulseforge.commands.AddArrangerSectionCommand
import com.example.pulseforge.commands.AddArrangerTrackCommand
import com.example.pulseforge.commands.BootstrapArrangerCommand
import com.example.pulseforge.commands.CommandManager
import com.example.pulseforge.commands.RemoveArrangerClipCommand
import com.example.pulseforge.commands.SetArrangerLoopCommand
import com.example.pulseforge.files.ProjectRepository
import com.example.pulseforge.model.ArrangerClip
import com.example.pulseforge.model.ArrangerClipKind
import com.example.pulseforge.model.ArrangerSection
import com.example.pulseforge.model.ArrangerState
import com.example.pulseforge.model.ArrangerTrack
import com.example.pulseforge.model.NoteEvent
import com.example.pulseforge.model.PROJECT_SCHEMA_VERSION
import com.example.pulseforge.model.PulseForgeProject
import com.example.pulseforge.model.SampleBuffer
import com.example.pulseforge.model.SectionKind
import com.example.pulseforge.model.TimeSignature
import com.example.pulseforge.model.TrackRole
import com.example.pulseforge.sequencer.ArrangerSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import kotlin.math.abs
import kotlin.math.roundToLong
import kotlin.math.sin

class ArrangerLot1Test {

    @Test
    fun `every bar start hits exact sample index with zero cumulative drift over full 3 minute song`() {
        // Test both integer-exact BPM (128 @ 48 kHz) and fractional-sample BPM (122 @ 44.1 kHz)
        val cases = listOf(
            Triple(48000.0, 128.0, 96), // 3:00 exact
            Triple(44100.0, 122.0, 92)  // ~3:01 with non-integer samples per bar
        )

        for ((sampleRate, bpm, totalBars) in cases) {
            val ticksPerBeat = 96L
            val ticksPerBar = 384L // 4/4
            val totalTicks = totalBars * ticksPerBar
            val clock = ArrangerClock(
                sampleRate = sampleRate,
                bpm = bpm,
                ticksPerBeat = ticksPerBeat,
                ticksPerBar = ticksPerBar,
                totalTicks = totalTicks
            )
            val result = ArrangerClock.StepResult()
            val barSamples = mutableListOf<Long>()
            val totalSamples = ArrangerClock.totalSongFrames(totalTicks, bpm, sampleRate.toInt())

            for (s in 0L until totalSamples) {
                clock.advanceOneSample(result)
                if (result.isBarDownbeat && !result.wrapped) {
                    barSamples.add(s)
                }
            }

            assertEquals(
                "All $totalBars bar starts must fire exactly once at $bpm BPM / $sampleRate Hz",
                totalBars,
                barSamples.size
            )

            for (bar in 0 until totalBars) {
                val expectedSample = ArrangerClock.sampleIndexForTick(
                    tick = (bar * ticksPerBar).toDouble(),
                    bpm = bpm,
                    sampleRate = sampleRate
                ).roundToLong()
                val actualSample = barSamples[bar]
                val drift = abs(actualSample - expectedSample)
                assertTrue(
                    "Bar $bar drifted by $drift samples (expected $expectedSample, got $actualSample) at $bpm BPM / $sampleRate Hz",
                    drift <= 1L
                )
            }
        }
    }

    @Test
    fun `loop region wraps cleanly across multiple passes with zero drift`() {
        val sampleRate = 48000.0
        val bpm = 120.0 // 96,000 samples per bar exact
        val ticksPerBar = 384L
        val clock = ArrangerClock(sampleRate, bpm, 96L, ticksPerBar, 16L * ticksPerBar)
        clock.configureTimeline(16L * ticksPerBar, 96L, ticksPerBar, true, 4L * ticksPerBar, 8L * ticksPerBar)
        clock.seekToBar(4)

        val res = ArrangerClock.StepResult()
        val firedBars = mutableListOf<Long>()
        val samplesFor12Bars = 12L * 96_000L // 3 full passes of bars 4..7
        for (s in 0L until samplesFor12Bars) {
            clock.advanceOneSample(res)
            if (res.isBarDownbeat) {
                firedBars.add(res.barIndex)
            }
        }

        assertEquals(listOf(4L, 5L, 6L, 7L, 4L, 5L, 6L, 7L, 4L, 5L, 6L, 7L), firedBars)
    }

    @Test
    fun `seek to arbitrary bar jumps immediately without waiting`() {
        val clock = ArrangerClock(48000.0, 120.0, 96L, 384L, 32L * 384L)
        clock.seekToBar(16)
        val res = ArrangerClock.StepResult()
        clock.advanceOneSample(res)
        assertTrue(res.triggeredBeat)
        assertTrue(res.isBarDownbeat)
        assertEquals(16L, res.barIndex)
        assertEquals(16.0 * 384.0, res.tickBefore, 0.001)
    }

    @Test
    fun `arranger offline renderer mixes pattern midi and audio clips without NaN`() {
        val base = PulseForgeProject.createDefault("Test Arranger").copy(bpm = 120f, metronomeEnabled = true)
        val arr0 = ArrangerState.fromProject(base)
        val audioTrack = ArrangerTrack(id = "trk_audio", name = "Prise Audio", role = TrackRole.AUDIO)
        val midiTrack = ArrangerTrack(id = "trk_bass", name = "Basse", role = TrackRole.BASS, channelId = "bass_ch")
        val midiClip = ArrangerClip(
            id = "clip_midi_1",
            trackId = midiTrack.id,
            kind = ArrangerClipKind.MIDI,
            name = "Ligne basse",
            startBar = 0,
            lengthBars = 2,
            sourceChannelId = "bass_ch",
            notes = listOf(NoteEvent(midiNote = 40, startTick = 0L, durationTicks = 192L, velocity = 108))
        )
        val audioClip = ArrangerClip(
            id = "clip_aud_1",
            trackId = audioTrack.id,
            kind = ArrangerClipKind.AUDIO,
            name = "Boucle sine",
            startBar = 0,
            lengthBars = 2,
            sampleId = "smp_sine"
        )
        val sineFrames = 24000
        val sinePcm = FloatArray(sineFrames * 2) { i ->
            val frame = i / 2
            (sin(2.0 * Math.PI * 220.0 * frame / 48000.0) * 0.35).toFloat()
        }
        val sampleCache = mapOf("smp_sine" to SampleBuffer(48000, 2, sinePcm))

        val proj = base.copy(
            arrangement = arr0.copy(
                tracks = arr0.tracks + audioTrack + midiTrack,
                clips = arr0.clips + midiClip + audioClip,
                totalBars = 2
            )
        )
        val pcm = ArrangerAudioRenderer.renderOfflineArranger(proj, sampleRate = 48000, blockSize = 512, sampleCache = sampleCache)
        // 2 bars at 120 BPM = 4.0 s = 192,000 stereo frames = 384,000 floats
        assertEquals(192_000 * 2, pcm.size)
        var maxAbs = 0f
        for (sample in pcm) {
            assertFalse("Audio sample must be finite", sample.isNaN() || sample.isInfinite())
            val a = abs(sample)
            if (a > maxAbs) maxAbs = a
        }
        assertTrue("Expected audible non-silent Arranger render, maxAbs=$maxAbs", maxAbs > 0.05f)
    }

    @Test
    fun `project repository migrates v1 json to v2 and recovers from crash or corrupt file`() {
        val dir = Files.createTempDirectory("pf_arr_repo").toFile()
        try {
            val repo = ProjectRepository(dir)
            val base = PulseForgeProject.createDefault("V1 Song").copy(
                schemaVersion = 1,
                songArrangement = listOf("p1", "p1"),
                arrangement = ArrangerState()
            )
            val v1Json = repo.encodeToJson(base).replace("\"schemaVersion\": 2", "\"schemaVersion\": 1")
            val migrated = repo.decodeFromJson(v1Json)
            assertEquals(PROJECT_SCHEMA_VERSION, migrated.schemaVersion)
            assertTrue("Migration must preserve patterns", migrated.patterns.isNotEmpty())
            assertTrue("Migration must populate arrangement tracks", migrated.arrangement.tracks.isNotEmpty())
            assertTrue("Migration must populate arrangement sections", migrated.arrangement.sections.size == 2)

            // Save good snapshot twice so .bak exists
            repo.save(migrated.copy(name = "Backup Good"), cleanExit = false)
            repo.save(migrated.copy(name = "Primary Latest"), cleanExit = false)

            // Simulate unclean exit (crash) on valid primary file
            val crashReload = repo.loadWithRecovery()
            assertTrue("Should detect unclean shutdown", crashReload.recoveredFromCrash)
            assertEquals("Primary Latest", crashReload.project.name)

            // Corrupt primary file and verify automatic fallback to .bak
            File(dir, "current_project.json").writeText("{corrupted json!!!")
            val corruptReload = repo.loadWithRecovery()
            assertTrue("Should recover from .bak when primary is corrupted", corruptReload.recoveredFromCrash)
            assertEquals("Backup Good", corruptReload.project.name)
            assertNotNull(corruptReload.recoveryReason)

            // Clean shutdown suppresses recovery notice
            repo.save(corruptReload.project, cleanExit = true)
            val cleanReload = repo.loadWithRecovery()
            assertFalse(cleanReload.recoveredFromCrash)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `arranger commands support undo redo and never destroy source patterns`() {
        val initial = PulseForgeProject.createDefault("Undo Test")
        val originalPatterns = initial.patterns
        val mgr = CommandManager(initial)

        mgr.execute(BootstrapArrangerCommand())
        val track = ArrangerTrack(id = "trk_fx", name = "FX Riser", role = TrackRole.FX)
        mgr.execute(AddArrangerTrackCommand(track))
        val sec = ArrangerSection(id = "sec_drop", name = "Drop", kind = SectionKind.CHORUS, startBar = 0, lengthBars = 8)
        mgr.execute(AddArrangerSectionCommand(sec))
        val clip = ArrangerClip(id = "clip_new", trackId = track.id, kind = ArrangerClipKind.PATTERN, name = "Pattern 1", startBar = 0, lengthBars = 4, patternId = "p1")
        mgr.execute(AddArrangerClipCommand(clip))
        mgr.execute(SetArrangerLoopCommand(enabled = true, startBar = 0, endBar = 4))

        assertTrue(mgr.project.value.arrangement.loopRegion.enabled)
        assertTrue(mgr.project.value.arrangement.clips.any { it.id == "clip_new" })
        assertEquals("Source patterns must never be modified", originalPatterns, mgr.project.value.patterns)

        mgr.execute(RemoveArrangerClipCommand("clip_new"))
        assertFalse(mgr.project.value.arrangement.clips.any { it.id == "clip_new" })

        // Undo brings clip back
        mgr.undo()
        assertTrue(mgr.project.value.arrangement.clips.any { it.id == "clip_new" })

        // 3/4 time signature ticks per bar verification
        assertEquals(288L, ArrangerState.ticksPerBar(TimeSignature(3, 4)))
        assertEquals(384L, ArrangerState.ticksPerBar(TimeSignature(4, 4)))
        assertEquals(288L, ArrangerState.ticksPerBar(TimeSignature(6, 8)))

        val snap = ArrangerSnapshot.fromProject(mgr.project.value)
        assertTrue(snap.stepEventCount > 0)
    }
}
