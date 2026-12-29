package com.example.pulseforge.audio

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
enum class MidiTarget(val id: String, val label: String, val isTrigger: Boolean = false) {
    MASTER_VOLUME("master_volume", "Volume Master", false),
    SWING("swing", "Swing Global", false),
    XY_X("xy_x", "Filtre XY · Fréquence (X)", false),
    XY_Y("xy_y", "Filtre XY · Résonance (Y)", false),
    STUTTER_TOGGLE("stutter_toggle", "Stutter Live (Toggle)", true),
    TAPE_STOP_TOGGLE("tape_stop_toggle", "Tape-Stop (Toggle)", true),
    PLAY_PAUSE("play_pause", "Lecture / Pause", true);

    companion object {
        fun fromId(id: String?): MidiTarget? = entries.firstOrNull { it.id == id }
    }
}

@Serializable
data class MidiCcMapping(
    val cc: Int,
    val target: MidiTarget
)

/**
 * Pure JVM codec & manipulation helpers for persistent custom MIDI CC mappings.
 */
object MidiMappingCodec {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    val defaultMappings: List<MidiCcMapping> = listOf(
        MidiCcMapping(cc = 7, target = MidiTarget.MASTER_VOLUME),
        MidiCcMapping(cc = 1, target = MidiTarget.XY_X),
        MidiCcMapping(cc = 74, target = MidiTarget.XY_X),
        MidiCcMapping(cc = 2, target = MidiTarget.XY_Y)
    )

    fun assign(
        existing: List<MidiCcMapping>,
        cc: Int,
        target: MidiTarget
    ): List<MidiCcMapping> {
        val cleanCc = cc.coerceIn(0, 127)
        val withoutConflicts = existing.filterNot { it.cc == cleanCc || it.target == target }
        return (withoutConflicts + MidiCcMapping(cc = cleanCc, target = target)).sortedBy { it.cc }
    }

    fun removeCc(existing: List<MidiCcMapping>, cc: Int): List<MidiCcMapping> =
        existing.filterNot { it.cc == cc }

    fun targetForCc(mappings: List<MidiCcMapping>, cc: Int): MidiTarget? =
        mappings.firstOrNull { it.cc == cc }?.target

    fun ccForTarget(mappings: List<MidiCcMapping>, target: MidiTarget): Int? =
        mappings.firstOrNull { it.target == target }?.cc

    fun encode(mappings: List<MidiCcMapping>): String =
        json.encodeToString(mappings)

    fun decode(raw: String?): List<MidiCcMapping> {
        if (raw.isNullOrBlank()) return defaultMappings
        return runCatching {
            val decoded = json.decodeFromString<List<MidiCcMapping>>(raw)
            if (decoded.isEmpty()) defaultMappings
            else decoded
                .filter { it.cc in 0..127 }
                .distinctBy { it.cc }
                .sortedBy { it.cc }
        }.getOrDefault(defaultMappings)
    }
}

class MidiMappingStore(context: Context) {
    private val prefs = context.getSharedPreferences("pulseforge_midi", Context.MODE_PRIVATE)

    fun load(): List<MidiCcMapping> =
        MidiMappingCodec.decode(prefs.getString(KEY_MAPPINGS, null))

    fun save(mappings: List<MidiCcMapping>) {
        prefs.edit().putString(KEY_MAPPINGS, MidiMappingCodec.encode(mappings)).apply()
    }

    fun reset(): List<MidiCcMapping> {
        val defaults = MidiMappingCodec.defaultMappings
        save(defaults)
        return defaults
    }

    companion object {
        private const val KEY_MAPPINGS = "cc_mappings_json"
    }
}
