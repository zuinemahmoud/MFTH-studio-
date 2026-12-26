package com.example.pulseforge.ai

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.pulseforge.audio.AiChainPreset
import com.example.pulseforge.audio.AudioTelemetrySnapshot
import com.example.pulseforge.model.PulseForgeProject
import com.example.pulseforge.providers.CatalogProviderEntry
import com.example.pulseforge.providers.FreeQuotaCatalog
import com.example.pulseforge.providers.ModelSelectionMode
import com.example.pulseforge.providers.OpenAiCompatibleClient
import com.example.pulseforge.providers.ProviderConfig
import com.example.pulseforge.providers.ProviderRepository
import com.example.pulseforge.providers.ProviderUrlValidator
import com.example.pulseforge.providers.ProvidersCatalog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.UUID

class AiAndProvidersViewModel(application: Application) : AndroidViewModel(application) {
    private val catalogStore = FreeQuotaCatalog(application)
    private val providerRepo = ProviderRepository(application)
    private val httpClient = OpenAiCompatibleClient()
    private val parser = AiActionParser()
    private val orchestrator = FallbackOrchestrator(
        transport = OkHttpAiTransportAdapter(httpClient),
        parser = parser
    )
    private val uiPrefs = application.getSharedPreferences("pulseforge_quick_actions", Context.MODE_PRIVATE)

    private val _catalog = MutableStateFlow(catalogStore.load())
    val catalog: StateFlow<ProvidersCatalog> = _catalog.asStateFlow()

    private val _providers = MutableStateFlow(providerRepo.loadProviders())
    val providers: StateFlow<List<ProviderConfig>> = _providers.asStateFlow()

    private val _messages = MutableStateFlow(
        listOf(
            AiChatMessage(
                id = "welcome",
                fromUser = false,
                text = "Décrivez ce que vous voulez composer (ex: « fais un beat raï à 100 BPM avec une basse qui répond »). L'IA reçoit uniquement du JSON, jamais d'audio.",
                sourceBadge = "PulseForge IA"
            )
        )
    )
    val messages: StateFlow<List<AiChatMessage>> = _messages.asStateFlow()

    private val _pendingProposal = MutableStateFlow<ParsedAiProposal?>(null)
    val pendingProposal: StateFlow<ParsedAiProposal?> = _pendingProposal.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _progressText = MutableStateFlow("")
    val progressText: StateFlow<String> = _progressText.asStateFlow()

    private val _budget = MutableStateFlow(FallbackBudget.STANDARD_60S)
    val budget: StateFlow<FallbackBudget> = _budget.asStateFlow()

    private val _includeMeters = MutableStateFlow(true)
    val includeMeters: StateFlow<Boolean> = _includeMeters.asStateFlow()

    private val _pinnedQuickActionIds = MutableStateFlow(loadPinnedIds())
    val pinnedQuickActionIds: StateFlow<Set<String>> = _pinnedQuickActionIds.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _lastUserPrompt = MutableStateFlow<String?>(null)
    val lastUserPrompt: StateFlow<String?> = _lastUserPrompt.asStateFlow()

    private var activeJob: Job? = null

    fun clearStatusBanner() {
        _statusBanner.value = null
    }

    fun setBudget(budget: FallbackBudget) {
        _budget.value = budget
    }

    fun setIncludeMeters(include: Boolean) {
        _includeMeters.value = include
    }

    fun togglePinnedQuickAction(id: String) {
        val current = _pinnedQuickActionIds.value.toMutableSet()
        if (!current.add(id)) {
            current.remove(id)
        }
        _pinnedQuickActionIds.value = current
        uiPrefs.edit().putStringSet("pinned_ids", current).apply()
    }

    private fun loadPinnedIds(): Set<String> {
        val saved = uiPrefs.getStringSet("pinned_ids", null)
        return if (saved.isNullOrEmpty()) QuickActionsRegistry.defaultPinnedIds else saved.toSet()
    }

    // ---- Catalog Management ----

    fun importCatalogJson(rawJson: String) {
        catalogStore.importCatalogJson(rawJson)
            .onSuccess { updated ->
                _catalog.value = updated
                _statusBanner.value = "Catalogue importé (${updated.providers.size} fournisseurs)."
            }
            .onFailure { err ->
                _statusBanner.value = "Import catalogue refusé : ${err.message}"
            }
    }

