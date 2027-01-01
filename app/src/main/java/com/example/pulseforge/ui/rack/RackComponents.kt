package com.example.pulseforge.ui.rack

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Piano
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.pulseforge.model.PulseForgeProject
import com.example.ui.theme.LocalStudioPalette
import kotlin.math.roundToInt

internal val STEP_CELL_WIDTH = 48.dp
internal val STEP_CELL_GAP = 3.dp
internal val STEP_CELL_HEIGHT = 50.dp

@Composable
internal fun StepRulerCanvas(
    stepCount: Int,
    cellWidthPx: Float,
    pitchPx: Float,
    currentStepProvider: () -> Int,
    isPlayingProvider: () -> Boolean,
    modifier: Modifier = Modifier
) {
    val palette = LocalStudioPalette.current
    val textMeasurer = rememberTextMeasurer()
    val beatStyle = remember(palette.textPrimary) {
        TextStyle(color = palette.textPrimary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
    }
    val barStyle = remember(palette.primary) {
        TextStyle(color = palette.primary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
    }
    val headStyle = remember(palette.background) {
        TextStyle(color = palette.background, fontSize = 10.sp, fontWeight = FontWeight.Bold)
    }
    val dotStyle = remember(palette.textMuted) {
        TextStyle(color = palette.textMuted, fontSize = 10.sp)
    }

    Canvas(modifier = modifier) {
        val activeStep = currentStepProvider()
        val playing = isPlayingProvider()
        val corner = CornerRadius(4.dp.toPx(), 4.dp.toPx())
        for (i in 0 until stepCount) {
            val isHead = playing && i == activeStep
            val isBar = i % 16 == 0
            val isBeat = i % 4 == 0
            val x = i * pitchPx
            val bg = when {
                isHead -> palette.secondary
                isBar -> palette.primary.copy(alpha = 0.25f)
                isBeat -> palette.surfaceElevated
                else -> Color.Transparent
            }
            if (bg != Color.Transparent) {
                drawRoundRect(
                    color = bg,
                    topLeft = Offset(x, 0f),
                    size = Size(cellWidthPx, size.height),
                    cornerRadius = corner
                )
            }
            val label = if (isBeat) "${(i / 4) + 1}" else "·"
            val style = when {
                isHead -> headStyle
                isBar -> barStyle
                isBeat -> beatStyle
                else -> dotStyle
            }
            val measured = textMeasurer.measure(label, style)
            drawText(
                textLayoutResult = measured,
                topLeft = Offset(
                    x + (cellWidthPx - measured.size.width) * 0.5f,
                    (size.height - measured.size.height) * 0.5f
                )
            )
        }
    }
}

@Composable
internal fun RackToolbar(
    stepCount: Int,
    swing: Float,
    masterVolume: Float,
    barCount: Int,
    activeBar: Int,
    stepScrollState: ScrollState,
    onStepCountChange: (Int) -> Unit,
    onBeginSliderEdit: () -> Unit,
    onSwingChange: (Float) -> Unit,
    onMasterVolumeChange: (Float) -> Unit,
    onClearPattern: () -> Unit,
    onOpenContextualActions: () -> Unit,
    onAddChannel: () -> Unit = {},
    onOpenSynth: () -> Unit = {}
) {
    val palette = LocalStudioPalette.current
    var swingDragging by remember { mutableStateOf(false) }
    var masterDragging by remember { mutableStateOf(false) }
    val barScrollTrigger = remember { mutableIntStateOf(-1) }
    val density = LocalDensity.current
    LaunchedEffect(barScrollTrigger.intValue) {
        val barIdx = barScrollTrigger.intValue
        if (barIdx >= 0) {
            val pxPerStep = with(density) { (STEP_CELL_WIDTH + STEP_CELL_GAP).toPx() }
            stepScrollState.animateScrollTo((barIdx * 16 * pxPerStep).roundToInt())
            barScrollTrigger.intValue = -1
        }
    }

    val toolbarScroll = rememberScrollState()

    Surface(
        color = palette.surface.copy(alpha = 0.72f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(toolbarScroll)
                .padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(palette.primary.copy(alpha = 0.14f))
                    .border(1.dp, palette.primary.copy(alpha = 0.45f), RoundedCornerShape(6.dp))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(palette.primary)
                )
                Text(
                    text = stringResource(R.string.phase_badge_rack),
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = palette.primary,
                        fontWeight = FontWeight.Bold
                    )
                )
            }

            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(palette.background.copy(alpha = 0.7f))
                    .border(1.dp, palette.border, RoundedCornerShape(8.dp)),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PulseForgeProject.SUPPORTED_STEP_COUNTS.forEach { count ->
                    val selected = stepCount == count
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .height(48.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(if (selected) palette.primary else Color.Transparent)
                            .clickable { onStepCountChange(count) }
                            .padding(horizontal = 12.dp)
                            .testTag("step_count_${count}_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "$count",
                            style = MaterialTheme.typography.labelMedium.copy(
                                color = if (selected) palette.background else palette.textSecondary,
                                fontWeight = FontWeight.Bold
                            )
                        )
                    }
                }
            }

            if (barCount > 1) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    for (b in 1..barCount) {
                        val isCurrent = b == activeBar
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .height(48.dp)
                                .padding(vertical = 8.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (isCurrent) palette.secondary.copy(alpha = 0.25f) else palette.surfaceElevated)
                                .border(
                                    1.dp,
                                    if (isCurrent) palette.secondary else palette.border,
                                    RoundedCornerShape(6.dp)
                                )
                                .clickable { barScrollTrigger.intValue = b - 1 }
                                .padding(horizontal = 10.dp)
                                .testTag("jump_bar_${b}_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "M$b",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = if (isCurrent) palette.secondary else palette.textPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                        }
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "${stringResource(R.string.rack_swing_label).uppercase()} ${(swing * 100f).roundToInt()}%",
                    style = MaterialTheme.typography.labelSmall.copy(color = palette.secondary),
                    modifier = Modifier.width(74.dp)
                )
                Slider(
                    value = swing,
                    onValueChange = {
                        if (!swingDragging) {
                            onBeginSliderEdit()
                            swingDragging = true
                        }
                        onSwingChange(it)
                    },
                    onValueChangeFinished = { swingDragging = false },
                    valueRange = 0f..PulseForgeProject.MAX_SWING,
                    modifier = Modifier
                        .width(106.dp)
                        .testTag("swing_slider"),
                    colors = SliderDefaults.colors(
                        thumbColor = palette.secondary,
                        activeTrackColor = palette.secondary,
                        inactiveTrackColor = palette.border
                    )
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.VolumeUp,
                    contentDescription = "Master",
                    tint = palette.primary,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "${(masterVolume * 100f).roundToInt()}%",
                    style = MaterialTheme.typography.labelSmall.copy(color = palette.primary),
                    modifier = Modifier.width(34.dp)
                )
                Slider(
                    value = masterVolume,
                    onValueChange = {
                        if (!masterDragging) {
                            onBeginSliderEdit()
                            masterDragging = true
                        }
                        onMasterVolumeChange(it)
                    },
                    onValueChangeFinished = { masterDragging = false },
                    valueRange = 0f..1.25f,
                    modifier = Modifier
                        .width(100.dp)
                        .testTag("master_volume_slider"),
                    colors = SliderDefaults.colors(
                        thumbColor = palette.primary,
                        activeTrackColor = palette.primary,
                        inactiveTrackColor = palette.border
                    )
                )
            }

            Row(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .height(48.dp)
                    .padding(vertical = 6.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(palette.secondary.copy(alpha = 0.16f))
                    .border(1.dp, palette.secondary.copy(alpha = 0.65f), RoundedCornerShape(8.dp))
                    .clickable(onClick = onOpenContextualActions)
                    .padding(horizontal = 10.dp)
                    .testTag("rack_contextual_actions_button"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Bolt,
                    contentDescription = "Actions rapides Rack",
                    tint = palette.secondary,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "Actions",
                    style = MaterialTheme.typography.labelSmall.copy(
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
                    .border(1.dp, palette.primary.copy(alpha = 0.65f), RoundedCornerShape(8.dp))
                    .clickable(onClick = onAddChannel)
                    .padding(horizontal = 10.dp)
                    .testTag("rack_add_channel_button"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(Icons.Filled.Add, contentDescription = "Ajouter un canal", tint = palette.primary, modifier = Modifier.size(16.dp))
                Text("Canal", style = MaterialTheme.typography.labelSmall.copy(color = palette.primary, fontWeight = FontWeight.Bold))
            }

            Row(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .height(48.dp)
                    .padding(vertical = 6.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(palette.surfaceElevated)
                    .border(1.dp, palette.border, RoundedCornerShape(8.dp))
                    .clickable(onClick = onOpenSynth)
                    .padding(horizontal = 10.dp)
                    .testTag("rack_open_synth_button"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(Icons.Filled.Piano, contentDescription = "Ouvrir l'éditeur Synthé", tint = palette.textPrimary, modifier = Modifier.size(16.dp))
                Text("Synthé", style = MaterialTheme.typography.labelSmall.copy(color = palette.textPrimary, fontWeight = FontWeight.Bold))
            }

            Row(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .height(48.dp)
                    .padding(vertical = 6.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(palette.surfaceElevated)
                    .border(1.dp, palette.border, RoundedCornerShape(8.dp))
                    .clickable(onClick = onClearPattern)
                    .padding(horizontal = 10.dp)
                    .testTag("clear_pattern_button"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.DeleteSweep,
                    contentDescription = stringResource(R.string.rack_clear_pattern),
                    tint = palette.danger,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = stringResource(R.string.rack_clear_pattern),
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = palette.textPrimary,
                        fontWeight = FontWeight.Bold
                    )
                )
            }
        }
    }
}

