package com.example.pulseforge

import com.example.pulseforge.mastering.DiagnosticSeverity
import com.example.pulseforge.mastering.InMemoryStereoStream
import com.example.pulseforge.mastering.MasteringAnalyzer
import com.example.pulseforge.mastering.MasteringTarget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Mandatory EBU Tech 3341 / BS.1770-5 verification tests for Mastering Phase M1,
 * plus LRA, Goertzel 50 Hz hum, stereo phase correlation, and diagnostic rules.
 */
class MasteringAnalysisTest {

    private fun dbToAmp(db: Double): Double = 10.0.pow(db / 20.0)

    private fun generateStereoSine(
        sampleRate: Int,
        durationSec: Double,
        freqHz: Double,
        peakDbFs: Double,
        phaseRad: Double = 0.0,
        fadeMs: Double = 0.0,
        invertRight: Boolean = false
    ): FloatArray {
        val frames = (sampleRate * durationSec).roundToInt()
        val amp = dbToAmp(peakDbFs)
        val fadeSamples = (sampleRate * fadeMs / 1000.0).roundToInt().coerceAtLeast(0)
        val pcm = FloatArray(frames * 2)
        for (i in 0 until frames) {
            val env = when {
                fadeSamples > 0 && i < fadeSamples -> i.toDouble() / fadeSamples
                fadeSamples > 0 && i >= frames - fadeSamples -> (frames - 1 - i).toDouble() / fadeSamples
                else -> 1.0
            }
            val s = (amp * env * sin(2.0 * PI * freqHz * i / sampleRate + phaseRad)).toFloat()
            pcm[i * 2] = s
            pcm[i * 2 + 1] = if (invertRight) -s else s
        }
        return pcm
    }

    private fun analyzeStreaming(pcm: FloatArray, sampleRate: Int, blockFrames: Int = 2048): com.example.pulseforge.mastering.MasteringAnalysis {
        val stream = InMemoryStereoStream(pcm, sampleRate, "Test EBU")
        val analyzer = MasteringAnalyzer(sampleRate, stream.sourceName, MasteringTarget.STREAMING_DEFAULT)
        val buf = FloatArray(blockFrames * 2)
        stream.use {
            while (true) {
                val n = it.readBlock(buf, blockFrames)
                if (n <= 0) break
                analyzer.processBlock(buf, n)
            }
        }
        return analyzer.finalizeAnalysis()
    }

    @Test
    fun ebu3341_1khzStereoMinus23dBfs_measuresMinus23Lufs() {
        val sr = 48000
        val pcm = generateStereoSine(sr, durationSec = 20.0, freqHz = 1000.0, peakDbFs = -23.0)
        val result = analyzeStreaming(pcm, sr)
        assertEquals(
            "EBU Tech 3341: 1 kHz stereo -23 dBFS peak must measure -23.0 LUFS ±0.1",
            -23.0,
            result.loudness.integratedLufs,
            0.1
        )
    }

    @Test
    fun ebu3341_1khzStereoMinus33dBfs_measuresMinus33Lufs() {
        val sr = 48000
        val pcm = generateStereoSine(sr, durationSec = 20.0, freqHz = 1000.0, peakDbFs = -33.0)
        val result = analyzeStreaming(pcm, sr)
        assertEquals(
            "EBU Tech 3341: 1 kHz stereo -33 dBFS peak must measure -33.0 LUFS ±0.1",
            -33.0,
            result.loudness.integratedLufs,
            0.1
        )
    }

    @Test
    fun ebu3341_dynamicGatingSequence_measuresMinus23Lufs() {
        val sr = 48000
        // 10s at -36 dBFS, 60s at -23 dBFS, 10s at -36 dBFS => relative gate excludes -36 dBFS => -23.0 LUFS ±0.1
        val quiet = generateStereoSine(sr, durationSec = 10.0, freqHz = 1000.0, peakDbFs = -36.0)
        val loud = generateStereoSine(sr, durationSec = 60.0, freqHz = 1000.0, peakDbFs = -23.0)
        val total = FloatArray(quiet.size + loud.size + quiet.size)
        System.arraycopy(quiet, 0, total, 0, quiet.size)
        System.arraycopy(loud, 0, total, quiet.size, loud.size)
        System.arraycopy(quiet, 0, total, quiet.size + loud.size, quiet.size)

        val result = analyzeStreaming(total, sr, blockFrames = 4096)
        assertEquals(
            "EBU Tech 3341 gating sequence (10s -36 / 60s -23 / 10s -36) must measure -23.0 LUFS ±0.1",
            -23.0,
            result.loudness.integratedLufs,
            0.1
        )
        assertTrue("LRA should capture dynamic range > 0 LU", result.loudness.lraLu > 0.0)
    }

    @Test
    fun ebu3341_truePeakFsOver4Amp05Phase45_measuresMinus6DbTp() {
        val sr = 48000
        // Sine at fs/4, amplitude 0.5 (-6.02 dBFS), phase 45°, 10 ms fades
        val amp = 0.5
        val durationSec = 2.0
        val frames = (sr * durationSec).roundToInt()
        val fadeSamples = (sr * 0.010).roundToInt()
        val pcm = FloatArray(frames * 2)
        for (i in 0 until frames) {
            val env = when {
                i < fadeSamples -> i.toDouble() / fadeSamples
                i >= frames - fadeSamples -> (frames - 1 - i).toDouble() / fadeSamples
                else -> 1.0
            }
            val s = (amp * env * sin(2.0 * PI * (sr / 4.0) * i / sr + PI / 4.0)).toFloat()
            pcm[i * 2] = s
            pcm[i * 2 + 1] = s
        }
        val result = analyzeStreaming(pcm, sr)
        val tp = result.levels.truePeakDbTp
        assertTrue(
            "EBU Tech 3341 True Peak must be within -6.0 dBTP (+0.2 / -0.4), measured=$tp dBTP",
            tp in -6.4..-5.8
        )
        // Sample peak at 45° must be ~ -9.03 dBFS, proving 4x oversampling caught the inter-sample peak!
        assertTrue(
            "Sample peak should be around -9.0 dBFS while True Peak is ~ -6.0 dBTP, samplePeak=${result.levels.samplePeakDb}",
            result.levels.samplePeakDb < -8.8
        )
    }

    @Test
    fun defectsAndStereo_detect50HzHumAndPhaseInversion() {
        val sr = 48000
        val hum = generateStereoSine(sr, durationSec = 4.0, freqHz = 50.0, peakDbFs = -20.0)
        val humResult = analyzeStreaming(hum, sr)
        assertTrue(
            "50 Hz hum prominence should be high, got ${humResult.defects.hum50HzProminenceDb}",
            humResult.defects.hum50HzProminenceDb > 12.0
        )
        assertTrue(humResult.diagnostics.any { it.id == "hum_50" })

        val outOfPhase = generateStereoSine(
            sr,
            durationSec = 2.0,
            freqHz = 440.0,
            peakDbFs = -12.0,
            invertRight = true
        )
        val phaseResult = analyzeStreaming(outOfPhase, sr)
        assertEquals(-1.0, phaseResult.stereo.correlation, 0.01)
        assertTrue(
            phaseResult.diagnostics.any {
                it.id == "phase_issue" && it.severity == DiagnosticSeverity.CRITICAL
            }
        )
    }
}
