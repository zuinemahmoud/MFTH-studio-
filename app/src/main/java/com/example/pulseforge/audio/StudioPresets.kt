package com.example.pulseforge.audio

import com.example.pulseforge.commands.CompositeCommand
import com.example.pulseforge.commands.PulseCommand
import com.example.pulseforge.commands.UpdateMasterFxCommand
import com.example.pulseforge.commands.UpdateMixerChannelCommand
import com.example.pulseforge.commands.UpsertAutomationLaneCommand
import com.example.pulseforge.model.AutomationLane
import com.example.pulseforge.model.AutomationLfoShape
import com.example.pulseforge.model.AutomationPoint
import com.example.pulseforge.model.PulseForgeProject
import kotlin.math.PI
import kotlin.math.sin

/**
 * Instant console/FX presets for the Mixer (100% Undo/Redo via CompositeCommand).
 */
enum class MixerConsolePreset(
    val id: String,
    val label: String,
    val description: String
) {
    PUNCHY_DRUMS("punchy_drums", "Batterie Punchy", "Kick présent, snare claquante & comp bus"),
    WARM_BUS("warm_bus", "Bus Chaleureux", "Basses rondes, aigus soyeux & réverbe courte"),
    WIDE_STEREO("wide_stereo", "Stéréo Large", "Panoramique écarté sur hats/percs & délai"),
    CLUB_SUB("club_sub", "Club & Sub", "Kick + sub boostés, hats propres & compression"),
    VOCAL_CLEAR("vocal_clear", "Clarté & Espace", "Médiums aérés, faible masque & réverbe fine"),
    LOFI_TAPE("lofi_tape", "Bande Lo-Fi", "Aigus adoucis, saturation douce & grain vintage"),
    CRISP_POP("crisp_pop", "Pop Moderne", "Présence aérienne, bus net & balance équilibrée"),
    DUB_CAVE("dub_cave", "Dub Spatial", "Délai profond, réverbe vaste & basses rondes"),
    BASS_HEAVY("bass_heavy", "Basse Massif", "Sub profond, kick maîtrisé & compression bus"),
    CLEAN_RESET("clean_reset", "Console Neutre", "EQ plat, gains propres & effets coupés")
}

/**
 * Generative curve templates for Automation lanes.
 */
enum class AutoCurvePreset(
    val id: String,
    val label: String,
    val description: String
) {
    RAMP_UP("ramp_up", "Rampe ↑", "Montée progressive 0 → 1 sur la boucle"),
    RAMP_DOWN("ramp_down", "Rampe ↓", "Descente progressive 1 → 0 sur la boucle"),
    SIDECHAIN_4_4("sidechain_44", "Sidechain 4/4", "Pompe rythmique sur chaque temps"),
    SINE_WAVE("sine_wave", "Onde Sinus", "Modulation douce cyclique"),
    DROP_FILTER("drop_filter", "Build + Drop", "Ouverture progressive puis coupure"),
    TRIANGLE_LFO("triangle_lfo", "Triangle", "Balayage linéaire aller-retour régulier"),
    STUTTER_GATE("stutter_gate", "Gate 1/8", "Découpe rythmique vive façon trance gate")
}

/**
 * Multi-step chained AI workflow preset executed in a single Undo step.
 */
data class AiChainPreset(
    val id: String,
    val label: String,
    val subtitle: String,
    val stylePrompt: String,
    val mixerPreset: MixerConsolePreset,
    val includeFilterAutomation: Boolean,
    val includeFill: Boolean
)

object StudioPresets {

