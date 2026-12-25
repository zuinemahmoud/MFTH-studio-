package com.example.pulseforge.mastering

import com.example.pulseforge.model.PulseForgeProject
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets
import java.util.Locale
import kotlin.math.abs

/**
 * Pure Kotlin M5 Tags, ISO Identifier Validators, Metadata Cleaner & AI/Local Tag Suggester.
 * Supports reading/writing WAV INFO/BWF chunks, ID3v2.3 (MP3), FLAC Vorbis Comments, and MP4/M4A ilst reading.
 * NEVER invents an ISRC/ISWC/UPC.
 */
object MasteringTagsAndIds {

    private val ISRC_REGEX = Regex("^[A-Z]{2}[A-Z0-9]{3}\\d{7}$")
    private val UUID_REGEX = Regex("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$")
    private val URL_REGEX = Regex("https?://\\S+|www\\.\\S+", RegexOption.IGNORE_CASE)
    private val EMAIL_REGEX = Regex("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}")
    private val PHONE_REGEX = Regex("(\\+?\\d[\\d\\s.-]{7,}\\d)")
    private val PROMO_REGEX = Regex("\\b(free download|télécharg\\w* gratuitement|ripped by|uploaded by|promo only|visit \\S+|subscribe|abonnez-vous)\\b", RegexOption.IGNORE_CASE)

    private val MOJIBAKE_MAP = listOf(
        "Ã©" to "é", "Ã¨" to "è", "Ãª" to "ê", "Ã«" to "ë",
        "Ã " to "à", "Ã¢" to "â", "Ã´" to "ô", "Ã¹" to "ù",
        "Ã»" to "û", "Ã§" to "ç", "Ã®" to "î", "Ã¯" to "ï",
        "Ã‰" to "É", "Ã€" to "À", "â€™" to "’", "â€œ" to "“",
        "â€\u009d" to "”", "â€“" to "–", "â€”" to "—"
    )

    // ---- ISO Identifier Validators ----

    fun validateIdentifiers(tags: AudioTags): IdentifierValidationResult {
        val isrcNorm = tags.isrc.trim().uppercase(Locale.US).replace("-", "").replace(" ", "")
        val (isrcOk, isrcMsg) = when {
            isrcNorm.isEmpty() -> true to "Vide (optionnel — jamais inventé)"
            ISRC_REGEX.matches(isrcNorm) -> true to "ISRC ISO 3901 valide ($isrcNorm)"
            else -> false to "Format attendu : CC-XXX-YY-NNNNN (12 car.)"
        }

        val (iswcOk, iswcMsg) = validateIswc(tags.iswc)
        val (upcOk, upcMsg) = validateUpcEan(tags.upcEan)
        val mbOk = tags.musicBrainzId.isBlank() || UUID_REGEX.matches(tags.musicBrainzId.trim())
        val acOk = tags.acoustId.isBlank() || UUID_REGEX.matches(tags.acoustId.trim())
        return IdentifierValidationResult(isrcOk, isrcMsg, iswcOk, iswcMsg, upcOk, upcMsg, mbOk, acOk)
    }

    fun validateIswc(raw: String): Pair<Boolean, String> {
        val clean = raw.trim().uppercase(Locale.US).replace("-", "").replace(".", "").replace(" ", "")
        if (clean.isEmpty()) return true to "Vide (optionnel)"
        if (!clean.startsWith("T") || clean.length != 11 || !clean.substring(1).all { it.isDigit() }) {
            return false to "Format attendu : T-XXXXXXXXX-C"
        }
        val digits = clean.substring(1, 10)
        val check = clean[10] - '0'
        var sum = 1 // 'T' contribution in ISO 15707
        for (i in digits.indices) {
            sum += (digits[i] - '0') * (i + 1)
        }
        val expected = (10 - (sum % 10)) % 10
        return if (check == expected) {
            true to "ISWC valide (clé $expected OK)"
        } else {
            false to "Clé ISWC invalide (attendu $expected)"
        }
    }

