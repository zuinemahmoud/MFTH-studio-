package com.example.pulseforge.commands

import com.example.pulseforge.model.ArrangerClip
import com.example.pulseforge.model.ArrangerSection
import com.example.pulseforge.model.ArrangerSnapMode
import com.example.pulseforge.model.ArrangerState
import com.example.pulseforge.model.ArrangerTrack
import com.example.pulseforge.model.PulseForgeProject

/**
 * Materializes the Arranger state from the existing project channels and Song Mode
 * without modifying or destroying source patterns or samples.
 */
class BootstrapArrangerCommand : PulseCommand {
    override val description: String = "Initialiser l'Arrangeur"

    override fun apply(project: PulseForgeProject): PulseForgeProject {
        if (project.arrangement.tracks.isNotEmpty() || project.arrangement.clips.isNotEmpty()) {
            return project
        }
        return project.copy(arrangement = ArrangerState.fromProject(project))
    }
}

class AddArrangerTrackCommand(
    private val track: ArrangerTrack
) : PulseCommand {
    override val description: String = "Ajouter une piste"

    override fun apply(project: PulseForgeProject): PulseForgeProject {
        val current = project.resolvedArrangement()
        if (current.tracks.any { it.id == track.id }) return project
        return project.copy(arrangement = current.copy(tracks = current.tracks + track))
    }
}

class AddArrangerClipCommand(
    private val clip: ArrangerClip
) : PulseCommand {
    override val description: String = "Ajouter un bloc"

    override fun apply(project: PulseForgeProject): PulseForgeProject {
        val current = project.resolvedArrangement()
        val safeClip = clip.copy(
            startBar = clip.startBar.coerceAtLeast(0),
            lengthBars = clip.lengthBars.coerceAtLeast(1)
        )
        val nextTotal = maxOf(current.totalBars, safeClip.endBar)
        return project.copy(
            arrangement = current.copy(
                clips = current.clips + safeClip,
                totalBars = nextTotal
            )
        )
    }
}

class RemoveArrangerClipCommand(
    private val clipId: String
) : PulseCommand {
    override val description: String = "Supprimer un bloc"

    override fun apply(project: PulseForgeProject): PulseForgeProject {
        val current = project.resolvedArrangement()
        val nextClips = current.clips.filterNot { it.id == clipId }
        if (nextClips.size == current.clips.size) return project
        return project.copy(arrangement = current.copy(clips = nextClips))
    }
}

class AddArrangerSectionCommand(
    private val section: ArrangerSection
) : PulseCommand {
    override val description: String = "Ajouter une section"

    override fun apply(project: PulseForgeProject): PulseForgeProject {
        val current = project.resolvedArrangement()
        val safe = section.copy(
            startBar = section.startBar.coerceAtLeast(0),
            lengthBars = section.lengthBars.coerceAtLeast(1)
        )
        val nextTotal = maxOf(current.totalBars, safe.endBar)
        val nextSections = (current.sections + safe).sortedBy { it.startBar }
        return project.copy(
            arrangement = current.copy(
                sections = nextSections,
                totalBars = nextTotal
            )
        )
    }
}

class SetArrangerLoopCommand(
    private val enabled: Boolean,
    private val startBar: Int? = null,
    private val endBar: Int? = null
) : PulseCommand {
    override val description: String = if (enabled) "Activer la boucle de zone" else "Désactiver la boucle de zone"

    override fun apply(project: PulseForgeProject): PulseForgeProject {
        val current = project.resolvedArrangement()
        val maxBars = current.effectiveTotalBars()
        val next = current.loopRegion.copy(
            enabled = enabled,
            startBar = startBar ?: current.loopRegion.startBar,
            endBar = endBar ?: current.loopRegion.endBar
        ).normalized(maxBars)
        return project.copy(arrangement = current.copy(loopRegion = next))
    }
}

class SetArrangerTotalBarsCommand(
    private val totalBars: Int
) : PulseCommand {
    override val description: String = "Longueur du morceau"

    override fun apply(project: PulseForgeProject): PulseForgeProject {
        val current = project.resolvedArrangement()
        val safeBars = totalBars.coerceIn(4, 512)
        val nextLoop = current.loopRegion.normalized(safeBars)
        return project.copy(arrangement = current.copy(totalBars = safeBars, loopRegion = nextLoop))
    }
}

class SetArrangerSnapModeCommand(
    private val snapMode: ArrangerSnapMode
) : PulseCommand {
    override val description: String = "Magnétisme : ${snapMode.label}"

    override fun apply(project: PulseForgeProject): PulseForgeProject {
        val current = project.resolvedArrangement()
        return project.copy(arrangement = current.copy(snapMode = snapMode))
    }
}

class SetArrangerPlayheadCommand(
    private val tick: Long
) : PulseCommand {
    override val description: String = "Position de lecture"

    override fun apply(project: PulseForgeProject): PulseForgeProject {
        val current = project.resolvedArrangement()
        return project.copy(arrangement = current.copy(playheadStartTick = tick.coerceAtLeast(0L)))
    }
}
