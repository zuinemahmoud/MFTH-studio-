package com.example.pulseforge.providers

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

data class ProviderHttpResult(
    val statusCode: Int,
    val body: String,
    val retryAfterSeconds: Long? = null,
    val latencyMs: Long = 0L,
    val errorMessage: String? = null
)

/**
 * Pure OkHttp client for OpenAI-compatible providers.
 * ZERO hardcoded model names; ZERO logging of API keys.
 */
class OpenAiCompatibleClient(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    suspend fun discoverModels(
        provider: ProviderConfig,
        apiKey: String?
    ): Result<List<String>> = withContext(Dispatchers.IO) {
        val baseCheck = ProviderUrlValidator.validateBaseUrl(provider.baseUrl)
        if (baseCheck.isFailure) return@withContext Result.failure(baseCheck.exceptionOrNull()!!)

        if (provider.discoveryType == "cloudflare" && provider.accountId.isBlank()) {
            return@withContext Result.failure(
                IllegalArgumentException("account_id requis pour découvrir les modèles Cloudflare.")
            )
        }

        val url = when (provider.discoveryType) {
            "cloudflare" -> "https://api.cloudflare.com/client/v4/accounts/${provider.accountId.trim()}/ai/models/search"
            "cohere" -> "https://api.cohere.com/v1/models"
            else -> "${provider.resolvedBaseUrl()}/models"
        }

        val reqBuilder = Request.Builder().url(url).get()
            .header("Accept", "application/json")
        if (!apiKey.isNullOrBlank()) {
            reqBuilder.header("Authorization", "Bearer ${apiKey.trim()}")
        }

        try {
            httpClient.newCall(reqBuilder.build()).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@withContext Result.failure(
                        IOException("HTTP ${response.code} lors de la découverte des modèles.")
                    )
                }
                val models = parseModelIds(raw, provider.discoveryType)
                if (models.isEmpty()) {
                    return@withContext Result.failure(
                        IOException("Aucun modèle texte détecté. Saisie manuelle disponible.")
                    )
                }
                Result.success(models)
            }
        } catch (t: Throwable) {
            Result.failure(IOException("Échec réseau lors de la découverte : ${t.message ?: "inconnu"}"))
        }
    }

    suspend fun sendChatCompletion(
        provider: ProviderConfig,
        apiKey: String?,
        modelId: String,
        systemPrompt: String,
        userPrompt: String,
        temperature: Double = 0.35
    ): ProviderHttpResult = withContext(Dispatchers.IO) {
        val validUrl = ProviderUrlValidator.validateBaseUrl(provider.resolvedBaseUrl())
        if (validUrl.isFailure) {
            return@withContext ProviderHttpResult(
                statusCode = 0,
                body = "",
                errorMessage = validUrl.exceptionOrNull()?.message
            )
        }
        if (modelId.isBlank()) {
            return@withContext ProviderHttpResult(
                statusCode = 404,
                body = "",
                errorMessage = "Aucun modèle sélectionné."
            )
        }

        val endpoint = "${validUrl.getOrThrow()}/chat/completions"
        val payload = buildJsonObject {
            put("model", modelId)
            put("temperature", temperature)
            put("messages", buildJsonArray {
                add(buildJsonObject {
                    put("role", "system")
                    put("content", systemPrompt)
                })
                add(buildJsonObject {
                    put("role", "user")
                    put("content", userPrompt)
                })
            })
        }.toString()

        val reqBuilder = Request.Builder()
            .url(endpoint)
            .post(payload.toRequestBody(jsonMediaType))
            .header("Accept", "application/json")
            .header("Content-Type", "application/json")

        if (!apiKey.isNullOrBlank()) {
            reqBuilder.header("Authorization", "Bearer ${apiKey.trim()}")
        }
        if (provider.discoveryType == "openrouter") {
            reqBuilder.header("HTTP-Referer", "https://pulseforge.local")
            reqBuilder.header("X-Title", "PulseForge")
        }

        val start = System.currentTimeMillis()
        try {
            httpClient.newCall(reqBuilder.build()).execute().use { response ->
                val latency = System.currentTimeMillis() - start
                val bodyStr = response.body?.string().orEmpty()
                val retryAfter = response.header("Retry-After")?.trim()?.toLongOrNull()
                if (!response.isSuccessful) {
                    return@withContext ProviderHttpResult(
                        statusCode = response.code,
                        body = bodyStr.take(600),
                        retryAfterSeconds = retryAfter,
                        latencyMs = latency,
                        errorMessage = "HTTP ${response.code}"
                    )
                }
                val assistantText = extractAssistantContent(bodyStr)
                ProviderHttpResult(
                    statusCode = response.code,
                    body = assistantText ?: bodyStr,
                    retryAfterSeconds = retryAfter,
                    latencyMs = latency,
                    errorMessage = if (assistantText == null) "Réponse JSON OpenAI incomplète" else null
                )
            }
        } catch (t: Throwable) {
            ProviderHttpResult(
                statusCode = 0,
                body = "",
                latencyMs = System.currentTimeMillis() - start,
                errorMessage = t.message ?: "Erreur réseau / délai dépassé"
            )
        }
    }

    private fun extractAssistantContent(rawResponse: String): String? {
        return runCatching {
            val root = json.parseToJsonElement(rawResponse).jsonObject
            val choices = root["choices"]?.jsonArray ?: return null
            val first = choices.firstOrNull()?.jsonObject ?: return null
            val message = first["message"]?.jsonObject ?: return null
            message["content"]?.jsonPrimitive?.contentOrNull
        }.getOrNull()
    }

    companion object {
        /**
         * Parses model discovery JSON for OpenAI, OpenRouter, Cloudflare Workers AI, and Cohere.
         * Filters out non-text models (embeddings, whisper, image, TTS, moderation).
         * Prioritizes `:free` models on OpenRouter.
         */
        fun parseModelIds(rawJson: String, discoveryType: String): List<String> {
            val parsed = runCatching { Json.parseToJsonElement(rawJson).jsonObject }.getOrNull()
                ?: return emptyList()

            val rawIds: List<String> = when (discoveryType) {
                "cloudflare" -> {
                    val resultArr = parsed["result"] as? JsonArray ?: return emptyList()
                    resultArr.mapNotNull { elem ->
                        val obj = elem as? JsonObject ?: return@mapNotNull null
                        val task = obj["task"]?.jsonObject?.get("name")?.jsonPrimitive?.contentOrNull.orEmpty()
                        if (task.isNotEmpty() && !task.contains("text", ignoreCase = true)) {
                            return@mapNotNull null
                        }
                        obj["name"]?.jsonPrimitive?.contentOrNull
                    }
                }
                "cohere" -> {
                    val modelsArr = parsed["models"] as? JsonArray ?: return emptyList()
                    modelsArr.mapNotNull { elem ->
                        val obj = elem as? JsonObject ?: return@mapNotNull null
                        val endpoints = obj["endpoints"]?.jsonArray?.mapNotNull { it.jsonPrimitive.contentOrNull }.orEmpty()
                        if (endpoints.isNotEmpty() && endpoints.none { it.contains("chat", true) || it.contains("generate", true) }) {
                            return@mapNotNull null
                        }
                        obj["name"]?.jsonPrimitive?.contentOrNull
                    }
                }
                else -> {
                    val dataArr = (parsed["data"] ?: parsed["models"]) as? JsonArray ?: return emptyList()
                    dataArr.mapNotNull { elem ->
                        val obj = elem as? JsonObject ?: return@mapNotNull null
                        obj["id"]?.jsonPrimitive?.contentOrNull
                            ?: obj["name"]?.jsonPrimitive?.contentOrNull
                    }
                }
            }

            val blockedTokens = listOf("embed", "whisper", "tts", "dall-e", "imagen", "moderation", "audio", "realtime", "rerank", "bge-", "transcribe")
            val textModels = rawIds
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .filterNot { id ->
                    val low = id.lowercase()
                    blockedTokens.any { low.contains(it) }
                }
                .distinct()

            return if (discoveryType == "openrouter") {
                val free = textModels.filter { it.endsWith(":free", ignoreCase = true) }
                if (free.isNotEmpty()) free else textModels
            } else {
                textModels
            }
        }
    }
}
