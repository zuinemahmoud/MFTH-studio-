package com.example.pulseforge.mastering

import com.example.pulseforge.model.SampleBuffer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pure Kotlin Double-precision audio cleanup engine (M3).
 * Supports per-module delta auditing ("Écouter ce qui est retiré" = input - processed).
 */
object MasteringCleanupDsp {

    /**
     * Learns a noise floor estimate (in dBFS) from the quietest 100 ms blocks of the buffer.
     */
    fun learnNoiseProfileDb(buffer: SampleBuffer): Double {
        val pcm = buffer.ensureStereo().interleavedPcm
        val sr = buffer.sampleRate
        val blockFrames = (sr * 0.1).toInt().coerceAtLeast(256)
        val totalFrames = pcm.size / 2
        if (totalFrames < blockFrames) return -65.0

        val rmsList = mutableListOf<Double>()
        var f = 0
        while (f + blockFrames <= totalFrames) {
            var sum = 0.0
            for (i in 0 until blockFrames) {
                val idx = (f + i) * 2
                val m = 0.5 * (pcm[idx] + pcm[idx + 1])
                sum += m * m
            }
            rmsList += MasteringFft.linearToDb(sqrt((sum / blockFrames).coerceAtLeast(1e-18)))
            f += blockFrames
        }
        rmsList.sort()
        val pickIdx = (rmsList.size * 0.1).toInt().coerceIn(0, rmsList.lastIndex)
        return rmsList[pickIdx].coerceIn(-96.0, -24.0)
    }

