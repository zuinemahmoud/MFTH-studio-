package com.example.pulseforge.mastering

import android.content.Context
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Loads, saves, imports, and evaluates mastering loudness standards from assets/mastering_targets.json
 * (with user overrides stored privately inside filesDir/mastering_targets_custom.json).
 */
class MasteringTargetsRepository(private val context: Context) {

    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val overrideFile: File
        get() = File(context.filesDir, "mastering_targets_custom.json")

    fun loadTargets(): List<MasteringTarget> {
        if (overrideFile.exists()) {
            runCatching {
                val parsed = json.decodeFromString<List<MasteringTarget>>(overrideFile.readText())
                if (parsed.isNotEmpty()) return parsed
            }
        }
        return loadBundledTargets()
    }

    fun loadBundledTargets(): List<MasteringTarget> = runCatching {
        val raw = context.assets.open("mastering_targets.json").bufferedReader().use { it.readText() }
        json.decodeFromString<List<MasteringTarget>>(raw)
    }.getOrElse { MasteringTarget.M1_PRESETS }

    fun saveCustomTargets(targets: List<MasteringTarget>) {
        overrideFile.writeText(json.encodeToString(targets))
    }

    fun importTargetsJson(rawJson: String): Result<List<MasteringTarget>> = runCatching {
        val parsed = json.decodeFromString<List<MasteringTarget>>(rawJson)
        require(parsed.isNotEmpty()) { "La liste des cibles est vide." }
        parsed.forEach {
            require(it.name.isNotBlank()) { "Chaque cible doit avoir un nom." }
            require(it.integratedLufs in -40.0..0.0) { "LUFS invalide pour ${it.name}." }
            require(it.maxTruePeakDbTp in -12.0..0.0) { "True Peak invalide pour ${it.name}." }
        }
        saveCustomTargets(parsed)
        parsed
    }

    fun resetToBundled(): List<MasteringTarget> {
        if (overrideFile.exists()) overrideFile.delete()
        return loadBundledTargets()
    }

    companion object {
        /**
         * Evaluates a measured master against every configured platform / broadcast standard.
         * Returns green/orange/red status and exact gain normalization applied by each platform.
         */
        fun evaluateAllPlatforms(
            analysis: MasteringAnalysis,
            targets: List<MasteringTarget>
        ): List<PlatformCheckRow> {
            val lufs = analysis.loudness.integratedLufs
            val tp = analysis.levels.truePeakDbTp
            val stMax = analysis.loudness.shortTermMaxLufs
            return targets.map { t ->
                val maxTp = t.effectiveMaxTruePeak(lufs)
                // Streaming platforms generally turn loud tracks down; some normalize quiet tracks up up to headroom
                val gainDb = (t.integratedLufs - lufs).coerceIn(-24.0, if (t.isStreamingPlaybackLevel) 6.0 else 24.0)
                val effectivePeak = tp + gainDb
                val stViolation = t.maxShortTermLufs != null && stMax > t.maxShortTermLufs + 0.2
                val peakViolation = tp > maxTp + 0.1
                val lufsDelta = kotlin.math.abs(lufs - t.integratedLufs)

                val (status, reason) = when {
                    peakViolation || stViolation -> {
                        val msg = buildString {
                            if (peakViolation) append("TP ${fmt1(tp)} > ${fmt1(maxTp)} dBTP. ")
                            if (stViolation) append("ST max ${fmt1(stMax)} > ${fmt1(t.maxShortTermLufs!!)} LUFS.")
                        }.trim()
                        PlatformCheckStatus.RED to msg
                    }
                    t.isStreamingPlaybackLevel && gainDb < -1.0 -> {
                        PlatformCheckStatus.ORANGE to "Baissera le niveau de ${fmt1(gainDb)} dB (lecture normalisée)"
                    }
                    !t.isStreamingPlaybackLevel && lufsDelta > t.lufsTolerance -> {
                        PlatformCheckStatus.RED to "Écart ${if (lufs > t.integratedLufs) "+" else ""}${fmt1(lufs - t.integratedLufs)} LU (tol. ±${fmt1(t.lufsTolerance)})"
                    }
                    lufsDelta > t.lufsTolerance * 1.5 -> {
                        PlatformCheckStatus.ORANGE to "Écart ${if (lufs > t.integratedLufs) "+" else ""}${fmt1(lufs - t.integratedLufs)} LU vs repère"
                    }
                    else -> {
                        PlatformCheckStatus.GREEN to if (t.isStreamingPlaybackLevel) {
                            "Niveau de lecture optimal (gain ${if (gainDb >= 0) "+" else ""}${fmt1(gainDb)} dB)"
                        } else {
                            "Conforme à la norme"
                        }
                    }
                }

                PlatformCheckRow(
                    target = t,
                    measuredLufs = lufs,
                    measuredTruePeakDbTp = tp,
                    platformGainDb = gainDb,
                    effectivePeakAfterNormDbTp = effectivePeak,
                    status = status,
                    reason = reason
                )
            }
        }

        private fun fmt1(v: Double): String = String.format(java.util.Locale.FRANCE, "%.1f", v)
    }
}
