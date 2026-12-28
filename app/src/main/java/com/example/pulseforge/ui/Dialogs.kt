package com.example.pulseforge.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.pulseforge.audio.AudioTelemetrySnapshot
import com.example.pulseforge.model.ChannelData
import com.example.pulseforge.model.StepData
import com.example.pulseforge.sequencer.StressTestState
import com.example.pulseforge.sequencer.StressTestVerdict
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
                shape = RoundedCornerShape(16.dp),
                color = ConsoleSlate,
                modifier = Modifier
                    .fillMaxWidth(0.92f)
                    .widthIn(max = 520.dp)
                    .heightIn(max = maxDialogH)
                    .border(1.dp, accent.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
            ) {
                Column(
                    modifier = Modifier
                        .padding(18.dp)
                        .verticalScroll(rememberScrollState()),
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
}

@Composable
fun AudioDiagnosticDialog(
    telemetry: AudioTelemetrySnapshot,
    stressTest: StressTestState = StressTestState(),
    onStartStressTest: () -> Unit = {},
    onStopStressTest: () -> Unit = {},
    onToggleTestTone: () -> Unit = {},
    onSelectStableMode: (Boolean) -> Unit = {},
    onResetUnderruns: () -> Unit = {},
    onPanicAudio: () -> Unit = {},
    onDismiss: () -> Unit
) {
    val palette = com.example.ui.theme.LocalStudioPalette.current
    val minutes = telemetry.uptimeSeconds / 60
    val seconds = telemetry.uptimeSeconds % 60
    val uptimeStr = "%02d:%02d".format(minutes, seconds)
    val zeroUnderruns = telemetry.underrunCount == 0
    val cpuColor = when {
        telemetry.cpuLoadPercent < 50f -> palette.positive
        telemetry.cpuLoadPercent < 78f -> palette.secondary
        else -> palette.danger
    }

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
            val isWide = maxWidth >= 560.dp
            val isShort = maxHeight < 420.dp
            val maxDialogHeight = (maxHeight - 12.dp).coerceAtLeast(240.dp)
            val stressColor = when (stressTest.verdict) {
                StressTestVerdict.PASS -> palette.positive
                StressTestVerdict.WARN -> palette.danger
                StressTestVerdict.RUNNING -> palette.secondary
                StressTestVerdict.IDLE -> palette.textSecondary
            }
            val elapsedFmt = "%02d:%02d".format(stressTest.elapsedSec / 60, stressTest.elapsedSec % 60)
            val targetFmt = "%02d:%02d".format(stressTest.targetSec / 60, stressTest.targetSec % 60)
            val stressProgress = if (stressTest.targetSec > 0) {
                (stressTest.elapsedSec.toFloat() / stressTest.targetSec.toFloat()).coerceIn(0f, 1f)
            } else 0f
            val isStable = telemetry.stableBufferMode

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = palette.console,
                modifier = Modifier
                    .fillMaxWidth(if (isWide) 0.96f else 0.94f)
                    .widthIn(max = 880.dp)
                    .heightIn(max = maxDialogHeight)
                    .border(1.dp, palette.primary.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
            ) {
                Column(
                    modifier = Modifier
                        .padding(horizontal = 16.dp, vertical = if (isShort) 8.dp else 12.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(if (isShort) 6.dp else 8.dp)
                ) {
                    // Header row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.GraphicEq,
                                contentDescription = null,
                                tint = palette.primary
                            )
                            Text(
                                text = stringResource(R.string.diag_title),
                                style = MaterialTheme.typography.titleMedium.copy(
                                    color = palette.textPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                        }
                        if (telemetry.isBluetoothOutput) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(palette.secondary.copy(alpha = 0.2f))
                                    .border(1.dp, palette.secondary, RoundedCornerShape(6.dp))
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    text = "Bluetooth · Tampon étendu",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = palette.secondary,
                                        fontWeight = FontWeight.Bold
                                    )
                                )
                            }
                        }
                    }

                    val healthAndCpuContent: @Composable () -> Unit = {
                        Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                            // Underrun health banner
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(
                                        if (zeroUnderruns) palette.positive.copy(alpha = 0.14f) else palette.danger.copy(alpha = 0.16f)
                                    )
                                    .border(
                                        1.dp,
                                        if (zeroUnderruns) palette.positive.copy(alpha = 0.5f) else palette.danger.copy(alpha = 0.6f),
                                        RoundedCornerShape(10.dp)
                                    )
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(9.dp)
                                        .clip(CircleShape)
                                        .background(if (zeroUnderruns) palette.positive else palette.danger)
                                )
                                Text(
                                    text = if (zeroUnderruns) {
                                        "Signal stable · 0 décrochage détecté"
                                    } else {
                                        "${telemetry.underrunCount} décrochage(s) · Tampon élargi auto"
                                    },
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        color = if (zeroUnderruns) palette.positive else palette.danger,
                                        fontWeight = FontWeight.Bold
                                    )
                                )
                            }

                            // Visual CPU load bar
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(palette.surface)
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "Charge DSP (cible < 50 %)",
                                        style = MaterialTheme.typography.bodySmall.copy(color = palette.textSecondary)
                                    )
                                    Text(
                                        text = "%.1f %% · %.0f µs".format(telemetry.cpuLoadPercent, telemetry.renderTimeUs),
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            color = cpuColor,
                                            fontWeight = FontWeight.Bold,
                                            fontFamily = JetBrainsMonoFontFamily
                                        )
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(7.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(palette.background)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth((telemetry.cpuLoadPercent / 100f).coerceIn(0.02f, 1f))
                                            .height(7.dp)
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(cpuColor)
                                    )
                                }
                            }

                            // Stable vs Low-latency mode selector
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { onSelectStableMode(true) },
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        containerColor = if (isStable) palette.primary.copy(alpha = 0.22f) else Color.Transparent,
                                        contentColor = if (isStable) palette.primary else palette.textSecondary
                                    ),
                                    modifier = Modifier.weight(1f).height(48.dp).testTag("diag_mode_stable")
                                ) {
                                    Text("Stable (recommandé)", fontWeight = FontWeight.Bold, fontSize = 11.sp, maxLines = 1)
                                }
                                OutlinedButton(
                                    onClick = { onSelectStableMode(false) },
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        containerColor = if (!isStable) palette.secondary.copy(alpha = 0.22f) else Color.Transparent,
                                        contentColor = if (!isStable) palette.secondary else palette.textSecondary
                                    ),
                                    modifier = Modifier.weight(1f).height(48.dp).testTag("diag_mode_low_latency")
                                ) {
                                    Text("Basse latence", fontWeight = FontWeight.Bold, fontSize = 11.sp, maxLines = 1)
                                }
                            }

                            if (!isStable && telemetry.isBluetoothOutput) {
                                Text(
                                    text = "⚠ Bluetooth actif : le moteur applique automatiquement un tampon sécurisé pour éviter les craquements.",
                                    style = MaterialTheme.typography.labelSmall.copy(color = palette.secondary)
                                )
                            }

                            DiagRow(stringResource(R.string.diag_backend), telemetry.engineModeLabel, palette.primary)
                            DiagRow(stringResource(R.string.diag_sample_rate), "${telemetry.sampleRateHz} Hz", palette.textPrimary)
                            DiagRow(stringResource(R.string.diag_buffer_size), "${telemetry.bufferFrames} frames (burst ${telemetry.burstFrames})", palette.textPrimary)
                            DiagRow(stringResource(R.string.diag_latency), "%.1f ms".format(telemetry.estimatedLatencyMs), palette.secondary)
                        }
                    }

                    val rightPanelContent: @Composable () -> Unit = {
                        Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                            DiagRow(stringResource(R.string.diag_underruns), "${telemetry.underrunCount}", if (zeroUnderruns) palette.positive else palette.danger)
                            DiagRow(stringResource(R.string.diag_voices), "${telemetry.activeVoices} / 32", palette.primary)
                            DiagRow("Mémoire JVM", "${telemetry.usedMemoryMb} / ${telemetry.maxMemoryMb} Mo", palette.textPrimary)
                            DiagRow(stringResource(R.string.diag_uptime), uptimeStr, palette.textPrimary)

                            // 5-Minute Stress Test Card
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(palette.surface)
                                    .border(1.dp, stressColor.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Test de charge 5 min",
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            color = palette.textPrimary,
                                            fontWeight = FontWeight.Bold
                                        )
                                    )
                                    Text(
                                        text = "$elapsedFmt / $targetFmt",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            color = stressColor,
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.Bold
                                        )
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = { stressProgress },
                                    color = stressColor,
                                    trackColor = palette.background,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(3.dp))
                                )
                                Text(
                                    text = stressTest.verdict.label,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = stressColor,
                                        fontWeight = FontWeight.Bold
                                    )
                                )
                                if (stressTest.elapsedSec > 0 || stressTest.isRunning) {
                                    Text(
                                        text = "Moy %.1f%% · Max %.1f%% · ΔXRun ${stressTest.underrunsDuringTest} · V ${stressTest.maxVoices}".format(
                                            stressTest.avgCpuPct, stressTest.maxCpuPct
                                        ),
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            color = palette.textSecondary,
                                            fontFamily = JetBrainsMonoFontFamily
                                        )
                                    )
                                }
                                Button(
                                    onClick = { if (stressTest.isRunning) onStopStressTest() else onStartStressTest() },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (stressTest.isRunning) palette.danger else palette.primary,
                                        contentColor = palette.background
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("diag_stress_test_button")
                                ) {
                                    Text(
                                        text = if (stressTest.isRunning) "Arrêter le test 5 min" else "Démarrer le test 5 min",
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }

                            // Test sinus & recovery controls
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = onToggleTestTone,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (telemetry.testToneActive) palette.danger else palette.secondary,
                                        contentColor = palette.background
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("diag_test_sine_button")
                                ) {
                                    Text(
                                        text = if (telemetry.testToneActive) "Stop sinus" else "Sinus 440Hz",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                        maxLines = 1
                                    )
                                }
                                OutlinedButton(
                                    onClick = onResetUnderruns,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("diag_reset_underruns_button")
                                ) {
                                    Text("RAZ compteurs", fontSize = 11.sp, color = palette.textPrimary, maxLines = 1)
                                }
                            }
                        }
                    }

                    if (isWide) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Box(modifier = Modifier.weight(1.05f)) { healthAndCpuContent() }
                            Box(modifier = Modifier.weight(1f)) { rightPanelContent() }
                        }
                    } else {
                        healthAndCpuContent()
                        rightPanelContent()
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)
                    ) {
                        OutlinedButton(
                            onClick = onPanicAudio,
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = palette.danger),
                            modifier = Modifier.height(48.dp).testTag("diag_panic_button")
                        ) {
                            Text("Panic audio", fontWeight = FontWeight.Bold)
                        }
                        Button(
                            onClick = onDismiss,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = palette.primary,
                                contentColor = palette.background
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
}