    fun validateUpcEan(raw: String): Pair<Boolean, String> {
        val clean = raw.trim().replace("-", "").replace(" ", "")
        if (clean.isEmpty()) return true to "Vide (optionnel)"
        if (clean.length !in listOf(12, 13) || !clean.all { it.isDigit() }) {
            return false to "Attendu : UPC-A (12 chiffres) ou EAN-13 (13 chiffres)"
        }
        val body = clean.dropLast(1)
        val check = clean.last() - '0'
        var sum = 0
        // GS1 modulo 10 weighted from rightmost body digit with 3, 1, 3, 1...
        val rev = body.reversed()
        for (i in rev.indices) {
            val weight = if (i % 2 == 0) 3 else 1
            sum += (rev[i] - '0') * weight
        }
        val expected = (10 - (sum % 10)) % 10
        return if (check == expected) {
            true to "${if (clean.length == 12) "UPC-A" else "EAN-13"} valide (clé GS1 $expected OK)"
        } else {
            false to "Clé GS1 invalide (attendu $expected)"
        }
    }

    // ---- Tag Cleaning with Before/After Diff (Preserves Rights by Default) ----

    fun previewCleanup(tags: AudioTags, preserveRights: Boolean = true): TagCleanupPreview {
        val diffs = mutableListOf<TagCleanupDiffItem>()

        fun cleanField(label: String, value: String, allowAggressive: Boolean = true): Pair<String, Boolean> {
            if (value.isBlank()) return value to false
            var s = value
            val reasons = mutableListOf<String>()
            for ((bad, good) in MOJIBAKE_MAP) {
                if (s.contains(bad)) {
                    s = s.replace(bad, good)
                    if ("Encodage réparé" !in reasons) reasons += "Encodage réparé"
                }
            }
            val strippedCtrl = s.filter { it == '\n' || it == '\t' || it.code >= 32 }
            if (strippedCtrl != s) { s = strippedCtrl; reasons += "Caractères de contrôle" }
            if (allowAggressive) {
                if (URL_REGEX.containsMatchIn(s)) { s = URL_REGEX.replace(s, ""); reasons += "URL retirée" }
                if (EMAIL_REGEX.containsMatchIn(s)) { s = EMAIL_REGEX.replace(s, ""); reasons += "E-mail personnel retiré" }
                if (PHONE_REGEX.containsMatchIn(s)) { s = PHONE_REGEX.replace(s, ""); reasons += "Téléphone retiré" }
                if (PROMO_REGEX.containsMatchIn(s)) { s = PROMO_REGEX.replace(s, ""); reasons += "Publicité retirée" }
            }
            s = s.replace(Regex(" {2,}"), " ").trim()
            if (s != value) {
                diffs += TagCleanupDiffItem(label, value.take(80), s.take(80), reasons.joinToString(", ").ifBlank { "Espaces" })
                return s to true
            }
            return value to false
        }

        val dupCovers = (tags.coverCount - 1).coerceAtLeast(0)
        val cleaned = tags.copy(
            title = cleanField("Titre", tags.title).first,
            artist = cleanField("Artiste", tags.artist).first,
            album = cleanField("Album", tags.album).first,
            credits = if (preserveRights) tags.credits else cleanField("Crédits", tags.credits).first,
            lyrics = cleanField("Paroles", tags.lyrics, allowAggressive = false).first,
            genre = cleanField("Genre", tags.genre).first,
            mood = cleanField("Ambiance", tags.mood).first,
            comment = cleanField("Commentaire", tags.comment).first,
            copyright = if (preserveRights) tags.copyright else cleanField("Droits", tags.copyright).first,
            isrc = if (preserveRights) tags.isrc else tags.isrc.trim().uppercase(Locale.US),
            iswc = if (preserveRights) tags.iswc else tags.iswc.trim().uppercase(Locale.US),
            upcEan = if (preserveRights) tags.upcEan else tags.upcEan.trim(),
            coverCount = if (tags.coverCount > 1) 1 else tags.coverCount
        )
        if (dupCovers > 0) {
            diffs += TagCleanupDiffItem("Pochettes", "${tags.coverCount} images", "1 image", "$dupCovers doublon(s) supprimé(s)")
        }
        return TagCleanupPreview(cleaned, diffs, dupCovers)
    }

    // ---- Local / AI Metadata Suggestion ----

