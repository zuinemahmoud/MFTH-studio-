package com.example.pulseforge.providers

import com.example.pulseforge.core.ErrorJournal
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.job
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
import okhttp3.Call
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit

data class ProviderHttpResult(
    val statusCode: Int,
    val body: String,
    val retryAfterSeconds: Long? = null,
    val latencyMs: Long = 0L,
    val errorMessage: String? = null
)

/**
 * Pure OkHttp client for OpenAI-compatible providers (Mode A Cloud + Mode B Local).
 * ZERO hardcoded model names; ZERO logging of API keys.
 */
class OpenAiCompatibleClient(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(55, TimeUnit.SECONDS)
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
        val validBase = baseCheck.getOrElse { return@withContext Result.failure(it) }

        if (provider.discoveryType == "cloudflare" && provider.accountId.isBlank()) {
            return@withContext Result.failure(
                IllegalArgumentException("account_id requis pour découvrir les modèles Cloudflare.")
            )
        }

        val url = when (provider.discoveryType) {
            "cloudflare" -> "https://api.cloudflare.com/client/v4/accounts/${provider.accountId.trim()}/ai/models/search"
            "cohere" -> "https://api.cohere.com/v1/models"
            else -> "${validBase.replace("{account_id}", provider.accountId.trim())}/models"
        }

        val reqBuilder = Request.Builder().url(url).get()
            .header("Accept", "application/json")
        if (!apiKey.isNullOrBlank()) {
            reqBuilder.header("Authorization", "Bearer ${apiKey.trim()}")
        }

        val call = httpClient.newCall(reqBuilder.build())
        val cancelHandle = currentCoroutineContext().job.invokeOnCompletion { cause ->
            if (cause is CancellationException) call.cancel()
        }
        try {
            currentCoroutineContext().ensureActive()
            call.execute().use { response ->
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val msg = describeHttpError(response.code, null)
                    ErrorJournal.logWarn("AI/${provider.name}", "Découverte modèles: $msg")
                    return@withContext Result.failure(IOException(msg))
                }
                val models = parseModelIds(raw, provider.discoveryType)
                if (models.isEmpty()) {
                    return@withContext Result.failure(
                        IOException("Aucun modèle texte détecté. Saisie manuelle disponible.")
                    )
                }
                Result.success(models)
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            currentCoroutineContext().ensureActive()
            val friendly = describeNetworkThrowable(t, provider.looksLocal())
            ErrorJournal.logWarn("AI/${provider.name}", "Découverte réseau: $friendly")
            Result.failure(IOException(friendly))
        } finally {
            cancelHandle.dispose()
        }
    }

    suspend fun sendChatCompletion(
        provider: ProviderConfig,
        apiKey: String?,
        modelId: String,
        systemPrompt: String,
        userPrompt: String,
        temperature: Double = provider.temperature.toDouble(),
        maxTokens: Int = provider.maxTokens.coerceIn(16, 8192),
        onStreamDelta: ((String) -> Unit)? = null
    ): ProviderHttpResult = withContext(Dispatchers.IO) {
        val validUrl = ProviderUrlValidator.validateBaseUrl(provider.resolvedBaseUrl())
        val baseUrl = validUrl.getOrElse {
            return@withContext ProviderHttpResult(
                statusCode = 0,
                body = "",
                errorMessage = it.message
            )
        }
        if (modelId.isBlank()) {
            return@withContext ProviderHttpResult(
                statusCode = 404,
                body = "",
                errorMessage = "Aucun modèle sélectionné."
            )
        }

        val clampedTokens = maxTokens.coerceIn(16, 8192)
        val clampedTemp = temperature.coerceIn(0.0, 1.5)
        var useStream = onStreamDelta != null
        val endpoint = "$baseUrl/chat/completions"

        fun buildPayload(streaming: Boolean): String = buildJsonObject {
            put("model", modelId)
            put("temperature", clampedTemp)
            put("max_tokens", clampedTokens)
            if (streaming) {
                put("stream", true)
            }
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

        var attempt = 0
        var lastResult = ProviderHttpResult(statusCode = 0, body = "", errorMessage = "Erreur inconnue")
        while (attempt < 2) {
            currentCoroutineContext().ensureActive()
            val payload = buildPayload(useStream)
            val reqBuilder = Request.Builder()
                .url(endpoint)
                .post(payload.toRequestBody(jsonMediaType))
                .header("Accept", if (useStream) "text/event-stream, application/json" else "application/json")
                .header("Content-Type", "application/json")

            if (!apiKey.isNullOrBlank()) {
                reqBuilder.header("Authorization", "Bearer ${apiKey.trim()}")
            }
            if (provider.discoveryType == "openrouter") {
                reqBuilder.header("HTTP-Referer", "https://pulseforge.local")
                reqBuilder.header("X-Title", "Drums Forge")
            }

            val call: Call = httpClient.newCall(reqBuilder.build())
            val cancelHandle = currentCoroutineContext().job.invokeOnCompletion { cause ->
                if (cause is CancellationException) call.cancel()
            }
            val start = System.currentTimeMillis()
            lastResult = try {
                call.execute().use { response ->
                    val latency = System.currentTimeMillis() - start
                    val retryAfter = response.header("Retry-After")?.trim()?.toLongOrNull()
                    val contentType = response.header("Content-Type").orEmpty()

                    if (!response.isSuccessful) {
                        val bodyStr = response.body?.string().orEmpty()
                        val friendly = describeHttpError(response.code, retryAfter)
                        ProviderHttpResult(
                            statusCode = response.code,
                            body = bodyStr.take(600),
                            retryAfterSeconds = retryAfter,
                            latencyMs = latency,
                            errorMessage = friendly
                        )
                    } else if (useStream && contentType.contains("text/event-stream", ignoreCase = true)) {
                        val streamed = readSseStream(response, onStreamDelta)
                        if (streamed.isBlank()) {
                            ProviderHttpResult(
                                statusCode = 502,
                                body = "",
                                retryAfterSeconds = retryAfter,
                                latencyMs = System.currentTimeMillis() - start,
                                errorMessage = "Réponse streaming vide du modèle"
                            )
                        } else {
                            ProviderHttpResult(
                                statusCode = response.code,
                                body = streamed,
                                retryAfterSeconds = retryAfter,
                                latencyMs = System.currentTimeMillis() - start
                            )
                        }
                    } else {
                        val bodyStr = response.body?.string().orEmpty()
                        val assistantText = extractAssistantContent(bodyStr)
                        if (assistantText.isNullOrBlank()) {
                            ProviderHttpResult(
                                statusCode = response.code,
                                body = bodyStr,
                                retryAfterSeconds = retryAfter,
                                latencyMs = latency,
                                errorMessage = if (bodyStr.isBlank()) "Réponse vide du serveur" else "Format JSON OpenAI incomplet"
                            )
                        } else {
                            onStreamDelta?.invoke(assistantText)
                            ProviderHttpResult(
                                statusCode = response.code,
                                body = assistantText,
                                retryAfterSeconds = retryAfter,
                                latencyMs = latency
                            )
                        }
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                currentCoroutineContext().ensureActive()
                ProviderHttpResult(
                    statusCode = 0,
                    body = "",
                    latencyMs = System.currentTimeMillis() - start,
                    errorMessage = describeNetworkThrowable(t, provider.looksLocal())
                )
            } finally {
                cancelHandle.dispose()
            }

            // If provider rejected streaming with HTTP 400, retry once without stream:true
            if (attempt == 0 && useStream && lastResult.statusCode == 400) {
                useStream = false
                attempt++
                continue
            }

            val shouldRetry = attempt == 0 && (lastResult.statusCode == 0 || lastResult.statusCode in listOf(502, 503, 504))
            if (!shouldRetry) break
            attempt++
            delay(400L)
        }

        if (lastResult.statusCode !in 200..299 && !lastResult.errorMessage.isNullOrBlank()) {
            ErrorJournal.logWarn("AI/${provider.name}", lastResult.errorMessage ?: "HTTP ${lastResult.statusCode}")
        }
        lastResult
    }

    private fun readSseStream(
        response: okhttp3.Response,
        onDelta: ((String) -> Unit)?
    ): String {
        val sb = StringBuilder()
        val source = response.body?.source() ?: return ""
        while (!source.exhausted()) {
            val line = source.readUtf8Line() ?: break
            val trimmed = line.trim()
            if (!trimmed.startsWith("data:")) continue
            val data = trimmed.removePrefix("data:").trim()
            if (data == "[DONE]") break
            val chunk = extractDeltaContent(data)
            if (!chunk.isNullOrEmpty()) {
                sb.append(chunk)
                onDelta?.invoke(sb.toString())
            }
        }
        return sb.toString()
    }

    private fun extractDeltaContent(rawJsonLine: String): String? {
        return runCatching {
            val root = json.parseToJsonElement(rawJsonLine).jsonObject
            val first = root["choices"]?.jsonArray?.firstOrNull()?.jsonObject ?: return null
            val delta = first["delta"]?.jsonObject ?: first["message"]?.jsonObject ?: return null
            delta["content"]?.jsonPrimitive?.contentOrNull
        }.getOrNull()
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

    private fun describeHttpError(code: Int, retryAfterSeconds: Long?): String = when (code) {
        400 -> "Requête rejetée par l'API (HTTP 400)"
        401, 403 -> "Clé API invalide ou refusée (HTTP $code)"
        404 -> "Modèle ou point d'accès introuvable (HTTP 404)"
        429 -> if (retryAfterSeconds != null && retryAfterSeconds > 0L) "Quota dépassé (HTTP 429 · pause ${retryAfterSeconds}s)" else "Quota dépassé (HTTP 429)"
        in 500..599 -> "Serveur IA temporairement indisponible (HTTP $code)"
        else -> "HTTP $code"
    }

    private fun describeNetworkThrowable(t: Throwable, isLocal: Boolean): String = when (t) {
        is UnknownHostException -> "Réseau coupé ou hôte introuvable"
        is ConnectException -> if (isLocal) "Serveur local arrêté ou port fermé" else "Connexion refusée par le serveur"
        is SocketTimeoutException -> if (isLocal) "Modèle local trop lent (délai dépassé)" else "Délai réseau dépassé"
        else -> t.message ?: "Erreur réseau"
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
