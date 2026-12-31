package com.example.pulseforge.ui.mastering

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.pulseforge.mastering.AcousticFingerprint
import com.example.pulseforge.mastering.AlbumCoherenceSummary
import com.example.pulseforge.mastering.AudioLookupMatch
import com.example.pulseforge.mastering.AudioTags
import com.example.pulseforge.mastering.MasteringTagsAndIds
import com.example.pulseforge.mastering.TagCleanupPreview
import com.example.pulseforge.mastering.TagSuggestion
import com.example.pulseforge.mastering.WatermarkDetectionResult
import com.example.pulseforge.mastering.WatermarkSettings
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalStudioPalette
import java.util.Locale

@Composable
fun MasteringTagsTab(
    tags: AudioTags,
    cleanupPreview: TagCleanupPreview?,
    tagSuggestion: TagSuggestion?,
    fingerprint: AcousticFingerprint?,
    acoustIdKey: String,
    lookupMatches: List<AudioLookupMatch>,
    lookupBusy: Boolean,
    watermark: WatermarkSettings,
    watermarkDetection: WatermarkDetectionResult?,
    onUpdateTags: (AudioTags) -> Unit,
    onPreviewCleanup: (Boolean) -> Unit,
    onApplyCleanup: () -> Unit,
    onDismissCleanup: () -> Unit,
    onSuggestTags: () -> Unit,
    onApplySuggestion: () -> Unit,
    onDismissSuggestion: () -> Unit,
    onComputeFingerprint: () -> Unit,
    onAcoustIdKeyChange: (String) -> Unit,
    onLookupAcoustId: () -> Unit,
    onApplyLookupMatch: (AudioLookupMatch) -> Unit,
    onUpdateWatermark: ((WatermarkSettings) -> WatermarkSettings) -> Unit,
    onDetectWatermark: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalStudioPalette.current
    var preserveRights by remember { mutableStateOf(true) }
    val idCheck = remember(tags) { MasteringTagsAndIds.validateIdentifiers(tags) }

    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        M5Card("Tags & Métadonnées (${tags.formatDetected})") {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(tags.title, { onUpdateTags(tags.copy(title = it)) }, label = { Text("Titre", fontSize = 10.sp) }, singleLine = true, modifier = Modifier.weight(1f))
                OutlinedTextField(tags.artist, { onUpdateTags(tags.copy(artist = it)) }, label = { Text("Artiste", fontSize = 10.sp) }, singleLine = true, modifier = Modifier.weight(1f))
                OutlinedTextField(tags.album, { onUpdateTags(tags.copy(album = it)) }, label = { Text("Album", fontSize = 10.sp) }, singleLine = true, modifier = Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(tags.genre, { onUpdateTags(tags.copy(genre = it)) }, label = { Text("Genre", fontSize = 10.sp) }, singleLine = true, modifier = Modifier.weight(1f))
                OutlinedTextField(tags.mood, { onUpdateTags(tags.copy(mood = it)) }, label = { Text("Ambiance", fontSize = 10.sp) }, singleLine = true, modifier = Modifier.weight(1f))
                OutlinedTextField(tags.bpm, { onUpdateTags(tags.copy(bpm = it)) }, label = { Text("BPM", fontSize = 10.sp) }, singleLine = true, modifier = Modifier.weight(0.6f))
                OutlinedTextField(tags.musicalKey, { onUpdateTags(tags.copy(musicalKey = it)) }, label = { Text("Tonalité", fontSize = 10.sp) }, singleLine = true, modifier = Modifier.weight(0.8f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(tags.credits, { onUpdateTags(tags.copy(credits = it)) }, label = { Text("Crédits", fontSize = 10.sp) }, singleLine = true, modifier = Modifier.weight(1f))
                OutlinedTextField(tags.copyright, { onUpdateTags(tags.copy(copyright = it)) }, label = { Text("Droits / Copyright", fontSize = 10.sp) }, singleLine = true, modifier = Modifier.weight(1f))
                OutlinedTextField(tags.comment, { onUpdateTags(tags.copy(comment = it)) }, label = { Text("Commentaire", fontSize = 10.sp) }, singleLine = true, modifier = Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Switch(checked = preserveRights, onCheckedChange = { preserveRights = it })
                Text("Conserver droits/ISRC", color = palette.textSecondary, fontSize = 10.sp, modifier = Modifier.weight(1f))
                OutlinedButton(onClick = { onPreviewCleanup(preserveRights) }, modifier = Modifier.height(48.dp).testTag("tags_clean_preview_btn")) {
                    Icon(Icons.Filled.CleaningServices, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Aperçu nettoyage", fontSize = 10.sp)
                }
                OutlinedButton(onClick = onSuggestTags, modifier = Modifier.height(48.dp).testTag("tags_suggest_btn")) {
                    Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Suggérer", fontSize = 10.sp)
                }
            }

            cleanupPreview?.let { prev ->
                Column(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(palette.surface).padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(if (prev.diffs.isEmpty()) "Aucun défaut de métadonnées détecté." else "Aperçu avant / après (${prev.diffs.size} champ(s))", color = palette.secondary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    prev.diffs.forEach { d ->
                        Text("• ${d.fieldLabel} (${d.reason}) : « ${d.before} » → « ${d.after} »", color = palette.textSecondary, fontSize = 9.sp)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onDismissCleanup, modifier = Modifier.height(48.dp)) { Text("Fermer", fontSize = 10.sp) }
                        if (prev.diffs.isNotEmpty()) {
                            Button(onClick = onApplyCleanup, colors = ButtonDefaults.buttonColors(containerColor = palette.positive, contentColor = palette.background), modifier = Modifier.height(48.dp)) {
                                Text("Appliquer", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            tagSuggestion?.let { s ->
                Column(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(palette.primary.copy(alpha = 0.12f)).padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text("Suggestion (${s.sourceLabel}) : « ${s.title} » · ${s.genre} · ${s.mood}", color = palette.primary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Text("Mots-clés : ${s.keywords}", color = palette.textSecondary, fontSize = 9.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onDismissSuggestion, modifier = Modifier.height(48.dp)) { Text("Rejeter", fontSize = 10.sp) }
                        Button(onClick = onApplySuggestion, colors = ButtonDefaults.buttonColors(containerColor = palette.primary, contentColor = palette.background), modifier = Modifier.height(48.dp)) {
                            Text("Valider", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        M5Card("Identifiants officiels (validation ISO / GS1 — jamais inventés)") {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(tags.isrc, { onUpdateTags(tags.copy(isrc = it)) }, label = { Text("ISRC", fontSize = 10.sp) }, isError = !idCheck.isrcValid, singleLine = true, modifier = Modifier.weight(1f))
                OutlinedTextField(tags.iswc, { onUpdateTags(tags.copy(iswc = it)) }, label = { Text("ISWC", fontSize = 10.sp) }, isError = !idCheck.iswcValid, singleLine = true, modifier = Modifier.weight(1f))
                OutlinedTextField(tags.upcEan, { onUpdateTags(tags.copy(upcEan = it)) }, label = { Text("UPC / EAN", fontSize = 10.sp) }, isError = !idCheck.upcValid, singleLine = true, modifier = Modifier.weight(1f))
            }
            Text("ISRC : ${idCheck.isrcMessage}", color = if (idCheck.isrcValid) palette.positive else palette.danger, fontSize = 9.sp, fontFamily = JetBrainsMonoFontFamily)
            Text("ISWC : ${idCheck.iswcMessage}", color = if (idCheck.iswcValid) palette.positive else palette.danger, fontSize = 9.sp, fontFamily = JetBrainsMonoFontFamily)
            Text("UPC/EAN : ${idCheck.upcMessage}", color = if (idCheck.upcValid) palette.positive else palette.danger, fontSize = 9.sp, fontFamily = JetBrainsMonoFontFamily)
        }

        M5Card("Empreinte Chromaprint (11 025 Hz) & Identification AcoustID") {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(onClick = onComputeFingerprint, modifier = Modifier.height(48.dp).testTag("tags_fingerprint_btn")) {
                    Icon(Icons.Filled.Fingerprint, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Empreinte", fontSize = 10.sp)
                }
                OutlinedTextField(acoustIdKey, onAcoustIdKeyChange, label = { Text("Clé AcoustID (acoustid.org/new-application)", fontSize = 9.sp) }, singleLine = true, modifier = Modifier.weight(1f))
                Button(
                    onClick = onLookupAcoustId,
                    enabled = !lookupBusy,
                    colors = ButtonDefaults.buttonColors(containerColor = palette.primary, contentColor = palette.background),
                    modifier = Modifier.height(48.dp).testTag("tags_acoustid_lookup_btn")
                ) {
                    Text(if (lookupBusy) "…" else "Identifier", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
            }
            fingerprint?.let { fp ->
                Text(
                    "Empreinte : ${fp.subFingerprints.size} sous-empreintes · ${fmt1(fp.durationSec)} s (à valider contre fpcalc officiel).",
                    color = palette.positive,
                    fontSize = 9.sp,
                    fontFamily = JetBrainsMonoFontFamily
                )
            }
            lookupMatches.forEach { m ->
                Row(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(7.dp)).background(palette.surface).padding(8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("${m.title.ifBlank { "Titre inconnu" }} — ${m.artist.ifBlank { "Artiste inconnu" }}", color = palette.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        Text("Score ${(m.score * 100).toInt()} % · ${m.release} ${if (m.isrc.isNotBlank()) "· ISRC ${m.isrc}" else ""}", color = palette.textMuted, fontSize = 9.sp)
                    }
                    OutlinedButton(onClick = { onApplyLookupMatch(m) }, modifier = Modifier.height(48.dp)) {
                        Text("Appliquer", fontSize = 10.sp)
                    }
                }
            }
        }

        M5Card("Watermark personnel (étalement de spectre — indice technique, non preuve juridique)") {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Filled.Security, contentDescription = null, tint = palette.secondary, modifier = Modifier.size(16.dp))
                    Text("Ajouter uniquement à l'export", color = palette.textPrimary, fontSize = 11.sp)
                }
                Switch(checked = watermark.enabledOnExport, onCheckedChange = { en -> onUpdateWatermark { it.copy(enabledOnExport = en) } })
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(watermark.ownerId, { v -> onUpdateWatermark { it.copy(ownerId = v.take(10)) } }, label = { Text("ID propriétaire (10 car.)", fontSize = 10.sp) }, singleLine = true, modifier = Modifier.weight(1f))
                OutlinedTextField(watermark.secretKey, { v -> onUpdateWatermark { it.copy(secretKey = v) } }, label = { Text("Clé secrète", fontSize = 10.sp) }, singleLine = true, modifier = Modifier.weight(1f))
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Switch(checked = watermark.audiblePreviewTag, onCheckedChange = { en -> onUpdateWatermark { it.copy(audiblePreviewTag = en) } })
                Text("Tag sonore discret sur l'aperçu", color = palette.textSecondary, fontSize = 10.sp, modifier = Modifier.weight(1f))
                OutlinedButton(onClick = onDetectWatermark, modifier = Modifier.height(48.dp).testTag("watermark_detect_btn")) {
                    Text("Détecter", fontSize = 10.sp)
                }
            }
            Column {
                Text("Intensité spread-spectrum : ${(watermark.strength * 1000).toInt() / 10.0} ‰", color = palette.textSecondary, fontSize = 9.sp)
                Slider(
                    value = watermark.strength.toFloat(),
                    onValueChange = { v -> onUpdateWatermark { it.copy(strength = v.toDouble()) } },
                    valueRange = 0.002f..0.025f,
                    colors = SliderDefaults.colors(thumbColor = palette.secondary, activeTrackColor = palette.secondary),
                    modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize()
                )
            }
            watermarkDetection?.let { det ->
                Text(det.message + " (confiance ${(det.confidence * 100).toInt()} %)", color = if (det.detected) palette.positive else palette.secondary, fontSize = 10.sp, fontFamily = JetBrainsMonoFontFamily)
            }
        }
    }
}

@Composable
fun MasteringAlbumTab(
    summary: AlbumCoherenceSummary,
    useAesCap: Boolean,
    onToggleAesCap: (Boolean) -> Unit,
    onAddCurrentTrack: () -> Unit,
    onImportTrack: (android.net.Uri) -> Unit,
    onMoveTrack: (Int, Int) -> Unit,
    onRemoveTrack: (String) -> Unit,
    onUpdateGap: (String, Double) -> Unit,
    onBatchCleanTags: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalStudioPalette.current
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onImportTrack(uri)
    }

    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            MetricCard("Titres", "${summary.tracks.size}", "Album", palette.primary, Modifier.weight(1f))
            MetricCard("Cible Album", "${fmt1(summary.targetAlbumLufs)} LUFS", if (useAesCap) "AES TD1008" else "Libre", palette.positive, Modifier.weight(1f))
            MetricCard("Écart initial", "${fmt1(summary.spreadBeforeLu)} LU", "Max ${fmt1(summary.loudestTrackLufs)}", palette.secondary, Modifier.weight(1f))
            MetricCard("Durée totale", "${fmt1(summary.totalDurationSec)} s", "Pistes + silences", palette.textPrimary, Modifier.weight(1f))
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Switch(checked = useAesCap, onCheckedChange = onToggleAesCap)
            Text("AES TD1008", color = palette.textSecondary, fontSize = 10.sp, modifier = Modifier.weight(1f))
            OutlinedButton(onClick = onBatchCleanTags, modifier = Modifier.height(48.dp)) {
                Text("Nettoyer tags (lot)", fontSize = 10.sp)
            }
            OutlinedButton(onClick = { importLauncher.launch(arrayOf("audio/*")) }, modifier = Modifier.height(48.dp)) {
                Text("Importer", fontSize = 10.sp)
            }
            Button(
                onClick = onAddCurrentTrack,
                colors = ButtonDefaults.buttonColors(containerColor = palette.primary, contentColor = palette.background),
                modifier = Modifier.height(48.dp).testTag("album_add_current_btn")
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(4.dp))
                Text("Ajouter actuel", fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
        }

        if (summary.tracks.isEmpty()) {
            Text(
                "Ajoutez le master courant ou importez plusieurs titres pour harmoniser la loudness, la couleur tonale, l'ordre et les silences inter-pistes.",
                color = palette.textMuted,
                fontSize = 11.sp
            )
        } else {
            summary.tracks.forEachIndexed { idx, t ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(9.dp))
                        .background(palette.console)
                        .border(1.dp, if (t.duplicateOfTrackName != null) palette.danger else palette.borderSubtle, RoundedCornerShape(9.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Text("${idx + 1}. ${t.name}", color = palette.textPrimary, fontWeight = FontWeight.Bold, fontSize = 12.sp, modifier = Modifier.weight(1f))
                        IconButton(enabled = idx > 0, onClick = { onMoveTrack(idx, idx - 1) }) {
                            Icon(Icons.Filled.ArrowUpward, contentDescription = "Monter", tint = if (idx > 0) palette.primary else palette.textMuted)
                        }
                        IconButton(enabled = idx < summary.tracks.lastIndex, onClick = { onMoveTrack(idx, idx + 1) }) {
                            Icon(Icons.Filled.ArrowDownward, contentDescription = "Descendre", tint = if (idx < summary.tracks.lastIndex) palette.primary else palette.textMuted)
                        }
                        IconButton(onClick = { onRemoveTrack(t.id) }) {
                            Icon(Icons.Filled.Delete, contentDescription = "Retirer", tint = palette.danger)
                        }
                    }
                    Text(
                        "${fmt1(t.integratedLufs)} LUFS · ${fmt2(t.truePeakDbTp)} dBTP · Gain cohérence ${sign1(t.suggestedGainDb)} dB · Tilt ${sign1(t.suggestedTiltDb)} dB · Silence fin ${fmt1(t.gapAfterSec)} s",
                        color = palette.positive,
                        fontSize = 9.sp,
                        fontFamily = JetBrainsMonoFontFamily
                    )
                    if (t.duplicateOfTrackName != null) {
                        Text("⚠ Doublon acoustique détecté : similaire à « ${t.duplicateOfTrackName} »", color = palette.danger, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                    Slider(
                        value = t.gapAfterSec.toFloat().coerceIn(0f, 8f),
                        onValueChange = { onUpdateGap(t.id, it.toDouble()) },
                        valueRange = 0f..8f,
                        colors = SliderDefaults.colors(thumbColor = palette.secondary, activeTrackColor = palette.secondary),
                        modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize()
                    )
                }
            }
        }
    }
}

@Composable
private fun M5Card(title: String, content: @Composable () -> Unit) {
    val palette = LocalStudioPalette.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(palette.console)
            .border(1.dp, palette.border, RoundedCornerShape(10.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(title, color = palette.primary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
        content()
    }
}

private fun fmt1(v: Double): String = String.format(Locale.FRANCE, "%.1f", v)
private fun fmt2(v: Double): String = String.format(Locale.FRANCE, "%.2f", v)
private fun sign1(v: Double): String = String.format(Locale.FRANCE, "%+.1f", v)
