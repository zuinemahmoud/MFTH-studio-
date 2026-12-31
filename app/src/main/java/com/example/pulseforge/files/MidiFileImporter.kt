package com.example.pulseforge.files

import android.content.Context
import android.net.Uri
import com.example.pulseforge.model.NoteEvent
import com.example.pulseforge.model.PulseForgeProject
import kotlin.math.roundToLong

data class MidiImportResult(
    val notes: List<NoteEvent>,
    val detectedBpm: Float?,
    val trackName: String?,
    val totalRawNotes: Int
)

/**
 * Pure Kotlin Standard MIDI File (SMF Format 0 & Format 1) importer.
 * Zero storage permissions required when fed via SAF OpenDocument Uri.
 */
object MidiFileImporter {

    private data class ActiveNote(
        val startTick: Long,
        val velocity: Int
    )

    fun importFromUri(
        context: Context,
        uri: Uri,
        loopTicks: Long
    ): Result<MidiImportResult> = runCatching {
        val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
            val maxBytes = 2 * 1024 * 1024
            val raw = input.readBytes()
            require(raw.size <= maxBytes) { "Fichier MIDI trop volumineux (> 2 Mo)." }
            raw
        } ?: error("Impossible de lire le fichier MIDI sélectionné.")
        parseMidiBytes(bytes, loopTicks).getOrThrow()
    }

    fun parseMidiBytes(
        bytes: ByteArray,
        loopTicks: Long
    ): Result<MidiImportResult> = runCatching {
        require(bytes.size >= 14) { "Fichier MIDI invalide ou tronqué." }
        require(
            bytes[0] == 'M'.code.toByte() &&
                bytes[1] == 'T'.code.toByte() &&
                bytes[2] == 'h'.code.toByte() &&
                bytes[3] == 'd'.code.toByte()
        ) { "En-tête MThd introuvable : ce fichier n'est pas un MIDI standard (.mid)." }

        var cursor = 4
        val headerLen = readInt32BE(bytes, cursor).coerceAtLeast(6)
        cursor += 4
        require(cursor + headerLen <= bytes.size) { "En-tête MIDI incomplet." }

        val numTracks = readUInt16BE(bytes, cursor + 2).coerceIn(1, 128)
        val division = readUInt16BE(bytes, cursor + 4)
        val ppq = if ((division and 0x8000) == 0) division.coerceIn(24, 9600) else 96
        cursor += headerLen

        val targetPpq = PulseForgeProject.TICKS_PER_QUARTER.toDouble()
        val tickScale = targetPpq / ppq.toDouble()

        var detectedBpm: Float? = null
        var firstTrackName: String? = null
        val melodicNotes = mutableListOf<NoteEvent>()
        val drumNotes = mutableListOf<NoteEvent>()

        for (trackIdx in 0 until numTracks) {
            if (cursor + 8 > bytes.size) break
            // Scan forward if padding exists before MTrk
            while (cursor + 8 <= bytes.size && !(bytes[cursor] == 'M'.code.toByte() &&
                    bytes[cursor + 1] == 'T'.code.toByte() &&
                    bytes[cursor + 2] == 'r'.code.toByte() &&
                    bytes[cursor + 3] == 'k'.code.toByte())
            ) {
                cursor++
            }
            if (cursor + 8 > bytes.size) break
            cursor += 4
            val trackLen = readInt32BE(bytes, cursor).coerceAtLeast(0)
            cursor += 4
            val trackEnd = (cursor + trackLen).coerceAtMost(bytes.size)

            var absTick = 0L
            var runningStatus = 0
            val activeMap = mutableMapOf<Int, MutableList<ActiveNote>>() // key = (ch shl 8) or pitch

            while (cursor < trackEnd) {
                val (delta, nextPos) = readVlq(bytes, cursor, trackEnd)
                cursor = nextPos
                absTick += delta
                if (cursor >= trackEnd) break

                val peek = bytes[cursor].toInt() and 0xFF
                val status: Int
                if (peek >= 0x80) {
                    status = peek
                    cursor++
                    if (status < 0xF0) runningStatus = status
                } else {
                    if (runningStatus == 0) break
                    status = runningStatus
                }

                when {
                    status == 0xFF -> {
                        if (cursor >= trackEnd) break
                        val metaType = bytes[cursor++].toInt() and 0xFF
                        val (lenLong, afterLen) = readVlq(bytes, cursor, trackEnd)
                        val len = lenLong.coerceIn(0L, (trackEnd - afterLen).toLong()).toInt()
                        cursor = afterLen
                        val payloadEnd = (cursor + len).coerceAtMost(trackEnd)
                        if (metaType == 0x51 && len >= 3 && cursor + 3 <= payloadEnd && detectedBpm == null) {
                            val usPerQ = ((bytes[cursor].toInt() and 0xFF) shl 16) or
                                ((bytes[cursor + 1].toInt() and 0xFF) shl 8) or
                                (bytes[cursor + 2].toInt() and 0xFF)
                            if (usPerQ > 0) {
                                detectedBpm = (60_000_000.0 / usPerQ.toDouble()).toFloat().coerceIn(40f, 240f)
                            }
                        } else if (metaType == 0x03 && len > 0 && firstTrackName == null) {
                            val name = String(bytes, cursor, payloadEnd - cursor, Charsets.UTF_8).trim()
                            if (name.isNotBlank()) firstTrackName = name
                        }
                        cursor = payloadEnd
                        if (metaType == 0x2F) break
                    }

                    status == 0xF0 || status == 0xF7 -> {
                        val (lenLong, afterLen) = readVlq(bytes, cursor, trackEnd)
                        val len = lenLong.coerceIn(0L, (trackEnd - afterLen).toLong()).toInt()
                        cursor = (afterLen + len).coerceAtMost(trackEnd)
                    }

                    status in 0x80..0xEF -> {
                        val cmd = status and 0xF0
                        val ch = status and 0x0F
                        val dataLen = if (cmd == 0xC0 || cmd == 0xD0) 1 else 2
                        if (cursor + dataLen > trackEnd) break
                        val d1 = bytes[cursor++].toInt() and 0x7F
                        val d2 = if (dataLen == 2) (bytes[cursor++].toInt() and 0x7F) else 0

                        when {
                            cmd == 0x90 && d2 > 0 -> {
                                val key = (ch shl 8) or d1
                                activeMap.getOrPut(key) { mutableListOf() }.add(ActiveNote(absTick, d2))
                            }
                            cmd == 0x80 || (cmd == 0x90 && d2 == 0) -> {
                                val key = (ch shl 8) or d1
                                val list = activeMap[key]
                                val start = if (!list.isNullOrEmpty()) list.removeAt(0) else null
                                if (start != null) {
                                    val scaledStart = (start.startTick * tickScale).roundToLong().coerceAtLeast(0L)
                                    val scaledDur = ((absTick - start.startTick) * tickScale)
                                        .roundToLong()
                                        .coerceIn(24L, loopTicks.coerceAtLeast(96L))
                                    val targetList = if (ch == 9) drumNotes else melodicNotes
                                    targetList += NoteEvent(
                                        midiNote = d1.coerceIn(24, 96),
                                        startTick = scaledStart,
                                        durationTicks = scaledDur,
                                        velocity = start.velocity.coerceIn(16, 127)
                                    )
                                }
                            }
                        }
                    }

                    else -> break
                }
            }

            // Close any dangling NoteOn events at track end
            for ((key, list) in activeMap) {
                val ch = (key ushr 8) and 0x0F
                val pitch = key and 0x7F
                val targetList = if (ch == 9) drumNotes else melodicNotes
                for (start in list) {
                    val scaledStart = (start.startTick * tickScale).roundToLong().coerceAtLeast(0L)
                    val scaledDur = ((absTick - start.startTick).coerceAtLeast(24L) * tickScale)
                        .roundToLong()
                        .coerceIn(24L, loopTicks.coerceAtLeast(96L))
                    targetList += NoteEvent(
                        midiNote = pitch.coerceIn(24, 96),
                        startTick = scaledStart,
                        durationTicks = scaledDur,
                        velocity = start.velocity.coerceIn(16, 127)
                    )
                }
            }

            cursor = trackEnd
        }

        val chosenRaw = if (melodicNotes.isNotEmpty()) melodicNotes else drumNotes
        require(chosenRaw.isNotEmpty()) { "Aucune note MIDI détectée dans ce fichier." }

        val safeLoop = loopTicks.coerceAtLeast(96L)
        val normalized = chosenRaw
            .map { n ->
                val wrappedStart = (n.startTick % safeLoop).coerceIn(0L, (safeLoop - 24L).coerceAtLeast(0L))
                val snappedStart = ((wrappedStart / 12.0).roundToLong() * 12L)
                    .coerceIn(0L, (safeLoop - 24L).coerceAtLeast(0L))
                val clampedDur = n.durationTicks.coerceIn(24L, (safeLoop - snappedStart).coerceAtLeast(24L))
                n.copy(startTick = snappedStart, durationTicks = clampedDur)
            }
            .distinctBy { it.midiNote to it.startTick }
            .sortedWith(compareBy({ it.startTick }, { it.midiNote }))
            .take(256)

        MidiImportResult(
            notes = normalized,
            detectedBpm = detectedBpm,
            trackName = firstTrackName,
            totalRawNotes = chosenRaw.size
        )
    }

    private fun readInt32BE(b: ByteArray, off: Int): Int =
        ((b[off].toInt() and 0xFF) shl 24) or
            ((b[off + 1].toInt() and 0xFF) shl 16) or
            ((b[off + 2].toInt() and 0xFF) shl 8) or
            (b[off + 3].toInt() and 0xFF)

    private fun readUInt16BE(b: ByteArray, off: Int): Int =
        ((b[off].toInt() and 0xFF) shl 8) or (b[off + 1].toInt() and 0xFF)

    private fun readVlq(b: ByteArray, start: Int, limit: Int): Pair<Long, Int> {
        var pos = start
        var value = 0L
        var count = 0
        while (pos < limit && count < 4) {
            val byteVal = b[pos++].toInt() and 0xFF
            value = (value shl 7) or (byteVal and 0x7F).toLong()
            count++
            if ((byteVal and 0x80) == 0) break
        }
        return value to pos
    }
}
