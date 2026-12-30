package com.example.pulseforge.mastering

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.pulseforge.audio.PulseAudioEngine
import com.example.pulseforge.files.AudioFileDecoder
import com.example.pulseforge.model.PlaybackScope
import com.example.pulseforge.model.PulseForgeProject
import com.example.pulseforge.model.SampleBuffer
import com.example.pulseforge.sequencer.SongRenderPlan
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
 * Coordinates non-destructive Mastering M1 + M2 + M3:
 * - Streaming source analysis (BS.1770-5, EBU Tech 3342, 4x True Peak)
 * - Cleanup (11 modules + per-module delta listen) & Enrichment (tape/tube, exciter, bass harmonics, air, warmth, light glue reverb)
 * - Processing chain (8-band EQ, Tilt/Match, LR4 Multiband, Bus Comp, Transients, Soft Clip, Lookahead Limiter)
 * - 13 styles + custom styles, Undo/Redo, Version Snapshots
 * - Editable platforms catalog + "Vérifier toutes les plateformes"
 * - Reference comparison (loudness-matched A/B, overlaid spectrum, ±6 dB Match EQ, B-A difference)
 * - Latency-compensated A/B player + playback-only Monitor Simulator (NEVER applied to exports)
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
    private var referencePreviewBuffer: SampleBuffer? = null
    private var referenceAnalysis: MasteringAnalysis? = null

    private val _cleanup = MutableStateFlow(CleanupSettings())
    val cleanup: StateFlow<CleanupSettings> = _cleanup.asStateFlow()
    private val _enrichment = MutableStateFlow(EnrichmentSettings())
    val enrichment: StateFlow<EnrichmentSettings> = _enrichment.asStateFlow()
    private val _monitorSource = MutableStateFlow(AbMonitorSource.MASTER)
    val monitorSource: StateFlow<AbMonitorSource> = _monitorSource.asStateFlow()
    private val _monitorSimMode = MutableStateFlow(MonitorSimMode.OFF)
    val monitorSimMode: StateFlow<MonitorSimMode> = _monitorSimMode.asStateFlow()
    private val _referenceReport = MutableStateFlow<ReferenceComparisonReport?>(null)
    val referenceReport: StateFlow<ReferenceComparisonReport?> = _referenceReport.asStateFlow()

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

    // M4 AI Assistant, Guardrails & Mix-Return
    private val _aiMessages = MutableStateFlow<List<MasteringAiMessage>>(emptyList())
    val aiMessages: StateFlow<List<MasteringAiMessage>> = _aiMessages.asStateFlow()
    private val _pendingAiProposal = MutableStateFlow<MasteringAiProposal?>(null)
    val pendingAiProposal: StateFlow<MasteringAiProposal?> = _pendingAiProposal.asStateFlow()
    private val _aiBusy = MutableStateFlow(false)
    val aiBusy: StateFlow<Boolean> = _aiBusy.asStateFlow()
    private val _aiProgressText = MutableStateFlow("")
    val aiProgressText: StateFlow<String> = _aiProgressText.asStateFlow()
    private val _guardrailAlerts = MutableStateFlow<List<MasteringGuardrailAlert>>(emptyList())
    val guardrailAlerts: StateFlow<List<MasteringGuardrailAlert>> = _guardrailAlerts.asStateFlow()
    private val _mixReturnSuggestions = MutableStateFlow<List<MixReturnSuggestion>>(emptyList())
    val mixReturnSuggestions: StateFlow<List<MixReturnSuggestion>> = _mixReturnSuggestions.asStateFlow()

    // M5 Tags, IDs, Fingerprint, Watermark & Album
    private val m5Prefs = application.getSharedPreferences("pulseforge_mastering_m5", android.content.Context.MODE_PRIVATE)
    private val _tags = MutableStateFlow(AudioTags())
    val tags: StateFlow<AudioTags> = _tags.asStateFlow()
    private val _tagCleanupPreview = MutableStateFlow<TagCleanupPreview?>(null)
    val tagCleanupPreview: StateFlow<TagCleanupPreview?> = _tagCleanupPreview.asStateFlow()
    private val _tagSuggestion = MutableStateFlow<TagSuggestion?>(null)
    val tagSuggestion: StateFlow<TagSuggestion?> = _tagSuggestion.asStateFlow()
    private val _fingerprint = MutableStateFlow<AcousticFingerprint?>(null)
    val fingerprint: StateFlow<AcousticFingerprint?> = _fingerprint.asStateFlow()
    private val _acoustIdKey = MutableStateFlow(m5Prefs.getString("acoustid_key", "").orEmpty())
    val acoustIdKey: StateFlow<String> = _acoustIdKey.asStateFlow()
    private val _lookupMatches = MutableStateFlow<List<AudioLookupMatch>>(emptyList())
    val lookupMatches: StateFlow<List<AudioLookupMatch>> = _lookupMatches.asStateFlow()
    private val _lookupBusy = MutableStateFlow(false)
    val lookupBusy: StateFlow<Boolean> = _lookupBusy.asStateFlow()
    private val _watermark = MutableStateFlow(WatermarkSettings())
    val watermark: StateFlow<WatermarkSettings> = _watermark.asStateFlow()
    private val _watermarkDetection = MutableStateFlow<WatermarkDetectionResult?>(null)
    val watermarkDetection: StateFlow<WatermarkDetectionResult?> = _watermarkDetection.asStateFlow()
    private val _albumTracks = MutableStateFlow<List<AlbumTrackItem>>(emptyList())
    private val albumFingerprints = mutableMapOf<String, AcousticFingerprint>()
    private val _albumUseAesCap = MutableStateFlow(true)
    val albumUseAesCap: StateFlow<Boolean> = _albumUseAesCap.asStateFlow()
    private val _albumSummary = MutableStateFlow(AlbumCoherenceSummary(-14.0, -14.0, 0.0, 0.0, 0.0, emptyList()))
    val albumSummary: StateFlow<AlbumCoherenceSummary> = _albumSummary.asStateFlow()

    private var activeJob: Job? = null
    private var renderJob: Job? = null
    private var aiJob: Job? = null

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
        val buf = sourcePreviewBuffer ?: return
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
            else -> enableCleanupModule(cur, module).copy(deltaListenModule = nextDelta)
        }
        _statusMessage.value = if (nextDelta != null) {
            "Écoute delta active : ${nextDelta.label}"
        } else {
            "Écoute delta désactivée."
        }
        if (nextDelta != null) {
            _monitorSource.value = AbMonitorSource.MASTER
            _listenMaster.value = true
            abPlayer.monitorSource = AbMonitorSource.MASTER
        }
        renderMasteredPreview()
    }

    private fun enableCleanupModule(s: CleanupSettings, id: CleanupModuleId): CleanupSettings = when (id) {
        CleanupModuleId.DC_OFFSET -> s.copy(dcOffsetEnabled = true)
        CleanupModuleId.RUMBLE -> s.copy(rumbleEnabled = true)
        CleanupModuleId.NOISE_REDUCTION -> s.copy(noiseReductionEnabled = true)
        CleanupModuleId.DE_HUM -> s.copy(deHumEnabled = true)
        CleanupModuleId.DE_CLICK -> s.copy(deClickEnabled = true)
        CleanupModuleId.DE_CLIP -> s.copy(deClipEnabled = true)
        CleanupModuleId.DE_ESSER -> s.copy(deEsserEnabled = true)
        CleanupModuleId.DE_PLOSIVE -> s.copy(dePlosiveEnabled = true)
        CleanupModuleId.RESONANCE -> s.copy(resonanceEnabled = true)
        CleanupModuleId.SILENCE_TRIM -> s.copy(silenceTrimEnabled = true)
        CleanupModuleId.FADES -> s.copy(fadesEnabled = true)
    }

    fun updateEnrichment(transform: (EnrichmentSettings) -> EnrichmentSettings) {
        _enrichment.value = transform(_enrichment.value)
        renderMasteredPreview()
    }

    fun selectMonitorSource(src: AbMonitorSource) {
        if (src == AbMonitorSource.REFERENCE && referencePreviewBuffer == null) {
            _statusMessage.value = "Importez d'abord un morceau de référence."
            return
        }
        _monitorSource.value = src
        _listenMaster.value = (src == AbMonitorSource.MASTER)
        abPlayer.monitorSource = src
        if (src == AbMonitorSource.REFERENCE) {
            updateReferenceGainDb()
        }
    }

    fun selectMonitorSimMode(mode: MonitorSimMode) {
        _monitorSimMode.value = mode
        abPlayer.monitorSimMode = mode
    }

    fun importReferenceFile(uri: Uri) {
        val ctx = getApplication<Application>()
        val name = AudioFileDecoder.queryDisplayName(ctx, uri)
        _statusMessage.value = "Analyse de la référence « $name »…"
        viewModelScope.launch(Dispatchers.IO) {
            var stream: MasteringAudioStream? = null
            try {
                stream = MasteringSourceHelper.openFileStream(ctx, uri, name)
                val sr = stream.sampleRate
                val analyzer = MasteringAnalyzer(sr, name, _target.value)
                val block = FloatArray(4096 * 2)
                val maxPreviewFrames = sr * 16
                val previewArr = FloatArray(maxPreviewFrames * 2)
                var previewCursor = 0
                var framesReadTotal = 0L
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
                }
                require(framesReadTotal > 0L) { "Fichier de référence vide ou non décodable." }
                val refBuf = SampleBuffer(sr, 2, previewArr.copyOf(previewCursor * 2))
                val refAna = analyzer.finalizeAnalysis()
                withContext(Dispatchers.Main) {
                    referencePreviewBuffer = refBuf
                    referenceAnalysis = refAna
                    updateReferenceReport()
                    updateReferenceGainDb()
                    _statusMessage.value = "Référence « $name » chargée (${fmt1(refAna.loudness.integratedLufs)} LUFS)."
                    if (abPlayer.isPlaying) {
                        val orig = sourcePreviewBuffer
                        val mast = masteredPreviewBuffer ?: orig
                        if (orig != null && mast != null) {
                            abPlayer.start(orig, mast, referencePreviewBuffer) {
                                _isAbPlaying.value = false
                            }
                        }
                    }
                }
            } catch (t: Throwable) {
                withContext(Dispatchers.Main) {
                    _statusMessage.value = "Import référence échoué : ${t.message}"
                }
            } finally {
                try { stream?.close() } catch (_: Throwable) {}
            }
        }
    }

    fun applyMatchEqFromReference() {
        val report = _referenceReport.value ?: return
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

    fun toggleAbPlayback(preferMaster: Boolean? = null) {
        if (preferMaster != null) {
            val nextSrc = if (preferMaster) AbMonitorSource.MASTER else AbMonitorSource.ORIGINAL
            _listenMaster.value = preferMaster
            _monitorSource.value = nextSrc
            abPlayer.monitorSource = nextSrc
        }
        if (abPlayer.isPlaying && preferMaster == null) {
            stopAbPlayback()
            return
        }
        if (abPlayer.isPlaying) return
        val orig = sourcePreviewBuffer ?: return
        val mast = masteredPreviewBuffer ?: orig
        abPlayer.monitorSource = _monitorSource.value
        abPlayer.monitorSimMode = _monitorSimMode.value
        abPlayer.playbackGainDb = _previewGainDb.value
        updateReferenceGainDb()
        _isAbPlaying.value = true
        abPlayer.start(orig, mast, referencePreviewBuffer) {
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
            val processed = renderWithChain(orig, _chain.value, highQuality = true, forExport = true)
            val wmBuffer = MasteringWatermark.embed(processed.buffer, _watermark.value)
            _progress.value = MasteringProgress(true, 0.65f, "Encodage ${format.extension.uppercase()} ${sampleRate / 1000} kHz…")
            val res = MasteringExporter.exportToBytes(getApplication(), wmBuffer, format, sampleRate).map { raw ->
                if (format == MasteringExportFormat.WAV_16 || format == MasteringExportFormat.WAV_24) {
                    MasteringTagsAndIds.writeWavInfoTags(raw, _tags.value)
                } else raw
            }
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
            val processed = renderWithChain(orig, _chain.value, highQuality = true, forExport = true)
            val wmBuffer = MasteringWatermark.embed(processed.buffer, _watermark.value)
            val dir = File(ctx.filesDir, "masters").apply { mkdirs() }
            val safe = _selectedSource.value.displayName.lowercase().replace(Regex("[^a-z0-9_-]"), "_").take(20).ifBlank { "master" }
            var done = 0
            val saved = mutableListOf<String>()
            for (fmt in formats) {
                val res = MasteringExporter.exportToBytes(ctx, wmBuffer, fmt, sampleRate).map { raw ->
                    if (fmt == MasteringExportFormat.WAV_16 || fmt == MasteringExportFormat.WAV_24) {
                        MasteringTagsAndIds.writeWavInfoTags(raw, _tags.value)
                    } else raw
                }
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
                val isSongRender = effectiveProject.playbackScope == PlaybackScope.SONG && effectiveProject.songArrangement.isNotEmpty()
                val totalFrames = if (isSongRender) {
                    SongRenderPlan.totalSongFrames(effectiveProject, sr)
                } else {
                    MasteringSourceHelper.projectFrames(effectiveProject, bars, sr)
                }
                val maxPreviewFrames = sr * 16
                val previewFramesCap = minOf(totalFrames, maxPreviewFrames)
                val previewArr = FloatArray(previewFramesCap * 2)
                var previewCursor = 0

                val analyzer = MasteringAnalyzer(sr, if (isSongRender) "$label · Song" else label, targetNow)
                val blockHandler: (FloatArray, Int, Int, Int) -> Unit = { buf, frameCount, done, total ->
                    analyzer.processBlock(buf, frameCount)
                    val copyFrames = minOf(frameCount, previewFramesCap - previewCursor)
                    if (copyFrames > 0) {
                        System.arraycopy(buf, 0, previewArr, previewCursor * 2, copyFrames * 2)
                        previewCursor += copyFrames
                    }
                    val frac = 0.05f + 0.85f * (done.toFloat() / total.coerceAtLeast(1))
                    _progress.value = MasteringProgress(true, frac, "Analyse par blocs (${(frac * 100).toInt()} %)")
                }
                if (isSongRender) {
                    PulseAudioEngine.renderOfflineSongStreaming(
                        project = effectiveProject,
                        sampleRate = sr,
                        blockSize = 2048,
                        isCancelled = { !isActive },
                        onBlock = blockHandler
                    )
                } else {
                    PulseAudioEngine.renderOfflineStreaming(
                        project = effectiveProject,
                        totalFrames = totalFrames,
                        sampleRate = sr,
                        blockSize = 2048,
                        isCancelled = { !isActive },
                        onBlock = blockHandler
                    )
                }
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

    // ---- M4: AI Assistant, Quick Actions, Mix-Return & Reports ----

    fun refreshMixReturnSuggestions(project: PulseForgeProject) {
        val ana = _analysis.value ?: return
        _mixReturnSuggestions.value = MasteringAiEngine.analyzeMixReturnSuggestions(ana, project)
    }

    fun sendAiPrompt(
        promptText: String,
        project: PulseForgeProject,
        remoteRunner: (suspend (String, String, (String) -> Unit) -> Result<Pair<String, String>>)? = null
    ) {
        val trimmed = promptText.trim()
        val srcBuf = sourcePreviewBuffer
        val baseAna = _analysis.value
        if (trimmed.isEmpty() || srcBuf == null || baseAna == null) {
            _statusMessage.value = "Analysez d'abord une source avant d'interroger l'assistant."
            return
        }
        aiJob?.cancel()
        _aiMessages.value = (_aiMessages.value + MasteringAiMessage(
            id = "u_${System.currentTimeMillis()}",
            fromUser = true,
            text = trimmed
        )).takeLast(24)
        _aiBusy.value = true
        _aiProgressText.value = "Préparation des mesures chiffrées JSON…"

        val curTarget = _target.value
        val curChain = _chain.value
        val curCleanup = _cleanup.value
        val curEnrich = _enrichment.value
        val allTargets = _targets.value
        val matchDeltas = _referenceReport.value?.matchEqDeltasDb
        val learnedNoiseDb = MasteringCleanupDsp.learnNoiseProfileDb(srcBuf)

        aiJob = viewModelScope.launch(Dispatchers.Default) {
            try {
                val compactCtx = MasteringAiEngine.buildCompactJsonContext(
                    analysis = baseAna,
                    target = curTarget,
                    chain = curChain,
                    hasReference = referencePreviewBuffer != null,
                    project = project
                )
                val userMsg = "Mesures locales (JSON compact, aucun audio) :\n$compactCtx\nDemande utilisateur : $trimmed"

                val remotePlan = if (remoteRunner != null) {
                    val res = remoteRunner(MasteringAiEngine.SYSTEM_PROMPT, userMsg) { step ->
                        _aiProgressText.value = step
                    }
                    res.getOrNull()?.let { (label, body) ->
                        MasteringAiEngine.parseLlmActionPlan(body, label).getOrNull()
                    }
                } else null

                val plan = remotePlan ?: MasteringAiEngine.generateLocalPlan(
                    prompt = trimmed,
                    analysis = baseAna,
                    target = curTarget,
                    hasReference = referencePreviewBuffer != null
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

                _aiProgressText.value = "Boucle locale de convergence LUFS (max 5 itérations)…"
                val loop = MasteringAiEngine.runIterativeGainLoop(
                    startChain = applied.first,
                    target = propTarget,
                    measureCandidate = { candChain ->
                        val r = renderWithConfig(srcBuf, candChain, propCleanup, propEnrich, highQuality = false, forExport = true)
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

                withContext(Dispatchers.Main) {
                    _mixReturnSuggestions.value = mixReturns
                    _pendingAiProposal.value = proposal
                    _aiMessages.value = (_aiMessages.value + MasteringAiMessage(
                        id = "a_${System.currentTimeMillis()}",
                        fromUser = false,
                        text = proposal.summary,
                        sourceBadge = proposal.sourceLabel
                    )).takeLast(24)
                }
            } catch (_: CancellationException) {
                withContext(Dispatchers.Main) {
                    _aiProgressText.value = "Requête annulée."
                }
            } catch (t: Throwable) {
                withContext(Dispatchers.Main) {
                    _statusMessage.value = "Assistant IA : ${t.message}"
                }
            } finally {
                withContext(Dispatchers.Main) {
                    _aiBusy.value = false
                    _aiProgressText.value = ""
                }
            }
        }
    }

    fun cancelAiRequest() {
        aiJob?.cancel()
        aiJob = null
        _aiBusy.value = false
        _aiProgressText.value = ""
    }

    fun applyPendingAiProposal() {
        val prop = _pendingAiProposal.value ?: return
        _pendingAiProposal.value = null
        pushUndo()
        _cleanup.value = prop.proposedCleanup
        _enrichment.value = prop.proposedEnrichment
        prop.proposedTarget?.let { _target.value = it }
        _chain.value = prop.proposedChain
        _statusMessage.value = "Proposition IA appliquée (${prop.sourceLabel})."
        renderMasteredPreview()
    }

    fun rejectPendingAiProposal() {
        _pendingAiProposal.value = null
        _statusMessage.value = "Proposition IA rejetée."
    }

    fun buildJsonReport(): String? {
        val before = _analysis.value ?: return null
        return MasteringReportGenerator.buildJsonReport(
            before = before,
            after = _masteredAnalysis.value,
            target = _target.value,
            chain = _chain.value,
            cleanup = _cleanup.value,
            enrichment = _enrichment.value,
            platforms = _platformRows.value,
            maxLimiterGrDb = _maxLimiterGrDb.value,
            guardrails = _guardrailAlerts.value
        )
    }

    fun buildPdfReportBytes(): ByteArray? {
        val before = _analysis.value ?: return null
        return MasteringReportGenerator.buildPdfReportBytes(
            before = before,
            after = _masteredAnalysis.value,
            target = _target.value,
            chain = _chain.value,
            platforms = _platformRows.value,
            maxLimiterGrDb = _maxLimiterGrDb.value,
            guardrails = _guardrailAlerts.value
        )
    }

    // ---- M5: Tags, ISO IDs, Chromaprint/AcoustID, Watermark & Album ----

    fun updateTags(next: AudioTags) { _tags.value = next }
    fun previewTagCleanup(preserveRights: Boolean) {
        _tagCleanupPreview.value = MasteringTagsAndIds.previewCleanup(_tags.value, preserveRights)
    }
    fun applyTagCleanup() {
        val prev = _tagCleanupPreview.value ?: return
        _tags.value = prev.cleaned
        _tagCleanupPreview.value = null
        _statusMessage.value = "Tags nettoyés (${prev.diffs.size} champ(s) corrigé(s))."
    }
    fun dismissTagCleanup() { _tagCleanupPreview.value = null }

    fun suggestTags(project: PulseForgeProject) {
        _tagSuggestion.value = MasteringTagsAndIds.suggestMetadataLocally(_masteredAnalysis.value ?: _analysis.value, project)
    }
    fun applyTagSuggestion() {
        val s = _tagSuggestion.value ?: return
        _tags.value = _tags.value.copy(
            title = s.title,
            genre = s.genre,
            mood = s.mood,
            keywords = s.keywords
        )
        _tagSuggestion.value = null
        _statusMessage.value = "Suggestions appliquées."
    }
    fun dismissTagSuggestion() { _tagSuggestion.value = null }

    fun computeFingerprint() {
        val buf = masteredPreviewBuffer ?: sourcePreviewBuffer ?: return
        viewModelScope.launch(Dispatchers.Default) {
            val fp = MasteringFingerprintAndLookup.computeFingerprint(buf)
            withContext(Dispatchers.Main) {
                _fingerprint.value = fp
                _statusMessage.value = "Empreinte Chromaprint calculée (${fp.subFingerprints.size} sous-empreintes)."
            }
        }
    }

    fun updateAcoustIdKey(key: String) {
        _acoustIdKey.value = key
        m5Prefs.edit().putString("acoustid_key", key.trim()).apply()
    }

    fun lookupAcoustId() {
        val buf = masteredPreviewBuffer ?: sourcePreviewBuffer ?: return
        _lookupBusy.value = true
        viewModelScope.launch(Dispatchers.IO) {
            val fp = _fingerprint.value ?: MasteringFingerprintAndLookup.computeFingerprint(buf)
            val res = MasteringFingerprintAndLookup.lookupAcoustIdAndMusicBrainz(fp, _acoustIdKey.value)
            withContext(Dispatchers.Main) {
                _fingerprint.value = fp
                _lookupBusy.value = false
                res.fold(
                    onSuccess = { list ->
                        _lookupMatches.value = list
                        _statusMessage.value = if (list.isEmpty()) "Aucune correspondance AcoustID trouvée." else "${list.size} correspondance(s) trouvée(s)."
                    },
                    onFailure = { err -> _statusMessage.value = "AcoustID : ${err.message}" }
                )
            }
        }
    }

    fun applyLookupMatch(m: AudioLookupMatch) {
        _tags.value = _tags.value.copy(
            title = m.title.ifBlank { _tags.value.title },
            artist = m.artist.ifBlank { _tags.value.artist },
            album = m.release.ifBlank { _tags.value.album },
            isrc = m.isrc.ifBlank { _tags.value.isrc },
            acoustId = m.acoustId.ifBlank { _tags.value.acoustId },
            musicBrainzId = m.recordingId.ifBlank { _tags.value.musicBrainzId }
        )
        _statusMessage.value = "Métadonnées importées depuis AcoustID / MusicBrainz."
    }

    fun updateWatermark(transform: (WatermarkSettings) -> WatermarkSettings) {
        _watermark.value = transform(_watermark.value)
        renderMasteredPreview()
    }

    fun detectWatermarkOnCurrent() {
        val buf = masteredPreviewBuffer ?: sourcePreviewBuffer ?: return
        val wm = _watermark.value
        val candidate = if (wm.enabledOnExport && wm.ownerId.isNotBlank() && wm.secretKey.isNotBlank()) {
            MasteringWatermark.embed(buf, wm)
        } else buf
        _watermarkDetection.value = MasteringWatermark.detect(candidate, wm.secretKey)
    }

    fun toggleAlbumAesCap(enabled: Boolean) {
        _albumUseAesCap.value = enabled
        recomputeAlbumSummary()
    }

    fun addCurrentTrackToAlbum() {
        val ana = _masteredAnalysis.value ?: _analysis.value ?: return
        val buf = masteredPreviewBuffer ?: sourcePreviewBuffer ?: return
        val id = "alb_${System.currentTimeMillis()}"
        viewModelScope.launch(Dispatchers.Default) {
            val fp = MasteringFingerprintAndLookup.computeFingerprint(buf)
            val item = AlbumTrackItem(
                id = id,
                name = _tags.value.title.ifBlank { ana.sourceName },
                integratedLufs = ana.loudness.integratedLufs,
                truePeakDbTp = ana.levels.truePeakDbTp,
                centroidHz = ana.spectrum.centroidHz,
                durationSec = ana.durationSeconds,
                tags = _tags.value,
                fingerprintHashCount = fp.subFingerprints.size
            )
            withContext(Dispatchers.Main) {
                albumFingerprints[id] = fp
                _albumTracks.value = _albumTracks.value + item
                recomputeAlbumSummary()
                _statusMessage.value = "Titre « ${item.name} » ajouté à l'album."
            }
        }
    }

    fun importAlbumTrack(uri: Uri) {
        val ctx = getApplication<Application>()
        val name = AudioFileDecoder.queryDisplayName(ctx, uri)
        viewModelScope.launch(Dispatchers.IO) {
            var stream: MasteringAudioStream? = null
            try {
                stream = MasteringSourceHelper.openFileStream(ctx, uri, name)
                val sr = stream.sampleRate
                val analyzer = MasteringAnalyzer(sr, name, _target.value)
                val block = FloatArray(4096 * 2)
                val maxPreview = sr * 12
                val preview = FloatArray(maxPreview * 2)
                var cur = 0
                while (isActive) {
                    val f = stream.readBlock(block, 4096)
                    if (f <= 0) break
                    analyzer.processBlock(block, f)
                    val copy = minOf(f, maxPreview - cur)
                    if (copy > 0) { System.arraycopy(block, 0, preview, cur * 2, copy * 2); cur += copy }
                }
                val ana = analyzer.finalizeAnalysis()
                val fp = MasteringFingerprintAndLookup.computeFingerprint(SampleBuffer(sr, 2, preview.copyOf(cur * 2)))
                val id = "alb_${System.currentTimeMillis()}"
                val item = AlbumTrackItem(
                    id = id,
                    name = name.substringBeforeLast('.'),
                    integratedLufs = ana.loudness.integratedLufs,
                    truePeakDbTp = ana.levels.truePeakDbTp,
                    centroidHz = ana.spectrum.centroidHz,
                    durationSec = ana.durationSeconds,
                    tags = AudioTags(title = name.substringBeforeLast('.')),
                    fingerprintHashCount = fp.subFingerprints.size
                )
                withContext(Dispatchers.Main) {
                    albumFingerprints[id] = fp
                    _albumTracks.value = _albumTracks.value + item
                    recomputeAlbumSummary()
                    _statusMessage.value = "Piste album « ${item.name} » importée."
                }
            } catch (t: Throwable) {
                withContext(Dispatchers.Main) { _statusMessage.value = "Import album échoué : ${t.message}" }
            } finally {
                try { stream?.close() } catch (_: Throwable) {}
            }
        }
    }

    fun moveAlbumTrack(from: Int, to: Int) {
        _albumTracks.value = MasteringAlbumManager.moveTrack(_albumTracks.value, from, to)
        recomputeAlbumSummary()
    }

    fun removeAlbumTrack(id: String) {
        albumFingerprints.remove(id)
        _albumTracks.value = _albumTracks.value.filterNot { it.id == id }
        recomputeAlbumSummary()
    }

    fun updateAlbumTrackGap(id: String, gapSec: Double) {
        _albumTracks.value = _albumTracks.value.map { if (it.id == id) it.copy(gapAfterSec = gapSec.coerceIn(0.0, 8.0)) else it }
        recomputeAlbumSummary()
    }

    fun batchCleanAlbumTags() {
        val (cleaned, count) = MasteringAlbumManager.batchCleanTags(_albumTracks.value, preserveRights = true)
        _albumTracks.value = cleaned
        recomputeAlbumSummary()
        _statusMessage.value = "Nettoyage par lot terminé ($count champ(s) corrigé(s), droits conservés)."
    }

    private fun recomputeAlbumSummary() {
        _albumSummary.value = MasteringAlbumManager.computeCoherence(
            tracks = _albumTracks.value,
            fingerprints = albumFingerprints,
            useAesTd1008Cap = _albumUseAesCap.value,
            targetLufs = _target.value.integratedLufs
        )
    }

    private data class RenderedMaster(val buffer: SampleBuffer, val maxGrDb: Double)

    private fun renderWithChain(
        source: SampleBuffer,
        chain: MasteringChain,
        highQuality: Boolean,
        forExport: Boolean = false
    ): RenderedMaster = renderWithConfig(source, chain, _cleanup.value, _enrichment.value, highQuality, forExport)

    private fun renderWithConfig(
        source: SampleBuffer,
        chain: MasteringChain,
        cleanupIn: CleanupSettings,
        enrichmentIn: EnrichmentSettings,
        highQuality: Boolean,
        forExport: Boolean = false
    ): RenderedMaster {
        val orig = source.ensureStereo()
        val cleanupCfg = if (forExport) cleanupIn.copy(deltaListenModule = null) else cleanupIn
        val cleaned = MasteringCleanupDsp.process(orig, cleanupCfg)
        // If auditioning what a single cleanup module removes, bypass enrichment/chain so the user hears strictly the delta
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
        // Latency compensation: drop leading lookahead frames so A/B stay sample-aligned!
        val aligned = FloatArray(frames * 2)
        System.arraycopy(padded, latency * 2, aligned, 0, frames * 2)
        val outBuf = SampleBuffer(sr, 2, aligned)
        val finalBuf = if (!forExport && _watermark.value.audiblePreviewTag) {
            MasteringWatermark.applyAudiblePreviewTag(outBuf)
        } else outBuf
        return RenderedMaster(finalBuf, dsp.maxLimiterReductionDb)
    }

    private fun renderMasteredPreview() {
        val src = sourcePreviewBuffer ?: return
        renderJob?.cancel()
        val curChain = _chain.value
        val curTarget = _target.value
        val hq = _highQualityMode.value
        renderJob = viewModelScope.launch(Dispatchers.Default) {
            val rendered = renderWithChain(src, curChain, highQuality = hq, forExport = false)
            if (!isActive) return@launch
            masteredPreviewBuffer = rendered.buffer
            _maxLimiterGrDb.value = rendered.maxGrDb
            val mastAnalyzer = MasteringAnalyzer(rendered.buffer.sampleRate, "Master traité", curTarget)
            mastAnalyzer.processBlock(rendered.buffer.interleavedPcm, rendered.buffer.frameCount)
            val mastResult = mastAnalyzer.finalizeAnalysis()
            _masteredAnalysis.value = mastResult
            _guardrailAlerts.value = MasteringAiEngine.evaluateGuardrails(
                MasteringAiEngine.IterationMeasurement(
                    integratedLufs = mastResult.loudness.integratedLufs,
                    truePeakDbTp = mastResult.levels.truePeakDbTp,
                    plrDb = mastResult.levels.plrDb,
                    maxLimiterGrDb = rendered.maxGrDb
                ),
                curTarget
            )
            recomputePlatformRows()
            updateReferenceReport()
            updateReferenceGainDb()
            if (abPlayer.isPlaying) {
                abPlayer.start(src, rendered.buffer, referencePreviewBuffer) {
                    _isAbPlaying.value = false
                }
            }
        }
    }

    private fun updateReferenceReport() {
        val refAna = referenceAnalysis ?: return
        val mastAna = _masteredAnalysis.value ?: _analysis.value ?: return
        _referenceReport.value = MasteringEnrichmentDsp.compareWithReference(mastAna, refAna)
    }

    private fun updateReferenceGainDb() {
        val refAna = referenceAnalysis ?: return
        val mastAna = _masteredAnalysis.value ?: _analysis.value ?: return
        val gainDb = (mastAna.loudness.integratedLufs - refAna.loudness.integratedLufs).coerceIn(-18.0, 18.0)
        abPlayer.referenceGainDb = gainDb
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
        aiJob?.cancel()
        abPlayer.stop()
        super.onCleared()
    }
}
