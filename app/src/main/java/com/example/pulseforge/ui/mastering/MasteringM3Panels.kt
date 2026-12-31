package com.example.pulseforge.ui.mastering

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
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
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Hearing
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.pulseforge.mastering.AbMonitorSource
import com.example.pulseforge.mastering.CleanupModuleId
import com.example.pulseforge.mastering.CleanupSettings
import com.example.pulseforge.mastering.EnrichmentSettings
import com.example.pulseforge.mastering.MonitorSimMode
import com.example.pulseforge.mastering.ReferenceComparisonReport
import com.example.pulseforge.mastering.SaturationType
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalStudioPalette
import java.util.Locale

@Composable
fun MasteringCleanupTab(
    settings: CleanupSettings,
    onUpdate: ((CleanupSettings) -> CleanupSettings) -> Unit,
    onLearnNoise: () -> Unit,
    onToggleDeltaListen: (CleanupModuleId) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalStudioPalette.current
    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (settings.deltaListenModule != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(palette.secondary.copy(alpha = 0.2f))
                    .border(1.dp, palette.secondary, RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    "Écoute delta active : uniquement ce qui est retiré par « ${settings.deltaListenModule.label} ».",
                    color = palette.secondary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                OutlinedButton(onClick = { onToggleDeltaListen(settings.deltaListenModule) }, modifier = Modifier.height(48.dp)) {
                    Text("Quitter delta", fontSize = 10.sp)
                }
            }
        }

        CleanupRow(
            id = CleanupModuleId.DC_OFFSET,
            enabled = settings.dcOffsetEnabled,
            deltaActive = settings.deltaListenModule == CleanupModuleId.DC_OFFSET,
            onToggle = { en -> onUpdate { it.copy(dcOffsetEnabled = en) } },
            onDelta = { onToggleDeltaListen(CleanupModuleId.DC_OFFSET) }
        )
        CleanupRow(
            id = CleanupModuleId.RUMBLE,
            enabled = settings.rumbleEnabled,
            deltaActive = settings.deltaListenModule == CleanupModuleId.RUMBLE,
            onToggle = { en -> onUpdate { it.copy(rumbleEnabled = en) } },
            onDelta = { onToggleDeltaListen(CleanupModuleId.RUMBLE) },
            extra = {
                M3Slider("Coupe-bas", "${settings.rumbleFreqHz.toInt()} Hz", settings.rumbleFreqHz.toFloat(), 20f..120f, palette.primary) { v ->
                    onUpdate { it.copy(rumbleFreqHz = v.toDouble()) }
                }
            }
        )
        CleanupRow(
            id = CleanupModuleId.NOISE_REDUCTION,
            enabled = settings.noiseReductionEnabled,
            deltaActive = settings.deltaListenModule == CleanupModuleId.NOISE_REDUCTION,
            onToggle = { en -> onUpdate { it.copy(noiseReductionEnabled = en) } },
            onDelta = { onToggleDeltaListen(CleanupModuleId.NOISE_REDUCTION) },
            extra = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    M3Slider("Dosage (profil ${fmt1(settings.learnedNoiseFloorDb)} dB)", "${(settings.noiseReductionAmount * 100).toInt()} %", settings.noiseReductionAmount.toFloat(), 0f..1f, palette.primary, Modifier.weight(1f)) { v ->
                        onUpdate { it.copy(noiseReductionAmount = v.toDouble()) }
                    }
                    OutlinedButton(onClick = onLearnNoise, modifier = Modifier.height(48.dp)) {
                        Text("Apprendre bruit", fontSize = 10.sp)
                    }
                }
            }
        )
        CleanupRow(
            id = CleanupModuleId.DE_HUM,
            enabled = settings.deHumEnabled,
            deltaActive = settings.deltaListenModule == CleanupModuleId.DE_HUM,
            onToggle = { en -> onUpdate { it.copy(deHumEnabled = en) } },
            onDelta = { onToggleDeltaListen(CleanupModuleId.DE_HUM) },
            extra = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(50, 60).forEach { hz ->
                        val sel = settings.deHumFreqHz == hz
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .height(48.dp)
                                .padding(vertical = 4.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (sel) palette.secondary.copy(alpha = 0.22f) else palette.surface)
                                .border(1.dp, if (sel) palette.secondary else palette.borderSubtle, RoundedCornerShape(6.dp))
                                .clickable { onUpdate { it.copy(deHumFreqHz = hz) } }
                                .padding(horizontal = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("$hz Hz", color = if (sel) palette.secondary else palette.textSecondary, fontSize = 10.sp, fontFamily = JetBrainsMonoFontFamily)
                        }
                    }
                    M3Slider("Profondeur", "${settings.deHumDepthDb.toInt()} dB", settings.deHumDepthDb.toFloat(), 6f..30f, palette.secondary, Modifier.weight(1f)) { v ->
                        onUpdate { it.copy(deHumDepthDb = v.toDouble()) }
                    }
                }
            }
        )
        CleanupRow(
            id = CleanupModuleId.DE_CLICK,
            enabled = settings.deClickEnabled,
            deltaActive = settings.deltaListenModule == CleanupModuleId.DE_CLICK,
            onToggle = { en -> onUpdate { it.copy(deClickEnabled = en) } },
            onDelta = { onToggleDeltaListen(CleanupModuleId.DE_CLICK) },
            extra = {
                M3Slider("Sensibilité", "${(settings.deClickSensitivity * 100).toInt()} %", settings.deClickSensitivity.toFloat(), 0.1f..1f, palette.primary) { v ->
                    onUpdate { it.copy(deClickSensitivity = v.toDouble()) }
                }
            }
        )
        CleanupRow(
            id = CleanupModuleId.DE_CLIP,
            enabled = settings.deClipEnabled,
            deltaActive = settings.deltaListenModule == CleanupModuleId.DE_CLIP,
            onToggle = { en -> onUpdate { it.copy(deClipEnabled = en) } },
            onDelta = { onToggleDeltaListen(CleanupModuleId.DE_CLIP) }
        )
        CleanupRow(
            id = CleanupModuleId.DE_ESSER,
            enabled = settings.deEsserEnabled,
            deltaActive = settings.deltaListenModule == CleanupModuleId.DE_ESSER,
            onToggle = { en -> onUpdate { it.copy(deEsserEnabled = en) } },
            onDelta = { onToggleDeltaListen(CleanupModuleId.DE_ESSER) },
            extra = {
                M3Slider("Dosage sibilance", "${(settings.deEsserAmount * 100).toInt()} %", settings.deEsserAmount.toFloat(), 0f..1f, palette.danger) { v ->
                    onUpdate { it.copy(deEsserAmount = v.toDouble()) }
                }
            }
        )
        CleanupRow(
            id = CleanupModuleId.DE_PLOSIVE,
            enabled = settings.dePlosiveEnabled,
            deltaActive = settings.deltaListenModule == CleanupModuleId.DE_PLOSIVE,
            onToggle = { en -> onUpdate { it.copy(dePlosiveEnabled = en) } },
            onDelta = { onToggleDeltaListen(CleanupModuleId.DE_PLOSIVE) }
        )
        CleanupRow(
            id = CleanupModuleId.RESONANCE,
            enabled = settings.resonanceEnabled,
            deltaActive = settings.deltaListenModule == CleanupModuleId.RESONANCE,
            onToggle = { en -> onUpdate { it.copy(resonanceEnabled = en) } },
            onDelta = { onToggleDeltaListen(CleanupModuleId.RESONANCE) },
            extra = {
                M3Slider("Fréquence", "${settings.resonanceFreqHz.toInt()} Hz", settings.resonanceFreqHz.toFloat(), 200f..10000f, palette.secondary) { v ->
                    onUpdate { it.copy(resonanceFreqHz = v.toDouble()) }
                }
            }
        )
        CleanupRow(
            id = CleanupModuleId.SILENCE_TRIM,
            enabled = settings.silenceTrimEnabled,
            deltaActive = settings.deltaListenModule == CleanupModuleId.SILENCE_TRIM,
            onToggle = { en -> onUpdate { it.copy(silenceTrimEnabled = en) } },
            onDelta = { onToggleDeltaListen(CleanupModuleId.SILENCE_TRIM) }
        )
        CleanupRow(
            id = CleanupModuleId.FADES,
            enabled = settings.fadesEnabled,
            deltaActive = settings.deltaListenModule == CleanupModuleId.FADES,
            onToggle = { en -> onUpdate { it.copy(fadesEnabled = en) } },
            onDelta = { onToggleDeltaListen(CleanupModuleId.FADES) },
            extra = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    M3Slider("Fade In", "${settings.fadeInMs.toInt()} ms", settings.fadeInMs.toFloat(), 0f..1500f, palette.positive, Modifier.weight(1f)) { v ->
                        onUpdate { it.copy(fadeInMs = v.toDouble()) }
                    }
                    M3Slider("Fade Out", "${settings.fadeOutMs.toInt()} ms", settings.fadeOutMs.toFloat(), 0f..2500f, palette.positive, Modifier.weight(1f)) { v ->
                        onUpdate { it.copy(fadeOutMs = v.toDouble()) }
                    }
                }
            }
        )
    }
}

