package com.example.pulseforge.files

import android.content.Context
import android.net.Uri
import com.example.pulseforge.audio.ArrangerAudioRenderer
import com.example.pulseforge.model.ArrangerClipKind
import com.example.pulseforge.model.ArrangerState
import com.example.pulseforge.model.DrumType
import com.example.pulseforge.model.PulseForgeProject
import com.example.pulseforge.model.SampleBuffer
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.roundToInt

/**
 * Lot 5 Exporter for the full Arranger timeline:
 * - Renders WAV 16/24-bit, FLAC, and M4A (AAC) through [ArrangerAudioRenderer] (identical to live playback).
 * - Exports separated per-track stems in WAV using the exact same renderer.
 * - Exports full-song MIDI (SMF Format 1 at 96 PPQ) preserving tempo, drums, melodic notes, and section mutes.
 */
object ArrangerExporter {

    fun estimateArrangerDurationSeconds(project: PulseForgeProject): Double {
        val arr = project.resolvedArrangement()
        val totalBars = arr.effectiveTotalBars()
        val ticksPerBar = ArrangerState.ticksPerBar(project.timeSignature)
        val totalTicks = totalBars.toLong() * ticksPerBar
        return (totalTicks.toDouble() * 60.0) / (project.bpm.coerceIn(40f, 240f).toDouble() * PulseForgeProject.TICKS_PER_QUARTER.toDouble())
    }

    fun renderArrangerBuffer(
        project: PulseForgeProject,
        sampleCache: Map<String, SampleBuffer> = emptyMap(),
        sampleRate: Int = 48000
    ): SampleBuffer {
        val pcm = ArrangerAudioRenderer.renderOfflineArranger(
            project = project,
            sampleRate = sampleRate,
            blockSize = 512,
            sampleCache = sampleCache
        )
        return SampleBuffer(sampleRate, 2, pcm)
    }

    fun exportArrangerToBytes(
        context: Context,
        project: PulseForgeProject,
        format: ExportFormat,
        metadata: ExportMetadata = ExportMetadata(),
        sampleCache: Map<String, SampleBuffer> = emptyMap(),
        sampleRate: Int = 48000
    ): Result<ByteArray> = runCatching {
        val wavMeta = if (metadata.includeMetadata) {
            WavMetadata(
                title = project.name,
                artist = metadata.artist,
                software = "Drums Forge",
                comment = "Arrangeur · ${project.bpm.roundToInt()} BPM · ${project.resolvedArrangement().effectiveTotalBars()} mesures"
            )
        } else null

        when (format) {
            ExportFormat.WAV_16 -> WavCodec.encodePcm16(renderArrangerBuffer(project, sampleCache, sampleRate), wavMeta)
            ExportFormat.WAV_24 -> WavCodec.encodePcm24(renderArrangerBuffer(project, sampleCache, sampleRate), wavMeta)
            ExportFormat.FLAC -> FlacAndM4aCodec.encodeFlacVerbatim(renderArrangerBuffer(project, sampleCache, sampleRate))
            ExportFormat.M4A_AAC -> FlacAndM4aCodec.encodeM4aAac(context, renderArrangerBuffer(project, sampleCache, sampleRate))
            ExportFormat.MIDI -> encodeArrangerMidiSmf(project, includeMetadata = metadata.includeMetadata)
            ExportFormat.MUSICXML -> MidiAndMusicXmlCodec.encodeMusicXml(project, metadata).toByteArray(Charsets.UTF_8)
            ExportFormat.PFORGE -> ProjectExporter.exportToBytes(context, project, ExportFormat.PFORGE, metadata = metadata).getOrThrow()
        }
    }

    /**
     * Exports separated per-track WAV stems to [outDir] using the identical ArrangerAudioRenderer engine.
     */
    fun exportArrangerStemsToDir(
        outDir: File,
        project: PulseForgeProject,
        metadata: ExportMetadata = ExportMetadata(),
        sampleCache: Map<String, SampleBuffer> = emptyMap(),
        sampleRate: Int = 48000
    ): Result<List<File>> = runCatching {
        if (!outDir.exists()) outDir.mkdirs()
        val arr = project.resolvedArrangement()
        val safeProj = ProjectExporter.sanitizeFileName(project.name, "morceau")
        val files = mutableListOf<File>()

        for ((idx, track) in arr.tracks.withIndex()) {
            val soloProj = soloProjectForArrangerTrack(project, track.id)
            val buf = renderArrangerBuffer(soloProj, sampleCache, sampleRate)
            val wavMeta = if (metadata.includeMetadata) {
                WavMetadata(
                    title = "${project.name} - ${track.name}",
                    artist = metadata.artist,
                    software = "Drums Forge",
                    comment = "Stem ${track.role.label} · ${project.bpm.roundToInt()} BPM"
                )
            } else null
            val safeTrack = ProjectExporter.sanitizeFileName(track.name, "piste_${idx + 1}")
            val stemFile = File(outDir, "${safeProj}_stem_${idx + 1}_${safeTrack}.wav")
            WavCodec.writeWavAtomic(stemFile, buf, wavMeta)
            files += stemFile
        }
        files
    }

