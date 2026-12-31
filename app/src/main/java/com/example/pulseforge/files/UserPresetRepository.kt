package com.example.pulseforge.files

import android.content.Context
import com.example.pulseforge.commands.CompositeCommand
import com.example.pulseforge.commands.PulseCommand
import com.example.pulseforge.commands.SetSwingCommand
import com.example.pulseforge.commands.SetTempoCommand
import com.example.pulseforge.commands.UpdateMasterFxCommand
import com.example.pulseforge.commands.UpdateMixerChannelCommand
import com.example.pulseforge.core.ErrorJournal
import com.example.pulseforge.model.PulseForgeProject
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

@Serializable
enum class PresetCategory(val id: String, val label: String) {
    GROOVE("groove", "Groove"),
    MIX_FX("mix_fx", "Mix & FX"),
    MASTER("master", "Master"),
    HYBRID("hybrid", "Hybride")
}

@Serializable
data class CustomStudioPreset(
    val id: String,
    val name: String,
    val category: PresetCategory = PresetCategory.HYBRID,
    val description: String = "",
    val bpm: Float = 120f,
    val swing: Float = 0.08f,
    val masterReverbMix: Float = 0.16f,
    val masterDelayMix: Float = 0.10f,
    val masterCompEnabled: Boolean = true,
    val kickGainDb: Float = 1.0f,
    val hatHighDb: Float = 1.5f,
    val isFavorite: Boolean = false,
    val isBuiltIn: Boolean = false,
    val updatedAtMs: Long = System.currentTimeMillis()
) {
    fun buildApplyCommand(project: PulseForgeProject): PulseCommand {
        val cmds = mutableListOf<PulseCommand>()
        cmds += SetTempoCommand(bpm.coerceIn(PulseForgeProject.MIN_BPM, PulseForgeProject.MAX_BPM))
        cmds += SetSwingCommand(swing.coerceIn(0f, 0.75f))
        cmds += UpdateMasterFxCommand(
            transform = { fx ->
                fx.copy(
                    reverbMix = masterReverbMix.coerceIn(0f, 0.8f),
                    delayMix = masterDelayMix.coerceIn(0f, 0.8f),
                    compEnabled = masterCompEnabled
                )
            }
        )
        project.channels.forEach { ch ->
            val low = ch.name.lowercase()
            val isKick = low.contains("kick") || ch.drumType.name.contains("KICK")
            val isHat = low.contains("hat") || low.contains("rim")
            if (isKick || isHat) {
                cmds += UpdateMixerChannelCommand(
                    channelId = ch.id,
                    transform = { m ->
                        m.copy(
                            gainDb = if (isKick) kickGainDb.coerceIn(-12f, 6f) else m.gainDb,
                            eqHighDb = if (isHat) hatHighDb.coerceIn(-12f, 12f) else m.eqHighDb
                        )
                    }
                )
            }
        }
        return CompositeCommand(cmds, description = "Preset bibliothèque : $name")
    }
}

@Serializable
data class PresetLibraryBackup(
    val schemaVersion: Int = 1,
    val appId: String = "pulseforge",
    val presets: List<CustomStudioPreset> = emptyList()
)

/**
 * Persistent customizable Preset Library supporting create, edit, duplicate, delete,
 * favorites, search/category filtering, automatic deduplication on merge, and single-file JSON backup/restore.
 */
class UserPresetRepository(context: Context? = null) {
    private val file: File? = context?.let { File(it.filesDir, "user_studio_presets_v1.json") }
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun loadOrSeed(): List<CustomStudioPreset> {
        val raw = runCatching { file?.takeIf { it.exists() }?.readText() }
            .onFailure { err -> ErrorJournal.logError("PresetRepo", "Lecture presets impossible", err) }
            .getOrNull()
        val loaded = if (!raw.isNullOrBlank()) {
            runCatching { json.decodeFromString<List<CustomStudioPreset>>(raw) }
                .onFailure { err -> ErrorJournal.logError("PresetRepo", "JSON presets corrompu, réinitialisation avec seeds", err) }
                .getOrNull()
        } else null
        val merged = mergeWithoutDuplicates(builtInSeeds(), loaded.orEmpty())
        save(merged)
        return merged
    }

