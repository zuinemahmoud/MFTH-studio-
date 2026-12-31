package com.example.pulseforge.files

import android.content.Context
import android.net.Uri
import com.example.pulseforge.audio.PulseAudioEngine
import com.example.pulseforge.model.PlaybackScope
import com.example.pulseforge.model.PulseForgeProject
import com.example.pulseforge.model.SampleBuffer
import com.example.pulseforge.sequencer.SongRenderPlan
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.io.File
import java.text.Normalizer
import java.util.Locale
import kotlin.math.roundToInt

enum class ExportFormat(
    val label: String,
    val extension: String,
    val mimeType: String,
    val detail: String
) {
    WAV_16("WAV 16 bits", "wav", "audio/wav", "Audio sans perte standard (48 kHz stéréo)"),
    WAV_24("WAV 24 bits", "wav", "audio/wav", "Audio studio haute dynamique"),
    FLAC("FLAC", "flac", "audio/flac", "Sans perte normé fLaC (verbatim pur Kotlin)"),
    M4A_AAC("M4A (AAC)", "m4a", "audio/mp4", "Compression AAC native Android 192 kbps"),
    MIDI("MIDI (.mid)", "mid", "audio/midi", "SMF Format 1 (batterie GM + notes 96 PPQ)"),
    MUSICXML("MusicXML", "musicxml", "application/vnd.recordare.musicxml+xml", "Partition compatible MuseScore / Finale"),
    PFORGE("Projet (.pforge)", "pforge", "application/json", "Projet complet JSON versionné")
}

data class ExportMetadata(
    val artist: String = "",
    val includeMetadata: Boolean = true
)

/**
 * Pure Kotlin + Android SDK exporter supporting WAV 16/24-bit (with RIFF INFO metadata),
 * FLAC, M4A (AAC), Stems, MIDI (SMF Title + Tempo), MusicXML, JSON manifest, and .pforge JSON.
 * (No MP3 export.)
 */
object ProjectExporter {

    private val json = Json {
        prettyPrint = true
        encodeDefaults = true
        ignoreUnknownKeys = true
    }

