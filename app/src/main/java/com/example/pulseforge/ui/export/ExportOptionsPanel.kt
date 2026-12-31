package com.example.pulseforge.ui.export

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.pulseforge.files.ExportFolderManager
import com.example.pulseforge.files.ExportFormat
import com.example.pulseforge.model.PulseForgeProject
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalStudioPalette

@Composable
internal fun ExportOptionsColumn(
    project: PulseForgeProject,
    hasSongArrangement: Boolean,
    renderSong: Boolean,
    exportBars: Int,
    includeMetadata: Boolean,
    artistName: String,
    isExporting: Boolean,
    savedFolder: ExportFolderManager.SavedExportFolder?,
    onSelectRenderSong: (Boolean) -> Unit,
    onSelectBars: (Int) -> Unit,
    onToggleMetadata: (Boolean) -> Unit,
    onArtistChange: (String) -> Unit,
    onExportManifest: () -> Unit,
    onPickFolder: () -> Unit,
    onClearFolder: () -> Unit,
    onPickFileFallback: () -> Unit
) {
    val palette = LocalStudioPalette.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (hasSongArrangement) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("Portée :", style = MaterialTheme.typography.labelMedium.copy(color = palette.textSecondary))
                listOf(
                    false to "Pattern actif",
                    true to "Song (${project.songArrangement.size}s · ${project.totalSongBars()}m)"
                ).forEach { (isSongOpt, label) ->
                    val sel = renderSong == isSongOpt
                    Box(
                        modifier = Modifier
                            .height(48.dp)
                            .clickable(enabled = !isExporting) { onSelectRenderSong(isSongOpt) }
                            .testTag(if (isSongOpt) "export_scope_song" else "export_scope_pattern")
                            .padding(vertical = 6.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (sel) palette.primary.copy(alpha = 0.22f) else palette.surface)
                            .border(1.dp, if (sel) palette.primary else palette.borderSubtle, RoundedCornerShape(6.dp))
                            .padding(horizontal = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            label,
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = if (sel) palette.primary else palette.textSecondary,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold
                            )
                        )
                    }
                }
            }
        }

        if (!renderSong) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("Longueur :", style = MaterialTheme.typography.labelMedium.copy(color = palette.textSecondary))
                listOf(1, 2, 4, 8).forEach { bars ->
                    val sel = exportBars == bars
                    Box(
                        modifier = Modifier
                            .height(48.dp)
                            .clickable(enabled = !isExporting) { onSelectBars(bars) }
                            .padding(vertical = 6.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (sel) palette.secondary.copy(alpha = 0.22f) else palette.surface)
                            .border(1.dp, if (sel) palette.secondary else palette.borderSubtle, RoundedCornerShape(6.dp))
                            .padding(horizontal = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "$bars m.",
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = if (sel) palette.secondary else palette.textSecondary,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold
                            )
                        )
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(palette.surface)
                .border(1.dp, palette.borderSubtle, RoundedCornerShape(10.dp))
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Inclure métadonnées",
                        style = MaterialTheme.typography.labelMedium.copy(
                            color = palette.textPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    )
                    Text(
                        "Titre, BPM, logiciel (WAV INFO / MIDI / MusicXML)",
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = palette.textMuted,
                            fontSize = 10.sp
                        )
                    )
                }
                Switch(
                    checked = includeMetadata,
                    onCheckedChange = onToggleMetadata,
                    enabled = !isExporting,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = palette.background,
                        checkedTrackColor = palette.positive
                    ),
                    modifier = Modifier.testTag("export_metadata_switch")
                )
            }

            if (includeMetadata) {
                OutlinedTextField(
                    value = artistName,
                    onValueChange = { onArtistChange(it.take(80)) },
                    label = { Text("Artiste / Auteur (optionnel)") },
                    singleLine = true,
                    enabled = !isExporting,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = palette.primary,
                        unfocusedBorderColor = palette.border,
                        focusedTextColor = palette.textPrimary,
                        unfocusedTextColor = palette.textPrimary,
                        focusedLabelColor = palette.primary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("export_artist_input")
                )
            }

            OutlinedButton(
                enabled = !isExporting,
                onClick = onExportManifest,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("export_manifest_button")
            ) {
                Icon(Icons.Filled.Description, contentDescription = null, modifier = Modifier.size(16.dp), tint = palette.primary)
                Spacer(Modifier.width(6.dp))
                Text("Exporter fiche JSON (.meta.json)", color = palette.primary, fontSize = 12.sp)
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(palette.surface)
                .border(
                    1.dp,
                    if (savedFolder != null) palette.positive.copy(alpha = 0.6f) else palette.borderSubtle,
                    RoundedCornerShape(10.dp)
                )
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Dossier d'exportation",
                        style = MaterialTheme.typography.labelMedium.copy(
                            color = palette.textPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    )
                    Text(
                        text = savedFolder?.displayName ?: "Aucun (choix manuel à chaque export)",
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = if (savedFolder != null) palette.positive else palette.textMuted,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 10.sp
                        ),
                        modifier = Modifier.testTag("export_folder_label")
                    )
                }
                if (savedFolder != null) {
                    IconButton(
                        enabled = !isExporting,
                        onClick = onClearFolder,
                        modifier = Modifier.testTag("export_clear_folder_button")
                    ) {
                        Icon(
                            Icons.Filled.Close,
                            contentDescription = "Retirer le dossier d'export",
                            tint = palette.textSecondary
                        )
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OutlinedButton(
                    enabled = !isExporting,
                    onClick = onPickFolder,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("export_pick_folder_button")
                ) {
                    Icon(
                        Icons.Filled.FolderOpen,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = palette.secondary
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        if (savedFolder != null) "Changer dossier" else "Choisir dossier",
                        color = palette.secondary,
                        fontSize = 12.sp
                    )
                }
                if (savedFolder != null) {
                    OutlinedButton(
                        enabled = !isExporting,
                        onClick = onPickFileFallback,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("export_pick_file_fallback_button")
                    ) {
                        Text("Autre…", color = palette.textSecondary, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
internal fun ExportFormatListColumn(
    selectedFormat: ExportFormat,
    isExporting: Boolean,
    onSelectFormat: (ExportFormat) -> Unit
) {
    val palette = LocalStudioPalette.current
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        ExportFormat.entries.forEach { fmt ->
            val sel = fmt == selectedFormat
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (sel) palette.primary.copy(alpha = 0.16f) else palette.surface)
                    .border(1.dp, if (sel) palette.primary else palette.borderSubtle, RoundedCornerShape(8.dp))
                    .clickable(enabled = !isExporting) { onSelectFormat(fmt) }
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .testTag("export_fmt_${fmt.name.lowercase()}"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        fmt.label,
                        style = MaterialTheme.typography.labelLarge.copy(
                            color = if (sel) palette.primary else palette.textPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    )
                    Text(
                        fmt.detail,
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = palette.textMuted,
                            fontSize = 10.sp
                        )
                    )
                }
                Text(
                    ".${fmt.extension}",
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = palette.secondary,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold
                    )
                )
            }
        }
    }
}
