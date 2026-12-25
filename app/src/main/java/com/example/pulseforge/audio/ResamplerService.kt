package com.example.pulseforge.audio

import com.example.pulseforge.model.PulseForgeProject
import com.example.pulseforge.model.SampleBuffer
import com.example.pulseforge.synth.SampleDspEditor

/**
 * Resamples (bounces) the master mix, an isolated channel, or a bar loop
 * using the exact same offline audio engine as live playback.
 */
object ResamplerService {

    enum class ResampleMode(val label: String) {
        ACTIVE_LOOP("Boucle active"),
        MASTER_BAR("Master · 1 mesure"),
        MASTER_TWO_BARS("Master · 2 mesures"),
        SINGLE_CHANNEL("Canal isolé")
    }

    fun resample(
        project: PulseForgeProject,
        mode: ResampleMode,
        channelId: String? = null,
        sampleRate: Int = 48000
    ): SampleBuffer {
        val targetProject = when (mode) {
            ResampleMode.SINGLE_CHANNEL -> {
                if (channelId == null) project
                else project.copy(
                    channels = project.channels.map { ch ->
                        ch.copy(
                            muted = ch.id != channelId,
                            solo = ch.id == channelId
                        )
                    }
                )
            }
            else -> project
        }

        val stepsToRender = when (mode) {
            ResampleMode.MASTER_BAR -> 16
            ResampleMode.MASTER_TWO_BARS -> 32
            else -> targetProject.activePattern.stepCount.coerceIn(16, 64)
        }
        val secPerStep = 60.0 / targetProject.bpm.coerceIn(40f, 240f).toDouble() / 4.0
        val tailSeconds = if (targetProject.masterFx.reverbEnabled || targetProject.masterFx.delayEnabled) 0.35 else 0.05
        val totalFrames = ((stepsToRender * secPerStep + tailSeconds) * sampleRate).toInt()
            .coerceIn(sampleRate / 4, sampleRate * 20)

        val pcm = PulseAudioEngine.renderOffline(
            project = targetProject,
            totalFrames = totalFrames,
            sampleRate = sampleRate,
            blockSize = 256
        )
        return SampleDspEditor.normalize(SampleBuffer(sampleRate, 2, pcm), targetPeak = 0.94f)
    }
}
