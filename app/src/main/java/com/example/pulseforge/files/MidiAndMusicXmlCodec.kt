package com.example.pulseforge.files

import com.example.pulseforge.model.DrumType
import com.example.pulseforge.model.PulseForgeProject
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.roundToInt

internal object MidiAndMusicXmlCodec {

    fun encodeMidiSmf(project: PulseForgeProject, bars: Int = 2, includeMetadata: Boolean = true): ByteArray {
        val ppq = PulseForgeProject.TICKS_PER_QUARTER
        val pattern = project.activePattern
        val loopTicks = (pattern.stepCount * PulseForgeProject.TICKS_PER_STEP)
        val totalBars = bars.coerceIn(1, 64)
        val totalRepeats = ((totalBars * 16) + pattern.stepCount - 1) / pattern.stepCount

        val tracks = mutableListOf<ByteArray>()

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
        hdr.putShort(1)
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
