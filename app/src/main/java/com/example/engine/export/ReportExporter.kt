package com.example.engine.export

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import com.example.data.database.PayoutEvidenceEntity
import com.example.data.database.PlatformEntity
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object ReportExporter {

    private val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
    private val dateFmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)

    private fun exportDir(context: Context): File {
        return File(context.cacheDir, "exports").apply { mkdirs() }
    }

    fun exportCsv(
        context: Context,
        platforms: List<PlatformEntity>,
        evidence: List<PayoutEvidenceEntity>
    ): File {
        val file = File(exportDir(context), "cashquest_radar_report.csv")
        val sb = StringBuilder()
        sb.appendLine("PlatformID,BrandName,Domain,EligibilityClass,VerificationStatus,OverallScore,PayoutReliabilityScore,EvidenceConfidence,MinCashoutUSD,TermsURL,EvidenceCount,LastUpdated")
        val evByPlatform = evidence.groupBy { it.platformId }
        for (p in platforms) {
            sb.append(csvCell(p.id)).append(',')
            sb.append(csvCell(p.brandName)).append(',')
            sb.append(csvCell(p.canonicalDomain)).append(',')
            sb.append(csvCell(p.eligibilityClass)).append(',')
            sb.append(csvCell(p.verificationStatus)).append(',')
            sb.append("%.1f".format(Locale.US, p.overallScore)).append(',')
            sb.append("%.1f".format(Locale.US, p.payoutReliabilityScore)).append(',')
            sb.append("%.1f".format(Locale.US, p.evidenceConfidence)).append(',')
            sb.append(p.minCashoutUsd?.let { "%.2f".format(Locale.US, it) } ?: "").append(',')
            sb.append(csvCell(p.termsUrl ?: "")).append(',')
            sb.append(evByPlatform[p.id]?.size ?: 0).append(',')
            sb.appendLine(csvCell(dateFmt.format(Date(p.lastUpdatedAt))))
        }
        file.writeText(sb.toString(), Charsets.UTF_8)
        return file
    }

    fun exportJson(
        context: Context,
        platforms: List<PlatformEntity>,
        evidence: List<PayoutEvidenceEntity>
    ): File {
        val file = File(exportDir(context), "cashquest_radar_report.json")
        val payload = mapOf(
            "exportedAt" to dateFmt.format(Date()),
            "disclaimer" to "Research intelligence only. Payout reliability is distinct from winning probability.",
            "platforms" to platforms.map { p ->
                mapOf(
                    "id" to p.id,
                    "brandName" to p.brandName,
                    "officialWebsite" to p.officialWebsite,
                    "eligibilityClass" to p.eligibilityClass,
                    "eligibilityReason" to p.eligibilityReason,
                    "verificationStatus" to p.verificationStatus,
                    "overallScore" to p.overallScore,
                    "payoutReliabilityScore" to p.payoutReliabilityScore,
                    "evidenceConfidence" to p.evidenceConfidence,
                    "minCashoutUsd" to p.minCashoutUsd,
                    "termsUrl" to p.termsUrl
                )
            },
            "evidence" to evidence.map { e ->
                mapOf(
                    "id" to e.id,
                    "platformId" to e.platformId,
                    "title" to e.title,
                    "summary" to e.summary,
                    "classification" to e.evidenceClassification,
                    "category" to e.evidenceCategory,
                    "sourceUrl" to e.sourceUrl,
                    "isSyndicatedDuplicate" to e.isSyndicatedDuplicate
                )
            }
        )
        val type = Types.newParameterizedType(Map::class.java, String::class.java, Any::class.java)
        val adapter = moshi.adapter<Map<String, Any>>(type).indent("  ")
        file.writeText(adapter.toJson(payload), Charsets.UTF_8)
        return file
    }

    fun exportPdf(
        context: Context,
        platforms: List<PlatformEntity>,
        evidence: List<PayoutEvidenceEntity>
    ): File {
        val file = File(exportDir(context), "cashquest_radar_report.pdf")
        val pdf = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        val margin = 40f

        val titlePaint = Paint().apply {
            color = Color.parseColor("#0B1110")
            textSize = 18f
            isFakeBoldText = true
            isAntiAlias = true
        }
        val headerPaint = Paint().apply {
            color = Color.parseColor("#047857")
            textSize = 11f
            isFakeBoldText = true
            isAntiAlias = true
        }
        val bodyPaint = Paint().apply {
            color = Color.parseColor("#1F2937")
            textSize = 9.5f
            isAntiAlias = true
        }
        val mutedPaint = Paint().apply {
            color = Color.parseColor("#6B7280")
            textSize = 8.5f
            isAntiAlias = true
        }

        var pageNum = 1
        var pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create()
        var page = pdf.startPage(pageInfo)
        var canvas: Canvas = page.canvas
        var y = 48f

        canvas.drawText("CashQuest Radar — Intelligence Report", margin, y, titlePaint)
        y += 18f
        canvas.drawText("Generated: ${dateFmt.format(Date())} • Platforms: ${platforms.size} • Evidence Records: ${evidence.size}", margin, y, mutedPaint)
        y += 14f
        canvas.drawText("Note: Platform payment credibility is distinct from individual gameplay winning probability.", margin, y, mutedPaint)
        y += 24f

        if (platforms.isEmpty()) {
            canvas.drawText("No platforms currently stored in local database.", margin, y, bodyPaint)
        } else {
            platforms.forEach { p ->
                if (y > pageHeight - 90f) {
                    pdf.finishPage(page)
                    pageNum++
                    pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create()
                    page = pdf.startPage(pageInfo)
                    canvas = page.canvas
                    y = 48f
                }
                canvas.drawText("${p.brandName}  [${p.eligibilityClass}]  (${p.canonicalDomain})", margin, y, headerPaint)
                y += 13f
                val cashout = p.minCashoutUsd?.let { "$${"%.2f".format(Locale.US, it)}" } ?: "Unknown"
                canvas.drawText(
                    "Overall: ${"%.1f".format(Locale.US, p.overallScore)}  |  Payout Reliability: ${"%.1f".format(Locale.US, p.payoutReliabilityScore)}  |  Confidence: ${"%.0f".format(Locale.US, p.evidenceConfidence)}%  |  Min Cashout: $cashout",
                    margin, y, bodyPaint
                )
                y += 12f
                canvas.drawText("Reason: ${p.eligibilityReason.take(92)}", margin, y, mutedPaint)
                y += 20f
            }
        }

        pdf.finishPage(page)
        FileOutputStream(file).use { out -> pdf.writeTo(out) }
        pdf.close()
        return file
    }

    fun shareFile(context: Context, file: File, mimeType: String) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(intent, "Share Research Report").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        })
    }

    private fun csvCell(value: String): String {
        val escaped = value.replace("\"", "\"\"")
        return "\"$escaped\""
    }
}
