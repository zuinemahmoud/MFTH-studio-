package com.example.pulseforge.files

import android.content.Context
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import com.example.pulseforge.audio.PulseAudioEngine
import com.example.pulseforge.model.DrumType
import com.example.pulseforge.model.PlaybackScope
import com.example.pulseforge.model.PulseForgeProject
import com.example.pulseforge.model.SampleBuffer
import com.example.pulseforge.sequencer.SongRenderPlan
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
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

    /**
     * Converts any project name (including accented French characters) into a safe cross-platform filename.
     */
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
            ExportFormat.M4A_AAC -> encodeM4aAac(context, renderProjectBuffer(project, bars, renderSong = renderSong))
            ExportFormat.MIDI -> encodeMidiSmf(project, midiBars, includeMetadata = metadata.includeMetadata)
            ExportFormat.MUSICXML -> encodeMusicXml(project, metadata).toByteArray(Charsets.UTF_8)
            ExportFormat.PFORGE -> json.encodeToString(project).toByteArray(Charsets.UTF_8)
        }
    }

    /**
     * Exports every channel individually as a separate 16-bit WAV stem inside filesDir/exports/.
     */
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

    /**
     * Exports every channel individually as a 16-bit WAV stem directly into a persisted SAF folder.
     */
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

    // --- Pure Kotlin standards-compliant lossless FLAC encoder (verbatim subframes, 16-bit stereo) ---

    private fun crc8(data: ByteArray, offset: Int, length: Int): Int {
        var crc = 0
        for (i in offset until offset + length) {
            crc = crc xor (data[i].toInt() and 0xFF)
            repeat(8) {
                crc = if ((crc and 0x80) != 0) ((crc shl 1) xor 0x07) and 0xFF else (crc shl 1) and 0xFF
            }
        }
        return crc
    }

    private fun crc16(data: ByteArray, offset: Int, length: Int): Int {
        var crc = 0
        for (i in offset until offset + length) {
            crc = crc xor ((data[i].toInt() and 0xFF) shl 8)
            repeat(8) {
                crc = if ((crc and 0x8000) != 0) ((crc shl 1) xor 0x8005) and 0xFFFF else (crc shl 1) and 0xFFFF
            }
        }
        return crc
    }

    fun encodeFlacVerbatim(buffer: SampleBuffer): ByteArray {
        val stereo = buffer.ensureStereo()
        val sr = stereo.sampleRate
        val totalFrames = stereo.frameCount
        require(totalFrames > 0) { "Buffer audio vide pour l'export FLAC." }
        val pcm = stereo.interleavedPcm
        val blockSize = 4096

        // Compute MD5 of interleaved 16-bit LE PCM samples per FLAC spec
        val md5 = MessageDigest.getInstance("MD5")
        val pcmBytes = ByteArray(totalFrames * 4)
        var bi = 0
        for (i in 0 until totalFrames * 2) {
            val s = (pcm[i].coerceIn(-1f, 1f) * 32767f).toInt().toShort()
            pcmBytes[bi++] = (s.toInt() and 0xFF).toByte()
            pcmBytes[bi++] = ((s.toInt() shr 8) and 0xFF).toByte()
        }
        val md5Digest = md5.digest(pcmBytes)

        val out = ByteArrayOutputStream(pcmBytes.size + 4096)
        // Magic "fLaC"
        out.write(byteArrayOf('f'.code.toByte(), 'L'.code.toByte(), 'a'.code.toByte(), 'C'.code.toByte()))

        // STREAMINFO metadata block (isLast = 1, type = 0, length = 34)
        out.write(byteArrayOf(0x80.toByte(), 0x00, 0x00, 34))
        val info = ByteArray(34)
        info[0] = ((blockSize shr 8) and 0xFF).toByte()
        info[1] = (blockSize and 0xFF).toByte()
        info[2] = ((blockSize shr 8) and 0xFF).toByte()
        info[3] = (blockSize and 0xFF).toByte()
        // min/max frameSize unknown = 0 (bytes 4..9)
        // 20-bit sampleRate | 3-bit (channels-1) | 5-bit (bps-1) | 36-bit totalSamples
        val bpsMinus1 = 15 // 16-bit
        val chMinus1 = 1 // stereo
        val totalL = totalFrames.toLong()
        info[10] = ((sr shr 12) and 0xFF).toByte()
        info[11] = ((sr shr 4) and 0xFF).toByte()
        info[12] = (((sr and 0x0F) shl 4) or (chMinus1 shl 1) or ((bpsMinus1 shr 4) and 0x01)).toByte()
        info[13] = (((bpsMinus1 and 0x0F) shl 4) or ((totalL shr 32) and 0x0F).toInt()).toByte()
        info[14] = ((totalL shr 24) and 0xFF).toByte()
        info[15] = ((totalL shr 16) and 0xFF).toByte()
        info[16] = ((totalL shr 8) and 0xFF).toByte()
        info[17] = (totalL and 0xFF).toByte()
        System.arraycopy(md5Digest, 0, info, 18, 16)
        out.write(info)

        // Frames (fixed blockSize except last)
        var frameOffset = 0
        var frameIndex = 0
        while (frameOffset < totalFrames) {
            val n = minOf(blockSize, totalFrames - frameOffset)
            val frameOut = ByteArrayOutputStream(n * 4 + 32)

            // Sync code 0xFFF8 (fixed block size)
            val header = ByteArrayOutputStream(16)
            header.write(0xFF)
            header.write(0xF8)
            // blockSize code: 0x07 = 16-bit (n-1) at end of header; sampleRate code: 0x00 (from STREAMINFO)
            header.write(0x70)
            // channel assign: 0x01 (left/right stereo) | sampleSize: 0x04 (16-bit) => (0x1 << 4) | (0x4 << 1) = 0x18
            header.write(0x18)
            // UTF-8 coded frame number
            writeUtf8Int(header, frameIndex)
            // 16-bit (blockSize - 1)
            val bsM1 = n - 1
            header.write((bsM1 shr 8) and 0xFF)
            header.write(bsM1 and 0xFF)

            val hBytes = header.toByteArray()
            val c8 = crc8(hBytes, 0, hBytes.size)
            frameOut.write(hBytes)
            frameOut.write(c8)

            // Verbatim Left subframe: header 0x02 (type = VERBATIM 0b000001 << 1)
            frameOut.write(0x02)
            for (i in 0 until n) {
                val s = (pcm[(frameOffset + i) * 2].coerceIn(-1f, 1f) * 32767f).toInt().toShort()
                frameOut.write((s.toInt() shr 8) and 0xFF)
                frameOut.write(s.toInt() and 0xFF)
            }
            // Verbatim Right subframe
            frameOut.write(0x02)
            for (i in 0 until n) {
                val s = (pcm[(frameOffset + i) * 2 + 1].coerceIn(-1f, 1f) * 32767f).toInt().toShort()
                frameOut.write((s.toInt() shr 8) and 0xFF)
                frameOut.write(s.toInt() and 0xFF)
            }

            val fBytes = frameOut.toByteArray()
            val c16 = crc16(fBytes, 0, fBytes.size)
            out.write(fBytes)
            out.write((c16 shr 8) and 0xFF)
            out.write(c16 and 0xFF)

            frameOffset += n
            frameIndex++
        }

        return out.toByteArray()
    }

    private fun writeUtf8Int(out: ByteArrayOutputStream, value: Int) {
        when {
            value < 0x80 -> out.write(value)
            value < 0x800 -> {
                out.write(0xC0 or (value shr 6))
                out.write(0x80 or (value and 0x3F))
            }
            value < 0x10000 -> {
                out.write(0xE0 or (value shr 12))
                out.write(0x80 or ((value shr 6) and 0x3F))
                out.write(0x80 or (value and 0x3F))
            }
            else -> {
                out.write(0xF0 or (value shr 18))
                out.write(0x80 or ((value shr 12) and 0x3F))
                out.write(0x80 or ((value shr 6) and 0x3F))
                out.write(0x80 or (value and 0x3F))
            }
        }
    }

    // --- Real Android MediaCodec + MediaMuxer AAC (.m4a) encoder ---

    private fun encodeM4aAac(context: Context, buffer: SampleBuffer): ByteArray {
        val stereo = buffer.ensureStereo()
        val tempFile = File.createTempFile("pf_export_", ".m4a", context.cacheDir)
        var codec: MediaCodec? = null
        var muxer: MediaMuxer? = null
        var muxerStarted = false

        try {
            val sr = stereo.sampleRate
            val format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sr, 2).apply {
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_BIT_RATE, 192_000)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384)
            }
            codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            codec.start()

            muxer = MediaMuxer(tempFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            var trackIndex = -1
            val info = MediaCodec.BufferInfo()

            val pcm = stereo.interleavedPcm
            val totalSamples = pcm.size
            var sampleCursor = 0
            var inputDone = false
            var outputDone = false
            var ptsUs = 0L

            while (!outputDone) {
                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(10_000L)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx)!!
                        inBuf.clear()
                        val maxShorts = inBuf.remaining() / 2
                        val toWrite = minOf(maxShorts, totalSamples - sampleCursor)
                        if (toWrite <= 0) {
                            codec.queueInputBuffer(inIdx, 0, 0, ptsUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            val shortBuf = inBuf.order(ByteOrder.LITTLE_ENDIAN)
                            for (i in 0 until toWrite) {
                                val s = (pcm[sampleCursor + i].coerceIn(-1f, 1f) * 32767f).toInt().toShort()
                                shortBuf.putShort(s)
                            }
                            val framesChunk = toWrite / 2
                            codec.queueInputBuffer(inIdx, 0, toWrite * 2, ptsUs, 0)
                            ptsUs += (framesChunk * 1_000_000L) / sr
                            sampleCursor += toWrite
                        }
                    }
                }

                val outIdx = codec.dequeueOutputBuffer(info, 10_000L)
                when {
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        trackIndex = muxer.addTrack(codec.outputFormat)
                        muxer.start()
                        muxerStarted = true
                    }
                    outIdx >= 0 -> {
                        val outBuf = codec.getOutputBuffer(outIdx)
                        if (outBuf != null && info.size > 0 && muxerStarted && (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                            outBuf.position(info.offset)
                            outBuf.limit(info.offset + info.size)
                            muxer.writeSampleData(trackIndex, outBuf, info)
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            outputDone = true
                        }
                    }
                }
            }

            if (muxerStarted) {
                muxer.stop()
            }
            muxer.release()
            muxer = null
            codec.stop()
            codec.release()
            codec = null

            val result = tempFile.readBytes()
            require(result.isNotEmpty()) { "Encodeur AAC vide sur cet appareil." }
            return result
        } finally {
            try { codec?.stop() } catch (_: Throwable) {}
            try { codec?.release() } catch (_: Throwable) {}
            try { if (muxerStarted) muxer?.stop() } catch (_: Throwable) {}
            try { muxer?.release() } catch (_: Throwable) {}
            try { tempFile.delete() } catch (_: Throwable) {}
        }
    }

    // --- Pure Kotlin Standard MIDI File (SMF Format 1, 96 PPQ) ---

    fun encodeMidiSmf(project: PulseForgeProject, bars: Int = 2, includeMetadata: Boolean = true): ByteArray {
        val ppq = PulseForgeProject.TICKS_PER_QUARTER
        val pattern = project.activePattern
        val loopTicks = (pattern.stepCount * PulseForgeProject.TICKS_PER_STEP)
        val totalBars = bars.coerceIn(1, 64)
        val totalRepeats = ((totalBars * 16) + pattern.stepCount - 1) / pattern.stepCount

        val tracks = mutableListOf<ByteArray>()

        // Track 0: Track Name (optional), Tempo & Time Signature meta events
        val meta = ByteArrayOutputStream()
        if (includeMetadata && project.name.isNotBlank()) {
            val titleBytes = project.name.trim().toByteArray(Charsets.UTF_8).copyOf(
                minOf(120, project.name.trim().toByteArray(Charsets.UTF_8).size)
            )
            writeVlq(meta, 0)
            meta.write(0xFF)
            meta.write(0x03)
            writeVlq(meta, titleBytes.size)
            meta.write(titleBytes)
        }
        writeVlq(meta, 0)
        val usPerQuarter = (60_000_000.0 / project.bpm.coerceIn(40f, 240f)).roundToInt()
        meta.write(byteArrayOf(0xFF.toByte(), 0x51, 0x03, ((usPerQuarter shr 16) and 0xFF).toByte(), ((usPerQuarter shr 8) and 0xFF).toByte(), (usPerQuarter and 0xFF).toByte()))
        writeVlq(meta, 0)
        meta.write(byteArrayOf(0xFF.toByte(), 0x58, 0x04, project.timeSignature.numerator.toByte(), 2, 24, 8))
        writeVlq(meta, 0)
        meta.write(byteArrayOf(0xFF.toByte(), 0x2F, 0x00))
        tracks += wrapMidiTrack(meta.toByteArray())

        // Track 1: Drums (GM Channel 10 -> 0x09)
        val drumEvents = mutableListOf<Pair<Int, ByteArray>>()
        for (rep in 0 until totalRepeats) {
            val baseTick = rep * loopTicks
            for (ch in project.channels) {
                val gmNote = when (ch.drumType) {
                    DrumType.KICK -> 36
                    DrumType.SNARE -> 38
                    DrumType.CLAP -> 39
                    DrumType.CLOSED_HAT -> 42
                    DrumType.OPEN_HAT -> 46
                    DrumType.RIM -> 37
                    DrumType.METRONOME -> continue
                }
                val steps = pattern.channelSteps[ch.id] ?: continue
                for (s in 0 until minOf(steps.size, pattern.stepCount)) {
                    val st = steps[s]
                    if (!st.active) continue
                    val tick = baseTick + s * PulseForgeProject.TICKS_PER_STEP
                    val vel = (st.velocity * 127f).roundToInt().coerceIn(1, 127)
                    drumEvents += tick to byteArrayOf(0x99.toByte(), gmNote.toByte(), vel.toByte())
                    drumEvents += (tick + 12) to byteArrayOf(0x89.toByte(), gmNote.toByte(), 0)
                }
            }
        }
        tracks += buildTrackFromEvents(drumEvents)

        // Track 2+: Melodic note channels (if any)
        val noteEvents = mutableListOf<Pair<Int, ByteArray>>()
        for ((_, list) in pattern.channelNotes) {
            for (n in list) {
                val start = n.startTick.toInt().coerceAtLeast(0)
                val end = (n.startTick + n.durationTicks).toInt().coerceAtLeast(start + 6)
                noteEvents += start to byteArrayOf(0x90.toByte(), n.midiNote.coerceIn(0, 127).toByte(), n.velocity.coerceIn(1, 127).toByte())
                noteEvents += end to byteArrayOf(0x80.toByte(), n.midiNote.coerceIn(0, 127).toByte(), 0)
            }
        }
        if (noteEvents.isNotEmpty()) {
            tracks += buildTrackFromEvents(noteEvents)
        }

        val out = ByteArrayOutputStream()
        out.write(byteArrayOf('M'.code.toByte(), 'T'.code.toByte(), 'h'.code.toByte(), 'd'.code.toByte()))
        val hdr = ByteBuffer.allocate(10).order(ByteOrder.BIG_ENDIAN)
        hdr.putInt(6)
        hdr.putShort(1) // Format 1
        hdr.putShort(tracks.size.toShort())
        hdr.putShort(ppq.toShort())
        out.write(hdr.array())
        for (t in tracks) out.write(t)
        return out.toByteArray()
    }

    private fun buildTrackFromEvents(events: List<Pair<Int, ByteArray>>): ByteArray {
        val sorted = events.sortedBy { it.first }
        val trk = ByteArrayOutputStream()
        var lastTick = 0
        for ((tick, data) in sorted) {
            val delta = (tick - lastTick).coerceAtLeast(0)
            writeVlq(trk, delta)
            trk.write(data)
            lastTick = tick
        }
        writeVlq(trk, 0)
        trk.write(byteArrayOf(0xFF.toByte(), 0x2F, 0x00))
        return wrapMidiTrack(trk.toByteArray())
    }

    private fun wrapMidiTrack(data: ByteArray): ByteArray {
        val bb = ByteBuffer.allocate(8 + data.size).order(ByteOrder.BIG_ENDIAN)
        bb.put('M'.code.toByte()); bb.put('T'.code.toByte()); bb.put('r'.code.toByte()); bb.put('k'.code.toByte())
        bb.putInt(data.size)
        bb.put(data)
        return bb.array()
    }

    private fun writeVlq(out: ByteArrayOutputStream, value: Int) {
        var v = value.coerceAtLeast(0)
        var buffer = v and 0x7F
        v = v shr 7
        while (v > 0) {
            buffer = (buffer shl 8) or ((v and 0x7F) or 0x80)
            v = v shr 7
        }
        while (true) {
            out.write(buffer and 0xFF)
            if ((buffer and 0x80) != 0) buffer = buffer shr 8 else break
        }
    }

    // --- Pure Kotlin MusicXML 3.1 Score Exporter ---

    fun encodeMusicXml(project: PulseForgeProject, metadata: ExportMetadata = ExportMetadata()): String {
        val notes = project.activePattern.channelNotes.values.flatten().sortedBy { it.startTick }
        val stepNames = arrayOf("C", "C", "D", "D", "E", "F", "F", "G", "G", "A", "A", "B")
        val alterVals = intArrayOf(0, 1, 0, 1, 0, 0, 1, 0, 1, 0, 1, 0)
        val bpmInt = project.bpm.coerceIn(40f, 240f).roundToInt()

        val sb = StringBuilder()
        sb.appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
        sb.appendLine("""<!DOCTYPE score-partwise PUBLIC "-//Recordare//DTD MusicXML 3.1 Partwise//EN" "http://www.musicxml.org/dtds/partwise.dtd">""")
        sb.appendLine("""<score-partwise version="3.1">""")
        sb.appendLine("""  <work><work-title>${escapeXml(project.name)}</work-title></work>""")
        if (metadata.includeMetadata) {
            sb.appendLine("""  <identification>""")
            if (metadata.artist.isNotBlank()) {
                sb.appendLine("""    <creator type="composer">${escapeXml(metadata.artist.trim())}</creator>""")
            }
            sb.appendLine("""    <encoding><software>PulseForge MFTH Studio</software></encoding>""")
            sb.appendLine("""  </identification>""")
        }
        sb.appendLine("""  <part-list><score-part id="P1"><part-name>PulseForge</part-name></score-part></part-list>""")
        sb.appendLine("""  <part id="P1">""")
        val ticksPerBeat = (PulseForgeProject.TICKS_PER_QUARTER * 4L / project.timeSignature.denominator.coerceAtLeast(1)).coerceAtLeast(24L)
        val ticksPerMeasure = (ticksPerBeat * project.timeSignature.numerator.coerceAtLeast(1)).coerceAtLeast(96L)

        fun durationType(durTicks: Long): String = when {
            durTicks >= 384L -> "whole"
            durTicks >= 192L -> "half"
            durTicks >= 96L -> "quarter"
            durTicks >= 48L -> "eighth"
            else -> "16th"
        }

        val cappedNotes = notes.take(256)
        val totalMeasures = if (cappedNotes.isEmpty()) {
            1
        } else {
            val maxEndTick = cappedNotes.maxOf { it.startTick + it.durationTicks.coerceAtLeast(24L) }
            (((maxEndTick - 1L).coerceAtLeast(0L) / ticksPerMeasure) + 1L).toInt().coerceIn(1, 64)
        }

        for (mIdx in 0 until totalMeasures) {
            val measureNum = mIdx + 1
            val measureStart = mIdx * ticksPerMeasure
            val measureEnd = measureStart + ticksPerMeasure
            sb.appendLine("""    <measure number="$measureNum">""")
            if (mIdx == 0) {
                sb.appendLine("""      <attributes>""")
                sb.appendLine("""        <divisions>96</divisions>""")
                sb.appendLine("""        <key><fifths>0</fifths></key>""")
                sb.appendLine("""        <time><beats>${project.timeSignature.numerator}</beats><beat-type>${project.timeSignature.denominator}</beat-type></time>""")
                sb.appendLine("""        <clef><sign>G</sign><line>2</line></clef>""")
                sb.appendLine("""      </attributes>""")
                if (metadata.includeMetadata) {
                    sb.appendLine("""      <direction placement="above"><direction-type><metronome><beat-unit>quarter</beat-unit><per-minute>$bpmInt</per-minute></metronome></direction-type><sound tempo="$bpmInt"/></direction>""")
                }
            }

            val measureNotes = cappedNotes
                .filter { it.startTick in measureStart until measureEnd }
                .sortedWith(compareBy({ it.startTick }, { it.midiNote }))

            if (measureNotes.isEmpty()) {
                sb.appendLine("""      <note><rest/><duration>$ticksPerMeasure</duration><type>${durationType(ticksPerMeasure)}</type></note>""")
            } else {
                var cursor = measureStart
                val groupedByTick = measureNotes.groupBy { it.startTick }.toSortedMap()
                for ((tick, chordGroup) in groupedByTick) {
                    if (tick > cursor) {
                        val restDur = (tick - cursor).coerceAtMost(measureEnd - cursor)
                        if (restDur > 0L) {
                            sb.appendLine("""      <note><rest/><duration>$restDur</duration><type>${durationType(restDur)}</type></note>""")
                        }
                        cursor = tick
                    }
                    val remainingInMeasure = (measureEnd - tick).coerceAtLeast(24L)
                    var groupAdvance = 0L
                    chordGroup.forEachIndexed { noteIdx, n ->
                        val pc = ((n.midiNote % 12) + 12) % 12
                        val octave = (n.midiNote / 12) - 1
                        val dur = n.durationTicks.coerceIn(24L, minOf(ticksPerMeasure, remainingInMeasure))
                        if (dur > groupAdvance) groupAdvance = dur
                        sb.appendLine("""      <note>""")
                        if (noteIdx > 0) sb.appendLine("""        <chord/>""")
                        sb.appendLine("""        <pitch><step>${stepNames[pc]}</step>${if (alterVals[pc] != 0) "<alter>${alterVals[pc]}</alter>" else ""}<octave>$octave</octave></pitch>""")
                        sb.appendLine("""        <duration>$dur</duration><type>${durationType(dur)}</type>""")
                        sb.appendLine("""      </note>""")
                    }
                    cursor = (tick + groupAdvance).coerceAtMost(measureEnd)
                }
                if (cursor < measureEnd) {
                    val tailRest = measureEnd - cursor
                    sb.appendLine("""      <note><rest/><duration>$tailRest</duration><type>${durationType(tailRest)}</type></note>""")
                }
            }
            sb.appendLine("""    </measure>""")
        }
        sb.appendLine("""  </part>""")
        sb.appendLine("""</score-partwise>""")
        return sb.toString()
    }

    private fun escapeXml(s: String): String =
        s.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&apos;")
}
