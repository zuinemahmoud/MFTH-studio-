package com.example.pulseforge.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Piano
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.pulseforge.ai.QuickActionDef
import com.example.pulseforge.ai.QuickActionKind
import com.example.pulseforge.ai.QuickActionsRegistry
import com.example.pulseforge.audio.AiChainPreset
import com.example.pulseforge.audio.StudioPresets
import com.example.ui.theme.LocalStudioPalette
import com.example.ui.theme.StudioThemePreset
import com.example.ui.theme.paletteForTheme

data class QuickNavTarget(
    val id: String,
    val label: String,
    val icon: ImageVector
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QuickAccessHubDialog(
    activeTheme: StudioThemePreset,
    bpm: Float,
    onSelectTheme: (StudioThemePreset) -> Unit,
    onSetBpmPreset: (Float) -> Unit,
    onTriggerQuickAction: (QuickActionDef) -> Unit,
    onRunChainPreset: (AiChainPreset) -> Unit = {},
    onNavigateTab: (String) -> Unit,
    onOpenExport: () -> Unit,
    onOpenMidi: () -> Unit,
    onOpenDiagnostic: () -> Unit,
    onOpenHelp: () -> Unit,
    onOpenWiki: () -> Unit = {},
    onOpenAbout: () -> Unit = {},
    onOpenPresetLibrary: () -> Unit = {},
    onPanicAudio: () -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalStudioPalette.current
    val localActions = QuickActionsRegistry.allActions.filter { it.kind == QuickActionKind.LOCAL }
    val navTargets = listOf(
        QuickNavTarget("rack", "Rack", Icons.Filled.GridView),
        QuickNavTarget("mixer", "Mixeur", Icons.Filled.Tune),
        QuickNavTarget("samples", "Samples (60)", Icons.Filled.AudioFile),
        QuickNavTarget("auto", "Auto", Icons.Filled.Timeline),
        QuickNavTarget("live", "Live", Icons.Filled.Bolt),
        QuickNavTarget("score", "Partition", Icons.Filled.MusicNote),
        QuickNavTarget("mastering", "Mastering", Icons.Filled.GraphicEq),
        QuickNavTarget("ai", "IA", Icons.Filled.AutoAwesome),
        QuickNavTarget("providers", "Fournisseurs", Icons.Filled.Hub)
    )
    val bpmPresets = listOf(82f, 95f, 100f, 113f, 124f, 128f, 140f, 145f)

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
                shape = RoundedCornerShape(18.dp),
                color = palette.console,
                modifier = Modifier
                    .fillMaxWidth(0.95f)
                    .widthIn(max = 780.dp)
                    .heightIn(max = maxH)
                    .border(
                        1.5.dp,
                        Brush.linearGradient(listOf(palette.primary, palette.secondary)),
                        RoundedCornerShape(18.dp)
                    )
            ) {
                Column(
                    modifier = Modifier
                        .padding(14.dp)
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
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(palette.primary.copy(alpha = 0.18f))
                                .border(1.dp, palette.primary, RoundedCornerShape(10.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Bolt,
                                contentDescription = null,
                                tint = palette.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column {
                            Text(
                                text = "Accès rapide & Outils",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    color = palette.textPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                            Text(
                                text = "Thèmes, tempo, actions 1-tap & navigation",
                                style = MaterialTheme.typography.labelSmall.copy(color = palette.textMuted)
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = {
                                onDismiss()
                                onOpenHelp()
                            },
                            modifier = Modifier.testTag("quick_hub_help_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.HelpOutline,
                                contentDescription = "Aide rapide",
                                tint = palette.secondary
                            )
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("quick_hub_close_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "Fermer",
                                tint = palette.textSecondary
                            )
                        }
                    }
                }

                // Theme picker
                SectionLabel("THÈME STUDIO", Icons.Filled.Palette, palette.secondary)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StudioThemePreset.entries.forEach { preset ->
                        val p = paletteForTheme(preset)
                        val selected = preset == activeTheme
                        Row(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .height(48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (selected) p.primary.copy(alpha = 0.22f) else palette.surface)
                                .border(
                                    width = if (selected) 2.dp else 1.dp,
                                    color = if (selected) p.primary else palette.border,
                                    shape = RoundedCornerShape(10.dp)
                                )
                                .clickable { onSelectTheme(preset) }
                                .padding(horizontal = 12.dp)
                                .testTag("theme_preset_${preset.id}"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                Box(Modifier.size(10.dp).clip(CircleShape).background(p.primary))
                                Box(Modifier.size(10.dp).clip(CircleShape).background(p.secondary))
                            }
                            Column {
                                Text(
                                    text = preset.label,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        color = if (selected) p.primary else palette.textPrimary,
                                        fontWeight = FontWeight.Bold
                                    )
                                )
                                Text(
                                    text = preset.description,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = palette.textMuted,
                                        fontSize = 9.sp
                                    )
                                )
                            }
                        }
                    }
                }

                // BPM quick presets
                SectionLabel("TEMPO RAPIDE (${bpm.toInt()} BPM)", Icons.Filled.Speed, palette.primary)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    bpmPresets.forEach { presetBpm ->
                        val active = kotlin.math.abs(bpm - presetBpm) < 1f
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .height(48.dp)
                                .padding(vertical = 4.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (active) palette.secondary else palette.surface)
                                .border(
                                    1.dp,
                                    if (active) palette.secondary else palette.border,
                                    RoundedCornerShape(8.dp)
                                )
                                .clickable { onSetBpmPreset(presetBpm) }
                                .padding(horizontal = 12.dp)
                                .testTag("bpm_preset_${presetBpm.toInt()}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "${presetBpm.toInt()}",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    color = if (active) palette.background else palette.textPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                        }
                    }
                }

                // Instant local quick actions
                SectionLabel("ACTIONS RAPIDES (1 TAP · ANNULABLES)", Icons.Filled.Bolt, palette.secondary)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    localActions.forEach { action ->
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .height(48.dp)
                                .padding(vertical = 4.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(palette.surfaceElevated)
                                .border(1.dp, palette.secondary.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                                .clickable {
                                    onTriggerQuickAction(action)
                                    onDismiss()
                                }
                                .padding(horizontal = 10.dp)
                                .testTag("hub_qa_${action.id}"),
                            contentAlignment = Alignment.Center
                        ) {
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

                // Chained AI recipes (1-click multi-step workflows)
                SectionLabel("RECETTES IA CHAÎNÉES (1 UNDO)", Icons.Filled.AutoAwesome, palette.primary)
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
                                .padding(vertical = 4.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(palette.primary.copy(alpha = 0.14f))
                                .border(1.dp, palette.primary.copy(alpha = 0.65f), RoundedCornerShape(8.dp))
                                .clickable {
                                    onRunChainPreset(chain)
                                    onDismiss()
                                }
                                .padding(horizontal = 10.dp)
                                .testTag("hub_chain_${chain.id}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "⛓ ${chain.label}",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = palette.primary,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                        }
                    }
                }

                // Quick Navigation
                SectionLabel("NAVIGATION RAPIDE", Icons.Filled.GridView, palette.primary)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    navTargets.forEach { target ->
                        Row(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .height(48.dp)
                                .padding(vertical = 4.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(palette.surface)
                                .border(1.dp, palette.border, RoundedCornerShape(8.dp))
                                .clickable {
                                    onNavigateTab(target.id)
                                    onDismiss()
                                }
                                .padding(horizontal = 10.dp)
                                .testTag("hub_nav_${target.id}"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = target.icon,
                                contentDescription = target.label,
                                tint = palette.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = target.label,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = palette.textPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                        }
                    }
                }

                // Bottom Utility Actions
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            onDismiss()
                            onOpenExport()
                        },
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp), tint = palette.secondary)
                        Spacer(Modifier.width(4.dp))
                        Text("Export", color = palette.secondary, fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = {
                            onDismiss()
                            onOpenMidi()
                        },
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Icon(Icons.Filled.Piano, contentDescription = null, modifier = Modifier.size(16.dp), tint = palette.primary)
                        Spacer(Modifier.width(4.dp))
                        Text("MIDI", color = palette.primary, fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = {
                            onDismiss()
                            onOpenDiagnostic()
                        },
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Icon(Icons.Filled.GraphicEq, contentDescription = null, modifier = Modifier.size(16.dp), tint = palette.positive)
                        Spacer(Modifier.width(4.dp))
                        Text("Diag", color = palette.positive, fontSize = 12.sp)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            onDismiss()
                            onOpenWiki()
                        },
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Icon(Icons.Filled.MenuBook, contentDescription = null, modifier = Modifier.size(16.dp), tint = palette.secondary)
                        Spacer(Modifier.width(4.dp))
                        Text("Wiki IA", color = palette.secondary, fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = {
                            onDismiss()
                            onOpenAbout()
                        },
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Icon(Icons.Filled.Info, contentDescription = null, modifier = Modifier.size(16.dp), tint = palette.primary)
                        Spacer(Modifier.width(4.dp))
                        Text("À propos MFTH", color = palette.primary, fontSize = 12.sp)
                    }
                }

                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onOpenPresetLibrary()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("hub_preset_library_button")
                ) {
                    Icon(Icons.Filled.LibraryMusic, contentDescription = null, modifier = Modifier.size(16.dp), tint = palette.secondary)
                    Spacer(Modifier.width(6.dp))
                    Text("Bibliothèque de Presets JSON (Favoris & Sauvegarde)", color = palette.secondary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }

                Button(
                    onClick = {
                        onPanicAudio()
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.danger,
                        contentColor = palette.background
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("hub_panic_audio_button")
                ) {
                    Icon(Icons.Filled.PowerSettingsNew, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Panic Audio (couper toutes les voix)", fontWeight = FontWeight.Bold)
                }
                }
            }
        }
    }
}

