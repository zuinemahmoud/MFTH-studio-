package com.example.pulseforge.commands

import com.example.pulseforge.model.NoteEvent
import com.example.pulseforge.model.PulseForgeProject

data class AddNoteCommand(
    val patternId: String,
    val channelId: String,
    val note: NoteEvent,
    override val description: String = "Ajouter une note"
) : PulseCommand {
    override fun apply(project: PulseForgeProject): PulseForgeProject {
        val updatedPatterns = project.patterns.map { pattern ->
            if (pattern.id != patternId) return@map pattern
            val notes = pattern.channelNotes[channelId].orEmpty().toMutableList()
            notes.add(note)
            pattern.copy(channelNotes = pattern.channelNotes + (channelId to notes))
        }
        return project.copy(patterns = updatedPatterns)
    }
}

data class RemoveNoteCommand(
    val patternId: String,
    val channelId: String,
    val midiNote: Int,
    val startTick: Long,
    override val description: String = "Supprimer une note"
) : PulseCommand {
    override fun apply(project: PulseForgeProject): PulseForgeProject {
        val updatedPatterns = project.patterns.map { pattern ->
            if (pattern.id != patternId) return@map pattern
            val notes = pattern.channelNotes[channelId].orEmpty().filterNot {
                it.midiNote == midiNote && abs(it.startTick - startTick) < 12
            }
            pattern.copy(channelNotes = pattern.channelNotes + (channelId to notes))
        }
        return project.copy(patterns = updatedPatterns)
    }
}

data class QuantizeNotesCommand(
    val patternId: String,
    val channelId: String,
    val gridTicks: Long = 24, // 16th note default
    override val description: String = "Quantifier les notes"
) : PulseCommand {
    override fun apply(project: PulseForgeProject): PulseForgeProject {
        val updatedPatterns = project.patterns.map { pattern ->
            if (pattern.id != patternId) return@map pattern
            val notes = pattern.channelNotes[channelId].orEmpty().map { n ->
                val quantizedStart = ((n.startTick + gridTicks / 2) / gridTicks) * gridTicks
                n.copy(startTick = quantizedStart.coerceAtLeast(0L))
            }
            pattern.copy(channelNotes = pattern.channelNotes + (channelId to notes))
        }
        return project.copy(patterns = updatedPatterns)
    }
}

data class TransposeNotesCommand(
    val patternId: String,
    val channelId: String,
    val semitones: Int,
    override val description: String = "Transposer le canal"
) : PulseCommand {
    override fun apply(project: PulseForgeProject): PulseForgeProject {
        val updatedPatterns = project.patterns.map { pattern ->
            if (pattern.id != patternId) return@map pattern
            val notes = pattern.channelNotes[channelId].orEmpty().map { n ->
                n.copy(midiNote = (n.midiNote + semitones).coerceIn(0, 127))
            }
            pattern.copy(channelNotes = pattern.channelNotes + (channelId to notes))
        }
        return project.copy(patterns = updatedPatterns)
    }
}

private fun abs(v: Long): Long = if (v < 0) -v else v
