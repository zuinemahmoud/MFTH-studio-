package com.example.pulseforge.ai

import com.example.pulseforge.model.PulseForgeProject
import com.example.pulseforge.providers.OpenAiCompatibleClient
import com.example.pulseforge.providers.ProviderConfig
import com.example.pulseforge.providers.ProviderHttpResult
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlin.coroutines.coroutineContext

/**
 * Abstraction enabling deterministic unit tests of the fallback state machine
 * without touching the real network.
 */
interface AiTransportAdapter {
    suspend fun discoverModels(provider: ProviderConfig, apiKey: String?): Result<List<String>>
    suspend fun sendCompletion(
        provider: ProviderConfig,
        apiKey: String?,
        modelId: String,
        systemPrompt: String,
        userPrompt: String
    ): ProviderHttpResult
}

class OkHttpAiTransportAdapter(
    private val client: OpenAiCompatibleClient
) : AiTransportAdapter {
    override suspend fun discoverModels(provider: ProviderConfig, apiKey: String?): Result<List<String>> =
        client.discoverModels(provider, apiKey)

    override suspend fun sendCompletion(
        provider: ProviderConfig,
        apiKey: String?,
        modelId: String,
        systemPrompt: String,
        userPrompt: String
    ): ProviderHttpResult = client.sendChatCompletion(
        provider = provider,
        apiKey = apiKey,
        modelId = modelId,
        systemPrompt = systemPrompt,
        userPrompt = userPrompt
    )
}

enum class FallbackBudget(val label: String, val maxDurationMs: Long) {
    LIVE_10S("10 s (Live)", 10_000L),
    STANDARD_60S("60 s", 60_000L),
    UNLIMITED("Illimité", Long.MAX_VALUE)
}

data class FallbackAttemptResult(
    val proposal: ParsedAiProposal,
    val usedProviderId: String? = null,
    val updatedProviders: List<ProviderConfig>,
    val statusLog: List<String>
)

/**
 * Endless fallback loop over ordered enabled providers:
 * - 429: respects Retry-After cooldown and jumps to next provider
 * - 401/403: auto-disables provider and warns user
 * - 404: re-discovers models once for that provider
 * - 5xx / timeout / bad JSON: repairs JSON, retries ONCE with error message, then next provider
 * - Loops with exponential backoff until success, cancellation, or budget expiry
 * - Falls back to [LocalAlgorithmicGenerator] if no remote providers succeed
 */
