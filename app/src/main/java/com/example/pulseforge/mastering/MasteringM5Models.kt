package com.example.pulseforge.mastering

import kotlinx.serialization.Serializable

@Serializable
data class AudioTags(
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val credits: String = "",
    val lyrics: String = "",
    val bpm: String = "",
    val musicalKey: String = "",
    val genre: String = "",
    val mood: String = "",
    val keywords: String = "",
    val year: String = "",
    val trackNumber: String = "",
    val copyright: String = "",
    val comment: String = "",
    val isrc: String = "",
    val iswc: String = "",
    val upcEan: String = "",
    val acoustId: String = "",
    val musicBrainzId: String = "",
    val coverCount: Int = 0,
    val formatDetected: String = "Aucun"
)

data class TagCleanupDiffItem(
    val fieldLabel: String,
    val before: String,
    val after: String,
    val reason: String
)

data class TagCleanupPreview(
    val cleaned: AudioTags,
    val diffs: List<TagCleanupDiffItem>,
    val removedDuplicateCovers: Int
)

data class IdentifierValidationResult(
    val isrcValid: Boolean,
    val isrcMessage: String,
    val iswcValid: Boolean,
    val iswcMessage: String,
    val upcValid: Boolean,
    val upcMessage: String,
    val mbidValid: Boolean,
    val acoustIdValid: Boolean
)

data class TagSuggestion(
    val title: String,
    val genre: String,
    val mood: String,
    val keywords: String,
    val sourceLabel: String
)

data class AcousticFingerprint(
    val durationSec: Double,
    val sampleRateUsed: Int,
    val frameCount: Int,
    val subFingerprints: IntArray,
    val encodedBase64: String
) {
    override fun equals(other: Any?): Boolean =
        other is AcousticFingerprint && encodedBase64 == other.encodedBase64
    override fun hashCode(): Int = encodedBase64.hashCode()
}

data class AudioLookupMatch(
    val acoustId: String,
    val score: Double,
    val recordingId: String,
    val title: String,
    val artist: String,
    val release: String,
    val isrc: String
)

@Serializable
data class WatermarkSettings(
    val enabledOnExport: Boolean = false,
    val ownerId: String = "",
    val secretKey: String = "",
    val strength: Double = 0.008, // subtle spread-spectrum amplitude (<= 0.025)
    val audiblePreviewTag: Boolean = false
)

data class WatermarkDetectionResult(
    val detected: Boolean,
    val ownerId: String,
    val confidence: Double, // 0..1 normalized correlation
    val crcValid: Boolean,
    val message: String
)

@Serializable
data class AlbumTrackItem(
    val id: String,
    val name: String,
    val integratedLufs: Double,
    val truePeakDbTp: Double,
    val centroidHz: Double,
    val durationSec: Double,
    val gapAfterSec: Double = 2.0,
    val tags: AudioTags = AudioTags(),
    val fingerprintHashCount: Int = 0,
    val suggestedGainDb: Double = 0.0,
    val suggestedTiltDb: Double = 0.0,
    val duplicateOfTrackName: String? = null
)

data class AlbumCoherenceSummary(
    val targetAlbumLufs: Double,
    val loudestTrackLufs: Double,
    val spreadBeforeLu: Double,
    val averageCentroidHz: Double,
    val totalDurationSec: Double,
    val tracks: List<AlbumTrackItem>
)
