package com.example.pulseforge.ai

import com.example.pulseforge.audio.AiChainPreset
import com.example.pulseforge.audio.AutoCurvePreset
import com.example.pulseforge.audio.StudioPresets
import com.example.pulseforge.commands.AddDrumFillCommand
import com.example.pulseforge.commands.AddNotesBatchCommand
import com.example.pulseforge.commands.DropCutCommand
import com.example.pulseforge.commands.PulseCommand
import com.example.pulseforge.commands.SetAutomationCommand
import com.example.pulseforge.commands.SetChannelStepsCommand
import com.example.pulseforge.commands.SetChannelVolumeCommand
import com.example.pulseforge.commands.SetSwingCommand
import com.example.pulseforge.commands.SetTempoCommand
import com.example.pulseforge.model.AutomationPoint
import com.example.pulseforge.model.NoteEvent
import com.example.pulseforge.model.PulseForgeProject
import com.example.pulseforge.model.StepData

/**
 * Deterministic local algorithmic backup generator.
 * Used ONLY when no remote provider is configured or all providers fail.
 * Explicitly tagged as "Secours algorithmique local" — never disguised as remote AI.
 */
object LocalAlgorithmicGenerator {

    fun generateFromPrompt(
        prompt: String,
        project: PulseForgeProject
    ): ParsedAiProposal {
        val low = prompt.lowercase()
        val pid = project.activePatternId
        val stepsCount = project.activePattern.stepCount.coerceAtLeast(16)

        return when {
            low.contains("raï") || low.contains("rai") -> styleBeat(
                label = "Secours local : Groove Raï (100 BPM)",
                pid = pid,
                stepsCount = stepsCount,
                bpm = 100f,
                swing = 0.14f,
                kick = listOf(0, 3, 6, 8, 11, 14),
                snare = listOf(4, 12),
                clap = listOf(4, 10, 12),
                chat = listOf(0, 2, 4, 6, 8, 10, 12, 14, 15),
                ohat = listOf(6, 14),
                rim = listOf(2, 5, 9, 13),
                bassNotes = listOf(
                    NoteEvent(38, 0, 36, 108),
                    NoteEvent(39, 72, 24, 96),
                    NoteEvent(42, 144, 48, 102),
                    NoteEvent(38, 240, 36, 110),
                    NoteEvent(39, 312, 24, 90)
                )
            )
            low.contains("trap") -> styleBeat(
                label = "Secours local : Beat Trap (140 BPM)",
                pid = pid,
                stepsCount = stepsCount,
                bpm = 140f,
                swing = 0.04f,
                kick = listOf(0, 6, 10, 14),
                snare = listOf(8),
                clap = listOf(8),
                chat = (0 until 16).toList(),
                ohat = listOf(4, 12),
                rim = listOf(15),
                bassNotes = listOf(NoteEvent(36, 0, 120, 116), NoteEvent(36, 144, 72, 104), NoteEvent(39, 240, 96, 110))
            )
            low.contains("drill") -> styleBeat(
                label = "Secours local : Beat Drill (142 BPM)",
                pid = pid,
                stepsCount = stepsCount,
                bpm = 142f,
                swing = 0.06f,
                kick = listOf(0, 7, 10),
                snare = listOf(6, 12),
                clap = listOf(12),
                chat = listOf(0, 3, 6, 8, 11, 14, 15),
                ohat = listOf(4),
                rim = listOf(2, 9),
                bassNotes = listOf(NoteEvent(36, 0, 72, 118), NoteEvent(43, 168, 48, 104), NoteEvent(39, 288, 72, 112))
            )
            low.contains("house") -> styleBeat(
                label = "Secours local : Beat House (124 BPM)",
                pid = pid,
                stepsCount = stepsCount,
                bpm = 124f,
                swing = 0.16f,
                kick = listOf(0, 4, 8, 12),
                snare = listOf(4, 12),
                clap = listOf(4, 12),
                chat = listOf(2, 6, 10, 14),
                ohat = listOf(2, 10),
                rim = listOf(7, 15)
            )
            low.contains("afro") -> styleBeat(
                label = "Secours local : Groove Afrobeat (108 BPM)",
                pid = pid,
                stepsCount = stepsCount,
                bpm = 108f,
                swing = 0.18f,
                kick = listOf(0, 5, 8, 13),
                snare = listOf(4, 11),
                clap = listOf(12),
                chat = listOf(0, 2, 4, 6, 8, 10, 12, 14),
                ohat = listOf(6, 14),
                rim = listOf(3, 6, 10, 14)
            )
            low.contains("amapiano") -> styleBeat(
                label = "Secours local : Groove Amapiano (113 BPM)",
                pid = pid,
                stepsCount = stepsCount,
                bpm = 113f,
                swing = 0.22f,
                kick = listOf(0, 6, 10),
                snare = listOf(4, 12),
                clap = listOf(12),
                chat = listOf(2, 6, 10, 14, 15),
                ohat = listOf(14),
                rim = listOf(3, 7, 11, 15)
            )
            low.contains("lo-fi") || low.contains("lofi") -> styleBeat(
                label = "Secours local : Groove Lo-Fi (82 BPM)",
                pid = pid,
                stepsCount = stepsCount,
                bpm = 82f,
                swing = 0.28f,
                kick = listOf(0, 7, 10),
                snare = listOf(4, 12),
                clap = listOf(12),
                chat = listOf(0, 2, 4, 6, 8, 10, 12, 14),
                ohat = listOf(14),
                rim = listOf(9)
            )
            low.contains("gnawa") || low.contains("chaâbi") || low.contains("chaabi") -> styleBeat(
                label = "Secours local : Groove Gnawa / Chaâbi (116 BPM)",
                pid = pid,
                stepsCount = stepsCount,
                bpm = 116f,
                swing = 0.20f,
                kick = listOf(0, 3, 6, 9, 12, 14),
                snare = listOf(4, 10, 13),
                clap = listOf(0, 3, 6, 9, 12, 15),
                chat = listOf(1, 2, 4, 5, 7, 8, 10, 11, 13, 14),
                ohat = listOf(6, 12),
                rim = listOf(2, 8, 11, 14),
                bassNotes = listOf(
                    NoteEvent(36, 0, 36, 112),
                    NoteEvent(39, 72, 24, 102),
                    NoteEvent(41, 144, 36, 108),
                    NoteEvent(36, 216, 48, 114),
                    NoteEvent(43, 312, 24, 98)
                )
            )
            low.contains("reggaeton") || low.contains("dembow") -> styleBeat(
                label = "Secours local : Dembow Reggaeton (96 BPM)",
                pid = pid,
                stepsCount = stepsCount,
                bpm = 96f,
                swing = 0.08f,
                kick = listOf(0, 4, 8, 12),
                snare = listOf(3, 6, 11, 14),
                clap = listOf(3, 11),
                chat = listOf(0, 2, 4, 6, 8, 10, 12, 14),
                ohat = listOf(6, 14),
                rim = listOf(3, 11),
                bassNotes = listOf(
                    NoteEvent(36, 0, 48, 112),
                    NoteEvent(39, 96, 48, 104),
                    NoteEvent(34, 192, 48, 110),
                    NoteEvent(36, 288, 48, 106)
                )
            )
            low.contains("techno") -> styleBeat(
                label = "Secours local : Techno Sombre 4/4 (132 BPM)",
                pid = pid,
                stepsCount = stepsCount,
                bpm = 132f,
                swing = 0.02f,
                kick = listOf(0, 4, 8, 12),
                snare = listOf(4, 12),
                clap = listOf(4, 12),
                chat = listOf(2, 6, 10, 14, 15),
                ohat = listOf(2, 6, 10, 14),
                rim = listOf(7, 11, 15),
                bassNotes = listOf(
                    NoteEvent(33, 24, 24, 108),
                    NoteEvent(33, 120, 24, 108),
                    NoteEvent(33, 216, 24, 108),
                    NoteEvent(36, 312, 24, 112)
                )
            )
            low.contains("boom bap") || low.contains("boombap") || low.contains("old-school") || low.contains("old school") -> styleBeat(
                label = "Secours local : Boom Bap Old-School (90 BPM)",
                pid = pid,
                stepsCount = stepsCount,
                bpm = 90f,
                swing = 0.30f,
                kick = listOf(0, 7, 10, 15),
                snare = listOf(4, 12),
                clap = listOf(12),
                chat = listOf(0, 2, 4, 6, 8, 10, 12, 14),
                ohat = listOf(10, 14),
                rim = listOf(3, 9)
            )
            low.contains("synthwave") || low.contains("80s") || low.contains("rétro") || low.contains("retro") -> styleBeat(
                label = "Secours local : Synthwave 80s (118 BPM)",
                pid = pid,
                stepsCount = stepsCount,
                bpm = 118f,
                swing = 0.04f,
                kick = listOf(0, 4, 8, 12),
                snare = listOf(4, 12),
                clap = listOf(4, 12),
                chat = listOf(0, 2, 4, 6, 8, 10, 12, 14),
                ohat = listOf(2, 6, 10, 14),
                rim = listOf(14),
                bassNotes = List(16) { i ->
                    val note = when {
                        i < 8 -> 33
                        i < 12 -> 36
                        else -> 38
                    }
                    NoteEvent(note, i * 24L, 18L, if (i % 4 == 0) 110 else 86)
                }
            )
            low.contains("dub") -> styleBeat(
                label = "Secours local : Groove Dub One-Drop (78 BPM)",
                pid = pid,
                stepsCount = stepsCount,
                bpm = 78f,
                swing = 0.24f,
                kick = listOf(0, 8, 11),
                snare = listOf(8),
                clap = listOf(8, 14),
                chat = listOf(2, 6, 10, 12, 14),
                ohat = listOf(6, 14),
                rim = listOf(4, 12, 15),
                bassNotes = listOf(
                    NoteEvent(36, 0, 72, 118),
                    NoteEvent(36, 96, 36, 104),
                    NoteEvent(34, 168, 48, 112),
                    NoteEvent(31, 240, 72, 114),
                    NoteEvent(34, 336, 24, 96)
                )
            )
            low.contains("funk") -> styleBeat(
                label = "Secours local : Groove Funk Syncopé (110 BPM)",
                pid = pid,
                stepsCount = stepsCount,
                bpm = 110f,
                swing = 0.20f,
                kick = listOf(0, 3, 6, 10, 14),
                snare = listOf(4, 7, 9, 12, 15),
                clap = listOf(4, 12),
                chat = listOf(0, 2, 3, 4, 6, 8, 10, 11, 12, 14),
                ohat = listOf(6, 14),
                rim = listOf(2, 5, 11, 13),
                bassNotes = listOf(
                    NoteEvent(33, 0, 24, 114),
                    NoteEvent(36, 48, 24, 100),
                    NoteEvent(40, 72, 24, 108),
                    NoteEvent(38, 120, 36, 110),
                    NoteEvent(33, 192, 24, 112),
                    NoteEvent(36, 240, 24, 102),
                    NoteEvent(43, 288, 24, 108),
                    NoteEvent(40, 336, 24, 98)
                )
            )
            low.contains("dnb") || low.contains("drum and bass") || low.contains("drum & bass") || low.contains("liquid") -> styleBeat(
                label = "Secours local : Drum & Bass Liquid (174 BPM)",
                pid = pid,
                stepsCount = stepsCount,
                bpm = 174f,
                swing = 0.04f,
                kick = listOf(0, 10),
                snare = listOf(4, 12),
                clap = listOf(4, 12),
                chat = (0 until 16).filter { it % 2 == 0 || it == 7 || it == 15 },
                ohat = listOf(6, 14),
                rim = listOf(7, 9, 15),
                bassNotes = listOf(
                    NoteEvent(36, 0, 96, 116),
                    NoteEvent(38, 144, 72, 108),
                    NoteEvent(41, 240, 96, 114),
                    NoteEvent(39, 336, 36, 104)
                )
            )
            low.contains("uk garage") || low.contains("garage") || low.contains("2-step") || low.contains("2 step") -> styleBeat(
                label = "Secours local : UK Garage 2-Step (132 BPM)",
                pid = pid,
                stepsCount = stepsCount,
                bpm = 132f,
                swing = 0.22f,
                kick = listOf(0, 6, 10),
                snare = listOf(4, 12),
                clap = listOf(4, 12),
                chat = listOf(2, 3, 6, 7, 10, 11, 14, 15),
                ohat = listOf(6, 14),
                rim = listOf(2, 7, 9, 15),
                bassNotes = listOf(
                    NoteEvent(36, 0, 36, 112),
                    NoteEvent(39, 72, 24, 102),
                    NoteEvent(43, 144, 48, 108),
                    NoteEvent(41, 240, 48, 106),
                    NoteEvent(39, 312, 36, 98)
                ),
                project = project
            )
            low.contains("phonk") -> styleBeat(
                label = "Secours local : Phonk Drift 808 (130 BPM)",
                pid = pid,
                stepsCount = stepsCount,
                bpm = 130f,
                swing = 0.08f,
                kick = listOf(0, 3, 6, 10, 14),
                snare = listOf(4, 12),
                clap = listOf(4, 12),
                chat = (0 until 16).filter { it % 2 == 0 || it == 13 || it == 15 },
                ohat = listOf(6, 14),
                rim = listOf(0, 3, 6, 8, 10, 12, 14),
                bassNotes = listOf(
                    NoteEvent(36, 0, 72, 122),
                    NoteEvent(36, 96, 48, 114),
                    NoteEvent(39, 192, 72, 118),
                    NoteEvent(37, 288, 72, 116)
                ),
                project = project
            )
            low.contains("neo-soul") || low.contains("neosoul") || low.contains("dilla") -> styleBeat(
                label = "Secours local : Groove Neo-Soul (88 BPM)",
                pid = pid,
                stepsCount = stepsCount,
                bpm = 88f,
                swing = 0.30f,
                kick = listOf(0, 5, 10, 15),
                snare = listOf(4, 12),
                clap = listOf(12),
                chat = listOf(0, 2, 4, 6, 8, 10, 12, 14),
                ohat = listOf(14),
                rim = listOf(3, 9, 11),
                bassNotes = listOf(
                    NoteEvent(41, 0, 72, 104),
                    NoteEvent(43, 144, 48, 98),
                    NoteEvent(40, 240, 72, 102),
                    NoteEvent(36, 336, 36, 94)
                ),
                project = project
            )
            low.contains("ambient") -> styleBeat(
                label = "Secours local : Ambient Spatial (74 BPM)",
                pid = pid,
                stepsCount = stepsCount,
                bpm = 74f,
                swing = 0.14f,
                kick = listOf(0, 10),
                snare = listOf(8),
                clap = emptyList(),
                chat = listOf(4, 12),
                ohat = listOf(14),
                rim = listOf(6),
                bassNotes = listOf(
                    NoteEvent(48, 0, 96, 84),
                    NoteEvent(55, 144, 96, 80),
                    NoteEvent(51, 264, 96, 86)
                ),
                project = project
            )
            low.contains("roll") || low.contains("roulement") -> {
                val chatSteps = List(stepsCount) { i ->
                    val isRoll = (i % 16) in listOf(6, 7, 11, 13, 14, 15)
                    val active = isRoll || i % 2 == 0
                    val vel = when {
                        (i % 16) in listOf(14, 15) -> 0.52f + ((i % 16) - 13) * 0.14f
                        isRoll -> 0.72f
                        i % 4 == 0 -> 0.80f
                        else -> 0.58f
                    }
                    StepData(active = active, velocity = vel.coerceIn(0.25f, 1f), probability = if (isRoll) 0.9f else 1f)
                }
                val rimSteps = List(stepsCount) { i ->
                    val ghost = (i % 16) in listOf(5, 9, 15)
                    StepData(active = ghost, velocity = if (ghost) 0.42f else 0.7f, probability = if (ghost) 0.75f else 1f)
                }
                ParsedAiProposal(
                    resume = "Secours local : Roulements rapides de charlestons",
                    commands = listOf(
                        SetChannelStepsCommand(pid, "chat", chatSteps),
                        SetChannelStepsCommand(pid, "rim", rimSteps)
                    ),
                    actionSummaries = listOf("Rolls hats ajoutés (pas 6-7, 11, 13-15)", "Ghost notes rimshot subtiles"),
                    sourceLabel = "Secours algorithmique local",
                    usedLocalFallback = true
                )
            }
            low.contains("épuré") || low.contains("epure") || low.contains("minimal") -> styleBeat(
                label = "Secours local : Groove Minimal Épuré",
                pid = pid,
                stepsCount = stepsCount,
                bpm = project.bpm,
                swing = 0.08f,
                kick = listOf(0, 8),
                snare = listOf(4, 12),
                clap = emptyList(),
                chat = listOf(2, 6, 10, 14),
                ohat = listOf(14),
                rim = listOf(7)
            )
            low.contains("fill") -> ParsedAiProposal(
                resume = "Secours local : Fill batterie fin de mesure",
                commands = listOf(AddDrumFillCommand(pid)),
                actionSummaries = listOf("Fill snare/clap/rim sur la fin de mesure"),
                sourceLabel = "Secours algorithmique local",
                usedLocalFallback = true
            )
            low.contains("drop") || low.contains("build") -> ParsedAiProposal(
                resume = "Secours local : Coupure avant drop + montée filtre",
                commands = listOf(
                    DropCutCommand(pid),
                    SetAutomationCommand("mix.master.cutoff", listOf(AutomationPoint(0L, 400f), AutomationPoint(336L, 12000f)))
                ),
                actionSummaries = listOf("Coupure 2 derniers pas", "Automation cutoff 400→12000 Hz"),
                sourceLabel = "Secours algorithmique local",
                usedLocalFallback = true
            )
            low.contains("arrange") || low.contains("structure") || low.contains("couplet") || low.contains("refrain") ->
                LocalMelodicPatterns.buildArrangeProposal(project)
            low.contains("accord") || low.contains("chord") || low.contains("progression") ->
                LocalMelodicPatterns.buildChordsProposal(project)
            low.contains("mélodie") || low.contains("melodie") || low.contains("melody") || low.contains("lead") ->
                LocalMelodicPatterns.buildMelodyProposal(project)
            low.contains("basse") || low.contains("bass") ->
                LocalMelodicPatterns.buildBassProposal(project)
            low.contains("mix") -> ParsedAiProposal(
                resume = "Secours local : Équilibre Auto-Mix batterie",
                commands = listOf(
                    SetChannelVolumeCommand("kick", 0.96f),
                    SetChannelVolumeCommand("snare", 0.80f),
                    SetChannelVolumeCommand("clap", 0.66f),
                    SetChannelVolumeCommand("chat", 0.56f),
                    SetChannelVolumeCommand("ohat", 0.48f),
                    SetChannelVolumeCommand("rim", 0.58f)
                ),
                actionSummaries = listOf("Volumes équilibrés Kick/Snare/Clap/Hats/Rim"),
                sourceLabel = "Secours algorithmique local",
                usedLocalFallback = true
            )
            else -> styleBeat(
                label = "Secours local : Variation rythmique",
                pid = pid,
                stepsCount = stepsCount,
                bpm = project.bpm,
                swing = 0.12f,
                kick = listOf(0, 4, 9, 12),
                snare = listOf(4, 12, 15),
                clap = listOf(4, 12),
                chat = listOf(0, 2, 4, 6, 8, 10, 12, 14),
                ohat = listOf(2, 10),
                rim = listOf(3, 11)
            )
        }
    }

