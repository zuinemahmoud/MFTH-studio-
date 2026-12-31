package com.example.pulseforge.ui.mastering

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.SurroundSound
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.pulseforge.mastering.DiagnosticIssue
import com.example.pulseforge.mastering.DiagnosticSeverity
import com.example.pulseforge.mastering.MasteringSource
import com.example.pulseforge.mastering.MasteringViewModel
import com.example.pulseforge.mastering.MixReturnSuggestion
import com.example.pulseforge.mastering.MonitorSimMode
import com.example.pulseforge.model.PulseForgeProject
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalStudioPalette
import java.util.Locale

private enum class MasteringSubTab(val label: String, val icon: ImageVector, val tag: String) {
    SUMMARY("Résumé", Icons.Filled.Analytics, "mastering_sub_summary"),
    SPECTRUM("Spectre", Icons.Filled.GraphicEq, "mastering_sub_spectrum"),
    STEREO("Stéréo", Icons.Filled.SurroundSound, "mastering_sub_stereo"),
    DEFECTS("Défauts", Icons.Filled.Warning, "mastering_sub_defects"),
    DIAGNOSTICS("Diagnostic", Icons.Filled.CheckCircle, "mastering_sub_diagnostics"),
    CLEANUP("Nettoyage", Icons.Filled.CleaningServices, "mastering_sub_cleanup"),
    ENRICH("Enrichir", Icons.Filled.AutoAwesome, "mastering_sub_enrich"),
    PROCESS("Traitement", Icons.Filled.Tune, "mastering_sub_process"),
    REFERENCE("Référence", Icons.Filled.CompareArrows, "mastering_sub_reference"),
    PLATFORMS("Plateformes", Icons.Filled.Public, "mastering_sub_platforms"),
    AI("Assistant IA", Icons.Filled.AutoAwesome, "mastering_sub_ai"),
    TAGS("Tags & ID", Icons.Filled.Fingerprint, "mastering_sub_tags"),
    ALBUM("Album", Icons.Filled.LibraryMusic, "mastering_sub_album"),
    EXPORT("Export", Icons.Filled.Download, "mastering_sub_export")
}

