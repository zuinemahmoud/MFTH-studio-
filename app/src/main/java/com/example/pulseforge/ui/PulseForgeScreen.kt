package com.example.pulseforge.ui

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.pulseforge.ai.AiAndProvidersViewModel
import com.example.pulseforge.ai.ContextualAiSuggestion
import com.example.pulseforge.ai.QuickActionDef
import com.example.pulseforge.ai.QuickActionKind
import com.example.pulseforge.ai.QuickActionsRegistry
import com.example.pulseforge.ai.SmartSuggestionEngine
import com.example.pulseforge.ai.SuggestionKind
import com.example.pulseforge.audio.AutoCurvePreset
import com.example.pulseforge.audio.AutomationEvaluator
import com.example.pulseforge.audio.MixerConsolePreset
import com.example.pulseforge.audio.StudioPresets
import com.example.pulseforge.commands.AddNotesBatchCommand
import com.example.pulseforge.commands.CompositeCommand
import com.example.pulseforge.commands.SetChannelMutedExplicitCommand
import com.example.pulseforge.files.PortableProfileManager
import com.example.pulseforge.files.SamplesViewModel
import com.example.pulseforge.mastering.MasteringViewModel
import com.example.pulseforge.model.ChannelData
import com.example.pulseforge.model.NoteEvent
import com.example.pulseforge.model.PulseForgeProject
import com.example.pulseforge.model.StepData
import com.example.pulseforge.providers.AiRoutingMode
import com.example.pulseforge.sequencer.SequencerViewModel
import com.example.pulseforge.ui.ai.AiAssistantScreen
import com.example.pulseforge.ui.ai.CustomizeQuickActionsDialog
import com.example.pulseforge.ui.ai.ProvidersScreen
import com.example.pulseforge.ui.ai.QuickActionsStrip
import com.example.pulseforge.ui.automation.AutomationScreen
import com.example.pulseforge.ui.export.ExportDialog
import com.example.pulseforge.ui.export.MidiControllerDialog
import com.example.pulseforge.ui.live.LiveScreen
import com.example.pulseforge.ui.mastering.MasteringScreen
import com.example.pulseforge.ui.mixer.MixerScreen
import com.example.pulseforge.ui.samples.SamplesScreen
import com.example.pulseforge.ui.score.ScoreScreen
import com.example.ui.theme.LocalStudioPalette
import com.example.ui.theme.StudioThemePreset
import kotlinx.coroutines.delay

private enum class PulseTab(val label: String, val icon: ImageVector, val tag: String) {
    RACK("Rack", Icons.Filled.GridView, "tab_rack"),
    MIXER("Mixeur", Icons.Filled.Tune, "tab_mixer"),
    SAMPLES("Samples", Icons.Filled.AudioFile, "tab_samples"),
    AUTO("Auto", Icons.Filled.Timeline, "tab_auto"),
    LIVE("Live", Icons.Filled.Bolt, "tab_live"),
    SCORE("Partition", Icons.Filled.MusicNote, "tab_score"),
    MASTERING("Mastering", Icons.Filled.GraphicEq, "tab_mastering"),
    AI("IA", Icons.Filled.AutoAwesome, "tab_ai"),
    PROVIDERS("Fournisseurs", Icons.Filled.Hub, "tab_providers")
}

private data class StepEditTarget(
    val channel: ChannelData,
    val stepIndex: Int,
    val stepData: StepData
)

