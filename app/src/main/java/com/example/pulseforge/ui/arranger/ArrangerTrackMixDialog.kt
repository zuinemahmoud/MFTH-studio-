package com.example.pulseforge.ui.arranger

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.pulseforge.model.ArrangerSection
import com.example.pulseforge.model.ArrangerTrack
import com.example.pulseforge.model.MixerChannelData
import com.example.pulseforge.model.TrackRole
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalStudioPalette
import kotlin.math.roundToInt

/**
 * Lot 5: Per-track Mix, FX, and per-section Mute dialog for the Arranger.
 */
@Composable
internal fun ArrangerTrackMixDialog(
    track: ArrangerTrack,
    sections: List<ArrangerSection>,
    linkedMixerChannel: MixerChannelData?,
    onDismiss: () -> Unit,
    onUpdateTrackMix: (volume: Float?, pan: Float?, muted: Boolean?, solo: Boolean?, recordUndo: Boolean) -> Unit,
    onResetTrackMix: () -> Unit,
    onUpdateChannelFx: (channelId: String, sendDelay: Float?, sendReverb: Float?, filterEnabled: Boolean?, filterCutoffHz: Float?, recordUndo: Boolean) -> Unit,
    onToggleSectionMute: (sectionId: String, muted: Boolean) -> Unit,
    onOpenStudio: (TrackRole, String?) -> Unit
) {
    val palette = LocalStudioPalette.current
    val trackAccent = Color(track.colorHex)

    var volState by remember(track.id, track.volume) { mutableFloatStateOf(track.volume) }
    var panState by remember(track.id, track.pan) { mutableFloatStateOf(track.pan) }
    var delayState by remember(linkedMixerChannel?.channelId, linkedMixerChannel?.sendDelay) {
        mutableFloatStateOf(linkedMixerChannel?.sendDelay ?: 0f)
    }
    var reverbState by remember(linkedMixerChannel?.channelId, linkedMixerChannel?.sendReverb) {
        mutableFloatStateOf(linkedMixerChannel?.sendReverb ?: 0f)
    }
    var filterOn by remember(linkedMixerChannel?.channelId, linkedMixerChannel?.filterEnabled) {
        mutableStateOf(linkedMixerChannel?.filterEnabled ?: false)
    }
    var cutoffState by remember(linkedMixerChannel?.channelId, linkedMixerChannel?.filterCutoffHz) {
        mutableFloatStateOf(linkedMixerChannel?.filterCutoffHz ?: 18000f)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.console,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = track.name,
                    style = MaterialTheme.typography.titleMedium.copy(
                        color = palette.textPrimary,
                        fontWeight = FontWeight.Bold
                    ),
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = track.role.label,
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = trackAccent,
                        fontWeight = FontWeight.Bold
                    )
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState())
                    .testTag("track_mix_dialog"),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Mute / Solo / Reset row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ArrangerChip(
                        label = if (track.muted) "Muet actif" else "Muet",
                        active = track.muted,
                        accent = Color(0xFFFF5252),
                        testTag = "track_mix_mute_btn",
                        onClick = { onUpdateTrackMix(null, null, !track.muted, null, true) },
                        modifier = Modifier.weight(1f)
                    )
                    ArrangerChip(
                        label = if (track.solo) "Solo actif" else "Solo",
                        active = track.solo,
                        accent = Color(0xFFFFD600),
                        testTag = "track_mix_solo_btn",
                        onClick = { onUpdateTrackMix(null, null, null, !track.solo, true) },
                        modifier = Modifier.weight(1f)
                    )
                    ArrangerChip(
                        label = "Réinit.",
                        active = false,
                        accent = palette.secondary,
                        testTag = "track_mix_reset_btn",
                        onClick = onResetTrackMix
                    )
                }

                // Volume slider
                Text(
                    text = "Volume piste : ${(volState * 100f).roundToInt()} %",
                    style = MaterialTheme.typography.labelMedium.copy(
                        color = palette.textPrimary,
                        fontFamily = JetBrainsMonoFontFamily
                    )
                )
                Slider(
                    value = volState,
                    onValueChange = {
                        volState = it
                        onUpdateTrackMix(it, null, null, null, false)
                    },
                    onValueChangeFinished = {
                        onUpdateTrackMix(volState, null, null, null, true)
                    },
                    valueRange = 0f..1.5f,
                    colors = SliderDefaults.colors(thumbColor = trackAccent, activeTrackColor = trackAccent),
                    modifier = Modifier.testTag("track_mix_volume_slider")
                )

                // Pan slider
                val panLabel = when {
                    panState < -0.04f -> "Gauche ${(-panState * 100f).roundToInt()} %"
                    panState > 0.04f -> "Droite ${(panState * 100f).roundToInt()} %"
                    else -> "Centre"
                }
                Text(
                    text = "Panoramique : $panLabel",
                    style = MaterialTheme.typography.labelMedium.copy(
                        color = palette.textPrimary,
                        fontFamily = JetBrainsMonoFontFamily
                    )
                )
                Slider(
                    value = panState,
                    onValueChange = {
                        panState = it
                        onUpdateTrackMix(null, it, null, null, false)
                    },
                    onValueChangeFinished = {
                        onUpdateTrackMix(null, panState, null, null, true)
                    },
                    valueRange = -1f..1f,
                    colors = SliderDefaults.colors(thumbColor = palette.secondary, activeTrackColor = palette.secondary),
                    modifier = Modifier.testTag("track_mix_pan_slider")
                )

                // Linked Channel FX section (when track links to a mixer channel)
                val chId = track.channelId
                if (chId != null) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(palette.surface)
                            .border(1.dp, palette.borderSubtle, RoundedCornerShape(8.dp))
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Effets piste (Delay / Réverbe / Filtre)",
                            style = MaterialTheme.typography.labelMedium.copy(
                                color = palette.primary,
                                fontWeight = FontWeight.Bold
                            )
                        )
                        Text(
                            text = "Envoi Delay : ${(delayState * 100f).roundToInt()} %",
                            style = MaterialTheme.typography.labelSmall.copy(color = palette.textSecondary)
                        )
                        Slider(
                            value = delayState,
                            onValueChange = {
                                delayState = it
                                onUpdateChannelFx(chId, it, null, null, null, false)
                            },
                            onValueChangeFinished = { onUpdateChannelFx(chId, delayState, null, null, null, true) },
                            valueRange = 0f..1f
                        )
                        Text(
                            text = "Envoi Réverbe : ${(reverbState * 100f).roundToInt()} %",
                            style = MaterialTheme.typography.labelSmall.copy(color = palette.textSecondary)
                        )
                        Slider(
                            value = reverbState,
                            onValueChange = {
                                reverbState = it
                                onUpdateChannelFx(chId, null, it, null, null, false)
                            },
                            onValueChangeFinished = { onUpdateChannelFx(chId, null, reverbState, null, null, true) },
                            valueRange = 0f..1f
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Filtre passe-bas (${cutoffState.roundToInt()} Hz)",
                                style = MaterialTheme.typography.labelSmall.copy(color = palette.textPrimary)
                            )
                            Switch(
                                checked = filterOn,
                                onCheckedChange = { checked ->
                                    filterOn = checked
                                    onUpdateChannelFx(chId, null, null, checked, null, true)
                                },
                                modifier = Modifier.testTag("track_mix_filter_switch")
                            )
                        }
                        if (filterOn) {
                            Slider(
                                value = cutoffState,
                                onValueChange = {
                                    cutoffState = it
                                    onUpdateChannelFx(chId, null, null, null, it, false)
                                },
                                onValueChangeFinished = { onUpdateChannelFx(chId, null, null, null, cutoffState, true) },
                                valueRange = 80f..18000f
                            )
                        }
                    }
                }

                // Per-section muting toggles
                if (sections.isNotEmpty()) {
                    Text(
                        text = "Couper cette piste par section :",
                        style = MaterialTheme.typography.labelMedium.copy(
                            color = palette.textPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        sections.forEach { sec ->
                            val isSecMuted = sec.id in track.mutedSectionIds
                            Row(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (isSecMuted) Color(0xFFFF5252).copy(alpha = 0.22f) else palette.surface)
                                    .border(
                                        1.dp,
                                        if (isSecMuted) Color(0xFFFF5252) else Color(sec.colorHex).copy(alpha = 0.7f),
                                        RoundedCornerShape(8.dp)
                                    )
                                    .clickable { onToggleSectionMute(sec.id, !isSecMuted) }
                                    .padding(horizontal = 10.dp, vertical = 8.dp)
                                    .testTag("track_mix_section_${sec.id}"),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (isSecMuted) "✕ ${sec.name}" else sec.name,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = if (isSecMuted) Color(0xFFFF8A80) else palette.textPrimary,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.sp
                                    )
                                )
                            }
                        }
                    }
                }

                OutlinedButton(
                    onClick = {
                        onOpenStudio(track.role, track.channelId)
                        onDismiss()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("track_mix_open_studio_btn")
                ) {
                    Text("Ouvrir dans le studio (${track.role.studioHint})")
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = palette.primary, contentColor = Color.Black),
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Text("Fermer", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.minimumInteractiveComponentSize()) {
                Text("OK", color = palette.textSecondary)
            }
        }
    )
}
