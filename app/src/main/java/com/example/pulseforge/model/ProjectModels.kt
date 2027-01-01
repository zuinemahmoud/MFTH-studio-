package com.example.pulseforge.model

import kotlinx.serialization.Serializable

/**
 * Schema version for PulseForge project JSON persistence.
 * Bump when making breaking changes and add migration in ProjectRepository.
 */
const val PROJECT_SCHEMA_VERSION = 2

@Serializable
enum class DrumType(val displayName: String, val shortLabel: String, val colorHex: Long) {
    KICK("Kick", "KCK", 0xFFFF3366),
    SNARE("Snare", "SNR", 0xFF00E5FF),
    CLAP("Clap", "CLP", 0xFFFFD600),
    CLOSED_HAT("Hat Fermé", "CHH", 0xFFB388FF),
    OPEN_HAT("Hat Ouvert", "OHH", 0xFF7C4DFF),
    RIM("Rimshot", "RIM", 0xFF00E676),
    METRONOME("Métronome", "MET", 0xFFFFAB00)
}

@Serializable
enum class ChannelKind {
    DRUM_SYNTH,
    POLY_SYNTH,
    SAMPLER
}

@Serializable
data class TimeSignature(
    val numerator: Int = 4,
    val denominator: Int = 4
)

@Serializable
data class MusicalKey(
    val rootMidi: Int = 60,
    val scale: String = "minor"
)

@Serializable
data class StepData(
    val active: Boolean = false,
    val velocity: Float = 0.85f,
    val probability: Float = 1.0f
)

/**
 * MIDI-style note event used by Piano Roll & AI actions (Phase 2+).
 * Time and duration are expressed in ticks (96 PPQ = 96 ticks per quarter note).
 */
@Serializable
data class NoteEvent(
    val midiNote: Int,
    val startTick: Long,
    val durationTicks: Long,
    val velocity: Int = 100
)

@Serializable
data class SynthParams(
    val presetName: String = "Init",
    val osc1Wave: String = "saw",
    val osc2Wave: String = "square",
    val osc3Wave: String = "sine",
    val cutoffHz: Float = 1800f,
    val resonance: Float = 0.25f,
    val attackSec: Float = 0.01f,
    val decaySec: Float = 0.2f,
    val sustain: Float = 0.6f,
    val releaseSec: Float = 0.25f
)

@Serializable
data class ChannelData(
    val id: String,
    val name: String,
    val kind: ChannelKind = ChannelKind.DRUM_SYNTH,
    val drumType: DrumType = DrumType.KICK,
    val colorHex: Long = drumType.colorHex,
    val volume: Float = 0.85f,
    val pan: Float = 0.0f,
    val muted: Boolean = false,
    val solo: Boolean = false,
    val pitchSemitones: Float = 0f,
    val decayScale: Float = 1.0f,
    val synthParams: SynthParams? = null
)

@Serializable
data class PatternData(
    val id: String,
    val name: String,
    val stepCount: Int = 16,
    val channelSteps: Map<String, List<StepData>> = emptyMap(),
    val channelNotes: Map<String, List<NoteEvent>> = emptyMap()
) {
    fun getStep(channelId: String, stepIndex: Int): StepData {
        val list = channelSteps[channelId] ?: return StepData()
        return list.getOrNull(stepIndex) ?: StepData()
    }

    fun barsCount(stepsPerBar: Int = 16): Int = (stepCount + stepsPerBar - 1) / stepsPerBar
}

@Serializable
data class PlaylistClip(
    val id: String,
    val patternId: String,
    val trackIndex: Int,
    val startBar: Int,
    val lengthBars: Int
)

@Serializable
enum class AutomationLfoShape(val label: String) {
    NONE("Aucune"),
    SINE("Sinus"),
    TRIANGLE("Triangle"),
    SAW("Scie"),
    SQUARE("Carré")
}

@Serializable
data class AutomationPoint(
    val tick: Long,
    val value: Float,
    val tension: Float = 0f
)

@Serializable
data class AutomationLane(
    val targetParam: String,
    val points: List<AutomationPoint> = emptyList(),
    val enabled: Boolean = true,
    val lfoShape: AutomationLfoShape = AutomationLfoShape.NONE,
    val lfoRateBeats: Float = 1f,
    val lfoDepth: Float = 0f,
    val lfoCenter: Float = 0.5f
)

