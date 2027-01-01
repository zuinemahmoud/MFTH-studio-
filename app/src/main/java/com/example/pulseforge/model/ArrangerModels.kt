package com.example.pulseforge.model

import kotlinx.serialization.Serializable

/**
 * Schema role for each Arranger track, bridging existing studios (Drum/Synth/Score/Samples)
 * and preparing future dedicated studios (Bass, FX, Vocal).
 */
@Serializable
enum class TrackRole(val label: String, val studioHint: String, val colorHex: Long) {
    DRUM("Batterie", "Rack", 0xFFFF3366),
    BASS("Basse", "Partition", 0xFF00E5FF),
    SYNTH("Synthé", "Synthé", 0xFFB388FF),
    FX("FX", "Mixeur", 0xFFFFD600),
    VOCAL("Voix", "Samples", 0xFF00E676),
    AUDIO("Audio", "Samples", 0xFFFF9100)
}

@Serializable
enum class SectionKind(val label: String, val colorHex: Long) {
    INTRO("Intro", 0xFF4FC3F7),
    VERSE("Couplet", 0xFF66BB6A),
    BUILD("Montée", 0xFFFFB74D),
    CHORUS("Refrain / Drop", 0xFFFF5252),
    BREAK("Break", 0xFFAB47BC),
    BRIDGE("Pont", 0xFF26A69A),
    OUTRO("Outro", 0xFF78909C),
    CUSTOM("Section", 0xFF90A4AE)
}

@Serializable
enum class ArrangerClipKind(val label: String) {
    PATTERN("Pattern"),
    MIDI("MIDI"),
    AUDIO("Audio")
}

@Serializable
enum class ArrangerSnapMode(val label: String) {
    OFF("Libre"),
    BEAT("Temps"),
    BAR("Mesure")
}

@Serializable
data class ArrangerTrack(
    val id: String,
    val name: String,
    val role: TrackRole = TrackRole.DRUM,
    val channelId: String? = null,
    val volume: Float = 1.0f,
    val pan: Float = 0.0f,
    val muted: Boolean = false,
    val solo: Boolean = false,
    val mutedSectionIds: Set<String> = emptySet(),
    val colorHex: Long = role.colorHex
)

/**
 * Non-destructive clip placed on the Arranger timeline.
 * References patterns by [patternId] or audio samples by [sampleId] without duplicating
 * or altering the original studio data.
 */
@Serializable
data class ArrangerClip(
    val id: String,
    val trackId: String,
    val kind: ArrangerClipKind = ArrangerClipKind.PATTERN,
    val name: String,
    val startBar: Int,
    val lengthBars: Int,
    val offsetBars: Int = 0,
    val patternId: String? = null,
    val sourceChannelId: String? = null,
    val linkedGroupId: String? = null,
    val notes: List<NoteEvent> = emptyList(),
    val sampleId: String? = null,
    val audioFileName: String? = null,
    val audioSourceBpm: Float? = null,
    val loopContent: Boolean = true,
    val gain: Float = 1.0f,
    val muted: Boolean = false,
    val colorHex: Long? = null
) {
    val endBar: Int get() = startBar + lengthBars.coerceAtLeast(1)
}

@Serializable
data class ArrangerSection(
    val id: String,
    val name: String,
    val kind: SectionKind = SectionKind.CUSTOM,
    val startBar: Int,
    val lengthBars: Int,
    val colorHex: Long = kind.colorHex
) {
    val endBar: Int get() = startBar + lengthBars.coerceAtLeast(1)
}

@Serializable
data class ArrangerLoopRegion(
    val enabled: Boolean = false,
    val startBar: Int = 0,
    val endBar: Int = 4
) {
    fun normalized(maxBars: Int): ArrangerLoopRegion {
        val safeMax = maxBars.coerceAtLeast(1)
        val s = startBar.coerceIn(0, safeMax - 1)
        val e = endBar.coerceIn(s + 1, safeMax)
        return copy(startBar = s, endBar = e)
    }
}

@Serializable
data class ArrangerVersion(
    val id: String,
    val label: String,
    val clips: List<ArrangerClip> = emptyList(),
    val sections: List<ArrangerSection> = emptyList(),
    val totalBars: Int = 16,
    val savedAtEpochMs: Long = 0L
)

