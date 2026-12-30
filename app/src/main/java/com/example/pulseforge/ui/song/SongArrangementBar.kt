package com.example.pulseforge.ui.song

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
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.pulseforge.model.PlaybackScope
import com.example.pulseforge.model.PulseForgeProject
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalStudioPalette

/**
 * Pattern management + multi-section Song Mode timeline bar placed at the top of RackScreen.
 */
@Composable
fun SongArrangementBar(
    project: PulseForgeProject,
    activeSongSectionIndex: Int,
    onSelectPattern: (String) -> Unit,
    onDuplicatePattern: () -> Unit,
    onRenamePattern: (patternId: String, newName: String) -> Unit,
    onDeletePattern: (String) -> Unit,
    onSetBarCount: (Int) -> Unit,
    onAddPatternToSong: (String) -> Unit,
    onRemoveSongSection: (Int) -> Unit,
    onMoveSongSection: (fromIndex: Int, toIndex: Int) -> Unit,
    onClearSongArrangement: () -> Unit,
    onTogglePlaybackScope: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalStudioPalette.current
    val activePattern = project.activePattern
    val patternScroll = rememberScrollState()
    val songScroll = rememberScrollState()
    val resolvedSections = remember(project.patterns, project.songArrangement, project.activePatternId) {
        project.resolvedSongPatterns()
    }
    var renameDialogOpen by remember { mutableStateOf(false) }
    var renameDraft by remember(activePattern.id, activePattern.name) { mutableStateOf(activePattern.name) }

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = palette.console.copy(alpha = 0.92f)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, palette.borderSubtle)
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            // Row 1: Pattern chips, duplicate, rename, delete, bar count pills, add to song
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(patternScroll),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "PATTERNS",
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = palette.primary,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.6.sp
                    )
                )
                project.patterns.forEach { pat ->
                    val selected = pat.id == project.activePatternId
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .height(48.dp)
                            .padding(vertical = 8.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(if (selected) palette.primary else palette.surfaceElevated)
                            .border(
                                1.dp,
                                if (selected) palette.primary else palette.border,
                                RoundedCornerShape(7.dp)
                            )
                            .clickable { onSelectPattern(pat.id) }
                            .padding(horizontal = 10.dp)
                            .semantics { contentDescription = "Sélectionner ${pat.name}, ${pat.barsCount()} mesures" }
                            .testTag("pattern_chip_${pat.id}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "${pat.name} · ${pat.barsCount()}m",
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = if (selected) palette.background else palette.textPrimary,
                                fontWeight = FontWeight.Bold
                            ),
                            maxLines = 1
                        )
                    }
                }

                // Duplicate active pattern
                SmallActionChip(
                    icon = Icons.Filled.ContentCopy,
                    label = "Dupl.",
                    contentDesc = "Dupliquer le pattern actif",
                    tint = palette.secondary,
                    onClick = onDuplicatePattern,
                    testTag = "pattern_duplicate_button"
                )

                // Rename active pattern
                SmallActionChip(
                    icon = Icons.Filled.Edit,
                    label = "Nom",
                    contentDesc = "Renommer le pattern actif",
                    tint = palette.textPrimary,
                    onClick = {
                        renameDraft = activePattern.name
                        renameDialogOpen = true
                    },
                    testTag = "pattern_rename_button"
                )

                // Delete active pattern (disabled if last remaining)
                if (project.patterns.size > 1) {
                    SmallActionChip(
                        icon = Icons.Filled.DeleteOutline,
                        label = "Suppr.",
                        contentDesc = "Supprimer le pattern actif",
                        tint = palette.danger,
                        onClick = { onDeletePattern(activePattern.id) },
                        testTag = "pattern_delete_button"
                    )
                }

                // Quick bar count pills (1m / 2m / 4m)
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(7.dp))
                        .background(palette.background.copy(alpha = 0.7f))
                        .border(1.dp, palette.borderSubtle, RoundedCornerShape(7.dp)),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf(1 to 16, 2 to 32, 4 to 64).forEach { (bars, steps) ->
                        val active = activePattern.stepCount == steps
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .height(48.dp)
                                .padding(vertical = 8.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (active) palette.secondary.copy(alpha = 0.22f) else palette.surface.copy(alpha = 0f))
                                .clickable { onSetBarCount(steps) }
                                .padding(horizontal = 8.dp)
                                .semantics { contentDescription = "Longueur du pattern : $bars mesures" }
                                .testTag("pattern_bars_${bars}_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "${bars}m",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = if (active) palette.secondary else palette.textMuted,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                        }
                    }
                }

                // Append active pattern to Song timeline
                SmallActionChip(
                    icon = Icons.Filled.Add,
                    label = "Song",
                    contentDesc = "Ajouter le pattern actif à la timeline Song",
                    tint = palette.positive,
                    onClick = { onAddPatternToSong(activePattern.id) },
                    testTag = "song_add_section_button"
                )
            }

            // Row 2: Song Mode Timeline
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(songScroll),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Row(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .height(48.dp)
                        .padding(vertical = 8.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(
                            if (project.playbackScope == PlaybackScope.SONG) palette.secondary.copy(alpha = 0.24f)
                            else palette.surfaceElevated
                        )
                        .border(
                            1.dp,
                            if (project.playbackScope == PlaybackScope.SONG) palette.secondary else palette.border,
                            RoundedCornerShape(7.dp)
                        )
                        .clickable(onClick = onTogglePlaybackScope)
                        .padding(horizontal = 8.dp)
                        .semantics { contentDescription = "Basculer entre boucle Pattern et Morceau Song" }
                        .testTag("song_bar_scope_toggle"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.QueueMusic,
                        contentDescription = null,
                        tint = if (project.playbackScope == PlaybackScope.SONG) palette.secondary else palette.textSecondary,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = if (project.playbackScope == PlaybackScope.SONG) "SONG · ${project.totalSongBars()}m" else "PAT",
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = if (project.playbackScope == PlaybackScope.SONG) palette.secondary else palette.textSecondary,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold
                        )
                    )
                }

                if (project.songArrangement.isEmpty()) {
                    Text(
                        text = "Timeline vide — appuyez sur « + Song » pour enchaîner vos patterns (${resolvedSections.size} sect.)",
                        style = MaterialTheme.typography.labelSmall.copy(color = palette.textMuted, fontSize = 10.sp)
                    )
                } else {
                    project.songArrangement.forEachIndexed { idx, patId ->
                        val pat = project.patternById(patId) ?: return@forEachIndexed
                        val isCurrent = project.playbackScope == PlaybackScope.SONG && idx == activeSongSectionIndex
                        Row(
                            modifier = Modifier
                                .height(48.dp)
                                .padding(vertical = 6.dp)
                                .clip(RoundedCornerShape(7.dp))
                                .background(if (isCurrent) palette.primary.copy(alpha = 0.25f) else palette.surface)
                                .border(
                                    1.dp,
                                    if (isCurrent) palette.primary else palette.borderSubtle,
                                    RoundedCornerShape(7.dp)
                                )
                                .padding(horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (idx > 0) {
                                Box(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .size(28.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .clickable { onMoveSongSection(idx, idx - 1) }
                                        .semantics { contentDescription = "Déplacer section ${idx + 1} vers la gauche" }
                                        .testTag("song_move_left_$idx"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                        contentDescription = null,
                                        tint = palette.textSecondary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                            Text(
                                text = "${idx + 1}.${pat.name}",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = if (isCurrent) palette.primary else palette.textPrimary,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium
                                ),
                                modifier = Modifier
                                    .clickable { onSelectPattern(pat.id) }
                                    .padding(horizontal = 4.dp)
                            )
                            if (idx < project.songArrangement.lastIndex) {
                                Box(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .size(28.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .clickable { onMoveSongSection(idx, idx + 1) }
                                        .semantics { contentDescription = "Déplacer section ${idx + 1} vers la droite" }
                                        .testTag("song_move_right_$idx"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                        contentDescription = null,
                                        tint = palette.textSecondary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(28.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .clickable { onRemoveSongSection(idx) }
                                    .semantics { contentDescription = "Retirer section ${idx + 1}" }
                                    .testTag("song_remove_$idx"),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = null,
                                    tint = palette.danger,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    }

                    SmallActionChip(
                        icon = Icons.Filled.DeleteSweep,
                        label = "Vider",
                        contentDesc = "Vider l'arrangement Song",
                        tint = palette.danger,
                        onClick = onClearSongArrangement,
                        testTag = "song_clear_button"
                    )
                }
            }
        }
    }

    if (renameDialogOpen) {
        AlertDialog(
            onDismissRequest = { renameDialogOpen = false },
            containerColor = palette.console,
            title = {
                Text(
                    text = "Renommer le pattern",
                    color = palette.primary,
                    style = MaterialTheme.typography.titleMedium
                )
            },
            text = {
                OutlinedTextField(
                    value = renameDraft,
                    onValueChange = { renameDraft = it.take(28) },
                    singleLine = true,
                    label = { Text("Nom du pattern") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("pattern_rename_input")
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onRenamePattern(activePattern.id, renameDraft)
                        renameDialogOpen = false
                    },
                    modifier = Modifier.testTag("pattern_rename_confirm")
                ) {
                    Text("Valider", color = palette.secondary, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { renameDialogOpen = false }) {
                    Text("Annuler", color = palette.textSecondary)
                }
            }
        )
    }
}

@Composable
private fun SmallActionChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    contentDesc: String,
    tint: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit,
    testTag: String
) {
    val palette = LocalStudioPalette.current
    Row(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .height(48.dp)
            .padding(vertical = 8.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(tint.copy(alpha = 0.14f))
            .border(1.dp, tint.copy(alpha = 0.5f), RoundedCornerShape(7.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp)
            .semantics { contentDescription = contentDesc }
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(14.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                color = if (tint == palette.textPrimary) palette.textPrimary else tint,
                fontWeight = FontWeight.Bold
            )
        )
    }
}
