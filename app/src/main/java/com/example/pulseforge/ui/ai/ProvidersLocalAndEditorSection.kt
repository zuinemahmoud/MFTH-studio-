package com.example.pulseforge.ui.ai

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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.pulseforge.providers.AiRoutingMode
import com.example.pulseforge.providers.AiSystemPromptPreset
import com.example.pulseforge.providers.AiSystemPromptPresets
import com.example.pulseforge.providers.LocalServerProbeResult
import com.example.pulseforge.providers.LocalServerStatus
import com.example.pulseforge.providers.ModelSelectionMode
import com.example.pulseforge.providers.ProviderConfig
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalStudioPalette
import java.util.Locale
import kotlin.math.roundToInt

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

        // Priority selector pills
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

        // Quick host preset chips (localhost, emulator, custom LAN hint)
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

        // Custom LAN host + port scanner row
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

/**
 * Responsive Mode A / Mode B Provider Editor Dialog with temperature & maxTokens controls.
 */
@Composable
fun ResponsiveProviderEditorDialog(
    initial: ProviderConfig,
    onDismiss: () -> Unit,
    onSave: (ProviderConfig, String?) -> Result<Unit>
) {
    val palette = LocalStudioPalette.current
    var name by remember { mutableStateOf(initial.name) }
    var baseUrl by remember { mutableStateOf(initial.baseUrl) }
    var apiKey by remember { mutableStateOf("") }
    var accountId by remember { mutableStateOf(initial.accountId) }
    var modelId by remember { mutableStateOf(initial.modelId) }
    var modelMode by remember { mutableStateOf(initial.modelMode) }
    var temperature by remember { mutableFloatStateOf(initial.temperature.coerceIn(0f, 1.5f)) }
    var maxTokens by remember { mutableIntStateOf(initial.maxTokens.coerceIn(256, 4096)) }
    var validationError by remember { mutableStateOf<String?>(null) }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = palette.primary,
        unfocusedBorderColor = palette.border,
        focusedTextColor = palette.textPrimary,
        unfocusedTextColor = palette.textPrimary,
        focusedLabelColor = palette.primary
    )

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
            val maxH = (maxHeight - 16.dp).coerceAtLeast(260.dp)
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = palette.console,
                modifier = Modifier
                    .fillMaxWidth(0.95f)
                    .widthIn(max = 640.dp)
                    .heightIn(max = maxH)
                    .border(1.5.dp, palette.primary.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
            ) {
                Column(
                    modifier = Modifier
                        .padding(16.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (initial.name.isBlank()) "Nouveau fournisseur IA" else "Configurer ${initial.name}",
                            style = MaterialTheme.typography.titleMedium.copy(
                                color = palette.textPrimary,
                                fontWeight = FontWeight.Bold
                            )
                        )
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Filled.Close, contentDescription = "Fermer", tint = palette.textSecondary)
                        }
                    }

                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Nom du profil") },
                        singleLine = true,
                        colors = fieldColors,
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = baseUrl,
                        onValueChange = {
                            baseUrl = it
                            validationError = null
                        },
                        label = { Text("URL API OpenAI compatible (HTTPS ou 127.0.0.1)") },
                        singleLine = true,
                        colors = fieldColors,
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (baseUrl.contains("{account_id}") || initial.discoveryType == "cloudflare") {
                        OutlinedTextField(
                            value = accountId,
                            onValueChange = { accountId = it },
                            label = { Text("account_id Cloudflare") },
                            singleLine = true,
                            colors = fieldColors,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    OutlinedTextField(
                        value = apiKey,
                        onValueChange = { apiKey = it },
                        label = {
                            Text(
                                if (initial.hasApiKey) "Nouvelle clé API (laisser vide pour garder)"
                                else if (initial.requiresKey) "Clé API (chiffrée Android Keystore)"
                                else "Clé API (facultative en local)"
                            )
                        },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        colors = fieldColors,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("Modèle :", style = MaterialTheme.typography.labelSmall.copy(color = palette.textSecondary))
                        listOf(ModelSelectionMode.AUTO to "Auto", ModelSelectionMode.MANUAL to "Manuel").forEach { (m, lbl) ->
                            val sel = modelMode == m
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .height(48.dp)
                                    .padding(vertical = 6.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (sel) palette.secondary else palette.surface)
                                    .border(1.dp, if (sel) palette.secondary else palette.border, RoundedCornerShape(8.dp))
                                    .clickable { modelMode = m }
                                    .padding(horizontal = 12.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = lbl,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = if (sel) palette.background else palette.textPrimary,
                                        fontWeight = FontWeight.Bold
                                    )
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = modelId,
                        onValueChange = { modelId = it },
                        label = { Text("ID modèle (optionnel en Auto)") },
                        singleLine = true,
                        colors = fieldColors,
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (initial.cachedModels.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            initial.cachedModels.take(12).forEach { m ->
                                val isSel = modelId == m
                                Box(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .height(48.dp)
                                        .padding(vertical = 7.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(if (isSel) palette.primary else palette.surfaceElevated)
                                        .clickable {
                                            modelId = m
                                            modelMode = ModelSelectionMode.MANUAL
                                        }
                                        .padding(horizontal = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = m,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            color = if (isSel) palette.background else palette.textPrimary
                                        )
                                    )
                                }
                            }
                        }
                    }

                    // Temperature & Max tokens sliders
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.surface)
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Température", style = MaterialTheme.typography.labelSmall.copy(color = palette.textSecondary))
                            Text(
                                text = String.format(Locale.US, "%.2f", temperature),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    color = palette.primary,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                        }
                        Slider(
                            value = temperature,
                            onValueChange = { temperature = it },
                            valueRange = 0f..1.2f,
                            colors = SliderDefaults.colors(
                                thumbColor = palette.primary,
                                activeTrackColor = palette.primary
                            )
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Longueur max (tokens)", style = MaterialTheme.typography.labelSmall.copy(color = palette.textSecondary))
                            Text(
                                text = "$maxTokens",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    color = palette.secondary,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                        }
                        Slider(
                            value = maxTokens.toFloat(),
                            onValueChange = { maxTokens = (it / 64f).roundToInt() * 64 },
                            valueRange = 256f..4096f,
                            colors = SliderDefaults.colors(
                                thumbColor = palette.secondary,
                                activeTrackColor = palette.secondary
                            )
                        )
                    }

                    validationError?.let { err ->
                        Text(
                            text = err,
                            style = MaterialTheme.typography.labelSmall.copy(color = palette.danger)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(onClick = onDismiss, modifier = Modifier.height(48.dp)) {
                            Text("Annuler", color = palette.textSecondary)
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = {
                                val updated = initial.copy(
                                    name = name,
                                    baseUrl = baseUrl,
                                    accountId = accountId,
                                    modelId = modelId,
                                    modelMode = modelMode,
                                    temperature = temperature,
                                    maxTokens = maxTokens
                                )
                                val keyArg = if (apiKey.isNotBlank()) apiKey else null
                                onSave(updated, keyArg).onFailure {
                                    validationError = it.message
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = palette.primary,
                                contentColor = palette.background
                            ),
                            modifier = Modifier.height(48.dp)
                        ) {
                            Text("Enregistrer", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

/**
 * Editable System Prompt & built-in templates dialog for Unified AI Layer.
 */
@Composable
fun SystemPromptEditorDialog(
    currentGuidance: String,
    routingMode: AiRoutingMode,
    onSelectRoutingMode: (AiRoutingMode) -> Unit,
    onApplyPreset: (AiSystemPromptPreset) -> Unit,
    onSaveGuidance: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalStudioPalette.current
    var draft by remember(currentGuidance) { mutableStateOf(currentGuidance) }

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
            val maxH = (maxHeight - 16.dp).coerceAtLeast(240.dp)
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = palette.console,
                modifier = Modifier
                    .fillMaxWidth(0.94f)
                    .widthIn(max = 600.dp)
                    .heightIn(max = maxH)
                    .border(1.5.dp, palette.primary.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
            ) {
                Column(
                    modifier = Modifier
                        .padding(16.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Filled.Tune, contentDescription = null, tint = palette.primary)
                            Text(
                                text = "Prompt système & Priorité IA",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    color = palette.textPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Filled.Close, contentDescription = "Fermer", tint = palette.textSecondary)
                        }
                    }

                    Text("Modèles prêts à l'emploi :", style = MaterialTheme.typography.labelSmall.copy(color = palette.secondary))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AiSystemPromptPresets.builtIn.forEach { preset ->
                            OutlinedButton(
                                onClick = {
                                    draft = preset.extraGuidance
                                    onApplyPreset(preset)
                                },
                                modifier = Modifier.height(48.dp)
                            ) {
                                Text(preset.label, color = palette.primary, fontSize = 11.sp)
                            }
                        }
                    }

                    OutlinedTextField(
                        value = draft,
                        onValueChange = { draft = it },
                        label = { Text("Consignes personnalisées envoyées à l'IA") },
                        minLines = 3,
                        maxLines = 5,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = palette.primary,
                            unfocusedBorderColor = palette.border,
                            focusedTextColor = palette.textPrimary,
                            unfocusedTextColor = palette.textPrimary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ai_system_prompt_input")
                    )

                    Text("Ordre Mode A (API) / Mode B (Local) :", style = MaterialTheme.typography.labelSmall.copy(color = palette.secondary))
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
                                    .background(if (sel) palette.secondary else palette.surface)
                                    .border(1.dp, if (sel) palette.secondary else palette.border, RoundedCornerShape(8.dp))
                                    .clickable { onSelectRoutingMode(mode) }
                                    .padding(horizontal = 10.dp),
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

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = onDismiss, modifier = Modifier.height(48.dp)) {
                            Text("Annuler", color = palette.textSecondary)
                        }
                        Spacer(Modifier.width(8.dp))
                        Button(
                            onClick = {
                                onSaveGuidance(draft)
                                onDismiss()
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = palette.primary,
                                contentColor = palette.background
                            ),
                            modifier = Modifier.height(48.dp)
                        ) {
                            Text("Appliquer", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}
