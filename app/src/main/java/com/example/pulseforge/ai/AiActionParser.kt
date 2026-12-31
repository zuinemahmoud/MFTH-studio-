package com.example.pulseforge.ai

import com.example.pulseforge.audio.AudioTelemetrySnapshot
import com.example.pulseforge.commands.AddNotesBatchCommand
import com.example.pulseforge.commands.ClearPatternCommand
import com.example.pulseforge.commands.CompositeCommand
import com.example.pulseforge.commands.CreatePatternCommand
import com.example.pulseforge.commands.PlaceClipCommand
import com.example.pulseforge.commands.PulseCommand
import com.example.pulseforge.commands.SetAutomationCommand
import com.example.pulseforge.commands.SetChannelMutedExplicitCommand
import com.example.pulseforge.commands.SetChannelPanCommand
import com.example.pulseforge.commands.SetChannelStepsCommand
import com.example.pulseforge.commands.SetChannelVolumeCommand
import com.example.pulseforge.commands.SetSwingCommand
import com.example.pulseforge.commands.SetSynthParamsCommand
import com.example.pulseforge.commands.SetTempoCommand
import com.example.pulseforge.model.AutomationPoint
import com.example.pulseforge.model.NoteEvent
import com.example.pulseforge.model.PulseForgeProject
import com.example.pulseforge.model.StepData
import com.example.pulseforge.model.SynthParams
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

data class ParsedAiProposal(
    val resume: String,
    val commands: List<PulseCommand>,
    val rejectedOps: List<String> = emptyList(),
    val actionSummaries: List<String> = emptyList(),
    val sourceLabel: String = "IA",
    val usedLocalFallback: Boolean = false
) {
    fun toCompositeCommand(): CompositeCommand =
        CompositeCommand(commands = commands, description = resume.ifEmpty { "Action IA" })
}

/**
 * Strict JSON parser & validator translating AI action payloads into [PulseCommand]s.
 * Cleans markdown fences/prose before parsing and rejects unknown ops or malformed values.
 */
