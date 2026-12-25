package com.example.pulseforge.providers

import android.content.Context
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

/**
 * Manages ordered provider configurations without ever persisting plaintext API keys.
 * API keys are stored separately inside [KeystoreSecretVault].
 */
class ProviderRepository(
    context: Context,
    val vault: KeystoreSecretVault = KeystoreSecretVault(context)
) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun loadProviders(): List<ProviderConfig> {
        val raw = prefs.getString(KEY_LIST, null) ?: return emptyList()
        return runCatching {
            val list = json.decodeFromString<List<ProviderConfig>>(raw)
            list.map { it.copy(hasApiKey = vault.hasApiKey(it.id)) }
        }.getOrElse { emptyList() }
    }

    fun saveProviders(providers: List<ProviderConfig>) {
        // Strip transient key presence safely; secrets live solely in KeystoreSecretVault
        val encoded = json.encodeToString(providers)
        prefs.edit().putString(KEY_LIST, encoded).apply()
    }

    fun createFromCatalog(entry: CatalogProviderEntry): ProviderConfig {
        return ProviderConfig(
            id = "prov_${UUID.randomUUID().toString().take(8)}",
            name = entry.name,
            baseUrl = entry.baseUrl,
            requiresKey = entry.requiresKey,
            discoveryType = entry.discoveryType,
            modelMode = ModelSelectionMode.AUTO,
            enabled = true,
            hasApiKey = false
        )
    }

    fun upsertProvider(
        existing: List<ProviderConfig>,
        config: ProviderConfig,
        newApiKey: String? = null
    ): List<ProviderConfig> {
        if (newApiKey != null) {
            if (newApiKey.isNotBlank()) {
                vault.saveApiKey(config.id, newApiKey)
            }
        }
        val withKeyFlag = config.copy(hasApiKey = vault.hasApiKey(config.id))
        val idx = existing.indexOfFirst { it.id == config.id }
        val updated = if (idx >= 0) {
            existing.toMutableList().also { it[idx] = withKeyFlag }
        } else {
            existing + withKeyFlag
        }
        saveProviders(updated)
        return updated
    }

    fun deleteProvider(existing: List<ProviderConfig>, providerId: String): List<ProviderConfig> {
        vault.removeApiKey(providerId)
        val updated = existing.filterNot { it.id == providerId }
        saveProviders(updated)
        return updated
    }

    fun moveProvider(existing: List<ProviderConfig>, fromIndex: Int, toIndex: Int): List<ProviderConfig> {
        if (fromIndex !in existing.indices || toIndex !in existing.indices || fromIndex == toIndex) return existing
        val mutable = existing.toMutableList()
        val item = mutable.removeAt(fromIndex)
        mutable.add(toIndex, item)
        saveProviders(mutable)
        return mutable
    }

    companion object {
        private const val PREFS_NAME = "pulseforge_providers"
        private const val KEY_LIST = "ordered_providers_v1"
    }
}
