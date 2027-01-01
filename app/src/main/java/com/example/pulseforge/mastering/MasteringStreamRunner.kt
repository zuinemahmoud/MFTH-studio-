package com.example.pulseforge.mastering

import android.app.Application
import android.net.Uri
import com.example.pulseforge.audio.ArrangerAudioRenderer
import com.example.pulseforge.audio.ArrangerClock
import com.example.pulseforge.audio.PulseAudioEngine
import com.example.pulseforge.files.AudioFileDecoder
import com.example.pulseforge.model.ArrangerState
import com.example.pulseforge.model.PlaybackScope
import com.example.pulseforge.model.PulseForgeProject
import com.example.pulseforge.model.SampleBuffer
import com.example.pulseforge.sequencer.SongRenderPlan
import java.io.File

/**
 * Streaming analysis & non-destructive DSP rendering helpers extracted from [MasteringViewModel].
 */
internal object MasteringStreamRunner {

    data class RenderedMaster(val buffer: SampleBuffer, val maxGrDb: Double)

    data class AnalysisBundle(
        val previewBuffer: SampleBuffer,
        val analysis: MasteringAnalysis
    )

    fun renderWithConfig(
        source: SampleBuffer,
        chain: MasteringChain,
        cleanupIn: CleanupSettings,
        enrichmentIn: EnrichmentSettings,
        audiblePreviewTag: Boolean,
        highQuality: Boolean,
        forExport: Boolean = false
    ): RenderedMaster {
        val orig = source.ensureStereo()
        val cleanupCfg = if (forExport) cleanupIn.copy(deltaListenModule = null) else cleanupIn
        val cleaned = MasteringCleanupDsp.process(orig, cleanupCfg)
        if (!forExport && cleanupCfg.deltaListenModule != null) {
            return RenderedMaster(cleaned, 0.0)
        }
        val enriched = MasteringEnrichmentDsp.process(cleaned, enrichmentIn)
        val sr = enriched.sampleRate
        val frames = enriched.frameCount
        val dsp = MasteringDspChain(sr, highQuality = highQuality).apply { configure(chain) }
        val latency = dsp.latencyFrames
        val padded = FloatArray((frames + latency) * 2)
        System.arraycopy(enriched.interleavedPcm, 0, padded, 0, enriched.interleavedPcm.size)
        dsp.processBlock(padded, frames + latency)
        val aligned = FloatArray(frames * 2)
        System.arraycopy(padded, latency * 2, aligned, 0, frames * 2)
        val outBuf = SampleBuffer(sr, 2, aligned)
        val finalBuf = if (!forExport && audiblePreviewTag) {
            MasteringWatermark.applyAudiblePreviewTag(outBuf)
        } else outBuf
        return RenderedMaster(finalBuf, dsp.maxLimiterReductionDb)
    }

