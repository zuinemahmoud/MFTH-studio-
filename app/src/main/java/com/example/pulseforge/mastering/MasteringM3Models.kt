package com.example.pulseforge.mastering

import kotlinx.serialization.Serializable

@Serializable
enum class CleanupModuleId(val label: String, val detail: String) {
    DC_OFFSET("Offset DC", "Supprime la composante continue asymétrique"),
    RUMBLE("Anti-grondement", "Filtre coupe-bas subsonique réglable"),
    NOISE_REDUCTION("Réduction de bruit", "Atténuation spectrale basée sur profil silencieux"),
    DE_HUM("De-hum 50/60 Hz", "Notches serrés sur fondamentale + harmoniques"),
    DE_CLICK("De-click / De-crackle", "Détection et interpolation des impulsions"),
    DE_CLIP("De-clip", "Reconstruction douce des crêtes écrêtées"),
    DE_ESSER("De-esser", "Contrôle dynamique de la sibilance (5–9 kHz)"),
    DE_PLOSIVE("De-plosive", "Atténuation dynamique des plosives graves"),
    RESONANCE("Suppresseur résonances", "Notch dynamique sur résonances saillantes"),
    SILENCE_TRIM("Rognage silences", "Supprime les silences trop longs début/fin"),
    FADES("Fondus", "Fade-in et fade-out progressifs")
}

@Serializable
data class CleanupSettings(
    val dcOffsetEnabled: Boolean = false,
    val rumbleEnabled: Boolean = false,
    val rumbleFreqHz: Double = 32.0,
    val noiseReductionEnabled: Boolean = false,
    val noiseReductionAmount: Double = 0.5, // 0..1
    val learnedNoiseFloorDb: Double = -62.0,
    val deHumEnabled: Boolean = false,
    val deHumFreqHz: Int = 50, // 50 or 60
    val deHumDepthDb: Double = 18.0,
    val deClickEnabled: Boolean = false,
    val deClickSensitivity: Double = 0.55,
    val deClipEnabled: Boolean = false,
    val deClipThreshold: Double = 0.98,
    val deEsserEnabled: Boolean = false,
    val deEsserThresholdDb: Double = -18.0,
    val deEsserAmount: Double = 0.55,
    val dePlosiveEnabled: Boolean = false,
    val dePlosiveAmount: Double = 0.5,
    val resonanceEnabled: Boolean = false,
    val resonanceFreqHz: Double = 3200.0,
    val resonanceDepthDb: Double = 4.5,
    val silenceTrimEnabled: Boolean = false,
    val silenceThresholdDb: Double = -58.0,
    val fadesEnabled: Boolean = false,
    val fadeInMs: Double = 120.0,
    val fadeOutMs: Double = 350.0,
    /** If non-null, audible A/B preview outputs ONLY what that module removed (input - processed) */
    val deltaListenModule: CleanupModuleId? = null
)

@Serializable
enum class SaturationType(val label: String) {
    TAPE("Bande"),
    TUBE("Lampe")
}

@Serializable
data class EnrichmentSettings(
    val saturationEnabled: Boolean = false,
    val saturationType: SaturationType = SaturationType.TAPE,
    val saturationDrive: Double = 0.25, // 0..1
    val exciterEnabled: Boolean = false,
    val exciterAmount: Double = 0.25,
    val bassHarmonicsEnabled: Boolean = false,
    val bassHarmonicsAmount: Double = 0.25,
    val airEnabled: Boolean = false,
    val airDb: Double = 1.5,
    val warmthEnabled: Boolean = false,
    val warmthDb: Double = 1.5,
    val reverbEnabled: Boolean = false,
    val reverbMix: Double = 0.06 // ultra-subtle glue 0..0.15
)

@Serializable
enum class MonitorSimMode(val label: String, val detail: String) {
    OFF("Normal", "Sortie directe sans coloration"),
    PHONE("Téléphone", "Haut-parleur 350 Hz–4,2 kHz (mono)"),
    EARBUDS("Écouteurs", "Courbe V douce et crossfeed léger"),
    CAR("Voiture", "Grave renforcé ~75 Hz et habitacle"),
    CLUB("Club", "Sub/grave puissant et énergie haute"),
    MONO("Mono", "Sommation L+R pour contrôle de phase")
}

data class ReferenceComparisonReport(
    val referenceName: String,
    val deltaLufs: Double,
    val deltaLra: Double,
    val deltaCorrelation: Double,
    val deltaWidthMid: Double,
    val matchEqDeltasDb: List<Double>,
    val referenceThirdOctaveDb: List<Float>,
    val masterThirdOctaveDb: List<Float>
)
