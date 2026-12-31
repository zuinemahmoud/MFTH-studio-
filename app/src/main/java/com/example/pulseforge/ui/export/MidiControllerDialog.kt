package com.example.pulseforge.ui.export

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Piano
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.pulseforge.audio.MidiCcMapping
import com.example.pulseforge.audio.MidiDeviceSummary
import com.example.pulseforge.audio.MidiMappingCodec
import com.example.pulseforge.audio.MidiTarget
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalStudioPalette

@Composable
fun MidiControllerDialog(
    isSupported: Boolean,
    devices: List<MidiDeviceSummary>,
    connectedName: String?,
    lastEventText: String,
    onRefresh: () -> Unit,
    onConnect: (Int) -> Unit,
    onDisconnect: () -> Unit,
    onDismiss: () -> Unit,
    mappings: List<MidiCcMapping> = MidiMappingCodec.defaultMappings,
    learningTarget: MidiTarget? = null,
    onStartLearn: (MidiTarget) -> Unit = {},
    onCancelLearn: () -> Unit = {},
    onRemoveMapping: (Int) -> Unit = {},
    onResetMappings: () -> Unit = {}
) {
    val palette = LocalStudioPalette.current
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            val maxDialogH = (maxHeight - 16.dp).coerceAtLeast(220.dp)
            Surface(
                modifier = Modifier
                    .fillMaxWidth(0.92f)
                    .widthIn(max = 560.dp)
                    .heightIn(max = maxDialogH)
                    .clip(RoundedCornerShape(16.dp))
                    .border(1.5.dp, palette.positive.copy(alpha = 0.7f), RoundedCornerShape(16.dp)),
                color = palette.console
            ) {
                Column(
                    modifier = Modifier
                        .padding(16.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Filled.Piano, contentDescription = null, tint = palette.positive)
                            Text(
                                "Contrôleur MIDI",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    color = palette.textPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                        }
                        Row {
                            IconButton(onClick = onRefresh) {
                                Icon(Icons.Filled.Refresh, contentDescription = "Actualiser", tint = palette.primary)
                            }
                            IconButton(onClick = onDismiss) {
                                Icon(Icons.Filled.Close, contentDescription = "Fermer", tint = palette.textPrimary)
                            }
                        }
                    }

                    if (!isSupported) {
                        Text(
                            "Ce périphérique Android ne déclare pas la fonctionnalité android.software.midi.",
                            color = palette.danger,
                            style = MaterialTheme.typography.bodySmall
                        )
                    } else if (devices.isEmpty()) {
                        Text(
                            "Aucun contrôleur MIDI USB/Bluetooth détecté. Branchez un clavier ou contrôleur puis appuyez sur Actualiser.",
                            color = palette.textSecondary,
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
                                    .background(if (isConn) palette.positive.copy(alpha = 0.2f) else palette.surface)
                                    .border(1.dp, if (isConn) palette.positive else palette.borderSubtle, RoundedCornerShape(8.dp))
                                    .clickable { if (isConn) onDisconnect() else onConnect(dev.id) }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        dev.name,
                                        color = palette.textPrimary,
                                        fontWeight = FontWeight.Bold,
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                    Text(
                                        dev.manufacturer.ifBlank { "MIDI USB/BLE" },
                                        color = palette.textMuted,
                                        fontSize = 10.sp
                                    )
                                }
                                Text(
                                    if (isConn) "Connecté" else "Connecter",
                                    color = if (isConn) palette.positive else palette.primary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(6.dp))
                            .background(palette.background)
                            .padding(8.dp)
                    ) {
                        Text(
                            text = if (learningTarget != null) {
                                "⏳ Apprentissage actif : « ${learningTarget.label} » — bougez un potentiomètre ou bouton CC."
                            } else {
                                "Dernier signal : $lastEventText"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = if (learningTarget != null) palette.secondary else palette.primary,
                                fontFamily = JetBrainsMonoFontFamily
                            )
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "MIDI Learn · Mapping CC persistant",
                            style = MaterialTheme.typography.labelMedium.copy(
                                color = palette.secondary,
                                fontWeight = FontWeight.Bold
                            )
                        )
                        OutlinedButton(
                            onClick = {
                                onCancelLearn()
                                onResetMappings()
                            },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("midi_reset_mappings_button")
                        ) {
                            Text("Défaut", color = palette.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    MidiTarget.entries.forEach { target ->
                        val assignedCc = mappings.filter { it.target == target }.map { it.cc }
                        val isLearning = learningTarget == target
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (isLearning) palette.secondary.copy(alpha = 0.16f) else palette.surface)
                                .border(
                                    1.dp,
                                    if (isLearning) palette.secondary else palette.borderSubtle,
                                    RoundedCornerShape(8.dp)
                                )
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = target.label,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        color = palette.textPrimary,
                                        fontWeight = FontWeight.Bold
                                    )
                                )
                                Text(
                                    text = if (assignedCc.isEmpty()) "Non assigné" else assignedCc.joinToString(" · ") { "CC #$it" },
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = if (assignedCc.isEmpty()) palette.textMuted else palette.positive,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 10.sp
                                    )
                                )
                            }
                            if (assignedCc.isNotEmpty() && !isLearning) {
                                IconButton(
                                    onClick = { assignedCc.forEach(onRemoveMapping) },
                                    modifier = Modifier.testTag("midi_clear_${target.id}")
                                ) {
                                    Icon(
                                        Icons.Filled.Close,
                                        contentDescription = "Effacer CC pour ${target.label}",
                                        tint = palette.textMuted,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                            Button(
                                onClick = { if (isLearning) onCancelLearn() else onStartLearn(target) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (isLearning) palette.danger else palette.primary,
                                    contentColor = palette.background
                                ),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("midi_learn_${target.id}")
                            ) {
                                Text(
                                    text = if (isLearning) "Stop" else "Learn",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