    fun analyzeProjectSource(
        project: PulseForgeProject,
        source: MasteringSource,
        target: MasteringTarget,
        sampleCache: Map<String, SampleBuffer> = emptyMap(),
        isCancelled: () -> Boolean,
        onProgress: (Float, String) -> Unit
    ): AnalysisBundle {
        val (effectiveProject, bars, label) = when (source) {
            is MasteringSource.ProjectMaster -> Triple(project, source.bars, "Master (${source.bars} mes.)")
            is MasteringSource.ProjectStem -> Triple(
                MasteringSourceHelper.soloProjectForStem(project, source.channelId),
                source.bars,
                "Stem ${source.channelName} (${source.bars} mes.)"
            )
            is MasteringSource.ImportedFile -> error("Source invalide")
        }
        val sr = 48000
        val isArrangerRender = effectiveProject.playbackScope == PlaybackScope.ARRANGER && source is MasteringSource.ProjectMaster
        val isSongRender = !isArrangerRender && effectiveProject.playbackScope == PlaybackScope.SONG && effectiveProject.songArrangement.isNotEmpty()
        val totalFrames = when {
            isArrangerRender -> {
                val arr = effectiveProject.resolvedArrangement()
                val totalTicks = arr.effectiveTotalBars().toLong() * ArrangerState.ticksPerBar(effectiveProject.timeSignature)
                ArrangerClock.totalSongFrames(totalTicks, effectiveProject.bpm.toDouble(), sr)
                    .coerceAtMost(sr.toLong() * 600L)
                    .toInt()
            }
            isSongRender -> SongRenderPlan.totalSongFrames(effectiveProject, sr)
            else -> MasteringSourceHelper.projectFrames(effectiveProject, bars, sr)
        }
        val maxPreviewFrames = sr * 16
        val previewFramesCap = minOf(totalFrames, maxPreviewFrames)
        val previewArr = FloatArray(previewFramesCap * 2)
        var previewCursor = 0

        val analyzerLabel = when {
            isArrangerRender -> "$label · Arrangeur"
            isSongRender -> "$label · Song"
            else -> label
        }
        val analyzer = MasteringAnalyzer(sr, analyzerLabel, target)
        val blockHandler: (FloatArray, Int, Int, Int) -> Unit = { buf, frameCount, done, total ->
            analyzer.processBlock(buf, frameCount)
            val copyFrames = minOf(frameCount, previewFramesCap - previewCursor)
            if (copyFrames > 0) {
                System.arraycopy(buf, 0, previewArr, previewCursor * 2, copyFrames * 2)
                previewCursor += copyFrames
            }
            val frac = 0.05f + 0.85f * (done.toFloat() / total.coerceAtLeast(1))
            onProgress(frac, "Analyse par blocs (${(frac * 100).toInt()} %)")
        }
        when {
            isArrangerRender -> ArrangerAudioRenderer.renderOfflineArrangerStreaming(
                project = effectiveProject,
                sampleRate = sr,
                blockSize = 2048,
                sampleCache = sampleCache,
                isCancelled = isCancelled,
                onBlock = blockHandler
            )
            isSongRender -> PulseAudioEngine.renderOfflineSongStreaming(
                project = effectiveProject,
                sampleRate = sr,
                blockSize = 2048,
                isCancelled = isCancelled,
                onBlock = blockHandler
            )
            else -> PulseAudioEngine.renderOfflineStreaming(
                project = effectiveProject,
                totalFrames = totalFrames,
                sampleRate = sr,
                blockSize = 2048,
                isCancelled = isCancelled,
                onBlock = blockHandler
            )
        }
        return AnalysisBundle(
            previewBuffer = SampleBuffer(sr, 2, previewArr.copyOf(previewCursor * 2)),
            analysis = analyzer.finalizeAnalysis()
        )
    }

    fun analyzeFileSource(
        app: Application,
        uri: Uri,
        displayName: String,
        target: MasteringTarget,
        maxPreviewSec: Int = 16,
        isCancelled: () -> Boolean,
        onProgress: (Float, String) -> Unit
    ): AnalysisBundle {
        var stream: MasteringAudioStream? = null
        try {
            stream = MasteringSourceHelper.openFileStream(app, uri, displayName)
            val sr = stream.sampleRate
            val analyzer = MasteringAnalyzer(sr, displayName, target)
            val block = FloatArray(4096 * 2)
            val maxPreviewFrames = sr * maxPreviewSec
            val previewArr = FloatArray(maxPreviewFrames * 2)
            var previewCursor = 0
            var framesReadTotal = 0L
            val estimated = stream.estimatedTotalFrames.coerceAtLeast(1L)

            while (!isCancelled()) {
                val frames = stream.readBlock(block, 4096)
                if (frames <= 0) break
                analyzer.processBlock(block, frames)
                val copyFrames = minOf(frames, maxPreviewFrames - previewCursor)
                if (copyFrames > 0) {
                    System.arraycopy(block, 0, previewArr, previewCursor * 2, copyFrames * 2)
                    previewCursor += copyFrames
                }
                framesReadTotal += frames
                val frac = if (stream.estimatedTotalFrames > 0L) {
                    (0.05f + 0.88f * (framesReadTotal.toFloat() / estimated.toFloat())).coerceIn(0.05f, 0.93f)
                } else 0.5f
                onProgress(frac, "Analyse par blocs (${(frac * 100).toInt()} %)")
            }
            require(framesReadTotal > 0L) { "Fichier audio vide ou non décodable." }
            return AnalysisBundle(
                previewBuffer = SampleBuffer(sr, 2, previewArr.copyOf(previewCursor * 2)),
                analysis = analyzer.finalizeAnalysis()
            )
        } finally {
            try { stream?.close() } catch (_: Throwable) {}
        }
    }