    val aiChainPresets: List<AiChainPreset> = listOf(
        AiChainPreset(
            id = "chain_rai_full",
            label = "Raï Complet",
            subtitle = "Groove 100 BPM + Basse + Mix Punchy + Filtre",
            stylePrompt = "Fais un beat raï à 100 BPM avec basse Hijaz",
            mixerPreset = MixerConsolePreset.PUNCHY_DRUMS,
            includeFilterAutomation = true,
            includeFill = true
        ),
        AiChainPreset(
            id = "chain_trap_club",
            label = "Trap Club",
            subtitle = "Trap 140 BPM + 808 + Stéréo Large + Fill",
            stylePrompt = "Fais un beat trap percutant à 140 BPM avec basse 808",
            mixerPreset = MixerConsolePreset.WIDE_STEREO,
            includeFilterAutomation = false,
            includeFill = true
        ),
        AiChainPreset(
            id = "chain_techno_live",
            label = "Techno Live",
            subtitle = "Techno 132 BPM + Rumble + Sidechain + Filtre",
            stylePrompt = "Fais un beat techno sombre 4/4 à 132 BPM",
            mixerPreset = MixerConsolePreset.WARM_BUS,
            includeFilterAutomation = true,
            includeFill = true
        ),
        AiChainPreset(
            id = "chain_gnawa_fusion",
            label = "Gnawa Fusion",
            subtitle = "Gnawa 116 BPM + Clap ternaire + Mix Chaleureux",
            stylePrompt = "Fais un groove gnawa chaâbi à 116 BPM",
            mixerPreset = MixerConsolePreset.WARM_BUS,
            includeFilterAutomation = true,
            includeFill = false
        ),
        AiChainPreset(
            id = "chain_synthwave_80s",
            label = "Synthwave 80s",
            subtitle = "118 BPM + Basse pulse + Stéréo Large + Build",
            stylePrompt = "Fais un beat synthwave rétro 80s à 118 BPM",
            mixerPreset = MixerConsolePreset.WIDE_STEREO,
            includeFilterAutomation = true,
            includeFill = true
        ),
        AiChainPreset(
            id = "chain_drill_dark",
            label = "Drill Sombre",
            subtitle = "142 BPM + Contretemps + Club & Sub + Fill",
            stylePrompt = "Fais un beat drill sombre à 142 BPM avec contretemps snare",
            mixerPreset = MixerConsolePreset.CLUB_SUB,
            includeFilterAutomation = false,
            includeFill = true
        ),
        AiChainPreset(
            id = "chain_lofi_chill",
            label = "Lo-Fi Chill",
            subtitle = "82 BPM + Swing doux + Espace & Filtre",
            stylePrompt = "Fais un beat lo-fi détendu à 82 BPM avec fort swing",
            mixerPreset = MixerConsolePreset.VOCAL_CLEAR,
            includeFilterAutomation = true,
            includeFill = false
        ),
        AiChainPreset(
            id = "chain_afro_groove",
            label = "Afro Groove",
            subtitle = "108 BPM + Rimshot syncopé + Stéréo Large + Fill",
            stylePrompt = "Fais un groove afrobeat dansant à 108 BPM avec rimshot syncopé",
            mixerPreset = MixerConsolePreset.WIDE_STEREO,
            includeFilterAutomation = true,
            includeFill = true
        ),
        AiChainPreset(
            id = "chain_boombap_dusty",
            label = "Boom Bap Vinyl",
            subtitle = "90 BPM + Gros swing + Bus Chaleureux + Fill",
            stylePrompt = "Fais un beat boom bap old-school à 90 BPM avec gros swing et snare claquante",
            mixerPreset = MixerConsolePreset.WARM_BUS,
            includeFilterAutomation = false,
            includeFill = true
        ),
        AiChainPreset(
            id = "chain_reggaeton_club",
            label = "Reggaeton Club",
            subtitle = "96 BPM + Dembow + Club & Sub + Filtre",
            stylePrompt = "Fais un dembow reggaeton à 96 BPM avec snare syncopé et basse ronde",
            mixerPreset = MixerConsolePreset.CLUB_SUB,
            includeFilterAutomation = true,
            includeFill = true
        ),
        AiChainPreset(
            id = "chain_dub_space",
            label = "Dub Écho",
            subtitle = "78 BPM + One-Drop + Basse lourde + Stéréo Large",
            stylePrompt = "Fais un groove dub spacieux à 78 BPM avec one-drop et basse lourde",
            mixerPreset = MixerConsolePreset.WIDE_STEREO,
            includeFilterAutomation = true,
            includeFill = false
        ),
        AiChainPreset(
            id = "chain_dnb_liquid",
            label = "DnB Liquid",
            subtitle = "174 BPM + Two-step + Punchy + Filtre & Fill",
            stylePrompt = "Fais un beat drum and bass liquid à 174 BPM avec break two-step",
            mixerPreset = MixerConsolePreset.PUNCHY_DRUMS,
            includeFilterAutomation = true,
            includeFill = true
        ),
        AiChainPreset(
            id = "chain_french_house",
            label = "French House",
            subtitle = "124 BPM + Disco filtré + Pop Moderne + Filtre",
            stylePrompt = "Fais un groove french house à 124 BPM avec kick 4/4 et hats ouverts",
            mixerPreset = MixerConsolePreset.CRISP_POP,
            includeFilterAutomation = true,
            includeFill = true
        ),
        AiChainPreset(
            id = "chain_uk_garage",
            label = "UK Garage 2-Step",
            subtitle = "132 BPM + Swing 2-step + Bande Lo-Fi + Fill",
            stylePrompt = "Fais un beat UK garage 2-step à 132 BPM avec rimshot syncopé",
            mixerPreset = MixerConsolePreset.LOFI_TAPE,
            includeFilterAutomation = false,
            includeFill = true
        ),
        AiChainPreset(
            id = "chain_afro_house",
            label = "Afro House Tribal",
            subtitle = "121 BPM + Percs larges + Basse Massif + Build",
            stylePrompt = "Fais un beat afro house tribal à 121 BPM avec percussions syncopées",
            mixerPreset = MixerConsolePreset.BASS_HEAVY,
            includeFilterAutomation = true,
            includeFill = true
        ),
        AiChainPreset(
            id = "chain_ambient_dub",
            label = "Ambient Dub",
            subtitle = "74 BPM + One-Drop lent + Dub Spatial + Filtre",
            stylePrompt = "Fais un groove ambient dub lent à 74 BPM avec espace profond",
            mixerPreset = MixerConsolePreset.DUB_CAVE,
            includeFilterAutomation = true,
            includeFill = false
        ),
        AiChainPreset(
            id = "chain_phonk_drift",
            label = "Phonk Drift",
            subtitle = "130 BPM + 808 saturée + Bande Lo-Fi + Fill",
            stylePrompt = "Fais un beat phonk drift lourd à 130 BPM avec 808 et rimshot cowbell",
            mixerPreset = MixerConsolePreset.LOFI_TAPE,
            includeFilterAutomation = false,
            includeFill = true
        ),
        AiChainPreset(
            id = "chain_neosoul_rhodes",
            label = "Neo-Soul Swing",
            subtitle = "88 BPM + Accords Maj9 + Chaleureux + Filtre",
            stylePrompt = "Fais un groove neo-soul à 88 BPM avec accords Maj9 chaleureux",
            mixerPreset = MixerConsolePreset.WARM_BUS,
            includeFilterAutomation = true,
            includeFill = false
        )
    )