@Composable
fun PulseForgeScreen(
    viewModel: SequencerViewModel,
    aiViewModel: AiAndProvidersViewModel,
    samplesViewModel: SamplesViewModel,
    masteringViewModel: MasteringViewModel,
    activeTheme: StudioThemePreset = StudioThemePreset.CYBER_AMBER,
    onSelectTheme: (StudioThemePreset) -> Unit = {},
    initialShortcutTab: String? = null,
    onShortcutConsumed: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val palette = LocalStudioPalette.current
    val haptic = LocalHapticFeedback.current
    val project by viewModel.project.collectAsStateWithLifecycle()
    val telemetry by viewModel.telemetry.collectAsStateWithLifecycle()
    val canUndo by viewModel.canUndo.collectAsStateWithLifecycle()
    val canRedo by viewModel.canRedo.collectAsStateWithLifecycle()
    val recordingAutomation by viewModel.recordingAutomation.collectAsStateWithLifecycle()
    val midiDevices by viewModel.midiDevices.collectAsStateWithLifecycle()
    val midiConnectedName by viewModel.midiConnectedName.collectAsStateWithLifecycle()
    val midiLastEvent by viewModel.midiLastEvent.collectAsStateWithLifecycle()
    val midiMappings by viewModel.midiMappings.collectAsStateWithLifecycle()
    val midiLearningTarget by viewModel.midiLearningTarget.collectAsStateWithLifecycle()
    val activeSongSectionIndex by viewModel.activeSongSectionIndex.collectAsStateWithLifecycle()
    val userPresets by viewModel.userPresets.collectAsStateWithLifecycle()

    val catalog by aiViewModel.catalog.collectAsStateWithLifecycle()
    val providers by aiViewModel.providers.collectAsStateWithLifecycle()
    val messages by aiViewModel.messages.collectAsStateWithLifecycle()
    val pendingProposal by aiViewModel.pendingProposal.collectAsStateWithLifecycle()
    val aiBusy by aiViewModel.isBusy.collectAsStateWithLifecycle()
    val progressText by aiViewModel.progressText.collectAsStateWithLifecycle()
    val budget by aiViewModel.budget.collectAsStateWithLifecycle()
    val includeMeters by aiViewModel.includeMeters.collectAsStateWithLifecycle()
    val pinnedQuickIds by aiViewModel.pinnedQuickActionIds.collectAsStateWithLifecycle()
    val pinnedQuickOrder by aiViewModel.pinnedQuickActionOrder.collectAsStateWithLifecycle()
    val statusBanner by aiViewModel.statusBanner.collectAsStateWithLifecycle()
    val lastUserPrompt by aiViewModel.lastUserPrompt.collectAsStateWithLifecycle()
    val stressTest by viewModel.stressTest.collectAsStateWithLifecycle()
    val lowPowerMode by viewModel.lowPowerMode.collectAsStateWithLifecycle()
    val routingMode by aiViewModel.routingMode.collectAsStateWithLifecycle()
    val autoSwitchMode by aiViewModel.autoSwitchMode.collectAsStateWithLifecycle()
    val customSystemGuidance by aiViewModel.customSystemGuidance.collectAsStateWithLifecycle()
    val localHostInput by aiViewModel.localHostInput.collectAsStateWithLifecycle()
    val localPortInput by aiViewModel.localPortInput.collectAsStateWithLifecycle()
    val localProbes by aiViewModel.localProbes.collectAsStateWithLifecycle()
    val localScanBusy by aiViewModel.localScanBusy.collectAsStateWithLifecycle()
    val healthCheckingId by aiViewModel.healthCheckingId.collectAsStateWithLifecycle()
    val streamingPreviewText by aiViewModel.streamingPreviewText.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val mfthPrefs = remember(context) {
        context.getSharedPreferences("pulseforge_mfth", Context.MODE_PRIVATE)
    }

    var activeTab by remember { mutableStateOf(PulseTab.RACK) }
    var editingStep by remember { mutableStateOf<StepEditTarget?>(null) }
    var showDiagnostic by remember { mutableStateOf(false) }
    var showProjectDialog by remember { mutableStateOf(false) }
    var showCustomizeQa by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }
    var showMidiDialog by remember { mutableStateOf(false) }
    var showQuickHub by remember { mutableStateOf(false) }
    var showQuickHelp by remember { mutableStateOf(false) }
    var showInteractiveWiki by remember { mutableStateOf(false) }
    var showAboutMfth by remember { mutableStateOf(false) }
    var showPresetLibrary by remember { mutableStateOf(false) }
    var showTutorial by rememberSaveable {
        mutableStateOf(!mfthPrefs.getBoolean("tutorial_seen_v1", false))
    }
    var showSplash by rememberSaveable { mutableStateOf(!lowPowerMode) }
    var showContextualActions by remember { mutableStateOf(false) }
    var showSmartMenu by remember { mutableStateOf(false) }
    var userHidQuickStrip by remember { mutableStateOf<Boolean?>(null) }
    var phaseNotice by remember { mutableStateOf<Triple<String, String, Boolean>?>(null) }
    var dismissedSuggestionIds by remember { mutableStateOf(emptySet<String>()) }
    var quickFeedbackBanner by remember { mutableStateOf<Pair<String, Boolean>?>(null) }

    LaunchedEffect(Unit) {
        if (showSplash) {
            delay(950L)
            showSplash = false
        }
    }

    LaunchedEffect(initialShortcutTab) {
        if (!initialShortcutTab.isNullOrBlank()) {
            when (initialShortcutTab) {
                "rack" -> activeTab = PulseTab.RACK
                "mixer" -> activeTab = PulseTab.MIXER
                "ai" -> activeTab = PulseTab.AI
                "diag" -> showDiagnostic = true
            }
            onShortcutConsumed()
        }
    }

    LaunchedEffect(quickFeedbackBanner) {
        if (quickFeedbackBanner != null) {
            delay(3600L)
            quickFeedbackBanner = null
        }
    }

    BackHandler(enabled = showSmartMenu || activeTab != PulseTab.RACK) {
        if (showSmartMenu) {
            showSmartMenu = false
        } else {
            activeTab = PulseTab.RACK
        }
    }

    val handleQuickAction: (QuickActionDef) -> Unit = { action ->
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        if (action.kind == QuickActionKind.LOCAL) {
            action.buildLocalCommand?.invoke(project)?.let { cmd ->
                viewModel.execute(cmd, recordUndo = true)
                quickFeedbackBanner = "${action.label} appliqué" to true
            }
        } else {
            activeTab = PulseTab.AI
            aiViewModel.sendPrompt(action.aiPrompt, project, telemetry)
        }
    }

    val triggerSuggestion: (ContextualAiSuggestion) -> Unit = { sug ->
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        when (sug.kind) {
            SuggestionKind.ENABLE_STABLE_AUDIO -> {
                viewModel.setStableBufferMode(true)
                viewModel.resetUnderruns()
                quickFeedbackBanner = "Audio Stable activé" to false
            }
            SuggestionKind.OPEN_PRESETS -> showPresetLibrary = true
            SuggestionKind.LOCAL_COMMAND -> {
                QuickActionsRegistry.allActions.firstOrNull { it.id == sug.payload }?.let(handleQuickAction)
            }
            SuggestionKind.AI_PROMPT -> {
                val qa = QuickActionsRegistry.allActions.firstOrNull { it.id == sug.payload }
                if (qa != null) {
                    handleQuickAction(qa)
                } else {
                    activeTab = PulseTab.AI
                    aiViewModel.sendPrompt(sug.payload, project, telemetry)
                }
            }
        }
    }

    val activeTabId = when (activeTab) {
        PulseTab.RACK -> "rack"
        PulseTab.MIXER -> "mixer"
        PulseTab.SAMPLES -> "samples"
        PulseTab.AUTO -> "auto"
        PulseTab.LIVE -> "live"
        PulseTab.SCORE -> "score"
        PulseTab.MASTERING -> "mastering"
        PulseTab.AI -> "ai"
        PulseTab.PROVIDERS -> "providers"
    }

    val cpuBucket = (telemetry.cpuLoadPercent / 10f).toInt()
    val smartSuggestions = remember(
        project,
        telemetry.underrunCount,
        telemetry.isBluetoothOutput,
        telemetry.stableBufferMode,
        cpuBucket,
        activeTabId,
        routingMode,
        providers,
        dismissedSuggestionIds
    ) {
        SmartSuggestionEngine.buildSuggestions(
            project = project,
            telemetry = telemetry,
            activeTabId = activeTabId,
            routingMode = routingMode,
            providers = providers
        ).filterNot { it.id in dismissedSuggestionIds }
    }

    val contextualActionsForCurrentTab = remember(activeTab, project) {
        buildContextualActionsForTab(
            tab = activeTab,
            onTriggerQuickActionId = { id ->
                QuickActionsRegistry.allActions.firstOrNull { it.id == id }?.let(handleQuickAction)
            },
            onApplyMixerPreset = { preset ->
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                viewModel.applyMixerPreset(preset)
                quickFeedbackBanner = "Mixeur : ${preset.label}" to true
            },
            onApplyAutoPreset = { preset ->
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                viewModel.applyAutomationCurvePreset(AutomationEvaluator.TARGET_MASTER_CUTOFF, preset)
                quickFeedbackBanner = "Courbe ${preset.label} appliquée" to true
            },
            onRunChainPreset = { preset ->
                activeTab = PulseTab.AI
                aiViewModel.runChainPreset(preset, project)
            },
            onNavigateTab = { activeTab = it },
            onPanicAudio = viewModel::panicAudio,
            onToggleStutter = { viewModel.toggleLiveStutter() },
            onOpenMidi = {
                viewModel.refreshMidiDevices()
                showMidiDialog = true
            },
            onOpenExport = { showExportDialog = true },
            onOpenDiagnostic = { showDiagnostic = true },
            onOpenHelp = { showQuickHelp = true }
        )
    }
    val smartAiQuickActions = remember {
        QuickActionsRegistry.allActions.filter { it.kind == QuickActionKind.AI }.take(12)
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(
                        palette.primary.copy(alpha = 0.09f),
                        palette.background,
                        palette.secondary.copy(alpha = 0.06f)
                    )
                )
            )
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        val isCompactHeight = maxHeight < 520.dp
        val compactWorkspace = userHidQuickStrip ?: isCompactHeight

        Column(modifier = Modifier.fillMaxSize()) {
            TransportBar(
                projectName = project.name,
                bpm = project.bpm,
                metronomeEnabled = project.metronomeEnabled,
                canUndo = canUndo,
                canRedo = canRedo,
                telemetry = telemetry,
                onPlayPause = viewModel::togglePlayPause,
                onStop = viewModel::stopPlayback,
                onToggleMetronome = viewModel::toggleMetronome,
                onUndo = viewModel::undo,
                onRedo = viewModel::redo,
                onAdjustBpm = viewModel::adjustBpm,
                onTapTempo = viewModel::tapTempo,
                onOpenDiagnostic = { showDiagnostic = true },
                onOpenProject = { showProjectDialog = true },
                onRecordInfoClick = {
                    activeTab = PulseTab.SAMPLES
                },
                onOpenQuickAccess = { showQuickHub = true },
                playbackScope = project.playbackScope,
                songSectionCount = project.resolvedSongPatterns().size,
                onTogglePlaybackScope = viewModel::togglePlaybackScope,
                compact = isCompactHeight
            )

            // Workspace Tabs: Rack | Mixeur | Samples | Auto | Live | Partition | Mastering | IA | Fournisseurs
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.console)
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp, vertical = if (isCompactHeight) 0.dp else 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                PulseTab.entries.forEach { tab ->
                    val selected = activeTab == tab
                    val showDot = tab == PulseTab.AI && pendingProposal != null
                    Row(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .height(48.dp)
                            .padding(vertical = 6.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (selected) palette.primary.copy(alpha = 0.18f) else palette.surface)
                            .border(
                                1.dp,
                                if (selected) palette.primary else palette.border,
                                RoundedCornerShape(8.dp)
                            )
                            .clickable { activeTab = tab }
                            .padding(horizontal = 14.dp)
                            .testTag(tab.tag),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = tab.icon,
                            contentDescription = tab.label,
                            tint = if (selected) palette.primary else palette.textSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelMedium.copy(
                                color = if (selected) palette.primary else palette.textSecondary,
                                fontWeight = FontWeight.Bold
                            )
                        )
                        if (showDot) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(palette.secondary)
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .height(48.dp)
                        .padding(vertical = 6.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(palette.secondary.copy(alpha = 0.14f))
                        .border(1.dp, palette.secondary.copy(alpha = 0.8f), RoundedCornerShape(8.dp))
                        .clickable { showExportDialog = true }
                        .padding(horizontal = 12.dp)
                        .testTag("header_export_button"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Download,
                        contentDescription = "Exporter le projet",
                        tint = palette.secondary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Exporter",
                        style = MaterialTheme.typography.labelMedium.copy(
                            color = palette.secondary,
                            fontWeight = FontWeight.Bold
                        )
                    )
                }
                Row(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .height(48.dp)
                        .padding(vertical = 6.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(palette.primary.copy(alpha = 0.14f))
                        .border(1.dp, palette.primary.copy(alpha = 0.8f), RoundedCornerShape(8.dp))
                        .clickable { showContextualActions = true }
                        .padding(horizontal = 12.dp)
                        .testTag("tab_contextual_actions_button"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Bolt,
                        contentDescription = "Actions rapides contextuelles",
                        tint = palette.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Actions",
                        style = MaterialTheme.typography.labelMedium.copy(
                            color = palette.primary,
                            fontWeight = FontWeight.Bold
                        )
                    )
                }
                Row(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .height(48.dp)
                        .padding(vertical = 6.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (compactWorkspace) palette.primary.copy(alpha = 0.14f) else palette.surface)
                        .border(1.dp, if (compactWorkspace) palette.primary else palette.border, RoundedCornerShape(8.dp))
                        .clickable { userHidQuickStrip = !compactWorkspace }
                        .padding(horizontal = 10.dp)
                        .testTag("toggle_compact_chrome_button"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = if (compactWorkspace) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen,
                        contentDescription = if (compactWorkspace) "Afficher la barre rapide" else "Masquer la barre rapide",
                        tint = if (compactWorkspace) palette.primary else palette.textSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = if (compactWorkspace) "Étendre" else "Confort",
                        style = MaterialTheme.typography.labelMedium.copy(
                            color = if (compactWorkspace) palette.primary else palette.textSecondary,
                            fontWeight = FontWeight.Bold
                        )
                    )
                }
            }

            when (activeTab) {
                PulseTab.RACK -> {
                    if (!compactWorkspace) {
                        QuickActionsStrip(
                            pinnedIds = pinnedQuickIds,
                            pinnedOrder = pinnedQuickOrder,
                            onTriggerQuickAction = handleQuickAction,
                            onOpenCustomize = { showCustomizeQa = true }
                        )
                    }
                    RackScreen(
                        project = project,
                        currentStep = telemetry.currentStep,
                        isPlaying = telemetry.isPlaying,
                        onToggleStep = viewModel::toggleStep,
                        onLongPressStep = { ch, idx, st ->
                            editingStep = StepEditTarget(ch, idx, st)
                        },
                        onAuditionChannel = { viewModel.auditionChannel(it) },
                        onToggleMute = viewModel::toggleChannelMute,
                        onToggleSolo = viewModel::toggleChannelSolo,
                        onVolumeChange = { id, vol -> viewModel.setChannelVolume(id, vol) },
                        onBeginSliderEdit = viewModel::beginSliderEdit,
                        onSwingChange = { viewModel.setSwing(it) },
                        onMasterVolumeChange = { viewModel.setMasterVolume(it) },
                        onStepCountChange = viewModel::setPatternStepCount,
                        onClearPattern = viewModel::clearActivePattern,
                        activeSongSectionIndex = activeSongSectionIndex,
                        onSelectPattern = viewModel::selectPattern,
                        onDuplicatePattern = viewModel::duplicateActivePattern,
                        onRenamePattern = viewModel::renamePattern,
                        onDeletePattern = viewModel::deletePattern,
                        onAddPatternToSong = viewModel::addPatternToSong,
                        onRemoveSongSection = viewModel::removeSongSection,
                        onMoveSongSection = viewModel::moveSongSection,
                        onClearSongArrangement = viewModel::clearSongArrangement,
                        onTogglePlaybackScope = viewModel::togglePlaybackScope,
                        currentStepProvider = { telemetry.currentStep },
                        isPlayingProvider = { telemetry.isPlaying },
                        onOpenContextualActions = { showContextualActions = true },
                        modifier = Modifier.weight(1f)
                    )
                }

                PulseTab.MIXER -> {
                    MixerScreen(
                        project = project,
                        telemetry = telemetry,
                        recordingAutomation = recordingAutomation,
                        onToggleRecordAutomation = viewModel::toggleRecordingAutomation,
                        onBeginSliderEdit = viewModel::beginSliderEdit,
                        onUpdateMixerChannel = { id, transform ->
                            viewModel.updateMixerChannel(id, recordUndo = false, transform = transform)
                        },
                        onResetMixerChannel = viewModel::resetMixerChannel,
                        onUpdateMasterFx = { transform ->
                            viewModel.updateMasterFx(recordUndo = false, transform = transform)
                        },
                        onRecordAutoParam = viewModel::recordAutomationIfArmed,
                        onToggleMute = viewModel::toggleChannelMute,
                        onToggleSolo = viewModel::toggleChannelSolo,
                        onAuditionChannel = { viewModel.auditionChannel(it) },
                        onMasterVolumeChange = { viewModel.setMasterVolume(it) },
                        onOpenContextualActions = { showContextualActions = true },
                        onApplyMixerPreset = viewModel::applyMixerPreset,
                        modifier = Modifier.weight(1f)
                    )
                }

                PulseTab.SAMPLES -> {
                    SamplesScreen(
                        samplesViewModel = samplesViewModel,
                        project = project,
                        onSendSliceToRack = { slices, sampleName ->
                            val notes = slices.mapIndexed { idx, _ ->
                                NoteEvent(
                                    midiNote = (36 + idx).coerceIn(0, 127),
                                    startTick = (idx * PulseForgeProject.TICKS_PER_STEP).toLong(),
                                    durationTicks = PulseForgeProject.TICKS_PER_STEP.toLong(),
                                    velocity = 108
                                )
                            }
                            val chId = "slice_${sampleName.lowercase().replace(Regex("[^a-z0-9]"), "").take(8).ifBlank { "pad" }}"
                            viewModel.execute(
                                AddNotesBatchCommand(
                                    patternId = project.activePattern.id,
                                    channelId = chId,
                                    notes = notes,
                                    replaceExisting = true,
                                    description = "Importer ${slices.size} tranches de $sampleName"
                                ),
                                recordUndo = true
                            )
                            phaseNotice = Triple(
                                "Tranches envoyées",
                                "${slices.size} tranches de « $sampleName » ajoutées au pattern actif (canal $chId).",
                                false
                            )
                        },
                        modifier = Modifier.weight(1f)
                    )
                }

                PulseTab.AUTO -> {
                    AutomationScreen(
                        project = project,
                        telemetry = telemetry,
                        recordingAutomation = recordingAutomation,
                        onToggleRecordAutomation = viewModel::toggleRecordingAutomation,
                        onBeginSliderEdit = viewModel::beginSliderEdit,
                        onUpsertLane = viewModel::upsertAutomationLane,
                        onClearLane = viewModel::clearAutomationLane,
                        onDeleteLane = viewModel::deleteAutomationLane,
                        onToggleEnabled = viewModel::toggleAutomationLaneEnabled,
                        onApplyCurvePreset = viewModel::applyAutomationCurvePreset,
                        currentTickProvider = { telemetry.currentTick },
                        modifier = Modifier.weight(1f)
                    )
                }

                PulseTab.LIVE -> {
                    LiveScreen(
                        project = project,
                        telemetry = telemetry,
                        midiConnectedName = midiConnectedName,
                        onAuditionChannel = { viewModel.auditionChannel(it) },
                        onToggleMute = viewModel::toggleChannelMute,
                        onApplySceneMutes = { activeChannelIds ->
                            val commands = project.channels.map { ch ->
                                SetChannelMutedExplicitCommand(
                                    channelId = ch.id,
                                    muted = ch.id !in activeChannelIds
                                )
                            }
                            viewModel.execute(
                                CompositeCommand(commands, description = "Changer de scène Live"),
                                recordUndo = true
                            )
                        },
                        onSetStutter = viewModel::setLiveStutter,
                        onSetTapeStop = viewModel::setLiveTapeStop,
                        onSetXyFilter = viewModel::setLiveXy,
                        onTriggerAiVariation = {
                            aiViewModel.sendPrompt(
                                "Ajoute une variation rythmique subtile ou un fill dans le style actuel sans couper la lecture.",
                                project,
                                telemetry
                            )
                            phaseNotice = Triple(
                                "Variation IA lancée",
                                "L'IA prépare la variation en arrière-plan sans interrompre la lecture audio. Ouvrez l'onglet IA pour l'appliquer.",
                                true
                            )
                        },
                        onOpenMidiDialog = {
                            viewModel.refreshMidiDevices()
                            showMidiDialog = true
                        },
                        onEnableStableBuffer = {
                            viewModel.setStableBufferMode(true)
                        },
                        modifier = Modifier.weight(1f)
                    )
                }

                PulseTab.SCORE -> {
                    ScoreScreen(
                        project = project,
                        telemetry = telemetry,
                        onSetChannelNotes = { channelId, notes ->
                            viewModel.execute(
                                AddNotesBatchCommand(
                                    patternId = project.activePattern.id,
                                    channelId = channelId,
                                    notes = notes,
                                    replaceExisting = true,
                                    description = "Éditer la partition"
                                ),
                                recordUndo = true
                            )
                        },
                        onOpenExport = { showExportDialog = true },
                        currentTickProvider = { telemetry.currentTick },
                        onOpenContextualActions = { showContextualActions = true },
                        canUndo = canUndo,
                        canRedo = canRedo,
                        onUndo = viewModel::undo,
                        onRedo = viewModel::redo,
                        modifier = Modifier.weight(1f)
                    )
                }

                PulseTab.MASTERING -> {
                    MasteringScreen(
                        masteringViewModel = masteringViewModel,
                        project = project,
                        enabledProvidersCount = providers.count { it.enabled },
                        remoteAiRunner = { sys, user, onProg ->
                            aiViewModel.requestMasteringJsonWithFallback(sys, user, onProgress = onProg)
                        },
                        onApplyMixReturn = { mr ->
                            val kickId = project.channels.firstOrNull {
                                it.name.contains("kick", true) || it.drumType.name.contains("KICK")
                            }?.id
                            viewModel.updateMixerChannel(mr.channelId, recordUndo = true) { ch ->
                                ch.copy(
                                    gainDb = (ch.gainDb + mr.gainDeltaDb).coerceIn(-24f, 12f),
                                    eqLowDb = (ch.eqLowDb + mr.eqLowDeltaDb).coerceIn(-12f, 12f),
                                    eqMidDb = (ch.eqMidDb + mr.eqMidDeltaDb).coerceIn(-12f, 12f),
                                    eqHighDb = (ch.eqHighDb + mr.eqHighDeltaDb).coerceIn(-12f, 12f),
                                    compEnabled = ch.compEnabled || mr.enableComp,
                                    sidechainSourceId = if (mr.enableSidechainFromKick && kickId != null) kickId else ch.sidechainSourceId,
                                    sidechainAmount = if (mr.enableSidechainFromKick && kickId != null) ch.sidechainAmount.coerceAtLeast(0.45f) else ch.sidechainAmount
                                )
                            }
                            phaseNotice = Triple(
                                "Correction appliquée au Mixeur",
                                "Piste « ${mr.channelName} » ajustée (annulable via Undo dans le DAW). Relancez l'analyse Mastering pour vérifier l'impact.",
                                false
                            )
                        },
                        onOpenMixer = { activeTab = PulseTab.MIXER },
                        modifier = Modifier.weight(1f)
                    )
                }

                PulseTab.AI -> {
                    AiAssistantScreen(
                        messages = messages,
                        pendingProposal = pendingProposal,
                        isBusy = aiBusy,
                        progressText = progressText,
                        budget = budget,
                        includeMeters = includeMeters,
                        enabledProvidersCount = providers.count { it.enabled },
                        onSendPrompt = { text -> aiViewModel.sendPrompt(text, project, telemetry) },
                        onCancelRequest = aiViewModel::cancelRequest,
                        onApplyProposal = {
                            val proposal = aiViewModel.consumeProposal()
                            if (proposal != null) {
                                // Single CompositeCommand = ONE single Undo step
                                viewModel.execute(proposal.toCompositeCommand(), recordUndo = true)
                            }
                        },
                        onRejectProposal = aiViewModel::dismissProposal,
                        onSelectBudget = aiViewModel::setBudget,
                        onToggleMeters = aiViewModel::setIncludeMeters,
                        onOpenProviders = { activeTab = PulseTab.PROVIDERS },
                        onTriggerQuickAction = handleQuickAction,
                        onRunChainPreset = { preset -> aiViewModel.runChainPreset(preset, project) },
                        canRegenerate = lastUserPrompt != null,
                        onRegenerateLast = { aiViewModel.regenerateLastPrompt(project, telemetry) },
                        onClearChat = aiViewModel::clearChat,
                        onOpenHelp = { showInteractiveWiki = true },
                        routingMode = routingMode,
                        streamingPreviewText = streamingPreviewText,
                        customSystemGuidance = customSystemGuidance,
                        onSelectRoutingMode = aiViewModel::setRoutingMode,
                        onApplySystemPromptPreset = aiViewModel::applySystemPromptPreset,
                        onSaveSystemGuidance = aiViewModel::setCustomSystemGuidance,
                        contextualSuggestions = smartSuggestions,
                        onTriggerSuggestion = triggerSuggestion,
                        onDismissSuggestion = { sugId -> dismissedSuggestionIds = dismissedSuggestionIds + sugId },
                        providersList = providers,
                        onQuickSelectModel = aiViewModel::quickSelectModel,
                        modifier = Modifier.weight(1f)
                    )
                }

                PulseTab.PROVIDERS -> {
                    ProvidersScreen(
                        providers = providers,
                        catalog = catalog,
                        statusBanner = statusBanner,
                        routingMode = routingMode,
                        autoSwitchMode = autoSwitchMode,
                        localPortInput = localPortInput,
                        localProbes = localProbes,
                        localScanBusy = localScanBusy,
                        onSelectRoutingMode = aiViewModel::setRoutingMode,
                        onToggleAutoSwitch = aiViewModel::setAutoSwitchMode,
                        onUpdateLocalPort = aiViewModel::updateLocalPortInput,
                        onScanLocal = aiViewModel::scanLocalServers,
                        onActivateProbe = aiViewModel::activateLocalProbe,
                        onClearBanner = aiViewModel::clearStatusBanner,
                        onSaveProvider = aiViewModel::saveProvider,
                        onDeleteProvider = aiViewModel::deleteProvider,
                        onToggleEnabled = aiViewModel::toggleProviderEnabled,
                        onMoveUp = aiViewModel::moveProviderUp,
                        onMoveDown = aiViewModel::moveProviderDown,
                        onDiscoverModels = aiViewModel::discoverModels,
                        onTestProvider = aiViewModel::testProvider,
                        onDraftFromCatalog = aiViewModel::draftFromCatalog,
                        onImportCatalogJson = aiViewModel::importCatalogJson,
                        onResetCatalog = aiViewModel::resetCatalogToBundled,
                        localHostInput = localHostInput,
                        onUpdateLocalHost = aiViewModel::updateLocalHostInput,
                        healthCheckingId = healthCheckingId,
                        onCheckHealth = aiViewModel::checkProviderHealth,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Adaptive Intelligent Floating AI Menu Overlay (right drawer in landscape, bottom sheet in portrait)
        FloatingSmartMenuOverlay(
            visible = showSmartMenu,
            activeTabId = activeTabId,
            activeTabLabel = activeTab.label,
            bpm = project.bpm,
            telemetry = telemetry,
            activeTheme = activeTheme,
            hasPendingAiProposal = pendingProposal != null,
            compactWorkspace = compactWorkspace,
            canUndo = canUndo,
            canRedo = canRedo,
            contextualActions = contextualActionsForCurrentTab,
            aiQuickActions = smartAiQuickActions,
            onDismiss = { showSmartMenu = false },
            onSendAiPrompt = { prompt ->
                activeTab = PulseTab.AI
                aiViewModel.sendPrompt(prompt, project, telemetry)
            },
            onRunChainPreset = { preset ->
                activeTab = PulseTab.AI
                aiViewModel.runChainPreset(preset, project)
            },
            onTriggerQuickAction = handleQuickAction,
            onApplyMixerPreset = viewModel::applyMixerPreset,
            onNavigateTab = { tabId ->
                activeTab = when (tabId) {
                    "rack" -> PulseTab.RACK
                    "mixer" -> PulseTab.MIXER
                    "samples" -> PulseTab.SAMPLES
                    "auto" -> PulseTab.AUTO
                    "live" -> PulseTab.LIVE
                    "score" -> PulseTab.SCORE
                    "mastering" -> PulseTab.MASTERING
                    "ai" -> PulseTab.AI
                    "providers" -> PulseTab.PROVIDERS
                    else -> PulseTab.RACK
                }
            },
            onTogglePlayPause = viewModel::togglePlayPause,
            onUndo = viewModel::undo,
            onRedo = viewModel::redo,
            onAdjustBpm = viewModel::adjustBpm,
            onSetBpmPreset = { targetBpm -> viewModel.adjustBpm(targetBpm - project.bpm) },
            onSelectStableMode = viewModel::setStableBufferMode,
            onAutoHealAudio = {
                viewModel.setStableBufferMode(true)
                viewModel.resetUnderruns()
                phaseNotice = Triple(
                    "Audio stabilisé",
                    "Mode Stable activé (tampon élargi pour Bluetooth / zéro coupure) et compteur de décrochages remis à zéro.",
                    false
                )
            },
            onToggleCompactWorkspace = { userHidQuickStrip = !compactWorkspace },
            onSelectTheme = onSelectTheme,
            onSaveNow = {
                viewModel.saveNow()
                phaseNotice = Triple(
                    "Projet sauvegardé",
                    "L'instantané « ${project.name} » a bien été enregistré localement.",
                    false
                )
            },
            onOpenDiagnostic = { showDiagnostic = true },
            onOpenExport = { showExportDialog = true },
            onOpenMidi = {
                viewModel.refreshMidiDevices()
                showMidiDialog = true
            },
            onOpenAiTab = { activeTab = PulseTab.AI },
            onOpenProvidersTab = { activeTab = PulseTab.PROVIDERS },
            onOpenHelp = { showQuickHelp = true },
            onOpenWiki = { showInteractiveWiki = true },
            onOpenAbout = { showAboutMfth = true },
            onOpenPresetLibrary = { showPresetLibrary = true },
            routingMode = routingMode,
            onSelectRoutingMode = aiViewModel::setRoutingMode,
            contextualSuggestions = smartSuggestions,
            onTriggerSuggestion = triggerSuggestion,
            lowPowerMode = lowPowerMode,
            onToggleLowPower = viewModel::setLowPowerMode,
            onPanicAudio = viewModel::panicAudio
        )

        // Subtle Quick Action / Preset confirmation + 1-tap Undo banner (BottomStart)
        AnimatedVisibility(
            visible = quickFeedbackBanner != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 14.dp, bottom = 14.dp, end = 84.dp)
        ) {
            quickFeedbackBanner?.let { (label, undoable) ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = palette.console.copy(alpha = 0.96f),
                    tonalElevation = 6.dp,
                    modifier = Modifier
                        .border(1.dp, palette.secondary.copy(alpha = 0.7f), RoundedCornerShape(12.dp))
                        .testTag("quick_feedback_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(start = 12.dp, end = 6.dp, top = 2.dp, bottom = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium.copy(
                                color = palette.textPrimary,
                                fontWeight = FontWeight.Bold
                            ),
                            modifier = Modifier.widthIn(max = 220.dp)
                        )
                        if (undoable && canUndo) {
                            TextButton(
                                onClick = {
                                    viewModel.undo()
                                    quickFeedbackBanner = null
                                },
                                modifier = Modifier.testTag("quick_feedback_undo_button")
                            ) {
                                Text("Annuler", color = palette.secondary, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }

        // Persistent floating Smart Hub button available across all tabs
        SmartFloatingTriggerButton(
            hasPendingProposal = pendingProposal != null,
            hasAudioAlert = telemetry.underrunCount > 0,
            menuOpen = showSmartMenu,
            onClick = { showSmartMenu = !showSmartMenu },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 14.dp, bottom = 12.dp)
        )

        MfthSplashOverlay(
            visible = showSplash,
            onDismiss = { showSplash = false }
        )
    }

    editingStep?.let { target ->
        StepEditorDialog(
            channel = target.channel,
            stepIndex = target.stepIndex,
            initialStep = target.stepData,
            onDismiss = { editingStep = null },
            onAudition = { vel -> viewModel.auditionChannel(target.channel, vel) },
            onSave = { active, vel, prob ->
                viewModel.setStepDetails(target.channel.id, target.stepIndex, active, vel, prob)
            }
        )
    }

    if (showDiagnostic) {
        AudioDiagnosticDialog(
            telemetry = telemetry,
            stressTest = stressTest,
            onStartStressTest = { viewModel.startStressTest(300) },
            onStopStressTest = viewModel::stopStressTest,
            onToggleTestTone = viewModel::toggleTestTone,
            onSelectStableMode = viewModel::setStableBufferMode,
            onResetUnderruns = viewModel::resetUnderruns,
            onPanicAudio = viewModel::panicAudio,
            onDismiss = { showDiagnostic = false }
        )
    }

    if (showProjectDialog) {
        val activeSteps = project.activePattern.channelSteps.values.sumOf { steps -> steps.count { it.active } }
        val totalNotes = project.activePattern.channelNotes.values.sumOf { it.size }
        val statsText = "${project.channels.size} canaux · $activeSteps pas actifs · $totalNotes notes · ${project.automations.size} auto · ${project.bpm.toInt()} BPM"
        ProjectDialog(
            currentName = project.name,
            jsonPreview = viewModel.encodeProjectJson(),
            statsSummary = statsText,
            onDismiss = { showProjectDialog = false },
            onRename = viewModel::renameProject,
            onResetDefault = viewModel::resetToDefaultProject,
            onSaveNow = viewModel::saveNow
        )
    }

    if (showCustomizeQa) {
        CustomizeQuickActionsDialog(
            pinnedIds = pinnedQuickIds,
            pinnedOrder = pinnedQuickOrder,
            onToggleId = aiViewModel::togglePinnedQuickAction,
            onMoveUp = aiViewModel::movePinnedQuickActionUp,
            onMoveDown = aiViewModel::movePinnedQuickActionDown,
            onResetDefault = aiViewModel::resetPinnedQuickActionsToDefault,
            onDismiss = { showCustomizeQa = false }
        )
    }

    if (showExportDialog) {
        ExportDialog(
            project = project,
            onDismiss = { showExportDialog = false }
        )
    }

    if (showMidiDialog) {
        MidiControllerDialog(
            isSupported = viewModel.midiManager.isSupported,
            devices = midiDevices,
            connectedName = midiConnectedName,
            lastEventText = midiLastEvent,
            onRefresh = viewModel::refreshMidiDevices,
            onConnect = viewModel::connectMidiDevice,
            onDisconnect = viewModel::disconnectMidiDevice,
            onDismiss = {
                viewModel.cancelMidiLearn()
                showMidiDialog = false
            },
            mappings = midiMappings,
            learningTarget = midiLearningTarget,
            onStartLearn = viewModel::startMidiLearn,
            onCancelLearn = viewModel::cancelMidiLearn,
            onRemoveMapping = viewModel::removeMidiMapping,
            onResetMappings = viewModel::resetMidiMappings
        )
    }

    if (showQuickHub) {
        QuickAccessHubDialog(
            activeTheme = activeTheme,
            bpm = project.bpm,
            onSelectTheme = onSelectTheme,
            onSetBpmPreset = { targetBpm ->
                viewModel.adjustBpm(targetBpm - project.bpm)
            },
            onTriggerQuickAction = handleQuickAction,
            onRunChainPreset = { preset ->
                activeTab = PulseTab.AI
                aiViewModel.runChainPreset(preset, project)
            },
            onNavigateTab = { tabId ->
                activeTab = when (tabId) {
                    "rack" -> PulseTab.RACK
                    "mixer" -> PulseTab.MIXER
                    "samples" -> PulseTab.SAMPLES
                    "auto" -> PulseTab.AUTO
                    "live" -> PulseTab.LIVE
                    "score" -> PulseTab.SCORE
                    "mastering" -> PulseTab.MASTERING
                    "ai" -> PulseTab.AI
                    "providers" -> PulseTab.PROVIDERS
                    else -> PulseTab.RACK
                }
            },
            onOpenExport = { showExportDialog = true },
            onOpenMidi = {
                viewModel.refreshMidiDevices()
                showMidiDialog = true
            },
            onOpenDiagnostic = { showDiagnostic = true },
            onOpenHelp = { showQuickHelp = true },
            onOpenWiki = { showInteractiveWiki = true },
            onOpenAbout = { showAboutMfth = true },
            onOpenPresetLibrary = { showPresetLibrary = true },
            onPanicAudio = viewModel::panicAudio,
            onDismiss = { showQuickHub = false }
        )
    }

    if (showPresetLibrary) {
        PresetLibraryDialog(
            presets = userPresets,
            projectName = project.name,
            currentBpm = project.bpm,
            onApplyPreset = { preset ->
                viewModel.applyCustomPreset(preset)
                quickFeedbackBanner = "Preset « ${preset.name} » appliqué" to true
            },
            onSaveCurrentProject = viewModel::saveCurrentAsPreset,
            onUpdatePreset = viewModel::updateCustomPreset,
            onDuplicatePreset = viewModel::duplicateCustomPreset,
            onDeletePreset = viewModel::deleteCustomPreset,
            onToggleFavorite = viewModel::togglePresetFavorite,
            onExportBackupJson = viewModel::exportPresetsBackupJson,
            onExportSinglePresetJson = viewModel::exportSinglePresetJson,
            onImportBackupJson = viewModel::importPresetsBackupJson,
            onDismiss = { showPresetLibrary = false }
        )
    }

    if (showQuickHelp) {
        QuickHelpDialog(
            onDismiss = { showQuickHelp = false },
            onOpenAi = { activeTab = PulseTab.AI }
        )
    }

    if (showInteractiveWiki) {
        InteractiveWikiDialog(
            onNavigateTab = { tabId ->
                activeTab = when (tabId) {
                    "rack" -> PulseTab.RACK
                    "mixer" -> PulseTab.MIXER
                    "samples" -> PulseTab.SAMPLES
                    "auto" -> PulseTab.AUTO
                    "live" -> PulseTab.LIVE
                    "score" -> PulseTab.SCORE
                    "mastering" -> PulseTab.MASTERING
                    "ai" -> PulseTab.AI
                    "providers" -> PulseTab.PROVIDERS
                    else -> PulseTab.RACK
                }
            },
            onAskWikiAi = { question, offlineFallback, onDone ->
                aiViewModel.askWikiWithAi(question, offlineFallback, onDone)
            },
            onDismiss = { showInteractiveWiki = false }
        )
    }

    if (showAboutMfth) {
        AboutMfthDialog(
            lowPowerMode = lowPowerMode,
            onToggleLowPower = viewModel::setLowPowerMode,
            onBuildPortableProfileJson = {
                PortableProfileManager.exportProfileJsonOrdered(
                    theme = activeTheme,
                    stableBufferMode = viewModel.isStableBufferModeEnabled(),
                    lowPowerMode = lowPowerMode,
                    routingMode = routingMode,
                    autoSwitchAiMode = autoSwitchMode,
                    customSystemGuidance = customSystemGuidance,
                    pinnedQuickActionOrder = pinnedQuickOrder,
                    providers = providers,
                    localLlmHost = localHostInput,
                    midiMappings = midiMappings
                )
            },
            onImportPortableProfileJson = { raw ->
                PortableProfileManager.parseAndValidate(raw).map { profile ->
                    onSelectTheme(StudioThemePreset.fromId(profile.themeId))
                    viewModel.setStableBufferMode(profile.stableBufferMode)
                    viewModel.setLowPowerMode(profile.lowPowerMode)
                    aiViewModel.setRoutingMode(AiRoutingMode.fromId(profile.routingModeId))
                    aiViewModel.setAutoSwitchMode(profile.autoSwitchAiMode)
                    aiViewModel.updateLocalHostInput(profile.localLlmHost)
                    if (profile.customSystemGuidance.isNotBlank()) {
                        aiViewModel.setCustomSystemGuidance(profile.customSystemGuidance)
                    }
                    if (profile.pinnedQuickActionIds.isNotEmpty()) {
                        aiViewModel.setPinnedQuickActionOrder(profile.pinnedQuickActionIds)
                    }
                    if (profile.midiMappings.isNotEmpty()) {
                        viewModel.importMidiMappings(profile.midiMappings)
                    }
                    aiViewModel.importNonSecretProviders(profile.nonSecretProviders)
                    "Profil importé : thème ${profile.themeId}, ${profile.nonSecretProviders.size} profil(s) IA, ${profile.midiMappings.size} MIDI CC, hôte ${profile.localLlmHost}."
                }
            },
            onOpenWiki = { showInteractiveWiki = true },
            onDismiss = { showAboutMfth = false }
        )
    }

    if (showTutorial && !showSplash) {
        FirstLaunchTutorialDialog(
            onOpenWiki = {
                mfthPrefs.edit().putBoolean("tutorial_seen_v1", true).apply()
                showTutorial = false
                showInteractiveWiki = true
            },
            onDismiss = {
                mfthPrefs.edit().putBoolean("tutorial_seen_v1", true).apply()
                showTutorial = false
            }
        )
    }

    if (showContextualActions) {
        ContextualQuickActionsDialog(
            tabTitle = activeTab.label,
            actions = contextualActionsForCurrentTab,
            onDismiss = { showContextualActions = false }
        )
    }

    phaseNotice?.let { (title, message, isAi) ->
        PhaseInfoDialog(
            title = title,
            message = message,
            isAi = isAi,
            onDismiss = { phaseNotice = null }
        )
    }
}

private fun buildContextualActionsForTab(
    tab: PulseTab,
    onTriggerQuickActionId: (String) -> Unit,
    onApplyMixerPreset: (MixerConsolePreset) -> Unit,
    onApplyAutoPreset: (AutoCurvePreset) -> Unit,
    onRunChainPreset: (com.example.pulseforge.audio.AiChainPreset) -> Unit,
    onNavigateTab: (PulseTab) -> Unit,
    onPanicAudio: () -> Unit,
    onToggleStutter: () -> Unit,
    onOpenMidi: () -> Unit,
    onOpenExport: () -> Unit,
    onOpenDiagnostic: () -> Unit,
    onOpenHelp: () -> Unit
): List<ContextualActionItem> = when (tab) {
    PulseTab.RACK -> listOf(
        ContextualActionItem("rack_humanize", "Humaniser le groove", "Micro-variations naturelles de vélocité") {
            onTriggerQuickActionId("humanize")
        },
        ContextualActionItem("rack_fill", "Ajouter un fill", "Relance rythmique en fin de mesure", accentSecondary = true) {
            onTriggerQuickActionId("fill_local")
        },
        ContextualActionItem("rack_drop_cut", "Coupure avant drop", "Nettoie le dernier temps pour créer l'impact") {
            onTriggerQuickActionId("drop_cut")
        },
        ContextualActionItem("rack_reverse", "Inverser le pattern", "Symétrie rythmique instantanée") {
            onTriggerQuickActionId("reverse")
        },
        ContextualActionItem("rack_rand_vel", "Vélocités aléatoires", "Dynamique vivante sur tous les pas", accentSecondary = true) {
            onTriggerQuickActionId("rand_vel")
        },
        ContextualActionItem("rack_groove_boost", "Swing +6 %", "Accentue le rebond rythmique (plafond 55 %)") {
            onTriggerQuickActionId("groove_boost")
        },
        ContextualActionItem("rack_clear_hats", "Couper charlestons", "Désactive instantanément Closed/Open Hat (1 Undo)") {
            onTriggerQuickActionId("clear_hats")
        }
    )

    PulseTab.MIXER -> MixerConsolePreset.entries.mapIndexed { idx, preset ->
        ContextualActionItem(
            id = "mixer_${preset.id}",
            label = preset.label,
            subtitle = preset.description,
            accentSecondary = idx % 2 == 1,
            onExecute = { onApplyMixerPreset(preset) }
        )
    }

    PulseTab.SAMPLES -> listOf(
        ContextualActionItem("samples_ai_sound", "Concevoir un son IA", "Génère un preset synthé lead brillant", accentSecondary = true) {
            onTriggerQuickActionId("ai_sound")
        },
        ContextualActionItem("samples_to_rack", "Retour au Rack", "Programmer les samples dans le séquenceur") {
            onNavigateTab(PulseTab.RACK)
        },
        ContextualActionItem("samples_export", "Exporter audio / projet", "WAV, MIDI ou archive complète") {
            onOpenExport()
        }
    )

    PulseTab.AUTO -> AutoCurvePreset.entries.mapIndexed { idx, preset ->
        ContextualActionItem(
            id = "auto_${preset.id}",
            label = "${preset.label} (Filtre Master)",
            subtitle = preset.description,
            accentSecondary = idx % 2 == 1,
            onExecute = { onApplyAutoPreset(preset) }
        )
    }

    PulseTab.LIVE -> listOf(
        ContextualActionItem("live_panic", "Panic audio", "Coupe immédiatement toutes les voix actives", accentSecondary = true) {
            onPanicAudio()
        },
        ContextualActionItem("live_stutter", "Activer / couper Stutter", "Bascule la répétition rythmique live") {
            onToggleStutter()
        },
        ContextualActionItem("live_midi", "Contrôleur MIDI", "Connecter un clavier ou pad USB/Bluetooth") {
            onOpenMidi()
        },
        ContextualActionItem("live_diag", "Diagnostic audio & 5 min", "Ouvrir la télémétrie temps réel") {
            onOpenDiagnostic()
        }
    )

    PulseTab.SCORE -> listOf(
        ContextualActionItem("score_up1", "Transposer +1 demi-ton", "Monte toutes les notes du pattern") {
            onTriggerQuickActionId("trans_up")
        },
        ContextualActionItem("score_down1", "Transposer -1 demi-ton", "Descend toutes les notes du pattern") {
            onTriggerQuickActionId("trans_down")
        },
        ContextualActionItem("score_oct_up", "Transposer +1 octave", "Éclaircit la ligne mélodique", accentSecondary = true) {
            onTriggerQuickActionId("oct_up")
        },
        ContextualActionItem("score_oct_down", "Transposer -1 octave", "Épaissit dans le grave") {
            onTriggerQuickActionId("oct_down")
        },
        ContextualActionItem("score_quantize", "Quantifier sur la grille", "Aligne proprement les débuts de notes") {
            onTriggerQuickActionId("quantize")
        },
        ContextualActionItem("score_strum", "Effet Strum", "Décale légèrement les accords façon guitare", accentSecondary = true) {
            onTriggerQuickActionId("strum")
        }
    )

    PulseTab.MASTERING -> listOf(
        ContextualActionItem("mast_mixer", "Ouvrir le Mixeur", "Ajuster gains, EQ et bus d'envoi") {
            onNavigateTab(PulseTab.MIXER)
        },
        ContextualActionItem("mast_export", "Exporter le master", "Générer le fichier WAV ou MIDI", accentSecondary = true) {
            onOpenExport()
        },
        ContextualActionItem("mast_diag", "Diagnostic & test 5 min", "Vérifier charge CPU et 0 décrochage") {
            onOpenDiagnostic()
        }
    )

    PulseTab.AI -> StudioPresets.aiChainPresets.mapIndexed { idx, chain ->
        ContextualActionItem(
            id = "ai_ctx_${chain.id}",
            label = "Chaîne · ${chain.label}",
            subtitle = chain.subtitle,
            accentSecondary = idx % 2 == 1,
            onExecute = { onRunChainPreset(chain) }
        )
    }

    PulseTab.PROVIDERS -> listOf(
        ContextualActionItem("prov_help", "Aide rapide", "Guide d'utilisation des fournisseurs IA") {
            onOpenHelp()
        },
        ContextualActionItem("prov_ai", "Ouvrir l'Assistant IA", "Tester une chaîne ou un prompt musical", accentSecondary = true) {
            onNavigateTab(PulseTab.AI)
        }
    )
}
