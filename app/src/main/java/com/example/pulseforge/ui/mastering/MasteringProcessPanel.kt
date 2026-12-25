package com.example.pulseforge.ui.mastering

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.pulseforge.mastering.EqChannelMode
import com.example.pulseforge.mastering.MasteringChain
import com.example.pulseforge.mastering.MasteringStylePreset
import com.example.ui.theme.ConsoleSlate
import com.example.ui.theme.CyberAmber
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.NeonCoral
import com.example.ui.theme.NeonMint
import com.example.ui.theme.RackBorder
import com.example.ui.theme.RackBorderSubtle
import com.example.ui.theme.RackSurface
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VoidBlack
import java.util.Locale

@Composable
fun MasteringStylesAndProcessTab(
    chain: MasteringChain,
    styles: List<MasteringStylePreset>,
    maxLimiterGrDb: Double,
    onApplyStyle: (MasteringStylePreset) -> Unit,
    onSaveCustomStyle: (String) -> Unit,
    onDeleteCustomStyle: (String) -> Unit,
    onUpdateChain: (recordUndo: Boolean, (MasteringChain) -> MasteringChain) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedEqIdx by remember { mutableIntStateOf(1) }
    var customStyleName by remember { mutableStateOf("") }

    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // 13 One-Tap Styles Strip + Custom Save
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(ConsoleSlate)
                .border(1.dp, RackBorder, RoundedCornerShape(10.dp))
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Styles « Master en un tap »", color = CyberAmber, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.weight(1f))
                Text(
                    "Intensité ${chain.intensity}/10",
                    color = ElectricCyan,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                styles.forEach { st ->
                    val sel = chain.styleId == st.id
                    Row(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .height(48.dp)
                            .padding(vertical = 4.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (sel) CyberAmber.copy(alpha = 0.22f) else RackSurface)
                            .border(1.dp, if (sel) CyberAmber else RackBorderSubtle, RoundedCornerShape(8.dp))
                            .clickable { onApplyStyle(st) }
                            .padding(horizontal = 10.dp)
                            .testTag("style_${st.id}"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(st.name, color = if (sel) CyberAmber else TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        if (st.isCustom) {
                            IconButton(onClick = { onDeleteCustomStyle(st.id) }) {
                                Icon(Icons.Filled.Delete, contentDescription = "Supprimer", tint = NeonCoral, modifier = Modifier.size(14.dp))
                            }
                        }
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Intensité (0–10)", color = TextSecondary, fontSize = 10.sp)
                Slider(
                    value = chain.intensity.toFloat(),
                    onValueChange = { v -> onUpdateChain(false) { it.copy(intensity = v.toInt().coerceIn(0, 10)) } },
                    valueRange = 0f..10f,
                    steps = 9,
                    colors = SliderDefaults.colors(thumbColor = CyberAmber, activeTrackColor = CyberAmber),
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = customStyleName,
                    onValueChange = { customStyleName = it.take(24) },
                    placeholder = { Text("Nom style", fontSize = 10.sp) },
                    singleLine = true,
                    modifier = Modifier.width(120.dp)
                )
                Button(
                    onClick = {
                        onSaveCustomStyle(customStyleName)
                        customStyleName = ""
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CyberAmber, contentColor = VoidBlack),
                    modifier = Modifier.height(48.dp)
                ) {
                    Icon(Icons.Filled.Add, contentDescription = "Enregistrer", modifier = Modifier.size(16.dp))
                }
            }
        }

        // Input Gain + Auto-Gain + Quick 3-Band EQ + Stereo / Mono Sub
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(ConsoleSlate)
                    .border(1.dp, RackBorder, RoundedCornerShape(10.dp))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text("Entrée & Auto-gain", color = ElectricCyan, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    Switch(
                        checked = chain.autoGainEnabled,
                        onCheckedChange = { en -> onUpdateChain(true) { it.copy(autoGainEnabled = en) } }
                    )
                }
                CompactSlider("Gain entrée", "${fmt1(chain.inputGainDb)} dB", chain.inputGainDb.toFloat(), -12f..12f, ElectricCyan) { v ->
                    onUpdateChain(false) { it.copy(inputGainDb = v.toDouble()) }
                }
                CompactSlider("Grave rapide", "${fmt1(chain.quickTone.lowDb)} dB", chain.quickTone.lowDb.toFloat(), -6f..6f, CyberAmber) { v ->
                    onUpdateChain(false) { it.copy(quickTone = it.quickTone.copy(lowDb = v.toDouble())) }
                }
                CompactSlider("Médium rapide", "${fmt1(chain.quickTone.midDb)} dB", chain.quickTone.midDb.toFloat(), -6f..6f, CyberAmber) { v ->
                    onUpdateChain(false) { it.copy(quickTone = it.quickTone.copy(midDb = v.toDouble())) }
                }
                CompactSlider("Aigu rapide", "${fmt1(chain.quickTone.highDb)} dB", chain.quickTone.highDb.toFloat(), -6f..6f, CyberAmber) { v ->
                    onUpdateChain(false) { it.copy(quickTone = it.quickTone.copy(highDb = v.toDouble())) }
                }
            }

            // 8-band Parametric + M/S + Dynamic EQ editor
            val band = chain.eqBands.getOrElse(selectedEqIdx) { chain.eqBands.first() }
            Column(
                modifier = Modifier
                    .weight(1.25f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(ConsoleSlate)
                    .border(1.dp, RackBorder, RoundedCornerShape(10.dp))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text("EQ 8 bandes (Stéréo / M-S / Dyn)", color = ElectricCyan, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    Text("${band.freqHz.toInt()} Hz", color = CyberAmber, fontFamily = JetBrainsMonoFontFamily, fontSize = 11.sp)
                }
                Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    chain.eqBands.forEachIndexed { idx, b ->
                        val sel = idx == selectedEqIdx
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .height(34.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (sel) ElectricCyan.copy(alpha = 0.22f) else RackSurface)
                                .border(1.dp, if (sel) ElectricCyan else RackBorderSubtle, RoundedCornerShape(6.dp))
                                .clickable { selectedEqIdx = idx }
                                .padding(horizontal = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("B${idx + 1}", color = if (sel) ElectricCyan else TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    EqChannelMode.entries.forEach { m ->
                        val sel = band.mode == m
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .height(32.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (sel) CyberAmber.copy(alpha = 0.22f) else RackSurface)
                                .border(1.dp, if (sel) CyberAmber else RackBorderSubtle, RoundedCornerShape(6.dp))
                                .clickable {
                                    onUpdateChain(true) { ch ->
                                        ch.copy(eqBands = ch.eqBands.mapIndexed { i, eb -> if (i == selectedEqIdx) eb.copy(mode = m) else eb })
                                    }
                                }
                                .padding(horizontal = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(m.label, color = if (sel) CyberAmber else TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                CompactSlider("Gain", "${fmt1(band.gainDb)} dB", band.gainDb.toFloat(), -12f..12f, ElectricCyan) { v ->
                    onUpdateChain(false) { ch ->
                        ch.copy(eqBands = ch.eqBands.mapIndexed { i, eb -> if (i == selectedEqIdx) eb.copy(gainDb = v.toDouble()) else eb })
                    }
                }
                CompactSlider("Tilt tonal", "${fmt1(chain.tiltAndMatch.tiltDb)} dB", chain.tiltAndMatch.tiltDb.toFloat(), -4f..4f, NeonMint) { v ->
                    onUpdateChain(false) { ch ->
                        ch.copy(tiltAndMatch = ch.tiltAndMatch.copy(tiltEnabled = kotlin.math.abs(v) > 0.05f, tiltDb = v.toDouble()))
                    }
                }
                CompactSlider("EQ dyn. plage", "${fmt1(band.dynamicRangeDb)} dB", band.dynamicRangeDb.toFloat(), -8f..0f, NeonCoral) { v ->
                    onUpdateChain(false) { ch ->
                        ch.copy(eqBands = ch.eqBands.mapIndexed { i, eb -> if (i == selectedEqIdx) eb.copy(dynamicRangeDb = v.toDouble()) else eb })
                    }
                }
            }
        }

        // Dynamics: Bus Comp (Parallel) + LR4 Multiband + Transient + Soft Clip + Lookahead True Peak Limiter
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(ConsoleSlate)
                    .border(1.dp, RackBorder, RoundedCornerShape(10.dp))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text("Dynamique & Multibande LR4", color = ElectricCyan, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                CompactSlider("Comp seuil", "${fmt1(chain.compressor.thresholdDb)} dB", chain.compressor.thresholdDb.toFloat(), -36f..-2f, ElectricCyan) { v ->
                    onUpdateChain(false) { it.copy(compressor = it.compressor.copy(thresholdDb = v.toDouble())) }
                }
                CompactSlider("Comp mix //", "${(chain.compressor.parallelMix * 100).toInt()} %", chain.compressor.parallelMix.toFloat(), 0f..1f, CyberAmber) { v ->
                    onUpdateChain(false) { it.copy(compressor = it.compressor.copy(parallelMix = v.toDouble())) }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text("Multibande LR4 (3 bandes)", color = TextSecondary, fontSize = 10.sp)
                    Switch(checked = chain.multiband.enabled, onCheckedChange = { en -> onUpdateChain(true) { it.copy(multiband = it.multiband.copy(enabled = en)) } })
                }
                CompactSlider("Transitoires atk", "${fmt1(chain.transient.attackAmount)}", chain.transient.attackAmount.toFloat(), -1f..1f, NeonMint) { v ->
                    onUpdateChain(false) { it.copy(transient = it.transient.copy(enabled = kotlin.math.abs(v) > 0.02f, attackAmount = v.toDouble())) }
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(ConsoleSlate)
                    .border(1.dp, RackBorder, RoundedCornerShape(10.dp))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text("Limiteur True Peak", color = CyberAmber, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    Text(
                        "GR max -${fmt1(maxLimiterGrDb)} dB",
                        color = if (maxLimiterGrDb > 4.0) NeonCoral else NeonMint,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                if (maxLimiterGrDb > 4.0) {
                    Text(
                        "Alerte : réduction > 4 dB (risque d'écrasement).",
                        color = NeonCoral,
                        fontSize = 10.sp
                    )
                }
                CompactSlider("Plafond TP", "${fmt1(chain.limiter.ceilingDbTp)} dBTP", chain.limiter.ceilingDbTp.toFloat(), -6f..-0.1f, NeonCoral) { v ->
                    onUpdateChain(false) { it.copy(limiter = it.limiter.copy(ceilingDbTp = v.toDouble())) }
                }
                CompactSlider("Soft Clipper", "${fmt1(chain.softClipper.driveDb)} dB", chain.softClipper.driveDb.toFloat(), 0f..8f, CyberAmber) { v ->
                    onUpdateChain(false) { it.copy(softClipper = it.softClipper.copy(enabled = v > 0.1f, driveDb = v.toDouble())) }
                }
                CompactSlider("Largeur stéréo", "${(chain.stereoWidth * 100).toInt()} %", chain.stereoWidth.toFloat(), 0.5f..1.5f, ElectricCyan) { v ->
                    onUpdateChain(false) { it.copy(stereoWidth = v.toDouble()) }
                }
                CompactSlider("Graves en mono", "${chain.monoSubHz.toInt()} Hz", chain.monoSubHz.toFloat(), 20f..220f, NeonMint) { v ->
                    onUpdateChain(false) { it.copy(monoSubHz = v.toDouble()) }
                }
            }
        }
    }
}

@Composable
private fun CompactSlider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    accent: Color,
    onChange: (Float) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = TextSecondary, fontSize = 10.sp)
            Text(valueText, color = TextPrimary, fontSize = 10.sp, fontFamily = JetBrainsMonoFontFamily)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent),
            modifier = Modifier.fillMaxWidth().height(26.dp)
        )
    }
}

private fun fmt1(v: Double): String = String.format(Locale.FRANCE, "%.1f", v)
