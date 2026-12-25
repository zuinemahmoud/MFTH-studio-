package com.example.pulseforge.commands

import com.example.pulseforge.model.PulseForgeProject
import com.example.pulseforge.model.StepData

/**
 * Single command interface used by UI, Quick Actions, and (in Phase 3) AI actions.
 * Every mutation to [PulseForgeProject] flows through [CommandManager].
 */
sealed interface PulseCommand {
    val description: String

    fun apply(project: PulseForgeProject): PulseForgeProject
}

data class ToggleStepCommand(
    val patternId: String,
    val channelId: String,
    val stepIndex: Int,
    override val description: String = "Basculer le pas"
) : PulseCommand {
    override fun apply(project: PulseForgeProject): PulseForgeProject {
        return updatePatternStep(project, patternId, channelId, stepIndex) { current ->
            val nextActive = !current.active
            current.copy(
                active = nextActive,
                velocity = if (nextActive && current.velocity <= 0.05f) 0.85f else current.velocity
            )
        }
    }
}

data class SetStepDetailsCommand(
    val patternId: String,
    val channelId: String,
    val stepIndex: Int,
    val active: Boolean,
    val velocity: Float,
    val probability: Float,
    override val description: String = "Modifier le pas"
) : PulseCommand {
    override fun apply(project: PulseForgeProject): PulseForgeProject {
        return updatePatternStep(project, patternId, channelId, stepIndex) {
            StepData(
                active = active,
                velocity = velocity.coerceIn(0.05f, 1.0f),
                probability = probability.coerceIn(0.0f, 1.0f)
            )
        }
    }
}

data class SetPatternStepCountCommand(
    val patternId: String,
    val stepCount: Int,
    override val description: String = "Longueur du pattern"
) : PulseCommand {
    override fun apply(project: PulseForgeProject): PulseForgeProject {
        val validCount = when {
            stepCount <= 16 -> 16
            stepCount <= 32 -> 32
            else -> 64
        }
        val updatedPatterns = project.patterns.map { pattern ->
            if (pattern.id != patternId) return@map pattern
            val oldCount = pattern.stepCount.coerceAtLeast(1)
            val expandedSteps = pattern.channelSteps.mapValues { (_, list) ->
                List(validCount) { idx ->
                    when {
                        idx < list.size -> list[idx]
                        validCount > oldCount && list.isNotEmpty() -> list[idx % list.size]
                        else -> StepData()
                    }
                }
            }
            pattern.copy(stepCount = validCount, channelSteps = expandedSteps)
        }
        return project.copy(patterns = updatedPatterns)
    }
}

data class ClearPatternCommand(
    val patternId: String,
    override val description: String = "Vider le pattern"
) : PulseCommand {
    override fun apply(project: PulseForgeProject): PulseForgeProject {
        val updatedPatterns = project.patterns.map { pattern ->
            if (pattern.id != patternId) return@map pattern
            val cleared = pattern.channelSteps.mapValues { (_, list) ->
                List(pattern.stepCount) { StepData(active = false, velocity = list.getOrNull(it)?.velocity ?: 0.85f, probability = 1.0f) }
            }
            pattern.copy(channelSteps = cleared)
        }
        return project.copy(patterns = updatedPatterns)
    }
}

data class SetTempoCommand(
    val bpm: Float,
    override val description: String = "Modifier le tempo"
) : PulseCommand {
    override fun apply(project: PulseForgeProject): PulseForgeProject =
        project.copy(bpm = bpm.coerceIn(PulseForgeProject.MIN_BPM, PulseForgeProject.MAX_BPM))
}

data class SetSwingCommand(
    val swing: Float,
    override val description: String = "Modifier le swing"
) : PulseCommand {
    override fun apply(project: PulseForgeProject): PulseForgeProject =
        project.copy(swing = swing.coerceIn(0f, PulseForgeProject.MAX_SWING))
}

data class SetMetronomeCommand(
    val enabled: Boolean,
    override val description: String = "Basculer le métronome"
) : PulseCommand {
    override fun apply(project: PulseForgeProject): PulseForgeProject =
        project.copy(metronomeEnabled = enabled)
}

data class SetMasterVolumeCommand(
    val volume: Float,
    override val description: String = "Volume master"
) : PulseCommand {
    override fun apply(project: PulseForgeProject): PulseForgeProject =
        project.copy(masterVolume = volume.coerceIn(0f, 1.25f))
}

data class SetChannelVolumeCommand(
    val channelId: String,
    val volume: Float,
    override val description: String = "Volume du canal"
) : PulseCommand {
    override fun apply(project: PulseForgeProject): PulseForgeProject =
        project.copy(
            channels = project.channels.map {
                if (it.id == channelId) it.copy(volume = volume.coerceIn(0f, 1.25f)) else it
            }
        )
}

data class SetChannelPanCommand(
    val channelId: String,
    val pan: Float,
    override val description: String = "Panoramique du canal"
) : PulseCommand {
    override fun apply(project: PulseForgeProject): PulseForgeProject =
        project.copy(
            channels = project.channels.map {
                if (it.id == channelId) it.copy(pan = pan.coerceIn(-1f, 1f)) else it
            }
        )
}

data class ToggleChannelMuteCommand(
    val channelId: String,
    override val description: String = "Mute canal"
) : PulseCommand {
    override fun apply(project: PulseForgeProject): PulseForgeProject =
        project.copy(
            channels = project.channels.map {
                if (it.id == channelId) it.copy(muted = !it.muted) else it
            }
        )
}

data class ToggleChannelSoloCommand(
    val channelId: String,
    override val description: String = "Solo canal"
) : PulseCommand {
    override fun apply(project: PulseForgeProject): PulseForgeProject =
        project.copy(
            channels = project.channels.map {
                if (it.id == channelId) it.copy(solo = !it.solo) else it
            }
        )
}

data class RenameProjectCommand(
    val name: String,
    override val description: String = "Renommer le projet"
) : PulseCommand {
    override fun apply(project: PulseForgeProject): PulseForgeProject =
        project.copy(name = name.trim().ifEmpty { "Session Sans Titre" }.take(48))
}

data class ReplaceProjectCommand(
    val newProject: PulseForgeProject,
    override val description: String = "Charger un projet"
) : PulseCommand {
    override fun apply(project: PulseForgeProject): PulseForgeProject = newProject
}

private fun updatePatternStep(
    project: PulseForgeProject,
    patternId: String,
    channelId: String,
    stepIndex: Int,
    transform: (StepData) -> StepData
): PulseForgeProject {
    if (stepIndex < 0 || stepIndex >= PulseForgeProject.MAX_STEPS) return project
    val updatedPatterns = project.patterns.map { pattern ->
        if (pattern.id != patternId) return@map pattern
        val targetSize = pattern.stepCount.coerceAtLeast(stepIndex + 1)
        val existing = pattern.channelSteps[channelId] ?: List(targetSize) { StepData() }
        val mutable = MutableList(targetSize) { idx -> existing.getOrNull(idx) ?: StepData() }
        mutable[stepIndex] = transform(mutable[stepIndex])
        pattern.copy(channelSteps = pattern.channelSteps + (channelId to mutable))
    }
    return project.copy(patterns = updatedPatterns)
}
