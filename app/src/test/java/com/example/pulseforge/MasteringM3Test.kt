package com.example.pulseforge

import com.example.pulseforge.mastering.CleanupModuleId
import com.example.pulseforge.mastering.CleanupSettings
import com.example.pulseforge.mastering.DefectMetrics
import com.example.pulseforge.mastering.EnrichmentSettings
import com.example.pulseforge.mastering.LevelMetrics
import com.example.pulseforge.mastering.LoudnessMetrics
import com.example.pulseforge.mastering.MasteringAnalysis
import com.example.pulseforge.mastering.MasteringCleanupDsp
import com.example.pulseforge.mastering.MasteringEnrichmentDsp
import com.example.pulseforge.mastering.MonitorSimMode
import com.example.pulseforge.mastering.MonitorSimulator
import com.example.pulseforge.mastering.MusicMetrics
import com.example.pulseforge.mastering.SaturationType
import com.example.pulseforge.mastering.SpectrumMetrics
import com.example.pulseforge.mastering.StereoMetrics
import com.example.pulseforge.model.SampleBuffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt

class MasteringM3Test {

    private fun sineStereo(sr: Int, seconds: Double, freqHz: Double, amp: Double, dcOffset: Double = 0.0): SampleBuffer {
        val frames = (sr * seconds).toInt()
        val pcm = FloatArray(frames * 2)
        for (i in 0 until frames) {
            val s = (amp * sin(2.0 * PI * freqHz * i / sr) + dcOffset).toFloat()
            pcm[i * 2] = s
            pcm[i * 2 + 1] = s
        }
        return SampleBuffer(sr, 2, pcm)
    }

    private fun rms(pcm: FloatArray, startFrame: Int = 0, endFrame: Int = pcm.size / 2): Double {
        var sum = 0.0
        var count = 0
        for (i in startFrame until endFrame) {
            val l = pcm[i * 2].toDouble()
            val r = pcm[i * 2 + 1].toDouble()
            sum += 0.5 * (l * l + r * r)
            count++
        }
        return if (count > 0) sqrt(sum / count) else 0.0
    }

    @Test
    fun dcOffsetRemoval_eliminatesBiasAndDeltaCapturesRemovedDc() {
        val sr = 48000
        val src = sineStereo(sr, 1.0, freqHz = 440.0, amp = 0.2, dcOffset = 0.25)

        val cleaned = MasteringCleanupDsp.process(src, CleanupSettings(dcOffsetEnabled = true))
        val tailStart = sr / 2
        val meanAfter = (tailStart until cleaned.frameCount)
            .map { cleaned.interleavedPcm[it * 2].toDouble() }
            .average()
        assertTrue("Expected residual DC < 0.015, got $meanAfter", abs(meanAfter) < 0.015)

        val delta = MasteringCleanupDsp.process(
            src,
            CleanupSettings(dcOffsetEnabled = true, deltaListenModule = CleanupModuleId.DC_OFFSET)
        )
        val deltaMean = (tailStart until delta.frameCount)
            .map { delta.interleavedPcm[it * 2].toDouble() }
            .average()
        assertTrue("Expected delta listen to capture ~0.25 DC, got $deltaMean", deltaMean in 0.20..0.30)
    }

    @Test
    fun deHum50Hz_attenuates50HzToneAndDeltaIsNonEmpty() {
        val sr = 48000
        val src = sineStereo(sr, 1.5, freqHz = 50.0, amp = 0.4)
        val inRms = rms(src.interleavedPcm, sr / 2)

        val cleaned = MasteringCleanupDsp.process(
            src,
            CleanupSettings(deHumEnabled = true, deHumFreqHz = 50, deHumDepthDb = 24.0)
        )
        val outRms = rms(cleaned.interleavedPcm, sr / 2)
        assertTrue("Expected strong 50 Hz attenuation (out=$outRms, in=$inRms)", outRms < inRms * 0.3)

        val delta = MasteringCleanupDsp.process(
            src,
            CleanupSettings(deHumEnabled = true, deHumFreqHz = 50, deHumDepthDb = 24.0, deltaListenModule = CleanupModuleId.DE_HUM)
        )
        assertTrue("Expected non-silent de-hum delta", rms(delta.interleavedPcm, sr / 2) > 0.1)
    }

