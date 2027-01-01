package com.example.pulseforge.model

import com.example.pulseforge.audio.AutomationEvaluator
import java.util.UUID

/**
 * Song structure templates for Lot 4 ("Construire vite").
 */
@kotlinx.serialization.Serializable
enum class ArrangerTemplateKind(
    val label: String,
    val description: String,
    val defaultBpmHint: String
) {
    POP("Pop", "Intro, Couplet, Refrain, Couplet 2, Refrain 2, Pont, Refrain final, Outro", "110–124 BPM"),
    DEEP_HOUSE("Deep House", "Intro groove, Couplet, Montée, Drop, Break, Montée 2, Drop 2, Outro", "120–126 BPM"),
    UK_GARAGE("UK Garage", "Intro perc, Verse, Build, 2-Step Drop, Breakdown, Drop 2, Outro", "130–136 BPM"),
    LOUNGE("Lounge", "Intro ambiant, Thème A, Pause, Thème B, Pont doux, Thème A, Outro", "85–102 BPM"),
    EMPTY("Vide", "Grille vierge de 32 mesures avec vos pistes existantes", "Libre")
}

@kotlinx.serialization.Serializable
data class TemplateSectionSpec(
    val name: String,
    val kind: SectionKind,
    val lengthBars: Int,
    val activeRoles: Set<TrackRole>
)

@kotlinx.serialization.Serializable
enum class ArrangerTransitionKind(val label: String, val colorHex: Long) {
    FILL("Fill", 0xFFFFB74D),
    RISER("Montée", 0xFFAB47BC),
    CRASH("Crash", 0xFFFF5252),
    FADE_IN("Fondu entrée", 0xFF4FC3F7),
    FADE_OUT("Fondu sortie", 0xFF78909C)
}

data class ArrangerTransitionSuggestion(
    val id: String,
    val kind: ArrangerTransitionKind,
    val atBar: Int,
    val lengthBars: Int,
    val sectionId: String?,
    val title: String,
    val detail: String,
    val targetTrackId: String? = null,
    val targetChannelId: String? = null
)

data class GeneratedArrangementPreview(
    val template: ArrangerTemplateKind,
    val title: String,
    val summary: String,
    val tracks: List<ArrangerTrack>,
    val sections: List<ArrangerSection>,
    val clips: List<ArrangerClip>,
    val totalBars: Int
)

/**
 * Pure, deterministic generator for templates, Loop-to-Song proposals, and transition suggestions.
 * Non-destructive: never alters or removes existing studio patterns or samples.
 */
object ArrangerGenerator {

    private val ALL_ROLES = TrackRole.entries.toSet()

