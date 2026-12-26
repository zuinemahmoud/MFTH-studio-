package com.example.pulseforge.ui.mixer

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.pulseforge.audio.AudioTelemetrySnapshot
import com.example.pulseforge.audio.AutomationEvaluator
import com.example.pulseforge.audio.MixerConsolePreset
import com.example.pulseforge.model.ChannelData
import com.example.pulseforge.model.MasterFxData
import com.example.pulseforge.model.MixerChannelData
import com.example.pulseforge.model.PulseForgeProject
import com.example.pulseforge.synth.MixerMath
import com.example.ui.theme.ConsoleSlate
import com.example.ui.theme.CyberAmber
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.NeonCoral
import com.example.ui.theme.NeonMint
import com.example.ui.theme.RackBorder
import com.example.ui.theme.RackBorderSubtle
import com.example.ui.theme.RackSurface
import com.example.ui.theme.RackSurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VoidBlack
import kotlin.math.abs
import kotlin.math.roundToInt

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
    val anySolo = project.channels.any { it.solo }
    var inspectedChannelId by remember { mutableStateOf<String?>(null) }
    var showMasterFxDialog by remember { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxSize()) {
        // Compact Mixer Toolbar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(ConsoleSlate)
                .border(0.5.dp, RackBorderSubtle)
                .padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "MIXEUR",
                style = MaterialTheme.typography.labelLarge.copy(
                    color = ElectricCyan,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )
            )
            Text(
                text = "${project.channels.size} canaux · 2 bus d'envoi",
                style = MaterialTheme.typography.labelSmall.copy(color = TextSecondary)
            )
            Spacer(modifier = Modifier.weight(1f))

            // Record live automation knob movements pill
            Row(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .height(48.dp)
                    .padding(vertical = 6.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (recordingAutomation) NeonCoral.copy(alpha = 0.22f) else RackSurface)
                    .border(
                        1.dp,
                        if (recordingAutomation) NeonCoral else RackBorder,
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
                    tint = if (recordingAutomation) NeonCoral else TextMuted,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = if (recordingAutomation) "REC AUTO ON" else "REC AUTO",
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = if (recordingAutomation) NeonCoral else TextSecondary,
                        fontWeight = FontWeight.Bold
                    )
                )
            }

            // Send Bus & Master FX button
            Row(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .height(48.dp)
                    .padding(vertical = 6.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(CyberAmber.copy(alpha = 0.16f))
                    .border(1.dp, CyberAmber.copy(alpha = 0.7f), RoundedCornerShape(8.dp))
                    .clickable { showMasterFxDialog = true }
                    .padding(horizontal = 10.dp)
                    .testTag("mixer_master_fx_button"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Tune,
                    contentDescription = "Effets bus et master",
                    tint = CyberAmber,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = "BUS & MASTER FX",
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = CyberAmber,
                        fontWeight = FontWeight.Bold
                    )
                )
            }

            // Contextual Presets / Quick Actions button
            Row(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .height(48.dp)
                    .padding(vertical = 6.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(ElectricCyan.copy(alpha = 0.14f))
                    .border(1.dp, ElectricCyan.copy(alpha = 0.7f), RoundedCornerShape(8.dp))
                    .clickable(onClick = onOpenContextualActions)
                    .padding(horizontal = 10.dp)
                    .testTag("mixer_contextual_actions_button"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Bolt,
                    contentDescription = "Presets et actions rapides du mixeur",
                    tint = ElectricCyan,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = "Actions",
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = ElectricCyan,
                        fontWeight = FontWeight.Bold
                    )
                )
            }
        }

        // 1-tap Mixer console preset bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(VoidBlack.copy(alpha = 0.5f))
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 10.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "Presets :",
                style = MaterialTheme.typography.labelSmall.copy(
                    color = CyberAmber,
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
                        .background(RackSurface)
                        .border(1.dp, ElectricCyan.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                        .clickable { onApplyMixerPreset(preset) }
                        .padding(horizontal = 10.dp)
                        .testTag("mixer_preset_${preset.id}"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = preset.label,
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    )
                }
            }
        }

        // Main console area: scrollable channel strips + pinned Master/Send strip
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
                    val mutedEff = channel.muted || (anySolo && !channel.solo)

                    MixerChannelStrip(
                        channel = channel,
                        mixer = mix,
                        peak = peak,
                        rms = rms,
                        gainReductionDb = grDb,
                        mutedEffective = mutedEff,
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

            // Pinned Send Buses + Master Strip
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

@Composable
private fun MixerChannelStrip(
    channel: ChannelData,
    mixer: MixerChannelData,
    peak: Float,
    rms: Float,
    gainReductionDb: Float,
    mutedEffective: Boolean,
    onAudition: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleSolo: () -> Unit,
    onBeginSliderEdit: () -> Unit,
    onGainDbChange: (Float) -> Unit,
    onPanChange: (Float) -> Unit,
    onOpenFx: () -> Unit
) {
    val accent = Color(channel.colorHex)
    val fxActive = mixer.filterEnabled || mixer.compEnabled || mixer.saturation > 0.02f ||
        abs(mixer.eqLowDb) > 0.2f || abs(mixer.eqMidDb) > 0.2f || abs(mixer.eqHighDb) > 0.2f ||
        mixer.sidechainAmount > 0.02f || mixer.sendDelay > 0.02f || mixer.sendReverb > 0.02f

    var panDragging by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .width(114.dp)
            .fillMaxHeight()
            .clip(RoundedCornerShape(10.dp))
            .background(RackSurface)
            .border(
                1.dp,
                if (fxActive) accent.copy(alpha = 0.55f) else RackBorder,
                RoundedCornerShape(10.dp)
            )
            .padding(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        // Channel Header (tap to audition)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .minimumInteractiveComponentSize()
                .height(48.dp)
                .clip(RoundedCornerShape(7.dp))
                .background(accent.copy(alpha = if (mutedEffective) 0.08f else 0.18f))
                .border(1.dp, accent.copy(alpha = if (mutedEffective) 0.25f else 0.65f), RoundedCornerShape(7.dp))
                .clickable(onClick = onAudition)
                .padding(horizontal = 6.dp)
                .testTag("mixer_strip_${channel.id}"),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = channel.drumType.shortLabel,
                    style = MaterialTheme.typography.labelLarge.copy(
                        color = if (mutedEffective) TextMuted else accent,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold
                    )
                )
                Text(
                    text = channel.name,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = TextSecondary,
                        fontSize = 9.sp
                    )
                )
            }
        }

        // FX badges + open dialog button (48dp touch height)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .minimumInteractiveComponentSize()
                .height(34.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(if (fxActive) ElectricCyan.copy(alpha = 0.16f) else RackSurfaceElevated)
                .border(
                    0.8.dp,
                    if (fxActive) ElectricCyan.copy(alpha = 0.7f) else RackBorderSubtle,
                    RoundedCornerShape(6.dp)
                )
                .clickable(onClick = onOpenFx)
                .padding(horizontal = 6.dp)
                .testTag("mixer_fx_${channel.id}"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "FX",
                style = MaterialTheme.typography.labelSmall.copy(
                    color = if (fxActive) ElectricCyan else TextSecondary,
                    fontWeight = FontWeight.Bold
                )
            )
            Text(
                text = buildString {
                    if (mixer.sendDelay > 0.05f) append("D")
                    if (mixer.sendReverb > 0.05f) append("R")
                    if (mixer.sidechainAmount > 0.05f) append("SC")
                    if (isEmpty()) append("EQ·C")
                },
                style = MaterialTheme.typography.labelSmall.copy(
                    color = if (fxActive) CyberAmber else TextMuted,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 9.sp
                )
            )
        }

        // Middle area: vertical Peak/RMS VU Meter + Vertical dB Fader
        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically
        ) {
            VerticalVuMeter(
                peak = peak,
                rms = rms,
                accentColor = accent,
                gainReductionDb = gainReductionDb,
                modifier = Modifier
                    .width(20.dp)
                    .fillMaxHeight()
                    .padding(vertical = 4.dp)
            )
            VerticalDbFader(
                gainDb = mixer.gainDb,
                accentColor = accent,
                onDragStart = onBeginSliderEdit,
                onGainDbChange = onGainDbChange,
                modifier = Modifier
                    .width(48.dp)
                    .fillMaxHeight()
            )
        }

        // dB readout
        Text(
            text = MixerMath.formatDb(mixer.gainDb),
            style = MaterialTheme.typography.labelSmall.copy(
                color = if (mixer.gainDb > 0.1f) CyberAmber else TextPrimary,
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 10.sp
            ),
            textAlign = TextAlign.Center
        )

        // Compact Pan Slider
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = when {
                    abs(mixer.pan) < 0.04f -> "C"
                    mixer.pan < 0f -> "G${(-mixer.pan * 100).roundToInt()}"
                    else -> "D${(mixer.pan * 100).roundToInt()}"
                },
                style = MaterialTheme.typography.labelSmall.copy(
                    color = TextMuted,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 9.sp
                ),
                modifier = Modifier.width(26.dp)
            )
            Slider(
                value = mixer.pan,
                onValueChange = {
                    if (!panDragging) {
                        panDragging = true
                        onBeginSliderEdit()
                    }
                    onPanChange(it)
                },
                onValueChangeFinished = { panDragging = false },
                valueRange = -1f..1f,
                colors = SliderDefaults.colors(
                    thumbColor = ElectricCyan,
                    activeTrackColor = ElectricCyan.copy(alpha = 0.7f),
                    inactiveTrackColor = RackBorder
                ),
                modifier = Modifier
                    .weight(1f)
                    .height(24.dp)
            )
        }

        // Mute / Solo 48dp accessible row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .height(48.dp)
                    .padding(vertical = 6.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (channel.muted) NeonCoral.copy(alpha = 0.28f) else RackSurfaceElevated)
                    .border(
                        1.dp,
                        if (channel.muted) NeonCoral else RackBorderSubtle,
                        RoundedCornerShape(6.dp)
                    )
                    .clickable(onClick = onToggleMute)
                    .testTag("mixer_mute_${channel.id}"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "M",
                    style = MaterialTheme.typography.labelMedium.copy(
                        color = if (channel.muted) NeonCoral else TextSecondary,
                        fontWeight = FontWeight.Bold
                    )
                )
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .height(48.dp)
                    .padding(vertical = 6.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (channel.solo) CyberAmber.copy(alpha = 0.28f) else RackSurfaceElevated)
                    .border(
                        1.dp,
                        if (channel.solo) CyberAmber else RackBorderSubtle,
                        RoundedCornerShape(6.dp)
                    )
                    .clickable(onClick = onToggleSolo)
                    .testTag("mixer_solo_${channel.id}"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "S",
                    style = MaterialTheme.typography.labelMedium.copy(
                        color = if (channel.solo) CyberAmber else TextSecondary,
                        fontWeight = FontWeight.Bold
                    )
                )
            }
        }
    }
}

