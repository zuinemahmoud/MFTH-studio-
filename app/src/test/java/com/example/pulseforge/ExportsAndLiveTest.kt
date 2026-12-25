package com.example.pulseforge

import com.example.pulseforge.audio.LiveFxProcessor
import com.example.pulseforge.audio.LiveFxState
import com.example.pulseforge.files.ExportFormat
import com.example.pulseforge.files.ProjectExporter
import com.example.pulseforge.files.WavCodec
import com.example.pulseforge.model.NoteEvent
import com.example.pulseforge.model.PulseForgeProject
import com.example.pulseforge.model.SampleBuffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

class ExportsAndLiveTest {

    private fun makeStereoSine(sampleRate: Int = 48000, frames: Int = 4800, freqHz: Double = 440.0): SampleBuffer {
        val pcm = FloatArray(frames * 2)
        for (i in 0 until frames) {
            val s = (sin(2.0 * PI * freqHz * i / sampleRate) * 0.6).toFloat()
            pcm[i * 2] = s
            pcm[i * 2 + 1] = -s
        }
        return SampleBuffer(sampleRate, 2, pcm)
    }

    @Test
    fun exportFormat_excludesMp3PerSpec() {
        assertFalse(ExportFormat.entries.any { it.extension.equals("mp3", ignoreCase = true) })
        assertTrue(ExportFormat.entries.contains(ExportFormat.WAV_16))
        assertTrue(ExportFormat.entries.contains(ExportFormat.WAV_24))
        assertTrue(ExportFormat.entries.contains(ExportFormat.FLAC))
        assertTrue(ExportFormat.entries.contains(ExportFormat.M4A_AAC))
        assertTrue(ExportFormat.entries.contains(ExportFormat.MIDI))
        assertTrue(ExportFormat.entries.contains(ExportFormat.MUSICXML))
        assertTrue(ExportFormat.entries.contains(ExportFormat.PFORGE))
    }

    @Test
    fun wav24_hasValidHeaderAndExactByteLength() {
        val frames = 2048
        val buf = makeStereoSine(48000, frames)
        val wav = WavCodec.encodePcm24(buf)

        assertEquals(44 + frames * 6, wav.size)
        assertEquals("RIFF", String(wav, 0, 4, Charsets.US_ASCII))
        assertEquals("WAVE", String(wav, 8, 4, Charsets.US_ASCII))
        assertEquals("fmt ", String(wav, 12, 4, Charsets.US_ASCII))
        assertEquals("data", String(wav, 36, 4, Charsets.US_ASCII))

        val bb = ByteBuffer.wrap(wav).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(1, bb.getShort(20).toInt()) // PCM
        assertEquals(2, bb.getShort(22).toInt()) // stereo
        assertEquals(48000, bb.getInt(24))
        assertEquals(48000 * 6, bb.getInt(28)) // byteRate
        assertEquals(6, bb.getShort(32).toInt()) // blockAlign
        assertEquals(24, bb.getShort(34).toInt()) // bitsPerSample
        assertEquals(frames * 6, bb.getInt(40)) // dataSize
    }

    @Test
    fun flacVerbatim_hasMagicStreaminfoAndDeterministicOutput() {
        val frames = 5000 // forces 2 frames (4096 + 904)
        val buf = makeStereoSine(48000, frames)
        val flac1 = ProjectExporter.encodeFlacVerbatim(buf)
        val flac2 = ProjectExporter.encodeFlacVerbatim(buf)

        assertTrue(flac1.size > 42 + frames * 4)
        assertEquals("fLaC", String(flac1, 0, 4, Charsets.US_ASCII))
        assertEquals(0x80, flac1[4].toInt() and 0xFF) // isLast=1, type=STREAMINFO(0)
        assertEquals(34, flac1[7].toInt() and 0xFF) // STREAMINFO length

        // Verify sample rate (48000 = 0x0BB80) encoded in bytes 18..20 (info[10..12])
        val infoStart = 8
        val encodedSr = ((flac1[infoStart + 10].toInt() and 0xFF) shl 12) or
            ((flac1[infoStart + 11].toInt() and 0xFF) shl 4) or
            ((flac1[infoStart + 12].toInt() and 0xF0) shr 4)
        assertEquals(48000, encodedSr)

        // Verify total frames (5000) in lower 36 bits of info[13..17]
        val encodedFrames = ((flac1[infoStart + 13].toLong() and 0x0F) shl 32) or
            ((flac1[infoStart + 14].toLong() and 0xFF) shl 24) or
            ((flac1[infoStart + 15].toLong() and 0xFF) shl 16) or
            ((flac1[infoStart + 16].toLong() and 0xFF) shl 8) or
            (flac1[infoStart + 17].toLong() and 0xFF)
        assertEquals(frames.toLong(), encodedFrames)

        // Deterministic CRC & MD5 encoding
        assertTrue(flac1.contentEquals(flac2))
    }

