package com.example.pulseforge.ui.samples

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Loop
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.pulseforge.audio.ResamplerService
import com.example.pulseforge.files.SamplesViewModel
import com.example.pulseforge.model.PulseForgeProject
import com.example.pulseforge.model.SampleItem
import com.example.pulseforge.model.SampleSlice
import com.example.ui.theme.ConsoleSlate
import com.example.ui.theme.CyberAmber
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.NeonCoral
import com.example.ui.theme.NeonMint
import com.example.ui.theme.RackBorder
import com.example.ui.theme.RackBorderSubtle
import com.example.ui.theme.RackSurface
import com.example.ui.theme.RackSurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VoidBlack
import kotlin.math.roundToInt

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

    // Zero-permission SAF Audio Picker for WAV, MP3, M4A, OGG, FLAC
    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            samplesViewModel.importAudioUri(uri)
        }
    }

    // Runtime RECORD_AUDIO permission request flow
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
        // LEFT PANE: Sample Browser, Search, Filters, Import, Mic, Resample
        Column(
            modifier = Modifier
                .width(285.dp)
                .fillMaxHeight()
                .clip(RoundedCornerShape(10.dp))
                .background(ConsoleSlate)
                .border(1.dp, RackBorder, RoundedCornerShape(10.dp))
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Action buttons row
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                ActionPill(
                    label = "Import",
                    icon = Icons.Filled.FileOpen,
                    accent = ElectricCyan,
                    onClick = {
                        importLauncher.launch(arrayOf("audio/*", "application/ogg"))
                    },
                    modifier = Modifier.weight(1f).testTag("samples_import_button")
                )
                ActionPill(
                    label = "Micro",
                    icon = Icons.Filled.Mic,
                    accent = NeonCoral,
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
                ActionPill(
                    label = "Bounce",
                    icon = Icons.Filled.GraphicEq,
                    accent = CyberAmber,
                    onClick = { showResampleDialog = true },
                    modifier = Modifier.weight(1f).testTag("samples_resample_button")
                )
            }
            ActionPill(
                label = "Bibliothèques open & URL",
                icon = Icons.Filled.Public,
                accent = NeonMint,
                onClick = { showOpenLibrariesDialog = true },
                modifier = Modifier.fillMaxWidth().testTag("samples_open_libraries_button")
            )

            if (isBusy) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth().height(3.dp),
                    color = ElectricCyan,
                    trackColor = RackSurface
                )
            }

            micPermissionError?.let { err ->
                Text(
                    text = err,
                    style = MaterialTheme.typography.labelSmall.copy(color = NeonCoral, fontSize = 10.sp)
                )
            }

            // Search bar
            OutlinedTextField(
                value = searchQuery,
                onValueChange = samplesViewModel::setSearchQuery,
                placeholder = { Text("Rechercher nom ou tag…", fontSize = 12.sp, color = TextMuted) },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(16.dp)) },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = ElectricCyan,
                    unfocusedBorderColor = RackBorderSubtle,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary,
                    focusedContainerColor = VoidBlack,
                    unfocusedContainerColor = VoidBlack
                ),
                modifier = Modifier.fillMaxWidth().testTag("samples_search_input")
            )

            // Tag filter chips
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
                            .height(34.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (selected) ElectricCyan.copy(alpha = 0.22f) else RackSurface)
                            .border(1.dp, if (selected) ElectricCyan else RackBorderSubtle, RoundedCornerShape(6.dp))
                            .clickable { samplesViewModel.setTagFilter(tag) }
                            .padding(horizontal = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = tag,
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = if (selected) ElectricCyan else TextSecondary,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                fontSize = 10.sp
                            )
                        )
                    }
                }
            }

            // Sample list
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
                            .background(if (selected) ElectricCyan.copy(alpha = 0.16f) else RackSurface)
                            .border(1.dp, if (selected) ElectricCyan else RackBorderSubtle, RoundedCornerShape(8.dp))
                            .clickable { samplesViewModel.selectSample(item) }
                            .padding(horizontal = 6.dp)
                            .testTag("sample_row_${item.id}"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        IconButton(onClick = { samplesViewModel.previewItem(item) }) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = "Pré-écouter", tint = if (selected) ElectricCyan else CyberAmber, modifier = Modifier.size(18.dp))
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.name,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    color = if (selected) ElectricCyan else TextPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                            Text(
                                text = "${item.source.label} · ${item.durationMs} ms · ${item.tags.joinToString(", ")}",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = TextMuted,
                                    fontSize = 9.sp,
                                    fontFamily = JetBrainsMonoFontFamily
                                )
                            )
                        }
                        IconButton(onClick = { samplesViewModel.toggleFavorite(item) }) {
                            Icon(
                                imageVector = if (item.favorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                                contentDescription = "Favori",
                                tint = if (item.favorite) NeonCoral else TextMuted,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }

        // RIGHT PANE: Studio Waveform Editor, Slicer Pads, Tags & Info
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(10.dp))
                .background(ConsoleSlate)
                .border(1.dp, RackBorder, RoundedCornerShape(10.dp))
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (selectedItem == null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("Sélectionnez ou importez un sample", color = TextSecondary)
                }
            } else {
                // Header + Sub-tabs
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Filled.AudioFile, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(18.dp))
                    Text(
                        text = selectedItem.name,
                        style = MaterialTheme.typography.titleSmall.copy(color = TextPrimary, fontWeight = FontWeight.Bold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    SampleInspectorTab.entries.forEach { tab ->
                        val active = inspectorTab == tab
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .height(38.dp)
                                .clip(RoundedCornerShape(7.dp))
                                .background(if (active) CyberAmber.copy(alpha = 0.22f) else RackSurface)
                                .border(1.dp, if (active) CyberAmber else RackBorderSubtle, RoundedCornerShape(7.dp))
                                .clickable { inspectorTab = tab }
                                .padding(horizontal = 10.dp)
                                .testTag("samples_subtab_${tab.name.lowercase()}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = tab.label,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = if (active) CyberAmber else TextSecondary,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                        }
                    }
                    // 1-tap send full sample to Rack
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .height(48.dp)
                            .padding(vertical = 5.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(NeonMint.copy(alpha = 0.18f))
                            .border(1.dp, NeonMint, RoundedCornerShape(7.dp))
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
                                tint = NeonMint,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Ajouter au Rack",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = NeonMint,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                        }
                    }
                    // Play / Stop Preview button
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .height(48.dp)
                            .padding(vertical = 5.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(if (isPlaying) NeonCoral.copy(alpha = 0.26f) else ElectricCyan.copy(alpha = 0.22f))
                            .border(1.dp, if (isPlaying) NeonCoral else ElectricCyan, RoundedCornerShape(7.dp))
                            .clickable { samplesViewModel.playOrStopPreview(selectedItem) }
                            .padding(horizontal = 10.dp)
                            .testTag("samples_play_preview"),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                                contentDescription = "Lecture pré-écoute",
                                tint = if (isPlaying) NeonCoral else ElectricCyan,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = if (isPlaying) "Stop" else "Écouter",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = if (isPlaying) NeonCoral else ElectricCyan,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                        }
                    }
                }

                // Waveform display (shared across Editor & Slicer)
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
                            .background(ElectricCyan.copy(alpha = 0.12f))
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(msg, style = MaterialTheme.typography.labelSmall.copy(color = ElectricCyan, fontSize = 10.sp))
                        Text(
                            "OK",
                            modifier = Modifier.clickable { samplesViewModel.clearStatusMessage() }.padding(horizontal = 4.dp),
                            style = MaterialTheme.typography.labelSmall.copy(color = CyberAmber, fontWeight = FontWeight.Bold)
                        )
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

@Composable
private fun SampleEditorPanel(
    item: SampleItem,
    canUndo: Boolean,
    canRedo: Boolean,
    onUpdateItem: ((SampleItem) -> SampleItem) -> Unit,
    onTrim: (Float, Float) -> Unit,
    onNormalize: () -> Unit,
    onFade: () -> Unit,
    onReverse: () -> Unit,
    onApplyPitch: (Float) -> Unit,
    onApplyStretch: (Float) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onSaveCopy: () -> Unit,
    onOverwrite: () -> Unit,
    modifier: Modifier = Modifier
) {
    var pitchPending by remember(item.id) { mutableFloatStateOf(0f) }
    var stretchRatio by remember(item.id) { mutableFloatStateOf(1.0f) }

    Column(
        modifier = modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Quick DSP toolbar
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ToolChip("Rogner", Icons.Filled.ContentCut, CyberAmber) {
                onTrim(item.trimStartFrac, item.trimEndFrac)
            }
            ToolChip("Normaliser", Icons.Filled.GraphicEq, ElectricCyan, onNormalize)
            ToolChip("Fondus", Icons.Filled.SwapHoriz, NeonMint, onFade)
            ToolChip("Inverser", Icons.Filled.SwapHoriz, ElectricCyan, onReverse)
            ToolChip("Annuler", Icons.AutoMirrored.Filled.Undo, if (canUndo) CyberAmber else TextMuted) {
                if (canUndo) onUndo()
            }
            ToolChip("Rétablir", Icons.AutoMirrored.Filled.Redo, if (canRedo) ElectricCyan else TextMuted) {
                if (canRedo) onRedo()
            }
            ToolChip("Copie WAV", Icons.Filled.Save, NeonMint, onSaveCopy)
            if (!item.isFactory) {
                ToolChip("Écraser", Icons.Filled.Save, CyberAmber, onOverwrite)
            }
        }

        // Trim & Loop sliders
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(modifier = Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).background(RackSurface).padding(8.dp)) {
                Text("ROGNAGE (${(item.trimStartFrac * 100).toInt()}% → ${(item.trimEndFrac * 100).toInt()}%)",
                    style = MaterialTheme.typography.labelSmall.copy(color = CyberAmber, fontWeight = FontWeight.Bold))
                Slider(
                    value = item.trimStartFrac,
                    onValueChange = { s -> onUpdateItem { it.copy(trimStartFrac = s.coerceAtMost(it.trimEndFrac - 0.05f)) } },
                    valueRange = 0f..0.95f,
                    colors = SliderDefaults.colors(thumbColor = CyberAmber, activeTrackColor = CyberAmber),
                    modifier = Modifier.height(24.dp)
                )
                Slider(
                    value = item.trimEndFrac,
                    onValueChange = { e -> onUpdateItem { it.copy(trimEndFrac = e.coerceAtLeast(it.trimStartFrac + 0.05f)) } },
                    valueRange = 0.05f..1f,
                    colors = SliderDefaults.colors(thumbColor = CyberAmber, activeTrackColor = CyberAmber),
                    modifier = Modifier.height(24.dp)
                )
            }

            Column(modifier = Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).background(RackSurface).padding(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Filled.Loop, contentDescription = null, tint = NeonMint, modifier = Modifier.size(14.dp))
                    Text("BOUCLE", style = MaterialTheme.typography.labelSmall.copy(color = NeonMint, fontWeight = FontWeight.Bold))
                    Spacer(Modifier.weight(1f))
                    Switch(
                        checked = item.loopEnabled,
                        onCheckedChange = { en -> onUpdateItem { it.copy(loopEnabled = en) } },
                        colors = SwitchDefaults.colors(checkedThumbColor = NeonMint, checkedTrackColor = NeonMint.copy(alpha = 0.4f))
                    )
                }
                Slider(
                    value = item.loopStartFrac,
                    onValueChange = { s -> onUpdateItem { it.copy(loopStartFrac = s.coerceAtMost(it.loopEndFrac - 0.05f)) } },
                    valueRange = 0f..0.95f,
                    colors = SliderDefaults.colors(thumbColor = NeonMint, activeTrackColor = NeonMint),
                    modifier = Modifier.height(24.dp)
                )
                Slider(
                    value = item.loopEndFrac,
                    onValueChange = { e -> onUpdateItem { it.copy(loopEndFrac = e.coerceAtLeast(it.loopStartFrac + 0.05f)) } },
                    valueRange = 0.05f..1f,
                    colors = SliderDefaults.colors(thumbColor = NeonMint, activeTrackColor = NeonMint),
                    modifier = Modifier.height(24.dp)
                )
            }
        }

        // Pitch Shift & Time-Stretch
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).background(RackSurface).padding(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("PITCH : ${if (pitchPending > 0) "+" else ""}${pitchPending.roundToInt()} st",
                        style = MaterialTheme.typography.labelSmall.copy(color = ElectricCyan, fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold))
                    Slider(
                        value = pitchPending,
                        onValueChange = { pitchPending = it },
                        valueRange = -12f..12f,
                        colors = SliderDefaults.colors(thumbColor = ElectricCyan, activeTrackColor = ElectricCyan),
                        modifier = Modifier.height(24.dp)
                    )
                }
                OutlinedButton(onClick = { onApplyPitch(pitchPending); pitchPending = 0f }) {
                    Text("Appliquer", fontSize = 11.sp)
                }
            }

            Row(
                modifier = Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).background(RackSurface).padding(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("TIME-STRETCH : ×${"%.2f".format(stretchRatio)}",
                        style = MaterialTheme.typography.labelSmall.copy(color = CyberAmber, fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold))
                    Slider(
                        value = stretchRatio,
                        onValueChange = { stretchRatio = it },
                        valueRange = 0.5f..2.0f,
                        colors = SliderDefaults.colors(thumbColor = CyberAmber, activeTrackColor = CyberAmber),
                        modifier = Modifier.height(24.dp)
                    )
                }
                OutlinedButton(onClick = { onApplyStretch(stretchRatio); stretchRatio = 1.0f }) {
                    Text("Appliquer", fontSize = 11.sp)
                }
            }
        }
    }
}

