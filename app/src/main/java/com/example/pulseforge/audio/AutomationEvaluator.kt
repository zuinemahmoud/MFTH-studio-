package com.example.pulseforge.audio

import com.example.pulseforge.model.AutomationLane
import com.example.pulseforge.model.AutomationLfoShape
import com.example.pulseforge.model.PulseForgeProject
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin

data class AutomationTargetDescriptor(
    val paramId: String,
    val label: String,
    val category: String,
    val channelId: String? = null
)

/**
 * Pure evaluator for automation breakpoint curves with tension + LFO modulation.
 */
object AutomationEvaluator {

    const val TARGET_TEMPO = "tempo"
    const val TARGET_MASTER_CUTOFF = "master.cutoff"
    const val TARGET_MASTER_DELAY_MIX = "master.delayMix"
    const val TARGET_MASTER_REVERB_MIX = "master.reverbMix"
    const val TARGET_MASTER_SATURATION = "master.saturation"

    fun channelVolumeParam(channelId: String) = "mix.$channelId.volume"
    fun channelPanParam(channelId: String) = "mix.$channelId.pan"
    fun channelCutoffParam(channelId: String) = "mix.$channelId.cutoff"
    fun channelEqLowParam(channelId: String) = "mix.$channelId.eqLow"
    fun channelEqMidParam(channelId: String) = "mix.$channelId.eqMid"
    fun channelEqHighParam(channelId: String) = "mix.$channelId.eqHigh"
    fun channelSatParam(channelId: String) = "mix.$channelId.saturation"
    fun channelSendDelayParam(channelId: String) = "mix.$channelId.sendDelay"
    fun channelSendReverbParam(channelId: String) = "mix.$channelId.sendReverb"

    fun buildTargetsForProject(project: PulseForgeProject): List<AutomationTargetDescriptor> {
        val list = mutableListOf(
            AutomationTargetDescriptor(TARGET_TEMPO, "Tempo (BPM)", "Master"),
            AutomationTargetDescriptor(TARGET_MASTER_CUTOFF, "Filtre Master", "Master"),
            AutomationTargetDescriptor(TARGET_MASTER_DELAY_MIX, "Mix Delay", "Bus FX"),
            AutomationTargetDescriptor(TARGET_MASTER_REVERB_MIX, "Mix Reverb", "Bus FX"),
            AutomationTargetDescriptor(TARGET_MASTER_SATURATION, "Sat. Master", "Master")
        )
        for (ch in project.channels) {
            val short = ch.drumType.shortLabel
            list += AutomationTargetDescriptor(channelVolumeParam(ch.id), "$short · Volume", ch.name, ch.id)
            list += AutomationTargetDescriptor(channelPanParam(ch.id), "$short · Pan", ch.name, ch.id)
            list += AutomationTargetDescriptor(channelCutoffParam(ch.id), "$short · Filtre", ch.name, ch.id)
            list += AutomationTargetDescriptor(channelEqLowParam(ch.id), "$short · EQ Basses", ch.name, ch.id)
            list += AutomationTargetDescriptor(channelEqMidParam(ch.id), "$short · EQ Médiums", ch.name, ch.id)
            list += AutomationTargetDescriptor(channelEqHighParam(ch.id), "$short · EQ Aigus", ch.name, ch.id)
            list += AutomationTargetDescriptor(channelSatParam(ch.id), "$short · Sat.", ch.name, ch.id)
            list += AutomationTargetDescriptor(channelSendDelayParam(ch.id), "$short · Delay", ch.name, ch.id)
            list += AutomationTargetDescriptor(channelSendReverbParam(ch.id), "$short · Reverb", ch.name, ch.id)
        }
        return list
    }

