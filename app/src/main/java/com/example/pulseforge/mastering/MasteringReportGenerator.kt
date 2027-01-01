package com.example.pulseforge.mastering

import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Serializable
data class MasteringReportPlatformEntry(
    val name: String,
    val status: String,
    val platformGainDb: Double,
    val targetLufs: Double,
    val maxTruePeakDbTp: Double,
    val reason: String
)

@Serializable
data class MasteringJsonReport(
    val generatedAtIso: String,
    val sourceName: String,
    val targetName: String,
    val targetLufs: Double,
    val targetMaxTruePeakDbTp: Double,
    val before: CompactMasteringSummary,
    val after: CompactMasteringSummary?,
    val maxLimiterGrDb: Double,
    val guardrails: List<MasteringGuardrailAlert>,
    val platforms: List<MasteringReportPlatformEntry>,
    val chain: MasteringChain,
    val cleanup: CleanupSettings,
    val enrichment: EnrichmentSettings
)

/**
 * Generates structured JSON and native Android A4 PDF mastering reports (M4).
 * Zero third-party dependencies — uses kotlinx.serialization and android.graphics.pdf.PdfDocument.
 */
object MasteringReportGenerator {

    private val prettyJson = Json { prettyPrint = true; encodeDefaults = true }

    fun buildJsonReport(
        before: MasteringAnalysis,
        after: MasteringAnalysis?,
        target: MasteringTarget,
        chain: MasteringChain,
        cleanup: CleanupSettings,
        enrichment: EnrichmentSettings,
        platforms: List<PlatformCheckRow>,
        maxLimiterGrDb: Double,
        guardrails: List<MasteringGuardrailAlert>
    ): String {
        val iso = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).format(Date())
        val report = MasteringJsonReport(
            generatedAtIso = iso,
            sourceName = before.sourceName,
            targetName = target.name,
            targetLufs = target.integratedLufs,
            targetMaxTruePeakDbTp = target.maxTruePeakDbTp,
            before = before.toCompactSummary(),
            after = after?.toCompactSummary(),
            maxLimiterGrDb = maxLimiterGrDb,
            guardrails = guardrails,
            platforms = platforms.map {
                MasteringReportPlatformEntry(
                    name = it.target.name,
                    status = it.status.label,
                    platformGainDb = it.platformGainDb,
                    targetLufs = it.target.integratedLufs,
                    maxTruePeakDbTp = it.target.maxTruePeakDbTp,
                    reason = it.reason
                )
            },
            chain = chain,
            cleanup = cleanup.copy(deltaListenModule = null),
            enrichment = enrichment
        )
        return prettyJson.encodeToString(report)
    }

    fun buildPdfReportBytes(
        before: MasteringAnalysis,
        after: MasteringAnalysis?,
        target: MasteringTarget,
        chain: MasteringChain,
        platforms: List<PlatformCheckRow>,
        maxLimiterGrDb: Double,
        guardrails: List<MasteringGuardrailAlert>
    ): ByteArray {
        val doc = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create() // A4 72 dpi
        val page = doc.startPage(pageInfo)
        val c = page.canvas

        val titlePaint = Paint().apply {
            color = Color.rgb(0, 120, 150)
            textSize = 18f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }
        val headingPaint = Paint().apply {
            color = Color.rgb(30, 40, 55)
            textSize = 12f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }
        val bodyPaint = Paint().apply {
            color = Color.rgb(55, 65, 80)
            textSize = 9.5f
            isAntiAlias = true
        }
        val monoPaint = Paint().apply {
            color = Color.rgb(20, 30, 45)
            textSize = 9f
            typeface = Typeface.MONOSPACE
            isAntiAlias = true
        }
        val linePaint = Paint().apply {
            color = Color.rgb(200, 210, 220)
            strokeWidth = 1f
        }

        var y = 44f
        c.drawText("Drums Forge — Rapport de Mastering", 36f, y, titlePaint)
        y += 18f
        val dateStr = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.FRANCE).format(Date())
        c.drawText("Source : ${before.sourceName}  |  Cible : ${target.name} (${fmt1(target.integratedLufs)} LUFS / ${fmt1(target.maxTruePeakDbTp)} dBTP)  |  $dateStr", 36f, y, bodyPaint)
        y += 12f
        c.drawLine(36f, y, 559f, y, linePaint)
        y += 20f

        // Before / After metrics table
        c.drawText("Mesures ITU-R BS.1770-5 (Avant / Après)", 36f, y, headingPaint)
        y += 16f
        val rows = listOf(
            Triple("Loudness intégré", "${fmt1(before.loudness.integratedLufs)} LUFS", after?.let { "${fmt1(it.loudness.integratedLufs)} LUFS" } ?: "—"),
            Triple("True Peak (4x)", "${fmt2(before.levels.truePeakDbTp)} dBTP", after?.let { "${fmt2(it.levels.truePeakDbTp)} dBTP" } ?: "—"),
            Triple("LRA (Tech 3342)", "${fmt1(before.loudness.lraLu)} LU", after?.let { "${fmt1(it.loudness.lraLu)} LU" } ?: "—"),
            Triple("PLR", "${fmt1(before.levels.plrDb)} dB", after?.let { "${fmt1(it.levels.plrDb)} dB" } ?: "—"),
            Triple("RMS", "${fmt1(before.levels.rmsDb)} dB", after?.let { "${fmt1(it.levels.rmsDb)} dB" } ?: "—"),
            Triple("Corrélation stéréo", fmt2(before.stereo.correlation), after?.let { fmt2(it.stereo.correlation) } ?: "—"),
            Triple("Perte mono", "${fmt1(before.stereo.monoLossDb)} dB", after?.let { "${fmt1(it.stereo.monoLossDb)} dB" } ?: "—"),
            Triple("Réduction limiteur max", "—", "${fmt1(maxLimiterGrDb)} dB")
        )
        c.drawText(String.format(Locale.FRANCE, "%-26s %-16s %-16s", "Paramètre", "Avant", "Après"), 36f, y, headingPaint)
        y += 13f
        for ((k, b, a) in rows) {
            c.drawText(String.format(Locale.FRANCE, "%-26s %-16s %-16s", k, b, a), 36f, y, monoPaint)
            y += 13f
        }

        y += 10f
        c.drawLine(36f, y, 559f, y, linePaint)
        y += 18f

        // Settings summary
        c.drawText("Chaîne active", 36f, y, headingPaint)
        y += 14f
        c.drawText(
            "Style : ${chain.styleId}  |  Intensité : ${chain.intensity}/10  |  Gain entrée : ${fmt1(chain.inputGainDb)} dB  |  Plafond limiteur : ${fmt1(chain.limiter.ceilingDbTp)} dBTP",
            36f, y, bodyPaint
        )
        y += 13f
        c.drawText(
            "Largeur stéréo : ${(chain.stereoWidth * 100).toInt()} %  |  Sub mono < ${chain.monoSubHz.toInt()} Hz  |  Comp. bus : ${if (chain.compressor.enabled) "ON (${fmt1(chain.compressor.ratio)}:1)" else "OFF"}  |  Multibande : ${if (chain.multiband.enabled) "ON" else "OFF"}",
            36f, y, bodyPaint
        )
        y += 18f

        // Guardrails
        c.drawText("Garde-fous & alertes", 36f, y, headingPaint)
        y += 14f
        if (guardrails.isEmpty()) {
            c.drawText("Aucune alerte (PLR et réduction limiteur dans les limites sûres).", 36f, y, bodyPaint)
            y += 13f
        } else {
            for (g in guardrails.take(5)) {
                c.drawText("• [${g.title}] ${g.message}", 36f, y, bodyPaint)
                y += 13f
            }
        }

        y += 10f
        c.drawLine(36f, y, 559f, y, linePaint)
        y += 18f

        // Platform compliance table
        c.drawText("Conformité plateformes (${platforms.size})", 36f, y, headingPaint)
        y += 14f
        for (p in platforms.take(22)) {
            if (y > 800f) break
            val line = String.format(
                Locale.FRANCE,
                "%-24s  %-8s  Gain: %+5.1f dB  Cible: %5.1f LUFS / %4.1f dBTP",
                p.target.name.take(24),
                p.status.label,
                p.platformGainDb,
                p.target.integratedLufs,
                p.target.maxTruePeakDbTp
            )
            c.drawText(line, 36f, y, monoPaint)
            y += 12.5f
        }

        doc.finishPage(page)
        val out = ByteArrayOutputStream()
        doc.writeTo(out)
        doc.close()
        return out.toByteArray()
    }

    private fun fmt1(v: Double): String = String.format(Locale.FRANCE, "%.1f", v)
    private fun fmt2(v: Double): String = String.format(Locale.FRANCE, "%.2f", v)
}
