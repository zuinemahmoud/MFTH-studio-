package com.example.pulseforge.ui.samples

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.pulseforge.audio.ResamplerService
import com.example.pulseforge.model.PulseForgeProject
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalStudioPalette

@Composable
internal fun MicRecordingDialog(
    isRecording: Boolean,
    inputLevel: Float,
    elapsedMs: Long,
    onStopAndSave: (String) -> Unit,
    onCancel: () -> Unit
) {
    val palette = LocalStudioPalette.current
    var takeName by remember { mutableStateOf("Prise micro") }
    Dialog(onDismissRequest = { onStopAndSave(takeName) }) {
        Surface(
            modifier = Modifier
                .clip(RoundedCornerShape(16.dp))
                .border(1.5.dp, palette.danger, RoundedCornerShape(16.dp)),
            color = palette.console
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.size(12.dp).clip(CircleShape).background(if (isRecording) palette.danger else palette.textMuted))
                    Text(
                        "Enregistrement microphone",
                        style = MaterialTheme.typography.titleMedium.copy(color = palette.textPrimary, fontWeight = FontWeight.Bold)
                    )
                }
                Text(
                    text = "${"%.1f".format(elapsedMs / 1000f)} s",
                    style = MaterialTheme.typography.headlineSmall.copy(color = palette.danger, fontFamily = JetBrainsMonoFontFamily)
                )
                LinearProgressIndicator(
                    progress = { inputLevel.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp)),
                    color = if (inputLevel > 0.85f) palette.danger else palette.primary,
                    trackColor = palette.background
                )
                OutlinedTextField(
                    value = takeName,
                    onValueChange = { takeName = it },
                    label = { Text("Nom de la prise") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = palette.primary,
                        unfocusedBorderColor = palette.border,
                        focusedTextColor = palette.textPrimary,
                        unfocusedTextColor = palette.textPrimary
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onCancel, modifier = Modifier.height(48.dp)) {
                        Text("Fermer")
                    }
                    Button(
                        onClick = { onStopAndSave(takeName) },
                        colors = ButtonDefaults.buttonColors(containerColor = palette.danger, contentColor = palette.background),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Icon(Icons.Filled.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Arrêter & Sauver", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
internal fun ResampleDialog(
    project: PulseForgeProject,
    onDismiss: () -> Unit,
    onBounce: (ResamplerService.ResampleMode, String?) -> Unit
) {
    val palette = LocalStudioPalette.current
    var selectedMode by remember { mutableStateOf(ResamplerService.ResampleMode.ACTIVE_LOOP) }
    var selectedChannelId by remember { mutableStateOf(project.channels.firstOrNull()?.id) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .clip(RoundedCornerShape(16.dp))
                .border(1.5.dp, palette.secondary, RoundedCornerShape(16.dp)),
            color = palette.console
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Resampler (Bounce interne)", style = MaterialTheme.typography.titleMedium.copy(color = palette.secondary, fontWeight = FontWeight.Bold))
                    IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, contentDescription = "Fermer", tint = palette.textPrimary) }
                }
                ResamplerService.ResampleMode.entries.forEach { mode ->
                    val sel = mode == selectedMode
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (sel) palette.secondary.copy(alpha = 0.2f) else palette.surface)
                            .border(1.dp, if (sel) palette.secondary else palette.borderSubtle, RoundedCornerShape(8.dp))
                            .clickable { selectedMode = mode }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            mode.label,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                color = if (sel) palette.secondary else palette.textPrimary,
                                fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal
                            )
                        )
                    }
                }
                if (selectedMode == ResamplerService.ResampleMode.SINGLE_CHANNEL) {
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        project.channels.forEach { ch ->
                            val sel = ch.id == selectedChannelId
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .height(48.dp)
                                    .padding(vertical = 6.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (sel) palette.primary.copy(alpha = 0.24f) else palette.surface)
                                    .border(1.dp, if (sel) palette.primary else palette.borderSubtle, RoundedCornerShape(6.dp))
                                    .clickable { selectedChannelId = ch.id }
                                    .padding(horizontal = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(ch.drumType.shortLabel, style = MaterialTheme.typography.labelSmall.copy(color = if (sel) palette.primary else palette.textSecondary, fontWeight = FontWeight.Bold))
                            }
                        }
                    }
                }
                Button(
                    onClick = { onBounce(selectedMode, selectedChannelId) },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.secondary, contentColor = palette.background),
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Text("Générer dans la bibliothèque", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
