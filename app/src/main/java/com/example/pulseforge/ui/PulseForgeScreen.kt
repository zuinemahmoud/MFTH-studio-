package com.example.pulseforge.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.pulseforge.ai.AiAndProvidersViewModel
import com.example.pulseforge.ai.QuickActionDef
import com.example.pulseforge.ai.QuickActionKind
import com.example.pulseforge.commands.AddNotesBatchCommand
import com.example.pulseforge.commands.CompositeCommand
import com.example.pulseforge.commands.SetChannelMutedExplicitCommand
import com.example.pulseforge.files.SamplesViewModel
import com.example.pulseforge.mastering.MasteringViewModel
import com.example.pulseforge.model.ChannelData
import com.example.pulseforge.model.NoteEvent
import com.example.pulseforge.model.PulseForgeProject
import com.example.pulseforge.model.StepData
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
    modifier: Modifier = Modifier
) {
    val palette = LocalStudioPalette.current
    val project by viewModel.project.collectAsStateWithLifecycle()
    val telemetry by viewModel.telemetry.collectAsStateWithLifecycle()
    val canUndo by viewModel.canUndo.collectAsStateWithLifecycle()
    val canRedo by viewModel.canRedo.collectAsStateWithLifecycle()
    val recordingAutomation by viewModel.recordingAutomation.collectAsStateWithLifecycle()
    val midiDevices by viewModel.midiDevices.collectAsStateWithLifecycle()
    val midiConnectedName by viewModel.midiConnectedName.collectAsStateWithLifecycle()
    val midiLastEvent by viewModel.midiLastEvent.collectAsStateWithLifecycle()

    val catalog by aiViewModel.catalog.collectAsStateWithLifecycle()
    val providers by aiViewModel.providers.collectAsStateWithLifecycle()
    val messages by aiViewModel.messages.collectAsStateWithLifecycle()
    val pendingProposal by aiViewModel.pendingProposal.collectAsStateWithLifecycle()
    val aiBusy by aiViewModel.isBusy.collectAsStateWithLifecycle()
    val progressText by aiViewModel.progressText.collectAsStateWithLifecycle()
    val budget by aiViewModel.budget.collectAsStateWithLifecycle()
    val includeMeters by aiViewModel.includeMeters.collectAsStateWithLifecycle()
    val pinnedQuickIds by aiViewModel.pinnedQuickActionIds.collectAsStateWithLifecycle()
    val statusBanner by aiViewModel.statusBanner.collectAsStateWithLifecycle()
    val lastUserPrompt by aiViewModel.lastUserPrompt.collectAsStateWithLifecycle()

    var activeTab by remember { mutableStateOf(PulseTab.RACK) }
    var editingStep by remember { mutableStateOf<StepEditTarget?>(null) }
    var showDiagnostic by remember { mutableStateOf(false) }
    var showProjectDialog by remember { mutableStateOf(false) }
    var showCustomizeQa by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }
    var showMidiDialog by remember { mutableStateOf(false) }
    var showQuickHub by remember { mutableStateOf(false) }
    var showQuickHelp by remember { mutableStateOf(false) }
    var phaseNotice by remember { mutableStateOf<Triple<String, String, Boolean>?>(null) }

    BackHandler(enabled = activeTab != PulseTab.RACK) {
        activeTab = PulseTab.RACK
    }

    val handleQuickAction: (QuickActionDef) -> Unit = { action ->
        if (action.kind == QuickActionKind.LOCAL) {
            action.buildLocalCommand?.invoke(project)?.let { cmd ->
                viewModel.execute(cmd, recordUndo = true)
            }
        } else {
            activeTab = PulseTab.AI
            aiViewModel.sendPrompt(action.aiPrompt, project, telemetry)
        }
    }

    Box(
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
                onOpenQuickAccess = { showQuickHub = true }
            )

            // Workspace Tabs: Rack | Mixeur | Samples | Auto | Live | Partition | Mastering | IA | Fournisseurs
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.console)
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 10.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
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
            }

            when (activeTab) {
                PulseTab.RACK -> {
                    QuickActionsStrip(
                        pinnedIds = pinnedQuickIds,
                        onTriggerQuickAction = handleQuickAction,
                        onOpenCustomize = { showCustomizeQa = true }
                    )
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
                        canRegenerate = lastUserPrompt != null,
                        onRegenerateLast = { aiViewModel.regenerateLastPrompt(project, telemetry) },
                        onClearChat = aiViewModel::clearChat,
                        onOpenHelp = { showQuickHelp = true },
                        modifier = Modifier.weight(1f)
                    )
                }

                PulseTab.PROVIDERS -> {
                    ProvidersScreen(
                        providers = providers,
                        catalog = catalog,
                        statusBanner = statusBanner,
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
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Persistent floating AI button jumps straight to AI workspace
        if (activeTab == PulseTab.RACK) {
            FloatingActionButton(
                onClick = { activeTab = PulseTab.AI },
                containerColor = palette.background,
                contentColor = palette.primary,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 16.dp, bottom = 14.dp)
                    .size(56.dp)
                    .border(
                        width = 1.5.dp,
                        brush = Brush.linearGradient(listOf(palette.primary, palette.secondary)),
                        shape = RoundedCornerShape(16.dp)
                    )
                    .testTag("ai_fab_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.AutoAwesome,
                    contentDescription = stringResource(R.string.ai_assistant_fab),
                    tint = palette.primary
                )
            }
        }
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
            onToggleTestTone = viewModel::toggleTestTone,
            onSelectStableMode = viewModel::setStableBufferMode,
            onResetUnderruns = viewModel::resetUnderruns,
            onPanicAudio = viewModel::panicAudio,
            onDismiss = { showDiagnostic = false }
        )
    }

    if (showProjectDialog) {
        ProjectDialog(
            currentName = project.name,
            jsonPreview = viewModel.encodeProjectJson(),
            onDismiss = { showProjectDialog = false },
            onRename = viewModel::renameProject,
            onResetDefault = viewModel::resetToDefaultProject,
            onSaveNow = viewModel::saveNow
        )
    }

    if (showCustomizeQa) {
        CustomizeQuickActionsDialog(
            pinnedIds = pinnedQuickIds,
            onToggleId = aiViewModel::togglePinnedQuickAction,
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
            onDismiss = { showMidiDialog = false }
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
            onPanicAudio = viewModel::panicAudio,
            onDismiss = { showQuickHub = false }
        )
    }

    if (showQuickHelp) {
        QuickHelpDialog(
            onDismiss = { showQuickHelp = false },
            onOpenAi = { activeTab = PulseTab.AI }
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
