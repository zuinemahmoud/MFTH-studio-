package com.example.pulseforge.ui.live

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SlowMotionVideo
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalStudioPalette

@Composable
internal fun LiveFxPane(
    xyEnabled: Boolean,
    xyLatch: Boolean,
    xyX: Float,
    xyY: Float,
    xyMode: Int,
    stutterOn: Boolean,
    stutterDiv: Float,
    tapeStopOn: Boolean,
    onSelectXyMode: (Int) -> Unit,
    onToggleXyLatch: () -> Unit,
    onResetXy: () -> Unit,
    onUpdateXy: (enabled: Boolean, x: Float, y: Float) -> Unit,
    onSelectStutterDiv: (Float) -> Unit,
    onToggleStutter: () -> Unit,
    onToggleTapeStop: () -> Unit,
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
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Text(
                text = "PAD XY",
                style = MaterialTheme.typography.labelSmall.copy(color = palette.primary, fontWeight = FontWeight.Bold),
                modifier = Modifier.semantics { heading() }
            )
            listOf("LP", "HP", "BP").forEachIndexed { idx, label ->
                val sel = xyMode == idx
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .height(48.dp)
                        .padding(vertical = 9.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(if (sel) palette.primary.copy(alpha = 0.22f) else palette.surface)
                        .border(1.dp, if (sel) palette.primary else palette.borderSubtle, RoundedCornerShape(5.dp))
                        .clickable { onSelectXyMode(idx) }
                        .padding(horizontal = 8.dp)
                        .testTag("live_xy_mode_$label"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        label,
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = if (sel) palette.primary else palette.textSecondary,
                            fontWeight = FontWeight.Bold
                        )
                    )
                }
            }
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .height(48.dp)
                    .padding(vertical = 9.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(if (xyLatch) palette.secondary.copy(alpha = 0.22f) else palette.surface)
                    .border(1.dp, if (xyLatch) palette.secondary else palette.borderSubtle, RoundedCornerShape(5.dp))
                    .clickable(onClick = onToggleXyLatch)
                    .semantics {
                        contentDescription = "Maintien du filtre XY"
                        stateDescription = if (xyLatch) "Activé" else "Désactivé"
                    }
                    .padding(horizontal = 7.dp)
                    .testTag("live_xy_latch_button"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (xyLatch) Icons.Filled.Lock else Icons.Filled.LockOpen,
                    contentDescription = null,
                    tint = if (xyLatch) palette.secondary else palette.textSecondary,
                    modifier = Modifier.size(15.dp)
                )
            }
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .height(48.dp)
                    .padding(vertical = 9.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(palette.surface)
                    .border(1.dp, palette.borderSubtle, RoundedCornerShape(5.dp))
                    .clickable(onClick = onResetXy)
                    .semantics { contentDescription = "Réinitialiser le pad XY" }
                    .padding(horizontal = 7.dp)
                    .testTag("live_xy_reset_button"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Filled.Refresh,
                    contentDescription = null,
                    tint = palette.textSecondary,
                    modifier = Modifier.size(15.dp)
                )
            }
        }

        val borderSubtleColor = palette.borderSubtle
        val primaryColor = palette.primary
        val secondaryColor = palette.secondary
        val mutedColor = palette.textMuted
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(palette.background)
                .border(1.5.dp, if (xyEnabled) palette.primary else palette.border, RoundedCornerShape(10.dp))
                .pointerInput(xyMode, xyLatch) {
                    detectTapGestures { pos ->
                        val x = (pos.x / size.width).coerceIn(0f, 1f)
                        val y = (1f - pos.y / size.height).coerceIn(0f, 0.88f)
                        onUpdateXy(!xyEnabled, x, y)
                    }
                }
                .pointerInput(xyMode, xyLatch) {
                    detectDragGestures(
                        onDragStart = { start ->
                            val x = (start.x / size.width).coerceIn(0f, 1f)
                            val y = (1f - start.y / size.height).coerceIn(0f, 0.88f)
                            onUpdateXy(true, x, y)
                        },
                        onDrag = { change, _ ->
                            change.consume()
                            val x = (change.position.x / size.width).coerceIn(0f, 1f)
                            val y = (1f - change.position.y / size.height).coerceIn(0f, 0.88f)
                            onUpdateXy(true, x, y)
                        },
                        onDragEnd = { if (!xyLatch) onUpdateXy(false, xyX, xyY) },
                        onDragCancel = { if (!xyLatch) onUpdateXy(false, xyX, xyY) }
                    )
                }
                .semantics {
                    contentDescription = "Pad XY de filtre audio"
                    stateDescription = if (xyEnabled) {
                        "Actif, fréquence ${(xyX * 100).toInt()}%, résonance ${(xyY * 100).toInt()}%"
                    } else {
                        "Inactif"
                    }
                }
                .testTag("live_xy_pad")
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                for (i in 1..3) {
                    drawLine(borderSubtleColor, Offset(w * i / 4f, 0f), Offset(w * i / 4f, h), 1f)
                    drawLine(borderSubtleColor, Offset(0f, h * i / 4f), Offset(w, h * i / 4f), 1f)
                }
                val cx = xyX * w
                val cy = (1f - (xyY / 0.88f).coerceIn(0f, 1f)) * h
                drawLine(primaryColor.copy(alpha = if (xyEnabled) 0.7f else 0.25f), Offset(cx, 0f), Offset(cx, h), 1.5f)
                drawLine(secondaryColor.copy(alpha = if (xyEnabled) 0.7f else 0.25f), Offset(0f, cy), Offset(w, cy), 1.5f)
                drawCircle(
                    color = if (xyEnabled) primaryColor else mutedColor,
                    radius = if (xyEnabled) 14f else 9f,
                    center = Offset(cx, cy)
                )
            }
            Text(
                text = if (xyEnabled) {
                    "${if (xyLatch) "VERROU" else "ACTIF"} · Fréq ${(xyX * 100).toInt()}% / Rés ${(xyY * 100).toInt()}%"
                } else {
                    "Glissez pour balayer le filtre"
                },
                style = MaterialTheme.typography.labelSmall.copy(
                    color = if (xyEnabled) palette.primary else palette.textMuted,
                    fontSize = 10.sp,
                    fontWeight = if (xyEnabled) FontWeight.Bold else FontWeight.Normal
                ),
                modifier = Modifier.align(Alignment.BottomCenter).padding(6.dp)
            )
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            listOf("1/4" to 1.0f, "1/8" to 0.5f, "1/16" to 0.25f, "1/32" to 0.125f).forEach { (label, div) ->
                val sel = stutterDiv == div
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .height(48.dp)
                        .padding(vertical = 7.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (sel) palette.secondary.copy(alpha = 0.2f) else palette.surface)
                        .border(1.dp, if (sel) palette.secondary else palette.borderSubtle, RoundedCornerShape(6.dp))
                        .clickable { onSelectStutterDiv(div) }
                        .testTag("live_stutter_div_$label"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        label,
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = if (sel) palette.secondary else palette.textSecondary,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold
                        )
                    )
                }
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .height(50.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(if (stutterOn) palette.secondary else palette.surfaceElevated)
                    .border(1.5.dp, palette.secondary, RoundedCornerShape(9.dp))
                    .clickable(onClick = onToggleStutter)
                    .semantics { stateDescription = if (stutterOn) "Actif" else "Inactif" }
                    .testTag("live_stutter_button"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    Icons.Filled.Bolt,
                    contentDescription = "Stutter",
                    tint = if (stutterOn) palette.background else palette.secondary,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    "STUTTER",
                    style = MaterialTheme.typography.labelMedium.copy(
                        color = if (stutterOn) palette.background else palette.secondary,
                        fontWeight = FontWeight.Bold
                    )
                )
            }

            Row(
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .height(50.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(if (tapeStopOn) palette.danger else palette.surfaceElevated)
                    .border(1.5.dp, palette.danger, RoundedCornerShape(9.dp))
                    .clickable(onClick = onToggleTapeStop)
                    .semantics { stateDescription = if (tapeStopOn) "Actif" else "Inactif" }
                    .testTag("live_tapestop_button"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    Icons.Filled.SlowMotionVideo,
                    contentDescription = "Tape-Stop",
                    tint = if (tapeStopOn) palette.background else palette.danger,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    "TAPE-STOP",
                    style = MaterialTheme.typography.labelMedium.copy(
                        color = if (tapeStopOn) palette.background else palette.danger,
                        fontWeight = FontWeight.Bold
                    )
                )
            }
        }
    }
}
