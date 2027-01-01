package com.example.pulseforge.ui.arranger

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FitScreen
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Loop
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.MoreTime
import androidx.compose.material.icons.filled.Tune
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.platform.LocalContext
import com.example.pulseforge.audio.ArrangerClock
import com.example.pulseforge.audio.AudioTelemetrySnapshot
import com.example.pulseforge.files.SampleRepository
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material.icons.filled.Download
import com.example.pulseforge.model.ArrangerClip
import com.example.pulseforge.model.ArrangerClipKind
import com.example.pulseforge.model.ArrangerSection
import com.example.pulseforge.model.ArrangerState
import com.example.pulseforge.model.ArrangerTrack
import com.example.pulseforge.model.PatternData
import com.example.pulseforge.model.PlaybackScope
import com.example.pulseforge.model.PulseForgeProject
import com.example.pulseforge.model.SampleItem
import com.example.pulseforge.model.TrackRole
import com.example.pulseforge.sequencer.ArrangerSessionCoordinator
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalStudioPalette
import kotlinx.coroutines.launch
import java.util.UUID
import kotlin.math.roundToInt

/**
 * Lot 2 & Lot 3 Arranger workspace screen: full-song visual timeline in bars with colored sections,
 * two-finger pinch zoom, "Tout voir" fit button, interactive minimap, total duration display,
 * follow-playhead tracking, adaptive portrait/landscape layout, clip & section editing dialogs,
 * project library, audio/MIDI import, and smooth 200+ clip Canvas rendering.
 */
