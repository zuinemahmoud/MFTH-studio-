package com.example.pulseforge.commands

import com.example.pulseforge.model.ArrangerClip
import com.example.pulseforge.model.ArrangerClipKind
import com.example.pulseforge.model.ArrangerSection
import com.example.pulseforge.model.ArrangerState
import com.example.pulseforge.model.PatternData
import com.example.pulseforge.model.PulseForgeProject
import com.example.pulseforge.model.SectionKind
import java.util.UUID

/**
 * Lot 3: Full editing commands for Arranger clips, sections, and bar shifts.
 * Every mutation flows through CommandManager, preserving unlimited Undo/Redo
 * without destroying or corrupting source patterns.
 */

class MoveArrangerClipCommand(
    private val clipId: String,
    private val targetStartBar: Int,
    private val targetTrackId: String? = null
) : PulseCommand {
    override val description: String = "Déplacer le bloc"

    override fun apply(project: PulseForgeProject): PulseForgeProject {
        val current = project.resolvedArrangement()
        val clip = current.clips.firstOrNull { it.id == clipId } ?: return project
        val safeStart = targetStartBar.coerceAtLeast(0)
        val safeTrack = targetTrackId ?: clip.trackId
        val updated = clip.copy(startBar = safeStart, trackId = safeTrack)
        val nextClips = current.clips.map { if (it.id == clipId) updated else it }
        val nextTotal = maxOf(current.totalBars, updated.endBar)
        return project.copy(arrangement = current.copy(clips = nextClips, totalBars = nextTotal))
    }
}

class DuplicateArrangerClipCommand(
    private val clipId: String,
    private val newStartBar: Int? = null
) : PulseCommand {
    override val description: String = "Dupliquer le bloc"

    override fun apply(project: PulseForgeProject): PulseForgeProject {
        val current = project.resolvedArrangement()
        val source = current.clips.firstOrNull { it.id == clipId } ?: return project
        val targetStart = newStartBar ?: source.endBar
        val clone = source.copy(
            id = "c_${UUID.randomUUID().toString().take(8)}",
            startBar = targetStart,
            name = source.name
        )
        val nextTotal = maxOf(current.totalBars, clone.endBar)
        return project.copy(
            arrangement = current.copy(
                clips = current.clips + clone,
                totalBars = nextTotal
            )
        )
    }
}

class SplitArrangerClipCommand(
    private val clipId: String,
    private val splitBar: Int
) : PulseCommand {
    override val description: String = "Scinder le bloc"

    override fun apply(project: PulseForgeProject): PulseForgeProject {
        val current = project.resolvedArrangement()
        val clip = current.clips.firstOrNull { it.id == clipId } ?: return project
        if (splitBar <= clip.startBar || splitBar >= clip.endBar) return project

        val firstLen = splitBar - clip.startBar
        val secondLen = clip.endBar - splitBar

        val firstPart = clip.copy(lengthBars = firstLen)
        val secondPart = clip.copy(
            id = "c_${UUID.randomUUID().toString().take(8)}",
            startBar = splitBar,
            lengthBars = secondLen,
            offsetBars = clip.offsetBars + firstLen
        )

        val nextClips = current.clips.map { if (it.id == clipId) firstPart else it } + secondPart
        return project.copy(arrangement = current.copy(clips = nextClips))
    }
}

class ResizeArrangerClipCommand(
    private val clipId: String,
    private val newLengthBars: Int
) : PulseCommand {
    override val description: String = "Étirer / Redimensionner le bloc"

    override fun apply(project: PulseForgeProject): PulseForgeProject {
        val current = project.resolvedArrangement()
        val clip = current.clips.firstOrNull { it.id == clipId } ?: return project
        val safeLen = newLengthBars.coerceIn(1, 128)
        val updated = clip.copy(lengthBars = safeLen)
        val nextClips = current.clips.map { if (it.id == clipId) updated else it }
        val nextTotal = maxOf(current.totalBars, updated.endBar)
        return project.copy(arrangement = current.copy(clips = nextClips, totalBars = nextTotal))
    }
}

/**
 * "Seulement ici" : detaches a clip from its linked group by creating a deep clone
 * of its underlying pattern so edits to this clip never alter other blocks.
 */
