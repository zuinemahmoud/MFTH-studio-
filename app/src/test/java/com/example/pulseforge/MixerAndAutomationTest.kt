package com.example.pulseforge

import com.example.pulseforge.audio.AutomationEvaluator
import com.example.pulseforge.audio.PulseAudioEngine
import com.example.pulseforge.commands.CommandManager
import com.example.pulseforge.commands.RecordAutomationPointCommand
import com.example.pulseforge.commands.UpdateMasterFxCommand
import com.example.pulseforge.commands.UpdateMixerChannelCommand
import com.example.pulseforge.commands.UpsertAutomationLaneCommand
import com.example.pulseforge.model.AutomationLane
import com.example.pulseforge.model.AutomationLfoShape
import com.example.pulseforge.model.AutomationPoint
import com.example.pulseforge.model.PulseForgeProject
import com.example.pulseforge.synth.BiquadEq3Band
import com.example.pulseforge.synth.ChannelFilter
import com.example.pulseforge.synth.FreeverbLite
import com.example.pulseforge.synth.SoftSaturator
import com.example.pulseforge.synth.StereoCompressor
import com.example.pulseforge.synth.TempoSyncedDelay
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt

class MixerAndAutomationTest {

    private fun sineStereo(freqHz: Float, frames: Int, sr: Float = 48000f, amp: Float = 0.5f): FloatArray {
        val out = FloatArray(frames * 2)
        for (i in 0 until frames) {
            val s = (sin(2.0 * PI * freqHz * i / sr) * amp).toFloat()
            out[i * 2] = s
            out[i * 2 + 1] = s
        }
        return out
    }

    private fun rms(stereo: FloatArray, startFrame: Int = 0, endFrame: Int = stereo.size / 2): Float {
        var sum = 0.0
        val count = (endFrame - startFrame).coerceAtLeast(1)
        for (i in startFrame until endFrame) {
            val l = stereo[i * 2]
            sum += l * l
        }
        return sqrt(sum / count).toFloat()
    }

    @Test
    fun `3-band EQ boosts bass energy cleanly`() {
        val frames = 4096
        val dry = sineStereo(80f, frames, amp = 0.3f)
        val wet = dry.copyOf()
        val eq = BiquadEq3Band(48000f)
        eq.updateGains(lowDb = 9f, midDb = 0f, highDb = 0f)
        eq.processBlock(wet, frames)

        val dryRms = rms(dry, 1024, frames)
        val wetRms = rms(wet, 1024, frames)
        assertTrue("EQ +9 dB low shelf must boost 80 Hz (dry=$dryRms, wet=$wetRms)", wetRms > dryRms * 1.5f)
        assertTrue(wet.all { it.isFinite() })
    }

    @Test
    fun `channel LP filter attenuates highs while preserving lows`() {
        val frames = 4096
        val low = sineStereo(120f, frames, amp = 0.5f)
        val high = sineStereo(10000f, frames, amp = 0.5f)
        val filter = ChannelFilter(48000f)
        filter.configure(cutoffHz = 800f, resonance = 0.1f, modeName = "LP")
        filter.processBlock(low, frames)

        filter.reset()
        filter.configure(cutoffHz = 800f, resonance = 0.1f, modeName = "LP")
        filter.processBlock(high, frames)

        val lowRms = rms(low, 1024, frames)
        val highRms = rms(high, 1024, frames)
        assertTrue("LP filter must pass lows ($lowRms) and attenuate highs ($highRms)", lowRms > highRms * 8f)
    }

    @Test
    fun `soft saturator remains finite and bounded`() {
        val frames = 512
        val buf = sineStereo(220f, frames, amp = 1.5f)
        SoftSaturator.processBlock(buf, frames, amount = 0.85f)
        assertTrue(buf.all { it.isFinite() && abs(it) <= 1.2f })
    }

