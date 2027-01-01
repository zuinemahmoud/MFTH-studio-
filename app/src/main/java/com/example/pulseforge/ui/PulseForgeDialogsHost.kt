package com.example.pulseforge.ui

import android.content.SharedPreferences
import androidx.compose.runtime.Composable
import com.example.pulseforge.ai.AiAndProvidersViewModel
import com.example.pulseforge.ai.QuickActionDef
import com.example.pulseforge.audio.AudioTelemetrySnapshot
import com.example.pulseforge.audio.MidiCcMapping
import com.example.pulseforge.audio.MidiDeviceSummary
import com.example.pulseforge.audio.MidiTarget
import com.example.pulseforge.files.CustomStudioPreset
import com.example.pulseforge.files.PortableProfileManager
import com.example.pulseforge.model.PulseForgeProject
import com.example.pulseforge.providers.AiRoutingMode
import com.example.pulseforge.providers.ProviderConfig
import com.example.pulseforge.sequencer.SequencerViewModel
import com.example.pulseforge.sequencer.StressTestState
import com.example.pulseforge.ui.ai.CustomizeQuickActionsDialog
import com.example.pulseforge.ui.export.ExportDialog
import com.example.pulseforge.ui.export.MidiControllerDialog
import com.example.pulseforge.ui.synth.AddChannelDialog
import com.example.pulseforge.ui.synth.ChannelInstrumentSheetDialog
import com.example.ui.theme.StudioThemePreset

