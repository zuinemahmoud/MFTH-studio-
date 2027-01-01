package com.example.pulseforge.files

import android.content.Context
import android.net.Uri
import com.example.pulseforge.model.SampleBuffer
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.net.InetAddress
import java.net.URI
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit

data class OpenSampleLibrary(
    val id: String,
    val name: String,
    val url: String,
    val licenseBadge: String,
    val categories: List<String>,
    val sizeTip: String,
    val description: String
)

/**
 * Curated directory of reputable open / CC0 / free sample libraries suitable for small one-shots
 * and loops (external links open safely in the device browser).
 */
object OpenSampleCatalog {
    val libraries: List<OpenSampleLibrary> = listOf(
        OpenSampleLibrary(
            id = "lib_freesound",
            name = "Freesound (filtre CC0)",
            url = "https://freesound.org/browse/tags/cc0/",
            licenseBadge = "CC0 / CC-BY",
            categories = listOf("One-shots", "Foley", "Percs", "FX"),
            sizeTip = "Petits fichiers WAV/OGG (< 2 Mo)",
            description = "Plus grande base communautaire collaborative de sons courts. Activez le filtre CC0 pour un usage libre."
        ),
        OpenSampleLibrary(
            id = "lib_sampleswap",
            name = "SampleSwap",
            url = "https://sampleswap.org/filebrowser-new.php",
            licenseBadge = "Gratuit",
            categories = listOf("Drums", "Loops", "Synth", "Voix"),
            sizeTip = "Samples triés de 50 Ko à 5 Mo",
            description = "Bibliothèque historique classée par dossiers : batteries électroniques, percussions du monde et nappes."
        ),
        OpenSampleLibrary(
            id = "lib_bpb",
            name = "Bedroom Producers Blog",
            url = "https://bedroomproducersblog.com/free-samples/",
            licenseBadge = "Royalty-Free",
            categories = listOf("Drums", "808", "Lo-Fi", "Synth"),
            sizeTip = "Packs légers et one-shots triés",
            description = "Sélection régulière de kits de batterie gratuits, boîtes à rythmes vintage et petits packs lo-fi."
        ),
        OpenSampleLibrary(
            id = "lib_99sounds",
            name = "99Sounds",
            url = "https://99sounds.org/free-sound-effects/",
            licenseBadge = "Royalty-Free",
            categories = listOf("FX", "Drums", "Textures", "Cinéma"),
            sizeTip = "WAV 24-bit propres & compacts",
            description = "Effets sonores, percussions organiques et hits designés par des sound designers indépendants."
        ),
        OpenSampleLibrary(
            id = "lib_philharmonia",
            name = "Philharmonia Orchestra",
            url = "https://philharmonia.co.uk/resources/sound-samples/",
            licenseBadge = "CC-BY-SA",
            categories = listOf("Orchestre", "Cordes", "Vents", "Percs"),
            sizeTip = "Notes isolées MP3 légères",
            description = "Milliers de notes d'instruments acoustiques réels (cordes, cuivres, bois, percussions) note par note."
        ),
        OpenSampleLibrary(
            id = "lib_uiowa_mis",
            name = "University of Iowa MIS",
            url = "https://theremin.music.uiowa.edu/MIS.html",
            licenseBadge = "Libre / Académique",
            categories = listOf("Acoustique", "Piano", "Cordes", "Percs"),
            sizeTip = "Enregistrements anéchoïques secs",
            description = "Archive universitaire d'instruments acoustiques captés sans réverbe, parfaits pour sampler."
        ),
        OpenSampleLibrary(
            id = "lib_opengameart",
            name = "OpenGameArt Audio",
            url = "https://opengameart.org/art-search-advanced?keys=&field_art_type_tid%5B%5D=13",
            licenseBadge = "CC0 / CC-BY",
            categories = listOf("SFX", "Retro", "Percs", "Impacts"),
            sizeTip = "Effets ultra-légers (< 500 Ko)",
            description = "Sons courts, percussions synthétiques et effets rétro libres pour le layering et le sound design."
        ),
        OpenSampleLibrary(
            id = "lib_sampleradar",
            name = "MusicRadar SampleRadar",
            url = "https://www.musicradar.com/news/tech/free-music-samples-royalty-free-loops-hits-and-multis-to-download",
            licenseBadge = "Royalty-Free",
            categories = listOf("Drums", "House", "Bass", "Multis"),
            sizeTip = "Kits WAV classés par genre",
            description = "Immense archive éditoriale classée par style (House, Trap, Dub, Jungle, Funk) en téléchargement direct."
        ),
        OpenSampleLibrary(
            id = "lib_versilian",
            name = "Versilian Studio Chamber Orchestra CE",
            url = "https://vis.versilstudios.com/vsco-community.html",
            licenseBadge = "CC0",
            categories = listOf("Orchestre", "Cordes", "Vents", "One-shots"),
            sizeTip = "Notes isolées CC0 légères",
            description = "Banque orchestrale communautaire domaine public : violons, cuivres, marimbas et percussions symphoniques."
        ),
        OpenSampleLibrary(
            id = "lib_sonniss",
            name = "Sonniss GDC Free Audio",
            url = "https://sonniss.com/gameaudiogdc",
            licenseBadge = "Royalty-Free",
            categories = listOf("FX", "Textures", "Impacts", "Foley"),
            sizeTip = "One-shots 24-bit par sous-packs",
            description = "Sélection annuelle de bruitages studio professionnels libres de droits, idéale pour transitions et FX."
        ),
        OpenSampleLibrary(
            id = "lib_archive_cc0",
            name = "Internet Archive — CC0 Audio Samples",
            url = "https://archive.org/details/audio?tab=collection&and%5B%5D=licenseurl%3A%22*publicdomain%2Fzero*%22",
            licenseBadge = "CC0",
            categories = listOf("One-shots", "Vintage", "Lo-Fi", "Synth"),
            sizeTip = "Petits WAV/OGG domaine public",
            description = "Enregistrements domaine public : boîtes à rythmes vintage, vinyles craquants et synthés modulaires."
        ),
        OpenSampleLibrary(
            id = "lib_wavealchemy",
            name = "Wave Alchemy Free Packs",
            url = "https://www.wavealchemy.co.uk/free-samples/",
            licenseBadge = "Gratuit",
            categories = listOf("Drums", "Lo-Fi", "Bass", "Synth"),
            sizeTip = "Kits compacts prêts à l'emploi",
            description = "Batteries analogiques traitées sur bande et basses hardware compressées pour house, techno et boom bap."
        )
    )
}

