package com.example.pulseforge.synth

import kotlin.math.sin

/**
 * Presets d'usine pour le synthétiseur polyphonique 3 oscillateurs de PulseForge.
 */
object SynthPresets {
    fun getPreset(name: String): SynthParams {
        return when (name.lowercase()) {
            "808 sub" -> SynthParams(
                presetName = "808 Sub",
                osc1Wave = "sine",
                osc2Wave = "triangle",
                osc3Wave = "sine",
                cutoffHz = 320f,
                resonance = 0.15f,
                attackSec = 0.005f,
                decaySec = 0.45f,
                sustain = 0.5f,
                releaseSec = 0.3f
            )
            "bass punch" -> SynthParams(
                presetName = "Bass Punch",
                osc1Wave = "saw",
                osc2Wave = "square",
                osc3Wave = "saw",
                cutoffHz = 1200f,
                resonance = 0.45f,
                attackSec = 0.002f,
                decaySec = 0.25f,
                sustain = 0.4f,
                releaseSec = 0.2f
            )
            "lead cyber" -> SynthParams(
                presetName = "Lead Cyber",
                osc1Wave = "square",
                osc2Wave = "saw",
                osc3Wave = "triangle",
                cutoffHz = 3400f,
                resonance = 0.6f,
                attackSec = 0.01f,
                decaySec = 0.3f,
                sustain = 0.7f,
                releaseSec = 0.35f
            )
            "pad spatial" -> SynthParams(
                presetName = "Pad Spatial",
                osc1Wave = "triangle",
                osc2Wave = "saw",
                osc3Wave = "sine",
                cutoffHz = 1600f,
                resonance = 0.2f,
                attackSec = 0.25f,
                decaySec = 0.5f,
                sustain = 0.8f,
                releaseSec = 0.8f
            )
            "pluck neon" -> SynthParams(
                presetName = "Pluck Neon",
                osc1Wave = "saw",
                osc2Wave = "square",
                osc3Wave = "triangle",
                cutoffHz = 2400f,
                resonance = 0.35f,
                attackSec = 0.001f,
                decaySec = 0.18f,
                sustain = 0.1f,
                releaseSec = 0.15f
            )
            else -> SynthParams(presetName = "Init")
        }
    }
}

/**
 * Data class for synth parameters (serializable in project JSON).
 */
@kotlinx.serialization.Serializable
data class SynthParams(
    val presetName: String = "Init",
    val osc1Wave: String = "saw", // sine, triangle, saw, square, noise
    val osc2Wave: String = "square",
    val osc3Wave: String = "sine",
    val cutoffHz: Float = 1800f,
    val resonance: Float = 0.25f,
    val attackSec: Float = 0.01f,
    val decaySec: Float = 0.25f,
    val sustain: Float = 0.6f,
    val releaseSec: Float = 0.3f
)
