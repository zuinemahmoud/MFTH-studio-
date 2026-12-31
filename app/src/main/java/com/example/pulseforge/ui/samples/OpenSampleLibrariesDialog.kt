package com.example.pulseforge.ui.samples

import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.pulseforge.files.OpenSampleCatalog
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalStudioPalette

private enum class OpenLibTab(val label: String) {
    CATALOG("Bibliothèques open"),
    DIRECT_URL("URL directe")
}

private enum class OpenLibCategoryFilter(val label: String, val tag: String, val matchTokens: List<String>) {
    ALL("Tous", "all", emptyList()),
    DRUMS("Drums", "drums", listOf("drums", "808", "percs", "house")),
    ONESHOTS("One-shots", "oneshots", listOf("one-shots", "sfx", "impacts")),
    ORCHESTRA("Orchestre", "orchestre", listOf("orchestre", "acoustique", "piano", "cordes", "vents")),
    FX("FX", "fx", listOf("fx", "textures", "foley", "cinéma")),
    LOFI_BASS("Lo-Fi / Bass", "lofi_bass", listOf("lo-fi", "bass", "synth", "retro", "vintage"))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OpenSampleLibrariesDialog(
    isDownloading: Boolean,
    statusMessage: String?,
    onDownloadUrl: (url: String, customName: String) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalStudioPalette.current
    val context = LocalContext.current
    var activeTab by remember { mutableStateOf(OpenLibTab.CATALOG) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf(OpenLibCategoryFilter.ALL) }
    var directUrl by remember { mutableStateOf("") }
    var customName by remember { mutableStateOf("") }
    var browserError by remember { mutableStateOf<String?>(null) }

    val filteredLibs = remember(searchQuery, selectedCategory) {
        val q = searchQuery.trim().lowercase()
        OpenSampleCatalog.libraries.filter { lib ->
            val catOk = selectedCategory == OpenLibCategoryFilter.ALL || lib.categories.any { cat ->
                val lc = cat.lowercase()
                selectedCategory.matchTokens.any { tok -> lc.contains(tok) }
            }
            val queryOk = q.isEmpty() ||
                lib.name.lowercase().contains(q) ||
                lib.licenseBadge.lowercase().contains(q) ||
                lib.description.lowercase().contains(q) ||
                lib.categories.any { it.lowercase().contains(q) }
            catOk && queryOk
        }
    }

    Dialog(
        onDismissRequest = { if (!isDownloading) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            val maxH = (maxHeight - 16.dp).coerceAtLeast(300.dp)
            Surface(
                modifier = Modifier
                    .fillMaxWidth(0.95f)
                    .widthIn(max = 780.dp)
                    .heightIn(max = maxH)
                    .clip(RoundedCornerShape(16.dp))
                    .border(1.5.dp, palette.primary.copy(alpha = 0.7f), RoundedCornerShape(16.dp)),
                color = palette.console
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Header
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.Public, contentDescription = null, tint = palette.primary)
                            Column {
                                Text(
                                    text = "Bibliothèques Open & Téléchargement",
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        color = palette.primary,
                                        fontWeight = FontWeight.Bold
                                    )
                                )
                                Text(
                                    text = "Sources CC0/gratuites & import HTTPS direct (≤ 15 Mo)",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = palette.textMuted,
                                        fontFamily = JetBrainsMonoFontFamily
                                    )
                                )
                            }
                        }
                        IconButton(
                            onClick = onDismiss,
                            enabled = !isDownloading,
                            modifier = Modifier.size(48.dp).testTag("open_libs_close_button")
                        ) {
                            Icon(Icons.Filled.Close, contentDescription = "Fermer", tint = palette.textPrimary)
                        }
                    }

                    // Tabs
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OpenLibTab.entries.forEach { tab ->
                            val sel = activeTab == tab
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .height(48.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (sel) palette.primary.copy(alpha = 0.2f) else palette.surface)
                                    .border(1.dp, if (sel) palette.primary else palette.borderSubtle, RoundedCornerShape(8.dp))
                                    .clickable { activeTab = tab }
                                    .padding(horizontal = 10.dp)
                                    .testTag("open_libs_tab_${tab.name.lowercase()}"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = tab.label,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        color = if (sel) palette.primary else palette.textSecondary,
                                        fontWeight = FontWeight.Bold
                                    )
                                )
                            }
                        }
                    }

                    if (isDownloading) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = palette.primary)
                    }

                    browserError?.let { err ->
                        Text(
                            text = err,
                            style = MaterialTheme.typography.labelSmall.copy(color = palette.danger)
                        )
                    }

                    if (activeTab == OpenLibTab.CATALOG) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("Filtrer par nom, licence ou tag (CC0, Drums, FX…)", fontSize = 12.sp, color = palette.textMuted) },
                            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = palette.textSecondary, modifier = Modifier.size(16.dp)) },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = palette.primary,
                                unfocusedBorderColor = palette.borderSubtle,
                                focusedTextColor = palette.textPrimary,
                                unfocusedTextColor = palette.textPrimary,
                                focusedContainerColor = palette.background,
                                unfocusedContainerColor = palette.background
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("open_libs_search_input")
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            OpenLibCategoryFilter.entries.forEach { cat ->
                                val active = selectedCategory == cat
                                Box(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .height(48.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (active) palette.primary.copy(alpha = 0.22f) else palette.surface)
                                        .border(1.dp, if (active) palette.primary else palette.borderSubtle, RoundedCornerShape(8.dp))
                                        .clickable { selectedCategory = cat }
                                        .padding(horizontal = 10.dp)
                                        .testTag("open_lib_cat_${cat.tag}"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = cat.label,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            color = if (active) palette.primary else palette.textSecondary,
                                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                                        )
                                    )
                                }
                            }
                        }

                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f, fill = false)
                                .testTag("open_libs_list"),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(filteredLibs, key = { it.id }) { lib ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(palette.surface)
                                        .border(1.dp, palette.borderSubtle, RoundedCornerShape(10.dp))
                                        .padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = lib.name,
                                                style = MaterialTheme.typography.labelLarge.copy(
                                                    color = palette.textPrimary,
                                                    fontWeight = FontWeight.Bold
                                                ),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = lib.sizeTip,
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    color = palette.secondary,
                                                    fontFamily = JetBrainsMonoFontFamily,
                                                    fontSize = 10.sp
                                                )
                                            )
                                        }
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(palette.positive.copy(alpha = 0.16f))
                                                .padding(horizontal = 8.dp, vertical = 3.dp)
                                        ) {
                                            Text(
                                                text = lib.licenseBadge,
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    color = palette.positive,
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            )
                                        }
                                    }

                                    Text(
                                        text = lib.description,
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            color = palette.textSecondary,
                                            fontSize = 11.sp
                                        )
                                    )

                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        lib.categories.forEach { cat ->
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(5.dp))
                                                    .background(palette.surfaceElevated)
                                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                                            ) {
                                                Text(
                                                    text = cat,
                                                    style = MaterialTheme.typography.labelSmall.copy(
                                                        color = palette.textMuted,
                                                        fontSize = 10.sp
                                                    )
                                                )
                                            }
                                        }
                                    }

                                    OutlinedButton(
                                        onClick = {
                                            browserError = null
                                            runCatching {
                                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(lib.url))
                                                context.startActivity(intent)
                                            }.onFailure { err ->
                                                browserError = "Impossible d'ouvrir le navigateur : ${err.message}"
                                            }
                                        },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .testTag("open_lib_btn_${lib.id}")
                                    ) {
                                        Icon(Icons.Filled.OpenInBrowser, contentDescription = null, modifier = Modifier.size(16.dp), tint = palette.primary)
                                        Spacer(Modifier.width(6.dp))
                                        Text("Ouvrir dans le navigateur", color = palette.primary, fontSize = 12.sp)
                                    }
                                }
                            }
                        }

                        Text(
                            text = "Astuce : une fois un petit fichier téléchargé (WAV/OGG/MP3/FLAC/M4A), importez-le via « Import » ou copiez son lien direct HTTPS dans l'onglet « URL directe ».",
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = palette.textMuted,
                                fontSize = 10.sp
                            )
                        )
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f, fill = false)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = directUrl,
                                onValueChange = { directUrl = it },
                                label = { Text("URL HTTPS directe vers le fichier audio") },
                                placeholder = { Text("https://exemple.org/sons/kick.wav", fontSize = 12.sp) },
                                singleLine = true,
                                enabled = !isDownloading,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = palette.primary,
                                    unfocusedBorderColor = palette.border,
                                    focusedTextColor = palette.textPrimary,
                                    unfocusedTextColor = palette.textPrimary,
                                    focusedContainerColor = palette.background,
                                    unfocusedContainerColor = palette.background
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("open_url_input")
                            )

                            OutlinedTextField(
                                value = customName,
                                onValueChange = { customName = it.take(48) },
                                label = { Text("Nom du sample (optionnel)") },
                                placeholder = { Text("Ex: Kick analogique CC0", fontSize = 12.sp) },
                                singleLine = true,
                                enabled = !isDownloading,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = palette.secondary,
                                    unfocusedBorderColor = palette.border,
                                    focusedTextColor = palette.textPrimary,
                                    unfocusedTextColor = palette.textPrimary,
                                    focusedContainerColor = palette.background,
                                    unfocusedContainerColor = palette.background
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("open_url_name_input")
                            )

                            Text(
                                text = "Formats acceptés : WAV, OGG, MP3, FLAC, M4A · Taille max : 15 Mo · Timeouts : 12s/20s · Importé avec le tag « Open ».",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = palette.textMuted,
                                    fontSize = 10.sp
                                )
                            )

                            statusMessage?.let { msg ->
                                val isErr = msg.contains("échou") || msg.contains("impossible") ||
                                    msg.contains("invalide") || msg.contains("refus") || msg.contains("trop") || msg.contains("page web")
                                Text(
                                    text = msg,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        color = if (isErr) palette.danger else palette.positive
                                    ),
                                    modifier = Modifier.testTag("open_url_status_text")
                                )
                            }

                            Button(
                                enabled = !isDownloading && directUrl.isNotBlank(),
                                onClick = { onDownloadUrl(directUrl, customName) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = palette.primary,
                                    contentColor = palette.background
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("open_url_download_button")
                            ) {
                                Icon(Icons.Filled.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    if (isDownloading) "Téléchargement…" else "Télécharger dans la bibliothèque",
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