    @Test
    fun midiSmf_containsMthdFormat1AndDrumEventsAt96Ppq() {
        val base = PulseForgeProject.createDefault()
        val withMelody = base.copy(
            patterns = base.patterns.map { p ->
                if (p.id == base.activePatternId) {
                    p.copy(
                        channelNotes = mapOf(
                            "lead" to listOf(
                                NoteEvent(60, 0L, 96L, 100),
                                NoteEvent(64, 96L, 96L, 110)
                            )
                        )
                    )
                } else p
            }
        )
        val midi = ProjectExporter.encodeMidiSmf(withMelody, bars = 2)

        assertEquals("MThd", String(midi, 0, 4, Charsets.US_ASCII))
        val bb = ByteBuffer.wrap(midi).order(ByteOrder.BIG_ENDIAN)
        assertEquals(6, bb.getInt(4))
        assertEquals(1, bb.getShort(8).toInt()) // Format 1
        assertEquals(3, bb.getShort(10).toInt()) // Tempo track + Drum track + Melody track
        assertEquals(PulseForgeProject.TICKS_PER_QUARTER, bb.getShort(12).toInt()) // 96 PPQ
        assertEquals("MTrk", String(midi, 14, 4, Charsets.US_ASCII))
        assertTrue(midi.any { (it.toInt() and 0xFF) == 0x99 }) // GM Drum Note-On ch 10
        assertTrue(midi.any { (it.toInt() and 0xFF) == 0x90 }) // Melodic Note-On ch 1
    }

    @Test
    fun musicXml_includesScorePartwiseClefAndEscapedTitleAndNotes() {
        val base = PulseForgeProject.createDefault().copy(name = "Session A & B")
        val withNotes = base.copy(
            patterns = base.patterns.map { p ->
                if (p.id == base.activePatternId) {
                    p.copy(
                        channelNotes = mapOf(
                            "melody" to listOf(
                                NoteEvent(60, 0L, 96L, 100),
                                NoteEvent(61, 96L, 48L, 95)
                            )
                        )
                    )
                } else p
            }
        )
        val xml = ProjectExporter.encodeMusicXml(withNotes)
        assertTrue(xml.contains("<score-partwise version=\"3.1\">"))
        assertTrue(xml.contains("<work-title>Session A &amp; B</work-title>"))
        assertTrue(xml.contains("<divisions>96</divisions>"))
        assertTrue(xml.contains("<clef><sign>G</sign><line>2</line></clef>"))
        assertTrue(xml.contains("<step>C</step><octave>4</octave>"))
        assertTrue(xml.contains("<step>C</step><alter>1</alter><octave>4</octave>"))
        assertTrue(xml.contains("<type>quarter</type>"))
        assertTrue(xml.contains("<type>eighth</type>"))
    }

    @Test
    fun liveFx_stutterRepeatsBufferedAudioInsteadOfSilence() {
        val sr = 48000f
        val proc = LiveFxProcessor(sr)
        val state = LiveFxState()
        val blockFrames = 256

        // Feed 0.25s of audible signal to fill stutter buffer
        repeat(48) {
            val block = FloatArray(blockFrames * 2) { idx -> if (idx % 2 == 0) 0.5f else -0.5f }
            proc.processBlock(block, blockFrames, 120f, state)
        }

        // Enable stutter and pass pure silence in -> output must repeat non-zero buffered audio
        state.stutterActive = true
        state.stutterDivisionBeats = 0.25f
        val silentIn = FloatArray(blockFrames * 2)
        proc.processBlock(silentIn, blockFrames, 120f, state)

        val peak = silentIn.maxOf { abs(it) }
        assertTrue("Stutter must output captured audio instead of silence, peak=$peak", peak > 0.3f)
        assertTrue(silentIn.all { it.isFinite() })
    }

    @Test
    fun liveFx_tapeStopDeceleratesAndFadesToSilence() {
        val sr = 48000f
        val proc = LiveFxProcessor(sr)
        val state = LiveFxState()
        val blockFrames = 256

        // Prime buffer with steady tone
        repeat(60) { i ->
            val block = FloatArray(blockFrames * 2)
            for (f in 0 until blockFrames) {
                val n = i * blockFrames + f
                val v = (sin(2.0 * PI * 440.0 * n / sr) * 0.7).toFloat()
                block[f * 2] = v
                block[f * 2 + 1] = v
            }
            proc.processBlock(block, blockFrames, 120f, state)
        }

        // Trigger tape stop and process ~0.6s
        state.tapeStopActive = true
        var lastPeak = 1f
        repeat(120) {
            val block = FloatArray(blockFrames * 2) { 0.6f }
            proc.processBlock(block, blockFrames, 120f, state)
            assertTrue(block.all { it.isFinite() })
            lastPeak = block.maxOf { abs(it) }
        }
        assertEquals("Tape stop must reach silence after slowdown", 0f, lastPeak, 0.001f)
    }

    @Test
    fun liveFx_xyLowPassAttenuatesHighFrequencyContent() {
        val sr = 48000f
        val proc = LiveFxProcessor(sr)
        val state = LiveFxState().apply {
            xyEnabled = true
            xyMode = 0 // LP
            xyX = 0.1f // low cutoff
            xyY = 0.2f
        }
        val frames = 4096
        val hiFreq = FloatArray(frames * 2)
        for (f in 0 until frames) {
            val v = (sin(2.0 * PI * 8000.0 * f / sr) * 0.8).toFloat()
            hiFreq[f * 2] = v
            hiFreq[f * 2 + 1] = v
        }
        proc.processBlock(hiFreq, frames, 120f, state)

        // Inspect second half after filter settles
        var maxTail = 0f
        for (i in frames until frames * 2) {
            maxTail = maxOf(maxTail, abs(hiFreq[i]))
            assertTrue(hiFreq[i].isFinite())
        }
        assertTrue("LP filter at low X must strongly attenuate 8 kHz tone, tail=$maxTail", maxTail < 0.2f)
    }
}