    fun suggestMetadataLocally(analysis: MasteringAnalysis?, project: PulseForgeProject?): TagSuggestion {
        val bpm = analysis?.music?.estimatedBpm?.takeIf { it > 0 } ?: project?.bpm?.toDouble() ?: 120.0
        val noteNames = arrayOf("Do", "Do#", "Ré", "Ré#", "Mi", "Fa", "Fa#", "Sol", "Sol#", "La", "La#", "Si")
        val key = analysis?.music?.estimatedKey?.takeIf { it != "Indéterminée" }
            ?: project?.key?.let { "${noteNames[(it.rootMidi % 12 + 12) % 12]} ${it.scale}" }
            ?: "Mineur"
        val energy = analysis?.loudness?.integratedLufs ?: -16.0
        val subHeavy = (analysis?.spectrum?.subDb ?: -30.0) > (analysis?.spectrum?.midDb ?: -25.0) + 2.0

        val genre = when {
            bpm >= 135 && subHeavy -> "Trap / Bass"
            bpm in 124.0..134.0 && energy > -15.0 -> "Club / Electro"
            bpm in 90.0..112.0 && subHeavy -> "Raï / Afro / Urbain"
            bpm in 110.0..124.0 -> "House / Pop"
            bpm < 90 -> "Lo-Fi / Ambient"
            else -> "Électronique"
        }
        val mood = when {
            energy > -12.5 -> "Énergique / Puissant"
            energy > -16.5 -> "Dynamique / Moderne"
            else -> "Intimiste / Posé"
        }
        val title = project?.name?.takeIf { it.isNotBlank() } ?: analysis?.sourceName?.substringBeforeLast('.') ?: "Nouveau Master"
        val keywords = "$genre, ${bpm.toInt()} BPM, $key, ${if (subHeavy) "sub-bass" else "équilibré"}, mastering"
        return TagSuggestion(title, genre, mood, keywords, "Analyse locale")
    }

    // ---- Pure Kotlin Binary Tag Readers ----

    fun readTagsFromBytes(bytes: ByteArray, fileName: String = ""): AudioTags {
        if (bytes.size >= 12) {
            val magic4 = String(bytes, 0, 4, StandardCharsets.US_ASCII)
            if (magic4 == "RIFF" && String(bytes, 8, 4, StandardCharsets.US_ASCII) == "WAVE") {
                return readWavInfoTags(bytes)
            }
            if (magic4 == "fLaC") {
                return readFlacVorbisTags(bytes)
            }
            if (magic4.startsWith("ID3")) {
                return readId3v2Tags(bytes)
            }
            if (String(bytes, 4, 4, StandardCharsets.US_ASCII) == "ftyp") {
                return readMp4IlstTags(bytes)
            }
        }
        return AudioTags(title = fileName.substringBeforeLast('.'), formatDetected = "Inconnu")
    }

    private fun readWavInfoTags(bytes: ByteArray): AudioTags {
        var title = ""; var artist = ""; var album = ""; var genre = ""; var year = ""; var comment = ""; var copyright = ""; var isrc = ""
        val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        var pos = 12
        while (pos + 8 <= bytes.size) {
            val id = String(bytes, pos, 4, StandardCharsets.US_ASCII)
            val size = bb.getInt(pos + 4).coerceAtLeast(0)
            val dataStart = pos + 8
            if (dataStart + size > bytes.size) break
            if (id == "LIST" && size >= 4 && String(bytes, dataStart, 4, StandardCharsets.US_ASCII) == "INFO") {
                var sub = dataStart + 4
                val end = dataStart + size
                while (sub + 8 <= end) {
                    val subId = String(bytes, sub, 4, StandardCharsets.US_ASCII)
                    val subSize = bb.getInt(sub + 4).coerceAtLeast(0)
                    val valStart = sub + 8
                    if (valStart + subSize > end) break
                    val text = String(bytes, valStart, subSize, StandardCharsets.UTF_8).trimEnd('\u0000').trim()
                    when (subId) {
                        "INAM" -> title = text
                        "IART" -> artist = text
                        "IPRD" -> album = text
                        "IGNR" -> genre = text
                        "ICRD" -> year = text
                        "ICMT" -> comment = text
                        "ICOP" -> copyright = text
                        "ISRC" -> isrc = text
                    }
                    sub = valStart + subSize + (subSize and 1)
                }
            }
            pos = dataStart + size + (size and 1)
        }
        return AudioTags(title = title, artist = artist, album = album, genre = genre, year = year, comment = comment, copyright = copyright, isrc = isrc, formatDetected = "WAV INFO/BWF")
    }