@Composable
internal fun PulseForgeDialogsHost(
    activeTab: PulseTab,
    activeTheme: StudioThemePreset,
    project: PulseForgeProject,
    telemetry: AudioTelemetrySnapshot,
    stressTest: StressTestState,
    lowPowerMode: Boolean,
    routingMode: AiRoutingMode,
    autoSwitchMode: Boolean,
    customSystemGuidance: String,
    localHostInput: String,
    providers: List<ProviderConfig>,
    pinnedQuickIds: Set<String>,
    pinnedQuickOrder: List<String>,
    midiDevices: List<MidiDeviceSummary>,
    midiConnectedName: String?,
    midiLastEvent: String,
    midiMappings: List<MidiCcMapping>,
    midiLearningTarget: MidiTarget?,
    userPresets: List<CustomStudioPreset>,
    samplesCount: Int = 60,
    contextualActions: List<ContextualActionItem>,
    mfthPrefs: SharedPreferences,
    editingStep: StepEditTarget?,
    showDiagnostic: Boolean,
    showProjectDialog: Boolean,
    showCustomizeQa: Boolean,
    showExportDialog: Boolean,
    showMidiDialog: Boolean,
    showQuickHub: Boolean,
    showPresetLibrary: Boolean,
    showQuickHelp: Boolean,
    showInteractiveWiki: Boolean,
    showAboutMfth: Boolean,
    showTutorial: Boolean,
    showSplash: Boolean,
    showContextualActions: Boolean,
    phaseNotice: Triple<String, String, Boolean>?,
    viewModel: SequencerViewModel,
    aiViewModel: AiAndProvidersViewModel,
    onSelectTheme: (StudioThemePreset) -> Unit,
    onSelectTab: (PulseTab) -> Unit,
    onTriggerQuickAction: (QuickActionDef) -> Unit,
    onShowQuickFeedback: (String, Boolean) -> Unit,
    onDismissStepEdit: () -> Unit,
    onDismissDiagnostic: () -> Unit,
    onDismissProjectDialog: () -> Unit,
    onDismissCustomizeQa: () -> Unit,
    onDismissExportDialog: () -> Unit,
    onDismissMidiDialog: () -> Unit,
    onDismissQuickHub: () -> Unit,
    onDismissPresetLibrary: () -> Unit,
    onDismissQuickHelp: () -> Unit,
    onDismissInteractiveWiki: () -> Unit,
    onDismissAboutMfth: () -> Unit,
    onDismissTutorial: () -> Unit,
    onDismissContextualActions: () -> Unit,
    onDismissPhaseNotice: () -> Unit,
    onOpenDiagnostic: () -> Unit,
    onOpenExport: () -> Unit,
    onOpenMidi: () -> Unit,
    onOpenQuickHelp: () -> Unit,
    onOpenInteractiveWiki: () -> Unit,
    onOpenAboutMfth: () -> Unit,
    onOpenPresetLibrary: () -> Unit,
    editingChannelId: String? = null,
    showAddChannelDialog: Boolean = false,
    onDismissChannelEdit: () -> Unit = {},
    onDismissAddChannel: () -> Unit = {}
) {
    editingStep?.let { target ->
        StepEditorDialog(
            channel = target.channel,
            stepIndex = target.stepIndex,
            initialStep = target.stepData,
            onDismiss = onDismissStepEdit,
            onAudition = { vel -> viewModel.auditionChannel(target.channel, vel) },
            onSave = { active, vel, prob ->
                viewModel.setStepDetails(target.channel.id, target.stepIndex, active, vel, prob)
            }
        )
    }

    editingChannelId?.let { chId ->
        project.channels.firstOrNull { it.id == chId }?.let { ch ->
            ChannelInstrumentSheetDialog(
                channel = ch,
                canDelete = project.channels.size > 1,
                onRename = { viewModel.updateChannelInstrument(ch.id, name = it) },
                onUpdateSynth = { viewModel.updateChannelInstrument(ch.id, synthParams = it) },
                onUpdateDrumType = { viewModel.updateChannelInstrument(ch.id, drumType = it, recordUndo = true) },
                onUpdatePitch = { viewModel.updateChannelInstrument(ch.id, pitchSemitones = it) },
                onUpdateDecay = { viewModel.updateChannelInstrument(ch.id, decayScale = it) },
                onUpdateVolume = { viewModel.setChannelVolume(ch.id, it) },
                onUpdatePan = { viewModel.setChannelPan(ch.id, it) },
                onResetDrumTuning = { viewModel.updateChannelInstrument(ch.id, pitchSemitones = 0f, decayScale = 1f, recordUndo = true) },
                onDelete = { viewModel.deleteChannel(ch.id) },
                onBeginEdit = viewModel::beginSliderEdit,
                onAuditionChannel = { viewModel.auditionChannel(ch) },
                onAuditionNote = { midi -> viewModel.auditionNote(midi, ch.id) },
                onDismiss = onDismissChannelEdit
            )
        }
    }

    if (showAddChannelDialog) {
        AddChannelDialog(
            onCreate = { name, kind, drumType, colorHex, sp ->
                viewModel.addChannel(name, kind, drumType, colorHex, sp)
                onShowQuickFeedback("Canal « $name » ajouté", true)
            },
            onDismiss = onDismissAddChannel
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
            onDismiss = onDismissDiagnostic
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
            onDismiss = onDismissProjectDialog,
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
            onDismiss = onDismissCustomizeQa
        )
    }

    if (showExportDialog) {
        ExportDialog(project = project, onDismiss = onDismissExportDialog)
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
                onDismissMidiDialog()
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
            samplesCount = samplesCount,
            onSelectTheme = onSelectTheme,
            onSetBpmPreset = { targetBpm -> viewModel.adjustBpm(targetBpm - project.bpm) },
            onTriggerQuickAction = onTriggerQuickAction,
            onRunChainPreset = { preset ->
                onSelectTab(PulseTab.AI)
                aiViewModel.runChainPreset(preset, project)
            },
            onNavigateTab = { tabId -> onSelectTab(PulseTab.fromId(tabId)) },
            onOpenExport = onOpenExport,
            onOpenMidi = onOpenMidi,
            onOpenDiagnostic = onOpenDiagnostic,
            onOpenHelp = onOpenQuickHelp,
            onOpenWiki = onOpenInteractiveWiki,
            onOpenAbout = onOpenAboutMfth,
            onOpenPresetLibrary = onOpenPresetLibrary,
            onPanicAudio = viewModel::panicAudio,
            onDismiss = onDismissQuickHub
        )
    }

    if (showPresetLibrary) {
        PresetLibraryDialog(
            presets = userPresets,
            projectName = project.name,
            currentBpm = project.bpm,
            onApplyPreset = { preset ->
                viewModel.applyCustomPreset(preset)
                onShowQuickFeedback("Preset « ${preset.name} » appliqué", true)
            },
            onSaveCurrentProject = viewModel::saveCurrentAsPreset,
            onUpdatePreset = viewModel::updateCustomPreset,
            onDuplicatePreset = viewModel::duplicateCustomPreset,
            onDeletePreset = viewModel::deleteCustomPreset,
            onToggleFavorite = viewModel::togglePresetFavorite,
            onExportBackupJson = viewModel::exportPresetsBackupJson,
            onExportSinglePresetJson = viewModel::exportSinglePresetJson,
            onImportBackupJson = viewModel::importPresetsBackupJson,
            onDismiss = onDismissPresetLibrary
        )
    }

    if (showQuickHelp) {
        QuickHelpDialog(
            onDismiss = onDismissQuickHelp,
            onOpenAi = { onSelectTab(PulseTab.AI) }
        )
    }

    if (showInteractiveWiki) {
        InteractiveWikiDialog(
            onNavigateTab = { tabId -> onSelectTab(PulseTab.fromId(tabId)) },
            onAskWikiAi = { question, offlineFallback, onDone ->
                aiViewModel.askWikiWithAi(question, offlineFallback, onDone)
            },
            onDismiss = onDismissInteractiveWiki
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
            onOpenWiki = onOpenInteractiveWiki,
            onDismiss = onDismissAboutMfth
        )
    }

    if (showTutorial && !showSplash) {
        FirstLaunchTutorialDialog(
            onOpenWiki = {
                mfthPrefs.edit().putBoolean("tutorial_seen_v1", true).apply()
                onDismissTutorial()
                onOpenInteractiveWiki()
            },
            onDismiss = {
                mfthPrefs.edit().putBoolean("tutorial_seen_v1", true).apply()
                onDismissTutorial()
            }
        )
    }

    if (showContextualActions) {
        ContextualQuickActionsDialog(
            tabTitle = activeTab.label,
            actions = contextualActions,
            onDismiss = onDismissContextualActions
        )
    }

    phaseNotice?.let { (title, message, isAi) ->
        PhaseInfoDialog(
            title = title,
            message = message,
            isAi = isAi,
            onDismiss = onDismissPhaseNotice
        )
    }
}