    @Test
    fun `compressor applies gain reduction and sidechain ducking`() {
        val frames = 4096
        val loud = sineStereo(440f, frames, amp = 0.85f)
        val comp = StereoCompressor(48000f)
        comp.processBlock(
            interleavedStereo = loud,
            frameCount = frames,
            enabled = true,
            thresholdDb = -18f,
            ratio = 6f,
            attackMs = 2f,
            releaseMs = 80f,
            sidechainLevel = 0f,
            sidechainAmount = 0f
        )
        assertTrue("Expected negative gain reduction dB, got ${comp.lastGainReductionDb}", comp.lastGainReductionDb < -2f)

        // Pure external sidechain ducking
        val ducked = sineStereo(440f, frames, amp = 0.4f)
        val scComp = StereoCompressor(48000f)
        scComp.processBlock(
            interleavedStereo = ducked,
            frameCount = frames,
            enabled = false,
            thresholdDb = 0f,
            ratio = 1f,
            attackMs = 2f,
            releaseMs = 80f,
            sidechainLevel = 0.9f,
            sidechainAmount = 0.8f
        )
        assertTrue("Sidechain must duck output below original rms", rms(ducked, 1024, frames) < 0.16f)
    }

    @Test
    fun `tempo-synced delay produces echo at expected 120 BPM eighth-note offset`() {
        val sr = 48000f
        val delay = TempoSyncedDelay(sr)
        val totalFrames = 24000 // 0.5 s
        val send = FloatArray(totalFrames * 2)
        val master = FloatArray(totalFrames * 2)
        // Impulse at frame 0
        send[0] = 1.0f
        send[1] = 1.0f

        // 1/8 at 120 BPM = 0.25 s = 12000 frames
        val expectedOffset = delay.computeDelayFrames(120f, "1/8").toInt()
        assertEquals(12000, expectedOffset)

        delay.processSendToMaster(
            sendStereo = send,
            masterOutStereo = master,
            frameCount = totalFrames,
            enabled = true,
            bpm = 120f,
            division = "1/8",
            feedback = 0.35f,
            mix = 1.0f,
            toneHz = 12000f
        )

        var peakAroundEcho = 0f
        for (i in 11800 until 12400) {
            val a = maxOf(abs(master[i * 2]), abs(master[i * 2 + 1]))
            if (a > peakAroundEcho) peakAroundEcho = a
        }
        assertTrue("Expected audible delay echo near frame 12000, peak=$peakAroundEcho", peakAroundEcho > 0.15f)
    }

    @Test
    fun `freeverb lite generates finite decaying stereo tail`() {
        val frames = 36000 // 0.75 s
        val send = FloatArray(frames * 2)
        val out = FloatArray(frames * 2)
        // Short burst
        for (i in 0 until 200) {
            send[i * 2] = 0.8f
            send[i * 2 + 1] = 0.8f
        }
        val reverb = FreeverbLite(48000f)
        reverb.processSendToMaster(send, out, frames, enabled = true, roomSize = 0.65f, damping = 0.4f, mix = 0.8f)

        assertTrue(out.all { it.isFinite() })
        val earlyRms = rms(out, 2000, 8000)
        val lateRms = rms(out, frames - 6000, frames)
        assertTrue("Reverb tail must be audible (early=$earlyRms)", earlyRms > 0.01f)
        assertTrue("Reverb tail must decay (early=$earlyRms, late=$lateRms)", lateRms < earlyRms)
    }

    @Test
    fun `automation evaluator handles linear, tension curves, LFO shapes and wrapping`() {
        val linear = AutomationLane(
            targetParam = "master.cutoff",
            points = listOf(AutomationPoint(0L, 0f, 0f), AutomationPoint(100L, 1f, 0f))
        )
        assertEquals(0.5f, AutomationEvaluator.evaluateLane(linear, 50.0, 384.0), 0.001f)

        val curvedPos = linear.copy(points = listOf(AutomationPoint(0L, 0f, 0.8f), AutomationPoint(100L, 1f, 0f)))
        val curvedNeg = linear.copy(points = listOf(AutomationPoint(0L, 0f, -0.8f), AutomationPoint(100L, 1f, 0f)))
        assertTrue(AutomationEvaluator.evaluateLane(curvedPos, 50.0, 384.0) < 0.3f)
        assertTrue(AutomationEvaluator.evaluateLane(curvedNeg, 50.0, 384.0) > 0.7f)

        val lfo = AutomationLane(
            targetParam = "mix.kick.volume",
            lfoShape = AutomationLfoShape.SQUARE,
            lfoRateBeats = 1f,
            lfoDepth = 0.6f,
            lfoCenter = 0.5f
        )
        val firstHalf = AutomationEvaluator.evaluateLane(lfo, 10.0, 384.0)
        val secondHalf = AutomationEvaluator.evaluateLane(lfo, 70.0, 384.0)
        assertTrue("Square LFO first half ($firstHalf) must exceed second half ($secondHalf)", firstHalf > secondHalf)
        assertEquals(firstHalf, AutomationEvaluator.evaluateLane(lfo, 394.0, 384.0), 0.001f)
    }

