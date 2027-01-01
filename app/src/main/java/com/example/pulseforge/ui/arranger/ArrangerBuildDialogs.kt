package com.example.pulseforge.ui.arranger

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.example.pulseforge.ai.ArrangerAiPlan
import com.example.pulseforge.ai.ArrangerAiPlanner
import com.example.pulseforge.model.ArrangerGenerator
import com.example.pulseforge.model.ArrangerTemplateKind
import com.example.pulseforge.model.ArrangerTransitionSuggestion
import com.example.pulseforge.model.GeneratedArrangementPreview
import com.example.pulseforge.model.PulseForgeProject
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalStudioPalette

@Composable
fun BuildSongDialog(
    project: PulseForgeProject,
    onDismiss: () -> Unit,
    onApplyPreview: (GeneratedArrangementPreview) -> Unit
) {
    val palette = LocalStudioPalette.current
    var selectedTab by remember { mutableIntStateOf(0) }
    var selectedTemplate by remember { mutableStateOf(ArrangerTemplateKind.DEEP_HOUSE) }
    var selectedPatternId by remember(project.patterns) { mutableStateOf(project.activePattern.id) }

    val preview = remember(project, selectedTemplate, selectedTab, selectedPatternId) {
        ArrangerGenerator.buildFromTemplate(
            project = project,
            template = selectedTemplate,
            sourcePatternId = if (selectedTab == 1) selectedPatternId else null
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.console,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Filled.AutoFixHigh, null, tint = palette.primary, modifier = Modifier.size(22.dp))
                Text("Construire le morceau", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                TabRow(
                    selectedTabIndex = selectedTab,
                    containerColor = palette.surface,
                    indicator = { tabPositions ->
                        TabRowDefaults.SecondaryIndicator(Modifier.tabIndicatorOffset(tabPositions[selectedTab]), color = palette.primary)
                    }
                ) {
                    Tab(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        text = { Text("Modèles", style = MaterialTheme.typography.labelSmall) },
                        modifier = Modifier.testTag("build_tab_templates")
                    )
                    Tab(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        text = { Text("Boucle → Morceau", style = MaterialTheme.typography.labelSmall) },
                        modifier = Modifier.testTag("build_tab_loop_to_song")
                    )
                }

                if (selectedTab == 1) {
                    Text("Boucle de départ :", style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        project.patterns.forEach { pat ->
                            val active = pat.id == selectedPatternId
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (active) palette.secondary.copy(alpha = 0.25f) else palette.surface)
                                    .border(1.dp, if (active) palette.secondary else palette.borderSubtle, RoundedCornerShape(6.dp))
                                    .clickable { selectedPatternId = pat.id }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text(pat.name, style = MaterialTheme.typography.labelSmall, color = if (active) palette.secondary else palette.textPrimary)
                            }
                        }
                    }
                }

                Text("Style de structure :", style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ArrangerTemplateKind.entries.forEach { tpl ->
                        val active = tpl == selectedTemplate
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (active) palette.primary.copy(alpha = 0.25f) else palette.surface)
                                .border(1.dp, if (active) palette.primary else palette.borderSubtle, RoundedCornerShape(8.dp))
                                .clickable { selectedTemplate = tpl }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                                .testTag("template_chip_${tpl.name.lowercase()}")
                        ) {
                            Text(
                                text = tpl.label,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = if (active) palette.primary else palette.textPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                        }
                    }
                }

                // Live Preview Card before applying
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = palette.surface,
                    modifier = Modifier.fillMaxWidth().border(1.dp, palette.borderSubtle, RoundedCornerShape(8.dp))
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(preview.title, style = MaterialTheme.typography.labelLarge, color = palette.textPrimary, fontWeight = FontWeight.Bold)
                        Text(preview.summary, style = MaterialTheme.typography.labelSmall, color = palette.textSecondary, fontFamily = JetBrainsMonoFontFamily)
                        if (preview.sections.isNotEmpty()) {
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                preview.sections.forEach { sec ->
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(Color(sec.colorHex).copy(alpha = 0.28f))
                                            .border(1.dp, Color(sec.colorHex), RoundedCornerShape(4.dp))
                                            .padding(horizontal = 6.dp, vertical = 3.dp)
                                    ) {
                                        Text("${sec.name} (${sec.lengthBars}m)", style = MaterialTheme.typography.labelSmall.copy(color = palette.textPrimary, fontSize = 9.sp))
                                    }
                                }
                            }
                        }
                        Text(
                            "Vos patterns et sons d'origine ne sont jamais modifiés (annulable).",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.textMuted,
                            fontSize = 10.sp
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onApplyPreview(preview)
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = palette.primary),
                modifier = Modifier.testTag("build_song_apply_button")
            ) {
                Text("Valider & Appliquer", color = palette.background, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler", color = palette.textSecondary) } }
    )
}

