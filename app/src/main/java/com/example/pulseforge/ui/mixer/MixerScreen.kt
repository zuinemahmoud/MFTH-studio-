package com.example.pulseforge.ui.mixer

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.pulseforge.audio.AudioTelemetrySnapshot
import com.example.pulseforge.audio.AutomationEvaluator
import com.example.pulseforge.audio.MixerConsolePreset
import com.example.pulseforge.model.ChannelData
import com.example.pulseforge.model.MasterFxData
import com.example.pulseforge.model.MixerChannelData
import com.example.pulseforge.model.PulseForgeProject
import com.example.pulseforge.synth.MixerMath
import com.example.ui.theme.LocalStudioPalette

@Composable
fun MixerScreen(
    project: PulseForgeProject,
    telemetry: AudioTelemetrySnapshot,
    recordingAutomation: Boolean,
    onToggleRecordAutomation: () -> Unit,
    onBeginSliderEdit: () -> Unit,
    onUpdateMixerChannel: (String, (MixerChannelData) -> MixerChannelData) -> Unit,
    onResetMixerChannel: (String) -> Unit,
    onUpdateMasterFx: ((MasterFxData) -> MasterFxData) -> Unit,
    onRecordAutoParam: (targetParam: String, normalizedValue: Float) -> Unit,
    onToggleMute: (String) -> Unit,
    onToggleSolo: (String) -> Unit,
    onAuditionChannel: (ChannelData) -> Unit,
    onMasterVolumeChange: (Float) -> Unit,
    onOpenContextualActions: () -> Unit = {},
    onApplyMixerPreset: (MixerConsolePreset) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val palette = LocalStudioPalette.current
    val anySolo = project.channels.any { it.solo }
    var inspectedChannelId by remember { mutableStateOf<String?>(null) }
    var showMasterFxDialog by remember { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.console)
                .border(0.5.dp, palette.borderSubtle)
                .padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "MIXEUR",
                style = MaterialTheme.typography.labelLarge.copy(
                    color = palette.secondary,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )
            )
            Text(
                text = if (anySolo) "${project.channels.count { it.solo }} solo actif" else "${project.channels.size} canaux · 2 bus",
                style = MaterialTheme.typography.labelSmall.copy(
                    color = if (anySolo) palette.primary else palette.textSecondary
                )
            )
            Spacer(modifier = Modifier.weight(1f))

            Row(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .height(48.dp)
                    .padding(vertical = 6.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (recordingAutomation) palette.danger.copy(alpha = 0.22f) else palette.surface)
                    .border(
                        1.dp,
                        if (recordingAutomation) palette.danger else palette.border,
                        RoundedCornerShape(8.dp)
                    )
                    .clickable(onClick = onToggleRecordAutomation)
                    .padding(horizontal = 10.dp)
                    .testTag("mixer_rec_auto_button"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.FiberManualRecord,
                    contentDescription = "Enregistrer les automations",
                    tint = if (recordingAutomation) palette.danger else palette.textMuted,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = if (recordingAutomation) "REC AUTO ON" else "REC AUTO",
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = if (recordingAutomation) palette.danger else palette.textSecondary,
                        fontWeight = FontWeight.Bold
                    )
                )
            }

            Row(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .height(48.dp)
                    .padding(vertical = 6.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(palette.primary.copy(alpha = 0.16f))
                    .border(1.dp, palette.primary.copy(alpha = 0.7f), RoundedCornerShape(8.dp))
                    .clickable { showMasterFxDialog = true }
                    .padding(horizontal = 10.dp)
                    .testTag("mixer_master_fx_button"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Tune,
                    contentDescription = "Effets bus et master",
                    tint = palette.primary,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = "BUS & MASTER FX",
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = palette.primary,
                        fontWeight = FontWeight.Bold
                    )
                )
            }

            Row(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .height(48.dp)
                    .padding(vertical = 6.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(palette.secondary.copy(alpha = 0.14f))
                    .border(1.dp, palette.secondary.copy(alpha = 0.7f), RoundedCornerShape(8.dp))
                    .clickable(onClick = onOpenContextualActions)
                    .padding(horizontal = 10.dp)
                    .testTag("mixer_contextual_actions_button"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Bolt,
                    contentDescription = "Presets et actions rapides du mixeur",
                    tint = palette.secondary,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = "Actions",
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = palette.secondary,
                        fontWeight = FontWeight.Bold
                    )
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.background.copy(alpha = 0.5f))
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 10.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "Presets :",
                style = MaterialTheme.typography.labelSmall.copy(
                    color = palette.primary,
                    fontWeight = FontWeight.Bold
                )
            )
            MixerConsolePreset.entries.forEach { preset ->
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .height(48.dp)
                        .padding(vertical = 8.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(palette.surface)
                        .border(1.dp, palette.secondary.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                        .clickable { onApplyMixerPreset(preset) }
                        .padding(horizontal = 10.dp)
                        .testTag("mixer_preset_${preset.id}"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = preset.label,
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = palette.textPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                project.channels.forEachIndexed { idx, channel ->
                    val mix = project.mixerFor(channel.id)
                    val peak = telemetry.channelPeaks.getOrNull(idx) ?: 0f
                    val rms = telemetry.channelRms.getOrNull(idx) ?: 0f
                    val grDb = telemetry.channelGrDb.getOrNull(idx) ?: 0f
                    val soloDimmed = anySolo && !channel.solo
                    val mutedEff = channel.muted || soloDimmed

                    MixerChannelStrip(
                        channel = channel,
                        mixer = mix,
                        peak = peak,
                        rms = rms,
                        gainReductionDb = grDb,
                        mutedEffective = mutedEff,
                        soloDimmed = soloDimmed,
                        onAudition = { onAuditionChannel(channel) },
                        onToggleMute = { onToggleMute(channel.id) },
                        onToggleSolo = { onToggleSolo(channel.id) },
                        onBeginSliderEdit = onBeginSliderEdit,
                        onGainDbChange = { newDb ->
                            onUpdateMixerChannel(channel.id) { it.copy(gainDb = newDb) }
                            onRecordAutoParam(
                                AutomationEvaluator.channelVolumeParam(channel.id),
                                MixerMath.dbToNormalized(newDb)
                            )
                        },
                        onPanChange = { newPan ->
                            onUpdateMixerChannel(channel.id) { it.copy(pan = newPan) }
                            onRecordAutoParam(
                                AutomationEvaluator.channelPanParam(channel.id),
                                (newPan + 1f) * 0.5f
                            )
                        },
                        onOpenFx = { inspectedChannelId = channel.id }
                    )
                }
            }

            MasterAndBusStrip(
                masterVolume = project.masterVolume,
                masterFx = project.masterFx,
                telemetry = telemetry,
                onBeginSliderEdit = onBeginSliderEdit,
                onMasterVolumeChange = onMasterVolumeChange,
                onOpenMasterFx = { showMasterFxDialog = true }
            )
        }
    }

    inspectedChannelId?.let { chId ->
        val channel = project.channels.firstOrNull { it.id == chId }
        if (channel != null) {
            ChannelFxDialog(
                channel = channel,
                mixer = project.mixerFor(chId),
                allChannels = project.channels,
                gainReductionDb = telemetry.channelGrDb.getOrNull(project.channels.indexOfFirst { it.id == chId }) ?: 0f,
                onDismiss = { inspectedChannelId = null },
                onBeginSliderEdit = onBeginSliderEdit,
                onUpdate = { transform -> onUpdateMixerChannel(chId, transform) },
                onRecordAutoParam = onRecordAutoParam,
                onReset = { onResetMixerChannel(chId) }
            )
        }
    }

    if (showMasterFxDialog) {
        MasterFxDialog(
            masterFx = project.masterFx,
            bpm = project.bpm,
            masterGrDb = telemetry.masterGrDb,
            onDismiss = { showMasterFxDialog = false },
            onBeginSliderEdit = onBeginSliderEdit,
            onUpdate = onUpdateMasterFx,
            onRecordAutoParam = onRecordAutoParam
        )
    }
}

