package com.example.pulseforge.mastering

import kotlinx.serialization.Serializable

/**
 * Target loudness and ceiling definition used for M1 diagnostic comparisons.
 * Full editable assets/mastering_targets.json and multi-platform check arrive in M2.
 */
@Serializable
data class MasteringTarget(
    val id: String,
    val name: String,
    val integratedLufs: Double,
    val maxTruePeakDbTp: Double,
    val status: String,
    val source: String
) {
    companion object {
        val STREAMING_DEFAULT = MasteringTarget(
            id = "spotify_streaming",
            name = "Streaming (Spotify / YouTube)",
            integratedLufs = -14.0,
            maxTruePeakDbTp = -1.0,
            status = "officiel",
            source = "Spotify / YouTube (-14 LUFS, -1 dBTP ; -2 dBTP si > -14)"
        )

        val APPLE_MUSIC = MasteringTarget(
            id = "apple_music",
            name = "Apple Music (Sound Check)",
            integratedLufs = -16.0,
            maxTruePeakDbTp = -1.0,
            status = "mesuré",
            source = "Apple Sound Check"
        )

        val EBU_R128 = MasteringTarget(
            id = "ebu_r128",
            name = "Radio / TV (EBU R128)",
            integratedLufs = -23.0,
            maxTruePeakDbTp = -1.0,
            status = "officiel",
            source = "EBU R128 (±0,5 LU)"
        )

        val CLUB = MasteringTarget(
            id = "club",
            name = "Club / DJ",
            integratedLufs = -9.0,
            maxTruePeakDbTp = -1.0,
            status = "repère",
            source = "Repère non normé"
        )

        val M1_PRESETS = listOf(STREAMING_DEFAULT, APPLE_MUSIC, EBU_R128, CLUB)
    }
}