class UnlinkArrangerClipCommand(
    private val clipId: String
) : PulseCommand {
    override val description: String = "Délier le bloc (Seulement ici)"

    override fun apply(project: PulseForgeProject): PulseForgeProject {
        val current = project.resolvedArrangement()
        val clip = current.clips.firstOrNull { it.id == clipId } ?: return project
        if (clip.patternId == null) {
            // MIDI or audio clip: simply clear group
            val updated = clip.copy(linkedGroupId = null)
            val nextClips = current.clips.map { if (it.id == clipId) updated else it }
            return project.copy(arrangement = current.copy(clips = nextClips))
        }

        val sourcePattern = project.patternById(clip.patternId) ?: return project
        val uniquePatternId = "p_${UUID.randomUUID().toString().take(6)}"
        val clonedPattern = sourcePattern.copy(
            id = uniquePatternId,
            name = "${sourcePattern.name} (unique)",
            channelSteps = sourcePattern.channelSteps.mapValues { (_, list) -> list.map { it.copy() } },
            channelNotes = sourcePattern.channelNotes.mapValues { (_, list) -> list.map { it.copy() } }
        )

        val updatedClip = clip.copy(
            patternId = clonedPattern.id,
            name = clonedPattern.name,
            linkedGroupId = null
        )

        return project.copy(
            patterns = project.patterns + clonedPattern,
            arrangement = current.copy(
                clips = current.clips.map { if (it.id == clipId) updatedClip else it }
            )
        )
    }
}

/**
 * Inserts [barsToInsert] empty bars at [atBar]. All subsequent sections and clips shift right.
 */
class InsertArrangerBarsCommand(
    private val atBar: Int,
    private val barsToInsert: Int
) : PulseCommand {
    override val description: String = "Insérer $barsToInsert mesure(s) à M${atBar + 1}"

    override fun apply(project: PulseForgeProject): PulseForgeProject {
        val current = project.resolvedArrangement()
        val shift = barsToInsert.coerceAtLeast(1)
        val safeAt = atBar.coerceAtLeast(0)

        val nextSections = current.sections.map { sec ->
            when {
                sec.startBar >= safeAt -> sec.copy(startBar = sec.startBar + shift)
                sec.endBar > safeAt -> sec.copy(lengthBars = sec.lengthBars + shift)
                else -> sec
            }
        }

        val nextClips = current.clips.map { clip ->
            when {
                clip.startBar >= safeAt -> clip.copy(startBar = clip.startBar + shift)
                clip.endBar > safeAt -> clip.copy(lengthBars = clip.lengthBars + shift)
                else -> clip
            }
        }

        val nextTotal = current.totalBars + shift
        val nextLoop = current.loopRegion.normalized(nextTotal)
        return project.copy(
            arrangement = current.copy(
                sections = nextSections,
                clips = nextClips,
                totalBars = nextTotal,
                loopRegion = nextLoop
            )
        )
    }
}

/**
 * Duplicates a section and all clips it contains, shifting subsequent content.
 */
class DuplicateArrangerSectionCommand(
    private val sectionId: String
) : PulseCommand {
    override val description: String = "Dupliquer la section"

    override fun apply(project: PulseForgeProject): PulseForgeProject {
        val current = project.resolvedArrangement()
        val sec = current.sections.firstOrNull { it.id == sectionId } ?: return project
        val shift = sec.lengthBars.coerceAtLeast(1)
        val insertPoint = sec.endBar

        // Shift sections after insertPoint
        val shiftedSections = current.sections.map { s ->
            if (s.startBar >= insertPoint) s.copy(startBar = s.startBar + shift) else s
        }
        val clonedSec = sec.copy(
            id = "s_${UUID.randomUUID().toString().take(6)}",
            name = "${sec.name} (copie)",
            startBar = insertPoint
        )

        // Shift clips after insertPoint and clone clips inside section
        val clonedClips = ArrayList<ArrangerClip>()
        val shiftedClips = current.clips.map { clip ->
            if (clip.startBar >= sec.startBar && clip.startBar < sec.endBar) {
                clonedClips.add(
                    clip.copy(
                        id = "c_${UUID.randomUUID().toString().take(8)}",
                        startBar = clip.startBar + shift
                    )
                )
            }
            if (clip.startBar >= insertPoint) clip.copy(startBar = clip.startBar + shift) else clip
        }

        val nextTotal = current.totalBars + shift
        return project.copy(
            arrangement = current.copy(
                sections = (shiftedSections + clonedSec).sortedBy { it.startBar },
                clips = shiftedClips + clonedClips,
                totalBars = nextTotal,
                loopRegion = current.loopRegion.normalized(nextTotal)
            )
        )
    }
}

