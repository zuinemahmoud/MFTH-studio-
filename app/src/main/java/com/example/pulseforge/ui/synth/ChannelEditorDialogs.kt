package com.example.pulseforge.ui.synth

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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Piano
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.pulseforge.model.ChannelData
import com.example.pulseforge.model.ChannelKind
import com.example.pulseforge.model.DrumType
import com.example.pulseforge.model.SynthParams
import com.example.ui.theme.LocalStudioPalette

private val CHANNEL_COLOR_SWATCHES = listOf(
    0xFFFF3366L, 0xFF00E5FFL, 0xFFFFD600L, 0xFFB388FFL, 0xFF00E676L, 0xFFFF7043L
)

@Composable
fun ChannelInstrumentSheetDialog(
    channel: ChannelData,
    canDelete: Boolean,
    onRename: (String) -> Unit,
    onUpdateSynth: (SynthParams) -> Unit,
    onUpdateDrumType: (DrumType) -> Unit,
    onUpdatePitch: (Float) -> Unit,
    onUpdateDecay: (Float) -> Unit,
    onUpdateVolume: (Float) -> Unit,
    onUpdatePan: (Float) -> Unit,
    onResetDrumTuning: () -> Unit,
    onDelete: () -> Unit,
    onBeginEdit: () -> Unit,
    onAuditionChannel: () -> Unit,
    onAuditionNote: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalStudioPalette.current
    val accent = Color(channel.colorHex)
    var nameDraft by remember(channel.id) { mutableStateOf(channel.name) }
    var confirmDelete by remember(channel.id) { mutableStateOf(false) }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        BoxWithConstraints(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            val maxH = (maxHeight - 16.dp).coerceAtLeast(300.dp)
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = palette.console,
                modifier = Modifier
                    .fillMaxWidth(0.96f)
                    .widthIn(max = 640.dp)
                    .heightIn(max = maxH)
                    .border(1.5.dp, Brush.linearGradient(listOf(accent, palette.primary)), RoundedCornerShape(18.dp))
                    .testTag("channel_instrument_dialog")
            ) {
                Column(
                    modifier = Modifier.padding(14.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(Modifier.size(12.dp).clip(CircleShape).background(accent))
                            Text(
                                if (channel.kind == ChannelKind.POLY_SYNTH) "Éditeur Synthé" else "Éditeur Batterie",
                                style = MaterialTheme.typography.titleMedium.copy(color = palette.textPrimary, fontWeight = FontWeight.Bold)
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (canDelete) {
                                IconButton(
                                    onClick = { confirmDelete = !confirmDelete },
                                    modifier = Modifier.testTag("sheet_delete_channel_button")
                                ) {
                                    Icon(Icons.Filled.DeleteOutline, contentDescription = "Supprimer le canal", tint = palette.danger)
                                }
                            }
                            IconButton(onClick = onDismiss, modifier = Modifier.testTag("sheet_close_button")) {
                                Icon(Icons.Filled.Close, contentDescription = "Fermer", tint = palette.textSecondary)
                            }
                        }
                    }

                    if (confirmDelete) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(palette.danger.copy(alpha = 0.14f))
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Supprimer ce canal ?", color = palette.danger, fontWeight = FontWeight.Bold)
                            Button(
                                onClick = { onDelete(); onDismiss() },
                                colors = ButtonDefaults.buttonColors(containerColor = palette.danger, contentColor = palette.background),
                                modifier = Modifier.height(48.dp).testTag("sheet_confirm_delete_button")
                            ) { Text("Confirmer", fontWeight = FontWeight.Bold) }
                        }
                    }

                    OutlinedTextField(
                        value = nameDraft,
                        onValueChange = {
                            nameDraft = it.take(24)
                            if (nameDraft.isNotBlank()) onRename(nameDraft)
                        },
                        label = { Text("Nom du canal") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("sheet_channel_name_input")
                    )

                    if (channel.kind == ChannelKind.POLY_SYNTH) {
                        SynthChannelEditorBody(
                            channel = channel,
                            onUpdateSynth = onUpdateSynth,
                            onUpdateVolume = onUpdateVolume,
                            onUpdatePan = onUpdatePan,
                            onBeginEdit = onBeginEdit,
                            onNotePress = onAuditionNote
                        )
                    } else {
                        DrumChannelEditorBody(
                            channel = channel,
                            onUpdateDrumType = onUpdateDrumType,
                            onUpdatePitch = onUpdatePitch,
                            onUpdateDecay = onUpdateDecay,
                            onUpdateVolume = onUpdateVolume,
                            onUpdatePan = onUpdatePan,
                            onResetTuning = onResetDrumTuning,
                            onBeginEdit = onBeginEdit,
                            onAudition = onAuditionChannel
                        )
                    }

                    Button(
                        onClick = onDismiss,
                        colors = ButtonDefaults.buttonColors(containerColor = palette.primary, contentColor = palette.background),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("sheet_done_button")
                    ) { Text("Terminer", fontWeight = FontWeight.Bold) }
                }
            }
        }
    }
}

