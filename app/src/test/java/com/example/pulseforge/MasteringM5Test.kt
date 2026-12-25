package com.example.pulseforge

import com.example.pulseforge.mastering.AlbumTrackItem
import com.example.pulseforge.mastering.AudioTags
import com.example.pulseforge.mastering.MasteringAlbumManager
import com.example.pulseforge.mastering.MasteringFingerprintAndLookup
import com.example.pulseforge.mastering.MasteringTagsAndIds
import com.example.pulseforge.mastering.MasteringWatermark
import com.example.pulseforge.mastering.WatermarkSettings
import com.example.pulseforge.model.SampleBuffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

class MasteringM5Test {

    private fun chordStereo(sr: Int, seconds: Double, freqs: List<Double>, amp: Double = 0.18): SampleBuffer {
        val frames = (sr * seconds).toInt()
        val pcm = FloatArray(frames * 2)
        for (i in 0 until frames) {
            var s = 0.0
            for (f in freqs) s += sin(2.0 * PI * f * i / sr)
            val v = (s / freqs.size * amp).toFloat()
            pcm[i * 2] = v
            pcm[i * 2 + 1] = v
        }
        return SampleBuffer(sr, 2, pcm)
    }

    private fun minimalWavBytes(): ByteArray {
        val dataBytes = ByteArray(64)
        val total = 44 + dataBytes.size
        val bb = ByteBuffer.allocate(total).order(ByteOrder.LITTLE_ENDIAN)
        bb.put("RIFF".toByteArray(StandardCharsets.US_ASCII))
        bb.putInt(total - 8)
        bb.put("WAVE".toByteArray(StandardCharsets.US_ASCII))
        bb.put("fmt ".toByteArray(StandardCharsets.US_ASCII))
        bb.putInt(16)
        bb.putShort(1) // PCM
        bb.putShort(2) // stereo
        bb.putInt(48000)
        bb.putInt(48000 * 4)
        bb.putShort(4)
        bb.putShort(16)
        bb.put("data".toByteArray(StandardCharsets.US_ASCII))
        bb.putInt(dataBytes.size)
        bb.put(dataBytes)
        return bb.array()
    }

    @Test
    fun identifierValidation_checksIsrcIswcAndUpcEanCheckDigits() {
        // Compute valid ISWC check digit for T-034524680-X
        val body = "034524680"
        val sum = 1 + body.indices.sumOf { (body[it] - '0') * (it + 1) }
        val iswcCheck = (10 - (sum % 10)) % 10
        val validIswc = "T-$body-$iswcCheck"
        val badIswc = "T-$body-${(iswcCheck + 1) % 10}"

        val good = MasteringTagsAndIds.validateIdentifiers(
            AudioTags(isrc = "FR-Z03-26-00123", iswc = validIswc, upcEan = "4006381333931") // valid EAN-13
        )
        assertTrue(good.isrcValid)
        assertTrue(good.iswcValid)
        assertTrue(good.upcValid)

        val bad = MasteringTagsAndIds.validateIdentifiers(
            AudioTags(isrc = "INVALID", iswc = badIswc, upcEan = "4006381333932")
        )
        assertFalse(bad.isrcValid)
        assertFalse(bad.iswcValid)
        assertFalse(bad.upcValid)
    }

    @Test
    fun tagCleanupPreview_removesAdsUrlsEmailsMojibakeAndPreservesRightsByDefault() {
        val dirty = AudioTags(
            title = "CafÃ© Beat Free Download https://spam.example",
            artist = "DJ Test contact@example.com",
            comment = "visit promo +33 6 12 34 56 78",
            copyright = "© 2026 Label https://label.example",
            isrc = "FRZ032600001",
            coverCount = 3
        )
        val preview = MasteringTagsAndIds.previewCleanup(dirty, preserveRights = true)
        assertTrue(preview.cleaned.title.contains("Café"))
        assertFalse(preview.cleaned.title.contains("https://"))
        assertFalse(preview.cleaned.artist.contains("@"))
        assertEquals(1, preview.cleaned.coverCount)
        assertEquals(2, preview.removedDuplicateCovers)
        // Rights fields strictly preserved when preserveRights = true
        assertEquals(dirty.copyright, preview.cleaned.copyright)
        assertEquals(dirty.isrc, preview.cleaned.isrc)
        assertTrue(preview.diffs.size >= 4)
    }

