package com.example.pulseforge.mastering

import com.example.pulseforge.model.SampleBuffer
import com.example.pulseforge.synth.FreeverbLite
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.tanh

/**
 * Pure Kotlin M3 Enrichment DSP (Tape/Tube saturation, HF Exciter, Bass harmonics, Air, Warmth, ultra-light glue reverb)
 * plus Playback Monitor Simulator (NEVER applied to exports!) and Reference Match EQ delta calculator.
 */
object MasteringEnrichmentDsp {

    fun process(source: SampleBuffer, settings: EnrichmentSettings): SampleBuffer {
        val orig = source.ensureStereo()
        val sr = orig.sampleRate
        val srD = sr.toDouble()
        val work = orig.interleavedPcm.copyOf()
        val frames = work.size / 2

        val warmthF = DoubleBiquad().apply {
            configure(srD, EqBandType.LOW_SHELF, 210.0, settings.warmthDb.coerceIn(-3.0, 6.0), 0.65)
        }
        val airF = DoubleBiquad().apply {
            configure(srD, EqBandType.HIGH_SHELF, 10500.0, settings.airDb.coerceIn(-3.0, 6.0), 0.65)
        }
        val excHp = DoubleBiquad().apply {
            configure(srD, EqBandType.LOW_CUT, 3200.0, 0.0, 0.707)
        }
        val bassLp = DoubleBiquad().apply {
            configure(srD, EqBandType.HIGH_CUT, 140.0, 0.0, 0.707)
        }

        val satDrive = 1.0 + settings.saturationDrive.coerceIn(0.0, 1.0) * 3.5
        val excAmt = settings.exciterAmount.coerceIn(0.0, 1.0) * 0.45
        val bassAmt = settings.bassHarmonicsAmount.coerceIn(0.0, 1.0) * 0.35

        for (i in 0 until frames) {
            var l = work[i * 2].toDouble()
            var r = work[i * 2 + 1].toDouble()

            if (settings.warmthEnabled && abs(settings.warmthDb) > 0.05) {
                l = warmthF.processLeft(l)
                r = warmthF.processRight(r)
            }

            if (settings.saturationEnabled && settings.saturationDrive > 0.01) {
                when (settings.saturationType) {
                    SaturationType.TAPE -> {
                        val norm = tanh(satDrive)
                        l = tanh(l * satDrive) / norm
                        r = tanh(r * satDrive) / norm
                    }
                    SaturationType.TUBE -> {
                        // Gentle even-harmonic asymmetry
                        val bias = 0.08 * settings.saturationDrive
                        val norm = tanh(satDrive)
                        l = (tanh((l + bias) * satDrive) - tanh(bias * satDrive)) / norm
                        r = (tanh((r + bias) * satDrive) - tanh(bias * satDrive)) / norm
                    }
                }
            }

            if (settings.bassHarmonicsEnabled && settings.bassHarmonicsAmount > 0.01) {
                val bl = bassLp.processLeft(l)
                val br = bassLp.processRight(r)
                l += tanh(bl * 3.0) * bassAmt - bl * bassAmt * 0.6
                r += tanh(br * 3.0) * bassAmt - br * bassAmt * 0.6
            }

            if (settings.exciterEnabled && settings.exciterAmount > 0.01) {
                val hl = excHp.processLeft(l)
                val hr = excHp.processRight(r)
                l += tanh(hl * 4.0) * excAmt
                r += tanh(hr * 4.0) * excAmt
            }

            if (settings.airEnabled && abs(settings.airDb) > 0.05) {
                l = airF.processLeft(l)
                r = airF.processRight(r)
            }

            work[i * 2] = l.coerceIn(-1.0, 1.0).toFloat()
            work[i * 2 + 1] = r.coerceIn(-1.0, 1.0).toFloat()
        }

        // Ultra-light mastering glue reverb (0..15% wet)
        if (settings.reverbEnabled && settings.reverbMix > 0.005) {
            val rev = FreeverbLite(sr.toFloat())
            val wet = settings.reverbMix.coerceIn(0.0, 0.15).toFloat()
            val sendCopy = work.copyOf()
            rev.processSendToMaster(
                sendStereo = sendCopy,
                masterOutStereo = work,
                frameCount = frames,
                enabled = true,
                roomSize = 0.35f,
                damping = 0.55f,
                mix = wet
            )
            for (k in work.indices) {
                work[k] = work[k].coerceIn(-1f, 1f)
            }
        }

        return SampleBuffer(sr, 2, work)
    }