@Composable
private fun DiagRow(label: String, value: String, valueColor: Color) {
    val palette = com.example.ui.theme.LocalStudioPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(palette.surface)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall.copy(color = palette.textSecondary, fontSize = 11.sp)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium.copy(
                color = valueColor,
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp
            )
        )
    }
}

@Composable
fun ProjectDialog(
    currentName: String,
    jsonPreview: String,
    statsSummary: String = "",
    onDismiss: () -> Unit,
    onRename: (String) -> Unit,
    onResetDefault: () -> Unit,
    onSaveNow: () -> Unit
) {
    val palette = com.example.ui.theme.LocalStudioPalette.current
    var editedName by remember { mutableStateOf(currentName) }
    var showJson by remember { mutableStateOf(false) }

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
            val maxDialogH = (maxHeight - 16.dp).coerceAtLeast(240.dp)
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = palette.console,
                modifier = Modifier
                    .fillMaxWidth(0.94f)
                    .widthIn(max = 580.dp)
                    .heightIn(max = maxDialogH)
                    .border(1.dp, palette.secondary.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
            ) {
                Column(
                    modifier = Modifier
                        .padding(16.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = stringResource(R.string.project_dialog_title),
                        style = MaterialTheme.typography.titleMedium.copy(color = palette.textPrimary)
                    )

                    if (statsSummary.isNotBlank()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(palette.surface)
                                .border(1.dp, palette.border, RoundedCornerShape(8.dp))
                                .padding(horizontal = 10.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = statsSummary,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = palette.primary,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                        }
                    }

                    OutlinedTextField(
                        value = editedName,
                        onValueChange = { editedName = it },
                        label = { Text(stringResource(R.string.project_name_label)) },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = palette.primary,
                            unfocusedBorderColor = palette.border,
                            focusedLabelColor = palette.primary,
                            focusedTextColor = palette.textPrimary,
                            unfocusedTextColor = palette.textPrimary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("project_name_input")
                    )

                    Text(
                        text = "● ${stringResource(R.string.project_saved_auto)} (JSON v1)",
                        style = MaterialTheme.typography.labelSmall.copy(color = palette.positive)
                    )

                    OutlinedButton(
                        onClick = { showJson = !showJson },
                        modifier = Modifier.height(48.dp)
                    ) {
                        Text(if (showJson) "Masquer l'aperçu JSON" else "Voir l'aperçu JSON du projet", color = palette.primary)
                    }

                    if (showJson) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 180.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(palette.background)
                                .border(1.dp, palette.border, RoundedCornerShape(8.dp))
                                .verticalScroll(rememberScrollState())
                                .padding(8.dp)
                        ) {
                            Text(
                                text = jsonPreview.take(1800) + if (jsonPreview.length > 1800) "\n…" else "",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    color = palette.primary,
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
                            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp), tint = palette.danger)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(stringResource(R.string.project_reset), color = palette.danger)
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(onClick = onDismiss, modifier = Modifier.height(48.dp)) {
                                Text(stringResource(R.string.step_editor_close), color = palette.textSecondary)
                            }
                            Button(
                                onClick = {
                                    onRename(editedName)
                                    onSaveNow()
                                    onDismiss()
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = palette.secondary,
                                    contentColor = palette.background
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
}

@Composable
fun PhaseInfoDialog(
    title: String,
    message: String,
    isAi: Boolean,
    onDismiss: () -> Unit
) {
    val palette = com.example.ui.theme.LocalStudioPalette.current
    val accent = if (isAi) palette.primary else palette.secondary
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
            val maxDialogH = (maxHeight - 16.dp).coerceAtLeast(200.dp)
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = palette.console,
                modifier = Modifier
                    .fillMaxWidth(0.92f)
                    .widthIn(max = 520.dp)
                    .heightIn(max = maxDialogH)
                    .border(1.dp, accent.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
            ) {
                Column(
                    modifier = Modifier
                        .padding(16.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AutoAwesome,
                            contentDescription = null,
                            tint = accent
                        )
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium.copy(color = palette.textPrimary)
                        )
                    }
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodyMedium.copy(color = palette.textSecondary)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        Button(
                            onClick = onDismiss,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = accent,
                                contentColor = palette.background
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
}
