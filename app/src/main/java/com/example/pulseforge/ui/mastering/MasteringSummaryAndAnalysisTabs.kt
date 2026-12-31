package com.example.pulseforge.ui.mastering

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.pulseforge.mastering.DiagnosticIssue
import com.example.pulseforge.mastering.DiagnosticSeverity
import com.example.pulseforge.mastering.MasteringAnalysis
import com.example.pulseforge.mastering.MasteringTarget
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalStudioPalette
import java.util.Locale

@Composable
internal fun MasteringEmptyState(
    onAnalyzeMaster: () -> Unit,
    onImport: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalStudioPalette.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(palette.console)
            .border(1.dp, palette.border, RoundedCornerShape(12.dp))
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(Icons.Filled.GraphicEq, contentDescription = null, tint = palette.primary, modifier = Modifier.size(40.dp))
        Spacer(Modifier.height(8.dp))
        Text(
            text = "Module Mastering — Analyse ITU-R BS.1770-5",
            style = MaterialTheme.typography.titleMedium.copy(color = palette.textPrimary, fontWeight = FontWeight.Bold)
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = "Analyse non destructive par blocs : loudness intégré, true peak 4×, spectre tiers d'octave, stéréo M/S, défauts et diagnostic par rapport à -14 LUFS / -1 dBTP.",
            style = MaterialTheme.typography.bodySmall.copy(color = palette.textSecondary)
        )
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = onAnalyzeMaster,
                colors = ButtonDefaults.buttonColors(containerColor = palette.primary, contentColor = palette.background),
                modifier = Modifier.height(48.dp)
            ) {
                Text("Analyser le Master", fontWeight = FontWeight.Bold)
            }
            Button(
                onClick = onImport,
                colors = ButtonDefaults.buttonColors(containerColor = palette.surfaceElevated, contentColor = palette.secondary),
                modifier = Modifier.height(48.dp).border(1.dp, palette.secondary, RoundedCornerShape(24.dp))
            ) {
                Text("Importer un fichier", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
internal fun SummaryTab(analysis: MasteringAnalysis, target: MasteringTarget) {
    val palette = LocalStudioPalette.current
    val l = analysis.loudness
    val lv = analysis.levels
    val m = analysis.music
    val lufsAccent = when {
        kotlin.math.abs(l.integratedLufs - target.integratedLufs) <= 1.5 -> palette.positive
        l.integratedLufs > target.integratedLufs + 2.5 -> palette.danger
        else -> palette.secondary
    }
    val tpAccent = if (lv.truePeakDbTp <= target.maxTruePeakDbTp + 0.1) palette.positive else palette.danger

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            MetricCard("Loudness intégré", "${fmt1(l.integratedLufs)} LUFS", "Cible ${fmt1(target.integratedLufs)}", lufsAccent, Modifier.weight(1f))
            MetricCard("True Peak (4×)", "${fmt2(lv.truePeakDbTp)} dBTP", "Max ${fmt1(target.maxTruePeakDbTp)}", tpAccent, Modifier.weight(1f))
            MetricCard("LRA (Tech 3342)", "${fmt1(l.lraLu)} LU", "Dynamique", palette.primary, Modifier.weight(1f))
            MetricCard("RMS / Crête", "${fmt1(lv.rmsDb)} dB", "Facteur ${fmt1(lv.crestFactorDb)} dB", palette.secondary, Modifier.weight(1f))
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            MetricCard("Momentané max", "${fmt1(l.momentaryMaxLufs)} LUFS", "400 ms", palette.primary, Modifier.weight(1f))
            MetricCard("Court terme max", "${fmt1(l.shortTermMaxLufs)} LUFS", "3 s", palette.secondary, Modifier.weight(1f))
            MetricCard("PLR / PSR", "${fmt1(lv.plrDb)} / ${fmt1(lv.psrDb)} dB", "Marge ${fmt1(lv.headroomDb)} dB", if (lv.plrDb >= 8.0) palette.positive else palette.danger, Modifier.weight(1f))
            MetricCard("BPM / Tonalité", if (m.estimatedBpm > 0) "${m.estimatedBpm.toInt()} BPM" else "—", m.estimatedKey, palette.textPrimary, Modifier.weight(1f))
        }
        LoudnessCurveChart(
            loudness = l,
            targetLufs = target.integratedLufs,
            modifier = Modifier.fillMaxWidth().height(150.dp)
        )
        if (m.sections.isNotEmpty()) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                m.sections.forEach { sec ->
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(palette.surface)
                            .border(1.dp, palette.borderSubtle, RoundedCornerShape(8.dp))
                            .padding(8.dp)
                    ) {
                        Text(sec.label, color = palette.primary, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        Text(
                            "${fmt1(sec.startSec)}s–${fmt1(sec.endSec)}s · ${fmt1(sec.rmsDb)} dB",
                            color = palette.textMuted,
                            fontSize = 9.sp,
                            fontFamily = JetBrainsMonoFontFamily,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun SpectrumTab(analysis: MasteringAnalysis) {
    val palette = LocalStudioPalette.current
    val sp = analysis.spectrum
    Row(modifier = Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(modifier = Modifier.weight(1.4f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            SpectrumAnalyzerCanvas(sp, modifier = Modifier.weight(1f).fillMaxWidth())
            SpectrogramCanvas(sp, modifier = Modifier.weight(0.75f).fillMaxWidth())
        }
        Column(
            modifier = Modifier
                .weight(0.85f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(10.dp))
                .background(palette.console)
                .border(1.dp, palette.border, RoundedCornerShape(10.dp))
                .verticalScroll(rememberScrollState())
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                "Équilibre spectral",
                style = MaterialTheme.typography.labelLarge.copy(color = palette.primary, fontWeight = FontWeight.Bold)
            )
            Text(
                "Centroïde ${sp.centroidHz.toInt()} Hz · Pente ${fmt1(sp.slopeDbPerOct)} dB/oct",
                color = palette.textMuted,
                fontSize = 10.sp,
                fontFamily = JetBrainsMonoFontFamily
            )
            fun norm(db: Double): Float = ((db + 60.0) / 54.0).coerceIn(0.0, 1.0).toFloat()
            LabeledBarMeter("Sub (20–60)", "${fmt1(sp.subDb)} dB", norm(sp.subDb), palette.primary)
            LabeledBarMeter("Grave (60–200)", "${fmt1(sp.bassDb)} dB", norm(sp.bassDb), palette.primary)
            LabeledBarMeter("Boue (200–500)", "${fmt1(sp.mudDb)} dB", norm(sp.mudDb), palette.secondary)
            LabeledBarMeter("Médium (0.5–2k)", "${fmt1(sp.midDb)} dB", norm(sp.midDb), palette.positive)
            LabeledBarMeter("Dureté (2–5k)", "${fmt1(sp.harshnessDb)} dB", norm(sp.harshnessDb), palette.secondary)
            LabeledBarMeter("Sibilance (5–9k)", "${fmt1(sp.sibilanceDb)} dB", norm(sp.sibilanceDb), palette.danger)
            LabeledBarMeter("Air (9–20k)", "${fmt1(sp.airDb)} dB", norm(sp.airDb), palette.primary)

            if (sp.resonances.isNotEmpty()) {
                Text("Résonances saillantes", color = palette.secondary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                sp.resonances.forEach { r ->
                    Text(
                        "• ${r.freqHz.toInt()} Hz (+${fmt1(r.prominenceDb)} dB)",
                        color = palette.textPrimary,
                        fontSize = 10.sp,
                        fontFamily = JetBrainsMonoFontFamily
                    )
                }
            }
        }
    }
}

@Composable
internal fun StereoTab(analysis: MasteringAnalysis) {
    val palette = LocalStudioPalette.current
    val st = analysis.stereo
    Row(modifier = Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        GoniometerCanvas(st, modifier = Modifier.weight(1f).fillMaxHeight())
        Column(
            modifier = Modifier
                .weight(1.2f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(10.dp))
                .background(palette.console)
                .border(1.dp, palette.border, RoundedCornerShape(10.dp))
                .verticalScroll(rememberScrollState())
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CorrelationBar(st.correlation)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                MetricCard("Mid", "${fmt1(st.midDb)} dB", "Centre", palette.secondary, Modifier.weight(1f))
                MetricCard("Side", "${fmt1(st.sideDb)} dB", "Côtés", palette.primary, Modifier.weight(1f))
                MetricCard("Perte mono", "${fmt1(st.monoLossDb)} dB", "Sommation", if (st.monoLossDb > -3.0) palette.positive else palette.danger, Modifier.weight(1f))
            }
            Text("Largeur stéréo par bande", color = palette.primary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            LabeledBarMeter("Sub (< 80 Hz)", "${(st.widthSub * 100).toInt()} %", st.widthSub.toFloat(), if (st.widthSub < 0.3) palette.positive else palette.secondary)
            LabeledBarMeter("Grave (80–250 Hz)", "${(st.widthLow * 100).toInt()} %", st.widthLow.toFloat(), palette.primary)
            LabeledBarMeter("Médium (250–4k Hz)", "${(st.widthMid * 100).toInt()} %", st.widthMid.toFloat(), palette.primary)
            LabeledBarMeter("Aigu (> 4 kHz)", "${(st.widthHigh * 100).toInt()} %", st.widthHigh.toFloat(), palette.secondary)
        }
    }
}

@Composable
internal fun DefectsTab(analysis: MasteringAnalysis) {
    val palette = LocalStudioPalette.current
    val d = analysis.defects
    val lv = analysis.levels
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            MetricCard("Bruit de fond", "${fmt1(d.noiseFloorDb)} dB", "5 % plus bas", palette.primary, Modifier.weight(1f))
            MetricCard("SNR estimé", "${fmt1(d.estimatedSnrDb)} dB", "Signal / Bruit", if (d.estimatedSnrDb >= 45.0) palette.positive else palette.secondary, Modifier.weight(1f))
            MetricCard("Écrêtages", "${lv.clippedSamples}", "Échantillons", if (lv.clippedSamples == 0L) palette.positive else palette.danger, Modifier.weight(1f))
            MetricCard("Clics", "${d.clickCount}", "Impulsions", if (d.clickCount <= 2L) palette.positive else palette.danger, Modifier.weight(1f))
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            MetricCard("Ronflement 50 Hz", "+${fmt1(d.hum50HzProminenceDb)} dB", "Avec harmoniques", if (d.hum50HzProminenceDb < 10.0) palette.positive else palette.danger, Modifier.weight(1f))
            MetricCard("Ronflement 60 Hz", "+${fmt1(d.hum60HzProminenceDb)} dB", "Avec harmoniques", if (d.hum60HzProminenceDb < 10.0) palette.positive else palette.danger, Modifier.weight(1f))
            MetricCard("Offset DC (G/D)", "${fmt3(lv.dcOffsetLeft)} / ${fmt3(lv.dcOffsetRight)}", "Symétrie", if (kotlin.math.abs(lv.dcOffsetLeft) < 0.005 && kotlin.math.abs(lv.dcOffsetRight) < 0.005) palette.positive else palette.secondary, Modifier.weight(1f))
            MetricCard("Silences", "${d.silences.size}", "Déb. ${fmt1(d.leadingSilenceSec)}s / Fin ${fmt1(d.trailingSilenceSec)}s", palette.textPrimary, Modifier.weight(1f))
        }
    }
}

@Composable
internal fun DiagnosticsTab(
    analysis: MasteringAnalysis,
    onSelectIssue: (DiagnosticIssue) -> Unit
) {
    val palette = LocalStudioPalette.current
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        items(analysis.diagnostics, key = { it.id }) { issue ->
            val color = when (issue.severity) {
                DiagnosticSeverity.CRITICAL -> palette.danger
                DiagnosticSeverity.WARNING -> palette.secondary
                DiagnosticSeverity.INFO -> palette.secondary
                DiagnosticSeverity.OK -> palette.positive
            }
            val icon = when (issue.severity) {
                DiagnosticSeverity.CRITICAL -> Icons.Filled.Error
                DiagnosticSeverity.WARNING -> Icons.Filled.Warning
                DiagnosticSeverity.INFO -> Icons.Filled.Info
                DiagnosticSeverity.OK -> Icons.Filled.CheckCircle
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(palette.console)
                    .border(1.dp, color.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
                    .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(icon, contentDescription = issue.severity.label, tint = color, modifier = Modifier.size(22.dp))
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(issue.title, color = palette.textPrimary, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
                        if (issue.isMixIssue) {
                            Text(
                                "MIX",
                                color = palette.secondary,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(palette.secondary.copy(alpha = 0.16f))
                                    .padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                    }
                    Text(issue.explanation, color = palette.textSecondary, style = MaterialTheme.typography.bodySmall)
                    Text(
                        "Mesuré : ${issue.numericValue}  ·  Cible : ${issue.targetValue}  ·  Module : ${issue.recommendedModule}",
                        color = color,
                        fontSize = 10.sp,
                        fontFamily = JetBrainsMonoFontFamily
                    )
                }
                if (issue.severity != DiagnosticSeverity.OK) {
                    Button(
                        onClick = { onSelectIssue(issue) },
                        colors = ButtonDefaults.buttonColors(containerColor = color.copy(alpha = 0.2f), contentColor = color),
                        modifier = Modifier.height(48.dp).testTag("diag_fix_${issue.id}")
                    ) {
                        Icon(Icons.Filled.Build, contentDescription = "Corriger", modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Corriger", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
internal fun DiagnosticFixDialog(issue: DiagnosticIssue, onDismiss: () -> Unit) {
    val palette = LocalStudioPalette.current
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .clip(RoundedCornerShape(16.dp))
                .border(1.5.dp, palette.primary.copy(alpha = 0.7f), RoundedCornerShape(16.dp)),
            color = palette.console
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(issue.title, style = MaterialTheme.typography.titleMedium.copy(color = palette.primary, fontWeight = FontWeight.Bold))
                Text(issue.explanation, style = MaterialTheme.typography.bodySmall.copy(color = palette.textPrimary))
                Text(
                    "Mesuré : ${issue.numericValue}  ·  Cible : ${issue.targetValue}\nModule recommandé : ${issue.recommendedModule}",
                    style = MaterialTheme.typography.labelMedium.copy(color = palette.secondary, fontFamily = JetBrainsMonoFontFamily)
                )
                Text(
                    if (issue.isMixIssue) {
                        "Conseil : ce problème provient probablement du mixage. Utilisez l'assistant IA « Retour au mix » pour ajuster la piste source."
                    } else {
                        "Vous pouvez agir dans les onglets Nettoyage, Traitement ou Assistant IA avec le module « ${issue.recommendedModule} »."
                    },
                    style = MaterialTheme.typography.bodySmall.copy(color = palette.textSecondary)
                )
                Button(
                    onClick = onDismiss,
                    colors = ButtonDefaults.buttonColors(containerColor = palette.primary, contentColor = palette.background),
                    modifier = Modifier.align(Alignment.End).height(48.dp)
                ) {
                    Text("Compris", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
internal fun MasteringPillChip(
    text: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
    tag: String,
    icon: ImageVector? = null
) {
    val palette = LocalStudioPalette.current
    Row(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .height(48.dp)
            .padding(vertical = 6.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) accent.copy(alpha = 0.2f) else palette.surface)
            .border(1.dp, if (selected) accent else palette.borderSubtle, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = if (selected) accent else palette.textSecondary, modifier = Modifier.size(14.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(
                color = if (selected) accent else palette.textPrimary,
                fontWeight = FontWeight.Bold
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private fun fmt1(v: Double): String = String.format(Locale.FRANCE, "%.1f", v)
private fun fmt2(v: Double): String = String.format(Locale.FRANCE, "%.2f", v)
private fun fmt3(v: Double): String = String.format(Locale.FRANCE, "%.3f", v)
