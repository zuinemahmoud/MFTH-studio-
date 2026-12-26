package com.example.pulseforge.ai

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
            low.contains("gnawa") || low.contains("chaabi") || low.contains("chaâbi") -> styleBeat(
                label = "Secours local : Groove Gnawa / Chaâbi (116 BPM)",
                pid = pid,
                stepsCount = stepsCount,
                bpm = 116f,
                swing = 0.20f,
                kick = listOf(0, 3, 6, 8, 12, 14),
                snare = listOf(4, 11, 13),
                clap = listOf(2, 6, 10, 14),
                chat = listOf(0, 2, 3, 5, 6, 8, 10, 11, 13, 14),
                ohat = listOf(6, 14),
                rim = listOf(1, 5, 9, 13),
                bassNotes = listOf(
                    NoteEvent(33, 0, 48, 116),
                    NoteEvent(36, 72, 24, 104),
                    NoteEvent(38, 144, 48, 110),
                    NoteEvent(33, 240, 48, 114),
                    NoteEvent(40, 312, 24, 98)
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
                ohat = listOf(14),
                rim = listOf(6, 14),
                bassNotes = listOf(
                    NoteEvent(36, 0, 72, 116),
                    NoteEvent(36, 96, 48, 104),
                    NoteEvent(41, 192, 72, 110),
                    NoteEvent(39, 288, 72, 108)
                )
            )
            low.contains("techno") -> styleBeat(
                label = "Secours local : Beat Techno (132 BPM)",
                pid = pid,
                stepsCount = stepsCount,
                bpm = 132f,
                swing = 0.03f,
                kick = listOf(0, 4, 8, 12),
                snare = listOf(12),
                clap = listOf(4, 12),
                chat = listOf(2, 6, 10, 14, 15),
                ohat = listOf(2, 6, 10, 14),
                rim = listOf(7, 13),
                bassNotes = listOf(
                    NoteEvent(33, 24, 24, 106),
                    NoteEvent(33, 72, 24, 108),
                    NoteEvent(33, 168, 24, 110),
                    NoteEvent(33, 264, 24, 108),
                    NoteEvent(33, 336, 24, 112)
                )
            )
            low.contains("boom bap") || low.contains("boombap") -> styleBeat(
                label = "Secours local : Beat Boom Bap (90 BPM)",
                pid = pid,
                stepsCount = stepsCount,
                bpm = 90f,
                swing = 0.24f,
                kick = listOf(0, 7, 10, 15),
                snare = listOf(4, 12),
                clap = listOf(4, 12),
                chat = listOf(0, 2, 4, 6, 8, 10, 12, 14),
                ohat = listOf(6),
                rim = listOf(11),
                bassNotes = listOf(
                    NoteEvent(38, 0, 72, 108),
                    NoteEvent(41, 144, 48, 100),
                    NoteEvent(43, 240, 48, 106),
                    NoteEvent(38, 312, 48, 98)
                )
            )
            low.contains("synthwave") || low.contains("80s") || low.contains("retro") -> styleBeat(
                label = "Secours local : Groove Synthwave (118 BPM)",
                pid = pid,
                stepsCount = stepsCount,
                bpm = 118f,
                swing = 0.06f,
                kick = listOf(0, 4, 8, 12),
                snare = listOf(4, 12),
                clap = listOf(4, 12),
                chat = listOf(0, 2, 4, 6, 8, 10, 12, 14),
                ohat = listOf(2, 10, 14),
                rim = listOf(15),
                bassNotes = (0 until 16).map { i ->
                    val note = when {
                        i < 4 -> 33
                        i < 8 -> 36
                        i < 12 -> 38
                        else -> 40
                    }
                    NoteEvent(note, i * 24L, 20L, if (i % 2 == 0) 110 else 88)
                }
            )
            low.contains("gnawa") || low.contains("chaabi") || low.contains("chaâbi") -> styleBeat(
                label = "Secours local : Groove Gnawa / Chaâbi (116 BPM)",
                pid = pid,
                stepsCount = stepsCount,
                bpm = 116f,
                swing = 0.20f,
                kick = listOf(0, 3, 6, 8, 12, 14),
                snare = listOf(4, 11, 13),
                clap = listOf(2, 6, 10, 14),
                chat = listOf(0, 2, 3, 5, 6, 8, 10, 11, 13, 14),
                ohat = listOf(6, 14),
                rim = listOf(1, 5, 9, 13),
                bassNotes = listOf(
                    NoteEvent(33, 0, 48, 116),
                    NoteEvent(36, 72, 24, 104),
                    NoteEvent(38, 144, 48, 110),
                    NoteEvent(33, 240, 48, 114),
                    NoteEvent(40, 312, 24, 98)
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
                ohat = listOf(14),
                rim = listOf(6, 14),
                bassNotes = listOf(
                    NoteEvent(36, 0, 72, 116),
                    NoteEvent(36, 96, 48, 104),
                    NoteEvent(41, 192, 72, 110),
                    NoteEvent(39, 288, 72, 108)
                )
            )
            low.contains("techno") -> styleBeat(
                label = "Secours local : Beat Techno (132 BPM)",
                pid = pid,
                stepsCount = stepsCount,
                bpm = 132f,
                swing = 0.03f,
                kick = listOf(0, 4, 8, 12),
                snare = listOf(12),
                clap = listOf(4, 12),
                chat = listOf(2, 6, 10, 14, 15),
                ohat = listOf(2, 6, 10, 14),
                rim = listOf(7, 13),
                bassNotes = listOf(
                    NoteEvent(33, 24, 24, 106),
                    NoteEvent(33, 72, 24, 108),
                    NoteEvent(33, 168, 24, 110),
                    NoteEvent(33, 264, 24, 108),
                    NoteEvent(33, 336, 24, 112)
                )
            )
            low.contains("boom bap") || low.contains("boombap") -> styleBeat(
                label = "Secours local : Beat Boom Bap (90 BPM)",
                pid = pid,
                stepsCount = stepsCount,
                bpm = 90f,
                swing = 0.24f,
                kick = listOf(0, 7, 10, 15),
                snare = listOf(4, 12),
                clap = listOf(4, 12),
                chat = listOf(0, 2, 4, 6, 8, 10, 12, 14),
                ohat = listOf(6),
                rim = listOf(11),
                bassNotes = listOf(
                    NoteEvent(38, 0, 72, 108),
                    NoteEvent(41, 144, 48, 100),
                    NoteEvent(43, 240, 48, 106),
                    NoteEvent(38, 312, 48, 98)
                )
            )
            low.contains("synthwave") || low.contains("80s") || low.contains("retro") -> styleBeat(
                label = "Secours local : Groove Synthwave (118 BPM)",
                pid = pid,
                stepsCount = stepsCount,
                bpm = 118f,
                swing = 0.06f,
                kick = listOf(0, 4, 8, 12),
                snare = listOf(4, 12),
                clap = listOf(4, 12),
                chat = listOf(0, 2, 4, 6, 8, 10, 12, 14),
                ohat = listOf(2, 10, 14),
                rim = listOf(15),
                bassNotes = (0 until 16).map { i ->
                    val note = when {
                        i < 4 -> 33
                        i < 8 -> 36
                        i < 12 -> 38
                        else -> 40
                    }
                    NoteEvent(note, i * 24L, 20L, if (i % 2 == 0) 110 else 88)
                }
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
        bassNotes: List<NoteEvent> = emptyList()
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
            cmds.add(AddNotesBatchCommand(pid, "bass", bassNotes, replaceExisting = true))
            summaries.add("${bassNotes.size} notes de basse ajoutées")
        }
        return ParsedAiProposal(
            resume = label,
            commands = cmds,
            actionSummaries = summaries,
            sourceLabel = "Secours algorithmique local",
            usedLocalFallback = true
        )
    }
}
