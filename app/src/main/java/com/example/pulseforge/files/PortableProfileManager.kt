package com.example.pulseforge.files

import com.example.pulseforge.audio.MidiCcMapping
import com.example.pulseforge.providers.AiRoutingMode
import com.example.pulseforge.providers.ProviderConfig
import com.example.ui.theme.StudioThemePreset
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

const val PORTABLE_PROFILE_SCHEMA = 2

/**
 * Single-file portable user profile for MFTH Studio / PulseForge.
 * Strictly excludes API secrets / Keystore keys so profiles can be shared safely.
 */
@Serializable
data class MfthPortableProfile(
    val mfthStudioSchema: Int = PORTABLE_PROFILE_SCHEMA,
    val appId: String = "pulseforge",
    val exportedAtEpochMs: Long = System.currentTimeMillis(),
    val themeId: String = StudioThemePreset.CYBER_AMBER.id,
    val stableBufferMode: Boolean = true,
    val lowPowerMode: Boolean = false,
    val routingModeId: String = AiRoutingMode.CLOUD_FIRST.id,
    val autoSwitchAiMode: Boolean = true,
    val customSystemGuidance: String = "",
    val pinnedQuickActionIds: List<String> = emptyList(),
    val nonSecretProviders: List<ProviderConfig> = emptyList(),
    val localLlmHost: String = "127.0.0.1",
    val midiMappings: List<MidiCcMapping> = emptyList()
)

object PortableProfileManager {
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun exportProfileJson(
        theme: StudioThemePreset,
        stableBufferMode: Boolean,
        lowPowerMode: Boolean,
        routingMode: AiRoutingMode,
        autoSwitchAiMode: Boolean,
        customSystemGuidance: String,
        pinnedQuickActionIds: Set<String>,
        providers: List<ProviderConfig>
    ): String = exportProfileJsonOrdered(
        theme = theme,
        stableBufferMode = stableBufferMode,
        lowPowerMode = lowPowerMode,
        routingMode = routingMode,
        autoSwitchAiMode = autoSwitchAiMode,
        customSystemGuidance = customSystemGuidance,
        pinnedQuickActionOrder = pinnedQuickActionIds.toList(),
        providers = providers
    )

    fun exportProfileJsonOrdered(
        theme: StudioThemePreset,
        stableBufferMode: Boolean,
        lowPowerMode: Boolean,
        routingMode: AiRoutingMode,
        autoSwitchAiMode: Boolean,
        customSystemGuidance: String,
        pinnedQuickActionOrder: List<String>,
        providers: List<ProviderConfig>,
        localLlmHost: String = "127.0.0.1",
        midiMappings: List<MidiCcMapping> = emptyList()
    ): String {
        val sanitizedProviders = providers.map { p ->
            p.copy(
                hasApiKey = false,
                lastError = null,
                cooldownUntilMs = 0L
            )
        }
        val cleanHost = localLlmHost.trim().take(64).ifEmpty { "127.0.0.1" }
        val cleanMappings = midiMappings.filter { it.cc in 0..127 }.distinctBy { it.cc }.sortedBy { it.cc }
        val profile = MfthPortableProfile(
            mfthStudioSchema = PORTABLE_PROFILE_SCHEMA,
            appId = "pulseforge",
            exportedAtEpochMs = System.currentTimeMillis(),
            themeId = theme.id,
            stableBufferMode = stableBufferMode,
            lowPowerMode = lowPowerMode,
            routingModeId = routingMode.id,
            autoSwitchAiMode = autoSwitchAiMode,
            customSystemGuidance = customSystemGuidance.take(800),
            pinnedQuickActionIds = pinnedQuickActionOrder.map { it.trim() }.filter { it.isNotEmpty() }.distinct(),
            nonSecretProviders = sanitizedProviders,
            localLlmHost = cleanHost,
            midiMappings = cleanMappings
        )
        return json.encodeToString(MfthPortableProfile.serializer(), profile)
    }

    fun parseAndValidate(rawJson: String): Result<MfthPortableProfile> = runCatching {
        require(rawJson.isNotBlank()) { "Fichier profil vide." }
        val parsed = json.decodeFromString(MfthPortableProfile.serializer(), rawJson)
        require(parsed.mfthStudioSchema in 1..PORTABLE_PROFILE_SCHEMA) {
            "Version de profil incompatible (schéma ${parsed.mfthStudioSchema})."
        }
        require(parsed.appId == "pulseforge") {
            "Profil destiné à une autre application (${parsed.appId})."
        }
        val safeProviders = parsed.nonSecretProviders.map { p ->
            p.copy(hasApiKey = false, cooldownUntilMs = 0L, lastError = null)
        }
        val safeOrder = parsed.pinnedQuickActionIds
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
        val safeHost = parsed.localLlmHost.trim().take(64).ifEmpty { "127.0.0.1" }
        val safeMappings = parsed.midiMappings.filter { it.cc in 0..127 }.distinctBy { it.cc }.sortedBy { it.cc }
        parsed.copy(
            pinnedQuickActionIds = safeOrder,
            nonSecretProviders = safeProviders,
            localLlmHost = safeHost,
            midiMappings = safeMappings
        )
    }
}
