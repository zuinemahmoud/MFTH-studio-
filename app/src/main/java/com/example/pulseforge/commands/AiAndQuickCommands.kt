package com.example.pulseforge.commands

import com.example.pulseforge.model.AutomationLane
import com.example.pulseforge.model.AutomationPoint
import com.example.pulseforge.model.ChannelData
import com.example.pulseforge.model.ChannelKind
import com.example.pulseforge.model.NoteEvent
import com.example.pulseforge.model.PatternData
import com.example.pulseforge.model.PlaylistClip
import com.example.pulseforge.model.PulseForgeProject
import com.example.pulseforge.model.StepData
import com.example.pulseforge.model.SynthParams
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * Groups multiple [PulseCommand]s into one atomic mutation = ONE Undo step.
 * Used by AI responses and complex Quick Actions.
 */
data class CompositeCommand(
    val commands: List<PulseCommand>,
    override val description: String = "Action composée"
) : PulseCommand {
    override fun apply(project: PulseForgeProject): PulseForgeProject {
        var result = project
        for (cmd in commands) {
            result = cmd.apply(result)
        }
        return result
    }
}

data class CreatePatternCommand(
    val patternId: String,
    val name: String,
    val bars: Int = 1,
    val setActive: Boolean = true,
    override val description: String = "Créer un pattern"
) : PulseCommand {
    override fun apply(project: PulseForgeProject): PulseForgeProject {
        val cleanId = patternId.trim().ifEmpty { "p${project.patterns.size + 1}" }
        val stepCount = when (bars.coerceIn(1, 4)) {
            1 -> 16
            2 -> 32
            else -> 64
        }
        val existingIdx = project.patterns.indexOfFirst { it.id == cleanId }
        val baseSteps = project.channels.associate { ch ->
            ch.id to List(stepCount) { StepData() }
        }
        val newPattern = PatternData(
            id = cleanId,
            name = name.ifEmpty { cleanId.uppercase() },
            stepCount = stepCount,
            channelSteps = baseSteps
        )
        val updatedList = if (existingIdx >= 0) {
            project.patterns.toMutableList().also {
                it[existingIdx] = it[existingIdx].copy(
                    name = newPattern.name,
                    stepCount = stepCount
                )
            }
        } else {
            project.patterns + newPattern
        }
        return project.copy(
            patterns = updatedList,
            activePatternId = if (setActive) cleanId else project.activePatternId
        )
    }
}

data class SetChannelStepsCommand(
    val patternId: String,
    val channelId: String,
    val steps: List<StepData>,
    override val description: String = "Programmer les pas du canal"
) : PulseCommand {
    override fun apply(project: PulseForgeProject): PulseForgeProject {
        val targetPatternId = project.patterns.firstOrNull { it.id == patternId }?.id
            ?: project.activePatternId
        val updatedPatterns = project.patterns.map { pattern ->
            if (pattern.id != targetPatternId) return@map pattern
            val count = pattern.stepCount.coerceAtLeast(16)
            val normalized = List(count) { idx ->
                steps.getOrNull(idx)?.let {
                    StepData(
                        active = it.active,
                        velocity = it.velocity.coerceIn(0.05f, 1f),
                        probability = it.probability.coerceIn(0f, 1f)
                    )
                } ?: StepData()
            }
            pattern.copy(channelSteps = pattern.channelSteps + (channelId to normalized))
        }
        return project.copy(patterns = updatedPatterns)
    }
}

data class AddNotesBatchCommand(
    val patternId: String,
    val channelId: String,
    val notes: List<NoteEvent>,
    val replaceExisting: Boolean = false,
    override val description: String = "Ajouter des notes"
) : PulseCommand {
    override fun apply(project: PulseForgeProject): PulseForgeProject {
        val targetPatternId = project.patterns.firstOrNull { it.id == patternId }?.id
            ?: project.activePatternId
        // Ensure target channel exists (create synth channel if AI refers to "bass"/"lead"/etc.)
        val channels = if (project.channels.any { it.id == channelId }) {
            project.channels
        } else {
            project.channels + ChannelData(
                id = channelId,
                name = channelId.replaceFirstChar { it.uppercase() },
                kind = ChannelKind.POLY_SYNTH,
                colorHex = 0xFF00E5FF,
                volume = 0.78f,
                synthParams = SynthParams(presetName = channelId.replaceFirstChar { it.uppercase() })
            )
        }
        val updatedPatterns = project.patterns.map { pattern ->
            if (pattern.id != targetPatternId) return@map pattern
            val existing = if (replaceExisting) emptyList() else pattern.channelNotes[channelId].orEmpty()
            val cleaned = notes.map { n ->
                NoteEvent(
                    midiNote = n.midiNote.coerceIn(0, 127),
                    startTick = n.startTick.coerceAtLeast(0L),
                    durationTicks = n.durationTicks.coerceIn(1L, 1536L),
                    velocity = n.velocity.coerceIn(1, 127)
                )
            }
            pattern.copy(channelNotes = pattern.channelNotes + (channelId to (existing + cleaned)))
        }
        return project.copy(channels = channels, patterns = updatedPatterns)
    }
}

