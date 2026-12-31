package com.example.pulseforge.ui.mixer

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.pulseforge.audio.AudioTelemetrySnapshot
import com.example.pulseforge.model.ChannelData
import com.example.pulseforge.model.MasterFxData
import com.example.pulseforge.model.MixerChannelData
import com.example.pulseforge.synth.MixerMath
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalStudioPalette
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
internal fun MixerChannelStrip(
    channel: ChannelData,
    mixer: MixerChannelData,
    peak: Float,
    rms: Float,
    gainReductionDb: Float,
    mutedEffective: Boolean,
    soloDimmed: Boolean,
    onAudition: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleSolo: () -> Unit,
    onBeginSliderEdit: () -> Unit,
    onGainDbChange: (Float) -> Unit,
    onPanChange: (Float) -> Unit,
    onOpenFx: () -> Unit
) {
    val palette = LocalStudioPalette.current
    val accent = Color(channel.colorHex)
    val fxActive = mixer.filterEnabled || mixer.compEnabled || mixer.saturation > 0.02f ||
        abs(mixer.eqLowDb) > 0.2f || abs(mixer.eqMidDb) > 0.2f || abs(mixer.eqHighDb) > 0.2f ||
        mixer.sidechainAmount > 0.02f || mixer.sendDelay > 0.02f || mixer.sendReverb > 0.02f

    var panDragging by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .width(118.dp)
            .fillMaxHeight()
            .graphicsLayer { alpha = if (soloDimmed) 0.56f else 1f }
            .clip(RoundedCornerShape(10.dp))
            .background(palette.surface)
            .border(
                1.dp,
                if (channel.solo) palette.primary else if (fxActive) accent.copy(alpha = 0.55f) else palette.border,
                RoundedCornerShape(10.dp)
            )
            .padding(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .minimumInteractiveComponentSize()
                .height(48.dp)
                .clip(RoundedCornerShape(7.dp))
                .background(accent.copy(alpha = if (mutedEffective) 0.08f else 0.18f))
                .border(1.dp, accent.copy(alpha = if (mutedEffective) 0.25f else 0.65f), RoundedCornerShape(7.dp))
                .clickable(onClick = onAudition)
                .padding(horizontal = 6.dp)
                .semantics { contentDescription = "Écouter le canal ${channel.name}" }
                .testTag("mixer_strip_${channel.id}"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.Start) {
                Text(
                    text = channel.drumType.shortLabel,
                    style = MaterialTheme.typography.labelLarge.copy(
                        color = if (mutedEffective) palette.textMuted else accent,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold
                    )
                )
                Text(
                    text = channel.name,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = palette.textSecondary,
                        fontSize = 9.sp
                    )
                )
            }
            Icon(
                imageVector = Icons.Filled.PlayArrow,
                contentDescription = "Audition ${channel.name}",
                tint = if (mutedEffective) palette.textMuted else accent,
                modifier = Modifier
                    .size(16.dp)
                    .testTag("mixer_audition_${channel.id}")
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .minimumInteractiveComponentSize()
                .height(48.dp)
                .padding(vertical = 6.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(if (fxActive) palette.secondary.copy(alpha = 0.16f) else palette.surfaceElevated)
                .border(
                    0.8.dp,
                    if (fxActive) palette.secondary.copy(alpha = 0.7f) else palette.borderSubtle,
                    RoundedCornerShape(6.dp)
                )
                .clickable(onClick = onOpenFx)
                .padding(horizontal = 6.dp)
                .semantics { contentDescription = "Effets ${channel.name}" }
                .testTag("mixer_fx_${channel.id}"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "FX",
                style = MaterialTheme.typography.labelSmall.copy(
                    color = if (fxActive) palette.secondary else palette.textSecondary,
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
                    color = if (fxActive) palette.primary else palette.textMuted,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 9.sp
                )
            )
        }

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

        Text(
            text = MixerMath.formatDb(mixer.gainDb),
            style = MaterialTheme.typography.labelSmall.copy(
                color = if (mixer.gainDb > 0.1f) palette.primary else palette.textPrimary,
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 10.sp
            ),
            textAlign = TextAlign.Center
        )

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
                    color = palette.textMuted,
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
                    thumbColor = palette.secondary,
                    activeTrackColor = palette.secondary.copy(alpha = 0.7f),
                    inactiveTrackColor = palette.border
                ),
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
            )
        }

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
                    .background(if (channel.muted) palette.danger.copy(alpha = 0.28f) else palette.surfaceElevated)
                    .border(
                        1.dp,
                        if (channel.muted) palette.danger else palette.borderSubtle,
                        RoundedCornerShape(6.dp)
                    )
                    .clickable(onClick = onToggleMute)
                    .testTag("mixer_mute_${channel.id}"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "M",
                    style = MaterialTheme.typography.labelMedium.copy(
                        color = if (channel.muted) palette.danger else palette.textSecondary,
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
                    .background(if (channel.solo) palette.primary.copy(alpha = 0.28f) else palette.surfaceElevated)
                    .border(
                        1.dp,
                        if (channel.solo) palette.primary else palette.borderSubtle,
                        RoundedCornerShape(6.dp)
                    )
                    .clickable(onClick = onToggleSolo)
                    .testTag("mixer_solo_${channel.id}"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "S",
                    style = MaterialTheme.typography.labelMedium.copy(
                        color = if (channel.solo) palette.primary else palette.textSecondary,
                        fontWeight = FontWeight.Bold
                    )
                )
            }
        }
    }
}