class FallbackOrchestrator(
    private val transport: AiTransportAdapter,
    private val parser: AiActionParser,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val sleeper: suspend (Long) -> Unit = { delay(it) }
) {
    suspend fun executeWithFallback(
        userPrompt: String,
        project: PulseForgeProject,
        compactContextJson: String,
        providers: List<ProviderConfig>,
        apiKeyLookup: (String) -> String?,
        budget: FallbackBudget = FallbackBudget.STANDARD_60S,
        onProgress: (String) -> Unit = {}
    ): FallbackAttemptResult {
        val mutableProviders = providers.toMutableList()
        val logs = mutableListOf<String>()
        val startTime = clockMs()
        val fullUserPrompt = "Projet actuel (JSON compact) : $compactContextJson\nDemande : $userPrompt"

        fun log(msg: String) {
            logs.add(msg)
            onProgress(msg)
        }

        val hasAnyEnabled = mutableProviders.any { it.enabled }
        if (!hasAnyEnabled) {
            log("Aucun fournisseur actif → secours algorithmique local.")
            return FallbackAttemptResult(
                proposal = LocalAlgorithmicGenerator.generateFromPrompt(userPrompt, project),
                updatedProviders = mutableProviders,
                statusLog = logs
            )
        }

        var backoffMs = 800L
        var pass = 0

        while (true) {
            coroutineContext.ensureActive()
            val elapsed = clockMs() - startTime
            if (elapsed >= budget.maxDurationMs) {
                log("Budget écoulé (${budget.label}) → secours algorithmique local.")
                return FallbackAttemptResult(
                    proposal = LocalAlgorithmicGenerator.generateFromPrompt(userPrompt, project),
                    updatedProviders = mutableProviders,
                    statusLog = logs
                )
            }

            val enabledIndices = mutableProviders.indices.filter { mutableProviders[it].enabled }
            if (enabledIndices.isEmpty()) {
                log("Tous les fournisseurs ont été désactivés → secours algorithmique local.")
                return FallbackAttemptResult(
                    proposal = LocalAlgorithmicGenerator.generateFromPrompt(userPrompt, project),
                    updatedProviders = mutableProviders,
                    statusLog = logs
                )
            }

            pass++
            var anyAttemptedThisPass = false
            var minRemainingCooldown = Long.MAX_VALUE

            for (idx in enabledIndices) {
                coroutineContext.ensureActive()
                if (clockMs() - startTime >= budget.maxDurationMs) break

                var prov = mutableProviders[idx]
                val now = clockMs()
                if (prov.cooldownUntilMs > now) {
                    val rem = prov.cooldownUntilMs - now
                    if (rem < minRemainingCooldown) minRemainingCooldown = rem
                    continue
                }

                anyAttemptedThisPass = true
                val apiKey = apiKeyLookup(prov.id)

                // Ensure we have a model ID via auto-discovery (cached 24h)
                var activeModel = prov.modelId.trim()
                if (activeModel.isEmpty() || !prov.isModelCacheFresh(now) && prov.modelMode.name == "AUTO") {
                    log("Découverte des modèles : ${prov.name}…")
                    val disc = transport.discoverModels(prov, apiKey)
                    disc.onSuccess { discovered ->
                        activeModel = if (activeModel.isNotEmpty() && activeModel in discovered) activeModel else discovered.first()
                        prov = prov.copy(
                            modelId = activeModel,
                            cachedModels = discovered,
                            modelsCachedAtMs = clockMs(),
                            lastError = null
                        )
                        mutableProviders[idx] = prov
                    }.onFailure { err ->
                        prov = prov.copy(lastError = err.message)
                        mutableProviders[idx] = prov
                        log("${prov.name} : découverte échouée (${err.message}).")
                    }
                }

                if (activeModel.isEmpty()) {
                    continue
                }

                log("Appel ${prov.name} ($activeModel)…")
                val result = transport.sendCompletion(
                    provider = prov,
                    apiKey = apiKey,
                    modelId = activeModel,
                    systemPrompt = AiActionParser.SYSTEM_PROMPT,
                    userPrompt = fullUserPrompt
                )

                when (result.statusCode) {
                    in 200..299 -> {
                        prov = prov.copy(lastLatencyMs = result.latencyMs, lastError = null)
                        mutableProviders[idx] = prov

                        val parsed = parser.parseProposal(result.body, project, sourceLabel = "${prov.name} · $activeModel")
                        if (parsed.isSuccess) {
                            log("Réponse valide de ${prov.name} (${result.latencyMs} ms).")
                            return FallbackAttemptResult(
                                proposal = parsed.getOrThrow(),
                                usedProviderId = prov.id,
                                updatedProviders = mutableProviders,
                                statusLog = logs
                            )
                        }

                        // Invalid JSON: retry ONCE with exact validation error message
                        val parseError = parsed.exceptionOrNull()?.message ?: "JSON invalide"
                        log("${prov.name} : JSON invalide, nouvelle tentative corrigée…")
                        val retryPrompt = "$fullUserPrompt\n\nERREUR PRÉCÉDENTE : $parseError\nRenvoie uniquement un objet JSON valide {\"resume\":\"...\",\"actions\":[...]}."
                        val retryResp = transport.sendCompletion(
                            provider = prov,
                            apiKey = apiKey,
                            modelId = activeModel,
                            systemPrompt = AiActionParser.SYSTEM_PROMPT,
                            userPrompt = retryPrompt
                        )
                        if (retryResp.statusCode in 200..299) {
                            val retryParsed = parser.parseProposal(retryResp.body, project, sourceLabel = "${prov.name} · $activeModel")
                            if (retryParsed.isSuccess) {
                                log("Réponse corrigée acceptée de ${prov.name}.")
                                return FallbackAttemptResult(
                                    proposal = retryParsed.getOrThrow(),
                                    usedProviderId = prov.id,
                                    updatedProviders = mutableProviders,
                                    statusLog = logs
                                )
                            }
                        }
                        prov = prov.copy(lastError = "JSON invalide")
                        mutableProviders[idx] = prov
                    }

                    429 -> {
                        val waitSec = (result.retryAfterSeconds ?: 10L).coerceIn(1L, 120L)
                        val cooldownUntil = clockMs() + waitSec * 1000L
                        prov = prov.copy(
                            cooldownUntilMs = cooldownUntil,
                            lastError = "429 limite atteinte (pause ${waitSec}s)"
                        )
                        mutableProviders[idx] = prov
                        log("${prov.name} : 429 → pause ${waitSec}s, suivant.")
                    }

                    401, 403 -> {
                        prov = prov.copy(
                            enabled = false,
                            lastError = "HTTP ${result.statusCode} · Clé invalide (désactivé)"
                        )
                        mutableProviders[idx] = prov
                        log("${prov.name} : HTTP ${result.statusCode} → désactivé automatiquement.")
                    }

                    404 -> {
                        log("${prov.name} : HTTP 404 → redécouverte des modèles…")
                        val rediscovered = transport.discoverModels(prov, apiKey)
                        rediscovered.onSuccess { list ->
                            val newModel = list.firstOrNull { it != activeModel } ?: list.firstOrNull().orEmpty()
                            prov = prov.copy(
                                modelId = newModel,
                                cachedModels = list,
                                modelsCachedAtMs = clockMs(),
                                lastError = null
                            )
                            mutableProviders[idx] = prov
                            if (newModel.isNotEmpty()) {
                                val retry404 = transport.sendCompletion(
                                    provider = prov,
                                    apiKey = apiKey,
                                    modelId = newModel,
                                    systemPrompt = AiActionParser.SYSTEM_PROMPT,
                                    userPrompt = fullUserPrompt
                                )
                                if (retry404.statusCode in 200..299) {
                                    val p404 = parser.parseProposal(retry404.body, project, sourceLabel = "${prov.name} · $newModel")
                                    if (p404.isSuccess) {
                                        return FallbackAttemptResult(
                                            proposal = p404.getOrThrow(),
                                            usedProviderId = prov.id,
                                            updatedProviders = mutableProviders,
                                            statusLog = logs
                                        )
                                    }
                                }
                            }
                        }.onFailure { err ->
                            prov = prov.copy(lastError = "404 / redécouverte échouée : ${err.message}")
                            mutableProviders[idx] = prov
                        }
                    }

                    else -> {
                        prov = prov.copy(
                            lastLatencyMs = result.latencyMs,
                            lastError = result.errorMessage ?: "HTTP ${result.statusCode}"
                        )
                        mutableProviders[idx] = prov
                        log("${prov.name} : erreur (${prov.lastError}) → suivant.")
                    }
                }
            }

            val remainingBudget = budget.maxDurationMs - (clockMs() - startTime)
            if (remainingBudget <= 0L) {
                log("Budget écoulé (${budget.label}) → secours algorithmique local.")
                return FallbackAttemptResult(
                    proposal = LocalAlgorithmicGenerator.generateFromPrompt(userPrompt, project),
                    updatedProviders = mutableProviders,
                    statusLog = logs
                )
            }

            val sleepMs = if (!anyAttemptedThisPass && minRemainingCooldown != Long.MAX_VALUE) {
                minOf(minRemainingCooldown, remainingBudget, 5_000L)
            } else {
                minOf(backoffMs, remainingBudget, 8_000L)
            }.coerceAtLeast(100L)

            log("Nouvelle boucle (#${pass + 1}) dans ${sleepMs}ms…")
            sleeper(sleepMs)
            backoffMs = (backoffMs * 2L).coerceAtMost(8_000L)
        }
    }
}