    fun buildAlbumTrackFromFile(
        app: Application,
        uri: Uri,
        target: MasteringTarget,
        isCancelled: () -> Boolean
    ): Pair<AlbumTrackItem, AcousticFingerprint> {
        val name = AudioFileDecoder.queryDisplayName(app, uri)
        val bundle = analyzeFileSource(
            app = app,
            uri = uri,
            displayName = name,
            target = target,
            maxPreviewSec = 12,
            isCancelled = isCancelled,
            onProgress = { _, _ -> }
        )
        val fp = MasteringFingerprintAndLookup.computeFingerprint(bundle.previewBuffer)
        val id = "alb_${System.currentTimeMillis()}"
        val item = AlbumTrackItem(
            id = id,
            name = name.substringBeforeLast('.'),
            integratedLufs = bundle.analysis.loudness.integratedLufs,
            truePeakDbTp = bundle.analysis.levels.truePeakDbTp,
            centroidHz = bundle.analysis.spectrum.centroidHz,
            durationSec = bundle.analysis.durationSeconds,
            tags = AudioTags(title = name.substringBeforeLast('.')),
            fingerprintHashCount = fp.subFingerprints.size
        )
        return item to fp
    }

    suspend fun buildAiProposal(
        prompt: String,
        srcBuf: SampleBuffer,
        baseAna: MasteringAnalysis,
        project: PulseForgeProject,
        curTarget: MasteringTarget,
        curChain: MasteringChain,
        curCleanup: CleanupSettings,
        curEnrich: EnrichmentSettings,
        allTargets: List<MasteringTarget>,
        hasReference: Boolean,
        matchDeltas: List<Double>?,
        remoteRunner: (suspend (String, String, (String) -> Unit) -> Result<Pair<String, String>>)?,
        onProgress: (String) -> Unit
    ): Pair<MasteringAiProposal, List<MixReturnSuggestion>> {
        val learnedNoiseDb = MasteringCleanupDsp.learnNoiseProfileDb(srcBuf)
        val compactCtx = MasteringAiEngine.buildCompactJsonContext(
            analysis = baseAna,
            target = curTarget,
            chain = curChain,
            hasReference = hasReference,
            project = project
        )
        val userMsg = "Mesures locales (JSON compact, aucun audio) :\n$compactCtx\nDemande utilisateur : $prompt"

        val remotePlan = if (remoteRunner != null) {
            val res = remoteRunner(MasteringAiEngine.SYSTEM_PROMPT, userMsg, onProgress)
            res.getOrNull()?.let { (label, body) ->
                MasteringAiEngine.parseLlmActionPlan(body, label).getOrNull()
            }
        } else null

        val plan = remotePlan ?: MasteringAiEngine.generateLocalPlan(
            prompt = prompt,
            analysis = baseAna,
            target = curTarget,
            hasReference = hasReference
        )

        val applied = MasteringAiEngine.applyActionPlan(
            plan = plan,
            baseChain = curChain,
            baseCleanup = curCleanup,
            baseEnrichment = curEnrich,
            availableTargets = allTargets,
            baseTarget = curTarget,
            matchEqDeltas = matchDeltas,
            sourceNoiseFloorDb = learnedNoiseDb
        )

        val propCleanup = applied.second.copy(deltaListenModule = null)
        val propEnrich = applied.third
        val propTarget = applied.fourth

        onProgress("Boucle locale de convergence LUFS (max 5 itérations)…")
        val loop = MasteringAiEngine.runIterativeGainLoop(
            startChain = applied.first,
            target = propTarget,
            measureCandidate = { candChain ->
                val r = renderWithConfig(srcBuf, candChain, propCleanup, propEnrich, false, highQuality = false, forExport = true)
                val an = MasteringAnalyzer(r.buffer.sampleRate, "Candidat IA", propTarget)
                an.processBlock(r.buffer.interleavedPcm, r.buffer.frameCount)
                val f = an.finalizeAnalysis()
                MasteringAiEngine.IterationMeasurement(
                    integratedLufs = f.loudness.integratedLufs,
                    truePeakDbTp = f.levels.truePeakDbTp,
                    plrDb = f.levels.plrDb,
                    maxLimiterGrDb = r.maxGrDb
                )
            }
        )

        val mixReturns = MasteringAiEngine.analyzeMixReturnSuggestions(baseAna, project)
        val proposal = MasteringAiProposal(
            id = "prop_${System.currentTimeMillis()}",
            sourceLabel = plan.sourceLabel,
            summary = plan.summary,
            explanations = plan.explanations,
            proposedChain = loop.finalChain,
            proposedCleanup = propCleanup,
            proposedEnrichment = propEnrich,
            proposedTarget = propTarget,
            mixReturns = mixReturns,
            guardrails = loop.guardrails,
            iterations = loop.iterations,
            computedExactGainDb = loop.finalChain.inputGainDb - curChain.inputGainDb,
            beforeLufs = baseAna.loudness.integratedLufs,
            afterLufs = loop.finalMeasurement.integratedLufs,
            beforeTruePeakDbTp = baseAna.levels.truePeakDbTp,
            afterTruePeakDbTp = loop.finalMeasurement.truePeakDbTp,
            afterPlrDb = loop.finalMeasurement.plrDb,
            afterMaxGrDb = loop.finalMeasurement.maxLimiterGrDb,
            rejectedActionsCount = plan.rejectedCount
        )
        return proposal to mixReturns
    }

