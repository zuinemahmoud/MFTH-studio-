package com.example.pulseforge.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BatterySaver
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.pulseforge.core.ErrorJournal
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalStudioPalette

@Composable
fun MfthSplashOverlay(
    visible: Boolean,
    onDismiss: () -> Unit
) {
    val palette = LocalStudioPalette.current
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(),
        exit = fadeOut()
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        listOf(
                            palette.primary.copy(alpha = 0.24f),
                            palette.background,
                            palette.background
                        )
                    )
                )
                .clickable(onClick = onDismiss)
                .testTag("mfth_splash_overlay"),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(24.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(palette.console)
                        .border(
                            2.dp,
                            Brush.linearGradient(listOf(palette.primary, palette.secondary)),
                            RoundedCornerShape(20.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.GraphicEq,
                        contentDescription = "MFTH Studio PulseForge",
                        tint = palette.primary,
                        modifier = Modifier.size(38.dp)
                    )
                }
                Text(
                    text = "MFTH STUDIO",
                    style = MaterialTheme.typography.labelMedium.copy(
                        color = palette.secondary,
                        letterSpacing = 3.sp,
                        fontWeight = FontWeight.Bold
                    )
                )
                Text(
                    text = "PulseForge",
                    style = MaterialTheme.typography.headlineMedium.copy(
                        color = palette.textPrimary,
                        fontWeight = FontWeight.ExtraBold
                    )
                )
                Text(
                    text = "Audio temps réel · IA locale & distante",
                    style = MaterialTheme.typography.bodySmall.copy(color = palette.textSecondary)
                )
            }
        }
    }
}

