package com.example.pulseforge.providers

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.TimeUnit

/**
 * Mode B — Automatic local on-phone LLM server detector.
 * Scans localhost OpenAI-compatible & Ollama ports (11434, 8080, 1234, 5000, 8000)
 * plus any custom user port concurrently without blocking the UI thread.
 */
class LocalLlmDetector(
    private val probeClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(700, TimeUnit.MILLISECONDS)
        .readTimeout(1500, TimeUnit.MILLISECONDS)
        .build()
) {
    suspend fun scanCommonPorts(
        extraPort: Int? = null,
        host: String = "127.0.0.1"
    ): List<LocalServerProbeResult> = withContext(Dispatchers.IO) {
        val cleanHost = normalizeLocalHost(host)
        if (!ProviderUrlValidator.isLocalHostOrLan(cleanHost)) {
            return@withContext listOf(
                LocalServerProbeResult(
                    host = cleanHost,
                    port = extraPort ?: 11434,
                    baseUrl = "http://$cleanHost:${extraPort ?: 11434}/v1",
                    status = LocalServerStatus.STOPPED,
                    latencyMs = 0L,
                    errorMessage = "Hôte refusé : HTTP réservé à localhost ou réseau LAN privé."
                )
            )
        }
        val ports = buildList {
            extraPort?.takeIf { it in 1..65535 }?.let { add(it) }
            addAll(DEFAULT_LOCAL_PORTS)
        }.distinct()
        coroutineScope {
            ports.map { port -> async { probePort(cleanHost, port) } }.awaitAll()
        }
    }

    suspend fun probePort(host: String = "127.0.0.1", port: Int): LocalServerProbeResult =
        withContext(Dispatchers.IO) {
            val cleanHost = normalizeLocalHost(host)
            val baseUrl = "http://$cleanHost:$port/v1"
            if (!ProviderUrlValidator.isLocalHostOrLan(cleanHost)) {
                return@withContext LocalServerProbeResult(
                    host = cleanHost,
                    port = port,
                    baseUrl = baseUrl,
                    status = LocalServerStatus.STOPPED,
                    latencyMs = 0L,
                    errorMessage = "Hôte non local refusé ($cleanHost)"
                )
            }
            if (port !in 1..65535) {
                return@withContext LocalServerProbeResult(
                    host = cleanHost,
                    port = port,
                    baseUrl = baseUrl,
                    status = LocalServerStatus.STOPPED,
                    latencyMs = 0L,
                    errorMessage = "Port invalide ($port)"
                )
            }

            val start = System.currentTimeMillis()
            val tcpOpen = try {
                Socket().use { s ->
                    s.connect(InetSocketAddress(cleanHost, port), 550)
                    true
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                false
            }

            if (!tcpOpen) {
                return@withContext LocalServerProbeResult(
                    host = cleanHost,
                    port = port,
                    baseUrl = baseUrl,
                    status = LocalServerStatus.STOPPED,
                    latencyMs = System.currentTimeMillis() - start,
                    errorMessage = "$cleanHost:$port fermé"
                )
            }

            // 1. Try OpenAI-compatible /v1/models
            val openAiModels = queryModelsEndpoint("http://$cleanHost:$port/v1/models", ollamaTags = false)
            if (openAiModels.isNotEmpty()) {
                return@withContext LocalServerProbeResult(
                    host = cleanHost,
                    port = port,
                    baseUrl = baseUrl,
                    status = LocalServerStatus.RUNNING,
                    models = openAiModels,
                    latencyMs = System.currentTimeMillis() - start
                )
            }

            // 2. Fallback to Ollama native /api/tags (still compatible with /v1/chat/completions)
            val ollamaModels = queryModelsEndpoint("http://$cleanHost:$port/api/tags", ollamaTags = true)
            if (ollamaModels.isNotEmpty()) {
                return@withContext LocalServerProbeResult(
                    host = cleanHost,
                    port = port,
                    baseUrl = baseUrl,
                    status = LocalServerStatus.RUNNING,
                    models = ollamaModels,
                    latencyMs = System.currentTimeMillis() - start
                )
            }

            LocalServerProbeResult(
                host = cleanHost,
                port = port,
                baseUrl = baseUrl,
                status = LocalServerStatus.RUNNING,
                models = emptyList(),
                latencyMs = System.currentTimeMillis() - start,
                errorMessage = "Serveur détecté sur $cleanHost:$port (saisir modèle si besoin)"
            )
        }

    /**
     * Lightweight health check for any saved provider (local or remote):
     * measures round-trip latency to `/models` (and Ollama `/api/tags` for local endpoints).
     */
    suspend fun checkProviderHealth(
        provider: ProviderConfig,
        apiKey: String? = null
    ): LocalServerProbeResult = withContext(Dispatchers.IO) {
        val base = provider.resolvedBaseUrl().trimEnd('/')
        val uri = runCatching { java.net.URI(base) }.getOrNull()
        val host = uri?.host ?: "localhost"
        val port = uri?.port?.takeIf { it > 0 } ?: if (uri?.scheme?.equals("https", true) == true) 443 else 80
        val start = System.currentTimeMillis()
        try {
            val modelsUrl = if (base.endsWith("/v1")) "$base/models" else "$base/v1/models"
            val reqBuilder = Request.Builder().url(modelsUrl).get().header("Accept", "application/json")
            if (!apiKey.isNullOrBlank()) {
                reqBuilder.header("Authorization", "Bearer $apiKey")
            }
            val models = probeClient.newCall(reqBuilder.build()).execute().use { resp ->
                if (!resp.isSuccessful) {
                    if (provider.looksLocal()) {
                        val tagsUrl = base.removeSuffix("/v1") + "/api/tags"
                        val tags = queryModelsEndpoint(tagsUrl, ollamaTags = true)
                        return@withContext LocalServerProbeResult(
                            host = host,
                            port = port,
                            baseUrl = base,
                            status = if (tags.isNotEmpty()) LocalServerStatus.RUNNING else LocalServerStatus.STOPPED,
                            models = tags,
                            latencyMs = System.currentTimeMillis() - start,
                            errorMessage = if (tags.isNotEmpty()) null else "HTTP ${resp.code}"
                        )
                    }
                    return@withContext LocalServerProbeResult(
                        host = host,
                        port = port,
                        baseUrl = base,
                        status = LocalServerStatus.STOPPED,
                        latencyMs = System.currentTimeMillis() - start,
                        errorMessage = "HTTP ${resp.code}"
                    )
                }
                OpenAiCompatibleClient.parseModelIds(resp.body?.string().orEmpty(), provider.discoveryType)
            }
            LocalServerProbeResult(
                host = host,
                port = port,
                baseUrl = base,
                status = LocalServerStatus.RUNNING,
                models = models,
                latencyMs = System.currentTimeMillis() - start
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            LocalServerProbeResult(
                host = host,
                port = port,
                baseUrl = base,
                status = LocalServerStatus.STOPPED,
                latencyMs = System.currentTimeMillis() - start,
                errorMessage = t.message ?: "Hôte injoignable"
            )
        }
    }

    private fun queryModelsEndpoint(url: String, ollamaTags: Boolean): List<String> {
        return runCatching {
            val req = Request.Builder().url(url).get().header("Accept", "application/json").build()
            probeClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return emptyList()
                val raw = resp.body?.string().orEmpty()
                if (!ollamaTags) {
                    OpenAiCompatibleClient.parseModelIds(raw, "openai")
                } else {
                    val root = Json.parseToJsonElement(raw).jsonObject
                    val arr = root["models"]?.jsonArray ?: return emptyList()
                    arr.mapNotNull { elem ->
                        val obj = elem as? JsonObject ?: return@mapNotNull null
                        obj["name"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
                    }.distinct()
                }
            }
        }.getOrDefault(emptyList())
    }

    companion object {
        val DEFAULT_LOCAL_PORTS = listOf(11434, 8080, 1234, 5000, 8000)

        fun normalizeLocalHost(raw: String): String {
            val cleaned = raw.trim()
                .removePrefix("http://")
                .removePrefix("https://")
                .substringBefore("/")
                .substringBefore(":")
                .lowercase()
            return cleaned.ifEmpty { "127.0.0.1" }
        }

        fun buildLocalProviderConfig(probe: LocalServerProbeResult): ProviderConfig {
            val firstModel = probe.models.firstOrNull().orEmpty()
            val cleanHost = normalizeLocalHost(probe.host)
            val isLoopback = cleanHost == "127.0.0.1" || cleanHost == "localhost"
            val hostSlug = cleanHost.replace(Regex("[^a-z0-9]+"), "_")
            val id = if (isLoopback) "local_${probe.port}" else "local_${hostSlug}_${probe.port}"
            val name = if (isLoopback) {
                "Modèle Local (:${probe.port})"
            } else {
                "LAN $cleanHost:${probe.port}"
            }
            return ProviderConfig(
                id = id,
                name = name,
                baseUrl = probe.baseUrl,
                modelId = firstModel,
                modelMode = if (firstModel.isNotEmpty()) ModelSelectionMode.MANUAL else ModelSelectionMode.AUTO,
                enabled = true,
                requiresKey = false,
                discoveryType = "openai",
                hasApiKey = false,
                lastLatencyMs = probe.latencyMs,
                cachedModels = probe.models,
                modelsCachedAtMs = if (probe.models.isNotEmpty()) System.currentTimeMillis() else 0L,
                temperature = 0.35f,
                maxTokens = 1024,
                isLocalServer = true
            )
        }
    }
}