    /**
     * Processes a stereo buffer through all enabled cleanup modules.
     * If [settings.deltaListenModule] is set, returns strictly what that module removed (in - out).
     */
    fun process(source: SampleBuffer, settings: CleanupSettings): SampleBuffer {
        val orig = source.ensureStereo()
        val sr = orig.sampleRate
        val deltaTarget = settings.deltaListenModule

        var work = orig.interleavedPcm.copyOf()
        val frames = work.size / 2

        fun runModule(id: CleanupModuleId, enabled: Boolean, fn: (FloatArray) -> Unit): FloatArray? {
            if (!enabled) return null
            if (deltaTarget == id) {
                val before = work.copyOf()
                fn(work)
                val diff = FloatArray(work.size)
                for (i in work.indices) diff[i] = (before[i] - work[i]).coerceIn(-1f, 1f)
                return diff
            }
            fn(work)
            return null
        }

        // 1. DC Offset Removal (1st-order HP ~5 Hz in Double)
        runModule(CleanupModuleId.DC_OFFSET, settings.dcOffsetEnabled) { buf ->
            val r = exp(-2.0 * PI * 5.0 / sr)
            var prevXL = 0.0; var prevYL = 0.0
            var prevXR = 0.0; var prevYR = 0.0
            for (i in 0 until frames) {
                val xl = buf[i * 2].toDouble()
                val yl = xl - prevXL + r * prevYL
                prevXL = xl; prevYL = yl
                val xr = buf[i * 2 + 1].toDouble()
                val yr = xr - prevXR + r * prevYR
                prevXR = xr; prevYR = yr
                buf[i * 2] = yl.toFloat()
                buf[i * 2 + 1] = yr.toFloat()
            }
        }?.let { return SampleBuffer(sr, 2, it) }

        // 2. Anti-rumble High-Pass
        runModule(CleanupModuleId.RUMBLE, settings.rumbleEnabled) { buf ->
            val flt = DoubleBiquad()
            flt.configure(sr.toDouble(), EqBandType.LOW_CUT, settings.rumbleFreqHz.coerceIn(20.0, 120.0), 0.0, 0.707)
            for (i in 0 until frames) {
                buf[i * 2] = flt.processLeft(buf[i * 2].toDouble()).toFloat()
                buf[i * 2 + 1] = flt.processRight(buf[i * 2 + 1].toDouble()).toFloat()
            }
        }?.let { return SampleBuffer(sr, 2, it) }

        // 3. De-Hum (50 or 60 Hz + harmonics 2x, 3x, 4x via narrow Double notch biquads)
        runModule(CleanupModuleId.DE_HUM, settings.deHumEnabled) { buf ->
            val base = settings.deHumFreqHz.toDouble().coerceIn(45.0, 65.0)
            val depth = -settings.deHumDepthDb.coerceIn(3.0, 30.0)
            val notches = Array(4) { k ->
                DoubleBiquad().apply {
                    configure(sr.toDouble(), EqBandType.PEAK, base * (k + 1), depth.coerceAtLeast(-18.0), 10.0)
                }
            }
            for (i in 0 until frames) {
                var l = buf[i * 2].toDouble()
                var r = buf[i * 2 + 1].toDouble()
                for (n in notches) {
                    l = n.processLeft(l)
                    r = n.processRight(r)
                }
                buf[i * 2] = l.toFloat()
                buf[i * 2 + 1] = r.toFloat()
            }
        }?.let { return SampleBuffer(sr, 2, it) }

        // 4. Noise Reduction (smooth downward expander / spectral-style gate around learned noise profile)
        runModule(CleanupModuleId.NOISE_REDUCTION, settings.noiseReductionEnabled) { buf ->
            val threshLin = 10.0.pow((settings.learnedNoiseFloorDb + 6.0).coerceIn(-80.0, -18.0) / 20.0)
            val maxAttenDb = -18.0 * settings.noiseReductionAmount.coerceIn(0.0, 1.0)
            val minGain = 10.0.pow(maxAttenDb / 20.0)
            val atk = exp(-1.0 / (sr * 0.008))
            val rel = exp(-1.0 / (sr * 0.080))
            var env = 0.0
            var gain = 1.0
            for (i in 0 until frames) {
                val l = buf[i * 2].toDouble()
                val r = buf[i * 2 + 1].toDouble()
                val det = max(abs(l), abs(r))
                env = if (det > env) atk * env + (1.0 - atk) * det else rel * env + (1.0 - rel) * det
                val targetG = if (env < threshLin) {
                    val ratio = (env / threshLin.coerceAtLeast(1e-9)).coerceIn(0.0, 1.0)
                    minGain + (1.0 - minGain) * (ratio * ratio)
                } else 1.0
                gain = gain * 0.96 + targetG * 0.04
                buf[i * 2] = (l * gain).toFloat()
                buf[i * 2 + 1] = (r * gain).toFloat()
            }
        }?.let { return SampleBuffer(sr, 2, it) }

        // 5. De-click / De-crackle (2nd-order finite difference spike detection + linear repair)
        runModule(CleanupModuleId.DE_CLICK, settings.deClickEnabled) { buf ->
            val sens = settings.deClickSensitivity.coerceIn(0.1, 1.0)
            val threshold = 0.85 - sens * 0.55 // 0.30..0.80
            for (ch in 0..1) {
                var i = 2
                while (i < frames - 2) {
                    val idx = i * 2 + ch
                    val p = buf[(i - 1) * 2 + ch].toDouble()
                    val c = buf[idx].toDouble()
                    val n = buf[(i + 1) * 2 + ch].toDouble()
                    val dp = c - p
                    val dn = c - n
                    val d2 = abs(c - 0.5 * (p + n))
                    // True impulse check: sample protrudes in the same direction past BOTH immediate neighbors
                    if (dp * dn > 0.0 && d2 > threshold) {
                        buf[idx] = ((p + n) * 0.5).toFloat()
                        i += 2
                        continue
                    }
                    i++
                }
            }
        }?.let { return SampleBuffer(sr, 2, it) }

        // 6. De-clip (soft polynomial interpolation of flat-topped clipped runs)
        runModule(CleanupModuleId.DE_CLIP, settings.deClipEnabled) { buf ->
            val thresh = settings.deClipThreshold.coerceIn(0.85, 0.999)
            for (ch in 0..1) {
                var i = 1
                while (i < frames - 1) {
                    val idx = i * 2 + ch
                    if (abs(buf[idx]) >= thresh) {
                        val start = i
                        var end = i
                        while (end < frames - 1 && abs(buf[end * 2 + ch]) >= thresh) end++
                        val leftVal = buf[(start - 1) * 2 + ch].toDouble()
                        val rightVal = buf[min(frames - 1, end) * 2 + ch].toDouble()
                        val runLen = (end - start).coerceAtLeast(1)
                        val peakBoost = 1.0 + min(0.12, runLen * 0.015)
                        for (k in 0 until runLen) {
                            val t = (k + 1.0) / (runLen + 1.0)
                            val base = leftVal + (rightVal - leftVal) * t
                            val arch = sin(PI * t) * (if (base >= 0) 1.0 else -1.0) * (peakBoost - 1.0)
                            buf[(start + k) * 2 + ch] = (base + arch).coerceIn(-1.0, 1.0).toFloat()
                        }
                        i = end + 1
                    } else {
                        i++
                    }
                }
            }
        }?.let { return SampleBuffer(sr, 2, it) }

        // 7. De-esser (split-band dynamic attenuation around 6.5 kHz)
        runModule(CleanupModuleId.DE_ESSER, settings.deEsserEnabled) { buf ->
            val detFilter = DoubleBiquad().apply {
                configure(sr.toDouble(), EqBandType.PEAK, 6800.0, 9.0, 2.2)
            }
            val eq = DoubleBiquad()
            val threshDb = settings.deEsserThresholdDb.coerceIn(-40.0, -4.0)
            val amt = settings.deEsserAmount.coerceIn(0.0, 1.0)
            var env = 0.0
            for (i in 0 until frames) {
                val l = buf[i * 2].toDouble()
                val r = buf[i * 2 + 1].toDouble()
                val s = max(abs(detFilter.processLeft(l)), abs(detFilter.processRight(r)))
                env = if (s > env) env * 0.8 + s * 0.2 else env * 0.992 + s * 0.008
                val envDb = MasteringFft.linearToDb(env)
                val gr = if (envDb > threshDb) -((envDb - threshDb) * 0.65 * amt).coerceAtMost(9.0) else 0.0
                if (i % 16 == 0) {
                    eq.configure(sr.toDouble(), EqBandType.PEAK, 6800.0, gr, 2.0)
                }
                buf[i * 2] = eq.processLeft(l).toFloat()
                buf[i * 2 + 1] = eq.processRight(r).toFloat()
            }
        }?.let { return SampleBuffer(sr, 2, it) }

        // 8. De-plosive (dynamic low-end control around 85 Hz)
        runModule(CleanupModuleId.DE_PLOSIVE, settings.dePlosiveEnabled) { buf ->
            val detF = DoubleBiquad().apply {
                configure(sr.toDouble(), EqBandType.HIGH_CUT, 130.0, 0.0, 0.707)
            }
            val cutF = DoubleBiquad()
            val amt = settings.dePlosiveAmount.coerceIn(0.0, 1.0)
            var env = 0.0
            for (i in 0 until frames) {
                val l = buf[i * 2].toDouble()
                val r = buf[i * 2 + 1].toDouble()
                val d = max(abs(detF.processLeft(l)), abs(detF.processRight(r)))
                env = if (d > env) env * 0.85 + d * 0.15 else env * 0.996 + d * 0.004
                val envDb = MasteringFft.linearToDb(env)
                val gr = if (envDb > -14.0) -((envDb + 14.0) * 0.8 * amt).coerceAtMost(10.0) else 0.0
                if (i % 16 == 0) {
                    cutF.configure(sr.toDouble(), EqBandType.LOW_SHELF, 110.0, gr, 0.8)
                }
                buf[i * 2] = cutF.processLeft(l).toFloat()
                buf[i * 2 + 1] = cutF.processRight(r).toFloat()
            }
        }?.let { return SampleBuffer(sr, 2, it) }

        // 9. Resonance Suppressor (targeted tight notch at detected/selected frequency)
        runModule(CleanupModuleId.RESONANCE, settings.resonanceEnabled) { buf ->
            val flt = DoubleBiquad().apply {
                configure(
                    sr.toDouble(),
                    EqBandType.PEAK,
                    settings.resonanceFreqHz.coerceIn(120.0, 12000.0),
                    -settings.resonanceDepthDb.coerceIn(0.5, 12.0),
                    6.0
                )
            }
            for (i in 0 until frames) {
                buf[i * 2] = flt.processLeft(buf[i * 2].toDouble()).toFloat()
                buf[i * 2 + 1] = flt.processRight(buf[i * 2 + 1].toDouble()).toFloat()
            }
        }?.let { return SampleBuffer(sr, 2, it) }

        // 10. Silence Trim (zero-gates leading/trailing silence smoothly; keeps length aligned for A/B)
        runModule(CleanupModuleId.SILENCE_TRIM, settings.silenceTrimEnabled) { buf ->
            val threshLin = 10.0.pow(settings.silenceThresholdDb.coerceIn(-80.0, -30.0) / 20.0).toFloat()
            var startFrame = 0
            while (startFrame < frames && max(abs(buf[startFrame * 2]), abs(buf[startFrame * 2 + 1])) < threshLin) {
                startFrame++
            }
            var endFrame = frames - 1
            while (endFrame > startFrame && max(abs(buf[endFrame * 2]), abs(buf[endFrame * 2 + 1])) < threshLin) {
                endFrame--
            }
            for (i in 0 until startFrame) { buf[i * 2] = 0f; buf[i * 2 + 1] = 0f }
            for (i in (endFrame + 1) until frames) { buf[i * 2] = 0f; buf[i * 2 + 1] = 0f }
        }?.let { return SampleBuffer(sr, 2, it) }

        // 11. Smooth Fade-In / Fade-Out
        runModule(CleanupModuleId.FADES, settings.fadesEnabled) { buf ->
            val inFrames = ((sr * settings.fadeInMs.coerceIn(0.0, 3000.0)) / 1000.0).toInt().coerceAtMost(frames / 2)
            val outFrames = ((sr * settings.fadeOutMs.coerceIn(0.0, 5000.0)) / 1000.0).toInt().coerceAtMost(frames / 2)
            for (i in 0 until inFrames) {
                val g = i.toFloat() / inFrames.coerceAtLeast(1)
                buf[i * 2] *= g; buf[i * 2 + 1] *= g
            }
            for (i in 0 until outFrames) {
                val g = 1f - i.toFloat() / outFrames.coerceAtLeast(1)
                val idx = (frames - outFrames + i) * 2
                buf[idx] *= g; buf[idx + 1] *= g
            }
        }?.let { return SampleBuffer(sr, 2, it) }

        // If user requested delta on a disabled module, return silence honestly
        if (deltaTarget != null) {
            return SampleBuffer(sr, 2, FloatArray(work.size))
        }
        return SampleBuffer(sr, 2, work)
    }
}
