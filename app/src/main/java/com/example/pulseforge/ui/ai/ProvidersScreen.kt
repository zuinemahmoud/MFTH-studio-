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
import com.example.pulseforge.providers.AiRoutingMode
import com.example.pulseforge.providers.CatalogProviderEntry
import com.example.pulseforge.providers.KeystoreSecretVault
import com.example.pulseforge.providers.LocalServerProbeResult
import com.example.pulseforge.providers.ModelSelectionMode
import com.example.pulseforge.providers.ProviderConfig
import com.example.pulseforge.providers.ProviderUrlValidator
import com.example.pulseforge.providers.ProvidersCatalog
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalStudioPalette
import java.util.UUID

@Composable
fun ProvidersScreen(
    providers: List<ProviderConfig>,
    catalog: ProvidersCatalog,
    statusBanner: String?,
    routingMode: AiRoutingMode = AiRoutingMode.CLOUD_FIRST,
    autoSwitchMode: Boolean = true,
    localPortInput: String = "11434",
    localProbes: List<LocalServerProbeResult> = emptyList(),
    localScanBusy: Boolean = false,
    onSelectRoutingMode: (AiRoutingMode) -> Unit = {},
    onToggleAutoSwitch: (Boolean) -> Unit = {},
    onUpdateLocalPort: (String) -> Unit = {},
    onScanLocal: () -> Unit = {},
    onActivateProbe: (LocalServerProbeResult) -> Unit = {},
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
    localHostInput: String = "127.0.0.1",
    onUpdateLocalHost: (String) -> Unit = {},
    healthCheckingId: String? = null,
    onCheckHealth: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val palette = LocalStudioPalette.current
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
                    containerColor = palette.primary,
                    contentColor = palette.background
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
                    .background(palette.primary.copy(alpha = 0.14f))
                    .border(1.dp, palette.primary.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                    .clickable(onClick = onClearBanner)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = statusBanner,
                    style = MaterialTheme.typography.labelSmall.copy(color = palette.textPrimary),
                    modifier = Modifier.weight(1f)
                )
                Text("OK", style = MaterialTheme.typography.labelSmall.copy(color = palette.primary, fontWeight = FontWeight.Bold))
            }
        }

        if (subTab == 0) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 80.dp)
            ) {
                item(key = "local_mode_b_card") {
                    LocalModelBridgeCard(
                        routingMode = routingMode,
                        autoSwitchMode = autoSwitchMode,
                        localPortInput = localPortInput,
                        localProbes = localProbes,
                        localScanBusy = localScanBusy,
                        onSelectRoutingMode = onSelectRoutingMode,
                        onToggleAutoSwitch = onToggleAutoSwitch,
                        onUpdateLocalPort = onUpdateLocalPort,
                        onScanLocal = onScanLocal,
                        onActivateProbe = onActivateProbe,
                        localHostInput = localHostInput,
                        onUpdateLocalHost = onUpdateLocalHost
                    )
                }

                if (providers.isEmpty()) {
                    item(key = "empty_providers") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(palette.surface)
                                .border(1.dp, palette.border, RoundedCornerShape(12.dp))
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Aucun profil enregistré",
                                style = MaterialTheme.typography.titleMedium.copy(color = palette.textPrimary)
                            )
                            Text(
                                text = "Ajoutez un service API du catalogue (Mode A) ou détectez votre serveur local ci-dessus (Mode B).",
                                style = MaterialTheme.typography.bodySmall.copy(color = palette.textSecondary)
                            )
                            Button(
                                onClick = { subTab = 1 },
                                colors = ButtonDefaults.buttonColors(containerColor = palette.secondary, contentColor = palette.background),
                                modifier = Modifier.height(48.dp)
                            ) {
                                Text("Ouvrir le catalogue", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                } else {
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
                            onCheckHealth = { onCheckHealth(provider.id) },
                            isHealthChecking = healthCheckingId == provider.id,
                            onEdit = { editingProvider = provider },
                            onDelete = { onDeleteProvider(provider.id) }
                        )
                    }
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(palette.secondary.copy(alpha = 0.12f))
                    .border(1.dp, palette.secondary.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "⚠ ${catalog.disclaimer}",
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = palette.secondary,
                        fontWeight = FontWeight.Bold
                    ),
                    modifier = Modifier.weight(1f)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        onClick = { catalogPicker.launch(arrayOf("application/json", "*/*")) },
                        modifier = Modifier.height(48.dp)
                    ) {
                        Icon(Icons.Filled.FileUpload, contentDescription = null, modifier = Modifier.size(16.dp), tint = palette.primary)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Importer JSON", color = palette.primary)
                    }
                    IconButton(
                        onClick = onResetCatalog,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Restaurer catalogue", tint = palette.textSecondary)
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
        ResponsiveProviderEditorDialog(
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
    val palette = LocalStudioPalette.current
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .height(48.dp)
            .padding(vertical = 4.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) palette.secondary else palette.surface)
            .border(1.dp, if (selected) palette.secondary else palette.border, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                color = if (selected) palette.background else palette.textPrimary,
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
    onDelete: () -> Unit,
    onCheckHealth: () -> Unit = {},
    isHealthChecking: Boolean = false
) {
    val palette = LocalStudioPalette.current
    val isLocal = provider.looksLocal()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(palette.surface)
            .border(
                1.dp,
                if (provider.enabled) palette.border else palette.danger.copy(alpha = 0.35f),
                RoundedCornerShape(10.dp)
            )
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "#${index + 1}",
                style = MaterialTheme.typography.labelMedium.copy(color = palette.secondary, fontWeight = FontWeight.Bold),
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
                    tint = if (!isFirst) palette.textPrimary else palette.textMuted.copy(alpha = 0.3f),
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
                    tint = if (!isLast) palette.textPrimary else palette.textMuted.copy(alpha = 0.3f),
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = provider.name,
                    style = MaterialTheme.typography.titleSmall.copy(color = palette.textPrimary),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (isLocal) "LOCAL" else KeystoreSecretVault.maskKey(provider.hasApiKey),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        color = if (isLocal) palette.secondary else if (provider.hasApiKey) palette.positive else palette.textMuted
                    )
                )
                provider.lastLatencyMs?.let { ms ->
                    Text(
                        text = "${ms}ms",
                        style = MaterialTheme.typography.labelSmall.copy(color = palette.primary, fontWeight = FontWeight.Bold)
                    )
                }
            }
            Text(
                text = "Modèle : ${provider.modelId.ifBlank { "Auto" }} · T=${provider.temperature} · ${provider.maxTokens}t",
                style = MaterialTheme.typography.labelSmall.copy(color = palette.textSecondary),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            provider.lastError?.let { err ->
                Text(
                    text = "⚠ $err",
                    style = MaterialTheme.typography.labelSmall.copy(color = palette.danger),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Switch(
            checked = provider.enabled,
            onCheckedChange = { onToggleEnabled() },
            colors = SwitchDefaults.colors(
                checkedThumbColor = palette.background,
                checkedTrackColor = palette.primary
            )
        )

        IconButton(onClick = onDiscoverModels, modifier = Modifier.size(48.dp)) {
            Icon(Icons.Filled.Sync, contentDescription = "Découvrir modèles", tint = palette.primary, modifier = Modifier.size(18.dp))
        }
        IconButton(
            onClick = onCheckHealth,
            enabled = !isHealthChecking,
            modifier = Modifier.size(48.dp).testTag("provider_health_${provider.id}")
        ) {
            Icon(
                Icons.Filled.NetworkCheck,
                contentDescription = "Vérifier santé et latence de ${provider.name}",
                tint = if (isHealthChecking) palette.secondary else palette.positive,
                modifier = Modifier.size(18.dp)
            )
        }
        IconButton(onClick = onTest, modifier = Modifier.size(48.dp)) {
            Icon(Icons.Filled.Refresh, contentDescription = "Tester réponse JSON de ${provider.name}", tint = palette.primary, modifier = Modifier.size(18.dp))
        }
        IconButton(onClick = onEdit, modifier = Modifier.size(48.dp)) {
            Icon(Icons.Filled.Edit, contentDescription = "Éditer ${provider.name}", tint = palette.textPrimary, modifier = Modifier.size(18.dp))
        }
        IconButton(onClick = onDelete, modifier = Modifier.size(48.dp)) {
            Icon(Icons.Filled.Delete, contentDescription = "Supprimer ${provider.name}", tint = palette.danger, modifier = Modifier.size(18.dp))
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
    val palette = LocalStudioPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(palette.surface)
            .border(1.dp, palette.border, RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "$rank.",
            style = MaterialTheme.typography.labelMedium.copy(color = palette.secondary, fontWeight = FontWeight.Bold),
            modifier = Modifier.width(24.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = entry.name,
                style = MaterialTheme.typography.titleSmall.copy(color = palette.textPrimary)
            )
            Text(
                text = entry.quota,
                style = MaterialTheme.typography.labelSmall.copy(color = palette.positive)
            )
            Text(
                text = entry.baseUrl,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    color = palette.textMuted,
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
            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(15.dp), tint = palette.textSecondary)
            Spacer(modifier = Modifier.width(4.dp))
            Text("Obtenir une clé", color = palette.textPrimary)
        }
        Button(
            onClick = onAdd,
            colors = ButtonDefaults.buttonColors(containerColor = palette.primary, contentColor = palette.background),
            modifier = Modifier
                .height(48.dp)
                .testTag("catalog_add_${entry.id}")
        ) {
            Text("Ajouter", fontWeight = FontWeight.Bold)
        }
    }
}

