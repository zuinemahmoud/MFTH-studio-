package com.example.pulseforge.ai

import com.example.pulseforge.audio.AudioTelemetrySnapshot
import com.example.pulseforge.model.PulseForgeProject
import com.example.pulseforge.providers.AiRoutingMode
import com.example.pulseforge.providers.ProviderConfig

enum class SuggestionKind {
    AI_PROMPT,
    LOCAL_COMMAND,
    OPEN_PRESETS,
    ENABLE_STABLE_AUDIO
}

data class ContextualAiSuggestion(
    val id: String,
    val title: String,
    val subtitle: String,
    val badge: String,
    val kind: SuggestionKind,
    val payload: String
)

/**
 * Generates non-intrusive, context-aware next-action suggestions based on current project state,
 * audio telemetry, active tab, and AI routing mode. Works cleanly offline as well as with Mode A / Mode B.
 */
object SmartSuggestionEngine {

    fun buildSuggestions(
        project: PulseForgeProject,
        telemetry: AudioTelemetrySnapshot,
        activeTabId: String,
        routingMode: AiRoutingMode,
        providers: List<ProviderConfig>
    ): List<ContextualAiSuggestion> {
        val out = mutableListOf<ContextualAiSuggestion>()
        val hasLocal = providers.any { it.enabled && it.looksLocal() }
        val hasCloud = providers.any { it.enabled && !it.looksLocal() }
        val aiModeLabel = when (routingMode) {
            AiRoutingMode.LOCAL_FIRST, AiRoutingMode.LOCAL_ONLY ->
                if (hasLocal) "Mode B Local" else "Secours offline"
            AiRoutingMode.CLOUD_FIRST, AiRoutingMode.CLOUD_ONLY ->
                if (hasCloud) "Mode A API" else if (hasLocal) "Bascule Local" else "Secours offline"
        }

        val activeStepList = project.activePattern.channelSteps.values.flatten().filter { it.active }
        val activeSteps = activeStepList.size
        val distinctVelBuckets = activeStepList.map { (it.velocity * 20f).toInt() }.toSet().size
        val totalNotes = project.activePattern.channelNotes.values.sumOf { it.size }

        if ((telemetry.underrunCount > 0 || telemetry.isBluetoothOutput || telemetry.cpuLoadPercent >= 75f) && !telemetry.stableBufferMode) {
            val isCpuOnly = telemetry.cpuLoadPercent >= 75f && telemetry.underrunCount == 0 && !telemetry.isBluetoothOutput
            out += ContextualAiSuggestion(
                id = if (isCpuOnly) "sug_cpu_stable" else "sug_audio_stable",
                title = if (isCpuOnly) "Charge CPU élevée (${telemetry.cpuLoadPercent.toInt()}%)" else "Stabiliser l'audio Bluetooth / tampons",
                subtitle = if (isCpuOnly) {
                    "Activez le mode Stable pour éviter les décrochages pendant la lecture."
                } else {
                    "Active le mode Stable pour supprimer les craquements et coupures."
                },
                badge = "Audio · 1 tap",
                kind = SuggestionKind.ENABLE_STABLE_AUDIO,
                payload = "stable"
            )
        }

        if (activeSteps < 4) {
            out += ContextualAiSuggestion(
                id = "sug_starter_groove",
                title = "Poser un groove Raï ou Trap instantané",
                subtitle = "Le pattern est presque vide ($activeSteps pas). Lancez une base rythmique.",
                badge = aiModeLabel,
                kind = SuggestionKind.AI_PROMPT,
                payload = "ai_rai"
            )
        }

        if (activeTabId == "score" && totalNotes == 0) {
            out += ContextualAiSuggestion(
                id = "sug_melody_bass",
                title = "Générer basse + mélodie sur la partition",
                subtitle = "Aucune note sur le pattern actif : ouvrez « Modèles » ou lancez l'IA (${project.bpm.toInt()} BPM).",
                badge = aiModeLabel,
                kind = SuggestionKind.AI_PROMPT,
                payload = "ai_bass"
            )
        }

        if (activeTabId == "live" && activeSteps >= 4) {
            out += ContextualAiSuggestion(
                id = "sug_live_drop_cut",
                title = "Préparer une coupure avant drop",
                subtitle = "Nettoie le dernier temps en un tap pour créer un impact live (annulable via Undo).",
                badge = "Action locale · Live",
                kind = SuggestionKind.LOCAL_COMMAND,
                payload = "drop_cut"
            )
        }

        if ((activeTabId == "mixer" || activeTabId == "mastering") && !project.masterFx.compEnabled) {
            out += ContextualAiSuggestion(
                id = "sug_mix_comp",
                title = "Optimiser le Mix & Master ($aiModeLabel)",
                subtitle = "Active la compression bus et équilibre les volumes pour éviter la saturation.",
                badge = aiModeLabel,
                kind = SuggestionKind.AI_PROMPT,
                payload = "ai_master_polish"
            )
        }

        if (activeSteps >= 8 && distinctVelBuckets <= 1) {
            out += ContextualAiSuggestion(
                id = "sug_humanize_flat",
                title = "Dynamiser les vélocités plates",
                subtitle = "Tous les pas actifs ont la même force : humanisez le groove en local.",
                badge = "Action locale · Undo",
                kind = SuggestionKind.LOCAL_COMMAND,
                payload = "humanize"
            )
        }

        if (activeTabId == "auto" && project.automations.isEmpty()) {
            out += ContextualAiSuggestion(
                id = "sug_auto_tab_build",
                title = "Générer des courbes d'automation filtre",
                subtitle = "Créez un mouvement Build-Up expressif sur la mesure en un seul Undo.",
                badge = aiModeLabel,
                kind = SuggestionKind.AI_PROMPT,
                payload = "ai_auto"
            )
        } else if (project.automations.isEmpty() && activeSteps >= 4 && activeTabId != "live") {
            out += ContextualAiSuggestion(
                id = "sug_auto_build",
                title = "Ajouter un mouvement filtre / Build-Up",
                subtitle = "Aucune automation active : dynamisez la boucle en un seul Undo.",
                badge = aiModeLabel,
                kind = SuggestionKind.AI_PROMPT,
                payload = "ai_auto"
            )
        }

        if ((activeTabId == "rack" || activeTabId == "mixer") && project.swing <= 0.09f) {
            out += ContextualAiSuggestion(
                id = "sug_open_presets",
                title = "Explorer la bibliothèque de presets",
                subtitle = "Chargez UK Garage, Phonk, Neo-Soul, Dub ou DnB en un tap.",
                badge = "Bibliothèque · Undo",
                kind = SuggestionKind.OPEN_PRESETS,
                payload = "presets"
            )
        }

        if (project.songArrangement.isEmpty() && project.patterns.size >= 2) {
            out += ContextualAiSuggestion(
                id = "sug_song_arrange",
                title = "Structurer vos ${project.patterns.size} patterns en Morceau",
                subtitle = "Enchaînez Couplet et Refrain dans la piste d'arrangement ou via l'IA.",
                badge = aiModeLabel,
                kind = SuggestionKind.AI_PROMPT,
                payload = "ai_arrange"
            )
        }

        val hasEmptySynth = project.channels.any {
            it.kind == com.example.pulseforge.model.ChannelKind.POLY_SYNTH &&
                project.activePattern.channelNotes[it.id].isNullOrEmpty()
        }
        if (hasEmptySynth && activeTabId != "score") {
            out += ContextualAiSuggestion(
                id = "sug_fill_synth",
                title = "Composer sur votre piste synthé (${project.key.scale})",
                subtitle = "Une piste polyphonique n'a pas encore de notes sur ce pattern.",
                badge = aiModeLabel,
                kind = SuggestionKind.AI_PROMPT,
                payload = "ai_melody"
            )
        }

        val mutedCount = project.channels.count { it.muted }
        if (mutedCount >= 3 && activeTabId != "live") {
            out += ContextualAiSuggestion(
                id = "sug_many_muted",
                title = "$mutedCount pistes sont muettes",
                subtitle = "Rééquilibrez le mix automatiquement ou réactivez vos pistes.",
                badge = aiModeLabel,
                kind = SuggestionKind.AI_PROMPT,
                payload = "ai_automix"
            )
        }

        if (out.isEmpty()) {
            out += ContextualAiSuggestion(
                id = "sug_rephrase",
                title = "Tester une variante rythmique ou un preset",
                subtitle = "Reformulez le groove courant avec l'IA ou chargez un preset de bibliothèque.",
                badge = aiModeLabel,
                kind = SuggestionKind.AI_PROMPT,
                payload = "ai_rephrase_groove"
            )
        }

        return out.take(3)
    }
}
