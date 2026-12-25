package com.example.pulseforge.sequencer

import com.example.pulseforge.model.PulseForgeProject

/**
 * Lock-free flat primitive snapshot of the active pattern & channel states.
 * Built off the audio thread and atomically published to the engine via AtomicReference.
 */
class PatternSnapshot(
    val channelCount: Int,
    val stepCount: Int,
    val channelTypeOrdinals: IntArray,
    val channelVolumes: FloatArray,
    val channelPans: FloatArray,
    val channelMutedEffective: BooleanArray,
    val stepActive: BooleanArray,
    val stepVelocity: FloatArray,
    val stepProbability: FloatArray
) {
    fun stepIndex(channelIdx: Int, stepIdx: Int): Int = channelIdx * PulseForgeProject.MAX_STEPS + stepIdx

    companion object {
        fun fromProject(project: PulseForgeProject): PatternSnapshot {
            val channels = project.channels
            val pattern = project.activePattern
            val chCount = channels.size
            val stepCount = pattern.stepCount.coerceIn(1, PulseForgeProject.MAX_STEPS)
            val anySolo = channels.any { it.solo }

            val types = IntArray(chCount)
            val vols = FloatArray(chCount)
            val pans = FloatArray(chCount)
            val mutedEff = BooleanArray(chCount)

            val flatSize = chCount * PulseForgeProject.MAX_STEPS
            val active = BooleanArray(flatSize)
            val vel = FloatArray(flatSize)
            val prob = FloatArray(flatSize)

            for (c in 0 until chCount) {
                val ch = channels[c]
                types[c] = ch.drumType.ordinal
                vols[c] = ch.volume
                pans[c] = ch.pan
                mutedEff[c] = ch.muted || (anySolo && !ch.solo)

                val steps = pattern.channelSteps[ch.id]
                val base = c * PulseForgeProject.MAX_STEPS
                for (s in 0 until stepCount) {
                    val st = steps?.getOrNull(s)
                    if (st != null && st.active) {
                        active[base + s] = true
                        vel[base + s] = st.velocity
                        prob[base + s] = st.probability
                    } else {
                        prob[base + s] = 1f
                    }
                }
            }

            return PatternSnapshot(
                channelCount = chCount,
                stepCount = stepCount,
                channelTypeOrdinals = types,
                channelVolumes = vols,
                channelPans = pans,
                channelMutedEffective = mutedEff,
                stepActive = active,
                stepVelocity = vel,
                stepProbability = prob
            )
        }
    }
}