    @Test
    fun deClick_reducesInjectedSpike() {
        val sr = 48000
        val src = sineStereo(sr, 0.25, freqHz = 440.0, amp = 0.15)
        val spikeFrame = sr / 8
        src.interleavedPcm[spikeFrame * 2] = 0.95f
        src.interleavedPcm[spikeFrame * 2 + 1] = 0.95f

        val cleaned = MasteringCleanupDsp.process(
            src,
            CleanupSettings(deClickEnabled = true, deClickSensitivity = 0.8)
        )
        val repaired = abs(cleaned.interleavedPcm[spikeFrame * 2])
        assertTrue("Expected spike reduced below 0.3, got $repaired", repaired < 0.3f)
    }

    @Test
    fun deClip_smoothsFlatToppedPeaks() {
        val sr = 48000
        val frames = 1024
        val pcm = FloatArray(frames * 2)
        for (i in 0 until frames) {
            val raw = (1.15 * sin(2.0 * PI * 100.0 * i / sr)).coerceIn(-0.99, 0.99).toFloat()
            pcm[i * 2] = raw
            pcm[i * 2 + 1] = raw
        }
        val cleaned = MasteringCleanupDsp.process(
            SampleBuffer(sr, 2, pcm),
            CleanupSettings(deClipEnabled = true, deClipThreshold = 0.98)
        )
        assertTrue(cleaned.interleavedPcm.all { it.isFinite() && abs(it) <= 1.0f })
        assertTrue(
            "Expected de-clip to modify at least one clipped sample",
            pcm.indices.any { abs(cleaned.interleavedPcm[it] - pcm[it]) > 1e-4f }
        )
    }

    @Test
    fun deltaListenOnDisabledModule_returnsSilence() {
        val src = sineStereo(48000, 0.2, freqHz = 1000.0, amp = 0.3)
        val delta = MasteringCleanupDsp.process(
            src,
            CleanupSettings(deHumEnabled = false, deltaListenModule = CleanupModuleId.DE_HUM)
        )
        assertEquals(0.0, rms(delta.interleavedPcm), 1e-6)
    }

    @Test
    fun learnNoiseProfile_estimatesQuietFloorAccurately() {
        val sr = 48000
        val frames = sr * 2
        val pcm = FloatArray(frames * 2)
        // First second: quiet -60 dB floor (~0.001 amplitude); second second: loud 0.4 sine
        for (i in 0 until sr) {
            val v = (0.001 * sin(2.0 * PI * 220.0 * i / sr)).toFloat()
            pcm[i * 2] = v; pcm[i * 2 + 1] = v
        }
        for (i in sr until frames) {
            val v = (0.4 * sin(2.0 * PI * 440.0 * i / sr)).toFloat()
            pcm[i * 2] = v; pcm[i * 2 + 1] = v
        }
        val floorDb = MasteringCleanupDsp.learnNoiseProfileDb(SampleBuffer(sr, 2, pcm))
        assertTrue("Expected noise floor around -63 dB, got $floorDb", floorDb in -68.0..-58.0)
    }

    @Test
    fun enrichment_producesFiniteBoundedAudioWithSubtleReverb() {
        val src = sineStereo(48000, 0.4, freqHz = 220.0, amp = 0.25)
        for (satType in SaturationType.entries) {
            val out = MasteringEnrichmentDsp.process(
                src,
                EnrichmentSettings(
                    saturationEnabled = true,
                    saturationType = satType,
                    saturationDrive = 0.6,
                    exciterEnabled = true,
                    exciterAmount = 0.5,
                    bassHarmonicsEnabled = true,
                    bassHarmonicsAmount = 0.5,
                    airEnabled = true,
                    airDb = 2.5,
                    warmthEnabled = true,
                    warmthDb = 2.0,
                    reverbEnabled = true,
                    reverbMix = 0.5 // should internally be capped to <= 0.15
                )
            )
            assertTrue(out.interleavedPcm.all { it.isFinite() && abs(it) <= 1.0f })
            assertTrue("Expected audible enrichment change", rms(out.interleavedPcm) > 0.05)
        }
    }

