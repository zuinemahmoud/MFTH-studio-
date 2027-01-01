package com.example.pulseforge.ui

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.pulseforge.ai.AiAndProvidersViewModel
import com.example.pulseforge.ai.ContextualAiSuggestion
import com.example.pulseforge.ai.QuickActionDef
import com.example.pulseforge.ai.QuickActionKind
import com.example.pulseforge.ai.QuickActionsRegistry
import com.example.pulseforge.ai.SmartSuggestionEngine
import com.example.pulseforge.ai.SuggestionKind
import com.example.pulseforge.audio.AutomationEvaluator
import com.example.pulseforge.files.SamplesViewModel
import com.example.pulseforge.mastering.MasteringViewModel
import com.example.pulseforge.sequencer.SequencerViewModel
import com.example.ui.theme.LocalStudioPalette
import com.example.ui.theme.StudioThemePreset
import kotlinx.coroutines.delay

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
    val recoveryNotice by viewModel.recoveryNotice.collectAsStateWithLifecycle()
    val samplesList by samplesViewModel.samples.collectAsStateWithLifecycle()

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
    var editingChannelId by remember { mutableStateOf<String?>(null) }
    var selectedSynthChannelId by remember { mutableStateOf<String?>(null) }
    var showAddChannelDialog by remember { mutableStateOf(false) }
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
                "diag" -> showDiagnostic = true
                "rack", "synth", "mixer", "samples", "auto", "live", "score", "mastering", "ai", "providers" ->
                    activeTab = PulseTab.fromId(initialShortcutTab)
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

    val activeTabId = activeTab.id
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
                onRecordInfoClick = { activeTab = PulseTab.SAMPLES },
                onOpenQuickAccess = { showQuickHub = true },
                playbackScope = project.playbackScope,
                songSectionCount = project.resolvedSongPatterns().size,
                onTogglePlaybackScope = viewModel::togglePlaybackScope,
                compact = isCompactHeight
            )

            WorkspaceTabStrip(
                activeTab = activeTab,
                isCompactHeight = isCompactHeight,
                compactWorkspace = compactWorkspace,
                hasPendingProposal = pendingProposal != null,
                onSelectTab = { activeTab = it },
                onOpenExport = { showExportDialog = true },
                onOpenContextualActions = { showContextualActions = true },
                onToggleCompactWorkspace = { userHidQuickStrip = !compactWorkspace }
            )

            PulseWorkspaceTabsBody(
                activeTab = activeTab,
                compactWorkspace = compactWorkspace,
                project = project,
                telemetry = telemetry,
                canUndo = canUndo,
                canRedo = canRedo,
                recordingAutomation = recordingAutomation,
                activeSongSectionIndex = activeSongSectionIndex,
                midiConnectedName = midiConnectedName,
                pinnedQuickIds = pinnedQuickIds,
                pinnedQuickOrder = pinnedQuickOrder,
                messages = messages,
                pendingProposal = pendingProposal,
                aiBusy = aiBusy,
                progressText = progressText,
                budget = budget,
                includeMeters = includeMeters,
                providers = providers,
                catalog = catalog,
                statusBanner = statusBanner,
                lastUserPrompt = lastUserPrompt,
                routingMode = routingMode,
                autoSwitchMode = autoSwitchMode,
                customSystemGuidance = customSystemGuidance,
                localHostInput = localHostInput,
                localPortInput = localPortInput,
                localProbes = localProbes,
                localScanBusy = localScanBusy,
                healthCheckingId = healthCheckingId,
                streamingPreviewText = streamingPreviewText,
                smartSuggestions = smartSuggestions,
                viewModel = viewModel,
                aiViewModel = aiViewModel,
                samplesViewModel = samplesViewModel,
                masteringViewModel = masteringViewModel,
                onSelectTab = { activeTab = it },
                onEditStep = { editingStep = it },
                onTriggerQuickAction = handleQuickAction,
                onTriggerSuggestion = triggerSuggestion,
                onDismissSuggestion = { sugId -> dismissedSuggestionIds = dismissedSuggestionIds + sugId },
                onOpenCustomizeQa = { showCustomizeQa = true },
                onOpenContextualActions = { showContextualActions = true },
                onOpenExport = { showExportDialog = true },
                onOpenMidi = {
                    viewModel.refreshMidiDevices()
                    showMidiDialog = true
                },
                onOpenWiki = { showInteractiveWiki = true },
                onShowPhaseNotice = { title, message, isAi -> phaseNotice = Triple(title, message, isAi) },
                selectedSynthChannelId = selectedSynthChannelId,
                onSelectSynthChannel = { selectedSynthChannelId = it },
                onEditChannel = { editingChannelId = it.id },
                onAddChannel = { showAddChannelDialog = true },
                recoveryNotice = recoveryNotice,
                onDismissRecoveryNotice = viewModel::dismissRecoveryNotice
            )
        }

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
            onNavigateTab = { tabId -> activeTab = PulseTab.fromId(tabId) },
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

        SmartFloatingTriggerButton(
            hasPendingProposal = pendingProposal != null,
            hasAudioAlert = telemetry.underrunCount > 0,
            menuOpen = showSmartMenu,
            onClick = { showSmartMenu = !showSmartMenu },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 14.dp, bottom = 12.dp)
        )

        MfthSplashOverlay(visible = showSplash, onDismiss = { showSplash = false })
    }

    PulseForgeDialogsHost(
        activeTab = activeTab,
        activeTheme = activeTheme,
        project = project,
        telemetry = telemetry,
        stressTest = stressTest,
        lowPowerMode = lowPowerMode,
        routingMode = routingMode,
        autoSwitchMode = autoSwitchMode,
        customSystemGuidance = customSystemGuidance,
        localHostInput = localHostInput,
        providers = providers,
        pinnedQuickIds = pinnedQuickIds,
        pinnedQuickOrder = pinnedQuickOrder,
        midiDevices = midiDevices,
        midiConnectedName = midiConnectedName,
        midiLastEvent = midiLastEvent,
        midiMappings = midiMappings,
        midiLearningTarget = midiLearningTarget,
        userPresets = userPresets,
        samplesCount = samplesList.size,
        contextualActions = contextualActionsForCurrentTab,
        mfthPrefs = mfthPrefs,
        editingStep = editingStep,
        showDiagnostic = showDiagnostic,
        showProjectDialog = showProjectDialog,
        showCustomizeQa = showCustomizeQa,
        showExportDialog = showExportDialog,
        showMidiDialog = showMidiDialog,
        showQuickHub = showQuickHub,
        showPresetLibrary = showPresetLibrary,
        showQuickHelp = showQuickHelp,
        showInteractiveWiki = showInteractiveWiki,
        showAboutMfth = showAboutMfth,
        showTutorial = showTutorial,
        showSplash = showSplash,
        showContextualActions = showContextualActions,
        phaseNotice = phaseNotice,
        viewModel = viewModel,
        aiViewModel = aiViewModel,
        onSelectTheme = onSelectTheme,
        onSelectTab = { activeTab = it },
        onTriggerQuickAction = handleQuickAction,
        onShowQuickFeedback = { msg, undoable -> quickFeedbackBanner = msg to undoable },
        onDismissStepEdit = { editingStep = null },
        onDismissDiagnostic = { showDiagnostic = false },
        onDismissProjectDialog = { showProjectDialog = false },
        onDismissCustomizeQa = { showCustomizeQa = false },
        onDismissExportDialog = { showExportDialog = false },
        onDismissMidiDialog = { showMidiDialog = false },
        onDismissQuickHub = { showQuickHub = false },
        onDismissPresetLibrary = { showPresetLibrary = false },
        onDismissQuickHelp = { showQuickHelp = false },
        onDismissInteractiveWiki = { showInteractiveWiki = false },
        onDismissAboutMfth = { showAboutMfth = false },
        onDismissTutorial = { showTutorial = false },
        onDismissContextualActions = { showContextualActions = false },
        onDismissPhaseNotice = { phaseNotice = null },
        onOpenDiagnostic = { showDiagnostic = true },
        onOpenExport = { showExportDialog = true },
        onOpenMidi = {
            viewModel.refreshMidiDevices()
            showMidiDialog = true
        },
        onOpenQuickHelp = { showQuickHelp = true },
        onOpenInteractiveWiki = { showInteractiveWiki = true },
        onOpenAboutMfth = { showAboutMfth = true },
        onOpenPresetLibrary = { showPresetLibrary = true },
        editingChannelId = editingChannelId,
        showAddChannelDialog = showAddChannelDialog,
        onDismissChannelEdit = { editingChannelId = null },
        onDismissAddChannel = { showAddChannelDialog = false }
    )
}