@Composable
private fun SectionLabel(title: String, icon: ImageVector, color: androidx.compose.ui.graphics.Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(14.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall.copy(
                color = color,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp
            )
        )
    }
}

@Composable
fun QuickHelpDialog(
    onDismiss: () -> Unit,
    onOpenAi: () -> Unit
) {
    val palette = LocalStudioPalette.current
    val tips = listOf(
        "Appui court / long sur un pas" to "Appui court active ou coupe un pas. Appui long ouvre la vélocité (0-127) et la probabilité (0-100 %).",
        "Actions rapides contextuelles" to "Utilisez le bouton « Actions » à droite des onglets pour afficher des raccourcis dédiés à l'onglet actif (Rack, Mixeur, Auto, Partition, IA…).",
        "Rack & Piano Roll en Canvas" to "Grille et tête de lecture dessinées en Canvas pour une fluidité optimale, avec bascule instantanée Piano Roll ↔ Portée.",
        "Mixeur & Automations rapides" to "6 presets Mixeur en 1 tap (Punchy, Chaleureux, Stéréo Large, Club & Sub, Clarté, Neutre) et 5 courbes d'automation génératives.",
        "11 Thèmes studio en direct" to "Touchez le bouton IA ou l’éclair ⚡ pour basculer entre les 11 ambiances, dont Clair Studio haute lisibilité en plein jour.",
        "Assistant IA & Recettes chaînées" to "Filtrez les idées par mot-clé ou lancez une recette chaînée (groove + basse + mix + filtre) annulable en 1 seul Undo.",
        "Diagnostic & Test 5 min" to "Touchez le vumètre pour tester le sinus 440 Hz, choisir Stable / Faible latence et lancer le test de charge de 5 minutes."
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
                shape = RoundedCornerShape(18.dp),
                color = palette.console,
                modifier = Modifier
                    .fillMaxWidth(0.94f)
                    .widthIn(max = 720.dp)
                    .heightIn(max = maxH)
                    .border(1.5.dp, palette.secondary.copy(alpha = 0.7f), RoundedCornerShape(18.dp))
            ) {
                Column(
                    modifier = Modifier
                        .padding(14.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.HelpOutline,
                            contentDescription = null,
                            tint = palette.secondary
                        )
                        Text(
                            text = "Guide rapide PulseForge",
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

                tips.forEach { (title, desc) ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.surface)
                            .border(1.dp, palette.borderSubtle, RoundedCornerShape(10.dp))
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.labelMedium.copy(
                                color = palette.primary,
                                fontWeight = FontWeight.Bold
                            )
                        )
                        Text(
                            text = desc,
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = palette.textSecondary,
                                fontSize = 12.sp
                            )
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            onDismiss()
                            onOpenAi()
                        },
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp), tint = palette.primary)
                        Spacer(Modifier.width(4.dp))
                        Text("Ouvrir l’IA", color = palette.primary)
                    }
                    Button(
                        onClick = onDismiss,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.secondary,
                            contentColor = palette.background
                        ),
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Text("Compris", fontWeight = FontWeight.Bold)
                    }
                }
                }
            }
        }
    }
}