    fun sectionSpecsFor(template: ArrangerTemplateKind): List<TemplateSectionSpec> = when (template) {
        ArrangerTemplateKind.POP -> listOf(
            TemplateSectionSpec("Intro", SectionKind.INTRO, 8, setOf(TrackRole.SYNTH, TrackRole.VOCAL, TrackRole.FX)),
            TemplateSectionSpec("Couplet 1", SectionKind.VERSE, 16, setOf(TrackRole.DRUM, TrackRole.BASS, TrackRole.VOCAL)),
            TemplateSectionSpec("Refrain 1", SectionKind.CHORUS, 16, ALL_ROLES),
            TemplateSectionSpec("Couplet 2", SectionKind.VERSE, 16, setOf(TrackRole.DRUM, TrackRole.BASS, TrackRole.SYNTH, TrackRole.VOCAL)),
            TemplateSectionSpec("Refrain 2", SectionKind.CHORUS, 16, ALL_ROLES),
            TemplateSectionSpec("Pont", SectionKind.BRIDGE, 8, setOf(TrackRole.SYNTH, TrackRole.VOCAL, TrackRole.FX)),
            TemplateSectionSpec("Refrain final", SectionKind.CHORUS, 16, ALL_ROLES),
            TemplateSectionSpec("Outro", SectionKind.OUTRO, 8, setOf(TrackRole.SYNTH, TrackRole.FX))
        )
        ArrangerTemplateKind.DEEP_HOUSE -> listOf(
            TemplateSectionSpec("Intro", SectionKind.INTRO, 8, setOf(TrackRole.DRUM, TrackRole.FX)),
            TemplateSectionSpec("Couplet", SectionKind.VERSE, 16, setOf(TrackRole.DRUM, TrackRole.BASS)),
            TemplateSectionSpec("Montée", SectionKind.BUILD, 8, setOf(TrackRole.DRUM, TrackRole.SYNTH, TrackRole.FX)),
            TemplateSectionSpec("Drop 1", SectionKind.CHORUS, 16, ALL_ROLES),
            TemplateSectionSpec("Break", SectionKind.BREAK, 8, setOf(TrackRole.SYNTH, TrackRole.VOCAL, TrackRole.FX)),
            TemplateSectionSpec("Montée 2", SectionKind.BUILD, 8, setOf(TrackRole.DRUM, TrackRole.SYNTH, TrackRole.FX)),
            TemplateSectionSpec("Drop 2", SectionKind.CHORUS, 16, ALL_ROLES),
            TemplateSectionSpec("Outro", SectionKind.OUTRO, 16, setOf(TrackRole.DRUM, TrackRole.FX))
        )
        ArrangerTemplateKind.UK_GARAGE -> listOf(
            TemplateSectionSpec("Intro", SectionKind.INTRO, 8, setOf(TrackRole.DRUM, TrackRole.VOCAL)),
            TemplateSectionSpec("Couplet", SectionKind.VERSE, 16, setOf(TrackRole.DRUM, TrackRole.BASS, TrackRole.VOCAL)),
            TemplateSectionSpec("Montée", SectionKind.BUILD, 8, setOf(TrackRole.DRUM, TrackRole.FX, TrackRole.VOCAL)),
            TemplateSectionSpec("Drop 1", SectionKind.CHORUS, 16, ALL_ROLES),
            TemplateSectionSpec("Break", SectionKind.BREAK, 8, setOf(TrackRole.BASS, TrackRole.SYNTH, TrackRole.VOCAL)),
            TemplateSectionSpec("Drop 2", SectionKind.CHORUS, 16, ALL_ROLES),
            TemplateSectionSpec("Outro", SectionKind.OUTRO, 8, setOf(TrackRole.DRUM))
        )
        ArrangerTemplateKind.LOUNGE -> listOf(
            TemplateSectionSpec("Intro", SectionKind.INTRO, 8, setOf(TrackRole.SYNTH, TrackRole.FX)),
            TemplateSectionSpec("Thème A", SectionKind.VERSE, 16, setOf(TrackRole.DRUM, TrackRole.BASS, TrackRole.SYNTH)),
            TemplateSectionSpec("Break", SectionKind.BREAK, 8, setOf(TrackRole.SYNTH, TrackRole.VOCAL)),
            TemplateSectionSpec("Thème B", SectionKind.CHORUS, 16, ALL_ROLES),
            TemplateSectionSpec("Pont", SectionKind.BRIDGE, 8, setOf(TrackRole.BASS, TrackRole.SYNTH, TrackRole.FX)),
            TemplateSectionSpec("Thème A2", SectionKind.CHORUS, 16, setOf(TrackRole.DRUM, TrackRole.BASS, TrackRole.SYNTH, TrackRole.VOCAL)),
            TemplateSectionSpec("Outro", SectionKind.OUTRO, 12, setOf(TrackRole.SYNTH, TrackRole.FX))
        )
        ArrangerTemplateKind.EMPTY -> emptyList()
    }

    fun buildTracksFromProject(project: PulseForgeProject): List<ArrangerTrack> {
        val existing = project.resolvedArrangement().tracks
        if (existing.isNotEmpty()) return existing
        return project.channels.map { ch ->
            ArrangerTrack(
                id = "trk_${ch.id}",
                name = ch.name,
                role = ArrangerState.inferRole(ch),
                channelId = ch.id,
                colorHex = ch.colorHex
            )
        }
    }

