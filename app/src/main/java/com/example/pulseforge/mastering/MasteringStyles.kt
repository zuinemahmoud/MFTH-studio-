package com.example.pulseforge.mastering

import android.content.Context
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

/**
 * All 13 requested "Master en un tap" styles + private persistence for user-saved custom styles.
 */
object MasteringStylesCatalog {

    private fun eq(
        lowCut: Double = 30.0,
        lowShelf: Double = 0.0,
        mud: Double = 0.0,
        mid: Double = 0.0,
        presence: Double = 0.0,
        harsh: Double = 0.0,
        air: Double = 0.0,
        airSide: Boolean = true
    ): List<EqBandParam> = listOf(
        EqBandParam(0, true, lowCut, 0.0, 0.71, EqBandType.LOW_CUT),
        EqBandParam(1, true, 85.0, lowShelf, 0.75, EqBandType.LOW_SHELF),
        EqBandParam(2, true, 240.0, mud, 1.3, EqBandType.PEAK),
        EqBandParam(3, true, 520.0, -mud * 0.25, 1.4, EqBandType.PEAK),
        EqBandParam(4, true, 1250.0, mid, 1.0, EqBandType.PEAK),
        EqBandParam(5, true, 3200.0, presence, 1.3, EqBandType.PEAK),
        EqBandParam(6, true, 6400.0, harsh, 1.5, EqBandType.PEAK, EqChannelMode.MID, dynamicRangeDb = if (harsh < 0) -2.0 else 0.0),
        EqBandParam(7, true, 11500.0, air, 0.75, EqBandType.HIGH_SHELF, if (airSide) EqChannelMode.SIDE else EqChannelMode.STEREO)
    )

