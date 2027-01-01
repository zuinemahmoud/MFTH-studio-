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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CallSplit
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.pulseforge.model.ArrangerClip
import com.example.pulseforge.model.ArrangerClipKind
import com.example.pulseforge.model.ArrangerSection
import com.example.pulseforge.model.ArrangerTrack
import com.example.pulseforge.model.SectionKind
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalStudioPalette

@Composable
fun ClipContextMenuDialog(
    clip: ArrangerClip,
    track: ArrangerTrack?,
    onDismiss: () -> Unit,
    onOpenStudio: () -> Unit,
    onUnlink: () -> Unit,
    onDuplicate: () -> Unit,
    onSplit: (Int) -> Unit,
    onResize: (Int) -> Unit,
    onMove: (Int) -> Unit,
    onDelete: () -> Unit
) {
    val palette = LocalStudioPalette.current
    var splitBar by remember(clip) { mutableIntStateOf((clip.startBar + clip.lengthBars / 2).coerceIn(clip.startBar + 1, clip.endBar - 1)) }
    val isLinked = clip.linkedGroupId != null || (clip.kind == ArrangerClipKind.PATTERN && clip.patternId != null)

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.console,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier
                        .size(12.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(Color(clip.colorHex ?: track?.colorHex ?: 0xFFFF3366))
                )
                Column {
                    Text(clip.name, style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                    Text(
                        "${clip.kind.label} · M${clip.startBar + 1}–${clip.endBar} (${clip.lengthBars}m)",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textSecondary,
                        fontFamily = JetBrainsMonoFontFamily
                    )
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DialogActionButton(
                    icon = Icons.Filled.OpenInNew,
                    label = "Ouvrir dans le studio (${track?.role?.studioHint ?: "Studio"})",
                    detail = "Modifier le contenu à la source",
                    accent = palette.primary,
                    onClick = {
                        onDismiss()
                        onOpenStudio()
                    },
                    testTag = "clip_action_open_studio"
                )

                if (isLinked) {
                    DialogActionButton(
                        icon = Icons.Filled.LinkOff,
                        label = "Seulement ici (Délier la copie)",
                        detail = "Rend ce bloc indépendant ; vos modifications n'affecteront pas les autres",
                        accent = palette.secondary,
                        onClick = {
                            onDismiss()
                            onUnlink()
                        },
                        testTag = "clip_action_unlink"
                    )
                }

                DialogActionButton(
                    icon = Icons.Filled.ContentCopy,
                    label = "Dupliquer à la suite",
                    detail = "Copie le bloc à la mesure ${clip.endBar + 1}",
                    accent = palette.textPrimary,
                    onClick = {
                        onDismiss()
                        onDuplicate()
                    },
                    testTag = "clip_action_duplicate"
                )

                if (clip.lengthBars > 1) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = palette.surface,
                        modifier = Modifier.fillMaxWidth().border(1.dp, palette.borderSubtle, RoundedCornerShape(8.dp))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Filled.CallSplit, null, tint = palette.primary, modifier = Modifier.size(18.dp))
                                Text("Scinder à M${splitBar + 1}", style = MaterialTheme.typography.labelMedium, color = palette.textPrimary)
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = { if (splitBar > clip.startBar + 1) splitBar-- },
                                    enabled = splitBar > clip.startBar + 1
                                ) { Icon(Icons.Filled.Remove, "-1", tint = palette.textSecondary, modifier = Modifier.size(16.dp)) }
                                IconButton(
                                    onClick = { if (splitBar < clip.endBar - 1) splitBar++ },
                                    enabled = splitBar < clip.endBar - 1
                                ) { Icon(Icons.Filled.Add, "+1", tint = palette.textSecondary, modifier = Modifier.size(16.dp)) }
                                TextButton(onClick = {
                                    onDismiss()
                                    onSplit(splitBar)
                                }, modifier = Modifier.testTag("clip_action_split_confirm")) {
                                    Text("Couper", color = palette.primary, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = palette.surface,
                    modifier = Modifier.fillMaxWidth().border(1.dp, palette.borderSubtle, RoundedCornerShape(8.dp))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text("Déplacer : M${clip.startBar + 1}", style = MaterialTheme.typography.labelSmall, color = palette.textPrimary)
                            Text("Longueur : ${clip.lengthBars}m", style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Pos", style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
                            IconButton(onClick = { onMove((clip.startBar - 1).coerceAtLeast(0)) }) {
                                Icon(Icons.Filled.Remove, "-1m", tint = palette.textPrimary, modifier = Modifier.size(16.dp))
                            }
                            IconButton(onClick = { onMove(clip.startBar + 1) }) {
                                Icon(Icons.Filled.Add, "+1m", tint = palette.textPrimary, modifier = Modifier.size(16.dp))
                            }
                            Text("Étirer", style = MaterialTheme.typography.labelSmall, color = palette.textMuted, modifier = Modifier.padding(start = 4.dp))
                            IconButton(onClick = { onResize((clip.lengthBars - 1).coerceAtLeast(1)) }) {
                                Icon(Icons.Filled.Remove, "-1m", tint = palette.textPrimary, modifier = Modifier.size(16.dp))
                            }
                            IconButton(onClick = { onResize(clip.lengthBars + 1) }) {
                                Icon(Icons.Filled.Add, "+1m", tint = palette.textPrimary, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }

                DialogActionButton(
                    icon = Icons.Filled.Delete,
                    label = "Supprimer le bloc",
                    detail = "Ne détruit jamais le pattern ou le sample d'origine",
                    accent = palette.danger,
                    onClick = {
                        onDismiss()
                        onDelete()
                    },
                    testTag = "clip_action_delete"
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Fermer", color = palette.textSecondary) }
        }
    )
}

@Composable
fun SectionEditorDialog(
    section: ArrangerSection?,
    defaultStartBar: Int,
    onDismiss: () -> Unit,
    onSaveSection: (name: String, kind: SectionKind, startBar: Int, lengthBars: Int) -> Unit,
    onDuplicate: (() -> Unit)? = null,
    onDouble: (() -> Unit)? = null,
    onResizeTo: ((Int) -> Unit)? = null,
    onDelete: ((Boolean) -> Unit)? = null
) {
    val palette = LocalStudioPalette.current
    var name by remember(section) { mutableStateOf(section?.name ?: "Refrain") }
    var selectedKind by remember(section) { mutableStateOf(section?.kind ?: SectionKind.CHORUS) }
    var startBar by remember(section, defaultStartBar) { mutableIntStateOf(section?.startBar ?: defaultStartBar) }
    var lengthBars by remember(section) { mutableIntStateOf(section?.lengthBars ?: 8) }
    var deleteClipsCheckbox by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.console,
        title = {
            Text(
                if (section == null) "Ajouter une section" else "Modifier la section « ${section.name} »",
                color = palette.textPrimary,
                style = MaterialTheme.typography.titleMedium
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(28) },
                    label = { Text("Nom de la section") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("section_name_input")
                )

                Text("Type de section", style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SectionKind.entries.forEach { kind ->
                        val selected = selectedKind == kind
                        val col = Color(kind.colorHex)
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .height(38.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (selected) col.copy(alpha = 0.35f) else palette.surface)
                                .border(1.dp, if (selected) col else palette.borderSubtle, RoundedCornerShape(8.dp))
                                .clickable {
                                    selectedKind = kind
                                    if (name.isBlank() || SectionKind.entries.any { it.label == name }) name = kind.label
                                }
                                .padding(horizontal = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(kind.label, color = if (selected) palette.textPrimary else palette.textSecondary, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        Text("Début : M${startBar + 1}", style = MaterialTheme.typography.labelMedium, color = palette.textPrimary, fontFamily = JetBrainsMonoFontFamily)
                        Text("Durée : ${lengthBars}m", style = MaterialTheme.typography.labelMedium, color = palette.textSecondary, fontFamily = JetBrainsMonoFontFamily)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("M", style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
                        IconButton(onClick = { if (startBar > 0) startBar-- }) { Icon(Icons.Filled.Remove, "-1", tint = palette.textPrimary, modifier = Modifier.size(16.dp)) }
                        IconButton(onClick = { startBar++ }) { Icon(Icons.Filled.Add, "+1", tint = palette.textPrimary, modifier = Modifier.size(16.dp)) }
                        Text("Durée", style = MaterialTheme.typography.labelSmall, color = palette.textMuted, modifier = Modifier.padding(start = 4.dp))
                        IconButton(onClick = { if (lengthBars > 1) lengthBars-- }) { Icon(Icons.Filled.Remove, "-1", tint = palette.textPrimary, modifier = Modifier.size(16.dp)) }
                        IconButton(onClick = { lengthBars++ }) { Icon(Icons.Filled.Add, "+1", tint = palette.textPrimary, modifier = Modifier.size(16.dp)) }
                    }
                }

                if (section != null) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(8, 16, 32).forEach { b ->
                            OutlinedButton(
                                onClick = {
                                    onDismiss()
                                    onResizeTo?.invoke(b)
                                },
                                modifier = Modifier.weight(1f).testTag("section_resize_${b}_btn")
                            ) { Text("${b}m", style = MaterialTheme.typography.labelSmall) }
                        }
                        if (onDouble != null) {
                            OutlinedButton(
                                onClick = {
                                    onDismiss()
                                    onDouble()
                                },
                                modifier = Modifier.weight(1f).testTag("section_double_btn")
                            ) { Text("x2", style = MaterialTheme.typography.labelSmall) }
                        }
                    }

                    if (onDuplicate != null) {
                        DialogActionButton(
                            icon = Icons.Filled.ContentCopy,
                            label = "Dupliquer la section et son contenu",
                            detail = "Insère une copie complète et décale la suite",
                            accent = palette.secondary,
                            onClick = {
                                onDismiss()
                                onDuplicate()
                            },
                            testTag = "section_duplicate_btn"
                        )
                    }

                    if (onDelete != null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = deleteClipsCheckbox,
                                onCheckedChange = { deleteClipsCheckbox = it },
                                colors = CheckboxDefaults.colors(checkedColor = palette.danger)
                            )
                            Text("Supprimer aussi les blocs de la section", style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                        }
                        DialogActionButton(
                            icon = Icons.Filled.Delete,
                            label = "Supprimer la section",
                            detail = if (deleteClipsCheckbox) "Supprime la section et ses blocs" else "Supprime la section et conserve les blocs",
                            accent = palette.danger,
                            onClick = {
                                onDismiss()
                                onDelete(deleteClipsCheckbox)
                            },
                            testTag = "section_delete_btn"
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSaveSection(name, selectedKind, startBar, lengthBars)
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = palette.primary),
                modifier = Modifier.testTag("section_save_confirm")
            ) {
                Text("Enregistrer", color = palette.background, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Annuler", color = palette.textSecondary) }
        }
    )
}

@Composable
fun InsertBarsDialog(
    currentPlayheadBar: Int,
    onDismiss: () -> Unit,
    onInsert: (atBar: Int, barsToInsert: Int) -> Unit
) {
    val palette = LocalStudioPalette.current
    var atBar by remember { mutableIntStateOf(currentPlayheadBar) }
    var barsToInsert by remember { mutableIntStateOf(8) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.console,
        title = { Text("Insérer des mesures (Allonger)", color = palette.textPrimary, style = MaterialTheme.typography.titleMedium) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Insère des mesures vides à l'endroit choisi. Toutes les sections et blocs suivants seront automatiquement décalés vers la droite.",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Point d'insertion : M${atBar + 1}", style = MaterialTheme.typography.labelMedium, color = palette.textPrimary, fontFamily = JetBrainsMonoFontFamily)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { if (atBar > 0) atBar-- }) { Icon(Icons.Filled.Remove, "-1", tint = palette.textPrimary, modifier = Modifier.size(16.dp)) }
                        IconButton(onClick = { atBar++ }) { Icon(Icons.Filled.Add, "+1", tint = palette.textPrimary, modifier = Modifier.size(16.dp)) }
                    }
                }
                Text("Mesures à insérer", style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(2, 4, 8, 16, 32).forEach { b ->
                        val active = barsToInsert == b
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(38.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (active) palette.primary.copy(alpha = 0.28f) else palette.surface)
                                .border(1.dp, if (active) palette.primary else palette.borderSubtle, RoundedCornerShape(8.dp))
                                .clickable { barsToInsert = b },
                            contentAlignment = Alignment.Center
                        ) {
                            Text("${b}m", color = if (active) palette.primary else palette.textPrimary, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onInsert(atBar, barsToInsert)
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = palette.primary),
                modifier = Modifier.testTag("insert_bars_confirm")
            ) {
                Text("Insérer $barsToInsert mesures", color = palette.background, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler", color = palette.textSecondary) } }
    )
}

@Composable
fun BpmAudioNoticeDialog(
    warningMessage: String,
    onDismiss: () -> Unit
) {
    val palette = LocalStudioPalette.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.console,
        icon = { Icon(Icons.Filled.Info, null, tint = palette.primary, modifier = Modifier.size(28.dp)) },
        title = { Text("Avis : Changement de tempo & Prises Audio", color = palette.textPrimary, style = MaterialTheme.typography.titleMedium) },
        text = {
            Text(warningMessage, style = MaterialTheme.typography.bodySmall, color = palette.textPrimary)
        },
        confirmButton = {
            Button(onClick = onDismiss, colors = ButtonDefaults.buttonColors(containerColor = palette.primary)) {
                Text("Compris", color = palette.background, fontWeight = FontWeight.Bold)
            }
        }
    )
}

@Composable
internal fun DialogActionButton(
    icon: ImageVector,
    label: String,
    detail: String,
    accent: Color,
    onClick: () -> Unit,
    testTag: String
) {
    val palette = LocalStudioPalette.current
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = palette.surface,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, palette.borderSubtle, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(icon, null, tint = accent, modifier = Modifier.size(20.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.bodySmall, color = palette.textPrimary, fontWeight = FontWeight.Bold)
                Text(detail, style = MaterialTheme.typography.labelSmall, color = palette.textMuted, fontSize = 10.sp)
            }
        }
    }
}
