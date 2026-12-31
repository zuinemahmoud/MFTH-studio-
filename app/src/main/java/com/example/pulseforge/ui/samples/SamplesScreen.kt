package com.example.pulseforge.ui.samples

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.pulseforge.files.SamplesViewModel
import com.example.pulseforge.model.PulseForgeProject
import com.example.pulseforge.model.SampleItem
import com.example.pulseforge.model.SampleSlice
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalStudioPalette

private enum class SampleInspectorTab(val label: String) {
    EDITOR("Éditeur"),
    SLICER("Découpeur"),
    INFO("Tags & Infos")
}

@Composable
fun SamplesScreen(
    samplesViewModel: SamplesViewModel,
    project: PulseForgeProject,
    onSendSliceToRack: (slices: List<SampleSlice>, sampleName: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalStudioPalette.current
    val context = LocalContext.current
    val samples by samplesViewModel.samples.collectAsStateWithLifecycle()
    val selectedId by samplesViewModel.selectedId.collectAsStateWithLifecycle()
    val peaks by samplesViewModel.waveformPeaks.collectAsStateWithLifecycle()
    val slices by samplesViewModel.slices.collectAsStateWithLifecycle()
    val sliceTransient by samplesViewModel.sliceModeTransient.collectAsStateWithLifecycle()
    val transientSens by samplesViewModel.transientSensitivity.collectAsStateWithLifecycle()
    val gridCount by samplesViewModel.gridSliceCount.collectAsStateWithLifecycle()
    val searchQuery by samplesViewModel.searchQuery.collectAsStateWithLifecycle()
    val activeFilter by samplesViewModel.activeTagFilter.collectAsStateWithLifecycle()
    val isBusy by samplesViewModel.isBusy.collectAsStateWithLifecycle()
    val statusMsg by samplesViewModel.statusMessage.collectAsStateWithLifecycle()
    val canUndoEdit by samplesViewModel.canUndoEdit.collectAsStateWithLifecycle()
    val canRedoEdit by samplesViewModel.canRedoEdit.collectAsStateWithLifecycle()
    val isPlaying by samplesViewModel.isPreviewPlaying.collectAsStateWithLifecycle()
    val playheadFrac by samplesViewModel.previewPlayheadFrac.collectAsStateWithLifecycle()
    val isRecordingMic by samplesViewModel.isRecordingMic.collectAsStateWithLifecycle()
    val micLevel by samplesViewModel.micInputLevel.collectAsStateWithLifecycle()
    val micElapsedMs by samplesViewModel.micElapsedMs.collectAsStateWithLifecycle()

    var inspectorTab by remember { mutableStateOf(SampleInspectorTab.EDITOR) }
    var showResampleDialog by remember { mutableStateOf(false) }
    var showMicDialog by remember { mutableStateOf(false) }
    var showOpenLibrariesDialog by remember { mutableStateOf(false) }
    var micPermissionError by remember { mutableStateOf<String?>(null) }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            samplesViewModel.importAudioUri(uri)
        }
    }

    val micPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            micPermissionError = null
            showMicDialog = true
            samplesViewModel.startMicRecording()
        } else {
            micPermissionError = "Autorisation microphone refusée. Activez-la dans les paramètres pour enregistrer."
        }
    }

    val filteredSamples = remember(samples, searchQuery, activeFilter) {
        val q = searchQuery.trim().lowercase()
        samples.filter { item ->
            val matchFilter = when (activeFilter) {
                "Tous" -> true
                "Favoris" -> item.favorite
                else -> item.tags.any { it.equals(activeFilter, ignoreCase = true) }
            }
            val matchQuery = q.isEmpty() ||
                item.name.lowercase().contains(q) ||
                item.tags.any { it.lowercase().contains(q) }
            matchFilter && matchQuery
        }
    }

    val selectedItem = samples.firstOrNull { it.id == selectedId } ?: filteredSamples.firstOrNull()

    Row(
        modifier = modifier
            .fillMaxSize()
            .padding(8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // LEFT PANE
        Column(
            modifier = Modifier
                .width(285.dp)
                .fillMaxHeight()
                .clip(RoundedCornerShape(10.dp))
                .background(palette.console)
                .border(1.dp, palette.border, RoundedCornerShape(10.dp))
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                SampleActionPill(
                    label = "Import",
                    icon = Icons.Filled.FileOpen,
                    accent = palette.primary,
                    onClick = { importLauncher.launch(arrayOf("audio/*", "application/ogg")) },
                    modifier = Modifier.weight(1f).testTag("samples_import_button")
                )
                SampleActionPill(
                    label = "Micro",
                    icon = Icons.Filled.Mic,
                    accent = palette.danger,
                    onClick = {
                        val hasPerm = ContextCompat.checkSelfPermission(
                            context, Manifest.permission.RECORD_AUDIO
                        ) == PackageManager.PERMISSION_GRANTED
                        if (hasPerm) {
                            micPermissionError = null
                            showMicDialog = true
                            samplesViewModel.startMicRecording()
                        } else {
                            micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    },
                    modifier = Modifier.weight(1f).testTag("samples_mic_button")
                )
                SampleActionPill(
                    label = "Bounce",
                    icon = Icons.Filled.GraphicEq,
                    accent = palette.secondary,
                    onClick = { showResampleDialog = true },
                    modifier = Modifier.weight(1f).testTag("samples_resample_button")
                )
            }
            SampleActionPill(
                label = "Bibliothèques open & URL",
                icon = Icons.Filled.Public,
                accent = palette.positive,
                onClick = { showOpenLibrariesDialog = true },
                modifier = Modifier.fillMaxWidth().testTag("samples_open_libraries_button")
            )

            if (isBusy) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth().height(3.dp),
                    color = palette.primary,
                    trackColor = palette.surface
                )
            }

            micPermissionError?.let { err ->
                Text(
                    text = err,
                    style = MaterialTheme.typography.labelSmall.copy(color = palette.danger, fontSize = 10.sp)
                )
            }

            OutlinedTextField(
                value = searchQuery,
                onValueChange = samplesViewModel::setSearchQuery,
                placeholder = { Text("Rechercher nom ou tag…", fontSize = 12.sp, color = palette.textMuted) },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = palette.textSecondary, modifier = Modifier.size(16.dp)) },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = palette.primary,
                    unfocusedBorderColor = palette.borderSubtle,
                    focusedTextColor = palette.textPrimary,
                    unfocusedTextColor = palette.textPrimary,
                    focusedContainerColor = palette.background,
                    unfocusedContainerColor = palette.background
                ),
                modifier = Modifier.fillMaxWidth().testTag("samples_search_input")
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                val filterChips = listOf("Tous", "Favoris") + SampleItem.ALL_PRESET_TAGS
                filterChips.forEach { tag ->
                    val selected = activeFilter == tag
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .height(48.dp)
                            .padding(vertical = 7.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (selected) palette.primary.copy(alpha = 0.22f) else palette.surface)
                            .border(1.dp, if (selected) palette.primary else palette.borderSubtle, RoundedCornerShape(6.dp))
                            .clickable { samplesViewModel.setTagFilter(tag) }
                            .padding(horizontal = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = tag,
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = if (selected) palette.primary else palette.textSecondary,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                fontSize = 10.sp
                            )
                        )
                    }
                }
            }

            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                items(filteredSamples, key = { it.id }) { item ->
                    val selected = item.id == selectedItem?.id
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .height(50.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (selected) palette.primary.copy(alpha = 0.16f) else palette.surface)
                            .border(1.dp, if (selected) palette.primary else palette.borderSubtle, RoundedCornerShape(8.dp))
                            .clickable { samplesViewModel.selectSample(item) }
                            .padding(horizontal = 6.dp)
                            .testTag("sample_row_${item.id}"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        IconButton(onClick = { samplesViewModel.previewItem(item) }) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = "Pré-écouter", tint = if (selected) palette.primary else palette.secondary, modifier = Modifier.size(18.dp))
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.name,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    color = if (selected) palette.primary else palette.textPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                            Text(
                                text = "${item.source.label} · ${item.durationMs} ms · ${item.tags.joinToString(", ")}",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = palette.textMuted,
                                    fontSize = 9.sp,
                                    fontFamily = JetBrainsMonoFontFamily
                                )
                            )
                        }
                        IconButton(onClick = { samplesViewModel.toggleFavorite(item) }) {
                            Icon(
                                imageVector = if (item.favorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                                contentDescription = "Favori",
                                tint = if (item.favorite) palette.danger else palette.textMuted,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }

        // RIGHT PANE
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(10.dp))
                .background(palette.console)
                .border(1.dp, palette.border, RoundedCornerShape(10.dp))
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (selectedItem == null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("Sélectionnez ou importez un sample", color = palette.textSecondary)
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Filled.AudioFile, contentDescription = null, tint = palette.primary, modifier = Modifier.size(18.dp))
                    Text(
                        text = selectedItem.name,
                        style = MaterialTheme.typography.titleSmall.copy(color = palette.textPrimary, fontWeight = FontWeight.Bold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    SampleInspectorTab.entries.forEach { tab ->
                        val active = inspectorTab == tab
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .height(48.dp)
                                .padding(vertical = 5.dp)
                                .clip(RoundedCornerShape(7.dp))
                                .background(if (active) palette.secondary.copy(alpha = 0.22f) else palette.surface)
                                .border(1.dp, if (active) palette.secondary else palette.borderSubtle, RoundedCornerShape(7.dp))
                                .clickable { inspectorTab = tab }
                                .padding(horizontal = 10.dp)
                                .testTag("samples_subtab_${tab.name.lowercase()}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = tab.label,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = if (active) palette.secondary else palette.textSecondary,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .height(48.dp)
                            .padding(vertical = 5.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(palette.positive.copy(alpha = 0.18f))
                            .border(1.dp, palette.positive, RoundedCornerShape(7.dp))
                            .clickable {
                                onSendSliceToRack(
                                    listOf(SampleSlice(0, 0, selectedItem.frameCount.coerceAtLeast(1))),
                                    selectedItem.name
                                )
                            }
                            .padding(horizontal = 8.dp)
                            .testTag("samples_add_to_rack_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            Icon(
                                imageVector = Icons.Filled.Add,
                                contentDescription = "Ajouter au Rack",
                                tint = palette.positive,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Ajouter au Rack",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = palette.positive,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .height(48.dp)
                            .padding(vertical = 5.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(if (isPlaying) palette.danger.copy(alpha = 0.26f) else palette.primary.copy(alpha = 0.22f))
                            .border(1.dp, if (isPlaying) palette.danger else palette.primary, RoundedCornerShape(7.dp))
                            .clickable { samplesViewModel.playOrStopPreview(selectedItem) }
                            .padding(horizontal = 10.dp)
                            .testTag("samples_play_preview"),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                                contentDescription = "Lecture pré-écoute",
                                tint = if (isPlaying) palette.danger else palette.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = if (isPlaying) "Stop" else "Écouter",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = if (isPlaying) palette.danger else palette.primary,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                        }
                    }
                }

                WaveformDisplay(
                    peaks = peaks,
                    trimStart = selectedItem.trimStartFrac,
                    trimEnd = selectedItem.trimEndFrac,
                    loopEnabled = selectedItem.loopEnabled,
                    loopStart = selectedItem.loopStartFrac,
                    loopEnd = selectedItem.loopEndFrac,
                    playheadFrac = if (isPlaying) playheadFrac else -1f,
                    slices = if (inspectorTab == SampleInspectorTab.SLICER) slices else emptyList(),
                    totalFrames = selectedItem.frameCount,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(104.dp)
                        .testTag("samples_waveform_canvas")
                )

                statusMsg?.let { msg ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(6.dp))
                            .background(palette.primary.copy(alpha = 0.12f))
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(msg, style = MaterialTheme.typography.labelSmall.copy(color = palette.primary, fontSize = 10.sp))
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .height(48.dp)
                                .clickable { samplesViewModel.clearStatusMessage() }
                                .padding(horizontal = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                "OK",
                                style = MaterialTheme.typography.labelSmall.copy(color = palette.secondary, fontWeight = FontWeight.Bold)
                            )
                        }
                    }
                }

                when (inspectorTab) {
                    SampleInspectorTab.EDITOR -> SampleEditorPanel(
                        item = selectedItem,
                        canUndo = canUndoEdit,
                        canRedo = canRedoEdit,
                        onUpdateItem = { samplesViewModel.updateSelectedMetadata(it) },
                        onTrim = samplesViewModel::editTrim,
                        onNormalize = samplesViewModel::editNormalize,
                        onFade = { samplesViewModel.editFadeInOut() },
                        onReverse = samplesViewModel::editReverse,
                        onApplyPitch = samplesViewModel::editApplyPitch,
                        onApplyStretch = samplesViewModel::editApplyTimeStretch,
                        onUndo = samplesViewModel::undoBufferEdit,
                        onRedo = samplesViewModel::redoBufferEdit,
                        onSaveCopy = samplesViewModel::saveEditedBufferAsCopy,
                        onOverwrite = samplesViewModel::overwriteEditedBuffer,
                        modifier = Modifier.weight(1f)
                    )

                    SampleInspectorTab.SLICER -> SampleSlicerPanel(
                        slices = slices,
                        sampleName = selectedItem.name,
                        transientMode = sliceTransient,
                        sensitivity = transientSens,
                        gridCount = gridCount,
                        onToggleMode = samplesViewModel::setSliceModeTransient,
                        onSensitivityChange = samplesViewModel::setTransientSensitivity,
                        onGridCountChange = samplesViewModel::setGridSliceCount,
                        onPlaySlice = samplesViewModel::playSlice,
                        onSendToRack = { onSendSliceToRack(slices, selectedItem.name) },
                        modifier = Modifier.weight(1f)
                    )

                    SampleInspectorTab.INFO -> SampleInfoPanel(
                        item = selectedItem,
                        onRename = { newName -> samplesViewModel.updateSelectedMetadata { it.copy(name = newName) } },
                        onToggleTag = samplesViewModel::toggleTagOnSelected,
                        onToggleFavorite = { samplesViewModel.toggleFavorite(selectedItem) },
                        onDelete = { samplesViewModel.deleteSample(selectedItem) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }

    if (showMicDialog) {
        MicRecordingDialog(
            isRecording = isRecordingMic,
            inputLevel = micLevel,
            elapsedMs = micElapsedMs,
            onStopAndSave = { customName ->
                showMicDialog = false
                samplesViewModel.stopAndSaveMicRecording(customName)
            },
            onCancel = {
                showMicDialog = false
                samplesViewModel.cancelMicRecording()
            }
        )
    }

    if (showResampleDialog) {
        ResampleDialog(
            project = project,
            onDismiss = { showResampleDialog = false },
            onBounce = { mode, chId ->
                showResampleDialog = false
                samplesViewModel.resampleProject(project, mode, chId)
            }
        )
    }

    if (showOpenLibrariesDialog) {
        OpenSampleLibrariesDialog(
            isDownloading = isBusy,
            statusMessage = statusMsg,
            onDownloadUrl = { url, customName ->
                samplesViewModel.downloadSampleFromUrl(url, customName)
            },
            onDismiss = { showOpenLibrariesDialog = false }
        )
    }
}