    fun save(list: List<CustomStudioPreset>) {
        val target = file ?: return
        val tmp = File(target.parentFile, "${target.name}.tmp")
        runCatching {
            val encoded = json.encodeToString(list)
            tmp.writeText(encoded)
            if (!tmp.renameTo(target)) {
                target.writeText(encoded)
                tmp.delete()
            }
        }.onFailure { err ->
            runCatching { if (tmp.exists()) tmp.delete() }
            ErrorJournal.logError("PresetRepo", "Sauvegarde presets échouée", err)
        }
    }

    fun sanitize(preset: CustomStudioPreset): CustomStudioPreset {
        fun safeFloat(value: Float, fallback: Float, min: Float, max: Float): Float =
            if (value.isFinite()) value.coerceIn(min, max) else fallback

        val safeId = preset.id.trim().ifEmpty { "usr_${UUID.randomUUID().toString().take(8)}" }
        val safeName = preset.name.trim().ifEmpty { "Preset Studio" }.take(64)
        val safeDesc = preset.description.trim().take(180)
        return preset.copy(
            id = safeId,
            name = safeName,
            description = safeDesc,
            bpm = safeFloat(preset.bpm, 120f, PulseForgeProject.MIN_BPM, PulseForgeProject.MAX_BPM),
            swing = safeFloat(preset.swing, 0.08f, 0f, 0.75f),
            masterReverbMix = safeFloat(preset.masterReverbMix, 0.16f, 0f, 0.8f),
            masterDelayMix = safeFloat(preset.masterDelayMix, 0.10f, 0f, 0.8f),
            kickGainDb = safeFloat(preset.kickGainDb, 0f, -12f, 6f),
            hatHighDb = safeFloat(preset.hatHighDb, 0f, -12f, 12f),
            updatedAtMs = if (preset.updatedAtMs > 0L) preset.updatedAtMs else System.currentTimeMillis()
        )
    }

    fun upsert(existing: List<CustomStudioPreset>, preset: CustomStudioPreset): List<CustomStudioPreset> {
        val sanitized = sanitize(preset)
        val cleanName = ensureUniqueName(existing.filterNot { it.id == sanitized.id }, sanitized.name)
        val clean = sanitized.copy(
            name = cleanName,
            updatedAtMs = System.currentTimeMillis()
        )
        val next = if (existing.any { it.id == clean.id }) {
            existing.map { if (it.id == clean.id) clean else it }
        } else {
            listOf(clean) + existing
        }
        save(next)
        return next
    }

    fun duplicate(existing: List<CustomStudioPreset>, sourceId: String): List<CustomStudioPreset> {
        val src = existing.firstOrNull { it.id == sourceId } ?: return existing
        val copyName = ensureUniqueName(existing, src.name)
        val duplicated = src.copy(
            id = "usr_${UUID.randomUUID().toString().take(8)}",
            name = copyName,
            isBuiltIn = false,
            updatedAtMs = System.currentTimeMillis()
        )
        val next = listOf(duplicated) + existing
        save(next)
        return next
    }

    fun delete(existing: List<CustomStudioPreset>, presetId: String): List<CustomStudioPreset> {
        val next = existing.filterNot { it.id == presetId }
        save(next)
        return next
    }

    fun toggleFavorite(existing: List<CustomStudioPreset>, presetId: String): List<CustomStudioPreset> {
        val next = existing.map {
            if (it.id == presetId) it.copy(isFavorite = !it.isFavorite) else it
        }
        save(next)
        return next
    }

