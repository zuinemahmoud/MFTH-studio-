package com.example.pulseforge.ui.ai

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Stop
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.pulseforge.ai.AiChatMessage
import com.example.pulseforge.ai.FallbackBudget
import com.example.pulseforge.ai.ParsedAiProposal
import com.example.pulseforge.ai.QuickActionDef
import com.example.pulseforge.ai.QuickActionKind
import com.example.pulseforge.ai.QuickActionsRegistry
import com.example.ui.theme.ConsoleSlate
import com.example.ui.theme.CyberAmber
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.NeonCoral
import com.example.ui.theme.NeonMint
import com.example.ui.theme.RackBorder
import com.example.ui.theme.RackSurface
import com.example.ui.theme.RackSurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VoidBlack

@Composable
fun QuickActionsStrip(
    pinnedIds: Set<String>,
    onTriggerQuickAction: (QuickActionDef) -> Unit,
    onOpenCustomize: () -> Unit,
    modifier: Modifier = Modifier
) {
    val actions = remember(pinnedIds) {
        QuickActionsRegistry.allActions.filter { it.id in pinnedIds }
    }
    val scroll = rememberScrollState()

    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(VoidBlack.copy(alpha = 0.72f))
            .border(width = 0.5.dp, color = RackBorder)
            .horizontalScroll(scroll)
            .padding(horizontal = 8.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        IconButton(
            onClick = onOpenCustomize,
            modifier = Modifier
                .size(48.dp)
                .testTag("customize_quick_actions_button")
        ) {
            Icon(
                imageVector = Icons.Filled.Tune,
                contentDescription = "Personnaliser Quick Actions",
                tint = TextSecondary,
                modifier = Modifier.size(18.dp)
            )
        }

        actions.forEach { action ->
            val isAi = action.kind == QuickActionKind.AI
            val accent = if (isAi) ElectricCyan else CyberAmber
            Row(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .height(48.dp)
                    .padding(vertical = 7.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(accent.copy(alpha = 0.12f))
                    .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                    .clickable { onTriggerQuickAction(action) }
                    .padding(horizontal = 10.dp)
                    .testTag("qa_${action.id}"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = if (isAi) Icons.Filled.AutoAwesome else Icons.Filled.Bolt,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(13.dp)
                )
                Text(
                    text = action.label,
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                )
            }
        }
    }
}

@Composable
fun AiAssistantScreen(
    messages: List<AiChatMessage>,
    pendingProposal: ParsedAiProposal?,
    isBusy: Boolean,
    progressText: String,
    budget: FallbackBudget,
    includeMeters: Boolean,
    enabledProvidersCount: Int,
    onSendPrompt: (String) -> Unit,
    onCancelRequest: () -> Unit,
    onApplyProposal: () -> Unit,
    onRejectProposal: () -> Unit,
    onSelectBudget: (FallbackBudget) -> Unit,
    onToggleMeters: (Boolean) -> Unit,
    onOpenProviders: () -> Unit,
    onTriggerQuickAction: (QuickActionDef) -> Unit,
    modifier: Modifier = Modifier
) {
    var inputText by remember { mutableStateOf("") }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Top AI settings bar (budget, telemetry opt-in, active providers link)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .clip(RoundedCornerShape(10.dp))
                .background(RackSurface)
                .border(1.dp, RackBorder, RoundedCornerShape(10.dp))
                .padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .height(48.dp)
                    .padding(vertical = 6.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (enabledProvidersCount > 0) NeonMint.copy(alpha = 0.14f) else CyberAmber.copy(alpha = 0.14f))
                    .border(
                        1.dp,
                        if (enabledProvidersCount > 0) NeonMint.copy(alpha = 0.5f) else CyberAmber.copy(alpha = 0.5f),
                        RoundedCornerShape(8.dp)
                    )
                    .clickable(onClick = onOpenProviders)
                    .padding(horizontal = 10.dp)
                    .testTag("ai_open_providers_chip"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(if (enabledProvidersCount > 0) NeonMint else CyberAmber)
                )
                Text(
                    text = if (enabledProvidersCount > 0) {
                        "$enabledProvidersCount fournisseur(s) actif(s)"
                    } else {
                        "0 fournisseur · Secours local actif"
                    },
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                )
            }

            FallbackBudget.entries.forEach { b ->
                val selected = budget == b
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .height(48.dp)
                        .padding(vertical = 7.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (selected) ElectricCyan else VoidBlack.copy(alpha = 0.5f))
                        .border(1.dp, if (selected) ElectricCyan else RackBorder, RoundedCornerShape(8.dp))
                        .clickable { onSelectBudget(b) }
                        .padding(horizontal = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = b.label,
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = if (selected) VoidBlack else TextSecondary,
                            fontWeight = FontWeight.Bold
                        )
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "Crête/RMS JSON",
                    style = MaterialTheme.typography.labelSmall.copy(color = TextSecondary)
                )
                Switch(
                    checked = includeMeters,
                    onCheckedChange = onToggleMeters,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = VoidBlack,
                        checkedTrackColor = ElectricCyan
                    )
                )
            }
        }

        // Main split area: Chat messages left, Pending Preview / Quick prompts right
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Left: Conversation history
            Column(
                modifier = Modifier
                    .weight(1.3f)
                    .fillMaxSize()
                    .clip(RoundedCornerShape(12.dp))
                    .background(ConsoleSlate.copy(alpha = 0.85f))
                    .border(1.dp, RackBorder, RoundedCornerShape(12.dp))
                    .padding(8.dp)
            ) {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(vertical = 4.dp)
                ) {
                    items(messages, key = { it.id }) { msg ->
                        ChatBubble(msg)
                    }
                }

                if (isBusy) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(ElectricCyan.copy(alpha = 0.1f))
                            .border(1.dp, ElectricCyan.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = ElectricCyan
                            )
                            Text(
                                text = progressText.ifEmpty { "Appel IA en cours…" },
                                style = MaterialTheme.typography.labelSmall.copy(color = ElectricCyan),
                                maxLines = 2
                            )
                        }
                        OutlinedButton(
                            onClick = onCancelRequest,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("ai_cancel_button")
                        ) {
                            Icon(Icons.Filled.Stop, contentDescription = null, modifier = Modifier.size(16.dp), tint = NeonCoral)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Annuler", color = NeonCoral)
                        }
                    }
                }
            }

            // Right: Proposal preview OR AI Quick Prompts
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxSize()
                    .clip(RoundedCornerShape(12.dp))
                    .background(RackSurface)
                    .border(
                        1.dp,
                        if (pendingProposal != null) CyberAmber.copy(alpha = 0.7f) else RackBorder,
                        RoundedCornerShape(12.dp)
                    )
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (pendingProposal != null) {
                    Text(
                        text = "APERÇU DES ACTIONS JSON",
                        style = MaterialTheme.typography.labelMedium.copy(
                            color = CyberAmber,
                            fontWeight = FontWeight.Bold
                        )
                    )
                    Text(
                        text = pendingProposal.resume,
                        style = MaterialTheme.typography.titleSmall.copy(color = TextPrimary)
                    )
                    Text(
                        text = pendingProposal.sourceLabel,
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = if (pendingProposal.usedLocalFallback) CyberAmber else NeonMint
                        )
                    )

                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items(pendingProposal.actionSummaries) { summary ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(VoidBlack.copy(alpha = 0.6f))
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(ElectricCyan)
                                )
                                Text(
                                    text = summary,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        color = TextPrimary
                                    )
                                )
                            }
                        }
                        if (pendingProposal.rejectedOps.isNotEmpty()) {
                            items(pendingProposal.rejectedOps) { rej ->
                                Text(
                                    text = "⚠ $rej",
                                    style = MaterialTheme.typography.labelSmall.copy(color = NeonCoral)
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onRejectProposal,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("ai_reject_button")
                        ) {
                            Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(16.dp), tint = NeonCoral)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Rejeter", color = NeonCoral)
                        }
                        Button(
                            onClick = onApplyProposal,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CyberAmber,
                                contentColor = VoidBlack
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("ai_apply_button")
                        ) {
                            Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Appliquer", fontWeight = FontWeight.Bold)
                        }
                    }
                } else {
                    Text(
                        text = "IDÉES RAPIDES (1 TAP)",
                        style = MaterialTheme.typography.labelMedium.copy(
                            color = ElectricCyan,
                            fontWeight = FontWeight.Bold
                        )
                    )
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        items(QuickActionsRegistry.allActions.filter { it.kind == QuickActionKind.AI }) { qa ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(RackSurfaceElevated)
                                    .border(1.dp, RackBorder, RoundedCornerShape(8.dp))
                                    .clickable(enabled = !isBusy) { onTriggerQuickAction(qa) }
                                    .padding(horizontal = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = qa.label,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        color = ElectricCyan,
                                        fontWeight = FontWeight.Bold
                                    )
                                )
                                Text(
                                    text = qa.aiPrompt,
                                    style = MaterialTheme.typography.bodySmall.copy(color = TextMuted),
                                    maxLines = 1,
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(start = 8.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Bottom prompt composer
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = inputText,
                onValueChange = { inputText = it },
                placeholder = {
                    Text(
                        "Ex: fais un beat raï à 100 BPM avec une basse qui répond",
                        color = TextMuted,
                        fontSize = 12.sp
                    )
                },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = ElectricCyan,
                    unfocusedBorderColor = RackBorder,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary,
                    focusedContainerColor = ConsoleSlate,
                    unfocusedContainerColor = ConsoleSlate
                ),
                modifier = Modifier
                    .weight(1f)
                    .testTag("ai_prompt_input")
            )

            Button(
                onClick = {
                    val toSend = inputText
                    inputText = ""
                    onSendPrompt(toSend)
                },
                enabled = !isBusy && inputText.isNotBlank(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = ElectricCyan,
                    contentColor = VoidBlack
                ),
                modifier = Modifier
                    .height(52.dp)
                    .testTag("ai_send_button")
            ) {
                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Envoyer", modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Envoyer", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun ChatBubble(message: AiChatMessage) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (message.fromUser) Arrangement.End else Arrangement.Start
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 380.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(
                    if (message.fromUser) ElectricCyan.copy(alpha = 0.18f) else RackSurfaceElevated
                )
                .border(
                    1.dp,
                    if (message.fromUser) ElectricCyan.copy(alpha = 0.5f) else RackBorder,
                    RoundedCornerShape(10.dp)
                )
                .padding(horizontal = 10.dp, vertical = 7.dp)
        ) {
            if (message.sourceBadge != null && !message.fromUser) {
                Text(
                    text = message.sourceBadge,
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = if (message.sourceBadge.contains("Secours", true)) CyberAmber else NeonMint,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold
                    )
                )
            }
            Text(
                text = message.text,
                style = MaterialTheme.typography.bodySmall.copy(
                    color = TextPrimary,
                    fontSize = 12.sp
                )
            )
        }
    }
}