    /**
     * Generates a template preview using existing tracks and (optionally) a chosen loop pattern.
     */
    fun buildFromTemplate(
        project: PulseForgeProject,
        template: ArrangerTemplateKind,
        sourcePatternId: String? = null
    ): GeneratedArrangementPreview {
        val tracks = buildTracksFromProject(project)
        val specs = sectionSpecsFor(template)
        if (template == ArrangerTemplateKind.EMPTY || specs.isEmpty()) {
            return GeneratedArrangementPreview(
                template = template,
                title = "Arrangement vide",
                summary = "${tracks.size} pistes prêtes · 32 mesures vierges (patterns intacts).",
                tracks = tracks,
                sections = emptyList(),
                clips = emptyList(),
                totalBars = 32
            )
        }

        val pattern = sourcePatternId?.let { project.patternById(it) } ?: project.activePattern
        val sections = ArrayList<ArrangerSection>(specs.size)
        val clips = ArrayList<ArrangerClip>(specs.size * tracks.size)
        var cursorBar = 0

        val activeChannelsInPattern = project.channels.filter { ch ->
            pattern.channelSteps[ch.id]?.any { it.active } == true || !pattern.channelNotes[ch.id].isNullOrEmpty()
        }
        val fallbackChannelIds = activeChannelsInPattern.map { it.id }.toSet()

        specs.forEachIndexed { sIdx, spec ->
            val secId = "sec_${template.name.lowercase()}_${sIdx + 1}"
            sections.add(
                ArrangerSection(
                    id = secId,
                    name = spec.name,
                    kind = spec.kind,
                    startBar = cursorBar,
                    lengthBars = spec.lengthBars,
                    colorHex = spec.kind.colorHex
                )
            )
            val isEnergyPeak = spec.kind == SectionKind.CHORUS
            tracks.forEachIndexed { tIdx, trk ->
                val roleMatch = trk.role in spec.activeRoles
                val channelId = trk.channelId
                val hasPatternContent = if (sourcePatternId != null) {
                    channelId == null || channelId in fallbackChannelIds
                } else {
                    channelId != null && (
                        pattern.channelSteps[channelId]?.any { it.active } == true ||
                            !pattern.channelNotes[channelId].isNullOrEmpty()
                        )
                }

                // Smart layering for Loop→Song when user only has a drum loop:
                // intro brings kick/perc lightly, verse builds groove, chorus/drop plays all active tracks
                val includeForSection = when {
                    !roleMatch -> false
                    sourcePatternId == null -> hasPatternContent
                    spec.kind == SectionKind.INTRO -> tIdx % 2 == 0 && hasPatternContent
                    spec.kind == SectionKind.OUTRO -> tIdx % 2 == 0 && hasPatternContent
                    spec.kind == SectionKind.BREAK || spec.kind == SectionKind.BRIDGE -> (trk.role != TrackRole.DRUM || tIdx == 0) && hasPatternContent
                    else -> hasPatternContent
                }

                if (includeForSection) {
                    val hasSteps = channelId != null && pattern.channelSteps[channelId]?.any { it.active } == true
                    val hasNotes = channelId != null && !pattern.channelNotes[channelId].isNullOrEmpty()
                    clips.add(
                        ArrangerClip(
                            id = "c_${template.name.lowercase()}_${sIdx}_${tIdx}_${UUID.randomUUID().toString().take(4)}",
                            trackId = trk.id,
                            kind = if (hasSteps || !hasNotes) ArrangerClipKind.PATTERN else ArrangerClipKind.MIDI,
                            name = pattern.name,
                            startBar = cursorBar,
                            lengthBars = spec.lengthBars,
                            patternId = if (hasSteps || !hasNotes) pattern.id else null,
                            sourceChannelId = channelId,
                            linkedGroupId = "grp_${pattern.id}_${channelId ?: trk.id}",
                            notes = if (!hasSteps && hasNotes) pattern.channelNotes[channelId].orEmpty() else emptyList(),
                            loopContent = true,
                            gain = if (isEnergyPeak) 1.0f else 0.92f,
                            colorHex = trk.colorHex
                        )
                    )
                }
            }
            cursorBar += spec.lengthBars
        }

        val totalSeconds = (cursorBar * project.timeSignature.numerator * 60.0) / project.bpm.coerceAtLeast(40f)
        val mm = (totalSeconds / 60.0).toInt().toString().padStart(2, '0')
        val ss = (totalSeconds % 60.0).toInt().toString().padStart(2, '0')
        return GeneratedArrangementPreview(
            template = template,
            title = if (sourcePatternId != null) "Boucle « ${pattern.name} » → ${template.label}" else "Modèle ${template.label}",
            summary = "${sections.size} sections · $cursorBar mesures (~$mm:$ss) · ${clips.size} blocs liés non-destructifs.",
            tracks = tracks,
            sections = sections,
            clips = clips,
            totalBars = cursorBar
        )
    }

