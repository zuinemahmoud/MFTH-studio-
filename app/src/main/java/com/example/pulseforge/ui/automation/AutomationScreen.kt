package com.example.pulseforge.ui.automation

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.pulseforge.audio.AudioTelemetrySnapshot
import com.example.pulseforge.audio.AutoCurvePreset
import com.example.pulseforge.audio.AutomationEvaluator
import com.example.pulseforge.model.AutomationLane
import com.example.pulseforge.model.AutomationLfoShape
import com.example.pulseforge.model.AutomationPoint
import com.example.pulseforge.model.PulseForgeProject
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalStudioPalette

@Composable
fun AutomationScreen(
    project: PulseForgeProject,
    telemetry: AudioTelemetrySnapshot,
    recordingAutomation: Boolean,
    onToggleRecordAutomation: () -> Unit,
    onBeginSliderEdit: () -> Unit,
    onUpsertLane: (AutomationLane, Boolean) -> Unit,
    onClearLane: (String) -> Unit,
    onDeleteLane: (String) -> Unit,
    onToggleEnabled: (String, Boolean) -> Unit,
    onApplyCurvePreset: (targetParam: String, preset: AutoCurvePreset) -> Unit = { _, _ -> },
    currentTickProvider: () -> Double = { telemetry.currentTick },
    modifier: Modifier = Modifier
) {
    val palette = LocalStudioPalette.current
    val targets = remember(project.channels) {
        AutomationEvaluator.buildTargetsForProject(project)
    }
    var selectedParam by remember(targets) {
        mutableStateOf(
            project.automations.firstOrNull()?.targetParam
                ?: targets.firstOrNull { it.paramId == AutomationEvaluator.TARGET_MASTER_CUTOFF }?.paramId
                ?: AutomationEvaluator.TARGET_TEMPO
        )
    }
    var selectedPointIdx by remember(selectedParam) { mutableIntStateOf(-1) }
    var tensionDragging by remember { mutableStateOf(false) }

    val lane = project.automations.firstOrNull { it.targetParam == selectedParam }
        ?: AutomationLane(targetParam = selectedParam)
    val targetDesc = targets.firstOrNull { it.paramId == selectedParam }
    val loopTicks = (project.activePattern.stepCount * PulseForgeProject.TICKS_PER_STEP).toLong().coerceAtLeast(24L)
    val liveEval = AutomationEvaluator.evaluateLane(lane, telemetry.currentTick, loopTicks.toDouble())

    Row(
        modifier = modifier
            .fillMaxSize()
            .padding(8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Left Sidebar: Target parameter selector
        Column(
            modifier = Modifier
                .width(205.dp)
                .fillMaxHeight()
                .clip(RoundedCornerShape(10.dp))
                .background(palette.console)
                .border(1.dp, palette.border, RoundedCornerShape(10.dp))
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "CIBLES D'AUTOMATION",
                style = MaterialTheme.typography.labelSmall.copy(
                    color = palette.primary,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp
                )
            )
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                items(targets, key = { it.paramId }) { target ->
                    val existing = project.automations.firstOrNull { it.targetParam == target.paramId }
                    val hasData = existing != null && (existing.points.isNotEmpty() || existing.lfoShape != AutomationLfoShape.NONE)
                    val isSelected = target.paramId == selectedParam
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .height(48.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(
                                when {
                                    isSelected -> palette.primary.copy(alpha = 0.18f)
                                    hasData -> palette.secondary.copy(alpha = 0.08f)
                                    else -> palette.surface
                                }
                            )
                            .border(
                                1.dp,
                                when {
                                    isSelected -> palette.primary
                                    hasData -> palette.secondary.copy(alpha = 0.5f)
                                    else -> palette.borderSubtle
                                },
                                RoundedCornerShape(8.dp)
                            )
                            .clickable { selectedParam = target.paramId }
                            .padding(horizontal = 10.dp)
                            .testTag("auto_target_${target.paramId.replace('.', '_')}"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(
                                    when {
                                        hasData && existing.enabled -> palette.secondary
                                        hasData -> palette.textMuted
                                        else -> palette.border
                                    }
                                )
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = target.label,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    color = if (isSelected) palette.primary else palette.textPrimary,
                                    fontWeight = if (isSelected || hasData) FontWeight.Bold else FontWeight.Normal
                                )
                            )
                            Text(
                                text = target.category,
                                maxLines = 1,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = palette.textMuted,
                                    fontSize = 9.sp
                                )
                            )
                        }
                    }
                }
            }
        }

        // Right Main Editor Pane
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(10.dp))
                .background(palette.console)
                .border(1.dp, palette.border, RoundedCornerShape(10.dp))
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Switch(
                    checked = lane.enabled,
                    onCheckedChange = { onToggleEnabled(selectedParam, it) },
                    colors = SwitchDefaults.colors(checkedTrackColor = palette.primary.copy(alpha = 0.5f), checkedThumbColor = palette.primary)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = targetDesc?.label ?: selectedParam,
                        style = MaterialTheme.typography.titleSmall.copy(
                            color = palette.textPrimary,
                            fontWeight = FontWeight.Bold
                        ),
                        maxLines = 1
                    )
                    Text(
                        text = "${lane.points.size} points · Touchez pour ajouter, glissez pour déplacer",
                        style = MaterialTheme.typography.labelSmall.copy(color = palette.textSecondary, fontSize = 10.sp)
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(palette.background)
                        .border(1.dp, palette.primary.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = if (liveEval.isNaN()) "Inactif" else AutomationEvaluator.formatValueForTarget(selectedParam, liveEval),
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = if (liveEval.isNaN()) palette.textMuted else palette.primary,
                            fontFamily = JetBrainsMonoFontFamily,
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
                        .background(if (recordingAutomation) palette.danger.copy(alpha = 0.22f) else palette.surface)
                        .border(1.dp, if (recordingAutomation) palette.danger else palette.border, RoundedCornerShape(8.dp))
                        .clickable(onClick = onToggleRecordAutomation)
                        .padding(horizontal = 10.dp)
                        .testTag("auto_rec_button"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.FiberManualRecord,
                        contentDescription = "Armer enregistrement automation",
                        tint = if (recordingAutomation) palette.danger else palette.textMuted,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = "REC",
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = if (recordingAutomation) palette.danger else palette.textSecondary,
                            fontWeight = FontWeight.Bold
                        )
                    )
                }

                IconButton(onClick = {
                    selectedPointIdx = -1
                    onClearLane(selectedParam)
                }) {
                    Icon(Icons.Filled.DeleteSweep, contentDescription = "Effacer points", tint = palette.textSecondary)
                }
                IconButton(onClick = {
                    selectedPointIdx = -1
                    onDeleteLane(selectedParam)
                }) {
                    Icon(Icons.Filled.Delete, contentDescription = "Supprimer piste", tint = palette.danger)
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "Courbes :",
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = palette.secondary,
                        fontWeight = FontWeight.Bold
                    )
                )
                AutoCurvePreset.entries.forEach { preset ->
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .height(48.dp)
                            .padding(vertical = 8.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(palette.surface)
                            .border(1.dp, palette.primary.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                            .clickable {
                                selectedPointIdx = -1
                                onApplyCurvePreset(selectedParam, preset)
                            }
                            .padding(horizontal = 10.dp)
                            .testTag("auto_curve_preset_${preset.id}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = preset.label,
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = palette.primary,
                                fontWeight = FontWeight.Bold
                            )
                        )
                    }
                }
            }

            AutomationCurveCanvas(
                lane = lane,
                loopTicks = loopTicks,
                stepCount = project.activePattern.stepCount,
                currentTickProvider = currentTickProvider,
                selectedPointIdx = selectedPointIdx,
                onSelectPoint = { selectedPointIdx = it },
                onAddPoint = { tick, value ->
                    val next = (lane.points + AutomationPoint(tick, value, 0f)).sortedBy { it.tick }
                    selectedPointIdx = next.indexOfFirst { it.tick == tick }
                    onUpsertLane(lane.copy(points = next, enabled = true), true)
                },
                onBeginDrag = onBeginSliderEdit,
                onMovePoint = { idx, tick, value ->
                    if (idx in lane.points.indices) {
                        val mut = lane.points.toMutableList()
                        val prevTension = mut[idx].tension
                        mut[idx] = AutomationPoint(tick, value, prevTension)
                        val sorted = mut.sortedBy { it.tick }
                        selectedPointIdx = sorted.indexOfFirst { it.tick == tick && it.value == value }
                        onUpsertLane(lane.copy(points = sorted), false)
                    }
                },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .testTag("automation_curve_canvas")
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(palette.surface)
                    .border(1.dp, palette.borderSubtle, RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val pt = lane.points.getOrNull(selectedPointIdx)
                Column(modifier = Modifier.width(165.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(
                            text = if (pt != null) "Tension pt #${selectedPointIdx + 1}" else "Tension segment",
                            style = MaterialTheme.typography.labelSmall.copy(color = if (pt != null) palette.secondary else palette.textMuted, fontSize = 10.sp)
                        )
                        if (pt != null) {
                            Text(
                                text = "${(pt.tension * 100).toInt()}%",
                                style = MaterialTheme.typography.labelSmall.copy(color = palette.secondary, fontFamily = JetBrainsMonoFontFamily, fontSize = 10.sp)
                            )
                        }
                    }
                    Slider(
                        value = pt?.tension ?: 0f,
                        enabled = pt != null,
                        onValueChange = { t ->
                            if (!tensionDragging) {
                                tensionDragging = true
                                onBeginSliderEdit()
                            }
                            if (selectedPointIdx in lane.points.indices) {
                                val mut = lane.points.toMutableList()
                                mut[selectedPointIdx] = mut[selectedPointIdx].copy(tension = t)
                                onUpsertLane(lane.copy(points = mut), false)
                            }
                        },
                        onValueChangeFinished = { tensionDragging = false },
                        valueRange = -1f..1f,
                        colors = SliderDefaults.colors(thumbColor = palette.secondary, activeTrackColor = palette.secondary, inactiveTrackColor = palette.border),
                        modifier = Modifier.height(26.dp)
                    )
                }

                if (pt != null) {
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .height(48.dp)
                            .padding(vertical = 6.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(palette.danger.copy(alpha = 0.2f))
                            .border(1.dp, palette.danger.copy(alpha = 0.7f), RoundedCornerShape(6.dp))
                            .clickable {
                                val mut = lane.points.toMutableList()
                                mut.removeAt(selectedPointIdx)
                                selectedPointIdx = -1
                                onUpsertLane(lane.copy(points = mut), true)
                            }
                            .padding(horizontal = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Suppr.", style = MaterialTheme.typography.labelSmall.copy(color = palette.danger, fontWeight = FontWeight.Bold))
                    }
                }

                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "LFO :",
                            style = MaterialTheme.typography.labelSmall.copy(color = palette.positive, fontWeight = FontWeight.Bold)
                        )
                        AutomationLfoShape.entries.forEach { shape ->
                            val active = lane.lfoShape == shape
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .height(48.dp)
                                    .padding(vertical = 8.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (active) palette.positive.copy(alpha = 0.22f) else palette.surfaceElevated)
                                    .border(1.dp, if (active) palette.positive else palette.borderSubtle, RoundedCornerShape(6.dp))
                                    .clickable {
                                        onUpsertLane(
                                            lane.copy(
                                                lfoShape = shape,
                                                lfoDepth = if (shape != AutomationLfoShape.NONE && lane.lfoDepth < 0.05f) 0.45f else lane.lfoDepth,
                                                enabled = true
                                            ),
                                            true
                                        )
                                    }
                                    .padding(horizontal = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = shape.label,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = if (active) palette.positive else palette.textSecondary,
                                        fontSize = 10.sp,
                                        fontWeight = if (active) FontWeight.Bold else FontWeight.Normal
                                    )
                                )
                            }
                        }
                    }

                    if (lane.lfoShape != AutomationLfoShape.NONE) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            MiniLfoSlider("Vitesse", "${"%.2f".format(lane.lfoRateBeats)} tps", lane.lfoRateBeats, 0.25f..4f, onBeginSliderEdit) { r ->
                                onUpsertLane(lane.copy(lfoRateBeats = r), false)
                            }
                            MiniLfoSlider("Profondeur", "${(lane.lfoDepth * 100).toInt()}%", lane.lfoDepth, 0f..1f, onBeginSliderEdit) { d ->
                                onUpsertLane(lane.copy(lfoDepth = d), false)
                            }
                            MiniLfoSlider("Centre", "${(lane.lfoCenter * 100).toInt()}%", lane.lfoCenter, 0f..1f, onBeginSliderEdit) { c ->
                                onUpsertLane(lane.copy(lfoCenter = c), false)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.MiniLfoSlider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onStart: () -> Unit,
    onChange: (Float) -> Unit
) {
    val palette = LocalStudioPalette.current
    var dragging by remember { mutableStateOf(false) }
    Column(modifier = Modifier.weight(1f)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.labelSmall.copy(color = palette.textSecondary, fontSize = 9.sp))
            Text(valueText, style = MaterialTheme.typography.labelSmall.copy(color = palette.positive, fontFamily = JetBrainsMonoFontFamily, fontSize = 9.sp))
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = {
                if (!dragging) { dragging = true; onStart() }
                onChange(it)
            },
            onValueChangeFinished = { dragging = false },
            valueRange = range,
            colors = SliderDefaults.colors(thumbColor = palette.positive, activeTrackColor = palette.positive, inactiveTrackColor = palette.border),
            modifier = Modifier.height(22.dp)
        )
    }
}
