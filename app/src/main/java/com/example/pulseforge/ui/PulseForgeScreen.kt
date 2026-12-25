package com.example.pulseforge.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.pulseforge.model.ChannelData
import com.example.pulseforge.model.StepData
import com.example.pulseforge.sequencer.SequencerViewModel
import com.example.ui.theme.CyberAmber
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.VoidBlack

private data class StepEditTarget(
    val channel: ChannelData,
    val stepIndex: Int,
    val stepData: StepData
)

@Composable
fun PulseForgeScreen(
    viewModel: SequencerViewModel,
    modifier: Modifier = Modifier
) {
    val project by viewModel.project.collectAsStateWithLifecycle()
    val telemetry by viewModel.telemetry.collectAsStateWithLifecycle()
    val canUndo by viewModel.canUndo.collectAsStateWithLifecycle()
    val canRedo by viewModel.canRedo.collectAsStateWithLifecycle()

    var editingStep by remember { mutableStateOf<StepEditTarget?>(null) }
    var showDiagnostic by remember { mutableStateOf(false) }
    var showProjectDialog by remember { mutableStateOf(false) }
    var phaseNotice by remember { mutableStateOf<Triple<String, String, Boolean>?>(null) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(
                        ElectricCyan.copy(alpha = 0.08f),
                        VoidBlack,
                        CyberAmber.copy(alpha = 0.05f)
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
                    phaseNotice = Triple(
                        "Enregistrement · Phase 2 / 5",
                        "L'enregistrement temps réel des patterns et de la voix/micro sera activé dans les phases suivantes (Phase 2 pour les notes MIDI et Phase 5 pour le micro et le resampling).",
                        false
                    )
                }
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

        // Persistent floating AI button (honest Phase 3 contract — no mock AI calls)
        FloatingActionButton(
            onClick = {
                phaseNotice = Triple(
                    "Assistant IA · Phase 3",
                    "Les fournisseurs OpenAI-compatibles, le catalogue de quotas gratuits, le fallback intelligent et la génération d'actions JSON arriveront en Phase 3. L'architecture unifiée CommandManager de la Phase 1 est déjà prête à les piloter.",
                    true
                )
            },
            containerColor = VoidBlack,
            contentColor = ElectricCyan,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 16.dp, bottom = 14.dp)
                .size(56.dp)
                .border(
                    width = 1.5.dp,
                    brush = Brush.linearGradient(listOf(ElectricCyan, CyberAmber)),
                    shape = RoundedCornerShape(16.dp)
                )
                .testTag("ai_fab_button")
        ) {
            Icon(
                imageVector = Icons.Filled.AutoAwesome,
                contentDescription = stringResource(R.string.ai_assistant_fab),
                tint = ElectricCyan
            )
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

    phaseNotice?.let { (title, message, isAi) ->
        PhaseInfoDialog(
            title = title,
            message = message,
            isAi = isAi,
            onDismiss = { phaseNotice = null }
        )
    }
}
