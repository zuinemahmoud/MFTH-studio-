package com.example.pulseforge.synth

import com.example.pulseforge.model.DrumType
import com.example.pulseforge.model.SampleBuffer
import kotlin.math.PI
import kotlin.math.sin

/**
 * Generates an original, royalty-free 16-sample factory library using pure Kotlin synthesis
 * on first launch (kicks, snares, claps, hats, 808 subs, percussions, and FX).
 */
object FactorySampleGenerator {

    data class FactoryPreset(
        val id: String,
        val name: String,
        val fileName: String,
        val tags: List<String>,
        val generator: (Int) -> SampleBuffer
    )

    fun allPresets(): List<FactoryPreset> = listOf(
        FactoryPreset("fac_kick_cyber", "Kick Punch Cyber", "fac_kick_cyber.wav", listOf("Kick")) { sr ->
            renderDrum(DrumType.KICK, sr, 0.42f, 0.96f)
        },
        FactoryPreset("fac_kick_sub", "Kick Sub Profond", "fac_kick_sub.wav", listOf("Kick", "808")) { sr ->
            synthKickSub(sr, 0.65f, 46f, 165f)
        },
        FactoryPreset("fac_kick_tech", "Kick Tech Sec", "fac_kick_tech.wav", listOf("Kick")) { sr ->
            synthKickSub(sr, 0.28f, 56f, 210f, drive = 1.9f)
        },
        FactoryPreset("fac_snare_claque", "Snare Claque", "fac_snare_claque.wav", listOf("Snare")) { sr ->
            renderDrum(DrumType.SNARE, sr, 0.35f, 0.94f)
        },
        FactoryPreset("fac_snare_trap", "Snare Trap Sèche", "fac_snare_trap.wav", listOf("Snare")) { sr ->
            SampleDspEditor.pitchShift(renderDrum(DrumType.SNARE, sr, 0.28f, 0.95f), 4f)
        },
        FactoryPreset("fac_clap_stereo", "Clap Stéréo Large", "fac_clap_stereo.wav", listOf("Clap")) { sr ->
            renderDrum(DrumType.CLAP, sr, 0.45f, 0.95f)
        },
        FactoryPreset("fac_clap_tight", "Clap Sec", "fac_clap_tight.wav", listOf("Clap")) { sr ->
            SampleDspEditor.trim(renderDrum(DrumType.CLAP, sr, 0.32f, 0.95f), 0f, 0.68f)
        },
        FactoryPreset("fac_hat_closed", "Hat 808 Fermé", "fac_hat_closed.wav", listOf("Hat")) { sr ->
            renderDrum(DrumType.CLOSED_HAT, sr, 0.16f, 0.95f)
        },
        FactoryPreset("fac_hat_open", "Hat 808 Ouvert", "fac_hat_open.wav", listOf("Hat")) { sr ->
            renderDrum(DrumType.OPEN_HAT, sr, 0.72f, 0.92f)
        },
        FactoryPreset("fac_hat_metal", "Hat Métal Crisp", "fac_hat_metal.wav", listOf("Hat")) { sr ->
            SampleDspEditor.pitchShift(renderDrum(DrumType.CLOSED_HAT, sr, 0.18f, 0.92f), 5f)
        },
        FactoryPreset("fac_808_c", "808 Basse Do", "fac_808_c.wav", listOf("808")) { sr ->
            synth808Note(sr, 1.35f, 65.41f, slideSemitones = 0f)
        },
        FactoryPreset("fac_808_slide", "808 Glissade Sub", "fac_808_slide.wav", listOf("808")) { sr ->
            synth808Note(sr, 1.15f, 55.0f, slideSemitones = 7f)
        },
        FactoryPreset("fac_rim_wood", "Rimshot Bois", "fac_rim_wood.wav", listOf("Perc")) { sr ->
            renderDrum(DrumType.RIM, sr, 0.18f, 0.95f)
        },
        FactoryPreset("fac_tom_electro", "Tom Électro", "fac_tom_electro.wav", listOf("Perc")) { sr ->
            synthKickSub(sr, 0.38f, 110f, 250f, drive = 1.25f)
        },
        FactoryPreset("fac_fx_riser", "Riser Néo", "fac_fx_riser.wav", listOf("FX")) { sr ->
            synthRiser(sr, 1.8f)
        },
        FactoryPreset("fac_fx_impact", "Impact Sub", "fac_fx_impact.wav", listOf("FX", "808")) { sr ->
            synthImpact(sr, 1.6f)
        }
    )

    private fun renderDrum(type: DrumType, sr: Int, durSec: Float, vel: Float): SampleBuffer {
        val frames = (sr * durSec).toInt()
        val buf = FloatArray(frames * 2)
        val pool = DrumVoicePool(maxVoices = 4, sampleRate = sr.toFloat())
        pool.trigger(type.ordinal, vel = vel, channelVolume = 1.0f, pan = 0f)
        pool.renderAdditive(buf, 0, frames, null, 0)
        return SampleDspEditor.normalize(SampleBuffer(sr, 2, buf), 0.94f)
    }

