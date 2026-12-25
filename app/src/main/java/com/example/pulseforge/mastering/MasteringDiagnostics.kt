package com.example.pulseforge.mastering

import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Generates ranked diagnostic issues comparing measured metrics against the selected [MasteringTarget].
 * Every issue provides exact numeric figures, severity, recommended module, and mix vs master flag.
 */
object MasteringDiagnostics {

    fun evaluate(
        loudness: LoudnessMetrics,
        levels: LevelMetrics,
        spectrum: SpectrumMetrics,
        stereo: StereoMetrics,
        defects: DefectMetrics,
        target: MasteringTarget
    ): List<DiagnosticIssue> {
        val issues = mutableListOf<DiagnosticIssue>()

        // 1. True Peak ceiling
        val tpMargin = levels.truePeakDbTp - target.maxTruePeakDbTp
        issues += when {
            levels.clippedSamples > 0L || levels.truePeakDbTp > 0.0 -> DiagnosticIssue(
                id = "true_peak_clip",
                title = "Écrêtage True Peak détecté",
                explanation = "Le niveau crête inter-échantillons dépasse 0 dBTP (${levels.clippedSamples} échantillon(s) écrêté(s)). Risque de distorsion numérique après encodage AAC/streaming.",
                numericValue = "${fmt1(levels.truePeakDbTp)} dBTP",
                targetValue = "≤ ${fmt1(target.maxTruePeakDbTp)} dBTP",
                severity = DiagnosticSeverity.CRITICAL,
                category = "Niveaux",
                recommendedModule = "Limiteur True Peak"
            )
            tpMargin > 0.1 -> DiagnosticIssue(
                id = "true_peak_over",
                title = "True Peak au-dessus de la cible",
                explanation = "Le true peak dépasse le plafond recommandé de ${fmt1(tpMargin)} dB pour ${target.name}.",
                numericValue = "${fmt1(levels.truePeakDbTp)} dBTP",
                targetValue = "≤ ${fmt1(target.maxTruePeakDbTp)} dBTP",
                severity = DiagnosticSeverity.WARNING,
                category = "Niveaux",
                recommendedModule = "Limiteur True Peak"
            )
            else -> DiagnosticIssue(
                id = "true_peak_ok",
                title = "Marge True Peak conforme",
                explanation = "Le plafond crête respecte la cible ${target.name}.",
                numericValue = "${fmt1(levels.truePeakDbTp)} dBTP",
                targetValue = "≤ ${fmt1(target.maxTruePeakDbTp)} dBTP",
                severity = DiagnosticSeverity.OK,
                category = "Niveaux",
                recommendedModule = "Limiteur True Peak"
            )
        }

        // 2. Integrated Loudness vs target (-14 LUFS default)
        val lufsDiff = loudness.integratedLufs - target.integratedLufs
        if (loudness.integratedLufs > -65.0) {
            issues += when {
                lufsDiff > 2.5 -> DiagnosticIssue(
                    id = "loudness_too_hot",
                    title = "Loudness trop élevé (normalisation probable)",
                    explanation = "Le morceau est ${fmt1(lufsDiff)} LU plus fort que ${target.name}. La plateforme réduira son volume d'environ -${fmt1(lufsDiff)} dB.",
                    numericValue = "${fmt1(loudness.integratedLufs)} LUFS",
                    targetValue = "${fmt1(target.integratedLufs)} LUFS",
                    severity = DiagnosticSeverity.WARNING,
                    category = "Loudness",
                    recommendedModule = "Gain d'entrée / Limiteur"
                )
                lufsDiff < -3.0 -> DiagnosticIssue(
                    id = "loudness_too_quiet",
                    title = "Loudness inférieur à la cible",
                    explanation = "Le morceau est ${fmt1(abs(lufsDiff))} LU en dessous de la cible ${target.name}. Un rattrapage contrôlé améliorera la présence.",
                    numericValue = "${fmt1(loudness.integratedLufs)} LUFS",
                    targetValue = "${fmt1(target.integratedLufs)} LUFS",
                    severity = DiagnosticSeverity.WARNING,
                    category = "Loudness",
                    recommendedModule = "Compresseur de bus + Limiteur"
                )
                else -> DiagnosticIssue(
                    id = "loudness_ok",
                    title = "Loudness intégré dans la zone cible",
                    explanation = "Écart de ${if (lufsDiff >= 0) "+" else ""}${fmt1(lufsDiff)} LU par rapport à ${target.name}.",
                    numericValue = "${fmt1(loudness.integratedLufs)} LUFS",
                    targetValue = "${fmt1(target.integratedLufs)} LUFS",
                    severity = DiagnosticSeverity.OK,
                    category = "Loudness",
                    recommendedModule = "Limiteur True Peak"
                )
            }
        }

        // 3. PLR / Over-compression guard
        if (loudness.integratedLufs > -65.0 && levels.plrDb < 8.0) {
            issues += DiagnosticIssue(
                id = "plr_low",
                title = "Dynamique compressée (PLR faible)",
                explanation = "Le rapport crête/loudness (PLR) est inférieur à 8 dB. Le morceau risque de sonner écrasé ou fatigant.",
                numericValue = "${fmt1(levels.plrDb)} dB",
                targetValue = "≥ 8,0 dB",
                severity = DiagnosticSeverity.WARNING,
                category = "Dynamique",
                recommendedModule = "Compresseur / Retour au mix",
                isMixIssue = true
            )
        }

        // 4. DC Offset
        val maxDc = maxOf(abs(levels.dcOffsetLeft), abs(levels.dcOffsetRight))
        if (maxDc > 0.005) {
            issues += DiagnosticIssue(
                id = "dc_offset",
                title = "Offset DC détecté",
                explanation = "Un décalage continu asymétrique réduit la marge disponible et peut provoquer des clics lors des coupes.",
                numericValue = "${(maxDc * 100.0).roundToInt() / 100.0}",
                targetValue = "< 0,005",
                severity = DiagnosticSeverity.WARNING,
                category = "Défauts",
                recommendedModule = "Suppression Offset DC (M3)"
            )
        }

        // 5. Stereo correlation & mono loss
        if (stereo.correlation < 0.0) {
            issues += DiagnosticIssue(
                id = "phase_issue",
                title = "Risque d'opposition de phase",
                explanation = "La corrélation stéréo est négative : perte d'énergie et timbre creux garantis lors de l'écoute en mono (téléphone, club).",
                numericValue = fmt2(stereo.correlation),
                targetValue = "> +0,20",
                severity = DiagnosticSeverity.CRITICAL,
                category = "Stéréo",
                recommendedModule = "Largeur stéréo / Retour au mix",
                isMixIssue = true
            )
        } else if (stereo.monoLossDb < -4.0) {
            issues += DiagnosticIssue(
                id = "mono_loss",
                title = "Perte importante en mono",
                explanation = "La sommation mono perd ${fmt1(abs(stereo.monoLossDb))} dB d'énergie perçue.",
                numericValue = "${fmt1(stereo.monoLossDb)} dB",
                targetValue = "> -3,0 dB",
                severity = DiagnosticSeverity.WARNING,
                category = "Stéréo",
                recommendedModule = "Graves en mono / Mid-Side",
                isMixIssue = true
            )
        }

        // 6. Sub stereo width
        if (stereo.widthSub > 0.35) {
            issues += DiagnosticIssue(
                id = "sub_stereo_wide",
                title = "Graves / Sub trop larges",
                explanation = "Les fréquences sous 80 Hz devraient rester centrées pour garantir l'impact en club et sur vinyle.",
                numericValue = "${(stereo.widthSub * 100).roundToInt()} %",
                targetValue = "< 25 %",
                severity = DiagnosticSeverity.INFO,
                category = "Stéréo",
                recommendedModule = "Graves en mono (M2/M3)"
            )
        }

        // 7. Mud (200-500 Hz) & Harshness (2-5 kHz) relative to mid
        if (spectrum.midDb > -65.0) {
            val mudRel = spectrum.mudDb - spectrum.midDb
            if (mudRel > 4.5) {
                issues += DiagnosticIssue(
                    id = "mud_excess",
                    title = "Zone boueuse chargée (200–500 Hz)",
                    explanation = "L'énergie bas-médium dépasse le médium de ${fmt1(mudRel)} dB, ce qui peut masquer la clarté.",
                    numericValue = "+${fmt1(mudRel)} dB",
                    targetValue = "≤ +3,5 dB",
                    severity = DiagnosticSeverity.INFO,
                    category = "Spectre",
                    recommendedModule = "EQ paramétrique / Retour au mix",
                    isMixIssue = true
                )
            }
            val harshRel = spectrum.harshnessDb - spectrum.midDb
            if (harshRel > 4.0) {
                issues += DiagnosticIssue(
                    id = "harshness_excess",
                    title = "Dureté potentielle (2–5 kHz)",
                    explanation = "Présence élevée dans la zone sensible de l'oreille (+${fmt1(harshRel)} dB vs médium).",
                    numericValue = "+${fmt1(harshRel)} dB",
                    targetValue = "≤ +3,0 dB",
                    severity = DiagnosticSeverity.INFO,
                    category = "Spectre",
                    recommendedModule = "EQ dynamique / Suppresseur de résonances"
                )
            }
        }

        // 8. Hum 50 / 60 Hz
        if (defects.hum50HzProminenceDb >= 10.0) {
            issues += DiagnosticIssue(
                id = "hum_50",
                title = "Ronflement secteur 50 Hz détecté",
                explanation = "Pic net autour de 50 Hz et ses harmoniques (+${fmt1(defects.hum50HzProminenceDb)} dB au-dessus du voisinage).",
                numericValue = "+${fmt1(defects.hum50HzProminenceDb)} dB",
                targetValue = "< +6,0 dB",
                severity = DiagnosticSeverity.WARNING,
                category = "Défauts",
                recommendedModule = "De-hum 50 Hz (M3)"
            )
        }
        if (defects.hum60HzProminenceDb >= 10.0) {
            issues += DiagnosticIssue(
                id = "hum_60",
                title = "Ronflement secteur 60 Hz détecté",
                explanation = "Pic net autour de 60 Hz et ses harmoniques (+${fmt1(defects.hum60HzProminenceDb)} dB au-dessus du voisinage).",
                numericValue = "+${fmt1(defects.hum60HzProminenceDb)} dB",
                targetValue = "< +6,0 dB",
                severity = DiagnosticSeverity.WARNING,
                category = "Défauts",
                recommendedModule = "De-hum 60 Hz (M3)"
            )
        }

        // 9. Clicks
        if (defects.clickCount > 3L) {
            issues += DiagnosticIssue(
                id = "clicks_detected",
                title = "Clics ou craquements détectés",
                explanation = "Le détecteur transitoire a repéré ${defects.clickCount} impulsion(s) anormale(s).",
                numericValue = "${defects.clickCount} clic(s)",
                targetValue = "0–2",
                severity = DiagnosticSeverity.WARNING,
                category = "Défauts",
                recommendedModule = "De-click / De-crackle (M3)"
            )
        }

        return issues.sortedBy { it.severity.rank }
    }

    private fun fmt1(v: Double): String = String.format(java.util.Locale.FRANCE, "%.1f", v)
    private fun fmt2(v: Double): String = String.format(java.util.Locale.FRANCE, "%.2f", v)
}
