package com.example.pulseforge.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BatterySaver
import androidx.compose.material.icons.filled.BluetoothAudio
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Healing
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Piano
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Tune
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
import androidx.compose.ui.graphics.vector.ImageVector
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
import com.example.pulseforge.audio.StudioPresets
import com.example.pulseforge.providers.AiRoutingMode
import com.example.ui.theme.LocalStudioPalette
import com.example.ui.theme.StudioThemePreset
import com.example.ui.theme.paletteForTheme
import kotlin.math.roundToInt

/**
 * Adaptive Intelligent Floating AI Menu overlay.
 *
 * - Landscape (`maxWidth >= 560.dp`): docks cleanly as a floating right-side console drawer so
 *   the left workspace remains visible.
 * - Portrait (`maxWidth < 560.dp`): expands as a smooth bottom sheet with quick thumb access.
 */
@OptIn(ExperimentalLayoutApi::class)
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

        // Dimmed backdrop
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
                    // Header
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
                            modifier = Modifier.testTag("smart_menu_close_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "Fermer le menu intelligent",
                                tint = palette.textSecondary
                            )
                        }
                    }

                    // Instant AI Prompt Box + smart contextual suggestion chips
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

                    if (contextualSuggestions.isNotEmpty()) {
                        val firstSug = contextualSuggestions.first()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(palette.primary.copy(alpha = 0.10f))
                                .border(1.dp, palette.primary.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                                .clickable {
                                    onTriggerSuggestion(firstSug)
                                    onDismiss()
                                }
                                .padding(horizontal = 10.dp, vertical = 7.dp)
                                .testTag("smart_contextual_suggestion"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Filled.Lightbulb, contentDescription = null, tint = palette.primary, modifier = Modifier.size(16.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${firstSug.title} (${firstSug.badge})",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = palette.primary,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = firstSug.subtitle,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = palette.textSecondary,
                                        fontSize = 10.sp
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    val baseSuggestions = remember(activeTabId, bpm) {
                        val targetBpm = bpm.roundToInt()
                        when (activeTabId) {
                            "mixer" -> listOf(
                                "Équilibre le mixeur" to "Équilibre les volumes et panoramiques des canaux batterie selon les crêtes",
                                "Basse plus chaude" to "Ajoute une ligne de basse groovy qui suit les accords du morceau",
                                "Mix Club & Sub" to "Fais un beat trap percutant à 140 BPM avec charlestons rapides et basse 808"
                            )
                            "score" -> listOf(
                                "Mélodie Hijaz" to "Crée une mélodie accrocheuse sur le pattern actif",
                                "Progression d'accords" to "Ajoute une progression d'accords expressive",
                                "Basse groovy" to "Ajoute une ligne de basse groovy qui suit les accords du morceau"
                            )
                            "auto" -> listOf(
                                "Build + Drop" to "Crée un build-up + coupure avant drop avec automation filtre",
                                "Courbe filtre" to "Ajoute des courbes d'automation expressives de filtre sur la mesure",
                                "Fill dynamique" to "Ajoute un fill dynamique de fin de mesure"
                            )
                            else -> listOf(
                                "Raï 100 BPM" to "Fais un beat raï à 100 BPM avec une basse qui répond en gamme Hijaz",
                                "Rolls hats" to "Ajoute des roulements rapides de charlestons et ghost notes subtiles",
                                "Variation ($targetBpm BPM)" to "Propose une variation rythmique subtile sans changer le tempo",
                                "Auto-Mix" to "Équilibre les volumes et panoramiques des canaux batterie selon les crêtes"
                            )
                        }
                    }
                    val trimmedPrompt = promptText.trim()
                    val filteredSuggestions = if (trimmedPrompt.isEmpty()) {
                        baseSuggestions
                    } else {
                        baseSuggestions.filter { (lbl, p) ->
                            lbl.contains(trimmedPrompt, ignoreCase = true) ||
                                p.contains(trimmedPrompt, ignoreCase = true)
                        }.ifEmpty { baseSuggestions.take(2) }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        filteredSuggestions.forEach { (chipLabel, chipPrompt) ->
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .height(48.dp)
                                    .padding(vertical = 7.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(palette.primary.copy(alpha = 0.12f))
                                    .border(1.dp, palette.primary.copy(alpha = 0.45f), RoundedCornerShape(999.dp))
                                    .clickable {
                                        onSendAiPrompt(chipPrompt)
                                        promptText = ""
                                        onDismiss()
                                    }
                                    .padding(horizontal = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "✦ $chipLabel",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = palette.primary,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    if (hasPendingAiProposal) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(palette.secondary.copy(alpha = 0.16f))
                                .border(1.dp, palette.secondary, RoundedCornerShape(10.dp))
                                .clickable {
                                    onOpenAiTab()
                                    onDismiss()
                                }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = palette.secondary, modifier = Modifier.size(16.dp))
                            Text(
                                text = "Proposition IA prête — toucher pour prévisualiser & appliquer",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = palette.secondary,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                        }
                    }

                    // Smart Audio Auto-Heal Banner when underruns occur or Bluetooth runs Low Latency
                    val needsAudioHeal = telemetry.underrunCount > 0 || (telemetry.isBluetoothOutput && !telemetry.stableBufferMode)
                    if (needsAudioHeal) {
                        val reasonText = when {
                            telemetry.underrunCount > 0 && telemetry.isBluetoothOutput ->
                                "${telemetry.underrunCount} décrochage(s) sur Bluetooth — activer Stable"
                            telemetry.underrunCount > 0 ->
                                "${telemetry.underrunCount} décrochage(s) audio — stabiliser le moteur"
                            else ->
                                "Sortie Bluetooth détectée — mode Stable recommandé"
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(palette.danger.copy(alpha = 0.14f))
                                .border(1.dp, palette.danger.copy(alpha = 0.8f), RoundedCornerShape(10.dp))
                                .clickable { onAutoHealAudio() }
                                .padding(horizontal = 10.dp, vertical = 8.dp)
                                .testTag("smart_audio_auto_heal_banner"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Healing,
                                contentDescription = "Optimiser le moteur audio",
                                tint = palette.danger,
                                modifier = Modifier.size(18.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Auto-réparation audio (1 tap)",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = palette.danger,
                                        fontWeight = FontWeight.Bold
                                    )
                                )
                                Text(
                                    text = reasonText,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = palette.textSecondary,
                                        fontSize = 10.sp
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = "Corriger",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = palette.positive,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                        }
                    }

                    // Contextual actions for active tab
                    if (contextualActions.isNotEmpty()) {
                        MenuSectionTitle("ACTIONS POUR $activeTabLabel", Icons.Filled.Bolt, palette.secondary)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            contextualActions.take(6).forEach { item ->
                                val accent = if (item.accentSecondary) palette.secondary else palette.primary
                                Box(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .height(48.dp)
                                        .padding(vertical = 5.dp)
                                        .clip(RoundedCornerShape(9.dp))
                                        .background(accent.copy(alpha = 0.13f))
                                        .border(1.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(9.dp))
                                        .clickable {
                                            item.onExecute()
                                            onDismiss()
                                        }
                                        .padding(horizontal = 10.dp)
                                        .testTag("smart_ctx_${item.id}"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = item.label,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            color = palette.textPrimary,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }

                    // Quick AI Styles & Generators
                    if (aiQuickActions.isNotEmpty()) {
                        MenuSectionTitle("STYLES & GÉNÉRATEURS IA", Icons.Filled.AutoAwesome, palette.primary)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            aiQuickActions.forEach { action ->
                                Row(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .height(48.dp)
                                        .padding(vertical = 5.dp)
                                        .clip(RoundedCornerShape(9.dp))
                                        .background(palette.surfaceElevated)
                                        .border(1.dp, palette.primary.copy(alpha = 0.5f), RoundedCornerShape(9.dp))
                                        .clickable {
                                            onTriggerQuickAction(action)
                                            onDismiss()
                                        }
                                        .padding(horizontal = 10.dp)
                                        .testTag("smart_ai_${action.id}"),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.AutoAwesome,
                                        contentDescription = null,
                                        tint = palette.primary,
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

                    // Chained AI recipes (1 Undo)
                    MenuSectionTitle("RECETTES IA CHAÎNÉES (1 UNDO)", Icons.Filled.AutoAwesome, palette.secondary)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        StudioPresets.aiChainPresets.forEach { chain ->
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .height(48.dp)
                                    .padding(vertical = 5.dp)
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(palette.secondary.copy(alpha = 0.14f))
                                    .border(1.dp, palette.secondary.copy(alpha = 0.6f), RoundedCornerShape(9.dp))
                                    .clickable {
                                        onRunChainPreset(chain)
                                        onDismiss()
                                    }
                                    .padding(horizontal = 10.dp)
                                    .testTag("smart_chain_${chain.id}"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "⛓ ${chain.label}",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = palette.secondary,
                                        fontWeight = FontWeight.Bold
                                    )
                                )
                            }
                        }
                    }

                    // 1-tap Mixer Console Presets
                    MenuSectionTitle("PRESETS MIXEUR RAPIDES", Icons.Filled.Tune, palette.primary)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        MixerConsolePreset.entries.forEach { preset ->
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .height(48.dp)
                                    .padding(vertical = 5.dp)
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(palette.surface)
                                    .border(1.dp, palette.primary.copy(alpha = 0.45f), RoundedCornerShape(9.dp))
                                    .clickable {
                                        onApplyMixerPreset(preset)
                                        onDismiss()
                                    }
                                    .padding(horizontal = 10.dp)
                                    .testTag("smart_mixer_${preset.id}"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = preset.label,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = palette.textPrimary,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    // Live Studio Controls: Play/Pause, BPM, Audio Buffer Mode, Compact Toggle
                    MenuSectionTitle("CONTRÔLES RAPIDES STUDIO", Icons.Filled.Speed, palette.primary)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .height(48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (telemetry.isPlaying) palette.secondary else palette.surfaceElevated)
                                .border(1.dp, palette.secondary, RoundedCornerShape(10.dp))
                                .clickable(onClick = onTogglePlayPause)
                                .padding(horizontal = 12.dp)
                                .testTag("smart_play_pause_button"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = if (telemetry.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                contentDescription = if (telemetry.isPlaying) "Pause" else "Lecture",
                                tint = if (telemetry.isPlaying) palette.background else palette.secondary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = if (telemetry.isPlaying) "Pause" else "Lire",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = if (telemetry.isPlaying) palette.background else palette.textPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                        }

                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(palette.surface)
                                .border(1.dp, palette.border, RoundedCornerShape(10.dp)),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            IconButton(onClick = { onAdjustBpm(-2f) }) {
                                Icon(Icons.Filled.Remove, contentDescription = "BPM -2", tint = palette.textPrimary, modifier = Modifier.size(16.dp))
                            }
                            Text(
                                text = "${bpm.roundToInt()} BPM",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    color = palette.primary,
                                    fontWeight = FontWeight.Bold
                                ),
                                maxLines = 1
                            )
                            IconButton(onClick = { onAdjustBpm(2f) }) {
                                Icon(Icons.Filled.Add, contentDescription = "BPM +2", tint = palette.textPrimary, modifier = Modifier.size(16.dp))
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        IconButton(
                            onClick = onUndo,
                            enabled = canUndo,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(palette.surface)
                                .border(1.dp, if (canUndo) palette.border else palette.borderSubtle, RoundedCornerShape(10.dp))
                                .testTag("smart_undo_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Undo,
                                contentDescription = "Annuler (Undo)",
                                tint = if (canUndo) palette.textPrimary else palette.textMuted,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(
                            onClick = onRedo,
                            enabled = canRedo,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(palette.surface)
                                .border(1.dp, if (canRedo) palette.border else palette.borderSubtle, RoundedCornerShape(10.dp))
                                .testTag("smart_redo_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Redo,
                                contentDescription = "Rétablir (Redo)",
                                tint = if (canRedo) palette.textPrimary else palette.textMuted,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(95f, 113f, 124f, 128f, 140f, 145f).forEach { preset ->
                                val isAct = kotlin.math.abs(bpm - preset) < 1f
                                Box(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .height(48.dp)
                                        .padding(vertical = 6.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (isAct) palette.primary else palette.surface)
                                        .border(1.dp, if (isAct) palette.primary else palette.border, RoundedCornerShape(8.dp))
                                        .clickable { onSetBpmPreset(preset) }
                                        .padding(horizontal = 10.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "${preset.toInt()}",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            color = if (isAct) palette.background else palette.textPrimary,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }

                    // Audio stability + Workspace Focus mode pills
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val stable = telemetry.stableBufferMode
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (stable) palette.positive.copy(alpha = 0.16f) else palette.surface)
                                .border(1.dp, if (stable) palette.positive else palette.border, RoundedCornerShape(10.dp))
                                .clickable { onSelectStableMode(!stable) }
                                .padding(horizontal = 8.dp)
                                .testTag("smart_audio_mode_toggle"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = if (telemetry.isBluetoothOutput) Icons.Filled.BluetoothAudio else Icons.Filled.GraphicEq,
                                contentDescription = "Mode audio",
                                tint = if (stable) palette.positive else palette.secondary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = if (stable) "Audio Stable" else "Basse latence",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = if (stable) palette.positive else palette.textPrimary,
                                    fontWeight = FontWeight.Bold
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (compactWorkspace) palette.primary.copy(alpha = 0.18f) else palette.surface)
                                .border(1.dp, if (compactWorkspace) palette.primary else palette.border, RoundedCornerShape(10.dp))
                                .clickable { onToggleCompactWorkspace() }
                                .padding(horizontal = 8.dp)
                                .testTag("smart_compact_toggle"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = if (compactWorkspace) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen,
                                contentDescription = "Mode confort",
                                tint = if (compactWorkspace) palette.primary else palette.textSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = if (compactWorkspace) "Barre masquée" else "Mode confort",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = if (compactWorkspace) palette.primary else palette.textPrimary,
                                    fontWeight = FontWeight.Bold
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    // Studio themes color swatches
                    MenuSectionTitle("THÈME STUDIO (${StudioThemePreset.entries.size})", Icons.Filled.Palette, palette.secondary)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        StudioThemePreset.entries.forEach { preset ->
                            val p = paletteForTheme(preset)
                            val selected = preset == activeTheme
                            Row(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .height(48.dp)
                                    .padding(vertical = 5.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (selected) p.primary.copy(alpha = 0.22f) else palette.surface)
                                    .border(
                                        width = if (selected) 2.dp else 1.dp,
                                        color = if (selected) p.primary else palette.border,
                                        shape = RoundedCornerShape(10.dp)
                                    )
                                    .clickable { onSelectTheme(preset) }
                                    .padding(horizontal = 10.dp)
                                    .testTag("smart_theme_${preset.id}"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Box(Modifier.size(10.dp).clip(CircleShape).background(p.primary))
                                Box(Modifier.size(10.dp).clip(CircleShape).background(p.secondary))
                                Text(
                                    text = preset.label,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = if (selected) p.primary else palette.textPrimary,
                                        fontWeight = FontWeight.Bold
                                    )
                                )
                            }
                        }
                    }

                    // Quick tab palette jump
                    MenuSectionTitle("ALLER À L'ONGLET", Icons.Filled.GridView, palette.primary)
                    val quickTabs = listOf(
                        "rack" to "Rack",
                        "mixer" to "Mixeur",
                        "samples" to "Samples",
                        "auto" to "Auto",
                        "live" to "Live",
                        "score" to "Partition",
                        "mastering" to "Mastering",
                        "ai" to "IA",
                        "providers" to "Fournisseurs"
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        quickTabs.forEach { (tabId, tabLabel) ->
                            val isActiveTab = tabId == activeTabId
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .height(48.dp)
                                    .padding(vertical = 6.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (isActiveTab) palette.primary.copy(alpha = 0.22f) else palette.surface)
                                    .border(
                                        1.dp,
                                        if (isActiveTab) palette.primary else palette.border,
                                        RoundedCornerShape(8.dp)
                                    )
                                    .clickable {
                                        onNavigateTab(tabId)
                                        onDismiss()
                                    }
                                    .padding(horizontal = 10.dp)
                                    .testTag("smart_tab_$tabId"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = tabLabel,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = if (isActiveTab) palette.primary else palette.textPrimary,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    // Direct Utility Jumps
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        SmartToolChip("Sauver", Icons.Filled.Save, palette.positive) {
                            onSaveNow(); onDismiss()
                        }
                        SmartToolChip("Presets", Icons.Filled.LibraryMusic, palette.secondary) {
                            onDismiss(); onOpenPresetLibrary()
                        }
                        SmartToolChip("Diag & 5 min", Icons.Filled.GraphicEq, palette.positive) {
                            onDismiss(); onOpenDiagnostic()
                        }
                        SmartToolChip("Exporter", Icons.Filled.Download, palette.secondary) {
                            onDismiss(); onOpenExport()
                        }
                        SmartToolChip("MIDI", Icons.Filled.Piano, palette.primary) {
                            onDismiss(); onOpenMidi()
                        }
                        SmartToolChip("Chat IA", Icons.Filled.AutoAwesome, palette.primary) {
                            onDismiss(); onOpenAiTab()
                        }
                        SmartToolChip("Fournisseurs", Icons.Filled.Hub, palette.textSecondary) {
                            onDismiss(); onOpenProvidersTab()
                        }
                        SmartToolChip("Wiki IA", Icons.Filled.MenuBook, palette.secondary) {
                            onDismiss(); onOpenWiki()
                        }
                        SmartToolChip("À propos MFTH", Icons.Filled.Info, palette.primary) {
                            onDismiss(); onOpenAbout()
                        }
                        SmartToolChip(
                            label = if (lowPowerMode) "Éco ON" else "Éco OFF",
                            icon = Icons.Filled.BatterySaver,
                            tint = if (lowPowerMode) palette.positive else palette.textSecondary
                        ) {
                            onToggleLowPower(!lowPowerMode)
                        }
                        SmartToolChip("Aide", Icons.AutoMirrored.Filled.HelpOutline, palette.secondary) {
                            onDismiss(); onOpenHelp()
                        }
                        SmartToolChip("Panic Audio", Icons.Filled.PowerSettingsNew, palette.danger) {
                            onPanicAudio(); onDismiss()
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))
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

@Composable
private fun MenuSectionTitle(title: String, icon: ImageVector, color: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(13.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall.copy(
                color = color,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.7.sp,
                fontSize = 10.sp
            )
        )
    }
}

@Composable
private fun SmartToolChip(
    label: String,
    icon: ImageVector,
    tint: Color,
    onClick: () -> Unit
) {
    val palette = LocalStudioPalette.current
    Row(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .height(48.dp)
            .padding(vertical = 5.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(palette.surface)
            .border(1.dp, tint.copy(alpha = 0.55f), RoundedCornerShape(9.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(15.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                color = palette.textPrimary,
                fontWeight = FontWeight.Bold
            ),
            maxLines = 1
        )
    }
}