@Serializable
data class MixerChannelData(
    val channelId: String,
    val gainDb: Float = 0f,
    val pan: Float = 0f,
    val eqLowDb: Float = 0f,
    val eqMidDb: Float = 0f,
    val eqHighDb: Float = 0f,
    val filterEnabled: Boolean = false,
    val filterCutoffHz: Float = 18000f,
    val filterResonance: Float = 0.1f,
    val filterMode: String = "LP",
    val saturation: Float = 0f,
    val compEnabled: Boolean = false,
    val compThresholdDb: Float = -14f,
    val compRatio: Float = 3f,
    val compAttackMs: Float = 8f,
    val compReleaseMs: Float = 120f,
    val sidechainSourceId: String? = null,
    val sidechainAmount: Float = 0f,
    val sendDelay: Float = 0f,
    val sendReverb: Float = 0f
)

@Serializable
data class MasterFxData(
    val delayEnabled: Boolean = true,
    val delayDivision: String = "1/8D",
    val delayFeedback: Float = 0.36f,
    val delayMix: Float = 0.25f,
    val delayToneHz: Float = 4500f,
    val reverbEnabled: Boolean = true,
    val reverbSize: Float = 0.58f,
    val reverbDamping: Float = 0.45f,
    val reverbMix: Float = 0.28f,
    val filterEnabled: Boolean = false,
    val filterCutoffHz: Float = 18000f,
    val filterResonance: Float = 0.1f,
    val compEnabled: Boolean = false,
    val compThresholdDb: Float = -6f,
    val compRatio: Float = 2f,
    val compAttackMs: Float = 12f,
    val compReleaseMs: Float = 140f,
    val saturation: Float = 0f
) {
    companion object {
        val DELAY_DIVISIONS = listOf("1/4", "1/8", "1/8D", "1/16", "1/8T")
    }
}

@Serializable
enum class PlaybackScope(val label: String) {
    PATTERN("Pattern"),
    SONG("Song"),
    ARRANGER("Arrangeur")
}

