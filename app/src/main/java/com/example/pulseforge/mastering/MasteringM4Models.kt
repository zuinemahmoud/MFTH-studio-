package com.example.pulseforge.mastering

import kotlinx.serialization.Serializable

@Serializable
enum class MasteringAiActionType {
    SELECT_STYLE,
    SET_INTENSITY,
    SELECT_TARGET,
    SET_EQ_BAND,
    SET_TILT,
    SET_WIDTH,
    SET_MONO_SUB,
    SET_COMPRESSOR,
    SET_MULTIBAND,
    SET_TRANSIENT,
    SET_SOFT_CLIP,
    SET_LIMITER_CEILING,
    TOGGLE_CLEANUP,
    LEARN_NOISE,
    TOGGLE_ENRICHMENT,
    APPLY_MATCH_EQ,
    MIX_RETURN
}

@Serializable
data class MasteringAiAction(
    val type: MasteringAiActionType,
    val param: String = "",
    val value: Double = 0.0,
    val enabled: Boolean = true,
    val reason: String = ""
)

@Serializable
data class MixReturnSuggestion(
    val id: String,
    val channelId: String,
    val channelName: String,
    val issueTitle: String,
    val reasonWithNumbers: String,
    val gainDeltaDb: Float = 0f,
    val eqLowDeltaDb: Float = 0f,
    val eqMidDeltaDb: Float = 0f,
    val eqHighDeltaDb: Float = 0f,
    val enableComp: Boolean = false,
    val enableSidechainFromKick: Boolean = false
)

enum class GuardrailSeverity { WARNING, CRITICAL }

@Serializable
data class MasteringGuardrailAlert(
    val code: String,
    val title: String,
    val message: String,
    val isCritical: Boolean = false
)

@Serializable
data class MasteringAiIterationLog(
    val iteration: Int,
    val integratedLufs: Double,
    val truePeakDbTp: Double,
    val plrDb: Double,
    val maxLimiterGrDb: Double,
    val appliedGainDeltaDb: Double,
    val note: String
)

data class MasteringAiProposal(
    val id: String,
    val sourceLabel: String,
    val summary: String,
    val explanations: List<String>,
    val proposedChain: MasteringChain,
    val proposedCleanup: CleanupSettings,
    val proposedEnrichment: EnrichmentSettings,
    val proposedTarget: MasteringTarget?,
    val mixReturns: List<MixReturnSuggestion>,
    val guardrails: List<MasteringGuardrailAlert>,
    val iterations: List<MasteringAiIterationLog>,
    val computedExactGainDb: Double,
    val beforeLufs: Double,
    val afterLufs: Double,
    val beforeTruePeakDbTp: Double,
    val afterTruePeakDbTp: Double,
    val afterPlrDb: Double,
    val afterMaxGrDb: Double,
    val rejectedActionsCount: Int = 0
)

data class MasteringAiMessage(
    val id: String,
    val fromUser: Boolean,
    val text: String,
    val sourceBadge: String = "",
    val timestampMs: Long = System.currentTimeMillis()
)

enum class MasteringQuickActionKind {
    AI_PROMPT,
    OPEN_PLATFORMS,
    OPEN_MIX_RETURN,
    OPEN_EXPORT,
    OPEN_TAGS_IDENTIFY,
    OPEN_TAGS_CLEAN
}

data class MasteringQuickAction(
    val id: String,
    val label: String,
    val prompt: String = "",
    val kind: MasteringQuickActionKind = MasteringQuickActionKind.AI_PROMPT,
    val accentKey: String = "cyan"
)

object MasteringQuickActionsCatalog {
    val all: List<MasteringQuickAction> = listOf(
        MasteringQuickAction("auto", "Master auto", "Fais un master équilibré adapté à la cible actuelle sans écraser la dynamique.", accentKey = "cyan"),
        MasteringQuickAction("spotify", "Spotify", "Prépare ce master pour Spotify (-14 LUFS, true peak respecté).", accentKey = "mint"),
        MasteringQuickAction("apple", "Apple Music", "Prépare ce master pour Apple Music (-16 LUFS, -1 dBTP).", accentKey = "mint"),
        MasteringQuickAction("youtube", "YouTube", "Prépare ce master pour YouTube (-14 LUFS, -1 dBTP).", accentKey = "mint"),
        MasteringQuickAction("club", "Club", "Style club puissant avec grave ferme et punch.", accentKey = "amber"),
        MasteringQuickAction("ebu", "Radio EBU", "Conforme EBU R128 (-23 LUFS, -1 dBTP).", accentKey = "mint"),
        MasteringQuickAction("louder", "Plus fort", "Plus puissant sans écraser ni dépasser le true peak.", accentKey = "amber"),
        MasteringQuickAction("punch", "Plus de punch", "Ajoute du punch et des transitoires propres sans pomper.", accentKey = "amber"),
        MasteringQuickAction("brighter", "Plus clair", "Éclaircis le haut et ajoute de l'air sans dureté.", accentKey = "cyan"),
        MasteringQuickAction("warmer", "Plus chaud", "Ajoute de la chaleur analogique bande et du bas-médium doux.", accentKey = "amber"),
        MasteringQuickAction("wider", "Plus large", "Élargis la stéréo tout en gardant les graves en mono.", accentKey = "cyan"),
        MasteringQuickAction("clean", "Nettoyer", "Nettoie l'offset DC, le grondement subsonique et les résonances.", accentKey = "cyan"),
        MasteringQuickAction("denoise", "Retirer le souffle", "Apprends le profil de bruit et réduis le souffle.", accentKey = "coral"),
        MasteringQuickAction("dehum", "Retirer 50 Hz", "Supprime le ronflement 50 Hz et ses harmoniques.", accentKey = "coral"),
        MasteringQuickAction("deesser", "De-esser", "Réduis la sibilance entre 5 et 9 kHz.", accentKey = "coral"),
        MasteringQuickAction("clean_bass", "Basse propre", "Nettoie la boue 200-500 Hz et passe le sub en mono.", accentKey = "cyan"),
        MasteringQuickAction("like_ref", "Comme la réf.", "Aligne la couleur tonale sur ma référence importée (±6 dB).", accentKey = "amber"),
        MasteringQuickAction("platforms", "Vérif. plateformes", kind = MasteringQuickActionKind.OPEN_PLATFORMS, accentKey = "mint"),
        MasteringQuickAction("fix_mix", "Corriger le mix", kind = MasteringQuickActionKind.OPEN_MIX_RETURN, accentKey = "amber"),
        MasteringQuickAction("identify", "Identifier morceau", kind = MasteringQuickActionKind.OPEN_TAGS_IDENTIFY, accentKey = "cyan"),
        MasteringQuickAction("clean_tags", "Nettoyer tags", kind = MasteringQuickActionKind.OPEN_TAGS_CLEAN, accentKey = "coral"),
        MasteringQuickAction("export_pack", "Exporter le pack", kind = MasteringQuickActionKind.OPEN_EXPORT, accentKey = "mint")
    )
}