@Composable
fun AddChannelDialog(
    onCreate: (name: String, kind: ChannelKind, drumType: DrumType, colorHex: Long, synthParams: SynthParams?) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalStudioPalette.current
    var kind by remember { mutableStateOf(ChannelKind.DRUM_SYNTH) }
    var drumType by remember { mutableStateOf(DrumType.KICK) }
    var presetName by remember { mutableStateOf(SYNTH_FACTORY_PRESET_NAMES.first()) }
    var name by remember { mutableStateOf("Kick Custom") }
    var colorHex by remember { mutableStateOf(CHANNEL_COLOR_SWATCHES.first()) }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = palette.console,
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .widthIn(max = 520.dp)
                .border(1.5.dp, Brush.linearGradient(listOf(palette.primary, palette.secondary)), RoundedCornerShape(18.dp))
                .testTag("add_channel_dialog")
        ) {
            Column(
                modifier = Modifier.padding(16.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Ajouter un canal", style = MaterialTheme.typography.titleMedium.copy(color = palette.textPrimary, fontWeight = FontWeight.Bold))
                    IconButton(onClick = onDismiss, modifier = Modifier.testTag("add_channel_close_button")) {
                        Icon(Icons.Filled.Close, contentDescription = "Fermer", tint = palette.textSecondary)
                    }
                }

                // Kind picker
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        ChannelKind.DRUM_SYNTH to ("Batterie" to Icons.Filled.GraphicEq),
                        ChannelKind.POLY_SYNTH to ("Synthé Poly" to Icons.Filled.Piano)
                    ).forEach { (k, pair) ->
                        val active = kind == k
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (active) palette.primary.copy(alpha = 0.2f) else palette.surface)
                                .border(if (active) 1.5.dp else 1.dp, if (active) palette.primary else palette.borderSubtle, RoundedCornerShape(10.dp))
                                .clickable {
                                    kind = k
                                    name = if (k == ChannelKind.POLY_SYNTH) presetName else "${drumType.displayName} 2"
                                }
                                .testTag(if (k == ChannelKind.POLY_SYNTH) "add_kind_synth" else "add_kind_drum"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(pair.second, contentDescription = null, tint = if (active) palette.primary else palette.textSecondary, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(pair.first, color = if (active) palette.primary else palette.textPrimary, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(24) },
                    label = { Text("Nom du canal") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("add_channel_name_input")
                )

                if (kind == ChannelKind.DRUM_SYNTH) {
                    Text("Type de son", style = MaterialTheme.typography.labelSmall.copy(color = palette.textSecondary, fontWeight = FontWeight.Bold))
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        EDITABLE_DRUM_TYPES.forEach { dt ->
                            val active = drumType == dt
                            Box(
                                modifier = Modifier
                                    .height(48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (active) Color(dt.colorHex).copy(alpha = 0.22f) else palette.surface)
                                    .border(1.dp, if (active) Color(dt.colorHex) else palette.borderSubtle, RoundedCornerShape(10.dp))
                                    .clickable { drumType = dt; colorHex = dt.colorHex; name = dt.displayName }
                                    .padding(horizontal = 12.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(dt.displayName, color = if (active) Color(dt.colorHex) else palette.textPrimary, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                } else {
                    Text("Preset de départ", style = MaterialTheme.typography.labelSmall.copy(color = palette.textSecondary, fontWeight = FontWeight.Bold))
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        SYNTH_FACTORY_PRESET_NAMES.forEach { pn ->
                            val active = presetName == pn
                            Box(
                                modifier = Modifier
                                    .height(48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (active) palette.secondary.copy(alpha = 0.22f) else palette.surface)
                                    .border(1.dp, if (active) palette.secondary else palette.borderSubtle, RoundedCornerShape(10.dp))
                                    .clickable { presetName = pn; name = pn }
                                    .padding(horizontal = 12.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(pn, color = if (active) palette.secondary else palette.textPrimary, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                // Color swatches
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CHANNEL_COLOR_SWATCHES.forEach { hex ->
                        val active = colorHex == hex
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(if (active) Color(hex).copy(alpha = 0.22f) else Color.Transparent)
                                .clickable { colorHex = hex },
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(Color(hex))
                                    .border(if (active) 2.5.dp else 0.dp, palette.textPrimary, CircleShape)
                            )
                        }
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f).height(48.dp)) {
                        Text("Annuler", color = palette.textSecondary)
                    }
                    Button(
                        onClick = {
                            val sp = if (kind == ChannelKind.POLY_SYNTH) loadModelSynthPreset(presetName) else null
                            onCreate(name.ifBlank { if (kind == ChannelKind.POLY_SYNTH) presetName else drumType.displayName }, kind, drumType, colorHex, sp)
                            onDismiss()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = palette.primary, contentColor = palette.background),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("add_channel_confirm_button")
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Créer", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