@Composable
internal fun MasterAndBusStrip(
    masterVolume: Float,
    masterFx: MasterFxData,
    telemetry: AudioTelemetrySnapshot,
    onBeginSliderEdit: () -> Unit,
    onMasterVolumeChange: (Float) -> Unit,
    onOpenMasterFx: () -> Unit
) {
    val palette = LocalStudioPalette.current
    val masterDb = MixerMath.linearToDb(masterVolume.coerceAtLeast(0.0001f))
    Column(
        modifier = Modifier
            .width(126.dp)
            .fillMaxHeight()
            .clip(RoundedCornerShape(10.dp))
            .background(
                Brush.verticalGradient(
                    listOf(palette.surfaceElevated, palette.console)
                )
            )
            .border(1.5.dp, palette.primary.copy(alpha = 0.65f), RoundedCornerShape(10.dp))
            .padding(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .minimumInteractiveComponentSize()
                .height(48.dp)
                .padding(vertical = 6.dp)
                .clip(RoundedCornerShape(7.dp))
                .background(palette.primary.copy(alpha = 0.2f))
                .border(1.dp, palette.primary, RoundedCornerShape(7.dp))
                .clickable(onClick = onOpenMasterFx)
                .semantics { contentDescription = "Ouvrir les effets Master" },
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "MASTER",
                style = MaterialTheme.typography.labelLarge.copy(
                    color = palette.primary,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold
                )
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .height(48.dp)
                    .padding(vertical = 8.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(if (masterFx.delayEnabled) palette.secondary.copy(alpha = 0.16f) else palette.background)
                    .border(0.6.dp, if (masterFx.delayEnabled) palette.secondary else palette.borderSubtle, RoundedCornerShape(4.dp))
                    .clickable(onClick = onOpenMasterFx),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "D ${masterFx.delayDivision}",
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = if (masterFx.delayEnabled) palette.secondary else palette.textMuted,
                        fontSize = 8.sp,
                        fontFamily = JetBrainsMonoFontFamily
                    )
                )
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .height(48.dp)
                    .padding(vertical = 8.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(if (masterFx.reverbEnabled) palette.primary.copy(alpha = 0.16f) else palette.background)
                    .border(0.6.dp, if (masterFx.reverbEnabled) palette.primary else palette.borderSubtle, RoundedCornerShape(4.dp))
                    .clickable(onClick = onOpenMasterFx),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "RVB ${(masterFx.reverbMix * 100).toInt()}%",
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = if (masterFx.reverbEnabled) palette.primary else palette.textMuted,
                        fontSize = 8.sp,
                        fontFamily = JetBrainsMonoFontFamily
                    )
                )
            }
        }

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
                accentColor = palette.secondary,
                gainReductionDb = telemetry.masterGrDb,
                modifier = Modifier
                    .width(14.dp)
                    .fillMaxHeight()
                    .padding(vertical = 4.dp)
            )
            VerticalVuMeter(
                peak = telemetry.peakRight,
                rms = telemetry.rmsRight,
                accentColor = palette.secondary,
                gainReductionDb = 0f,
                modifier = Modifier
                    .width(14.dp)
                    .fillMaxHeight()
                    .padding(vertical = 4.dp)
            )
            VerticalDbFader(
                gainDb = MixerMath.normalizedToDb((masterVolume / 1.25f).coerceIn(0f, 1f)),
                accentColor = palette.primary,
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
                color = palette.primary,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold
            )
        )
        Text(
            text = "Limiteur actif · GR ${"%.1f".format(telemetry.masterGrDb)}",
            style = MaterialTheme.typography.labelSmall.copy(
                color = palette.textMuted,
                fontSize = 8.sp,
                fontFamily = JetBrainsMonoFontFamily
            ),
            maxLines = 1
        )
    }
}
