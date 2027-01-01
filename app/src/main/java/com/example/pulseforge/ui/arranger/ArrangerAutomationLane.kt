package com.example.pulseforge.ui.arranger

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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.pulseforge.audio.AutomationEvaluator
import com.example.pulseforge.model.ArrangerState
import com.example.pulseforge.model.AutomationLane
import com.example.pulseforge.model.AutomationPoint
import com.example.pulseforge.model.PulseForgeProject
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalStudioPalette
import kotlin.math.abs

private data class QuickAutoTarget(val label: String, val paramId: String)

/**
 * Finger-drawn full-song automation lane synced to the Arranger bars.
 * Directly feeds the real MixerRuntime / AutomationEvaluator engine with zero audio-thread overhead.
 */
@Composable
fun ArrangerAutomationLane(
    project: PulseForgeProject,
    totalBars: Int,
    playheadBarFloat: Float,
    onUpsertLane: (AutomationLane) -> Unit,
    onClearLane: (String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalStudioPalette.current
    val arr = project.resolvedArrangement()
    val ticksPerBar = ArrangerState.ticksPerBar(project.timeSignature)
    val totalTicks = (totalBars.coerceAtLeast(1).toLong() * ticksPerBar).coerceAtLeast(ticksPerBar)

    val targets = remember(project.channels) {
        val list = mutableListOf(
            QuickAutoTarget("Filtre Master", AutomationEvaluator.TARGET_MASTER_CUTOFF),
            QuickAutoTarget("Delay Master", AutomationEvaluator.TARGET_MASTER_DELAY_MIX),
            QuickAutoTarget("Reverb Master", AutomationEvaluator.TARGET_MASTER_REVERB_MIX),
            QuickAutoTarget("Sat. Master", AutomationEvaluator.TARGET_MASTER_SATURATION)
        )
        project.channels.take(4).forEach { ch ->
            val short = ch.drumType.shortLabel
            list += QuickAutoTarget("$short Vol", AutomationEvaluator.channelVolumeParam(ch.id))
            list += QuickAutoTarget("$short Pan", AutomationEvaluator.channelPanParam(ch.id))
        }
        list
    }

    var selectedParamId by remember { mutableStateOf(targets.first().paramId) }
    val savedLane = project.automations.firstOrNull { it.targetParam == selectedParamId }
    var draftPoints by remember(selectedParamId, savedLane?.points) {
        mutableStateOf(savedLane?.points.orEmpty())
    }
    val laneEnabled = savedLane?.enabled ?: true

    fun upsertPointAt(points: List<AutomationPoint>, tick: Long, value: Float): List<AutomationPoint> {
        val safeTick = tick.coerceIn(0L, totalTicks)
        val safeVal = value.coerceIn(0f, 1f)
        val snapWindow = (ticksPerBar / 2L).coerceAtLeast(24L)
        val filtered = points.filterNot { abs(it.tick - safeTick) < snapWindow }
        return (filtered + AutomationPoint(safeTick, safeVal)).sortedBy { it.tick }
    }

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = palette.console,
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, palette.borderSubtle, RoundedCornerShape(10.dp))
            .testTag("arranger_automation_panel")
    ) {
        Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    targets.forEach { t ->
                        val active = t.paramId == selectedParamId
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (active) palette.primary.copy(alpha = 0.24f) else palette.surface)
                                .border(1.dp, if (active) palette.primary else palette.borderSubtle, RoundedCornerShape(6.dp))
                                .clickable { selectedParamId = t.paramId }
                                .padding(horizontal = 8.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = t.label,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = if (active) palette.primary else palette.textSecondary,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.sp
                                )
                            )
                        }
                    }
                }
                Switch(
                    checked = laneEnabled,
                    onCheckedChange = { enabled ->
                        onUpsertLane(
                            AutomationLane(
                                targetParam = selectedParamId,
                                points = draftPoints,
                                enabled = enabled
                            )
                        )
                    },
                    colors = SwitchDefaults.colors(checkedThumbColor = palette.primary)
                )
                IconButton(onClick = { onClearLane(selectedParamId) }) {
                    Icon(Icons.Filled.DeleteSweep, "Effacer la courbe", tint = palette.textSecondary, modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onClose) {
                    Icon(Icons.Filled.Close, "Fermer l'automation", tint = palette.textSecondary, modifier = Modifier.size(18.dp))
                }
            }

            // Finger-drawn automation Canvas
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(86.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(palette.background)
                    .border(1.dp, palette.borderSubtle, RoundedCornerShape(8.dp))
                    .pointerInput(selectedParamId, totalTicks, laneEnabled) {
                        detectTapGestures { offset ->
                            val fracX = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                            val fracY = (1f - offset.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                            val next = upsertPointAt(draftPoints, (fracX * totalTicks).toLong(), fracY)
                            draftPoints = next
                            onUpsertLane(AutomationLane(selectedParamId, next, enabled = true))
                        }
                    }
                    .pointerInput(selectedParamId, totalTicks, laneEnabled) {
                        detectDragGestures(
                            onDrag = { change, _ ->
                                change.consume()
                                val fracX = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                val fracY = (1f - change.position.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                                draftPoints = upsertPointAt(draftPoints, (fracX * totalTicks).toLong(), fracY)
                            },
                            onDragEnd = {
                                onUpsertLane(AutomationLane(selectedParamId, draftPoints, enabled = true))
                            }
                        )
                    }
                    .testTag("arranger_automation_canvas")
            ) {
                val w = size.width
                val h = size.height

                // Section background tint
                arr.sections.forEach { sec ->
                    val sx = (sec.startBar.toFloat() / totalBars.coerceAtLeast(1)) * w
                    val sw = (sec.lengthBars.toFloat() / totalBars.coerceAtLeast(1)) * w
                    drawRect(Color(sec.colorHex).copy(alpha = 0.08f), Offset(sx, 0f), Size(sw, h))
                }
                // Horizontal reference lines (0%, 50%, 100%)
                listOf(0.25f, 0.5f, 0.75f).forEach { frac ->
                    drawLine(
                        color = palette.borderSubtle.copy(alpha = 0.6f),
                        start = Offset(0f, h * frac),
                        end = Offset(w, h * frac),
                        strokeWidth = 1f
                    )
                }

                // Draw curve
                if (draftPoints.isNotEmpty()) {
                    val linePath = Path()
                    val fillPath = Path()
                    val firstX = (draftPoints.first().tick.toFloat() / totalTicks.toFloat()) * w
                    val firstY = (1f - draftPoints.first().value) * h
                    linePath.moveTo(0f, firstY)
                    fillPath.moveTo(0f, h)
                    fillPath.lineTo(0f, firstY)
                    draftPoints.forEach { pt ->
                        val px = (pt.tick.toFloat() / totalTicks.toFloat()) * w
                        val py = (1f - pt.value) * h
                        linePath.lineTo(px, py)
                        fillPath.lineTo(px, py)
                    }
                    val lastY = (1f - draftPoints.last().value) * h
                    linePath.lineTo(w, lastY)
                    fillPath.lineTo(w, lastY)
                    fillPath.lineTo(w, h)
                    fillPath.close()

                    val accent = if (laneEnabled) palette.secondary else palette.textMuted
                    drawPath(fillPath, color = accent.copy(alpha = 0.16f))
                    drawPath(linePath, color = accent, style = Stroke(width = 2.4f, cap = StrokeCap.Round))
                    draftPoints.forEach { pt ->
                        val px = (pt.tick.toFloat() / totalTicks.toFloat()) * w
                        val py = (1f - pt.value) * h
                        drawCircle(accent, radius = 4.5f, center = Offset(px, py))
                    }
                    // Suppress unused warning
                    @Suppress("UNUSED_EXPRESSION")
                    firstX
                }

                // Playhead indicator
                val phX = (playheadBarFloat / totalBars.coerceAtLeast(1)).coerceIn(0f, 1f) * w
                drawLine(palette.primary, Offset(phX, 0f), Offset(phX, h), strokeWidth = 2f)
            }

            Text(
                text = "Dessinez au doigt sur la courbe (${draftPoints.size} point(s)) · synchronisée sur $totalBars mesures",
                style = MaterialTheme.typography.labelSmall.copy(
                    color = palette.textMuted,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 10.sp
                )
            )
        }
    }
}