    @Test
    fun wavInfoAndId3v2_roundTripReadAndWrite() {
        val tags = AudioTags(
            title = "Nuit Cyber",
            artist = "PulseForge",
            album = "Session 1",
            genre = "Electro",
            copyright = "2026 PulseForge",
            isrc = "FRZ032600099"
        )
        val taggedWav = MasteringTagsAndIds.writeWavInfoTags(minimalWavBytes(), tags)
        val readWav = MasteringTagsAndIds.readTagsFromBytes(taggedWav, "test.wav")
        assertEquals("WAV INFO/BWF", readWav.formatDetected)
        assertEquals("Nuit Cyber", readWav.title)
        assertEquals("PulseForge", readWav.artist)
        assertEquals("FRZ032600099", readWav.isrc)

        val id3 = MasteringTagsAndIds.buildId3v23HeaderBytes(tags)
        val readId3 = MasteringTagsAndIds.readTagsFromBytes(id3, "test.mp3")
        assertTrue(readId3.formatDetected.startsWith("MP3 ID3v2"))
        assertEquals("Nuit Cyber", readId3.title)
        assertEquals("PulseForge", readId3.artist)
        assertEquals("Session 1", readId3.album)
    }

    @Test
    fun fingerprint_producesIdenticalHashesForSameSignalAndLowSimilarityForDifferent() {
        val a = chordStereo(48000, 2.0, listOf(220.0, 330.0, 440.0))
        val b = chordStereo(48000, 2.0, listOf(277.2, 415.3, 659.3))
        val fpA = MasteringFingerprintAndLookup.computeFingerprint(a)
        val fpA2 = MasteringFingerprintAndLookup.computeFingerprint(a)
        val fpB = MasteringFingerprintAndLookup.computeFingerprint(b)

        assertTrue(fpA.subFingerprints.isNotEmpty())
        assertTrue(fpA.encodedBase64.isNotBlank())
        assertEquals(1.0, MasteringFingerprintAndLookup.similarity(fpA, fpA2), 1e-6)
        assertTrue(MasteringFingerprintAndLookup.similarity(fpA, fpB) < 0.85)
    }

    @Test
    fun watermark_embedAndDetectSurvivesQuantizationAndRejectsWrongKey() {
        val src = chordStereo(48000, 1.5, listOf(220.0, 440.0, 660.0), amp = 0.25)
        val settings = WatermarkSettings(enabledOnExport = true, ownerId = "PF_OWNER1", secretKey = "TopSecretKey42", strength = 0.015)
        val embedded = MasteringWatermark.embed(src, settings)

        // Simulate 16-bit PCM quantization loss
        val quantized = FloatArray(embedded.interleavedPcm.size) { i ->
            ((embedded.interleavedPcm[i] * 32767f).roundToInt() / 32767f)
        }
        val detGood = MasteringWatermark.detect(SampleBuffer(48000, 2, quantized), "TopSecretKey42")
        assertTrue("Expected watermark detected: ${detGood.message}", detGood.detected)
        assertTrue(detGood.crcValid)
        assertEquals("PF_OWNER1", detGood.ownerId)

        val detWrong = MasteringWatermark.detect(SampleBuffer(48000, 2, quantized), "WrongKey999")
        assertFalse(detWrong.detected)

        val taggedPreview = MasteringWatermark.applyAudiblePreviewTag(src)
        assertTrue(taggedPreview.interleavedPcm.all { it.isFinite() && abs(it) <= 1f })
    }

    @Test
    fun albumManager_computesCoherenceDetectsDuplicatesReordersAndCleansTags() {
        val fp1 = MasteringFingerprintAndLookup.computeFingerprint(chordStereo(48000, 1.5, listOf(220.0, 330.0)))
        val fp2 = MasteringFingerprintAndLookup.computeFingerprint(chordStereo(48000, 1.5, listOf(293.7, 440.0)))
        val tracks = listOf(
            AlbumTrackItem("t1", "Intro", -18.0, -3.0, 1200.0, 120.0, tags = AudioTags(title = "Intro https://x.com", copyright = "© 2026")),
            AlbumTrackItem("t2", "Single", -12.0, -1.0, 1800.0, 180.0, tags = AudioTags(title = "Single")),
            AlbumTrackItem("t3", "Intro Dup", -18.0, -3.0, 1200.0, 120.0, tags = AudioTags(title = "Intro Dup"))
        )
        val summary = MasteringAlbumManager.computeCoherence(
            tracks = tracks,
            fingerprints = mapOf("t1" to fp1, "t2" to fp2, "t3" to fp1),
            useAesTd1008Cap = true,
            targetLufs = -14.0
        )
        assertEquals(6.0, summary.spreadBeforeLu, 1e-6)
        assertNull(summary.tracks[0].duplicateOfTrackName)
        assertNotNull(summary.tracks[2].duplicateOfTrackName)
        assertEquals("Intro", summary.tracks[2].duplicateOfTrackName)

        val moved = MasteringAlbumManager.moveTrack(tracks, 0, 2)
        assertEquals("t1", moved[2].id)

        val (cleaned, diffCount) = MasteringAlbumManager.batchCleanTags(tracks, preserveRights = true)
        assertTrue(diffCount >= 1)
        assertFalse(cleaned[0].tags.title.contains("https://"))
        assertEquals("© 2026", cleaned[0].tags.copyright)
    }
}
