package com.example.pulseforge

import com.example.pulseforge.audio.MixerRuntime
import com.example.pulseforge.audio.PulseAudioEngine
import com.example.pulseforge.model.DrumType
import com.example.pulseforge.model.PulseForgeProject
import com.example.pulseforge.sequencer.PatternSnapshot
import com.example.pulseforge.synth.DrumVoicePool
import com.example.pulseforge.synth.MixerMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class AudioPerformanceAndBypassTest {

    @Test
    fun fastDbConversionsMatchExactWithinSmallTolerance() {
        val dbValues = floatArrayOf(-36f, -24f, -12f, -6f, -3f, 0f, 3f, 6f, 12f)
        for (db in dbValues) {
            val exact = MixerMath.dbToLinear(db)
            val approx = MixerMath.fastDbToLinear(db)
            val relErr = abs(exact - approx) / exact.coerceAtLeast(1e-5f)
            assertTrue("fastDbToLinear($db) exact=$exact approx=$approx relErr=$relErr", relErr < 0.02f)

            val backDb = MixerMath.fastLinearToDb(exact)
            assertTrue("fastLinearToDb($exact) expected=$db got=$backDb", abs(backDb - db) < 0.25f)
        }
        assertEquals(0f, MixerMath.fastDbToLinear(-60f), 0f)
        assertEquals(-48f, MixerMath.fastLinearToDb(0f), 0f)
    }

    @Test
    fun voicePoolDefaultsTo32VoicesAndSinglePassRoutesChannels() {
        val pool = DrumVoicePool(sampleRate = 48000f)
        assertEquals(32, pool.maxVoices)

        val chCount = 4
        val chBufs = Array(chCount) { FloatArray(512 * 2) }
        val metroBuf = FloatArray(512 * 2)
        val activeFlags = BooleanArray(chCount)
        val mutedFlags = BooleanArray(chCount)

        pool.trigger(DrumType.KICK.ordinal, vel = 0.9f, channelVolume = 0.9f, pan = 0f, channelIndex = 0)
        pool.trigger(DrumType.SNARE.ordinal, vel = 0.8f, channelVolume = 0.8f, pan = 0f, channelIndex = 2)
        pool.trigger(DrumType.METRONOME.ordinal, vel = 0.7f, channelVolume = 0.7f, pan = 0f, channelIndex = -1)

        val anyMetro = pool.renderAdditiveAllChannels(
            channelBufs = chBufs,
            metroBuf = metroBuf,
            channelActiveFlags = activeFlags,
            startFrame = 0,
            frameCount = 512,
            channelMutedFlags = mutedFlags,
            channelCount = chCount
        )

        assertTrue(activeFlags[0])
        assertFalse(activeFlags[1])
        assertTrue(activeFlags[2])
        assertFalse(activeFlags[3])
        assertTrue(anyMetro)
        assertTrue(chBufs[0].any { abs(it) > 0.01f })
        assertTrue(chBufs[1].all { it == 0f })
        assertTrue(chBufs[2].any { abs(it) > 0.01f })
        assertTrue(metroBuf.any { abs(it) > 0.01f })
    }

    @Test
    fun mixerRuntimeSilentBypassProducesZeroOutput() {
        val project = PulseForgeProject.createDefault()
        val snapshot = PatternSnapshot.fromProject(project)
        val mixer = MixerRuntime(sampleRate = 48000f, maxBlockFrames = 1024)
        val out = FloatArray(1024 * 2)

        mixer.clearBlockBuffers(1024, snapshot.channelCount)
        mixer.processAndSum(out, 1024, snapshot, project.bpm)

        assertTrue(out.all { it == 0f && it.isFinite() })
        assertEquals(0f, mixer.masterGrDb, 0f)
    }

    @Test
    fun offlineRenderSupports512And1024StableBluetoothBlocks() {
        val project = PulseForgeProject.createDefault()
        for (blk in intArrayOf(512, 1024)) {
            val out = PulseAudioEngine.renderOffline(
                project = project,
                totalFrames = 24000,
                sampleRate = 48000,
                blockSize = blk
            )
            var maxAbs = 0f
            for (s in out) {
                assertTrue("Non-finite sample in blockSize=$blk", s.isFinite())
                val a = abs(s)
                if (a > maxAbs) maxAbs = a
            }
            assertTrue("Expected audible output for blockSize=$blk, maxAbs=$maxAbs", maxAbs > 0.05f)
            assertTrue("Expected bounded output <= 1.0 for blockSize=$blk, maxAbs=$maxAbs", maxAbs <= 1.0f)
        }
    }
}