data class SetAutomationCommand(
    val targetParam: String,
    val points: List<AutomationPoint>,
    override val description: String = "Définir automation"
) : PulseCommand {
    override fun apply(project: PulseForgeProject): PulseForgeProject {
        val sorted = points
            .map { it.copy(tick = it.tick.coerceAtLeast(0L), tension = it.tension.coerceIn(-1f, 1f)) }
            .sortedBy { it.tick }
        val filtered = project.automations.filterNot { it.targetParam == targetParam }
        val updated = if (sorted.isEmpty()) filtered else filtered + AutomationLane(targetParam, sorted)
        return project.copy(automations = updated)
    }
}

data class PlaceClipCommand(
    val clipId: String,
    val patternId: String,
    val trackIndex: Int,
    val startBar: Int,
    val lengthBars: Int,
    override val description: String = "Placer un clip"
) : PulseCommand {
    override fun apply(project: PulseForgeProject): PulseForgeProject {
        val safeClip = PlaylistClip(
            id = clipId.ifEmpty { "clip_${trackIndex}_${startBar}" },
            patternId = patternId,
            trackIndex = trackIndex.coerceIn(0, 32),
            startBar = startBar.coerceAtLeast(1),
            lengthBars = lengthBars.coerceIn(1, 64)
        )
        val existingFiltered = project.clips.filterNot {
            it.id == safeClip.id || (it.trackIndex == safeClip.trackIndex && it.startBar == safeClip.startBar)
        }
        return project.copy(clips = existingFiltered + safeClip)
    }
}

data class SetChannelMutedExplicitCommand(
    val channelId: String,
    val muted: Boolean,
    override val description: String = "Définir mute"
) : PulseCommand {
    override fun apply(project: PulseForgeProject): PulseForgeProject =
        project.copy(
            channels = project.channels.map {
                if (it.id == channelId) it.copy(muted = muted) else it
            }
        )
}

data class SetSynthParamsCommand(
    val channelId: String,
    val synthParams: SynthParams,
    override val description: String = "Régler le synthétiseur"
) : PulseCommand {
    override fun apply(project: PulseForgeProject): PulseForgeProject {
        val exists = project.channels.any { it.id == channelId }
        val updatedChannels = if (exists) {
            project.channels.map { ch ->
                if (ch.id == channelId) ch.copy(synthParams = synthParams) else ch
            }
        } else {
            project.channels + ChannelData(
                id = channelId,
                name = synthParams.presetName.ifEmpty { channelId },
                kind = ChannelKind.POLY_SYNTH,
                colorHex = 0xFFFFAB00,
                synthParams = synthParams
            )
        }
        return project.copy(channels = updatedChannels)
    }
}

/**
 * Instant local algorithmic Quick Actions (zero network latency, single Undo step).
 */
data class HumanizePatternCommand(
    val patternId: String,
    val seed: Int = 42,
    override val description: String = "Humaniser les vélocités"
) : PulseCommand {
    override fun apply(project: PulseForgeProject): PulseForgeProject {
        val rng = Random(seed)
        val updatedPatterns = project.patterns.map { pat ->
            if (pat.id != patternId) return@map pat
            val newSteps = pat.channelSteps.mapValues { (_, list) ->
                list.map { st ->
                    if (!st.active) st
                    else {
                        val delta = (rng.nextFloat() - 0.5f) * 0.24f
                        st.copy(velocity = (st.velocity + delta).coerceIn(0.28f, 1.0f))
                    }
                }
            }
            val newNotes = pat.channelNotes.mapValues { (_, list) ->
                list.map { n ->
                    val vDelta = rng.nextInt(-14, 15)
                    val tDelta = rng.nextLong(-4L, 5L)
                    n.copy(
                        velocity = (n.velocity + vDelta).coerceIn(25, 127),
                        startTick = (n.startTick + tDelta).coerceAtLeast(0L)
                    )
                }
            }
            pat.copy(channelSteps = newSteps, channelNotes = newNotes)
        }
        return project.copy(patterns = updatedPatterns)
    }
}