    fun exportArrangerStemsToFolder(
        context: Context,
        treeUri: Uri,
        project: PulseForgeProject,
        metadata: ExportMetadata = ExportMetadata(),
        sampleCache: Map<String, SampleBuffer> = emptyMap(),
        sampleRate: Int = 48000
    ): Result<List<Uri>> = runCatching {
        val arr = project.resolvedArrangement()
        val safeProj = ProjectExporter.sanitizeFileName(project.name, "morceau")
        val uris = mutableListOf<Uri>()

        for ((idx, track) in arr.tracks.withIndex()) {
            val soloProj = soloProjectForArrangerTrack(project, track.id)
            val buf = renderArrangerBuffer(soloProj, sampleCache, sampleRate)
            val wavMeta = if (metadata.includeMetadata) {
                WavMetadata(
                    title = "${project.name} - ${track.name}",
                    artist = metadata.artist,
                    software = "Drums Forge",
                    comment = "Stem ${track.role.label} · ${project.bpm.roundToInt()} BPM"
                )
            } else null
            val wavBytes = WavCodec.encodePcm16(buf, wavMeta)
            val safeTrack = ProjectExporter.sanitizeFileName(track.name, "piste_${idx + 1}")
            val fileName = "${safeProj}_stem_${idx + 1}_${safeTrack}.wav"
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

    private fun soloProjectForArrangerTrack(project: PulseForgeProject, trackId: String): PulseForgeProject {
        val current = project.resolvedArrangement()
        return project.copy(
            arrangement = current.copy(
                tracks = current.tracks.map { t ->
                    t.copy(
                        muted = t.id != trackId,
                        solo = t.id == trackId
                    )
                }
            )
        )
    }

    /**
     * Encodes the entire Arranger timeline (drum steps + melodic notes across all non-muted clips/sections)
     * into a standard SMF Format 1 MIDI file at 96 PPQ.
     */
    fun encodeArrangerMidiSmf(
        project: PulseForgeProject,
        includeMetadata: Boolean = true
    ): ByteArray {
        val ppq = PulseForgeProject.TICKS_PER_QUARTER
        val arr = project.resolvedArrangement()
        val ticksPerBar = ArrangerState.ticksPerBar(project.timeSignature)
        val sectionsByBar = HashMap<Int, String>(arr.sections.size * 8)
        for (sec in arr.sections) {
            for (b in sec.startBar until sec.endBar) sectionsByBar[b] = sec.id
        }
        val anySolo = arr.tracks.any { it.solo }
        val trackMap = arr.tracks.associateBy { it.id }

        val tracksData = mutableListOf<ByteArray>()

        // Track 0: Tempo & Title meta track
        val meta = ByteArrayOutputStream()
        if (includeMetadata && project.name.isNotBlank()) {
            val titleBytes = project.name.trim().toByteArray(Charsets.UTF_8)
            val safe = if (titleBytes.size > 120) titleBytes.copyOf(120) else titleBytes
            writeVlq(meta, 0); meta.write(0xFF); meta.write(0x03); writeVlq(meta, safe.size); meta.write(safe)
        }
        val usPerQuarter = (60_000_000.0 / project.bpm.coerceIn(40f, 240f)).roundToInt()
        writeVlq(meta, 0)
        meta.write(byteArrayOf(0xFF.toByte(), 0x51, 0x03, ((usPerQuarter shr 16) and 0xFF).toByte(), ((usPerQuarter shr 8) and 0xFF).toByte(), (usPerQuarter and 0xFF).toByte()))
        writeVlq(meta, 0)
        meta.write(byteArrayOf(0xFF.toByte(), 0x58, 0x04, project.timeSignature.numerator.toByte(), 2, 24, 8))
        writeVlq(meta, 0)
        meta.write(byteArrayOf(0xFF.toByte(), 0x2F, 0x00))
        tracksData += wrapMidiTrack(meta.toByteArray())

        val drumEvents = mutableListOf<Pair<Int, ByteArray>>()
        val noteEvents = mutableListOf<Pair<Int, ByteArray>>()

        for (clip in arr.clips) {
            if (clip.muted) continue
            val track = trackMap[clip.trackId] ?: continue
            if (track.muted || (anySolo && !track.solo)) continue
            val clipStartTick = clip.startBar.toLong() * ticksPerBar
            val clipEndTick = clip.endBar.toLong() * ticksPerBar

            when (clip.kind) {
                ArrangerClipKind.PATTERN -> {
                    val pat = clip.patternId?.let { project.patternById(it) } ?: continue
                    val stepCount = pat.stepCount.coerceIn(1, PulseForgeProject.MAX_STEPS)
                    val patLoopTicks = (stepCount.toLong() * PulseForgeProject.TICKS_PER_STEP).coerceAtLeast(PulseForgeProject.TICKS_PER_STEP.toLong())
                    val channels = if (clip.sourceChannelId != null) {
                        listOfNotNull(project.channels.firstOrNull { it.id == clip.sourceChannelId })
                    } else if (track.channelId != null) {
                        listOfNotNull(project.channels.firstOrNull { it.id == track.channelId })
                    } else project.channels

                    var baseTick = clipStartTick
                    while (baseTick < clipEndTick) {
                        for (s in 0 until stepCount) {
                            val tick = baseTick + s.toLong() * PulseForgeProject.TICKS_PER_STEP
                            if (tick < clipStartTick || tick >= clipEndTick) continue
                            val bar = (tick / ticksPerBar).toInt()
                            val secId = sectionsByBar[bar]
                            if (secId != null && secId in track.mutedSectionIds) continue

                            for (ch in channels) {
                                val st = pat.getStep(ch.id, s)
                                if (!st.active) continue
                                val gmNote = when (ch.drumType) {
                                    DrumType.KICK -> 36; DrumType.SNARE -> 38; DrumType.CLAP -> 39
                                    DrumType.CLOSED_HAT -> 42; DrumType.OPEN_HAT -> 46; DrumType.RIM -> 37
                                    DrumType.METRONOME -> continue
                                }
                                val vel = (st.velocity * 127f).roundToInt().coerceIn(1, 127)
                                val tInt = tick.toInt()
                                drumEvents += tInt to byteArrayOf(0x99.toByte(), gmNote.toByte(), vel.toByte())
                                drumEvents += (tInt + 12) to byteArrayOf(0x89.toByte(), gmNote.toByte(), 0)
                            }
                        }
                        for (ch in channels) {
                            for (ev in pat.channelNotes[ch.id].orEmpty()) {
                                val st = baseTick + ev.startTick.coerceAtLeast(0L)
                                if (st < clipStartTick || st >= clipEndTick) continue
                                val bar = (st / ticksPerBar).toInt()
                                val secId = sectionsByBar[bar]
                                if (secId != null && secId in track.mutedSectionIds) continue
                                val en = (st + ev.durationTicks.coerceAtLeast(6L)).coerceAtMost(clipEndTick)
                                noteEvents += st.toInt() to byteArrayOf(0x90.toByte(), ev.midiNote.coerceIn(0, 127).toByte(), ev.velocity.coerceIn(1, 127).toByte())
                                noteEvents += en.toInt() to byteArrayOf(0x80.toByte(), ev.midiNote.coerceIn(0, 127).toByte(), 0)
                            }
                        }
                        if (!clip.loopContent) break
                        baseTick += patLoopTicks
                    }
                }
                ArrangerClipKind.MIDI -> {
                    val notes = clip.notes
                    if (notes.isEmpty()) continue
                    val maxNoteEnd = notes.maxOf { it.startTick + it.durationTicks.coerceAtLeast(1L) }
                    val loopBars = ((maxNoteEnd + ticksPerBar - 1L) / ticksPerBar).coerceAtLeast(1L)
                    val loopTicks = loopBars * ticksPerBar
                    var baseTick = clipStartTick
                    while (baseTick < clipEndTick) {
                        for (ev in notes) {
                            val st = baseTick + ev.startTick.coerceAtLeast(0L)
                            if (st < clipStartTick || st >= clipEndTick) continue
                            val bar = (st / ticksPerBar).toInt()
                            val secId = sectionsByBar[bar]
                            if (secId != null && secId in track.mutedSectionIds) continue
                            val en = (st + ev.durationTicks.coerceAtLeast(6L)).coerceAtMost(clipEndTick)
                            noteEvents += st.toInt() to byteArrayOf(0x90.toByte(), ev.midiNote.coerceIn(0, 127).toByte(), ev.velocity.coerceIn(1, 127).toByte())
                            noteEvents += en.toInt() to byteArrayOf(0x80.toByte(), ev.midiNote.coerceIn(0, 127).toByte(), 0)
                        }
                        if (!clip.loopContent) break
                        baseTick += loopTicks
                    }
                }
                ArrangerClipKind.AUDIO -> Unit
            }
        }

        if (drumEvents.isNotEmpty()) tracksData += buildTrackFromEvents(drumEvents)
        if (noteEvents.isNotEmpty()) tracksData += buildTrackFromEvents(noteEvents)

        val out = ByteArrayOutputStream()
        out.write(byteArrayOf('M'.code.toByte(), 'T'.code.toByte(), 'h'.code.toByte(), 'd'.code.toByte()))
        val hdr = ByteBuffer.allocate(10).order(ByteOrder.BIG_ENDIAN)
        hdr.putInt(6); hdr.putShort(1); hdr.putShort(tracksData.size.toShort()); hdr.putShort(ppq.toShort())
        out.write(hdr.array())
        tracksData.forEach { out.write(it) }
        return out.toByteArray()
    }

    private fun buildTrackFromEvents(events: List<Pair<Int, ByteArray>>): ByteArray {
        val sorted = events.sortedBy { it.first }
        val trk = ByteArrayOutputStream()
        var lastTick = 0
        for ((tick, data) in sorted) {
            writeVlq(trk, (tick - lastTick).coerceAtLeast(0))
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
}
