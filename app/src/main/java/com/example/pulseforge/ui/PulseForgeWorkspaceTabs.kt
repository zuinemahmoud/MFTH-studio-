package com.example.pulseforge.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.pulseforge.ai.AiAndProvidersViewModel
import com.example.pulseforge.ai.AiChatMessage
import com.example.pulseforge.ai.ContextualAiSuggestion
import com.example.pulseforge.ai.FallbackBudget
import com.example.pulseforge.ai.ParsedAiProposal
import com.example.pulseforge.ai.QuickActionDef
import com.example.pulseforge.audio.AudioTelemetrySnapshot
import com.example.pulseforge.commands.AddNotesBatchCommand
import com.example.pulseforge.commands.CompositeCommand
import com.example.pulseforge.commands.SetChannelMutedExplicitCommand
import com.example.pulseforge.files.SamplesViewModel
import com.example.pulseforge.mastering.MasteringViewModel
import com.example.pulseforge.model.ChannelData
import com.example.pulseforge.model.NoteEvent
import com.example.pulseforge.model.PulseForgeProject
import com.example.pulseforge.providers.AiRoutingMode
import com.example.pulseforge.providers.LocalServerProbeResult
import com.example.pulseforge.providers.ProviderConfig
import com.example.pulseforge.providers.ProvidersCatalog
import com.example.pulseforge.sequencer.SequencerViewModel
import com.example.pulseforge.model.TrackRole
import com.example.pulseforge.ui.ai.AiAssistantScreen
import com.example.pulseforge.ui.ai.ProvidersScreen
import com.example.pulseforge.ui.ai.QuickActionsStrip
import com.example.pulseforge.ui.arranger.ArrangerScreen
import com.example.pulseforge.ui.automation.AutomationScreen
import com.example.pulseforge.ui.live.LiveScreen
import com.example.pulseforge.ui.mastering.MasteringScreen
import com.example.pulseforge.ui.mixer.MixerScreen
import com.example.pulseforge.ui.samples.SamplesScreen
import com.example.pulseforge.ui.score.ScoreScreen
import com.example.pulseforge.ui.synth.SynthStudioScreen
import com.example.ui.theme.LocalStudioPalette

@Composable
internal fun WorkspaceTabStrip(
    activeTab: PulseTab,
    isCompactHeight: Boolean,
    compactWorkspace: Boolean,
    hasPendingProposal: Boolean,
    onSelectTab: (PulseTab) -> Unit,
    onOpenExport: () -> Unit,
    onOpenContextualActions: () -> Unit,
    onToggleCompactWorkspace: () -> Unit
) {
    val palette = LocalStudioPalette.current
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
            val showDot = tab == PulseTab.AI && hasPendingProposal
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
                    .clickable { onSelectTab(tab) }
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
                .clickable(onClick = onOpenExport)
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
                .clickable(onClick = onOpenContextualActions)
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
                .clickable(onClick = onToggleCompactWorkspace)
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
}

