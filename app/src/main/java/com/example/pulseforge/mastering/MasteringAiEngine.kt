package com.example.pulseforge.mastering

import com.example.pulseforge.model.PulseForgeProject
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.util.Locale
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
    ): RawActionPlan = MasteringAiLocalPlanner.generateLocalPlan(prompt, analysis, target, hasReference)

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
    ): Quadruple<MasteringChain, CleanupSettings, EnrichmentSettings, MasteringTarget> =
        MasteringAiLocalPlanner.applyActionPlan(
            plan = plan,
            baseChain = baseChain,
            baseCleanup = baseCleanup,
            baseEnrichment = baseEnrichment,
            availableTargets = availableTargets,
            baseTarget = baseTarget,
            matchEqDeltas = matchEqDeltas,
            sourceNoiseFloorDb = sourceNoiseFloorDb
        )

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
    ): List<MixReturnSuggestion> = MasteringAiLocalPlanner.analyzeMixReturnSuggestions(analysis, project)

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
}
