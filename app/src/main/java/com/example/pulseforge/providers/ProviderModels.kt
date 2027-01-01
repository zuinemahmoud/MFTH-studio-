package com.example.pulseforge.providers

import kotlinx.serialization.Serializable
import java.net.URI

@Serializable
data class CatalogProviderEntry(
    val id: String,
    val name: String,
    val signupUrl: String,
    val baseUrl: String,
    val quota: String,
    val requiresKey: Boolean = true,
    val requiresAccountId: Boolean = false,
    val discoveryType: String = "openai"
)

@Serializable
data class ProvidersCatalog(
    val disclaimer: String = "limites indicatives, relevées fin 2026",
    val providers: List<CatalogProviderEntry> = emptyList()
)

@Serializable
enum class ModelSelectionMode {
    AUTO,
    MANUAL
}

@Serializable
data class ProviderConfig(
    val id: String,
    val name: String,
    val baseUrl: String,
    val modelId: String = "",
    val modelMode: ModelSelectionMode = ModelSelectionMode.AUTO,
    val enabled: Boolean = true,
    val accountId: String = "",
    val requiresKey: Boolean = true,
    val discoveryType: String = "openai",
    val hasApiKey: Boolean = false,
    val lastLatencyMs: Long? = null,
    val lastError: String? = null,
    val cooldownUntilMs: Long = 0L,
    val cachedModels: List<String> = emptyList(),
    val modelsCachedAtMs: Long = 0L,
    val temperature: Float = 0.35f,
    val maxTokens: Int = 1400,
    val isLocalServer: Boolean = false
) {
    fun resolvedBaseUrl(): String {
        val trimmed = baseUrl.trim().trimEnd('/')
        return if (trimmed.contains("{account_id}") && accountId.isNotBlank()) {
            trimmed.replace("{account_id}", accountId.trim())
        } else {
            trimmed
        }
    }

    fun isModelCacheFresh(nowMs: Long = System.currentTimeMillis()): Boolean {
        val twentyFourHoursMs = 24L * 60L * 60L * 1000L
        return cachedModels.isNotEmpty() && (nowMs - modelsCachedAtMs) < twentyFourHoursMs
    }

    fun looksLocal(): Boolean {
        if (isLocalServer) return true
        val uri = runCatching { URI(resolvedBaseUrl()) }.getOrNull() ?: return false
        val host = uri.host?.lowercase() ?: return false
        return ProviderUrlValidator.isLocalHostOrLan(host)
    }
}

@Serializable
enum class AiRoutingMode(val id: String, val label: String, val shortDesc: String) {
    CLOUD_FIRST("cloud_first", "API → Local", "Priorité API distante, bascule locale si indisponible"),
    LOCAL_FIRST("local_first", "Local → API", "Priorité modèle local sur téléphone, bascule API auto"),
    LOCAL_ONLY("local_only", "Local seul", "Modèle local téléphone + secours algorithmique"),
    CLOUD_ONLY("cloud_only", "API seule", "API distante uniquement + secours algorithmique");

    fun orderProviders(
        providers: List<ProviderConfig>,
        allowAutoSwitch: Boolean = true
    ): List<ProviderConfig> {
        val locals = providers.filter { it.enabled && it.looksLocal() }
        val clouds = providers.filter { it.enabled && !it.looksLocal() }
        return when (this) {
            CLOUD_FIRST -> if (allowAutoSwitch) clouds + locals else clouds
            LOCAL_FIRST -> if (allowAutoSwitch) locals + clouds else locals
            LOCAL_ONLY -> locals
            CLOUD_ONLY -> clouds
        }
    }

    fun orderProvidersSmart(
        providers: List<ProviderConfig>,
        allowAutoSwitch: Boolean = true,
        nowMs: Long = System.currentTimeMillis()
    ): List<ProviderConfig> {
        val base = orderProviders(providers, allowAutoSwitch)
        val localPreferred = this == LOCAL_FIRST || this == LOCAL_ONLY
        val tierRank: (ProviderConfig) -> Int = { p ->
            val inCooldown = p.cooldownUntilMs > nowMs
            val isLocal = p.looksLocal()
            val modeBucket = when {
                localPreferred && isLocal -> 0
                localPreferred && !isLocal -> 1
                !localPreferred && !isLocal -> 0
                else -> 1
            }
            (if (inCooldown) 2 else 0) + modeBucket
        }
        return base.sortedWith(
            compareBy<ProviderConfig>(
                { tierRank(it) },
                { it.lastError != null && it.cooldownUntilMs > nowMs },
                { it.lastLatencyMs ?: Long.MAX_VALUE }
            )
        )
    }

