package com.example.pulseforge.mastering

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.pulseforge.files.AudioFileDecoder
import com.example.pulseforge.model.PulseForgeProject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Coordinates non-destructive Mastering M1 source selection, block-by-block streaming analysis,
 * cancellation, and analysis history without modifying project or source audio files.
 */
class MasteringViewModel(application: Application) : AndroidViewModel(application) {

    private val _selectedSource = MutableStateFlow<MasteringSource>(MasteringSource.ProjectMaster(bars = 4))
    val selectedSource: StateFlow<MasteringSource> = _selectedSource.asStateFlow()

    private val _projectBars = MutableStateFlow(4)
    val projectBars: StateFlow<Int> = _projectBars.asStateFlow()

    private val _target = MutableStateFlow(MasteringTarget.STREAMING_DEFAULT)
    val target: StateFlow<MasteringTarget> = _target.asStateFlow()

    private val _analysis = MutableStateFlow<MasteringAnalysis?>(null)
    val analysis: StateFlow<MasteringAnalysis?> = _analysis.asStateFlow()

    private val _history = MutableStateFlow<List<MasteringAnalysis>>(emptyList())
    val history: StateFlow<List<MasteringAnalysis>> = _history.asStateFlow()

    private val _progress = MutableStateFlow(MasteringProgress())
    val progress: StateFlow<MasteringProgress> = _progress.asStateFlow()

    private var activeJob: Job? = null

    fun selectMasterSource() {
        _selectedSource.value = MasteringSource.ProjectMaster(bars = _projectBars.value)
    }

    fun selectStemSource(channelId: String, channelName: String) {
        _selectedSource.value = MasteringSource.ProjectStem(
            channelId = channelId,
            channelName = channelName,
            bars = _projectBars.value
        )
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

    fun importFileAndAnalyze(uri: Uri) {
        val ctx = getApplication<Application>()
        val name = AudioFileDecoder.queryDisplayName(ctx, uri)
        val source = MasteringSource.ImportedFile(uriString = uri.toString(), fileName = name)
        _selectedSource.value = source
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

    private fun runProjectAnalysis(project: PulseForgeProject, source: MasteringSource) {
        activeJob?.cancel()
        _progress.value = MasteringProgress(isRunning = true, fraction = 0.02f, stageLabel = "Préparation du flux projet…")
        val targetNow = _target.value
        activeJob = viewModelScope.launch(Dispatchers.Default) {
            try {
                val result = MasteringSourceHelper.analyzeProject(
                    project = project,
                    source = source,
                    target = targetNow,
                    sampleRate = 48000,
                    isCancelled = { !isActive },
                    onProgress = { frac, label ->
                        _progress.value = MasteringProgress(isRunning = true, fraction = frac, stageLabel = label)
                    }
                )
                if (!isActive) return@launch
                publishResult(result)
            } catch (_: CancellationException) {
                _progress.value = MasteringProgress(isRunning = false, stageLabel = "Analyse annulée")
            } catch (t: Throwable) {
                _progress.value = MasteringProgress(
                    isRunning = false,
                    errorMessage = "Impossible d'analyser le projet : ${t.message ?: "erreur inconnue"}"
                )
            }
        }
    }

    private fun runFileAnalysis(uri: Uri, displayName: String) {
        activeJob?.cancel()
        _progress.value = MasteringProgress(isRunning = true, fraction = 0.02f, stageLabel = "Ouverture de $displayName…")
        val ctx = getApplication<Application>()
        val targetNow = _target.value
        activeJob = viewModelScope.launch(Dispatchers.IO) {
            var stream: MasteringAudioStream? = null
            try {
                stream = MasteringSourceHelper.openFileStream(ctx, uri, displayName)
                val analyzer = MasteringAnalyzer(
                    sampleRate = stream.sampleRate,
                    sourceName = displayName,
                    target = targetNow
                )
                val block = FloatArray(4096 * 2)
                var framesReadTotal = 0L
                val estimated = stream.estimatedTotalFrames.coerceAtLeast(1L)

                while (isActive) {
                    val frames = stream.readBlock(block, 4096)
                    if (frames <= 0) break
                    analyzer.processBlock(block, frames)
                    framesReadTotal += frames
                    val frac = if (stream.estimatedTotalFrames > 0L) {
                        (0.05f + 0.88f * (framesReadTotal.toFloat() / estimated.toFloat())).coerceIn(0.05f, 0.93f)
                    } else {
                        0.5f
                    }
                    _progress.value = MasteringProgress(
                        isRunning = true,
                        fraction = frac,
                        stageLabel = "Analyse par blocs (${(frac * 100).toInt()} %)"
                    )
                }
                if (!isActive) return@launch
                require(framesReadTotal > 0L) { "Fichier audio vide ou non décodable." }
                _progress.value = MasteringProgress(isRunning = true, fraction = 0.96f, stageLabel = "Calcul des diagnostics…")
                val result = analyzer.finalizeAnalysis()
                publishResult(result)
            } catch (_: CancellationException) {
                _progress.value = MasteringProgress(isRunning = false, stageLabel = "Analyse annulée")
            } catch (t: Throwable) {
                _progress.value = MasteringProgress(
                    isRunning = false,
                    errorMessage = "Import/analyse impossible : ${t.message ?: "format non pris en charge"}"
                )
            } finally {
                try { stream?.close() } catch (_: Throwable) {}
            }
        }
    }

    private fun publishResult(result: MasteringAnalysis) {
        _analysis.value = result
        _history.value = (listOf(result) + _history.value).take(8)
        _progress.value = MasteringProgress(isRunning = false, fraction = 1f, stageLabel = "Analyse terminée")
    }

    override fun onCleared() {
        activeJob?.cancel()
        super.onCleared()
    }
}
