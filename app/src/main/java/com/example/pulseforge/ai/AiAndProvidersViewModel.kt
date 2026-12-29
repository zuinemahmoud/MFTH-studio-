package com.example.pulseforge.ai

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.pulseforge.audio.AiChainPreset
import com.example.pulseforge.audio.AudioTelemetrySnapshot
import com.example.pulseforge.model.PulseForgeProject
import com.example.pulseforge.providers.AiRoutingMode
import com.example.pulseforge.providers.AiSystemPromptPreset
import com.example.pulseforge.providers.AiSystemPromptPresets
import com.example.pulseforge.providers.CatalogProviderEntry
import com.example.pulseforge.providers.FreeQuotaCatalog
import com.example.pulseforge.providers.LocalLlmDetector
import com.example.pulseforge.providers.LocalServerProbeResult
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
    private val localDetector = LocalLlmDetector()
    private val parser = AiActionParser()
    private val orchestrator = FallbackOrchestrator(
        transport = OkHttpAiTransportAdapter(httpClient),
        parser = parser
    )
    private val uiPrefs = application.getSharedPreferences("pulseforge_quick_actions", Context.MODE_PRIVATE)
    private val aiPrefs = application.getSharedPreferences("pulseforge_ai_settings", Context.MODE_PRIVATE)

    private val _catalog = MutableStateFlow(catalogStore.load())
    val catalog: StateFlow<ProvidersCatalog> = _catalog.asStateFlow()

    private val _providers = MutableStateFlow(providerRepo.loadProviders())
    val providers: StateFlow<List<ProviderConfig>> = _providers.asStateFlow()

    private val _routingMode = MutableStateFlow(
        AiRoutingMode.fromId(aiPrefs.getString("routing_mode", null))
    )
    val routingMode: StateFlow<AiRoutingMode> = _routingMode.asStateFlow()

    private val _autoSwitchMode = MutableStateFlow(aiPrefs.getBoolean("auto_switch", true))
    val autoSwitchMode: StateFlow<Boolean> = _autoSwitchMode.asStateFlow()

    private val _customSystemGuidance = MutableStateFlow(
        aiPrefs.getString("custom_system_guidance", AiSystemPromptPresets.builtIn.first().extraGuidance).orEmpty()
    )
    val customSystemGuidance: StateFlow<String> = _customSystemGuidance.asStateFlow()

    private val _localHostInput = MutableStateFlow(aiPrefs.getString("local_host", "127.0.0.1") ?: "127.0.0.1")
    val localHostInput: StateFlow<String> = _localHostInput.asStateFlow()

    private val _localPortInput = MutableStateFlow(aiPrefs.getString("local_port", "11434") ?: "11434")
    val localPortInput: StateFlow<String> = _localPortInput.asStateFlow()

    private val _localProbes = MutableStateFlow<List<LocalServerProbeResult>>(emptyList())
    val localProbes: StateFlow<List<LocalServerProbeResult>> = _localProbes.asStateFlow()

    private val _localScanBusy = MutableStateFlow(false)
    val localScanBusy: StateFlow<Boolean> = _localScanBusy.asStateFlow()

    private val _healthCheckingId = MutableStateFlow<String?>(null)
    val healthCheckingId: StateFlow<String?> = _healthCheckingId.asStateFlow()

    private val _streamingPreviewText = MutableStateFlow("")
    val streamingPreviewText: StateFlow<String> = _streamingPreviewText.asStateFlow()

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

    private val _pinnedQuickActionOrder = MutableStateFlow(loadPinnedOrder())
    val pinnedQuickActionOrder: StateFlow<List<String>> = _pinnedQuickActionOrder.asStateFlow()

    private val _pinnedQuickActionIds = MutableStateFlow(_pinnedQuickActionOrder.value.toSet())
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

    fun setRoutingMode(mode: AiRoutingMode) {
        _routingMode.value = mode
        aiPrefs.edit().putString("routing_mode", mode.id).apply()
    }

    fun setAutoSwitchMode(enabled: Boolean) {
        _autoSwitchMode.value = enabled
        aiPrefs.edit().putBoolean("auto_switch", enabled).apply()
    }

    fun setCustomSystemGuidance(guidance: String) {
        _customSystemGuidance.value = guidance
        aiPrefs.edit().putString("custom_system_guidance", guidance).apply()
    }

    fun applySystemPromptPreset(preset: AiSystemPromptPreset) {
        setCustomSystemGuidance(preset.extraGuidance)
    }

    fun updateLocalHostInput(hostText: String) {
        val cleaned = hostText.trim().take(64)
        _localHostInput.value = cleaned
        aiPrefs.edit().putString("local_host", cleaned.ifEmpty { "127.0.0.1" }).apply()
    }

    fun updateLocalPortInput(portText: String) {
        val digitsOnly = portText.filter { it.isDigit() }.take(5)
        _localPortInput.value = digitsOnly
        aiPrefs.edit().putString("local_port", digitsOnly).apply()
    }

    fun scanLocalServers() {
        if (_localScanBusy.value) return
        _localScanBusy.value = true
        val customHost = LocalLlmDetector.normalizeLocalHost(_localHostInput.value)
        val customPort = _localPortInput.value.toIntOrNull()
        viewModelScope.launch {
            try {
                val results = localDetector.scanCommonPorts(extraPort = customPort, host = customHost)
                _localProbes.value = results
                val runningCount = results.count { it.status.name == "RUNNING" }
                val refusedMsg = results.firstOrNull()?.takeIf {
                    results.size == 1 && it.errorMessage?.startsWith("Hôte refusé") == true
                }?.errorMessage
                _statusBanner.value = when {
                    refusedMsg != null -> refusedMsg
                    runningCount > 0 -> "$runningCount serveur(s) détecté(s) sur $customHost."
                    else -> "Aucun serveur détecté sur $customHost (ports : ${results.joinToString { it.port.toString() }})."
                }
            } finally {
                _localScanBusy.value = false
            }
        }
    }

    fun checkProviderHealth(providerId: String) {
        val target = _providers.value.firstOrNull { it.id == providerId } ?: return
        if (_healthCheckingId.value != null) return
        _healthCheckingId.value = providerId
        viewModelScope.launch {
            try {
                val key = providerRepo.vault.getApiKey(providerId)
                val probe = localDetector.checkProviderHealth(target, key)
                val isUp = probe.status.name == "RUNNING"
                val mergedModels = if (probe.models.isNotEmpty()) probe.models else target.cachedModels
                val updated = target.copy(
                    lastLatencyMs = probe.latencyMs,
                    lastError = if (isUp) null else (probe.errorMessage ?: "Injoignable"),
                    cooldownUntilMs = if (isUp) 0L else target.cooldownUntilMs,
                    cachedModels = mergedModels,
                    modelsCachedAtMs = if (probe.models.isNotEmpty()) System.currentTimeMillis() else target.modelsCachedAtMs
                )
                _providers.value = providerRepo.upsertProvider(_providers.value, updated, null)
                _statusBanner.value = if (isUp) {
                    "Santé OK : ${target.name} (${probe.latencyMs} ms · ${mergedModels.size} modèle(s))"
                } else {
                    "Santé KO : ${target.name} (${probe.errorMessage ?: "injoignable"})"
                }
            } finally {
                _healthCheckingId.value = null
            }
        }
    }

    fun quickSelectModel(providerId: String, modelId: String) {
        val target = _providers.value.firstOrNull { it.id == providerId } ?: return
        val cleanModel = modelId.trim()
        if (cleanModel.isEmpty()) return
        val updatedModels = (listOf(cleanModel) + target.cachedModels).distinct()
        val updated = target.copy(
            enabled = true,
            modelId = cleanModel,
            modelMode = ModelSelectionMode.MANUAL,
            cachedModels = updatedModels,
            cooldownUntilMs = 0L,
            lastError = null
        )
        // Promote chosen provider ahead of others in its tier by updating list order cleanly
        val others = _providers.value.filterNot { it.id == providerId }
        val newList = listOf(updated) + others
        _providers.value = newList
        providerRepo.saveProviders(newList)
        _statusBanner.value = "Modèle actif : $cleanModel (${target.name})"
    }

    fun activateLocalProbe(probe: LocalServerProbeResult) {
        val config = LocalLlmDetector.buildLocalProviderConfig(probe)
        val updated = providerRepo.upsertProvider(_providers.value, config, null)
        _providers.value = updated
        _statusBanner.value = "${config.name} ajouté & activé en Mode B Local."
    }

    fun togglePinnedQuickAction(id: String) {
        val current = _pinnedQuickActionOrder.value.toMutableList()
        if (id in current) {
            current.removeAll { it == id }
        } else {
            current.add(id)
        }
        persistPinnedOrder(current)
    }

    fun movePinnedQuickActionUp(id: String) {
        val list = _pinnedQuickActionOrder.value.toMutableList()
        val idx = list.indexOf(id)
        if (idx > 0) {
            list[idx] = list[idx - 1].also { list[idx - 1] = list[idx] }
            persistPinnedOrder(list)
        }
    }

    fun movePinnedQuickActionDown(id: String) {
        val list = _pinnedQuickActionOrder.value.toMutableList()
        val idx = list.indexOf(id)
        if (idx >= 0 && idx < list.lastIndex) {
            list[idx] = list[idx + 1].also { list[idx + 1] = list[idx] }
            persistPinnedOrder(list)
        }
    }

    fun setPinnedQuickActions(ids: Set<String>) {
        val knownOrder = QuickActionsRegistry.allActions.map { it.id }
        val ordered = if (ids.isEmpty()) QuickActionsRegistry.defaultPinnedOrder
        else knownOrder.filter { it in ids }
        persistPinnedOrder(ordered)
    }

    fun setPinnedQuickActionOrder(order: List<String>) {
        val validIds = QuickActionsRegistry.allActions.map { it.id }.toSet()
        val cleaned = order.filter { it in validIds }.distinct()
        persistPinnedOrder(cleaned.ifEmpty { QuickActionsRegistry.defaultPinnedOrder })
    }

    fun resetPinnedQuickActionsToDefault() {
        persistPinnedOrder(QuickActionsRegistry.defaultPinnedOrder)
        _statusBanner.value = "Actions rapides par défaut rétablies."
    }

    private fun persistPinnedOrder(order: List<String>) {
        val validIds = QuickActionsRegistry.allActions.map { it.id }.toSet()
        val cleaned = order.filter { it in validIds }.distinct()
        _pinnedQuickActionOrder.value = cleaned
        _pinnedQuickActionIds.value = cleaned.toSet()
        uiPrefs.edit()
            .putString("pinned_order_csv", cleaned.joinToString(","))
            .putStringSet("pinned_ids", cleaned.toSet())
            .apply()
    }

    fun importNonSecretProviders(imported: List<ProviderConfig>) {
        if (imported.isEmpty()) return
        var list = _providers.value
        imported.forEach { entry ->
            val existing = list.firstOrNull { it.id == entry.id }
            val merged = entry.copy(hasApiKey = existing?.hasApiKey ?: false)
            list = providerRepo.upsertProvider(list, merged, null)
        }
        _providers.value = list
    }

    private fun loadPinnedOrder(): List<String> {
        val csv = uiPrefs.getString("pinned_order_csv", null)
        if (!csv.isNullOrBlank()) {
            val validIds = QuickActionsRegistry.allActions.map { it.id }.toSet()
            val parsed = csv.split(",").map { it.trim() }.filter { it in validIds }.distinct()
            if (parsed.isNotEmpty()) return parsed
        }
        val legacySet = uiPrefs.getStringSet("pinned_ids", null)
        if (!legacySet.isNullOrEmpty()) {
            return QuickActionsRegistry.allActions.map { it.id }.filter { it in legacySet }
        }
        return QuickActionsRegistry.defaultPinnedOrder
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
        val cleanUrl = urlCheck.getOrThrow()
        val looksLocal = config.copy(baseUrl = cleanUrl).looksLocal()
        val clean = config.copy(
            name = config.name.trim().ifEmpty { "Fournisseur" },
            baseUrl = cleanUrl,
            accountId = config.accountId.trim(),
            modelId = config.modelId.trim(),
            temperature = config.temperature.coerceIn(0f, 1.5f),
            maxTokens = config.maxTokens.coerceIn(128, 8192),
            isLocalServer = looksLocal
        )
        val updated = providerRepo.upsertProvider(_providers.value, clean, apiKeyInput)
        _providers.value = updated
        _statusBanner.value = if (clean.isLocalServer) {
            "${clean.name} enregistré (Mode B Local)."
        } else {
            "${clean.name} enregistré (clé chiffrée Keystore)."
        }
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
                temperature = 0.0,
                maxTokens = 64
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

    // ---- AI Prompt Execution (Single Unified Gateway) ----

    fun sendPrompt(
        promptText: String,
        project: PulseForgeProject,
        telemetry: AudioTelemetrySnapshot?,
        routingOverride: AiRoutingMode? = null
    ) {
        val trimmed = promptText.trim()
        if (trimmed.isEmpty() || _isBusy.value) return
        _lastUserPrompt.value = trimmed
        val effectiveRouting = routingOverride ?: _routingMode.value

        appendMessage(
            AiChatMessage(
                id = UUID.randomUUID().toString(),
                fromUser = true,
                text = trimmed
            )
        )

        _isBusy.value = true
        _streamingPreviewText.value = ""
        _progressText.value = "Préparation du contexte JSON (${effectiveRouting.label})…"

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
                    routingMode = effectiveRouting,
                    allowAutoSwitch = _autoSwitchMode.value,
                    customSystemGuidance = _customSystemGuidance.value,
                    onStreamDelta = { partial ->
                        _streamingPreviewText.value = partial.takeLast(160)
                    },
                    onProgress = { msg -> _progressText.value = msg }
                )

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
                _streamingPreviewText.value = ""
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
     * Unified Mastering JSON call routed through FallbackOrchestrator (zero duplicated fallback loop).
     */
    suspend fun requestMasteringJsonWithFallback(
        systemPrompt: String,
        userPrompt: String,
        budget: FallbackBudget = _budget.value,
        onProgress: (String) -> Unit = {}
    ): Result<Pair<String, String>> {
        val res = orchestrator.executeRawCompletionWithFallback(
            systemPrompt = systemPrompt,
            userPrompt = userPrompt,
            providers = _providers.value,
            apiKeyLookup = { id -> providerRepo.vault.getApiKey(id) },
            budget = budget,
            routingMode = _routingMode.value,
            allowAutoSwitch = _autoSwitchMode.value,
            onProgress = onProgress
        )
        return res.map { raw ->
            _providers.value = raw.updatedProviders
            providerRepo.saveProviders(raw.updatedProviders)
            raw.sourceLabel to raw.body
        }
    }

    /**
     * Unified Interactive Wiki Q&A helper using Mode A/Mode B AI if active,
     * falling back cleanly to the curated local Wiki answer if offline.
     */
    fun askWikiWithAi(
        question: String,
        offlineFallbackAnswer: String,
        onResult: (sourceLabel: String, answerText: String) -> Unit
    ) {
        val clean = question.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            val system = "Tu es l'assistant pédagogique intégré de PulseForge (MFTH Studio). " +
                "Réponds en français simple, clair et concis (3 à 6 phrases maximum) sur le fonctionnement de l'application DAW mobile " +
                "(Rack, Mixeur, Samples, Auto, Live, Partition, Mastering, IA Mode A/B, Export, Menu Intelligent)."
            val res = orchestrator.executeRawCompletionWithFallback(
                systemPrompt = system,
                userPrompt = clean,
                providers = _providers.value,
                apiKeyLookup = { id -> providerRepo.vault.getApiKey(id) },
                budget = FallbackBudget.LIVE_10S,
                routingMode = _routingMode.value,
                allowAutoSwitch = _autoSwitchMode.value
            )
            res.fold(
                onSuccess = { raw ->
                    _providers.value = raw.updatedProviders
                    providerRepo.saveProviders(raw.updatedProviders)
                    onResult(raw.sourceLabel, raw.body.trim())
                },
                onFailure = {
                    onResult("Wiki Hors-ligne MFTH", offlineFallbackAnswer)
                }
            )
        }
    }

    private fun appendMessage(msg: AiChatMessage) {
        _messages.value = (_messages.value + msg).takeLast(40)
    }
}