    companion object {
        fun fromId(id: String?): AiRoutingMode =
            entries.firstOrNull { it.id == id } ?: CLOUD_FIRST
    }
}

enum class LocalServerStatus(val label: String) {
    IDLE("Non testé"),
    LOADING("Chargement…"),
    RUNNING("En marche"),
    STOPPED("Arrêté")
}

data class LocalServerProbeResult(
    val host: String = "127.0.0.1",
    val port: Int,
    val baseUrl: String,
    val status: LocalServerStatus,
    val models: List<String> = emptyList(),
    val latencyMs: Long = 0L,
    val errorMessage: String? = null
)

data class AiSystemPromptPreset(
    val id: String,
    val label: String,
    val extraGuidance: String
)

object AiSystemPromptPresets {
    val builtIn: List<AiSystemPromptPreset> = listOf(
        AiSystemPromptPreset(
            id = "composer",
            label = "Compositeur Drums Forge",
            extraGuidance = "Privilégie des grooves dansants, des lignes de basse claires et des contrastes dynamiques."
        ),
        AiSystemPromptPreset(
            id = "mix_engineer",
            label = "Ingénieur Mix/Master",
            extraGuidance = "Soigne la réserve de dynamique (headroom), nettoie le bas du spectre et équilibre les volumes avant tout."
        ),
        AiSystemPromptPreset(
            id = "pedagogue",
            label = "Assistant Pédagogique",
            extraGuidance = "Explique brièvement dans 'resume' le choix rythmique ou harmonique en français simple."
        )
    )
}

/**
 * Enforces HTTPS for all public hosts; permits plain HTTP strictly for local/LAN addresses
 * (e.g. Ollama running on the user's own PC).
 */
object ProviderUrlValidator {
    fun validateBaseUrl(rawUrl: String): Result<String> {
        val trimmed = rawUrl.trim().trimEnd('/')
        if (trimmed.isEmpty()) {
            return Result.failure(IllegalArgumentException("URL de base requise."))
        }
        val uri = try {
            URI(trimmed.replace("{account_id}", "account"))
        } catch (_: Throwable) {
            return Result.failure(IllegalArgumentException("Format d'URL invalide."))
        }
        val scheme = uri.scheme?.lowercase() ?: return Result.failure(
            IllegalArgumentException("Schéma manquant (https:// requis).")
        )
        val host = uri.host?.lowercase() ?: return Result.failure(
            IllegalArgumentException("Nom d'hôte manquant dans l'URL.")
        )

        if (scheme == "https") {
            return Result.success(trimmed)
        }
        if (scheme == "http" && isLocalHostOrLan(host)) {
            return Result.success(trimmed)
        }
        return Result.failure(
            IllegalArgumentException("HTTPS obligatoire (HTTP autorisé uniquement en réseau local pour Ollama).")
        )
    }

    fun validateWebUrl(rawUrl: String): Boolean {
        val uri = try {
            URI(rawUrl.trim())
        } catch (_: Throwable) {
            return false
        }
        return uri.scheme?.lowercase() == "https" && !uri.host.isNullOrBlank()
    }

    fun isLocalHostOrLan(host: String): Boolean {
        val h = host.lowercase()
        if (h == "localhost" || h == "127.0.0.1" || h == "::1" || h == "10.0.2.2") return true
        if (h.endsWith(".local") || h.endsWith(".lan")) return true
        val ipv4 = h.split('.')
        if (ipv4.size == 4 && ipv4.all { it.toIntOrNull() in 0..255 }) {
            val a = ipv4[0].toInt()
            val b = ipv4[1].toInt()
            if (a == 10) return true
            if (a == 192 && b == 168) return true
            if (a == 172 && b in 16..31) return true
        }
        return false
    }
}
