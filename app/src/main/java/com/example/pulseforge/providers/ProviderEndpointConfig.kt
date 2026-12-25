package com.example.pulseforge.providers

/**
 * Architectural contract reserved for Phase 3 (OpenAI-compatible providers & Keystore).
 * No API keys or provider stubs are bundled in Phase 1.
 */
data class ProviderEndpointConfig(
    val id: String,
    val name: String,
    val baseUrl: String,
    val modelId: String,
    val enabled: Boolean = true,
    val accountId: String? = null
)
