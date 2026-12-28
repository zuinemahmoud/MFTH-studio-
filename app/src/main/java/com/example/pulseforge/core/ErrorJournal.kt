package com.example.pulseforge.core

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentLinkedDeque

enum class JournalSeverity(val label: String) {
    INFO("INFO"),
    WARN("WARN"),
    ERROR("ERR"),
    CRASH("CRASH")
}

data class JournalEntry(
    val timestampMs: Long,
    val severity: JournalSeverity,
    val tag: String,
    val message: String
)

/**
 * Lightweight thread-safe ring-buffer error & event journal for MFTH Studio / PulseForge.
 * Never logs raw secrets or API keys (automatically redacts Bearer tokens).
 */
object ErrorJournal {
    private const val MAX_ENTRIES = 120
    private val entries = ConcurrentLinkedDeque<JournalEntry>()
    @Volatile
    private var handlerInstalled = false

    fun installUncaughtHandler() {
        if (handlerInstalled) return
        synchronized(this) {
            if (handlerInstalled) return
            val previous = Thread.getDefaultUncaughtExceptionHandler()
            Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
                logError(
                    tag = "Uncaught:${thread.name}",
                    message = throwable.message ?: throwable::class.java.simpleName,
                    severity = JournalSeverity.CRASH
                )
                previous?.uncaughtException(thread, throwable)
            }
            handlerInstalled = true
        }
    }

    fun logInfo(tag: String, message: String) {
        append(JournalSeverity.INFO, tag, message)
    }

    fun logWarn(tag: String, message: String) {
        append(JournalSeverity.WARN, tag, message)
    }

    fun logError(
        tag: String,
        message: String,
        throwable: Throwable? = null,
        severity: JournalSeverity = JournalSeverity.ERROR
    ) {
        val detail = buildString {
            append(message)
            throwable?.let { t ->
                val msg = t.message?.take(160)
                append(" [").append(t::class.java.simpleName)
                if (!msg.isNullOrBlank()) append(": ").append(msg)
                append(']')
            }
        }
        append(severity, tag, detail)
    }

    private fun append(severity: JournalSeverity, tag: String, rawMessage: String) {
        val sanitized = sanitizeMessage(rawMessage).take(280)
        entries.addLast(
            JournalEntry(
                timestampMs = System.currentTimeMillis(),
                severity = severity,
                tag = tag.take(32),
                message = sanitized
            )
        )
        while (entries.size > MAX_ENTRIES) {
            entries.pollFirst()
        }
    }

    fun snapshot(): List<JournalEntry> = entries.toList()

    fun clear() {
        entries.clear()
    }

    fun exportReport(appVersion: String = "1.0"): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
        val snap = snapshot()
        return buildString {
            appendLine("=== MFTH Studio · PulseForge Journal v$appVersion ===")
            appendLine("Entrées (${snap.size}) :")
            if (snap.isEmpty()) {
                appendLine("(aucune anomalie enregistrée)")
            } else {
                snap.forEach { e ->
                    appendLine("[${fmt.format(Date(e.timestampMs))}] ${e.severity.label}/${e.tag}: ${e.message}")
                }
            }
        }
    }

    private fun sanitizeMessage(raw: String): String {
        return raw
            .replace(Regex("Bearer\\s+[A-Za-z0-9._\\-]{8,}", RegexOption.IGNORE_CASE), "Bearer ***")
            .replace(Regex("sk-[A-Za-z0-9_\\-]{10,}"), "sk-***")
            .replace(Regex("gsk_[A-Za-z0-9_\\-]{10,}"), "gsk_***")
    }
}
