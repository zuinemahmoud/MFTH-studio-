package com.example.pulseforge.synth

import com.example.pulseforge.model.DrumType
import com.example.pulseforge.model.SampleBuffer
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * Generates an original, royalty-free 60-sample factory library using pure Kotlin synthesis
 * on first launch (10 kicks, 10 snares/claps, 10 hats, 10 percs, 8 808 basses, 6 FX, 6 leads/chords).
 */
object FactorySampleGenerator {

    data class FactoryPreset(
        val id: String,
        val name: String,
        val fileName: String,
        val tags: List<String>,
        val generator: (Int) -> SampleBuffer
    )

    fun allPresets(): List<FactoryPreset> {
        val list = mutableListOf<FactoryPreset>()

        // 10 Kicks
        val kickNames = listOf(
            "Kick Cyber Punch" to listOf("Kick"),
            "Kick Sub Profond" to listOf("Kick", "808"),
            "Kick Tech Sec" to listOf("Kick"),
            "Kick Heavy 808" to listOf("Kick", "808"),
            "Kick Punch 909" to listOf("Kick"),
            "Kick Minimal Deep" to listOf("Kick"),
            "Kick Analog Warm" to listOf("Kick"),
            "Kick Hard Disto" to listOf("Kick"),
            "Kick Click Transient" to listOf("Kick"),
            "Kick Massive Sub" to listOf("Kick", "808")
        )
        kickNames.forEachIndexed { idx, (name, tags) ->
            val id = "fac_kick_${idx + 1}"
            val file = "fac_kick_${idx + 1}.wav"
            val baseHz = 42f + idx * 3f
            val startHz = 150f + idx * 12f
            val drive = 1.3f + idx * 0.1f
            list += FactoryPreset(id, name, file, tags) { sr ->
                synthKickSub(sr, 0.38f + idx * 0.02f, baseHz, startHz, drive)
            }
        }

        // 10 Snares & Claps
        val snareClapNames = listOf(
            "Snare Claque Rétro" to listOf("Snare"),
            "Snare Trap Sèche" to listOf("Snare"),
            "Snare Acoustique" to listOf("Snare"),
            "Snare Industrielle" to listOf("Snare"),
            "Snare Haute Pêche" to listOf("Snare"),
            "Clap Stéréo Large" to listOf("Clap"),
            "Clap Sec Minimal" to listOf("Clap"),
            "Clap Stadium Réverb" to listOf("Clap"),
            "Clap Analog Warm" to listOf("Clap"),
            "Clap Crisp Brillant" to listOf("Clap")
        )
        snareClapNames.forEachIndexed { idx, (name, tags) ->
            val id = "fac_snare_clap_${idx + 1}"
            val file = "fac_snare_clap_${idx + 1}.wav"
            list += FactoryPreset(id, name, file, tags) { sr ->
                if (idx < 5) {
                    val drum = if (idx % 2 == 0) DrumType.SNARE else DrumType.RIM
                    renderDrum(drum, sr, 0.3f + idx * 0.02f, 0.95f)
                } else {
                    renderDrum(DrumType.CLAP, sr, 0.35f + idx * 0.02f, 0.94f)
                }
            }
        }

        // 10 Hats
        val hatNames = listOf(
            "Hat 808 Fermé" to listOf("Hat"),
            "Hat 808 Ouvert" to listOf("Hat"),
            "Hat Métal Crisp" to listOf("Hat"),
            "Hat Short Tick" to listOf("Hat"),
            "Hat LoFi Sourdine" to listOf("Hat"),
            "Hat Bright Electro" to listOf("Hat"),
            "Hat Splash Long" to listOf("Hat"),
            "Hat Shaker Mouvement" to listOf("Hat"),
            "Hat Roll Rapide" to listOf("Hat"),
            "Hat Acoustique Fin" to listOf("Hat")
        )
        hatNames.forEachIndexed { idx, (name, tags) ->
            val id = "fac_hat_${idx + 1}"
            val file = "fac_hat_${idx + 1}.wav"
            list += FactoryPreset(id, name, file, tags) { sr ->
                val closed = idx % 2 == 0
                val dur = if (closed) 0.14f else 0.45f
                renderDrum(if (closed) DrumType.CLOSED_HAT else DrumType.OPEN_HAT, sr, dur, 0.92f)
            }
        }

        // 10 Percussions
        val percNames = listOf(
            "Rimshot Bois" to listOf("Perc"),
            "Tom Électro Bas" to listOf("Perc"),
            "Conga Sub Tropical" to listOf("Perc"),
            "Cowbell Analogique" to listOf("Perc"),
            "Clave Wood Sec" to listOf("Perc"),
            "Shaker Rythmique" to listOf("Perc"),
            "Bongo Aigu" to listOf("Perc"),
            "Bongo Grave" to listOf("Perc"),
            "Agogo Métal Aigu" to listOf("Perc"),
            "Agogo Métal Grave" to listOf("Perc")
        )
        percNames.forEachIndexed { idx, (name, tags) ->
            val id = "fac_perc_${idx + 1}"
            val file = "fac_perc_${idx + 1}.wav"
            list += FactoryPreset(id, name, file, tags) { sr ->
                synthKickSub(sr, 0.2f + idx * 0.015f, 90f + idx * 15f, 220f + idx * 20f, drive = 1.1f)
            }
        }

        // 8 Basses 808
        val bassNames = listOf(
            "808 Basse Do (C)" to listOf("808"),
            "808 Glissade Sub" to listOf("808"),
            "808 Profondeur Max" to listOf("808"),
            "808 Disto Reeses" to listOf("808"),
            "808 Punch Court" to listOf("808"),
            "808 Glide Aigu" to listOf("808"),
            "808 Stéréo Large" to listOf("808"),
            "808 Cyber Sub" to listOf("808")
        )
        bassNames.forEachIndexed { idx, (name, tags) ->
            val id = "fac_808_${idx + 1}"
            val file = "fac_808_${idx + 1}.wav"
            val baseHz = 48.0 + idx * 6.5
            val slide = if (idx % 2 == 0) 0f else 7.0f
            list += FactoryPreset(id, name, file, tags) { sr ->
                synth808Note(sr, 1.2f, baseHz.toFloat(), slide)
            }
        }

        // 6 FX
        val fxNames = listOf(
            "Riser Néo Ascendant" to listOf("FX"),
            "Impact Sub Lourd" to listOf("FX", "808"),
            "Laser Zap Rétro" to listOf("FX"),
            "Noise Sweep Descendant" to listOf("FX"),
            "Glitch Blip Numérique" to listOf("FX"),
            "Vinyle Scratch Bruit" to listOf("FX")
        )
        fxNames.forEachIndexed { idx, (name, tags) ->
            val id = "fac_fx_${idx + 1}"
            val file = "fac_fx_${idx + 1}.wav"
            list += FactoryPreset(id, name, file, tags) { sr ->
                if (idx % 2 == 0) synthRiser(sr, 1.6f) else synthImpact(sr, 1.5f)
            }
        }

        // 6 Chords / Leads
        val leadNames = listOf(
            "Lead Saw Cybernétique" to listOf("Lead"),
            "Lead Square Chaleureux" to listOf("Lead"),
            "Lead Pluck Acide" to listOf("Lead"),
            "Accord Synthé Mineur" to listOf("Chords"),
            "Pad Ambiant Cosmique" to listOf("Chords"),
            "Lead Rétro Poly" to listOf("Lead")
        )
        leadNames.forEachIndexed { idx, (name, tags) ->
            val id = "fac_lead_${idx + 1}"
            val file = "fac_lead_${idx + 1}.wav"
            list += FactoryPreset(id, name, file, tags) { sr ->
                synthLeadOrChord(sr, 1.4f, 220f + idx * 44f)
            }
        }

        return list
    }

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
                1.0 + 0.65 * exp(-i.toDouble() / (sr * 0.022))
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

