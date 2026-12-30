package com.example.pulseforge.files

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.pulseforge.audio.MicRecorder
import com.example.pulseforge.audio.ResamplerService
import com.example.pulseforge.audio.SamplePlayer
import com.example.pulseforge.model.PulseForgeProject
import com.example.pulseforge.model.SampleBuffer
import com.example.pulseforge.model.SampleItem
import com.example.pulseforge.model.SampleSlice
import com.example.pulseforge.model.SampleSource
import com.example.pulseforge.synth.SampleDspEditor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Coordinates the factory/user Sample Library, SAF import (WAV/MP3/M4A/OGG/FLAC),
 * AudioRecord mic capture, offline resampling, non-destructive waveform editor (with Undo),
 * transient/grid slicer, and AudioTrack preview player.
 */
class SamplesViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = SampleRepository(application)
    private val player = SamplePlayer()
    private val micRecorder = MicRecorder()

    private val _samples = MutableStateFlow<List<SampleItem>>(emptyList())
    val samples: StateFlow<List<SampleItem>> = _samples.asStateFlow()

    private val _selectedId = MutableStateFlow<String?>(null)
    val selectedId: StateFlow<String?> = _selectedId.asStateFlow()

    private val _activeBuffer = MutableStateFlow<SampleBuffer?>(null)
    val activeBuffer: StateFlow<SampleBuffer?> = _activeBuffer.asStateFlow()

    private val _waveformPeaks = MutableStateFlow(FloatArray(200))
    val waveformPeaks: StateFlow<FloatArray> = _waveformPeaks.asStateFlow()

    private val _slices = MutableStateFlow<List<SampleSlice>>(emptyList())
    val slices: StateFlow<List<SampleSlice>> = _slices.asStateFlow()

    private val _sliceModeTransient = MutableStateFlow(true)
    val sliceModeTransient: StateFlow<Boolean> = _sliceModeTransient.asStateFlow()

    private val _transientSensitivity = MutableStateFlow(0.55f)
    val transientSensitivity: StateFlow<Float> = _transientSensitivity.asStateFlow()

    private val _gridSliceCount = MutableStateFlow(8)
    val gridSliceCount: StateFlow<Int> = _gridSliceCount.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _activeTagFilter = MutableStateFlow("Tous")
    val activeTagFilter: StateFlow<String> = _activeTagFilter.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _canUndoEdit = MutableStateFlow(false)
    val canUndoEdit: StateFlow<Boolean> = _canUndoEdit.asStateFlow()

    private val _canRedoEdit = MutableStateFlow(false)
    val canRedoEdit: StateFlow<Boolean> = _canRedoEdit.asStateFlow()

    val isPreviewPlaying: StateFlow<Boolean> = player.isPlaying
    val previewPlayheadFrac: StateFlow<Float> = player.playheadFrac

    val isRecordingMic: StateFlow<Boolean> = micRecorder.isRecording
    val micInputLevel: StateFlow<Float> = micRecorder.inputLevel
    val micElapsedMs: StateFlow<Long> = micRecorder.elapsedMs

    private val editUndoStack = ArrayDeque<SampleBuffer>()
    private val editRedoStack = ArrayDeque<SampleBuffer>()

    init {
        viewModelScope.launch(Dispatchers.IO) {
            _isBusy.value = true
            val list = repository.loadOrSeedLibrary(48000)
            _samples.value = list
            list.firstOrNull()?.let { selectSampleInternal(it) }
            _isBusy.value = false
        }
    }

    override fun onCleared() {
        super.onCleared()
        player.stop()
        micRecorder.stopAndRetrieve()
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun setSearchQuery(q: String) {
        _searchQuery.value = q
    }

    fun setTagFilter(tag: String) {
        _activeTagFilter.value = tag
    }

    fun selectSample(item: SampleItem) {
        viewModelScope.launch(Dispatchers.IO) {
            selectSampleInternal(item)
        }
    }

    private fun selectSampleInternal(item: SampleItem) {
        player.stop()
        editUndoStack.clear()
        editRedoStack.clear()
        _canUndoEdit.value = false
        _canRedoEdit.value = false
        _selectedId.value = item.id
        repository.loadBuffer(item).onSuccess { buf ->
            _activeBuffer.value = buf
            _waveformPeaks.value = SampleDspEditor.computeWaveformPeaks(buf, 220)
            recomputeSlices(buf)
        }.onFailure { err ->
            _statusMessage.value = "Lecture impossible : ${err.message}"
        }
    }

    fun previewItem(item: SampleItem) {
        viewModelScope.launch(Dispatchers.IO) {
            if (_selectedId.value != item.id) {
                selectSampleInternal(item)
            }
            val buf = _activeBuffer.value ?: return@launch
            player.play(
                buffer = buf,
                startFrac = item.trimStartFrac,
                endFrac = item.trimEndFrac,
                loop = item.loopEnabled,
                loopStartFrac = item.loopStartFrac,
                loopEndFrac = item.loopEndFrac,
                pitchSemitones = item.pitchSemitones
            )
        }
    }

    fun playOrStopPreview(item: SampleItem) {
        if (isPreviewPlaying.value) {
            player.stop()
        } else {
            val buf = _activeBuffer.value ?: return
            player.play(
                buffer = buf,
                startFrac = item.trimStartFrac,
                endFrac = item.trimEndFrac,
                loop = item.loopEnabled,
                loopStartFrac = item.loopStartFrac,
                loopEndFrac = item.loopEndFrac,
                pitchSemitones = item.pitchSemitones
            )
        }
    }

    fun stopPreview() {
        player.stop()
    }

    fun playSlice(slice: SampleSlice) {
        val buf = _activeBuffer.value ?: return
        player.playSlice(buf, slice.startFrame, slice.endFrame)
    }

    // --- Import SAF (zero storage permission) ---

    fun importAudioUri(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            _isBusy.value = true
            val name = AudioFileDecoder.queryDisplayName(getApplication(), uri)
            AudioFileDecoder.decodeFromUri(getApplication(), uri).onSuccess { buf ->
                val saved = repository.saveNewSample(
                    name = name,
                    buffer = buf,
                    source = SampleSource.IMPORTED,
                    tags = listOf("Import")
                )
                _samples.value = repository.loadIndex()
                selectSampleInternal(saved)
                _statusMessage.value = "Importé : ${saved.name} (${saved.durationMs} ms)"
            }.onFailure { err ->
                _statusMessage.value = "Import échoué : ${err.message}"
            }
            _isBusy.value = false
        }
    }

    // --- Microphone recording ---

    fun startMicRecording() {
        player.stop()
        micRecorder.start(sampleRate = 48000, maxSeconds = 20) { err ->
            _statusMessage.value = err
        }
    }

    fun stopAndSaveMicRecording(name: String = "Prise micro") {
        viewModelScope.launch(Dispatchers.IO) {
            val buf = micRecorder.stopAndRetrieve()
            if (buf == null || buf.frameCount < 256) {
                _statusMessage.value = "Enregistrement trop court ou vide."
                return@launch
            }
            val clean = SampleDspEditor.normalize(buf, 0.94f)
            val saved = repository.saveNewSample(
                name = name,
                buffer = clean,
                source = SampleSource.RECORDED,
                tags = listOf("Micro")
            )
            _samples.value = repository.loadIndex()
            selectSampleInternal(saved)
            _statusMessage.value = "Enregistré : ${saved.name} (${saved.durationMs} ms)"
        }
    }

    fun cancelMicRecording() {
        micRecorder.stopAndRetrieve()
        _statusMessage.value = "Enregistrement micro annulé."
    }

    // --- Resampling / Bounce via PulseAudioEngine.renderOffline ---

    fun resampleProject(
        project: PulseForgeProject,
        mode: ResamplerService.ResampleMode,
        channelId: String? = null
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            _isBusy.value = true
            try {
                runCatching {
                    val chName = channelId?.let { id -> project.channels.firstOrNull { it.id == id }?.name }
                    val label = when (mode) {
                        ResamplerService.ResampleMode.SINGLE_CHANNEL -> "Bounce ${chName ?: "Canal"}"
                        ResamplerService.ResampleMode.MASTER_BAR -> "Bounce Master 1 mes"
                        ResamplerService.ResampleMode.MASTER_TWO_BARS -> "Bounce Master 2 mes"
                        ResamplerService.ResampleMode.ACTIVE_LOOP -> "Bounce Boucle"
                    }
                    val buf = ResamplerService.resample(project, mode, channelId)
                    repository.saveNewSample(
                        name = label,
                        buffer = buf,
                        source = SampleSource.RESAMPLED,
                        tags = listOf("Bounce")
                    )
                }.onSuccess { saved ->
                    _samples.value = repository.loadIndex()
                    selectSampleInternal(saved)
                    _statusMessage.value = "Resamplé : ${saved.name} (${saved.durationMs} ms)"
                }.onFailure { err ->
                    _statusMessage.value = "Resampling échoué : ${err.message}"
                }
            } finally {
                _isBusy.value = false
            }
        }
    }

    // --- Destructive/Undoable Waveform Editor ---

    private fun pushUndoSnapshot() {
        val current = _activeBuffer.value ?: return
        editUndoStack.addLast(current.copy())
        if (editUndoStack.size > 12) editUndoStack.removeFirst()
        editRedoStack.clear()
        _canUndoEdit.value = editUndoStack.isNotEmpty()
        _canRedoEdit.value = false
    }

    private fun applyBufferEdit(transformName: String, transform: (SampleBuffer) -> SampleBuffer) {
        val cur = _activeBuffer.value ?: return
        viewModelScope.launch(Dispatchers.IO) {
            _isBusy.value = true
            try {
                player.stop()
                pushUndoSnapshot()
                val next = transform(cur)
                _activeBuffer.value = next
                _waveformPeaks.value = SampleDspEditor.computeWaveformPeaks(next, 220)
                recomputeSlices(next)
                _statusMessage.value = transformName
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun editTrim(startFrac: Float, endFrac: Float) {
        applyBufferEdit("Sample rogné") { SampleDspEditor.trim(it, startFrac, endFrac) }
        updateSelectedMetadata { it.copy(trimStartFrac = 0f, trimEndFrac = 1f) }
    }

    fun editNormalize() {
        applyBufferEdit("Normalisé à -0,3 dBFS") { SampleDspEditor.normalize(it, 0.96f) }
    }

    fun editFadeInOut(fadeInFrac: Float = 0.08f, fadeOutFrac: Float = 0.14f) {
        applyBufferEdit("Fondus appliqués") { SampleDspEditor.applyFades(it, fadeInFrac, fadeOutFrac) }
    }

    fun editReverse() {
        applyBufferEdit("Inversé") { SampleDspEditor.reverse(it) }
    }

    fun editApplyPitch(semitones: Float) {
        if (kotlin.math.abs(semitones) < 0.1f) return
        applyBufferEdit("Pitch ${if (semitones > 0) "+" else ""}${"%.1f".format(semitones)} st") {
            SampleDspEditor.pitchShift(it, semitones)
        }
        updateSelectedMetadata { it.copy(pitchSemitones = 0f) }
    }

    fun editApplyTimeStretch(ratio: Float) {
        applyBufferEdit("Time-stretch ×${"%.2f".format(ratio)}") {
            SampleDspEditor.timeStretch(it, ratio)
        }
    }

    fun undoBufferEdit() {
        val prev = editUndoStack.removeLastOrNull() ?: return
        _activeBuffer.value?.let { cur ->
            editRedoStack.addLast(cur.copy())
            if (editRedoStack.size > 12) editRedoStack.removeFirst()
        }
        _canUndoEdit.value = editUndoStack.isNotEmpty()
        _canRedoEdit.value = editRedoStack.isNotEmpty()
        player.stop()
        _activeBuffer.value = prev
        _waveformPeaks.value = SampleDspEditor.computeWaveformPeaks(prev, 220)
        recomputeSlices(prev)
        _statusMessage.value = "Modification annulée"
    }

    fun redoBufferEdit() {
        val next = editRedoStack.removeLastOrNull() ?: return
        _activeBuffer.value?.let { cur ->
            editUndoStack.addLast(cur.copy())
            if (editUndoStack.size > 12) editUndoStack.removeFirst()
        }
        _canUndoEdit.value = editUndoStack.isNotEmpty()
        _canRedoEdit.value = editRedoStack.isNotEmpty()
        player.stop()
        _activeBuffer.value = next
        _waveformPeaks.value = SampleDspEditor.computeWaveformPeaks(next, 220)
        recomputeSlices(next)
        _statusMessage.value = "Modification rétablie"
    }

    fun saveEditedBufferAsCopy() {
        val selected = _samples.value.firstOrNull { it.id == _selectedId.value } ?: return
        val buf = _activeBuffer.value ?: return
        viewModelScope.launch(Dispatchers.IO) {
            val saved = repository.saveNewSample(
                name = "${selected.name} (édité)",
                buffer = buf,
                source = if (selected.isFactory) SampleSource.RESAMPLED else selected.source,
                tags = selected.tags
            )
            _samples.value = repository.loadIndex()
            selectSampleInternal(saved)
            _statusMessage.value = "Copie sauvegardée : ${saved.name}"
        }
    }

    fun overwriteEditedBuffer() {
        val selected = _samples.value.firstOrNull { it.id == _selectedId.value } ?: return
        if (selected.isFactory) {
            saveEditedBufferAsCopy()
            return
        }
        val buf = _activeBuffer.value ?: return
        viewModelScope.launch(Dispatchers.IO) {
            val updated = repository.overwriteBuffer(selected, buf)
            editUndoStack.clear()
            editRedoStack.clear()
            _canUndoEdit.value = false
            _canRedoEdit.value = false
            _samples.value = _samples.value.map { if (it.id == updated.id) updated else it }
            _statusMessage.value = "Sauvegardé dans ${updated.name}"
        }
    }

    // --- Slicer ---

    fun setSliceModeTransient(transient: Boolean) {
        _sliceModeTransient.value = transient
        _activeBuffer.value?.let { recomputeSlices(it) }
    }

    fun setTransientSensitivity(sens: Float) {
        _transientSensitivity.value = sens
        if (_sliceModeTransient.value) {
            _activeBuffer.value?.let { recomputeSlices(it) }
        }
    }

    fun setGridSliceCount(count: Int) {
        _gridSliceCount.value = count
        if (!_sliceModeTransient.value) {
            _activeBuffer.value?.let { recomputeSlices(it) }
        }
    }

    private fun recomputeSlices(buf: SampleBuffer) {
        _slices.value = if (_sliceModeTransient.value) {
            SampleDspEditor.detectTransientSlices(buf, _transientSensitivity.value)
        } else {
            SampleDspEditor.createGridSlices(buf, _gridSliceCount.value)
        }
    }

    // --- Metadata, Tags & Favorites ---

    fun updateSelectedMetadata(transform: (SampleItem) -> SampleItem) {
        val id = _selectedId.value ?: return
        val current = _samples.value.firstOrNull { it.id == id } ?: return
        val updated = transform(current)
        _samples.value = _samples.value.map { if (it.id == id) updated else it }
        viewModelScope.launch(Dispatchers.IO) {
            repository.updateItemMetadata(updated)
        }
    }

    fun toggleFavorite(item: SampleItem) {
        val updated = item.copy(favorite = !item.favorite)
        _samples.value = _samples.value.map { if (it.id == item.id) updated else it }
        viewModelScope.launch(Dispatchers.IO) {
            repository.updateItemMetadata(updated)
        }
    }

    fun toggleTagOnSelected(tag: String) {
        updateSelectedMetadata { item ->
            val next = if (tag in item.tags) item.tags - tag else item.tags + tag
            item.copy(tags = next)
        }
    }

    fun deleteSample(item: SampleItem) {
        if (item.isFactory) return
        viewModelScope.launch(Dispatchers.IO) {
            player.stop()
            val remaining = repository.deleteSample(item)
            _samples.value = remaining
            if (_selectedId.value == item.id) {
                remaining.firstOrNull()?.let { selectSampleInternal(it) }
            }
            _statusMessage.value = "Supprimé : ${item.name}"
        }
    }

    fun downloadSampleFromUrl(url: String, customName: String = "") {
        if (_isBusy.value) return
        viewModelScope.launch(Dispatchers.IO) {
            _isBusy.value = true
            try {
                _statusMessage.value = "Téléchargement audio en cours…"
                val result = RemoteSampleDownloader.downloadAndDecode(
                    context = getApplication(),
                    rawUrl = url,
                    customName = customName
                )
                result.onSuccess { (name, buffer) ->
                    val saved = repository.saveNewSample(
                        name = name,
                        buffer = buffer,
                        source = SampleSource.IMPORTED,
                        tags = listOf("Open")
                    )
                    _samples.value = repository.loadIndex()
                    selectSampleInternal(saved)
                    _statusMessage.value = "Sample téléchargé : ${saved.name} (${saved.durationMs} ms)"
                }.onFailure { err ->
                    _statusMessage.value = "Téléchargement échoué : ${err.message}"
                }
            } finally {
                _isBusy.value = false
            }
        }
    }
}
