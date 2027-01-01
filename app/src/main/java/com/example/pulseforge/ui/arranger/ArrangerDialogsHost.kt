package com.example.pulseforge.ui.arranger

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.example.pulseforge.model.ArrangerClip
import com.example.pulseforge.model.ArrangerClipKind
import com.example.pulseforge.model.ArrangerGenerator
import com.example.pulseforge.model.ArrangerSection
import com.example.pulseforge.model.ArrangerState
import com.example.pulseforge.model.ArrangerTrack
import com.example.pulseforge.model.PulseForgeProject
import com.example.pulseforge.model.SampleItem
import com.example.pulseforge.model.TrackRole
import com.example.pulseforge.sequencer.ArrangerSessionCoordinator
import java.util.UUID

/**
 * Central dialog host for Arranger Lot 3 & Lot 4 dialogs so ArrangerScreen stays concise.
 */
@Composable
internal fun ArrangerDialogsHost(
    project: PulseForgeProject,
    arr: ArrangerState,
    samples: List<SampleItem>,
    playheadBar: Int,
    coordinator: ArrangerSessionCoordinator?,
    editingClip: ArrangerClip?,
    onDismissClip: () -> Unit,
    editingSection: ArrangerSection?,
    onDismissSection: () -> Unit,
    showAddSectionDialog: Boolean,
    addSectionAtBar: Int,
    onDismissAddSection: () -> Unit,
    showInsertBarsDialog: Boolean,
    onDismissInsertBars: () -> Unit,
    showLibraryDialog: Boolean,
    onDismissLibrary: () -> Unit,
    showBuildSongDialog: Boolean,
    onDismissBuildSong: () -> Unit,
    showTransitionsDialog: Boolean,
    onDismissTransitions: () -> Unit,
    showAiDialog: Boolean,
    onDismissAi: () -> Unit,
    editingTrack: ArrangerTrack? = null,
    onDismissTrack: () -> Unit = {},
    showVersionsDialog: Boolean = false,
    onDismissVersions: () -> Unit = {},
    showExportDialog: Boolean = false,
    onDismissExport: () -> Unit = {},
    onSendToMasterStudio: () -> Unit = {},
    bpmAudioWarning: String?,
    onDismissBpmAudioWarning: () -> Unit,
    onOpenStudioForRole: (TrackRole, String?) -> Unit,
    onPickAudioFile: () -> Unit,
    onPickMidiFile: () -> Unit
) {
    editingClip?.let { clip ->
        ClipContextMenuDialog(
            clip = clip,
            track = arr.tracks.firstOrNull { it.id == clip.trackId },
            onDismiss = onDismissClip,
            onOpenStudio = {
                val trk = arr.tracks.firstOrNull { it.id == clip.trackId }
                if (trk != null) onOpenStudioForRole(trk.role, trk.channelId)
            },
            onUnlink = { coordinator?.unlinkClip(clip.id) },
            onDuplicate = { coordinator?.duplicateClip(clip.id) },
            onSplit = { splitBar -> coordinator?.splitClip(clip.id, splitBar) },
            onResize = { newLen -> coordinator?.resizeClip(clip.id, newLen) },
            onMove = { targetBar -> coordinator?.moveClip(clip.id, targetBar) },
            onDelete = { coordinator?.removeClip(clip.id) }
        )
    }

    editingSection?.let { sec ->
        SectionEditorDialog(
            section = sec,
            defaultStartBar = sec.startBar,
            onDismiss = onDismissSection,
            onSaveSection = { name, kind, _, _ -> coordinator?.renameSection(sec.id, name, kind) },
            onDuplicate = { coordinator?.duplicateSection(sec.id) },
            onDouble = { coordinator?.doubleSection(sec.id) },
            onResizeTo = { bars -> coordinator?.resizeSection(sec.id, bars) },
            onDelete = { delClips -> coordinator?.deleteSection(sec.id, delClips) }
        )
    }

    if (showAddSectionDialog) {
        SectionEditorDialog(
            section = null,
            defaultStartBar = addSectionAtBar,
            onDismiss = onDismissAddSection,
            onSaveSection = { name, kind, start, len -> coordinator?.addSection(name, kind, start, len) }
        )
    }

    if (showInsertBarsDialog) {
        InsertBarsDialog(
            currentPlayheadBar = playheadBar,
            onDismiss = onDismissInsertBars,
            onInsert = { atBar, barsCount -> coordinator?.insertBars(atBar, barsCount) }
        )
    }

    if (showLibraryDialog) {
        ProjectLibraryDialog(
            patterns = project.patterns,
            samples = samples,
            tracks = arr.tracks,
            currentBar = playheadBar,
            onDismiss = onDismissLibrary,
            onAddPatternClip = { pat, trkId, atBar ->
                val clip = ArrangerClip(
                    id = "c_pat_${UUID.randomUUID().toString().take(8)}",
                    trackId = trkId,
                    kind = ArrangerClipKind.PATTERN,
                    name = pat.name,
                    startBar = atBar,
                    lengthBars = pat.barsCount(),
                    patternId = pat.id,
                    colorHex = arr.tracks.firstOrNull { it.id == trkId }?.colorHex
                )
                coordinator?.addClip(clip)
            },
            onAddSampleClip = { smp, trkId, atBar ->
                val ticksPerBar = ArrangerState.ticksPerBar(project.timeSignature)
                val secPerBar = (ticksPerBar.toDouble() * 60.0) / (project.bpm.toDouble() * PulseForgeProject.TICKS_PER_QUARTER.toDouble())
                val durSec = smp.durationMs / 1000.0
                val clipBars = kotlin.math.ceil(durSec / secPerBar).toInt().coerceIn(1, 64)
                val clip = ArrangerClip(
                    id = "c_smp_${UUID.randomUUID().toString().take(8)}",
                    trackId = trkId,
                    kind = ArrangerClipKind.AUDIO,
                    name = smp.name,
                    startBar = atBar,
                    lengthBars = clipBars,
                    sampleId = smp.id,
                    audioFileName = smp.fileName,
                    audioSourceBpm = project.bpm,
                    colorHex = arr.tracks.firstOrNull { it.id == trkId }?.colorHex
                )
                coordinator?.addClip(clip)
            },
            onPickAudioFile = onPickAudioFile,
            onPickMidiFile = onPickMidiFile
        )
    }

    if (showBuildSongDialog) {
        BuildSongDialog(
            project = project,
            onDismiss = onDismissBuildSong,
            onApplyPreview = { preview -> coordinator?.applyArrangementPreview(preview) }
        )
    }

    if (showTransitionsDialog) {
        val suggestions = remember(project) { ArrangerGenerator.suggestTransitions(project) }
        TransitionsDialog(
            suggestions = suggestions,
            onDismiss = onDismissTransitions,
            onApplyTransition = { tr -> coordinator?.applyTransition(tr) }
        )
    }

    if (showAiDialog) {
        ArrangerAiCommandDialog(
            project = project,
            onDismiss = onDismissAi,
            onExecutePlan = { plan -> coordinator?.executeAiPlan(plan) }
        )
    }

    editingTrack?.let { trk ->
        val freshTrack = arr.tracks.firstOrNull { it.id == trk.id } ?: trk
        val linkedMixer = freshTrack.channelId?.let { chId ->
            project.mixer.firstOrNull { it.channelId == chId }
        }
        ArrangerTrackMixDialog(
            track = freshTrack,
            sections = arr.sections,
            linkedMixerChannel = linkedMixer,
            onDismiss = onDismissTrack,
            onUpdateTrackMix = { vol, pan, muted, solo, recUndo ->
                coordinator?.updateTrackMix(freshTrack.id, vol, pan, muted, solo, recUndo)
            },
            onResetTrackMix = { coordinator?.resetTrackMix(freshTrack.id) },
            onUpdateChannelFx = { chId, delay, reverb, fOn, cutoff, recUndo ->
                coordinator?.updateTrackChannelFx(chId, delay, reverb, fOn, cutoff, recUndo)
            },
            onToggleSectionMute = { secId, muted ->
                coordinator?.muteTrackInSection(freshTrack.id, secId, muted)
            },
            onOpenStudio = onOpenStudioForRole
        )
    }

    if (showVersionsDialog) {
        ArrangerVersionsDialog(
            arr = arr,
            onDismiss = onDismissVersions,
            onSaveVersion = { label -> coordinator?.saveVersion(label) },
            onSwitchVersion = { verId -> coordinator?.switchVersion(verId) },
            onDeleteVersion = { verId -> coordinator?.deleteVersion(verId) }
        )
    }

    if (showExportDialog) {
        ArrangerExportDialog(
            project = project,
            sampleCache = coordinator?.currentSampleCache().orEmpty(),
            onDismiss = onDismissExport,
            onSendToMasterStudio = onSendToMasterStudio
        )
    }

    if (!bpmAudioWarning.isNullOrBlank()) {
        BpmAudioNoticeDialog(warningMessage = bpmAudioWarning, onDismiss = onDismissBpmAudioWarning)
    }
}