class DoubleArrangerSectionCommand(
    private val sectionId: String
) : PulseCommand {
    override val description: String = "Doubler la section (x2)"

    override fun apply(project: PulseForgeProject): PulseForgeProject {
        val current = project.resolvedArrangement()
        val sec = current.sections.firstOrNull { it.id == sectionId } ?: return project
        val cmd = ResizeArrangerSectionCommand(sectionId, sec.lengthBars * 2)
        return cmd.apply(project)
    }
}

/**
 * Resizes a section to [targetLengthBars] (e.g. 8, 16, 32 bars) and shifts subsequent sections & clips.
 */
class ResizeArrangerSectionCommand(
    private val sectionId: String,
    private val targetLengthBars: Int
) : PulseCommand {
    override val description: String = "Passer la section à $targetLengthBars mesures"

    override fun apply(project: PulseForgeProject): PulseForgeProject {
        val current = project.resolvedArrangement()
        val sec = current.sections.firstOrNull { it.id == sectionId } ?: return project
        val safeLen = targetLengthBars.coerceIn(1, 128)
        val delta = safeLen - sec.lengthBars
        if (delta == 0) return project

        val oldEnd = sec.endBar
        val updatedSec = sec.copy(lengthBars = safeLen)

        val nextSections = current.sections.map { s ->
            when {
                s.id == sectionId -> updatedSec
                s.startBar >= oldEnd -> s.copy(startBar = (s.startBar + delta).coerceAtLeast(0))
                else -> s
            }
        }.sortedBy { it.startBar }

        val nextClips = current.clips.map { clip ->
            when {
                // If clip ends at or inside section and section expanded, optionally stretch
                clip.startBar >= sec.startBar && clip.endBar <= oldEnd && delta > 0 && clip.endBar == oldEnd ->
                    clip.copy(lengthBars = clip.lengthBars + delta)
                clip.startBar >= oldEnd -> clip.copy(startBar = (clip.startBar + delta).coerceAtLeast(0))
                else -> clip
            }
        }

        val nextTotal = maxOf(4, current.totalBars + delta)
        return project.copy(
            arrangement = current.copy(
                sections = nextSections,
                clips = nextClips,
                totalBars = nextTotal,
                loopRegion = current.loopRegion.normalized(nextTotal)
            )
        )
    }
}

class RenameArrangerSectionCommand(
    private val sectionId: String,
    private val newName: String,
    private val newKind: SectionKind? = null
) : PulseCommand {
    override val description: String = "Renommer la section"

    override fun apply(project: PulseForgeProject): PulseForgeProject {
        val current = project.resolvedArrangement()
        val cleanName = newName.trim().take(28).ifBlank { "Section" }
        val nextSections = current.sections.map { s ->
            if (s.id == sectionId) {
                s.copy(
                    name = cleanName,
                    kind = newKind ?: s.kind,
                    colorHex = (newKind ?: s.kind).colorHex
                )
            } else s
        }
        return project.copy(arrangement = current.copy(sections = nextSections))
    }
}

class DeleteArrangerSectionCommand(
    private val sectionId: String,
    private val removeContainedClips: Boolean = false
) : PulseCommand {
    override val description: String = "Supprimer la section"

    override fun apply(project: PulseForgeProject): PulseForgeProject {
        val current = project.resolvedArrangement()
        val sec = current.sections.firstOrNull { it.id == sectionId } ?: return project
        val remainingSections = current.sections.filterNot { it.id == sectionId }
        val remainingClips = if (removeContainedClips) {
            current.clips.filterNot { it.startBar >= sec.startBar && it.startBar < sec.endBar }
        } else {
            current.clips
        }
        return project.copy(
            arrangement = current.copy(
                sections = remainingSections,
                clips = remainingClips
            )
        )
    }
}
