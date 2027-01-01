package com.example.pulseforge.ui.synth

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.pulseforge.model.ChannelData
import com.example.pulseforge.model.DrumType
import com.example.pulseforge.model.SynthParams
import com.example.pulseforge.synth.SynthPresets
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalStudioPalette
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.math.sin

val SYNTH_FACTORY_PRESET_NAMES = listOf("808 Sub", "Bass Punch", "Lead Cyber", "Pad Spatial", "Pluck Neon")
val WAVEFORM_OPTIONS = listOf("sine" to "Sin", "triangle" to "Tri", "saw" to "Scie", "square" to "Carré")
val EDITABLE_DRUM_TYPES = DrumType.entries.filter { it != DrumType.METRONOME }

fun loadModelSynthPreset(name: String): SynthParams {
    val p = SynthPresets.getPreset(name)
    return SynthParams(
        presetName = p.presetName, osc1Wave = p.osc1Wave, osc2Wave = p.osc2Wave, osc3Wave = p.osc3Wave,
        cutoffHz = p.cutoffHz, resonance = p.resonance,
        attackSec = p.attackSec, decaySec = p.decaySec, sustain = p.sustain, releaseSec = p.releaseSec
    )
}

@Composable
fun AdsrEnvelopeCanvas(params: SynthParams, accent: Color, modifier: Modifier = Modifier) {
    val palette = LocalStudioPalette.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(palette.background)
            .border(1.dp, palette.borderSubtle, RoundedCornerShape(12.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("ENVELOPPE ADSR", style = MaterialTheme.typography.labelSmall.copy(color = palette.textSecondary, fontWeight = FontWeight.Bold, letterSpacing = 1.sp))
            Text(
                "A ${(params.attackSec * 1000).roundToInt()}ms · D ${(params.decaySec * 1000).roundToInt()}ms · S ${(params.sustain * 100).roundToInt()}% · R ${(params.releaseSec * 1000).roundToInt()}ms",
                style = MaterialTheme.typography.labelSmall.copy(color = accent, fontFamily = JetBrainsMonoFontFamily, fontSize = 10.sp),
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
        }
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(86.dp)
                .semantics { contentDescription = "Courbe ADSR visuelle" }
        ) {
            val w = size.width
            val h = size.height
            val padX = 8f
            val padY = 8f
            val uw = (w - padX * 2).coerceAtLeast(1f)
            val uh = (h - padY * 2).coerceAtLeast(1f)
            val grid = palette.borderSubtle.copy(alpha = 0.5f)
            for (i in 1..3) {
                val gy = padY + uh * (i / 4f)
                drawLine(grid, Offset(padX, gy), Offset(w - padX, gy), 1f)
                val gx = padX + uw * (i / 4f)
                drawLine(grid, Offset(gx, padY), Offset(gx, h - padY), 1f)
            }
            val aN = (params.attackSec / 1.0f).coerceIn(0.03f, 1f)
            val dN = (params.decaySec / 1.2f).coerceIn(0.05f, 1f)
            val rN = (params.releaseSec / 1.5f).coerceIn(0.05f, 1f)
            val holdW = 0.45f
            val sum = aN + dN + holdW + rN
            val x0 = padX
            val x1 = x0 + uw * (aN / sum)
            val x2 = x1 + uw * (dN / sum)
            val x3 = x2 + uw * (holdW / sum)
            val x4 = padX + uw
            val yBot = padY + uh
            val yTop = padY
            val ySus = yBot - uh * params.sustain.coerceIn(0f, 1f)

            val strokePath = Path().apply {
                moveTo(x0, yBot)
                lineTo(x1, yTop)
                quadraticTo(x1 + (x2 - x1) * 0.25f, ySus, x2, ySus)
                lineTo(x3, ySus)
                quadraticTo(x3 + (x4 - x3) * 0.3f, yBot, x4, yBot)
            }
            val fillPath = Path().apply {
                addPath(strokePath)
                lineTo(x4, yBot); lineTo(x0, yBot); close()
            }
            drawPath(fillPath, Brush.verticalGradient(listOf(accent.copy(alpha = 0.38f), Color.Transparent), yTop, yBot))
            drawPath(strokePath, accent, style = Stroke(width = 3.5f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            listOf(Offset(x1, yTop), Offset(x2, ySus), Offset(x3, ySus), Offset(x4, yBot)).forEach { pt ->
                drawCircle(palette.background, radius = 6f, center = pt)
                drawCircle(accent, radius = 4f, center = pt)
            }
        }
    }
}

@Composable
fun FilterCurveCanvas(cutoffHz: Float, resonance: Float, accent: Color, modifier: Modifier = Modifier) {
    val palette = LocalStudioPalette.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(palette.background)
            .border(1.dp, palette.borderSubtle, RoundedCornerShape(12.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("FILTRE SVF PASSE-BAS", style = MaterialTheme.typography.labelSmall.copy(color = palette.textSecondary, fontWeight = FontWeight.Bold, letterSpacing = 1.sp))
            val fcLabel = if (cutoffHz >= 1000f) "${"%.1f".format(cutoffHz / 1000f)} kHz" else "${cutoffHz.roundToInt()} Hz"
            Text("$fcLabel · Q ${(resonance * 100).roundToInt()}%", style = MaterialTheme.typography.labelSmall.copy(color = accent, fontFamily = JetBrainsMonoFontFamily, fontSize = 10.sp))
        }
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(86.dp)
                .semantics { contentDescription = "Courbe de réponse du filtre passe-bas" }
        ) {
            val w = size.width
            val h = size.height
            val padX = 8f
            val padY = 8f
            val uw = (w - padX * 2).coerceAtLeast(1f)
            val uh = (h - padY * 2).coerceAtLeast(1f)
            val grid = palette.borderSubtle.copy(alpha = 0.5f)
            for (i in 1..3) {
                val gy = padY + uh * (i / 4f)
                drawLine(grid, Offset(padX, gy), Offset(w - padX, gy), 1f)
            }
            val minLog = ln(60.0)
            val maxLog = ln(18000.0)
            val fcLog = ln(cutoffHz.coerceIn(80f, 18000f).toDouble())
            val fcNorm = ((fcLog - minLog) / (maxLog - minLog)).toFloat().coerceIn(0f, 1f)
            val resBoost = resonance.coerceIn(0.05f, 0.9f) * 0.42f
            val steps = 48
            val strokePath = Path()
            for (i in 0..steps) {
                val t = i.toFloat() / steps
                val diff = t - fcNorm
                val peak = resBoost * exp((-diff * diff / 0.0045f).toDouble()).toFloat()
                val roll = if (diff <= 0f) 0f else (diff * 2.15f).coerceAtMost(0.92f)
                val amp = (0.58f + peak - roll).coerceIn(0.03f, 0.96f)
                val px = padX + uw * t
                val py = padY + uh * (1f - amp)
                if (i == 0) strokePath.moveTo(px, py) else strokePath.lineTo(px, py)
            }
            val yBot = padY + uh
            val fillPath = Path().apply {
                addPath(strokePath); lineTo(padX + uw, yBot); lineTo(padX, yBot); close()
            }
            drawPath(fillPath, Brush.verticalGradient(listOf(accent.copy(alpha = 0.34f), Color.Transparent), padY, yBot))
            drawPath(strokePath, accent, style = Stroke(width = 3.5f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            val markerX = padX + uw * fcNorm
            drawLine(accent.copy(alpha = 0.5f), Offset(markerX, padY), Offset(markerX, yBot), 1.5f)
        }
    }
}

@Composable
fun DrumEnvelopeCanvas(pitchSemitones: Float, decayScale: Float, accent: Color, modifier: Modifier = Modifier) {
    val palette = LocalStudioPalette.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(palette.background)
            .border(1.dp, palette.borderSubtle, RoundedCornerShape(12.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("TRANSIENT & DÉCLIN", style = MaterialTheme.typography.labelSmall.copy(color = palette.textSecondary, fontWeight = FontWeight.Bold, letterSpacing = 1.sp))
            val sign = if (pitchSemitones >= 0f) "+" else ""
            Text("$sign${pitchSemitones.roundToInt()} dt · ${(decayScale * 100).roundToInt()}%", style = MaterialTheme.typography.labelSmall.copy(color = accent, fontFamily = JetBrainsMonoFontFamily, fontSize = 10.sp))
        }
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(82.dp)
                .semantics { contentDescription = "Aperçu de forme d'onde batterie" }
        ) {
            val w = size.width
            val h = size.height
            val midY = h / 2f
            drawLine(palette.borderSubtle.copy(alpha = 0.6f), Offset(0f, midY), Offset(w, midY), 1f)
            val freqFactor = 3.5f + ((pitchSemitones + 12f) / 24f) * 9.5f
            val decayRate = (5.2f / decayScale.coerceIn(0.35f, 2.5f)).coerceIn(1.2f, 12f)
            val path = Path()
            val samples = 96
            for (i in 0..samples) {
                val t = i.toFloat() / samples
                val env = exp((-decayRate * t).toDouble()).toFloat()
                val cy = midY - sin(t * freqFactor * Math.PI * 2.0).toFloat() * env * (h * 0.42f)
                val cx = w * t
                if (i == 0) path.moveTo(cx, cy) else path.lineTo(cx, cy)
            }
            drawPath(path, accent, style = Stroke(width = 3f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

@Composable
fun OscillatorWaveSelector(label: String, selected: String, accent: Color, testTagPrefix: String, onSelect: (String) -> Unit) {
    val palette = LocalStudioPalette.current
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall.copy(color = palette.textSecondary, fontWeight = FontWeight.Bold))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            WAVEFORM_OPTIONS.forEach { (key, shortLabel) ->
                val isSelected = selected.equals(key, ignoreCase = true)
                val strokeColor = if (isSelected) accent else palette.textSecondary
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isSelected) accent.copy(alpha = 0.18f) else palette.background)
                        .border(if (isSelected) 1.5.dp else 1.dp, if (isSelected) accent else palette.borderSubtle, RoundedCornerShape(10.dp))
                        .clickable { onSelect(key) }
                        .testTag("${testTagPrefix}_$key")
                        .padding(horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Canvas(modifier = Modifier.size(width = 20.dp, height = 14.dp)) {
                        val p = Path()
                        val w = size.width; val h = size.height; val m = h / 2f
                        when (key) {
                            "sine" -> {
                                p.moveTo(0f, m)
                                p.cubicTo(w * 0.25f, 0f, w * 0.25f, 0f, w * 0.5f, m)
                                p.cubicTo(w * 0.75f, h, w * 0.75f, h, w, m)
                            }
                            "triangle" -> {
                                p.moveTo(0f, m); p.lineTo(w * 0.25f, 1f); p.lineTo(w * 0.75f, h - 1f); p.lineTo(w, m)
                            }
                            "saw" -> {
                                p.moveTo(0f, h - 1f); p.lineTo(w * 0.5f, 1f); p.lineTo(w * 0.5f, h - 1f); p.lineTo(w, 1f)
                            }
                            else -> {
                                p.moveTo(0f, h - 1f); p.lineTo(0f, 1f); p.lineTo(w * 0.5f, 1f); p.lineTo(w * 0.5f, h - 1f); p.lineTo(w, h - 1f)
                            }
                        }
                        drawPath(p, strokeColor, style = Stroke(width = 2.2f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                    }
                    Spacer(Modifier.width(4.dp))
                    Text(shortLabel, style = MaterialTheme.typography.labelSmall.copy(color = if (isSelected) accent else palette.textPrimary, fontWeight = FontWeight.Bold, fontSize = 11.sp), maxLines = 1)
                }
            }
        }
    }
}

@Composable
fun LabeledDspSlider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    accent: Color,
    testTag: String,
    onBeginEdit: () -> Unit,
    onValueChange: (Float) -> Unit
) {
    val palette = LocalStudioPalette.current
    var dragStarted by remember { mutableStateOf(false) }
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.labelSmall.copy(color = palette.textSecondary, fontWeight = FontWeight.SemiBold))
            Text(valueText, style = MaterialTheme.typography.labelSmall.copy(color = accent, fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold))
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = {
                if (!dragStarted) {
                    dragStarted = true
                    onBeginEdit()
                }
                onValueChange(it)
            },
            onValueChangeFinished = { dragStarted = false },
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = accent,
                activeTrackColor = accent,
                inactiveTrackColor = palette.borderSubtle
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag(testTag)
        )
    }
}

