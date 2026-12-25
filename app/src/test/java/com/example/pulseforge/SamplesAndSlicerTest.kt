package com.example.pulseforge

import com.example.pulseforge.audio.ResamplerService
import com.example.pulseforge.files.WavCodec
import com.example.pulseforge.model.PulseForgeProject
import com.example.pulseforge.model.SampleBuffer
import com.example.pulseforge.synth.FactorySampleGenerator
import com.example.pulseforge.synth.SampleDspEditor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

class SamplesAndSlicerTest {

    private fun sineBuffer(frames: Int = 4800, freqHz: Float = 440f, amp: Float = 0.5f, sr: Int = 48000): SampleBuffer {
        val pcm = FloatArray(frames * 2)
        for (i in 0 until frames) {
            val s = (sin(2.0 * PI * freqHz * i / sr) * amp).toFloat()
            pcm[i * 2] = s
            pcm[i * 2 + 1] = s
        }
        return SampleBuffer(sr, 2, pcm)
    }

    @Test
    fun `wav codec encodes and decodes stereo PCM16 accurately`() {
        val original = sineBuffer(frames = 2048, amp = 0.65f)
        val wavBytes = WavCodec.encodePcm16(original)
        val decoded = WavCodec.decode(ByteArrayInputStream(wavBytes)).getOrThrow()

        assertEquals(original.sampleRate, decoded.sampleRate)
        assertEquals(2, decoded.channels)
        assertEquals(original.frameCount, decoded.frameCount)

        for (i in 0 until original.interleavedPcm.size) {
            assertEquals(original.interleavedPcm[i], decoded.interleavedPcm[i], 0.001f)
        }
    }

    @Test
    fun `wav codec rejects truncated invalid headers`() {
        val res = WavCodec.decode(ByteArrayInputStream(byteArrayOf(1, 2, 3, 4)))
        assertTrue(res.isFailure)
    }

    @Test
    fun `factory sample generator synthesizes 16 finite audible royalty-free samples`() {
        val presets = FactorySampleGenerator.allPresets()
        assertEquals(16, presets.size)
        for (preset in presets) {
            val buf = preset.generator(24000)
            assertTrue("${preset.id} must have frames", buf.frameCount > 1000)
            var peak = 0f
            for (s in buf.interleavedPcm) {
                assertTrue("${preset.id} must be finite", s.isFinite())
                val a = abs(s)
                if (a > peak) peak = a
            }
            assertTrue("${preset.id} must be audible (peak=$peak)", peak > 0.25f)
        }
    }

    @Test
    fun `waveform DSP operations trim, normalize, fade, reverse, pitch shift and time stretch`() {
        val base = sineBuffer(frames = 8000, amp = 0.25f)

        val norm = SampleDspEditor.normalize(base, 0.9f)
        val normPeak = norm.interleavedPcm.maxOf { abs(it) }
        assertEquals(0.9f, normPeak, 0.01f)

        val trimmed = SampleDspEditor.trim(base, 0.25f, 0.75f)
        assertEquals(4000, trimmed.frameCount)

        val faded = SampleDspEditor.applyFades(norm, 0.1f, 0.1f)
        assertEquals(0f, abs(faded.interleavedPcm[0]), 0.001f)
        assertEquals(0f, abs(faded.interleavedPcm[faded.interleavedPcm.lastIndex]), 0.001f)

        val reversed = SampleDspEditor.reverse(base)
        assertEquals(base.interleavedPcm[0], reversed.interleavedPcm[(base.frameCount - 1) * 2], 0.0001f)

        val upOctave = SampleDspEditor.pitchShift(base, 12f)
        assertEquals(4000, upOctave.frameCount)
        assertTrue(upOctave.interleavedPcm.all { it.isFinite() })

        val stretched = SampleDspEditor.timeStretch(base, 1.5f)
        assertTrue("Stretched frames (${stretched.frameCount}) should be longer than base (${base.frameCount})", stretched.frameCount > 10000)
        assertTrue(stretched.interleavedPcm.all { it.isFinite() })

        val peaks = SampleDspEditor.computeWaveformPeaks(norm, 100)
        assertEquals(100, peaks.size)
        assertTrue(peaks.all { it in 0f..1f })
    }

    @Test
    fun `transient slicer detects rhythmic bursts and grid slicer splits evenly`() {
        val sr = 48000
        val frames = sr // 1 second
        val pcm = FloatArray(frames * 2)
        // 4 distinct bursts at 0ms, 250ms, 500ms, 750ms
        val burstOffsets = listOf(0, sr / 4, sr / 2, (sr * 3) / 4)
        for (start in burstOffsets) {
            for (i in 0 until 2000) {
                val env = 1f - (i / 2000f)
                val s = (sin(2.0 * PI * 320.0 * i / sr) * env * 0.9).toFloat()
                pcm[(start + i) * 2] = s
                pcm[(start + i) * 2 + 1] = s
            }
        }
        val buf = SampleBuffer(sr, 2, pcm)
        val transients = SampleDspEditor.detectTransientSlices(buf, sensitivity = 0.65f)
        assertTrue("Expected at least 3-4 transient slices, got ${transients.size}", transients.size >= 3)

        val grid8 = SampleDspEditor.createGridSlices(buf, 8)
        assertEquals(8, grid8.size)
        assertEquals(0, grid8.first().startFrame)
        assertEquals(frames, grid8.last().endFrame)
    }

    @Test
    fun `resampler service bounces active loop and single channel cleanly`() {
        val project = PulseForgeProject.createDefault()
        val loopBuf = ResamplerService.resample(project, ResamplerService.ResampleMode.ACTIVE_LOOP, sampleRate = 24000)
        assertTrue(loopBuf.frameCount > 10000)
        assertTrue(loopBuf.interleavedPcm.all { it.isFinite() })
        assertTrue(loopBuf.interleavedPcm.maxOf { abs(it) } > 0.2f)

        val kickOnly = ResamplerService.resample(
            project,
            ResamplerService.ResampleMode.SINGLE_CHANNEL,
            channelId = "kick",
            sampleRate = 24000
        )
        assertTrue(kickOnly.frameCount > 10000)
        assertTrue(kickOnly.interleavedPcm.all { it.isFinite() })
        assertTrue(kickOnly.interleavedPcm.maxOf { abs(it) } > 0.2f)
    }
}
