package com.example.pulseforge.mastering

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import com.example.pulseforge.audio.PulseAudioEngine
import com.example.pulseforge.model.PulseForgeProject
import java.io.Closeable
import java.io.EOFException
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Bounded-memory streaming source for non-destructive Mastering analysis.
 * Audio is always pulled block-by-block so long tracks never load wholly into RAM.
 */
interface MasteringAudioStream : Closeable {
    val sampleRate: Int
    val channels: Int
    val sourceName: String
    val estimatedTotalFrames: Long

    /**
     * Reads up to [maxFrames] interleaved stereo float frames into [outStereo].
     * Returns number of frames actually written, or 0 on end-of-stream.
     */
    fun readBlock(outStereo: FloatArray, maxFrames: Int): Int
}

/**
 * Pure Kotlin streaming reader for RIFF/WAVE files (PCM 16, 24, 32 int & IEEE float 32).
 * Reads bytes sequentially from disk/SAF InputStream with a small fixed buffer.
 */
class WavStreamingSource(
    private val inputStream: InputStream,
    override val sourceName: String
) : MasteringAudioStream {

    override var sampleRate: Int = 48000
        private set
    override var channels: Int = 2
        private set
    override var estimatedTotalFrames: Long = 0L
        private set

    private var audioFormat: Int = 1
    private var bitsPerSample: Int = 16
    private var bytesPerSample: Int = 2
    private var frameBytes: Int = 4
    private var dataBytesRemaining: Long = 0L
    private var rawScratch = ByteArray(4096 * 8)

    init {
        parseHeader()
    }

    private fun readFully(buf: ByteArray, offset: Int, len: Int): Int {
        var total = 0
        while (total < len) {
            val n = inputStream.read(buf, offset + total, len - total)
            if (n < 0) break
            total += n
        }
        return total
    }

    private fun skipExact(count: Long) {
        var left = count
        while (left > 0L) {
            val skipped = inputStream.skip(left)
            if (skipped > 0L) {
                left -= skipped
            } else {
                val b = inputStream.read()
                if (b < 0) throw EOFException("Fin de fichier WAV inattendue")
                left--
            }
        }
    }

    private fun parseHeader() {
        val hdr12 = ByteArray(12)
        require(readFully(hdr12, 0, 12) == 12) { "En-tête WAV invalide ou fichier trop court." }
        val riff = String(hdr12, 0, 4, Charsets.US_ASCII)
        val wave = String(hdr12, 8, 4, Charsets.US_ASCII)
        require(riff == "RIFF" && wave == "WAVE") { "Format RIFF/WAVE non reconnu." }

        val chunkHdr = ByteArray(8)
        val bb = ByteBuffer.wrap(chunkHdr).order(ByteOrder.LITTLE_ENDIAN)
        var foundFmt = false
        var foundData = false

        while (!foundData) {
            if (readFully(chunkHdr, 0, 8) < 8) break
            val id = String(chunkHdr, 0, 4, Charsets.US_ASCII)
            val sizeUnsigned = bb.getInt(4).toLong() and 0xFFFFFFFFL
            when (id) {
                "fmt " -> {
                    require(sizeUnsigned >= 16L) { "Bloc fmt WAV invalide." }
                    val fmtBytes = ByteArray(sizeUnsigned.toInt().coerceAtMost(256))
                    val read = readFully(fmtBytes, 0, fmtBytes.size)
                    require(read >= 16) { "Bloc fmt WAV tronqué." }
                    val fmtBb = ByteBuffer.wrap(fmtBytes).order(ByteOrder.LITTLE_ENDIAN)
                    audioFormat = fmtBb.getShort(0).toInt() and 0xFFFF
                    channels = (fmtBb.getShort(2).toInt() and 0xFFFF).coerceIn(1, 2)
                    sampleRate = fmtBb.getInt(4).coerceIn(8000, 192000)
                    bitsPerSample = fmtBb.getShort(14).toInt() and 0xFFFF
                    val rest = sizeUnsigned - fmtBytes.size
                    if (rest > 0) skipExact(rest)
                    if ((sizeUnsigned and 1L) != 0L) skipExact(1L)
                    foundFmt = true
                }
                "data" -> {
                    dataBytesRemaining = sizeUnsigned
                    foundData = true
                }
                else -> {
                    skipExact(sizeUnsigned + (sizeUnsigned and 1L))
                }
            }
        }

        require(foundFmt && foundData && dataBytesRemaining > 0L) {
            "Aucune donnée audio WAV trouvée."
        }
        bytesPerSample = when (bitsPerSample) {
            16 -> 2
            24 -> 3
            32 -> 4
            else -> throw IllegalArgumentException("Profondeur WAV non supportée : $bitsPerSample bits")
        }
        frameBytes = bytesPerSample * channels
        estimatedTotalFrames = dataBytesRemaining / frameBytes
        require(estimatedTotalFrames > 0L) { "Fichier WAV vide." }
    }

    override fun readBlock(outStereo: FloatArray, maxFrames: Int): Int {
        if (dataBytesRemaining <= 0L || maxFrames <= 0) return 0
        val framesToRead = minOf(maxFrames.toLong(), dataBytesRemaining / frameBytes).toInt()
        if (framesToRead <= 0) return 0

        val bytesNeeded = framesToRead * frameBytes
        if (rawScratch.size < bytesNeeded) {
            rawScratch = ByteArray(bytesNeeded)
        }
        val bytesRead = readFully(rawScratch, 0, bytesNeeded)
        if (bytesRead < frameBytes) {
            dataBytesRemaining = 0L
            return 0
        }
        val actualFrames = bytesRead / frameBytes
        dataBytesRemaining -= bytesRead

        val bb = ByteBuffer.wrap(rawScratch, 0, bytesRead).order(ByteOrder.LITTLE_ENDIAN)
        var pos = 0
        for (f in 0 until actualFrames) {
            var left = 0f
            var right = 0f
            for (ch in 0 until channels) {
                val sample = when {
                    audioFormat == 3 && bitsPerSample == 32 -> bb.getFloat(pos)
                    bitsPerSample == 16 -> bb.getShort(pos).toFloat() / 32768f
                    bitsPerSample == 24 -> {
                        val b0 = rawScratch[pos].toInt() and 0xFF
                        val b1 = rawScratch[pos + 1].toInt() and 0xFF
                        val b2 = rawScratch[pos + 2].toInt()
                        ((b2 shl 16) or (b1 shl 8) or b0).toFloat() / 8388608f
                    }
                    bitsPerSample == 32 -> bb.getInt(pos).toFloat() / 2147483648f
                    else -> 0f
                }
                pos += bytesPerSample
                if (ch == 0) left = sample else right = sample
            }
            if (channels == 1) right = left
            outStereo[f * 2] = if (left.isFinite()) left else 0f
            outStereo[f * 2 + 1] = if (right.isFinite()) right else 0f
        }
        return actualFrames
    }

    override fun close() {
        try {
            inputStream.close()
        } catch (_: Throwable) {
        }
    }
}