@Composable
private fun MasterAndBusStrip(
    masterVolume: Float,
    masterFx: MasterFxData,
    telemetry: AudioTelemetrySnapshot,
    onBeginSliderEdit: () -> Unit,
    onMasterVolumeChange: (Float) -> Unit,
    onOpenMasterFx: () -> Unit
) {
    val masterDb = MixerMath.linearToDb(masterVolume.coerceAtLeast(0.0001f))
    Column(
        modifier = Modifier
            .width(126.dp)
            .fillMaxHeight()
            .clip(RoundedCornerShape(10.dp))
            .background(
                Brush.verticalGradient(
                    listOf(RackSurfaceElevated, ConsoleSlate)
                )
            )
            .border(1.5.dp, CyberAmber.copy(alpha = 0.65f), RoundedCornerShape(10.dp))
            .padding(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
                .clip(RoundedCornerShape(7.dp))
                .background(CyberAmber.copy(alpha = 0.2f))
                .border(1.dp, CyberAmber, RoundedCornerShape(7.dp))
                .clickable(onClick = onOpenMasterFx),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "MASTER",
                style = MaterialTheme.typography.labelLarge.copy(
                    color = CyberAmber,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold
                )
            )
        }

        // Send Bus status pills
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(4.dp))
                    .background(if (masterFx.delayEnabled) ElectricCyan.copy(alpha = 0.16f) else VoidBlack)
                    .border(0.6.dp, if (masterFx.delayEnabled) ElectricCyan else RackBorderSubtle, RoundedCornerShape(4.dp))
                    .clickable(onClick = onOpenMasterFx)
                    .padding(vertical = 3.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "D ${masterFx.delayDivision}",
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = if (masterFx.delayEnabled) ElectricCyan else TextMuted,
                        fontSize = 8.sp,
                        fontFamily = JetBrainsMonoFontFamily
                    )
                )
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(4.dp))
                    .background(if (masterFx.reverbEnabled) CyberAmber.copy(alpha = 0.16f) else VoidBlack)
                    .border(0.6.dp, if (masterFx.reverbEnabled) CyberAmber else RackBorderSubtle, RoundedCornerShape(4.dp))
                    .clickable(onClick = onOpenMasterFx)
                    .padding(vertical = 3.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "RVB ${(masterFx.reverbMix * 100).toInt()}%",
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = if (masterFx.reverbEnabled) CyberAmber else TextMuted,
                        fontSize = 8.sp,
                        fontFamily = JetBrainsMonoFontFamily
                    )
                )
            }
        }

        // Stereo L/R Peak/RMS VU Meters + Master Fader
        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically
        ) {
            VerticalVuMeter(
                peak = telemetry.peakLeft,
                rms = telemetry.rmsLeft,
                accentColor = ElectricCyan,
                gainReductionDb = telemetry.masterGrDb,
                modifier = Modifier
                    .width(14.dp)
                    .fillMaxHeight()
                    .padding(vertical = 4.dp)
            )
            VerticalVuMeter(
                peak = telemetry.peakRight,
                rms = telemetry.rmsRight,
                accentColor = ElectricCyan,
                gainReductionDb = 0f,
                modifier = Modifier
                    .width(14.dp)
                    .fillMaxHeight()
                    .padding(vertical = 4.dp)
            )
            VerticalDbFader(
                gainDb = MixerMath.normalizedToDb((masterVolume / 1.25f).coerceIn(0f, 1f)),
                accentColor = CyberAmber,
                onDragStart = onBeginSliderEdit,
                onGainDbChange = { db ->
                    val norm = MixerMath.dbToNormalized(db)
                    onMasterVolumeChange((norm * 1.25f).coerceIn(0f, 1.25f))
                },
                modifier = Modifier
                    .width(48.dp)
                    .fillMaxHeight()
            )
        }

        Text(
            text = "${if (masterDb <= -47.5f) "-∞" else "%.1f".format(masterDb)} dB",
            style = MaterialTheme.typography.labelSmall.copy(
                color = CyberAmber,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold
            )
        )
        Text(
            text = "Limiteur actif · GR ${"%.1f".format(telemetry.masterGrDb)}",
            style = MaterialTheme.typography.labelSmall.copy(
                color = TextMuted,
                fontSize = 8.sp,
                fontFamily = JetBrainsMonoFontFamily
            ),
            maxLines = 1
        )
    }
}