    /** Embeds or replaces a RIFF LIST/INFO chunk at the end of a WAV file (pure Kotlin). */
    fun writeWavInfoTags(wavBytes: ByteArray, tags: AudioTags): ByteArray {
        if (wavBytes.size < 12 || String(wavBytes, 0, 4, StandardCharsets.US_ASCII) != "RIFF") return wavBytes
        // Strip existing LIST/INFO chunks first to stay idempotent
        val bb = ByteBuffer.wrap(wavBytes).order(ByteOrder.LITTLE_ENDIAN)
        val out = ByteArrayOutputStream()
        out.write(wavBytes, 0, 12)
        var pos = 12
        while (pos + 8 <= wavBytes.size) {
            val id = String(wavBytes, pos, 4, StandardCharsets.US_ASCII)
            val size = bb.getInt(pos + 4).coerceAtLeast(0)
            val end = (pos + 8 + size + (size and 1)).coerceAtMost(wavBytes.size)
            val isInfoList = id == "LIST" && size >= 4 && pos + 12 <= wavBytes.size &&
                String(wavBytes, pos + 8, 4, StandardCharsets.US_ASCII) == "INFO"
            if (!isInfoList) {
                out.write(wavBytes, pos, end - pos)
            }
            pos = end
        }
        val infoPairs = listOfNotNull(
            "INAM" to tags.title, "IART" to tags.artist, "IPRD" to tags.album,
            "IGNR" to tags.genre, "ICRD" to tags.year, "ICMT" to tags.comment,
            "ICOP" to tags.copyright, "ISRC" to tags.isrc
        ).filter { it.second.isNotBlank() }

        if (infoPairs.isNotEmpty()) {
            val infoBody = ByteArrayOutputStream()
            infoBody.write("INFO".toByteArray(StandardCharsets.US_ASCII))
            for ((k, v) in infoPairs) {
                val raw = (v.trim() + "\u0000").toByteArray(StandardCharsets.UTF_8)
                infoBody.write(k.toByteArray(StandardCharsets.US_ASCII))
                infoBody.write(intLe(raw.size))
                infoBody.write(raw)
                if ((raw.size and 1) == 1) infoBody.write(0)
            }
            val listData = infoBody.toByteArray()
            out.write("LIST".toByteArray(StandardCharsets.US_ASCII))
            out.write(intLe(listData.size))
            out.write(listData)
            if ((listData.size and 1) == 1) out.write(0)
        }

        val result = out.toByteArray()
        val riffSize = intLe(result.size - 8)
        System.arraycopy(riffSize, 0, result, 4, 4)
        return result
    }

