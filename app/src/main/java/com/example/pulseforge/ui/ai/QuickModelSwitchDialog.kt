package com.example.pulseforge.ui.ai

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SwapHoriz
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.pulseforge.providers.ProviderConfig
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalStudioPalette
import java.text.Normalizer

private data class QuickModelOption(
    val providerId: String,
    val providerName: String,
    val modelId: String,
    val isLocal: Boolean,
    val latencyMs: Long?,
    val isActive: Boolean
)

private fun normalizeModelQuery(raw: String): String {
    val decomposed = Normalizer.normalize(raw.trim(), Normalizer.Form.NFD)
    return decomposed.replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "").lowercase()
}

@Composable
fun QuickModelSwitchDialog(
    providers: List<ProviderConfig>,
    onSelectModel: (providerId: String, modelId: String) -> Unit,
    onOpenProviders: () -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalStudioPalette.current
    var query by remember { mutableStateOf("") }

    val options = remember(providers) {
        val list = mutableListOf<QuickModelOption>()
        providers.forEachIndexed { pIdx, p ->
            val modelSet = linkedSetOf<String>()
            if (p.modelId.isNotBlank()) modelSet.add(p.modelId.trim())
            p.cachedModels.forEach { m -> if (m.isNotBlank()) modelSet.add(m.trim()) }
            val activeModel = p.modelId.ifBlank { p.cachedModels.firstOrNull().orEmpty() }
            modelSet.forEach { m ->
                list.add(
                    QuickModelOption(
                        providerId = p.id,
                        providerName = p.name,
                        modelId = m,
                        isLocal = p.looksLocal(),
                        latencyMs = p.lastLatencyMs,
                        isActive = pIdx == 0 && p.enabled && m == activeModel
                    )
                )
            }
        }
        list
    }

    val filtered = remember(options, query) {
        val q = normalizeModelQuery(query)
        if (q.isEmpty()) options
        else options.filter {
            normalizeModelQuery(it.modelId).contains(q) ||
                normalizeModelQuery(it.providerName).contains(q) ||
                (q == "local" && it.isLocal) ||
                (q == "api" && !it.isLocal)
        }
    }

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
            val maxH = (maxHeight - 20.dp).coerceAtLeast(240.dp)
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = palette.console,
                modifier = Modifier
                    .fillMaxWidth(0.94f)
                    .widthIn(max = 560.dp)
                    .heightIn(max = maxH)
                    .border(1.5.dp, palette.primary.copy(alpha = 0.65f), RoundedCornerShape(16.dp))
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Filled.SwapHoriz, contentDescription = null, tint = palette.primary)
                            Text(
                                text = "Bascule rapide de modèle IA",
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

                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = palette.textMuted) },
                        placeholder = { Text("Rechercher (llama, qwen, gemini, local…)", fontSize = 12.sp) },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = palette.primary,
                            unfocusedBorderColor = palette.border,
                            focusedTextColor = palette.textPrimary,
                            unfocusedTextColor = palette.textPrimary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ai_quick_model_search_input")
                    )

                    if (filtered.isEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(palette.surface)
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = if (options.isEmpty()) {
                                    "Aucun modèle en cache pour le moment."
                                } else {
                                    "Aucun modèle ne correspond à « $query »."
                                },
                                style = MaterialTheme.typography.bodySmall.copy(color = palette.textSecondary)
                            )
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(palette.secondary.copy(alpha = 0.2f))
                                    .border(1.dp, palette.secondary, RoundedCornerShape(8.dp))
                                    .clickable {
                                        onDismiss()
                                        onOpenProviders()
                                    }
                                    .padding(horizontal = 14.dp, vertical = 10.dp)
                            ) {
                                Text(
                                    text = "Gérer les fournisseurs",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        color = palette.secondary,
                                        fontWeight = FontWeight.Bold
                                    )
                                )
                            }
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.heightIn(max = (maxH - 130.dp).coerceIn(120.dp, 360.dp)),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(filtered, key = { "${it.providerId}::${it.modelId}" }) { item ->
                                val accent = if (item.isLocal) palette.secondary else palette.primary
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .minimumInteractiveComponentSize()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (item.isActive) accent.copy(alpha = 0.16f) else palette.surface)
                                        .border(
                                            1.dp,
                                            if (item.isActive) accent else palette.borderSubtle,
                                            RoundedCornerShape(10.dp)
                                        )
                                        .clickable {
                                            onSelectModel(item.providerId, item.modelId)
                                            onDismiss()
                                        }
                                        .semantics {
                                            contentDescription = "Activer ${item.modelId} sur ${item.providerName}"
                                        }
                                        .padding(horizontal = 12.dp, vertical = 10.dp)
                                        .testTag("quick_model_item_${item.providerId}"),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.modelId,
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                color = palette.textPrimary,
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontWeight = FontWeight.Bold
                                            ),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = if (item.isLocal) "LOCAL" else "API",
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    color = accent,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 10.sp
                                                )
                                            )
                                            Text(
                                                text = item.providerName,
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    color = palette.textSecondary,
                                                    fontSize = 10.sp
                                                ),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            item.latencyMs?.let { ms ->
                                                Text(
                                                    text = "${ms} ms",
                                                    style = MaterialTheme.typography.labelSmall.copy(
                                                        color = palette.positive,
                                                        fontFamily = JetBrainsMonoFontFamily,
                                                        fontSize = 10.sp
                                                    )
                                                )
                                            }
                                        }
                                    }
                                    if (item.isActive) {
                                        Icon(
                                            Icons.Filled.Check,
                                            contentDescription = "Modèle actif",
                                            tint = accent,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