    fun resetCatalogToBundled() {
        catalogStore.resetToBundled()
        _catalog.value = catalogStore.load()
        _statusBanner.value = "Catalogue par défaut restauré."
    }

    fun draftFromCatalog(entry: CatalogProviderEntry): ProviderConfig =
        providerRepo.createFromCatalog(entry)

    // ---- Providers CRUD & Reorder ----

    fun saveProvider(config: ProviderConfig, apiKeyInput: String?): Result<Unit> {
        val urlCheck = ProviderUrlValidator.validateBaseUrl(config.baseUrl)
        if (urlCheck.isFailure) {
            return Result.failure(urlCheck.exceptionOrNull()!!)
        }
        val clean = config.copy(
            name = config.name.trim().ifEmpty { "Fournisseur" },
            baseUrl = urlCheck.getOrThrow(),
            accountId = config.accountId.trim(),
            modelId = config.modelId.trim()
        )
        val updated = providerRepo.upsertProvider(_providers.value, clean, apiKeyInput)
        _providers.value = updated
        _statusBanner.value = "${clean.name} enregistré (clé chiffrée Keystore)."
        // Auto-discover models if URL/account allows and list is empty
        if (clean.modelMode == ModelSelectionMode.AUTO && clean.cachedModels.isEmpty()) {
            discoverModels(clean.id)
        }
        return Result.success(Unit)
    }

    fun deleteProvider(providerId: String) {
        _providers.value = providerRepo.deleteProvider(_providers.value, providerId)
    }

    fun toggleProviderEnabled(providerId: String) {
        val target = _providers.value.firstOrNull { it.id == providerId } ?: return
        val updated = target.copy(enabled = !target.enabled, cooldownUntilMs = 0L, lastError = null)
        _providers.value = providerRepo.upsertProvider(_providers.value, updated, null)
    }

    fun moveProviderUp(providerId: String) {
        val idx = _providers.value.indexOfFirst { it.id == providerId }
        if (idx > 0) {
            _providers.value = providerRepo.moveProvider(_providers.value, idx, idx - 1)
        }
    }

    fun moveProviderDown(providerId: String) {
        val list = _providers.value
        val idx = list.indexOfFirst { it.id == providerId }
        if (idx >= 0 && idx < list.lastIndex) {
            _providers.value = providerRepo.moveProvider(list, idx, idx + 1)
        }
    }

    fun discoverModels(providerId: String) {
        val target = _providers.value.firstOrNull { it.id == providerId } ?: return
        viewModelScope.launch {
            _statusBanner.value = "Découverte des modèles pour ${target.name}…"
            val key = providerRepo.vault.getApiKey(providerId)
            val result = httpClient.discoverModels(target, key)
            result.onSuccess { models ->
                val chosen = if (target.modelId.isNotBlank() && target.modelId in models) {
                    target.modelId
                } else {
                    models.first()
                }
                val updated = target.copy(
                    cachedModels = models,
                    modelsCachedAtMs = System.currentTimeMillis(),
                    modelId = if (target.modelMode == ModelSelectionMode.AUTO) chosen else target.modelId,
                    lastError = null
                )
                _providers.value = providerRepo.upsertProvider(_providers.value, updated, null)
                _statusBanner.value = "${target.name} : ${models.size} modèle(s) texte détecté(s)."
            }.onFailure { err ->
                val updated = target.copy(lastError = err.message)
                _providers.value = providerRepo.upsertProvider(_providers.value, updated, null)
                _statusBanner.value = "${target.name} : ${err.message}"
            }
        }
    }