    fun buildMixerPresetCommand(
        project: PulseForgeProject,
        preset: MixerConsolePreset
    ): PulseCommand {
        val cmds = mutableListOf<PulseCommand>()
        project.channels.forEachIndexed { idx, ch ->
            val lowName = ch.name.lowercase()
            val isKick = lowName.contains("kick") || ch.drumType.name.contains("KICK")
            val isSnare = lowName.contains("snare") || lowName.contains("clap")
            val isHat = lowName.contains("hat") || lowName.contains("rim") || lowName.contains("perc")
            val panSpread = if (idx % 2 == 0) -0.42f else 0.42f

            cmds += UpdateMixerChannelCommand(
                channelId = ch.id,
                transform = { m ->
                    when (preset) {
                        MixerConsolePreset.PUNCHY_DRUMS -> m.copy(
                            gainDb = when {
                                isKick -> 1.5f
                                isSnare -> 0.5f
                                isHat -> -2.5f
                                else -> 0f
                            },
                            eqLowDb = if (isKick) 3.0f else if (isHat) -4.0f else 0f,
                            eqMidDb = if (isSnare) 1.5f else -0.5f,
                            eqHighDb = if (isSnare || isHat) 2.5f else 0f,
                            compEnabled = isKick || isSnare,
                            compThresholdDb = -14f,
                            compRatio = 4.0f
                        )
                        MixerConsolePreset.WARM_BUS -> m.copy(
                            gainDb = if (isHat) -3.0f else 0f,
                            eqLowDb = if (isKick) 2.0f else 1.0f,
                            eqMidDb = 0.5f,
                            eqHighDb = -1.5f,
                            saturation = if (isKick) 0.18f else 0.08f,
                            sendReverb = if (isSnare) 0.24f else if (isHat) 0.14f else 0.04f,
                            compEnabled = isKick,
                            compThresholdDb = -16f,
                            compRatio = 2.5f
                        )
                        MixerConsolePreset.WIDE_STEREO -> m.copy(
                            pan = if (isKick) 0f else if (isHat) panSpread else panSpread * 0.35f,
                            eqHighDb = if (isHat) 3.0f else 0.5f,
                            sendDelay = if (isSnare) 0.18f else if (isHat) 0.12f else 0f,
                            sendReverb = if (isKick) 0f else 0.16f
                        )
                        MixerConsolePreset.CLUB_SUB -> m.copy(
                            gainDb = when {
                                isKick -> 2.5f
                                isSnare -> 1.0f
                                isHat -> -2.0f
                                else -> 0.5f
                            },
                            eqLowDb = if (isKick) 4.5f else if (isHat) -6.0f else 1.5f,
                            eqMidDb = if (isSnare) 1.0f else -1.5f,
                            eqHighDb = if (isHat) 2.0f else 0f,
                            saturation = if (isKick) 0.24f else 0.05f,
                            compEnabled = true,
                            compThresholdDb = -15f,
                            compRatio = 4.5f,
                            sendReverb = if (isSnare) 0.12f else 0f
                        )
                        MixerConsolePreset.VOCAL_CLEAR -> m.copy(
                            gainDb = if (isKick) -1.0f else -0.5f,
                            eqLowDb = if (isHat) -5.0f else 0f,
                            eqMidDb = -2.0f,
                            eqHighDb = 2.0f,
                            pan = if (isKick) 0f else panSpread * 0.25f,
                            sendReverb = if (isSnare) 0.22f else if (isHat) 0.16f else 0.05f,
                            sendDelay = if (isSnare) 0.10f else 0f,
                            compEnabled = false
                        )
                        MixerConsolePreset.LOFI_TAPE -> m.copy(
                            gainDb = if (isHat) -3.5f else 0f,
                            eqLowDb = if (isKick) 2.0f else 0.5f,
                            eqMidDb = 1.0f,
                            eqHighDb = -4.0f,
                            saturation = 0.28f,
                            sendReverb = if (isSnare) 0.22f else 0.10f,
                            compEnabled = isKick,
                            compThresholdDb = -18f,
                            compRatio = 3.0f
                        )
                        MixerConsolePreset.CRISP_POP -> m.copy(
                            gainDb = when {
                                isKick -> 1.0f
                                isSnare -> 0.8f
                                isHat -> -1.5f
                                else -> 0f
                            },
                            eqLowDb = if (isKick) 2.5f else if (isHat) -3.0f else 0f,
                            eqMidDb = if (isSnare) 1.0f else -0.5f,
                            eqHighDb = if (isHat || isSnare) 3.0f else 1.0f,
                            pan = if (isKick) 0f else panSpread * 0.45f,
                            compEnabled = isKick || isSnare,
                            compThresholdDb = -14f,
                            compRatio = 3.5f,
                            sendReverb = if (isSnare) 0.16f else 0.06f
                        )
                        MixerConsolePreset.DUB_CAVE -> m.copy(
                            gainDb = if (isHat) -3.0f else 0.5f,
                            eqLowDb = if (isKick) 3.5f else 1.0f,
                            eqMidDb = -1.0f,
                            eqHighDb = -2.0f,
                            pan = if (isKick) 0f else panSpread * 0.65f,
                            sendDelay = if (isSnare || isHat) 0.42f else 0.10f,
                            sendReverb = if (isKick) 0.08f else 0.36f,
                            saturation = 0.14f
                        )
                        MixerConsolePreset.BASS_HEAVY -> m.copy(
                            gainDb = when {
                                isKick -> 3.0f
                                isSnare -> 0.5f
                                isHat -> -2.5f
                                else -> 1.2f
                            },
                            eqLowDb = if (isKick) 5.5f else if (isHat) -5.0f else 2.5f,
                            eqMidDb = -1.0f,
                            eqHighDb = if (isHat) 1.5f else -0.5f,
                            saturation = if (isKick) 0.28f else 0.10f,
                            compEnabled = true,
                            compThresholdDb = -16f,
                            compRatio = 5.0f
                        )
                        MixerConsolePreset.CLEAN_RESET -> m.copy(
                            gainDb = 0f,
                            pan = 0f,
                            eqLowDb = 0f,
                            eqMidDb = 0f,
                            eqHighDb = 0f,
                            filterEnabled = false,
                            saturation = 0f,
                            sendReverb = 0f,
                            sendDelay = 0f,
                            compEnabled = false,
                            sidechainAmount = 0f
                        )
                    }
                }
            )
        }

        cmds += UpdateMasterFxCommand(
            transform = { fx ->
                when (preset) {
                    MixerConsolePreset.PUNCHY_DRUMS -> fx.copy(reverbMix = 0.16f, delayMix = 0.10f)
                    MixerConsolePreset.WARM_BUS -> fx.copy(reverbMix = 0.26f, delayMix = 0.14f)
                    MixerConsolePreset.WIDE_STEREO -> fx.copy(reverbMix = 0.28f, delayMix = 0.24f)
                    MixerConsolePreset.CLUB_SUB -> fx.copy(reverbMix = 0.12f, delayMix = 0.08f, compEnabled = true, compThresholdDb = -10f, compRatio = 3f)
                    MixerConsolePreset.VOCAL_CLEAR -> fx.copy(reverbMix = 0.22f, delayMix = 0.14f, compEnabled = false)
                    MixerConsolePreset.LOFI_TAPE -> fx.copy(reverbMix = 0.24f, delayMix = 0.16f, compEnabled = true, compThresholdDb = -14f, compRatio = 2.5f)
                    MixerConsolePreset.CRISP_POP -> fx.copy(reverbMix = 0.18f, delayMix = 0.12f, compEnabled = true, compThresholdDb = -11f, compRatio = 3f)
                    MixerConsolePreset.DUB_CAVE -> fx.copy(reverbMix = 0.42f, delayMix = 0.46f, compEnabled = false)
                    MixerConsolePreset.BASS_HEAVY -> fx.copy(reverbMix = 0.10f, delayMix = 0.08f, compEnabled = true, compThresholdDb = -12f, compRatio = 4f)
                    MixerConsolePreset.CLEAN_RESET -> fx.copy(reverbMix = 0f, delayMix = 0f, compEnabled = false)
                }
            }
        )

        return CompositeCommand(cmds, description = "Preset Mixeur : ${preset.label}")
    }