    private fun styleBeat(
        label: String,
        pid: String,
        stepsCount: Int,
        bpm: Float,
        swing: Float,
        kick: List<Int>,
        snare: List<Int>,
        clap: List<Int>,
        chat: List<Int>,
        ohat: List<Int>,
        rim: List<Int>,
        bassNotes: List<NoteEvent> = emptyList(),
        project: PulseForgeProject? = null
    ): ParsedAiProposal {
        fun build(indices: List<Int>, baseVel: Float): List<StepData> {
            return List(stepsCount) { i ->
                val active = (i % 16) in indices
                val accent = if (i % 4 == 0) baseVel else (baseVel * 0.82f).coerceAtLeast(0.45f)
                StepData(active = active, velocity = accent, probability = 1f)
            }
        }

        val cmds = mutableListOf<PulseCommand>(
            SetTempoCommand(bpm),
            SetSwingCommand(swing),
            SetChannelStepsCommand(pid, "kick", build(kick, 0.96f)),
            SetChannelStepsCommand(pid, "snare", build(snare, 0.90f)),
            SetChannelStepsCommand(pid, "clap", build(clap, 0.78f)),
            SetChannelStepsCommand(pid, "chat", build(chat, 0.68f)),
            SetChannelStepsCommand(pid, "ohat", build(ohat, 0.62f)),
            SetChannelStepsCommand(pid, "rim", build(rim, 0.74f))
        )
        val summaries = mutableListOf(
            "Tempo → ${bpm.toInt()} BPM, Swing → ${(swing * 100).toInt()}%",
            "6 canaux batterie programmés"
        )
        if (bassNotes.isNotEmpty()) {
            val adaptedBass = if (project != null) {
                bassNotes.map { ev -> ev.copy(midiNote = LocalMelodicPatterns.adaptToProjectKey(ev.midiNote, project)) }
            } else bassNotes
            cmds.add(AddNotesBatchCommand(pid, "bass", adaptedBass, replaceExisting = true))
            summaries.add("${adaptedBass.size} notes de basse ajoutées")
        }
        return ParsedAiProposal(
            resume = label,
            commands = cmds,
            actionSummaries = summaries,
            sourceLabel = "Secours algorithmique local",
            usedLocalFallback = true
        )
    }

