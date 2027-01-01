package com.example.pulseforge.ui.synth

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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Piano
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.pulseforge.model.ChannelData
import com.example.pulseforge.model.ChannelKind
import com.example.pulseforge.model.DrumType
import com.example.pulseforge.model.SynthParams
import com.example.ui.theme.LocalStudioPalette

/**
 * Dedicated visual Synth & Drum sound-design workspace tab.
 */
@Composable
fun SynthStudioScreen(
    channels: List<ChannelData>,
    selectedChannelId: String?,
    onSelectChannel: (String) -> Unit,
    onAddChannelClick: () -> Unit,
    onDeleteChannel: (String) -> Unit,
    onUpdateSynth: (String, SynthParams) -> Unit,
    onUpdateDrumType: (String, DrumType) -> Unit,
    onUpdatePitch: (String, Float) -> Unit,
    onUpdateDecay: (String, Float) -> Unit,
    onUpdateVolume: (String, Float) -> Unit,
    onUpdatePan: (String, Float) -> Unit,
    onResetDrumTuning: (String) -> Unit,
    onBeginEdit: () -> Unit,
    onAuditionChannel: (ChannelData) -> Unit,
    onAuditionNote: (String, Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalStudioPalette.current
    var pendingDelete by remember { mutableStateOf<ChannelData?>(null) }

    val selectedChannel = channels.firstOrNull { it.id == selectedChannelId }
        ?: channels.firstOrNull { it.kind == ChannelKind.POLY_SYNTH }
        ?: channels.firstOrNull()

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 920.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = if (selectedChannel?.kind == ChannelKind.POLY_SYNTH) Icons.Filled.Piano else Icons.Filled.GraphicEq,
                        contentDescription = null,
                        tint = palette.primary
                    )
                    Column {
                        Text(
                            text = "Synthé & Batterie",
                            style = MaterialTheme.typography.titleMedium.copy(color = palette.textPrimary, fontWeight = FontWeight.Bold),
                            maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (selectedChannel?.kind == ChannelKind.POLY_SYNTH) "3 oscillateurs PolyBLEP · Filtre SVF · ADSR" else "Accordage ±12 dt · Déclin temps réel",
                            style = MaterialTheme.typography.labelSmall.copy(color = palette.textSecondary),
                            maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                OutlinedButton(
                    onClick = onAddChannelClick,
                    modifier = Modifier.height(48.dp).testTag("synth_add_channel_button")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, tint = palette.primary, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Canal", color = palette.primary, fontWeight = FontWeight.Bold)
                }
            }

            // Channel selector strip
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                channels.forEach { ch ->
                    val active = ch.id == selectedChannel?.id
                    val accent = Color(ch.colorHex)
                    Row(
                        modifier = Modifier
                            .height(48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (active) accent.copy(alpha = 0.22f) else palette.surface)
                            .border(if (active) 1.5.dp else 1.dp, if (active) accent else palette.borderSubtle, RoundedCornerShape(10.dp))
                            .clickable { onSelectChannel(ch.id) }
                            .testTag("synth_channel_chip_${ch.id}")
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(accent))
                        Text(
                            ch.name,
                            style = MaterialTheme.typography.labelMedium.copy(
                                color = if (active) accent else palette.textPrimary,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                            ),
                            maxLines = 1
                        )
                        Text(
                            if (ch.kind == ChannelKind.POLY_SYNTH) "SYN" else "DRM",
                            style = MaterialTheme.typography.labelSmall.copy(color = palette.textSecondary, fontSize = 9.sp)
                        )
                    }
                }
            }

            // Editor panel
            if (selectedChannel != null) {
                val accent = Color(selectedChannel.colorHex)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.surface)
                        .border(1.dp, palette.border, RoundedCornerShape(14.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(modifier = Modifier.size(12.dp).clip(CircleShape).background(accent))
                            Text(
                                selectedChannel.name,
                                style = MaterialTheme.typography.titleSmall.copy(color = palette.textPrimary, fontWeight = FontWeight.Bold)
                            )
                            Text(
                                if (selectedChannel.kind == ChannelKind.POLY_SYNTH) "SYNTHÉ POLY" else "BATTERIE",
                                style = MaterialTheme.typography.labelSmall.copy(color = accent, fontWeight = FontWeight.Bold, fontSize = 10.sp),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(accent.copy(alpha = 0.14f))
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        if (channels.size > 1) {
                            IconButton(
                                onClick = { pendingDelete = selectedChannel },
                                modifier = Modifier.testTag("synth_delete_channel_button")
                            ) {
                                Icon(Icons.Filled.DeleteOutline, contentDescription = "Supprimer le canal", tint = palette.danger)
                            }
                        }
                    }

                    if (selectedChannel.kind == ChannelKind.POLY_SYNTH) {
                        SynthChannelEditorBody(
                            channel = selectedChannel,
                            onUpdateSynth = { onUpdateSynth(selectedChannel.id, it) },
                            onUpdateVolume = { onUpdateVolume(selectedChannel.id, it) },
                            onUpdatePan = { onUpdatePan(selectedChannel.id, it) },
                            onBeginEdit = onBeginEdit,
                            onNotePress = { midi -> onAuditionNote(selectedChannel.id, midi) }
                        )
                    } else {
                        DrumChannelEditorBody(
                            channel = selectedChannel,
                            onUpdateDrumType = { onUpdateDrumType(selectedChannel.id, it) },
                            onUpdatePitch = { onUpdatePitch(selectedChannel.id, it) },
                            onUpdateDecay = { onUpdateDecay(selectedChannel.id, it) },
                            onUpdateVolume = { onUpdateVolume(selectedChannel.id, it) },
                            onUpdatePan = { onUpdatePan(selectedChannel.id, it) },
                            onResetTuning = { onResetDrumTuning(selectedChannel.id) },
                            onBeginEdit = onBeginEdit,
                            onAudition = { onAuditionChannel(selectedChannel) }
                        )
                    }
                }
            }
            Spacer(Modifier.height(72.dp))
        }
    }

    pendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            containerColor = palette.console,
            title = { Text("Supprimer « ${target.name} » ?", color = palette.textPrimary) },
            text = { Text("Les pas, notes et réglages de mixage de ce canal seront retirés (annulable avec Undo).", color = palette.textSecondary) },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteChannel(target.id)
                        pendingDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.danger, contentColor = palette.background),
                    modifier = Modifier.testTag("confirm_delete_channel_button")
                ) { Text("Supprimer", fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("Annuler", color = palette.textSecondary) }
            }
        )
    }
}
