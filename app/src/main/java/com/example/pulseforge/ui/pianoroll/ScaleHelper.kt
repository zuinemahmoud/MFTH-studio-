package com.example.pulseforge.ui.pianoroll

/**
 * Helper pour les gammes musicales et génération d'accords en un geste.
 */
object ScaleHelper {
    val scales = listOf(
        "Chromatique" to listOf(0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11),
        "Majeure" to listOf(0, 2, 4, 5, 7, 9, 11),
        "Mineure Naturelle" to listOf(0, 2, 3, 5, 7, 8, 10),
        "Pentatonique" to listOf(0, 2, 4, 7, 9),
        "Blues" to listOf(0, 3, 5, 6, 7, 10),
        "Hijaz (Orientale)" to listOf(0, 1, 4, 5, 7, 8, 10),
        "Dorien" to listOf(0, 2, 3, 5, 7, 9, 10),
        "Phrygien" to listOf(0, 1, 3, 5, 7, 8, 10),
        "Mineure Harmonique" to listOf(0, 2, 3, 5, 7, 8, 11),
        "Gnawa Penta" to listOf(0, 3, 5, 7, 10)
    )

    fun isNoteInScale(midiNote: Int, rootNote: Int, scaleIntervals: List<Int>): Boolean {
        val rel = (midiNote - rootNote) % 12
        val normalized = if (rel < 0) rel + 12 else rel
        return normalized in scaleIntervals
    }

    fun chordNotes(rootNote: Int, type: ChordType): List<Int> {
        return when (type) {
            ChordType.MAJOR -> listOf(rootNote, rootNote + 4, rootNote + 7)
            ChordType.MINOR -> listOf(rootNote, rootNote + 3, rootNote + 7)
            ChordType.MAJOR_7 -> listOf(rootNote, rootNote + 4, rootNote + 7, rootNote + 11)
            ChordType.MINOR_7 -> listOf(rootNote, rootNote + 3, rootNote + 7, rootNote + 10)
            ChordType.SUS4 -> listOf(rootNote, rootNote + 5, rootNote + 7)
            ChordType.DIM -> listOf(rootNote, rootNote + 3, rootNote + 6)
            ChordType.AUG -> listOf(rootNote, rootNote + 4, rootNote + 8)
            ChordType.DOM7 -> listOf(rootNote, rootNote + 4, rootNote + 7, rootNote + 10)
            ChordType.MIN9 -> listOf(rootNote, rootNote + 3, rootNote + 7, rootNote + 10, rootNote + 14)
        }
    }
}

enum class ChordType(val displayName: String) {
    MAJOR("Majeur (1-3-5)"),
    MINOR("Mineur (1-b3-5)"),
    MAJOR_7("Maj7 (1-3-5-7)"),
    MINOR_7("m7 (1-b3-5-b7)"),
    SUS4("Sus4 (1-4-5)"),
    DIM("Diminué (1-b3-b5)"),
    AUG("Augmenté (1-3-#5)"),
    DOM7("Dom7 (1-3-5-b7)"),
    MIN9("m9 (1-b3-5-b7-9)")
}
