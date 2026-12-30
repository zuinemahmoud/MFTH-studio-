package com.example.pulseforge.files

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract

/**
 * Manages the user's persisted zero-permission SAF export directory
 * using Android's built-in DocumentsContract (no extra dependencies or storage permissions).
 */
object ExportFolderManager {
    private const val PREFS_NAME = "pulseforge_export"
    private const val KEY_TREE_URI = "export_tree_uri"
    private const val KEY_DISPLAY_NAME = "export_folder_name"

    data class SavedExportFolder(
        val treeUri: Uri,
        val displayName: String
    )

    fun saveFolder(context: Context, treeUri: Uri): SavedExportFolder {
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        runCatching {
            context.contentResolver.takePersistableUriPermission(treeUri, flags)
        }
        val label = resolveDisplayName(context, treeUri)
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_TREE_URI, treeUri.toString())
            .putString(KEY_DISPLAY_NAME, label)
            .apply()
        return SavedExportFolder(treeUri = treeUri, displayName = label)
    }

    fun loadFolder(context: Context): SavedExportFolder? {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_TREE_URI, null)?.trim().orEmpty()
        if (raw.isEmpty()) return null
        val uri = runCatching { Uri.parse(raw) }.getOrNull() ?: return null
        val label = prefs.getString(KEY_DISPLAY_NAME, null)?.takeIf { it.isNotBlank() }
            ?: resolveDisplayName(context, uri)
        return SavedExportFolder(treeUri = uri, displayName = label)
    }

    fun clearFolder(context: Context) {
        val existing = loadFolder(context)
        if (existing != null) {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            runCatching {
                context.contentResolver.releasePersistableUriPermission(existing.treeUri, flags)
            }
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_TREE_URI)
            .remove(KEY_DISPLAY_NAME)
            .apply()
    }

    fun hasPersistedWritePermission(context: Context, treeUri: Uri): Boolean {
        val target = treeUri.toString()
        return context.contentResolver.persistedUriPermissions.any { perm ->
            perm.uri.toString() == target && perm.isWritePermission
        }
    }

    fun resolveDisplayName(context: Context, treeUri: Uri): String {
        val docId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
        val lastSegment = docId?.substringAfter(':')?.substringAfterLast('/')
            ?: treeUri.lastPathSegment?.substringAfter(':')?.substringAfterLast('/')
        return lastSegment?.takeIf { it.isNotBlank() } ?: "Dossier sélectionné"
    }

    fun writeFileToFolder(
        context: Context,
        treeUri: Uri,
        fileName: String,
        mimeType: String,
        bytes: ByteArray
    ): Result<Uri> = runCatching {
        val resolver = context.contentResolver
        val treeDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, treeDocId)
        val createdUri = DocumentsContract.createDocument(
            resolver,
            parentDocUri,
            mimeType,
            fileName
        ) ?: error("Impossible de créer $fileName dans le dossier sélectionné.")
        try {
            resolver.openOutputStream(createdUri)?.use { out ->
                out.write(bytes)
                out.flush()
            } ?: error("Flux d'écriture indisponible pour $fileName.")
        } catch (err: Throwable) {
            runCatching { DocumentsContract.deleteDocument(resolver, createdUri) }
            throw err
        }
        createdUri
    }
}
