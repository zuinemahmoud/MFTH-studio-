package com.example.pulseforge.mastering

import kotlinx.serialization.Serializable

/**
 * Target loudness and ceiling definition used for diagnostic comparisons
 * and "Vérifier toutes les plateformes" compliance tables.
 */
@Serializable
data class MasteringTarget(
    val id: String,
    val name: String,
    val integratedLufs: Double,
    val maxTruePeakDbTp: Double,
    val status: String,
    val source: String,
    val lufsTolerance: Double = 1.0,
    val hotTrackTruePeakDbTp: Double? = null,
    val maxShortTermLufs: Double? = null,
    val isStreamingPlaybackLevel: Boolean = false,
    val notes: String = ""
) {
    /**
     * Effective ceiling taking Spotify's "-2 dBTP if master > -14 LUFS" rule into account.
     */
    fun effectiveMaxTruePeak(measuredLufs: Double): Double =
        if (hotTrackTruePeakDbTp != null && measuredLufs > integratedLufs + 0.1) {
            hotTrackTruePeakDbTp
        } else {
            maxTruePeakDbTp
        }

    companion object {
        val STREAMING_DEFAULT = MasteringTarget(
            id = "spotify",
            name = "Spotify",
            integratedLufs = -14.0,
            maxTruePeakDbTp = -1.0,
            status = "officiel",
            source = "Spotify for Artists (-14 LUFS, -1 dBTP ; -2 dBTP si master > -14 LUFS)",
            lufsTolerance = 0.5,
            hotTrackTruePeakDbTp = -2.0,
            isStreamingPlaybackLevel = true
        )

        val APPLE_MUSIC = MasteringTarget(
            id = "apple_music",
            name = "Apple Music (Sound Check)",
            integratedLufs = -16.0,
            maxTruePeakDbTp = -1.0,
            status = "mesuré",
            source = "Apple Sound Check (niveau de lecture mesuré)",
            lufsTolerance = 1.0,
            isStreamingPlaybackLevel = true
        )

        val EBU_R128 = MasteringTarget(
            id = "ebu_r128",
            name = "EBU R128 (Radio/TV)",
            integratedLufs = -23.0,
            maxTruePeakDbTp = -1.0,
            status = "officiel",
            source = "EBU R128 (-23 ±0,5 LUFS, -1 dBTP)",
            lufsTolerance = 0.5,
            isStreamingPlaybackLevel = false
        )

        val CLUB = MasteringTarget(
            id = "cd_club",
            name = "CD / Club (repère)",
            integratedLufs = -9.0,
            maxTruePeakDbTp = -0.5,
            status = "repère modifiable",
            source = "Repère commercial (aucune norme officielle)",
            lufsTolerance = 2.0,
            isStreamingPlaybackLevel = false
        )

        val M1_PRESETS = listOf(STREAMING_DEFAULT, APPLE_MUSIC, EBU_R128, CLUB)
    }
}
