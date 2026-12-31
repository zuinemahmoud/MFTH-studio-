package com.example.pulseforge.mastering

import com.example.pulseforge.model.PulseForgeProject
import com.example.pulseforge.model.SampleBuffer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Coordinates M4 mastering AI assistant requests, progress, guardrails, and mix-return suggestions.
 */
internal class MasteringAiCoordinator(
    private val scope: CoroutineScope,
    private val onStatus: (String) -> Unit
) {
    private val _aiMessages = MutableStateFlow<List<MasteringAiMessage>>(emptyList())
    val aiMessages: StateFlow<List<MasteringAiMessage>> = _aiMessages.asStateFlow()

    private val _pendingAiProposal = MutableStateFlow<MasteringAiProposal?>(null)
    val pendingAiProposal: StateFlow<MasteringAiProposal?> = _pendingAiProposal.asStateFlow()

    private val _aiBusy = MutableStateFlow(false)
    val aiBusy: StateFlow<Boolean> = _aiBusy.asStateFlow()

    private val _aiProgressText = MutableStateFlow("")
    val aiProgressText: StateFlow<String> = _aiProgressText.asStateFlow()

    private val _guardrailAlerts = MutableStateFlow<List<MasteringGuardrailAlert>>(emptyList())
    val guardrailAlerts: StateFlow<List<MasteringGuardrailAlert>> = _guardrailAlerts.asStateFlow()

    private val _mixReturnSuggestions = MutableStateFlow<List<MixReturnSuggestion>>(emptyList())
    val mixReturnSuggestions: StateFlow<List<MixReturnSuggestion>> = _mixReturnSuggestions.asStateFlow()

    private var aiJob: Job? = null

    fun refreshMixReturnSuggestions(analysis: MasteringAnalysis?, project: PulseForgeProject) {
        val ana = analysis ?: return
        _mixReturnSuggestions.value = MasteringAiEngine.analyzeMixReturnSuggestions(ana, project)
    }

    fun updateGuardrails(analysis: MasteringAnalysis, maxGrDb: Double, target: MasteringTarget) {
        _guardrailAlerts.value = MasteringAiEngine.evaluateGuardrails(
            MasteringAiEngine.IterationMeasurement(
                integratedLufs = analysis.loudness.integratedLufs,
                truePeakDbTp = analysis.levels.truePeakDbTp,
                plrDb = analysis.levels.plrDb,
                maxLimiterGrDb = maxGrDb
            ),
            target
        )
    }

    fun sendPrompt(
        promptText: String,
        srcBuf: SampleBuffer?,
        baseAna: MasteringAnalysis?,
        project: PulseForgeProject,
        curTarget: MasteringTarget,
        curChain: MasteringChain,
        curCleanup: CleanupSettings,
        curEnrich: EnrichmentSettings,
        allTargets: List<MasteringTarget>,
        hasReference: Boolean,
        matchDeltas: List<Double>?,
        remoteRunner: (suspend (String, String, (String) -> Unit) -> Result<Pair<String, String>>)?
    ) {
        val trimmed = promptText.trim()
        if (trimmed.isEmpty() || srcBuf == null || baseAna == null) {
            onStatus("Analysez d'abord une source avant d'interroger l'assistant.")
            return
        }
        aiJob?.cancel()
        _aiMessages.value = (_aiMessages.value + MasteringAiMessage(
            id = "u_${System.currentTimeMillis()}",
            fromUser = true,
            text = trimmed
        )).takeLast(24)
        _aiBusy.value = true
        _aiProgressText.value = "Préparation des mesures chiffrées JSON…"

        aiJob = scope.launch(Dispatchers.Default) {
            try {
                val (proposal, mixReturns) = MasteringStreamRunner.buildAiProposal(
                    prompt = trimmed,
                    srcBuf = srcBuf,
                    baseAna = baseAna,
                    project = project,
                    curTarget = curTarget,
                    curChain = curChain,
                    curCleanup = curCleanup,
                    curEnrich = curEnrich,
                    allTargets = allTargets,
                    hasReference = hasReference,
                    matchDeltas = matchDeltas,
                    remoteRunner = remoteRunner,
                    onProgress = { msg -> _aiProgressText.value = msg }
                )
                withContext(Dispatchers.Main) {
                    _mixReturnSuggestions.value = mixReturns
                    _pendingAiProposal.value = proposal
                    _aiMessages.value = (_aiMessages.value + MasteringAiMessage(
                        id = "a_${System.currentTimeMillis()}",
                        fromUser = false,
                        text = proposal.summary,
                        sourceBadge = proposal.sourceLabel
                    )).takeLast(24)
                }
            } catch (_: CancellationException) {
                withContext(Dispatchers.Main) { _aiProgressText.value = "Requête annulée." }
            } catch (t: Throwable) {
                withContext(Dispatchers.Main) { onStatus("Assistant IA : ${t.message}") }
            } finally {
                withContext(Dispatchers.Main) {
                    _aiBusy.value = false
                    _aiProgressText.value = ""
                }
            }
        }
    }

    fun cancelRequest() {
        aiJob?.cancel()
        aiJob = null
        _aiBusy.value = false
        _aiProgressText.value = ""
    }

    fun consumePendingProposal(): MasteringAiProposal? {
        val prop = _pendingAiProposal.value ?: return null
        _pendingAiProposal.value = null
        return prop
    }

    fun rejectPendingProposal() {
        _pendingAiProposal.value = null
        onStatus("Proposition IA rejetée.")
    }

    fun buildJsonReport(
        before: MasteringAnalysis?,
        after: MasteringAnalysis?,
        target: MasteringTarget,
        chain: MasteringChain,
        cleanup: CleanupSettings,
        enrichment: EnrichmentSettings,
        platforms: List<PlatformCheckRow>,
        maxLimiterGrDb: Double
    ): String? = before?.let {
        MasteringReportGenerator.buildJsonReport(
            before = it,
            after = after,
            target = target,
            chain = chain,
            cleanup = cleanup,
            enrichment = enrichment,
            platforms = platforms,
            maxLimiterGrDb = maxLimiterGrDb,
            guardrails = _guardrailAlerts.value
        )
    }

    fun buildPdfReportBytes(
        before: MasteringAnalysis?,
        after: MasteringAnalysis?,
        target: MasteringTarget,
        chain: MasteringChain,
        platforms: List<PlatformCheckRow>,
        maxLimiterGrDb: Double
    ): ByteArray? = before?.let {
        MasteringReportGenerator.buildPdfReportBytes(
            before = it,
            after = after,
            target = target,
            chain = chain,
            platforms = platforms,
            maxLimiterGrDb = maxLimiterGrDb,
            guardrails = _guardrailAlerts.value
        )
    }

    fun enableCleanupModule(s: CleanupSettings, id: CleanupModuleId): CleanupSettings = when (id) {
        CleanupModuleId.DC_OFFSET -> s.copy(dcOffsetEnabled = true)
        CleanupModuleId.RUMBLE -> s.copy(rumbleEnabled = true)
        CleanupModuleId.NOISE_REDUCTION -> s.copy(noiseReductionEnabled = true)
        CleanupModuleId.DE_HUM -> s.copy(deHumEnabled = true)
        CleanupModuleId.DE_CLICK -> s.copy(deClickEnabled = true)
        CleanupModuleId.DE_CLIP -> s.copy(deClipEnabled = true)
        CleanupModuleId.DE_ESSER -> s.copy(deEsserEnabled = true)
        CleanupModuleId.DE_PLOSIVE -> s.copy(dePlosiveEnabled = true)
        CleanupModuleId.RESONANCE -> s.copy(resonanceEnabled = true)
        CleanupModuleId.SILENCE_TRIM -> s.copy(silenceTrimEnabled = true)
        CleanupModuleId.FADES -> s.copy(fadesEnabled = true)
    }
}