    /**
     * Suggests non-intrusive transitions based on actual song sections. Never forced.
     */
    fun suggestTransitions(project: PulseForgeProject): List<ArrangerTransitionSuggestion> {
        val arr = project.resolvedArrangement()
        if (arr.sections.isEmpty()) return emptyList()
        val suggestions = ArrayList<ArrangerTransitionSuggestion>()
        val drumTrack = arr.tracks.firstOrNull { it.role == TrackRole.DRUM } ?: arr.tracks.firstOrNull()
        val fxTrack = arr.tracks.firstOrNull { it.role == TrackRole.FX } ?: drumTrack
        val snareOrClapCh = project.channels.firstOrNull {
            it.drumType == DrumType.SNARE || it.drumType == DrumType.CLAP
        } ?: project.channels.firstOrNull()
        val hatOrCrashCh = project.channels.firstOrNull {
            it.drumType == DrumType.OPEN_HAT || it.drumType == DrumType.CLOSED_HAT
        } ?: project.channels.firstOrNull()

        arr.sections.forEachIndexed { idx, sec ->
            if (idx == 0 && sec.kind == SectionKind.INTRO) {
                suggestions.add(
                    ArrangerTransitionSuggestion(
                        id = "tr_fade_in_${sec.id}",
                        kind = ArrangerTransitionKind.FADE_IN,
                        atBar = sec.startBar,
                        lengthBars = sec.lengthBars.coerceIn(2, 8),
                        sectionId = sec.id,
                        title = "Fondu d'entrée sur « ${sec.name} »",
                        detail = "Ouverture progressive du filtre Master (M${sec.startBar + 1}→M${sec.startBar + sec.lengthBars.coerceIn(2, 8)})."
                    )
                )
            }
            if ((sec.kind == SectionKind.CHORUS || sec.kind == SectionKind.BUILD) && sec.startBar > 0) {
                val fillBar = (sec.startBar - 1).coerceAtLeast(0)
                if (drumTrack != null && snareOrClapCh != null) {
                    suggestions.add(
                        ArrangerTransitionSuggestion(
                            id = "tr_fill_${sec.id}",
                            kind = ArrangerTransitionKind.FILL,
                            atBar = fillBar,
                            lengthBars = 1,
                            sectionId = sec.id,
                            title = "Fill batterie avant « ${sec.name} »",
                            detail = "Roulement de ${snareOrClapCh.name} sur la mesure M${fillBar + 1}.",
                            targetTrackId = drumTrack.id,
                            targetChannelId = snareOrClapCh.id
                        )
                    )
                }
            }
            if (sec.kind == SectionKind.BUILD && sec.lengthBars >= 2 && fxTrack != null) {
                suggestions.add(
                    ArrangerTransitionSuggestion(
                        id = "tr_riser_${sec.id}",
                        kind = ArrangerTransitionKind.RISER,
                        atBar = sec.startBar,
                        lengthBars = sec.lengthBars.coerceAtMost(8),
                        sectionId = sec.id,
                        title = "Montée de filtre sur « ${sec.name} »",
                        detail = "Ouverture du filtre Master jusqu'au drop (M${sec.startBar + 1}→M${sec.endBar}).",
                        targetTrackId = fxTrack.id
                    )
                )
            }
            if (sec.kind == SectionKind.CHORUS && drumTrack != null && hatOrCrashCh != null) {
                suggestions.add(
                    ArrangerTransitionSuggestion(
                        id = "tr_crash_${sec.id}",
                        kind = ArrangerTransitionKind.CRASH,
                        atBar = sec.startBar,
                        lengthBars = 1,
                        sectionId = sec.id,
                        title = "Crash d'impact sur « ${sec.name} »",
                        detail = "Accent d'attaque ${hatOrCrashCh.name} au premier temps de M${sec.startBar + 1}.",
                        targetTrackId = drumTrack.id,
                        targetChannelId = hatOrCrashCh.id
                    )
                )
            }
            if (idx == arr.sections.lastIndex && sec.kind == SectionKind.OUTRO) {
                suggestions.add(
                    ArrangerTransitionSuggestion(
                        id = "tr_fade_out_${sec.id}",
                        kind = ArrangerTransitionKind.FADE_OUT,
                        atBar = sec.startBar,
                        lengthBars = sec.lengthBars.coerceIn(2, 16),
                        sectionId = sec.id,
                        title = "Fondu de sortie sur « ${sec.name} »",
                        detail = "Fermeture douce du filtre Master sur les dernières mesures (M${sec.startBar + 1}→M${sec.endBar})."
                    )
                )
            }
        }
        return suggestions
    }