@Serializable
data class PulseForgeProject(
    val schemaVersion: Int = PROJECT_SCHEMA_VERSION,
    val id: String = "default-project",
    val name: String = "Session Cyber",
    val bpm: Float = 122f,
    val swing: Float = 0.08f,
    val timeSignature: TimeSignature = TimeSignature(),
    val key: MusicalKey = MusicalKey(),
    val masterVolume: Float = 0.85f,
    val metronomeEnabled: Boolean = false,
    val channels: List<ChannelData> = emptyList(),
    val patterns: List<PatternData> = emptyList(),
    val activePatternId: String = "p1",
    val clips: List<PlaylistClip> = emptyList(),
    val automations: List<AutomationLane> = emptyList(),
    val mixer: List<MixerChannelData> = emptyList(),
    val masterFx: MasterFxData = MasterFxData(),
    val songArrangement: List<String> = emptyList(),
    val arrangement: ArrangerState = ArrangerState(),
    val playbackScope: PlaybackScope = PlaybackScope.PATTERN,
    val updatedAtEpochMs: Long = 0L
) {
    val activePattern: PatternData
        get() = patterns.firstOrNull { it.id == activePatternId } ?: patterns.first()

    fun patternById(patternId: String): PatternData? =
        patterns.firstOrNull { it.id == patternId }

    fun resolvedSongPatterns(): List<PatternData> {
        val arranged = songArrangement.mapNotNull { id -> patternById(id) }
        return if (arranged.isNotEmpty()) arranged else listOf(activePattern)
    }

    fun resolvedArrangement(): ArrangerState =
        if (arrangement.tracks.isNotEmpty() || arrangement.clips.isNotEmpty() || arrangement.sections.isNotEmpty()) {
            arrangement
        } else {
            ArrangerState.fromProject(this)
        }

    fun totalSongSteps(): Int =
        resolvedSongPatterns().sumOf { it.stepCount.coerceIn(1, MAX_STEPS) }

    fun totalSongBars(stepsPerBar: Int = 16): Int =
        resolvedSongPatterns().sumOf { it.barsCount(stepsPerBar) }

    fun mixerFor(channelId: String): MixerChannelData =
        mixer.firstOrNull { it.channelId == channelId } ?: MixerChannelData(channelId = channelId)

    companion object {
        const val MAX_STEPS = 64
        const val TICKS_PER_QUARTER = 96
        const val TICKS_PER_STEP = 24 // 16th note at 96 PPQ
        val SUPPORTED_STEP_COUNTS = listOf(16, 32, 64)
        const val MIN_BPM = 40f
        const val MAX_BPM = 240f
        const val MAX_SWING = 0.75f

        /**
         * Creates the default Modern Hybrid Drum Kit project with a punchy groove.
         */
        fun createDefault(name: String = "Session Cyber"): PulseForgeProject {
            val channels = listOf(
                ChannelData(
                    id = "kick",
                    name = "Kick Hybride",
                    drumType = DrumType.KICK,
                    volume = 0.92f,
                    pan = 0f
                ),
                ChannelData(
                    id = "snare",
                    name = "Snare Claque",
                    drumType = DrumType.SNARE,
                    volume = 0.82f,
                    pan = 0f
                ),
                ChannelData(
                    id = "clap",
                    name = "Clap Stéréo",
                    drumType = DrumType.CLAP,
                    volume = 0.72f,
                    pan = -0.08f
                ),
                ChannelData(
                    id = "chat",
                    name = "Hat 808 Fermé",
                    drumType = DrumType.CLOSED_HAT,
                    volume = 0.62f,
                    pan = 0.16f
                ),
                ChannelData(
                    id = "ohat",
                    name = "Hat 808 Ouvert",
                    drumType = DrumType.OPEN_HAT,
                    volume = 0.54f,
                    pan = -0.18f
                ),
                ChannelData(
                    id = "rim",
                    name = "Rimshot",
                    drumType = DrumType.RIM,
                    volume = 0.65f,
                    pan = 0.24f
                )
            )

            fun buildSteps(size: Int = 16, config: (Int) -> StepData?): List<StepData> =
                List(size) { idx -> config(idx) ?: StepData() }

            val kickSteps = buildSteps { i ->
                when (i) {
                    0 -> StepData(true, 1.0f, 1.0f)
                    4 -> StepData(true, 0.92f, 1.0f)
                    7 -> StepData(true, 0.65f, 0.85f)
                    8 -> StepData(true, 0.98f, 1.0f)
                    10 -> StepData(true, 0.78f, 1.0f)
                    12 -> StepData(true, 0.94f, 1.0f)
                    else -> null
                }
            }

            val snareSteps = buildSteps { i ->
                when (i) {
                    4 -> StepData(true, 0.95f, 1.0f)
                    12 -> StepData(true, 1.0f, 1.0f)
                    15 -> StepData(true, 0.48f, 0.65f)
                    else -> null
                }
            }

            val clapSteps = buildSteps { i ->
                when (i) {
                    4 -> StepData(true, 0.78f, 1.0f)
                    12 -> StepData(true, 0.86f, 1.0f)
                    else -> null
                }
            }

            val chatSteps = buildSteps { i ->
                when {
                    i % 2 == 0 -> StepData(true, if (i % 4 == 0) 0.78f else 0.58f, 1.0f)
                    i == 11 -> StepData(true, 0.5f, 0.7f)
                    i == 14 -> StepData(true, 0.7f, 1.0f)
                    i == 15 -> StepData(true, 0.42f, 0.6f)
                    else -> null
                }
            }

            val ohatSteps = buildSteps { i ->
                when (i) {
                    2 -> StepData(true, 0.62f, 0.85f)
                    6 -> StepData(true, 0.72f, 1.0f)
                    14 -> StepData(true, 0.68f, 0.9f)
                    else -> null
                }
            }

            val rimSteps = buildSteps { i ->
                when (i) {
                    3 -> StepData(true, 0.74f, 0.9f)
                    9 -> StepData(true, 0.62f, 0.75f)
                    13 -> StepData(true, 0.8f, 1.0f)
                    else -> null
                }
            }

            val p1 = PatternData(
                id = "p1",
                name = "Pattern 1",
                stepCount = 16,
                channelSteps = mapOf(
                    "kick" to kickSteps,
                    "snare" to snareSteps,
                    "clap" to clapSteps,
                    "chat" to chatSteps,
                    "ohat" to ohatSteps,
                    "rim" to rimSteps
                )
            )

            return PulseForgeProject(
                name = name,
                bpm = 122f,
                swing = 0.08f,
                channels = channels,
                patterns = listOf(p1),
                activePatternId = "p1",
                mixer = channels.map { MixerChannelData(channelId = it.id) }
            )
        }
    }
}
