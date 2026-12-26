package com.example.pulseforge.ui.automation

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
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
import com.example.ui.theme.ConsoleSlate
import com.example.ui.theme.CyberAmber
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.NeonCoral
import com.example.ui.theme.NeonMint
import com.example.ui.theme.RackBorder
import com.example.ui.theme.RackBorderSubtle
import com.example.ui.theme.RackSurface
import com.example.ui.theme.RackSurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VoidBlack
import kotlin.math.hypot
import kotlin.math.roundToLong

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
                .background(ConsoleSlate)
                .border(1.dp, RackBorder, RoundedCornerShape(10.dp))
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "CIBLES D'AUTOMATION",
                style = MaterialTheme.typography.labelSmall.copy(
                    color = ElectricCyan,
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
                                    isSelected -> ElectricCyan.copy(alpha = 0.18f)
                                    hasData -> CyberAmber.copy(alpha = 0.08f)
                                    else -> RackSurface
                                }
                            )
                            .border(
                                1.dp,
                                when {
                                    isSelected -> ElectricCyan
                                    hasData -> CyberAmber.copy(alpha = 0.5f)
                                    else -> RackBorderSubtle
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
                                        hasData && existing.enabled -> CyberAmber
                                        hasData -> TextMuted
                                        else -> RackBorder
                                    }
                                )
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = target.label,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    color = if (isSelected) ElectricCyan else TextPrimary,
                                    fontWeight = if (isSelected || hasData) FontWeight.Bold else FontWeight.Normal
                                )
                            )
                            Text(
                                text = target.category,
                                maxLines = 1,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = TextMuted,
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
                .background(ConsoleSlate)
                .border(1.dp, RackBorder, RoundedCornerShape(10.dp))
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Top bar for active lane
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Switch(
                    checked = lane.enabled,
                    onCheckedChange = { onToggleEnabled(selectedParam, it) },
                    colors = SwitchDefaults.colors(checkedTrackColor = ElectricCyan.copy(alpha = 0.5f), checkedThumbColor = ElectricCyan)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = targetDesc?.label ?: selectedParam,
                        style = MaterialTheme.typography.titleSmall.copy(
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold
                        ),
                        maxLines = 1
                    )
                    Text(
                        text = "${lane.points.size} points · Touchez pour ajouter, glissez pour déplacer",
                        style = MaterialTheme.typography.labelSmall.copy(color = TextSecondary, fontSize = 10.sp)
                    )
                }

                // Live evaluated value badge
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(VoidBlack)
                        .border(1.dp, ElectricCyan.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = if (liveEval.isNaN()) "Inactif" else AutomationEvaluator.formatValueForTarget(selectedParam, liveEval),
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = if (liveEval.isNaN()) TextMuted else ElectricCyan,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold
                        )
                    )
                }

                // Record live movement pill
                Row(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .height(48.dp)
                        .padding(vertical = 6.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (recordingAutomation) NeonCoral.copy(alpha = 0.22f) else RackSurface)
                        .border(1.dp, if (recordingAutomation) NeonCoral else RackBorder, RoundedCornerShape(8.dp))
                        .clickable(onClick = onToggleRecordAutomation)
                        .padding(horizontal = 10.dp)
                        .testTag("auto_rec_button"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.FiberManualRecord,
                        contentDescription = "Armer enregistrement automation",
                        tint = if (recordingAutomation) NeonCoral else TextMuted,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = "REC",
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = if (recordingAutomation) NeonCoral else TextSecondary,
                            fontWeight = FontWeight.Bold
                        )
                    )
                }

                IconButton(onClick = {
                    selectedPointIdx = -1
                    onClearLane(selectedParam)
                }) {
                    Icon(Icons.Filled.DeleteSweep, contentDescription = "Effacer points", tint = TextSecondary)
                }
                IconButton(onClick = {
                    selectedPointIdx = -1
                    onDeleteLane(selectedParam)
                }) {
                    Icon(Icons.Filled.Delete, contentDescription = "Supprimer piste", tint = NeonCoral)
                }
            }

            // 1-tap generative curve preset chips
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
                        color = CyberAmber,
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
                            .background(RackSurface)
                            .border(1.dp, ElectricCyan.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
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
                                color = ElectricCyan,
                                fontWeight = FontWeight.Bold
                            )
                        )
                    }
                }
            }

            // Interactive Curve Editor Canvas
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

            // Bottom Tension + LFO control strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(RackSurface)
                    .border(1.dp, RackBorderSubtle, RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Selected point tension control
                val pt = lane.points.getOrNull(selectedPointIdx)
                Column(modifier = Modifier.width(165.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(
                            text = if (pt != null) "Tension pt #${selectedPointIdx + 1}" else "Tension segment",
                            style = MaterialTheme.typography.labelSmall.copy(color = if (pt != null) CyberAmber else TextMuted, fontSize = 10.sp)
                        )
                        if (pt != null) {
                            Text(
                                text = "${(pt.tension * 100).toInt()}%",
                                style = MaterialTheme.typography.labelSmall.copy(color = CyberAmber, fontFamily = JetBrainsMonoFontFamily, fontSize = 10.sp)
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
                        colors = SliderDefaults.colors(thumbColor = CyberAmber, activeTrackColor = CyberAmber, inactiveTrackColor = RackBorder),
                        modifier = Modifier.height(26.dp)
                    )
                }

                if (pt != null) {
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .height(36.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(NeonCoral.copy(alpha = 0.2f))
                            .border(1.dp, NeonCoral.copy(alpha = 0.7f), RoundedCornerShape(6.dp))
                            .clickable {
                                val mut = lane.points.toMutableList()
                                mut.removeAt(selectedPointIdx)
                                selectedPointIdx = -1
                                onUpsertLane(lane.copy(points = mut), true)
                            }
                            .padding(horizontal = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Suppr.", style = MaterialTheme.typography.labelSmall.copy(color = NeonCoral, fontWeight = FontWeight.Bold))
                    }
                }

                // LFO Shape Picker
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
                            style = MaterialTheme.typography.labelSmall.copy(color = NeonMint, fontWeight = FontWeight.Bold)
                        )
                        AutomationLfoShape.entries.forEach { shape ->
                            val active = lane.lfoShape == shape
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .height(30.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (active) NeonMint.copy(alpha = 0.22f) else RackSurfaceElevated)
                                    .border(1.dp, if (active) NeonMint else RackBorderSubtle, RoundedCornerShape(6.dp))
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
                                        color = if (active) NeonMint else TextSecondary,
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
    var dragging by remember { mutableStateOf(false) }
    Column(modifier = Modifier.weight(1f)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.labelSmall.copy(color = TextSecondary, fontSize = 9.sp))
            Text(valueText, style = MaterialTheme.typography.labelSmall.copy(color = NeonMint, fontFamily = JetBrainsMonoFontFamily, fontSize = 9.sp))
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = {
                if (!dragging) { dragging = true; onStart() }
                onChange(it)
            },
            onValueChangeFinished = { dragging = false },
            valueRange = range,
            colors = SliderDefaults.colors(thumbColor = NeonMint, activeTrackColor = NeonMint, inactiveTrackColor = RackBorder),
            modifier = Modifier.height(22.dp)
        )
    }
}

@Composable
private fun AutomationCurveCanvas(
    lane: AutomationLane,
    loopTicks: Long,
    stepCount: Int,
    currentTickProvider: () -> Double,
    selectedPointIdx: Int,
    onSelectPoint: (Int) -> Unit,
    onAddPoint: (tick: Long, value: Float) -> Unit,
    onBeginDrag: () -> Unit,
    onMovePoint: (index: Int, tick: Long, value: Float) -> Unit,
    modifier: Modifier = Modifier
) {
    var draggingIdx by remember { mutableIntStateOf(-1) }
    val padX = 24f
    val padY = 20f

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(VoidBlack)
            .border(1.dp, RackBorderSubtle, RoundedCornerShape(8.dp))
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(lane.points, loopTicks) {
                    detectTapGestures { offset ->
                        val w = (size.width - padX * 2f).coerceAtLeast(1f)
                        val h = (size.height - padY * 2f).coerceAtLeast(1f)
                        val hit = lane.points.indexOfFirst { pt ->
                            val px = padX + (pt.tick.toFloat() / loopTicks.toFloat()) * w
                            val py = padY + (1f - pt.value) * h
                            hypot(offset.x - px, offset.y - py) <= 36f
                        }
                        if (hit >= 0) {
                            onSelectPoint(hit)
                        } else {
                            val tNorm = ((offset.x - padX) / w).coerceIn(0f, 1f)
                            val vNorm = (1f - ((offset.y - padY) / h)).coerceIn(0f, 1f)
                            val snappedTick = ((tNorm * loopTicks) / 6f).roundToLong() * 6L
                            onAddPoint(snappedTick.coerceIn(0L, loopTicks), vNorm)
                        }
                    }
                }
                .pointerInput(lane.points, loopTicks) {
                    detectDragGestures(
                        onDragStart = { start ->
                            val w = (size.width - padX * 2f).coerceAtLeast(1f)
                            val h = (size.height - padY * 2f).coerceAtLeast(1f)
                            val hit = lane.points.indexOfFirst { pt ->
                                val px = padX + (pt.tick.toFloat() / loopTicks.toFloat()) * w
                                val py = padY + (1f - pt.value) * h
                                hypot(start.x - px, start.y - py) <= 44f
                            }
                            if (hit >= 0) {
                                draggingIdx = hit
                                onSelectPoint(hit)
                                onBeginDrag()
                            }
                        },
                        onDrag = { change, _ ->
                            if (draggingIdx >= 0) {
                                change.consume()
                                val w = (size.width - padX * 2f).coerceAtLeast(1f)
                                val h = (size.height - padY * 2f).coerceAtLeast(1f)
                                val tNorm = ((change.position.x - padX) / w).coerceIn(0f, 1f)
                                val vNorm = (1f - ((change.position.y - padY) / h)).coerceIn(0f, 1f)
                                val tick = (tNorm * loopTicks).roundToLong().coerceIn(0L, loopTicks)
                                onMovePoint(draggingIdx, tick, vNorm)
                            }
                        },
                        onDragEnd = { draggingIdx = -1 },
                        onDragCancel = { draggingIdx = -1 }
                    )
                }
        ) {
            val w = (size.width - padX * 2f).coerceAtLeast(1f)
            val h = (size.height - padY * 2f).coerceAtLeast(1f)

            // Horizontal value grid (0%, 25%, 50%, 75%, 100%)
            for (row in 0..4) {
                val y = padY + (row / 4f) * h
                drawLine(
                    color = RackBorderSubtle,
                    start = Offset(padX, y),
                    end = Offset(padX + w, y),
                    strokeWidth = if (row == 2) 1.4f else 0.9f
                )
            }

            // Vertical beat / bar grid
            val beats = (stepCount / 4).coerceAtLeast(1)
            for (b in 0..beats) {
                val x = padX + (b.toFloat() / beats.toFloat()) * w
                drawLine(
                    color = if (b % 4 == 0) RackBorder else RackBorderSubtle,
                    start = Offset(x, padY),
                    end = Offset(x, padY + h),
                    strokeWidth = if (b % 4 == 0) 2f else 1f
                )
            }

            // Render evaluated curve + gradient fill
            val samples = 160
            val curvePath = Path()
            val fillPath = Path()
            var started = false

            for (s in 0..samples) {
                val frac = s.toFloat() / samples.toFloat()
                val tick = frac * loopTicks.toDouble()
                val v = AutomationEvaluator.evaluateLane(lane.copy(enabled = true), tick, loopTicks.toDouble())
                if (v.isNaN()) continue
                val x = padX + frac * w
                val y = padY + (1f - v) * h
                if (!started) {
                    curvePath.moveTo(x, y)
                    fillPath.moveTo(x, padY + h)
                    fillPath.lineTo(x, y)
                    started = true
                } else {
                    curvePath.lineTo(x, y)
                    fillPath.lineTo(x, y)
                }
            }
            if (started) {
                fillPath.lineTo(padX + w, padY + h)
                fillPath.close()
                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            ElectricCyan.copy(alpha = if (lane.enabled) 0.28f else 0.08f),
                            ElectricCyan.copy(alpha = 0.0f)
                        ),
                        startY = padY,
                        endY = padY + h
                    )
                )
                drawPath(
                    path = curvePath,
                    color = if (lane.enabled) ElectricCyan else TextMuted,
                    style = Stroke(width = 3f, cap = StrokeCap.Round)
                )
            }

            // Draw dashed breakpoint skeleton if LFO is active over points
            if (lane.points.size >= 2 && lane.lfoShape != AutomationLfoShape.NONE) {
                val skel = Path()
                lane.points.forEachIndexed { i, pt ->
                    val x = padX + (pt.tick.toFloat() / loopTicks.toFloat()) * w
                    val y = padY + (1f - pt.value) * h
                    if (i == 0) skel.moveTo(x, y) else skel.lineTo(x, y)
                }
                drawPath(
                    path = skel,
                    color = CyberAmber.copy(alpha = 0.45f),
                    style = Stroke(width = 1.5f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f)))
                )
            }

            // Breakpoint handles
            lane.points.forEachIndexed { idx, pt ->
                val x = padX + (pt.tick.toFloat() / loopTicks.toFloat()) * w
                val y = padY + (1f - pt.value) * h
                val selected = idx == selectedPointIdx
                if (selected) {
                    drawCircle(color = CyberAmber.copy(alpha = 0.28f), radius = 18f, center = Offset(x, y))
                }
                drawCircle(color = VoidBlack, radius = if (selected) 10f else 8f, center = Offset(x, y))
                drawCircle(
                    color = if (selected) CyberAmber else ElectricCyan,
                    radius = if (selected) 10f else 8f,
                    center = Offset(x, y),
                    style = Stroke(width = 2.5f)
                )
            }

            // Real-time Playhead + Riding Value Dot (read strictly in draw phase)
            val tickNow = currentTickProvider()
            val playFrac = (((tickNow % loopTicks) + loopTicks) % loopTicks / loopTicks.toDouble()).toFloat()
            val playX = padX + playFrac * w
            drawLine(
                color = CyberAmber.copy(alpha = 0.85f),
                start = Offset(playX, padY),
                end = Offset(playX, padY + h),
                strokeWidth = 2f
            )
            val playVal = AutomationEvaluator.evaluateLane(lane, tickNow, loopTicks.toDouble())
            if (!playVal.isNaN()) {
                val playY = padY + (1f - playVal) * h
                drawCircle(color = CyberAmber, radius = 6.5f, center = Offset(playX, playY))
            }
        }
    }
}
