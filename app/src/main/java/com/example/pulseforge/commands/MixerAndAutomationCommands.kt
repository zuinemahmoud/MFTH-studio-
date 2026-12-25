package com.example.pulseforge.commands

import com.example.pulseforge.model.AutomationLane
import com.example.pulseforge.model.AutomationLfoShape
import com.example.pulseforge.model.AutomationPoint
import com.example.pulseforge.model.MasterFxData
import com.example.pulseforge.model.MixerChannelData
import com.example.pulseforge.model.PulseForgeProject

/**
 * Updates mixer strip settings for a single channel through the unified command layer.
 * All fields are clamped to safe DSP bounds.
 */
data class UpdateMixerChannelCommand(
    val channelId: String,
    val transform: (MixerChannelData) -> MixerChannelData,
    override val description: String = "Régler le mixeur"
) : PulseCommand {
    override fun apply(project: PulseForgeProject): PulseForgeProject {
        val current = project.mixerFor(channelId)
        val raw = transform(current)
        val safe = raw.copy(
            channelId = channelId,
            gainDb = raw.gainDb.coerceIn(-48f, 6f),
            pan = raw.pan.coerceIn(-1f, 1f),
            eqLowDb = raw.eqLowDb.coerceIn(-15f, 15f),
            eqMidDb = raw.eqMidDb.coerceIn(-15f, 15f),
            eqHighDb = raw.eqHighDb.coerceIn(-15f, 15f),
            filterCutoffHz = raw.filterCutoffHz.coerceIn(60f, 18000f),
            filterResonance = raw.filterResonance.coerceIn(0f, 0.92f),
            filterMode = when (raw.filterMode.uppercase()) {
                "HP", "BP", "LP" -> raw.filterMode.uppercase()
                else -> "LP"
            },
            saturation = raw.saturation.coerceIn(0f, 1f),
            compThresholdDb = raw.compThresholdDb.coerceIn(-48f, 0f),
            compRatio = raw.compRatio.coerceIn(1f, 16f),
            compAttackMs = raw.compAttackMs.coerceIn(1f, 120f),
            compReleaseMs = raw.compReleaseMs.coerceIn(20f, 600f),
            sidechainSourceId = raw.sidechainSourceId?.takeIf { it.isNotBlank() && it != channelId },
            sidechainAmount = raw.sidechainAmount.coerceIn(0f, 1f),
            sendDelay = raw.sendDelay.coerceIn(0f, 1f),
            sendReverb = raw.sendReverb.coerceIn(0f, 1f)
        )
        val updatedList = if (project.mixer.any { it.channelId == channelId }) {
            project.mixer.map { if (it.channelId == channelId) safe else it }
        } else {
            project.mixer + safe
        }
        return project.copy(mixer = updatedList)
    }
}

data class ResetMixerChannelCommand(
    val channelId: String,
    override val description: String = "Réinitialiser la tranche mixeur"
) : PulseCommand {
    override fun apply(project: PulseForgeProject): PulseForgeProject {
        val reset = MixerChannelData(channelId = channelId)
        val updatedList = if (project.mixer.any { it.channelId == channelId }) {
            project.mixer.map { if (it.channelId == channelId) reset else it }
        } else {
            project.mixer + reset
        }
        return project.copy(mixer = updatedList)
    }
}

data class UpdateMasterFxCommand(
    val transform: (MasterFxData) -> MasterFxData,
    override val description: String = "Régler effets master / bus"
) : PulseCommand {
    override fun apply(project: PulseForgeProject): PulseForgeProject {
        val raw = transform(project.masterFx)
        val safe = raw.copy(
            delayDivision = if (raw.delayDivision in MasterFxData.DELAY_DIVISIONS) raw.delayDivision else "1/8D",
            delayFeedback = raw.delayFeedback.coerceIn(0f, 0.88f),
            delayMix = raw.delayMix.coerceIn(0f, 1f),
            delayToneHz = raw.delayToneHz.coerceIn(400f, 14000f),
            reverbSize = raw.reverbSize.coerceIn(0.05f, 0.96f),
            reverbDamping = raw.reverbDamping.coerceIn(0.05f, 0.95f),
            reverbMix = raw.reverbMix.coerceIn(0f, 1f),
            filterCutoffHz = raw.filterCutoffHz.coerceIn(60f, 18000f),
            filterResonance = raw.filterResonance.coerceIn(0f, 0.92f),
            compThresholdDb = raw.compThresholdDb.coerceIn(-48f, 0f),
            compRatio = raw.compRatio.coerceIn(1f, 16f),
            compAttackMs = raw.compAttackMs.coerceIn(1f, 120f),
            compReleaseMs = raw.compReleaseMs.coerceIn(20f, 600f),
            saturation = raw.saturation.coerceIn(0f, 1f)
        )
        return project.copy(masterFx = safe)
    }
}

