package com.example.pulseforge.ui.ai

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.pulseforge.providers.AiRoutingMode
import com.example.pulseforge.providers.LocalServerProbeResult
import com.example.pulseforge.providers.LocalServerStatus
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalStudioPalette

/**
 * Mode B — On-device / Local LLM Server detector card & Routing Mode selector.
 */
@Composable
fun LocalModelBridgeCard(
    routingMode: AiRoutingMode,
    autoSwitchMode: Boolean,
    localPortInput: String,
    localProbes: List<LocalServerProbeResult>,
    localScanBusy: Boolean,
    onSelectRoutingMode: (AiRoutingMode) -> Unit,
    onToggleAutoSwitch: (Boolean) -> Unit,
    onUpdateLocalPort: (String) -> Unit,
    onScanLocal: () -> Unit,
    onActivateProbe: (LocalServerProbeResult) -> Unit,
    localHostInput: String = "127.0.0.1",
    onUpdateLocalHost: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val palette = LocalStudioPalette.current
    val runningProbes = localProbes.filter { it.status == LocalServerStatus.RUNNING }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(palette.surface)
            .border(1.dp, palette.secondary.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Filled.Memory, contentDescription = null, tint = palette.secondary, modifier = Modifier.size(18.dp))
                Column {
                    Text(
                        text = "Mode B · Local / LAN & Bascule intelligente",
                        style = MaterialTheme.typography.titleSmall.copy(
                            color = palette.textPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    )
                    Text(
                        text = routingMode.shortDesc,
                        style = MaterialTheme.typography.labelSmall.copy(color = palette.textSecondary, fontSize = 10.sp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Bascule auto", style = MaterialTheme.typography.labelSmall.copy(color = palette.textSecondary, fontSize = 10.sp))
                Switch(
                    checked = autoSwitchMode,
                    onCheckedChange = onToggleAutoSwitch,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = palette.background,
                        checkedTrackColor = palette.secondary
                    )
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            AiRoutingMode.entries.forEach { mode ->
                val sel = routingMode == mode
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .height(48.dp)
                        .padding(vertical = 6.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (sel) palette.secondary else palette.console)
                        .border(1.dp, if (sel) palette.secondary else palette.border, RoundedCornerShape(8.dp))
                        .clickable { onSelectRoutingMode(mode) }
                        .padding(horizontal = 10.dp)
                        .testTag("ai_routing_${mode.id}"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = mode.label,
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = if (sel) palette.background else palette.textPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Hôte :",
                style = MaterialTheme.typography.labelSmall.copy(color = palette.textSecondary, fontWeight = FontWeight.Bold)
            )
            listOf(
                "127.0.0.1" to "Téléphone (127.0.0.1)",
                "10.0.2.2" to "PC Émulateur (10.0.2.2)"
            ).forEach { (hostVal, hostLabel) ->
                val selected = localHostInput.trim().ifEmpty { "127.0.0.1" } == hostVal
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .height(48.dp)
                        .padding(vertical = 7.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(if (selected) palette.primary.copy(alpha = 0.2f) else palette.console)
                        .border(1.dp, if (selected) palette.primary else palette.borderSubtle, RoundedCornerShape(7.dp))
                        .clickable { onUpdateLocalHost(hostVal) }
                        .padding(horizontal = 9.dp)
                        .testTag("local_host_chip_${hostVal.replace('.', '_')}"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = hostLabel,
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = if (selected) palette.primary else palette.textSecondary,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.sp
                        )
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = localHostInput,
                onValueChange = onUpdateLocalHost,
                label = { Text("Hôte LAN") },
                placeholder = { Text("192.168.1.x") },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = palette.primary,
                    unfocusedBorderColor = palette.border,
                    focusedTextColor = palette.textPrimary,
                    unfocusedTextColor = palette.textPrimary
                ),
                modifier = Modifier
                    .weight(1.3f)
                    .testTag("local_llm_host_input")
            )
            OutlinedTextField(
                value = localPortInput,
                onValueChange = onUpdateLocalPort,
                label = { Text("Port") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = palette.secondary,
                    unfocusedBorderColor = palette.border,
                    focusedTextColor = palette.textPrimary,
                    unfocusedTextColor = palette.textPrimary
                ),
                modifier = Modifier
                    .weight(0.75f)
                    .testTag("local_llm_port_input")
            )
            Button(
                onClick = onScanLocal,
                enabled = !localScanBusy,
                colors = ButtonDefaults.buttonColors(
                    containerColor = palette.secondary,
                    contentColor = palette.background
                ),
                modifier = Modifier
                    .height(52.dp)
                    .testTag("scan_local_llm_button")
            ) {
                if (localScanBusy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = palette.background
                    )
                } else {
                    Icon(Icons.Filled.Search, contentDescription = "Scanner hôte LAN", modifier = Modifier.size(17.dp))
                }
                Spacer(Modifier.width(5.dp))
                Text(if (localScanBusy) "Scan…" else "Détecter", fontWeight = FontWeight.Bold)
            }
        }

        if (localProbes.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val sorted = runningProbes + localProbes.filter { it.status != LocalServerStatus.RUNNING }
                sorted.forEach { probe ->
                    val active = probe.status == LocalServerStatus.RUNNING
                    val dotColor = if (active) palette.positive else palette.textMuted
                    val hostTag = if (probe.host == "127.0.0.1") "" else probe.host
                    Row(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .height(48.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (active) palette.positive.copy(alpha = 0.14f) else palette.console)
                            .border(
                                1.dp,
                                if (active) palette.positive else palette.borderSubtle,
                                RoundedCornerShape(8.dp)
                            )
                            .clickable(enabled = active) { onActivateProbe(probe) }
                            .padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(Modifier.size(8.dp).clip(CircleShape).background(dotColor))
                        Column {
                            Text(
                                text = "$hostTag:${probe.port} · ${probe.status.label}",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = if (active) palette.positive else palette.textMuted,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                            if (active) {
                                val modelTxt = probe.models.firstOrNull() ?: "Compatible OpenAI"
                                Text(
                                    text = "$modelTxt (${probe.latencyMs}ms) · Toucher pour activer",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = palette.textSecondary,
                                        fontSize = 9.sp
                                    ),
                                    maxLines = 1
                                )
                            }
                        }
                        if (active) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = "Activer", tint = palette.positive, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }
    }
}