@Composable
fun TransitionsDialog(
    suggestions: List<ArrangerTransitionSuggestion>,
    onDismiss: () -> Unit,
    onApplyTransition: (ArrangerTransitionSuggestion) -> Unit
) {
    val palette = LocalStudioPalette.current

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.console,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Filled.GraphicEq, null, tint = palette.secondary, modifier = Modifier.size(22.dp))
                Text("Transitions suggérées", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
            }
        },
        text = {
            if (suggestions.isEmpty()) {
                Text(
                    "Ajoutez d'abord des sections (Intro, Montée, Refrain, Outro) pour recevoir des suggestions de fills, montées, crash et fondus.",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "Touchez uniquement celles que vous souhaitez appliquer (jamais imposées, toutes annulables).",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textMuted
                    )
                    LazyColumn(modifier = Modifier.heightIn(max = 280.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(suggestions, key = { it.id }) { s ->
                            val col = Color(s.kind.colorHex)
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = palette.surface,
                                modifier = Modifier.fillMaxWidth().border(1.dp, palette.borderSubtle, RoundedCornerShape(8.dp))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .clip(RoundedCornerShape(3.dp))
                                            .background(col)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(s.title, style = MaterialTheme.typography.bodySmall, color = palette.textPrimary, fontWeight = FontWeight.Bold)
                                        Text(s.detail, style = MaterialTheme.typography.labelSmall, color = palette.textSecondary, fontSize = 10.sp)
                                    }
                                    OutlinedButton(
                                        onClick = { onApplyTransition(s) },
                                        modifier = Modifier.testTag("transition_apply_${s.id}")
                                    ) {
                                        Text("Ajouter", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Fermer", color = palette.textSecondary) } }
    )
}

@Composable
fun ArrangerAiCommandDialog(
    project: PulseForgeProject,
    onDismiss: () -> Unit,
    onExecutePlan: (ArrangerAiPlan) -> Unit
) {
    val palette = LocalStudioPalette.current
    var promptText by remember { mutableStateOf("") }
    var currentPlan by remember { mutableStateOf<ArrangerAiPlan?>(null) }
    var errorText by remember { mutableStateOf<String?>(null) }

    fun previewPrompt(text: String) {
        promptText = text
        ArrangerAiPlanner.plan(project, text).fold(
            onSuccess = {
                currentPlan = it
                errorText = null
            },
            onFailure = {
                currentPlan = null
                errorText = it.message
            }
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.console,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Filled.AutoAwesome, null, tint = palette.primary, modifier = Modifier.size(22.dp))
                Text("Commandes IA Arrangeur", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = promptText,
                    onValueChange = {
                        promptText = it
                        errorText = null
                    },
                    label = { Text("Ex. ajoute un break de 8 mesures avant le dernier refrain") },
                    singleLine = false,
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth().testTag("arranger_ai_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ArrangerAiPlanner.quickPrompts.forEach { q ->
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = palette.surface,
                            modifier = Modifier
                                .border(1.dp, palette.borderSubtle, RoundedCornerShape(6.dp))
                                .clickable { previewPrompt(q) }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Filled.Bolt, null, tint = palette.secondary, modifier = Modifier.size(12.dp))
                                Text(q, style = MaterialTheme.typography.labelSmall, color = palette.textPrimary, fontSize = 10.sp)
                            }
                        }
                    }
                }

                Button(
                    onClick = { previewPrompt(promptText) },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.secondary),
                    modifier = Modifier.fillMaxWidth().testTag("arranger_ai_preview_button")
                ) {
                    Text("Prévisualiser la modification", color = palette.background, fontWeight = FontWeight.Bold)
                }

                if (!errorText.isNullOrBlank()) {
                    Text(errorText.orEmpty(), style = MaterialTheme.typography.labelSmall, color = palette.danger)
                }

                currentPlan?.let { plan ->
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = palette.primary.copy(alpha = 0.14f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, palette.primary, RoundedCornerShape(8.dp))
                            .testTag("arranger_ai_preview_card")
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Filled.CheckCircle, null, tint = palette.primary, modifier = Modifier.size(16.dp))
                                Text("Aperçu : ${plan.title}", style = MaterialTheme.typography.labelLarge, color = palette.textPrimary, fontWeight = FontWeight.Bold)
                            }
                            plan.details.forEach { d ->
                                Text("• $d", style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val plan = currentPlan ?: return@Button
                    onExecutePlan(plan)
                    onDismiss()
                },
                enabled = currentPlan != null,
                colors = ButtonDefaults.buttonColors(containerColor = palette.primary),
                modifier = Modifier.testTag("arranger_ai_confirm_button")
            ) {
                Text("Valider & Appliquer", color = palette.background, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler", color = palette.textSecondary) } }
    )
}
