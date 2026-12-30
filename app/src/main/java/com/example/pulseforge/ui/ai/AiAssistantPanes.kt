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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.pulseforge.ai.AiChatMessage
import com.example.pulseforge.ai.ContextualAiSuggestion
import com.example.pulseforge.ai.ParsedAiProposal
import com.example.pulseforge.ai.QuickActionDef
import com.example.pulseforge.audio.AiChainPreset
import com.example.pulseforge.providers.AiRoutingMode
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalStudioPalette

internal enum class AiIdeaCategory(val label: String) {
    ALL("Tous"),
    CHAINS("Chaînes"),
    STYLES("Styles"),
    MIX_FX("Mix & FX")
}

internal val STYLE_ACTION_IDS = setOf(
    "ai_trap", "ai_drill", "ai_house", "ai_afro", "ai_amapiano",
    "ai_rai", "ai_gnawa", "ai_reggaeton", "ai_techno", "ai_boombap",
    "ai_synthwave", "ai_lofi", "ai_dub", "ai_funk", "ai_dnb"
)

@Composable
internal fun AiChatPane(
    messages: List<AiChatMessage>,
    isBusy: Boolean,
    progressText: String,
    routingMode: AiRoutingMode,
    streamingPreviewText: String,
    onCancelRequest: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalStudioPalette.current
    Column(
        modifier = modifier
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

@Composable
internal fun AiIdeasAndPreviewPane(
    pendingProposal: ParsedAiProposal?,
    ideaQuery: String,
    activeQaCategory: AiIdeaCategory,
    filteredAiActions: List<QuickActionDef>,
    filteredChains: List<AiChainPreset>,
    isBusy: Boolean,
    onIdeaQueryChange: (String) -> Unit,
    onSelectCategory: (AiIdeaCategory) -> Unit,
    onRejectProposal: () -> Unit,
    onApplyProposal: () -> Unit,
    onRunChainPreset: (AiChainPreset) -> Unit,
    onTriggerQuickAction: (QuickActionDef) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalStudioPalette.current
    Column(
        modifier = modifier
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
                onValueChange = onIdeaQueryChange,
                placeholder = {
                    Text(
                        "Filtrer (trap, raï, mix, drop…)",
                        style = MaterialTheme.typography.labelSmall.copy(color = palette.textMuted)
                    )
                },
                singleLine = true,
                trailingIcon = if (ideaQuery.isNotEmpty()) {
                    {
                        IconButton(onClick = { onIdeaQueryChange("") }) {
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
                            .clickable { onSelectCategory(cat) }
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

@Composable
internal fun AiContextualSuggestionBanner(
    suggestions: List<ContextualAiSuggestion>,
    onTriggerSuggestion: (ContextualAiSuggestion) -> Unit,
    onDismissSuggestion: (String) -> Unit
) {
    val palette = LocalStudioPalette.current
    val haptic = LocalHapticFeedback.current
    val topSuggestion = suggestions.first()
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
        if (suggestions.size > 1) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(palette.primary.copy(alpha = 0.22f))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
                    .testTag("ai_suggestion_count_badge"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "+${suggestions.size - 1}",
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
