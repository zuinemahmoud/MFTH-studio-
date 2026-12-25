package com.example.pulseforge

import com.example.pulseforge.mastering.CleanupModuleId
import com.example.pulseforge.mastering.CleanupSettings
import com.example.pulseforge.mastering.DefectMetrics
import com.example.pulseforge.mastering.EnrichmentSettings
import com.example.pulseforge.mastering.LevelMetrics
import com.example.pulseforge.mastering.LoudnessMetrics
import com.example.pulseforge.mastering.MasteringAiAction
import com.example.pulseforge.mastering.MasteringAiActionType
import com.example.pulseforge.mastering.MasteringAiEngine
import com.example.pulseforge.mastering.MasteringAnalysis
import com.example.pulseforge.mastering.MasteringChain
import com.example.pulseforge.mastering.MasteringReportGenerator
import com.example.pulseforge.mastering.MasteringTarget
import com.example.pulseforge.mastering.MusicMetrics
import com.example.pulseforge.mastering.PlatformCheckRow
import com.example.pulseforge.mastering.PlatformCheckStatus
import com.example.pulseforge.mastering.SpectrumMetrics
import com.example.pulseforge.mastering.StereoMetrics
import com.example.pulseforge.model.PulseForgeProject
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class MasteringM4Test {

    private fun sampleAnalysis(
        lufs: Double = -18.5,
        tp: Double = -3.2,
        plr: Double = 11.0,
        subDb: Double = -22.0,
        mudDb: Double = -25.0,
        midDb: Double = -26.0,
        harshDb: Double = -24.0,
        sibDb: Double = -23.0,
        clips: Long = 0L
    ) = MasteringAnalysis(
        sourceName = "Test Mix",
        analyzedAtEpochMs = 0L,
        sampleRate = 48000,
        channels = 2,
        durationSeconds = 8.0,
        loudness = LoudnessMetrics(integratedLufs = lufs, lraLu = 7.5),
        levels = LevelMetrics(truePeakDbTp = tp, rmsDb = lufs - 1.5, plrDb = plr, clippedSamples = clips),
        spectrum = SpectrumMetrics(
            subDb = subDb,
            mudDb = mudDb,
            midDb = midDb,
            harshnessDb = harshDb,
            sibilanceDb = sibDb,
            centroidHz = 1450.0
        ),
        stereo = StereoMetrics(correlation = 0.85, widthSub = 0.35, widthMid = 0.5),
        defects = DefectMetrics(noiseFloorDb = -58.0, hum50HzProminenceDb = 12.5),
        music = MusicMetrics(estimatedBpm = 122.0, estimatedKey = "La mineur"),
        diagnostics = emptyList()
    )

    @Test
    fun compactJsonContext_containsOnlyNumericMeasuresNoAudioSamples() {
        val ctx = MasteringAiEngine.buildCompactJsonContext(
            analysis = sampleAnalysis(),
            target = MasteringTarget.STREAMING_DEFAULT,
            chain = MasteringChain(),
            hasReference = true,
            project = PulseForgeProject.createDefault()
        )
        assertTrue(ctx.contains("lufsI"))
        assertTrue(ctx.contains("truePeakDbTp"))
        assertFalse("Compact JSON must never contain raw PCM arrays", ctx.contains("interleavedPcm"))
        assertFalse("Compact JSON must never contain raw audio buffers", ctx.contains("sampleBuffer"))
    }

    @Test
    fun parseLlmActionPlan_handlesEnvelopeAndRejectsUnknownActions() {
        val raw = """
            {"choices":[{"message":{"content":"```json\n{\"summary\":\"Test plan\",\"explanations\":[\"Explication 1\"],\"actions\":[{\"type\":\"SET_EQ_BAND\",\"param\":\"2\",\"value\":99.0,\"enabled\":true,\"reason\":\"trop fort\"},{\"type\":\"BOGUS_ACTION\",\"value\":1.0}]}\n```"}}]}
        """.trimIndent()
        val parsed = MasteringAiEngine.parseLlmActionPlan(raw, "TestLLM").getOrThrow()
        assertEquals("TestLLM", parsed.sourceLabel)
        assertEquals(1, parsed.actions.size)
        assertEquals(1, parsed.rejectedCount)

        // Ensure guardrail clamping caps +99 dB down to +6.0 dB
        val applied = MasteringAiEngine.applyActionPlan(
            plan = parsed,
            baseChain = MasteringChain(),
            baseCleanup = CleanupSettings(),
            baseEnrichment = EnrichmentSettings(),
            availableTargets = listOf(MasteringTarget.STREAMING_DEFAULT),
            baseTarget = MasteringTarget.STREAMING_DEFAULT,
            matchEqDeltas = null,
            sourceNoiseFloorDb = -60.0
        )
        assertEquals(6.0, applied.first.eqBands[2].gainDb, 1e-6)
    }

    @Test
    fun localPlan_handlesCommonFrenchPromptsWithNumericExplanations() {
        val ana = sampleAnalysis()
        val planSpotify = MasteringAiEngine.generateLocalPlan("Prêt pour Spotify", ana, MasteringTarget.STREAMING_DEFAULT, false)
        assertTrue(planSpotify.actions.any { it.type == MasteringAiActionType.SELECT_TARGET && it.param == "Spotify" })
        assertTrue(planSpotify.explanations.isNotEmpty())

        val planNoise = MasteringAiEngine.generateLocalPlan("Enlève le souffle", ana, MasteringTarget.STREAMING_DEFAULT, false)
        assertTrue(planNoise.actions.any { it.type == MasteringAiActionType.LEARN_NOISE })
        assertTrue(planNoise.actions.any { it.type == MasteringAiActionType.TOGGLE_CLEANUP && it.param == "noise_reduction" })

        val planHum = MasteringAiEngine.generateLocalPlan("Retire le 50 Hz", ana, MasteringTarget.STREAMING_DEFAULT, false)
        assertTrue(planHum.actions.any { it.type == MasteringAiActionType.TOGGLE_CLEANUP && it.param == "de_hum" && it.value == 50.0 })

        val planRef = MasteringAiEngine.generateLocalPlan("Comme ma référence", ana, MasteringTarget.STREAMING_DEFAULT, hasReference = true)
        assertTrue(planRef.actions.any { it.type == MasteringAiActionType.APPLY_MATCH_EQ })

        val planWarm = MasteringAiEngine.generateLocalPlan("Plus chaud et plus large", ana, MasteringTarget.STREAMING_DEFAULT, false)
        assertTrue(planWarm.actions.any { it.type == MasteringAiActionType.TOGGLE_ENRICHMENT && it.param == "saturation_tape" })
        assertTrue(planWarm.actions.any { it.type == MasteringAiActionType.SET_WIDTH })
    }

    @Test
    fun applyActionPlan_clampsWidthIntensityAndReverbMix() {
        val plan = MasteringAiEngine.RawActionPlan(
            sourceLabel = "Test",
            summary = "Clamp test",
            explanations = emptyList(),
            actions = listOf(
                MasteringAiAction(MasteringAiActionType.SET_WIDTH, value = 4.0),
                MasteringAiAction(MasteringAiActionType.SET_INTENSITY, value = 25.0),
                MasteringAiAction(MasteringAiActionType.TOGGLE_ENRICHMENT, param = "reverb", enabled = true, value = 0.85)
            )
        )
        val res = MasteringAiEngine.applyActionPlan(
            plan = plan,
            baseChain = MasteringChain(),
            baseCleanup = CleanupSettings(),
            baseEnrichment = EnrichmentSettings(),
            availableTargets = listOf(MasteringTarget.STREAMING_DEFAULT),
            baseTarget = MasteringTarget.STREAMING_DEFAULT,
            matchEqDeltas = null,
            sourceNoiseFloorDb = null
        )
        assertEquals(1.5, res.first.stereoWidth, 1e-6)
        assertEquals(10, res.first.intensity)
        assertEquals(0.15, res.third.reverbMix, 1e-6)
    }

    @Test
    fun iterativeGainLoop_convergesWithinHalfLuAndRespectsMax5Iterations() {
        val target = MasteringTarget.STREAMING_DEFAULT // -14.0 LUFS / -1.0 dBTP
        val start = MasteringChain(inputGainDb = 0.0)
        // Simulated linear track starting at -19.0 LUFS with soft headroom
        val loop = MasteringAiEngine.runIterativeGainLoop(
            startChain = start,
            target = target,
            measureCandidate = { c ->
                val lufs = -19.0 + c.inputGainDb
                val tp = (-6.0 + c.inputGainDb).coerceAtMost(c.limiter.ceilingDbTp)
                MasteringAiEngine.IterationMeasurement(
                    integratedLufs = lufs,
                    truePeakDbTp = tp,
                    plrDb = 11.0,
                    maxLimiterGrDb = (c.inputGainDb - 4.0).coerceAtLeast(0.0)
                )
            }
        )
        assertTrue("Expected convergence within ±0.5 LU, got ${loop.finalMeasurement.integratedLufs}", abs(loop.finalMeasurement.integratedLufs - target.integratedLufs) <= 0.5)
        assertTrue("Expected <= 5 iterations, got ${loop.iterations.size}", loop.iterations.size <= 5)
        assertTrue("Expected computed gain around +5 dB, got ${loop.finalChain.inputGainDb}", loop.finalChain.inputGainDb in 4.5..5.5)
    }

    @Test
    fun guardrails_flagHighLimiterGrAndLowPlrAndTruePeakOver() {
        val alerts = MasteringAiEngine.evaluateGuardrails(
            MasteringAiEngine.IterationMeasurement(
                integratedLufs = -8.0,
                truePeakDbTp = -0.2,
                plrDb = 6.2,
                maxLimiterGrDb = 5.8
            ),
            MasteringTarget.STREAMING_DEFAULT
        )
        val codes = alerts.map { it.code }.toSet()
        assertTrue("LIMITER_GR_HIGH" in codes)
        assertTrue("PLR_LOW" in codes)
        assertTrue("TRUE_PEAK_OVER" in codes)
    }

    @Test
    fun mixReturnSuggestions_targetProjectChannelsForSubMudHarshAndClips() {
        val project = PulseForgeProject.createDefault()
        val ana = sampleAnalysis(subDb = -10.0, mudDb = -14.0, midDb = -25.0, harshDb = -18.0, sibDb = -19.0, clips = 12L)
        val suggestions = MasteringAiEngine.analyzeMixReturnSuggestions(ana, project)
        assertTrue("Expected at least 3 mix-return suggestions, got ${suggestions.size}", suggestions.size >= 3)
        assertTrue(suggestions.all { mr -> project.channels.any { it.id == mr.channelId } })
    }

    @Test
    fun jsonReport_outputsStructuredComplianceAndClearsDeltaListen() {
        val before = sampleAnalysis(lufs = -19.0, tp = -3.0)
        val after = sampleAnalysis(lufs = -14.0, tp = -1.1)
        val row = PlatformCheckRow(
            target = MasteringTarget.STREAMING_DEFAULT,
            measuredLufs = -14.0,
            measuredTruePeakDbTp = -1.1,
            platformGainDb = 0.0,
            effectivePeakAfterNormDbTp = -1.1,
            status = PlatformCheckStatus.GREEN,
            reason = "Conforme"
        )
        val jsonStr = MasteringReportGenerator.buildJsonReport(
            before = before,
            after = after,
            target = MasteringTarget.STREAMING_DEFAULT,
            chain = MasteringChain(),
            cleanup = CleanupSettings(deltaListenModule = CleanupModuleId.DE_HUM),
            enrichment = EnrichmentSettings(),
            platforms = listOf(row),
            maxLimiterGrDb = 2.1,
            guardrails = emptyList()
        )
        val obj = Json.parseToJsonElement(jsonStr).jsonObject
        assertTrue(obj.containsKey("before"))
        assertTrue(obj.containsKey("after"))
        assertTrue(obj.containsKey("platforms"))
        val cleanupObj = obj["cleanup"]!!.jsonObject
        assertNull("Report must never persist deltaListenModule", cleanupObj["deltaListenModule"]?.takeIf { it.toString() != "null" })
    }
}
