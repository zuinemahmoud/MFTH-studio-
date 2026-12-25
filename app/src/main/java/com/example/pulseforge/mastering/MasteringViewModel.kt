package com.example.pulseforge.mastering

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.pulseforge.audio.PulseAudioEngine
import com.example.pulseforge.files.AudioFileDecoder
import com.example.pulseforge.model.PulseForgeProject
import com.example.pulseforge.model.SampleBuffer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Coordinates non-destructive Mastering M1 + M2:
 * - Streaming source analysis (BS.1770-5, EBU Tech 3342, 4x True Peak)
 * - Processing chain (8-band EQ, Tilt/Match, LR4 Multiband, Bus Comp, Transients, Soft Clip, Lookahead Limiter)
 * - 13 styles + custom styles, Undo/Redo, Version Snapshots
 * - Editable platforms catalog + "Vérifier toutes les plateformes"
 * - Latency-compensated A/B player + platform-normalized listening
 * - High-quality export (WAV 16 TPDF, WAV 24, FLAC, M4A AAC, 44.1/48 kHz) & AAC codec preview
 */
class MasteringViewModel(application: Application) : AndroidViewModel(application) {

    private val targetsRepo = MasteringTargetsRepository(application)
    private val stylesRepo = MasteringStylesRepository(application)
    private val abPlayer = MasteringAbPlayer()

    private val _selectedSource = MutableStateFlow<MasteringSource>(MasteringSource.ProjectMaster(bars = 4))
    val selectedSource: StateFlow<MasteringSource> = _selectedSource.asStateFlow()

    private val _projectBars = MutableStateFlow(4)
    val projectBars: StateFlow<Int> = _projectBars.asStateFlow()

    private val _targets = MutableStateFlow<List<MasteringTarget>>(targetsRepo.loadTargets())
    val targets: StateFlow<List<MasteringTarget>> = _targets.asStateFlow()

    private val _target = MutableStateFlow(_targets.value.firstOrNull() ?: MasteringTarget.STREAMING_DEFAULT)
    val target: StateFlow<MasteringTarget> = _target.asStateFlow()

    private val _styles = MutableStateFlow<List<MasteringStylePreset>>(stylesRepo.loadAllStyles())
    val styles: StateFlow<List<MasteringStylePreset>> = _styles.asStateFlow()

    private val _chain = MutableStateFlow(MasteringStylesCatalog.BUILT_IN_STYLES.first().chain)
    val chain: StateFlow<MasteringChain> = _chain.asStateFlow()

    private val undoStack = ArrayDeque<MasteringChain>()
    private val redoStack = ArrayDeque<MasteringChain>()
    private val _canUndo = MutableStateFlow(false)
    val canUndo: StateFlow<Boolean> = _canUndo.asStateFlow()
    private val _canRedo = MutableStateFlow(false)
    val canRedo: StateFlow<Boolean> = _canRedo.asStateFlow()

    private val _versions = MutableStateFlow<List<MasteringVersionSnapshot>>(emptyList())
    val versions: StateFlow<List<MasteringVersionSnapshot>> = _versions.asStateFlow()

    private val _analysis = MutableStateFlow<MasteringAnalysis?>(null)
    val analysis: StateFlow<MasteringAnalysis?> = _analysis.asStateFlow()

    private val _masteredAnalysis = MutableStateFlow<MasteringAnalysis?>(null)
    val masteredAnalysis: StateFlow<MasteringAnalysis?> = _masteredAnalysis.asStateFlow()

    private val _maxLimiterGrDb = MutableStateFlow(0.0)
    val maxLimiterGrDb: StateFlow<Double> = _maxLimiterGrDb.asStateFlow()

    private val _platformRows = MutableStateFlow<List<PlatformCheckRow>>(emptyList())
    val platformRows: StateFlow<List<PlatformCheckRow>> = _platformRows.asStateFlow()

    private val _progress = MutableStateFlow(MasteringProgress())
    val progress: StateFlow<MasteringProgress> = _progress.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    // Bounded preview audio buffers (max 16 s stereo float32) for latency-compensated A/B listening
    private var sourcePreviewBuffer: SampleBuffer? = null
    private var masteredPreviewBuffer: SampleBuffer? = null