@Serializable
data class ArrangerState(
    val tracks: List<ArrangerTrack> = emptyList(),
    val clips: List<ArrangerClip> = emptyList(),
    val sections: List<ArrangerSection> = emptyList(),
    val totalBars: Int = 16,
    val loopRegion: ArrangerLoopRegion = ArrangerLoopRegion(),
    val snapMode: ArrangerSnapMode = ArrangerSnapMode.BAR,
    val playheadStartTick: Long = 0L,
    val activeVersionLabel: String = "A",
    val versions: List<ArrangerVersion> = emptyList()
) {
    fun effectiveTotalBars(): Int {
        val maxClipEnd = clips.maxOfOrNull { it.endBar } ?: 0
        val maxSecEnd = sections.maxOfOrNull { it.endBar } ?: 0
        val maxLoopEnd = if (loopRegion.enabled) loopRegion.endBar else 0
        return maxOf(totalBars, maxClipEnd, maxSecEnd, maxLoopEnd).coerceAtLeast(1)
    }

    fun sectionAtBar(bar: Int): ArrangerSection? =
        sections.firstOrNull { bar in it.startBar until it.endBar }

    companion object {
        fun ticksPerBeat(timeSignature: TimeSignature): Long {
            val den = timeSignature.denominator.coerceAtLeast(1)
            return ((PulseForgeProject.TICKS_PER_QUARTER * 4L) / den).coerceAtLeast(1L)
        }

        fun ticksPerBar(timeSignature: TimeSignature): Long {
            val num = timeSignature.numerator.coerceAtLeast(1)
            return num * ticksPerBeat(timeSignature)
        }

        fun inferRole(channel: ChannelData): TrackRole {
            val low = "${channel.id} ${channel.name}".lowercase()
            return when {
                channel.kind == ChannelKind.SAMPLER -> TrackRole.AUDIO
                "vox" in low || "voc" in low || "voix" in low -> TrackRole.VOCAL
                "fx" in low || "riser" in low || "sweep" in low || "impact" in low -> TrackRole.FX
                "bass" in low || "sub" in low || "808" in low && channel.kind == ChannelKind.POLY_SYNTH -> TrackRole.BASS
                channel.kind == ChannelKind.POLY_SYNTH -> TrackRole.SYNTH
                else -> TrackRole.DRUM
            }
        }

        /**
         * Builds a non-destructive Arranger state directly from the existing project channels
         * and Song Mode arrangement (or active pattern if Song Mode is empty).
         */
        fun fromProject(project: PulseForgeProject): ArrangerState {
            val tracks = project.channels.map { ch ->
                ArrangerTrack(
                    id = "trk_${ch.id}",
                    name = ch.name,
                    role = inferRole(ch),
                    channelId = ch.id,
                    volume = 1.0f,
                    pan = 0.0f,
                    muted = false,
                    solo = false,
                    colorHex = ch.colorHex
                )
            }
            val sourcePatterns = project.resolvedSongPatterns()
            val clips = ArrayList<ArrangerClip>()
            val sections = ArrayList<ArrangerSection>()
            var cursorBar = 0
            val stepsPerBar = (project.timeSignature.numerator * 16 / project.timeSignature.denominator.coerceAtLeast(1))
                .coerceAtLeast(4)

            sourcePatterns.forEachIndexed { idx, pattern ->
                val bars = pattern.barsCount(stepsPerBar).coerceAtLeast(1)
                val secKind = when {
                    sourcePatterns.size == 1 -> SectionKind.CHORUS
                    idx == 0 -> SectionKind.INTRO
                    idx == sourcePatterns.lastIndex -> SectionKind.OUTRO
                    else -> SectionKind.VERSE
                }
                sections.add(
                    ArrangerSection(
                        id = "sec_${idx + 1}",
                        name = if (sourcePatterns.size == 1) pattern.name else "${secKind.label} ${idx + 1}",
                        kind = secKind,
                        startBar = cursorBar,
                        lengthBars = bars,
                        colorHex = secKind.colorHex
                    )
                )
                project.channels.forEach { ch ->
                    val hasSteps = pattern.channelSteps[ch.id]?.any { it.active } == true
                    val hasNotes = !pattern.channelNotes[ch.id].isNullOrEmpty()
                    if (hasSteps || hasNotes) {
                        clips.add(
                            ArrangerClip(
                                id = "clip_${ch.id}_${idx + 1}",
                                trackId = "trk_${ch.id}",
                                kind = if (hasSteps) ArrangerClipKind.PATTERN else ArrangerClipKind.MIDI,
                                name = pattern.name,
                                startBar = cursorBar,
                                lengthBars = bars,
                                patternId = if (hasSteps) pattern.id else null,
                                sourceChannelId = ch.id,
                                linkedGroupId = if (hasSteps) "grp_${pattern.id}_${ch.id}" else null,
                                notes = if (!hasSteps && hasNotes) pattern.channelNotes[ch.id].orEmpty() else emptyList(),
                                colorHex = ch.colorHex
                            )
                        )
                    }
                }
                cursorBar += bars
            }

            return ArrangerState(
                tracks = tracks,
                clips = clips,
                sections = sections,
                totalBars = maxOf(cursorBar, 16),
                loopRegion = ArrangerLoopRegion(enabled = false, startBar = 0, endBar = maxOf(cursorBar, 4))
            )
        }
    }
}
