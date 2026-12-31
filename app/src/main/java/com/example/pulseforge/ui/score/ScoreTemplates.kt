package com.example.pulseforge.ui.score

import com.example.pulseforge.model.NoteEvent
import com.example.pulseforge.model.PulseForgeProject

enum class ScoreTemplateCategory(val label: String) {
    ALL("Tous"),
    BASS("Basses"),
    CHORDS("Accords"),
    MELODY("Mélodies"),
    ARP("Arpèges")
}

data class ScoreNoteSpec(
    val midiNote: Int,
    val startStep16: Int,
    val lengthSteps16: Int,
    val velocity: Int
)

/**
 * Ready-to-load musical Score template scaled cleanly to any pattern loopTicks.
 */
data class ScoreTemplate(
    val id: String,
    val title: String,
    val genre: String,
    val scaleLabel: String,
    val recommendedBpm: Int,
    val category: ScoreTemplateCategory,
    val description: String,
    val notes: List<ScoreNoteSpec>
) {
    fun buildNotes(loopTicks: Long): List<NoteEvent> {
        val safeLoop = loopTicks.coerceAtLeast(384L)
        val tickPerStep = PulseForgeProject.TICKS_PER_STEP.toLong()
        return notes.mapNotNull { spec ->
            val rawStart = spec.startStep16.coerceAtLeast(0) * tickPerStep
            if (rawStart >= safeLoop) {
                null
            } else {
                val maxDur = (safeLoop - rawStart).coerceAtLeast(24L)
                val rawDur = (spec.lengthSteps16.coerceAtLeast(1) * tickPerStep).coerceIn(24L, maxDur)
                NoteEvent(
                    midiNote = spec.midiNote.coerceIn(24, 96),
                    startTick = rawStart,
                    durationTicks = rawDur,
                    velocity = spec.velocity.coerceIn(20, 127)
                )
            }
        }
    }
}

