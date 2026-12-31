package com.example.pulseforge.ai

import android.content.Context
import android.content.SharedPreferences
import com.example.pulseforge.providers.AiRoutingMode
import com.example.pulseforge.providers.AiSystemPromptPresets

/**
 * Persists user AI routing settings, local host/port defaults, and pinned quick action order.
 */
internal class AiPreferencesStore(context: Context) {
    private val uiPrefs: SharedPreferences =
        context.getSharedPreferences("pulseforge_quick_actions", Context.MODE_PRIVATE)
    private val aiPrefs: SharedPreferences =
        context.getSharedPreferences("pulseforge_ai_settings", Context.MODE_PRIVATE)

    fun loadRoutingMode(): AiRoutingMode = AiRoutingMode.fromId(aiPrefs.getString("routing_mode", null))

    fun saveRoutingMode(mode: AiRoutingMode) {
        aiPrefs.edit().putString("routing_mode", mode.id).apply()
    }

    fun loadAutoSwitch(): Boolean = aiPrefs.getBoolean("auto_switch", true)

    fun saveAutoSwitch(enabled: Boolean) {
        aiPrefs.edit().putBoolean("auto_switch", enabled).apply()
    }

    fun loadCustomGuidance(): String =
        aiPrefs.getString("custom_system_guidance", AiSystemPromptPresets.builtIn.first().extraGuidance).orEmpty()

    fun saveCustomGuidance(guidance: String) {
        aiPrefs.edit().putString("custom_system_guidance", guidance).apply()
    }

    fun loadLocalHost(): String = aiPrefs.getString("local_host", "127.0.0.1") ?: "127.0.0.1"

    fun saveLocalHost(host: String) {
        aiPrefs.edit().putString("local_host", host.ifEmpty { "127.0.0.1" }).apply()
    }

    fun loadLocalPort(): String = aiPrefs.getString("local_port", "11434") ?: "11434"

    fun saveLocalPort(port: String) {
        aiPrefs.edit().putString("local_port", port).apply()
    }

    fun loadPinnedOrder(): List<String> {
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

    fun savePinnedOrder(order: List<String>): List<String> {
        val validIds = QuickActionsRegistry.allActions.map { it.id }.toSet()
        val cleaned = order.filter { it in validIds }.distinct()
        uiPrefs.edit()
            .putString("pinned_order_csv", cleaned.joinToString(","))
            .putStringSet("pinned_ids", cleaned.toSet())
            .apply()
        return cleaned
    }
}
