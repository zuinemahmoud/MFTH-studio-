package com.example.pulseforge.mastering

import kotlinx.serialization.Serializable

@Serializable
enum class EqBandType(val label: String) {
    LOW_SHELF("Shelf Bas"),
    PEAK("Cloche"),
    HIGH_SHELF("Shelf Haut"),
    LOW_CUT("Coupe-bas"),
    HIGH_CUT("Coupe-haut")
}

@Serializable
enum class EqChannelMode(val label: String) {
    STEREO("Stéréo"),
    MID("Mid"),
    SIDE("Side")
}

@Serializable
data class EqBandParam(
    val id: Int,
    val enabled: Boolean = true,
    val freqHz: Double = 1000.0,
    val gainDb: Double = 0.0,
    val q: Double = 0.8,
    val type: EqBandType = EqBandType.PEAK,
    val mode: EqChannelMode = EqChannelMode.STEREO,
    /** Dynamic EQ range (0 = static, negative = compress above threshold) */
    val dynamicRangeDb: Double = 0.0,
    val dynamicThresholdDb: Double = -18.0
)

@Serializable
data class TiltAndMatchEqParams(
    val tiltEnabled: Boolean = false,
    val tiltDb: Double = 0.0, // -4..+4 dB pivoted at 1 kHz
    val matchEnabled: Boolean = false,
    val matchAmount: Double = 0.0, // 0..1
    /** Optional 30 ISO 1/3-octave gain deltas clamped to ±6 dB */
    val matchDeltasDb: List<Double> = emptyList()
)

@Serializable
data class BusCompressorParams(
    val enabled: Boolean = true,
    val thresholdDb: Double = -16.0,
    val ratio: Double = 2.0,
    val attackMs: Double = 20.0,
    val releaseMs: Double = 140.0,
    val kneeDb: Double = 6.0,
    val makeupDb: Double = 0.0,
    /** Parallel compression dry/wet mix (0 = dry, 1 = 100% compressed) */
    val parallelMix: Double = 1.0
)

@Serializable
data class MultibandBandParams(
    val thresholdDb: Double = -18.0,
    val ratio: Double = 1.8,
    val gainDb: Double = 0.0
)

@Serializable
data class MultibandParams(
    val enabled: Boolean = false,
    val lowCrossHz: Double = 160.0,
    val highCrossHz: Double = 2800.0,
    val low: MultibandBandParams = MultibandBandParams(-18.0, 2.0, 0.0),
    val mid: MultibandBandParams = MultibandBandParams(-18.0, 1.8, 0.0),
    val high: MultibandBandParams = MultibandBandParams(-20.0, 1.6, 0.0)
)

@Serializable
data class TransientParams(
    val enabled: Boolean = false,
    val attackAmount: Double = 0.0, // -1..+1
    val sustainAmount: Double = 0.0 // -1..+1
)

@Serializable
data class SoftClipperParams(
    val enabled: Boolean = false,
    val driveDb: Double = 0.0,
    val ceilingDb: Double = -0.3
)

@Serializable
data class TruePeakLimiterParams(
    val enabled: Boolean = true,
    val ceilingDbTp: Double = -1.0,
    val lookaheadMs: Double = 3.0,
    val releaseMs: Double = 80.0
)

@Serializable
data class QuickToneParams(
    val lowDb: Double = 0.0,
    val midDb: Double = 0.0,
    val highDb: Double = 0.0
)

/**
 * Complete non-destructive M2 Mastering processing chain.
 */
@Serializable
data class MasteringChain(
    val bypassAll: Boolean = false,
    val inputGainDb: Double = 0.0,
    val autoGainEnabled: Boolean = true,
    val styleId: String = "universel",
    val intensity: Int = 5, // 0..10 (11 levels)
    val quickTone: QuickToneParams = QuickToneParams(),
    val eqBands: List<EqBandParam> = defaultEqBands(),
    val tiltAndMatch: TiltAndMatchEqParams = TiltAndMatchEqParams(),
    val monoSubHz: Double = 80.0,
    val stereoWidth: Double = 1.0, // 0.5..1.5
    val compressor: BusCompressorParams = BusCompressorParams(),
    val multiband: MultibandParams = MultibandParams(),
    val transient: TransientParams = TransientParams(),
    val softClipper: SoftClipperParams = SoftClipperParams(),
    val limiter: TruePeakLimiterParams = TruePeakLimiterParams()
) {
    companion object {
        fun defaultEqBands(): List<EqBandParam> = listOf(
            EqBandParam(0, enabled = true, freqHz = 32.0, gainDb = 0.0, q = 0.71, type = EqBandType.LOW_CUT),
            EqBandParam(1, enabled = true, freqHz = 85.0, gainDb = 0.0, q = 0.75, type = EqBandType.LOW_SHELF),
            EqBandParam(2, enabled = true, freqHz = 220.0, gainDb = 0.0, q = 1.2, type = EqBandType.PEAK),
            EqBandParam(3, enabled = true, freqHz = 500.0, gainDb = 0.0, q = 1.4, type = EqBandType.PEAK),
            EqBandParam(4, enabled = true, freqHz = 1200.0, gainDb = 0.0, q = 1.0, type = EqBandType.PEAK),
            EqBandParam(5, enabled = true, freqHz = 3200.0, gainDb = 0.0, q = 1.4, type = EqBandType.PEAK),
            EqBandParam(6, enabled = true, freqHz = 6500.0, gainDb = 0.0, q = 1.2, type = EqBandType.PEAK, mode = EqChannelMode.MID),
            EqBandParam(7, enabled = true, freqHz = 11500.0, gainDb = 0.0, q = 0.75, type = EqBandType.HIGH_SHELF, mode = EqChannelMode.SIDE)
        )
    }
}

@Serializable
data class MasteringStylePreset(
    val id: String,
    val name: String,
    val description: String,
    val isCustom: Boolean = false,
    val chain: MasteringChain
)

@Serializable
data class MasteringVersionSnapshot(
    val id: String,
    val label: String,
    val timestampMs: Long,
    val chain: MasteringChain,
    val integratedLufs: Double? = null,
    val truePeakDbTp: Double? = null,
    val maxGainReductionDb: Double = 0.0
)

enum class PlatformCheckStatus(val label: String) {
    GREEN("Conforme"),
    ORANGE("Ajusté"),
    RED("Alerte")
}

data class PlatformCheckRow(
    val target: MasteringTarget,
    val measuredLufs: Double,
    val measuredTruePeakDbTp: Double,
    val platformGainDb: Double,
    val effectivePeakAfterNormDbTp: Double,
    val status: PlatformCheckStatus,
    val reason: String
)

enum class MasteringExportFormat(
    val label: String,
    val extension: String,
    val mimeType: String,
    val detail: String
) {
    WAV_16("WAV 16 bits (TPDF + Noise Shaping)", "wav", "audio/wav", "Dithering TPDF et mise en forme du bruit"),
    WAV_24("WAV 24 bits", "wav", "audio/wav", "Haute dynamique studio sans perte"),
    FLAC("FLAC 16 bits", "flac", "audio/flac", "Sans perte normé fLaC (Kotlin pur)"),
    M4A_AAC("M4A (AAC 256 kbps)", "m4a", "audio/mp4", "Compression AAC native Android")
}

data class CodecPreviewResult(
    val codecLabel: String,
    val originalTruePeakDbTp: Double,
    val decodedTruePeakDbTp: Double,
    val deltaDb: Double,
    val clippedAfterCodec: Boolean,
    val message: String
)
