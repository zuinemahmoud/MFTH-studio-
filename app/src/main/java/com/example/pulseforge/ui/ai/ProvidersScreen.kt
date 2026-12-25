package com.example.pulseforge.ui.ai

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.pulseforge.providers.CatalogProviderEntry
import com.example.pulseforge.providers.KeystoreSecretVault
import com.example.pulseforge.providers.ModelSelectionMode
import com.example.pulseforge.providers.ProviderConfig
import com.example.pulseforge.providers.ProviderUrlValidator
import com.example.pulseforge.providers.ProvidersCatalog
import com.example.ui.theme.ConsoleSlate
import com.example.ui.theme.CyberAmber
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.NeonCoral
import com.example.ui.theme.NeonMint
import com.example.ui.theme.RackBorder
import com.example.ui.theme.RackSurface
import com.example.ui.theme.RackSurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VoidBlack
import java.util.UUID

@Composable
fun ProvidersScreen(
    providers: List<ProviderConfig>,
    catalog: ProvidersCatalog,
    statusBanner: String?,
    onClearBanner: () -> Unit,
    onSaveProvider: (ProviderConfig, String?) -> Result<Unit>,
    onDeleteProvider: (String) -> Unit,
    onToggleEnabled: (String) -> Unit,
    onMoveUp: (String) -> Unit,
    onMoveDown: (String) -> Unit,
    onDiscoverModels: (String) -> Unit,
    onTestProvider: (String) -> Unit,
    onDraftFromCatalog: (CatalogProviderEntry) -> ProviderConfig,
    onImportCatalogJson: (String) -> Unit,
    onResetCatalog: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var subTab by remember { mutableIntStateOf(if (providers.isEmpty()) 1 else 0) }
    var editingProvider by remember { mutableStateOf<ProviderConfig?>(null) }

    val catalogPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
            }.getOrNull()?.let(onImportCatalogJson)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Sub-tab switcher + Add manual button
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SubTabChip(
                label = "Mes fournisseurs (${providers.size})",
                selected = subTab == 0,
                onClick = { subTab = 0 },
                modifier = Modifier.testTag("providers_tab_mine")
            )
            SubTabChip(
                label = "Catalogue « Quotas gratuits » (${catalog.providers.size})",
                selected = subTab == 1,
                onClick = { subTab = 1 },
                modifier = Modifier.testTag("providers_tab_catalog")
            )

            Spacer(modifier = Modifier.width(8.dp))

            Button(
                onClick = {
                    editingProvider = ProviderConfig(
                        id = "prov_${UUID.randomUUID().toString().take(8)}",
                        name = "",
                        baseUrl = "https://",
                        modelMode = ModelSelectionMode.AUTO,
                        enabled = true
                    )
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = ElectricCyan,
                    contentColor = VoidBlack
                ),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("add_provider_manual_button")
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Ajouter", fontWeight = FontWeight.Bold)
            }
        }

        if (!statusBanner.isNullOrBlank()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(ElectricCyan.copy(alpha = 0.14f))
                    .border(1.dp, ElectricCyan.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                    .clickable(onClick = onClearBanner)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = statusBanner,
                    style = MaterialTheme.typography.labelSmall.copy(color = TextPrimary),
                    modifier = Modifier.weight(1f)
                )
                Text("OK", style = MaterialTheme.typography.labelSmall.copy(color = ElectricCyan, fontWeight = FontWeight.Bold))
            }
        }

        if (subTab == 0) {
            // My ordered providers list
            if (providers.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(RackSurface)
                        .border(1.dp, RackBorder, RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Aucun fournisseur configuré",
                            style = MaterialTheme.typography.titleMedium.copy(color = TextPrimary)
                        )
                        Text(
                            text = "Ajoutez un service depuis le catalogue « Quotas gratuits » ou configurez Ollama en local.",
                            style = MaterialTheme.typography.bodySmall.copy(color = TextSecondary)
                        )
                        Button(
                            onClick = { subTab = 1 },
                            colors = ButtonDefaults.buttonColors(containerColor = CyberAmber, contentColor = VoidBlack),
                            modifier = Modifier.height(48.dp)
                        ) {
                            Text("Ouvrir le catalogue", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    contentPadding = PaddingValues(bottom = 80.dp)
                ) {
                    itemsIndexed(providers, key = { _, p -> p.id }) { index, provider ->
                        ProviderRowCard(
                            provider = provider,
                            index = index,
                            isFirst = index == 0,
                            isLast = index == providers.lastIndex,
                            onToggleEnabled = { onToggleEnabled(provider.id) },
                            onMoveUp = { onMoveUp(provider.id) },
                            onMoveDown = { onMoveDown(provider.id) },
                            onDiscoverModels = { onDiscoverModels(provider.id) },
                            onTest = { onTestProvider(provider.id) },
                            onEdit = { editingProvider = provider },
                            onDelete = { onDeleteProvider(provider.id) }
                        )
                    }
                }
            }
        } else {
            // Free Quota Catalog (15 bundled entries + JSON replace import)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(CyberAmber.copy(alpha = 0.12f))
                    .border(1.dp, CyberAmber.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "⚠ ${catalog.disclaimer}",
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = CyberAmber,
                        fontWeight = FontWeight.Bold
                    ),
                    modifier = Modifier.weight(1f)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        onClick = { catalogPicker.launch(arrayOf("application/json", "*/*")) },
                        modifier = Modifier.height(48.dp)
                    ) {
                        Icon(Icons.Filled.FileUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Importer JSON")
                    }
                    IconButton(
                        onClick = onResetCatalog,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Restaurer catalogue", tint = TextSecondary)
                    }
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                contentPadding = PaddingValues(bottom = 80.dp)
            ) {
                itemsIndexed(catalog.providers, key = { _, e -> e.id }) { idx, entry ->
                    CatalogEntryCard(
                        rank = idx + 1,
                        entry = entry,
                        onOpenSignup = {
                            if (ProviderUrlValidator.validateWebUrl(entry.signupUrl)) {
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(entry.signupUrl)))
                                }
                            }
                        },
                        onAdd = {
                            editingProvider = onDraftFromCatalog(entry)
                        }
                    )
                }
            }
        }
    }

    editingProvider?.let { draft ->
        ProviderEditorDialog(
            initial = draft,
            onDismiss = { editingProvider = null },
            onSave = { updated, apiKey ->
                val res = onSaveProvider(updated, apiKey)
                if (res.isSuccess) {
                    editingProvider = null
                    subTab = 0
                }
                res
            }
        )
    }
}