    fun testProvider(providerId: String) {
        val target = _providers.value.firstOrNull { it.id == providerId } ?: return
        viewModelScope.launch {
            _statusBanner.value = "Test JSON de ${target.name}…"
            val key = providerRepo.vault.getApiKey(providerId)
            var current = target
            if (current.modelId.isBlank()) {
                val disc = httpClient.discoverModels(current, key)
                if (disc.isSuccess) {
                    val models = disc.getOrThrow()
                    current = current.copy(
                        cachedModels = models,
                        modelsCachedAtMs = System.currentTimeMillis(),
                        modelId = models.first()
                    )
                    _providers.value = providerRepo.upsertProvider(_providers.value, current, null)
                } else {
                    val errMsg = disc.exceptionOrNull()?.message ?: "Découverte échouée"
                    _providers.value = providerRepo.upsertProvider(_providers.value, current.copy(lastError = errMsg), null)
                    _statusBanner.value = "${current.name} : $errMsg"
                    return@launch
                }
            }

            val testResp = httpClient.sendChatCompletion(
                provider = current,
                apiKey = key,
                modelId = current.modelId,
                systemPrompt = "Réponds uniquement par {\"ok\":true}",
                userPrompt = "test",
                temperature = 0.0
            )
            if (testResp.statusCode in 200..299) {
                val updated = current.copy(
                    lastLatencyMs = testResp.latencyMs,
                    lastError = null,
                    cooldownUntilMs = 0L
                )
                _providers.value = providerRepo.upsertProvider(_providers.value, updated, null)
                _statusBanner.value = "✓ ${current.name} OK (${testResp.latencyMs} ms · ${current.modelId})"
            } else {
                val errMsg = testResp.errorMessage ?: "HTTP ${testResp.statusCode}"
                val autoDisable = testResp.statusCode == 401 || testResp.statusCode == 403
                val updated = current.copy(
                    enabled = if (autoDisable) false else current.enabled,
                    lastLatencyMs = testResp.latencyMs,
                    lastError = errMsg
                )
                _providers.value = providerRepo.upsertProvider(_providers.value, updated, null)
                _statusBanner.value = "✗ ${current.name} : $errMsg${if (autoDisable) " (désactivé)" else ""}"
            }
        }
    }

    // ---- AI Prompt Execution ----

    fun sendPrompt(
        promptText: String,
        project: PulseForgeProject,
        telemetry: AudioTelemetrySnapshot?
    ) {
        val trimmed = promptText.trim()
        if (trimmed.isEmpty() || _isBusy.value) return
        _lastUserPrompt.value = trimmed

        appendMessage(
            AiChatMessage(
                id = UUID.randomUUID().toString(),
                fromUser = true,
                text = trimmed
            )
        )

        _isBusy.value = true
        _progressText.value = "Préparation du contexte JSON compact…"

        activeJob = viewModelScope.launch {
            try {
                val compactContext = AiActionParser.buildCompactProjectContext(
                    project = project,
                    telemetry = if (_includeMeters.value) telemetry else null
                )
                val result = orchestrator.executeWithFallback(
                    userPrompt = trimmed,
                    project = project,
                    compactContextJson = compactContext,
                    providers = _providers.value,
                    apiKeyLookup = { id -> providerRepo.vault.getApiKey(id) },
                    budget = _budget.value,
                    onProgress = { msg -> _progressText.value = msg }
                )

                // Persist any updated cooldowns / auto-disables / discovered model caches
                _providers.value = result.updatedProviders
                providerRepo.saveProviders(result.updatedProviders)

                _pendingProposal.value = result.proposal
                val rejectedSuffix = if (result.proposal.rejectedOps.isNotEmpty()) {
                    "\n(${result.proposal.rejectedOps.size} action(s) ignorée(s) après validation)"
                } else ""
                appendMessage(
                    AiChatMessage(
                        id = UUID.randomUUID().toString(),
                        fromUser = false,
                        text = "${result.proposal.resume}$rejectedSuffix",
                        sourceBadge = result.proposal.sourceLabel
                    )
                )
            } catch (_: CancellationException) {
                appendMessage(
                    AiChatMessage(
                        id = UUID.randomUUID().toString(),
                        fromUser = false,
                        text = "Requête annulée.",
                        sourceBadge = "Annulé"
                    )
                )
            } finally {
                _isBusy.value = false
                _progressText.value = ""
                activeJob = null
            }
        }
    }

    fun cancelRequest() {
        activeJob?.cancel()
    }

    fun dismissProposal() {
        _pendingProposal.value = null
    }

    fun consumeProposal(): ParsedAiProposal? {
        val p = _pendingProposal.value
        _pendingProposal.value = null
        return p
    }

    fun clearChat() {
        _pendingProposal.value = null
        _messages.value = listOf(
            AiChatMessage(
                id = "welcome_${System.currentTimeMillis()}",
                fromUser = false,
                text = "Conversation réinitialisée. Décrivez votre prochain beat (raï, gnawa, reggaeton, techno, trap, boom bap, synthwave…).",
                sourceBadge = "PulseForge IA"
            )
        )
    }

