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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.pulseforge.ai.AiChatMessage
import com.example.pulseforge.ai.ContextualAiSuggestion
import com.example.pulseforge.ai.FallbackBudget
import com.example.pulseforge.ai.ParsedAiProposal
import com.example.pulseforge.ai.QuickActionDef
import com.example.pulseforge.ai.QuickActionKind
import com.example.pulseforge.ai.QuickActionsRegistry
import com.example.pulseforge.audio.AiChainPreset
import com.example.pulseforge.audio.StudioPresets
import com.example.pulseforge.providers.AiRoutingMode
import com.example.pulseforge.providers.AiSystemPromptPreset
import com.example.pulseforge.providers.ProviderConfig
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalStudioPalette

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
    canRegenerate: Boolean = false,
    onRegenerateLast: () -> Unit = {},
    onClearChat: () -> Unit = {},
    onOpenHelp: () -> Unit = {},
    onRunChainPreset: (AiChainPreset) -> Unit = {},
    routingMode: AiRoutingMode = AiRoutingMode.CLOUD_FIRST,
    streamingPreviewText: String = "",
    customSystemGuidance: String = "",
    onSelectRoutingMode: (AiRoutingMode) -> Unit = {},
    onApplySystemPromptPreset: (AiSystemPromptPreset) -> Unit = {},
    onSaveSystemGuidance: (String) -> Unit = {},
    contextualSuggestions: List<ContextualAiSuggestion> = emptyList(),
    onTriggerSuggestion: (ContextualAiSuggestion) -> Unit = {},
    onDismissSuggestion: (String) -> Unit = {},
    providersList: List<ProviderConfig> = emptyList(),
    onQuickSelectModel: (providerId: String, modelId: String) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    val palette = LocalStudioPalette.current
    val haptic = LocalHapticFeedback.current
    var inputText by remember { mutableStateOf("") }
    var ideaQuery by remember { mutableStateOf("") }
    var activeQaCategory by remember { mutableStateOf(AiIdeaCategory.ALL) }
    var portraitShowIdeas by remember { mutableStateOf(false) }
    var showSystemPromptDialog by remember { mutableStateOf(false) }
    var showQuickModelDialog by remember { mutableStateOf(false) }

    LaunchedEffect(pendingProposal?.resume, pendingProposal?.actionSummaries) {
        if (pendingProposal != null) {
            portraitShowIdeas = true
        }
    }

    val trimmedQuery = normalizeAiQuery(ideaQuery)
    val filteredAiActions = remember(activeQaCategory, trimmedQuery) {
        val aiOnly = QuickActionsRegistry.allActions.filter { it.kind == QuickActionKind.AI }
        val byCategory = when (activeQaCategory) {
            AiIdeaCategory.ALL -> aiOnly
            AiIdeaCategory.CHAINS -> emptyList()
            AiIdeaCategory.STYLES -> aiOnly.filter { it.id in STYLE_ACTION_IDS }
            AiIdeaCategory.MIX_FX -> aiOnly.filter { it.id !in STYLE_ACTION_IDS }
        }
        if (trimmedQuery.isEmpty()) byCategory
        else byCategory.filter {
            normalizeAiQuery(it.label).contains(trimmedQuery) ||
                normalizeAiQuery(it.aiPrompt).contains(trimmedQuery)
        }
    }
    val filteredChains = remember(trimmedQuery) {
        if (trimmedQuery.isEmpty()) StudioPresets.aiChainPresets
        else StudioPresets.aiChainPresets.filter {
            normalizeAiQuery(it.label).contains(trimmedQuery) ||
                normalizeAiQuery(it.subtitle).contains(trimmedQuery) ||
                normalizeAiQuery(it.stylePrompt).contains(trimmedQuery)
        }
    }

    val submitPrompt: () -> Unit = {
        if (!isBusy && inputText.isNotBlank()) {
            val toSend = inputText
            inputText = ""
            onSendPrompt(toSend)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Top AI settings bar (providers, budget, telemetry opt-in, quick utilities)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .clip(RoundedCornerShape(10.dp))
                .background(palette.surface)
                .border(1.dp, palette.border, RoundedCornerShape(10.dp))
                .padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .height(48.dp)
                    .padding(vertical = 6.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(
                        if (enabledProvidersCount > 0) palette.positive.copy(alpha = 0.14f)
                        else palette.secondary.copy(alpha = 0.14f)
                    )
                    .border(
                        1.dp,
                        if (enabledProvidersCount > 0) palette.positive.copy(alpha = 0.5f)
                        else palette.secondary.copy(alpha = 0.5f),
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
                        .background(if (enabledProvidersCount > 0) palette.positive else palette.secondary)
                )
                Text(
                    text = if (enabledProvidersCount > 0) {
                        "$enabledProvidersCount fournisseur(s) actif(s)"
                    } else {
                        "0 fournisseur · Secours local actif"
                    },
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = palette.textPrimary,
                        fontWeight = FontWeight.Bold
                    )
                )
            }

            // Quick Mode A / Mode B toggle chip (1 tap)
            val isLocalPreferred = routingMode == AiRoutingMode.LOCAL_FIRST || routingMode == AiRoutingMode.LOCAL_ONLY
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .height(48.dp)
                    .padding(vertical = 7.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (isLocalPreferred) palette.secondary.copy(alpha = 0.2f) else palette.primary.copy(alpha = 0.16f))
                    .border(
                        1.dp,
                        if (isLocalPreferred) palette.secondary else palette.primary,
                        RoundedCornerShape(8.dp)
                    )
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelectRoutingMode(if (isLocalPreferred) AiRoutingMode.CLOUD_FIRST else AiRoutingMode.LOCAL_FIRST)
                    }
                    .padding(horizontal = 10.dp)
                    .testTag("ai_quick_routing_toggle"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (isLocalPreferred) "Mode B · Local" else "Mode A · API",
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = if (isLocalPreferred) palette.secondary else palette.primary,
                        fontWeight = FontWeight.Bold
                    )
                )
            }

            // Live model search & quick-switch chip
            val primaryProvider = remember(providersList) {
                providersList.firstOrNull { it.enabled } ?: providersList.firstOrNull()
            }
            val activeModelShort = remember(primaryProvider) {
                val raw = primaryProvider?.modelId?.ifBlank { primaryProvider.cachedModels.firstOrNull().orEmpty() }.orEmpty()
                if (raw.isBlank()) "Modèles…" else raw.substringAfterLast('/').take(18)
            }
            if (providersList.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .height(48.dp)
                        .padding(vertical = 7.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(palette.surfaceElevated)
                        .border(1.dp, palette.border, RoundedCornerShape(8.dp))
                        .clickable { showQuickModelDialog = true }
                        .padding(horizontal = 10.dp)
                        .testTag("ai_quick_model_switch_chip"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "⇄ $activeModelShort",
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = palette.textPrimary,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold
                        )
                    )
                }
            }

            FallbackBudget.entries.forEach { b ->
                val selected = budget == b
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .height(48.dp)
                        .padding(vertical = 7.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (selected) palette.primary else palette.background.copy(alpha = 0.5f))
                        .border(1.dp, if (selected) palette.primary else palette.border, RoundedCornerShape(8.dp))
                        .clickable { onSelectBudget(b) }
                        .padding(horizontal = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = b.label,
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = if (selected) palette.background else palette.textSecondary,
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
                    style = MaterialTheme.typography.labelSmall.copy(color = palette.textSecondary)
                )
                Switch(
                    checked = includeMeters,
                    onCheckedChange = onToggleMeters,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = palette.background,
                        checkedTrackColor = palette.primary
                    )
                )
            }

            IconButton(
                onClick = onRegenerateLast,
                enabled = canRegenerate && !isBusy,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("ai_regenerate_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Refresh,
                    contentDescription = "Régénérer la dernière demande",
                    tint = if (canRegenerate && !isBusy) palette.primary else palette.textMuted.copy(alpha = 0.45f),
                    modifier = Modifier.size(20.dp)
                )
            }

            IconButton(
                onClick = onClearChat,
                enabled = messages.isNotEmpty() && !isBusy,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("ai_clear_chat_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.DeleteSweep,
                    contentDescription = "Effacer la conversation",
                    tint = if (messages.isNotEmpty() && !isBusy) palette.danger else palette.textMuted.copy(alpha = 0.45f),
                    modifier = Modifier.size(20.dp)
                )
            }

            IconButton(
                onClick = { showSystemPromptDialog = true },
                modifier = Modifier
                    .size(48.dp)
                    .testTag("ai_system_prompt_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Tune,
                    contentDescription = "Prompt système et priorité Local/API (${routingMode.label})",
                    tint = palette.primary,
                    modifier = Modifier.size(20.dp)
                )
            }

            IconButton(
                onClick = onOpenHelp,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("ai_help_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.HelpOutline,
                    contentDescription = "Aide IA",
                    tint = palette.secondary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        // Discreet, dismissible contextual AI suggestions (Mode A / Mode B / Offline)
        if (contextualSuggestions.isNotEmpty() && !isBusy) {
            AiContextualSuggestionBanner(
                suggestions = contextualSuggestions,
                onTriggerSuggestion = onTriggerSuggestion,
                onDismissSuggestion = onDismissSuggestion
            )
        }

        // Adaptive main workspace: split Row in landscape/wide, segmented tabs in portrait
        val chatPane: @Composable (Modifier) -> Unit = { paneModifier ->
            AiChatPane(
                messages = messages,
                isBusy = isBusy,
                progressText = progressText,
                routingMode = routingMode,
                streamingPreviewText = streamingPreviewText,
                onCancelRequest = onCancelRequest,
                modifier = paneModifier
            )
        }

        val ideasAndPreviewPane: @Composable (Modifier) -> Unit = { paneModifier ->
            AiIdeasAndPreviewPane(
                pendingProposal = pendingProposal,
                ideaQuery = ideaQuery,
                activeQaCategory = activeQaCategory,
                filteredAiActions = filteredAiActions,
                filteredChains = filteredChains,
                isBusy = isBusy,
                onIdeaQueryChange = { ideaQuery = it },
                onSelectCategory = { activeQaCategory = it },
                onRejectProposal = onRejectProposal,
                onApplyProposal = onApplyProposal,
                onRunChainPreset = onRunChainPreset,
                onTriggerQuickAction = onTriggerQuickAction,
                modifier = paneModifier
            )
        }

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            val isWide = maxWidth >= 600.dp
            if (isWide) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    chatPane(Modifier.weight(1.3f))
                    ideasAndPreviewPane(Modifier.weight(1f))
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val chatSelected = !portraitShowIdeas
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (chatSelected) palette.primary.copy(alpha = 0.2f) else palette.surface)
                                .border(1.dp, if (chatSelected) palette.primary else palette.border, RoundedCornerShape(10.dp))
                                .clickable { portraitShowIdeas = false }
                                .testTag("ai_portrait_tab_chat"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Chat IA (${messages.size})",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    color = if (chatSelected) palette.primary else palette.textSecondary,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    when {
                                        portraitShowIdeas && pendingProposal != null -> palette.secondary.copy(alpha = 0.22f)
                                        portraitShowIdeas -> palette.primary.copy(alpha = 0.2f)
                                        else -> palette.surface
                                    }
                                )
                                .border(
                                    1.dp,
                                    when {
                                        pendingProposal != null -> palette.secondary
                                        portraitShowIdeas -> palette.primary
                                        else -> palette.border
                                    },
                                    RoundedCornerShape(10.dp)
                                )
                                .clickable { portraitShowIdeas = true }
                                .testTag("ai_portrait_tab_ideas"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (pendingProposal != null) "Aperçu JSON ●" else "Idées & Recettes",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    color = when {
                                        pendingProposal != null -> palette.secondary
                                        portraitShowIdeas -> palette.primary
                                        else -> palette.textSecondary
                                    },
                                    fontWeight = FontWeight.Bold
                                )
                            )
                        }
                    }
                    if (portraitShowIdeas) {
                        ideasAndPreviewPane(Modifier.weight(1f))
                    } else {
                        chatPane(Modifier.weight(1f))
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
                        color = palette.textMuted,
                        fontSize = 12.sp
                    )
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { submitPrompt() }),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = palette.primary,
                    unfocusedBorderColor = palette.border,
                    focusedTextColor = palette.textPrimary,
                    unfocusedTextColor = palette.textPrimary,
                    focusedContainerColor = palette.console,
                    unfocusedContainerColor = palette.console
                ),
                modifier = Modifier
                    .weight(1f)
                    .testTag("ai_prompt_input")
            )

            Button(
                onClick = submitPrompt,
                enabled = !isBusy && inputText.isNotBlank(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = palette.primary,
                    contentColor = palette.background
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

    if (showSystemPromptDialog) {
        SystemPromptEditorDialog(
            currentGuidance = customSystemGuidance,
            routingMode = routingMode,
            onSelectRoutingMode = onSelectRoutingMode,
            onApplyPreset = onApplySystemPromptPreset,
            onSaveGuidance = onSaveSystemGuidance,
            onDismiss = { showSystemPromptDialog = false }
        )
    }

    if (showQuickModelDialog) {
        QuickModelSwitchDialog(
            providers = providersList,
            onSelectModel = onQuickSelectModel,
            onOpenProviders = onOpenProviders,
            onDismiss = { showQuickModelDialog = false }
        )
    }
}
