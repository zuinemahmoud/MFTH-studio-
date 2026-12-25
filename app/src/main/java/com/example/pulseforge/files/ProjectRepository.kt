package com.example.pulseforge.files

import android.content.Context
import com.example.pulseforge.model.PROJECT_SCHEMA_VERSION
import com.example.pulseforge.model.PulseForgeProject
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Atomic JSON persistence for PulseForge projects.
 * Writes to a temporary file first and renames to avoid corrupting saved beats.
 */
class ProjectRepository(
    private val projectsDir: File
) {
    constructor(context: Context) : this(File(context.filesDir, "projects"))

    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val currentFile: File
        get() = File(projectsDir, "current_project.json")

    private val tempFile: File
        get() = File(projectsDir, "current_project.json.tmp")

    fun encodeToJson(project: PulseForgeProject): String =
        json.encodeToString(PulseForgeProject.serializer(), project)

    fun decodeFromJson(raw: String): PulseForgeProject {
        val decoded = json.decodeFromString(PulseForgeProject.serializer(), raw)
        return migrateIfNeeded(decoded)
    }

    fun save(project: PulseForgeProject): Result<File> = runCatching {
        if (!projectsDir.exists()) {
            projectsDir.mkdirs()
        }
        val payload = encodeToJson(project)
        tempFile.writeText(payload, Charsets.UTF_8)
        if (!tempFile.renameTo(currentFile)) {
            currentFile.writeText(payload, Charsets.UTF_8)
            tempFile.delete()
        }
        currentFile
    }

    fun loadOrDefault(): PulseForgeProject {
        val file = currentFile
        if (!file.exists()) {
            return PulseForgeProject.createDefault()
        }
        return runCatching {
            val raw = file.readText(Charsets.UTF_8)
            val parsed = decodeFromJson(raw)
            if (parsed.channels.isEmpty() || parsed.patterns.isEmpty()) {
                PulseForgeProject.createDefault()
            } else {
                parsed
            }
        }.getOrElse {
            PulseForgeProject.createDefault()
        }
    }

    private fun migrateIfNeeded(project: PulseForgeProject): PulseForgeProject {
        return if (project.schemaVersion < PROJECT_SCHEMA_VERSION) {
            project.copy(schemaVersion = PROJECT_SCHEMA_VERSION)
        } else {
            project
        }
    }
}