@Composable
fun FirstLaunchTutorialDialog(
    onOpenWiki: () -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalStudioPalette.current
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
            val maxH = (maxHeight - 16.dp).coerceAtLeast(240.dp)
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = palette.console,
                modifier = Modifier
                    .fillMaxWidth(0.94f)
                    .widthIn(max = 560.dp)
                    .heightIn(max = maxH)
                    .border(
                        1.5.dp,
                        Brush.linearGradient(listOf(palette.primary, palette.secondary)),
                        RoundedCornerShape(18.dp)
                    )
            ) {
                Column(
                    modifier = Modifier
                        .padding(16.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Bienvenue dans PulseForge · MFTH Studio",
                        style = MaterialTheme.typography.titleMedium.copy(
                            color = palette.textPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    )
                    Text(
                        text = "Prise en main rapide en 30 secondes :",
                        style = MaterialTheme.typography.bodySmall.copy(color = palette.secondary)
                    )
                    listOf(
                        "1. Composer (Rack & Partition)" to "Appui court pour poser un pas, appui long pour vélocité/probabilité.",
                        "2. Bouton IA flottant (en bas à droite)" to "Menu Intelligent adaptatif : prompts contextuels, thèmes (11 styles), audio Stable/Bluetooth et raccourcis.",
                        "3. IA Mode A (API) & Mode B (Local)" to "Utilisez vos clés chiffrées ou détectez un modèle local sur le téléphone sans coupure.",
                        "4. Profil portable & Wiki IA" to "Sauvegardez vos préférences en un fichier JSON depuis le menu « À propos MFTH »."
                    ).forEach { (head, body) ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(palette.surface)
                                .padding(10.dp)
                        ) {
                            Text(head, style = MaterialTheme.typography.labelMedium.copy(color = palette.primary, fontWeight = FontWeight.Bold))
                            Text(body, style = MaterialTheme.typography.bodySmall.copy(color = palette.textSecondary, fontSize = 12.sp))
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                onDismiss()
                                onOpenWiki()
                            },
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Text("Ouvrir le Wiki IA", color = palette.primary)
                        }
                        Button(
                            onClick = onDismiss,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = palette.secondary,
                                contentColor = palette.background
                            ),
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Text("Commencer", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AboutMfthDialog(
    lowPowerMode: Boolean,
    onToggleLowPower: (Boolean) -> Unit,
    onBuildPortableProfileJson: () -> String,
    onImportPortableProfileJson: (String) -> Result<String>,
    onOpenWiki: () -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalStudioPalette.current
    val context = LocalContext.current
    var statusMsg by remember { mutableStateOf<String?>(null) }
    var journalEntries by remember { mutableStateOf(ErrorJournal.snapshot()) }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(onBuildPortableProfileJson().toByteArray(Charsets.UTF_8))
                }
            }.onSuccess {
                statusMsg = "Profil portable MFTH exporté avec succès."
            }.onFailure { err ->
                statusMsg = "Export refusé : ${err.message}"
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val raw = runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
            }.getOrNull()
            if (raw != null) {
                onImportPortableProfileJson(raw)
                    .onSuccess { msg -> statusMsg = msg }
                    .onFailure { err -> statusMsg = "Import refusé : ${err.message}" }
            }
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
            val maxH = (maxHeight - 16.dp).coerceAtLeast(260.dp)
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = palette.console,
                modifier = Modifier
                    .fillMaxWidth(0.95f)
                    .widthIn(max = 720.dp)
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
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Filled.Info, contentDescription = null, tint = palette.primary)
                            Column {
                                Text(
                                    text = "À propos · MFTH Studio",
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        color = palette.textPrimary,
                                        fontWeight = FontWeight.Bold
                                    )
                                )
                                Text(
                                    text = "PulseForge v1.0 · Audio temps réel & IA hybride",
                                    style = MaterialTheme.typography.labelSmall.copy(color = palette.secondary)
                                )
                            }
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Filled.Close, contentDescription = "Fermer", tint = palette.textSecondary)
                        }
                    }

                    statusMsg?.let { msg ->
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.labelSmall.copy(color = palette.positive, fontWeight = FontWeight.Bold),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(palette.positive.copy(alpha = 0.14f))
                                .padding(8.dp)
                        )
                    }

                    // Battery & Memory Saver Toggle
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.surface)
                            .border(1.dp, palette.border, RoundedCornerShape(10.dp))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.BatterySaver, contentDescription = null, tint = palette.positive)
                            Column {
                                Text(
                                    text = "Économie batterie & mémoire",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        color = palette.textPrimary,
                                        fontWeight = FontWeight.Bold
                                    )
                                )
                                Text(
                                    text = "Réduit la fréquence de rafraîchissement télémétrie & animations",
                                    style = MaterialTheme.typography.labelSmall.copy(color = palette.textSecondary, fontSize = 10.sp)
                                )
                            }
                        }
                        Switch(
                            checked = lowPowerMode,
                            onCheckedChange = onToggleLowPower,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = palette.background,
                                checkedTrackColor = palette.positive
                            ),
                            modifier = Modifier.testTag("low_power_mode_switch")
                        )
                    }

                    // Portable Profile JSON
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.surface)
                            .border(1.dp, palette.border, RoundedCornerShape(10.dp))
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Profil portable JSON (sans clés secrètes)",
                            style = MaterialTheme.typography.labelMedium.copy(color = palette.primary, fontWeight = FontWeight.Bold)
                        )
                        Text(
                            text = "Inclut thème actif, réglage audio/batterie, actions épinglées, prompt système et profils API publics.",
                            style = MaterialTheme.typography.bodySmall.copy(color = palette.textSecondary, fontSize = 11.sp)
                        )
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedButton(
                                onClick = { exportLauncher.launch("pulseforge_mfth_profile.json") },
                                modifier = Modifier.weight(1f).height(48.dp)
                            ) {
                                Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp), tint = palette.primary)
                                Spacer(Modifier.width(4.dp))
                                Text("Exporter", color = palette.primary, fontSize = 12.sp)
                            }
                            OutlinedButton(
                                onClick = { importLauncher.launch(arrayOf("application/json", "*/*")) },
                                modifier = Modifier.weight(1f).height(48.dp)
                            ) {
                                Icon(Icons.Filled.FileUpload, contentDescription = null, modifier = Modifier.size(16.dp), tint = palette.secondary)
                                Spacer(Modifier.width(4.dp))
                                Text("Importer", color = palette.secondary, fontSize = 12.sp)
                            }
                            OutlinedButton(
                                onClick = {
                                    copyToClipboard(context, "Profil PulseForge", onBuildPortableProfileJson())
                                    statusMsg = "Profil JSON copié dans le presse-papier."
                                },
                                modifier = Modifier.height(48.dp)
                            ) {
                                Icon(Icons.Filled.ContentCopy, contentDescription = "Copier profil", modifier = Modifier.size(16.dp), tint = palette.textPrimary)
                            }
                        }
                    }

                    // Internal Error Journal
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.surface)
                            .border(1.dp, palette.border, RoundedCornerShape(10.dp))
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Filled.BugReport, contentDescription = null, tint = palette.secondary, modifier = Modifier.size(16.dp))
                                Text(
                                    text = "Journal interne (${journalEntries.size})",
                                    style = MaterialTheme.typography.labelMedium.copy(color = palette.secondary, fontWeight = FontWeight.Bold)
                                )
                            }
                            Row {
                                TextButton(onClick = {
                                    copyToClipboard(context, "Journal MFTH", ErrorJournal.exportReport("1.0"))
                                    statusMsg = "Journal copié dans le presse-papier."
                                }) {
                                    Text("Copier", color = palette.primary)
                                }
                                TextButton(onClick = {
                                    ErrorJournal.clear()
                                    journalEntries = ErrorJournal.snapshot()
                                }) {
                                    Text("Vider", color = palette.danger)
                                }
                            }
                        }
                        if (journalEntries.isEmpty()) {
                            Text(
                                text = "Aucune erreur ou coupure enregistrée durant cette session.",
                                style = MaterialTheme.typography.labelSmall.copy(color = palette.positive)
                            )
                        } else {
                            journalEntries.takeLast(5).reversed().forEach { entry ->
                                Text(
                                    text = "[${entry.severity.label}/${entry.tag}] ${entry.message}",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        color = palette.textSecondary,
                                        fontSize = 10.sp
                                    ),
                                    maxLines = 2
                                )
                            }
                        }
                    }

                    // Changelog
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.surface)
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text("Journal des nouveautés MFTH Studio", style = MaterialTheme.typography.labelMedium.copy(color = palette.primary, fontWeight = FontWeight.Bold))
                        Text(
                            text = "• AudioFocus + veille DSP silencieuse zéro décrochage & alerte charge CPU élevée.\n" +
                                "• Actions rapides enrichies (Hats OFF, Swing +, Mix Neutre, IA Dub/Funk/DnB), ordre ↑/↓ conservé dans le profil portable.\n" +
                                "• Bibliothèque de 10 presets intégrés, recherche sans accents, export JSON individuel & global avec validation des bornes.\n" +
                                "• Suggestions IA enrichies (vélocités plates, presets, Auto/Live, Mode A/B/offline) avec compteur.",
                            style = MaterialTheme.typography.bodySmall.copy(color = palette.textSecondary, fontSize = 11.sp)
                        )
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                onDismiss()
                                onOpenWiki()
                            },
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.HelpOutline, contentDescription = null, modifier = Modifier.size(16.dp), tint = palette.primary)
                            Spacer(Modifier.width(4.dp))
                            Text("Wiki IA", color = palette.primary)
                        }
                        Button(
                            onClick = onDismiss,
                            colors = ButtonDefaults.buttonColors(containerColor = palette.primary, contentColor = palette.background),
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Text("Fermer", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun InteractiveWikiDialog(
    onNavigateTab: (String) -> Unit,
    onAskWikiAi: (question: String, offlineFallback: String, onDone: (source: String, answer: String) -> Unit) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalStudioPalette.current
    var query by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf(WikiCategory.ALL) }
    var aiQuestion by remember { mutableStateOf("") }
    var aiAnswer by remember { mutableStateOf<Pair<String, String>?>(null) }
    var aiLoading by remember { mutableStateOf(false) }

    val articles = remember(query, selectedCategory) { InteractiveWikiCatalog.search(query, selectedCategory) }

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
            val maxH = (maxHeight - 16.dp).coerceAtLeast(280.dp)
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = palette.console,
                modifier = Modifier
                    .fillMaxWidth(0.95f)
                    .widthIn(max = 760.dp)
                    .heightIn(max = maxH)
                    .border(1.5.dp, palette.secondary.copy(alpha = 0.7f), RoundedCornerShape(18.dp))
            ) {
                Column(
                    modifier = Modifier
                        .padding(14.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.AutoMirrored.Filled.HelpOutline, contentDescription = null, tint = palette.secondary)
                            Text(
                                text = "Wiki interactif & Assistant IA",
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

                    // Ask Wiki AI bar
                    val submitAiWiki: () -> Unit = {
                        val q = aiQuestion.trim()
                        if (q.isNotEmpty() && !aiLoading) {
                            aiLoading = true
                            val fallback = InteractiveWikiCatalog.buildOfflineAnswer(q)
                            onAskWikiAi(q, fallback) { src, ans ->
                                aiAnswer = src to ans
                                aiLoading = false
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedTextField(
                            value = aiQuestion,
                            onValueChange = { aiQuestion = it },
                            placeholder = { Text("Poser une question sur l'app…", fontSize = 12.sp) },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = palette.primary,
                                unfocusedBorderColor = palette.border,
                                focusedTextColor = palette.textPrimary,
                                unfocusedTextColor = palette.textPrimary
                            ),
                            modifier = Modifier.weight(1f).testTag("wiki_ai_input")
                        )
                        Button(
                            onClick = submitAiWiki,
                            enabled = !aiLoading && aiQuestion.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(containerColor = palette.primary, contentColor = palette.background),
                            modifier = Modifier.height(52.dp).testTag("wiki_ai_send_button")
                        ) {
                            if (aiLoading) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = palette.background)
                            } else {
                                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Demander au Wiki IA", modifier = Modifier.size(18.dp))
                            }
                        }
                    }

                    aiAnswer?.let { (src, ans) ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(palette.primary.copy(alpha = 0.14f))
                                .border(1.dp, palette.primary.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = palette.primary, modifier = Modifier.size(14.dp))
                                Text(src, style = MaterialTheme.typography.labelSmall.copy(color = palette.primary, fontWeight = FontWeight.Bold))
                            }
                            Text(ans, style = MaterialTheme.typography.bodySmall.copy(color = palette.textPrimary))
                        }
                    }

                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = palette.textMuted) },
                        placeholder = { Text("Filtrer les guides (lan, midi learn, bluetooth, thème…)", fontSize = 12.sp) },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = palette.secondary,
                            unfocusedBorderColor = palette.border,
                            focusedTextColor = palette.textPrimary,
                            unfocusedTextColor = palette.textPrimary
                        ),
                        modifier = Modifier.fillMaxWidth().testTag("wiki_search_input")
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        WikiCategory.entries.forEach { cat ->
                            val active = selectedCategory == cat
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .height(48.dp)
                                    .padding(vertical = 7.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (active) palette.secondary.copy(alpha = 0.22f) else palette.surface)
                                    .border(1.dp, if (active) palette.secondary else palette.borderSubtle, RoundedCornerShape(8.dp))
                                    .clickable { selectedCategory = cat }
                                    .padding(horizontal = 10.dp)
                                    .testTag("wiki_cat_${cat.name.lowercase()}"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = cat.label,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = if (active) palette.secondary else palette.textSecondary,
                                        fontWeight = FontWeight.Bold
                                    )
                                )
                            }
                        }
                    }

                    articles.forEach { art ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(palette.surface)
                                .border(1.dp, palette.borderSubtle, RoundedCornerShape(10.dp))
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = art.title,
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        color = palette.primary,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(
                                    onClick = {
                                        onNavigateTab(art.tabId)
                                        onDismiss()
                                    }
                                ) {
                                    Text("Aller à ${art.tabLabel}", color = palette.secondary, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                                    Spacer(Modifier.width(3.dp))
                                    Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = palette.secondary, modifier = Modifier.size(14.dp))
                                }
                            }
                            Text(art.summary, style = MaterialTheme.typography.bodySmall.copy(color = palette.textPrimary, fontSize = 12.sp))
                            art.steps.forEach { step ->
                                Text("• $step", style = MaterialTheme.typography.labelSmall.copy(color = palette.textSecondary, fontSize = 11.sp))
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun copyToClipboard(context: Context, label: String, text: String) {
    val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    cb.setPrimaryClip(ClipData.newPlainText(label, text))
}