    private fun readFlacVorbisTags(bytes: ByteArray): AudioTags {
        val map = mutableMapOf<String, String>()
        var covers = 0
        var pos = 4
        while (pos + 4 <= bytes.size) {
            val header = bytes[pos].toInt() and 0xFF
            val isLast = (header and 0x80) != 0
            val type = header and 0x7F
            val len = ((bytes[pos + 1].toInt() and 0xFF) shl 16) or
                ((bytes[pos + 2].toInt() and 0xFF) shl 8) or
                (bytes[pos + 3].toInt() and 0xFF)
            pos += 4
            if (pos + len > bytes.size) break
            if (type == 4 && len >= 8) {
                val bb = ByteBuffer.wrap(bytes, pos, len).order(ByteOrder.LITTLE_ENDIAN)
                val vendorLen = bb.int.coerceAtLeast(0)
                if (4 + vendorLen + 4 <= len) {
                    bb.position(4 + vendorLen)
                    val count = bb.int.coerceIn(0, 512)
                    repeat(count) {
                        if (bb.remaining() < 4) return@repeat
                        val sLen = bb.int.coerceIn(0, bb.remaining())
                        val strBytes = ByteArray(sLen)
                        bb.get(strBytes)
                        val kv = String(strBytes, StandardCharsets.UTF_8)
                        val eq = kv.indexOf('=')
                        if (eq > 0) map[kv.substring(0, eq).uppercase(Locale.US)] = kv.substring(eq + 1)
                    }
                }
            } else if (type == 6) {
                covers++
            }
            pos += len
            if (isLast) break
        }
        return AudioTags(
            title = map["TITLE"].orEmpty(), artist = map["ARTIST"].orEmpty(), album = map["ALBUM"].orEmpty(),
            credits = map["COMPOSER"].orEmpty(), lyrics = map["LYRICS"].orEmpty(), bpm = map["BPM"].orEmpty(),
            musicalKey = map["INITIALKEY"].orEmpty(), genre = map["GENRE"].orEmpty(), mood = map["MOOD"].orEmpty(),
            year = map["DATE"].orEmpty(), trackNumber = map["TRACKNUMBER"].orEmpty(), copyright = map["COPYRIGHT"].orEmpty(),
            comment = map["COMMENT"].orEmpty(), isrc = map["ISRC"].orEmpty(),
            musicBrainzId = map["MUSICBRAINZ_TRACKID"].orEmpty(), coverCount = covers, formatDetected = "FLAC Vorbis"
        )
    }

    private fun readId3v2Tags(bytes: ByteArray): AudioTags {
        if (bytes.size < 10) return AudioTags(formatDetected = "ID3v2")
        val ver = bytes[3].toInt() and 0xFF
        val tagSize = syncSafeInt(bytes, 6).coerceAtMost(bytes.size - 10)
        val map = mutableMapOf<String, String>()
        var covers = 0
        var pos = 10
        val end = 10 + tagSize
        while (pos + 10 <= end) {
            val id = String(bytes, pos, 4, StandardCharsets.US_ASCII)
            if (id.all { it == '\u0000' }) break
            val fSize = if (ver == 4) syncSafeInt(bytes, pos + 4) else ByteBuffer.wrap(bytes, pos + 4, 4).order(ByteOrder.BIG_ENDIAN).int
            pos += 10
            if (fSize <= 0 || pos + fSize > end) break
            if (id == "APIC") {
                covers++
            } else if (id.startsWith("T") && fSize > 1) {
                val enc = bytes[pos].toInt() and 0xFF
                val charset = when (enc) {
                    1 -> StandardCharsets.UTF_16
                    2 -> StandardCharsets.UTF_16BE
                    3 -> StandardCharsets.UTF_8
                    else -> StandardCharsets.ISO_8859_1
                }
                map[id] = String(bytes, pos + 1, fSize - 1, charset).trimEnd('\u0000').trim()
            } else if (id == "COMM" && fSize > 4) {
                map[id] = String(bytes, pos + 4, fSize - 4, StandardCharsets.UTF_8).substringAfter('\u0000').trimEnd('\u0000').trim()
            }
            pos += fSize
        }
        return AudioTags(
            title = map["TIT2"].orEmpty(), artist = map["TPE1"].orEmpty(), album = map["TALB"].orEmpty(),
            credits = map["TCOM"].orEmpty(), bpm = map["TBPM"].orEmpty(), musicalKey = map["TKEY"].orEmpty(),
            genre = map["TCON"].orEmpty(), mood = map["TMOO"].orEmpty(), year = (map["TDRC"] ?: map["TYER"]).orEmpty(),
            trackNumber = map["TRCK"].orEmpty(), copyright = map["TCOP"].orEmpty(), comment = map["COMM"].orEmpty(),
            isrc = map["TSRC"].orEmpty(), coverCount = covers, formatDetected = "MP3 ID3v2.$ver"
        )
    }

