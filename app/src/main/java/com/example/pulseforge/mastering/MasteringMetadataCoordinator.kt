package com.example.pulseforge.mastering

import android.app.Application
import android.content.Context
import android.net.Uri
import com.example.pulseforge.model.PulseForgeProject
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
 * Manages M5 Tags, ISO IDs, Chromaprint/AcoustID lookup, audio watermarking, and Album coherence
 * extracted cleanly from [MasteringViewModel].
 */
internal class MasteringMetadataCoordinator(
    private val app: Application,
    private val scope: CoroutineScope,
    private val targetProvider: () -> MasteringTarget,
    private val preferredPreviewBuffer: () -> SampleBuffer?,
    private val preferredAnalysis: () -> MasteringAnalysis?,
    private val onStatus: (String) -> Unit,
    private val onRenderPreview: () -> Unit
) {
    private val m5Prefs = app.getSharedPreferences("pulseforge_mastering_m5", Context.MODE_PRIVATE)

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

    fun updateTags(next: AudioTags) { _tags.value = next }

    fun previewTagCleanup(preserveRights: Boolean) {
        _tagCleanupPreview.value = MasteringTagsAndIds.previewCleanup(_tags.value, preserveRights)
    }

    fun applyTagCleanup() {
        val prev = _tagCleanupPreview.value ?: return
        _tags.value = prev.cleaned
        _tagCleanupPreview.value = null
        onStatus("Tags nettoyés (${prev.diffs.size} champ(s) corrigé(s)).")
    }

    fun dismissTagCleanup() { _tagCleanupPreview.value = null }

    fun suggestTags(project: PulseForgeProject) {
        _tagSuggestion.value = MasteringTagsAndIds.suggestMetadataLocally(preferredAnalysis(), project)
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
        onStatus("Suggestions appliquées.")
    }

    fun dismissTagSuggestion() { _tagSuggestion.value = null }

    fun computeFingerprint() {
        val buf = preferredPreviewBuffer() ?: return
        scope.launch(Dispatchers.Default) {
            val fp = MasteringFingerprintAndLookup.computeFingerprint(buf)
            withContext(Dispatchers.Main) {
                _fingerprint.value = fp
                onStatus("Empreinte Chromaprint calculée (${fp.subFingerprints.size} sous-empreintes).")
            }
        }
    }

    fun updateAcoustIdKey(key: String) {
        _acoustIdKey.value = key
        m5Prefs.edit().putString("acoustid_key", key.trim()).apply()
    }

    fun lookupAcoustId() {
        val buf = preferredPreviewBuffer() ?: return
        _lookupBusy.value = true
        scope.launch(Dispatchers.IO) {
            val fp = _fingerprint.value ?: MasteringFingerprintAndLookup.computeFingerprint(buf)
            val res = MasteringFingerprintAndLookup.lookupAcoustIdAndMusicBrainz(fp, _acoustIdKey.value)
            withContext(Dispatchers.Main) {
                _fingerprint.value = fp
                _lookupBusy.value = false
                res.fold(
                    onSuccess = { list ->
                        _lookupMatches.value = list
                        onStatus(if (list.isEmpty()) "Aucune correspondance AcoustID trouvée." else "${list.size} correspondance(s) trouvée(s).")
                    },
                    onFailure = { err -> onStatus("AcoustID : ${err.message}") }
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
        onStatus("Métadonnées importées depuis AcoustID / MusicBrainz.")
    }

    fun updateWatermark(transform: (WatermarkSettings) -> WatermarkSettings) {
        _watermark.value = transform(_watermark.value)
        onRenderPreview()
    }

    fun detectWatermarkOnCurrent() {
        val buf = preferredPreviewBuffer() ?: return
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
        val ana = preferredAnalysis() ?: return
        val buf = preferredPreviewBuffer() ?: return
        val id = "alb_${System.currentTimeMillis()}"
        scope.launch(Dispatchers.Default) {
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
                onStatus("Titre « ${item.name} » ajouté à l'album.")
            }
        }
    }

    fun importAlbumTrack(uri: Uri) {
        scope.launch(Dispatchers.IO) {
            try {
                val (item, fp) = MasteringStreamRunner.buildAlbumTrackFromFile(
                    app = app,
                    uri = uri,
                    target = targetProvider(),
                    isCancelled = { !isActive }
                )
                withContext(Dispatchers.Main) {
                    albumFingerprints[item.id] = fp
                    _albumTracks.value = _albumTracks.value + item
                    recomputeAlbumSummary()
                    onStatus("Piste album « ${item.name} » importée.")
                }
            } catch (t: Throwable) {
                withContext(Dispatchers.Main) { onStatus("Import album échoué : ${t.message}") }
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
        _albumTracks.value = _albumTracks.value.map {
            if (it.id == id) it.copy(gapAfterSec = gapSec.coerceIn(0.0, 8.0)) else it
        }
        recomputeAlbumSummary()
    }

    fun batchCleanAlbumTags() {
        val (cleaned, count) = MasteringAlbumManager.batchCleanTags(_albumTracks.value, preserveRights = true)
        _albumTracks.value = cleaned
        recomputeAlbumSummary()
        onStatus("Nettoyage par lot terminé ($count champ(s) corrigé(s), droits conservés).")
    }

    private fun recomputeAlbumSummary() {
        _albumSummary.value = MasteringAlbumManager.computeCoherence(
            tracks = _albumTracks.value,
            fingerprints = albumFingerprints,
            useAesTd1008Cap = _albumUseAesCap.value,
            targetLufs = targetProvider().integratedLufs
        )
    }
}
