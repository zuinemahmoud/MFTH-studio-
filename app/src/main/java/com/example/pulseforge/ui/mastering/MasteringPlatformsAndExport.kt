package com.example.pulseforge.ui.mastering

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.pulseforge.files.ExportFolderManager
import com.example.pulseforge.mastering.CodecPreviewResult
import com.example.pulseforge.mastering.MasteringAnalysis
import com.example.pulseforge.mastering.MasteringExportFormat
import com.example.pulseforge.mastering.MasteringTarget
import com.example.pulseforge.mastering.MasteringVersionSnapshot
import com.example.pulseforge.mastering.PlatformCheckRow
import com.example.pulseforge.mastering.PlatformCheckStatus
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalStudioPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

@Composable
fun MasteringPlatformsTab(
    rows: List<PlatformCheckRow>,
    selectedTarget: MasteringTarget,
    onSelectTarget: (MasteringTarget) -> Unit,
    onListenAtGain: (PlatformCheckRow) -> Unit,
    onImportTargetsJson: (String) -> Unit,
    onResetTargets: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalStudioPalette.current
    val context = LocalContext.current
    val importTargetsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.getOrNull()?.let(onImportTargetsJson)
        }
    }

    Column(modifier = modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(palette.console)
                .border(1.dp, palette.border, RoundedCornerShape(8.dp))
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "Les cibles streaming sont des niveaux de lecture, pas des obligations.",
                color = palette.secondary,
                fontSize = 10.sp,
                modifier = Modifier.weight(1f)
            )
            OutlinedButton(
                onClick = { importTargetsLauncher.launch(arrayOf("application/json", "text/*")) },
                modifier = Modifier.height(48.dp)
            ) {
                Icon(Icons.Filled.UploadFile, contentDescription = "Importer JSON", modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp))
                Text("Importer", fontSize = 11.sp)
            }
            OutlinedButton(onClick = onResetTargets, modifier = Modifier.height(48.dp)) {
                Text("Défaut", fontSize = 11.sp)
            }
        }

        LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            items(rows, key = { it.target.id }) { row ->
                val color = when (row.status) {
                    PlatformCheckStatus.GREEN -> palette.positive
                    PlatformCheckStatus.ORANGE -> palette.secondary
                    PlatformCheckStatus.RED -> palette.danger
                }
                val isSelected = selectedTarget.id == row.target.id
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (isSelected) palette.primary.copy(alpha = 0.1f) else palette.console)
                        .border(1.dp, if (isSelected) palette.primary else color.copy(alpha = 0.5f), RoundedCornerShape(9.dp))
                        .clickable { onSelectTarget(row.target) }
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(5.dp))
                            .background(color.copy(alpha = 0.2f))
                            .padding(horizontal = 7.dp, vertical = 3.dp)
                    ) {
                        Text(row.status.label, color = color, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "${row.target.name}  ·  ${row.target.status}",
                            color = palette.textPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        )
                        Text(row.target.source, color = palette.textMuted, fontSize = 9.sp)
                        Text(
                            "Cible ${fmt1(row.target.integratedLufs)} LUFS / ${fmt1(row.target.effectiveMaxTruePeak(row.measuredLufs))} dBTP · Gain appliqué : ${if (row.platformGainDb >= 0) "+" else ""}${fmt1(row.platformGainDb)} dB · ${row.reason}",
                            color = color,
                            fontSize = 10.sp,
                            fontFamily = JetBrainsMonoFontFamily
                        )
                    }
                    Button(
                        onClick = { onListenAtGain(row) },
                        colors = ButtonDefaults.buttonColors(containerColor = palette.surface, contentColor = palette.primary),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Icon(Icons.Filled.Headphones, contentDescription = "Écouter", modifier = Modifier.size(15.dp))
                    }
                }
            }
        }
    }
}

