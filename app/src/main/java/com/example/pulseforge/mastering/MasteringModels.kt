package com.example.pulseforge.mastering

import kotlinx.serialization.Serializable

/**
 * Available audio sources for non-destructive Mastering analysis (M1).
 */
@Serializable
sealed interface MasteringSource {
    val displayName: String

    @Serializable
    data class ProjectMaster(
        val bars: Int = 4,
        override val displayName: String = "Master du projet"
    ) : MasteringSource

    @Serializable
    data class ProjectStem(
        val channelId: String,
        val channelName: String,
        val bars: Int = 4,
        override val displayName: String = "Stem : $channelName"
    ) : MasteringSource

    @Serializable
    data class ImportedFile(
        val uriString: String,
        val fileName: String,
        override val displayName: String = fileName
    ) : MasteringSource
}

@Serializable
enum class DiagnosticSeverity(val label: String, val rank: Int) {
    CRITICAL("Critique", 0),
    WARNING("Attention", 1),
    INFO("Info", 2),
    OK("OK", 3)
}

@Serializable
data class DiagnosticIssue(
    val id: String,
    val title: String,
    val explanation: String,
    val numericValue: String,
    val targetValue: String,
    val severity: DiagnosticSeverity,
    val category: String,
    val recommendedModule: String,
    val isMixIssue: Boolean = false
)

@Serializable
data class LoudnessMetrics(
    val integratedLufs: Double = -70.0,
    val momentaryMaxLufs: Double = -70.0,
    val shortTermMaxLufs: Double = -70.0,
    val lraLu: Double = 0.0,
    val sampleRate: Int = 48000,
    val durationSeconds: Double = 0.0,
    val curveTimesSec: List<Float> = emptyList(),
    val momentaryCurveLufs: List<Float> = emptyList(),
    val shortTermCurveLufs: List<Float> = emptyList(),
    val gatedBlocksCount: Int = 0,
    val totalBlocksCount: Int = 0
)

@Serializable
data class LevelMetrics(
    val samplePeakDb: Double = -120.0,
    val samplePeakLeftDb: Double = -120.0,
    val samplePeakRightDb: Double = -120.0,
    val truePeakDbTp: Double = -120.0,
    val truePeakLeftDbTp: Double = -120.0,
    val truePeakRightDbTp: Double = -120.0,
    val rmsDb: Double = -120.0,
    val crestFactorDb: Double = 0.0,
    val plrDb: Double = 0.0,
    val psrDb: Double = 0.0,
    val clippedSamples: Long = 0L,
    val dcOffsetLeft: Double = 0.0,
    val dcOffsetRight: Double = 0.0,
    val headroomDb: Double = 120.0
)

@Serializable
data class ResonancePeak(
    val freqHz: Double,
    val prominenceDb: Double
)

@Serializable
data class SpectrumMetrics(
    val thirdOctaveFreqsHz: List<Float> = emptyList(),
    val thirdOctaveDb: List<Float> = emptyList(),
    val spectrumDisplayFreqsHz: List<Float> = emptyList(),
    val spectrumDisplayDb: List<Float> = emptyList(),
    /** Row-major flattened spectrogram (timeSlices × freqBins), normalized 0..1 */
    val spectrogramRows: Int = 0,
    val spectrogramCols: Int = 0,
    val spectrogramValues: List<Float> = emptyList(),
    val centroidHz: Double = 0.0,
    val slopeDbPerOct: Double = 0.0,
    val subDb: Double = -120.0,       // 20–60 Hz
    val bassDb: Double = -120.0,      // 60–200 Hz
    val mudDb: Double = -120.0,       // 200–500 Hz
    val midDb: Double = -120.0,       // 500–2000 Hz
    val harshnessDb: Double = -120.0, // 2000–5000 Hz
    val sibilanceDb: Double = -120.0, // 5000–9000 Hz
    val airDb: Double = -120.0,       // 9000–20000 Hz
    val resonances: List<ResonancePeak> = emptyList()
)

@Serializable
data class StereoMetrics(
    val correlation: Double = 1.0, // -1..+1
    val widthSub: Double = 0.0,
    val widthLow: Double = 0.0,
    val widthMid: Double = 0.0,
    val widthHigh: Double = 0.0,
    val midDb: Double = -120.0,
    val sideDb: Double = -120.0,
    val midSideBalanceDb: Double = 0.0,
    val monoLossDb: Double = 0.0,
    /** Interleaved (x, y) pairs in -1..1 for Lissajous goniometer rendering */
    val goniometerPoints: List<Float> = emptyList()
)

@Serializable
data class SilenceSegment(
    val startSec: Double,
    val endSec: Double
)