@Composable
fun MasteringScreen(
    masteringViewModel: MasteringViewModel,
    project: PulseForgeProject,
    enabledProvidersCount: Int = 0,
    remoteAiRunner: (suspend (String, String, (String) -> Unit) -> Result<Pair<String, String>>)? = null,
    onApplyMixReturn: ((MixReturnSuggestion) -> Unit)? = null,
    onOpenMixer: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val palette = LocalStudioPalette.current
    val selectedSource by masteringViewModel.selectedSource.collectAsStateWithLifecycle()
    val projectBars by masteringViewModel.projectBars.collectAsStateWithLifecycle()
    val target by masteringViewModel.target.collectAsStateWithLifecycle()
    val analysis by masteringViewModel.analysis.collectAsStateWithLifecycle()
    val masteredAnalysis by masteringViewModel.masteredAnalysis.collectAsStateWithLifecycle()
    val progress by masteringViewModel.progress.collectAsStateWithLifecycle()
    val chain by masteringViewModel.chain.collectAsStateWithLifecycle()
    val styles by masteringViewModel.styles.collectAsStateWithLifecycle()
    val canUndo by masteringViewModel.canUndo.collectAsStateWithLifecycle()
    val canRedo by masteringViewModel.canRedo.collectAsStateWithLifecycle()
    val versions by masteringViewModel.versions.collectAsStateWithLifecycle()
    val platformRows by masteringViewModel.platformRows.collectAsStateWithLifecycle()
    val maxLimiterGrDb by masteringViewModel.maxLimiterGrDb.collectAsStateWithLifecycle()
    val isAbPlaying by masteringViewModel.isAbPlaying.collectAsStateWithLifecycle()
    val listenMaster by masteringViewModel.listenMaster.collectAsStateWithLifecycle()
    val highQualityMode by masteringViewModel.highQualityMode.collectAsStateWithLifecycle()
    val codecPreview by masteringViewModel.codecPreview.collectAsStateWithLifecycle()
    val cleanup by masteringViewModel.cleanup.collectAsStateWithLifecycle()
    val enrichment by masteringViewModel.enrichment.collectAsStateWithLifecycle()
    val monitorSource by masteringViewModel.monitorSource.collectAsStateWithLifecycle()
    val monitorSimMode by masteringViewModel.monitorSimMode.collectAsStateWithLifecycle()
    val referenceReport by masteringViewModel.referenceReport.collectAsStateWithLifecycle()
    val aiMessages by masteringViewModel.aiMessages.collectAsStateWithLifecycle()
    val pendingAiProposal by masteringViewModel.pendingAiProposal.collectAsStateWithLifecycle()
    val aiBusy by masteringViewModel.aiBusy.collectAsStateWithLifecycle()
    val aiProgressText by masteringViewModel.aiProgressText.collectAsStateWithLifecycle()
    val guardrailAlerts by masteringViewModel.guardrailAlerts.collectAsStateWithLifecycle()
    val mixReturns by masteringViewModel.mixReturnSuggestions.collectAsStateWithLifecycle()
    val tags by masteringViewModel.tags.collectAsStateWithLifecycle()
    val tagCleanupPreview by masteringViewModel.tagCleanupPreview.collectAsStateWithLifecycle()
    val tagSuggestion by masteringViewModel.tagSuggestion.collectAsStateWithLifecycle()
    val fingerprint by masteringViewModel.fingerprint.collectAsStateWithLifecycle()
    val acoustIdKey by masteringViewModel.acoustIdKey.collectAsStateWithLifecycle()
    val lookupMatches by masteringViewModel.lookupMatches.collectAsStateWithLifecycle()
    val lookupBusy by masteringViewModel.lookupBusy.collectAsStateWithLifecycle()
    val watermark by masteringViewModel.watermark.collectAsStateWithLifecycle()
    val watermarkDetection by masteringViewModel.watermarkDetection.collectAsStateWithLifecycle()
    val albumSummary by masteringViewModel.albumSummary.collectAsStateWithLifecycle()
    val albumUseAesCap by masteringViewModel.albumUseAesCap.collectAsStateWithLifecycle()
    val statusMessage by masteringViewModel.statusMessage.collectAsStateWithLifecycle()

    var activeSubTab by remember { mutableStateOf(MasteringSubTab.SUMMARY) }
    var showStemMenu by remember { mutableStateOf(false) }
    var selectedIssue by remember { mutableStateOf<DiagnosticIssue?>(null) }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            masteringViewModel.importFileAndAnalyze(uri)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(palette.console)
                .border(1.dp, palette.border, RoundedCornerShape(10.dp))
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val isMaster = selectedSource is MasteringSource.ProjectMaster
            val isStem = selectedSource is MasteringSource.ProjectStem
            val isFile = selectedSource is MasteringSource.ImportedFile

            MasteringPillChip(
                text = "Master",
                selected = isMaster,
                accent = palette.primary,
                onClick = masteringViewModel::selectMasterSource,
                tag = "mastering_src_master"
            )

            Box {
                MasteringPillChip(
                    text = if (isStem) (selectedSource as MasteringSource.ProjectStem).channelName else "Stem",
                    selected = isStem,
                    accent = palette.primary,
                    onClick = { showStemMenu = true },
                    tag = "mastering_src_stem"
                )
                DropdownMenu(
                    expanded = showStemMenu,
                    onDismissRequest = { showStemMenu = false }
                ) {
                    project.channels.forEach { ch ->
                        DropdownMenuItem(
                            text = { Text(ch.name) },
                            onClick = {
                                showStemMenu = false
                                masteringViewModel.selectStemSource(ch.id, ch.name)
                            }
                        )
                    }
                }
            }

            MasteringPillChip(
                text = if (isFile) "Fichier : ${selectedSource.displayName.take(14)}" else "Importer",
                selected = isFile,
                accent = palette.secondary,
                icon = Icons.Filled.AudioFile,
                onClick = { importLauncher.launch(arrayOf("audio/*")) },
                tag = "mastering_src_import"
            )

            if (!isFile) {
                listOf(2, 4, 8).forEach { bars ->
                    MasteringPillChip(
                        text = "$bars m.",
                        selected = projectBars == bars,
                        accent = palette.secondary,
                        onClick = { masteringViewModel.selectProjectBars(bars) },
                        tag = "mastering_bars_$bars"
                    )
                }
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(palette.positive.copy(alpha = 0.12f))
                    .border(1.dp, palette.positive.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            ) {
                Text(
                    text = "${fmt1(target.integratedLufs)} LUFS / ${fmt1(target.maxTruePeakDbTp)} dBTP",
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = palette.positive,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp
                    )
                )
            }

            if (progress.isRunning) {
                Button(
                    onClick = masteringViewModel::cancelAnalysis,
                    colors = ButtonDefaults.buttonColors(containerColor = palette.danger, contentColor = palette.background),
                    modifier = Modifier.height(48.dp).testTag("mastering_cancel_button")
                ) {
                    Icon(Icons.Filled.Cancel, contentDescription = "Annuler", modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Annuler", fontWeight = FontWeight.Bold)
                }
            } else {
                Button(
                    onClick = { masteringViewModel.analyzeCurrentSource(project) },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.primary, contentColor = palette.background),
                    modifier = Modifier.height(48.dp).testTag("mastering_analyze_button")
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = "Analyser", modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Analyser", fontWeight = FontWeight.Bold)
                }
            }

            if (analysis != null) {
                MasteringPillChip(
                    text = if (listenMaster) "B: Master" else "A: Source",
                    selected = listenMaster,
                    accent = if (listenMaster) palette.primary else palette.secondary,
                    onClick = { masteringViewModel.toggleAbPlayback(preferMaster = !listenMaster) },
                    tag = "mastering_ab_toggle"
                )
                IconButton(onClick = { masteringViewModel.toggleAbPlayback() }) {
                    Icon(
                        imageVector = if (isAbPlaying) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                        contentDescription = if (isAbPlaying) "Stop A/B" else "Écouter A/B",
                        tint = if (isAbPlaying) palette.danger else palette.positive
                    )
                }
                MasteringPillChip(
                    text = if (highQualityMode) "HQ" else "Aperçu",
                    selected = highQualityMode,
                    accent = palette.positive,
                    onClick = { masteringViewModel.setHighQualityMode(!highQualityMode) },
                    tag = "mastering_hq_toggle"
                )
                if (monitorSimMode != MonitorSimMode.OFF) {
                    MasteringPillChip(
                        text = "Sim: ${monitorSimMode.label}",
                        selected = true,
                        accent = palette.secondary,
                        onClick = { activeSubTab = MasteringSubTab.REFERENCE },
                        tag = "mastering_sim_badge"
                    )
                }
                IconButton(enabled = canUndo, onClick = masteringViewModel::undo) {
                    Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Annuler", tint = if (canUndo) palette.textPrimary else palette.textMuted)
                }
                IconButton(enabled = canRedo, onClick = masteringViewModel::redo) {
                    Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = "Rétablir", tint = if (canRedo) palette.textPrimary else palette.textMuted)
                }
            }
        }

        if (progress.isRunning) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(palette.surface)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = progress.stageLabel,
                    style = MaterialTheme.typography.labelSmall.copy(color = palette.primary)
                )
                LinearProgressIndicator(
                    progress = { progress.fraction.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth(),
                    color = palette.primary,
                    trackColor = palette.background
                )
            }
        }

        progress.errorMessage?.let { err ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(palette.danger.copy(alpha = 0.16f))
                    .border(1.dp, palette.danger, RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(err, color = palette.danger, style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f))
                IconButton(onClick = masteringViewModel::clearError) {
                    Icon(Icons.Filled.Close, contentDescription = "Fermer l'erreur", tint = palette.danger)
                }
            }
        }

        statusMessage?.let { msg ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(palette.primary.copy(alpha = 0.12f))
                    .border(1.dp, palette.primary.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(msg, color = palette.primary, style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f))
                IconButton(onClick = masteringViewModel::clearStatus) {
                    Icon(Icons.Filled.Close, contentDescription = "Fermer", tint = palette.primary)
                }
            }
        }

        val alertCount = (masteredAnalysis ?: analysis)?.diagnostics?.count {
            it.severity == DiagnosticSeverity.CRITICAL || it.severity == DiagnosticSeverity.WARNING
        } ?: 0

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            MasteringSubTab.entries.forEach { tab ->
                val sel = activeSubTab == tab
                val showBadge = tab == MasteringSubTab.DIAGNOSTICS && alertCount > 0
                Row(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .height(48.dp)
                        .padding(vertical = 4.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (sel) palette.secondary.copy(alpha = 0.18f) else palette.surface)
                        .border(1.dp, if (sel) palette.secondary else palette.borderSubtle, RoundedCornerShape(8.dp))
                        .clickable { activeSubTab = tab }
                        .padding(horizontal = 12.dp)
                        .testTag(tab.tag),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = tab.icon,
                        contentDescription = tab.label,
                        tint = if (sel) palette.secondary else palette.textSecondary,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = tab.label,
                        style = MaterialTheme.typography.labelMedium.copy(
                            color = if (sel) palette.secondary else palette.textSecondary,
                            fontWeight = FontWeight.Bold
                        )
                    )
                    if (showBadge) {
                        Box(
                            modifier = Modifier
                                .size(18.dp)
                                .clip(CircleShape)
                                .background(palette.danger),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = alertCount.toString(),
                                color = palette.background,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }

        val current = analysis
        if (current == null) {
            MasteringEmptyState(
                onAnalyzeMaster = {
                    masteringViewModel.selectMasterSource()
                    masteringViewModel.analyzeCurrentSource(project)
                },
                onImport = { importLauncher.launch(arrayOf("audio/*")) },
                modifier = Modifier.weight(1f)
            )
        } else {
            AnimatedContent(
                targetState = activeSubTab,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                label = "mastering_subtab"
            ) { tab ->
                when (tab) {
                    MasteringSubTab.SUMMARY -> SummaryTab(masteredAnalysis ?: current, target)
                    MasteringSubTab.SPECTRUM -> SpectrumTab(masteredAnalysis ?: current)
                    MasteringSubTab.STEREO -> StereoTab(masteredAnalysis ?: current)
                    MasteringSubTab.DEFECTS -> DefectsTab(masteredAnalysis ?: current)
                    MasteringSubTab.DIAGNOSTICS -> DiagnosticsTab(
                        analysis = masteredAnalysis ?: current,
                        onSelectIssue = { selectedIssue = it }
                    )
                    MasteringSubTab.CLEANUP -> MasteringCleanupTab(
                        settings = cleanup,
                        onUpdate = masteringViewModel::updateCleanup,
                        onLearnNoise = masteringViewModel::learnNoiseProfile,
                        onToggleDeltaListen = masteringViewModel::toggleCleanupDeltaListen
                    )
                    MasteringSubTab.ENRICH -> MasteringEnrichmentTab(
                        settings = enrichment,
                        onUpdate = masteringViewModel::updateEnrichment
                    )
                    MasteringSubTab.PROCESS -> MasteringStylesAndProcessTab(
                        chain = chain,
                        styles = styles,
                        maxLimiterGrDb = maxLimiterGrDb,
                        onApplyStyle = masteringViewModel::applyStyle,
                        onSaveCustomStyle = masteringViewModel::saveCustomStyle,
                        onDeleteCustomStyle = masteringViewModel::deleteCustomStyle,
                        onUpdateChain = masteringViewModel::updateChain
                    )
                    MasteringSubTab.REFERENCE -> MasteringReferenceAndSimTab(
                        report = referenceReport,
                        monitorSource = monitorSource,
                        monitorSimMode = monitorSimMode,
                        onImportReference = masteringViewModel::importReferenceFile,
                        onApplyMatchEq = masteringViewModel::applyMatchEqFromReference,
                        onSelectMonitorSource = masteringViewModel::selectMonitorSource,
                        onSelectSimMode = masteringViewModel::selectMonitorSimMode
                    )
                    MasteringSubTab.PLATFORMS -> MasteringPlatformsTab(
                        rows = platformRows,
                        selectedTarget = target,
                        onSelectTarget = masteringViewModel::selectTarget,
                        onListenAtGain = masteringViewModel::listenAtPlatformGain,
                        onImportTargetsJson = masteringViewModel::importTargetsJson,
                        onResetTargets = masteringViewModel::resetTargets
                    )
                    MasteringSubTab.AI -> MasteringAiTab(
                        messages = aiMessages,
                        pendingProposal = pendingAiProposal,
                        isBusy = aiBusy,
                        progressText = aiProgressText,
                        guardrails = guardrailAlerts,
                        mixReturns = mixReturns,
                        enabledProvidersCount = enabledProvidersCount,
                        onSendPrompt = { text -> masteringViewModel.sendAiPrompt(text, project, remoteAiRunner) },
                        onCancel = masteringViewModel::cancelAiRequest,
                        onApplyProposal = masteringViewModel::applyPendingAiProposal,
                        onRejectProposal = masteringViewModel::rejectPendingAiProposal,
                        onApplyMixReturn = { mr ->
                            onApplyMixReturn?.invoke(mr)
                            masteringViewModel.refreshMixReturnSuggestions(project)
                        },
                        onOpenMixer = { onOpenMixer?.invoke() },
                        onOpenPlatforms = { activeSubTab = MasteringSubTab.PLATFORMS },
                        onOpenExport = { activeSubTab = MasteringSubTab.EXPORT },
                        onOpenTags = { activeSubTab = MasteringSubTab.TAGS }
                    )
                    MasteringSubTab.TAGS -> MasteringTagsTab(
                        tags = tags,
                        cleanupPreview = tagCleanupPreview,
                        tagSuggestion = tagSuggestion,
                        fingerprint = fingerprint,
                        acoustIdKey = acoustIdKey,
                        lookupMatches = lookupMatches,
                        lookupBusy = lookupBusy,
                        watermark = watermark,
                        watermarkDetection = watermarkDetection,
                        onUpdateTags = masteringViewModel::updateTags,
                        onPreviewCleanup = masteringViewModel::previewTagCleanup,
                        onApplyCleanup = masteringViewModel::applyTagCleanup,
                        onDismissCleanup = masteringViewModel::dismissTagCleanup,
                        onSuggestTags = { masteringViewModel.suggestTags(project) },
                        onApplySuggestion = masteringViewModel::applyTagSuggestion,
                        onDismissSuggestion = masteringViewModel::dismissTagSuggestion,
                        onComputeFingerprint = masteringViewModel::computeFingerprint,
                        onAcoustIdKeyChange = masteringViewModel::updateAcoustIdKey,
                        onLookupAcoustId = masteringViewModel::lookupAcoustId,
                        onApplyLookupMatch = masteringViewModel::applyLookupMatch,
                        onUpdateWatermark = masteringViewModel::updateWatermark,
                        onDetectWatermark = masteringViewModel::detectWatermarkOnCurrent
                    )
                    MasteringSubTab.ALBUM -> MasteringAlbumTab(
                        summary = albumSummary,
                        useAesCap = albumUseAesCap,
                        onToggleAesCap = masteringViewModel::toggleAlbumAesCap,
                        onAddCurrentTrack = masteringViewModel::addCurrentTrackToAlbum,
                        onImportTrack = masteringViewModel::importAlbumTrack,
                        onMoveTrack = masteringViewModel::moveAlbumTrack,
                        onRemoveTrack = masteringViewModel::removeAlbumTrack,
                        onUpdateGap = masteringViewModel::updateAlbumTrackGap,
                        onBatchCleanTags = masteringViewModel::batchCleanAlbumTags
                    )
                    MasteringSubTab.EXPORT -> MasteringExportAndVersionsTab(
                        beforeAnalysis = current,
                        afterAnalysis = masteredAnalysis,
                        versions = versions,
                        codecPreview = codecPreview,
                        onSaveVersion = { masteringViewModel.saveVersionSnapshot() },
                        onRestoreVersion = masteringViewModel::restoreVersion,
                        onRunCodecPreview = masteringViewModel::runCodecPreview,
                        onExportSingle = masteringViewModel::exportSingleFormat,
                        onExportBatch = masteringViewModel::exportBatchToAppStorage,
                        onBuildJsonReport = masteringViewModel::buildJsonReport,
                        onBuildPdfReport = masteringViewModel::buildPdfReportBytes
                    )
                }
            }
        }
    }

    selectedIssue?.let { issue ->
        DiagnosticFixDialog(issue = issue, onDismiss = { selectedIssue = null })
    }
}

private fun fmt1(v: Double): String = String.format(Locale.FRANCE, "%.1f", v)
