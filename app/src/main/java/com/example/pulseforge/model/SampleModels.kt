package com.example.pulseforge.model

import kotlinx.serialization.Serializable

@Serializable
enum class SampleSource(val label: String) {
    FACTORY("Usine"),
    IMPORTED("Import"),
    RECORDED("Micro"),
    RESAMPLED("Bounce")
}

@Serializable
data class SampleSlice(
    val index: Int,
    val startFrame: Int,
    val endFrame: Int
)

/**
 * Metadata entry persisted in filesDir/samples/samples_index.json.
 * Audio PCM lives in the referenced local WAV file inside app private storage.
 */
@Serializable
data class SampleItem(
    val id: String,
    val name: String,
    val fileName: String,
    val source: SampleSource = SampleSource.FACTORY,
    val sampleRate: Int = 48000,
    val channels: Int = 2,
    val frameCount: Int = 0,
    val durationMs: Long = 0L,
    val tags: List<String> = emptyList(),
    val favorite: Boolean = false,
    val trimStartFrac: Float = 0f,
    val trimEndFrac: Float = 1f,
    val loopEnabled: Boolean = false,
    val loopStartFrac: Float = 0.2f,
    val loopEndFrac: Float = 0.8f,
    val pitchSemitones: Float = 0f,
    val createdAtEpochMs: Long = 0L
) {
    val isFactory: Boolean get() = source == SampleSource.FACTORY

    companion object {
        val ALL_PRESET_TAGS = listOf(
            "Kick", "Snare", "Clap", "Hat", "808", "Perc", "FX", "Lead", "Chords", "Micro", "Import", "Bounce"
        )
    }
}

/**
 * In-memory decoded stereo float32 interleaved PCM buffer.
 */
class SampleBuffer(
    val sampleRate: Int,
    val channels: Int,
    val interleavedPcm: FloatArray
) {
    val frameCount: Int get() = if (channels <= 0) 0 else interleavedPcm.size / channels
    val durationMs: Long
        get() = if (sampleRate <= 0) 0L else (frameCount * 1000L) / sampleRate

    fun copy(): SampleBuffer = SampleBuffer(sampleRate, channels, interleavedPcm.copyOf())

    fun ensureStereo(): SampleBuffer {
        if (channels == 2) return this
        val frames = frameCount
        val out = FloatArray(frames * 2)
        for (i in 0 until frames) {
            val s = interleavedPcm[i]
            out[i * 2] = s
            out[i * 2 + 1] = s
        }
        return SampleBuffer(sampleRate, 2, out)
    }
}