@Composable
private fun CleanupRow(
    id: CleanupModuleId,
    enabled: Boolean,
    deltaActive: Boolean,
    onToggle: (Boolean) -> Unit,
    onDelta: () -> Unit,
    extra: (@Composable () -> Unit)? = null
) {
    val palette = LocalStudioPalette.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(9.dp))
            .background(palette.console)
            .border(1.dp, if (deltaActive) palette.secondary else if (enabled) palette.primary.copy(alpha = 0.6f) else palette.borderSubtle, RoundedCornerShape(9.dp))
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Switch(checked = enabled, onCheckedChange = onToggle)
            Column(modifier = Modifier.weight(1f)) {
                Text(id.label, color = if (enabled) palette.textPrimary else palette.textSecondary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                Text(id.detail, color = palette.textMuted, fontSize = 9.sp)
            }
            OutlinedButton(
                onClick = onDelta,
                modifier = Modifier.height(48.dp).testTag("delta_${id.name.lowercase()}")
            ) {
                Icon(Icons.Filled.Hearing, contentDescription = "Écouter ce qui est retiré", tint = if (deltaActive) palette.secondary else palette.primary, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp))
                Text(if (deltaActive) "Delta ON" else "Retiré", color = if (deltaActive) palette.secondary else palette.primary, fontSize = 10.sp)
            }
        }
        if (enabled && extra != null) extra()
    }
}