    /**
     * Generates a complete multi-step workflow (style beat + bass + mixer preset +
     * optional filter automation & drum fill) bundled into one single Undo step.
     */
    fun generateChainWorkflow(
        preset: AiChainPreset,
        project: PulseForgeProject
    ): ParsedAiProposal {
        val base = generateFromPrompt(preset.stylePrompt, project)
        val pid = project.activePatternId
        val loopTicks = (project.activePattern.stepCount * PulseForgeProject.TICKS_PER_STEP).toLong().coerceAtLeast(384L)

        val commands = mutableListOf<PulseCommand>()
        val summaries = mutableListOf<String>()

        commands.addAll(base.commands)
        summaries.addAll(base.actionSummaries)

        commands.add(StudioPresets.buildMixerPresetCommand(project, preset.mixerPreset))
        summaries.add("Mixeur → Preset « ${preset.mixerPreset.label} »")

        if (preset.includeFilterAutomation) {
            commands.add(
                StudioPresets.buildAutomationCurveCommand(
                    targetParam = "mix.master.cutoff",
                    loopTicks = loopTicks,
                    preset = AutoCurvePreset.DROP_FILTER
                )
            )
            summaries.add("Automation filtre Build + Drop ajoutée")
        }

        if (preset.includeFill) {
            commands.add(AddDrumFillCommand(pid))
            summaries.add("Fill batterie fin de mesure ajouté")
        }

        return ParsedAiProposal(
            resume = "Recette chaînée : ${preset.label}",
            commands = commands,
            actionSummaries = summaries,
            sourceLabel = "Recette chaînée · 1 seul Undo",
            usedLocalFallback = true
        )
    }
}
