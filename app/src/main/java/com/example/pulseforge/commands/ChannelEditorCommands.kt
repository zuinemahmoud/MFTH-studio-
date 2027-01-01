package com.example.pulseforge.commands

import com.example.pulseforge.model.ChannelData
import com.example.pulseforge.model.ChannelKind
import com.example.pulseforge.model.DrumType
import com.example.pulseforge.model.MixerChannelData
import com.example.pulseforge.model.PulseForgeProject
import com.example.pulseforge.model.StepData
import com.example.pulseforge.model.SynthParams

/**
 * Undo/Redo-safe commands for adding, deleting, and shaping Rack/Synth channels.
 */
class AddChannelCommand(
    private val name: String,
    private val kind: ChannelKind,
    private val drumType: DrumType = DrumType.KICK,
    private val colorHex: Long = drumType.colorHex,
    private val synthParams: SynthParams? = null,
    private val idOverride: String? = null
) : PulseCommand {
    override val description: String = "Ajouter canal $name"

    override fun apply(project: PulseForgeProject): PulseForgeProject {
        if (project.channels.size >= MAX_CHANNELS) return project
        val cleanName = name.trim().ifBlank {
            if (kind == ChannelKind.POLY_SYNTH) "Synthé ${project.channels.size + 1}" else drumType.displayName
        }.take(24)
        val baseId = idOverride ?: buildUniqueId(project, kind, drumType)
        if (project.channels.any { it.id == baseId }) return project

        val resolvedSynth = if (kind == ChannelKind.POLY_SYNTH) {
            synthParams ?: SynthParams(presetName = "Lead Cyber")
        } else null

        val newChannel = ChannelData(
            id = baseId,
            name = cleanName,
            kind = kind,
            drumType = drumType,
            colorHex = colorHex,
            volume = if (kind == ChannelKind.POLY_SYNTH) 0.78f else 0.85f,
            synthParams = resolvedSynth
        )
        val updatedPatterns = project.patterns.map { pat ->
            val len = pat.stepCount.coerceIn(1, PulseForgeProject.MAX_STEPS)
            val newSteps = pat.channelSteps + (baseId to List(len) { StepData() })
            val newNotes = if (kind == ChannelKind.POLY_SYNTH && !pat.channelNotes.containsKey(baseId)) {
                pat.channelNotes + (baseId to emptyList())
            } else pat.channelNotes
            pat.copy(channelSteps = newSteps, channelNotes = newNotes)
        }
        val newMixer = if (project.mixer.any { it.channelId == baseId }) project.mixer
        else project.mixer + MixerChannelData(channelId = baseId)
        return project.copy(
            channels = project.channels + newChannel,
            patterns = updatedPatterns,
            mixer = newMixer
        )
    }

    companion object {
        const val MAX_CHANNELS = 16

        private fun buildUniqueId(project: PulseForgeProject, kind: ChannelKind, drumType: DrumType): String {
            val prefix = if (kind == ChannelKind.POLY_SYNTH) "synth" else drumType.name.lowercase()
            val existing = project.channels.mapTo(HashSet()) { it.id }
            var idx = project.channels.size + 1
            while ("${prefix}_$idx" in existing) idx++
            return "${prefix}_$idx"
        }
    }
}

class DeleteChannelCommand(
    private val channelId: String
) : PulseCommand {
    override val description: String = "Supprimer canal"

    override fun apply(project: PulseForgeProject): PulseForgeProject {
        if (project.channels.size <= 1) return project
        if (project.channels.none { it.id == channelId }) return project

        val remainingChannels = project.channels.filterNot { it.id == channelId }
        val updatedPatterns = project.patterns.map { pat ->
            pat.copy(
                channelSteps = pat.channelSteps - channelId,
                channelNotes = pat.channelNotes - channelId
            )
        }
        val remainingMixer = project.mixer.filterNot { it.channelId == channelId }
        val prefix = "mix.$channelId."
        val remainingAutos = project.automations.filterNot { it.targetParam.startsWith(prefix) }
        return project.copy(
            channels = remainingChannels,
            patterns = updatedPatterns,
            mixer = remainingMixer,
            automations = remainingAutos
        )
    }
}

class UpdateChannelInstrumentCommand(
    private val channelId: String,
    private val name: String? = null,
    private val drumType: DrumType? = null,
    private val pitchSemitones: Float? = null,
    private val decayScale: Float? = null,
    private val synthParams: SynthParams? = null,
    private val volume: Float? = null,
    private val pan: Float? = null
) : PulseCommand {
    override val description: String = "Régler instrument"

    override fun apply(project: PulseForgeProject): PulseForgeProject {
        var changed = false
        val updated = project.channels.map { ch ->
            if (ch.id != channelId) ch
            else {
                changed = true
                ch.copy(
                    name = name?.trim()?.take(24)?.ifBlank { ch.name } ?: ch.name,
                    drumType = drumType ?: ch.drumType,
                    pitchSemitones = (pitchSemitones ?: ch.pitchSemitones).coerceIn(-12f, 12f),
                    decayScale = (decayScale ?: ch.decayScale).coerceIn(0.35f, 2.5f),
                    synthParams = synthParams ?: ch.synthParams,
                    volume = (volume ?: ch.volume).coerceIn(0f, 1.25f),
                    pan = (pan ?: ch.pan).coerceIn(-1f, 1f)
                )
            }
        }
        return if (changed) project.copy(channels = updated) else project
    }
}
