package com.example.pulseforge.ai

import com.example.pulseforge.audio.MixerConsolePreset
import com.example.pulseforge.audio.StudioPresets
import com.example.pulseforge.commands.AddDrumFillCommand
import com.example.pulseforge.commands.DropCutCommand
import com.example.pulseforge.commands.HalfDoubleTempoCommand
import com.example.pulseforge.commands.HumanizePatternCommand
import com.example.pulseforge.commands.PulseCommand
import com.example.pulseforge.commands.QuantizeNotesCommand
import com.example.pulseforge.commands.RandomizeVelocitiesCommand
import com.example.pulseforge.commands.ReversePatternCommand
import com.example.pulseforge.commands.SetChannelStepsCommand
import com.example.pulseforge.commands.SetSwingCommand
import com.example.pulseforge.commands.StrumNotesCommand
import com.example.pulseforge.commands.TransposeNotesCommand
import com.example.pulseforge.commands.CompositeCommand
import com.example.pulseforge.model.PulseForgeProject
import com.example.pulseforge.model.StepData

data class AiChatMessage(
    val id: String,
    val fromUser: Boolean,
    val text: String,
    val timestampMs: Long = System.currentTimeMillis(),
    val sourceBadge: String? = null
)

enum class QuickActionKind {
    LOCAL,
    AI
}

data class QuickActionDef(
    val id: String,
    val label: String,
    val kind: QuickActionKind,
    val aiPrompt: String = "",
    val buildLocalCommand: ((PulseForgeProject) -> PulseCommand)? = null
)

object QuickActionsRegistry {
    private fun resolveMelodicChannelId(project: PulseForgeProject): String {
        return project.channels.firstOrNull { it.kind.name == "POLY_SYNTH" }?.id
            ?: project.channels.firstOrNull()?.id
            ?: "bass"
    }

