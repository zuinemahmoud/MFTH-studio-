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
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.pulseforge.model.ChannelData
import com.example.pulseforge.model.StepData
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalStudioPalette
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
    val palette = LocalStudioPalette.current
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
                color = palette.console,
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
                                style = MaterialTheme.typography.titleMedium.copy(color = palette.textPrimary)
                            )
                        }
                        Switch(
                            checked = active,
                            onCheckedChange = { active = it },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = palette.background,
                                checkedTrackColor = accent
                            )
                        )
                    }

                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = stringResource(R.string.step_editor_velocity),
                                style = MaterialTheme.typography.bodyMedium.copy(color = palette.textSecondary)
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
                                inactiveTrackColor = palette.border
                            ),
                            modifier = Modifier.testTag("step_velocity_slider")
                        )
                    }

                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = stringResource(R.string.step_editor_probability),
                                style = MaterialTheme.typography.bodyMedium.copy(color = palette.textSecondary)
                            )
                            Text(
                                text = "${(probability * 100f).roundToInt()}%",
                                style = MaterialTheme.typography.labelMedium.copy(color = palette.secondary)
                            )
                        }
                        Slider(
                            value = probability,
                            onValueChange = { probability = it },
                            valueRange = 0f..1.0f,
                            colors = SliderDefaults.colors(
                                thumbColor = palette.secondary,
                                activeTrackColor = palette.secondary,
                                inactiveTrackColor = palette.border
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
                                Text(stringResource(R.string.step_editor_close), color = palette.textSecondary)
                            }
                            Button(
                                onClick = {
                                    onSave(active, velocity, probability)
                                    onDismiss()
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = accent,
                                    contentColor = palette.background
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
fun ProjectDialog(
    currentName: String,
    jsonPreview: String,
    statsSummary: String = "",
    onDismiss: () -> Unit,
    onRename: (String) -> Unit,
    onResetDefault: () -> Unit,
    onSaveNow: () -> Unit
) {
    val palette = LocalStudioPalette.current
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
    val palette = LocalStudioPalette.current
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