data class UpsertAutomationLaneCommand(
    val lane: AutomationLane,
    override val description: String = "Modifier courbe d'automation"
) : PulseCommand {
    override fun apply(project: PulseForgeProject): PulseForgeProject {
        val safePoints = lane.points
            .map {
                AutomationPoint(
                    tick = it.tick.coerceAtLeast(0L),
                    value = it.value.coerceIn(0f, 1f),
                    tension = it.tension.coerceIn(-1f, 1f)
                )
            }
            .sortedBy { it.tick }
        val safeLane = lane.copy(
            points = safePoints,
            lfoRateBeats = lane.lfoRateBeats.coerceIn(0.25f, 8f),
            lfoDepth = lane.lfoDepth.coerceIn(0f, 1f),
            lfoCenter = lane.lfoCenter.coerceIn(0f, 1f)
        )
        val updated = if (project.automations.any { it.targetParam == safeLane.targetParam }) {
            project.automations.map { if (it.targetParam == safeLane.targetParam) safeLane else it }
        } else {
            project.automations + safeLane
        }
        return project.copy(automations = updated)
    }
}

data class DeleteAutomationLaneCommand(
    val targetParam: String,
    override val description: String = "Supprimer piste d'automation"
) : PulseCommand {
    override fun apply(project: PulseForgeProject): PulseForgeProject =
        project.copy(automations = project.automations.filterNot { it.targetParam == targetParam })
}

data class ClearAutomationLaneCommand(
    val targetParam: String,
    override val description: String = "Effacer points d'automation"
) : PulseCommand {
    override fun apply(project: PulseForgeProject): PulseForgeProject =
        project.copy(
            automations = project.automations.map { lane ->
                if (lane.targetParam == targetParam) {
                    lane.copy(points = emptyList(), lfoShape = AutomationLfoShape.NONE, lfoDepth = 0f)
                } else lane
            }
        )
}

data class ToggleAutomationLaneEnabledCommand(
    val targetParam: String,
    val enabled: Boolean,
    override val description: String = "Activer/désactiver automation"
) : PulseCommand {
    override fun apply(project: PulseForgeProject): PulseForgeProject =
        project.copy(
            automations = project.automations.map { lane ->
                if (lane.targetParam == targetParam) lane.copy(enabled = enabled) else lane
            }
        )
}

/**
 * Records a live knob/fader movement into the target automation lane, coalescing points
 * closer than [mergeTickTolerance] ticks so drag gestures produce clean editable curves.
 */
data class RecordAutomationPointCommand(
    val targetParam: String,
    val tick: Long,
    val normalizedValue: Float,
    val mergeTickTolerance: Long = 10L,
    override val description: String = "Enregistrer automation"
) : PulseCommand {
    override fun apply(project: PulseForgeProject): PulseForgeProject {
        val safeTick = tick.coerceAtLeast(0L)
        val safeVal = normalizedValue.coerceIn(0f, 1f)
        val existing = project.automations.firstOrNull { it.targetParam == targetParam }
        val basePoints = existing?.points.orEmpty()
        val kept = basePoints.filterNot { kotlin.math.abs(it.tick - safeTick) <= mergeTickTolerance }
        val nextPoints = (kept + AutomationPoint(safeTick, safeVal, 0f)).sortedBy { it.tick }
        val nextLane = (existing ?: AutomationLane(targetParam = targetParam)).copy(
            points = nextPoints,
            enabled = true
        )
        val updated = if (existing != null) {
            project.automations.map { if (it.targetParam == targetParam) nextLane else it }
        } else {
            project.automations + nextLane
        }
        return project.copy(automations = updated)
    }
}
