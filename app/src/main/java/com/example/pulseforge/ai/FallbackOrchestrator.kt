package com.example.pulseforge.ai

import com.example.pulseforge.model.PulseForgeProject
import com.example.pulseforge.providers.AiRoutingMode
import com.example.pulseforge.providers.ModelSelectionMode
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

    suspend fun sendStreamingCompletion(
        provider: ProviderConfig,
        apiKey: String?,
        modelId: String,
        systemPrompt: String,
        userPrompt: String,
        onStreamDelta: ((String) -> Unit)?
    ): ProviderHttpResult = sendCompletion(provider, apiKey, modelId, systemPrompt, userPrompt)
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

    override suspend fun sendStreamingCompletion(
        provider: ProviderConfig,
        apiKey: String?,
        modelId: String,
        systemPrompt: String,
        userPrompt: String,
        onStreamDelta: ((String) -> Unit)?
    ): ProviderHttpResult = client.sendChatCompletion(
        provider = provider,
        apiKey = apiKey,
        modelId = modelId,
        systemPrompt = systemPrompt,
        userPrompt = userPrompt,
        onStreamDelta = onStreamDelta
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

data class RawCompletionResult(
    val sourceLabel: String,
    val body: String,
    val updatedProviders: List<ProviderConfig>,
    val statusLog: List<String>
)

/**
 * Single unified AI gateway & fallback state machine across DAW, Mastering, and Interactive Wiki:
 * - Respects Mode A (Cloud API) and Mode B (Local On-Phone LLM) routing & auto-switching
 * - 429: respects Retry-After cooldown and jumps to next provider
 * - 401/403: auto-disables provider and warns user
 * - 404: re-discovers models once for that provider
 * - 5xx / timeout / bad JSON: repairs JSON, retries ONCE with error message, then next provider
 * - Loops with exponential backoff until success, cancellation, or budget expiry
 * - Falls back to [LocalAlgorithmicGenerator] if no remote/local providers succeed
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
        routingMode: AiRoutingMode = AiRoutingMode.CLOUD_FIRST,
        allowAutoSwitch: Boolean = true,
        customSystemGuidance: String = "",
        onStreamDelta: ((String) -> Unit)? = null,
        onProgress: (String) -> Unit = {}
    ): FallbackAttemptResult {
        val mutableProviders = providers.toMutableList()
        val logs = mutableListOf<String>()
        val startTime = clockMs()
        val fullUserPrompt = "Projet actuel (JSON compact) : $compactContextJson\nDemande : $userPrompt"
        val effectiveSystemPrompt = if (customSystemGuidance.isBlank()) {
            AiActionParser.SYSTEM_PROMPT
        } else {
            "${AiActionParser.SYSTEM_PROMPT}\nINSTRUCTIONS UTILISATEUR SUPPLÉMENTAIRES : ${customSystemGuidance.trim()}"
        }

        fun log(msg: String) {
            if (logs.size >= 80) logs.removeAt(0)
            logs.add(msg)
            onProgress(msg)
        }

        val initialOrdered = routingMode.orderProvidersSmart(mutableProviders, allowAutoSwitch, clockMs())
        if (initialOrdered.isEmpty()) {
            log("Aucun fournisseur actif pour ${routingMode.label} → secours algorithmique local.")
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

            val orderedCandidates = routingMode.orderProvidersSmart(mutableProviders, allowAutoSwitch, clockMs())
            if (orderedCandidates.isEmpty()) {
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

            for (candidate in orderedCandidates) {
                val idx = mutableProviders.indexOfFirst { it.id == candidate.id }
                if (idx < 0) continue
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

                var activeModel = prov.modelId.trim()
                if (activeModel.isEmpty() || (!prov.isModelCacheFresh(now) && prov.modelMode == ModelSelectionMode.AUTO)) {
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

                val modeTag = if (prov.looksLocal()) "Mode B Local" else "Mode A API"
                log("[$modeTag] Appel ${prov.name} ($activeModel)…")
                val result = transport.sendStreamingCompletion(
                    provider = prov,
                    apiKey = apiKey,
                    modelId = activeModel,
                    systemPrompt = effectiveSystemPrompt,
                    userPrompt = fullUserPrompt,
                    onStreamDelta = onStreamDelta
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

                        val parseError = parsed.exceptionOrNull()?.message ?: "JSON invalide"
                        log("${prov.name} : JSON invalide, nouvelle tentative corrigée…")
                        val retryPrompt = "$fullUserPrompt\n\nERREUR PRÉCÉDENTE : $parseError\nRenvoie uniquement un objet JSON valide {\"resume\":\"...\",\"actions\":[...]}."
                        val retryResp = transport.sendCompletion(
                            provider = prov,
                            apiKey = apiKey,
                            modelId = activeModel,
                            systemPrompt = effectiveSystemPrompt,
                            userPrompt = retryPrompt
                        )
                        if (retryResp.statusCode in 200..299) {
                            val retryParsed = parser.parseProposal(retryResp.body, project, sourceLabel = "${prov.name} · $activeModel")
                            if (retryParsed.isSuccess) {
                                prov = prov.copy(lastLatencyMs = retryResp.latencyMs, lastError = null)
                                mutableProviders[idx] = prov
                                log("Réponse corrigée acceptée de ${prov.name} (${retryResp.latencyMs} ms).")
                                return FallbackAttemptResult(
                                    proposal = retryParsed.getOrThrow(),
                                    usedProviderId = prov.id,
                                    updatedProviders = mutableProviders,
                                    statusLog = logs
                                )
                            }
                        }
                        prov = prov.copy(
                            lastLatencyMs = retryResp.latencyMs.takeIf { it > 0L } ?: result.latencyMs,
                            lastError = "JSON invalide"
                        )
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
                                    systemPrompt = effectiveSystemPrompt,
                                    userPrompt = fullUserPrompt
                                )
                                if (retry404.statusCode in 200..299) {
                                    val p404 = parser.parseProposal(retry404.body, project, sourceLabel = "${prov.name} · $newModel")
                                    if (p404.isSuccess) {
                                        prov = prov.copy(
                                            lastLatencyMs = retry404.latencyMs,
                                            lastError = null
                                        )
                                        mutableProviders[idx] = prov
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

    /**
     * Unified single-pass completion for Mastering JSON analysis and Interactive Wiki Q&A,
     * eliminating duplicate fallback/429/401/404 code across ViewModels.
     */
    suspend fun executeRawCompletionWithFallback(
        systemPrompt: String,
        userPrompt: String,
        providers: List<ProviderConfig>,
        apiKeyLookup: (String) -> String?,
        budget: FallbackBudget = FallbackBudget.STANDARD_60S,
        routingMode: AiRoutingMode = AiRoutingMode.CLOUD_FIRST,
        allowAutoSwitch: Boolean = true,
        onStreamDelta: ((String) -> Unit)? = null,
        onProgress: (String) -> Unit = {}
    ): Result<RawCompletionResult> {
        val mutableProviders = providers.toMutableList()
        val logs = mutableListOf<String>()
        val candidates = routingMode.orderProvidersSmart(mutableProviders, allowAutoSwitch, clockMs())
        if (candidates.isEmpty()) {
            return Result.failure(IllegalStateException("Aucun fournisseur IA actif."))
        }

        val start = clockMs()
        for (candidate in candidates) {
            coroutineContext.ensureActive()
            if (clockMs() - start >= budget.maxDurationMs) break
            val idx = mutableProviders.indexOfFirst { it.id == candidate.id }
            if (idx < 0) continue

            var prov = mutableProviders[idx]
            val now = clockMs()
            if (prov.cooldownUntilMs > now) continue

            val apiKey = apiKeyLookup(prov.id)
            var model = prov.modelId.trim()
            if (model.isEmpty()) {
                val msg = "Découverte modèles : ${prov.name}…"
                logs.add(msg)
                onProgress(msg)
                val disc = transport.discoverModels(prov, apiKey)
                disc.onSuccess { list ->
                    model = list.firstOrNull().orEmpty()
                    prov = prov.copy(modelId = model, cachedModels = list, modelsCachedAtMs = now, lastError = null)
                    mutableProviders[idx] = prov
                }.onFailure { err ->
                    mutableProviders[idx] = prov.copy(lastError = err.message)
                }
            }
            if (model.isEmpty()) continue

            val callMsg = "Appel ${prov.name} ($model)…"
            logs.add(callMsg)
            onProgress(callMsg)
            val resp = transport.sendStreamingCompletion(
                provider = prov,
                apiKey = apiKey,
                modelId = model,
                systemPrompt = systemPrompt,
                userPrompt = userPrompt,
                onStreamDelta = onStreamDelta
            )
            when (resp.statusCode) {
                in 200..299 -> {
                    if (resp.body.isBlank()) {
                        mutableProviders[idx] = prov.copy(
                            lastLatencyMs = resp.latencyMs,
                            lastError = resp.errorMessage ?: "Réponse vide du serveur"
                        )
                        logs.add("${prov.name} : réponse vide → suivant.")
                    } else {
                        mutableProviders[idx] = prov.copy(lastLatencyMs = resp.latencyMs, lastError = null)
                        return Result.success(
                            RawCompletionResult(
                                sourceLabel = "${prov.name} · $model",
                                body = resp.body,
                                updatedProviders = mutableProviders,
                                statusLog = logs
                            )
                        )
                    }
                }
                429 -> {
                    val waitSec = (resp.retryAfterSeconds ?: 10L).coerceIn(1L, 120L)
                    mutableProviders[idx] = prov.copy(
                        cooldownUntilMs = clockMs() + waitSec * 1000L,
                        lastError = "429 (pause ${waitSec}s)"
                    )
                }
                401, 403 -> {
                    mutableProviders[idx] = prov.copy(enabled = false, lastError = "HTTP ${resp.statusCode} · désactivé")
                }
                404 -> {
                    val disc = transport.discoverModels(prov, apiKey)
                    disc.onSuccess { list ->
                        val nextModel = list.firstOrNull { it != model } ?: list.firstOrNull().orEmpty()
                        prov = prov.copy(modelId = nextModel, cachedModels = list, modelsCachedAtMs = clockMs())
                        mutableProviders[idx] = prov
                        if (nextModel.isNotEmpty()) {
                            val retry = transport.sendCompletion(prov, apiKey, nextModel, systemPrompt, userPrompt)
                            if (retry.statusCode in 200..299) {
                                mutableProviders[idx] = prov.copy(lastLatencyMs = retry.latencyMs, lastError = null)
                                return Result.success(
                                    RawCompletionResult(
                                        sourceLabel = "${prov.name} · $nextModel",
                                        body = retry.body,
                                        updatedProviders = mutableProviders,
                                        statusLog = logs
                                    )
                                )
                            }
                        }
                    }
                }
                else -> {
                    mutableProviders[idx] = prov.copy(lastError = resp.errorMessage ?: "HTTP ${resp.statusCode}")
                }
            }
        }

        return Result.failure(IllegalStateException("Aucun fournisseur IA n'a répondu avec succès."))
    }
}

