package com.example.pulseforge.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Piano
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.ViewTimeline
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.pulseforge.audio.AiChainPreset
import com.example.pulseforge.audio.AutoCurvePreset
import com.example.pulseforge.audio.MixerConsolePreset
import com.example.pulseforge.audio.StudioPresets
import com.example.pulseforge.model.ChannelData
import com.example.pulseforge.model.StepData

internal enum class PulseTab(val label: String, val icon: ImageVector, val tag: String) {
    RACK("Rack", Icons.Filled.GridView, "tab_rack"),
    ARRANGER("Arrangeur", Icons.Filled.ViewTimeline, "tab_arranger"),
    SYNTH("Synthé", Icons.Filled.Piano, "tab_synth"),
    MIXER("Mixeur", Icons.Filled.Tune, "tab_mixer"),
    SAMPLES("Samples", Icons.Filled.AudioFile, "tab_samples"),
    AUTO("Auto", Icons.Filled.Timeline, "tab_auto"),
    LIVE("Live", Icons.Filled.Bolt, "tab_live"),
    SCORE("Partition", Icons.Filled.MusicNote, "tab_score"),
    MASTERING("Mastering", Icons.Filled.GraphicEq, "tab_mastering"),
    AI("IA", Icons.Filled.AutoAwesome, "tab_ai"),
    PROVIDERS("Fournisseurs", Icons.Filled.Hub, "tab_providers");

    val id: String
        get() = when (this) {
            RACK -> "rack"
            ARRANGER -> "arranger"
            SYNTH -> "synth"
            MIXER -> "mixer"
            SAMPLES -> "samples"
            AUTO -> "auto"
            LIVE -> "live"
            SCORE -> "score"
            MASTERING -> "mastering"
            AI -> "ai"
            PROVIDERS -> "providers"
        }

    companion object {
        fun fromId(tabId: String): PulseTab = when (tabId) {
            "rack" -> RACK
            "arranger" -> ARRANGER
            "synth" -> SYNTH
            "mixer" -> MIXER
            "samples" -> SAMPLES
            "auto" -> AUTO
            "live" -> LIVE
            "score" -> SCORE
            "mastering" -> MASTERING
            "ai" -> AI
            "providers" -> PROVIDERS
            else -> RACK
        }
    }
}

internal data class StepEditTarget(
    val channel: ChannelData,
    val stepIndex: Int,
    val stepData: StepData
)

