package com.example.pulseforge.ui.ai

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Refresh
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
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
import java.text.Normalizer

private fun normalizeAiQuery(raw: String): String {
    val decomposed = Normalizer.normalize(raw.trim(), Normalizer.Form.NFD)
    return decomposed.replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "").lowercase()
}

private enum class AiIdeaCategory(val label: String) {
    ALL("Tous"),
    CHAINS("Chaînes"),
    STYLES("Styles"),
    MIX_FX("Mix & FX")
}

private val STYLE_ACTION_IDS = setOf(
    "ai_trap", "ai_drill", "ai_house", "ai_afro", "ai_amapiano",
    "ai_rai", "ai_gnawa", "ai_reggaeton", "ai_techno", "ai_boombap",
    "ai_synthwave", "ai_lofi", "ai_dub", "ai_funk", "ai_dnb"
)

@Composable
fun QuickActionsStrip(
    pinnedIds: Set<String>,
    onTriggerQuickAction: (QuickActionDef) -> Unit,
    onOpenCustomize: () -> Unit,
    pinnedOrder: List<String> = pinnedIds.toList(),
    modifier: Modifier = Modifier
) {
    val palette = LocalStudioPalette.current
    val haptic = LocalHapticFeedback.current
    val actions = remember(pinnedIds, pinnedOrder) {
        val byId = QuickActionsRegistry.allActions.associateBy { it.id }
        val ordered = pinnedOrder.mapNotNull { id -> byId[id]?.takeIf { id in pinnedIds } }
        val extras = QuickActionsRegistry.allActions.filter { it.id in pinnedIds && it.id !in pinnedOrder }
        ordered + extras
    }
    val scroll = rememberScrollState()

    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(palette.background.copy(alpha = 0.72f))
            .border(width = 0.5.dp, color = palette.border)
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
                tint = palette.textSecondary,
                modifier = Modifier.size(18.dp)
            )
        }

        if (actions.isEmpty()) {
            Row(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .height(48.dp)
                    .padding(vertical = 7.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(palette.surfaceElevated)
                    .border(1.dp, palette.border, RoundedCornerShape(8.dp))
                    .clickable(onClick = onOpenCustomize)
                    .padding(horizontal = 12.dp)
                    .testTag("qa_empty_hint"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Tune,
                    contentDescription = null,
                    tint = palette.primary,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = "Épingler des actions rapides",
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = palette.textSecondary,
                        fontWeight = FontWeight.Medium
                    )
                )
            }
        }

        actions.forEach { action ->
            val isAi = action.kind == QuickActionKind.AI
            val accent = if (isAi) palette.primary else palette.secondary
            Row(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .height(48.dp)
                    .padding(vertical = 7.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(accent.copy(alpha = 0.12f))
                    .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onTriggerQuickAction(action)
                    }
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
                        color = palette.textPrimary,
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
            val topSuggestion = contextualSuggestions.first()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(palette.primary.copy(alpha = 0.10f))
                    .border(1.dp, palette.primary.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onTriggerSuggestion(topSuggestion)
                    }
                    .padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)
                    .testTag("ai_contextual_suggestion_banner"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Lightbulb,
                    contentDescription = null,
                    tint = palette.primary,
                    modifier = Modifier.size(16.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${topSuggestion.title} · ${topSuggestion.badge}",
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = palette.primary,
                            fontWeight = FontWeight.Bold
                        ),
                        maxLines = 1
                    )
                    Text(
                        text = topSuggestion.subtitle,
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = palette.textSecondary,
                            fontSize = 10.sp
                        ),
                        maxLines = 1
                    )
                }
                if (contextualSuggestions.size > 1) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(palette.primary.copy(alpha = 0.22f))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                            .testTag("ai_suggestion_count_badge"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "+${contextualSuggestions.size - 1}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = palette.primary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.sp
                            )
                        )
                    }
                }
                IconButton(
                    onClick = { onDismissSuggestion(topSuggestion.id) },
                    modifier = Modifier.testTag("ai_dismiss_suggestion_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Ignorer cette suggestion",
                        tint = palette.textMuted,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        // Adaptive main workspace: split Row in landscape/wide, segmented tabs in portrait
        val chatPane: @Composable (Modifier) -> Unit = { paneModifier ->
            Column(
                modifier = paneModifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.console.copy(alpha = 0.85f))
                    .border(1.dp, palette.border, RoundedCornerShape(12.dp))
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
                            .background(palette.primary.copy(alpha = 0.1f))
                            .border(1.dp, palette.primary.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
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
                                color = palette.primary
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = progressText.ifEmpty { "Appel IA en cours (${routingMode.label})…" },
                                    style = MaterialTheme.typography.labelSmall.copy(color = palette.primary),
                                    maxLines = 1
                                )
                                if (streamingPreviewText.isNotBlank()) {
                                    Text(
                                        text = streamingPreviewText,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            color = palette.textSecondary,
                                            fontSize = 10.sp
                                        ),
                                        maxLines = 2
                                    )
                                }
                            }
                        }
                        OutlinedButton(
                            onClick = onCancelRequest,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("ai_cancel_button")
                        ) {
                            Icon(Icons.Filled.Stop, contentDescription = null, modifier = Modifier.size(16.dp), tint = palette.danger)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Annuler", color = palette.danger)
                        }
                    }
                }
            }
        }

        val ideasAndPreviewPane: @Composable (Modifier) -> Unit = { paneModifier ->
            Column(
                modifier = paneModifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.surface)
                    .border(
                        1.dp,
                        if (pendingProposal != null) palette.secondary.copy(alpha = 0.7f) else palette.border,
                        RoundedCornerShape(12.dp)
                    )
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (pendingProposal != null) {
                    Text(
                        text = "APERÇU DES ACTIONS JSON",
                        style = MaterialTheme.typography.labelMedium.copy(
                            color = palette.secondary,
                            fontWeight = FontWeight.Bold
                        )
                    )
                    Text(
                        text = pendingProposal.resume,
                        style = MaterialTheme.typography.titleSmall.copy(color = palette.textPrimary)
                    )
                    Text(
                        text = pendingProposal.sourceLabel,
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = if (pendingProposal.usedLocalFallback) palette.secondary else palette.positive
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
                                    .background(palette.background.copy(alpha = 0.6f))
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(palette.primary)
                                )
                                Text(
                                    text = summary,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        color = palette.textPrimary
                                    )
                                )
                            }
                        }
                        if (pendingProposal.rejectedOps.isNotEmpty()) {
                            items(pendingProposal.rejectedOps) { rej ->
                                Text(
                                    text = "⚠ $rej",
                                    style = MaterialTheme.typography.labelSmall.copy(color = palette.danger)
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
                            Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(16.dp), tint = palette.danger)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Rejeter", color = palette.danger)
                        }
                        Button(
                            onClick = onApplyProposal,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = palette.secondary,
                                contentColor = palette.background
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
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "IDÉES RAPIDES (1 TAP)",
                            style = MaterialTheme.typography.labelMedium.copy(
                                color = palette.primary,
                                fontWeight = FontWeight.Bold
                            )
                        )
                        Text(
                            text = "${filteredAiActions.size}",
                            style = MaterialTheme.typography.labelSmall.copy(color = palette.textMuted)
                        )
                    }

                    OutlinedTextField(
                        value = ideaQuery,
                        onValueChange = { ideaQuery = it },
                        placeholder = {
                            Text(
                                "Filtrer (trap, raï, mix, drop…)",
                                style = MaterialTheme.typography.labelSmall.copy(color = palette.textMuted)
                            )
                        },
                        singleLine = true,
                        trailingIcon = if (ideaQuery.isNotEmpty()) {
                            {
                                IconButton(onClick = { ideaQuery = "" }) {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = "Effacer le filtre",
                                        tint = palette.textMuted,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        } else null,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = palette.primary,
                            unfocusedBorderColor = palette.borderSubtle,
                            focusedTextColor = palette.textPrimary,
                            unfocusedTextColor = palette.textPrimary,
                            focusedContainerColor = palette.background.copy(alpha = 0.6f),
                            unfocusedContainerColor = palette.background.copy(alpha = 0.45f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ai_idea_search_input")
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AiIdeaCategory.entries.forEach { cat ->
                            val selected = activeQaCategory == cat
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .height(48.dp)
                                    .padding(vertical = 8.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (selected) palette.primary.copy(alpha = 0.22f) else palette.surfaceElevated)
                                    .border(
                                        1.dp,
                                        if (selected) palette.primary else palette.borderSubtle,
                                        RoundedCornerShape(8.dp)
                                    )
                                    .clickable { activeQaCategory = cat }
                                    .padding(horizontal = 10.dp)
                                    .testTag("ai_filter_${cat.name.lowercase()}"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = cat.label,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = if (selected) palette.primary else palette.textSecondary,
                                        fontWeight = FontWeight.Bold
                                    )
                                )
                            }
                        }
                    }

                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        if (activeQaCategory == AiIdeaCategory.CHAINS || activeQaCategory == AiIdeaCategory.ALL) {
                            items(filteredChains, key = { it.id }) { chain ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .minimumInteractiveComponentSize()
                                        .height(52.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(palette.secondary.copy(alpha = 0.14f))
                                        .border(1.dp, palette.secondary.copy(alpha = 0.65f), RoundedCornerShape(8.dp))
                                        .clickable(enabled = !isBusy) { onRunChainPreset(chain) }
                                        .padding(horizontal = 10.dp)
                                        .testTag("ai_chain_${chain.id}"),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "⛓ ${chain.label}",
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                color = palette.secondary,
                                                fontWeight = FontWeight.Bold
                                            )
                                        )
                                        Text(
                                            text = chain.subtitle,
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                color = palette.textSecondary,
                                                fontSize = 10.sp
                                            ),
                                            maxLines = 1
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.Filled.Bolt,
                                        contentDescription = "Lancer la recette",
                                        tint = palette.secondary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                        items(filteredAiActions, key = { it.id }) { qa ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(palette.surfaceElevated)
                                    .border(1.dp, palette.border, RoundedCornerShape(8.dp))
                                    .clickable(enabled = !isBusy) { onTriggerQuickAction(qa) }
                                    .padding(horizontal = 10.dp)
                                    .testTag("ai_idea_${qa.id}"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = qa.label,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        color = palette.primary,
                                        fontWeight = FontWeight.Bold
                                    )
                                )
                                Text(
                                    text = qa.aiPrompt,
                                    style = MaterialTheme.typography.bodySmall.copy(color = palette.textMuted),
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

@Composable
private fun ChatBubble(message: AiChatMessage) {
    val palette = LocalStudioPalette.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (message.fromUser) Arrangement.End else Arrangement.Start
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 380.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(
                    if (message.fromUser) palette.primary.copy(alpha = 0.18f) else palette.surfaceElevated
                )
                .border(
                    1.dp,
                    if (message.fromUser) palette.primary.copy(alpha = 0.5f) else palette.border,
                    RoundedCornerShape(10.dp)
                )
                .padding(horizontal = 10.dp, vertical = 7.dp)
        ) {
            if (message.sourceBadge != null && !message.fromUser) {
                Text(
                    text = message.sourceBadge,
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = if (message.sourceBadge.contains("Secours", true)) palette.secondary else palette.positive,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold
                    )
                )
            }
            Text(
                text = message.text,
                style = MaterialTheme.typography.bodySmall.copy(
                    color = palette.textPrimary,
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
    onDismiss: () -> Unit,
    pinnedOrder: List<String> = pinnedIds.toList(),
    onMoveUp: (String) -> Unit = {},
    onMoveDown: (String) -> Unit = {},
    onResetDefault: (() -> Unit)? = null
) {
    val palette = LocalStudioPalette.current
    val haptic = LocalHapticFeedback.current
    val byId = remember { QuickActionsRegistry.allActions.associateBy { it.id } }
    val orderedPinned = remember(pinnedIds, pinnedOrder) {
        val primary = pinnedOrder.mapNotNull { id -> byId[id]?.takeIf { id in pinnedIds } }
        val remainder = QuickActionsRegistry.allActions.filter { it.id in pinnedIds && it.id !in pinnedOrder }
        primary + remainder
    }
    val unpinned = remember(pinnedIds) {
        QuickActionsRegistry.allActions.filter { it.id !in pinnedIds }
    }
    val combinedList = remember(orderedPinned, unpinned) { orderedPinned + unpinned }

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
            val maxDialogH = (maxHeight - 16.dp).coerceAtLeast(240.dp)
            val listMaxH = (maxDialogH - 140.dp).coerceIn(120.dp, 360.dp)
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = palette.console,
                modifier = Modifier
                    .fillMaxWidth(0.94f)
                    .widthIn(max = 600.dp)
                    .heightIn(max = maxDialogH)
                    .border(1.dp, palette.primary.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Personnaliser & ordonner Quick Actions",
                        style = MaterialTheme.typography.titleMedium.copy(
                            color = palette.textPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    )
                    Text(
                        text = "${orderedPinned.size} épinglée(s) — utilisez ↑ / ↓ pour changer l'ordre d'affichage.",
                        style = MaterialTheme.typography.labelSmall.copy(color = palette.textSecondary)
                    )
                    LazyColumn(
                        modifier = Modifier.heightIn(max = listMaxH),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items(combinedList, key = { it.id }) { qa ->
                            val checked = qa.id in pinnedIds
                            val pinnedIdx = orderedPinned.indexOfFirst { it.id == qa.id }
                            val accent = if (qa.kind == QuickActionKind.AI) palette.primary else palette.secondary
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (checked) palette.surfaceElevated else palette.surface)
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onToggleId(qa.id)
                                    }
                                    .padding(start = 12.dp, end = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = if (qa.kind == QuickActionKind.AI) Icons.Filled.AutoAwesome else Icons.Filled.Bolt,
                                        contentDescription = null,
                                        tint = accent,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = qa.label,
                                        style = MaterialTheme.typography.bodyMedium.copy(color = palette.textPrimary)
                                    )
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (checked) {
                                        IconButton(
                                            onClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                onMoveUp(qa.id)
                                            },
                                            enabled = pinnedIdx > 0,
                                            modifier = Modifier.testTag("qa_up_${qa.id}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.ArrowUpward,
                                                contentDescription = "Monter ${qa.label}",
                                                tint = if (pinnedIdx > 0) palette.primary else palette.textMuted.copy(alpha = 0.35f),
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        IconButton(
                                            onClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                onMoveDown(qa.id)
                                            },
                                            enabled = pinnedIdx in 0 until orderedPinned.lastIndex,
                                            modifier = Modifier.testTag("qa_down_${qa.id}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.ArrowDownward,
                                                contentDescription = "Descendre ${qa.label}",
                                                tint = if (pinnedIdx in 0 until orderedPinned.lastIndex) palette.primary else palette.textMuted.copy(alpha = 0.35f),
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                    Switch(
                                        checked = checked,
                                        onCheckedChange = {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onToggleId(qa.id)
                                        },
                                        colors = SwitchDefaults.colors(
                                            checkedThumbColor = palette.background,
                                            checkedTrackColor = accent
                                        )
                                    )
                                }
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = if (onResetDefault != null) Arrangement.SpaceBetween else Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (onResetDefault != null) {
                            OutlinedButton(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onResetDefault()
                                },
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("qa_reset_default_button")
                            ) {
                                Text("Défaut", color = palette.secondary, fontWeight = FontWeight.Bold)
                            }
                        }
                        Button(
                            onClick = onDismiss,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = palette.primary,
                                contentColor = palette.background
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
}
