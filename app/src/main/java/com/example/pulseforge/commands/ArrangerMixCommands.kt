package com.example.pulseforge.commands

import com.example.pulseforge.model.ArrangerVersion
import com.example.pulseforge.model.PulseForgeProject
import java.util.UUID

/**
 * Lot 5 commands: per-track mixing (volume, pan, mute, solo, FX) and A/B arrangement versions.
 * All mutations flow through CommandManager for unlimited Undo/Redo.
 */

class UpdateArrangerTrackMixCommand(
    private val trackId: String,
    private val volume: Float? = null,
    private val pan: Float? = null,
    private val muted: Boolean? = null,
    private val solo: Boolean? = null,
    override val description: String = "Mixer piste Arrangeur"
) : PulseCommand {
    override fun apply(project: PulseForgeProject): PulseForgeProject {
        val current = project.resolvedArrangement()
        val nextTracks = current.tracks.map { trk ->
            if (trk.id != trackId) trk else {
                trk.copy(
                    volume = (volume ?: trk.volume).coerceIn(0f, 1.5f),
                    pan = (pan ?: trk.pan).coerceIn(-1f, 1f),
                    muted = muted ?: trk.muted,
                    solo = solo ?: trk.solo
                )
            }
        }
        return project.copy(arrangement = current.copy(tracks = nextTracks))
    }
}

class ResetArrangerTrackMixCommand(
    private val trackId: String,
    override val description: String = "Réinitialiser piste"
) : PulseCommand {
    override fun apply(project: PulseForgeProject): PulseForgeProject {
        val current = project.resolvedArrangement()
        val nextTracks = current.tracks.map { trk ->
            if (trk.id != trackId) trk else {
                trk.copy(volume = 1.0f, pan = 0.0f, muted = false, solo = false, mutedSectionIds = emptySet())
            }
        }
        return project.copy(arrangement = current.copy(tracks = nextTracks))
    }
}

class UpdateTrackLinkedChannelFxCommand(
    private val channelId: String,
    private val sendDelay: Float? = null,
    private val sendReverb: Float? = null,
    private val filterEnabled: Boolean? = null,
    private val filterCutoffHz: Float? = null,
    override val description: String = "Effets piste Arrangeur"
) : PulseCommand {
    override fun apply(project: PulseForgeProject): PulseForgeProject {
        val existing = project.mixer.firstOrNull { it.channelId == channelId }
            ?: com.example.pulseforge.model.MixerChannelData(channelId = channelId)
        val updated = existing.copy(
            sendDelay = (sendDelay ?: existing.sendDelay).coerceIn(0f, 1f),
            sendReverb = (sendReverb ?: existing.sendReverb).coerceIn(0f, 1f),
            filterEnabled = filterEnabled ?: existing.filterEnabled,
            filterCutoffHz = (filterCutoffHz ?: existing.filterCutoffHz).coerceIn(80f, 18000f)
        )
        val nextList = if (project.mixer.any { it.channelId == channelId }) {
            project.mixer.map { if (it.channelId == channelId) updated else it }
        } else {
            project.mixer + updated
        }
        return project.copy(mixer = nextList)
    }
}

/**
 * Captures current clips & sections into an A/B/C... version slot and activates it.
 */
class SaveArrangerVersionCommand(
    private val label: String,
    override val description: String = "Sauvegarder version $label"
) : PulseCommand {
    override fun apply(project: PulseForgeProject): PulseForgeProject {
        val current = project.resolvedArrangement()
        val cleanLabel = label.trim().take(16).ifBlank { "A" }
        val now = System.currentTimeMillis()

        // Ensure current active version is preserved if versions list is still empty
        val baseVersions = if (current.versions.isEmpty() && cleanLabel != current.activeVersionLabel) {
            listOf(
                ArrangerVersion(
                    id = "ver_${current.activeVersionLabel.lowercase()}",
                    label = current.activeVersionLabel,
                    clips = current.clips,
                    sections = current.sections,
                    totalBars = current.totalBars,
                    savedAtEpochMs = now
                )
            )
        } else {
            current.versions
        }

        val existing = baseVersions.firstOrNull { it.label.equals(cleanLabel, ignoreCase = true) }
        val snap = ArrangerVersion(
            id = existing?.id ?: "ver_${UUID.randomUUID().toString().take(6)}",
            label = cleanLabel,
            clips = current.clips,
            sections = current.sections,
            totalBars = current.totalBars,
            savedAtEpochMs = now
        )
        val nextVersions = if (existing != null) {
            baseVersions.map { if (it.id == existing.id) snap else it }
        } else {
            baseVersions + snap
        }
        return project.copy(
            arrangement = current.copy(
                activeVersionLabel = cleanLabel,
                versions = nextVersions
            )
        )
    }
}

/**
 * Saves live edits into the active version slot, then switches to [targetVersionId] (A <-> B).
 */
class SwitchArrangerVersionCommand(
    private val targetVersionId: String,
    override val description: String = "Basculer de version"
) : PulseCommand {
    override fun apply(project: PulseForgeProject): PulseForgeProject {
        val current = project.resolvedArrangement()
        val target = current.versions.firstOrNull { it.id == targetVersionId } ?: return project
        if (target.label == current.activeVersionLabel) return project

        val now = System.currentTimeMillis()
        val savedActive = ArrangerVersion(
            id = current.versions.firstOrNull { it.label == current.activeVersionLabel }?.id
                ?: "ver_${UUID.randomUUID().toString().take(6)}",
            label = current.activeVersionLabel,
            clips = current.clips,
            sections = current.sections,
            totalBars = current.totalBars,
            savedAtEpochMs = now
        )
        val updatedVersions = if (current.versions.any { it.id == savedActive.id }) {
            current.versions.map { if (it.id == savedActive.id) savedActive else it }
        } else {
            current.versions + savedActive
        }

        val nextTotal = maxOf(4, target.totalBars)
        return project.copy(
            arrangement = current.copy(
                clips = target.clips,
                sections = target.sections,
                totalBars = nextTotal,
                loopRegion = current.loopRegion.normalized(nextTotal),
                activeVersionLabel = target.label,
                versions = updatedVersions
            )
        )
    }
}

class DeleteArrangerVersionCommand(
    private val versionId: String,
    override val description: String = "Supprimer version"
) : PulseCommand {
    override fun apply(project: PulseForgeProject): PulseForgeProject {
        val current = project.resolvedArrangement()
        val next = current.versions.filterNot { it.id == versionId }
        if (next.size == current.versions.size) return project
        return project.copy(arrangement = current.copy(versions = next))
    }
}