@Composable
private fun VerticalVuMeter(
    peak: Float,
    rms: Float,
    accentColor: Color,
    gainReductionDb: Float,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        drawRoundRect(
            color = VoidBlack,
            cornerRadius = CornerRadius(4.dp.toPx())
        )
        val segments = 16
        val gap = 2.dp.toPx()
        val segH = ((h - gap * (segments + 1)) / segments).coerceAtLeast(1f)

        val rmsLevel = rms.coerceIn(0f, 1f)
        val peakLevel = peak.coerceIn(0f, 1f)

        for (s in 0 until segments) {
            val frac = (s + 1).toFloat() / segments
            val y = h - gap - (s + 1) * segH - s * gap
            val color = when {
                frac > 0.88f -> NeonCoral
                frac > 0.72f -> CyberAmber
                frac > 0.45f -> ElectricCyan
                else -> NeonMint
            }
            val lit = rmsLevel >= frac * 0.85f
            val peakDot = peakLevel >= frac && peakLevel < frac + (1f / segments) * 1.4f
            drawRoundRect(
                color = when {
                    lit -> color
                    peakDot -> color.copy(alpha = 0.95f)
                    else -> color.copy(alpha = 0.12f)
                },
                topLeft = Offset(2.dp.toPx(), y),
                size = Size(w - 4.dp.toPx(), segH),
                cornerRadius = CornerRadius(1.5.dp.toPx())
            )
        }

        // Top gain reduction indicator bar (amber/coral downward ducking)
        if (gainReductionDb < -0.5f) {
            val grFrac = (abs(gainReductionDb) / 18f).coerceIn(0f, 1f)
            drawRoundRect(
                color = accentColor.copy(alpha = 0.85f),
                topLeft = Offset(0f, 0f),
                size = Size(w, h * grFrac * 0.4f),
                cornerRadius = CornerRadius(2.dp.toPx())
            )
        }
    }
}

