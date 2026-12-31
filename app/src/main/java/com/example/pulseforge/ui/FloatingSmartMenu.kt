package com.example.pulseforge.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.pulseforge.ai.ContextualAiSuggestion
import com.example.pulseforge.ai.QuickActionDef
import com.example.pulseforge.audio.AiChainPreset
import com.example.pulseforge.audio.AudioTelemetrySnapshot
import com.example.pulseforge.audio.MixerConsolePreset
import com.example.pulseforge.providers.AiRoutingMode
import com.example.ui.theme.LocalStudioPalette
import com.example.ui.theme.StudioThemePreset
import kotlin.math.roundToInt

/**
 * Adaptive Intelligent Floating AI Menu overlay.
 */
@Composable
fun FloatingSmartMenuOverlay(
    visible: Boolean,
    activeTabId: String = "rack",
    activeTabLabel: String,
    bpm: Float,
    telemetry: AudioTelemetrySnapshot,
    activeTheme: StudioThemePreset,
    hasPendingAiProposal: Boolean,
    compactWorkspace: Boolean,
    canUndo: Boolean = false,
    canRedo: Boolean = false,
    contextualActions: List<ContextualActionItem>,
    aiQuickActions: List<QuickActionDef>,
    onDismiss: () -> Unit,
    onSendAiPrompt: (String) -> Unit,
    onRunChainPreset: (AiChainPreset) -> Unit,
    onTriggerQuickAction: (QuickActionDef) -> Unit,
    onApplyMixerPreset: (MixerConsolePreset) -> Unit = {},
    onNavigateTab: (String) -> Unit = {},
    onTogglePlayPause: () -> Unit,
    onUndo: () -> Unit = {},
    onRedo: () -> Unit = {},
    onAdjustBpm: (Float) -> Unit,
    onSetBpmPreset: (Float) -> Unit,
    onSelectStableMode: (Boolean) -> Unit,
    onAutoHealAudio: () -> Unit = {},
    onToggleCompactWorkspace: () -> Unit,
    onSelectTheme: (StudioThemePreset) -> Unit,
    onSaveNow: () -> Unit = {},
    onOpenDiagnostic: () -> Unit,
    onOpenExport: () -> Unit,
    onOpenMidi: () -> Unit,
    onOpenAiTab: () -> Unit,
    onOpenProvidersTab: () -> Unit,
    onOpenHelp: () -> Unit,
    onOpenWiki: () -> Unit = {},
    onOpenAbout: () -> Unit = {},
    onOpenPresetLibrary: () -> Unit = {},
    routingMode: AiRoutingMode = AiRoutingMode.CLOUD_FIRST,
    onSelectRoutingMode: (AiRoutingMode) -> Unit = {},
    contextualSuggestions: List<ContextualAiSuggestion> = emptyList(),
    onTriggerSuggestion: (ContextualAiSuggestion) -> Unit = {},
    lowPowerMode: Boolean = false,
    onToggleLowPower: (Boolean) -> Unit = {},
    onPanicAudio: () -> Unit
) {
    BackHandler(enabled = visible) { onDismiss() }

    val palette = LocalStudioPalette.current
    var promptText by remember { mutableStateOf("") }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWide = maxWidth >= 560.dp
        val sheetMaxH = (maxHeight * 0.84f).coerceAtLeast(280.dp)

        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.50f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss
                    )
                    .testTag("smart_menu_backdrop")
            )
        }

        val menuContent: @Composable () -> Unit = {
            Surface(
                shape = RoundedCornerShape(
                    topStart = 20.dp,
                    topEnd = if (isWide) 0.dp else 20.dp,
                    bottomStart = if (isWide) 20.dp else 0.dp,
                    bottomEnd = 0.dp
                ),
                color = palette.console,
                tonalElevation = 10.dp,
                modifier = Modifier
                    .border(
                        width = 1.5.dp,
                        brush = Brush.linearGradient(listOf(palette.primary, palette.secondary)),
                        shape = RoundedCornerShape(
                            topStart = 20.dp,
                            topEnd = if (isWide) 0.dp else 20.dp,
                            bottomStart = if (isWide) 20.dp else 0.dp,
                            bottomEnd = 0.dp
                        )
                    )
                    .then(
                        if (isWide) {
                            Modifier
                                .widthIn(min = 320.dp, max = 420.dp)
                                .fillMaxHeight(0.96f)
                                .padding(end = 4.dp)
                        } else {
                            Modifier
                                .fillMaxWidth()
                                .heightIn(max = sheetMaxH)
                        }
                    )
            ) {
                Column(
                    modifier = Modifier
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(
                                        Brush.linearGradient(
                                            listOf(
                                                palette.primary.copy(alpha = 0.25f),
                                                palette.secondary.copy(alpha = 0.25f)
                                            )
                                        )
                                    )
                                    .border(1.dp, palette.primary, RoundedCornerShape(10.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.AutoAwesome,
                                    contentDescription = null,
                                    tint = palette.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Column {
                                Text(
                                    text = "Menu Intelligent · IA",
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        color = palette.textPrimary,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val audioBadge = buildString {
                                    if (telemetry.isBluetoothOutput) append("BT · ")
                                    append(if (telemetry.stableBufferMode) "Stable" else "Latence")
                                    append(" · ${telemetry.estimatedLatencyMs.roundToInt()}ms · ${telemetry.cpuLoadPercent.roundToInt()}%")
                                }
                                Text(
                                    text = "$activeTabLabel · $audioBadge",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = if (telemetry.underrunCount > 0) palette.danger else palette.secondary,
                                        fontSize = 10.sp
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.size(48.dp).testTag("smart_menu_close_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "Fermer le menu intelligent",
                                tint = palette.textSecondary
                            )
                        }
                    }

                    val submitFloatingPrompt: () -> Unit = {
                        val clean = promptText.trim()
                        if (clean.isNotEmpty()) {
                            onSendAiPrompt(clean)
                            promptText = ""
                            onDismiss()
                        } else {
                            onOpenAiTab()
                            onDismiss()
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedTextField(
                            value = promptText,
                            onValueChange = { promptText = it },
                            placeholder = {
                                Text(
                                    text = "Demander à l'IA (ex: Groove Raï, fill, mix)…",
                                    style = MaterialTheme.typography.bodySmall.copy(color = palette.textMuted),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions(onSend = { submitFloatingPrompt() }),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = palette.primary,
                                unfocusedBorderColor = palette.border,
                                focusedTextColor = palette.textPrimary,
                                unfocusedTextColor = palette.textPrimary,
                                cursorColor = palette.primary
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("floating_ai_prompt_input")
                        )
                        val isLocalPref = routingMode == AiRoutingMode.LOCAL_FIRST || routingMode == AiRoutingMode.LOCAL_ONLY
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .height(48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (isLocalPref) palette.secondary.copy(alpha = 0.2f) else palette.primary.copy(alpha = 0.16f))
                                .border(1.dp, if (isLocalPref) palette.secondary else palette.primary, RoundedCornerShape(10.dp))
                                .clickable {
                                    onSelectRoutingMode(if (isLocalPref) AiRoutingMode.CLOUD_FIRST else AiRoutingMode.LOCAL_FIRST)
                                }
                                .padding(horizontal = 8.dp)
                                .testTag("floating_ai_mode_chip"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (isLocalPref) "Mode B" else "Mode A",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = if (isLocalPref) palette.secondary else palette.primary,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(palette.primary)
                                .clickable(onClick = submitFloatingPrompt)
                                .testTag("floating_ai_send_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = "Envoyer la demande à l'IA",
                                tint = palette.background,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    FloatingSmartMenuSuggestionsAndActionsSection(
                        activeTabId = activeTabId,
                        activeTabLabel = activeTabLabel,
                        bpm = bpm,
                        promptText = promptText,
                        telemetry = telemetry,
                        hasPendingAiProposal = hasPendingAiProposal,
                        contextualSuggestions = contextualSuggestions,
                        contextualActions = contextualActions,
                        aiQuickActions = aiQuickActions,
                        onTriggerSuggestion = onTriggerSuggestion,
                        onSendAiPrompt = onSendAiPrompt,
                        onClearPrompt = { promptText = "" },
                        onOpenAiTab = onOpenAiTab,
                        onAutoHealAudio = onAutoHealAudio,
                        onTriggerQuickAction = onTriggerQuickAction,
                        onRunChainPreset = onRunChainPreset,
                        onApplyMixerPreset = onApplyMixerPreset,
                        onDismiss = onDismiss
                    )

                    FloatingSmartMenuStudioControlsSection(
                        activeTabId = activeTabId,
                        bpm = bpm,
                        telemetry = telemetry,
                        activeTheme = activeTheme,
                        compactWorkspace = compactWorkspace,
                        canUndo = canUndo,
                        canRedo = canRedo,
                        lowPowerMode = lowPowerMode,
                        onDismiss = onDismiss,
                        onNavigateTab = onNavigateTab,
                        onTogglePlayPause = onTogglePlayPause,
                        onUndo = onUndo,
                        onRedo = onRedo,
                        onAdjustBpm = onAdjustBpm,
                        onSetBpmPreset = onSetBpmPreset,
                        onSelectStableMode = onSelectStableMode,
                        onToggleCompactWorkspace = onToggleCompactWorkspace,
                        onSelectTheme = onSelectTheme,
                        onSaveNow = onSaveNow,
                        onOpenDiagnostic = onOpenDiagnostic,
                        onOpenExport = onOpenExport,
                        onOpenMidi = onOpenMidi,
                        onOpenAiTab = onOpenAiTab,
                        onOpenProvidersTab = onOpenProvidersTab,
                        onOpenHelp = onOpenHelp,
                        onOpenWiki = onOpenWiki,
                        onOpenAbout = onOpenAbout,
                        onOpenPresetLibrary = onOpenPresetLibrary,
                        onToggleLowPower = onToggleLowPower,
                        onPanicAudio = onPanicAudio
                    )
                }
            }
        }

        if (isWide) {
            AnimatedVisibility(
                visible = visible,
                enter = slideInHorizontally(initialOffsetX = { it }) + fadeIn(),
                exit = slideOutHorizontally(targetOffsetX = { it }) + fadeOut(),
                modifier = Modifier.align(Alignment.CenterEnd)
            ) {
                menuContent()
            }
        } else {
            AnimatedVisibility(
                visible = visible,
                enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
                exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
                modifier = Modifier.align(Alignment.BottomCenter)
            ) {
                menuContent()
            }
        }
    }
}

@Composable
fun SmartFloatingTriggerButton(
    hasPendingProposal: Boolean,
    hasAudioAlert: Boolean,
    menuOpen: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalStudioPalette.current
    Box(modifier = modifier) {
        Box(
            modifier = Modifier
                .size(54.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(
                    if (menuOpen) {
                        Brush.linearGradient(listOf(palette.primary, palette.secondary))
                    } else {
                        Brush.linearGradient(listOf(palette.console, palette.surfaceElevated))
                    }
                )
                .border(
                    width = 1.8.dp,
                    brush = Brush.linearGradient(
                        if (hasAudioAlert) listOf(palette.danger, palette.secondary)
                        else listOf(palette.primary, palette.secondary)
                    ),
                    shape = RoundedCornerShape(16.dp)
                )
                .clickable(onClick = onClick)
                .testTag("ai_fab_button"),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (menuOpen) Icons.Filled.Close else Icons.Filled.AutoAwesome,
                contentDescription = if (menuOpen) "Fermer le menu intelligent IA" else "Ouvrir le menu intelligent IA",
                tint = if (menuOpen) palette.background else palette.primary,
                modifier = Modifier.size(24.dp)
            )
        }
        if (!menuOpen && (hasPendingProposal || hasAudioAlert)) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(13.dp)
                    .clip(CircleShape)
                    .background(if (hasAudioAlert) palette.danger else palette.secondary)
                    .border(2.dp, palette.background, CircleShape)
            )
        }
    }
}
