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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Info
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.pulseforge.mastering.DiagnosticIssue
import com.example.pulseforge.mastering.DiagnosticSeverity
import com.example.pulseforge.mastering.MasteringAnalysis
import com.example.pulseforge.mastering.MasteringSource
import com.example.pulseforge.mastering.MasteringTarget
import com.example.pulseforge.mastering.MasteringViewModel
import com.example.pulseforge.mastering.MonitorSimMode
import com.example.pulseforge.model.PulseForgeProject
import com.example.ui.theme.ConsoleSlate
import com.example.ui.theme.CyberAmber
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.NeonCoral
import com.example.ui.theme.NeonMint
import com.example.ui.theme.NeonYellow
import com.example.ui.theme.RackBorder
import com.example.ui.theme.RackBorderSubtle
import com.example.ui.theme.RackSurface
import com.example.ui.theme.RackSurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VoidBlack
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
    onApplyMixReturn: ((com.example.pulseforge.mastering.MixReturnSuggestion) -> Unit)? = null,
    onOpenMixer: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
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

    // Zero-permission SAF audio file picker (WAV, FLAC, MP3, M4A, OGG)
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
        // Source, duration, target & Analyze/Cancel toolbar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(ConsoleSlate)
                .border(1.dp, RackBorder, RoundedCornerShape(10.dp))
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val isMaster = selectedSource is MasteringSource.ProjectMaster
            val isStem = selectedSource is MasteringSource.ProjectStem
            val isFile = selectedSource is MasteringSource.ImportedFile

            PillChip(
                text = "Master",
                selected = isMaster,
                accent = ElectricCyan,
                onClick = masteringViewModel::selectMasterSource,
                tag = "mastering_src_master"
            )

            Box {
                PillChip(
                    text = if (isStem) (selectedSource as MasteringSource.ProjectStem).channelName else "Stem",
                    selected = isStem,
                    accent = ElectricCyan,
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

            PillChip(
                text = if (isFile) "Fichier : ${selectedSource.displayName.take(14)}" else "Importer",
                selected = isFile,
                accent = CyberAmber,
                icon = Icons.Filled.AudioFile,
                onClick = { importLauncher.launch(arrayOf("audio/*")) },
                tag = "mastering_src_import"
            )

            if (!isFile) {
                listOf(2, 4, 8).forEach { bars ->
                    PillChip(
                        text = "$bars m.",
                        selected = projectBars == bars,
                        accent = CyberAmber,
                        onClick = { masteringViewModel.selectProjectBars(bars) },
                        tag = "mastering_bars_$bars"
                    )
                }
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(NeonMint.copy(alpha = 0.12f))
                    .border(1.dp, NeonMint.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            ) {
                Text(
                    text = "${fmt1(target.integratedLufs)} LUFS / ${fmt1(target.maxTruePeakDbTp)} dBTP",
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = NeonMint,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp
                    )
                )
            }

            if (progress.isRunning) {
                Button(
                    onClick = masteringViewModel::cancelAnalysis,
                    colors = ButtonDefaults.buttonColors(containerColor = NeonCoral, contentColor = VoidBlack),
                    modifier = Modifier.height(48.dp).testTag("mastering_cancel_button")
                ) {
                    Icon(Icons.Filled.Cancel, contentDescription = "Annuler", modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Annuler", fontWeight = FontWeight.Bold)
                }
            } else {
                Button(
                    onClick = { masteringViewModel.analyzeCurrentSource(project) },
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = VoidBlack),
                    modifier = Modifier.height(48.dp).testTag("mastering_analyze_button")
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = "Analyser", modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Analyser", fontWeight = FontWeight.Bold)
                }
            }

            if (analysis != null) {
                PillChip(
                    text = if (listenMaster) "B: Master" else "A: Source",
                    selected = listenMaster,
                    accent = if (listenMaster) ElectricCyan else CyberAmber,
                    onClick = { masteringViewModel.toggleAbPlayback(preferMaster = !listenMaster) },
                    tag = "mastering_ab_toggle"
                )
                IconButton(onClick = { masteringViewModel.toggleAbPlayback() }) {
                    Icon(
                        imageVector = if (isAbPlaying) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                        contentDescription = if (isAbPlaying) "Stop A/B" else "Écouter A/B",
                        tint = if (isAbPlaying) NeonCoral else NeonMint
                    )
                }
                PillChip(
                    text = if (highQualityMode) "HQ" else "Aperçu",
                    selected = highQualityMode,
                    accent = NeonMint,
                    onClick = { masteringViewModel.setHighQualityMode(!highQualityMode) },
                    tag = "mastering_hq_toggle"
                )
                if (monitorSimMode != MonitorSimMode.OFF) {
                    PillChip(
                        text = "Sim: ${monitorSimMode.label}",
                        selected = true,
                        accent = CyberAmber,
                        onClick = { activeSubTab = MasteringSubTab.REFERENCE },
                        tag = "mastering_sim_badge"
                    )
                }
                IconButton(enabled = canUndo, onClick = masteringViewModel::undo) {
                    Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Annuler", tint = if (canUndo) TextPrimary else TextMuted)
                }
                IconButton(enabled = canRedo, onClick = masteringViewModel::redo) {
                    Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = "Rétablir", tint = if (canRedo) TextPrimary else TextMuted)
                }
            }
        }

        // Progress or Error strip
        if (progress.isRunning) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(RackSurface)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = progress.stageLabel,
                    style = MaterialTheme.typography.labelSmall.copy(color = ElectricCyan)
                )
                LinearProgressIndicator(
                    progress = { progress.fraction.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth(),
                    color = ElectricCyan,
                    trackColor = VoidBlack
                )
            }
        }

        progress.errorMessage?.let { err ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(NeonCoral.copy(alpha = 0.16f))
                    .border(1.dp, NeonCoral, RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(err, color = NeonCoral, style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f))
                IconButton(onClick = masteringViewModel::clearError) {
                    Icon(Icons.Filled.Close, contentDescription = "Fermer l'erreur", tint = NeonCoral)
                }
            }
        }

        statusMessage?.let { msg ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(ElectricCyan.copy(alpha = 0.12f))
                    .border(1.dp, ElectricCyan.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(msg, color = ElectricCyan, style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f))
                IconButton(onClick = masteringViewModel::clearStatus) {
                    Icon(Icons.Filled.Close, contentDescription = "Fermer", tint = ElectricCyan)
                }
            }
        }

        // 5 Dedicated Sub-Tabs (user preference)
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
                        .background(if (sel) CyberAmber.copy(alpha = 0.18f) else RackSurface)
                        .border(1.dp, if (sel) CyberAmber else RackBorderSubtle, RoundedCornerShape(8.dp))
                        .clickable { activeSubTab = tab }
                        .padding(horizontal = 12.dp)
                        .testTag(tab.tag),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = tab.icon,
                        contentDescription = tab.label,
                        tint = if (sel) CyberAmber else TextSecondary,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = tab.label,
                        style = MaterialTheme.typography.labelMedium.copy(
                            color = if (sel) CyberAmber else TextSecondary,
                            fontWeight = FontWeight.Bold
                        )
                    )
                    if (showBadge) {
                        Box(
                            modifier = Modifier
                                .size(18.dp)
                                .clip(CircleShape)
                                .background(NeonCoral),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = alertCount.toString(),
                                color = VoidBlack,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }

        // Main dashboard body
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

@Composable
private fun PillChip(
    text: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
    tag: String,
    icon: ImageVector? = null
) {
    Row(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .height(48.dp)
            .padding(vertical = 6.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) accent.copy(alpha = 0.2f) else RackSurface)
            .border(1.dp, if (selected) accent else RackBorderSubtle, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = if (selected) accent else TextSecondary, modifier = Modifier.size(14.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(
                color = if (selected) accent else TextPrimary,
                fontWeight = FontWeight.Bold
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun MasteringEmptyState(
    onAnalyzeMaster: () -> Unit,
    onImport: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(ConsoleSlate)
            .border(1.dp, RackBorder, RoundedCornerShape(12.dp))
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(Icons.Filled.GraphicEq, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(40.dp))
        Spacer(Modifier.height(8.dp))
        Text(
            text = "Module Mastering — Analyse ITU-R BS.1770-5",
            style = MaterialTheme.typography.titleMedium.copy(color = TextPrimary, fontWeight = FontWeight.Bold)
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = "Analyse non destructive par blocs : loudness intégré, true peak 4×, spectre tiers d'octave, stéréo M/S, défauts et diagnostic par rapport à -14 LUFS / -1 dBTP.",
            style = MaterialTheme.typography.bodySmall.copy(color = TextSecondary)
        )
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = onAnalyzeMaster,
                colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = VoidBlack),
                modifier = Modifier.height(48.dp)
            ) {
                Text("Analyser le Master", fontWeight = FontWeight.Bold)
            }
            Button(
                onClick = onImport,
                colors = ButtonDefaults.buttonColors(containerColor = RackSurfaceElevated, contentColor = CyberAmber),
                modifier = Modifier.height(48.dp).border(1.dp, CyberAmber, RoundedCornerShape(24.dp))
            ) {
                Text("Importer un fichier", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun SummaryTab(analysis: MasteringAnalysis, target: MasteringTarget) {
    val l = analysis.loudness
    val lv = analysis.levels
    val m = analysis.music
    val lufsAccent = when {
        kotlin.math.abs(l.integratedLufs - target.integratedLufs) <= 1.5 -> NeonMint
        l.integratedLufs > target.integratedLufs + 2.5 -> NeonCoral
        else -> CyberAmber
    }
    val tpAccent = if (lv.truePeakDbTp <= target.maxTruePeakDbTp + 0.1) NeonMint else NeonCoral

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            MetricCard("Loudness intégré", "${fmt1(l.integratedLufs)} LUFS", "Cible ${fmt1(target.integratedLufs)}", lufsAccent, Modifier.weight(1f))
            MetricCard("True Peak (4×)", "${fmt2(lv.truePeakDbTp)} dBTP", "Max ${fmt1(target.maxTruePeakDbTp)}", tpAccent, Modifier.weight(1f))
            MetricCard("LRA (Tech 3342)", "${fmt1(l.lraLu)} LU", "Dynamique", ElectricCyan, Modifier.weight(1f))
            MetricCard("RMS / Crête", "${fmt1(lv.rmsDb)} dB", "Facteur ${fmt1(lv.crestFactorDb)} dB", CyberAmber, Modifier.weight(1f))
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            MetricCard("Momentané max", "${fmt1(l.momentaryMaxLufs)} LUFS", "400 ms", ElectricCyan, Modifier.weight(1f))
            MetricCard("Court terme max", "${fmt1(l.shortTermMaxLufs)} LUFS", "3 s", CyberAmber, Modifier.weight(1f))
            MetricCard("PLR / PSR", "${fmt1(lv.plrDb)} / ${fmt1(lv.psrDb)} dB", "Marge ${fmt1(lv.headroomDb)} dB", if (lv.plrDb >= 8.0) NeonMint else NeonCoral, Modifier.weight(1f))
            MetricCard("BPM / Tonalité", if (m.estimatedBpm > 0) "${m.estimatedBpm.toInt()} BPM" else "—", m.estimatedKey, TextPrimary, Modifier.weight(1f))
        }
        LoudnessCurveChart(
            loudness = l,
            targetLufs = target.integratedLufs,
            modifier = Modifier.fillMaxWidth().height(150.dp)
        )
        if (m.sections.isNotEmpty()) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                m.sections.forEach { sec ->
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(RackSurface)
                            .border(1.dp, RackBorderSubtle, RoundedCornerShape(8.dp))
                            .padding(8.dp)
                    ) {
                        Text(sec.label, color = ElectricCyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        Text(
                            "${fmt1(sec.startSec)}s–${fmt1(sec.endSec)}s · ${fmt1(sec.rmsDb)} dB",
                            color = TextMuted,
                            fontSize = 9.sp,
                            fontFamily = JetBrainsMonoFontFamily,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SpectrumTab(analysis: MasteringAnalysis) {
    val sp = analysis.spectrum
    Row(modifier = Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(modifier = Modifier.weight(1.4f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            SpectrumAnalyzerCanvas(sp, modifier = Modifier.weight(1f).fillMaxWidth())
            SpectrogramCanvas(sp, modifier = Modifier.weight(0.75f).fillMaxWidth())
        }
        Column(
            modifier = Modifier
                .weight(0.85f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(10.dp))
                .background(ConsoleSlate)
                .border(1.dp, RackBorder, RoundedCornerShape(10.dp))
                .verticalScroll(rememberScrollState())
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                "Équilibre spectral",
                style = MaterialTheme.typography.labelLarge.copy(color = ElectricCyan, fontWeight = FontWeight.Bold)
            )
            Text(
                "Centroïde ${sp.centroidHz.toInt()} Hz · Pente ${fmt1(sp.slopeDbPerOct)} dB/oct",
                color = TextMuted,
                fontSize = 10.sp,
                fontFamily = JetBrainsMonoFontFamily
            )
            fun norm(db: Double): Float = ((db + 60.0) / 54.0).coerceIn(0.0, 1.0).toFloat()
            LabeledBarMeter("Sub (20–60)", "${fmt1(sp.subDb)} dB", norm(sp.subDb), ElectricCyan)
            LabeledBarMeter("Grave (60–200)", "${fmt1(sp.bassDb)} dB", norm(sp.bassDb), ElectricCyan)
            LabeledBarMeter("Boue (200–500)", "${fmt1(sp.mudDb)} dB", norm(sp.mudDb), CyberAmber)
            LabeledBarMeter("Médium (0.5–2k)", "${fmt1(sp.midDb)} dB", norm(sp.midDb), NeonMint)
            LabeledBarMeter("Dureté (2–5k)", "${fmt1(sp.harshnessDb)} dB", norm(sp.harshnessDb), NeonYellow)
            LabeledBarMeter("Sibilance (5–9k)", "${fmt1(sp.sibilanceDb)} dB", norm(sp.sibilanceDb), NeonCoral)
            LabeledBarMeter("Air (9–20k)", "${fmt1(sp.airDb)} dB", norm(sp.airDb), ElectricCyan)

            if (sp.resonances.isNotEmpty()) {
                Text("Résonances saillantes", color = CyberAmber, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                sp.resonances.forEach { r ->
                    Text(
                        "• ${r.freqHz.toInt()} Hz (+${fmt1(r.prominenceDb)} dB)",
                        color = TextPrimary,
                        fontSize = 10.sp,
                        fontFamily = JetBrainsMonoFontFamily
                    )
                }
            }
        }
    }
}

@Composable
private fun StereoTab(analysis: MasteringAnalysis) {
    val st = analysis.stereo
    Row(modifier = Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        GoniometerCanvas(st, modifier = Modifier.weight(1f).fillMaxHeight())
        Column(
            modifier = Modifier
                .weight(1.2f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(10.dp))
                .background(ConsoleSlate)
                .border(1.dp, RackBorder, RoundedCornerShape(10.dp))
                .verticalScroll(rememberScrollState())
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CorrelationBar(st.correlation)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                MetricCard("Mid", "${fmt1(st.midDb)} dB", "Centre", CyberAmber, Modifier.weight(1f))
                MetricCard("Side", "${fmt1(st.sideDb)} dB", "Côtés", ElectricCyan, Modifier.weight(1f))
                MetricCard("Perte mono", "${fmt1(st.monoLossDb)} dB", "Sommation", if (st.monoLossDb > -3.0) NeonMint else NeonCoral, Modifier.weight(1f))
            }
            Text("Largeur stéréo par bande", color = ElectricCyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            LabeledBarMeter("Sub (< 80 Hz)", "${(st.widthSub * 100).toInt()} %", st.widthSub.toFloat(), if (st.widthSub < 0.3) NeonMint else CyberAmber)
            LabeledBarMeter("Grave (80–250 Hz)", "${(st.widthLow * 100).toInt()} %", st.widthLow.toFloat(), ElectricCyan)
            LabeledBarMeter("Médium (250–4k Hz)", "${(st.widthMid * 100).toInt()} %", st.widthMid.toFloat(), ElectricCyan)
            LabeledBarMeter("Aigu (> 4 kHz)", "${(st.widthHigh * 100).toInt()} %", st.widthHigh.toFloat(), CyberAmber)
        }
    }
}

@Composable
private fun DefectsTab(analysis: MasteringAnalysis) {
    val d = analysis.defects
    val lv = analysis.levels
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            MetricCard("Bruit de fond", "${fmt1(d.noiseFloorDb)} dB", "5 % plus bas", ElectricCyan, Modifier.weight(1f))
            MetricCard("SNR estimé", "${fmt1(d.estimatedSnrDb)} dB", "Signal / Bruit", if (d.estimatedSnrDb >= 45.0) NeonMint else CyberAmber, Modifier.weight(1f))
            MetricCard("Écrêtages", "${lv.clippedSamples}", "Échantillons", if (lv.clippedSamples == 0L) NeonMint else NeonCoral, Modifier.weight(1f))
            MetricCard("Clics", "${d.clickCount}", "Impulsions", if (d.clickCount <= 2L) NeonMint else NeonCoral, Modifier.weight(1f))
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            MetricCard("Ronflement 50 Hz", "+${fmt1(d.hum50HzProminenceDb)} dB", "Avec harmoniques", if (d.hum50HzProminenceDb < 10.0) NeonMint else NeonCoral, Modifier.weight(1f))
            MetricCard("Ronflement 60 Hz", "+${fmt1(d.hum60HzProminenceDb)} dB", "Avec harmoniques", if (d.hum60HzProminenceDb < 10.0) NeonMint else NeonCoral, Modifier.weight(1f))
            MetricCard("Offset DC (G/D)", "${fmt3(lv.dcOffsetLeft)} / ${fmt3(lv.dcOffsetRight)}", "Symétrie", if (kotlin.math.abs(lv.dcOffsetLeft) < 0.005 && kotlin.math.abs(lv.dcOffsetRight) < 0.005) NeonMint else CyberAmber, Modifier.weight(1f))
            MetricCard("Silences", "${d.silences.size}", "Déb. ${fmt1(d.leadingSilenceSec)}s / Fin ${fmt1(d.trailingSilenceSec)}s", TextPrimary, Modifier.weight(1f))
        }
    }
}

@Composable
private fun DiagnosticsTab(
    analysis: MasteringAnalysis,
    onSelectIssue: (DiagnosticIssue) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        items(analysis.diagnostics, key = { it.id }) { issue ->
            val color = when (issue.severity) {
                DiagnosticSeverity.CRITICAL -> NeonCoral
                DiagnosticSeverity.WARNING -> CyberAmber
                DiagnosticSeverity.INFO -> NeonYellow
                DiagnosticSeverity.OK -> NeonMint
            }
            val icon = when (issue.severity) {
                DiagnosticSeverity.CRITICAL -> Icons.Filled.Error
                DiagnosticSeverity.WARNING -> Icons.Filled.Warning
                DiagnosticSeverity.INFO -> Icons.Filled.Info
                DiagnosticSeverity.OK -> Icons.Filled.CheckCircle
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(ConsoleSlate)
                    .border(1.dp, color.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
                    .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(icon, contentDescription = issue.severity.label, tint = color, modifier = Modifier.size(22.dp))
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(issue.title, color = TextPrimary, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
                        if (issue.isMixIssue) {
                            Text(
                                "MIX",
                                color = CyberAmber,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(CyberAmber.copy(alpha = 0.16f))
                                    .padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                    }
                    Text(issue.explanation, color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                    Text(
                        "Mesuré : ${issue.numericValue}  ·  Cible : ${issue.targetValue}  ·  Module : ${issue.recommendedModule}",
                        color = color,
                        fontSize = 10.sp,
                        fontFamily = JetBrainsMonoFontFamily
                    )
                }
                if (issue.severity != DiagnosticSeverity.OK) {
                    Button(
                        onClick = { onSelectIssue(issue) },
                        colors = ButtonDefaults.buttonColors(containerColor = color.copy(alpha = 0.2f), contentColor = color),
                        modifier = Modifier.height(48.dp).testTag("diag_fix_${issue.id}")
                    ) {
                        Icon(Icons.Filled.Build, contentDescription = "Corriger", modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Corriger", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun DiagnosticFixDialog(issue: DiagnosticIssue, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .clip(RoundedCornerShape(16.dp))
                .border(1.5.dp, ElectricCyan.copy(alpha = 0.7f), RoundedCornerShape(16.dp)),
            color = ConsoleSlate
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(issue.title, style = MaterialTheme.typography.titleMedium.copy(color = ElectricCyan, fontWeight = FontWeight.Bold))
                Text(issue.explanation, style = MaterialTheme.typography.bodySmall.copy(color = TextPrimary))
                Text(
                    "Mesuré : ${issue.numericValue}  ·  Cible : ${issue.targetValue}\nModule recommandé : ${issue.recommendedModule}",
                    style = MaterialTheme.typography.labelMedium.copy(color = CyberAmber, fontFamily = JetBrainsMonoFontFamily)
                )
                Text(
                    if (issue.isMixIssue) {
                        "Conseil : ce problème provient probablement du mixage. L'assistant IA « Retour au mix » arrive en phase M4."
                    } else {
                        "Vous pouvez agir dès maintenant dans les onglets Nettoyage ou Traitement avec le module « ${issue.recommendedModule} ». L'automatisation IA arrive en phase M4."
                    },
                    style = MaterialTheme.typography.bodySmall.copy(color = TextSecondary)
                )
                Button(
                    onClick = onDismiss,
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = VoidBlack),
                    modifier = Modifier.align(Alignment.End).height(48.dp)
                ) {
                    Text("Compris", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

private fun fmt1(v: Double): String = String.format(Locale.FRANCE, "%.1f", v)
private fun fmt2(v: Double): String = String.format(Locale.FRANCE, "%.2f", v)
private fun fmt3(v: Double): String = String.format(Locale.FRANCE, "%.3f", v)