/**
 * Bounded-memory streaming decoder for FLAC, MP3, M4A/AAC, OGG via Android MediaExtractor + MediaCodec.
 */
class MediaCodecStreamingSource(
    context: Context,
    uri: Uri,
    override val sourceName: String
) : MasteringAudioStream {

    override var sampleRate: Int = 48000
        private set
    override var channels: Int = 2
        private set
    override var estimatedTotalFrames: Long = 0L
        private set

    private val extractor = MediaExtractor()
    private var codec: MediaCodec? = null
    private var pcmEncoding = AudioFormat.ENCODING_PCM_16BIT
    private var inputEos = false
    private var outputEos = false
    private val info = MediaCodec.BufferInfo()

    // Small internal FIFO of decoded stereo interleaved floats
    private var fifo = FloatArray(16384 * 2)
    private var fifoRead = 0
    private var fifoWrite = 0

    init {
        try {
            extractor.setDataSource(context, uri, null)
            var audioTrack = -1
            var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val tf = extractor.getTrackFormat(i)
                val mime = tf.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/")) {
                    audioTrack = i
                    format = tf
                    break
                }
            }
            require(audioTrack >= 0 && format != null) { "Aucune piste audio détectée dans ce fichier." }
            extractor.selectTrack(audioTrack)
            val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
            sampleRate = if (format.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                format.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceIn(8000, 192000)
            } else 48000
            channels = if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                format.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceIn(1, 8)
            } else 2
            if (format.containsKey(MediaFormat.KEY_DURATION)) {
                val durUs = format.getLong(MediaFormat.KEY_DURATION)
                estimatedTotalFrames = (durUs * sampleRate) / 1_000_000L
            }
            codec = MediaCodec.createDecoderByType(mime).also {
                it.configure(format, null, null, 0)
                it.start()
            }
        } catch (t: Throwable) {
            close()
            throw t
        }
    }

    override fun readBlock(outStereo: FloatArray, maxFrames: Int): Int {
        val activeCodec = codec ?: return 0
        val neededFloats = maxFrames * 2

        while (fifoWrite - fifoRead < neededFloats && !outputEos) {
            if (!inputEos) {
                val inIdx = activeCodec.dequeueInputBuffer(10_000L)
                if (inIdx >= 0) {
                    val inBuf = activeCodec.getInputBuffer(inIdx)
                    if (inBuf != null) {
                        val read = extractor.readSampleData(inBuf, 0)
                        if (read < 0) {
                            activeCodec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputEos = true
                        } else {
                            activeCodec.queueInputBuffer(inIdx, 0, read, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
            }

            val outIdx = activeCodec.dequeueOutputBuffer(info, 10_000L)
            when {
                outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    val outFmt = activeCodec.outputFormat
                    if (outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                        sampleRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceIn(8000, 192000)
                    }
                    if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                        channels = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceIn(1, 8)
                    }
                    if (outFmt.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                        pcmEncoding = outFmt.getInteger(MediaFormat.KEY_PCM_ENCODING)
                    }
                }
                outIdx >= 0 -> {
                    val decBuf = activeCodec.getOutputBuffer(outIdx)
                    if (decBuf != null && info.size > 0) {
                        decBuf.position(info.offset)
                        decBuf.limit(info.offset + info.size)
                        val chunk = decBuf.order(ByteOrder.LITTLE_ENDIAN)
                        val isFloat = pcmEncoding == AudioFormat.ENCODING_PCM_FLOAT
                        val bytesPerSample = if (isFloat) 4 else 2
                        val chCount = channels.coerceAtLeast(1)
                        val chunkFrames = (info.size / bytesPerSample) / chCount
                        ensureFifoSpace(chunkFrames * 2)

                        for (f in 0 until chunkFrames) {
                            var l = 0f
                            var r = 0f
                            for (c in 0 until chCount) {
                                val s = if (isFloat) chunk.float else chunk.short.toFloat() / 32768f
                                if (c == 0) l = s else if (c == 1) r = s
                            }
                            if (chCount == 1) r = l
                            fifo[fifoWrite++] = if (l.isFinite()) l else 0f
                            fifo[fifoWrite++] = if (r.isFinite()) r else 0f
                        }
                    }
                    activeCodec.releaseOutputBuffer(outIdx, false)
                    if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        outputEos = true
                    }
                }
            }
        }

        val availFloats = fifoWrite - fifoRead
        if (availFloats <= 1) return 0
        val framesToCopy = minOf(maxFrames, availFloats / 2)
        val floatsToCopy = framesToCopy * 2
        System.arraycopy(fifo, fifoRead, outStereo, 0, floatsToCopy)
        fifoRead += floatsToCopy
        if (fifoRead == fifoWrite) {
            fifoRead = 0
            fifoWrite = 0
        }
        return framesToCopy
    }

    private fun ensureFifoSpace(additionalFloats: Int) {
        val avail = fifoWrite - fifoRead
        if (fifoRead > 0 && fifoWrite + additionalFloats > fifo.size) {
            System.arraycopy(fifo, fifoRead, fifo, 0, avail)
            fifoRead = 0
            fifoWrite = avail
        }
        if (fifoWrite + additionalFloats > fifo.size) {
            val nextSize = maxOf(fifo.size * 2, fifoWrite + additionalFloats)
            fifo = fifo.copyOf(nextSize)
        }
    }

    override fun close() {
        try { codec?.stop() } catch (_: Throwable) {}
        try { codec?.release() } catch (_: Throwable) {}
        codec = null
        try { extractor.release() } catch (_: Throwable) {}
    }
}