data class RandomizeVelocitiesCommand(
    val patternId: String,
    val seed: Int = System.currentTimeMillis().toInt(),
    override val description: String = "Vélocités aléatoires"
) : PulseCommand {
    override fun apply(project: PulseForgeProject): PulseForgeProject {
        val rng = Random(seed)
        val updatedPatterns = project.patterns.map { pat ->
            if (pat.id != patternId) return@map pat
            val newSteps = pat.channelSteps.mapValues { (_, list) ->
                list.map { st ->
                    if (!st.active) st else st.copy(velocity = 0.35f + rng.nextFloat() * 0.65f)
                }
            }
            pat.copy(channelSteps = newSteps)
        }
        return project.copy(patterns = updatedPatterns)
    }
}

data class ReversePatternCommand(
    val patternId: String,
    override val description: String = "Inverser le pattern"
) : PulseCommand {
    override fun apply(project: PulseForgeProject): PulseForgeProject {
        val updatedPatterns = project.patterns.map { pat ->
            if (pat.id != patternId) return@map pat
            val newSteps = pat.channelSteps.mapValues { (_, list) ->
                list.reversed()
            }
            pat.copy(channelSteps = newSteps)
        }
        return project.copy(patterns = updatedPatterns)
    }
}

data class AddDrumFillCommand(
    val patternId: String,
    override val description: String = "Ajouter un fill"
) : PulseCommand {
    override fun apply(project: PulseForgeProject): PulseForgeProject {
        val updatedPatterns = project.patterns.map { pat ->
            if (pat.id != patternId) return@map pat
            val count = pat.stepCount
            val start = (count - 4).coerceAtLeast(0)
            val newSteps = pat.channelSteps.mapValues { (chId, list) ->
                val mut = list.toMutableList()
                when (chId) {
                    "snare" -> {
                        for (i in start until count) {
                            val ramp = 0.55f + ((i - start).toFloat() / 3f) * 0.45f
                            if (i in mut.indices) mut[i] = StepData(true, ramp.coerceIn(0.4f, 1f), 1f)
                        }
                    }
                    "clap" -> {
                        if (count - 1 in mut.indices) mut[count - 1] = StepData(true, 0.92f, 1f)
                    }
                    "rim" -> {
                        if (count - 2 in mut.indices) mut[count - 2] = StepData(true, 0.85f, 1f)
                    }
                }
                mut
            }
            pat.copy(channelSteps = newSteps)
        }
        return project.copy(patterns = updatedPatterns)
    }
}

data class DropCutCommand(
    val patternId: String,
    override val description: String = "Coupure avant drop"
) : PulseCommand {
    override fun apply(project: PulseForgeProject): PulseForgeProject {
        val updatedPatterns = project.patterns.map { pat ->
            if (pat.id != patternId) return@map pat
            val count = pat.stepCount
            val cutStart = (count - 2).coerceAtLeast(0)
            val newSteps = pat.channelSteps.mapValues { (_, list) ->
                list.mapIndexed { idx, st ->
                    if (idx >= cutStart) st.copy(active = false) else st
                }
            }
            pat.copy(channelSteps = newSteps)
        }
        return project.copy(patterns = updatedPatterns)
    }
}

data class StrumNotesCommand(
    val patternId: String,
    val tickOffset: Long = 6L,
    override val description: String = "Strum accords"
) : PulseCommand {
    override fun apply(project: PulseForgeProject): PulseForgeProject {
        val updatedPatterns = project.patterns.map { pat ->
            if (pat.id != patternId) return@map pat
            val newNotes = pat.channelNotes.mapValues { (_, list) ->
                val grouped = list.groupBy { it.startTick }
                grouped.flatMap { (_, chord) ->
                    if (chord.size <= 1) chord
                    else chord.sortedBy { it.midiNote }.mapIndexed { idx, note ->
                        note.copy(startTick = note.startTick + idx * tickOffset)
                    }
                }.sortedBy { it.startTick }
            }
            pat.copy(channelNotes = newNotes)
        }
        return project.copy(patterns = updatedPatterns)
    }
}

data class HalfDoubleTempoCommand(
    val factor: Float,
    override val description: String = if (factor >= 1f) "Double tempo" else "Demi tempo"
) : PulseCommand {
    override fun apply(project: PulseForgeProject): PulseForgeProject {
        val next = (project.bpm * factor).roundToInt().toFloat()
            .coerceIn(PulseForgeProject.MIN_BPM, PulseForgeProject.MAX_BPM)
        return project.copy(bpm = next)
    }
}
