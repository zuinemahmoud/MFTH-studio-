package com.example.pulseforge.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.R
import com.example.pulseforge.audio.AudioTelemetrySnapshot
import com.example.pulseforge.model.ChannelData
import com.example.pulseforge.model.StepData
import com.example.ui.theme.ConsoleSlate
import com.example.ui.theme.CyberAmber
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.NeonCoral
import com.example.ui.theme.NeonMint
import com.example.ui.theme.RackBorder
import com.example.ui.theme.RackSurface
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VoidBlack
import kotlin.math.roundToInt

@Composable
fun StepEditorDialog(
    channel: ChannelData,
    stepIndex: Int,
    initialStep: StepData,
    onDismiss: () -> Unit,
    onAudition: (Float) -> Unit,
    onSave: (active: Boolean, velocity: Float, probability: Float) -> Unit
) {
    var active by remember { mutableStateOf(initialStep.active) }
    var velocity by remember { mutableFloatStateOf(if (initialStep.velocity > 0.05f) initialStep.velocity else 0.85f) }
    var probability by remember { mutableFloatStateOf(initialStep.probability) }
    val accent = Color(channel.colorHex)

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = ConsoleSlate,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, accent.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(accent)
                        )
                        Text(
                            text = "${channel.name} · Pas #${stepIndex + 1}",
                            style = MaterialTheme.typography.titleMedium.copy(color = TextPrimary)
                        )
                    }
                    Switch(
                        checked = active,
                        onCheckedChange = { active = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = VoidBlack,
                            checkedTrackColor = accent
                        )
                    )
                }

                // Velocity slider
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = stringResource(R.string.step_editor_velocity),
                            style = MaterialTheme.typography.bodyMedium.copy(color = TextSecondary)
                        )
                        Text(
                            text = "${(velocity * 127f).roundToInt()} / 127",
                            style = MaterialTheme.typography.labelMedium.copy(color = accent)
                        )
                    }
                    Slider(
                        value = velocity,
                        onValueChange = { velocity = it },
                        valueRange = 0.08f..1.0f,
                        colors = SliderDefaults.colors(
                            thumbColor = accent,
                            activeTrackColor = accent,
                            inactiveTrackColor = RackBorder
                        ),
                        modifier = Modifier.testTag("step_velocity_slider")
                    )
                }

                // Probability slider
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = stringResource(R.string.step_editor_probability),
                            style = MaterialTheme.typography.bodyMedium.copy(color = TextSecondary)
                        )
                        Text(
                            text = "${(probability * 100f).roundToInt()}%",
                            style = MaterialTheme.typography.labelMedium.copy(color = CyberAmber)
                        )
                    }
                    Slider(
                        value = probability,
                        onValueChange = { probability = it },
                        valueRange = 0f..1.0f,
                        colors = SliderDefaults.colors(
                            thumbColor = CyberAmber,
                            activeTrackColor = CyberAmber,
                            inactiveTrackColor = RackBorder
                        ),
                        modifier = Modifier.testTag("step_probability_slider")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = { onAudition(velocity) },
                        modifier = Modifier.height(48.dp)
                    ) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Écouter")
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = onDismiss, modifier = Modifier.height(48.dp)) {
                            Text(stringResource(R.string.step_editor_close), color = TextSecondary)
                        }
                        Button(
                            onClick = {
                                onSave(active, velocity, probability)
                                onDismiss()
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = accent,
                                contentColor = VoidBlack
                            ),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("step_editor_save_button")
                        ) {
                            Text("Valider", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AudioDiagnosticDialog(
    telemetry: AudioTelemetrySnapshot,
    onDismiss: () -> Unit
) {
    val minutes = telemetry.uptimeSeconds / 60
    val seconds = telemetry.uptimeSeconds % 60
    val uptimeStr = "%02d:%02d".format(minutes, seconds)
    val zeroUnderruns = telemetry.underrunCount == 0

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = ConsoleSlate,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, ElectricCyan.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
        ) {
            Column(
                modifier = Modifier
                    .padding(18.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.GraphicEq,
                        contentDescription = null,
                        tint = ElectricCyan
                    )
                    Text(
                        text = stringResource(R.string.diag_title),
                        style = MaterialTheme.typography.titleMedium.copy(color = TextPrimary)
                    )
                }

                // Underrun health banner
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            if (zeroUnderruns) NeonMint.copy(alpha = 0.14f) else NeonCoral.copy(alpha = 0.16f)
                        )
                        .border(
                            1.dp,
                            if (zeroUnderruns) NeonMint.copy(alpha = 0.5f) else NeonCoral.copy(alpha = 0.6f),
                            RoundedCornerShape(10.dp)
                        )
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(if (zeroUnderruns) NeonMint else NeonCoral)
                    )
                    Text(
                        text = if (zeroUnderruns) {
                            "Signal stable · 0 décrochage détecté"
                        } else {
                            "${telemetry.underrunCount} décrochage(s) · Tampon ajusté auto"
                        },
                        style = MaterialTheme.typography.labelMedium.copy(
                            color = if (zeroUnderruns) NeonMint else NeonCoral,
                            fontWeight = FontWeight.Bold
                        )
                    )
                }

                DiagRow(stringResource(R.string.diag_backend), telemetry.engineModeLabel, ElectricCyan)
                DiagRow(stringResource(R.string.diag_sample_rate), "${telemetry.sampleRateHz} Hz", TextPrimary)
                DiagRow(stringResource(R.string.diag_buffer_size), "${telemetry.bufferFrames} frames (burst ${telemetry.burstFrames})", TextPrimary)
                DiagRow(stringResource(R.string.diag_latency), "%.1f ms".format(telemetry.estimatedLatencyMs), CyberAmber)
                DiagRow(stringResource(R.string.diag_cpu_load), "%.1f %%".format(telemetry.cpuLoadPercent), if (telemetry.cpuLoadPercent < 50f) NeonMint else CyberAmber)
                DiagRow(stringResource(R.string.diag_underruns), "${telemetry.underrunCount}", if (zeroUnderruns) NeonMint else NeonCoral)
                DiagRow(stringResource(R.string.diag_voices), "${telemetry.activeVoices} / 64", ElectricCyan)
                DiagRow(stringResource(R.string.diag_uptime), uptimeStr, TextPrimary)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    Button(
                        onClick = onDismiss,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ElectricCyan,
                            contentColor = VoidBlack
                        ),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Text(stringResource(R.string.step_editor_close), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun DiagRow(label: String, value: String, valueColor: Color) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(RackSurface)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall.copy(color = TextSecondary)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium.copy(
                color = valueColor,
                fontWeight = FontWeight.Bold
            )
        )
    }
}

