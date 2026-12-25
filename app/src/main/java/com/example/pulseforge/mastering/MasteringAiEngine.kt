package com.example.pulseforge.mastering

import com.example.pulseforge.model.ChannelData
import com.example.pulseforge.model.PulseForgeProject
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.util.Locale
import java.util.UUID
import kotlin.math.abs

/**
 * Pure Kotlin Mastering AI assistant engine (M4):
 * - Builds strictly numeric compact JSON (never audio samples)
 * - Parses LLM JSON proposals with strict numeric guardrails
 * - Provides a full offline rule-based mastering assistant
 * - Runs a closed-loop local analysis/makeup-gain convergence (max 5 iterations, ±0.5 LU)
 * - Diagnoses mix-origin issues ("Retour au mix") mapped to real project channels
 */
object MasteringAiEngine {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        prettyPrint = false
    }

    const val SYSTEM_PROMPT: String = """
Tu es un ingénieur de mastering expert. Tu ne reçois JAMAIS d'audio, uniquement des mesures numériques JSON.
Réponds STRICTEMENT avec un objet JSON valide (sans markdown) :
{"summary":"...","explanations":["..."],"actions":[{"type":"...","param":"...","value":0.0,"enabled":true,"reason":"..."}]}
Types autorisés :
- SELECT_STYLE (param: id de style : universel, naturel, percutant, clarte, bande_chaude, spatial, cinema, club, lofi, voix_avant, acoustique, trap, rai_chaabi)
- SET_INTENSITY (value: 0..10)
- SELECT_TARGET (param: nom de cible, ex: Spotify, Apple Music, YouTube, EBU R128)
- SET_EQ_BAND (param: index 0..7, value: gain dB -6..6)
- SET_TILT (value: -4..4)
- SET_WIDTH (value: 0.5..1.5)
- SET_MONO_SUB (value: 40..160 Hz)
- SET_COMPRESSOR (param: threshold|ratio|mix, enabled: bool, value: double)
- SET_MULTIBAND (enabled: bool)
- SET_TRANSIENT (param: attack|sustain, value: -1..1, enabled: bool)
- SET_SOFT_CLIP (value: driveDb 0..6, enabled: bool)
- SET_LIMITER_CEILING (value: -6..-0.1 dBTP)
- TOGGLE_CLEANUP (param: dc_offset|rumble|noise_reduction|de_hum|de_click|de_clip|de_esser|de_plosive|resonance|silence_trim|fades, enabled: bool, value: optional)
- LEARN_NOISE (enabled: true)
- TOGGLE_ENRICHMENT (param: saturation_tape|saturation_tube|exciter|bass_harmonics|air|warmth|reverb, enabled: bool, value: optional)
- APPLY_MATCH_EQ (enabled: true, value: 0..1)
Ne calcule PAS le gain exact vers les LUFS cibles : le moteur Kotlin le calcule automatiquement par boucle locale.
Explique chaque choix avec les chiffres mesurés.
"""

    @Serializable
    private data class CompactContextPayload(
        val metrics: CompactMasteringSummary,
        val sections: List<SectionEstimate>,
        val targetName: String,
        val targetLufs: Double,
        val targetTruePeakDbTp: Double,
        val activeStyle: String,
        val intensity: Int,
        val monoSubHz: Double,
        val stereoWidth: Double,
        val hasReference: Boolean,
        val channels: List<String>
    )

    fun buildCompactJsonContext(
        analysis: MasteringAnalysis,
        target: MasteringTarget,
        chain: MasteringChain,
        hasReference: Boolean,
        project: PulseForgeProject?
    ): String {
        val payload = CompactContextPayload(
            metrics = analysis.toCompactSummary(),
            sections = analysis.music.sections.take(6),
            targetName = target.name,
            targetLufs = target.integratedLufs,
            targetTruePeakDbTp = target.maxTruePeakDbTp,
            activeStyle = chain.styleId,
            intensity = chain.intensity,
            monoSubHz = chain.monoSubHz,
            stereoWidth = chain.stereoWidth,
            hasReference = hasReference,
            channels = project?.channels?.map { it.name }.orEmpty()
        )
        return json.encodeToString(payload)
    }

    data class RawActionPlan(
        val sourceLabel: String,
        val summary: String,
        val explanations: List<String>,
        val actions: List<MasteringAiAction>,
        val rejectedCount: Int = 0
    )

    /**
     * Parses an OpenAI-compatible response body or raw JSON string into a validated RawActionPlan.
     */
    fun parseLlmActionPlan(rawBody: String, sourceLabel: String): Result<RawActionPlan> = runCatching {
        val extracted = extractJsonContent(rawBody)
        val root = json.parseToJsonElement(extracted).jsonObject
        val summary = root["summary"]?.jsonPrimitive?.content?.take(300).orEmpty().ifBlank { "Proposition IA Mastering" }
        val explanations = root["explanations"]?.jsonArray?.mapNotNull { it.jsonPrimitive.content.take(220) }.orEmpty()
        val actionsArr = root["actions"]?.jsonArray ?: error("Champ 'actions' manquant dans la réponse JSON.")
        val valid = mutableListOf<MasteringAiAction>()
        var rejected = 0
        for (el in actionsArr) {
            val obj = runCatching { el.jsonObject }.getOrNull() ?: run { rejected++; continue }
            val rawType = obj["type"]?.jsonPrimitive?.content?.uppercase(Locale.US)?.trim() ?: run { rejected++; continue }
            val type = runCatching { MasteringAiActionType.valueOf(rawType) }.getOrNull() ?: run { rejected++; continue }
            val param = obj["param"]?.jsonPrimitive?.content?.trim().orEmpty()
            val value = obj["value"]?.jsonPrimitive?.doubleOrNull ?: 0.0
            val enabled = obj["enabled"]?.jsonPrimitive?.booleanOrNull ?: true
            val reason = obj["reason"]?.jsonPrimitive?.content?.take(180).orEmpty()
            if (!value.isFinite()) { rejected++; continue }
            valid += MasteringAiAction(type, param, value, enabled, reason)
        }
        require(valid.isNotEmpty()) { "Aucune action Mastering valide dans la réponse." }
        RawActionPlan(sourceLabel, summary, explanations, valid, rejected)
    }

    private fun extractJsonContent(raw: String): String {
        val trimmed = raw.trim()
        // If wrapped in OpenAI chat completion envelope { choices: [{ message: { content: "..." } }] }
        runCatching {
            val env = json.parseToJsonElement(trimmed).jsonObject
            val content = env["choices"]?.jsonArray?.firstOrNull()?.jsonObject
                ?.get("message")?.jsonObject?.get("content")?.jsonPrimitive?.content
            if (!content.isNullOrBlank()) return stripCodeFences(content)
        }
        return stripCodeFences(trimmed)
    }

    private fun stripCodeFences(s: String): String {
        var t = s.trim()
        if (t.startsWith("```")) {
            val firstNl = t.indexOf('\n')
            if (firstNl > 0) t = t.substring(firstNl + 1)
            val endFence = t.lastIndexOf("```")
            if (endFence > 0) t = t.substring(0, endFence)
        }
        val firstBrace = t.indexOf('{')
        val lastBrace = t.lastIndexOf('}')
        return if (firstBrace >= 0 && lastBrace > firstBrace) t.substring(firstBrace, lastBrace + 1) else t.trim()
    }

    /**
     * Full offline rule-based mastering engineer when network or providers are unavailable.
     */
    fun generateLocalPlan(
        prompt: String,
        analysis: MasteringAnalysis,
        target: MasteringTarget,
        hasReference: Boolean
    ): RawActionPlan {
        val p = prompt.lowercase(Locale.FRANCE)
        val actions = mutableListOf<MasteringAiAction>()
        val notes = mutableListOf<String>()
        val sp = analysis.spectrum
        val lv = analysis.levels
        val st = analysis.stereo
        val df = analysis.defects

        when {
            "spotify" in p -> {
                actions += MasteringAiAction(MasteringAiActionType.SELECT_TARGET, param = "Spotify", reason = "Cible -14 LUFS / -1 dBTP (-2 dBTP si chaud)")
                notes += "Cible Spotify sélectionnée (-14 LUFS)."
            }
            "apple" in p -> {
                actions += MasteringAiAction(MasteringAiActionType.SELECT_TARGET, param = "Apple Music", reason = "Cible Sound Check -16 LUFS / -1 dBTP")
                notes += "Cible Apple Music sélectionnée (-16 LUFS)."
            }
            "youtube" in p -> {
                actions += MasteringAiAction(MasteringAiActionType.SELECT_TARGET, param = "YouTube", reason = "Cible -14 LUFS / -1 dBTP")
                notes += "Cible YouTube sélectionnée (-14 LUFS)."
            }
            "ebu" in p || "radio" in p || "tv" in p -> {
                actions += MasteringAiAction(MasteringAiActionType.SELECT_TARGET, param = "EBU R128", reason = "Norme broadcast -23 LUFS / -1 dBTP")
                notes += "Cible EBU R128 sélectionnée (-23 LUFS)."
            }
            "club" in p -> {
                actions += MasteringAiAction(MasteringAiActionType.SELECT_STYLE, param = "club", reason = "Grave ferme et impact club")
                actions += MasteringAiAction(MasteringAiActionType.SET_MONO_SUB, value = 105.0, reason = "Sub centré pour sono club")
                notes += "Style Club activé avec sub en mono jusqu'à 105 Hz."
            }
        }

        if ("référence" in p || "reference" in p || "réf" in p) {
            if (hasReference) {
                actions += MasteringAiAction(MasteringAiActionType.APPLY_MATCH_EQ, enabled = true, value = 0.75, reason = "Match EQ limité à ±6 dB vers la référence")
                notes += "Match EQ appliqué à 75 % depuis la référence importée."
            } else {
                notes += "Aucune référence importée : ajoutez d'abord un fichier dans l'onglet Référence."
            }
        }

        if ("souffle" in p || "bruit" in p || "noise" in p) {
            actions += MasteringAiAction(MasteringAiActionType.LEARN_NOISE, enabled = true, reason = "Apprentissage du plancher de bruit (${fmt1(df.noiseFloorDb)} dB)")
            actions += MasteringAiAction(MasteringAiActionType.TOGGLE_CLEANUP, param = "noise_reduction", enabled = true, value = 0.6, reason = "Réduction de bruit douce")
            notes += "Profil de bruit appris (${fmt1(df.noiseFloorDb)} dB) et réduction activée à 60 %."
        }

        if ("50 hz" in p || "50hz" in p || "ronflement" in p || "hum" in p) {
            actions += MasteringAiAction(MasteringAiActionType.TOGGLE_CLEANUP, param = "de_hum", enabled = true, value = 50.0, reason = "Notches 50 Hz + harmoniques (+${fmt1(df.hum50HzProminenceDb)} dB)")
            notes += "De-hum 50 Hz activé (saillance mesurée : +${fmt1(df.hum50HzProminenceDb)} dB)."
        } else if ("60 hz" in p || "60hz" in p) {
            actions += MasteringAiAction(MasteringAiActionType.TOGGLE_CLEANUP, param = "de_hum", enabled = true, value = 60.0, reason = "Notches 60 Hz + harmoniques")
            notes += "De-hum 60 Hz activé."
        }

        if ("de-ess" in p || "sibil" in p) {
            actions += MasteringAiAction(MasteringAiActionType.TOGGLE_CLEANUP, param = "de_esser", enabled = true, value = 0.65, reason = "Sibilance 5-9 kHz à ${fmt1(sp.sibilanceDb)} dB")
            notes += "De-esser activé pour adoucir 5-9 kHz (${fmt1(sp.sibilanceDb)} dB)."
        }

        if ("nettoy" in p || "clean" in p || abs(lv.dcOffsetLeft) > 0.005 || abs(lv.dcOffsetRight) > 0.005) {
            actions += MasteringAiAction(MasteringAiActionType.TOGGLE_CLEANUP, param = "dc_offset", enabled = true, reason = "Offset DC G/D : ${fmt3(lv.dcOffsetLeft)}/${fmt3(lv.dcOffsetRight)}")
            actions += MasteringAiAction(MasteringAiActionType.TOGGLE_CLEANUP, param = "rumble", enabled = true, value = 32.0, reason = "Filtre coupe-bas subsonique 32 Hz")
            notes += "Offset DC et anti-grondement (32 Hz) activés."
        }

        if ("basse propre" in p || "boue" in p || "mud" in p || sp.mudDb > sp.midDb + 4.0) {
            actions += MasteringAiAction(MasteringAiActionType.SET_EQ_BAND, param = "3", value = -2.2, reason = "Boue 200-500 Hz mesurée à ${fmt1(sp.mudDb)} dB")
            actions += MasteringAiAction(MasteringAiActionType.SET_MONO_SUB, value = 95.0, reason = "Largeur sub mesurée à ${(st.widthSub * 100).toInt()} %")
            notes += "Correction bas-médium (-2,2 dB à 500 Hz) et sub en mono sous 95 Hz."
        }

        if ("puissant" in p || "fort" in p || "louder" in p) {
            actions += MasteringAiAction(MasteringAiActionType.SET_COMPRESSOR, param = "ratio", enabled = true, value = 2.4, reason = "Contrôle doux sans écraser (LRA ${fmt1(analysis.loudness.lraLu)} LU)")
            actions += MasteringAiAction(MasteringAiActionType.SET_SOFT_CLIP, enabled = true, value = 2.0, reason = "Soft clip léger avant limiteur")
            actions += MasteringAiAction(MasteringAiActionType.SET_INTENSITY, value = 7.0, reason = "Intensité relevée à 7/10")
            notes += "Soft clip (+2 dB) et compression douce pour gagner du niveau sans pompage."
        }

        if ("punch" in p || "percut" in p) {
            actions += MasteringAiAction(MasteringAiActionType.SET_TRANSIENT, param = "attack", enabled = true, value = 0.35, reason = "Rehausse l'attaque des transitoires")
            actions += MasteringAiAction(MasteringAiActionType.SET_COMPRESSOR, param = "ratio", enabled = true, value = 2.2, reason = "Colle du bus sans tuer les crêtes")
            notes += "Transitoires +35 % pour plus de punch."
        }

        if ("clair" in p || "brill" in p || "air" in p) {
            actions += MasteringAiAction(MasteringAiActionType.SET_TILT, value = 1.6, reason = "Centroïde spectral à ${sp.centroidHz.toInt()} Hz")
            actions += MasteringAiAction(MasteringAiActionType.TOGGLE_ENRICHMENT, param = "air", enabled = true, value = 2.0, reason = "Ouverture > 10 kHz (+2,0 dB)")
            notes += "Tilt tonal +1,6 dB et Air +2,0 dB pour clarifier le haut du spectre."
        }

        if ("chaud" in p || "bande" in p || "warm" in p) {
            actions += MasteringAiAction(MasteringAiActionType.TOGGLE_ENRICHMENT, param = "saturation_tape", enabled = true, value = 0.35, reason = "Saturation bande douce")
            actions += MasteringAiAction(MasteringAiActionType.TOGGLE_ENRICHMENT, param = "warmth", enabled = true, value = 1.8, reason = "Chaleur ~210 Hz (+1,8 dB)")
            notes += "Saturation bande (35 %) et Chaleur +1,8 dB."
        }

        if ("large" in p || "spatial" in p || "stereo" in p) {
            actions += MasteringAiAction(MasteringAiActionType.SET_WIDTH, value = 1.22, reason = "Largeur stéréo élargie (corr. ${fmt2(st.correlation)})")
            actions += MasteringAiAction(MasteringAiActionType.SET_MONO_SUB, value = 95.0, reason = "Graves préservés en mono")
            notes += "Largeur stéréo portée à 122 % avec graves en mono (< 95 Hz)."
        }

        if (actions.isEmpty()) {
            actions += MasteringAiAction(MasteringAiActionType.SELECT_STYLE, param = "universel", reason = "Base équilibrée")
            actions += MasteringAiAction(MasteringAiActionType.SET_COMPRESSOR, param = "ratio", enabled = true, value = 2.0, reason = "Contrôle dynamique transparent")
            actions += MasteringAiAction(MasteringAiActionType.TOGGLE_CLEANUP, param = "rumble", enabled = true, value = 30.0, reason = "Propreté subsonique")
            notes += "Réglage auto équilibré vers ${fmt1(target.integratedLufs)} LUFS (actuel ${fmt1(analysis.loudness.integratedLufs)} LUFS)."
        }

        actions += MasteringAiAction(
            MasteringAiActionType.SET_LIMITER_CEILING,
            value = target.maxTruePeakDbTp.coerceIn(-6.0, -0.1),
            reason = "Plafond true peak conforme à ${target.name}"
        )

        return RawActionPlan(
            sourceLabel = "Local (règles)",
            summary = "Plan local calibré (${actions.size} actions) vers ${target.name} (${fmt1(target.integratedLufs)} LUFS).",
            explanations = notes,
            actions = actions
        )
    }

    /**
     * Applies validated actions with strict guardrails (parameter clamping) onto chain/cleanup/enrichment/target.
     */
    fun applyActionPlan(
        plan: RawActionPlan,
        baseChain: MasteringChain,
        baseCleanup: CleanupSettings,
        baseEnrichment: EnrichmentSettings,
        availableTargets: List<MasteringTarget>,
        baseTarget: MasteringTarget,
        matchEqDeltas: List<Double>?,
        sourceNoiseFloorDb: Double?
    ): Quadruple<MasteringChain, CleanupSettings, EnrichmentSettings, MasteringTarget> {
        var chain = baseChain
        var cleanup = baseCleanup
        var enrich = baseEnrichment
        var target = baseTarget

        for (a in plan.actions) {
            when (a.type) {
                MasteringAiActionType.SELECT_STYLE -> {
                    val preset = MasteringStylesCatalog.BUILT_IN_STYLES.firstOrNull {
                        it.id.equals(a.param, ignoreCase = true) || it.name.equals(a.param, ignoreCase = true)
                    }
                    if (preset != null) {
                        chain = preset.chain.copy(limiter = chain.limiter)
                    }
                }
                MasteringAiActionType.SET_INTENSITY -> {
                    chain = chain.copy(intensity = a.value.toInt().coerceIn(0, 10))
                }
                MasteringAiActionType.SELECT_TARGET -> {
                    val found = availableTargets.firstOrNull { it.name.contains(a.param, ignoreCase = true) }
                    if (found != null) {
                        target = found
                        chain = chain.copy(limiter = chain.limiter.copy(ceilingDbTp = found.maxTruePeakDbTp.coerceIn(-6.0, -0.1)))
                    }
                }
                MasteringAiActionType.SET_EQ_BAND -> {
                    val idx = a.param.toIntOrNull()?.coerceIn(0, chain.eqBands.lastIndex) ?: continue
                    val clampedGain = a.value.coerceIn(-6.0, 6.0)
                    chain = chain.copy(
                        eqBands = chain.eqBands.mapIndexed { i, b ->
                            if (i == idx) b.copy(enabled = a.enabled, gainDb = clampedGain) else b
                        }
                    )
                }
                MasteringAiActionType.SET_TILT -> {
                    chain = chain.copy(tiltAndMatch = chain.tiltAndMatch.copy(tiltEnabled = a.enabled, tiltDb = a.value.coerceIn(-4.0, 4.0)))
                }
                MasteringAiActionType.SET_WIDTH -> {
                    chain = chain.copy(stereoWidth = a.value.coerceIn(0.5, 1.5))
                }
                MasteringAiActionType.SET_MONO_SUB -> {
                    chain = chain.copy(monoSubHz = a.value.coerceIn(40.0, 160.0))
                }
                MasteringAiActionType.SET_COMPRESSOR -> {
                    val c = chain.compressor
                    chain = chain.copy(
                        compressor = when (a.param.lowercase(Locale.US)) {
                            "threshold" -> c.copy(enabled = a.enabled, thresholdDb = a.value.coerceIn(-36.0, -2.0))
                            "ratio" -> c.copy(enabled = a.enabled, ratio = a.value.coerceIn(1.1, 6.0))
                            "mix" -> c.copy(enabled = a.enabled, parallelMix = a.value.coerceIn(0.0, 1.0))
                            else -> c.copy(enabled = a.enabled)
                        }
                    )
                }
                MasteringAiActionType.SET_MULTIBAND -> {
                    chain = chain.copy(multiband = chain.multiband.copy(enabled = a.enabled))
                }
                MasteringAiActionType.SET_TRANSIENT -> {
                    val tr = chain.transient
                    chain = chain.copy(
                        transient = when (a.param.lowercase(Locale.US)) {
                            "sustain" -> tr.copy(enabled = a.enabled, sustainAmount = a.value.coerceIn(-1.0, 1.0))
                            else -> tr.copy(enabled = a.enabled, attackAmount = a.value.coerceIn(-1.0, 1.0))
                        }
                    )
                }
                MasteringAiActionType.SET_SOFT_CLIP -> {
                    chain = chain.copy(softClipper = chain.softClipper.copy(enabled = a.enabled, driveDb = a.value.coerceIn(0.0, 6.0)))
                }
                MasteringAiActionType.SET_LIMITER_CEILING -> {
                    chain = chain.copy(limiter = chain.limiter.copy(enabled = true, ceilingDbTp = a.value.coerceIn(-6.0, -0.1)))
                }
                MasteringAiActionType.LEARN_NOISE -> {
                    if (sourceNoiseFloorDb != null) {
                        cleanup = cleanup.copy(learnedNoiseFloorDb = sourceNoiseFloorDb.coerceIn(-96.0, -24.0))
                    }
                }
                MasteringAiActionType.TOGGLE_CLEANUP -> {
                    cleanup = when (a.param.lowercase(Locale.US)) {
                        "dc_offset" -> cleanup.copy(dcOffsetEnabled = a.enabled)
                        "rumble" -> cleanup.copy(rumbleEnabled = a.enabled, rumbleFreqHz = if (a.value in 20.0..120.0) a.value else cleanup.rumbleFreqHz)
                        "noise_reduction" -> cleanup.copy(noiseReductionEnabled = a.enabled, noiseReductionAmount = if (a.value in 0.05..1.0) a.value else cleanup.noiseReductionAmount)
                        "de_hum" -> cleanup.copy(deHumEnabled = a.enabled, deHumFreqHz = if (a.value >= 55.0) 60 else 50)
                        "de_click" -> cleanup.copy(deClickEnabled = a.enabled)
                        "de_clip" -> cleanup.copy(deClipEnabled = a.enabled)
                        "de_esser" -> cleanup.copy(deEsserEnabled = a.enabled, deEsserAmount = if (a.value in 0.05..1.0) a.value else cleanup.deEsserAmount)
                        "de_plosive" -> cleanup.copy(dePlosiveEnabled = a.enabled)
                        "resonance" -> cleanup.copy(resonanceEnabled = a.enabled)
                        "silence_trim" -> cleanup.copy(silenceTrimEnabled = a.enabled)
                        "fades" -> cleanup.copy(fadesEnabled = a.enabled)
                        else -> cleanup
                    }
                }
                MasteringAiActionType.TOGGLE_ENRICHMENT -> {
                    enrich = when (a.param.lowercase(Locale.US)) {
                        "saturation_tape" -> enrich.copy(saturationEnabled = a.enabled, saturationType = SaturationType.TAPE, saturationDrive = if (a.value in 0.05..1.0) a.value else 0.3)
                        "saturation_tube" -> enrich.copy(saturationEnabled = a.enabled, saturationType = SaturationType.TUBE, saturationDrive = if (a.value in 0.05..1.0) a.value else 0.3)
                        "exciter" -> enrich.copy(exciterEnabled = a.enabled, exciterAmount = if (a.value in 0.05..1.0) a.value else 0.25)
                        "bass_harmonics" -> enrich.copy(bassHarmonicsEnabled = a.enabled, bassHarmonicsAmount = if (a.value in 0.05..1.0) a.value else 0.25)
                        "air" -> enrich.copy(airEnabled = a.enabled, airDb = if (a.value != 0.0) a.value.coerceIn(-2.0, 5.0) else 1.5)
                        "warmth" -> enrich.copy(warmthEnabled = a.enabled, warmthDb = if (a.value != 0.0) a.value.coerceIn(-2.0, 5.0) else 1.5)
                        "reverb" -> enrich.copy(reverbEnabled = a.enabled, reverbMix = if (a.value > 0.0) a.value.coerceIn(0.0, 0.15) else 0.06)
                        else -> enrich
                    }
                }
                MasteringAiActionType.APPLY_MATCH_EQ -> {
                    if (!matchEqDeltas.isNullOrEmpty()) {
                        chain = chain.copy(
                            tiltAndMatch = chain.tiltAndMatch.copy(
                                matchEnabled = a.enabled,
                                matchAmount = (if (a.value > 0.0) a.value else 0.7).coerceIn(0.0, 1.0),
                                matchDeltasDb = matchEqDeltas.map { it.coerceIn(-6.0, 6.0) }
                            )
                        )
                    }
                }
                MasteringAiActionType.MIX_RETURN -> Unit
            }
        }
        return Quadruple(chain, cleanup, enrich, target)
    }

    /**
     * Exact gain & guardrail evaluator (up to 5 closed-loop iterations, ±0.5 LU tolerance).
     * The exact gain toward target LUFS is computed strictly in Kotlin, never by the LLM.
     */
    fun runIterativeGainLoop(
        startChain: MasteringChain,
        target: MasteringTarget,
        measureCandidate: (MasteringChain) -> IterationMeasurement,
        maxIterations: Int = 5
    ): IterationLoopResult {
        var chain = startChain.copy(
            limiter = startChain.limiter.copy(
                enabled = true,
                ceilingDbTp = target.maxTruePeakDbTp.coerceIn(-6.0, -0.1)
            )
        )
        val logs = mutableListOf<MasteringAiIterationLog>()
        var last = measureCandidate(chain)

        for (iter in 1..maxIterations) {
            val lufsDiff = target.integratedLufs - last.integratedLufs
            val tpOver = last.truePeakDbTp - target.maxTruePeakDbTp

            if (abs(lufsDiff) <= 0.5 && tpOver <= 0.05) {
                logs += MasteringAiIterationLog(
                    iteration = iter,
                    integratedLufs = last.integratedLufs,
                    truePeakDbTp = last.truePeakDbTp,
                    plrDb = last.plrDb,
                    maxLimiterGrDb = last.maxLimiterGrDb,
                    appliedGainDeltaDb = 0.0,
                    note = "Cible atteinte (±0,5 LU, true peak conforme)."
                )
                break
            }

            // Compute exact step gain in code (clamped safely to avoid exploding limiter)
            val deltaGain = lufsDiff.coerceIn(-6.0, 6.0)
            val nextInputGain = (chain.inputGainDb + deltaGain).coerceIn(-12.0, 14.0)
            val actualDelta = nextInputGain - chain.inputGainDb
            var nextCeiling = chain.limiter.ceilingDbTp
            if (tpOver > 0.05) {
                nextCeiling = (nextCeiling - (tpOver + 0.15)).coerceIn(-6.0, -0.1)
            }
            chain = chain.copy(
                inputGainDb = nextInputGain,
                limiter = chain.limiter.copy(ceilingDbTp = nextCeiling)
            )
            last = measureCandidate(chain)
            logs += MasteringAiIterationLog(
                iteration = iter,
                integratedLufs = last.integratedLufs,
                truePeakDbTp = last.truePeakDbTp,
                plrDb = last.plrDb,
                maxLimiterGrDb = last.maxLimiterGrDb,
                appliedGainDeltaDb = actualDelta,
                note = "Ajustement exact ${String.format(Locale.FRANCE, "%+.1f", actualDelta)} dB → ${fmt1(last.integratedLufs)} LUFS"
            )
            if (abs(actualDelta) < 0.05 && tpOver <= 0.05) break
        }

        val alerts = evaluateGuardrails(last, target)
        return IterationLoopResult(
            finalChain = chain,
            finalMeasurement = last,
            iterations = logs,
            guardrails = alerts
        )
    }

    fun evaluateGuardrails(m: IterationMeasurement, target: MasteringTarget): List<MasteringGuardrailAlert> {
        val alerts = mutableListOf<MasteringGuardrailAlert>()
        if (m.maxLimiterGrDb > 4.0) {
            alerts += MasteringGuardrailAlert(
                code = "LIMITER_GR_HIGH",
                title = "Réduction limiteur élevée",
                message = "Le limiteur réduit de ${fmt1(m.maxLimiterGrDb)} dB (> 4,0 dB). Risque d'écrasement ou de pompage.",
                isCritical = m.maxLimiterGrDb > 6.0
            )
        }
        if (m.plrDb < 8.0) {
            alerts += MasteringGuardrailAlert(
                code = "PLR_LOW",
                title = "PLR faible (< 8 dB)",
                message = "Dynamique crête-à-loudness mesurée à ${fmt1(m.plrDb)} dB. Pensez à baisser le gain d'entrée ou l'intensité.",
                isCritical = m.plrDb < 6.0
            )
        }
        if (m.truePeakDbTp > target.maxTruePeakDbTp + 0.1) {
            alerts += MasteringGuardrailAlert(
                code = "TRUE_PEAK_OVER",
                title = "True peak au-dessus du plafond",
                message = "${fmt2(m.truePeakDbTp)} dBTP dépasse ${fmt1(target.maxTruePeakDbTp)} dBTP (${target.name}).",
                isCritical = true
            )
        }
        return alerts
    }

    /**
     * Proposes concrete mixer-level corrections ("Retour au mix") when issues originate from stems.
     */
    fun analyzeMixReturnSuggestions(
        analysis: MasteringAnalysis,
        project: PulseForgeProject
    ): List<MixReturnSuggestion> {
        val sp = analysis.spectrum
        val list = mutableListOf<MixReturnSuggestion>()
        val channels = project.channels
        val kick = channels.firstOrNull { it.name.contains("kick", true) || it.drumType.name.contains("KICK") }
        val bass = channels.firstOrNull { it.name.contains("bass", true) || it.name.contains("808", true) || it.name.contains("sub", true) }
        val lead = channels.firstOrNull { it.name.contains("lead", true) || it.name.contains("synth", true) || it.name.contains("vox", true) || it.name.contains("voix", true) }

        if (sp.subDb > sp.midDb + 6.0 && bass != null) {
            list += MixReturnSuggestion(
                id = "mix_sub_bass",
                channelId = bass.id,
                channelName = bass.name,
                issueTitle = "Excès de sub sur ${bass.name}",
                reasonWithNumbers = "Sub (20-60 Hz) à ${fmt1(sp.subDb)} dB vs médium ${fmt1(sp.midDb)} dB. Baisser la basse et activer le sidechain depuis le kick nettoiera le master.",
                gainDeltaDb = -2.0f,
                eqLowDeltaDb = -2.5f,
                enableSidechainFromKick = kick != null
            )
        }

        if (sp.mudDb > sp.midDb + 3.0) {
            val targetCh: ChannelData? = bass ?: kick ?: channels.firstOrNull()
            if (targetCh != null) {
                list += MixReturnSuggestion(
                    id = "mix_mud",
                    channelId = targetCh.id,
                    channelName = targetCh.name,
                    issueTitle = "Boue bas-médium (200-500 Hz)",
                    reasonWithNumbers = "Bande 200-500 Hz à ${fmt1(sp.mudDb)} dB (+${fmt1(sp.mudDb - sp.midDb)} dB vs médium). Creuser le bas-médium dans le mixeur évite de sur-traiter le master.",
                    eqMidDeltaDb = -2.0f,
                    eqLowDeltaDb = -1.0f
                )
            }
        }

        if ((sp.harshnessDb > sp.midDb + 2.5 || sp.sibilanceDb > sp.midDb + 1.5) && lead != null) {
            list += MixReturnSuggestion(
                id = "mix_harsh_lead",
                channelId = lead.id,
                channelName = lead.name,
                issueTitle = "Agressivité 2-9 kHz sur ${lead.name}",
                reasonWithNumbers = "Dureté ${fmt1(sp.harshnessDb)} dB / Sibilance ${fmt1(sp.sibilanceDb)} dB. Adoucir les aigus et compresser légèrement la piste source.",
                gainDeltaDb = -1.0f,
                eqHighDeltaDb = -2.5f,
                enableComp = true
            )
        }

        if (analysis.levels.clippedSamples > 0 && kick != null) {
            list += MixReturnSuggestion(
                id = "mix_clip_headroom",
                channelId = kick.id,
                channelName = kick.name,
                issueTitle = "Marge insuffisante (${analysis.levels.clippedSamples} écrêtages)",
                reasonWithNumbers = "Le mix sature avant le mastering. Réduire le gain du kick (-2,5 dB) redonne de la marge au limiteur.",
                gainDeltaDb = -2.5f
            )
        }

        return list
    }

    data class IterationMeasurement(
        val integratedLufs: Double,
        val truePeakDbTp: Double,
        val plrDb: Double,
        val maxLimiterGrDb: Double
    )

    data class IterationLoopResult(
        val finalChain: MasteringChain,
        val finalMeasurement: IterationMeasurement,
        val iterations: List<MasteringAiIterationLog>,
        val guardrails: List<MasteringGuardrailAlert>
    )

    data class Quadruple<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

    private fun fmt1(v: Double): String = String.format(Locale.FRANCE, "%.1f", v)
    private fun fmt2(v: Double): String = String.format(Locale.FRANCE, "%.2f", v)
    private fun fmt3(v: Double): String = String.format(Locale.FRANCE, "%.3f", v)
}