    fun sanitizeFileName(name: String, fallback: String = "pulseforge"): String {
        val normalized = Normalizer.normalize(name.trim(), Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "")
            .lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9_-]+"), "_")
            .trim('_')
            .take(32)
        return normalized.ifBlank { fallback }
    }

    fun estimateDurationSeconds(
        project: PulseForgeProject,
        bars: Int = 2,
        renderSong: Boolean = false
    ): Double {
        if (renderSong && project.songArrangement.isNotEmpty()) {
            return SongRenderPlan.estimateSongDurationSeconds(project)
        }
        val steps = (bars.coerceIn(1, 8) * 16)
        val secPerStep = 60.0 / project.bpm.coerceIn(40f, 240f).toDouble() / 4.0
        val tail = if (project.masterFx.reverbEnabled || project.masterFx.delayEnabled) 0.45 else 0.05
        return (steps * secPerStep + tail).coerceIn(0.5, 45.0)
    }

    fun estimateBytes(
        project: PulseForgeProject,
        format: ExportFormat,
        bars: Int = 2,
        sampleRate: Int = 48000,
        renderSong: Boolean = false
    ): Long {
        val durSec = estimateDurationSeconds(project, bars, renderSong)
        val frames = (durSec * sampleRate).toLong()
        val effectiveBars = if (renderSong && project.songArrangement.isNotEmpty()) {
            project.totalSongBars()
        } else {
            bars.coerceIn(1, 8)
        }
        return when (format) {
            ExportFormat.WAV_16 -> 44L + frames * 4L
            ExportFormat.WAV_24 -> 44L + frames * 6L
            ExportFormat.FLAC -> 128L + frames * 4L
            ExportFormat.M4A_AAC -> (durSec * 24_000.0).toLong().coerceAtLeast(1024L)
            ExportFormat.MIDI -> 256L + (project.channels.size * effectiveBars * 64L)
            ExportFormat.MUSICXML -> 1200L + (project.activePattern.channelNotes.values.sumOf { it.size } * 180L)
            ExportFormat.PFORGE -> json.encodeToString(project).toByteArray(Charsets.UTF_8).size.toLong()
        }
    }

    private fun buildWavMetadata(project: PulseForgeProject, metadata: ExportMetadata, stemName: String? = null): WavMetadata? {
        if (!metadata.includeMetadata) return null
        val title = if (stemName.isNullOrBlank()) project.name else "${project.name} - $stemName"
        val bpmText = "${project.bpm.roundToInt()} BPM · ${project.timeSignature.numerator}/${project.timeSignature.denominator}"
        val swingText = if (project.swing > 0.01f) " · Swing ${(project.swing * 100f).roundToInt()}%" else ""
        return WavMetadata(
            title = title,
            artist = metadata.artist,
            software = "PulseForge MFTH Studio",
            comment = "$bpmText$swingText"
        )
    }

    fun buildExportMetadataManifest(
        project: PulseForgeProject,
        format: ExportFormat,
        bars: Int = 2,
        metadata: ExportMetadata = ExportMetadata(),
        appVersion: String = "1.0",
        renderSong: Boolean = false
    ): String {
        val isSong = renderSong && project.songArrangement.isNotEmpty()
        val obj = buildJsonObject {
            put("app", "PulseForge (MFTH Studio)")
            put("appVersion", appVersion)
            put("projectName", project.name)
            put("artist", metadata.artist.trim())
            put("format", format.name)
            put("extension", format.extension)
            put("scope", if (isSong) PlaybackScope.SONG.name else PlaybackScope.PATTERN.name)
            put("songSections", if (isSong) project.resolvedSongPatterns().size else 1)
            put("bars", if (isSong) project.totalSongBars() else bars.coerceIn(1, 8))
            put("bpm", project.bpm.roundToInt())
            put("timeSignature", "${project.timeSignature.numerator}/${project.timeSignature.denominator}")
            put("swingPercent", (project.swing * 100f).roundToInt())
            put("durationSeconds", (estimateDurationSeconds(project, bars, renderSong) * 100.0).roundToInt() / 100.0)
            put("channelsCount", project.channels.size)
            put("sampleRateHz", 48000)
            put("exportedAtEpochMs", System.currentTimeMillis())
        }
        return json.encodeToString(obj)
    }

    fun renderProjectBuffer(
        project: PulseForgeProject,
        bars: Int = 2,
        sampleRate: Int = 48000,
        renderSong: Boolean = false
    ): SampleBuffer {
        if (renderSong && project.songArrangement.isNotEmpty()) {
            val pcm = PulseAudioEngine.renderOfflineSong(project, sampleRate = sampleRate, blockSize = 256)
            return SampleBuffer(sampleRate, 2, pcm)
        }
        val steps = (bars.coerceIn(1, 8) * 16)
        val secPerStep = 60.0 / project.bpm.coerceIn(40f, 240f).toDouble() / 4.0
        val tail = if (project.masterFx.reverbEnabled || project.masterFx.delayEnabled) 0.45 else 0.05
        val totalFrames = ((steps * secPerStep + tail) * sampleRate).toInt().coerceIn(sampleRate / 2, sampleRate * 45)
        val pcm = PulseAudioEngine.renderOffline(project, totalFrames, sampleRate = sampleRate, blockSize = 256)
        return SampleBuffer(sampleRate, 2, pcm)
    }

    fun exportToBytes(
        context: Context,
        project: PulseForgeProject,
        format: ExportFormat,
        bars: Int = 2,
        metadata: ExportMetadata = ExportMetadata(),
        renderSong: Boolean = false
    ): Result<ByteArray> = runCatching {
        val wavMeta = buildWavMetadata(project, metadata)
        val midiBars = if (renderSong && project.songArrangement.isNotEmpty()) {
            project.totalSongBars().coerceIn(1, 64)
        } else bars
        when (format) {
            ExportFormat.WAV_16 -> WavCodec.encodePcm16(renderProjectBuffer(project, bars, renderSong = renderSong), wavMeta)
            ExportFormat.WAV_24 -> WavCodec.encodePcm24(renderProjectBuffer(project, bars, renderSong = renderSong), wavMeta)
            ExportFormat.FLAC -> encodeFlacVerbatim(renderProjectBuffer(project, bars, renderSong = renderSong))
            ExportFormat.M4A_AAC -> FlacAndM4aCodec.encodeM4aAac(context, renderProjectBuffer(project, bars, renderSong = renderSong))
            ExportFormat.MIDI -> encodeMidiSmf(project, midiBars, includeMetadata = metadata.includeMetadata)
            ExportFormat.MUSICXML -> encodeMusicXml(project, metadata).toByteArray(Charsets.UTF_8)
            ExportFormat.PFORGE -> json.encodeToString(project).toByteArray(Charsets.UTF_8)
        }
    }

    fun exportStems(
        context: Context,
        project: PulseForgeProject,
        bars: Int = 2,
        metadata: ExportMetadata = ExportMetadata(),
        renderSong: Boolean = false
    ): Result<List<File>> = runCatching {
        val dir = File(context.filesDir, "exports").apply { mkdirs() }
        val safeName = sanitizeFileName(project.name, fallback = "projet")
        val files = mutableListOf<File>()
        for (ch in project.channels) {
            val soloProj = project.copy(
                channels = project.channels.map { it.copy(muted = it.id != ch.id, solo = it.id == ch.id) }
            )
            val buf = renderProjectBuffer(soloProj, bars, renderSong = renderSong)
            val stemFile = File(dir, "${safeName}_stem_${sanitizeFileName(ch.id, "ch")}.wav")
            WavCodec.writeWavAtomic(stemFile, buf, buildWavMetadata(project, metadata, stemName = ch.name))
            files += stemFile
        }
        files
    }

    fun exportStemsToFolder(
        context: Context,
        project: PulseForgeProject,
        treeUri: Uri,
        bars: Int = 2,
        metadata: ExportMetadata = ExportMetadata(),
        renderSong: Boolean = false
    ): Result<List<Uri>> = runCatching {
        val safeName = sanitizeFileName(project.name, fallback = "projet")
        val uris = mutableListOf<Uri>()
        for (ch in project.channels) {
            val soloProj = project.copy(
                channels = project.channels.map { it.copy(muted = it.id != ch.id, solo = it.id == ch.id) }
            )
            val buf = renderProjectBuffer(soloProj, bars, renderSong = renderSong)
            val wavBytes = WavCodec.encodePcm16(
                buf,
                buildWavMetadata(project, metadata, stemName = ch.name)
            )
            val fileName = "${safeName}_stem_${sanitizeFileName(ch.id, "ch")}.wav"
            val written = ExportFolderManager.writeFileToFolder(
                context = context,
                treeUri = treeUri,
                fileName = fileName,
                mimeType = "audio/wav",
                bytes = wavBytes
            ).getOrThrow()
            uris += written
        }
        uris
    }

    fun encodeFlacVerbatim(buffer: SampleBuffer): ByteArray =
        FlacAndM4aCodec.encodeFlacVerbatim(buffer)

    fun encodeMidiSmf(project: PulseForgeProject, bars: Int = 2, includeMetadata: Boolean = true): ByteArray =
        MidiAndMusicXmlCodec.encodeMidiSmf(project, bars, includeMetadata)

    fun encodeMusicXml(project: PulseForgeProject, metadata: ExportMetadata = ExportMetadata()): String =
        MidiAndMusicXmlCodec.encodeMusicXml(project, metadata)
}