    val BUILT_IN_STYLES: List<MasteringStylePreset> = listOf(
        MasteringStylePreset(
            "universel", "Universel", "Équilibré et transparent pour tout genre",
            chain = MasteringChain(styleId = "universel", intensity = 5, eqBands = eq(lowShelf = 0.8, mud = -0.8, air = 1.2), compressor = BusCompressorParams(true, -16.0, 2.0, 22.0, 140.0, 6.0, 1.0, 0.9))
        ),
        MasteringStylePreset(
            "naturel", "Naturel", "Respecte la dynamique et le timbre original",
            chain = MasteringChain(styleId = "naturel", intensity = 3, eqBands = eq(lowCut = 24.0, mud = -0.4, air = 0.6), compressor = BusCompressorParams(true, -20.0, 1.5, 30.0, 180.0, 8.0, 0.5, 0.6))
        ),
        MasteringStylePreset(
            "percutant", "Percutant", "Impact et attaque renforcés sur les transitoires",
            chain = MasteringChain(styleId = "percutant", intensity = 6, eqBands = eq(lowShelf = 1.5, mud = -1.2, presence = 1.0, air = 1.0), transient = TransientParams(true, 0.35, -0.1), compressor = BusCompressorParams(true, -14.0, 3.0, 35.0, 90.0, 4.0, 1.5, 0.85))
        ),
        MasteringStylePreset(
            "clarte", "Clarté", "Ouverture dans les aigus et décongestion bas-médium",
            chain = MasteringChain(styleId = "clarte", intensity = 5, eqBands = eq(mud = -1.8, presence = 1.4, harsh = -1.0, air = 2.4), tiltAndMatch = TiltAndMatchEqParams(tiltEnabled = true, tiltDb = 1.0))
        ),
        MasteringStylePreset(
            "bande_chaude", "Bande chaude", "Grave rond, aigus adoucis et légère saturation",
            chain = MasteringChain(styleId = "bande_chaude", intensity = 6, eqBands = eq(lowShelf = 1.8, mud = 0.5, presence = -0.6, air = -0.8), tiltAndMatch = TiltAndMatchEqParams(tiltEnabled = true, tiltDb = -0.8), softClipper = SoftClipperParams(true, 2.2, -0.5))
        ),
        MasteringStylePreset(
            "spatial", "Spatial", "Largeur stéréo accrue avec graves maintenus en mono",
            chain = MasteringChain(styleId = "spatial", intensity = 5, eqBands = eq(mud = -0.6, air = 1.8, airSide = true), monoSubHz = 110.0, stereoWidth = 1.28)
        ),
        MasteringStylePreset(
            "cinema", "Cinéma", "Ampleur large bande et grande réserve dynamique",
            chain = MasteringChain(styleId = "cinema", intensity = 4, eqBands = eq(lowCut = 22.0, lowShelf = 1.2, air = 1.5), monoSubHz = 70.0, stereoWidth = 1.18, multiband = MultibandParams(true), compressor = BusCompressorParams(true, -22.0, 1.6, 40.0, 220.0, 8.0, 0.5, 0.7))
        ),
        MasteringStylePreset(
            "club", "Club", "Gros bas du spectre, énergie élevée et limiteur serré",
            chain = MasteringChain(styleId = "club", intensity = 7, eqBands = eq(lowCut = 34.0, lowShelf = 2.5, mud = -1.6, presence = 1.2, air = 1.8), monoSubHz = 120.0, stereoWidth = 1.16, multiband = MultibandParams(true, low = MultibandBandParams(-15.0, 2.8, 1.2)), softClipper = SoftClipperParams(true, 2.8, -0.4), limiter = TruePeakLimiterParams(true, -0.8, 3.0, 60.0))
        ),
        MasteringStylePreset(
            "lofi", "Lo-fi", "Grain vintage, haut du spectre feutré et compression douce",
            chain = MasteringChain(styleId = "lofi", intensity = 6, eqBands = eq(lowCut = 48.0, lowShelf = 1.0, mud = 1.0, air = -3.2, airSide = false), softClipper = SoftClipperParams(true, 3.2, -0.8), compressor = BusCompressorParams(true, -18.0, 2.8, 15.0, 160.0, 6.0, 1.0, 0.8))
        ),
        MasteringStylePreset(
            "voix_en_avant", "Voix en avant", "Centre Mid précis et présence vocale douce",
            chain = MasteringChain(styleId = "voix_en_avant", intensity = 5, eqBands = eq(lowCut = 40.0, mud = -1.4, mid = 1.2, presence = 1.6, harsh = -1.6, air = 1.0, airSide = false), stereoWidth = 0.94, multiband = MultibandParams(true, mid = MultibandBandParams(-16.0, 2.2, 0.8)))
        ),
        MasteringStylePreset(
            "acoustique", "Acoustique", "Transparence, respiration et équilibre naturel",
            chain = MasteringChain(styleId = "acoustique", intensity = 3, eqBands = eq(lowCut = 36.0, mud = -0.8, air = 1.1), compressor = BusCompressorParams(true, -21.0, 1.4, 28.0, 200.0, 8.0, 0.5, 0.55))
        ),
        MasteringStylePreset(
            "trap", "Trap", "Sub contrôlé, clap/hi-hats nets et soft clipper punchy",
            chain = MasteringChain(styleId = "trap", intensity = 7, eqBands = eq(lowCut = 28.0, lowShelf = 2.6, mud = -2.0, presence = 1.4, harsh = -1.2, air = 2.2), monoSubHz = 115.0, transient = TransientParams(true, 0.25, 0.0), softClipper = SoftClipperParams(true, 3.0, -0.3))
        ),
        MasteringStylePreset(
            "rai_chaabi", "Raï / Chaâbi", "Percussions vives, médium chaleureux et largeur festive",
            chain = MasteringChain(styleId = "rai_chaabi", intensity = 6, eqBands = eq(lowCut = 35.0, lowShelf = 1.4, mud = -1.0, mid = 1.1, presence = 1.5, harsh = -1.4, air = 1.8), stereoWidth = 1.18, transient = TransientParams(true, 0.22, 0.05), softClipper = SoftClipperParams(true, 1.8, -0.5))
        )
    )
}

class MasteringStylesRepository(private val context: Context) {
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val customFile: File
        get() = File(context.filesDir, "mastering_custom_styles.json")

    fun loadAllStyles(): List<MasteringStylePreset> =
        MasteringStylesCatalog.BUILT_IN_STYLES + loadCustomStyles()

    fun loadCustomStyles(): List<MasteringStylePreset> {
        if (!customFile.exists()) return emptyList()
        return runCatching {
            json.decodeFromString<List<MasteringStylePreset>>(customFile.readText())
        }.getOrDefault(emptyList())
    }

    fun saveCustomStyle(name: String, chain: MasteringChain): List<MasteringStylePreset> {
        val clean = name.trim().take(28).ifBlank { "Mon Style" }
        val id = "custom_${clean.lowercase().replace(Regex("[^a-z0-9]"), "_")}_${System.currentTimeMillis() % 10000}"
        val preset = MasteringStylePreset(
            id = id,
            name = clean,
            description = "Style personnel enregistré",
            isCustom = true,
            chain = chain.copy(styleId = id)
        )
        val updated = loadCustomStyles() + preset
        customFile.writeText(json.encodeToString(updated))
        return MasteringStylesCatalog.BUILT_IN_STYLES + updated
    }

    fun deleteCustomStyle(id: String): List<MasteringStylePreset> {
        val updated = loadCustomStyles().filterNot { it.id == id }
        customFile.writeText(json.encodeToString(updated))
        return MasteringStylesCatalog.BUILT_IN_STYLES + updated
    }
}