@Composable
fun MasteringEnrichmentTab(
    settings: EnrichmentSettings,
    onUpdate: ((EnrichmentSettings) -> EnrichmentSettings) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalStudioPalette.current
    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        EnrichCard("Saturation analogique", settings.saturationEnabled, { en -> onUpdate { it.copy(saturationEnabled = en) } }) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                SaturationType.entries.forEach { t ->
                    val sel = settings.saturationType == t
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .height(48.dp)
                            .padding(vertical = 4.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (sel) palette.secondary.copy(alpha = 0.22f) else palette.surface)
                            .border(1.dp, if (sel) palette.secondary else palette.borderSubtle, RoundedCornerShape(6.dp))
                            .clickable { onUpdate { it.copy(saturationType = t) } }
                            .padding(horizontal = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(t.label, color = if (sel) palette.secondary else palette.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            M3Slider("Drive", "${(settings.saturationDrive * 100).toInt()} %", settings.saturationDrive.toFloat(), 0f..1f, palette.secondary) { v ->
                onUpdate { it.copy(saturationDrive = v.toDouble()) }
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.weight(1f)) {
                EnrichCard("Exciter (aigus > 3 kHz)", settings.exciterEnabled, { en -> onUpdate { it.copy(exciterEnabled = en) } }) {
                    M3Slider("Dosage", "${(settings.exciterAmount * 100).toInt()} %", settings.exciterAmount.toFloat(), 0f..1f, palette.primary) { v ->
                        onUpdate { it.copy(exciterAmount = v.toDouble()) }
                    }
                }
            }
            Box(Modifier.weight(1f)) {
                EnrichCard("Harmoniques de basse", settings.bassHarmonicsEnabled, { en -> onUpdate { it.copy(bassHarmonicsEnabled = en) } }) {
                    M3Slider("Dosage", "${(settings.bassHarmonicsAmount * 100).toInt()} %", settings.bassHarmonicsAmount.toFloat(), 0f..1f, palette.positive) { v ->
                        onUpdate { it.copy(bassHarmonicsAmount = v.toDouble()) }
                    }
                }
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.weight(1f)) {
                EnrichCard("Air (> 10 kHz)", settings.airEnabled, { en -> onUpdate { it.copy(airEnabled = en) } }) {
                    M3Slider("Gain", "${fmt1(settings.airDb)} dB", settings.airDb.toFloat(), -2f..6f, palette.primary) { v ->
                        onUpdate { it.copy(airDb = v.toDouble()) }
                    }
                }
            }
            Box(Modifier.weight(1f)) {
                EnrichCard("Chaleur (~210 Hz)", settings.warmthEnabled, { en -> onUpdate { it.copy(warmthEnabled = en) } }) {
                    M3Slider("Gain", "${fmt1(settings.warmthDb)} dB", settings.warmthDb.toFloat(), -2f..6f, palette.secondary) { v ->
                        onUpdate { it.copy(warmthDb = v.toDouble()) }
                    }
                }
            }
        }

        EnrichCard("Réverbe très légère (liant master)", settings.reverbEnabled, { en -> onUpdate { it.copy(reverbEnabled = en) } }) {
            M3Slider("Mix (max 15 %)", "${(settings.reverbMix * 100).toInt()} %", settings.reverbMix.toFloat(), 0f..0.15f, palette.positive) { v ->
                onUpdate { it.copy(reverbMix = v.toDouble()) }
            }
        }
    }
}

@Composable
private fun EnrichCard(title: String, enabled: Boolean, onToggle: (Boolean) -> Unit, content: @Composable () -> Unit) {
    val palette = LocalStudioPalette.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(palette.console)
            .border(1.dp, if (enabled) palette.primary.copy(alpha = 0.6f) else palette.borderSubtle, RoundedCornerShape(10.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(title, color = if (enabled) palette.primary else palette.textSecondary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            Switch(checked = enabled, onCheckedChange = onToggle)
        }
        content()
    }
}

@Composable
fun MasteringReferenceAndSimTab(
    report: ReferenceComparisonReport?,
    monitorSource: AbMonitorSource,
    monitorSimMode: MonitorSimMode,
    onImportReference: (android.net.Uri) -> Unit,
    onApplyMatchEq: () -> Unit,
    onSelectMonitorSource: (AbMonitorSource) -> Unit,
    onSelectSimMode: (MonitorSimMode) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalStudioPalette.current
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onImportReference(uri)
    }

    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(palette.console)
                .border(1.dp, palette.secondary.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Filled.Headphones, contentDescription = null, tint = palette.secondary, modifier = Modifier.size(16.dp))
                    Text("Simulateur d'écoute", color = palette.secondary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
                Text("Jamais appliqué à l'export", color = palette.danger, fontSize = 9.sp, fontWeight = FontWeight.Bold)
            }
            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                MonitorSimMode.entries.forEach { mode ->
                    val sel = monitorSimMode == mode
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .height(48.dp)
                            .padding(vertical = 4.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (sel) palette.secondary.copy(alpha = 0.22f) else palette.surface)
                            .border(1.dp, if (sel) palette.secondary else palette.borderSubtle, RoundedCornerShape(8.dp))
                            .clickable { onSelectSimMode(mode) }
                            .padding(horizontal = 12.dp)
                            .testTag("sim_${mode.name.lowercase()}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(mode.label, color = if (sel) palette.secondary else palette.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(
                    AbMonitorSource.ORIGINAL to "Source A",
                    AbMonitorSource.MASTER to "Master B",
                    AbMonitorSource.REFERENCE to "Référence (égalisée)",
                    AbMonitorSource.DIFFERENCE to "Différence (B-A)"
                ).forEach { (src, lbl) ->
                    val sel = monitorSource == src
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .height(48.dp)
                            .padding(vertical = 4.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(if (sel) palette.primary.copy(alpha = 0.22f) else palette.surface)
                            .border(1.dp, if (sel) palette.primary else palette.borderSubtle, RoundedCornerShape(7.dp))
                            .clickable { onSelectMonitorSource(src) }
                            .padding(horizontal = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(lbl, color = if (sel) palette.primary else palette.textSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(palette.console)
                .border(1.dp, palette.border, RoundedCornerShape(10.dp))
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Text(
                    report?.let { "Référence : ${it.referenceName}" } ?: "Morceau de référence",
                    color = palette.primary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    modifier = Modifier.weight(1f)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(
                        onClick = { picker.launch(arrayOf("audio/*")) },
                        colors = ButtonDefaults.buttonColors(containerColor = palette.surface, contentColor = palette.secondary),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Icon(Icons.Filled.AudioFile, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Importer référence", fontSize = 11.sp)
                    }
                    if (report != null) {
                        Button(
                            onClick = onApplyMatchEq,
                            colors = ButtonDefaults.buttonColors(containerColor = palette.primary, contentColor = palette.background),
                            modifier = Modifier.height(48.dp)
                        ) {
                            Icon(Icons.Filled.AutoFixHigh, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Match EQ (±6 dB)", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            if (report != null) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MetricCard("Δ LUFS", "${sign1(report.deltaLufs)} LU", "Master - Réf", palette.secondary, Modifier.weight(1f))
                    MetricCard("Δ LRA", "${sign1(report.deltaLra)} LU", "Dynamique", palette.primary, Modifier.weight(1f))
                    MetricCard("Δ Corrélation", sign2(report.deltaCorrelation), "Phase", palette.positive, Modifier.weight(1f))
                    MetricCard("Δ Largeur Mid", "${(report.deltaWidthMid * 100).toInt()} %", "Stéréo", palette.textPrimary, Modifier.weight(1f))
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(palette.background)
                        .border(1.dp, palette.borderSubtle, RoundedCornerShape(8.dp))
                        .padding(8.dp)
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        fun drawCurve(dbVals: List<Float>, color: Color) {
                            if (dbVals.size < 2) return
                            val path = Path()
                            dbVals.forEachIndexed { i, db ->
                                val x = (i.toFloat() / (dbVals.size - 1)) * size.width
                                val y = size.height * (1f - ((db + 72f) / 72f).coerceIn(0f, 1f))
                                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                            }
                            drawPath(path, color, style = Stroke(2.4f, cap = StrokeCap.Round))
                        }
                        drawCurve(report.referenceThirdOctaveDb, palette.secondary)
                        drawCurve(report.masterThirdOctaveDb, palette.primary)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Master", color = palette.primary, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                        Text("Référence", color = palette.secondary, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                    }
                }
            } else {
                Text(
                    "Importez un morceau de référence pour superposer les courbes spectrales, comparer LUFS/LRA/stéréo et écouter à loudness égalisée.",
                    color = palette.textMuted,
                    fontSize = 11.sp
                )
            }
        }
    }
}

@Composable
private fun M3Slider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    accent: Color,
    modifier: Modifier = Modifier,
    onChange: (Float) -> Unit
) {
    val palette = LocalStudioPalette.current
    Column(modifier = modifier) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = palette.textSecondary, fontSize = 10.sp)
            Text(valueText, color = palette.textPrimary, fontSize = 10.sp, fontFamily = JetBrainsMonoFontFamily)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent),
            modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize()
        )
    }
}

private fun fmt1(v: Double): String = String.format(Locale.FRANCE, "%.1f", v)
private fun sign1(v: Double): String = String.format(Locale.FRANCE, "%+.1f", v)
private fun sign2(v: Double): String = String.format(Locale.FRANCE, "%+.2f", v)
