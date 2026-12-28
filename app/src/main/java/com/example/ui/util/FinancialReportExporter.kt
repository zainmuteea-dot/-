package com.example.ui.util

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.text.TextPaint
import androidx.core.content.FileProvider
import com.example.data.model.CashierPerformanceMetric
import com.example.data.model.CategorySalesMetric
import com.example.data.model.FinancialPeriodBucket
import com.example.data.model.FinancialReportCalculator
import com.example.data.model.FinancialReportSnapshot
import com.example.data.model.TopProductMetric
import java.io.File
import java.io.FileOutputStream

object FinancialReportExporter {

    private const val COLOR_EMERALD_DARK = 0xFF064E3B.toInt()
    private const val COLOR_EMERALD = 0xFF059669.toInt()
    private const val COLOR_BG = 0xFFECFDF5.toInt()
    private const val COLOR_BORDER = 0xFFD1FAE5.toInt()
    private const val COLOR_MUTED = 0xFF4B635B.toInt()
    private const val COLOR_INK = 0xFF0F2F24.toInt()
    private const val COLOR_ROW_ALT = 0xFFF4FBF8.toInt()

    private fun sanitizeFileToken(raw: String): String =
        raw.replace(Regex("[^A-Za-z0-9_-]"), "_").trim('_').ifBlank { "report" }.take(32)