@Composable
private fun SampleSlicerPanel(
    slices: List<SampleSlice>,
    sampleName: String,
    transientMode: Boolean,
    sensitivity: Float,
    gridCount: Int,
    onToggleMode: (Boolean) -> Unit,
    onSensitivityChange: (Float) -> Unit,
    onGridCountChange: (Int) -> Unit,
    onPlaySlice: (SampleSlice) -> Unit,
    onSendToRack: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ToolChip("Transitoires", Icons.Filled.GraphicEq, if (transientMode) ElectricCyan else TextSecondary) {
                onToggleMode(true)
            }
            ToolChip("Grille", Icons.Filled.ContentCut, if (!transientMode) CyberAmber else TextSecondary) {
                onToggleMode(false)
            }
            if (transientMode) {
                Text("Sensibilité", style = MaterialTheme.typography.labelSmall.copy(color = TextSecondary))
                Slider(
                    value = sensitivity,
                    onValueChange = onSensitivityChange,
                    valueRange = 0.1f..0.95f,
                    colors = SliderDefaults.colors(thumbColor = ElectricCyan, activeTrackColor = ElectricCyan),
                    modifier = Modifier.width(120.dp).height(24.dp)
                )
            } else {
                listOf(4, 8, 16).forEach { count ->
                    val sel = gridCount == count
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .height(34.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (sel) CyberAmber.copy(alpha = 0.24f) else RackSurface)
                            .border(1.dp, if (sel) CyberAmber else RackBorderSubtle, RoundedCornerShape(6.dp))
                            .clickable { onGridCountChange(count) }
                            .padding(horizontal = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("$count", style = MaterialTheme.typography.labelSmall.copy(color = if (sel) CyberAmber else TextSecondary, fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold))
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            OutlinedButton(onClick = onSendToRack) {
                Text("Vers Pattern (${slices.size})", fontSize = 11.sp, color = NeonMint)
            }
        }

        // Playable slice pads grid
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 72.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.weight(1f)
        ) {
            items(slices, key = { it.index }) { slice ->
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .height(52.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(RackSurfaceElevated)
                        .border(1.5.dp, if (slice.index % 2 == 0) ElectricCyan.copy(alpha = 0.7f) else CyberAmber.copy(alpha = 0.7f), RoundedCornerShape(8.dp))
                        .clickable { onPlaySlice(slice) }
                        .testTag("slice_pad_${slice.index}"),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "PAD ${slice.index + 1}",
                            style = MaterialTheme.typography.labelMedium.copy(
                                color = if (slice.index % 2 == 0) ElectricCyan else CyberAmber,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold
                            )
                        )
                        Text(
                            text = "${((slice.endFrame - slice.startFrame) / 48)} ms",
                            style = MaterialTheme.typography.labelSmall.copy(color = TextMuted, fontSize = 9.sp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SampleInfoPanel(
    item: SampleItem,
    onRename: (String) -> Unit,
    onToggleTag: (String) -> Unit,
    onToggleFavorite: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    var draftName by remember(item.id) { mutableStateOf(item.name) }
    Column(
        modifier = modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = draftName,
                onValueChange = { draftName = it },
                label = { Text("Nom du sample") },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = ElectricCyan,
                    unfocusedBorderColor = RackBorder,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary
                ),
                modifier = Modifier.weight(1f)
            )
            OutlinedButton(onClick = { onRename(draftName.trim().ifBlank { item.name }) }) {
                Text("Renommer")
            }
            IconButton(onClick = onToggleFavorite) {
                Icon(
                    imageVector = if (item.favorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                    contentDescription = "Favori",
                    tint = if (item.favorite) NeonCoral else TextSecondary
                )
            }
        }

        Text(
            text = "Source : ${item.source.label} · ${item.sampleRate} Hz · Stéréo · ${item.frameCount} trames · ${item.durationMs} ms",
            style = MaterialTheme.typography.labelMedium.copy(color = TextSecondary, fontFamily = JetBrainsMonoFontFamily)
        )

        Text("Tags", style = MaterialTheme.typography.labelMedium.copy(color = ElectricCyan, fontWeight = FontWeight.Bold))
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            SampleItem.ALL_PRESET_TAGS.forEach { tag ->
                val active = tag in item.tags
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .height(36.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(if (active) CyberAmber.copy(alpha = 0.24f) else RackSurface)
                        .border(1.dp, if (active) CyberAmber else RackBorderSubtle, RoundedCornerShape(7.dp))
                        .clickable { onToggleTag(tag) }
                        .padding(horizontal = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(tag, style = MaterialTheme.typography.labelSmall.copy(color = if (active) CyberAmber else TextSecondary, fontWeight = FontWeight.Bold))
                }
            }
        }

        if (!item.isFactory) {
            Spacer(Modifier.height(4.dp))
            OutlinedButton(
                onClick = onDelete,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = NeonCoral)
            ) {
                Icon(Icons.Filled.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Supprimer ce sample")
            }
        }
    }
}

@Composable
private fun WaveformDisplay(
    peaks: FloatArray,
    trimStart: Float,
    trimEnd: Float,
    loopEnabled: Boolean,
    loopStart: Float,
    loopEnd: Float,
    playheadFrac: Float,
    slices: List<SampleSlice>,
    totalFrames: Int,
    modifier: Modifier = Modifier
) {
    Canvas(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(VoidBlack)
            .border(1.dp, RackBorderSubtle, RoundedCornerShape(8.dp))
    ) {
        val w = size.width
        val h = size.height
        val midY = h * 0.5f

        // Center zero line
        drawLine(RackBorder, Offset(0f, midY), Offset(w, midY), strokeWidth = 1f)

        // Loop region highlight
        if (loopEnabled) {
            drawRect(
                color = NeonMint.copy(alpha = 0.14f),
                topLeft = Offset(w * loopStart, 0f),
                size = Size(w * (loopEnd - loopStart).coerceAtLeast(0.01f), h)
            )
        }

        // Waveform bars
        if (peaks.isNotEmpty()) {
            val barW = (w / peaks.size.toFloat()).coerceAtLeast(1.5f)
            peaks.forEachIndexed { idx, peak ->
                val frac = idx.toFloat() / peaks.size.toFloat()
                val inTrim = frac in trimStart..trimEnd
                val x = frac * w
                val ampH = (peak * h * 0.44f).coerceAtLeast(1.5f)
                drawRoundRect(
                    color = if (inTrim) ElectricCyan else TextMuted.copy(alpha = 0.35f),
                    topLeft = Offset(x, midY - ampH),
                    size = Size((barW * 0.78f).coerceAtLeast(1f), ampH * 2f),
                    cornerRadius = CornerRadius(1f)
                )
            }
        }

        // Trim boundary lines
        drawLine(CyberAmber, Offset(w * trimStart, 0f), Offset(w * trimStart, h), strokeWidth = 2.5f)
        drawLine(CyberAmber, Offset(w * trimEnd, 0f), Offset(w * trimEnd, h), strokeWidth = 2.5f)

        // Slice markers
        if (slices.isNotEmpty() && totalFrames > 0) {
            slices.forEach { sl ->
                val x = (sl.startFrame.toFloat() / totalFrames.toFloat()) * w
                drawLine(NeonCoral.copy(alpha = 0.85f), Offset(x, 0f), Offset(x, h), strokeWidth = 2f)
            }
        }

        // Live preview playhead
        if (playheadFrac in 0f..1f) {
            drawLine(NeonMint, Offset(w * playheadFrac, 0f), Offset(w * playheadFrac, h), strokeWidth = 3f)
        }
    }
}

@Composable
private fun MicRecordingDialog(
    isRecording: Boolean,
    inputLevel: Float,
    elapsedMs: Long,
    onStopAndSave: (String) -> Unit,
    onCancel: () -> Unit
) {
    var takeName by remember { mutableStateOf("Prise micro") }
    Dialog(onDismissRequest = { onStopAndSave(takeName) }) {
        Surface(
            modifier = Modifier
                .clip(RoundedCornerShape(16.dp))
                .border(1.5.dp, NeonCoral, RoundedCornerShape(16.dp)),
            color = ConsoleSlate
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.size(12.dp).clip(CircleShape).background(if (isRecording) NeonCoral else TextMuted))
                    Text("Enregistrement microphone", style = MaterialTheme.typography.titleMedium.copy(color = TextPrimary, fontWeight = FontWeight.Bold))
                }
                Text(
                    text = "${"%.1f".format(elapsedMs / 1000f)} s",
                    style = MaterialTheme.typography.headlineSmall.copy(color = NeonCoral, fontFamily = JetBrainsMonoFontFamily)
                )
                LinearProgressIndicator(
                    progress = { inputLevel.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp)),
                    color = if (inputLevel > 0.85f) NeonCoral else ElectricCyan,
                    trackColor = VoidBlack
                )
                OutlinedTextField(
                    value = takeName,
                    onValueChange = { takeName = it },
                    label = { Text("Nom de la prise") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ElectricCyan,
                        unfocusedBorderColor = RackBorder,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onCancel) {
                        Text("Fermer")
                    }
                    Button(
                        onClick = { onStopAndSave(takeName) },
                        colors = ButtonDefaults.buttonColors(containerColor = NeonCoral, contentColor = VoidBlack)
                    ) {
                        Icon(Icons.Filled.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Arrêter & Sauver", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun ResampleDialog(
    project: PulseForgeProject,
    onDismiss: () -> Unit,
    onBounce: (ResamplerService.ResampleMode, String?) -> Unit
) {
    var selectedMode by remember { mutableStateOf(ResamplerService.ResampleMode.ACTIVE_LOOP) }
    var selectedChannelId by remember { mutableStateOf(project.channels.firstOrNull()?.id) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .clip(RoundedCornerShape(16.dp))
                .border(1.5.dp, CyberAmber, RoundedCornerShape(16.dp)),
            color = ConsoleSlate
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Resampler (Bounce interne)", style = MaterialTheme.typography.titleMedium.copy(color = CyberAmber, fontWeight = FontWeight.Bold))
                    IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, contentDescription = "Fermer", tint = TextPrimary) }
                }
                ResamplerService.ResampleMode.entries.forEach { mode ->
                    val sel = mode == selectedMode
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (sel) CyberAmber.copy(alpha = 0.2f) else RackSurface)
                            .border(1.dp, if (sel) CyberAmber else RackBorderSubtle, RoundedCornerShape(8.dp))
                            .clickable { selectedMode = mode }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(mode.label, style = MaterialTheme.typography.bodyMedium.copy(color = if (sel) CyberAmber else TextPrimary, fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal))
                    }
                }
                if (selectedMode == ResamplerService.ResampleMode.SINGLE_CHANNEL) {
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        project.channels.forEach { ch ->
                            val sel = ch.id == selectedChannelId
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .height(36.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (sel) ElectricCyan.copy(alpha = 0.24f) else RackSurface)
                                    .border(1.dp, if (sel) ElectricCyan else RackBorderSubtle, RoundedCornerShape(6.dp))
                                    .clickable { selectedChannelId = ch.id }
                                    .padding(horizontal = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(ch.drumType.shortLabel, style = MaterialTheme.typography.labelSmall.copy(color = if (sel) ElectricCyan else TextSecondary, fontWeight = FontWeight.Bold))
                            }
                        }
                    }
                }
                Button(
                    onClick = { onBounce(selectedMode, selectedChannelId) },
                    colors = ButtonDefaults.buttonColors(containerColor = CyberAmber, contentColor = VoidBlack),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Générer dans la bibliothèque", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun ActionPill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .height(42.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(accent.copy(alpha = 0.16f))
            .border(1.dp, accent.copy(alpha = 0.7f), RoundedCornerShape(7.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(icon, contentDescription = label, tint = accent, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(4.dp))
        Text(label, style = MaterialTheme.typography.labelSmall.copy(color = accent, fontWeight = FontWeight.Bold), maxLines = 1)
    }
}

@Composable
private fun ToolChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accent: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .height(36.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(accent.copy(alpha = 0.14f))
            .border(1.dp, accent.copy(alpha = 0.6f), RoundedCornerShape(7.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(icon, contentDescription = label, tint = accent, modifier = Modifier.size(14.dp))
        Text(label, style = MaterialTheme.typography.labelSmall.copy(color = accent, fontWeight = FontWeight.Bold))
    }
}