    @Test
    fun `mixer and automation commands undo redo and serialize cleanly`() {
        val mgr = CommandManager(PulseForgeProject.createDefault())
        mgr.execute(UpdateMixerChannelCommand("kick", transform = { it.copy(gainDb = -6f, eqLowDb = 4f, sendReverb = 0.3f) }))
        assertEquals(-6f, mgr.project.value.mixerFor("kick").gainDb, 0.01f)

        mgr.execute(UpdateMasterFxCommand(transform = { it.copy(delayDivision = "1/16", reverbMix = 0.45f) }))
        assertEquals("1/16", mgr.project.value.masterFx.delayDivision)

        mgr.execute(
            UpsertAutomationLaneCommand(
                AutomationLane(
                    targetParam = "master.cutoff",
                    points = listOf(AutomationPoint(0L, 0.2f), AutomationPoint(192L, 0.9f, -0.4f)),
                    lfoShape = AutomationLfoShape.SINE,
                    lfoRateBeats = 2f,
                    lfoDepth = 0.25f
                )
            )
        )
        mgr.execute(RecordAutomationPointCommand("master.cutoff", tick = 96L, normalizedValue = 0.6f))
        mgr.execute(RecordAutomationPointCommand("master.cutoff", tick = 100L, normalizedValue = 0.7f)) // coalesces with tick 96
        val lane = mgr.project.value.automations.first { it.targetParam == "master.cutoff" }
        assertEquals(3, lane.points.size)

        // JSON roundtrip preserves Phase 4 fields
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        val encoded = json.encodeToString(PulseForgeProject.serializer(), mgr.project.value)
        val decoded = json.decodeFromString(PulseForgeProject.serializer(), encoded)
        assertEquals("1/16", decoded.masterFx.delayDivision)
        assertEquals(4f, decoded.mixerFor("kick").eqLowDb, 0.01f)
        assertEquals(AutomationLfoShape.SINE, decoded.automations.first().lfoShape)

        mgr.undo()
        mgr.undo()
        mgr.undo()
        mgr.undo()
        assertEquals("1/8D", mgr.project.value.masterFx.delayDivision)
    }

    @Test
    fun `offline engine render with full FX chain and automation stays bounded and audible`() {
        var proj = PulseForgeProject.createDefault()
        proj = UpdateMixerChannelCommand("snare", transform = {
            it.copy(eqHighDb = 3f, saturation = 0.35f, sendDelay = 0.4f, sendReverb = 0.45f, sidechainSourceId = "kick", sidechainAmount = 0.6f)
        }).apply(proj)
        proj = UpdateMasterFxCommand(transform = {
            it.copy(delayEnabled = true, reverbEnabled = true, filterEnabled = true, filterCutoffHz = 6000f, compEnabled = true)
        }).apply(proj)
        proj = UpsertAutomationLaneCommand(
            AutomationLane(
                targetParam = AutomationEvaluator.TARGET_MASTER_CUTOFF,
                points = listOf(AutomationPoint(0L, 0.35f), AutomationPoint(192L, 0.95f), AutomationPoint(384L, 0.4f))
            )
        ).apply(proj)

        val rendered = PulseAudioEngine.renderOffline(proj, totalFrames = 48000, sampleRate = 48000)
        var peak = 0f
        for (s in rendered) {
            assertTrue("Rendered sample must be finite", s.isFinite())
            val a = abs(s)
            if (a > peak) peak = a
        }
        assertTrue("Full FX render must be audible (peak=$peak)", peak > 0.08f)
        assertTrue("Master limiter must cap output <= 1.0 (peak=$peak)", peak <= 1.0f)
    }
}