    private val _isAbPlaying = MutableStateFlow(false)
    val isAbPlaying: StateFlow<Boolean> = _isAbPlaying.asStateFlow()
    private val _listenMaster = MutableStateFlow(true)
    val listenMaster: StateFlow<Boolean> = _listenMaster.asStateFlow()
    private val _previewGainDb = MutableStateFlow(0.0)
    val previewGainDb: StateFlow<Double> = _previewGainDb.asStateFlow()
    private val _highQualityMode = MutableStateFlow(false)
    val highQualityMode: StateFlow<Boolean> = _highQualityMode.asStateFlow()
    private val _codecPreview = MutableStateFlow<CodecPreviewResult?>(null)
    val codecPreview: StateFlow<CodecPreviewResult?> = _codecPreview.asStateFlow()

    private var activeJob: Job? = null
    private var renderJob: Job? = null

    fun selectMasterSource() {
        _selectedSource.value = MasteringSource.ProjectMaster(bars = _projectBars.value)
    }

    fun selectStemSource(channelId: String, channelName: String) {
        _selectedSource.value = MasteringSource.ProjectStem(channelId, channelName, _projectBars.value)
    }

    fun selectProjectBars(bars: Int) {
        val safe = when {
            bars <= 2 -> 2
            bars <= 4 -> 4
            else -> 8
        }
        _projectBars.value = safe
        _selectedSource.value = when (val cur = _selectedSource.value) {
            is MasteringSource.ProjectMaster -> cur.copy(bars = safe)
            is MasteringSource.ProjectStem -> cur.copy(bars = safe)
            is MasteringSource.ImportedFile -> cur
        }
    }

    fun selectTarget(target: MasteringTarget) {
        _target.value = target
        updateChain(recordUndo = true) {
            it.copy(limiter = it.limiter.copy(ceilingDbTp = target.maxTruePeakDbTp.coerceIn(-6.0, -0.1)))
        }
        recomputePlatformRows()
    }

    fun importTargetsJson(rawJson: String) {
        targetsRepo.importTargetsJson(rawJson).fold(
            onSuccess = { list ->
                _targets.value = list
                _statusMessage.value = "${list.size} cibles importées avec succès."
                recomputePlatformRows()
            },
            onFailure = { err ->
                _statusMessage.value = "Import cibles échoué : ${err.message}"
            }
        )
    }

    fun resetTargets() {
        _targets.value = targetsRepo.resetToBundled()
        _target.value = _targets.value.firstOrNull() ?: MasteringTarget.STREAMING_DEFAULT
        _statusMessage.value = "Cibles réinitialisées."
        recomputePlatformRows()
    }

    fun applyStyle(preset: MasteringStylePreset) {
        pushUndo()
        val autoGain = if (preset.chain.autoGainEnabled) computeAutoGainDb() else preset.chain.inputGainDb
        val next = preset.chain.copy(
            styleId = preset.id,
            inputGainDb = autoGain,
            limiter = preset.chain.limiter.copy(ceilingDbTp = _target.value.maxTruePeakDbTp.coerceIn(-6.0, -0.1))
        )
        _chain.value = next
        _statusMessage.value = "Style « ${preset.name} » appliqué."
        renderMasteredPreview()
    }

    fun saveCustomStyle(name: String) {
        _styles.value = stylesRepo.saveCustomStyle(name, _chain.value)
        _statusMessage.value = "Style personnel « ${name.ifBlank { "Mon Style" }} » enregistré."
    }

    fun deleteCustomStyle(id: String) {
        _styles.value = stylesRepo.deleteCustomStyle(id)
    }

    fun updateChain(recordUndo: Boolean = true, transform: (MasteringChain) -> MasteringChain) {
        if (recordUndo) pushUndo()
        _chain.value = transform(_chain.value)
        renderMasteredPreview()
    }

    fun setHighQualityMode(hq: Boolean) {
        _highQualityMode.value = hq
        renderMasteredPreview()
    }

    fun undo() {
        val prev = undoStack.removeLastOrNull() ?: return
        redoStack.addLast(_chain.value)
        _chain.value = prev
        syncUndoFlags()
        renderMasteredPreview()
    }

    fun redo() {
        val next = redoStack.removeLastOrNull() ?: return
        undoStack.addLast(_chain.value)
        _chain.value = next
        syncUndoFlags()
        renderMasteredPreview()
    }

    fun saveVersionSnapshot(label: String = "") {
        val mast = _masteredAnalysis.value ?: _analysis.value
        val nextIdx = _versions.value.size + 1
        val snap = MasteringVersionSnapshot(
            id = "v_${System.currentTimeMillis()}",
            label = label.ifBlank { "Version $nextIdx (${_chain.value.styleId})" },
            timestampMs = System.currentTimeMillis(),
            chain = _chain.value,
            integratedLufs = mast?.loudness?.integratedLufs,
            truePeakDbTp = mast?.levels?.truePeakDbTp,
            maxGainReductionDb = _maxLimiterGrDb.value
        )
        _versions.value = (listOf(snap) + _versions.value).take(16)
        _statusMessage.value = "Version « ${snap.label} » sauvegardée."
    }