@Composable
private fun VerticalDbFader(
    gainDb: Float,
    accentColor: Color,
    onDragStart: () -> Unit,
    onGainDbChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val norm = MixerMath.dbToNormalized(gainDb)
    var currentNorm by remember(gainDb) { mutableStateOf(norm) }

    Box(
        modifier = modifier
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragStart = { onDragStart() },
                    onVerticalDrag = { _, dragAmount ->
                        val delta = -dragAmount / size.height.toFloat().coerceAtLeast(1f)
                        currentNorm = (currentNorm + delta).coerceIn(0f, 1f)
                        onGainDbChange(MixerMath.normalizedToDb(currentNorm))
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width * 0.5f
            val padY = 12.dp.toPx()
            val trackH = (size.height - padY * 2f).coerceAtLeast(10f)

            // Rail
            drawRoundRect(
                color = VoidBlack,
                topLeft = Offset(cx - 3.dp.toPx(), padY),
                size = Size(6.dp.toPx(), trackH),
                cornerRadius = CornerRadius(3.dp.toPx())
            )
            // 0 dB unity tick
            val zeroNorm = MixerMath.dbToNormalized(0f)
            val zeroY = padY + (1f - zeroNorm) * trackH
            drawLine(
                color = TextMuted.copy(alpha = 0.7f),
                start = Offset(cx - 12.dp.toPx(), zeroY),
                end = Offset(cx + 12.dp.toPx(), zeroY),
                strokeWidth = 1.dp.toPx()
            )
            // Active fill
            val thumbY = padY + (1f - currentNorm) * trackH
            drawRoundRect(
                color = accentColor.copy(alpha = 0.75f),
                topLeft = Offset(cx - 2.5.dp.toPx(), thumbY),
                size = Size(5.dp.toPx(), (padY + trackH) - thumbY),
                cornerRadius = CornerRadius(3.dp.toPx())
            )
            // Fader cap
            val capW = 30.dp.toPx()
            val capH = 16.dp.toPx()
            drawRoundRect(
                color = RackSurfaceElevated,
                topLeft = Offset(cx - capW / 2f, thumbY - capH / 2f),
                size = Size(capW, capH),
                cornerRadius = CornerRadius(4.dp.toPx())
            )
            drawRoundRect(
                color = accentColor,
                topLeft = Offset(cx - capW / 2f + 4.dp.toPx(), thumbY - 1.5.dp.toPx()),
                size = Size(capW - 8.dp.toPx(), 3.dp.toPx()),
                cornerRadius = CornerRadius(1.5.dp.toPx())
            )
        }
    }
}