/**
 * In-memory stereo stream for synthetic EBU Tech 3341 unit tests.
 */
class InMemoryStereoStream(
    private val stereoPcm: FloatArray,
    override val sampleRate: Int = 48000,
    override val sourceName: String = "Signal de test"
) : MasteringAudioStream {
    override val channels: Int = 2
    override val estimatedTotalFrames: Long = (stereoPcm.size / 2).toLong()
    private var cursorFrames = 0

    override fun readBlock(outStereo: FloatArray, maxFrames: Int): Int {
        val total = stereoPcm.size / 2
        val remaining = total - cursorFrames
        if (remaining <= 0) return 0
        val count = minOf(maxFrames, remaining)
        System.arraycopy(stereoPcm, cursorFrames * 2, outStereo, 0, count * 2)
        cursorFrames += count
        return count
    }

    override fun close() {}
}

/**
 * Computes frame length for a given bar count on a PulseForge project.
 */
object MasteringSourceHelper {
    fun projectFrames(project: PulseForgeProject, bars: Int, sampleRate: Int = 48000): Int {
        val safeBars = bars.coerceIn(1, 16)
        val beatsPerBar = project.timeSignature.numerator.coerceIn(2, 8)
        val secPerBeat = 60.0 / project.bpm.coerceIn(40f, 240f).toDouble()
        val tail = if (project.masterFx.reverbEnabled || project.masterFx.delayEnabled) 0.45 else 0.05
        val durationSec = safeBars * beatsPerBar * secPerBeat + tail
        return (durationSec * sampleRate).toInt().coerceIn(sampleRate / 2, sampleRate * 120)
    }