    fun restoreVersion(snapshot: MasteringVersionSnapshot) {
        pushUndo()
        _chain.value = snapshot.chain
        _statusMessage.value = "Version « ${snapshot.label} » restaurée."
        renderMasteredPreview()
    }

    fun toggleAbPlayback(preferMaster: Boolean? = null) {
        if (preferMaster != null) {
            _listenMaster.value = preferMaster
            abPlayer.listenMaster = preferMaster
        }
        if (abPlayer.isPlaying && preferMaster == null) {
            stopAbPlayback()
            return
        }
        if (abPlayer.isPlaying) return
        val orig = sourcePreviewBuffer ?: return
        val mast = masteredPreviewBuffer ?: orig
        abPlayer.listenMaster = _listenMaster.value
        abPlayer.playbackGainDb = _previewGainDb.value
        _isAbPlaying.value = true
        abPlayer.start(orig, mast) {
            _isAbPlaying.value = false
        }
    }

    fun listenAtPlatformGain(row: PlatformCheckRow) {
        _previewGainDb.value = row.platformGainDb
        abPlayer.playbackGainDb = row.platformGainDb
        _statusMessage.value = "Écoute normalisée ${row.target.name} (${fmt1(row.platformGainDb)} dB)."
        if (!abPlayer.isPlaying) toggleAbPlayback(preferMaster = true)
    }

    fun resetPreviewGain() {
        _previewGainDb.value = 0.0
        abPlayer.playbackGainDb = 0.0
    }

    fun stopAbPlayback() {
        abPlayer.stop()
        _isAbPlaying.value = false
    }

    fun importFileAndAnalyze(uri: Uri) {
        val ctx = getApplication<Application>()
        val name = AudioFileDecoder.queryDisplayName(ctx, uri)
        _selectedSource.value = MasteringSource.ImportedFile(uri.toString(), name)
        runFileAnalysis(uri, name)
    }

    fun analyzeCurrentSource(project: PulseForgeProject) {
        when (val src = _selectedSource.value) {
            is MasteringSource.ImportedFile -> {
                val uri = runCatching { Uri.parse(src.uriString) }.getOrNull()
                if (uri != null) runFileAnalysis(uri, src.fileName)
            }
            is MasteringSource.ProjectMaster,
            is MasteringSource.ProjectStem -> runProjectAnalysis(project, src)
        }
    }

    fun cancelAnalysis() {
        activeJob?.cancel()
        activeJob = null
        _progress.value = MasteringProgress(isRunning = false, fraction = 0f, stageLabel = "Analyse annulée")
    }

    fun clearError() {
        _progress.value = _progress.value.copy(errorMessage = null)
    }

    fun clearStatus() {
        _statusMessage.value = null
    }

    fun runCodecPreview() {
        val buf = masteredPreviewBuffer ?: sourcePreviewBuffer ?: return
        _statusMessage.value = "Aperçu codec AAC en cours…"
        viewModelScope.launch(Dispatchers.IO) {
            val res = MasteringExporter.runAacCodecPreview(getApplication(), buf)
            withContext(Dispatchers.Main) {
                res.fold(
                    onSuccess = {
                        _codecPreview.value = it
                        _statusMessage.value = it.message
                    },
                    onFailure = {
                        _statusMessage.value = "Aperçu codec impossible : ${it.message}"
                    }
                )
            }
        }
    }

    /**
     * Renders current mastering chain in high-quality mode and exports one or more formats.
     */
    fun exportSingleFormat(
        format: MasteringExportFormat,
        sampleRate: Int,
        onBytesReady: (ByteArray) -> Unit
    ) {
        val orig = sourcePreviewBuffer ?: return
        _progress.value = MasteringProgress(true, 0.2f, "Rendu haute qualité (${format.label})…")
        viewModelScope.launch(Dispatchers.IO) {
            val processed = renderWithChain(orig, _chain.value, highQuality = true)
            _progress.value = MasteringProgress(true, 0.65f, "Encodage ${format.extension.uppercase()} ${sampleRate / 1000} kHz…")
            val res = MasteringExporter.exportToBytes(getApplication(), processed.buffer, format, sampleRate)
            withContext(Dispatchers.Main) {
                _progress.value = MasteringProgress(false, 1f, "Export terminé")
                res.fold(
                    onSuccess = onBytesReady,
                    onFailure = { _statusMessage.value = "Export échoué : ${it.message}" }
                )
            }
        }
    }

