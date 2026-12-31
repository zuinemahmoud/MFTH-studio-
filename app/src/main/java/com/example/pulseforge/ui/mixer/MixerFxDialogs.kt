package com.example.pulseforge.ui.mixer

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.pulseforge.audio.AutomationEvaluator
import com.example.pulseforge.model.ChannelData
import com.example.pulseforge.model.MixerChannelData
import com.example.pulseforge.synth.MixerMath
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalStudioPalette
import kotlin.math.roundToInt

@Composable
internal fun ChannelFxDialog(
    channel: ChannelData,
    mixer: MixerChannelData,
    allChannels: List<ChannelData>,
    gainReductionDb: Float,
    onDismiss: () -> Unit,
    onBeginSliderEdit: () -> Unit,
    onUpdate: ((MixerChannelData) -> MixerChannelData) -> Unit,
    onRecordAutoParam: (String, Float) -> Unit,
    onReset: () -> Unit
) {
    val palette = LocalStudioPalette.current
    val accent = Color(channel.colorHex)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .clip(RoundedCornerShape(16.dp))
                .border(1.5.dp, accent.copy(alpha = 0.7f), RoundedCornerShape(16.dp)),
            color = palette.console
        ) {
            Column(
                modifier = Modifier
                    .padding(14.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(accent)
                        )
                        Text(
                            text = "Effets · ${channel.name}",
                            style = MaterialTheme.typography.titleMedium.copy(
                                color = palette.textPrimary,
                                fontWeight = FontWeight.Bold
                            )
                        )
                        Text(
                            text = "GR ${"%.1f".format(gainReductionDb)} dB",
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = palette.primary,
                                fontFamily = JetBrainsMonoFontFamily
                            )
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedButton(
                            onClick = onReset,
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = palette.textSecondary),
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.Filled.RestartAlt, contentDescription = "Réinitialiser", modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Reset")
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Filled.Close, contentDescription = "Fermer", tint = palette.textPrimary)
                        }
                    }
                }

                SectionBox(title = "EQ 3 bandes", accent = palette.secondary) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        FxSliderCell(
                            label = "Basses 120 Hz",
                            valueText = "${if (mixer.eqLowDb >= 0) "+" else ""}${"%.1f".format(mixer.eqLowDb)} dB",
                            value = mixer.eqLowDb,
                            range = -15f..15f,
                            color = palette.secondary,
                            onStart = onBeginSliderEdit,
                            onChange = { v ->
                                onUpdate { it.copy(eqLowDb = v) }
                                onRecordAutoParam(AutomationEvaluator.channelEqLowParam(channel.id), (v + 15f) / 30f)
                            },
                            modifier = Modifier.weight(1f)
                        )
                        FxSliderCell(
                            label = "Médiums 1 kHz",
                            valueText = "${if (mixer.eqMidDb >= 0) "+" else ""}${"%.1f".format(mixer.eqMidDb)} dB",
                            value = mixer.eqMidDb,
                            range = -15f..15f,
                            color = palette.secondary,
                            onStart = onBeginSliderEdit,
                            onChange = { v ->
                                onUpdate { it.copy(eqMidDb = v) }
                                onRecordAutoParam(AutomationEvaluator.channelEqMidParam(channel.id), (v + 15f) / 30f)
                            },
                            modifier = Modifier.weight(1f)
                        )
                        FxSliderCell(
                            label = "Aigus 8 kHz",
                            valueText = "${if (mixer.eqHighDb >= 0) "+" else ""}${"%.1f".format(mixer.eqHighDb)} dB",
                            value = mixer.eqHighDb,
                            range = -15f..15f,
                            color = palette.secondary,
                            onStart = onBeginSliderEdit,
                            onChange = { v ->
                                onUpdate { it.copy(eqHighDb = v) }
                                onRecordAutoParam(AutomationEvaluator.channelEqHighParam(channel.id), (v + 15f) / 30f)
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionBox(title = "Filtre multimode", accent = palette.primary, modifier = Modifier.weight(1.3f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Switch(
                                checked = mixer.filterEnabled,
                                onCheckedChange = { onUpdate { m -> m.copy(filterEnabled = it) } },
                                colors = SwitchDefaults.colors(checkedTrackColor = palette.primary.copy(alpha = 0.6f), checkedThumbColor = palette.primary)
                            )
                            listOf("LP", "HP", "BP").forEach { mode ->
                                val selected = mixer.filterMode == mode
                                Box(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .height(48.dp)
                                        .padding(vertical = 6.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(if (selected) palette.primary.copy(alpha = 0.25f) else palette.surfaceElevated)
                                        .border(1.dp, if (selected) palette.primary else palette.borderSubtle, RoundedCornerShape(6.dp))
                                        .clickable { onUpdate { it.copy(filterMode = mode, filterEnabled = true) } }
                                        .padding(horizontal = 10.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(mode, style = MaterialTheme.typography.labelSmall.copy(color = if (selected) palette.primary else palette.textSecondary, fontWeight = FontWeight.Bold))
                                }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            val cutNorm = MixerMath.cutoffHzToNormalized(mixer.filterCutoffHz)
                            FxSliderCell(
                                label = "Fréquence",
                                valueText = if (mixer.filterCutoffHz >= 1000) "${"%.1f".format(mixer.filterCutoffHz / 1000f)} kHz" else "${mixer.filterCutoffHz.toInt()} Hz",
                                value = cutNorm,
                                range = 0f..1f,
                                color = palette.primary,
                                onStart = onBeginSliderEdit,
                                onChange = { n ->
                                    val hz = MixerMath.normalizedToCutoffHz(n)
                                    onUpdate { it.copy(filterCutoffHz = hz, filterEnabled = true) }
                                    onRecordAutoParam(AutomationEvaluator.channelCutoffParam(channel.id), n)
                                },
                                modifier = Modifier.weight(1f)
                            )
                            FxSliderCell(
                                label = "Résonance",
                                valueText = "${(mixer.filterResonance * 100).toInt()}%",
                                value = mixer.filterResonance,
                                range = 0f..0.92f,
                                color = palette.primary,
                                onStart = onBeginSliderEdit,
                                onChange = { v -> onUpdate { it.copy(filterResonance = v, filterEnabled = true) } },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    SectionBox(title = "Saturation & Envois", accent = palette.danger, modifier = Modifier.weight(1f)) {
                        FxSliderCell(
                            label = "Saturation",
                            valueText = "${(mixer.saturation * 100).toInt()}%",
                            value = mixer.saturation,
                            range = 0f..1f,
                            color = palette.danger,
                            onStart = onBeginSliderEdit,
                            onChange = { v ->
                                onUpdate { it.copy(saturation = v) }
                                onRecordAutoParam(AutomationEvaluator.channelSatParam(channel.id), v)
                            }
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FxSliderCell(
                                label = "Envoi Delay",
                                valueText = "${(mixer.sendDelay * 100).toInt()}%",
                                value = mixer.sendDelay,
                                range = 0f..1f,
                                color = palette.secondary,
                                onStart = onBeginSliderEdit,
                                onChange = { v ->
                                    onUpdate { it.copy(sendDelay = v) }
                                    onRecordAutoParam(AutomationEvaluator.channelSendDelayParam(channel.id), v)
                                },
                                modifier = Modifier.weight(1f)
                            )
                            FxSliderCell(
                                label = "Envoi Reverb",
                                valueText = "${(mixer.sendReverb * 100).toInt()}%",
                                value = mixer.sendReverb,
                                range = 0f..1f,
                                color = palette.primary,
                                onStart = onBeginSliderEdit,
                                onChange = { v ->
                                    onUpdate { it.copy(sendReverb = v) }
                                    onRecordAutoParam(AutomationEvaluator.channelSendReverbParam(channel.id), v)
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                SectionBox(title = "Compresseur & Sidechain", accent = palette.positive) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Switch(
                            checked = mixer.compEnabled,
                            onCheckedChange = { onUpdate { m -> m.copy(compEnabled = it) } },
                            colors = SwitchDefaults.colors(checkedTrackColor = palette.positive.copy(alpha = 0.5f), checkedThumbColor = palette.positive)
                        )
                        Text("Actif", style = MaterialTheme.typography.labelMedium.copy(color = palette.textPrimary))
                        Spacer(Modifier.width(8.dp))
                        Text("Source SC :", style = MaterialTheme.typography.labelSmall.copy(color = palette.textSecondary))
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            val scOptions = listOf<Pair<String?, String>>(null to "Aucune") +
                                allChannels.filter { it.id != channel.id }.map { it.id to it.drumType.shortLabel }
                            scOptions.forEach { (srcId, label) ->
                                val selected = mixer.sidechainSourceId == srcId
                                Box(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .height(48.dp)
                                        .padding(vertical = 6.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(if (selected) palette.positive.copy(alpha = 0.22f) else palette.surfaceElevated)
                                        .border(1.dp, if (selected) palette.positive else palette.borderSubtle, RoundedCornerShape(6.dp))
                                        .clickable {
                                            onUpdate {
                                                it.copy(
                                                    sidechainSourceId = srcId,
                                                    sidechainAmount = if (srcId != null && it.sidechainAmount < 0.05f) 0.55f else if (srcId == null) 0f else it.sidechainAmount
                                                )
                                            }
                                        }
                                        .padding(horizontal = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(label, style = MaterialTheme.typography.labelSmall.copy(color = if (selected) palette.positive else palette.textSecondary, fontWeight = FontWeight.Bold))
                                }
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FxSliderCell(
                            label = "Seuil",
                            valueText = "${mixer.compThresholdDb.roundToInt()} dB",
                            value = mixer.compThresholdDb,
                            range = -48f..0f,
                            color = palette.positive,
                            onStart = onBeginSliderEdit,
                            onChange = { v -> onUpdate { it.copy(compThresholdDb = v, compEnabled = true) } },
                            modifier = Modifier.weight(1f)
                        )
                        FxSliderCell(
                            label = "Ratio",
                            valueText = "${"%.1f".format(mixer.compRatio)}:1",
                            value = mixer.compRatio,
                            range = 1f..16f,
                            color = palette.positive,
                            onStart = onBeginSliderEdit,
                            onChange = { v -> onUpdate { it.copy(compRatio = v, compEnabled = true) } },
                            modifier = Modifier.weight(1f)
                        )
                        FxSliderCell(
                            label = "Attaque",
                            valueText = "${mixer.compAttackMs.roundToInt()} ms",
                            value = mixer.compAttackMs,
                            range = 1f..120f,
                            color = palette.positive,
                            onStart = onBeginSliderEdit,
                            onChange = { v -> onUpdate { it.copy(compAttackMs = v) } },
                            modifier = Modifier.weight(1f)
                        )
                        FxSliderCell(
                            label = "Relâche",
                            valueText = "${mixer.compReleaseMs.roundToInt()} ms",
                            value = mixer.compReleaseMs,
                            range = 20f..600f,
                            color = palette.positive,
                            onStart = onBeginSliderEdit,
                            onChange = { v -> onUpdate { it.copy(compReleaseMs = v) } },
                            modifier = Modifier.weight(1f)
                        )
                        FxSliderCell(
                            label = "Sidechain",
                            valueText = "${(mixer.sidechainAmount * 100).toInt()}%",
                            value = mixer.sidechainAmount,
                            range = 0f..1f,
                            color = palette.primary,
                            onStart = onBeginSliderEdit,
                            onChange = { v -> onUpdate { it.copy(sidechainAmount = v) } },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun SectionBox(
    title: String,
    accent: Color,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val palette = LocalStudioPalette.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(palette.surface)
            .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = title.uppercase(),
            style = MaterialTheme.typography.labelSmall.copy(
                color = accent,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp
            )
        )
        content()
    }
}

@Composable
internal fun FxSliderCell(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    color: Color,
    onStart: () -> Unit,
    onChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalStudioPalette.current
    var dragging by remember { mutableStateOf(false) }
    Column(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(color = palette.textSecondary, fontSize = 10.sp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelSmall.copy(
                    color = palette.textPrimary,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 10.sp
                )
            )
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = {
                if (!dragging) {
                    dragging = true
                    onStart()
                }
                onChange(it)
            },
            onValueChangeFinished = { dragging = false },
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = color,
                activeTrackColor = color,
                inactiveTrackColor = palette.border
            ),
            modifier = Modifier.minimumInteractiveComponentSize()
        )
    }
}