@Composable
fun SynthMiniKeyboard(accent: Color, onNotePress: (Int) -> Unit) {
    val palette = LocalStudioPalette.current
    val whiteNotes = listOf(60 to "Do", 62 to "Ré", 64 to "Mi", 65 to "Fa", 67 to "Sol", 69 to "La", 71 to "Si", 72 to "Do+")
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("CLAVIER D'ÉCOUTE (DO4 – DO5)", style = MaterialTheme.typography.labelSmall.copy(color = palette.textSecondary, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            whiteNotes.forEach { (midi, noteLabel) ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(56.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(palette.surface)
                        .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                        .clickable { onNotePress(midi) }
                        .testTag("synth_key_$midi"),
                    contentAlignment = Alignment.BottomCenter
                ) {
                    Text(
                        noteLabel,
                        style = MaterialTheme.typography.labelSmall.copy(color = palette.textPrimary, fontWeight = FontWeight.Bold, fontSize = 10.sp),
                        modifier = Modifier.padding(bottom = 6.dp),
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
fun SynthChannelEditorBody(
    channel: ChannelData,
    onUpdateSynth: (SynthParams) -> Unit,
    onUpdateVolume: (Float) -> Unit,
    onUpdatePan: (Float) -> Unit,
    onBeginEdit: () -> Unit,
    onNotePress: (Int) -> Unit
) {
    val palette = LocalStudioPalette.current
    val accent = Color(channel.colorHex)
    val params = channel.synthParams ?: loadModelSynthPreset("Lead Cyber")

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            SYNTH_FACTORY_PRESET_NAMES.forEach { presetName ->
                val active = params.presetName.equals(presetName, ignoreCase = true)
                Box(
                    modifier = Modifier
                        .height(48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (active) accent.copy(alpha = 0.22f) else palette.background)
                        .border(if (active) 1.5.dp else 1.dp, if (active) accent else palette.borderSubtle, RoundedCornerShape(10.dp))
                        .clickable {
                            onBeginEdit()
                            onUpdateSynth(loadModelSynthPreset(presetName))
                        }
                        .testTag("synth_preset_${presetName.lowercase().replace(' ', '_')}")
                        .padding(horizontal = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(presetName, style = MaterialTheme.typography.labelSmall.copy(color = if (active) accent else palette.textPrimary, fontWeight = FontWeight.Bold))
                }
            }
        }

        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            if (maxWidth >= 520.dp) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AdsrEnvelopeCanvas(params, accent, Modifier.weight(1f))
                    FilterCurveCanvas(params.cutoffHz, params.resonance, accent, Modifier.weight(1f))
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AdsrEnvelopeCanvas(params, accent, Modifier.fillMaxWidth())
                    FilterCurveCanvas(params.cutoffHz, params.resonance, accent, Modifier.fillMaxWidth())
                }
            }
        }

        OscillatorWaveSelector("OSC 1 (Principal)", params.osc1Wave, accent, "osc1") { onBeginEdit(); onUpdateSynth(params.copy(osc1Wave = it, presetName = "Custom")) }
        OscillatorWaveSelector("OSC 2 (Désaccordé)", params.osc2Wave, accent, "osc2") { onBeginEdit(); onUpdateSynth(params.copy(osc2Wave = it, presetName = "Custom")) }
        OscillatorWaveSelector("OSC 3 (Sub -1 oct.)", params.osc3Wave, accent, "osc3") { onBeginEdit(); onUpdateSynth(params.copy(osc3Wave = it, presetName = "Custom")) }

        LabeledDspSlider(
            "Fréquence de coupure",
            if (params.cutoffHz >= 1000f) "${"%.1f".format(params.cutoffHz / 1000f)} kHz" else "${params.cutoffHz.roundToInt()} Hz",
            params.cutoffHz, 80f..18000f, accent, "synth_cutoff_slider", onBeginEdit
        ) { onUpdateSynth(params.copy(cutoffHz = it, presetName = "Custom")) }

        LabeledDspSlider(
            "Résonance (Q)", "${(params.resonance * 100).roundToInt()} %",
            params.resonance, 0.05f..0.9f, accent, "synth_res_slider", onBeginEdit
        ) { onUpdateSynth(params.copy(resonance = it, presetName = "Custom")) }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.weight(1f)) {
                LabeledDspSlider("Attaque", "${(params.attackSec * 1000).roundToInt()} ms", params.attackSec, 0.002f..1.0f, accent, "synth_attack_slider", onBeginEdit) {
                    onUpdateSynth(params.copy(attackSec = it, presetName = "Custom"))
                }
            }
            Box(Modifier.weight(1f)) {
                LabeledDspSlider("Déclin", "${(params.decaySec * 1000).roundToInt()} ms", params.decaySec, 0.02f..1.2f, accent, "synth_decay_slider", onBeginEdit) {
                    onUpdateSynth(params.copy(decaySec = it, presetName = "Custom"))
                }
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.weight(1f)) {
                LabeledDspSlider("Maintien", "${(params.sustain * 100).roundToInt()} %", params.sustain, 0f..1f, accent, "synth_sustain_slider", onBeginEdit) {
                    onUpdateSynth(params.copy(sustain = it, presetName = "Custom"))
                }
            }
            Box(Modifier.weight(1f)) {
                LabeledDspSlider("Relâche", "${(params.releaseSec * 1000).roundToInt()} ms", params.releaseSec, 0.02f..1.5f, accent, "synth_release_slider", onBeginEdit) {
                    onUpdateSynth(params.copy(releaseSec = it, presetName = "Custom"))
                }
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.weight(1f)) {
                LabeledDspSlider("Volume", "${(channel.volume * 100).roundToInt()} %", channel.volume, 0f..1.25f, accent, "channel_vol_slider", onBeginEdit, onUpdateVolume)
            }
            Box(Modifier.weight(1f)) {
                val pTxt = when { channel.pan < -0.04f -> "G ${(-channel.pan * 100).roundToInt()}"; channel.pan > 0.04f -> "D ${(channel.pan * 100).roundToInt()}"; else -> "C" }
                LabeledDspSlider("Pan", pTxt, channel.pan, -1f..1f, accent, "channel_pan_slider", onBeginEdit, onUpdatePan)
            }
        }

        SynthMiniKeyboard(accent = accent, onNotePress = onNotePress)
    }
}

