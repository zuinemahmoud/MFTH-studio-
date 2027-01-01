package com.example.pulseforge.mastering

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.pulseforge.files.AudioFileDecoder
import com.example.pulseforge.model.PlaybackScope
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

/**
 * Coordinates non-destructive Mastering M1–M5: streaming analysis, cleanup/enrichment DSP,
 * processing chain, A/B preview & reference comparison, AI assistant, tags/watermark, and exports.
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

    private val _cleanup = MutableStateFlow(CleanupSettings())
    val cleanup: StateFlow<CleanupSettings> = _cleanup.asStateFlow()
    private val _enrichment = MutableStateFlow(EnrichmentSettings())
    val enrichment: StateFlow<EnrichmentSettings> = _enrichment.asStateFlow()

    // M2/M3 Reference comparison, latency-compensated A/B player, Codec preview & Export
    private val reference = MasteringReferenceCoordinator(
        app = application,
        scope = viewModelScope,
        abPlayer = abPlayer,
        targetProvider = { _target.value },
        chainProvider = { _chain.value },
        analysisProvider = { _analysis.value },
        masteredAnalysisProvider = { _masteredAnalysis.value },
        selectedSourceNameProvider = { _selectedSource.value.displayName },
        tagsProvider = { tags.value },
        watermarkProvider = { watermark.value },
        renderForExport = { orig -> renderWithChain(orig, _chain.value, highQuality = true, forExport = true) },
        onProgress = { _progress.value = it },
        onStatus = { _statusMessage.value = it }
    )
    val monitorSource: StateFlow<AbMonitorSource> get() = reference.monitorSource
    val monitorSimMode: StateFlow<MonitorSimMode> get() = reference.monitorSimMode
    val referenceReport: StateFlow<ReferenceComparisonReport?> get() = reference.referenceReport
    val isAbPlaying: StateFlow<Boolean> get() = reference.isAbPlaying
    val listenMaster: StateFlow<Boolean> get() = reference.listenMaster
    val previewGainDb: StateFlow<Double> get() = reference.previewGainDb
    val codecPreview: StateFlow<CodecPreviewResult?> get() = reference.codecPreview

    private val _highQualityMode = MutableStateFlow(false)
    val highQualityMode: StateFlow<Boolean> = _highQualityMode.asStateFlow()

    // M4 AI Assistant, Guardrails & Mix-Return
    private val aiCoord = MasteringAiCoordinator(
        scope = viewModelScope,
        onStatus = { _statusMessage.value = it }
    )
    val aiMessages: StateFlow<List<MasteringAiMessage>> get() = aiCoord.aiMessages
    val pendingAiProposal: StateFlow<MasteringAiProposal?> get() = aiCoord.pendingAiProposal
    val aiBusy: StateFlow<Boolean> get() = aiCoord.aiBusy
    val aiProgressText: StateFlow<String> get() = aiCoord.aiProgressText
    val guardrailAlerts: StateFlow<List<MasteringGuardrailAlert>> get() = aiCoord.guardrailAlerts
    val mixReturnSuggestions: StateFlow<List<MixReturnSuggestion>> get() = aiCoord.mixReturnSuggestions

    // M5 Tags, IDs, Fingerprint, Watermark & Album (delegated)
    private val metadata = MasteringMetadataCoordinator(
        app = application,
        scope = viewModelScope,
        targetProvider = { _target.value },
        preferredPreviewBuffer = { reference.masteredPreviewBuffer ?: reference.sourcePreviewBuffer },
        preferredAnalysis = { _masteredAnalysis.value ?: _analysis.value },
        onStatus = { _statusMessage.value = it },
        onRenderPreview = { renderMasteredPreview() }
    )
    val tags: StateFlow<AudioTags> get() = metadata.tags
    val tagCleanupPreview: StateFlow<TagCleanupPreview?> get() = metadata.tagCleanupPreview
    val tagSuggestion: StateFlow<TagSuggestion?> get() = metadata.tagSuggestion
    val fingerprint: StateFlow<AcousticFingerprint?> get() = metadata.fingerprint
    val acoustIdKey: StateFlow<String> get() = metadata.acoustIdKey
    val lookupMatches: StateFlow<List<AudioLookupMatch>> get() = metadata.lookupMatches
    val lookupBusy: StateFlow<Boolean> get() = metadata.lookupBusy
    val watermark: StateFlow<WatermarkSettings> get() = metadata.watermark
    val watermarkDetection: StateFlow<WatermarkDetectionResult?> get() = metadata.watermarkDetection
    val albumUseAesCap: StateFlow<Boolean> get() = metadata.albumUseAesCap
    val albumSummary: StateFlow<AlbumCoherenceSummary> get() = metadata.albumSummary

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

    fun updateCleanup(transform: (CleanupSettings) -> CleanupSettings) {
        _cleanup.value = transform(_cleanup.value)
        renderMasteredPreview()
    }

    fun learnNoiseProfile() {
        val buf = reference.sourcePreviewBuffer ?: return
        val floorDb = MasteringCleanupDsp.learnNoiseProfileDb(buf)
        _cleanup.value = _cleanup.value.copy(learnedNoiseFloorDb = floorDb, noiseReductionEnabled = true)
        _statusMessage.value = "Profil de bruit appris (${fmt1(floorDb)} dBFS)."
        renderMasteredPreview()
    }

    fun toggleCleanupDeltaListen(module: CleanupModuleId) {
        val cur = _cleanup.value
        val nextDelta = if (cur.deltaListenModule == module) null else module
        _cleanup.value = when {
            nextDelta == null -> cur.copy(deltaListenModule = null)
            else -> aiCoord.enableCleanupModule(cur, module).copy(deltaListenModule = nextDelta)
        }
        _statusMessage.value = if (nextDelta != null) {
            "Écoute delta active : ${nextDelta.label}"
        } else {
            "Écoute delta désactivée."
        }
        if (nextDelta != null) {
            reference.activateDeltaMonitor()
        }
        renderMasteredPreview()
    }

    fun updateEnrichment(transform: (EnrichmentSettings) -> EnrichmentSettings) {
        _enrichment.value = transform(_enrichment.value)
        renderMasteredPreview()
    }

    fun selectMonitorSource(src: AbMonitorSource) = reference.selectMonitorSource(src)
    fun selectMonitorSimMode(mode: MonitorSimMode) = reference.selectMonitorSimMode(mode)
    fun importReferenceFile(uri: Uri) = reference.importReferenceFile(uri)

    fun applyMatchEqFromReference() {
        val report = referenceReport.value ?: return
        updateChain(recordUndo = true) {
            it.copy(
                tiltAndMatch = it.tiltAndMatch.copy(
                    matchEnabled = true,
                    matchAmount = 0.7,
                    matchDeltasDb = report.matchEqDeltasDb
                )
            )
        }
        _statusMessage.value = "Match EQ (±6 dB) appliqué depuis « ${report.referenceName} »."
    }

    fun toggleAbPlayback(preferMaster: Boolean? = null) = reference.toggleAbPlayback(preferMaster)
    fun listenAtPlatformGain(row: PlatformCheckRow) = reference.listenAtPlatformGain(row)
    fun resetPreviewGain() = reference.resetPreviewGain()
    fun stopAbPlayback() = reference.stopAbPlayback()

    fun importFileAndAnalyze(uri: Uri) {
        val ctx = getApplication<Application>()
        val name = AudioFileDecoder.queryDisplayName(ctx, uri)
        _selectedSource.value = MasteringSource.ImportedFile(uri.toString(), name)
        runFileAnalysis(uri, name)
    }

    fun analyzeCurrentSource(project: PulseForgeProject, sampleCache: Map<String, SampleBuffer> = emptyMap()) {
        when (val src = _selectedSource.value) {
            is MasteringSource.ImportedFile -> {
                val uri = runCatching { Uri.parse(src.uriString) }.getOrNull()
                if (uri != null) runFileAnalysis(uri, src.fileName)
            }
            is MasteringSource.ProjectMaster,
            is MasteringSource.ProjectStem -> runProjectAnalysis(project, src, sampleCache)
        }
    }

    fun analyzeArrangerSong(project: PulseForgeProject, sampleCache: Map<String, SampleBuffer> = emptyMap()) {
        val bars = project.resolvedArrangement().effectiveTotalBars().coerceAtLeast(1)
        val source = MasteringSource.ProjectMaster(bars = bars)
        _projectBars.value = bars
        _selectedSource.value = source
        runProjectAnalysis(project.copy(playbackScope = PlaybackScope.ARRANGER), source, sampleCache)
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

    fun runCodecPreview() = reference.runCodecPreview()

    fun exportSingleFormat(
        format: MasteringExportFormat,
        sampleRate: Int,
        onBytesReady: (ByteArray) -> Unit
    ) = reference.exportSingleFormat(format, sampleRate, onBytesReady)

    fun exportBatchToAppStorage(formats: Set<MasteringExportFormat>, sampleRate: Int) =
        reference.exportBatchToAppStorage(formats, sampleRate)

    private fun runProjectAnalysis(
        project: PulseForgeProject,
        source: MasteringSource,
        sampleCache: Map<String, SampleBuffer> = emptyMap()
    ) {
        activeJob?.cancel()
        stopAbPlayback()
        _progress.value = MasteringProgress(true, 0.02f, "Préparation du flux projet…")
        val targetNow = _target.value
        activeJob = viewModelScope.launch(Dispatchers.Default) {
            try {
                val bundle = MasteringStreamRunner.analyzeProjectSource(
                    project = project,
                    source = source,
                    target = targetNow,
                    sampleCache = sampleCache,
                    isCancelled = { !isActive },
                    onProgress = { frac, msg -> _progress.value = MasteringProgress(true, frac, msg) }
                )
                if (!isActive) return@launch
                reference.sourcePreviewBuffer = bundle.previewBuffer
                _analysis.value = bundle.analysis
                if (_chain.value.autoGainEnabled) {
                    val autoG = (targetNow.integratedLufs - bundle.analysis.loudness.integratedLufs).coerceIn(-12.0, 12.0)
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
            try {
                val bundle = MasteringStreamRunner.analyzeFileSource(
                    app = ctx,
                    uri = uri,
                    displayName = displayName,
                    target = targetNow,
                    isCancelled = { !isActive },
                    onProgress = { frac, msg -> _progress.value = MasteringProgress(true, frac, msg) }
                )
                if (!isActive) return@launch
                reference.sourcePreviewBuffer = bundle.previewBuffer
                _analysis.value = bundle.analysis
                if (_chain.value.autoGainEnabled) {
                    val autoG = (targetNow.integratedLufs - bundle.analysis.loudness.integratedLufs).coerceIn(-12.0, 12.0)
                    _chain.value = _chain.value.copy(inputGainDb = autoG)
                }
                _progress.value = MasteringProgress(false, 1f, "Analyse terminée")
                renderMasteredPreview()
            } catch (_: CancellationException) {
                _progress.value = MasteringProgress(false, stageLabel = "Analyse annulée")
            } catch (t: Throwable) {
                _progress.value = MasteringProgress(false, errorMessage = "Import impossible : ${t.message}")
            }
        }
    }

    // ---- M4: AI Assistant, Quick Actions, Mix-Return & Reports ----

    fun refreshMixReturnSuggestions(project: PulseForgeProject) =
        aiCoord.refreshMixReturnSuggestions(_analysis.value, project)

    fun sendAiPrompt(
        promptText: String,
        project: PulseForgeProject,
        remoteRunner: (suspend (String, String, (String) -> Unit) -> Result<Pair<String, String>>)? = null
    ) = aiCoord.sendPrompt(
        promptText = promptText,
        srcBuf = reference.sourcePreviewBuffer,
        baseAna = _analysis.value,
        project = project,
        curTarget = _target.value,
        curChain = _chain.value,
        curCleanup = _cleanup.value,
        curEnrich = _enrichment.value,
        allTargets = _targets.value,
        hasReference = reference.referencePreviewBuffer != null,
        matchDeltas = referenceReport.value?.matchEqDeltasDb,
        remoteRunner = remoteRunner
    )

    fun cancelAiRequest() = aiCoord.cancelRequest()

    fun applyPendingAiProposal() {
        val prop = aiCoord.consumePendingProposal() ?: return
        pushUndo()
        _cleanup.value = prop.proposedCleanup
        _enrichment.value = prop.proposedEnrichment
        prop.proposedTarget?.let { _target.value = it }
        _chain.value = prop.proposedChain
        _statusMessage.value = "Proposition IA appliquée (${prop.sourceLabel})."
        renderMasteredPreview()
    }

    fun rejectPendingAiProposal() = aiCoord.rejectPendingProposal()

    fun buildJsonReport(): String? = aiCoord.buildJsonReport(
        before = _analysis.value,
        after = _masteredAnalysis.value,
        target = _target.value,
        chain = _chain.value,
        cleanup = _cleanup.value,
        enrichment = _enrichment.value,
        platforms = _platformRows.value,
        maxLimiterGrDb = _maxLimiterGrDb.value
    )

    fun buildPdfReportBytes(): ByteArray? = aiCoord.buildPdfReportBytes(
        before = _analysis.value,
        after = _masteredAnalysis.value,
        target = _target.value,
        chain = _chain.value,
        platforms = _platformRows.value,
        maxLimiterGrDb = _maxLimiterGrDb.value
    )

    // ---- M5: Tags, ISO IDs, Chromaprint/AcoustID, Watermark & Album ----

    fun updateTags(next: AudioTags) = metadata.updateTags(next)
    fun previewTagCleanup(preserveRights: Boolean) = metadata.previewTagCleanup(preserveRights)
    fun applyTagCleanup() = metadata.applyTagCleanup()
    fun dismissTagCleanup() = metadata.dismissTagCleanup()
    fun suggestTags(project: PulseForgeProject) = metadata.suggestTags(project)
    fun applyTagSuggestion() = metadata.applyTagSuggestion()
    fun dismissTagSuggestion() = metadata.dismissTagSuggestion()
    fun computeFingerprint() = metadata.computeFingerprint()
    fun updateAcoustIdKey(key: String) = metadata.updateAcoustIdKey(key)
    fun lookupAcoustId() = metadata.lookupAcoustId()
    fun applyLookupMatch(m: AudioLookupMatch) = metadata.applyLookupMatch(m)
    fun updateWatermark(transform: (WatermarkSettings) -> WatermarkSettings) = metadata.updateWatermark(transform)
    fun detectWatermarkOnCurrent() = metadata.detectWatermarkOnCurrent()
    fun toggleAlbumAesCap(enabled: Boolean) = metadata.toggleAlbumAesCap(enabled)
    fun addCurrentTrackToAlbum() = metadata.addCurrentTrackToAlbum()
    fun importAlbumTrack(uri: Uri) = metadata.importAlbumTrack(uri)
    fun moveAlbumTrack(from: Int, to: Int) = metadata.moveAlbumTrack(from, to)
    fun removeAlbumTrack(id: String) = metadata.removeAlbumTrack(id)
    fun updateAlbumTrackGap(id: String, gapSec: Double) = metadata.updateAlbumTrackGap(id, gapSec)
    fun batchCleanAlbumTags() = metadata.batchCleanAlbumTags()

    private fun renderWithChain(
        source: SampleBuffer,
        chain: MasteringChain,
        highQuality: Boolean,
        forExport: Boolean = false
    ): MasteringStreamRunner.RenderedMaster = MasteringStreamRunner.renderWithConfig(
        source = source,
        chain = chain,
        cleanupIn = _cleanup.value,
        enrichmentIn = _enrichment.value,
        audiblePreviewTag = watermark.value.audiblePreviewTag,
        highQuality = highQuality,
        forExport = forExport
    )

    private fun renderMasteredPreview() {
        val src = reference.sourcePreviewBuffer ?: return
        renderJob?.cancel()
        val curChain = _chain.value
        val curTarget = _target.value
        val hq = _highQualityMode.value
        renderJob = viewModelScope.launch(Dispatchers.Default) {
            val rendered = renderWithChain(src, curChain, highQuality = hq, forExport = false)
            if (!isActive) return@launch
            reference.masteredPreviewBuffer = rendered.buffer
            _maxLimiterGrDb.value = rendered.maxGrDb
            val mastAnalyzer = MasteringAnalyzer(rendered.buffer.sampleRate, "Master traité", curTarget)
            mastAnalyzer.processBlock(rendered.buffer.interleavedPcm, rendered.buffer.frameCount)
            val mastResult = mastAnalyzer.finalizeAnalysis()
            _masteredAnalysis.value = mastResult
            aiCoord.updateGuardrails(mastResult, rendered.maxGrDb, curTarget)
            recomputePlatformRows()
            reference.updateReferenceReport()
            reference.updateReferenceGainDb()
            reference.refreshAbIfPlaying(src, rendered.buffer)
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
        aiCoord.cancelRequest()
        abPlayer.stop()
        super.onCleared()
    }
}