    private fun synthKickSub(sr: Int, durSec: Float, baseHz: Float, startHz: Float, drive: Float = 1.55f): SampleBuffer {
        val frames = (sr * durSec).toInt()
        val buf = FloatArray(frames * 2)
        var phase = 0.0
        var env = 1.0f
        var pEnv = 1.0f
        val envDec = FastDspMath.expDecayPerSample(durSec * 0.48f, sr.toFloat())
        val pDec = FastDspMath.expDecayPerSample(0.036f, sr.toFloat())
        var seed = 0x45A71B23
        var clickEnv = 0.65f
        val clickDec = FastDspMath.expDecayPerSample(0.0025f, sr.toFloat())

        for (i in 0 until frames) {
            val freq = baseHz + (startHz - baseHz) * pEnv * pEnv
            phase += 2.0 * PI * freq / sr
            seed = FastDspMath.nextSeed(seed)
            val click = FastDspMath.seedToNoise(seed) * clickEnv * 0.25f
            val s = FastDspMath.tanhApprox((sin(phase).toFloat() * env + click) * drive)
            buf[i * 2] = s
            buf[i * 2 + 1] = s
            env *= envDec
            pEnv *= pDec
            clickEnv *= clickDec
        }
        return SampleDspEditor.normalize(SampleBuffer(sr, 2, buf), 0.95f)
    }

    private fun synth808Note(sr: Int, durSec: Float, baseHz: Float, slideSemitones: Float): SampleBuffer {
        val frames = (sr * durSec).toInt()
        val buf = FloatArray(frames * 2)
        var phase = 0.0
        var seed = 0x71E5C2A9
        val attackFrames = (sr * 0.004f).toInt().coerceAtLeast(1)
        val envDec = FastDspMath.expDecayPerSample(durSec * 0.55f, sr.toFloat())
        var env = 1.0f

        for (i in 0 until frames) {
            val t = i.toFloat() / frames.toFloat()
            val attack = if (i < attackFrames) i.toFloat() / attackFrames else 1f
            val pitchMult = if (slideSemitones != 0f) {
                Math.pow(2.0, (slideSemitones * t * t) / 12.0)
            } else {
                1.0 + 0.65 * Math.exp(-i.toDouble() / (sr * 0.022))
            }
            phase += 2.0 * PI * baseHz * pitchMult / sr
            val body = sin(phase).toFloat() + sin(phase * 2.0).toFloat() * 0.14f
            seed = FastDspMath.nextSeed(seed)
            val punch = if (i < sr * 0.008f) FastDspMath.seedToNoise(seed) * 0.15f else 0f
            val s = FastDspMath.tanhApprox((body * 1.4f + punch) * env * attack)
            buf[i * 2] = s
            buf[i * 2 + 1] = s
            env *= envDec
        }
        return SampleDspEditor.normalize(SampleBuffer(sr, 2, buf), 0.94f)
    }

    private fun synthRiser(sr: Int, durSec: Float): SampleBuffer {
        val frames = (sr * durSec).toInt()
        val buf = FloatArray(frames * 2)
        var phase = 0.0
        var seedL = 0x13579BDF
        var seedR = 0x2468ACE1
        val filter = ChannelFilter(sr.toFloat())

        val block = FloatArray(2)
        for (i in 0 until frames) {
            val t = i.toFloat() / frames.toFloat()
            val env = t * t * (1f - kotlin.math.max(0f, (t - 0.96f) / 0.04f))
            seedL = FastDspMath.nextSeed(seedL)
            seedR = FastDspMath.nextSeed(seedR)
            val toneHz = 180.0 + 2600.0 * t * t
            phase += 2.0 * PI * toneHz / sr
            val saw = (((phase / (2.0 * PI)) % 1.0) * 2.0 - 1.0).toFloat()

            val cutoff = 280f + 9500f * t * t
            filter.configure(cutoff, 0.55f, "BP")

            block[0] = (FastDspMath.seedToNoise(seedL) * 0.65f + saw * 0.35f) * env
            block[1] = (FastDspMath.seedToNoise(seedR) * 0.65f + saw * 0.35f) * env
            filter.processBlock(block, 1)
            buf[i * 2] = FastDspMath.tanhApprox(block[0] * 1.3f)
            buf[i * 2 + 1] = FastDspMath.tanhApprox(block[1] * 1.3f)
        }
        return SampleDspEditor.normalize(SampleBuffer(sr, 2, buf), 0.92f)
    }

    private fun synthImpact(sr: Int, durSec: Float): SampleBuffer {
        val frames = (sr * durSec).toInt()
        val buf = FloatArray(frames * 2)
        var phase = 0.0
        var seed = 0x55AA1234
        val bodyDec = FastDspMath.expDecayPerSample(0.65f, sr.toFloat())
        val noiseDec = FastDspMath.expDecayPerSample(0.45f, sr.toFloat())
        var bEnv = 1f
        var nEnv = 0.9f
        var lpL = 0f
        var lpR = 0f

        for (i in 0 until frames) {
            val freq = 36f + 120f * bEnv * bEnv
            phase += 2.0 * PI * freq / sr
            seed = FastDspMath.nextSeed(seed)
            val nL = FastDspMath.seedToNoise(seed)
            seed = FastDspMath.nextSeed(seed)
            val nR = FastDspMath.seedToNoise(seed)
            val alpha = 0.08f + 0.3f * nEnv
            lpL += alpha * (nL - lpL)
            lpR += alpha * (nR - lpR)

            val sub = sin(phase).toFloat() * bEnv * 0.85f
            buf[i * 2] = FastDspMath.tanhApprox((sub + lpL * nEnv * 0.8f) * 1.35f)
            buf[i * 2 + 1] = FastDspMath.tanhApprox((sub + lpR * nEnv * 0.8f) * 1.35f)
            bEnv *= bodyDec
            nEnv *= noiseDec
        }
        return SampleDspEditor.normalize(SampleBuffer(sr, 2, buf), 0.95f)
    }
}