    fun soloProjectForStem(project: PulseForgeProject, channelId: String): PulseForgeProject =
        project.copy(
            channels = project.channels.map { ch ->
                ch.copy(muted = ch.id != channelId, solo = ch.id == channelId)
            }
        )

    fun openFileStream(context: Context, uri: Uri, displayName: String): MasteringAudioStream {
        val mime = context.contentResolver.getType(uri)?.lowercase().orEmpty()
        val lower = displayName.lowercase()
        val isWav = mime.contains("wav") || lower.endsWith(".wav") || uri.toString().lowercase().endsWith(".wav")
        if (isWav) {
            val stream = context.contentResolver.openInputStream(uri)
                ?: throw IllegalStateException("Impossible d'ouvrir le fichier sélectionné.")
            return try {
                WavStreamingSource(stream, displayName)
            } catch (_: Throwable) {
                try { stream.close() } catch (_: Throwable) {}
                MediaCodecStreamingSource(context, uri, displayName)
            }
        }
        return MediaCodecStreamingSource(context, uri, displayName)
    }

    /**
     * Convenience wrapper to analyze a PulseForge project via streaming offline rendering.
     */
    fun analyzeProject(
        project: PulseForgeProject,
        source: MasteringSource,
        target: MasteringTarget,
        sampleRate: Int = 48000,
        isCancelled: () -> Boolean = { false },
        onProgress: (Float, String) -> Unit = { _, _ -> }
    ): MasteringAnalysis {
        val (effectiveProject, bars, label) = when (source) {
            is MasteringSource.ProjectMaster -> Triple(project, source.bars, "Master (${source.bars} mes.)")
            is MasteringSource.ProjectStem -> Triple(
                soloProjectForStem(project, source.channelId),
                source.bars,
                "Stem ${source.channelName} (${source.bars} mes.)"
            )
            is MasteringSource.ImportedFile -> error("Utilisez openFileStream pour un fichier importé.")
        }
        val totalFrames = projectFrames(effectiveProject, bars, sampleRate)
        val analyzer = MasteringAnalyzer(sampleRate = sampleRate, sourceName = label, target = target)
        onProgress(0.05f, "Rendu et analyse BS.1770-5…")
        PulseAudioEngine.renderOfflineStreaming(
            project = effectiveProject,
            totalFrames = totalFrames,
            sampleRate = sampleRate,
            blockSize = 2048,
            isCancelled = isCancelled,
            onBlock = { buf, frameCount, done, total ->
                analyzer.processBlock(buf, frameCount)
                val frac = 0.05f + 0.85f * (done.toFloat() / total.coerceAtLeast(1).toFloat())
                onProgress(frac, "Analyse par blocs (${(frac * 100).toInt()} %)")
            }
        )
        onProgress(0.94f, "Calcul des diagnostics…")
        return analyzer.finalizeAnalysis()
    }
}
