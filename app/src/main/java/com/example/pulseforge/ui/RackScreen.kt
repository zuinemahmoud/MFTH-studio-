package com.example.pulseforge.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.pulseforge.model.ChannelData
import com.example.pulseforge.model.PulseForgeProject
import com.example.pulseforge.model.StepData
import com.example.pulseforge.ui.rack.ChannelRackRow
import com.example.pulseforge.ui.rack.RackToolbar
import com.example.pulseforge.ui.rack.STEP_CELL_GAP
import com.example.pulseforge.ui.rack.STEP_CELL_HEIGHT
import com.example.pulseforge.ui.rack.STEP_CELL_WIDTH
import com.example.pulseforge.ui.rack.StepRulerCanvas
import com.example.pulseforge.ui.song.SongArrangementBar
import com.example.ui.theme.LocalStudioPalette

@Composable
fun RackScreen(
    project: PulseForgeProject,
    currentStep: Int,
    isPlaying: Boolean,
    onToggleStep: (channelId: String, stepIndex: Int) -> Unit,
    onLongPressStep: (channel: ChannelData, stepIndex: Int, stepData: StepData) -> Unit,
    onAuditionChannel: (ChannelData) -> Unit,
    onToggleMute: (String) -> Unit,
    onToggleSolo: (String) -> Unit,
    onVolumeChange: (String, Float) -> Unit,
    onBeginSliderEdit: () -> Unit,
    onSwingChange: (Float) -> Unit,
    onMasterVolumeChange: (Float) -> Unit,
    onStepCountChange: (Int) -> Unit,
    onClearPattern: () -> Unit,
    activeSongSectionIndex: Int = 0,
    onSelectPattern: (String) -> Unit = {},
    onDuplicatePattern: () -> Unit = {},
    onRenamePattern: (String, String) -> Unit = { _, _ -> },
    onDeletePattern: (String) -> Unit = {},
    onAddPatternToSong: (String) -> Unit = {},
    onRemoveSongSection: (Int) -> Unit = {},
    onMoveSongSection: (Int, Int) -> Unit = { _, _ -> },
    onClearSongArrangement: () -> Unit = {},
    onTogglePlaybackScope: () -> Unit = {},
    currentStepProvider: () -> Int = { currentStep },
    isPlayingProvider: () -> Boolean = { isPlaying },
    onOpenContextualActions: () -> Unit = {},
    onEditChannel: (ChannelData) -> Unit = {},
    onAddChannel: () -> Unit = {},
    onOpenSynth: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val palette = LocalStudioPalette.current
    val pattern = project.activePattern
    val stepCount = pattern.stepCount
    val stepScrollState = rememberScrollState()
    val anySolo = remember(project.channels) { project.channels.any { it.solo } }

    val density = LocalDensity.current
    val totalMatrixWidth = remember(stepCount) {
        (STEP_CELL_WIDTH + STEP_CELL_GAP) * stepCount
    }
    val cellWidthPx = remember(density) { with(density) { STEP_CELL_WIDTH.toPx() } }
    val cellGapPx = remember(density) { with(density) { STEP_CELL_GAP.toPx() } }
    val pitchPx = cellWidthPx + cellGapPx

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isPortrait = maxWidth < 600.dp
        val isShortLandscape = maxHeight < 320.dp
        val stripWidth = if (isPortrait) 152.dp else 254.dp
        val cellHeight = if (isShortLandscape) 44.dp else STEP_CELL_HEIGHT

        Column(modifier = Modifier.fillMaxSize()) {
            SongArrangementBar(
                project = project,
                activeSongSectionIndex = activeSongSectionIndex,
                onSelectPattern = onSelectPattern,
                onDuplicatePattern = onDuplicatePattern,
                onRenamePattern = onRenamePattern,
                onDeletePattern = onDeletePattern,
                onSetBarCount = onStepCountChange,
                onAddPatternToSong = onAddPatternToSong,
                onRemoveSongSection = onRemoveSongSection,
                onMoveSongSection = onMoveSongSection,
                onClearSongArrangement = onClearSongArrangement,
                onTogglePlaybackScope = onTogglePlaybackScope
            )

            RackToolbar(
                stepCount = stepCount,
                swing = project.swing,
                masterVolume = project.masterVolume,
                barCount = pattern.barsCount(),
                activeBar = (currentStepProvider() / 16) + 1,
                stepScrollState = stepScrollState,
                onStepCountChange = onStepCountChange,
                onBeginSliderEdit = onBeginSliderEdit,
                onSwingChange = onSwingChange,
                onMasterVolumeChange = onMasterVolumeChange,
                onClearPattern = onClearPattern,
                onOpenContextualActions = onOpenContextualActions,
                onAddChannel = onAddChannel,
                onOpenSynth = onOpenSynth
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.console.copy(alpha = 0.85f))
                    .border(width = 1.dp, color = palette.borderSubtle)
                    .padding(start = 8.dp, end = 8.dp, top = 3.dp, bottom = 3.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .width(stripWidth)
                        .padding(end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (isPortrait) "CANAL" else "CANAL · 60 FPS",
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = palette.primary,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.7.sp
                        )
                    )
                    Text(
                        text = "$stepCount PAS",
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = palette.textMuted
                        )
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(stepScrollState)
                ) {
                    StepRulerCanvas(
                        stepCount = stepCount,
                        cellWidthPx = cellWidthPx,
                        pitchPx = pitchPx,
                        currentStepProvider = currentStepProvider,
                        isPlayingProvider = isPlayingProvider,
                        modifier = Modifier
                            .width(totalMatrixWidth)
                            .height(22.dp)
                    )
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(start = 8.dp, end = 8.dp, top = 6.dp, bottom = 84.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(project.channels, key = { it.id }) { channel ->
                    val steps = pattern.channelSteps[channel.id].orEmpty()
                    val effectiveMuted = channel.muted || (anySolo && !channel.solo)
                    ChannelRackRow(
                        channel = channel,
                        stepCount = stepCount,
                        steps = steps,
                        effectiveMuted = effectiveMuted,
                        totalMatrixWidth = totalMatrixWidth,
                        cellWidthPx = cellWidthPx,
                        pitchPx = pitchPx,
                        stripWidth = stripWidth,
                        cellHeight = cellHeight,
                        showInlineVolume = !isPortrait,
                        scrollState = stepScrollState,
                        currentStepProvider = currentStepProvider,
                        isPlayingProvider = isPlayingProvider,
                        onAudition = { onAuditionChannel(channel) },
                        onToggleMute = { onToggleMute(channel.id) },
                        onToggleSolo = { onToggleSolo(channel.id) },
                        onBeginSliderEdit = onBeginSliderEdit,
                        onVolumeChange = { onVolumeChange(channel.id, it) },
                        onToggleStep = { idx -> onToggleStep(channel.id, idx) },
                        onLongPressStep = { idx, stepData -> onLongPressStep(channel, idx, stepData) },
                        onEditChannel = { onEditChannel(channel) }
                    )
                }
            }
        }
    }
}
