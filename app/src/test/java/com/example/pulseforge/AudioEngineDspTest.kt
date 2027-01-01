package com.example.pulseforge

import com.example.pulseforge.audio.AudioCommandQueue
import com.example.pulseforge.audio.PulseAudioEngine
import com.example.pulseforge.model.ChannelData
import com.example.pulseforge.model.ChannelKind
import com.example.pulseforge.model.DrumType
import com.example.pulseforge.model.NoteEvent
import com.example.pulseforge.model.PulseForgeProject
import com.example.pulseforge.sequencer.PatternSnapshot
import com.example.pulseforge.synth.DrumVoicePool
import com.example.pulseforge.synth.PolySynthVoicePool
import com.example.pulseforge.synth.SynthParams
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class AudioEngineDspTest {

    @Test
    fun `command queue preserves FIFO order across wrap around and handles overflow`() {
        val queue = AudioCommandQueue(capacityPowerOfTwo = 8)
        val slot = AudioCommandQueue.CommandSlot()

        for (i in 0 until 8) {
            assertTrue(queue.enqueue(AudioCommandQueue.CMD_TRIGGER_DRUM, a0 = i, fa0 = i * 0.1f))
        }
        assertFalse("Queue must refuse when full without blocking", queue.enqueue(AudioCommandQueue.CMD_PLAY))

        for (i in 0 until 8) {
            assertTrue(queue.pollInto(slot))
            assertEquals(i, slot.arg0)
            assertEquals(i * 0.1f, slot.fArg0, 0.0001f)
        }
        assertFalse(queue.pollInto(slot))

        // Stress wrap-around
        for (i in 0 until 512) {
            assertTrue(queue.enqueue(AudioCommandQueue.CMD_SET_BPM, fa0 = 60f + i))
            assertTrue(queue.pollInto(slot))
            assertEquals(60f + i, slot.fArg0, 0.0001f)
        }
    }

    @Test
    fun `all synthesized modern hybrid drum voices render finite audible decaying output`() {
        val sr = 48000f
        val pool = DrumVoicePool(maxVoices = 64, sampleRate = sr)
        val frames = 24000 // 0.5 seconds
        val buf = FloatArray(frames * 2)

        for (drum in DrumType.entries) {
            pool.resetAll()
            buf.fill(0f)
            pool.trigger(drum.ordinal, vel = 0.9f, channelVolume = 0.9f, pan = 0f)
            pool.renderAdditive(buf, 0, frames, null, 0)

            var peak = 0f
            for (sample in buf) {
                assertTrue("${drum.name} produced non-finite sample", sample.isFinite())
                val a = abs(sample)
                if (a > peak) peak = a
            }
            assertTrue("${drum.name} should be audible (peak=$peak)", peak > 0.05f)

            // End of 0.5s tail must decay well below peak
            var tailPeak = 0f
            for (i in (frames - 1024) * 2 until frames * 2) {
                val a = abs(buf[i])
                if (a > tailPeak) tailPeak = a
            }
            assertTrue("${drum.name} should decay (tail=$tailPeak, peak=$peak)", tailPeak < peak * 0.5f)
        }
    }

    @Test
    fun `voice pool steals gracefully when exceeding 64 simultaneous voices`() {
        val pool = DrumVoicePool(maxVoices = 64, sampleRate = 48000f)
        repeat(100) { idx ->
            pool.trigger(DrumType.entries[idx % DrumType.entries.size].ordinal, vel = 0.85f, channelVolume = 0.8f, pan = 0f)
        }
        val buf = FloatArray(512 * 2)
        pool.renderAdditive(buf, 0, 512, null, 0)
        assertTrue(pool.lastActiveVoices <= 64)
        for (s in buf) {
            assertTrue("Stolen voices output must remain finite", s.isFinite())
        }
    }

    @Test
    fun `offline engine render produces bounded non-silent stereo beat`() {
        val project = PulseForgeProject.createDefault()
        val frames = 48000 * 2 // 2 seconds
        val rendered = PulseAudioEngine.renderOffline(project, totalFrames = frames, sampleRate = 48000)

        var maxAbs = 0f
        for (sample in rendered) {
            assertTrue(sample.isFinite())
            val a = abs(sample)
            if (a > maxAbs) maxAbs = a
        }
        assertTrue("Rendered beat must contain audio (peak=$maxAbs)", maxAbs > 0.1f)
        assertTrue("Master limiter must keep output <= 1.0 (peak=$maxAbs)", maxAbs <= 1.0f)
    }

    @Test
    fun `poly synth osc2 triangle renders finite symmetric waveform without phase bug`() {
        val pool = PolySynthVoicePool(maxVoices = 8, sampleRate = 48000f)
        val params = SynthParams(
            osc1Wave = "triangle",
            osc2Wave = "triangle",
            cutoffHz = 12000f,
            resonance = 0.1f,
            attackSec = 0.002f,
            decaySec = 0.2f,
            sustain = 0.9f,
            releaseSec = 0.1f
        )
        pool.noteOn(60, 0.95f, 1.0f, 0f, params)
        val buf = FloatArray(4800 * 2)
        pool.renderAdditive(buf, 0, 4800, params)
        var minVal = Float.MAX_VALUE
        var maxVal = -Float.MAX_VALUE
        for (i in 400 until buf.size step 2) {
            val s = buf[i]
            assertTrue("Sample must be finite", s.isFinite())
            if (s < minVal) minVal = s
            if (s > maxVal) maxVal = s
        }
        assertTrue("Positive excursion must be audible ($maxVal)", maxVal > 0.05f)
        assertTrue("Negative excursion must be audible without asymmetric DC offset ($minVal)", minVal < -0.05f)
    }

    @Test
    fun `melodic channelNotes and POLY_SYNTH channel render non-silent audio offline`() {
        val leadCh = ChannelData(
            id = "melody",
            name = "Lead Synth",
            drumType = DrumType.KICK,
            kind = ChannelKind.POLY_SYNTH,
            volume = 0.95f,
            colorHex = 0xFF39D2C0L
        )
        val base = PulseForgeProject.createDefault()
        // Silence drums and verify melodic POLY_SYNTH notes alone produce bounded audible sound
        val silentPattern = base.activePattern.copy(
            channelSteps = emptyMap(),
            channelNotes = mapOf(
                "melody" to listOf(
                    NoteEvent(midiNote = 60, startTick = 0L, durationTicks = 144L, velocity = 115),
                    NoteEvent(midiNote = 67, startTick = 144L, durationTicks = 144L, velocity = 110)
                )
            )
        )
        val melodicOnly = base.copy(
            channels = base.channels + leadCh,
            patterns = listOf(silentPattern),
            activePatternId = silentPattern.id
        )
        val snapshot = PatternSnapshot.fromProject(melodicOnly)
        assertTrue("Snapshot should compile melodic track", snapshot.noteTrackCount >= 1)
        assertEquals(2, snapshot.noteCount)

        val rendered = PulseAudioEngine.renderOffline(melodicOnly, totalFrames = 48000, sampleRate = 48000)
        var peak = 0f
        for (s in rendered) {
            assertTrue(s.isFinite())
            val a = abs(s)
            if (a > peak) peak = a
        }
        assertTrue("Melodic synth notes must render audible output (peak=$peak)", peak > 0.05f)
        assertTrue("Limiter keeps peak <= 1.0 ($peak)", peak <= 1.0f)

        val queue = AudioCommandQueue(16)
        val slot = AudioCommandQueue.CommandSlot()
        assertTrue(queue.enqueue(AudioCommandQueue.CMD_TRIGGER_NOTE, a0 = 64, a1 = 10000, fa0 = 0.9f, fa1 = 0.85f))
        assertTrue(queue.pollInto(slot))
        assertEquals(AudioCommandQueue.CMD_TRIGGER_NOTE, slot.type)
        assertEquals(64, slot.arg0)
    }

    @Test
    fun `drum pitchSemitones and decayScale produce measurably different finite output`() {
        val sr = 48000f
        val frames = 16000
        val pool = DrumVoicePool(maxVoices = 16, sampleRate = sr)

        val bufLow = FloatArray(frames * 2)
        pool.trigger(DrumType.KICK.ordinal, 0.9f, 0.9f, 0f, pitchSemitones = -12f, decayScale = 0.45f)
        pool.renderAdditive(bufLow, 0, frames, null, 0)

        pool.resetAll()
        val bufHigh = FloatArray(frames * 2)
        pool.trigger(DrumType.KICK.ordinal, 0.9f, 0.9f, 0f, pitchSemitones = 12f, decayScale = 2.0f)
        pool.renderAdditive(bufHigh, 0, frames, null, 0)

        var diffEnergy = 0.0
        var tailLow = 0.0
        var tailHigh = 0.0
        for (i in 0 until frames * 2 step 2) {
            assertTrue(bufLow[i].isFinite() && bufHigh[i].isFinite())
            val d = (bufHigh[i] - bufLow[i]).toDouble()
            diffEnergy += d * d
            if (i >= 10000 * 2) {
                tailLow += (bufLow[i] * bufLow[i]).toDouble()
                tailHigh += (bufHigh[i] * bufHigh[i]).toDouble()
            }
        }
        assertTrue("Pitch tuning must change drum waveform (diffEnergy=$diffEnergy)", diffEnergy > 1.0)
        assertTrue("Longer decayScale must sustain more tail energy (high=$tailHigh, low=$tailLow)", tailHigh > tailLow * 1.5)
    }

    @Test
    fun `poly synth osc3 sub-oscillator renders finite and modifies waveform`() {
        val pool = PolySynthVoicePool(maxVoices = 8, sampleRate = 48000f)
        val pSine = SynthParams(osc1Wave = "sine", osc2Wave = "sine", osc3Wave = "sine", cutoffHz = 12000f, sustain = 0.9f)
        val pSaw = SynthParams(osc1Wave = "sine", osc2Wave = "sine", osc3Wave = "saw", cutoffHz = 12000f, sustain = 0.9f)

        val bufA = FloatArray(4096 * 2)
        pool.noteOn(60, 0.9f, 1.0f, 0f, pSine)
        pool.renderAdditive(bufA, 0, 4096, pSine)

        pool.resetAll()
        val bufB = FloatArray(4096 * 2)
        pool.noteOn(60, 0.9f, 1.0f, 0f, pSaw)
        pool.renderAdditive(bufB, 0, 4096, pSaw)

        var diff = 0.0
        for (i in 0 until bufA.size step 2) {
            assertTrue(bufA[i].isFinite() && bufB[i].isFinite())
            val d = (bufA[i] - bufB[i]).toDouble()
            diff += d * d
        }
        assertTrue("osc3Wave change must measurably alter synth output (diff=$diff)", diff > 0.5)
    }
}
