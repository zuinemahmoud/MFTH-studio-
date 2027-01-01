package com.example.pulseforge.files

import android.content.Context
import com.example.pulseforge.model.ArrangerState
import com.example.pulseforge.model.PROJECT_SCHEMA_VERSION
import com.example.pulseforge.model.PulseForgeProject
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
private data class SessionJournal(
    val cleanExit: Boolean = true,
    val lastSavedEpochMs: Long = 0L,
    val schemaVersion: Int = PROJECT_SCHEMA_VERSION
)

data class ProjectLoadResult(
    val project: PulseForgeProject,
    val recoveredFromCrash: Boolean = false,
    val recoveryReason: String? = null
)

/**
 * Atomic, versioned JSON persistence for Drums Forge projects with backup rotation
 * and crash-recovery detection.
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

    private val backupFile: File
        get() = File(projectsDir, "current_project.json.bak")

    private val tempFile: File
        get() = File(projectsDir, "current_project.json.tmp")

    private val journalFile: File
        get() = File(projectsDir, "session_journal.json")

    fun encodeToJson(project: PulseForgeProject): String =
        json.encodeToString(PulseForgeProject.serializer(), project)

    fun decodeFromJson(raw: String): PulseForgeProject {
        val decoded = json.decodeFromString(PulseForgeProject.serializer(), raw)
        return migrateIfNeeded(decoded)
    }

    fun save(project: PulseForgeProject, cleanExit: Boolean = false): Result<File> = runCatching {
        if (!projectsDir.exists()) {
            projectsDir.mkdirs()
        }
        val payload = encodeToJson(project.copy(schemaVersion = PROJECT_SCHEMA_VERSION))
        tempFile.writeText(payload, Charsets.UTF_8)
        // Rotate last known-good primary file to .bak before replacing
        if (currentFile.exists() && currentFile.length() > 16L) {
            runCatching {
                currentFile.copyTo(backupFile, overwrite = true)
            }
        }
        if (!tempFile.renameTo(currentFile)) {
            currentFile.writeText(payload, Charsets.UTF_8)
            tempFile.delete()
        }
        writeJournal(cleanExit = cleanExit, savedEpochMs = System.currentTimeMillis())
        currentFile
    }

    fun markSessionActive() {
        runCatching {
            if (!projectsDir.exists()) projectsDir.mkdirs()
            writeJournal(cleanExit = false, savedEpochMs = System.currentTimeMillis())
        }
    }

    fun markCleanShutdown() {
        runCatching {
            if (!projectsDir.exists()) projectsDir.mkdirs()
            writeJournal(cleanExit = true, savedEpochMs = System.currentTimeMillis())
        }
    }

    fun loadOrDefault(): PulseForgeProject = loadWithRecovery().project

    fun loadWithRecovery(): ProjectLoadResult {
        val previousJournal = readJournal()
        val hadUncleanExit = previousJournal != null && !previousJournal.cleanExit

        // 1. Try primary file
        val primary = tryLoadValid(currentFile)
        if (primary != null) {
            return if (hadUncleanExit) {
                ProjectLoadResult(
                    project = primary,
                    recoveredFromCrash = true,
                    recoveryReason = "Session restaurée automatiquement après une fermeture inattendue."
                )
            } else {
                ProjectLoadResult(project = primary)
            }
        }

        // 2. Fallback to backup file if primary was missing or corrupted
        val backup = tryLoadValid(backupFile)
        if (backup != null) {
            save(backup, cleanExit = false)
            return ProjectLoadResult(
                project = backup,
                recoveredFromCrash = true,
                recoveryReason = "Fichier principal illisible — dernière sauvegarde de secours restaurée."
            )
        }

        // 3. Fallback to leftover temp file (crash during write before rename)
        val tmp = tryLoadValid(tempFile)
        if (tmp != null) {
            save(tmp, cleanExit = false)
            return ProjectLoadResult(
                project = tmp,
                recoveredFromCrash = true,
                recoveryReason = "Sauvegarde temporaire récupérée après une interruption d'écriture."
            )
        }

        return ProjectLoadResult(project = PulseForgeProject.createDefault())
    }

    private fun tryLoadValid(file: File): PulseForgeProject? {
        if (!file.exists() || file.length() <= 2L) return null
        return runCatching {
            val raw = file.readText(Charsets.UTF_8)
            val parsed = decodeFromJson(raw)
            if (parsed.channels.isEmpty() || parsed.patterns.isEmpty()) null else parsed
        }.getOrNull()
    }

    private fun writeJournal(cleanExit: Boolean, savedEpochMs: Long) {
        val payload = json.encodeToString(
            SessionJournal.serializer(),
            SessionJournal(
                cleanExit = cleanExit,
                lastSavedEpochMs = savedEpochMs,
                schemaVersion = PROJECT_SCHEMA_VERSION
            )
        )
        journalFile.writeText(payload, Charsets.UTF_8)
    }

    private fun readJournal(): SessionJournal? {
        if (!journalFile.exists()) return null
        return runCatching {
            json.decodeFromString(SessionJournal.serializer(), journalFile.readText(Charsets.UTF_8))
        }.getOrNull()
    }

    internal fun migrateIfNeeded(project: PulseForgeProject): PulseForgeProject {
        var migrated = project
        if (migrated.schemaVersion < 2) {
            // v1 -> v2: non-destructively derive Arranger state from existing channels/songArrangement
            val arr = if (migrated.arrangement.tracks.isEmpty() && migrated.arrangement.clips.isEmpty()) {
                ArrangerState.fromProject(migrated)
            } else {
                migrated.arrangement
            }
            migrated = migrated.copy(
                schemaVersion = 2,
                arrangement = arr
            )
        }
        if (migrated.schemaVersion < PROJECT_SCHEMA_VERSION) {
            migrated = migrated.copy(schemaVersion = PROJECT_SCHEMA_VERSION)
        }
        return migrated
    }
}
