package com.example.pulseforge

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.example.pulseforge.audio.AutoCurvePreset
import com.example.pulseforge.audio.MixerConsolePreset
import com.example.pulseforge.audio.StudioPresets
import com.example.pulseforge.files.ExportFolderManager
import com.example.pulseforge.files.OpenSampleCatalog
import com.example.pulseforge.files.PresetCategory
import com.example.pulseforge.files.ProjectExporter
import com.example.pulseforge.files.RemoteSampleDownloader
import com.example.pulseforge.files.UserPresetRepository
import com.example.pulseforge.model.PulseForgeProject
import com.example.pulseforge.model.StepData
import com.example.pulseforge.ui.pianoroll.ChordType
import com.example.pulseforge.ui.pianoroll.ScaleHelper
import com.example.pulseforge.ui.score.ScoreTemplateCategory
import com.example.pulseforge.ui.score.ScoreTemplateLibrary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.nio.ByteBuffer
import java.nio.ByteOrder

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExportPresetsScoresOpenSamplesTest {

    @Test
    fun midiExport_doesNotTruncateSongBarsBeyondEight() {
        val base = PulseForgeProject.createDefault()
        val kickCh = base.channels.first()
        val activeSteps = List(base.activePattern.stepCount) { idx ->
            StepData(active = idx == 0, velocity = 0.9f)
        }
        val updatedPattern = base.activePattern.copy(
            channelSteps = base.activePattern.channelSteps + (kickCh.id to activeSteps)
        )
        val project = base.copy(patterns = listOf(updatedPattern), activePatternId = updatedPattern.id)

        val midi8 = ProjectExporter.encodeMidiSmf(project, bars = 8)
        val midi16 = ProjectExporter.encodeMidiSmf(project, bars = 16)

        val lastTick8 = maxTrackTick(midi8, trackIndex = 1)
        val lastTick16 = maxTrackTick(midi16, trackIndex = 1)

        // 16 bars must span strictly further than 8 bars (no silent clamp at 8)
        assertTrue("Expected 16-bar MIDI ($lastTick16) > 8-bar MIDI ($lastTick8)", lastTick16 > lastTick8)
        assertTrue("Expected 16-bar MIDI >= 15 bars of ticks", lastTick16 >= 15 * 16 * PulseForgeProject.TICKS_PER_STEP)
    }

    private fun maxTrackTick(midi: ByteArray, trackIndex: Int): Int {
        var pos = 14 // skip MThd header (4 + 4 + 6)
        var currentTrack = 0
        while (pos + 8 <= midi.size) {
            val len = ByteBuffer.wrap(midi, pos + 4, 4).order(ByteOrder.BIG_ENDIAN).int
            val start = pos + 8
            val end = (start + len).coerceAtMost(midi.size)
            if (currentTrack == trackIndex) {
                var i = start
                var tick = 0
                var runningStatus = 0
                while (i < end) {
                    var delta = 0
                    while (i < end) {
                        val b = midi[i++].toInt() and 0xFF
                        delta = (delta shl 7) or (b and 0x7F)
                        if ((b and 0x80) == 0) break
                    }
                    tick += delta
                    if (i >= end) break
                    val statusByte = midi[i].toInt() and 0xFF
                    if (statusByte == 0xFF) {
                        i++ // meta type
                        if (i >= end) break
                        var mLen = 0
                        while (i < end) {
                            val b = midi[i++].toInt() and 0xFF
                            mLen = (mLen shl 7) or (b and 0x7F)
                            if ((b and 0x80) == 0) break
                        }
                        i += mLen
                    } else if ((statusByte and 0x80) != 0) {
                        runningStatus = statusByte
                        i++
                        val dataCount = if ((runningStatus and 0xF0) == 0xC0 || (runningStatus and 0xF0) == 0xD0) 1 else 2
                        i += dataCount
                    } else {
                        val dataCount = if ((runningStatus and 0xF0) == 0xC0 || (runningStatus and 0xF0) == 0xD0) 1 else 2
                        i += dataCount
                    }
                }
                return tick
            }
            pos = end
            currentTrack++
        }
        return -1
    }

    @Test
    fun exportFolderManager_savesLoadsAndClearsPersistedFolder() {
        val context: Context = ApplicationProvider.getApplicationContext()
        ExportFolderManager.clearFolder(context)
        assertNull(ExportFolderManager.loadFolder(context))

        val fakeTree = Uri.parse("content://com.android.externalstorage.documents/tree/primary%3AMusic%2FPulseForge")
        val saved = ExportFolderManager.saveFolder(context, fakeTree)
        assertEquals(fakeTree.toString(), saved.treeUri.toString())
        assertEquals("PulseForge", saved.displayName)

        val reloaded = ExportFolderManager.loadFolder(context)
        assertNotNull(reloaded)
        assertEquals("PulseForge", reloaded!!.displayName)
        assertEquals(fakeTree.toString(), reloaded.treeUri.toString())

        ExportFolderManager.clearFolder(context)
        assertNull(ExportFolderManager.loadFolder(context))
    }

    @Test
    fun enrichedPresets_haveUniqueIdsNamesAndApplyCleanly() {
        val seeds = UserPresetRepository.builtInSeeds()
        assertTrue("Expected at least 23 built-in presets, got ${seeds.size}", seeds.size >= 23)
        assertEquals("Preset IDs must be unique", seeds.size, seeds.map { it.id }.toSet().size)
        assertEquals("Preset names must be unique", seeds.size, seeds.map { it.name.lowercase() }.toSet().size)
        assertEquals(
            "All PresetCategory values must be represented",
            PresetCategory.entries.toSet(),
            seeds.map { it.category }.toSet()
        )

        val project = PulseForgeProject.createDefault()
        MixerConsolePreset.entries.forEach { preset ->
            val next = StudioPresets.buildMixerPresetCommand(project, preset).apply(project)
            assertEquals(project.channels.size, next.channels.size)
        }
        AutoCurvePreset.entries.forEach { curve ->
            val next = StudioPresets.buildAutomationCurveCommand("master.filterCutoff", 384L, curve).apply(project)
            assertTrue("Automation lane points should be non-empty for $curve", next.automations.first().points.isNotEmpty())
        }
        assertTrue("Expected >= 18 AI chain presets", StudioPresets.aiChainPresets.size >= 18)
    }

    @Test
    fun scoreTemplatesAndScales_produceValidBoundedNotes() {
        assertTrue("Expected >= 20 score templates", ScoreTemplateLibrary.templates.size >= 20)
        assertEquals(
            ScoreTemplateLibrary.templates.size,
            ScoreTemplateLibrary.templates.map { it.id }.toSet().size
        )
        val categoriesPresent = ScoreTemplateLibrary.templates.map { it.category }.toSet()
        assertTrue(ScoreTemplateCategory.BASS in categoriesPresent)
        assertTrue(ScoreTemplateCategory.CHORDS in categoriesPresent)
        assertTrue(ScoreTemplateCategory.MELODY in categoriesPresent)
        assertTrue(ScoreTemplateCategory.ARP in categoriesPresent)

        val loopTicks = 384L
        ScoreTemplateLibrary.templates.forEach { tpl ->
            val notes = tpl.buildNotes(loopTicks)
            assertTrue("Template ${tpl.id} must yield notes", notes.isNotEmpty())
            notes.forEach { n ->
                assertTrue("MIDI out of bounds: ${n.midiNote}", n.midiNote in 24..96)
                assertTrue("startTick out of loop: ${n.startTick}", n.startTick in 0L until loopTicks)
                assertTrue("velocity out of bounds: ${n.velocity}", n.velocity in 20..127)
                assertTrue("duration too short: ${n.durationTicks}", n.durationTicks >= 24L)
            }
        }

        // Verify new scales & chords
        val scaleNames = ScaleHelper.scales.map { it.first }
        assertTrue("Dorien" in scaleNames)
        assertTrue("Phrygien" in scaleNames)
        assertTrue("Mineure Harmonique" in scaleNames)
        assertTrue("Gnawa Penta" in scaleNames)
        assertEquals(listOf(60, 63, 66), ScaleHelper.chordNotes(60, ChordType.DIM))
        assertEquals(listOf(60, 64, 68), ScaleHelper.chordNotes(60, ChordType.AUG))
        assertEquals(listOf(60, 64, 67, 70), ScaleHelper.chordNotes(60, ChordType.DOM7))
        assertEquals(listOf(60, 63, 67, 70, 74), ScaleHelper.chordNotes(60, ChordType.MIN9))
    }

    @Test
    fun openSampleCatalogAndUrlValidation_enforceSafetyAndMetadata() {
        assertTrue("Expected >= 12 open sample libraries", OpenSampleCatalog.libraries.size >= 12)
        OpenSampleCatalog.libraries.forEach { lib ->
            assertTrue("Library URL must be HTTPS: ${lib.url}", lib.url.startsWith("https://"))
            assertTrue("Library license must be non-blank", lib.licenseBadge.isNotBlank())
            assertTrue("Library description must be non-blank", lib.description.isNotBlank())
            assertTrue(RemoteSampleDownloader.validateUrl(lib.url).isSuccess)
        }

        assertTrue(RemoteSampleDownloader.validateUrl("https://cdn.example.org/kick_01.wav").isSuccess)
        assertFalse(RemoteSampleDownloader.validateUrl("").isSuccess)
        assertFalse(RemoteSampleDownloader.validateUrl("http://example.org/kick.wav").isSuccess)
        assertFalse(RemoteSampleDownloader.validateUrl("file:///etc/passwd").isSuccess)
        assertFalse(RemoteSampleDownloader.validateUrl("https://localhost/test.wav").isSuccess)
        assertFalse(RemoteSampleDownloader.validateUrl("https://127.0.0.1/test.wav").isSuccess)
        assertFalse(RemoteSampleDownloader.validateUrl("https://192.168.1.5/test.wav").isSuccess)
        assertFalse(RemoteSampleDownloader.validateUrl("https://user:pass@example.org/a.wav").isSuccess)

        assertEquals("kick analog 808", RemoteSampleDownloader.inferDisplayName("https://cdn.example.org/kick_analog-808.wav"))
        assertEquals("Mon Kick", RemoteSampleDownloader.inferDisplayName("https://cdn.example.org/a.wav", "Mon Kick"))
        assertEquals("ogg", RemoteSampleDownloader.inferExtension("https://cdn.example.org/hit.ogg", null))
        assertEquals("flac", RemoteSampleDownloader.inferExtension("https://cdn.example.org/download?id=1", "audio/flac"))
        assertEquals("mp3", RemoteSampleDownloader.inferExtension("https://cdn.example.org/sound", "audio/mpeg"))
    }
}
