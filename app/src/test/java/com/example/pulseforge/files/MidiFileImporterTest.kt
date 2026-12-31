package com.example.pulseforge.files

import com.example.pulseforge.model.NoteEvent
import com.example.pulseforge.model.PulseForgeProject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MidiFileImporterTest {

    @Test
    fun roundTrip_exportedSmfProject_parsesBpmAndNotesAccurately() {
        val base = PulseForgeProject.createDefault().copy(bpm = 128f)
        val melodyNotes = listOf(
            NoteEvent(midiNote = 60, startTick = 0L, durationTicks = 96L, velocity = 110),
            NoteEvent(midiNote = 64, startTick = 96L, durationTicks = 96L, velocity = 98),
            NoteEvent(midiNote = 67, startTick = 192L, durationTicks = 144L, velocity = 120)
        )
        val pat = base.activePattern.copy(
            channelNotes = base.activePattern.channelNotes + ("melody" to melodyNotes)
        )
        val project = base.copy(patterns = listOf(pat), activePatternId = pat.id)

        val midiBytes = ProjectExporter.encodeMidiSmf(project, bars = 1)
        val loopTicks = (pat.stepCount * PulseForgeProject.TICKS_PER_STEP).toLong()
        val parsed = MidiFileImporter.parseMidiBytes(midiBytes, loopTicks).getOrThrow()

        assertNotNull(parsed.detectedBpm)
        assertEquals(128f, parsed.detectedBpm!!, 1.5f)
        assertTrue("Expected melodic notes after round-trip", parsed.notes.isNotEmpty())
        assertTrue(parsed.notes.any { it.midiNote == 60 && it.startTick == 0L })
        assertTrue(parsed.notes.any { it.midiNote == 64 && it.startTick == 96L })
        assertTrue(parsed.notes.any { it.midiNote == 67 && it.startTick == 192L })
    }

    @Test
    fun parseSmfFormat0_supportsRunningStatusVelocityZeroNoteOffAndDanglingNote() {
        // Construct Format 0 SMF @ 480 PPQ with 140 BPM tempo + running status + velocity-0 NoteOff + dangling NoteOn
        val out = ByteArrayOutputStream()
        // MThd: len=6, format=0, tracks=1, division=480 (0x01E0)
        out.write(byteArrayOf(
            'M'.code.toByte(), 'T'.code.toByte(), 'h'.code.toByte(), 'd'.code.toByte(),
            0x00, 0x00, 0x00, 0x06,
            0x00, 0x00,
            0x00, 0x01,
            0x01, 0xE0.toByte()
        ))

        val trk = ByteArrayOutputStream()
        // Tempo meta event at delta 0: 140 BPM -> 60_000_000 / 140 = 428571 us (0x068A1B)
        trk.write(byteArrayOf(0x00, 0xFF.toByte(), 0x51, 0x03, 0x06, 0x8A.toByte(), 0x1B))
        // Track Name meta event
        val nameBytes = "Synth Lead".toByteArray(Charsets.UTF_8)
        trk.write(byteArrayOf(0x00, 0xFF.toByte(), 0x03, nameBytes.size.toByte()))
        trk.write(nameBytes)
        // Delta 0: NoteOn ch0 C4 (60) vel 105
        trk.write(byteArrayOf(0x00, 0x90.toByte(), 60, 105))
        // Delta 480 (0x83, 0x60) running status NoteOff via vel 0
        trk.write(byteArrayOf(0x83.toByte(), 0x60, 60, 0))
        // Delta 0 running status NoteOn E4 (64) vel 90 (dangling until End-Of-Track @ +240 ticks)
        trk.write(byteArrayOf(0x00, 64, 90))
        // Delta 240 (0x81, 0x70) End of track meta event
        trk.write(byteArrayOf(0x81.toByte(), 0x70, 0xFF.toByte(), 0x2F, 0x00))

        val trkBytes = trk.toByteArray()
        out.write(byteArrayOf('M'.code.toByte(), 'T'.code.toByte(), 'r'.code.toByte(), 'k'.code.toByte()))
        out.write(byteArrayOf(
            ((trkBytes.size ushr 24) and 0xFF).toByte(),
            ((trkBytes.size ushr 16) and 0xFF).toByte(),
            ((trkBytes.size ushr 8) and 0xFF).toByte(),
            (trkBytes.size and 0xFF).toByte()
        ))
        out.write(trkBytes)

        val result = MidiFileImporter.parseMidiBytes(out.toByteArray(), loopTicks = 384L).getOrThrow()
        assertEquals(140f, result.detectedBpm!!, 1.0f)
        assertEquals("Synth Lead", result.trackName)
        assertEquals(2, result.notes.size)
        val c4 = result.notes.first { it.midiNote == 60 }
        val e4 = result.notes.first { it.midiNote == 64 }
        assertEquals(0L, c4.startTick)
        assertEquals(96L, c4.durationTicks) // 480 ticks @ 480 PPQ -> 96 ticks @ 96 PPQ
        assertEquals(105, c4.velocity)
        assertEquals(96L, e4.startTick)
        assertEquals(48L, e4.durationTicks) // 240 ticks @ 480 PPQ -> 48 ticks @ 96 PPQ
        assertEquals(90, e4.velocity)
    }

    @Test
    fun parseMidiBytes_rejectsInvalidOrEmptyHeader() {
        val badHeader = "RIFF0000WAVEfmt ".toByteArray()
        val res = MidiFileImporter.parseMidiBytes(badHeader, loopTicks = 384L)
        assertTrue("Non-MIDI file must fail cleanly", res.isFailure)

        val tooShort = byteArrayOf('M'.code.toByte(), 'T'.code.toByte())
        assertTrue("Truncated file must fail cleanly", MidiFileImporter.parseMidiBytes(tooShort, 384L).isFailure)
    }
}
