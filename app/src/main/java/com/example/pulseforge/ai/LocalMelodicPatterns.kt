package com.example.pulseforge.ai

import com.example.pulseforge.commands.AddNotesBatchCommand
import com.example.pulseforge.commands.CreatePatternCommand
import com.example.pulseforge.commands.PlaceClipCommand
import com.example.pulseforge.commands.SetChannelStepsCommand
import com.example.pulseforge.commands.SetSynthParamsCommand
import com.example.pulseforge.model.NoteEvent
import com.example.pulseforge.model.PulseForgeProject
import com.example.pulseforge.model.StepData
import com.example.pulseforge.model.SynthParams
import com.example.pulseforge.ui.pianoroll.ScaleHelper
import kotlin.math.abs

/**
 * Scale-aware melodic, bass, chord, and arrangement builders for [LocalAlgorithmicGenerator].
 */
internal object LocalMelodicPatterns {

    fun adaptToProjectKey(baseMidi: Int, project: PulseForgeProject, baseRootMod: Int = 0): Int {
        val targetRootMod = ((project.key.rootMidi % 12) + 12) % 12
        var shift = targetRootMod - baseRootMod
        if (shift > 6) shift -= 12
        if (shift < -6) shift += 12
        val transposed = (baseMidi + shift).coerceIn(24, 96)
        val scaleIntervals = resolveScaleIntervals(project.key.scale)
        if (scaleIntervals.size >= 12) return transposed
        if (ScaleHelper.isNoteInScale(transposed, project.key.rootMidi, scaleIntervals)) {
            return transposed
        }
        var best = transposed
        var bestDist = Int.MAX_VALUE
        for (delta in -3..3) {
            val cand = (transposed + delta).coerceIn(24, 96)
            if (ScaleHelper.isNoteInScale(cand, project.key.rootMidi, scaleIntervals) && abs(delta) < bestDist) {
                bestDist = abs(delta)
                best = cand
            }
        }
        return best
    }

    private fun resolveScaleIntervals(scaleName: String): List<Int> {
        val low = scaleName.lowercase()
        return when {
            "hijaz" in low -> ScaleHelper.scales.first { it.first.contains("Hijaz") }.second
            "gnawa" in low -> ScaleHelper.scales.first { it.first.contains("Gnawa") }.second
            "dor" in low -> ScaleHelper.scales.first { it.first.contains("Dorien") }.second
            "phryg" in low -> ScaleHelper.scales.first { it.first.contains("Phrygien") }.second
            "harm" in low -> ScaleHelper.scales.first { it.first.contains("Harmonique") }.second
            "penta" in low -> ScaleHelper.scales.first { it.first.contains("Pentatonique") }.second
            "blues" in low -> ScaleHelper.scales.first { it.first.contains("Blues") }.second
            "maj" in low -> ScaleHelper.scales.first { it.first.contains("Majeure") }.second
            else -> ScaleHelper.scales.first { it.first.contains("Mineure Naturelle") }.second
        }
    }

    fun buildBassProposal(project: PulseForgeProject): ParsedAiProposal {
        val pid = project.activePatternId
        val root = (36 + (((project.key.rootMidi % 12) + 12) % 12)).coerceIn(30, 48)
        val rawOffsets = listOf(0 to 0L, 0 to 72L, 3 to 144L, 5 to 216L, 7 to 288L, 10 to 336L)
        val notes = rawOffsets.mapIndexed { idx, (semi, tick) ->
            NoteEvent(
                midiNote = adaptToProjectKey(root + semi, project, project.key.rootMidi % 12),
                startTick = tick,
                durationTicks = if (idx % 2 == 0) 48L else 24L,
                velocity = if (idx == 0) 118 else 104
            )
        }
        val bassSynth = SynthParams(
            presetName = "Sub Basse IA",
            osc1Wave = "saw",
            osc2Wave = "square",
            osc3Wave = "sine",
            cutoffHz = 780f,
            resonance = 0.36f,
            attackSec = 0.008f,
            decaySec = 0.24f,
            sustain = 0.50f,
            releaseSec = 0.14f
        )
        return ParsedAiProposal(
            resume = "Secours local : Ligne de basse (${project.key.scale})",
            commands = listOf(
                AddNotesBatchCommand(pid, "bass", notes, replaceExisting = true),
                SetSynthParamsCommand("bass", bassSynth)
            ),
            actionSummaries = listOf("${notes.size} notes de basse générées", "Patch synthé 'Sub Basse IA' appliqué"),
            sourceLabel = "Secours algorithmique local",
            usedLocalFallback = true
        )
    }