@Composable
private fun SubTabChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .height(48.dp)
            .padding(vertical = 4.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) CyberAmber else RackSurface)
            .border(1.dp, if (selected) CyberAmber else RackBorder, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                color = if (selected) VoidBlack else TextPrimary,
                fontWeight = FontWeight.Bold
            )
        )
    }
}

@Composable
private fun ProviderRowCard(
    provider: ProviderConfig,
    index: Int,
    isFirst: Boolean,
    isLast: Boolean,
    onToggleEnabled: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onDiscoverModels: () -> Unit,
    onTest: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(RackSurface)
            .border(
                1.dp,
                if (provider.enabled) RackBorder else NeonCoral.copy(alpha = 0.35f),
                RoundedCornerShape(10.dp)
            )
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Reorder controls (Up/Down)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "#${index + 1}",
                style = MaterialTheme.typography.labelMedium.copy(color = CyberAmber, fontWeight = FontWeight.Bold),
                modifier = Modifier.width(24.dp)
            )
            IconButton(
                onClick = onMoveUp,
                enabled = !isFirst,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    Icons.Filled.ArrowUpward,
                    contentDescription = "Monter",
                    tint = if (!isFirst) TextPrimary else TextMuted.copy(alpha = 0.3f),
                    modifier = Modifier.size(18.dp)
                )
            }
            IconButton(
                onClick = onMoveDown,
                enabled = !isLast,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    Icons.Filled.ArrowDownward,
                    contentDescription = "Descendre",
                    tint = if (!isLast) TextPrimary else TextMuted.copy(alpha = 0.3f),
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = provider.name,
                    style = MaterialTheme.typography.titleSmall.copy(color = TextPrimary),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = KeystoreSecretVault.maskKey(provider.hasApiKey),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        color = if (provider.hasApiKey) NeonMint else TextMuted
                    )
                )
                provider.lastLatencyMs?.let { ms ->
                    Text(
                        text = "${ms}ms",
                        style = MaterialTheme.typography.labelSmall.copy(color = ElectricCyan, fontWeight = FontWeight.Bold)
                    )
                }
            }
            Text(
                text = "Modèle : ${provider.modelId.ifBlank { "Auto (à découvrir)" }} · ${provider.baseUrl}",
                style = MaterialTheme.typography.labelSmall.copy(color = TextSecondary),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            provider.lastError?.let { err ->
                Text(
                    text = "⚠ $err",
                    style = MaterialTheme.typography.labelSmall.copy(color = NeonCoral),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Switch(
            checked = provider.enabled,
            onCheckedChange = { onToggleEnabled() },
            colors = SwitchDefaults.colors(
                checkedThumbColor = VoidBlack,
                checkedTrackColor = ElectricCyan
            )
        )

        IconButton(onClick = onDiscoverModels, modifier = Modifier.size(48.dp)) {
            Icon(Icons.Filled.Sync, contentDescription = "Découvrir modèles", tint = ElectricCyan, modifier = Modifier.size(18.dp))
        }
        IconButton(onClick = onTest, modifier = Modifier.size(48.dp)) {
            Icon(Icons.Filled.NetworkCheck, contentDescription = "Tester", tint = NeonMint, modifier = Modifier.size(18.dp))
        }
        IconButton(onClick = onEdit, modifier = Modifier.size(48.dp)) {
            Icon(Icons.Filled.Edit, contentDescription = "Éditer", tint = TextPrimary, modifier = Modifier.size(18.dp))
        }
        IconButton(onClick = onDelete, modifier = Modifier.size(48.dp)) {
            Icon(Icons.Filled.Delete, contentDescription = "Supprimer", tint = NeonCoral, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun CatalogEntryCard(
    rank: Int,
    entry: CatalogProviderEntry,
    onOpenSignup: () -> Unit,
    onAdd: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(RackSurface)
            .border(1.dp, RackBorder, RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "$rank.",
            style = MaterialTheme.typography.labelMedium.copy(color = CyberAmber, fontWeight = FontWeight.Bold),
            modifier = Modifier.width(24.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = entry.name,
                style = MaterialTheme.typography.titleSmall.copy(color = TextPrimary)
            )
            Text(
                text = entry.quota,
                style = MaterialTheme.typography.labelSmall.copy(color = NeonMint)
            )
            Text(
                text = entry.baseUrl,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    color = TextMuted,
                    fontSize = 9.sp
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        OutlinedButton(
            onClick = onOpenSignup,
            modifier = Modifier.height(48.dp)
        ) {
            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(15.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Obtenir une clé")
        }
        Button(
            onClick = onAdd,
            colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = VoidBlack),
            modifier = Modifier
                .height(48.dp)
                .testTag("catalog_add_${entry.id}")
        ) {
            Text("Ajouter", fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun ProviderEditorDialog(
    initial: ProviderConfig,
    onDismiss: () -> Unit,
    onSave: (ProviderConfig, String?) -> Result<Unit>
) {
    var name by remember { mutableStateOf(initial.name) }
    var baseUrl by remember { mutableStateOf(initial.baseUrl) }
    var apiKey by remember { mutableStateOf("") }
    var accountId by remember { mutableStateOf(initial.accountId) }
    var modelId by remember { mutableStateOf(initial.modelId) }
    var modelMode by remember { mutableStateOf(initial.modelMode) }
    var validationError by remember { mutableStateOf<String?>(null) }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = ElectricCyan,
        unfocusedBorderColor = RackBorder,
        focusedTextColor = TextPrimary,
        unfocusedTextColor = TextPrimary,
        focusedLabelColor = ElectricCyan
    )

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = ConsoleSlate,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, ElectricCyan.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
        ) {
            Column(
                modifier = Modifier
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = if (initial.name.isBlank()) "Nouveau fournisseur" else "Configurer ${initial.name}",
                    style = MaterialTheme.typography.titleMedium.copy(color = TextPrimary)
                )

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nom") },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = baseUrl,
                    onValueChange = {
                        baseUrl = it
                        validationError = null
                    },
                    label = { Text("URL de base compatible OpenAI (HTTPS ou LAN)") },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )

                if (baseUrl.contains("{account_id}") || initial.discoveryType == "cloudflare") {
                    OutlinedTextField(
                        value = accountId,
                        onValueChange = { accountId = it },
                        label = { Text("account_id Cloudflare") },
                        singleLine = true,
                        colors = fieldColors,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                OutlinedTextField(
                    value = apiKey,
                    onValueChange = { apiKey = it },
                    label = {
                        Text(
                            if (initial.hasApiKey) "Nouvelle clé API (laisser vide pour conserver)"
                            else if (initial.requiresKey) "Clé API (chiffrée Android Keystore)"
                            else "Clé API (facultative)"
                        )
                    },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Modèle :", style = MaterialTheme.typography.labelSmall.copy(color = TextSecondary))
                    SubTabChip(
                        label = "Auto",
                        selected = modelMode == ModelSelectionMode.AUTO,
                        onClick = { modelMode = ModelSelectionMode.AUTO }
                    )
                    SubTabChip(
                        label = "Manuel",
                        selected = modelMode == ModelSelectionMode.MANUAL,
                        onClick = { modelMode = ModelSelectionMode.MANUAL }
                    )
                }

                OutlinedTextField(
                    value = modelId,
                    onValueChange = { modelId = it },
                    label = { Text("ID modèle (optionnel en mode Auto)") },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )

                if (initial.cachedModels.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        initial.cachedModels.take(12).forEach { m ->
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .height(48.dp)
                                    .padding(vertical = 8.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (modelId == m) ElectricCyan else RackSurfaceElevated)
                                    .clickable {
                                        modelId = m
                                        modelMode = ModelSelectionMode.MANUAL
                                    }
                                    .padding(horizontal = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = m,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = if (modelId == m) VoidBlack else TextPrimary
                                    )
                                )
                            }
                        }
                    }
                }

                validationError?.let { err ->
                    Text(
                        text = err,
                        style = MaterialTheme.typography.labelSmall.copy(color = NeonCoral)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss, modifier = Modifier.height(48.dp)) {
                        Text("Annuler", color = TextSecondary)
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            val updated = initial.copy(
                                name = name,
                                baseUrl = baseUrl,
                                accountId = accountId,
                                modelId = modelId,
                                modelMode = modelMode
                            )
                            val keyArg = if (apiKey.isNotBlank()) apiKey else null
                            onSave(updated, keyArg).onFailure {
                                validationError = it.message
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ElectricCyan,
                            contentColor = VoidBlack
                        ),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Text("Enregistrer", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