@Composable
fun DrumChannelEditorBody(
    channel: ChannelData,
    onUpdateDrumType: (DrumType) -> Unit,
    onUpdatePitch: (Float) -> Unit,
    onUpdateDecay: (Float) -> Unit,
    onUpdateVolume: (Float) -> Unit,
    onUpdatePan: (Float) -> Unit,
    onResetTuning: () -> Unit,
    onBeginEdit: () -> Unit,
    onAudition: () -> Unit
) {
    val palette = LocalStudioPalette.current
    val accent = Color(channel.colorHex)

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("TYPE DE PERCUSSION", style = MaterialTheme.typography.labelSmall.copy(color = palette.textSecondary, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp))
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            EDITABLE_DRUM_TYPES.forEach { dt ->
                val selected = channel.drumType == dt
                Box(
                    modifier = Modifier
                        .height(48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (selected) accent.copy(alpha = 0.22f) else palette.background)
                        .border(if (selected) 1.5.dp else 1.dp, if (selected) accent else palette.borderSubtle, RoundedCornerShape(10.dp))
                        .clickable { onBeginEdit(); onUpdateDrumType(dt) }
                        .testTag("drum_type_${dt.name.lowercase()}")
                        .padding(horizontal = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(dt.displayName, style = MaterialTheme.typography.labelSmall.copy(color = if (selected) accent else palette.textPrimary, fontWeight = FontWeight.Bold))
                }
            }
        }

        DrumEnvelopeCanvas(channel.pitchSemitones, channel.decayScale, accent, Modifier.fillMaxWidth())

        LabeledDspSlider(
            "Accordage (Pitch)", "${if (channel.pitchSemitones >= 0f) "+" else ""}${channel.pitchSemitones.roundToInt()} demi-tons",
            channel.pitchSemitones, -12f..12f, accent, "drum_pitch_slider", onBeginEdit, onUpdatePitch
        )
        LabeledDspSlider(
            "Déclin (Decay)", "${(channel.decayScale * 100).roundToInt()} %",
            channel.decayScale, 0.35f..2.5f, accent, "drum_decay_slider", onBeginEdit, onUpdateDecay
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.weight(1f)) {
                LabeledDspSlider("Volume", "${(channel.volume * 100).roundToInt()} %", channel.volume, 0f..1.25f, accent, "drum_vol_slider", onBeginEdit, onUpdateVolume)
            }
            Box(Modifier.weight(1f)) {
                val pTxt = when { channel.pan < -0.04f -> "G ${(-channel.pan * 100).roundToInt()}"; channel.pan > 0.04f -> "D ${(channel.pan * 100).roundToInt()}"; else -> "C" }
                LabeledDspSlider("Pan", pTxt, channel.pan, -1f..1f, accent, "drum_pan_slider", onBeginEdit, onUpdatePan)
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = { onBeginEdit(); onResetTuning() },
                modifier = Modifier.height(52.dp).testTag("drum_reset_tuning_button")
            ) {
                Icon(Icons.Filled.RestartAlt, contentDescription = null, tint = palette.textPrimary, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Neutre", color = palette.textPrimary)
            }
            Button(
                onClick = onAudition,
                colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = palette.background),
                modifier = Modifier.weight(1f).height(52.dp).testTag("drum_audition_pad_button")
            ) {
                Icon(Icons.Filled.GraphicEq, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Écouter ${channel.name}", fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