    fun createPdfUri(
        context: Context,
        report: FinancialReportSnapshot,
        shopName: String,
        periodModeKey: String,
        periodLabel: String,
        buckets: List<FinancialPeriodBucket>,
        cashierPerformance: List<CashierPerformanceMetric> = report.cashierPerformance,
        categories: List<CategorySalesMetric> = report.categoryBreakdown,
        topProducts: List<TopProductMetric> = report.topProducts,
        summaryRevenue: Double = report.allTimeRevenue,
        summaryCost: Double = report.allTimeCost,
        summaryProfit: Double = report.allTimeProfit,
        summarySalesCount: Int = report.allTimeSalesCount,
        summaryUnitsSold: Int = report.allTimeUnitsSold
    ): Result<Uri> = runCatching {
        val dir = File(context.cacheDir, "receipts").apply { mkdirs() }
        val safeToken = sanitizeFileToken(periodModeKey)
        val file = File(dir, "financial_report_${safeToken}_${System.currentTimeMillis()}.pdf")
        val pdfDocument = PdfDocument()

        val pageWidth = 842
        val pageHeight = 595
        val margin = 28f
        val contentWidth = pageWidth - margin * 2f

        val whitePaint = Paint().apply { color = Color.WHITE }
        val headerPaint = Paint().apply { color = COLOR_EMERALD_DARK }
        val sectionBarPaint = Paint().apply { color = COLOR_EMERALD }
        val rowAltPaint = Paint().apply { color = COLOR_ROW_ALT }
        val borderPaint = Paint().apply {
            color = COLOR_BORDER
            style = Paint.Style.STROKE
            strokeWidth = 1f
        }

        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 18f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        val subtitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFD1FAE5.toInt()
            textSize = 11f
            textAlign = Paint.Align.RIGHT
        }
        val labelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_MUTED
            textSize = 9.5f
            textAlign = Paint.Align.CENTER
        }
        val valuePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_INK
            textSize = 12f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val thPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 10f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val cellPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_INK
            textSize = 9.5f
            textAlign = Paint.Align.CENTER
        }

        fun clip(text: String, maxChars: Int): String =
            if (text.length <= maxChars) text else text.take(maxChars - 1) + "…"

        var pageNumber = 1
        var page = pdfDocument.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
        var canvas: Canvas = page.canvas
        var y = margin
        val bottomLimit = pageHeight - margin - 18f

        fun drawFooter() {
            val footerPaint = TextPaint(subtitlePaint).apply { color = COLOR_MUTED }
            canvas.drawText(
                "صفحة $pageNumber • تم التصدير في ${FormatUtils.formatDateTime(System.currentTimeMillis())}",
                margin + contentWidth,
                pageHeight - 12f,
                footerPaint
            )
        }

        fun newPage() {
            drawFooter()
            pdfDocument.finishPage(page)
            pageNumber++
            page = pdfDocument.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
            canvas = page.canvas
            canvas.drawColor(Color.WHITE)
            y = margin
        }

        fun ensureSpace(needed: Float) {
            if (y + needed > bottomLimit) newPage()
        }

        fun drawTable(title: String, headers: Array<String>, weights: FloatArray, rows: List<Array<String>>) {
            if (rows.isEmpty()) return
            ensureSpace(72f)
            val sectionPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = COLOR_EMERALD_DARK
                textSize = 12f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.RIGHT
            }
            canvas.drawText(title, margin + contentWidth, y + 14f, sectionPaint)
            y += 20f

            fun drawHeaderRow() {
                val h = 24f
                canvas.drawRect(margin, y, margin + contentWidth, y + h, sectionBarPaint)
                var rightX = margin + contentWidth
                weights.forEachIndexed { idx, w ->
                    val colW = contentWidth * w
                    canvas.drawText(headers[idx], rightX - colW / 2f, y + 16f, thPaint)
                    rightX -= colW
                }
                y += h
            }

            drawHeaderRow()
            val rowH = 21f
            rows.forEachIndexed { idx, vals ->
                if (y + rowH > bottomLimit) {
                    newPage()
                    drawHeaderRow()
                }
                canvas.drawRect(margin, y, margin + contentWidth, y + rowH, if (idx % 2 == 1) rowAltPaint else whitePaint)
                canvas.drawLine(margin, y + rowH, margin + contentWidth, y + rowH, borderPaint)
                var rightX = margin + contentWidth
                weights.forEachIndexed { colIdx, w ->
                    val colW = contentWidth * w
                    canvas.drawText(vals[colIdx], rightX - colW / 2f, y + 14f, cellPaint)
                    rightX -= colW
                }
                y += rowH
            }
            y += 12f
        }

        try {
            canvas.drawColor(COLOR_BG)
            val headerRect = RectF(margin, y, margin + contentWidth, y + 60f)
            canvas.drawRoundRect(headerRect, 10f, 10f, headerPaint)
            canvas.drawText(
                "التقرير المالي وتفاصيل الأرباح — ${shopName.ifBlank { "متجر المصنعة" }}",
                margin + contentWidth - 16f,
                y + 27f,
                titlePaint
            )
            canvas.drawText(
                "الفترة: $periodLabel  •  تاريخ التقرير: ${FormatUtils.formatDateTime(System.currentTimeMillis())}",
                margin + contentWidth - 16f,
                y + 47f,
                subtitlePaint
            )
            y += 72f

            val marginPct = if (summaryRevenue > 0.0) (summaryProfit / summaryRevenue) * 100.0 else 0.0
            val boxes = listOf(
                Triple("إجمالي المبيعات", FormatUtils.formatCurrency(summaryRevenue), COLOR_INK),
                Triple("تكلفة الجملة", FormatUtils.formatCurrency(summaryCost), COLOR_MUTED),
                Triple("صافي الربح", FormatUtils.formatCurrency(summaryProfit), COLOR_EMERALD_DARK),
                Triple("هامش الربح", FormatUtils.formatPercent(marginPct), COLOR_EMERALD),
                Triple("العمليات / القطع", "$summarySalesCount / $summaryUnitsSold", COLOR_INK)
            )
            val gap = 8f
            val boxW = (contentWidth - gap * (boxes.size - 1)) / boxes.size
            var boxRight = margin + contentWidth
            boxes.forEach { (label, value, color) ->
                val rect = RectF(boxRight - boxW, y, boxRight, y + 48f)
                canvas.drawRoundRect(rect, 8f, 8f, whitePaint)
                canvas.drawRoundRect(rect, 8f, 8f, borderPaint)
                val cx = rect.centerX()
                canvas.drawText(label, cx, y + 18f, labelPaint)
                valuePaint.color = color
                canvas.drawText(clip(value, 22), cx, y + 37f, valuePaint)
                boxRight -= (boxW + gap)
            }
            y += 62f

            drawTable(
                title = "تفصيل الفترات ($periodLabel)",
                headers = arrayOf("الفترة", "المبيعات", "التكلفة", "صافي الربح", "الهامش", "العمليات", "القطع"),
                weights = floatArrayOf(0.24f, 0.16f, 0.15f, 0.16f, 0.11f, 0.09f, 0.09f),
                rows = buckets.map { b ->
                    arrayOf(
                        clip(b.fullLabel, 22),
                        FormatUtils.formatNumber(b.revenue),
                        FormatUtils.formatNumber(b.cost),
                        FormatUtils.formatNumber(b.profit),
                        FormatUtils.formatPercent(b.marginPercent),
                        b.salesCount.toString(),
                        b.unitsSold.toString()
                    )
                }
            )

            drawTable(
                title = "مقارنة أداء الكاشيرية",
                headers = arrayOf("الكاشير", "العمليات", "القطع", "المبيعات", "التكلفة", "الأرباح", "الحصة"),
                weights = floatArrayOf(0.26f, 0.10f, 0.10f, 0.15f, 0.14f, 0.14f, 0.11f),
                rows = cashierPerformance.map { c ->
                    arrayOf(
                        clip(c.displayName, 24),
                        c.salesCount.toString(),
                        c.unitsSold.toString(),
                        FormatUtils.formatNumber(c.revenue),
                        FormatUtils.formatNumber(c.cost),
                        FormatUtils.formatNumber(c.profit),
                        FormatUtils.formatPercent(c.sharePercent)
                    )
                }
            )

            drawTable(
                title = "تحليل الأقسام",
                headers = arrayOf("القسم", "المبيعات", "التكلفة", "الأرباح", "القطع", "الحصة"),
                weights = floatArrayOf(0.28f, 0.18f, 0.16f, 0.16f, 0.10f, 0.12f),
                rows = categories.map { cat ->
                    arrayOf(
                        clip(cat.category.arabicLabel, 22),
                        FormatUtils.formatNumber(cat.revenue),
                        FormatUtils.formatNumber(cat.cost),
                        FormatUtils.formatNumber(cat.profit),
                        cat.unitsSold.toString(),
                        FormatUtils.formatPercent(cat.sharePercent)
                    )
                }
            )

            drawTable(
                title = "الأصناف الأعلى ربحاً ومبيعاً",
                headers = arrayOf("الصنف", "القطع", "المبيعات", "التكلفة", "الأرباح", "الهامش"),
                weights = floatArrayOf(0.32f, 0.10f, 0.16f, 0.15f, 0.15f, 0.12f),
                rows = topProducts.map { p ->
                    arrayOf(
                        clip(p.productName, 28),
                        p.unitsSold.toString(),
                        FormatUtils.formatNumber(p.revenue),
                        FormatUtils.formatNumber(p.cost),
                        FormatUtils.formatNumber(p.profit),
                        FormatUtils.formatPercent(p.marginPercent)
                    )
                }
            )

            drawFooter()
            pdfDocument.finishPage(page)
            FileOutputStream(file).use { out -> pdfDocument.writeTo(out) }
        } finally {
            pdfDocument.close()
        }

        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }

    fun createCsvUri(
        context: Context,
        report: FinancialReportSnapshot,
        shopName: String,
        periodModeKey: String,
        periodLabel: String,
        buckets: List<FinancialPeriodBucket>,
        cashierPerformance: List<CashierPerformanceMetric> = report.cashierPerformance,
        categories: List<CategorySalesMetric> = report.categoryBreakdown,
        topProducts: List<TopProductMetric> = report.topProducts,
        summaryRevenue: Double = report.allTimeRevenue,
        summaryCost: Double = report.allTimeCost,
        summaryProfit: Double = report.allTimeProfit,
        summarySalesCount: Int = report.allTimeSalesCount,
        summaryUnitsSold: Int = report.allTimeUnitsSold
    ): Result<Uri> = runCatching {
        val dir = File(context.cacheDir, "receipts").apply { mkdirs() }
        val safeToken = sanitizeFileToken(periodModeKey)
        val file = File(dir, "financial_report_${safeToken}_${System.currentTimeMillis()}.csv")
        val csv = FinancialReportCalculator.buildCsvContent(
            report = report,
            shopName = shopName,
            periodLabel = periodLabel,
            buckets = buckets,
            cashierPerformance = cashierPerformance,
            categories = categories,
            topProducts = topProducts,
            summaryRevenue = summaryRevenue,
            summaryCost = summaryCost,
            summaryProfit = summaryProfit,
            summarySalesCount = summarySalesCount,
            summaryUnitsSold = summaryUnitsSold
        )
        FileOutputStream(file).use { out -> out.write(csv.toByteArray(Charsets.UTF_8)) }
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }

    fun shareFile(context: Context, uri: Uri, mimeType: String, title: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, title))
    }
}