    /**
     * Evaluates an automation lane at [tick] within a loop of [loopLengthTicks].
     * Returns a normalized value in [0f..1f], or [Float.NaN] when disabled / empty.
     */
    fun evaluateLane(lane: AutomationLane, tick: Double, loopLengthTicks: Double): Float {
        if (!lane.enabled) return Float.NaN
        val hasPoints = lane.points.isNotEmpty()
        val hasLfo = lane.lfoShape != AutomationLfoShape.NONE && lane.lfoDepth > 0.001f
        if (!hasPoints && !hasLfo) return Float.NaN

        val safeLoop = loopLengthTicks.coerceAtLeast(PulseForgeProject.TICKS_PER_STEP.toDouble())
        val wrappedTick = ((tick % safeLoop) + safeLoop) % safeLoop

        var baseValue = if (hasPoints) {
            evaluatePoints(lane, wrappedTick)
        } else {
            lane.lfoCenter
        }

        if (hasLfo) {
            val beats = wrappedTick / PulseForgeProject.TICKS_PER_QUARTER.toDouble()
            val phase = (beats / lane.lfoRateBeats.coerceIn(0.25f, 8f).toDouble()) % 1.0
            val lfoWave = evaluateLfoShape(lane.lfoShape, phase.toFloat())
            baseValue += lfoWave * lane.lfoDepth * 0.5f
        }

        return baseValue.coerceIn(0f, 1f)
    }

    fun evaluateLfoShape(shape: AutomationLfoShape, phase: Float): Float {
        val p = ((phase % 1f) + 1f) % 1f
        return when (shape) {
            AutomationLfoShape.NONE -> 0f
            AutomationLfoShape.SINE -> sin(p * 2.0 * PI).toFloat()
            AutomationLfoShape.TRIANGLE -> {
                if (p < 0.25f) p * 4f
                else if (p < 0.75f) 2f - p * 4f
                else p * 4f - 4f
            }
            AutomationLfoShape.SAW -> (p * 2f) - 1f
            AutomationLfoShape.SQUARE -> if (p < 0.5f) 1f else -1f
        }
    }

    private fun evaluatePoints(lane: AutomationLane, tick: Double): Float {
        val pts = lane.points
        if (pts.size == 1) return pts[0].value.coerceIn(0f, 1f)
        if (tick <= pts.first().tick.toDouble()) return pts.first().value.coerceIn(0f, 1f)
        if (tick >= pts.last().tick.toDouble()) return pts.last().value.coerceIn(0f, 1f)

        var idx = 0
        while (idx < pts.size - 1 && pts[idx + 1].tick.toDouble() < tick) {
            idx++
        }
        val p0 = pts[idx]
        val p1 = pts[idx + 1]
        val span = (p1.tick - p0.tick).toDouble()
        if (span <= 0.0001) return p1.value.coerceIn(0f, 1f)

        val linearT = ((tick - p0.tick.toDouble()) / span).coerceIn(0.0, 1.0)
        val tension = p0.tension.coerceIn(-1f, 1f)
        val curvedT = if (abs(tension) < 0.001f) {
            linearT
        } else {
            val exponent = exp(tension.toDouble() * 2.2)
            linearT.pow(exponent)
        }
        return (p0.value + (p1.value - p0.value) * curvedT.toFloat()).coerceIn(0f, 1f)
    }

    fun formatValueForTarget(targetParam: String, normalized: Float): String {
        val n = normalized.coerceIn(0f, 1f)
        return when {
            targetParam == TARGET_TEMPO -> "${(40f + n * 200f).toInt()} BPM"
            targetParam.endsWith(".volume") -> {
                val db = (n * 54f) - 48f
                if (db <= -47.5f) "-∞" else "${"%.1f".format(db)} dB"
            }
            targetParam.endsWith(".pan") -> {
                val p = (n * 2f) - 1f
                when {
                    abs(p) < 0.04f -> "C"
                    p < 0f -> "G ${(-p * 100).toInt()}"
                    else -> "D ${(p * 100).toInt()}"
                }
            }
            targetParam.endsWith(".cutoff") -> {
                val hz = (60.0 * (18000.0 / 60.0).pow(n.toDouble())).toInt()
                if (hz >= 1000) "${"%.1f".format(hz / 1000f)} kHz" else "$hz Hz"
            }
            targetParam.contains(".eq") -> {
                val db = (n * 30f) - 15f
                "${if (db >= 0) "+" else ""}${"%.1f".format(db)} dB"
            }
            else -> "${(n * 100f).toInt()}%"
        }
    }
}