@Serializable
data class DefectMetrics(
    val noiseFloorDb: Double = -120.0,
    val estimatedSnrDb: Double = 0.0,
    val hum50HzProminenceDb: Double = 0.0,
    val hum60HzProminenceDb: Double = 0.0,
    val clickCount: Long = 0L,
    val silences: List<SilenceSegment> = emptyList(),
    val leadingSilenceSec: Double = 0.0,
    val trailingSilenceSec: Double = 0.0
)

@Serializable
data class SectionEstimate(
    val label: String,
    val startSec: Double,
    val endSec: Double,
    val rmsDb: Double
)

@Serializable
data class MusicMetrics(
    val estimatedBpm: Double = 0.0,
    val estimatedKey: String = "Indéterminée",
    val keyConfidence: Double = 0.0,
    val transientDensityPerSec: Double = 0.0,
    val sections: List<SectionEstimate> = emptyList()
)

@Serializable
data class MasteringAnalysis(
    val sourceName: String,
    val analyzedAtEpochMs: Long,
    val sampleRate: Int,
    val channels: Int,
    val durationSeconds: Double,
    val loudness: LoudnessMetrics,
    val levels: LevelMetrics,
    val spectrum: SpectrumMetrics,
    val stereo: StereoMetrics,
    val defects: DefectMetrics,
    val music: MusicMetrics,
    val diagnostics: List<DiagnosticIssue>
) {
    /**
     * Compact JSON-ready numeric summary designed for future AI Mastering prompts (M4).
     * Never contains audio samples — strictly numeric measurements.
     */
    fun toCompactSummary(): CompactMasteringSummary = CompactMasteringSummary(
        source = sourceName,
        sr = sampleRate,
        durSec = round2(durationSeconds),
        lufsI = round2(loudness.integratedLufs),
        lufsMMax = round2(loudness.momentaryMaxLufs),
        lufsSTMax = round2(loudness.shortTermMaxLufs),
        lra = round2(loudness.lraLu),
        peakDb = round2(levels.samplePeakDb),
        truePeakDbTp = round2(levels.truePeakDbTp),
        rmsDb = round2(levels.rmsDb),
        crestDb = round2(levels.crestFactorDb),
        plrDb = round2(levels.plrDb),
        psrDb = round2(levels.psrDb),
        clips = levels.clippedSamples,
        dcL = round4(levels.dcOffsetLeft),
        dcR = round4(levels.dcOffsetRight),
        centroidHz = round1(spectrum.centroidHz),
        slopeDbOct = round2(spectrum.slopeDbPerOct),
        bandsDb = mapOf(
            "sub" to round1(spectrum.subDb),
            "bass" to round1(spectrum.bassDb),
            "mud" to round1(spectrum.mudDb),
            "mid" to round1(spectrum.midDb),
            "harsh" to round1(spectrum.harshnessDb),
            "sib" to round1(spectrum.sibilanceDb),
            "air" to round1(spectrum.airDb)
        ),
        corr = round2(stereo.correlation),
        monoLossDb = round2(stereo.monoLossDb),
        noiseDb = round1(defects.noiseFloorDb),
        snrDb = round1(defects.estimatedSnrDb),
        hum50Db = round1(defects.hum50HzProminenceDb),
        hum60Db = round1(defects.hum60HzProminenceDb),
        clicks = defects.clickCount,
        bpm = round1(music.estimatedBpm),
        key = music.estimatedKey,
        topIssues = diagnostics.filter { it.severity != DiagnosticSeverity.OK }.take(6).map { "${it.severity.label}: ${it.title} (${it.numericValue})" }
    )

    private fun round1(v: Double): Double = kotlin.math.round(v * 10.0) / 10.0
    private fun round2(v: Double): Double = kotlin.math.round(v * 100.0) / 100.0
    private fun round4(v: Double): Double = kotlin.math.round(v * 10000.0) / 10000.0
}

@Serializable
data class CompactMasteringSummary(
    val source: String,
    val sr: Int,
    val durSec: Double,
    val lufsI: Double,
    val lufsMMax: Double,
    val lufsSTMax: Double,
    val lra: Double,
    val peakDb: Double,
    val truePeakDbTp: Double,
    val rmsDb: Double,
    val crestDb: Double,
    val plrDb: Double,
    val psrDb: Double,
    val clips: Long,
    val dcL: Double,
    val dcR: Double,
    val centroidHz: Double,
    val slopeDbOct: Double,
    val bandsDb: Map<String, Double>,
    val corr: Double,
    val monoLossDb: Double,
    val noiseDb: Double,
    val snrDb: Double,
    val hum50Db: Double,
    val hum60Db: Double,
    val clicks: Long,
    val bpm: Double,
    val key: String,
    val topIssues: List<String>
)

data class MasteringProgress(
    val isRunning: Boolean = false,
    val fraction: Float = 0f,
    val stageLabel: String = "",
    val errorMessage: String? = null
)