    fun exportSingleFormatBytes(
        app: Application,
        wmBuffer: SampleBuffer,
        format: MasteringExportFormat,
        sampleRate: Int,
        tags: AudioTags
    ): Result<ByteArray> = MasteringExporter.exportToBytes(app, wmBuffer, format, sampleRate).map { raw ->
        if (format == MasteringExportFormat.WAV_16 || format == MasteringExportFormat.WAV_24) {
            MasteringTagsAndIds.writeWavInfoTags(raw, tags)
        } else raw
    }

    fun exportBatchFiles(
        app: Application,
        wmBuffer: SampleBuffer,
        sourceDisplayName: String,
        formats: Set<MasteringExportFormat>,
        sampleRate: Int,
        tags: AudioTags,
        onProgress: (Int, Int) -> Unit
    ): List<String> {
        val dir = File(app.filesDir, "masters").apply { mkdirs() }
        val safe = sourceDisplayName.lowercase().replace(Regex("[^a-z0-9_-]"), "_").take(20).ifBlank { "master" }
        var done = 0
        val saved = mutableListOf<String>()
        for (fmt in formats) {
            exportSingleFormatBytes(app, wmBuffer, fmt, sampleRate, tags).onSuccess { bytes ->
                val file = File(dir, "${safe}_${sampleRate}_${fmt.name.lowercase()}.${fmt.extension}")
                file.writeBytes(bytes)
                saved += file.name
            }
            done++
            onProgress(done, formats.size)
        }
        return saved
    }
}
