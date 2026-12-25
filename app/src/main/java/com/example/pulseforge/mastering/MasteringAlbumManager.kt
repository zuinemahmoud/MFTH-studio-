package com.example.pulseforge.mastering

import kotlin.math.ln

/**
 * Album coherence manager (M5):
 * - Computes consistent loudness target & spectral tilt deltas across tracks
 * - Respects AES TD1008 album guidance (optional loudest-track -14 LUFS cap)
 * - Detects near-duplicate audio tracks via Chromaprint Hamming similarity
 */
object MasteringAlbumManager {

    fun computeCoherence(
        tracks: List<AlbumTrackItem>,
        fingerprints: Map<String, AcousticFingerprint> = emptyMap(),
        useAesTd1008Cap: Boolean = true,
        targetLufs: Double = -14.0
    ): AlbumCoherenceSummary {
        if (tracks.isEmpty()) {
            return AlbumCoherenceSummary(targetLufs, targetLufs, 0.0, 0.0, 0.0, emptyList())
        }

        val sortedLufs = tracks.map { it.integratedLufs }.sorted()
        val medianLufs = sortedLufs[sortedLufs.size / 2]
        val loudest = sortedLufs.last()
        val spread = loudest - sortedLufs.first()
        val avgCentroid = tracks.map { it.centroidHz.coerceAtLeast(200.0) }.average()

        val effectiveTarget = if (useAesTd1008Cap) {
            minOf(targetLufs, medianLufs.coerceIn(-24.0, -10.0)).coerceAtLeast(-24.0)
        } else {
            targetLufs
        }

        val adjusted = tracks.mapIndexed { idx, track ->
            val gainDelta = (effectiveTarget - track.integratedLufs).coerceIn(-8.0, 8.0)
            val ratio = (avgCentroid / track.centroidHz.coerceAtLeast(200.0)).coerceIn(0.25, 4.0)
            val tiltDelta = ((ln(ratio) / ln(2.0)) * 1.2).coerceIn(-2.5, 2.5)

            var dupName: String? = null
            val fpA = fingerprints[track.id]
            if (fpA != null && fpA.subFingerprints.isNotEmpty()) {
                for (prevIdx in 0 until idx) {
                    val prev = tracks[prevIdx]
                    val fpB = fingerprints[prev.id] ?: continue
                    if (MasteringFingerprintAndLookup.similarity(fpA, fpB) >= 0.85) {
                        dupName = prev.name
                        break
                    }
                }
            }
            track.copy(
                suggestedGainDb = gainDelta,
                suggestedTiltDb = tiltDelta,
                duplicateOfTrackName = dupName
            )
        }

        val totalDur = adjusted.sumOf { it.durationSec + it.gapAfterSec }
        return AlbumCoherenceSummary(
            targetAlbumLufs = effectiveTarget,
            loudestTrackLufs = loudest,
            spreadBeforeLu = spread,
            averageCentroidHz = avgCentroid,
            totalDurationSec = totalDur,
            tracks = adjusted
        )
    }

    fun moveTrack(tracks: List<AlbumTrackItem>, fromIndex: Int, toIndex: Int): List<AlbumTrackItem> {
        if (fromIndex !in tracks.indices || toIndex !in tracks.indices || fromIndex == toIndex) return tracks
        val mut = tracks.toMutableList()
        val item = mut.removeAt(fromIndex)
        mut.add(toIndex, item)
        return mut
    }

    fun batchCleanTags(tracks: List<AlbumTrackItem>, preserveRights: Boolean = true): Pair<List<AlbumTrackItem>, Int> {
        var totalDiffs = 0
        val cleaned = tracks.map { t ->
            val preview = MasteringTagsAndIds.previewCleanup(t.tags, preserveRights)
            totalDiffs += preview.diffs.size
            t.copy(tags = preview.cleaned)
        }
        return cleaned to totalDiffs
    }
}
