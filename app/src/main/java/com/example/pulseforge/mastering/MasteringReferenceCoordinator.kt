package com.example.pulseforge.mastering

import android.app.Application
import android.net.Uri
import com.example.pulseforge.files.AudioFileDecoder
import com.example.pulseforge.model.SampleBuffer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Coordinates M2/M3 reference track loading, A/B latency-compensated playback,
 * monitor simulation, AAC codec preview, and single/batch audio exports.
 */
internal class MasteringReferenceCoordinator(
    private val app: Application,
    private val scope: CoroutineScope,
    private val abPlayer: MasteringAbPlayer,
    private val targetProvider: () -> MasteringTarget,
    private val chainProvider: () -> MasteringChain,
    private val analysisProvider: () -> MasteringAnalysis?,
    private val masteredAnalysisProvider: () -> MasteringAnalysis?,
    private val selectedSourceNameProvider: () -> String,
    private val tagsProvider: () -> AudioTags,
    private val watermarkProvider: () -> WatermarkSettings,
    private val renderForExport: (SampleBuffer) -> MasteringStreamRunner.RenderedMaster,
    private val onProgress: (MasteringProgress) -> Unit,
    private val onStatus: (String) -> Unit
) {
    var sourcePreviewBuffer: SampleBuffer? = null
    var masteredPreviewBuffer: SampleBuffer? = null
    var referencePreviewBuffer: SampleBuffer? = null
    var referenceAnalysis: MasteringAnalysis? = null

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

    private val _codecPreview = MutableStateFlow<CodecPreviewResult?>(null)
    val codecPreview: StateFlow<CodecPreviewResult?> = _codecPreview.asStateFlow()

    fun activateDeltaMonitor() {
        _monitorSource.value = AbMonitorSource.MASTER
        _listenMaster.value = true
        abPlayer.monitorSource = AbMonitorSource.MASTER
    }

    fun selectMonitorSource(src: AbMonitorSource) {
        if (src == AbMonitorSource.REFERENCE && referencePreviewBuffer == null) {
            onStatus("Importez d'abord un morceau de référence.")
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
        val name = AudioFileDecoder.queryDisplayName(app, uri)
        onStatus("Analyse de la référence « $name »…")
        scope.launch(Dispatchers.IO) {
            try {
                val bundle = MasteringStreamRunner.analyzeFileSource(
                    app = app,
                    uri = uri,
                    displayName = name,
                    target = targetProvider(),
                    isCancelled = { !isActive },
                    onProgress = { _, _ -> }
                )
                withContext(Dispatchers.Main) {
                    referencePreviewBuffer = bundle.previewBuffer
                    referenceAnalysis = bundle.analysis
                    updateReferenceReport()
                    updateReferenceGainDb()
                    onStatus("Référence « $name » chargée (${String.format(java.util.Locale.FRANCE, "%.1f", bundle.analysis.loudness.integratedLufs)} LUFS).")
                    if (abPlayer.isPlaying) {
                        val orig = sourcePreviewBuffer
                        val mast = masteredPreviewBuffer ?: orig
                        if (orig != null && mast != null) {
                            abPlayer.start(orig, mast, referencePreviewBuffer) { _isAbPlaying.value = false }
                        }
                    }
                }
            } catch (t: Throwable) {
                withContext(Dispatchers.Main) { onStatus("Import référence échoué : ${t.message}") }
            }
        }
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

    fun refreshAbIfPlaying(orig: SampleBuffer, mast: SampleBuffer) {
        if (abPlayer.isPlaying) {
            abPlayer.start(orig, mast, referencePreviewBuffer) {
                _isAbPlaying.value = false
            }
        }
    }

    fun listenAtPlatformGain(row: PlatformCheckRow) {
        _previewGainDb.value = row.platformGainDb
        abPlayer.playbackGainDb = row.platformGainDb
        onStatus("Écoute normalisée ${row.target.name} (${String.format(java.util.Locale.FRANCE, "%.1f", row.platformGainDb)} dB).")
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

    fun updateReferenceReport() {
        val refAna = referenceAnalysis ?: return
        val mastAna = masteredAnalysisProvider() ?: analysisProvider() ?: return
        _referenceReport.value = MasteringEnrichmentDsp.compareWithReference(mastAna, refAna)
    }

    fun updateReferenceGainDb() {
        val refAna = referenceAnalysis ?: return
        val mastAna = masteredAnalysisProvider() ?: analysisProvider() ?: return
        val gainDb = (mastAna.loudness.integratedLufs - refAna.loudness.integratedLufs).coerceIn(-18.0, 18.0)
        abPlayer.referenceGainDb = gainDb
    }

    fun runCodecPreview() {
        val buf = masteredPreviewBuffer ?: sourcePreviewBuffer ?: return
        onStatus("Aperçu codec AAC en cours…")
        scope.launch(Dispatchers.IO) {
            val res = MasteringExporter.runAacCodecPreview(app, buf)
            withContext(Dispatchers.Main) {
                res.fold(
                    onSuccess = {
                        _codecPreview.value = it
                        onStatus(it.message)
                    },
                    onFailure = {
                        onStatus("Aperçu codec impossible : ${it.message}")
                    }
                )
            }
        }
    }

    fun exportSingleFormat(
        format: MasteringExportFormat,
        sampleRate: Int,
        onBytesReady: (ByteArray) -> Unit
    ) {
        val orig = sourcePreviewBuffer ?: return
        onProgress(MasteringProgress(true, 0.2f, "Rendu haute qualité (${format.label})…"))
        scope.launch(Dispatchers.IO) {
            val processed = renderForExport(orig)
            val wmBuffer = MasteringWatermark.embed(processed.buffer, watermarkProvider())
            onProgress(MasteringProgress(true, 0.65f, "Encodage ${format.extension.uppercase()} ${sampleRate / 1000} kHz…"))
            val res = MasteringStreamRunner.exportSingleFormatBytes(
                app = app,
                wmBuffer = wmBuffer,
                format = format,
                sampleRate = sampleRate,
                tags = tagsProvider()
            )
            withContext(Dispatchers.Main) {
                onProgress(MasteringProgress(false, 1f, "Export terminé"))
                res.fold(
                    onSuccess = onBytesReady,
                    onFailure = { onStatus("Export échoué : ${it.message}") }
                )
            }
        }
    }

    fun exportBatchToAppStorage(formats: Set<MasteringExportFormat>, sampleRate: Int) {
        val orig = sourcePreviewBuffer ?: return
        if (formats.isEmpty()) return
        onProgress(MasteringProgress(true, 0.1f, "Export multiple (${formats.size} formats)…"))
        scope.launch(Dispatchers.IO) {
            val processed = renderForExport(orig)
            val wmBuffer = MasteringWatermark.embed(processed.buffer, watermarkProvider())
            val saved = MasteringStreamRunner.exportBatchFiles(
                app = app,
                wmBuffer = wmBuffer,
                sourceDisplayName = selectedSourceNameProvider(),
                formats = formats,
                sampleRate = sampleRate,
                tags = tagsProvider()
            ) { done, total ->
                onProgress(MasteringProgress(true, done.toFloat() / total, "Encodé $done/$total"))
            }
            withContext(Dispatchers.Main) {
                onProgress(MasteringProgress(false, 1f, "Export multiple terminé"))
                onStatus("${saved.size} fichier(s) enregistrés dans files/masters/.")
            }
        }
    }
}