    private fun synthLeadOrChord(sr: Int, durSec: Float, baseHz: Float): SampleBuffer {
        val frames = (sr * durSec).toInt()
        val buf = FloatArray(frames * 2)
        var phase1 = 0.0
        var phase2 = 0.0
        var env = 1.0f
        val envDec = FastDspMath.expDecayPerSample(durSec * 0.7f, sr.toFloat())
        val attackFrames = (sr * 0.005f).toInt().coerceAtLeast(1)

        for (i in 0 until frames) {
            val attack = if (i < attackFrames) i.toFloat() / attackFrames else 1f
            phase1 += 2.0 * PI * baseHz / sr
            phase2 += 2.0 * PI * (baseHz * 1.5f) / sr // fifth interval
            val saw1 = (((phase1 / (2.0 * PI)) % 1.0) * 2.0 - 1.0).toFloat()
            val saw2 = (((phase2 / (2.0 * PI)) % 1.0) * 2.0 - 1.0).toFloat()
            val s = FastDspMath.tanhApprox(((saw1 * 0.6f + saw2 * 0.4f) * env * attack) * 1.2f)
            buf[i * 2] = s
            buf[i * 2 + 1] = s
            env *= envDec
        }
        return SampleDspEditor.normalize(SampleBuffer(sr, 2, buf), 0.94f)
    }
}
