package com.example.pulseforge.ui.ai

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.pulseforge.ai.AiChatMessage
import com.example.pulseforge.ai.QuickActionDef
import com.example.pulseforge.ai.QuickActionKind
import com.example.pulseforge.ai.QuickActionsRegistry
import com.example.ui.theme.LocalStudioPalette
import java.text.Normalizer

internal fun normalizeAiQuery(raw: String): String {
    val decomposed = Normalizer.normalize(raw.trim(), Normalizer.Form.NFD)
    return decomposed.replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "").lowercase()
}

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
internal fun ChatBubble(message: AiChatMessage) {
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
