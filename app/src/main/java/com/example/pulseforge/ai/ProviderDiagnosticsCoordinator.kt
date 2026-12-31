package com.example.pulseforge.ai

import com.example.pulseforge.providers.LocalLlmDetector
import com.example.pulseforge.providers.LocalServerProbeResult
import com.example.pulseforge.providers.ModelSelectionMode
import com.example.pulseforge.providers.OpenAiCompatibleClient
import com.example.pulseforge.providers.ProviderConfig
import com.example.pulseforge.providers.ProviderRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Handles LAN local LLM probing, provider health checks, model discovery, and quick test calls.
 */
internal class ProviderDiagnosticsCoordinator(
    private val scope: CoroutineScope,
    private val localDetector: LocalLlmDetector,
    private val httpClient: OpenAiCompatibleClient,
    private val providerRepo: ProviderRepository,
    private val providersProvider: () -> List<ProviderConfig>,
    private val onProvidersUpdated: (List<ProviderConfig>) -> Unit,
    private val onStatus: (String) -> Unit
) {
    private val _localProbes = MutableStateFlow<List<LocalServerProbeResult>>(emptyList())
    val localProbes: StateFlow<List<LocalServerProbeResult>> = _localProbes.asStateFlow()

    private val _localScanBusy = MutableStateFlow(false)
    val localScanBusy: StateFlow<Boolean> = _localScanBusy.asStateFlow()

    private val _healthCheckingId = MutableStateFlow<String?>(null)
    val healthCheckingId: StateFlow<String?> = _healthCheckingId.asStateFlow()

    fun scanLocalServers(hostInput: String, portInput: String) {
        if (_localScanBusy.value) return
        _localScanBusy.value = true
        val customHost = LocalLlmDetector.normalizeLocalHost(hostInput)
        val customPort = portInput.toIntOrNull()
        scope.launch {
            try {
                val results = localDetector.scanCommonPorts(extraPort = customPort, host = customHost)
                _localProbes.value = results
                val runningCount = results.count { it.status.name == "RUNNING" }
                val refusedMsg = results.firstOrNull()?.takeIf {
                    results.size == 1 && it.errorMessage?.startsWith("Hôte refusé") == true
                }?.errorMessage
                onStatus(
                    when {
                        refusedMsg != null -> refusedMsg
                        runningCount > 0 -> "$runningCount serveur(s) détecté(s) sur $customHost."
                        else -> "Aucun serveur détecté sur $customHost (ports : ${results.joinToString { it.port.toString() }})."
                    }
                )
            } finally {
                _localScanBusy.value = false
            }
        }
    }

    fun checkProviderHealth(providerId: String) {
        val currentList = providersProvider()
        val target = currentList.firstOrNull { it.id == providerId } ?: return
        if (_healthCheckingId.value != null) return
        _healthCheckingId.value = providerId
        scope.launch {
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
                onProvidersUpdated(providerRepo.upsertProvider(providersProvider(), updated, null))
                onStatus(
                    if (isUp) "Santé OK : ${target.name} (${probe.latencyMs} ms · ${mergedModels.size} modèle(s))"
                    else "Santé KO : ${target.name} (${probe.errorMessage ?: "injoignable"})"
                )
            } finally {
                _healthCheckingId.value = null
            }
        }
    }

    fun discoverModels(providerId: String) {
        val target = providersProvider().firstOrNull { it.id == providerId } ?: return
        scope.launch {
            onStatus("Découverte des modèles pour ${target.name}…")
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
                onProvidersUpdated(providerRepo.upsertProvider(providersProvider(), updated, null))
                onStatus("${target.name} : ${models.size} modèle(s) texte détecté(s).")
            }.onFailure { err ->
                val updated = target.copy(lastError = err.message)
                onProvidersUpdated(providerRepo.upsertProvider(providersProvider(), updated, null))
                onStatus("${target.name} : ${err.message}")
            }
        }
    }

    fun testProvider(providerId: String) {
        val target = providersProvider().firstOrNull { it.id == providerId } ?: return
        scope.launch {
            onStatus("Test JSON de ${target.name}…")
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
                    onProvidersUpdated(providerRepo.upsertProvider(providersProvider(), current, null))
                } else {
                    val errMsg = disc.exceptionOrNull()?.message ?: "Découverte échouée"
                    onProvidersUpdated(providerRepo.upsertProvider(providersProvider(), current.copy(lastError = errMsg), null))
                    onStatus("${current.name} : $errMsg")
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
                onProvidersUpdated(providerRepo.upsertProvider(providersProvider(), updated, null))
                onStatus("✓ ${current.name} OK (${testResp.latencyMs} ms · ${current.modelId})")
            } else {
                val errMsg = testResp.errorMessage ?: "HTTP ${testResp.statusCode}"
                val autoDisable = testResp.statusCode == 401 || testResp.statusCode == 403
                val updated = current.copy(
                    enabled = if (autoDisable) false else current.enabled,
                    lastLatencyMs = testResp.latencyMs,
                    lastError = errMsg
                )
                onProvidersUpdated(providerRepo.upsertProvider(providersProvider(), updated, null))
                onStatus("✗ ${current.name} : $errMsg${if (autoDisable) " (désactivé)" else ""}")
            }
        }
    }
}