    val allActions: List<QuickActionDef> = listOf(
        // Instant local actions
        QuickActionDef("humanize", "Humaniser", QuickActionKind.LOCAL, buildLocalCommand = {
            HumanizePatternCommand(it.activePatternId, seed = System.currentTimeMillis().toInt())
        }),
        QuickActionDef("quantize", "Quantifier", QuickActionKind.LOCAL, buildLocalCommand = {
            QuantizeNotesCommand(it.activePatternId, resolveMelodicChannelId(it), 24L)
        }),
        QuickActionDef("trans_up", "+1 dt", QuickActionKind.LOCAL, buildLocalCommand = {
            TransposeNotesCommand(it.activePatternId, resolveMelodicChannelId(it), 1)
        }),
        QuickActionDef("trans_down", "-1 dt", QuickActionKind.LOCAL, buildLocalCommand = {
            TransposeNotesCommand(it.activePatternId, resolveMelodicChannelId(it), -1)
        }),
        QuickActionDef("oct_up", "+1 oct", QuickActionKind.LOCAL, buildLocalCommand = {
            TransposeNotesCommand(it.activePatternId, resolveMelodicChannelId(it), 12)
        }),
        QuickActionDef("oct_down", "-1 oct", QuickActionKind.LOCAL, buildLocalCommand = {
            TransposeNotesCommand(it.activePatternId, resolveMelodicChannelId(it), -12)
        }),
        QuickActionDef("double_bpm", "×2 BPM", QuickActionKind.LOCAL, buildLocalCommand = {
            HalfDoubleTempoCommand(2f)
        }),
        QuickActionDef("half_bpm", "÷2 BPM", QuickActionKind.LOCAL, buildLocalCommand = {
            HalfDoubleTempoCommand(0.5f)
        }),
        QuickActionDef("reverse", "Inverser", QuickActionKind.LOCAL, buildLocalCommand = {
            ReversePatternCommand(it.activePatternId)
        }),
        QuickActionDef("strum", "Strum", QuickActionKind.LOCAL, buildLocalCommand = {
            StrumNotesCommand(it.activePatternId)
        }),
        QuickActionDef("rand_vel", "Vél. aléat.", QuickActionKind.LOCAL, buildLocalCommand = {
            RandomizeVelocitiesCommand(it.activePatternId)
        }),
        QuickActionDef("fill_local", "Fill", QuickActionKind.LOCAL, buildLocalCommand = {
            AddDrumFillCommand(it.activePatternId)
        }),
        QuickActionDef("drop_cut", "Coupure", QuickActionKind.LOCAL, buildLocalCommand = {
            DropCutCommand(it.activePatternId)
        }),
        QuickActionDef("boost_punch", "Punch +", QuickActionKind.LOCAL, buildLocalCommand = {
            StudioPresets.buildMixerPresetCommand(it, MixerConsolePreset.PUNCHY_DRUMS)
        }),
        QuickActionDef("clear_hats", "Hats OFF", QuickActionKind.LOCAL, buildLocalCommand = { proj ->
            val pid = proj.activePatternId
            val pat = proj.activePattern
            val count = pat.stepCount.coerceAtLeast(16)
            val emptySteps = List(count) { StepData(active = false, velocity = 0.7f, probability = 1f) }
            val hatIds = listOf("chat", "ohat").filter { id -> proj.channels.any { it.id == id } }
            val cmds = hatIds.map { id -> SetChannelStepsCommand(pid, id, emptySteps) }
            if (cmds.isEmpty()) SetSwingCommand(proj.swing) else CompositeCommand(cmds, description = "Couper charlestons")
        }),
        QuickActionDef("groove_boost", "Swing +", QuickActionKind.LOCAL, buildLocalCommand = { proj ->
            val nextSwing = (proj.swing + 0.06f).coerceIn(0f, 0.55f)
            SetSwingCommand(nextSwing)
        }),
        QuickActionDef("reset_mix", "Mix Neutre", QuickActionKind.LOCAL, buildLocalCommand = {
            StudioPresets.buildMixerPresetCommand(it, MixerConsolePreset.CLEAN_RESET)
        }),

        // AI prompt quick actions
        QuickActionDef("ai_trap", "IA Trap", QuickActionKind.AI, "Fais un beat trap percutant à 140 BPM avec charlestons rapides et basse 808"),
        QuickActionDef("ai_drill", "IA Drill", QuickActionKind.AI, "Fais un beat drill sombre à 142 BPM avec contretemps snare et glides"),
        QuickActionDef("ai_house", "IA House", QuickActionKind.AI, "Fais un beat house énergique 4/4 à 124 BPM avec clap et charleston ouvert"),
        QuickActionDef("ai_afro", "IA Afrobeat", QuickActionKind.AI, "Fais un groove afrobeat dansant à 108 BPM avec rimshot syncopé"),
        QuickActionDef("ai_amapiano", "IA Amapiano", QuickActionKind.AI, "Fais un groove amapiano profond à 113 BPM avec swing chaleureux"),
        QuickActionDef("ai_rai", "IA Raï", QuickActionKind.AI, "Fais un beat raï à 100 BPM avec une basse qui répond en gamme Hijaz"),
        QuickActionDef("ai_gnawa", "IA Gnawa", QuickActionKind.AI, "Fais un groove gnawa / chaâbi hypnotique à 116 BPM avec clap ternaire et basse profonde"),
        QuickActionDef("ai_reggaeton", "IA Reggaeton", QuickActionKind.AI, "Fais un dembow reggaeton à 96 BPM avec snare syncopé et basse ronde"),
        QuickActionDef("ai_techno", "IA Techno", QuickActionKind.AI, "Fais un beat techno sombre 4/4 à 132 BPM avec rumble kick et charleston incisif"),
        QuickActionDef("ai_boombap", "IA Boom Bap", QuickActionKind.AI, "Fais un beat boom bap old-school à 90 BPM avec gros swing et snare claquante"),
        QuickActionDef("ai_synthwave", "IA Synthwave", QuickActionKind.AI, "Fais un beat synthwave rétro 80s à 118 BPM avec clap large et ligne de basse pulse"),
        QuickActionDef("ai_lofi", "IA Lo-Fi", QuickActionKind.AI, "Fais un beat lo-fi détendu à 82 BPM avec fort swing et vélocités douces"),
        QuickActionDef("ai_dub", "IA Dub", QuickActionKind.AI, "Fais un groove dub spacieux à 78 BPM avec one-drop, delay écho et basse lourde"),
        QuickActionDef("ai_funk", "IA Funk", QuickActionKind.AI, "Fais un groove funk syncopé à 110 BPM avec ghost notes, clap et basse bondissante"),
        QuickActionDef("ai_dnb", "IA DnB", QuickActionKind.AI, "Fais un beat drum and bass liquid à 174 BPM avec break two-step et basse profonde"),
        QuickActionDef("ai_bass", "IA Basse", QuickActionKind.AI, "Ajoute une ligne de basse groovy qui suit les accords du morceau"),
        QuickActionDef("ai_melody", "IA Mélodie", QuickActionKind.AI, "Crée une mélodie accrocheuse sur le pattern actif"),
        QuickActionDef("ai_chords", "IA Accords", QuickActionKind.AI, "Ajoute une progression d'accords expressive"),
        QuickActionDef("ai_variation", "IA Variation", QuickActionKind.AI, "Propose une variation rythmique subtile sans changer le tempo"),
        QuickActionDef("ai_rephrase_groove", "IA Reformuler", QuickActionKind.AI, "Reformule le groove actuel avec une autre syncope tout en gardant le tempo et la tonalité"),
        QuickActionDef("ai_bridge", "IA Pont", QuickActionKind.AI, "Crée un pont / break contrasté avec automation filtre progressive pour relancer le morceau"),
        QuickActionDef("ai_fill", "IA Fill", QuickActionKind.AI, "Ajoute un fill dynamique de fin de mesure"),
        QuickActionDef("ai_drop", "IA Drop", QuickActionKind.AI, "Crée un build-up + coupure avant drop avec automation filtre"),
        QuickActionDef("ai_arrange", "IA Arranger", QuickActionKind.AI, "Arrange une structure couplet/refrain en plaçant les clips sur la playlist"),
        QuickActionDef("ai_automix", "IA Auto-Mix", QuickActionKind.AI, "Équilibre les volumes et panoramiques des canaux batterie selon les crêtes"),
        QuickActionDef("ai_master_polish", "IA Master", QuickActionKind.AI, "Optimise la réserve dynamique (headroom), l'EQ et la compression du mix avant export"),
        QuickActionDef("ai_auto", "IA Automations", QuickActionKind.AI, "Ajoute des courbes d'automation expressives de filtre sur la mesure"),
        QuickActionDef("ai_hat_roll", "IA Rolls Hats", QuickActionKind.AI, "Ajoute des roulements rapides de charlestons et ghost notes subtiles"),
        QuickActionDef("ai_clean_groove", "IA Groove Épuré", QuickActionKind.AI, "Simplifie la batterie pour un groove minimaliste et percutant"),
        QuickActionDef("ai_sound", "IA Son", QuickActionKind.AI, "Conçois un patch synthé lead cyber brillant et punchy via set_synth_preset"),
        QuickActionDef("ai_ukgarage", "IA UK Garage", QuickActionKind.AI, "Fais un beat UK garage 2-step à 132 BPM avec rimshot syncopé et orgue"),
        QuickActionDef("ai_phonk", "IA Phonk", QuickActionKind.AI, "Fais un beat phonk drift à 130 BPM avec 808 lourde et cowbell rimshot"),
        QuickActionDef("ai_neosoul", "IA Neo-Soul", QuickActionKind.AI, "Fais un groove neo-soul à 88 BPM avec swing Dilla et accords Maj9")
    )

    val defaultPinnedOrder: List<String> = listOf(
        "humanize", "fill_local", "drop_cut", "boost_punch", "groove_boost", "clear_hats",
        "ai_rai", "ai_trap", "ai_dub", "ai_dnb", "ai_master_polish", "ai_rephrase_groove"
    )

    val defaultPinnedIds: Set<String> = defaultPinnedOrder.toSet()
}