    @Test
    fun compareWithReference_clampsMatchEqDeltasToPlusMinus6Db() {
        val master = dummyAnalysis("Master", -14.0, 6.0, 0.85, 0.40, List(30) { -30f + it * 0.2f })
        val ref = dummyAnalysis("Ref", -10.5, 8.5, 0.75, 0.60, List(30) { if (it % 2 == 0) -10f else -55f })

        val report = MasteringEnrichmentDsp.compareWithReference(master, ref)
        assertEquals("Ref", report.referenceName)
        assertEquals(-3.5, report.deltaLufs, 1e-6)
        assertEquals(-2.5, report.deltaLra, 1e-6)
        assertEquals(0.10, report.deltaCorrelation, 1e-6)
        assertEquals(-0.20, report.deltaWidthMid, 1e-6)
        assertEquals(30, report.matchEqDeltasDb.size)
        assertTrue(report.matchEqDeltasDb.all { it in -6.0..6.0 })
        assertEquals(6.0, report.matchEqDeltasDb[0], 1e-6)
        assertEquals(-6.0, report.matchEqDeltasDb[1], 1e-6)
    }

    @Test
    fun monitorSimulator_offMonoAndPhoneBehaveProperly() {
        val sr = 48000
        val frames = sr / 2
        // Stereo asymmetric signal: L != R
        val stereoPcm = FloatArray(frames * 2) { idx ->
            val f = idx / 2
            val s = (0.3 * sin(2.0 * PI * 1000.0 * f / sr)).toFloat()
            if (idx % 2 == 0) s else -s * 0.5f
        }

        // OFF: untouched
        val offCopy = stereoPcm.copyOf()
        val simOff = MonitorSimulator(sr).apply { configure(MonitorSimMode.OFF) }
        simOff.processInPlace(offCopy, frames)
        assertTrue(offCopy.contentEquals(stereoPcm))

        // MONO: L == R
        val monoCopy = stereoPcm.copyOf()
        val simMono = MonitorSimulator(sr).apply { configure(MonitorSimMode.MONO) }
        simMono.processInPlace(monoCopy, frames)
        for (i in 0 until frames) {
            assertEquals(monoCopy[i * 2], monoCopy[i * 2 + 1], 1e-6f)
        }

        // PHONE: 80 Hz attenuated strongly relative to 1 kHz
        val subPcm = sineStereo(sr, 0.5, freqHz = 80.0, amp = 0.4).interleavedPcm
        val midPcm = sineStereo(sr, 0.5, freqHz = 1000.0, amp = 0.4).interleavedPcm
        val simPhone = MonitorSimulator(sr).apply { configure(MonitorSimMode.PHONE) }
        simPhone.processInPlace(subPcm, subPcm.size / 2)
        val simPhoneMid = MonitorSimulator(sr).apply { configure(MonitorSimMode.PHONE) }
        simPhoneMid.processInPlace(midPcm, midPcm.size / 2)

        val subRms = rms(subPcm, sr / 4)
        val midRms = rms(midPcm, sr / 4)
        assertTrue("Expected Phone sim to attenuate 80 Hz heavily vs 1 kHz (sub=$subRms, mid=$midRms)", subRms < midRms * 0.25)
    }

    private fun dummyAnalysis(
        name: String,
        lufs: Double,
        lra: Double,
        corr: Double,
        widthMid: Double,
        thirdOct: List<Float>
    ) = MasteringAnalysis(
        sourceName = name,
        analyzedAtEpochMs = 0L,
        sampleRate = 48000,
        channels = 2,
        durationSeconds = 4.0,
        loudness = LoudnessMetrics(integratedLufs = lufs, lraLu = lra),
        levels = LevelMetrics(),
        spectrum = SpectrumMetrics(thirdOctaveDb = thirdOct),
        stereo = StereoMetrics(correlation = corr, widthMid = widthMid),
        defects = DefectMetrics(),
        music = MusicMetrics(),
        diagnostics = emptyList()
    )
}