    /**
     * Computes a Match EQ delta curve (clamped to ±6 dB per ISO 1/3-octave band)
     * plus comparison metrics between Master and Reference track.
     */
    fun compareWithReference(
        master: MasteringAnalysis,
        reference: MasteringAnalysis
    ): ReferenceComparisonReport {
        val mBands = master.spectrum.thirdOctaveDb
        val rBands = reference.spectrum.thirdOctaveDb
        val count = minOf(mBands.size, rBands.size)
        val deltas = List(count) { i ->
            (rBands[i] - mBands[i]).toDouble().coerceIn(-6.0, 6.0)
        }
        return ReferenceComparisonReport(
            referenceName = reference.sourceName,
            deltaLufs = master.loudness.integratedLufs - reference.loudness.integratedLufs,
            deltaLra = master.loudness.lraLu - reference.loudness.lraLu,
            deltaCorrelation = master.stereo.correlation - reference.stereo.correlation,
            deltaWidthMid = master.stereo.widthMid - reference.stereo.widthMid,
            matchEqDeltasDb = deltas,
            referenceThirdOctaveDb = rBands,
            masterThirdOctaveDb = mBands
        )
    }
}

/**
 * Real-time playback monitoring simulator (NEVER applied to exported masters).
 */
class MonitorSimulator(sampleRate: Int) {
    private val sr = sampleRate.coerceAtLeast(8000).toDouble()
    private val f1 = DoubleBiquad()
    private val f2 = DoubleBiquad()
    private var activeMode = MonitorSimMode.OFF

    fun configure(mode: MonitorSimMode) {
        if (mode == activeMode) return
        activeMode = mode
        f1.reset()
        f2.reset()
        when (mode) {
            MonitorSimMode.OFF, MonitorSimMode.MONO -> Unit
            MonitorSimMode.PHONE -> {
                f1.configure(sr, EqBandType.LOW_CUT, 350.0, 0.0, 0.75)
                f2.configure(sr, EqBandType.HIGH_CUT, 4200.0, 0.0, 0.75)
            }
            MonitorSimMode.EARBUDS -> {
                f1.configure(sr, EqBandType.LOW_SHELF, 95.0, 2.0, 0.7)
                f2.configure(sr, EqBandType.HIGH_SHELF, 7500.0, 2.5, 0.7)
            }
            MonitorSimMode.CAR -> {
                f1.configure(sr, EqBandType.LOW_SHELF, 75.0, 4.5, 0.8)
                f2.configure(sr, EqBandType.HIGH_CUT, 9500.0, 0.0, 0.7)
            }
            MonitorSimMode.CLUB -> {
                f1.configure(sr, EqBandType.LOW_SHELF, 65.0, 5.5, 0.75)
                f2.configure(sr, EqBandType.HIGH_SHELF, 8500.0, 2.0, 0.7)
            }
        }
    }

    fun processInPlace(interleavedStereo: FloatArray, frameCount: Int) {
        if (activeMode == MonitorSimMode.OFF) return
        for (i in 0 until frameCount) {
            var l = interleavedStereo[i * 2].toDouble()
            var r = interleavedStereo[i * 2 + 1].toDouble()
            when (activeMode) {
                MonitorSimMode.OFF -> Unit
                MonitorSimMode.MONO -> {
                    val m = 0.5 * (l + r)
                    l = m; r = m
                }
                MonitorSimMode.PHONE -> {
                    val m = 0.5 * (l + r)
                    val bp = f2.processLeft(f1.processLeft(m))
                    val c = tanh(bp * 1.4) * 0.85
                    l = c; r = c
                }
                MonitorSimMode.EARBUDS, MonitorSimMode.CAR, MonitorSimMode.CLUB -> {
                    l = f2.processLeft(f1.processLeft(l))
                    r = f2.processRight(f1.processRight(r))
                }
            }
            interleavedStereo[i * 2] = l.coerceIn(-1.0, 1.0).toFloat()
            interleavedStereo[i * 2 + 1] = r.coerceIn(-1.0, 1.0).toFloat()
        }
    }
}