@Composable
fun ProjectDialog(
    currentName: String,
    jsonPreview: String,
    onDismiss: () -> Unit,
    onRename: (String) -> Unit,
    onResetDefault: () -> Unit,
    onSaveNow: () -> Unit
) {
    var editedName by remember { mutableStateOf(currentName) }
    var showJson by remember { mutableStateOf(false) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = ConsoleSlate,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, CyberAmber.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
        ) {
            Column(
                modifier = Modifier
                    .padding(18.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = stringResource(R.string.project_dialog_title),
                    style = MaterialTheme.typography.titleMedium.copy(color = TextPrimary)
                )

                OutlinedTextField(
                    value = editedName,
                    onValueChange = { editedName = it },
                    label = { Text(stringResource(R.string.project_name_label)) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ElectricCyan,
                        unfocusedBorderColor = RackBorder,
                        focusedLabelColor = ElectricCyan,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("project_name_input")
                )

                Text(
                    text = "● ${stringResource(R.string.project_saved_auto)} (JSON v1)",
                    style = MaterialTheme.typography.labelSmall.copy(color = NeonMint)
                )

                OutlinedButton(
                    onClick = { showJson = !showJson },
                    modifier = Modifier.height(48.dp)
                ) {
                    Text(if (showJson) "Masquer l'aperçu JSON" else "Voir l'aperçu JSON du projet")
                }

                if (showJson) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 180.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(VoidBlack)
                            .border(1.dp, RackBorder, RoundedCornerShape(8.dp))
                            .verticalScroll(rememberScrollState())
                            .padding(8.dp)
                    ) {
                        Text(
                            text = jsonPreview.take(1800) + if (jsonPreview.length > 1800) "\n…" else "",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                color = ElectricCyan,
                                fontSize = 9.sp,
                                lineHeight = 13.sp
                            )
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = {
                            onResetDefault()
                            onDismiss()
                        },
                        modifier = Modifier.height(48.dp)
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp), tint = NeonCoral)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.project_reset), color = NeonCoral)
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = onDismiss, modifier = Modifier.height(48.dp)) {
                            Text(stringResource(R.string.step_editor_close), color = TextSecondary)
                        }
                        Button(
                            onClick = {
                                onRename(editedName)
                                onSaveNow()
                                onDismiss()
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CyberAmber,
                                contentColor = VoidBlack
                            ),
                            modifier = Modifier.height(48.dp)
                        ) {
                            Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(stringResource(R.string.project_save), fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PhaseInfoDialog(
    title: String,
    message: String,
    isAi: Boolean,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = ConsoleSlate,
            modifier = Modifier
                .fillMaxWidth()
                .border(
                    1.dp,
                    if (isAi) ElectricCyan.copy(alpha = 0.6f) else CyberAmber.copy(alpha = 0.6f),
                    RoundedCornerShape(16.dp)
                )
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.AutoAwesome,
                        contentDescription = null,
                        tint = if (isAi) ElectricCyan else CyberAmber
                    )
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium.copy(color = TextPrimary)
                    )
                }
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium.copy(color = TextSecondary)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    Button(
                        onClick = onDismiss,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isAi) ElectricCyan else CyberAmber,
                            contentColor = VoidBlack
                        ),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Text("Compris", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
