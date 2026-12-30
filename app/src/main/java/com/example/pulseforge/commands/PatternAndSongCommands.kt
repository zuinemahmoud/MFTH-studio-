package com.example.pulseforge.commands

import com.example.pulseforge.model.PlaybackScope
import com.example.pulseforge.model.PulseForgeProject
import java.util.UUID

class SelectActivePatternCommand(
    private val patternId: String
) : PulseCommand {
    override val description: String = "Changer de pattern"

    override fun apply(project: PulseForgeProject): PulseForgeProject {
        if (project.patterns.none { it.id == patternId }) return project
        return project.copy(activePatternId = patternId)
    }
}

class DuplicatePatternCommand(
    private val sourcePatternId: String,
    private val newPatternId: String = "p_${UUID.randomUUID().toString().take(6)}"
) : PulseCommand {
    override val description: String = "Dupliquer le pattern"

    override fun apply(project: PulseForgeProject): PulseForgeProject {
        val source = project.patterns.firstOrNull { it.id == sourcePatternId } ?: return project
        val clone = source.copy(
            id = newPatternId,
            name = "${source.name} (copie)",
            channelSteps = source.channelSteps.mapValues { (_, steps) -> steps.map { it.copy() } },
            channelNotes = source.channelNotes.mapValues { (_, notes) -> notes.map { it.copy() } }
        )
        return project.copy(
            patterns = project.patterns + clone,
            activePatternId = clone.id
        )
    }
}

class RenamePatternCommand(
    private val patternId: String,
    private val newName: String
) : PulseCommand {
    override val description: String = "Renommer le pattern"

    override fun apply(project: PulseForgeProject): PulseForgeProject {
        val clean = newName.trim().take(28)
        if (clean.isEmpty()) return project
        val updated = project.patterns.map { p ->
            if (p.id == patternId) p.copy(name = clean) else p
        }
        return project.copy(patterns = updated)
    }
}

class DeletePatternCommand(
    private val patternId: String
) : PulseCommand {
    override val description: String = "Supprimer le pattern"

    override fun apply(project: PulseForgeProject): PulseForgeProject {
        if (project.patterns.size <= 1) return project
        val remaining = project.patterns.filterNot { it.id == patternId }
        if (remaining.size == project.patterns.size) return project
        val nextActive = if (project.activePatternId == patternId) remaining.first().id else project.activePatternId
        val nextSong = project.songArrangement.filterNot { it == patternId }
        return project.copy(
            patterns = remaining,
            activePatternId = nextActive,
            songArrangement = nextSong
        )
    }
}

class AddPatternToSongCommand(
    private val patternId: String
) : PulseCommand {
    override val description: String = "Ajouter au Song"

    override fun apply(project: PulseForgeProject): PulseForgeProject {
        if (project.patterns.none { it.id == patternId }) return project
        if (project.songArrangement.size >= 32) return project
        return project.copy(songArrangement = project.songArrangement + patternId)
    }
}

class RemoveSongSectionCommand(
    private val index: Int
) : PulseCommand {
    override val description: String = "Retirer section du Song"

    override fun apply(project: PulseForgeProject): PulseForgeProject {
        if (index !in project.songArrangement.indices) return project
        val next = project.songArrangement.toMutableList().apply { removeAt(index) }
        return project.copy(songArrangement = next)
    }
}

class MoveSongSectionCommand(
    private val fromIndex: Int,
    private val toIndex: Int
) : PulseCommand {
    override val description: String = "Réordonner le Song"

    override fun apply(project: PulseForgeProject): PulseForgeProject {
        val list = project.songArrangement
        if (fromIndex !in list.indices || toIndex !in list.indices || fromIndex == toIndex) return project
        val mutable = list.toMutableList()
        val item = mutable.removeAt(fromIndex)
        mutable.add(toIndex, item)
        return project.copy(songArrangement = mutable)
    }
}

class ClearSongArrangementCommand : PulseCommand {
    override val description: String = "Vider l'arrangement Song"

    override fun apply(project: PulseForgeProject): PulseForgeProject =
        project.copy(songArrangement = emptyList())
}

class SetPlaybackScopeCommand(
    private val scope: PlaybackScope
) : PulseCommand {
    override val description: String = "Mode ${scope.label}"

    override fun apply(project: PulseForgeProject): PulseForgeProject =
        project.copy(playbackScope = scope)
}
