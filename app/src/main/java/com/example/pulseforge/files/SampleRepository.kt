package com.example.pulseforge.files

import android.content.Context
import com.example.pulseforge.model.SampleBuffer
import com.example.pulseforge.model.SampleItem
import com.example.pulseforge.model.SampleSource
import com.example.pulseforge.synth.FactorySampleGenerator
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

/**
 * Manages app-private sample library files and JSON metadata index.
 * Automatically synthesizes the 16-sample factory kit on first launch.
 */
class SampleRepository(context: Context) {
    private val rootDir = File(context.filesDir, "samples").apply { mkdirs() }
    private val indexFile = File(rootDir, "samples_index.json")

    private val json = Json {
        prettyPrint = false
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun sanitizeFileName(raw: String): String {
        val cleaned = raw.lowercase()
            .replace(Regex("[^a-z0-9._-]"), "_")
            .trim('_', '.')
            .take(48)
        return cleaned.ifBlank { "sample_${UUID.randomUUID().toString().take(8)}" }
    }

    private fun resolveFile(fileName: String): File {
        val base = File(fileName).name // prevents path traversal
        return File(rootDir, base)
    }

    fun loadOrSeedLibrary(sampleRate: Int = 48000): List<SampleItem> {
        val existing = loadIndex().filter { resolveFile(it.fileName).exists() }
        if (existing.any { it.isFactory }) return existing

        val seeded = existing.toMutableList()
        val now = System.currentTimeMillis()
        for (preset in FactorySampleGenerator.allPresets()) {
            val file = resolveFile(preset.fileName)
            val buffer = if (file.exists()) {
                WavCodec.readWav(file).getOrElse { preset.generator(sampleRate) }
            } else {
                preset.generator(sampleRate).also { WavCodec.writeWavAtomic(file, it) }
            }
            if (seeded.none { it.id == preset.id }) {
                seeded += SampleItem(
                    id = preset.id,
                    name = preset.name,
                    fileName = preset.fileName,
                    source = SampleSource.FACTORY,
                    sampleRate = buffer.sampleRate,
                    channels = 2,
                    frameCount = buffer.frameCount,
                    durationMs = buffer.durationMs,
                    tags = preset.tags,
                    createdAtEpochMs = now
                )
            }
        }
        saveIndex(seeded)
        return seeded
    }

    fun loadIndex(): List<SampleItem> {
        if (!indexFile.exists()) return emptyList()
        return try {
            json.decodeFromString<List<SampleItem>>(indexFile.readText())
        } catch (_: Throwable) {
            emptyList()
        }
    }

    fun saveIndex(items: List<SampleItem>) {
        runCatching {
            val encoded = json.encodeToString(items)
            val tmp = File(rootDir, "samples_index.json.tmp")
            tmp.writeText(encoded)
            if (!tmp.renameTo(indexFile)) {
                indexFile.writeText(encoded)
                tmp.delete()
            }
        }
    }

    fun loadBuffer(item: SampleItem): Result<SampleBuffer> =
        WavCodec.readWav(resolveFile(item.fileName))

    fun saveNewSample(
        name: String,
        buffer: SampleBuffer,
        source: SampleSource,
        tags: List<String>
    ): SampleItem {
        val id = "smp_${UUID.randomUUID().toString().take(10)}"
        val fileName = "${sanitizeFileName(name)}_${id.takeLast(5)}.wav"
        val file = resolveFile(fileName)
        WavCodec.writeWavAtomic(file, buffer)

        val item = SampleItem(
            id = id,
            name = name.trim().ifBlank { "Sample" },
            fileName = fileName,
            source = source,
            sampleRate = buffer.sampleRate,
            channels = 2,
            frameCount = buffer.frameCount,
            durationMs = buffer.durationMs,
            tags = tags.distinct(),
            createdAtEpochMs = System.currentTimeMillis()
        )
        val current = loadIndex()
        saveIndex(listOf(item) + current)
        return item
    }

    fun overwriteBuffer(item: SampleItem, newBuffer: SampleBuffer): SampleItem {
        val file = resolveFile(item.fileName)
        WavCodec.writeWavAtomic(file, newBuffer)
        val updated = item.copy(
            sampleRate = newBuffer.sampleRate,
            channels = 2,
            frameCount = newBuffer.frameCount,
            durationMs = newBuffer.durationMs,
            trimStartFrac = 0f,
            trimEndFrac = 1f
        )
        updateItemMetadata(updated)
        return updated
    }

    fun updateItemMetadata(updated: SampleItem) {
        val list = loadIndex().map { if (it.id == updated.id) updated else it }
        saveIndex(list)
    }

    fun deleteSample(item: SampleItem): List<SampleItem> {
        if (item.isFactory) return loadIndex()
        runCatching { resolveFile(item.fileName).delete() }
        val next = loadIndex().filterNot { it.id == item.id }
        saveIndex(next)
        return next
    }
}