    fun captureFromProject(
        existing: List<CustomStudioPreset>,
        project: PulseForgeProject,
        name: String,
        category: PresetCategory,
        description: String
    ): List<CustomStudioPreset> {
        val kick = project.channels.firstOrNull { it.name.contains("kick", true) }
        val hat = project.channels.firstOrNull { it.name.contains("hat", true) }
        val kickGain = kick?.let { project.mixerFor(it.id).gainDb } ?: 0f
        val hatHigh = hat?.let { project.mixerFor(it.id).eqHighDb } ?: 0f
        val item = CustomStudioPreset(
            id = "usr_${UUID.randomUUID().toString().take(8)}",
            name = name.ifBlank { "${project.name} Preset" },
            category = category,
            description = description.ifBlank { "${project.bpm.toInt()} BPM · capture projet" },
            bpm = project.bpm,
            swing = project.swing,
            masterReverbMix = project.masterFx.reverbMix,
            masterDelayMix = project.masterFx.delayMix,
            masterCompEnabled = project.masterFx.compEnabled,
            kickGainDb = kickGain,
            hatHighDb = hatHigh,
            isFavorite = true,
            isBuiltIn = false
        )
        return upsert(existing, item)
    }

    fun exportBackupJson(presets: List<CustomStudioPreset>): String =
        json.encodeToString(PresetLibraryBackup(presets = presets.map(::sanitize)))

    fun exportSinglePresetJson(preset: CustomStudioPreset): String =
        json.encodeToString(PresetLibraryBackup(presets = listOf(sanitize(preset))))

    fun importBackupJson(existing: List<CustomStudioPreset>, rawJson: String): Result<List<CustomStudioPreset>> = runCatching {
        require(rawJson.isNotBlank()) { "Fichier de presets vide." }
        val backup = json.decodeFromString(PresetLibraryBackup.serializer(), rawJson)
        require(backup.appId == "pulseforge") { "Bibliothèque destinée à une autre application." }
        val merged = mergeWithoutDuplicates(existing, backup.presets)
        save(merged)
        merged
    }

    fun importSinglePresetJson(
        existing: List<CustomStudioPreset>,
        rawJson: String
    ): Result<Pair<CustomStudioPreset, List<CustomStudioPreset>>> = runCatching {
        require(rawJson.isNotBlank()) { "Fichier de preset vide." }
        val backup = runCatching { json.decodeFromString(PresetLibraryBackup.serializer(), rawJson) }.getOrNull()
        val rawPreset = if (backup != null) {
            require(backup.appId == "pulseforge") { "Preset destiné à une autre application." }
            backup.presets.firstOrNull() ?: error("Aucun preset trouvé dans le fichier.")
        } else {
            json.decodeFromString(CustomStudioPreset.serializer(), rawJson)
        }
        val clean = sanitize(rawPreset).copy(isBuiltIn = false)
        val merged = mergeWithoutDuplicates(existing, listOf(clean))
        save(merged)
        val inserted = merged.firstOrNull { it.id == clean.id } ?: clean
        inserted to merged
    }

    fun mergeWithoutDuplicates(
        base: List<CustomStudioPreset>,
        incoming: List<CustomStudioPreset>
    ): List<CustomStudioPreset> {
        val result = base.map(::sanitize).toMutableList()
        incoming.forEach { raw ->
            val item = sanitize(raw)
            val byId = result.indexOfFirst { it.id == item.id }
            if (byId >= 0) {
                // Never overwrite user's edited preset silently unless newer, keep unique
                if (item.updatedAtMs > result[byId].updatedAtMs) {
                    result[byId] = item.copy(name = ensureUniqueName(result.filterIndexed { i, _ -> i != byId }, item.name))
                }
            } else {
                val safeName = ensureUniqueName(result, item.name)
                result += item.copy(name = safeName)
            }
        }
        return result
    }

    fun ensureUniqueName(existing: List<CustomStudioPreset>, desired: String): String {
        val base = desired.trim().ifEmpty { "Preset Studio" }
        val used = existing.map { it.name.lowercase() }.toSet()
        if (base.lowercase() !in used) return base
        var idx = 2
        while ("$base ($idx)".lowercase() in used) {
            idx++
        }
        return "$base ($idx)"
    }

    companion object {
        fun builtInSeeds(): List<CustomStudioPreset> = FactoryPresetSeeds.all()
    }
}