internal fun buildContextualActionsForTab(
    tab: PulseTab,
    onTriggerQuickActionId: (String) -> Unit,
    onApplyMixerPreset: (MixerConsolePreset) -> Unit,
    onApplyAutoPreset: (AutoCurvePreset) -> Unit,
    onRunChainPreset: (AiChainPreset) -> Unit,
    onNavigateTab: (PulseTab) -> Unit,
    onPanicAudio: () -> Unit,
    onToggleStutter: () -> Unit,
    onOpenMidi: () -> Unit,
    onOpenExport: () -> Unit,
    onOpenDiagnostic: () -> Unit,
    onOpenHelp: () -> Unit
): List<ContextualActionItem> = when (tab) {
    PulseTab.RACK -> listOf(
        ContextualActionItem("rack_humanize", "Humaniser le groove", "Micro-variations naturelles de vélocité") {
            onTriggerQuickActionId("humanize")
        },
        ContextualActionItem("rack_fill", "Ajouter un fill", "Relance rythmique en fin de mesure", accentSecondary = true) {
            onTriggerQuickActionId("fill_local")
        },
        ContextualActionItem("rack_drop_cut", "Coupure avant drop", "Nettoie le dernier temps pour créer l'impact") {
            onTriggerQuickActionId("drop_cut")
        },
        ContextualActionItem("rack_reverse", "Inverser le pattern", "Symétrie rythmique instantanée") {
            onTriggerQuickActionId("reverse")
        },
        ContextualActionItem("rack_rand_vel", "Vélocités aléatoires", "Dynamique vivante sur tous les pas", accentSecondary = true) {
            onTriggerQuickActionId("rand_vel")
        },
        ContextualActionItem("rack_groove_boost", "Swing +6 %", "Accentue le rebond rythmique (plafond 55 %)") {
            onTriggerQuickActionId("groove_boost")
        },
        ContextualActionItem("rack_clear_hats", "Couper charlestons", "Désactive instantanément Closed/Open Hat (1 Undo)") {
            onTriggerQuickActionId("clear_hats")
        },
        ContextualActionItem("rack_to_synth", "Ouvrir le Synthé", "Sculpter oscillateurs, ADSR, filtre & batterie", accentSecondary = true) {
            onNavigateTab(PulseTab.SYNTH)
        },
        ContextualActionItem("rack_to_score", "Ouvrir la Partition", "Éditer les notes et accords du pattern actif") {
            onNavigateTab(PulseTab.SCORE)
        }
    )

    PulseTab.ARRANGER -> listOf(
        ContextualActionItem("arr_to_rack", "Ouvrir le Rack", "Éditer les patterns de batterie liés") {
            onNavigateTab(PulseTab.RACK)
        },
        ContextualActionItem("arr_to_synth", "Ouvrir le Synthé", "Façonner les sons de basse et synthé", accentSecondary = true) {
            onNavigateTab(PulseTab.SYNTH)
        },
        ContextualActionItem("arr_to_score", "Ouvrir la Partition", "Éditer les clips MIDI et mélodies") {
            onNavigateTab(PulseTab.SCORE)
        },
        ContextualActionItem("arr_to_samples", "Ouvrir Samples", "Gérer les prises audio et boucles importées") {
            onNavigateTab(PulseTab.SAMPLES)
        },
        ContextualActionItem("arr_export", "Exporter le morceau", "Rendu audio ou MIDI depuis le moteur natif", accentSecondary = true) {
            onOpenExport()
        }
    )

    PulseTab.SYNTH -> listOf(
        ContextualActionItem("synth_ai_sound", "Concevoir un son IA", "Génère un preset synthé lead brillant", accentSecondary = true) {
            onTriggerQuickActionId("ai_sound")
        },
        ContextualActionItem("synth_to_rack", "Retour au Rack", "Programmer les pas et écouter le groove") {
            onNavigateTab(PulseTab.RACK)
        },
        ContextualActionItem("synth_to_score", "Ouvrir la Partition", "Composer la mélodie du synthé actif") {
            onNavigateTab(PulseTab.SCORE)
        },
        ContextualActionItem("synth_to_mixer", "Régler dans Mixeur", "Dosage EQ, compression et effets d'envoi") {
            onNavigateTab(PulseTab.MIXER)
        }
    )

    PulseTab.MIXER -> MixerConsolePreset.entries.mapIndexed { idx, preset ->
        ContextualActionItem(
            id = "mixer_${preset.id}",
            label = preset.label,
            subtitle = preset.description,
            accentSecondary = idx % 2 == 1,
            onExecute = { onApplyMixerPreset(preset) }
        )
    }

    PulseTab.SAMPLES -> listOf(
        ContextualActionItem("samples_ai_sound", "Concevoir un son IA", "Génère un preset synthé lead brillant", accentSecondary = true) {
            onTriggerQuickActionId("ai_sound")
        },
        ContextualActionItem("samples_to_rack", "Retour au Rack", "Programmer les samples dans le séquenceur") {
            onNavigateTab(PulseTab.RACK)
        },
        ContextualActionItem("samples_to_score", "Éditer dans Partition", "Composer une ligne mélodique sur le pattern actif") {
            onNavigateTab(PulseTab.SCORE)
        },
        ContextualActionItem("samples_to_mixer", "Régler dans Mixeur", "Ajuster gains, EQ et départs FX des tranches") {
            onNavigateTab(PulseTab.MIXER)
        },
        ContextualActionItem("samples_export", "Exporter audio / projet", "WAV, MIDI ou archive complète") {
            onOpenExport()
        }
    )

    PulseTab.AUTO -> AutoCurvePreset.entries.mapIndexed { idx, preset ->
        ContextualActionItem(
            id = "auto_${preset.id}",
            label = "${preset.label} (Filtre Master)",
            subtitle = preset.description,
            accentSecondary = idx % 2 == 1,
            onExecute = { onApplyAutoPreset(preset) }
        )
    }

    PulseTab.LIVE -> listOf(
        ContextualActionItem("live_panic", "Panic audio", "Coupe immédiatement toutes les voix actives", accentSecondary = true) {
            onPanicAudio()
        },
        ContextualActionItem("live_stutter", "Activer / couper Stutter", "Bascule la répétition rythmique live") {
            onToggleStutter()
        },
        ContextualActionItem("live_midi", "Contrôleur MIDI", "Connecter un clavier ou pad USB/Bluetooth") {
            onOpenMidi()
        },
        ContextualActionItem("live_diag", "Diagnostic audio & 5 min", "Ouvrir la télémétrie temps réel") {
            onOpenDiagnostic()
        }
    )

    PulseTab.SCORE -> listOf(
        ContextualActionItem("score_up1", "Transposer +1 demi-ton", "Monte toutes les notes du pattern") {
            onTriggerQuickActionId("trans_up")
        },
        ContextualActionItem("score_down1", "Transposer -1 demi-ton", "Descend toutes les notes du pattern") {
            onTriggerQuickActionId("trans_down")
        },
        ContextualActionItem("score_oct_up", "Transposer +1 octave", "Éclaircit la ligne mélodique", accentSecondary = true) {
            onTriggerQuickActionId("oct_up")
        },
        ContextualActionItem("score_oct_down", "Transposer -1 octave", "Épaissit dans le grave") {
            onTriggerQuickActionId("oct_down")
        },
        ContextualActionItem("score_quantize", "Quantifier sur la grille", "Aligne proprement les débuts de notes") {
            onTriggerQuickActionId("quantize")
        },
        ContextualActionItem("score_strum", "Effet Strum", "Décale légèrement les accords façon guitare", accentSecondary = true) {
            onTriggerQuickActionId("strum")
        },
        ContextualActionItem("score_to_synth", "Régler le Synthé", "Modifier oscillateurs, filtre SVF et ADSR", accentSecondary = true) {
            onNavigateTab(PulseTab.SYNTH)
        },
        ContextualActionItem("score_to_mixer", "Mixeur du synthé", "Dosage EQ, réverb et délai des pistes mélodiques") {
            onNavigateTab(PulseTab.MIXER)
        }
    )

    PulseTab.MASTERING -> listOf(
        ContextualActionItem("mast_mixer", "Ouvrir le Mixeur", "Ajuster gains, EQ et bus d'envoi") {
            onNavigateTab(PulseTab.MIXER)
        },
        ContextualActionItem("mast_score", "Ajuster la Partition", "Revoir les notes ou le tempo avant le master") {
            onNavigateTab(PulseTab.SCORE)
        },
        ContextualActionItem("mast_export", "Exporter le master", "Générer le fichier WAV ou MIDI", accentSecondary = true) {
            onOpenExport()
        },
        ContextualActionItem("mast_diag", "Diagnostic & test 5 min", "Vérifier charge CPU et 0 décrochage") {
            onOpenDiagnostic()
        }
    )

    PulseTab.AI -> StudioPresets.aiChainPresets.mapIndexed { idx, chain ->
        ContextualActionItem(
            id = "ai_ctx_${chain.id}",
            label = "Chaîne · ${chain.label}",
            subtitle = chain.subtitle,
            accentSecondary = idx % 2 == 1,
            onExecute = { onRunChainPreset(chain) }
        )
    }

    PulseTab.PROVIDERS -> listOf(
        ContextualActionItem("prov_help", "Aide rapide", "Guide d'utilisation des fournisseurs IA") {
            onOpenHelp()
        },
        ContextualActionItem("prov_ai", "Ouvrir l'Assistant IA", "Tester une chaîne ou un prompt musical", accentSecondary = true) {
            onNavigateTab(PulseTab.AI)
        }
    )
}
