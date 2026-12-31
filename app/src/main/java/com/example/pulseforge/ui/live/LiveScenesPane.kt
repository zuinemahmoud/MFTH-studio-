package com.example.pulseforge.ui.live

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BluetoothAudio
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Piano
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.pulseforge.audio.AudioTelemetrySnapshot
import com.example.pulseforge.model.ChannelData
import com.example.pulseforge.model.PulseForgeProject
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalStudioPalette
import java.util.Locale

internal data class LiveScene(val id: String, val label: String, val activeChannels: Set<String>)

@Composable
internal fun LiveScenesPane(
    project: PulseForgeProject,
    telemetry: AudioTelemetrySnapshot,
    midiConnectedName: String?,
    scenes: List<LiveScene>,
    activeSceneId: String,
    pendingSceneId: String?,
    quantizeLabel: String,
    beatPhase: Float,
    onSelectQuantize: (String) -> Unit,
    onRequestScene: (LiveScene) -> Unit,
    onToggleMute: (String) -> Unit,
    onAuditionChannel: (ChannelData) -> Unit,
    onTriggerAiVariation: () -> Unit,
    onOpenMidiDialog: () -> Unit,
    onEnableStableBuffer: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalStudioPalette.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(palette.console)
            .border(1.dp, palette.border, RoundedCornerShape(10.dp))
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "MODE LIVE",
                style = MaterialTheme.typography.labelLarge.copy(
                    color = palette.secondary,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                ),
                modifier = Modifier.semantics { heading() }
            )
            listOf("1 mes", "1/2", "1/4").forEach { q ->
                val sel = quantizeLabel == q
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .height(48.dp)
                        .padding(vertical = 8.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (sel) palette.primary.copy(alpha = 0.2f) else palette.surface)
                        .border(1.dp, if (sel) palette.primary else palette.borderSubtle, RoundedCornerShape(6.dp))
                        .clickable { onSelectQuantize(q) }
                        .semantics {
                            stateDescription = if (sel) "Quantification active" else "Inactif"
                            contentDescription = "Quantifier transitions de scène à $q"
                        }
                        .padding(horizontal = 9.dp)
                        .testTag("live_quantize_$q"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = q,
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = if (sel) palette.primary else palette.textSecondary,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.sp
                        )
                    )
                }
            }
            Row(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .height(48.dp)
                    .padding(vertical = 6.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(if (midiConnectedName != null) palette.positive.copy(alpha = 0.18f) else palette.surface)
                    .border(1.dp, if (midiConnectedName != null) palette.positive else palette.border, RoundedCornerShape(7.dp))
                    .clickable(onClick = onOpenMidiDialog)
                    .padding(horizontal = 9.dp)
                    .testTag("live_midi_button"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    Icons.Filled.Piano,
                    contentDescription = "Ouvrir contrôleur MIDI et MIDI Learn",
                    tint = if (midiConnectedName != null) palette.positive else palette.textSecondary,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = midiConnectedName ?: "MIDI",
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = if (midiConnectedName != null) palette.positive else palette.textSecondary,
                        fontWeight = FontWeight.Bold
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .height(48.dp)
                    .padding(vertical = 6.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(palette.primary.copy(alpha = 0.16f))
                    .border(1.dp, palette.primary, RoundedCornerShape(7.dp))
                    .clickable(onClick = onTriggerAiVariation)
                    .padding(horizontal = 9.dp)
                    .testTag("live_ai_variation_button"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    Icons.Filled.AutoAwesome,
                    contentDescription = "Lancer variation IA en arrière-plan",
                    tint = palette.primary,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    "Variation IA",
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = palette.primary,
                        fontWeight = FontWeight.Bold
                    )
                )
            }
        }

        val needsGuardrail = telemetry.isBluetoothOutput && !telemetry.stableBufferMode || telemetry.underrunCount > 0
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(
                    when {
                        telemetry.underrunCount > 0 -> palette.danger.copy(alpha = 0.15f)
                        telemetry.isBluetoothOutput -> palette.secondary.copy(alpha = 0.14f)
                        else -> palette.surface
                    }
                )
                .border(
                    1.dp,
                    when {
                        telemetry.underrunCount > 0 -> palette.danger.copy(alpha = 0.65f)
                        telemetry.isBluetoothOutput -> palette.secondary.copy(alpha = 0.55f)
                        else -> palette.borderSubtle
                    },
                    RoundedCornerShape(8.dp)
                )
                .padding(horizontal = 10.dp, vertical = 5.dp)
                .testTag("live_audio_guardrail_bar"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = if (telemetry.isBluetoothOutput) Icons.Filled.BluetoothAudio else Icons.Filled.GraphicEq,
                contentDescription = if (telemetry.isBluetoothOutput) "Sortie audio Bluetooth" else "Sortie audio locale",
                tint = when {
                    telemetry.underrunCount > 0 -> palette.danger
                    telemetry.isBluetoothOutput -> palette.secondary
                    else -> palette.positive
                },
                modifier = Modifier.size(16.dp)
            )
            val latLabel = String.format(Locale.US, "%.1f ms", telemetry.estimatedLatencyMs)
            val bufLabel = if (telemetry.stableBufferMode) "Stable" else "Basse latence"
            Text(
                text = buildString {
                    append(if (telemetry.isBluetoothOutput) "BT · " else "Audio · ")
                    append("$latLabel · $bufLabel")
                    if (telemetry.underrunCount > 0) append(" · ${telemetry.underrunCount} coupure(s)")
                },
                style = MaterialTheme.typography.labelSmall.copy(
                    color = palette.textPrimary,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (needsGuardrail && !telemetry.stableBufferMode) {
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .height(48.dp)
                        .padding(vertical = 8.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(palette.secondary)
                        .clickable(onClick = onEnableStableBuffer)
                        .padding(horizontal = 9.dp)
                        .testTag("live_enable_stable_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Activer Stable",
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = palette.background,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.sp
                        )
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(palette.surfaceElevated)
        ) {
            if (telemetry.isPlaying) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawRect(
                        color = if (pendingSceneId != null) palette.secondary else palette.primary,
                        size = Size(size.width * beatPhase, size.height)
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .weight(1f, fill = false)
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            scenes.forEach { scene ->
                val isCurrent = activeSceneId == scene.id
                val isQueued = pendingSceneId == scene.id
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .width(114.dp)
                            .minimumInteractiveComponentSize()
                            .height(48.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(
                                when {
                                    isCurrent -> palette.secondary.copy(alpha = 0.24f)
                                    isQueued -> palette.primary.copy(alpha = 0.22f)
                                    else -> palette.surface
                                }
                            )
                            .border(
                                1.5.dp,
                                when {
                                    isCurrent -> palette.secondary
                                    isQueued -> palette.primary
                                    else -> palette.borderSubtle
                                },
                                RoundedCornerShape(8.dp)
                            )
                            .clickable { onRequestScene(scene) }
                            .semantics {
                                stateDescription = when {
                                    isCurrent -> "Scène active"
                                    isQueued -> "En attente sur $quantizeLabel"
                                    else -> "Inactive"
                                }
                            }
                            .padding(horizontal = 8.dp)
                            .testTag("live_scene_${scene.id}"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = scene.label,
                            style = MaterialTheme.typography.labelMedium.copy(
                                color = when {
                                    isCurrent -> palette.secondary
                                    isQueued -> palette.primary
                                    else -> palette.textPrimary
                                },
                                fontWeight = FontWeight.Bold,
                                fontFamily = JetBrainsMonoFontFamily
                            ),
                            maxLines = 1
                        )
                        if (isQueued) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(palette.primary)
                            )
                        }
                    }

                    project.channels.forEach { ch ->
                        val included = ch.id in scene.activeChannels
                        val livePlaying = included && !ch.muted && telemetry.isPlaying
                        val accent = Color(ch.colorHex)
                        Box(
                            modifier = Modifier
                                .width(56.dp)
                                .minimumInteractiveComponentSize()
                                .height(48.dp)
                                .clip(RoundedCornerShape(7.dp))
                                .background(
                                    when {
                                        isCurrent && livePlaying -> accent.copy(alpha = 0.34f)
                                        included -> accent.copy(alpha = 0.14f)
                                        else -> palette.background
                                    }
                                )
                                .border(
                                    1.dp,
                                    when {
                                        isCurrent && included -> accent
                                        included -> accent.copy(alpha = 0.45f)
                                        else -> palette.borderSubtle
                                    },
                                    RoundedCornerShape(7.dp)
                                )
                                .clickable {
                                    if (isCurrent) onToggleMute(ch.id) else onRequestScene(scene)
                                }
                                .semantics {
                                    contentDescription = "${ch.name} dans ${scene.label}"
                                    stateDescription = if (included && (!isCurrent || !ch.muted)) "Actif" else "Coupé"
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = ch.drumType.shortLabel,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = if (included && (!isCurrent || !ch.muted)) {
                                        if (palette.isLight) palette.textPrimary else accent
                                    } else {
                                        palette.textMuted
                                    },
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.sp
                                )
                            )
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            project.channels.take(6).forEach { ch ->
                val accent = Color(ch.colorHex)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .height(52.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(
                            Brush.verticalGradient(
                                listOf(accent.copy(alpha = 0.25f), palette.surfaceElevated)
                            )
                        )
                        .border(1.5.dp, accent.copy(alpha = 0.85f), RoundedCornerShape(9.dp))
                        .clickable { onAuditionChannel(ch) }
                        .semantics { contentDescription = "Pad live ${ch.name}" }
                        .testTag("live_pad_${ch.id}"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = ch.drumType.shortLabel,
                        style = MaterialTheme.typography.labelLarge.copy(
                            color = if (palette.isLight) palette.textPrimary else accent,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold
                        )
                    )
                }
            }
        }
    }
}