    fun exportBatchToAppStorage(formats: Set<MasteringExportFormat>, sampleRate: Int) {
        val orig = sourcePreviewBuffer ?: return
        if (formats.isEmpty()) return
        val ctx = getApplication<Application>()
        _progress.value = MasteringProgress(true, 0.1f, "Export multiple (${formats.size} formats)…")
        viewModelScope.launch(Dispatchers.IO) {
            val processed = renderWithChain(orig, _chain.value, highQuality = true)
            val dir = File(ctx.filesDir, "masters").apply { mkdirs() }
            val safe = _selectedSource.value.displayName.lowercase().replace(Regex("[^a-z0-9_-]"), "_").take(20).ifBlank { "master" }
            var done = 0
            val saved = mutableListOf<String>()
            for (fmt in formats) {
                val res = MasteringExporter.exportToBytes(ctx, processed.buffer, fmt, sampleRate)
                res.onSuccess { bytes ->
                    val file = File(dir, "${safe}_${sampleRate}_${fmt.name.lowercase()}.${fmt.extension}")
                    file.writeBytes(bytes)
                    saved += file.name
                }
                done++
                _progress.value = MasteringProgress(true, done.toFloat() / formats.size, "Encodé $done/${formats.size}")
            }
            withContext(Dispatchers.Main) {
                _progress.value = MasteringProgress(false, 1f, "Export multiple terminé")
                _statusMessage.value = "${saved.size} fichier(s) enregistrés dans files/masters/."
            }
        }
    }

    private fun runProjectAnalysis(project: PulseForgeProject, source: MasteringSource) {
        activeJob?.cancel()
        stopAbPlayback()
        _progress.value = MasteringProgress(true, 0.02f, "Préparation du flux projet…")
        val targetNow = _target.value
        activeJob = viewModelScope.launch(Dispatchers.Default) {
            try {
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
                val totalFrames = MasteringSourceHelper.projectFrames(effectiveProject, bars, sr)
                val maxPreviewFrames = sr * 16
                val previewFramesCap = minOf(totalFrames, maxPreviewFrames)
                val previewArr = FloatArray(previewFramesCap * 2)
                var previewCursor = 0

                val analyzer = MasteringAnalyzer(sr, label, targetNow)
                PulseAudioEngine.renderOfflineStreaming(
                    project = effectiveProject,
                    totalFrames = totalFrames,
                    sampleRate = sr,
                    blockSize = 2048,
                    isCancelled = { !isActive },
                    onBlock = { buf, frameCount, done, total ->
                        analyzer.processBlock(buf, frameCount)
                        val copyFrames = minOf(frameCount, previewFramesCap - previewCursor)
                        if (copyFrames > 0) {
                            System.arraycopy(buf, 0, previewArr, previewCursor * 2, copyFrames * 2)
                            previewCursor += copyFrames
                        }
                        val frac = 0.05f + 0.85f * (done.toFloat() / total.coerceAtLeast(1))
                        _progress.value = MasteringProgress(true, frac, "Analyse par blocs (${(frac * 100).toInt()} %)")
                    }
                )
                if (!isActive) return@launch
                sourcePreviewBuffer = SampleBuffer(sr, 2, previewArr.copyOf(previewCursor * 2))
                val result = analyzer.finalizeAnalysis()
                _analysis.value = result
                if (_chain.value.autoGainEnabled) {
                    val autoG = (targetNow.integratedLufs - result.loudness.integratedLufs).coerceIn(-12.0, 12.0)
                    _chain.value = _chain.value.copy(inputGainDb = autoG)
                }
                _progress.value = MasteringProgress(false, 1f, "Analyse terminée")
                renderMasteredPreview()
            } catch (_: CancellationException) {
                _progress.value = MasteringProgress(false, stageLabel = "Analyse annulée")
            } catch (t: Throwable) {
                _progress.value = MasteringProgress(false, errorMessage = "Erreur d'analyse : ${t.message}")
            }
        }
    }