@Composable
fun ArrangerScreen(
    project: PulseForgeProject,
    telemetry: AudioTelemetrySnapshot,
    recoveryNotice: String?,
    onDismissRecoveryNotice: () -> Unit,
    onToggleArrangerScope: (Boolean) -> Unit,
    onTogglePlayPause: () -> Unit,
    onStop: () -> Unit,
    onToggleMetronome: () -> Unit,
    onSeekToBar: (Int) -> Unit,
    onSetLoop: (enabled: Boolean, startBar: Int?, endBar: Int?) -> Unit,
    onOpenStudioForRole: (TrackRole, String?) -> Unit,
    coordinator: ArrangerSessionCoordinator? = null,
    samples: List<SampleItem> = emptyList(),
    bpmAudioWarning: String? = null,
    onDismissBpmAudioWarning: () -> Unit = {},
    onSendToMasterStudio: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val palette = LocalStudioPalette.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val horizontalScroll = rememberScrollState()

    val arr = project.resolvedArrangement()
    val totalBars = arr.effectiveTotalBars()
    val ticksPerBeat = ArrangerState.ticksPerBeat(project.timeSignature)
    val ticksPerBar = ArrangerState.ticksPerBar(project.timeSignature)
    val isArrangerScope = project.playbackScope == PlaybackScope.ARRANGER
    val normLoop = arr.loopRegion.normalized(totalBars)

    val playheadBarFloat = (telemetry.arrangerTick / ticksPerBar.coerceAtLeast(1L).toDouble())
        .toFloat()
        .coerceIn(0f, totalBars.toFloat())
    val posLabel = ArrangerClock.formatBarBeat(telemetry.arrangerTick, ticksPerBar, ticksPerBeat)
    val totalDurLabel = remember(totalBars, project.timeSignature, project.bpm) {
        ArrangerTimelineMath.formatTotalDuration(totalBars, project.timeSignature, project.bpm)
    }
    val curDurLabel = ArrangerClock.formatTimeMmSs(telemetry.arrangerPositionSeconds)

    var zoom by remember { mutableFloatStateOf(1.0f) }
    var followPlayhead by remember { mutableStateOf(true) }
    var editingClip by remember { mutableStateOf<ArrangerClip?>(null) }
    var editingSection by remember { mutableStateOf<ArrangerSection?>(null) }
    var editingTrack by remember { mutableStateOf<ArrangerTrack?>(null) }
    var showAddSectionDialog by remember { mutableStateOf(false) }
    var showInsertBarsDialog by remember { mutableStateOf(false) }
    var showLibraryDialog by remember { mutableStateOf(false) }
    var showBuildSongDialog by remember { mutableStateOf(false) }
    var showTransitionsDialog by remember { mutableStateOf(false) }
    var showAiDialog by remember { mutableStateOf(false) }
    var showVersionsDialog by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }
    var showAutomationPanel by remember { mutableStateOf(false) }
    var addSectionAtBar by remember { mutableIntStateOf(0) }

    val context = LocalContext.current
    val sampleRepo = remember(context) { SampleRepository(context) }
    val audioPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            coordinator?.importAudioFileToArranger(context, uri, sampleRepo, playheadBarFloat.toInt())
        }
    }
    val midiPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            coordinator?.importMidiFileToArranger(context, uri, playheadBarFloat.toInt())
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(palette.background)
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        val isLandscape = maxWidth > maxHeight && maxWidth >= 560.dp
        val headerWidth = if (isLandscape) 128.dp else 94.dp
        val rowHeight = if (isLandscape) 44.dp else 48.dp
        val viewportWidthDp = (maxWidth - headerWidth - 4.dp).coerceAtLeast(120.dp)
        val viewportWidthPx = with(density) { viewportWidthDp.toPx() }.coerceAtLeast(1f)
        val baseBarWidthPx = with(density) { ArrangerTimelineMath.BASE_BAR_WIDTH_DP.dp.toPx() }.coerceAtLeast(1f)
        val barWidthPx = (baseBarWidthPx * zoom).coerceAtLeast(1f)
        val contentWidthPx = (barWidthPx * totalBars).coerceAtLeast(viewportWidthPx)

        val visibleStartFrac = (horizontalScroll.value / contentWidthPx).coerceIn(0f, 1f)
        val visibleWidthFrac = (viewportWidthPx / contentWidthPx).coerceIn(0.02f, 1f)

        // Smooth follow-playhead tracking during playback
        LaunchedEffect(playheadBarFloat, followPlayhead, telemetry.isPlaying, isArrangerScope, barWidthPx) {
            if (followPlayhead && telemetry.isPlaying && isArrangerScope) {
                val target = ArrangerTimelineMath.followPlayheadScrollPx(
                    playheadBarFloat = playheadBarFloat,
                    currentScrollPx = horizontalScroll.value.toFloat(),
                    viewportWidthPx = viewportWidthPx,
                    barWidthPx = barWidthPx,
                    totalBars = totalBars
                )
                if (target != null) {
                    horizontalScroll.scrollTo(target.roundToInt())
                }
            }
        }

        val onFitAll: () -> Unit = {
            zoom = ArrangerTimelineMath.computeFitZoom(viewportWidthPx, totalBars, baseBarWidthPx)
            scope.launch { horizontalScroll.scrollTo(0) }
        }

        val onJumpFraction: (Float) -> Unit = { frac ->
            val targetBar = (frac * totalBars).toInt().coerceIn(0, (totalBars - 1).coerceAtLeast(0))
            onSeekToBar(targetBar)
            val centerScroll = (frac * contentWidthPx - viewportWidthPx * 0.35f)
                .coerceIn(0f, (contentWidthPx - viewportWidthPx).coerceAtLeast(0f))
            scope.launch { horizontalScroll.scrollTo(centerScroll.roundToInt()) }
        }

        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(if (isLandscape) 4.dp else 6.dp)
        ) {
            if (!recoveryNotice.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = palette.primary.copy(alpha = 0.16f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, palette.primary, RoundedCornerShape(8.dp))
                        .testTag("arranger_recovery_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = recoveryNotice,
                            style = MaterialTheme.typography.labelSmall.copy(color = palette.textPrimary),
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = onDismissRecoveryNotice) {
                            Icon(Icons.Filled.Close, "Fermer la bannière", tint = palette.primary, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }

            // Adaptive Transport + View Controls toolbar
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = palette.console,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, palette.borderSubtle, RoundedCornerShape(10.dp))
            ) {
                val transportRow: @Composable () -> Unit = {
                    IconButton(
                        onClick = {
                            if (!isArrangerScope) onToggleArrangerScope(true)
                            onTogglePlayPause()
                        },
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(palette.primary.copy(alpha = 0.2f))
                            .testTag("arranger_play_button")
                    ) {
                        Icon(
                            imageVector = if (telemetry.isPlaying && isArrangerScope) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            contentDescription = if (telemetry.isPlaying) "Pause" else "Lire le morceau",
                            tint = palette.primary
                        )
                    }
                    IconButton(
                        onClick = onStop,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(palette.surface)
                            .testTag("arranger_stop_button")
                    ) {
                        Icon(Icons.Filled.Stop, "Stop", tint = palette.textPrimary)
                    }
                    Column(modifier = Modifier.padding(horizontal = 4.dp)) {
                        Text(
                            text = posLabel,
                            style = MaterialTheme.typography.labelLarge.copy(
                                color = palette.textPrimary,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            modifier = Modifier.testTag("arranger_position_label")
                        )
                        Text(
                            text = "$curDurLabel / $totalDurLabel · ${project.bpm.roundToInt()} BPM",
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = palette.textSecondary,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 10.sp
                            ),
                            modifier = Modifier.testTag("arranger_total_duration")
                        )
                    }
                    ArrangerChip(
                        label = if (isArrangerScope) "Morceau" else "Activer",
                        active = isArrangerScope,
                        accent = palette.secondary,
                        testTag = "arranger_scope_toggle",
                        onClick = { onToggleArrangerScope(!isArrangerScope) }
                    )
                    ArrangerIconChip(
                        icon = Icons.Filled.GraphicEq,
                        label = "Métr.",
                        active = project.metronomeEnabled,
                        contentDesc = "Métronome",
                        testTag = "arranger_metronome_toggle",
                        onClick = onToggleMetronome
                    )
                }

                val viewRow: @Composable () -> Unit = {
                    ArrangerIconChip(
                        icon = Icons.Filled.MyLocation,
                        label = "Suivre",
                        active = followPlayhead,
                        contentDesc = "Suivre la tête de lecture",
                        testTag = "arranger_follow_toggle",
                        onClick = { followPlayhead = !followPlayhead }
                    )
                    ArrangerIconChip(
                        icon = Icons.Filled.FitScreen,
                        label = "Tout voir",
                        active = false,
                        contentDesc = "Afficher tout le morceau à l'écran",
                        testTag = "arranger_fit_all_button",
                        onClick = onFitAll
                    )
                    IconButton(
                        onClick = { zoom = ArrangerTimelineMath.clampZoom(zoom * 0.72f) },
                        modifier = Modifier.testTag("arranger_zoom_out_button")
                    ) {
                        Icon(Icons.Filled.ZoomOut, "Dézoomer", tint = palette.textPrimary, modifier = Modifier.size(20.dp))
                    }
                    IconButton(
                        onClick = { zoom = ArrangerTimelineMath.clampZoom(zoom * 1.38f) },
                        modifier = Modifier.testTag("arranger_zoom_in_button")
                    ) {
                        Icon(Icons.Filled.ZoomIn, "Zoomer", tint = palette.textPrimary, modifier = Modifier.size(20.dp))
                    }
                    ArrangerIconChip(
                        icon = Icons.Filled.Loop,
                        label = "M${normLoop.startBar + 1}–${normLoop.endBar}",
                        active = normLoop.enabled,
                        contentDesc = "Activer ou désactiver la boucle de zone",
                        testTag = "arranger_loop_toggle",
                        onClick = { onSetLoop(!normLoop.enabled, normLoop.startBar, normLoop.endBar) }
                    )
                    IconButton(
                        onClick = { onSetLoop(normLoop.enabled, (normLoop.startBar - 1).coerceAtLeast(0), normLoop.endBar) },
                        modifier = Modifier.testTag("arranger_loop_start_dec")
                    ) { Icon(Icons.Filled.Remove, "Début boucle -1 mesure", tint = palette.textSecondary, modifier = Modifier.size(16.dp)) }
                    IconButton(
                        onClick = { onSetLoop(normLoop.enabled, normLoop.startBar, (normLoop.endBar + 1).coerceAtMost(totalBars)) },
                        modifier = Modifier.testTag("arranger_loop_end_inc")
                    ) { Icon(Icons.Filled.Add, "Fin boucle +1 mesure", tint = palette.textSecondary, modifier = Modifier.size(16.dp)) }
                    ArrangerIconChip(
                        icon = Icons.Filled.GridView,
                        label = "Biblio",
                        active = showLibraryDialog,
                        contentDesc = "Bibliothèque du projet",
                        testTag = "arranger_library_button",
                        onClick = { showLibraryDialog = true }
                    )
                    ArrangerIconChip(
                        icon = Icons.Filled.BookmarkAdd,
                        label = "+ Section",
                        active = showAddSectionDialog,
                        contentDesc = "Ajouter une section",
                        testTag = "arranger_add_section_button",
                        onClick = {
                            addSectionAtBar = playheadBarFloat.toInt()
                            showAddSectionDialog = true
                        }
                    )
                    ArrangerIconChip(
                        icon = Icons.Filled.MoreTime,
                        label = "+ Mesures",
                        active = showInsertBarsDialog,
                        contentDesc = "Insérer des mesures vides",
                        testTag = "arranger_insert_bars_button",
                        onClick = { showInsertBarsDialog = true }
                    )
                    ArrangerIconChip(
                        icon = Icons.Filled.AutoFixHigh,
                        label = "Construire",
                        active = showBuildSongDialog,
                        contentDesc = "Modèles de structure et boucle vers morceau",
                        testTag = "arranger_build_button",
                        onClick = { showBuildSongDialog = true }
                    )
                    ArrangerIconChip(
                        icon = Icons.Filled.GraphicEq,
                        label = "Trans.",
                        active = showTransitionsDialog,
                        contentDesc = "Transitions suggérées",
                        testTag = "arranger_transitions_button",
                        onClick = { showTransitionsDialog = true }
                    )
                    ArrangerIconChip(
                        icon = Icons.Filled.Tune,
                        label = "Auto",
                        active = showAutomationPanel,
                        contentDesc = "Afficher l'automation dessinée au doigt",
                        testTag = "arranger_automation_toggle",
                        onClick = { showAutomationPanel = !showAutomationPanel }
                    )
                    ArrangerIconChip(
                        icon = Icons.Filled.AutoAwesome,
                        label = "IA",
                        active = showAiDialog,
                        contentDesc = "Commandes IA Arrangeur",
                        testTag = "arranger_ai_button",
                        onClick = { showAiDialog = true }
                    )
                    ArrangerIconChip(
                        icon = Icons.AutoMirrored.Filled.CompareArrows,
                        label = "Vers.${arr.activeVersionLabel}",
                        active = showVersionsDialog,
                        contentDesc = "Versions A/B du morceau",
                        testTag = "arranger_versions_button",
                        onClick = { showVersionsDialog = true }
                    )
                    ArrangerIconChip(
                        icon = Icons.Filled.Download,
                        label = "Export",
                        active = showExportDialog,
                        contentDesc = "Exporter ou envoyer au Master Studio",
                        testTag = "arranger_export_button",
                        onClick = { showExportDialog = true }
                    )
                }

                if (isLandscape) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        transportRow()
                        viewRow()
                    }
                } else {
                    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 2.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) { transportRow() }
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) { viewRow() }
                    }
                }
            }

            // Overview Minimap (colored sections + tracks + viewport + playhead)
            ArrangerMinimap(
                arrangement = arr,
                totalBars = totalBars,
                playheadBarFloat = playheadBarFloat,
                visibleStartFrac = visibleStartFrac,
                visibleWidthFrac = visibleWidthFrac,
                onJumpToBarFraction = onJumpFraction
            )

            // Virtualized Timeline (handles 200+ clips smoothly, pinch zoom, tap-to-seek)
            ArrangerTimelineView(
                arrangement = arr,
                totalBars = totalBars,
                playheadBarFloat = playheadBarFloat,
                zoom = zoom,
                headerWidth = headerWidth,
                rowHeight = rowHeight,
                viewportWidthPx = viewportWidthPx,
                horizontalScroll = horizontalScroll,
                onZoomChange = { zoom = it },
                onSeekToBar = onSeekToBar,
                onOpenStudioForRole = onOpenStudioForRole,
                onClipTap = { clip, track -> onOpenStudioForRole(track.role, track.channelId) },
                onClipLongPress = { clip, _ -> editingClip = clip },
                onSectionTap = { sec -> editingSection = sec },
                onSectionLongPress = { bar ->
                    addSectionAtBar = bar
                    showAddSectionDialog = true
                },
                onTrackHeaderTap = { trk -> editingTrack = trk },
                modifier = Modifier.weight(1f)
            )

            if (showAutomationPanel) {
                ArrangerAutomationLane(
                    project = project,
                    totalBars = totalBars,
                    playheadBarFloat = playheadBarFloat,
                    onUpsertLane = { lane -> coordinator?.upsertAutomationLane(lane) },
                    onClearLane = { param -> coordinator?.clearAutomationLane(param) },
                    onClose = { showAutomationPanel = false }
                )
            }

            // Minimal bottom status strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${arr.tracks.size} pistes · ${arr.sections.size} sections · ${arr.clips.size} blocs · $totalBars mesures",
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = palette.textMuted,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 10.sp
                    ),
                    modifier = Modifier.testTag("arranger_summary_counts")
                )
                Text(
                    text = "Zoom ${(zoom * 100).roundToInt()} % · Pincez à 2 doigts · v${project.schemaVersion}",
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = palette.textMuted,
                        fontSize = 10.sp
                    )
                )
            }
        }

        ArrangerDialogsHost(
            project = project,
            arr = arr,
            samples = samples,
            playheadBar = playheadBarFloat.toInt(),
            coordinator = coordinator,
            editingClip = editingClip,
            onDismissClip = { editingClip = null },
            editingSection = editingSection,
            onDismissSection = { editingSection = null },
            showAddSectionDialog = showAddSectionDialog,
            addSectionAtBar = addSectionAtBar,
            onDismissAddSection = { showAddSectionDialog = false },
            showInsertBarsDialog = showInsertBarsDialog,
            onDismissInsertBars = { showInsertBarsDialog = false },
            showLibraryDialog = showLibraryDialog,
            onDismissLibrary = { showLibraryDialog = false },
            showBuildSongDialog = showBuildSongDialog,
            onDismissBuildSong = { showBuildSongDialog = false },
            showTransitionsDialog = showTransitionsDialog,
            onDismissTransitions = { showTransitionsDialog = false },
            showAiDialog = showAiDialog,
            onDismissAi = { showAiDialog = false },
            editingTrack = editingTrack,
            onDismissTrack = { editingTrack = null },
            showVersionsDialog = showVersionsDialog,
            onDismissVersions = { showVersionsDialog = false },
            showExportDialog = showExportDialog,
            onDismissExport = { showExportDialog = false },
            onSendToMasterStudio = onSendToMasterStudio,
            bpmAudioWarning = bpmAudioWarning,
            onDismissBpmAudioWarning = onDismissBpmAudioWarning,
            onOpenStudioForRole = onOpenStudioForRole,
            onPickAudioFile = { audioPicker.launch("audio/*") },
            onPickMidiFile = { midiPicker.launch("*/*") }
        )
    }
}