@Composable
internal fun ColumnScope.PulseWorkspaceTabsBody(
    activeTab: PulseTab,
    compactWorkspace: Boolean,
    project: PulseForgeProject,
    telemetry: AudioTelemetrySnapshot,
    canUndo: Boolean,
    canRedo: Boolean,
    recordingAutomation: Boolean,
    activeSongSectionIndex: Int,
    midiConnectedName: String?,
    pinnedQuickIds: Set<String>,
    pinnedQuickOrder: List<String>,
    messages: List<AiChatMessage>,
    pendingProposal: ParsedAiProposal?,
    aiBusy: Boolean,
    progressText: String,
    budget: FallbackBudget,
    includeMeters: Boolean,
    providers: List<ProviderConfig>,
    catalog: ProvidersCatalog,
    statusBanner: String?,
    lastUserPrompt: String?,
    routingMode: AiRoutingMode,
    autoSwitchMode: Boolean,
    customSystemGuidance: String,
    localHostInput: String,
    localPortInput: String,
    localProbes: List<LocalServerProbeResult>,
    localScanBusy: Boolean,
    healthCheckingId: String?,
    streamingPreviewText: String,
    smartSuggestions: List<ContextualAiSuggestion>,
    viewModel: SequencerViewModel,
    aiViewModel: AiAndProvidersViewModel,
    samplesViewModel: SamplesViewModel,
    masteringViewModel: MasteringViewModel,
    onSelectTab: (PulseTab) -> Unit,
    onEditStep: (StepEditTarget) -> Unit,
    onTriggerQuickAction: (QuickActionDef) -> Unit,
    onTriggerSuggestion: (ContextualAiSuggestion) -> Unit,
    onDismissSuggestion: (String) -> Unit,
    onOpenCustomizeQa: () -> Unit,
    onOpenContextualActions: () -> Unit,
    onOpenExport: () -> Unit,
    onOpenMidi: () -> Unit,
    onOpenWiki: () -> Unit,
    onShowPhaseNotice: (String, String, Boolean) -> Unit,
    selectedSynthChannelId: String? = null,
    onSelectSynthChannel: (String) -> Unit = {},
    onEditChannel: (ChannelData) -> Unit = {},
    onAddChannel: () -> Unit = {},
    recoveryNotice: String? = null,
    onDismissRecoveryNotice: () -> Unit = {}
) {
    when (activeTab) {
        PulseTab.RACK -> {
            if (!compactWorkspace) {
                QuickActionsStrip(
                    pinnedIds = pinnedQuickIds,
                    pinnedOrder = pinnedQuickOrder,
                    onTriggerQuickAction = onTriggerQuickAction,
                    onOpenCustomize = onOpenCustomizeQa
                )
            }
            RackScreen(
                project = project,
                currentStep = telemetry.currentStep,
                isPlaying = telemetry.isPlaying,
                onToggleStep = viewModel::toggleStep,
                onLongPressStep = { ch, idx, st -> onEditStep(StepEditTarget(ch, idx, st)) },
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
                onOpenContextualActions = onOpenContextualActions,
                onEditChannel = onEditChannel,
                onAddChannel = onAddChannel,
                onOpenSynth = { onSelectTab(PulseTab.SYNTH) },
                modifier = Modifier.weight(1f)
            )
        }

        PulseTab.ARRANGER -> {
            val samplesList by samplesViewModel.samples.collectAsStateWithLifecycle()
            val bpmWarning by viewModel.bpmAudioWarning.collectAsStateWithLifecycle()
            ArrangerScreen(
                project = project, telemetry = telemetry, recoveryNotice = recoveryNotice,
                onDismissRecoveryNotice = onDismissRecoveryNotice, onToggleArrangerScope = viewModel::setArrangerScope,
                onTogglePlayPause = viewModel::togglePlayPause, onStop = viewModel::stopPlayback,
                onToggleMetronome = viewModel::toggleMetronome, onSeekToBar = viewModel::seekArrangerToBar,
                onSetLoop = viewModel::setArrangerLoop,
                onOpenStudioForRole = { role, channelId ->
                    if (channelId != null) onSelectSynthChannel(channelId)
                    onSelectTab(when (role) {
                        TrackRole.DRUM -> PulseTab.RACK; TrackRole.BASS -> PulseTab.SCORE
                        TrackRole.SYNTH -> PulseTab.SYNTH; TrackRole.FX -> PulseTab.MIXER
                        TrackRole.VOCAL, TrackRole.AUDIO -> PulseTab.SAMPLES
                    })
                },
                coordinator = viewModel.arrangerCoordinator,
                samples = samplesList,
                bpmAudioWarning = bpmWarning,
                onDismissBpmAudioWarning = viewModel::dismissBpmAudioWarning,
                onSendToMasterStudio = {
                    masteringViewModel.analyzeArrangerSong(project, viewModel.arrangerCoordinator.currentSampleCache())
                    onSelectTab(PulseTab.MASTERING)
                },
                modifier = Modifier.weight(1f)
            )
        }

        PulseTab.SYNTH -> SynthStudioScreen(
            channels = project.channels,
            selectedChannelId = selectedSynthChannelId,
            onSelectChannel = onSelectSynthChannel,
            onAddChannelClick = onAddChannel,
            onDeleteChannel = viewModel::deleteChannel,
            onUpdateSynth = { id, sp -> viewModel.updateChannelInstrument(id, synthParams = sp) },
            onUpdateDrumType = { id, dt -> viewModel.updateChannelInstrument(id, drumType = dt, recordUndo = true) },
            onUpdatePitch = { id, p -> viewModel.updateChannelInstrument(id, pitchSemitones = p) },
            onUpdateDecay = { id, d -> viewModel.updateChannelInstrument(id, decayScale = d) },
            onUpdateVolume = { id, v -> viewModel.setChannelVolume(id, v) },
            onUpdatePan = { id, p -> viewModel.setChannelPan(id, p) },
            onResetDrumTuning = { id -> viewModel.updateChannelInstrument(id, pitchSemitones = 0f, decayScale = 1f, recordUndo = true) },
            onBeginEdit = viewModel::beginSliderEdit,
            onAuditionChannel = { viewModel.auditionChannel(it) },
            onAuditionNote = { chId, midi -> viewModel.auditionNote(midi, chId) },
            modifier = Modifier.weight(1f)
        )

        PulseTab.MIXER -> MixerScreen(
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
            onOpenContextualActions = onOpenContextualActions,
            onApplyMixerPreset = viewModel::applyMixerPreset,
            modifier = Modifier.weight(1f)
        )

        PulseTab.SAMPLES -> SamplesScreen(
            samplesViewModel = samplesViewModel,
            project = project,
            onSendSliceToRack = { slices, sampleName ->
                val notes = slices.mapIndexed { idx, _ ->
                    NoteEvent((36 + idx).coerceIn(0, 127), (idx * PulseForgeProject.TICKS_PER_STEP).toLong(), PulseForgeProject.TICKS_PER_STEP.toLong(), 108)
                }
                val chId = "slice_${sampleName.lowercase().replace(Regex("[^a-z0-9]"), "").take(8).ifBlank { "pad" }}"
                viewModel.execute(AddNotesBatchCommand(project.activePattern.id, chId, notes, replaceExisting = true, description = "Importer tranches de $sampleName"), recordUndo = true)
                onShowPhaseNotice("Tranches envoyées", "${slices.size} tranches de « $sampleName » ajoutées (canal $chId).", false)
            },
            modifier = Modifier.weight(1f)
        )

        PulseTab.AUTO -> AutomationScreen(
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

        PulseTab.LIVE -> LiveScreen(
            project = project,
            telemetry = telemetry,
            midiConnectedName = midiConnectedName,
            onAuditionChannel = { viewModel.auditionChannel(it) },
            onToggleMute = viewModel::toggleChannelMute,
            onApplySceneMutes = { activeChannelIds ->
                val commands = project.channels.map { ch ->
                    SetChannelMutedExplicitCommand(channelId = ch.id, muted = ch.id !in activeChannelIds)
                }
                viewModel.execute(CompositeCommand(commands, description = "Changer de scène Live"), recordUndo = true)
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
                onShowPhaseNotice(
                    "Variation IA lancée",
                    "L'IA prépare la variation en arrière-plan sans interrompre la lecture audio. Ouvrez l'onglet IA pour l'appliquer.",
                    true
                )
            },
            onOpenMidiDialog = onOpenMidi,
            onEnableStableBuffer = { viewModel.setStableBufferMode(true) },
            modifier = Modifier.weight(1f)
        )

        PulseTab.SCORE -> ScoreScreen(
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
            onOpenExport = onOpenExport,
            currentTickProvider = { telemetry.currentTick },
            onOpenContextualActions = onOpenContextualActions,
            canUndo = canUndo,
            canRedo = canRedo,
            onUndo = viewModel::undo,
            onRedo = viewModel::redo,
            onApplyBpm = { viewModel.setBpm(it) },
            onAuditionNote = { midi, chId -> viewModel.auditionNote(midi, chId) },
            onEditSynthChannel = { chId ->
                val target = project.channels.firstOrNull { it.id == chId }
                if (target != null) {
                    onEditChannel(target)
                } else {
                    onSelectSynthChannel(chId)
                    onSelectTab(PulseTab.SYNTH)
                }
            },
            modifier = Modifier.weight(1f)
        )

        PulseTab.MASTERING -> MasteringScreen(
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
                onShowPhaseNotice(
                    "Correction appliquée au Mixeur",
                    "Piste « ${mr.channelName} » ajustée (annulable via Undo dans le DAW). Relancez l'analyse Mastering pour vérifier l'impact.",
                    false
                )
            },
            onOpenMixer = { onSelectTab(PulseTab.MIXER) },
            modifier = Modifier.weight(1f)
        )

        PulseTab.AI -> AiAssistantScreen(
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
                aiViewModel.consumeProposal()?.let { proposal ->
                    viewModel.execute(proposal.toCompositeCommand(), recordUndo = true)
                }
            },
            onRejectProposal = aiViewModel::dismissProposal,
            onSelectBudget = aiViewModel::setBudget,
            onToggleMeters = aiViewModel::setIncludeMeters,
            onOpenProviders = { onSelectTab(PulseTab.PROVIDERS) },
            onTriggerQuickAction = onTriggerQuickAction,
            onRunChainPreset = { preset -> aiViewModel.runChainPreset(preset, project) },
            canRegenerate = lastUserPrompt != null,
            onRegenerateLast = { aiViewModel.regenerateLastPrompt(project, telemetry) },
            onClearChat = aiViewModel::clearChat,
            onOpenHelp = onOpenWiki,
            routingMode = routingMode,
            streamingPreviewText = streamingPreviewText,
            customSystemGuidance = customSystemGuidance,
            onSelectRoutingMode = aiViewModel::setRoutingMode,
            onApplySystemPromptPreset = aiViewModel::applySystemPromptPreset,
            onSaveSystemGuidance = aiViewModel::setCustomSystemGuidance,
            contextualSuggestions = smartSuggestions,
            onTriggerSuggestion = onTriggerSuggestion,
            onDismissSuggestion = onDismissSuggestion,
            providersList = providers,
            onQuickSelectModel = aiViewModel::quickSelectModel,
            modifier = Modifier.weight(1f)
        )

        PulseTab.PROVIDERS -> ProvidersScreen(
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