@Composable
fun MasteringExportAndVersionsTab(
    beforeAnalysis: MasteringAnalysis?,
    afterAnalysis: MasteringAnalysis?,
    versions: List<MasteringVersionSnapshot>,
    codecPreview: CodecPreviewResult?,
    onSaveVersion: () -> Unit,
    onRestoreVersion: (MasteringVersionSnapshot) -> Unit,
    onRunCodecPreview: () -> Unit,
    onExportSingle: (MasteringExportFormat, Int, (ByteArray) -> Unit) -> Unit,
    onExportBatch: (Set<MasteringExportFormat>, Int) -> Unit,
    onBuildJsonReport: (() -> String?)? = null,
    onBuildPdfReport: (() -> ByteArray?)? = null,
    modifier: Modifier = Modifier
) {
    val palette = LocalStudioPalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var selectedFormat by remember { mutableStateOf(MasteringExportFormat.WAV_16) }
    var targetSr by remember { mutableIntStateOf(48000) }
    var pendingBytes by remember { mutableStateOf<ByteArray?>(null) }
    var pendingJsonBytes by remember { mutableStateOf<ByteArray?>(null) }
    var pendingPdfBytes by remember { mutableStateOf<ByteArray?>(null) }
    var exportStatus by remember { mutableStateOf<String?>(null) }
    val savedFolder = remember { ExportFolderManager.loadFolder(context) }

    fun writeUriAsync(uri: android.net.Uri, bytes: ByteArray, label: String) {
        scope.launch(Dispatchers.IO) {
            val res = runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(bytes)
                    out.flush()
                } ?: error("Flux de sortie indisponible")
            }
            withContext(Dispatchers.Main) {
                exportStatus = res.fold(
                    onSuccess = { "$label enregistré (${(bytes.size / 1024).coerceAtLeast(1)} Ko)." },
                    onFailure = { "Échec écriture $label : ${it.message}" }
                )
            }
        }
    }

    fun writeToFolderOrLaunch(
        fileName: String,
        mimeType: String,
        bytes: ByteArray,
        label: String,
        fallback: () -> Unit
    ) {
        val folder = ExportFolderManager.loadFolder(context)
        if (folder != null) {
            scope.launch(Dispatchers.IO) {
                val res = ExportFolderManager.writeFileToFolder(
                    context = context,
                    treeUri = folder.treeUri,
                    fileName = fileName,
                    mimeType = mimeType,
                    bytes = bytes
                )
                withContext(Dispatchers.Main) {
                    res.onSuccess {
                        exportStatus = "$label enregistré → ${folder.displayName} (${(bytes.size / 1024).coerceAtLeast(1)} Ko)"
                    }.onFailure {
                        fallback()
                    }
                }
            }
        } else {
            fallback()
        }
    }

    val saveJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        val b = pendingJsonBytes
        pendingJsonBytes = null
        if (uri != null && b != null) writeUriAsync(uri, b, "Rapport JSON")
    }
    val savePdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        val b = pendingPdfBytes
        pendingPdfBytes = null
        if (uri != null && b != null) writeUriAsync(uri, b, "Rapport PDF")
    }

    val saveDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(selectedFormat.mimeType)
    ) { uri ->
        val bytes = pendingBytes
        pendingBytes = null
        if (uri != null && bytes != null) writeUriAsync(uri, bytes, selectedFormat.label)
    }

    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (beforeAnalysis != null && afterAnalysis != null) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                MetricCard("LUFS Avant", fmt1(beforeAnalysis.loudness.integratedLufs), "Source", palette.textSecondary, Modifier.weight(1f))
                MetricCard("LUFS Après", fmt1(afterAnalysis.loudness.integratedLufs), "Master", palette.primary, Modifier.weight(1f))
                MetricCard("TP Avant", "${fmt2(beforeAnalysis.levels.truePeakDbTp)} dBTP", "Source", palette.textSecondary, Modifier.weight(1f))
                MetricCard("TP Après", "${fmt2(afterAnalysis.levels.truePeakDbTp)} dBTP", "Master", palette.positive, Modifier.weight(1f))
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(palette.console)
                .border(1.dp, palette.border, RoundedCornerShape(10.dp))
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Export Master (TPDF + Noise Shaping 16 bits)", color = palette.primary, fontWeight = FontWeight.Bold, fontSize = 12.sp, modifier = Modifier.weight(1f))
                listOf(44100, 48000).forEach { sr ->
                    val sel = targetSr == sr
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .height(48.dp)
                            .padding(vertical = 6.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (sel) palette.secondary.copy(alpha = 0.22f) else palette.surface)
                            .border(1.dp, if (sel) palette.secondary else palette.borderSubtle, RoundedCornerShape(6.dp))
                            .clickable { targetSr = sr }
                            .padding(horizontal = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("${sr / 1000.0} kHz", color = if (sel) palette.secondary else palette.textSecondary, fontSize = 10.sp, fontFamily = JetBrainsMonoFontFamily)
                    }
                }
            }

            MasteringExportFormat.entries.forEach { fmt ->
                val sel = selectedFormat == fmt
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (sel) palette.primary.copy(alpha = 0.16f) else palette.surface)
                        .border(1.dp, if (sel) palette.primary else palette.borderSubtle, RoundedCornerShape(8.dp))
                        .clickable { selectedFormat = fmt }
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(fmt.label, color = if (sel) palette.primary else palette.textPrimary, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                        Text(fmt.detail, color = palette.textMuted, fontSize = 9.sp)
                    }
                    Text(".${fmt.extension}", color = palette.secondary, fontFamily = JetBrainsMonoFontFamily, fontSize = 10.sp)
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onRunCodecPreview,
                    modifier = Modifier.weight(1f).height(48.dp).testTag("mastering_codec_preview_btn")
                ) {
                    Text("Aperçu codec AAC", fontSize = 11.sp)
                }
                OutlinedButton(
                    onClick = { onExportBatch(MasteringExportFormat.entries.toSet(), targetSr) },
                    modifier = Modifier.weight(1f).height(48.dp)
                ) {
                    Text("Tout exporter (batch)", fontSize = 11.sp)
                }
                Button(
                    onClick = {
                        val fileName = "pulseforge_master_${targetSr}.${selectedFormat.extension}"
                        onExportSingle(selectedFormat, targetSr) { bytes ->
                            writeToFolderOrLaunch(
                                fileName = fileName,
                                mimeType = selectedFormat.mimeType,
                                bytes = bytes,
                                label = selectedFormat.label
                            ) {
                                pendingBytes = bytes
                                saveDocLauncher.launch(fileName)
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.primary, contentColor = palette.background),
                    modifier = Modifier.weight(1f).height(48.dp).testTag("mastering_export_single_btn")
                ) {
                    Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Exporter", fontWeight = FontWeight.Bold)
                }
            }

            if (savedFolder != null) {
                Text(
                    text = "Dossier d'exportation actif : ${savedFolder.displayName}",
                    color = palette.positive,
                    fontSize = 10.sp,
                    fontFamily = JetBrainsMonoFontFamily
                )
            }

            exportStatus?.let { msg ->
                val isErr = msg.startsWith("Échec")
                Text(
                    text = msg,
                    color = if (isErr) palette.danger else palette.positive,
                    fontSize = 10.sp,
                    fontFamily = JetBrainsMonoFontFamily,
                    modifier = Modifier.testTag("mastering_export_status")
                )
            }

            codecPreview?.let { cp ->
                Text(
                    text = "${cp.codecLabel} · Original ${fmt2(cp.originalTruePeakDbTp)} dBTP → Décodé ${fmt2(cp.decodedTruePeakDbTp)} dBTP (${cp.message})",
                    color = if (cp.clippedAfterCodec) palette.danger else palette.positive,
                    fontSize = 10.sp,
                    fontFamily = JetBrainsMonoFontFamily
                )
            }

            if (onBuildJsonReport != null || onBuildPdfReport != null) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (onBuildJsonReport != null) {
                        OutlinedButton(
                            onClick = {
                                val text = onBuildJsonReport() ?: return@OutlinedButton
                                val jsonBytes = text.toByteArray(Charsets.UTF_8)
                                writeToFolderOrLaunch(
                                    fileName = "pulseforge_mastering_report.json",
                                    mimeType = "application/json",
                                    bytes = jsonBytes,
                                    label = "Rapport JSON"
                                ) {
                                    pendingJsonBytes = jsonBytes
                                    saveJsonLauncher.launch("pulseforge_mastering_report.json")
                                }
                            },
                            modifier = Modifier.weight(1f).height(48.dp).testTag("mastering_report_json_btn")
                        ) {
                            Text("Rapport JSON", fontSize = 11.sp)
                        }
                    }
                    if (onBuildPdfReport != null) {
                        OutlinedButton(
                            onClick = {
                                val pdf = onBuildPdfReport() ?: return@OutlinedButton
                                writeToFolderOrLaunch(
                                    fileName = "pulseforge_mastering_report.pdf",
                                    mimeType = "application/pdf",
                                    bytes = pdf,
                                    label = "Rapport PDF"
                                ) {
                                    pendingPdfBytes = pdf
                                    savePdfLauncher.launch("pulseforge_mastering_report.pdf")
                                }
                            },
                            modifier = Modifier.weight(1f).height(48.dp).testTag("mastering_report_pdf_btn")
                        ) {
                            Text("Rapport PDF", fontSize = 11.sp)
                        }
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
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Icon(Icons.Filled.History, contentDescription = null, tint = palette.secondary, modifier = Modifier.size(16.dp))
                    Text("Versions enregistrées", color = palette.secondary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
                OutlinedButton(onClick = onSaveVersion, modifier = Modifier.height(48.dp)) {
                    Text("Sauver version", fontSize = 11.sp)
                }
            }
            if (versions.isEmpty()) {
                Text("Aucune version enregistrée. Sauvegardez l'état actuel pour comparer vos essais.", color = palette.textMuted, fontSize = 10.sp)
            } else {
                versions.forEach { v ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(7.dp))
                            .background(palette.surface)
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(v.label, color = palette.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            Text(
                                "${v.integratedLufs?.let { fmt1(it) } ?: "—"} LUFS · ${v.truePeakDbTp?.let { fmt2(it) } ?: "—"} dBTP · GR max -${fmt1(v.maxGainReductionDb)} dB",
                                color = palette.textMuted,
                                fontSize = 9.sp,
                                fontFamily = JetBrainsMonoFontFamily
                            )
                        }
                        OutlinedButton(onClick = { onRestoreVersion(v) }, modifier = Modifier.height(48.dp)) {
                            Icon(Icons.Filled.Restore, contentDescription = "Restaurer", modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Charger", fontSize = 10.sp)
                        }
                    }
                }
            }
        }
    }
}

private fun fmt1(v: Double): String = String.format(Locale.FRANCE, "%.1f", v)
private fun fmt2(v: Double): String = String.format(Locale.FRANCE, "%.2f", v)