@Composable
private fun ChannelFxDialog(
    channel: ChannelData,
    mixer: MixerChannelData,
    allChannels: List<ChannelData>,
    gainReductionDb: Float,
    onDismiss: () -> Unit,
    onBeginSliderEdit: () -> Unit,
    onUpdate: ((MixerChannelData) -> MixerChannelData) -> Unit,
    onRecordAutoParam: (String, Float) -> Unit,
    onReset: () -> Unit
) {
    val accent = Color(channel.colorHex)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .clip(RoundedCornerShape(16.dp))
                .border(1.5.dp, accent.copy(alpha = 0.7f), RoundedCornerShape(16.dp)),
            color = ConsoleSlate
        ) {
            Column(
                modifier = Modifier
                    .padding(14.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(accent)
                        )
                        Text(
                            text = "Effets · ${channel.name}",
                            style = MaterialTheme.typography.titleMedium.copy(
                                color = TextPrimary,
                                fontWeight = FontWeight.Bold
                            )
                        )
                        Text(
                            text = "GR ${"%.1f".format(gainReductionDb)} dB",
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = CyberAmber,
                                fontFamily = JetBrainsMonoFontFamily
                            )
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedButton(
                            onClick = onReset,
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = TextSecondary),
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.Filled.RestartAlt, contentDescription = "Réinitialiser", modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Reset")
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Filled.Close, contentDescription = "Fermer", tint = TextPrimary)
                        }
                    }
                }

                // EQ 3 bandes
                SectionBox(title = "EQ 3 bandes", accent = ElectricCyan) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        FxSliderCell(
                            label = "Basses 120 Hz",
                            valueText = "${if (mixer.eqLowDb >= 0) "+" else ""}${"%.1f".format(mixer.eqLowDb)} dB",
                            value = mixer.eqLowDb,
                            range = -15f..15f,
                            color = ElectricCyan,
                            onStart = onBeginSliderEdit,
                            onChange = { v ->
                                onUpdate { it.copy(eqLowDb = v) }
                                onRecordAutoParam(AutomationEvaluator.channelEqLowParam(channel.id), (v + 15f) / 30f)
                            },
                            modifier = Modifier.weight(1f)
                        )
                        FxSliderCell(
                            label = "Médiums 1 kHz",
                            valueText = "${if (mixer.eqMidDb >= 0) "+" else ""}${"%.1f".format(mixer.eqMidDb)} dB",
                            value = mixer.eqMidDb,
                            range = -15f..15f,
                            color = ElectricCyan,
                            onStart = onBeginSliderEdit,
                            onChange = { v ->
                                onUpdate { it.copy(eqMidDb = v) }
                                onRecordAutoParam(AutomationEvaluator.channelEqMidParam(channel.id), (v + 15f) / 30f)
                            },
                            modifier = Modifier.weight(1f)
                        )
                        FxSliderCell(
                            label = "Aigus 8 kHz",
                            valueText = "${if (mixer.eqHighDb >= 0) "+" else ""}${"%.1f".format(mixer.eqHighDb)} dB",
                            value = mixer.eqHighDb,
                            range = -15f..15f,
                            color = ElectricCyan,
                            onStart = onBeginSliderEdit,
                            onChange = { v ->
                                onUpdate { it.copy(eqHighDb = v) }
                                onRecordAutoParam(AutomationEvaluator.channelEqHighParam(channel.id), (v + 15f) / 30f)
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // Filter & Saturation
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionBox(title = "Filtre multimode", accent = CyberAmber, modifier = Modifier.weight(1.3f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Switch(
                                checked = mixer.filterEnabled,
                                onCheckedChange = { onUpdate { m -> m.copy(filterEnabled = it) } },
                                colors = SwitchDefaults.colors(checkedTrackColor = CyberAmber.copy(alpha = 0.6f), checkedThumbColor = CyberAmber)
                            )
                            listOf("LP", "HP", "BP").forEach { mode ->
                                val selected = mixer.filterMode == mode
                                Box(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .height(36.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(if (selected) CyberAmber.copy(alpha = 0.25f) else RackSurfaceElevated)
                                        .border(1.dp, if (selected) CyberAmber else RackBorderSubtle, RoundedCornerShape(6.dp))
                                        .clickable { onUpdate { it.copy(filterMode = mode, filterEnabled = true) } }
                                        .padding(horizontal = 10.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(mode, style = MaterialTheme.typography.labelSmall.copy(color = if (selected) CyberAmber else TextSecondary, fontWeight = FontWeight.Bold))
                                }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            val cutNorm = MixerMath.cutoffHzToNormalized(mixer.filterCutoffHz)
                            FxSliderCell(
                                label = "Fréquence",
                                valueText = if (mixer.filterCutoffHz >= 1000) "${"%.1f".format(mixer.filterCutoffHz / 1000f)} kHz" else "${mixer.filterCutoffHz.toInt()} Hz",
                                value = cutNorm,
                                range = 0f..1f,
                                color = CyberAmber,
                                onStart = onBeginSliderEdit,
                                onChange = { n ->
                                    val hz = MixerMath.normalizedToCutoffHz(n)
                                    onUpdate { it.copy(filterCutoffHz = hz, filterEnabled = true) }
                                    onRecordAutoParam(AutomationEvaluator.channelCutoffParam(channel.id), n)
                                },
                                modifier = Modifier.weight(1f)
                            )
                            FxSliderCell(
                                label = "Résonance",
                                valueText = "${(mixer.filterResonance * 100).toInt()}%",
                                value = mixer.filterResonance,
                                range = 0f..0.92f,
                                color = CyberAmber,
                                onStart = onBeginSliderEdit,
                                onChange = { v -> onUpdate { it.copy(filterResonance = v, filterEnabled = true) } },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    SectionBox(title = "Saturation & Envois", accent = NeonCoral, modifier = Modifier.weight(1f)) {
                        FxSliderCell(
                            label = "Saturation",
                            valueText = "${(mixer.saturation * 100).toInt()}%",
                            value = mixer.saturation,
                            range = 0f..1f,
                            color = NeonCoral,
                            onStart = onBeginSliderEdit,
                            onChange = { v ->
                                onUpdate { it.copy(saturation = v) }
                                onRecordAutoParam(AutomationEvaluator.channelSatParam(channel.id), v)
                            }
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FxSliderCell(
                                label = "Envoi Delay",
                                valueText = "${(mixer.sendDelay * 100).toInt()}%",
                                value = mixer.sendDelay,
                                range = 0f..1f,
                                color = ElectricCyan,
                                onStart = onBeginSliderEdit,
                                onChange = { v ->
                                    onUpdate { it.copy(sendDelay = v) }
                                    onRecordAutoParam(AutomationEvaluator.channelSendDelayParam(channel.id), v)
                                },
                                modifier = Modifier.weight(1f)
                            )
                            FxSliderCell(
                                label = "Envoi Reverb",
                                valueText = "${(mixer.sendReverb * 100).toInt()}%",
                                value = mixer.sendReverb,
                                range = 0f..1f,
                                color = CyberAmber,
                                onStart = onBeginSliderEdit,
                                onChange = { v ->
                                    onUpdate { it.copy(sendReverb = v) }
                                    onRecordAutoParam(AutomationEvaluator.channelSendReverbParam(channel.id), v)
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                // Compressor + Sidechain
                SectionBox(title = "Compresseur & Sidechain", accent = NeonMint) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Switch(
                            checked = mixer.compEnabled,
                            onCheckedChange = { onUpdate { m -> m.copy(compEnabled = it) } },
                            colors = SwitchDefaults.colors(checkedTrackColor = NeonMint.copy(alpha = 0.5f), checkedThumbColor = NeonMint)
                        )
                        Text("Actif", style = MaterialTheme.typography.labelMedium.copy(color = TextPrimary))
                        Spacer(Modifier.width(8.dp))
                        Text("Source SC :", style = MaterialTheme.typography.labelSmall.copy(color = TextSecondary))
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            val scOptions = listOf<Pair<String?, String>>(null to "Aucune") +
                                allChannels.filter { it.id != channel.id }.map { it.id to it.drumType.shortLabel }
                            scOptions.forEach { (srcId, label) ->
                                val selected = mixer.sidechainSourceId == srcId
                                Box(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .height(34.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(if (selected) NeonMint.copy(alpha = 0.22f) else RackSurfaceElevated)
                                        .border(1.dp, if (selected) NeonMint else RackBorderSubtle, RoundedCornerShape(6.dp))
                                        .clickable {
                                            onUpdate {
                                                it.copy(
                                                    sidechainSourceId = srcId,
                                                    sidechainAmount = if (srcId != null && it.sidechainAmount < 0.05f) 0.55f else if (srcId == null) 0f else it.sidechainAmount
                                                )
                                            }
                                        }
                                        .padding(horizontal = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(label, style = MaterialTheme.typography.labelSmall.copy(color = if (selected) NeonMint else TextSecondary, fontWeight = FontWeight.Bold))
                                }
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FxSliderCell(
                            label = "Seuil",
                            valueText = "${mixer.compThresholdDb.roundToInt()} dB",
                            value = mixer.compThresholdDb,
                            range = -48f..0f,
                            color = NeonMint,
                            onStart = onBeginSliderEdit,
                            onChange = { v -> onUpdate { it.copy(compThresholdDb = v, compEnabled = true) } },
                            modifier = Modifier.weight(1f)
                        )
                        FxSliderCell(
                            label = "Ratio",
                            valueText = "${"%.1f".format(mixer.compRatio)}:1",
                            value = mixer.compRatio,
                            range = 1f..16f,
                            color = NeonMint,
                            onStart = onBeginSliderEdit,
                            onChange = { v -> onUpdate { it.copy(compRatio = v, compEnabled = true) } },
                            modifier = Modifier.weight(1f)
                        )
                        FxSliderCell(
                            label = "Attaque",
                            valueText = "${mixer.compAttackMs.roundToInt()} ms",
                            value = mixer.compAttackMs,
                            range = 1f..120f,
                            color = NeonMint,
                            onStart = onBeginSliderEdit,
                            onChange = { v -> onUpdate { it.copy(compAttackMs = v) } },
                            modifier = Modifier.weight(1f)
                        )
                        FxSliderCell(
                            label = "Relâche",
                            valueText = "${mixer.compReleaseMs.roundToInt()} ms",
                            value = mixer.compReleaseMs,
                            range = 20f..600f,
                            color = NeonMint,
                            onStart = onBeginSliderEdit,
                            onChange = { v -> onUpdate { it.copy(compReleaseMs = v) } },
                            modifier = Modifier.weight(1f)
                        )
                        FxSliderCell(
                            label = "Sidechain",
                            valueText = "${(mixer.sidechainAmount * 100).toInt()}%",
                            value = mixer.sidechainAmount,
                            range = 0f..1f,
                            color = CyberAmber,
                            onStart = onBeginSliderEdit,
                            onChange = { v -> onUpdate { it.copy(sidechainAmount = v) } },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MasterFxDialog(
    masterFx: MasterFxData,
    bpm: Float,
    masterGrDb: Float,
    onDismiss: () -> Unit,
    onBeginSliderEdit: () -> Unit,
    onUpdate: ((MasterFxData) -> MasterFxData) -> Unit,
    onRecordAutoParam: (String, Float) -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .clip(RoundedCornerShape(16.dp))
                .border(1.5.dp, CyberAmber.copy(alpha = 0.7f), RoundedCornerShape(16.dp)),
            color = ConsoleSlate
        ) {
            Column(
                modifier = Modifier
                    .padding(14.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Bus d'envoi & Master FX · ${bpm.roundToInt()} BPM · GR ${"%.1f".format(masterGrDb)} dB",
                        style = MaterialTheme.typography.titleMedium.copy(
                            color = CyberAmber,
                            fontWeight = FontWeight.Bold
                        )
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, contentDescription = "Fermer", tint = TextPrimary)
                    }
                }

                // Delay bus
                SectionBox(title = "Bus Delay synchronisé au tempo", accent = ElectricCyan) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Switch(
                            checked = masterFx.delayEnabled,
                            onCheckedChange = { onUpdate { m -> m.copy(delayEnabled = it) } },
                            colors = SwitchDefaults.colors(checkedTrackColor = ElectricCyan.copy(alpha = 0.5f), checkedThumbColor = ElectricCyan)
                        )
                        MasterFxData.DELAY_DIVISIONS.forEach { div ->
                            val selected = masterFx.delayDivision == div
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .height(36.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (selected) ElectricCyan.copy(alpha = 0.24f) else RackSurfaceElevated)
                                    .border(1.dp, if (selected) ElectricCyan else RackBorderSubtle, RoundedCornerShape(6.dp))
                                    .clickable { onUpdate { it.copy(delayDivision = div, delayEnabled = true) } }
                                    .padding(horizontal = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(div, style = MaterialTheme.typography.labelSmall.copy(color = if (selected) ElectricCyan else TextSecondary, fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold))
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        FxSliderCell("Feedback", "${(masterFx.delayFeedback * 100).toInt()}%", masterFx.delayFeedback, 0f..0.88f, ElectricCyan, onBeginSliderEdit,
                            { v -> onUpdate { it.copy(delayFeedback = v) } }, Modifier.weight(1f))
                        FxSliderCell("Tonalité LP", "${(masterFx.delayToneHz / 1000f).let { "%.1f".format(it) }} kHz", masterFx.delayToneHz, 400f..14000f, ElectricCyan, onBeginSliderEdit,
                            { v -> onUpdate { it.copy(delayToneHz = v) } }, Modifier.weight(1f))
                        FxSliderCell("Mix Retour", "${(masterFx.delayMix * 100).toInt()}%", masterFx.delayMix, 0f..1f, ElectricCyan, onBeginSliderEdit,
                            { v ->
                                onUpdate { it.copy(delayMix = v) }
                                onRecordAutoParam(AutomationEvaluator.TARGET_MASTER_DELAY_MIX, v)
                            }, Modifier.weight(1f))
                    }
                }

                // Reverb bus
                SectionBox(title = "Bus Reverb stéréo", accent = CyberAmber) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Switch(
                            checked = masterFx.reverbEnabled,
                            onCheckedChange = { onUpdate { m -> m.copy(reverbEnabled = it) } },
                            colors = SwitchDefaults.colors(checkedTrackColor = CyberAmber.copy(alpha = 0.5f), checkedThumbColor = CyberAmber)
                        )
                        FxSliderCell("Taille salle", "${(masterFx.reverbSize * 100).toInt()}%", masterFx.reverbSize, 0.05f..0.96f, CyberAmber, onBeginSliderEdit,
                            { v -> onUpdate { it.copy(reverbSize = v) } }, Modifier.weight(1f))
                        FxSliderCell("Amortissement", "${(masterFx.reverbDamping * 100).toInt()}%", masterFx.reverbDamping, 0.05f..0.95f, CyberAmber, onBeginSliderEdit,
                            { v -> onUpdate { it.copy(reverbDamping = v) } }, Modifier.weight(1f))
                        FxSliderCell("Mix Retour", "${(masterFx.reverbMix * 100).toInt()}%", masterFx.reverbMix, 0f..1f, CyberAmber, onBeginSliderEdit,
                            { v ->
                                onUpdate { it.copy(reverbMix = v) }
                                onRecordAutoParam(AutomationEvaluator.TARGET_MASTER_REVERB_MIX, v)
                            }, Modifier.weight(1f))
                    }
                }

                // Master Filter / Saturation / Comp
                SectionBox(title = "Traitement Master (avant limiteur)", accent = NeonMint) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Switch(
                            checked = masterFx.filterEnabled,
                            onCheckedChange = { onUpdate { m -> m.copy(filterEnabled = it) } },
                            colors = SwitchDefaults.colors(checkedTrackColor = ElectricCyan.copy(alpha = 0.5f), checkedThumbColor = ElectricCyan)
                        )
                        val normCut = MixerMath.cutoffHzToNormalized(masterFx.filterCutoffHz)
                        FxSliderCell(
                            label = "Filtre Master LP",
                            valueText = if (masterFx.filterCutoffHz >= 1000) "${"%.1f".format(masterFx.filterCutoffHz / 1000f)} kHz" else "${masterFx.filterCutoffHz.toInt()} Hz",
                            value = normCut,
                            range = 0f..1f,
                            color = ElectricCyan,
                            onStart = onBeginSliderEdit,
                            onChange = { n ->
                                val hz = MixerMath.normalizedToCutoffHz(n)
                                onUpdate { it.copy(filterCutoffHz = hz, filterEnabled = true) }
                                onRecordAutoParam(AutomationEvaluator.TARGET_MASTER_CUTOFF, n)
                            },
                            modifier = Modifier.weight(1f)
                        )
                        FxSliderCell(
                            label = "Saturation Bus",
                            valueText = "${(masterFx.saturation * 100).toInt()}%",
                            value = masterFx.saturation,
                            range = 0f..1f,
                            color = NeonCoral,
                            onStart = onBeginSliderEdit,
                            onChange = { v ->
                                onUpdate { it.copy(saturation = v) }
                                onRecordAutoParam(AutomationEvaluator.TARGET_MASTER_SATURATION, v)
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    HorizontalDivider(color = RackBorderSubtle)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Switch(
                            checked = masterFx.compEnabled,
                            onCheckedChange = { onUpdate { m -> m.copy(compEnabled = it) } },
                            colors = SwitchDefaults.colors(checkedTrackColor = NeonMint.copy(alpha = 0.5f), checkedThumbColor = NeonMint)
                        )
                        FxSliderCell("Seuil Bus", "${masterFx.compThresholdDb.roundToInt()} dB", masterFx.compThresholdDb, -48f..0f, NeonMint, onBeginSliderEdit,
                            { v -> onUpdate { it.copy(compThresholdDb = v, compEnabled = true) } }, Modifier.weight(1f))
                        FxSliderCell("Ratio Bus", "${"%.1f".format(masterFx.compRatio)}:1", masterFx.compRatio, 1f..16f, NeonMint, onBeginSliderEdit,
                            { v -> onUpdate { it.copy(compRatio = v, compEnabled = true) } }, Modifier.weight(1f))
                        FxSliderCell("Relâche", "${masterFx.compReleaseMs.roundToInt()} ms", masterFx.compReleaseMs, 20f..600f, NeonMint, onBeginSliderEdit,
                            { v -> onUpdate { it.copy(compReleaseMs = v) } }, Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionBox(
    title: String,
    accent: Color,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(RackSurface)
            .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = title.uppercase(),
            style = MaterialTheme.typography.labelSmall.copy(
                color = accent,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp
            )
        )
        content()
    }
}

@Composable
private fun FxSliderCell(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    color: Color,
    onStart: () -> Unit,
    onChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    var dragging by remember { mutableStateOf(false) }
    Column(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(color = TextSecondary, fontSize = 10.sp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelSmall.copy(
                    color = TextPrimary,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 10.sp
                )
            )
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = {
                if (!dragging) {
                    dragging = true
                    onStart()
                }
                onChange(it)
            },
            onValueChangeFinished = { dragging = false },
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = color,
                activeTrackColor = color,
                inactiveTrackColor = RackBorder
            ),
            modifier = Modifier.height(28.dp)
        )
    }
}