    fun buildAutomationCurveCommand(
        targetParam: String,
        loopTicks: Long,
        preset: AutoCurvePreset
    ): PulseCommand {
        val safeLoop = loopTicks.coerceAtLeast(96L)
        val points = when (preset) {
            AutoCurvePreset.RAMP_UP -> listOf(
                AutomationPoint(0L, 0.08f),
                AutomationPoint(safeLoop, 0.96f)
            )
            AutoCurvePreset.RAMP_DOWN -> listOf(
                AutomationPoint(0L, 0.96f),
                AutomationPoint(safeLoop, 0.08f)
            )
            AutoCurvePreset.SIDECHAIN_4_4 -> {
                val beats = (safeLoop / 96L).toInt().coerceIn(2, 16)
                buildList {
                    for (b in 0 until beats) {
                        val t = b * 96L
                        add(AutomationPoint(t, 0.15f))
                        add(AutomationPoint((t + 48L).coerceAtMost(safeLoop), 0.95f))
                    }
                }
            }
            AutoCurvePreset.SINE_WAVE -> {
                val count = 16
                List(count + 1) { i ->
                    val frac = i.toFloat() / count.toFloat()
                    val value = (0.5f + 0.42f * sin(frac * 2.0 * PI).toFloat()).coerceIn(0.05f, 0.95f)
                    AutomationPoint((frac * safeLoop).toLong(), value)
                }
            }
            AutoCurvePreset.DROP_FILTER -> listOf(
                AutomationPoint(0L, 0.22f),
                AutomationPoint((safeLoop * 0.75f).toLong(), 0.96f),
                AutomationPoint((safeLoop * 0.88f).toLong(), 0.12f),
                AutomationPoint(safeLoop, 0.90f)
            )
            AutoCurvePreset.TRIANGLE_LFO -> listOf(
                AutomationPoint(0L, 0.12f),
                AutomationPoint((safeLoop * 0.25f).toLong(), 0.90f),
                AutomationPoint((safeLoop * 0.50f).toLong(), 0.12f),
                AutomationPoint((safeLoop * 0.75f).toLong(), 0.90f),
                AutomationPoint(safeLoop, 0.12f)
            )
            AutoCurvePreset.STUTTER_GATE -> {
                val slices = (safeLoop / 48L).toInt().coerceIn(4, 32)
                buildList {
                    for (i in 0 until slices) {
                        val t = i * 48L
                        val high = i % 2 == 0
                        add(AutomationPoint(t, if (high) 0.95f else 0.08f))
                        add(AutomationPoint((t + 40L).coerceAtMost(safeLoop), if (high) 0.88f else 0.08f))
                    }
                }
            }
        }
        val lane = AutomationLane(
            targetParam = targetParam,
            enabled = true,
            points = points,
            lfoShape = when (preset) {
                AutoCurvePreset.SINE_WAVE -> AutomationLfoShape.SINE
                AutoCurvePreset.TRIANGLE_LFO -> AutomationLfoShape.TRIANGLE
                else -> AutomationLfoShape.NONE
            }
        )
        return UpsertAutomationLaneCommand(lane)
    }
}
