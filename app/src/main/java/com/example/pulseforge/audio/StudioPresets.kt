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
    DROP_FILTER("drop_filter", "Build + Drop", "Ouverture progressive puis coupure")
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
        }
        val lane = AutomationLane(
            targetParam = targetParam,
            enabled = true,
            points = points,
            lfoShape = if (preset == AutoCurvePreset.SINE_WAVE) AutomationLfoShape.SINE else AutomationLfoShape.NONE
        )
        return UpsertAutomationLaneCommand(lane)
    }
}