    /**
     * Builds a real playable fill or crash pattern (non-destructive new pattern in project.patterns).
     */
    fun buildTransitionPattern(
        project: PulseForgeProject,
        kind: ArrangerTransitionKind,
        channelId: String
    ): PatternData {
        val steps = MutableList(16) { StepData(active = false) }
        when (kind) {
            ArrangerTransitionKind.FILL -> {
                val fillIndices = listOf(8, 10, 11, 12, 13, 14, 15)
                fillIndices.forEachIndexed { i, stepIdx ->
                    steps[stepIdx] = StepData(
                        active = true,
                        velocity = (0.55f + i * 0.07f).coerceAtMost(1.0f),
                        probability = 1.0f
                    )
                }
            }
            ArrangerTransitionKind.CRASH -> {
                steps[0] = StepData(active = true, velocity = 1.0f, probability = 1.0f)
            }
            else -> {
                steps[0] = StepData(active = true, velocity = 0.85f, probability = 1.0f)
            }
        }
        return PatternData(
            id = "p_tr_${UUID.randomUUID().toString().take(6)}",
            name = "Transition ${kind.label}",
            stepCount = 16,
            channelSteps = mapOf(channelId to steps)
        )
    }

    /**
     * Builds a real automation lane for fade-in, fade-out, or riser sweep on Master filter.
     */
    fun buildTransitionAutomation(
        project: PulseForgeProject,
        suggestion: ArrangerTransitionSuggestion
    ): AutomationLane {
        val ticksPerBar = ArrangerState.ticksPerBar(project.timeSignature)
        val totalBars = project.resolvedArrangement().effectiveTotalBars()
        val startTick = suggestion.atBar.toLong() * ticksPerBar
        val endTick = (suggestion.atBar + suggestion.lengthBars).coerceAtMost(totalBars).toLong() * ticksPerBar
        val totalTicks = totalBars.toLong() * ticksPerBar

        val existing = project.automations.firstOrNull { it.targetParam == AutomationEvaluator.TARGET_MASTER_CUTOFF }
        val basePoints = existing?.points?.filterNot { it.tick in startTick..endTick }.orEmpty()

        val newPoints = when (suggestion.kind) {
            ArrangerTransitionKind.FADE_IN -> listOf(
                AutomationPoint(startTick, 0.18f),
                AutomationPoint(endTick, 1.0f)
            )
            ArrangerTransitionKind.RISER -> listOf(
                AutomationPoint(startTick, 0.25f),
                AutomationPoint((startTick + endTick) / 2L, 0.65f),
                AutomationPoint(endTick, 1.0f)
            )
            ArrangerTransitionKind.FADE_OUT -> listOf(
                AutomationPoint(startTick, 1.0f),
                AutomationPoint(endTick, 0.12f)
            )
            else -> emptyList()
        }
        val merged = (basePoints + newPoints).sortedBy { it.tick }.ifEmpty {
            listOf(AutomationPoint(0L, 1.0f), AutomationPoint(totalTicks, 1.0f))
        }
        return AutomationLane(
            targetParam = AutomationEvaluator.TARGET_MASTER_CUTOFF,
            points = merged,
            enabled = true
        )
    }
}