object ScoreTemplateLibrary {
    val templates: List<ScoreTemplate> = listOf(
        ScoreTemplate(
            id = "score_rai_hijaz",
            title = "Mélodie Raï Hijaz",
            genre = "Raï",
            scaleLabel = "D Hijaz",
            recommendedBpm = 100,
            category = ScoreTemplateCategory.MELODY,
            description = "Phrase orientale expressive en Ré Hijaz avec broderie caractéristique.",
            notes = listOf(
                ScoreNoteSpec(62, 0, 2, 112),
                ScoreNoteSpec(63, 2, 1, 96),
                ScoreNoteSpec(66, 3, 2, 118),
                ScoreNoteSpec(67, 5, 1, 102),
                ScoreNoteSpec(66, 6, 2, 108),
                ScoreNoteSpec(63, 8, 2, 98),
                ScoreNoteSpec(62, 10, 2, 110),
                ScoreNoteSpec(60, 12, 2, 94),
                ScoreNoteSpec(62, 14, 2, 116)
            )
        ),
        ScoreTemplate(
            id = "score_gnawa_bass",
            title = "Guembri Gnawa Penta",
            genre = "Gnawa",
            scaleLabel = "E Gnawa Penta",
            recommendedBpm = 116,
            category = ScoreTemplateCategory.BASS,
            description = "Ligne de basse hypnotique inspirée du guembri en pentatonique mineure.",
            notes = listOf(
                ScoreNoteSpec(40, 0, 2, 120),
                ScoreNoteSpec(40, 3, 1, 88),
                ScoreNoteSpec(43, 4, 2, 108),
                ScoreNoteSpec(45, 6, 2, 104),
                ScoreNoteSpec(40, 8, 2, 118),
                ScoreNoteSpec(47, 11, 1, 96),
                ScoreNoteSpec(45, 12, 2, 110),
                ScoreNoteSpec(43, 14, 2, 102)
            )
        ),
        ScoreTemplate(
            id = "score_trap_808",
            title = "Ligne 808 Trap Mineure",
            genre = "Trap",
            scaleLabel = "C Mineure",
            recommendedBpm = 140,
            category = ScoreTemplateCategory.BASS,
            description = "Sub 808 lourd avec rebond syncopé et saut d'octave sur la fin de mesure.",
            notes = listOf(
                ScoreNoteSpec(36, 0, 3, 124),
                ScoreNoteSpec(36, 6, 2, 108),
                ScoreNoteSpec(39, 8, 3, 116),
                ScoreNoteSpec(41, 12, 2, 114),
                ScoreNoteSpec(48, 14, 1, 106),
                ScoreNoteSpec(43, 15, 1, 96)
            )
        ),
        ScoreTemplate(
            id = "score_house_chords",
            title = "Accords House m7",
            genre = "House",
            scaleLabel = "A Mineure",
            recommendedBpm = 124,
            category = ScoreTemplateCategory.CHORDS,
            description = "Stabs d'accords mineur 7 syncopés prêts pour le groove French House.",
            notes = listOf(
                // Am7 on step 0 & 6
                ScoreNoteSpec(57, 0, 2, 108), ScoreNoteSpec(60, 0, 2, 102), ScoreNoteSpec(64, 0, 2, 100), ScoreNoteSpec(67, 0, 2, 96),
                ScoreNoteSpec(57, 6, 2, 98), ScoreNoteSpec(60, 6, 2, 94), ScoreNoteSpec(64, 6, 2, 92), ScoreNoteSpec(67, 6, 2, 90),
                // Fmaj7 on step 10
                ScoreNoteSpec(53, 10, 2, 106), ScoreNoteSpec(57, 10, 2, 100), ScoreNoteSpec(60, 10, 2, 98), ScoreNoteSpec(64, 10, 2, 94),
                // G7 on step 14
                ScoreNoteSpec(55, 14, 2, 104), ScoreNoteSpec(59, 14, 2, 98), ScoreNoteSpec(62, 14, 2, 96), ScoreNoteSpec(65, 14, 2, 92)
            )
        ),
        ScoreTemplate(
            id = "score_lofi_jazz",
            title = "Voicings Lo-Fi Jazz",
            genre = "Lo-Fi",
            scaleLabel = "D Dorien",
            recommendedBpm = 84,
            category = ScoreTemplateCategory.CHORDS,
            description = "Progression chaleureuse Dm9 → G7 → Cmaj7 avec vélocités veloutées.",
            notes = listOf(
                ScoreNoteSpec(50, 0, 5, 86), ScoreNoteSpec(53, 0, 5, 80), ScoreNoteSpec(57, 0, 5, 82), ScoreNoteSpec(64, 0, 5, 78),
                ScoreNoteSpec(55, 6, 4, 88), ScoreNoteSpec(59, 6, 4, 82), ScoreNoteSpec(62, 6, 4, 80), ScoreNoteSpec(65, 6, 4, 76),
                ScoreNoteSpec(48, 11, 5, 90), ScoreNoteSpec(52, 11, 5, 84), ScoreNoteSpec(55, 11, 5, 82), ScoreNoteSpec(59, 11, 5, 78)
            )
        ),
        ScoreTemplate(
            id = "score_synthwave_arp",
            title = "Arpège Synthwave 80s",
            genre = "Synthwave",
            scaleLabel = "A Mineure",
            recommendedBpm = 116,
            category = ScoreTemplateCategory.ARP,
            description = "Arpège en croches rétro tendu, idéal avec réverbe et délai stéréo.",
            notes = listOf(
                ScoreNoteSpec(45, 0, 1, 108), ScoreNoteSpec(52, 1, 1, 90), ScoreNoteSpec(57, 2, 1, 104), ScoreNoteSpec(60, 3, 1, 94),
                ScoreNoteSpec(57, 4, 1, 102), ScoreNoteSpec(52, 5, 1, 88), ScoreNoteSpec(48, 6, 1, 106), ScoreNoteSpec(52, 7, 1, 92),
                ScoreNoteSpec(45, 8, 1, 110), ScoreNoteSpec(52, 9, 1, 90), ScoreNoteSpec(57, 10, 1, 104), ScoreNoteSpec(64, 11, 1, 98),
                ScoreNoteSpec(60, 12, 1, 106), ScoreNoteSpec(57, 13, 1, 92), ScoreNoteSpec(52, 14, 1, 98), ScoreNoteSpec(48, 15, 1, 88)
            )
        ),
        ScoreTemplate(
            id = "score_amapiano_log",
            title = "Log Drum Amapiano",
            genre = "Amapiano",
            scaleLabel = "F Mineure",
            recommendedBpm = 113,
            category = ScoreTemplateCategory.BASS,
            description = "Séquence percussive de log drum chaloupée avec contretemps dansants.",
            notes = listOf(
                ScoreNoteSpec(41, 0, 2, 116),
                ScoreNoteSpec(44, 3, 1, 96),
                ScoreNoteSpec(41, 4, 1, 104),
                ScoreNoteSpec(48, 6, 2, 112),
                ScoreNoteSpec(46, 9, 1, 100),
                ScoreNoteSpec(44, 10, 2, 108),
                ScoreNoteSpec(41, 12, 1, 118),
                ScoreNoteSpec(53, 14, 1, 98),
                ScoreNoteSpec(48, 15, 1, 104)
            )
        ),
        ScoreTemplate(
            id = "score_techno_rumble_arp",
            title = "Séquence Acid Techno",
            genre = "Techno",
            scaleLabel = "F Phrygien",
            recommendedBpm = 132,
            category = ScoreTemplateCategory.ARP,
            description = "Ostinato acide 303 en 16e notes avec accents marqués pour filtre résonant.",
            notes = listOf(
                ScoreNoteSpec(41, 0, 1, 122), ScoreNoteSpec(41, 1, 1, 76), ScoreNoteSpec(53, 2, 1, 116), ScoreNoteSpec(42, 3, 1, 92),
                ScoreNoteSpec(41, 4, 1, 112), ScoreNoteSpec(48, 5, 1, 88), ScoreNoteSpec(44, 6, 1, 120), ScoreNoteSpec(41, 7, 1, 78),
                ScoreNoteSpec(41, 8, 1, 124), ScoreNoteSpec(53, 9, 1, 102), ScoreNoteSpec(48, 10, 1, 114), ScoreNoteSpec(42, 11, 1, 96),
                ScoreNoteSpec(44, 12, 1, 118), ScoreNoteSpec(41, 13, 1, 82), ScoreNoteSpec(46, 14, 1, 112), ScoreNoteSpec(53, 15, 1, 104)
            )
        ),
        ScoreTemplate(
            id = "score_reggaeton_pluck",
            title = "Pluck Reggaeton Dembow",
            genre = "Reggaeton",
            scaleLabel = "G Mineure",
            recommendedBpm = 96,
            category = ScoreTemplateCategory.MELODY,
            description = "Motif solaire syncopé qui répond au dembow sur le contretemps.",
            notes = listOf(
                ScoreNoteSpec(55, 0, 2, 110),
                ScoreNoteSpec(62, 3, 2, 104),
                ScoreNoteSpec(60, 6, 2, 108),
                ScoreNoteSpec(58, 8, 2, 102),
                ScoreNoteSpec(60, 11, 1, 96),
                ScoreNoteSpec(62, 12, 2, 112),
                ScoreNoteSpec(65, 14, 2, 106)
            )
        ),
        ScoreTemplate(
            id = "score_boombap_keys",
            title = "Rhodes Boom Bap",
            genre = "Boom Bap",
            scaleLabel = "E Mineure",
            recommendedBpm = 90,
            category = ScoreTemplateCategory.CHORDS,
            description = "Deux accords feutrés à contre-pied avec légère dynamique vinyl.",
            notes = listOf(
                ScoreNoteSpec(52, 0, 6, 94), ScoreNoteSpec(55, 0, 6, 88), ScoreNoteSpec(59, 0, 6, 86), ScoreNoteSpec(62, 0, 6, 82),
                ScoreNoteSpec(50, 8, 4, 96), ScoreNoteSpec(54, 8, 4, 90), ScoreNoteSpec(57, 8, 4, 88), ScoreNoteSpec(60, 8, 4, 84),
                ScoreNoteSpec(48, 13, 3, 92), ScoreNoteSpec(52, 13, 3, 86), ScoreNoteSpec(55, 13, 3, 84)
            )
        ),
        ScoreTemplate(
            id = "score_afro_marimba",
            title = "Thème Afro Marimba",
            genre = "Afro House",
            scaleLabel = "C Pentatonique",
            recommendedBpm = 121,
            category = ScoreTemplateCategory.MELODY,
            description = "Mélodie joyeuse pentatonique à placement percussif 3-3-2.",
            notes = listOf(
                ScoreNoteSpec(60, 0, 2, 112),
                ScoreNoteSpec(64, 3, 2, 106),
                ScoreNoteSpec(67, 6, 2, 114),
                ScoreNoteSpec(69, 8, 2, 108),
                ScoreNoteSpec(67, 10, 2, 100),
                ScoreNoteSpec(64, 12, 2, 104),
                ScoreNoteSpec(62, 14, 2, 98)
            )
        ),
        ScoreTemplate(
            id = "score_ambient_arp",
            title = "Cascade Ambient",
            genre = "Ambient",
            scaleLabel = "C Majeure",
            recommendedBpm = 74,
            category = ScoreTemplateCategory.ARP,
            description = "Notes longues éthérées et espacées pour pads, nappes et échos dub.",
            notes = listOf(
                ScoreNoteSpec(60, 0, 4, 72),
                ScoreNoteSpec(64, 2, 4, 68),
                ScoreNoteSpec(67, 5, 4, 76),
                ScoreNoteSpec(71, 8, 4, 74),
                ScoreNoteSpec(67, 11, 4, 66),
                ScoreNoteSpec(64, 13, 3, 70)
            )
        ),
        ScoreTemplate(
            id = "score_uk_garage_chords",
            title = "UK Garage 2-Step Chords",
            genre = "UK Garage",
            scaleLabel = "C Mineure 9",
            recommendedBpm = 132,
            category = ScoreTemplateCategory.CHORDS,
            description = "Stabs orgue m9 sautillants typiques du 2-step londonien.",
            notes = listOf(
                ScoreNoteSpec(48, 0, 2, 108), ScoreNoteSpec(51, 0, 2, 102), ScoreNoteSpec(55, 0, 2, 98), ScoreNoteSpec(62, 0, 2, 94),
                ScoreNoteSpec(48, 3, 1, 92), ScoreNoteSpec(51, 3, 1, 88), ScoreNoteSpec(55, 3, 1, 86),
                ScoreNoteSpec(53, 6, 2, 104), ScoreNoteSpec(56, 6, 2, 98), ScoreNoteSpec(60, 6, 2, 94), ScoreNoteSpec(67, 6, 2, 90),
                ScoreNoteSpec(51, 11, 2, 100), ScoreNoteSpec(55, 11, 2, 94), ScoreNoteSpec(58, 11, 2, 92),
                ScoreNoteSpec(50, 14, 2, 96), ScoreNoteSpec(53, 14, 2, 92), ScoreNoteSpec(58, 14, 2, 88)
            )
        ),
        ScoreTemplate(
            id = "score_dnb_liquid_sub",
            title = "DnB Liquid Sub",
            genre = "DnB",
            scaleLabel = "F Mineure",
            recommendedBpm = 174,
            category = ScoreTemplateCategory.BASS,
            description = "Sub bass roulante ultra-fluide avec glissement sur la quinte.",
            notes = listOf(
                ScoreNoteSpec(41, 0, 5, 118),
                ScoreNoteSpec(43, 6, 2, 104),
                ScoreNoteSpec(44, 8, 4, 114),
                ScoreNoteSpec(48, 12, 2, 110),
                ScoreNoteSpec(46, 14, 2, 102)
            )
        ),
        ScoreTemplate(
            id = "score_french_house_bass",
            title = "French House Octave Bass",
            genre = "French House",
            scaleLabel = "A Mineure",
            recommendedBpm = 124,
            category = ScoreTemplateCategory.BASS,
            description = "Ligne de basse disco-house à l'octave en contretemps pompeux.",
            notes = listOf(
                ScoreNoteSpec(33, 0, 2, 114), ScoreNoteSpec(45, 2, 2, 108),
                ScoreNoteSpec(33, 4, 2, 112), ScoreNoteSpec(45, 6, 2, 106),
                ScoreNoteSpec(36, 8, 2, 114), ScoreNoteSpec(48, 10, 2, 108),
                ScoreNoteSpec(38, 12, 2, 112), ScoreNoteSpec(50, 14, 2, 104)
            )
        ),
        ScoreTemplate(
            id = "score_maqam_oud",
            title = "Oriental Maqam Bayati",
            genre = "Orient / Fusion",
            scaleLabel = "D Maqam",
            recommendedBpm = 104,
            category = ScoreTemplateCategory.MELODY,
            description = "Phrase ornementale façon oud/qanun avec demi-ton caractéristique.",
            notes = listOf(
                ScoreNoteSpec(62, 0, 2, 110), ScoreNoteSpec(63, 2, 1, 96), ScoreNoteSpec(65, 3, 2, 108),
                ScoreNoteSpec(67, 5, 2, 116), ScoreNoteSpec(69, 7, 1, 102), ScoreNoteSpec(67, 8, 2, 110),
                ScoreNoteSpec(65, 10, 2, 104), ScoreNoteSpec(63, 12, 2, 98), ScoreNoteSpec(62, 14, 2, 114)
            )
        ),
        ScoreTemplate(
            id = "score_bach_arp_cm",
            title = "Bach Arpège Do Mineur",
            genre = "Classique / Electro",
            scaleLabel = "C Mineure Harm.",
            recommendedBpm = 120,
            category = ScoreTemplateCategory.ARP,
            description = "Arpège baroque rapide en doubles croches avec sensible Si bécarre.",
            notes = listOf(
                ScoreNoteSpec(48, 0, 1, 104), ScoreNoteSpec(51, 1, 1, 92), ScoreNoteSpec(55, 2, 1, 98), ScoreNoteSpec(60, 3, 1, 108),
                ScoreNoteSpec(55, 4, 1, 94), ScoreNoteSpec(51, 5, 1, 90), ScoreNoteSpec(48, 6, 1, 102), ScoreNoteSpec(55, 7, 1, 96),
                ScoreNoteSpec(47, 8, 1, 106), ScoreNoteSpec(50, 9, 1, 92), ScoreNoteSpec(55, 10, 1, 98), ScoreNoteSpec(59, 11, 1, 110),
                ScoreNoteSpec(55, 12, 1, 94), ScoreNoteSpec(50, 13, 1, 90), ScoreNoteSpec(59, 14, 1, 102), ScoreNoteSpec(60, 15, 1, 112)
            )
        ),
        ScoreTemplate(
            id = "score_neosoul_maj9",
            title = "Neo-Soul Rhodes Maj9",
            genre = "Neo-Soul",
            scaleLabel = "F Majeure 9",
            recommendedBpm = 88,
            category = ScoreTemplateCategory.CHORDS,
            description = "Accords riches Maj9 → m11 glissés pour nappes chaudes et Rhodes.",
            notes = listOf(
                ScoreNoteSpec(53, 0, 6, 92), ScoreNoteSpec(57, 0, 6, 86), ScoreNoteSpec(60, 0, 6, 84), ScoreNoteSpec(64, 0, 6, 82), ScoreNoteSpec(67, 0, 6, 78),
                ScoreNoteSpec(55, 7, 4, 94), ScoreNoteSpec(58, 7, 4, 88), ScoreNoteSpec(62, 7, 4, 86), ScoreNoteSpec(65, 7, 4, 82),
                ScoreNoteSpec(52, 12, 4, 90), ScoreNoteSpec(55, 12, 4, 84), ScoreNoteSpec(59, 12, 4, 82), ScoreNoteSpec(62, 12, 4, 78)
            )
        ),
        ScoreTemplate(
            id = "score_funk_clavinet",
            title = "Riff Funk Clavinet",
            genre = "Funk",
            scaleLabel = "E Dorien",
            recommendedBpm = 110,
            category = ScoreTemplateCategory.MELODY,
            description = "Motif staccato ultra-groovant en doubles croches avec accents funky.",
            notes = listOf(
                ScoreNoteSpec(52, 0, 1, 116), ScoreNoteSpec(55, 2, 1, 98), ScoreNoteSpec(57, 3, 1, 112),
                ScoreNoteSpec(59, 5, 1, 108), ScoreNoteSpec(57, 7, 1, 96), ScoreNoteSpec(55, 8, 2, 114),
                ScoreNoteSpec(52, 11, 1, 102), ScoreNoteSpec(59, 12, 1, 116), ScoreNoteSpec(62, 14, 1, 108), ScoreNoteSpec(59, 15, 1, 94)
            )
        ),
        ScoreTemplate(
            id = "score_dub_onedrop_bass",
            title = "Basse Dub One-Drop",
            genre = "Dub",
            scaleLabel = "C Mineure",
            recommendedBpm = 78,
            category = ScoreTemplateCategory.BASS,
            description = "Sous-basse profonde et rebondissante laissant de l'air aux échos.",
            notes = listOf(
                ScoreNoteSpec(36, 0, 3, 122),
                ScoreNoteSpec(36, 4, 2, 104),
                ScoreNoteSpec(39, 7, 1, 96),
                ScoreNoteSpec(43, 8, 3, 118),
                ScoreNoteSpec(41, 12, 2, 112),
                ScoreNoteSpec(39, 14, 2, 106)
            )
        )
    )
}