    /** Writes a clean ID3v2.3 header block (UTF-8 / ISO-8859-1 safe frames) that can prepend any MP3 stream. */
    fun buildId3v23HeaderBytes(tags: AudioTags): ByteArray {
        val frames = ByteArrayOutputStream()
        fun addText(id: String, value: String) {
            if (value.isBlank()) return
            val strBytes = value.trim().toByteArray(StandardCharsets.ISO_8859_1)
            val frameLen = 1 + strBytes.size
            frames.write(id.toByteArray(StandardCharsets.US_ASCII))
            frames.write(intBe(frameLen))
            frames.write(byteArrayOf(0, 0)) // flags
            frames.write(0) // ISO-8859-1 encoding byte
            frames.write(strBytes)
        }
        addText("TIT2", tags.title)
        addText("TPE1", tags.artist)
        addText("TALB", tags.album)
        addText("TCOM", tags.credits)
        addText("TBPM", tags.bpm)
        addText("TKEY", tags.musicalKey)
        addText("TCON", tags.genre)
        addText("TMOO", tags.mood)
        addText("TYER", tags.year)
        addText("TRCK", tags.trackNumber)
        addText("TCOP", tags.copyright)
        addText("TSRC", tags.isrc)

        val body = frames.toByteArray()
        val out = ByteArrayOutputStream()
        out.write("ID3".toByteArray(StandardCharsets.US_ASCII))
        out.write(byteArrayOf(3, 0, 0)) // v2.3.0, flags 0
        out.write(encodeSyncSafeInt(body.size))
        out.write(body)
        return out.toByteArray()
    }

    private fun readMp4IlstTags(bytes: ByteArray): AudioTags {
        // Lightweight scan for standard MP4 metadata atoms inside ilst
        fun findAtomText(tagBytes: ByteArray): String {
            outer@ for (i in 0 until bytes.size - 16) {
                for (j in 0 until 4) if (bytes[i + j] != tagBytes[j]) continue@outer
                val dataPos = i + 4
                if (dataPos + 12 <= bytes.size && String(bytes, dataPos + 4, 4, StandardCharsets.US_ASCII) == "data") {
                    val dataSize = ByteBuffer.wrap(bytes, dataPos, 4).order(ByteOrder.BIG_ENDIAN).int
                    val strStart = dataPos + 16
                    val strLen = (dataSize - 16).coerceIn(0, (bytes.size - strStart).coerceAtLeast(0))
                    if (strLen in 1..1024) return String(bytes, strStart, strLen, StandardCharsets.UTF_8).trim()
                }
            }
            return ""
        }
        return AudioTags(
            title = findAtomText(byteArrayOf(0xA9.toByte(), 'n'.code.toByte(), 'a'.code.toByte(), 'm'.code.toByte())),
            artist = findAtomText(byteArrayOf(0xA9.toByte(), 'A'.code.toByte(), 'R'.code.toByte(), 'T'.code.toByte())),
            album = findAtomText(byteArrayOf(0xA9.toByte(), 'a'.code.toByte(), 'l'.code.toByte(), 'b'.code.toByte())),
            genre = findAtomText(byteArrayOf(0xA9.toByte(), 'g'.code.toByte(), 'e'.code.toByte(), 'n'.code.toByte())),
            year = findAtomText(byteArrayOf(0xA9.toByte(), 'd'.code.toByte(), 'a'.code.toByte(), 'y'.code.toByte())),
            copyright = findAtomText("cprt".toByteArray(StandardCharsets.US_ASCII)),
            comment = findAtomText(byteArrayOf(0xA9.toByte(), 'c'.code.toByte(), 'm'.code.toByte(), 't'.code.toByte())),
            formatDetected = "MP4/M4A ilst"
        )
    }

    private fun intLe(v: Int): ByteArray = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(v).array()
    private fun intBe(v: Int): ByteArray = ByteBuffer.allocate(4).order(ByteOrder.BIG_ENDIAN).putInt(v).array()
    private fun syncSafeInt(b: ByteArray, off: Int): Int =
        ((b[off].toInt() and 0x7F) shl 21) or
            ((b[off + 1].toInt() and 0x7F) shl 14) or
            ((b[off + 2].toInt() and 0x7F) shl 7) or
            (b[off + 3].toInt() and 0x7F)
    private fun encodeSyncSafeInt(v: Int): ByteArray = byteArrayOf(
        ((v ushr 21) and 0x7F).toByte(),
        ((v ushr 14) and 0x7F).toByte(),
        ((v ushr 7) and 0x7F).toByte(),
        (v and 0x7F).toByte()
    )
}
