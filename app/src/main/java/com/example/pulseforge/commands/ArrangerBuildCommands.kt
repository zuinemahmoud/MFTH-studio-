package com.example.pulseforge.commands

import com.example.pulseforge.model.ArrangerClip
import com.example.pulseforge.model.ArrangerClipKind
import com.example.pulseforge.model.ArrangerGenerator
import com.example.pulseforge.model.ArrangerTransitionKind
import com.example.pulseforge.model.ArrangerTransitionSuggestion
import com.example.pulseforge.model.GeneratedArrangementPreview
import com.example.pulseforge.model.PulseForgeProject
import java.util.UUID

/**
 * Lot 4 commands: all structure generation, per-section mutes, and transitions
 * flow through CommandManager so Undo/Redo works uniformly everywhere.
 */

class ApplyArrangerArrangementCommand(
    private val preview: GeneratedArrangementPreview
) : PulseCommand {
    override val description: String = "Appliquer : ${preview.title}"

    override fun apply(project: PulseForgeProject): PulseForgeProject {
        val current = project.resolvedArrangement()
        val nextLoop = current.loopRegion.normalized(preview.totalBars.coerceAtLeast(1))
        return project.copy(
            arrangement = current.copy(
                tracks = preview.tracks,
                sections = preview.sections,
                clips = preview.clips,
                totalBars = preview.totalBars.coerceAtLeast(4),
                loopRegion = nextLoop
            )
        )
    }
}

class MuteTrackInSectionCommand(
    private val trackId: String,
    private val sectionId: String,
    private val muted: Boolean
) : PulseCommand {
    override val description: String = if (muted) "Couper la piste dans la section" else "Réactiver la piste dans la section"

    override fun apply(project: PulseForgeProject): PulseForgeProject {
        val current = project.resolvedArrangement()
        val nextTracks = current.tracks.map { trk ->
            if (trk.id != trackId) trk else {
                val nextSet = if (muted) trk.mutedSectionIds + sectionId else trk.mutedSectionIds - sectionId
                trk.copy(mutedSectionIds = nextSet)
            }
        }
        return project.copy(arrangement = current.copy(tracks = nextTracks))
    }
}

class ApplyTransitionCommand(
    private val suggestion: ArrangerTransitionSuggestion
) : PulseCommand {
    override val description: String = "Transition : ${suggestion.title}"

    override fun apply(project: PulseForgeProject): PulseForgeProject {
        return when (suggestion.kind) {
            ArrangerTransitionKind.FADE_IN,
            ArrangerTransitionKind.FADE_OUT,
            ArrangerTransitionKind.RISER -> {
                val lane = ArrangerGenerator.buildTransitionAutomation(project, suggestion)
                UpsertAutomationLaneCommand(lane, description).apply(project)
            }
            ArrangerTransitionKind.FILL,
            ArrangerTransitionKind.CRASH -> {
                val channelId = suggestion.targetChannelId ?: project.channels.firstOrNull()?.id ?: return project
                val trackId = suggestion.targetTrackId
                    ?: project.resolvedArrangement().tracks.firstOrNull { it.channelId == channelId }?.id
                    ?: project.resolvedArrangement().tracks.firstOrNull()?.id
                    ?: return project
                val pattern = ArrangerGenerator.buildTransitionPattern(project, suggestion.kind, channelId)
                val current = project.resolvedArrangement()
                val clip = ArrangerClip(
                    id = "c_tr_${UUID.randomUUID().toString().take(6)}",
                    trackId = trackId,
                    kind = ArrangerClipKind.PATTERN,
                    name = suggestion.kind.label,
                    startBar = suggestion.atBar.coerceAtLeast(0),
                    lengthBars = suggestion.lengthBars.coerceAtLeast(1),
                    patternId = pattern.id,
                    sourceChannelId = channelId,
                    loopContent = false,
                    colorHex = suggestion.kind.colorHex
                )
                val nextTotal = maxOf(current.totalBars, clip.endBar)
                project.copy(
                    patterns = project.patterns + pattern,
                    arrangement = current.copy(
                        clips = current.clips + clip,
                        totalBars = nextTotal
                    )
                )
            }
        }
    }
}