class AiActionParser(
    private val projectProvider: () -> PulseForgeProject = { PulseForgeProject.createDefault() }
) : AiActionBridge {

    private val json = Json { ignoreUnknownKeys = true }

    override fun parseActionsToCommands(rawJson: String): Result<List<PulseCommand>> {
        return parseProposal(rawJson, projectProvider()).map { it.commands }
    }

    fun cleanJsonPayload(raw: String): String {
        var s = raw.trim()
        // Strip markdown ```json ... ``` or ``` ... ``` fences
        val fenceStart = s.indexOf("```")
        if (fenceStart >= 0) {
            val afterFence = s.indexOf('\n', fenceStart)
            val fenceEnd = s.indexOf("```", if (afterFence >= 0) afterFence else fenceStart + 3)
            if (afterFence >= 0 && fenceEnd > afterFence) {
                s = s.substring(afterFence + 1, fenceEnd).trim()
            }
        }
        // Extract outermost JSON object boundaries if surrounded by chatter
        val firstBrace = s.indexOf('{')
        val lastBrace = s.lastIndexOf('}')
        if (firstBrace >= 0 && lastBrace > firstBrace) {
            s = s.substring(firstBrace, lastBrace + 1)
        }
        // Remove trailing commas before } or ] (common LLM artifact)
        s = s.replace(Regex(",\\s*([}\\]])"), "$1")
        return s.trim()
    }

    fun parseProposal(
        rawResponse: String,
        project: PulseForgeProject,
        sourceLabel: String = "IA"
    ): Result<ParsedAiProposal> {
        val cleaned = cleanJsonPayload(rawResponse)
        if (cleaned.isEmpty() || !cleaned.startsWith("{")) {
            return Result.failure(IllegalArgumentException("JSON manquant ou mal formé (objet racine '{...}' attendu)."))
        }

        val rootObj = runCatching { json.parseToJsonElement(cleaned).jsonObject }.getOrElse { err ->
            return Result.failure(IllegalArgumentException("JSON invalide : ${err.message}"))
        }

        val resume = rootObj["resume"]?.jsonPrimitive?.contentOrNull?.trim()
            ?.take(220)
            .orEmpty()
            .ifEmpty { "Proposition IA" }

        val actionsArray = rootObj["actions"] as? JsonArray
            ?: return Result.failure(IllegalArgumentException("Champ 'actions' (tableau) manquant."))

        if (actionsArray.isEmpty()) {
            return Result.failure(IllegalArgumentException("Le tableau 'actions' est vide."))
        }

        val commands = mutableListOf<PulseCommand>()
        val summaries = mutableListOf<String>()
        val rejected = mutableListOf<String>()
        val defaultPatternId = project.activePatternId
        val createdPatternSteps = mutableMapOf<String, Int>()

        for ((index, element) in actionsArray.withIndex()) {
            val obj = element as? JsonObject
            if (obj == null) {
                rejected.add("Action #$index invalide (objet attendu)")
                continue
            }
            val op = obj["op"]?.jsonPrimitive?.contentOrNull?.trim()?.lowercase()
            if (op.isNullOrEmpty()) {
                rejected.add("Action #$index sans champ 'op'")
                continue
            }

            when (op) {
                "set_tempo" -> {
                    val bpm = obj["bpm"]?.jsonPrimitive?.floatOrNull
                    if (bpm == null || bpm !in PulseForgeProject.MIN_BPM..PulseForgeProject.MAX_BPM) {
                        rejected.add("set_tempo hors bornes (${obj["bpm"]})")
                    } else {
                        commands.add(SetTempoCommand(bpm))
                        summaries.add("Tempo → ${bpm.toInt()} BPM")
                    }
                }
                "set_swing" -> {
                    val rawSwing = obj["swing"]?.jsonPrimitive?.floatOrNull
                    if (rawSwing == null) {
                        rejected.add("set_swing manquant")
                    } else {
                        val normalized = if (rawSwing > 1f) rawSwing / 100f else rawSwing
                        val clamped = normalized.coerceIn(0f, PulseForgeProject.MAX_SWING)
                        commands.add(SetSwingCommand(clamped))
                        summaries.add("Swing → ${(clamped * 100).toInt()}%")
                    }
                }
                "create_pattern" -> {
                    val pid = obj["id"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                        .ifEmpty { "p${project.patterns.size + 1}" }
                    val bars = (obj["bars"]?.jsonPrimitive?.intOrNull ?: 1).coerceIn(1, 4)
                    val name = obj["name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                        .ifEmpty { pid.uppercase() }
                    createdPatternSteps[pid] = when (bars) {
                        1 -> 16
                        2 -> 32
                        else -> 64
                    }
                    commands.add(CreatePatternCommand(pid, name, bars, setActive = true))
                    summaries.add("Pattern '$pid' (${bars} mes.)")
                }
                "clear_pattern" -> {
                    val pid = obj["pattern"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                        .ifEmpty { defaultPatternId }
                    commands.add(ClearPatternCommand(pid))
                    summaries.add("Vider pattern '$pid'")
                }
                "set_steps" -> {
                    val pid = obj["pattern"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                        .ifEmpty { defaultPatternId }
                    val chId = obj["channel"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                    val stepsElem = obj["steps"] as? JsonArray
                    if (chId.isEmpty() || stepsElem == null) {
                        rejected.add("set_steps incomplet (channel/steps requis)")
                    } else {
                        val stepCount = createdPatternSteps[pid]
                            ?: project.patterns.firstOrNull { it.id == pid }?.stepCount
                            ?: 16
                        val parsedSteps = parseStepsArray(stepsElem, stepCount)
                        commands.add(SetChannelStepsCommand(pid, chId, parsedSteps))
                        val activeCount = parsedSteps.count { it.active }
                        summaries.add("Pas '$chId' ($activeCount actifs)")
                    }
                }
                "add_notes" -> {
                    val pid = obj["pattern"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                        .ifEmpty { defaultPatternId }
                    val chId = obj["channel"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                    val notesArr = obj["notes"] as? JsonArray
                    val replace = obj["replace"]?.jsonPrimitive?.booleanOrNull ?: false
                    if (chId.isEmpty() || notesArr == null) {
                        rejected.add("add_notes incomplet (channel/notes requis)")
                    } else {
                        val parsedNotes = parseNoteTuples(notesArr)
                        if (parsedNotes.isEmpty()) {
                            rejected.add("add_notes '$chId' sans note valide")
                        } else {
                            commands.add(AddNotesBatchCommand(pid, chId, parsedNotes, replace))
                            summaries.add("${parsedNotes.size} note(s) → '$chId'")
                        }
                    }
                }
                "set_automation" -> {
                    val target = obj["target"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                    val ptsArr = obj["points"] as? JsonArray
                    if (target.isEmpty() || ptsArr == null) {
                        rejected.add("set_automation incomplet")
                    } else {
                        val pts = ptsArr.mapNotNull { pElem ->
                            val pair = pElem as? JsonArray ?: return@mapNotNull null
                            if (pair.size < 2) return@mapNotNull null
                            val tick = pair[0].jsonPrimitive.longOrNull ?: return@mapNotNull null
                            val value = pair[1].jsonPrimitive.floatOrNull ?: return@mapNotNull null
                            if (tick < 0L || !value.isFinite()) return@mapNotNull null
                            AutomationPoint(tick = tick, value = value)
                        }
                        if (pts.isEmpty()) {
                            rejected.add("set_automation sans point valide")
                        } else {
                            commands.add(SetAutomationCommand(target, pts))
                            summaries.add("Automation '$target' (${pts.size} pts)")
                        }
                    }
                }
                "place_clip" -> {
                    val pid = obj["pattern"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                        .ifEmpty { defaultPatternId }
                    val track = obj["track"]?.jsonPrimitive?.intOrNull ?: 0
                    val bar = obj["bar"]?.jsonPrimitive?.intOrNull ?: 1
                    val length = obj["length"]?.jsonPrimitive?.intOrNull ?: 4
                    commands.add(PlaceClipCommand("clip_${pid}_${track}_${bar}", pid, track, bar, length))
                    summaries.add("Clip '$pid' piste $track mes. $bar ($length)")
                }
                "set_channel_volume" -> {
                    val chId = obj["channel"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                    val vol = obj["volume"]?.jsonPrimitive?.floatOrNull
                    if (chId.isEmpty() || vol == null || !vol.isFinite()) {
                        rejected.add("set_channel_volume invalide")
                    } else {
                        val clamped = vol.coerceIn(0f, 1.25f)
                        commands.add(SetChannelVolumeCommand(chId, clamped))
                        summaries.add("Volume '$chId' → ${(clamped * 100).toInt()}%")
                    }
                }
                "set_channel_pan" -> {
                    val chId = obj["channel"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                    val pan = obj["pan"]?.jsonPrimitive?.floatOrNull
                    if (chId.isEmpty() || pan == null || !pan.isFinite()) {
                        rejected.add("set_channel_pan invalide")
                    } else {
                        val clamped = pan.coerceIn(-1f, 1f)
                        commands.add(SetChannelPanCommand(chId, clamped))
                        summaries.add("Pan '$chId' → ${"%.2f".format(clamped)}")
                    }
                }
                "set_channel_mute" -> {
                    val chId = obj["channel"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                    val muted = obj["muted"]?.jsonPrimitive?.booleanOrNull
                    if (chId.isEmpty() || muted == null) {
                        rejected.add("set_channel_mute invalide")
                    } else {
                        commands.add(SetChannelMutedExplicitCommand(chId, muted))
                        summaries.add("${if (muted) "Mute" else "Unmute"} '$chId'")
                    }
                }
                "set_synth_preset" -> {
                    val chId = obj["channel"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                    if (chId.isEmpty()) {
                        rejected.add("set_synth_preset sans channel")
                    } else {
                        val preset = SynthParams(
                            presetName = obj["presetName"]?.jsonPrimitive?.contentOrNull ?: "AI Patch",
                            osc1Wave = obj["osc1Wave"]?.jsonPrimitive?.contentOrNull ?: "saw",
                            osc2Wave = obj["osc2Wave"]?.jsonPrimitive?.contentOrNull ?: "square",
                            osc3Wave = obj["osc3Wave"]?.jsonPrimitive?.contentOrNull ?: "sine",
                            cutoffHz = (obj["cutoffHz"]?.jsonPrimitive?.floatOrNull ?: 1600f).coerceIn(80f, 18000f),
                            resonance = (obj["resonance"]?.jsonPrimitive?.floatOrNull ?: 0.3f).coerceIn(0.05f, 0.9f),
                            attackSec = (obj["attackSec"]?.jsonPrimitive?.floatOrNull ?: 0.01f).coerceIn(0.001f, 4f),
                            decaySec = (obj["decaySec"]?.jsonPrimitive?.floatOrNull ?: 0.25f).coerceIn(0.01f, 4f),
                            sustain = (obj["sustain"]?.jsonPrimitive?.floatOrNull ?: 0.55f).coerceIn(0f, 1f),
                            releaseSec = (obj["releaseSec"]?.jsonPrimitive?.floatOrNull ?: 0.28f).coerceIn(0.01f, 5f)
                        )
                        commands.add(SetSynthParamsCommand(chId, preset))
                        summaries.add("Synth '$chId' : ${preset.presetName}")
                    }
                }
                else -> {
                    rejected.add("Action inconnue rejetée : '$op'")
                }
            }
        }

        if (commands.isEmpty()) {
            val reason = rejected.joinToString(" ; ").ifEmpty { "Aucune action valide reconnue." }
            return Result.failure(IllegalArgumentException(reason))
        }

        return Result.success(
            ParsedAiProposal(
                resume = resume,
                commands = commands,
                rejectedOps = rejected,
                actionSummaries = summaries,
                sourceLabel = sourceLabel,
                usedLocalFallback = false
            )
        )
    }

    private fun parseStepsArray(arr: JsonArray, targetStepCount: Int): List<StepData> {
        val result = MutableList(targetStepCount.coerceIn(16, 64)) { StepData() }
        // Case 1: binary/velocity pattern array of length 16/32/64 e.g. [1,0,0,0,1,0...]
        val allScalar = arr.all { it is JsonPrimitive }
        if (allScalar && arr.size >= 8) {
            val maxIdx = minOf(arr.size, result.size)
            val looksLikeIndices = arr.size < result.size && arr.all {
                val v = it.jsonPrimitive.intOrNull
                v != null && v >= 0 && v < result.size
            } && arr.any { (it.jsonPrimitive.intOrNull ?: 0) > 1 }

            if (looksLikeIndices) {
                for (elem in arr) {
                    val idx = elem.jsonPrimitive.intOrNull ?: continue
                    if (idx in result.indices) {
                        result[idx] = StepData(active = true, velocity = 0.88f, probability = 1f)
                    }
                }
            } else {
                for (i in 0 until maxIdx) {
                    val num = arr[i].jsonPrimitive.doubleOrNull ?: 0.0
                    if (num > 0.0) {
                        val vel = if (num <= 1.0) num.toFloat().coerceIn(0.2f, 1f)
                        else if (num <= 127.0) (num / 127.0).toFloat().coerceIn(0.2f, 1f)
                        else 0.88f
                        result[i] = StepData(active = true, velocity = vel, probability = 1f)
                    }
                }
            }
            return result
        }

        // Case 2: list of step indices or [index, velocity, probability] tuples
        for (elem in arr) {
            when (elem) {
                is JsonPrimitive -> {
                    val idx = elem.intOrNull ?: continue
                    if (idx in result.indices) {
                        result[idx] = StepData(true, 0.88f, 1f)
                    }
                }
                is JsonArray -> {
                    if (elem.isEmpty()) continue
                    val idx = elem[0].jsonPrimitive.intOrNull ?: continue
                    if (idx !in result.indices) continue
                    val vel = elem.getOrNull(1)?.jsonPrimitive?.floatOrNull ?: 0.88f
                    val normVel = if (vel > 1f) (vel / 127f).coerceIn(0.1f, 1f) else vel.coerceIn(0.1f, 1f)
                    val prob = elem.getOrNull(2)?.jsonPrimitive?.floatOrNull?.coerceIn(0f, 1f) ?: 1f
                    result[idx] = StepData(true, normVel, prob)
                }
                else -> Unit
            }
        }
        return result
    }

    private fun parseNoteTuples(arr: JsonArray): List<NoteEvent> {
        val out = mutableListOf<NoteEvent>()
        for (elem in arr) {
            val tuple = elem as? JsonArray ?: continue
            if (tuple.size < 3) continue
            val midi = tuple[0].jsonPrimitive.intOrNull ?: continue
            val start = tuple[1].jsonPrimitive.longOrNull ?: continue
            val dur = tuple[2].jsonPrimitive.longOrNull ?: continue
            val vel = tuple.getOrNull(3)?.jsonPrimitive?.intOrNull ?: 100
            if (midi !in 0..127 || start < 0L || dur < 1L) continue
            out.add(NoteEvent(midi, start, dur.coerceAtMost(1536L), vel.coerceIn(1, 127)))
        }
        return out
    }

    companion object {
        const val SYSTEM_PROMPT: String = """
Tu es l'assistant de composition de PulseForge (DAW mobile).
RÈGLE ABSOLUE : tu ne reçois JAMAIS d'audio, uniquement du JSON.
Réponds EXCLUSIVEMENT par un objet JSON valide (aucun texte hors JSON, pas de markdown) :
{"resume":"résumé court en français","actions":[...]}

Actions autorisées :
- {"op":"set_tempo","bpm":92} (40..240)
- {"op":"set_swing","swing":0.15} (0..0.75)
- {"op":"create_pattern","id":"p2","name":"Couplet","bars":1} (bars 1..4)
- {"op":"clear_pattern","pattern":"p1"}
- {"op":"set_steps","pattern":"p1","channel":"kick","steps":[1,0,0,0,1,0,0,0,1,0,0,0,1,0,0,0]}
  (canaux batterie: kick, snare, clap, chat, ohat, rim ; ou tuples [[step,vel,prob]])
- {"op":"add_notes","pattern":"p1","channel":"bass","notes":[[36,0,48,100],[39,96,24,90]]}
  (tuples [midi 0..127, startTick 96PPQ, durationTicks, velocity 1..127])
- {"op":"set_automation","target":"mix.bass.cutoff","points":[[0,300],[384,5000]]}
- {"op":"place_clip","pattern":"p1","track":0,"bar":1,"length":4}
- {"op":"set_channel_volume","channel":"kick","volume":0.9} (0..1.25)
- {"op":"set_channel_pan","channel":"chat","pan":0.2} (-1..1)
- {"op":"set_channel_mute","channel":"rim","muted":true}
- {"op":"set_synth_preset","channel":"bass","presetName":"Basse Raï","osc1Wave":"saw","cutoffHz":950,"resonance":0.4}
"""

        /**
         * Builds a compact JSON summary of only the active pattern and project metadata
         * to minimize token usage while giving the AI full musical context.
         */
        fun buildCompactProjectContext(
            project: PulseForgeProject,
            telemetry: AudioTelemetrySnapshot? = null
        ): String {
            val pat = project.activePattern
            return buildJsonObject {
                put("name", project.name)
                put("bpm", project.bpm)
                put("swing", project.swing)
                put("key", "${project.key.rootMidi} ${project.key.scale}")
                put("activePattern", pat.id)
                put("steps", pat.stepCount)
                put("playbackScope", project.playbackScope.name)
                if (project.songArrangement.isNotEmpty()) {
                    put("songArrangement", buildJsonArray {
                        project.songArrangement.take(16).forEach { add(JsonPrimitive(it)) }
                    })
                }
                val mappedIds = project.channels.map { it.id }.toSet()
                put("channels", buildJsonArray {
                    project.channels.forEach { ch ->
                        add(buildJsonObject {
                            put("id", ch.id)
                            put("type", ch.drumType.name)
                            put("vol", (ch.volume * 100).toInt() / 100.0)
                            put("pan", (ch.pan * 100).toInt() / 100.0)
                            put("muted", ch.muted)
                            val activeStepIdx = pat.channelSteps[ch.id]
                                ?.mapIndexedNotNull { idx, st -> if (st.active) idx else null }
                                .orEmpty()
                            if (activeStepIdx.isNotEmpty()) {
                                put("activeSteps", buildJsonArray { activeStepIdx.forEach { add(JsonPrimitive(it)) } })
                            }
                            val notes = pat.channelNotes[ch.id].orEmpty()
                            if (notes.isNotEmpty()) {
                                put("noteCount", notes.size)
                            }
                        })
                    }
                })
                val extraMelodic = pat.channelNotes.filterKeys { it !in mappedIds && pat.channelNotes[it]?.isNotEmpty() == true }
                if (extraMelodic.isNotEmpty()) {
                    put("melodicTracks", buildJsonArray {
                        extraMelodic.forEach { (id, list) ->
                            add(buildJsonObject {
                                put("id", id)
                                put("noteCount", list.size)
                            })
                        }
                    })
                }
                if (project.automations.isNotEmpty()) {
                    put("automations", buildJsonArray {
                        project.automations.take(8).forEach { lane ->
                            add(buildJsonObject {
                                put("target", lane.targetParam)
                                put("points", lane.points.size)
                                put("enabled", lane.enabled)
                            })
                        }
                    })
                }
                if (telemetry != null) {
                    put("meters", buildJsonObject {
                        put("peakL", (telemetry.peakLeft * 100).toInt() / 100.0)
                        put("peakR", (telemetry.peakRight * 100).toInt() / 100.0)
                        put("rmsL", (telemetry.rmsLeft * 100).toInt() / 100.0)
                        put("rmsR", (telemetry.rmsRight * 100).toInt() / 100.0)
                    })
                }
            }.toString()
        }
    }
}