    private fun runFileAnalysis(uri: Uri, displayName: String) {
        activeJob?.cancel()
        stopAbPlayback()
        _progress.value = MasteringProgress(true, 0.02f, "Ouverture de $displayName…")
        val ctx = getApplication<Application>()
        val targetNow = _target.value
        activeJob = viewModelScope.launch(Dispatchers.IO) {
            var stream: MasteringAudioStream? = null
            try {
                stream = MasteringSourceHelper.openFileStream(ctx, uri, displayName)
                val sr = stream.sampleRate
                val analyzer = MasteringAnalyzer(sr, displayName, targetNow)
                val block = FloatArray(4096 * 2)
                val maxPreviewFrames = sr * 16
                val previewArr = FloatArray(maxPreviewFrames * 2)
                var previewCursor = 0
                var framesReadTotal = 0L
                val estimated = stream.estimatedTotalFrames.coerceAtLeast(1L)

                while (isActive) {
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
                    _progress.value = MasteringProgress(true, frac, "Analyse par blocs (${(frac * 100).toInt()} %)")
                }
                if (!isActive) return@launch
                require(framesReadTotal > 0L) { "Fichier audio vide ou non décodable." }
                sourcePreviewBuffer = SampleBuffer(sr, 2, previewArr.copyOf(previewCursor * 2))
                val result = analyzer.finalizeAnalysis()
                _analysis.value = result
                if (_chain.value.autoGainEnabled) {
                    val autoG = (targetNow.integratedLufs - result.loudness.integratedLufs).coerceIn(-12.0, 12.0)
                    _chain.value = _chain.value.copy(inputGainDb = autoG)
                }
                _progress.value = MasteringProgress(false, 1f, "Analyse terminée")
                renderMasteredPreview()
            } catch (_: CancellationException) {
                _progress.value = MasteringProgress(false, stageLabel = "Analyse annulée")
            } catch (t: Throwable) {
                _progress.value = MasteringProgress(false, errorMessage = "Import impossible : ${t.message}")
            } finally {
                try { stream?.close() } catch (_: Throwable) {}
            }
        }
    }

    private data class RenderedMaster(val buffer: SampleBuffer, val maxGrDb: Double)

    private fun renderWithChain(source: SampleBuffer, chain: MasteringChain, highQuality: Boolean): RenderedMaster {
        val orig = source.ensureStereo()
        val sr = orig.sampleRate
        val frames = orig.frameCount
        val dsp = MasteringDspChain(sr, highQuality = highQuality).apply { configure(chain) }
        val latency = dsp.latencyFrames
        val padded = FloatArray((frames + latency) * 2)
        System.arraycopy(orig.interleavedPcm, 0, padded, 0, orig.interleavedPcm.size)
        dsp.processBlock(padded, frames + latency)
        // Latency compensation: drop leading lookahead frames so A/B stay sample-aligned!
        val aligned = FloatArray(frames * 2)
        System.arraycopy(padded, latency * 2, aligned, 0, frames * 2)
        return RenderedMaster(SampleBuffer(sr, 2, aligned), dsp.maxLimiterReductionDb)
    }

    private fun renderMasteredPreview() {
        val src = sourcePreviewBuffer ?: return
        renderJob?.cancel()
        val curChain = _chain.value
        val curTarget = _target.value
        val hq = _highQualityMode.value
        renderJob = viewModelScope.launch(Dispatchers.Default) {
            val rendered = renderWithChain(src, curChain, highQuality = hq)
            if (!isActive) return@launch
            masteredPreviewBuffer = rendered.buffer
            _maxLimiterGrDb.value = rendered.maxGrDb
            val mastAnalyzer = MasteringAnalyzer(rendered.buffer.sampleRate, "Master traité", curTarget)
            mastAnalyzer.processBlock(rendered.buffer.interleavedPcm, rendered.buffer.frameCount)
            val mastResult = mastAnalyzer.finalizeAnalysis()
            _masteredAnalysis.value = mastResult
            recomputePlatformRows()
        }
    }

    private fun recomputePlatformRows() {
        val activeAnalysis = _masteredAnalysis.value ?: _analysis.value ?: return
        _platformRows.value = MasteringTargetsRepository.evaluateAllPlatforms(activeAnalysis, _targets.value)
    }

    private fun computeAutoGainDb(): Double {
        val src = _analysis.value ?: return _chain.value.inputGainDb
        return (_target.value.integratedLufs - src.loudness.integratedLufs).coerceIn(-12.0, 12.0)
    }

    private fun pushUndo() {
        undoStack.addLast(_chain.value)
        if (undoStack.size > 30) undoStack.removeFirst()
        redoStack.clear()
        syncUndoFlags()
    }

    private fun syncUndoFlags() {
        _canUndo.value = undoStack.isNotEmpty()
        _canRedo.value = redoStack.isNotEmpty()
    }

    private fun fmt1(v: Double): String = String.format(java.util.Locale.FRANCE, "%.1f", v)

    override fun onCleared() {
        activeJob?.cancel()
        renderJob?.cancel()
        abPlayer.stop()
        super.onCleared()
    }
}