    fun regenerateLastPrompt(project: PulseForgeProject, telemetry: AudioTelemetrySnapshot?) {
        val last = _lastUserPrompt.value ?: return
        sendPrompt(last, project, telemetry)
    }

    fun runChainPreset(preset: AiChainPreset, project: PulseForgeProject) {
        if (_isBusy.value) return
        val proposal = LocalAlgorithmicGenerator.generateChainWorkflow(preset, project)
        _pendingProposal.value = proposal
        _lastUserPrompt.value = preset.stylePrompt
        _messages.value = _messages.value + AiChatMessage(
            id = "chain_u_${System.currentTimeMillis()}",
            fromUser = true,
            text = "Recette chaînée : ${preset.label} (${preset.subtitle})"
        ) + AiChatMessage(
            id = "chain_a_${System.currentTimeMillis()}",
            fromUser = false,
            text = "${proposal.resume} — ${proposal.actionSummaries.size} étapes prêtes à appliquer en un seul Undo.",
            sourceBadge = proposal.sourceLabel
        )
    }

    /**
     * Reuses the configured encrypted AI providers with automatic model discovery,
     * 429 cooldowns, 401/403 auto-disable, 404 rediscovery, and ordered fallback.
     * Returns Pair(sourceLabel, rawResponseBody).
     */
    suspend fun requestMasteringJsonWithFallback(
        systemPrompt: String,
        userPrompt: String,
        budget: FallbackBudget = _budget.value,
        onProgress: (String) -> Unit = {}
    ): Result<Pair<String, String>> {
        val mutableProviders = _providers.value.toMutableList()
        if (mutableProviders.none { it.enabled }) {
            return Result.failure(IllegalStateException("Aucun fournisseur IA actif."))
        }
        val start = System.currentTimeMillis()
        for (idx in mutableProviders.indices) {
            if (!mutableProviders[idx].enabled) continue
            if (System.currentTimeMillis() - start >= budget.maxDurationMs) break
            var prov = mutableProviders[idx]
            val now = System.currentTimeMillis()
            if (prov.cooldownUntilMs > now) continue

            val apiKey = providerRepo.vault.getApiKey(prov.id)
            var model = prov.modelId.trim()
            if (model.isEmpty()) {
                onProgress("Découverte modèles : ${prov.name}…")
                val disc = httpClient.discoverModels(prov, apiKey)
                disc.onSuccess { list ->
                    model = list.firstOrNull().orEmpty()
                    prov = prov.copy(modelId = model, cachedModels = list, modelsCachedAtMs = now, lastError = null)
                    mutableProviders[idx] = prov
                }.onFailure { err ->
                    mutableProviders[idx] = prov.copy(lastError = err.message)
                }
            }
            if (model.isEmpty()) continue

            onProgress("Appel ${prov.name} ($model)…")
            val resp = httpClient.sendChatCompletion(
                provider = prov,
                apiKey = apiKey,
                modelId = model,
                systemPrompt = systemPrompt,
                userPrompt = userPrompt,
                temperature = 0.2
            )
            when (resp.statusCode) {
                in 200..299 -> {
                    mutableProviders[idx] = prov.copy(lastLatencyMs = resp.latencyMs, lastError = null)
                    _providers.value = mutableProviders
                    providerRepo.saveProviders(mutableProviders)
                    return Result.success("${prov.name} · $model" to resp.body)
                }
                429 -> {
                    val waitSec = (resp.retryAfterSeconds ?: 10L).coerceIn(1L, 120L)
                    mutableProviders[idx] = prov.copy(
                        cooldownUntilMs = System.currentTimeMillis() + waitSec * 1000L,
                        lastError = "429 (pause ${waitSec}s)"
                    )
                }
                401, 403 -> {
                    mutableProviders[idx] = prov.copy(enabled = false, lastError = "HTTP ${resp.statusCode} · désactivé")
                }
                else -> {
                    mutableProviders[idx] = prov.copy(lastError = resp.errorMessage ?: "HTTP ${resp.statusCode}")
                }
            }
        }
        _providers.value = mutableProviders
        providerRepo.saveProviders(mutableProviders)
        return Result.failure(IllegalStateException("Aucun fournisseur n'a répondu avec un JSON valide."))
    }

    private fun appendMessage(msg: AiChatMessage) {
        _messages.value = (_messages.value + msg).takeLast(40)
    }
}
