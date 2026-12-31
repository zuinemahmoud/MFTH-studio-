package com.example.pulseforge.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Healing
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.pulseforge.ai.ContextualAiSuggestion
import com.example.pulseforge.ai.QuickActionDef
import com.example.pulseforge.audio.AiChainPreset
import com.example.pulseforge.audio.AudioTelemetrySnapshot
import com.example.pulseforge.audio.MixerConsolePreset
import com.example.pulseforge.audio.StudioPresets
import com.example.ui.theme.LocalStudioPalette
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ColumnScope.FloatingSmartMenuSuggestionsAndActionsSection(
    activeTabId: String,
    activeTabLabel: String,
    bpm: Float,
    promptText: String,
    telemetry: AudioTelemetrySnapshot,
    hasPendingAiProposal: Boolean,
    contextualSuggestions: List<ContextualAiSuggestion>,
    contextualActions: List<ContextualActionItem>,
    aiQuickActions: List<QuickActionDef>,
    onTriggerSuggestion: (ContextualAiSuggestion) -> Unit,
    onSendAiPrompt: (String) -> Unit,
    onClearPrompt: () -> Unit,
    onOpenAiTab: () -> Unit,
    onAutoHealAudio: () -> Unit,
    onTriggerQuickAction: (QuickActionDef) -> Unit,
    onRunChainPreset: (AiChainPreset) -> Unit,
    onApplyMixerPreset: (MixerConsolePreset) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalStudioPalette.current

    if (contextualSuggestions.isNotEmpty()) {
        val firstSug = contextualSuggestions.first()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(10.dp))
                .background(palette.primary.copy(alpha = 0.10f))
                .border(1.dp, palette.primary.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                .clickable {
                    onTriggerSuggestion(firstSug)
                    onDismiss()
                }
                .padding(horizontal = 10.dp, vertical = 10.dp)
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
                    .height(48.dp)
                    .clickable {
                        onSendAiPrompt(chipPrompt)
                        onClearPrompt()
                        onDismiss()
                    }
                    .padding(vertical = 7.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(palette.primary.copy(alpha = 0.12f))
                    .border(1.dp, palette.primary.copy(alpha = 0.45f), RoundedCornerShape(999.dp))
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
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(10.dp))
                .background(palette.secondary.copy(alpha = 0.16f))
                .border(1.dp, palette.secondary, RoundedCornerShape(10.dp))
                .clickable {
                    onOpenAiTab()
                    onDismiss()
                }
                .padding(horizontal = 10.dp, vertical = 10.dp),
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
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(10.dp))
                .background(palette.danger.copy(alpha = 0.14f))
                .border(1.dp, palette.danger.copy(alpha = 0.8f), RoundedCornerShape(10.dp))
                .clickable { onAutoHealAudio() }
                .padding(horizontal = 10.dp, vertical = 10.dp)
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
                    Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = palette.primary, modifier = Modifier.size(13.dp))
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
}