@Composable
fun CustomizeQuickActionsDialog(
    pinnedIds: Set<String>,
    onToggleId: (String) -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = ConsoleSlate,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, ElectricCyan.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Personnaliser la barre Quick Actions",
                    style = MaterialTheme.typography.titleMedium.copy(color = TextPrimary)
                )
                LazyColumn(
                    modifier = Modifier.height(280.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(QuickActionsRegistry.allActions, key = { it.id }) { qa ->
                        val checked = qa.id in pinnedIds
                        val accent = if (qa.kind == QuickActionKind.AI) ElectricCyan else CyberAmber
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(RackSurface)
                                .clickable { onToggleId(qa.id) }
                                .padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = if (qa.kind == QuickActionKind.AI) Icons.Filled.AutoAwesome else Icons.Filled.Bolt,
                                    contentDescription = null,
                                    tint = accent,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = qa.label,
                                    style = MaterialTheme.typography.bodyMedium.copy(color = TextPrimary)
                                )
                            }
                            Switch(
                                checked = checked,
                                onCheckedChange = { onToggleId(qa.id) },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = VoidBlack,
                                    checkedTrackColor = accent
                                )
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    Button(
                        onClick = onDismiss,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ElectricCyan,
                            contentColor = VoidBlack
                        ),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Text("Fermer", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