/**
 * Real HTTPS audio sample downloader backed by the existing OkHttp dependency.
 * Enforces strict URL validation, timeouts, and a 15 MB download ceiling.
 */
object RemoteSampleDownloader {
    const val MAX_DOWNLOAD_BYTES: Long = 15L * 1024L * 1024L
    private val ALLOWED_EXTENSIONS = setOf("wav", "mp3", "m4a", "ogg", "flac")

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(10, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    fun validateUrl(rawUrl: String): Result<URI> = runCatching {
        val trimmed = rawUrl.trim()
        require(trimmed.isNotEmpty()) { "Veuillez saisir une URL HTTPS directe vers un fichier audio." }
        val uri = try {
            URI(trimmed)
        } catch (_: Throwable) {
            error("Format d'URL invalide.")
        }
        val scheme = uri.scheme?.lowercase(Locale.ROOT).orEmpty()
        require(scheme == "https") { "Seules les URL HTTPS sécurisées sont autorisées." }
        require(uri.userInfo.isNullOrEmpty()) { "Les identifiants dans l'URL ne sont pas autorisés." }
        val host = uri.host?.lowercase(Locale.ROOT)?.trim().orEmpty()
        require(host.isNotEmpty()) { "Nom d'hôte manquant dans l'URL." }
        require(!isBlockedLocalHost(host)) { "Adresse locale ou privée refusée pour des raisons de sécurité." }
        uri
    }

    private fun isBlockedLocalHost(host: String): Boolean {
        if (host == "localhost" || host.endsWith(".local") || host == "::1" || host == "[::1]") return true
        // Fast literal IP check without triggering DNS on JVM tests
        if (Regex("""^\d{1,3}(\.\d{1,3}){3}$""").matches(host)) {
            val addr = runCatching { InetAddress.getByName(host) }.getOrNull() ?: return false
            return addr.isLoopbackAddress || addr.isSiteLocalAddress || addr.isLinkLocalAddress || addr.isAnyLocalAddress
        }
        return false
    }

    fun inferDisplayName(url: String, customName: String = ""): String {
        val manual = customName.trim()
        if (manual.isNotEmpty()) return manual.take(48)
        val path = runCatching { URI(url.trim()).path }.getOrNull().orEmpty()
        val last = path.substringAfterLast('/').substringBefore('?').substringBefore('#')
        val decoded = runCatching { java.net.URLDecoder.decode(last, "UTF-8") }.getOrDefault(last)
        val withoutExt = decoded.substringBeforeLast('.', decoded)
            .replace(Regex("[_\\-]+"), " ")
            .trim()
        return withoutExt.ifBlank { "Sample Open" }.take(48)
    }

    fun inferExtension(url: String, contentType: String?): String {
        val path = runCatching { URI(url.trim()).path }.getOrNull().orEmpty()
        val ext = path.substringAfterLast('.', "").lowercase(Locale.ROOT)
        if (ext in ALLOWED_EXTENSIONS) return ext
        val ct = contentType?.lowercase(Locale.ROOT).orEmpty()
        return when {
            ct.contains("wav") || ct.contains("wave") -> "wav"
            ct.contains("ogg") || ct.contains("opus") -> "ogg"
            ct.contains("flac") -> "flac"
            ct.contains("mp4") || ct.contains("m4a") || ct.contains("aac") -> "m4a"
            ct.contains("mpeg") || ct.contains("mp3") -> "mp3"
            else -> "wav"
        }
    }

    fun downloadAndDecode(
        context: Context,
        rawUrl: String,
        customName: String = ""
    ): Result<Pair<String, SampleBuffer>> = runCatching {
        val uri = validateUrl(rawUrl).getOrThrow()
        val request = Request.Builder()
            .url(uri.toString())
            .header("User-Agent", "DrumsForgeStudio/1.0 (Android)")
            .build()

        val tempDir = File(context.cacheDir, "remote_samples").apply { mkdirs() }
        var tempFile: File? = null
        try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    error("Téléchargement refusé (HTTP ${response.code}).")
                }
                val body = response.body ?: error("Réponse serveur vide.")
                val declaredLen = body.contentLength()
                if (declaredLen > MAX_DOWNLOAD_BYTES) {
                    error("Fichier trop volumineux (${declaredLen / (1024 * 1024)} Mo > limite 15 Mo).")
                }
                val contentType = response.header("Content-Type")
                if (contentType != null && contentType.lowercase(Locale.ROOT).startsWith("text/html")) {
                    error("Ce lien pointe vers une page web, pas un fichier audio direct (WAV/MP3/OGG/FLAC/M4A).")
                }
                val ext = inferExtension(rawUrl, contentType)
                val target = File(tempDir, "dl_${UUID.randomUUID().toString().take(8)}.$ext")
                tempFile = target

                var totalRead = 0L
                body.byteStream().use { input ->
                    FileOutputStream(target).use { output ->
                        val buffer = ByteArray(8192)
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            totalRead += read
                            if (totalRead > MAX_DOWNLOAD_BYTES) {
                                error("Téléchargement interrompu : limite de 15 Mo dépassée.")
                            }
                            output.write(buffer, 0, read)
                        }
                        output.flush()
                    }
                }
                if (totalRead < 64L) {
                    error("Fichier audio vide ou incomplet.")
                }

                val decoded = AudioFileDecoder.decodeFromUri(context, Uri.fromFile(target))
                    .getOrElse { err ->
                        error("Format audio non reconnu ou corrompu : ${err.message}")
                    }
                val finalName = inferDisplayName(rawUrl, customName)
                finalName to decoded
            }
        } finally {
            runCatching { tempFile?.delete() }
        }
    }
}