    fun buildMelodyProposal(project: PulseForgeProject): ParsedAiProposal {
        val pid = project.activePatternId
        val root = (60 + (((project.key.rootMidi % 12) + 12) % 12)).coerceIn(55, 72)
        val phrase = listOf(
            Triple(0, 0L, 48L),
            Triple(3, 48L, 24L),
            Triple(7, 96L, 48L),
            Triple(5, 168L, 24L),
            Triple(3, 192L, 48L),
            Triple(7, 264L, 24L),
            Triple(10, 288L, 48L),
            Triple(12, 336L, 36L)
        )
        val notes = phrase.mapIndexed { idx, (semi, tick, dur) ->
            NoteEvent(
                midiNote = adaptToProjectKey(root + semi, project, project.key.rootMidi % 12),
                startTick = tick,
                durationTicks = dur,
                velocity = if (idx % 3 == 0) 114 else 98
            )
        }
        val leadSynth = SynthParams(
            presetName = "Lead Pluck IA",
            osc1Wave = "saw",
            osc2Wave = "triangle",
            osc3Wave = "sine",
            cutoffHz = 3400f,
            resonance = 0.25f,
            attackSec = 0.008f,
            decaySec = 0.26f,
            sustain = 0.55f,
            releaseSec = 0.24f
        )
        return ParsedAiProposal(
            resume = "Secours local : Mélodie (${project.key.scale})",
            commands = listOf(
                AddNotesBatchCommand(pid, "melody", notes, replaceExisting = true),
                SetSynthParamsCommand("melody", leadSynth)
            ),
            actionSummaries = listOf("${notes.size} notes de mélodie en ${project.key.scale}", "Patch 'Lead Pluck IA' configuré"),
            sourceLabel = "Secours algorithmique local",
            usedLocalFallback = true
        )
    }

    fun buildChordsProposal(project: PulseForgeProject): ParsedAiProposal {
        val pid = project.activePatternId
        val root = (48 + (((project.key.rootMidi % 12) + 12) % 12)).coerceIn(45, 60)
        val progression = listOf(0L to root, 96L to root + 5, 192L to root + 3, 288L to root + 7)
        val notes = buildList {
            for ((tick, chordRoot) in progression) {
                listOf(0, 3, 7, 10).forEachIndexed { idx, semi ->
                    add(
                        NoteEvent(
                            midiNote = adaptToProjectKey(chordRoot + semi, project, project.key.rootMidi % 12),
                            startTick = tick,
                            durationTicks = 84L,
                            velocity = (96 - idx * 4).coerceAtLeast(72)
                        )
                    )
                }
            }
        }
        return ParsedAiProposal(
            resume = "Secours local : Progression d'accords m7 (${project.key.scale})",
            commands = listOf(AddNotesBatchCommand(pid, "melody", notes, replaceExisting = true)),
            actionSummaries = listOf("4 accords 7e (16 notes) ajoutés sur 'melody'"),
            sourceLabel = "Secours algorithmique local",
            usedLocalFallback = true
        )
    }

    fun buildArrangeProposal(project: PulseForgeProject): ParsedAiProposal {
        val baseId = project.activePatternId
        val chorusId = "p${project.patterns.size + 1}"
        val stepsCount = project.activePattern.stepCount.coerceAtLeast(16)
        val kickChorus = List(stepsCount) { i -> StepData(active = i % 4 == 0 || i % 16 == 14, velocity = 0.96f) }
        val hatChorus = List(stepsCount) { i -> StepData(active = true, velocity = if (i % 2 == 0) 0.78f else 0.56f) }
        return ParsedAiProposal(
            resume = "Secours local : Structure Couplet / Refrain",
            commands = listOf(
                CreatePatternCommand(chorusId, "Refrain", bars = 1, setActive = false),
                SetChannelStepsCommand(chorusId, "kick", kickChorus),
                SetChannelStepsCommand(chorusId, "chat", hatChorus),
                PlaceClipCommand("clip_${baseId}_1", baseId, trackIndex = 0, startBar = 1, lengthBars = 4),
                PlaceClipCommand("clip_${chorusId}_5", chorusId, trackIndex = 0, startBar = 5, lengthBars = 4)
            ),
            actionSummaries = listOf("Pattern '$chorusId' (Refrain) créé", "2 blocs placés (mes. 1-4 & 5-8)"),
            sourceLabel = "Secours algorithmique local",
            usedLocalFallback = true
        )
    }
}
