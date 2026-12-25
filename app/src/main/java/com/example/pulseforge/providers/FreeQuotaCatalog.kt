package com.example.pulseforge.providers

import android.content.Context
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Loads the bundled `assets/providers_catalog.json` (15 free-quota entries)
 * and supports replacing it via Android file picker import.
 */
class FreeQuotaCatalog(private val context: Context) {
    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
    }

    private val overrideFile: File
        get() = File(File(context.filesDir, "providers").also { it.mkdirs() }, "providers_catalog.json")

    fun load(): ProvidersCatalog {
        if (overrideFile.exists()) {
            runCatching {
                val parsed = json.decodeFromString(ProvidersCatalog.serializer(), overrideFile.readText(Charsets.UTF_8))
                if (parsed.providers.isNotEmpty()) return parsed
            }
        }
        return runCatching {
            val raw = context.assets.open("providers_catalog.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
            json.decodeFromString(ProvidersCatalog.serializer(), raw)
        }.getOrElse {
            ProvidersCatalog()
        }
    }

    fun importCatalogJson(rawJson: String): Result<ProvidersCatalog> = runCatching {
        val parsed = json.decodeFromString(ProvidersCatalog.serializer(), rawJson)
        require(parsed.providers.isNotEmpty()) { "Le catalogue importé est vide." }
        parsed.providers.forEach { entry ->
            require(entry.name.isNotBlank() && entry.baseUrl.isNotBlank()) {
                "Entrée catalogue invalide : ${entry.name}"
            }
        }
        overrideFile.writeText(json.encodeToString(ProvidersCatalog.serializer(), parsed), Charsets.UTF_8)
        parsed
    }

    fun resetToBundled() {
        if (overrideFile.exists()) overrideFile.delete()
    }
}
