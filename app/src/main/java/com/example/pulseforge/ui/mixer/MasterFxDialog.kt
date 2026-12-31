package com.example.pulseforge.ui.mixer

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.pulseforge.audio.AutomationEvaluator
import com.example.pulseforge.model.MasterFxData
import com.example.pulseforge.synth.MixerMath
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalStudioPalette
import kotlin.math.roundToInt

@Composable
internal fun MasterFxDialog(
    masterFx: MasterFxData,
    bpm: Float,
    masterGrDb: Float,
    onDismiss: () -> Unit,
    onBeginSliderEdit: () -> Unit,
    onUpdate: ((MasterFxData) -> MasterFxData) -> Unit,
    onRecordAutoParam: (String, Float) -> Unit
) {
    val palette = LocalStudioPalette.current
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .clip(RoundedCornerShape(16.dp))
                .border(1.5.dp, palette.primary.copy(alpha = 0.7f), RoundedCornerShape(16.dp)),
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
                    Text(
                        text = "Bus d'envoi & Master FX · ${bpm.roundToInt()} BPM · GR ${"%.1f".format(masterGrDb)} dB",
                        style = MaterialTheme.typography.titleMedium.copy(
                            color = palette.primary,
                            fontWeight = FontWeight.Bold
                        )
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, contentDescription = "Fermer", tint = palette.textPrimary)
                    }
                }

                SectionBox(title = "Bus Delay synchronisé au tempo", accent = palette.secondary) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Switch(
                            checked = masterFx.delayEnabled,
                            onCheckedChange = { onUpdate { m -> m.copy(delayEnabled = it) } },
                            colors = SwitchDefaults.colors(checkedTrackColor = palette.secondary.copy(alpha = 0.5f), checkedThumbColor = palette.secondary)
                        )
                        MasterFxData.DELAY_DIVISIONS.forEach { div ->
                            val selected = masterFx.delayDivision == div
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .height(48.dp)
                                    .padding(vertical = 6.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (selected) palette.secondary.copy(alpha = 0.24f) else palette.surfaceElevated)
                                    .border(1.dp, if (selected) palette.secondary else palette.borderSubtle, RoundedCornerShape(6.dp))
                                    .clickable { onUpdate { it.copy(delayDivision = div, delayEnabled = true) } }
                                    .padding(horizontal = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(div, style = MaterialTheme.typography.labelSmall.copy(color = if (selected) palette.secondary else palette.textSecondary, fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold))
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        FxSliderCell("Feedback", "${(masterFx.delayFeedback * 100).toInt()}%", masterFx.delayFeedback, 0f..0.88f, palette.secondary, onBeginSliderEdit,
                            { v -> onUpdate { it.copy(delayFeedback = v) } }, Modifier.weight(1f))
                        FxSliderCell("Tonalité LP", "${(masterFx.delayToneHz / 1000f).let { "%.1f".format(it) }} kHz", masterFx.delayToneHz, 400f..14000f, palette.secondary, onBeginSliderEdit,
                            { v -> onUpdate { it.copy(delayToneHz = v) } }, Modifier.weight(1f))
                        FxSliderCell("Mix Retour", "${(masterFx.delayMix * 100).toInt()}%", masterFx.delayMix, 0f..1f, palette.secondary, onBeginSliderEdit,
                            { v ->
                                onUpdate { it.copy(delayMix = v) }
                                onRecordAutoParam(AutomationEvaluator.TARGET_MASTER_DELAY_MIX, v)
                            }, Modifier.weight(1f))
                    }
                }

                SectionBox(title = "Bus Reverb stéréo", accent = palette.primary) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Switch(
                            checked = masterFx.reverbEnabled,
                            onCheckedChange = { onUpdate { m -> m.copy(reverbEnabled = it) } },
                            colors = SwitchDefaults.colors(checkedTrackColor = palette.primary.copy(alpha = 0.5f), checkedThumbColor = palette.primary)
                        )
                        FxSliderCell("Taille salle", "${(masterFx.reverbSize * 100).toInt()}%", masterFx.reverbSize, 0.05f..0.96f, palette.primary, onBeginSliderEdit,
                            { v -> onUpdate { it.copy(reverbSize = v) } }, Modifier.weight(1f))
                        FxSliderCell("Amortissement", "${(masterFx.reverbDamping * 100).toInt()}%", masterFx.reverbDamping, 0.05f..0.95f, palette.primary, onBeginSliderEdit,
                            { v -> onUpdate { it.copy(reverbDamping = v) } }, Modifier.weight(1f))
                        FxSliderCell("Mix Retour", "${(masterFx.reverbMix * 100).toInt()}%", masterFx.reverbMix, 0f..1f, palette.primary, onBeginSliderEdit,
                            { v ->
                                onUpdate { it.copy(reverbMix = v) }
                                onRecordAutoParam(AutomationEvaluator.TARGET_MASTER_REVERB_MIX, v)
                            }, Modifier.weight(1f))
                    }
                }

                SectionBox(title = "Traitement Master (avant limiteur)", accent = palette.positive) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Switch(
                            checked = masterFx.filterEnabled,
                            onCheckedChange = { onUpdate { m -> m.copy(filterEnabled = it) } },
                            colors = SwitchDefaults.colors(checkedTrackColor = palette.secondary.copy(alpha = 0.5f), checkedThumbColor = palette.secondary)
                        )
                        val normCut = MixerMath.cutoffHzToNormalized(masterFx.filterCutoffHz)
                        FxSliderCell(
                            label = "Filtre Master LP",
                            valueText = if (masterFx.filterCutoffHz >= 1000) "${"%.1f".format(masterFx.filterCutoffHz / 1000f)} kHz" else "${masterFx.filterCutoffHz.toInt()} Hz",
                            value = normCut,
                            range = 0f..1f,
                            color = palette.secondary,
                            onStart = onBeginSliderEdit,
                            onChange = { n ->
                                val hz = MixerMath.normalizedToCutoffHz(n)
                                onUpdate { it.copy(filterCutoffHz = hz, filterEnabled = true) }
                                onRecordAutoParam(AutomationEvaluator.TARGET_MASTER_CUTOFF, n)
                            },
                            modifier = Modifier.weight(1f)
                        )
                        FxSliderCell(
                            label = "Saturation Bus",
                            valueText = "${(masterFx.saturation * 100).toInt()}%",
                            value = masterFx.saturation,
                            range = 0f..1f,
                            color = palette.danger,
                            onStart = onBeginSliderEdit,
                            onChange = { v ->
                                onUpdate { it.copy(saturation = v) }
                                onRecordAutoParam(AutomationEvaluator.TARGET_MASTER_SATURATION, v)
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    HorizontalDivider(color = palette.borderSubtle)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Switch(
                            checked = masterFx.compEnabled,
                            onCheckedChange = { onUpdate { m -> m.copy(compEnabled = it) } },
                            colors = SwitchDefaults.colors(checkedTrackColor = palette.positive.copy(alpha = 0.5f), checkedThumbColor = palette.positive)
                        )
                        FxSliderCell("Seuil Bus", "${masterFx.compThresholdDb.roundToInt()} dB", masterFx.compThresholdDb, -48f..0f, palette.positive, onBeginSliderEdit,
                            { v -> onUpdate { it.copy(compThresholdDb = v, compEnabled = true) } }, Modifier.weight(1f))
                        FxSliderCell("Ratio Bus", "${"%.1f".format(masterFx.compRatio)}:1", masterFx.compRatio, 1f..16f, palette.positive, onBeginSliderEdit,
                            { v -> onUpdate { it.copy(compRatio = v, compEnabled = true) } }, Modifier.weight(1f))
                        FxSliderCell("Relâche", "${masterFx.compReleaseMs.roundToInt()} ms", masterFx.compReleaseMs, 20f..600f, palette.positive, onBeginSliderEdit,
                            { v -> onUpdate { it.copy(compReleaseMs = v) } }, Modifier.weight(1f))
                    }
                }
            }
        }
    }
}
