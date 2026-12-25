package com.example.pulseforge.ui.export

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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Piano
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.pulseforge.audio.MidiDeviceSummary
import com.example.pulseforge.files.ExportFormat
import com.example.pulseforge.files.ProjectExporter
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
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VoidBlack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun ExportDialog(
    project: PulseForgeProject,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var selectedFormat by remember { mutableStateOf(ExportFormat.WAV_24) }
    var exportBars by remember { mutableIntStateOf(2) }
    var isExporting by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf<String?>(null) }

    // Zero-permission SAF CreateDocument launcher
    val saveLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(selectedFormat.mimeType)
    ) { uri ->
        if (uri != null) {
            isExporting = true
            statusText = "Export ${selectedFormat.label} en cours…"
            scope.launch(Dispatchers.IO) {
                val res = ProjectExporter.exportToBytes(context, project, selectedFormat, exportBars)
                val finalMsg = res.fold(
                    onSuccess = { bytes ->
                        runCatching {
                            context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                                ?: error("Flux de sortie indisponible")
                            "Export réussi : ${bytes.size / 1024} Ko (${selectedFormat.label})"
                        }.getOrElse { "Écriture impossible : ${it.message}" }
                    },
                    onFailure = { "Export échoué : ${it.message}" }
                )
                withContext(Dispatchers.Main) {
                    isExporting = false
                    statusText = finalMsg
                }
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.84f)
                .clip(RoundedCornerShape(16.dp))
                .border(1.5.dp, ElectricCyan.copy(alpha = 0.7f), RoundedCornerShape(16.dp)),
            color = ConsoleSlate
        ) {
            Column(
                modifier = Modifier.padding(14.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Exporter · ${project.name} (aucun MP3)",
                        style = MaterialTheme.typography.titleMedium.copy(color = ElectricCyan, fontWeight = FontWeight.Bold)
                    )
                    IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, contentDescription = "Fermer", tint = TextPrimary) }
                }

                // Length selector
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Longueur :", style = MaterialTheme.typography.labelMedium.copy(color = TextSecondary))
                    listOf(1, 2, 4).forEach { bars ->
                        val sel = exportBars == bars
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .height(34.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (sel) CyberAmber.copy(alpha = 0.22f) else RackSurface)
                                .border(1.dp, if (sel) CyberAmber else RackBorderSubtle, RoundedCornerShape(6.dp))
                                .clickable { exportBars = bars }
                                .padding(horizontal = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("$bars mes.", style = MaterialTheme.typography.labelSmall.copy(color = if (sel) CyberAmber else TextSecondary, fontFamily = JetBrainsMonoFontFamily))
                        }
                    }
                }

                // Format list
                ExportFormat.entries.forEach { fmt ->
                    val sel = fmt == selectedFormat
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (sel) ElectricCyan.copy(alpha = 0.16f) else RackSurface)
                            .border(1.dp, if (sel) ElectricCyan else RackBorderSubtle, RoundedCornerShape(8.dp))
                            .clickable { selectedFormat = fmt }
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                            .testTag("export_fmt_${fmt.name.lowercase()}"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(fmt.label, style = MaterialTheme.typography.labelLarge.copy(color = if (sel) ElectricCyan else TextPrimary, fontWeight = FontWeight.Bold))
                            Text(fmt.detail, style = MaterialTheme.typography.labelSmall.copy(color = TextMuted, fontSize = 10.sp))
                        }
                        Text(".${fmt.extension}", style = MaterialTheme.typography.labelSmall.copy(color = CyberAmber, fontFamily = JetBrainsMonoFontFamily))
                    }
                }

                if (isExporting) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = ElectricCyan)
                }

                statusText?.let { msg ->
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.labelMedium.copy(
                            color = if (msg.contains("échoué") || msg.contains("impossible")) NeonCoral else NeonMint
                        )
                    )
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        enabled = !isExporting,
                        onClick = {
                            isExporting = true
                            statusText = "Génération des stems (${project.channels.size} pistes)…"
                            scope.launch(Dispatchers.IO) {
                                val res = ProjectExporter.exportStems(context, project, exportBars)
                                withContext(Dispatchers.Main) {
                                    isExporting = false
                                    statusText = res.fold(
                                        onSuccess = { files -> "${files.size} stems WAV générés dans files/exports/" },
                                        onFailure = { "Stems échoués : ${it.message}" }
                                    )
                                }
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Stems WAV (${project.channels.size})")
                    }

                    Button(
                        enabled = !isExporting,
                        onClick = {
                            val safe = project.name.lowercase().replace(Regex("[^a-z0-9_-]"), "_").take(24).ifBlank { "pulseforge" }
                            saveLauncher.launch("${safe}.${selectedFormat.extension}")
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = VoidBlack),
                        modifier = Modifier.weight(1f).testTag("export_confirm_button")
                    ) {
                        Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Exporter ${selectedFormat.extension.uppercase()}", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
fun MidiControllerDialog(
    isSupported: Boolean,
    devices: List<MidiDeviceSummary>,
    connectedName: String?,
    lastEventText: String,
    onRefresh: () -> Unit,
    onConnect: (Int) -> Unit,
    onDisconnect: () -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .clip(RoundedCornerShape(16.dp))
                .border(1.5.dp, NeonMint.copy(alpha = 0.7f), RoundedCornerShape(16.dp)),
            color = ConsoleSlate
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Filled.Piano, contentDescription = null, tint = NeonMint)
                        Text("Contrôleur MIDI", style = MaterialTheme.typography.titleMedium.copy(color = TextPrimary, fontWeight = FontWeight.Bold))
                    }
                    Row {
                        IconButton(onClick = onRefresh) { Icon(Icons.Filled.Refresh, contentDescription = "Actualiser", tint = ElectricCyan) }
                        IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, contentDescription = "Fermer", tint = TextPrimary) }
                    }
                }

                if (!isSupported) {
                    Text(
                        "Ce périphérique Android ne déclare pas la fonctionnalité android.software.midi.",
                        color = NeonCoral,
                        style = MaterialTheme.typography.bodySmall
                    )
                } else if (devices.isEmpty()) {
                    Text(
                        "Aucun contrôleur MIDI USB/Bluetooth détecté. Branchez un clavier ou contrôleur puis appuyez sur Actualiser.",
                        color = TextSecondary,
                        style = MaterialTheme.typography.bodySmall
                    )
                } else {
                    devices.forEach { dev ->
                        val isConn = connectedName == dev.name
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (isConn) NeonMint.copy(alpha = 0.2f) else RackSurface)
                                .border(1.dp, if (isConn) NeonMint else RackBorderSubtle, RoundedCornerShape(8.dp))
                                .clickable { if (isConn) onDisconnect() else onConnect(dev.id) }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(dev.name, color = TextPrimary, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodySmall)
                                Text(dev.manufacturer.ifBlank { "MIDI USB/BLE" }, color = TextMuted, fontSize = 10.sp)
                            }
                            Text(if (isConn) "Connecté" else "Connecter", color = if (isConn) NeonMint else ElectricCyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                Box(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(VoidBlack).padding(8.dp)
                ) {
                    Text(
                        text = "Dernier signal : $lastEventText\nCC 7 = Volume Master · CC 1/74 = Filtre XY",
                        style = MaterialTheme.typography.labelSmall.copy(color = ElectricCyan, fontFamily = JetBrainsMonoFontFamily)
                    )
                }
            }
        }
    }
}
