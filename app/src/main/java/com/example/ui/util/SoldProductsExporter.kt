package com.example.ui.util

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.text.TextPaint
import androidx.core.content.FileProvider
import com.example.data.model.FinancialReportCalculator.escapeCsvCell
import com.example.data.model.RemainingProductsReport
import com.example.data.model.SoldProductsReport
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

object SoldProductsExporter {

    private const val COLOR_NAVY = 0xFF0B2A5B.toInt()
    private const val COLOR_BLUE = 0xFF1565D8.toInt()
    private const val COLOR_BG = 0xFFEEF5FF.toInt()
    private const val COLOR_BORDER = 0xFFD0E1FA.toInt()
    private const val COLOR_MUTED = 0xFF5A6F90.toInt()
    private const val COLOR_ORANGE = 0xFFD97706.toInt()
    private const val COLOR_ROW_ALT = 0xFFF7FAFF.toInt()

    private fun sanitizeFileToken(raw: String): String =
        raw.replace(Regex("[^A-Za-z0-9_-]"), "_").trim('_').ifBlank { "products" }.take(32)

    fun buildSoldCsvContent(
        report: SoldProductsReport,
        shopName: String,
        periodLabel: String
    ): String = buildString {
        append('\uFEFF')
        appendLine("المتجر,${escapeCsvCell(shopName.ifBlank { "متجر المصنعة" })}")
        appendLine("التقرير,${escapeCsvCell("الأصناف المباعة")}")
        appendLine("الفترة,${escapeCsvCell(periodLabel)}")
        appendLine("إجمالي الكمية المباعة,${report.totalQuantitySold}")
        appendLine("إجمالي المبيعات,${String.format(Locale.US, "%.2f", report.totalSalesAmount)}")
        appendLine("إجمالي الربح,${String.format(Locale.US, "%.2f", report.totalProfit)}")
        appendLine()
        appendLine("الصنف,القسم,الباركود,الكمية المباعة,المتبقي,سعر البيع,سعر الجملة,إجمالي المبيعات,إجمالي الربح")
        report.items.forEach { item ->
            appendLine(
                listOf(
                    escapeCsvCell(item.productName),
                    escapeCsvCell(item.categoryLabel),
                    escapeCsvCell(item.barcode),
                    item.quantitySold.toString(),
                    item.remainingStock.toString(),
                    String.format(Locale.US, "%.2f", item.retailPrice),
                    String.format(Locale.US, "%.2f", item.wholesalePrice),
                    String.format(Locale.US, "%.2f", item.totalSalesAmount),
                    String.format(Locale.US, "%.2f", item.totalProfit)
                ).joinToString(",")
            )
        }
    }

    fun buildRemainingCsvContent(
        report: RemainingProductsReport,
        shopName: String
    ): String = buildString {
        append('\uFEFF')
        appendLine("المتجر,${escapeCsvCell(shopName.ifBlank { "متجر المصنعة" })}")
        appendLine("التقرير,${escapeCsvCell("الأصناف المتبقية في المخزون")}")
        appendLine("عدد الأصناف المتوفرة,${report.inStockProductCount}")
        appendLine("إجمالي الكميات المتبقية,${report.totalRemainingQuantity}")
        appendLine("قيمة المخزون بالجملة,${String.format(Locale.US, "%.2f", report.totalRemainingWholesaleValue)}")
        appendLine()
        appendLine("الصنف,القسم,الباركود,المتبقي,سعر البيع,سعر الجملة,ربح الوحدة,القيمة بالجملة")
        report.items.forEach { item ->
            appendLine(
                listOf(
                    escapeCsvCell(item.productName),
                    escapeCsvCell(item.categoryLabel),
                    escapeCsvCell(item.barcode),
                    item.stockQuantity.toString(),
                    String.format(Locale.US, "%.2f", item.retailPrice),
                    String.format(Locale.US, "%.2f", item.wholesalePrice),
                    String.format(Locale.US, "%.2f", item.unitProfit),
                    String.format(Locale.US, "%.2f", item.remainingWholesaleValue)
                ).joinToString(",")
            )
        }
    }

    fun buildSoldShareText(
        report: SoldProductsReport,
        shopName: String,
        periodLabel: String
    ): String = buildString {
        appendLine("تقرير الأصناف المباعة — ${shopName.ifBlank { "متجر المصنعة" }}")
        appendLine("الفترة: $periodLabel")
        appendLine("إجمالي القطع: ${report.totalQuantitySold} | المبيعات: ${FormatUtils.formatCurrency(report.totalSalesAmount)} | الربح: ${FormatUtils.formatCurrency(report.totalProfit)}")
        appendLine("━━━━━━━━━━━━━━━━━━━━")
        if (report.items.isEmpty()) {
            appendLine("لا توجد مبيعات في هذه الفترة.")
        } else {
            report.items.take(30).forEachIndexed { idx, item ->
                appendLine("${idx + 1}. ${item.productName} — انباع ${item.quantitySold} (باقي ${item.remainingStock}) • ${FormatUtils.formatCurrency(item.totalSalesAmount)}")
            }
            if (report.items.size > 30) {
                appendLine("... وعدد ${report.items.size - 30} صنف إضافي.")
            }
        }
    }

    fun buildRemainingShareText(
        report: RemainingProductsReport,
        shopName: String
    ): String = buildString {
        appendLine("تقرير الأصناف المتبقية — ${shopName.ifBlank { "متجر المصنعة" }}")
        appendLine("المتوفر: ${report.inStockProductCount} صنف | الكمية: ${report.totalRemainingQuantity} | القيمة بالجملة: ${FormatUtils.formatCurrency(report.totalRemainingWholesaleValue)}")
        appendLine("━━━━━━━━━━━━━━━━━━━━")
        if (report.items.isEmpty()) {
            appendLine("لا توجد أصناف مطابقة.")
        } else {
            report.items.take(30).forEachIndexed { idx, item ->
                val stockText = if (item.isOutOfStock) "نفد" else "${item.stockQuantity}"
                appendLine("${idx + 1}. ${item.productName} — المتبقي: $stockText • بيع ${FormatUtils.formatNumber(item.retailPrice)}")
            }
            if (report.items.size > 30) {
                appendLine("... وعدد ${report.items.size - 30} صنف إضافي.")
            }
        }
    }

    fun createSoldPdfUri(
        context: Context,
        report: SoldProductsReport,
        shopName: String,
        periodLabel: String
    ): Result<Uri> = createTablePdfUri(
        context = context,
        filePrefix = "sold_products",
        title = "تقرير الأصناف المباعة — ${shopName.ifBlank { "متجر المصنعة" }}",
        subtitle = "الفترة: $periodLabel • ${report.items.size} صنف",
        boxes = listOf(
            Triple("الكمية المباعة", report.totalQuantitySold.toString(), COLOR_NAVY),
            Triple("إجمالي المبيعات", FormatUtils.formatCurrency(report.totalSalesAmount), COLOR_ORANGE),
            Triple("إجمالي الربح", FormatUtils.formatCurrency(report.totalProfit), COLOR_BLUE)
        ),
        headers = arrayOf("الصنف", "القسم", "المباع", "المتبقي", "البيع", "الجملة", "الإجمالي", "الربح"),
        weights = floatArrayOf(0.24f, 0.14f, 0.08f, 0.08f, 0.11f, 0.11f, 0.12f, 0.12f),
        rows = report.items.map { item ->
            arrayOf(
                item.productName,
                item.categoryLabel,
                item.quantitySold.toString(),
                item.remainingStock.toString(),
                FormatUtils.formatNumber(item.retailPrice),
                FormatUtils.formatNumber(item.wholesalePrice),
                FormatUtils.formatNumber(item.totalSalesAmount),
                FormatUtils.formatNumber(item.totalProfit)
            )
        }
    )

    fun createRemainingPdfUri(
        context: Context,
        report: RemainingProductsReport,
        shopName: String
    ): Result<Uri> = createTablePdfUri(
        context = context,
        filePrefix = "remaining_products",
        title = "تقرير الأصناف المتبقية — ${shopName.ifBlank { "متجر المصنعة" }}",
        subtitle = "الأصناف المتوفرة: ${report.inStockProductCount} • النافدة: ${report.outOfStockProductCount}",
        boxes = listOf(
            Triple("الأصناف المتوفرة", report.inStockProductCount.toString(), COLOR_NAVY),
            Triple("إجمالي الكمية", report.totalRemainingQuantity.toString(), COLOR_ORANGE),
            Triple("القيمة بالجملة", FormatUtils.formatCurrency(report.totalRemainingWholesaleValue), COLOR_BLUE)
        ),
        headers = arrayOf("الصنف", "القسم", "المتبقي", "سعر البيع", "سعر الجملة", "ربح الوحدة", "القيمة بالجملة"),
        weights = floatArrayOf(0.28f, 0.15f, 0.10f, 0.11f, 0.11f, 0.11f, 0.14f),
        rows = report.items.map { item ->
            arrayOf(
                item.productName,
                item.categoryLabel,
                if (item.isOutOfStock) "نفد" else item.stockQuantity.toString(),
                FormatUtils.formatNumber(item.retailPrice),
                FormatUtils.formatNumber(item.wholesalePrice),
                FormatUtils.formatNumber(item.unitProfit),
                FormatUtils.formatNumber(item.remainingWholesaleValue)
            )
        }
    )

    private fun createTablePdfUri(
        context: Context,
        filePrefix: String,
        title: String,
        subtitle: String,
        boxes: List<Triple<String, String, Int>>,
        headers: Array<String>,
        weights: FloatArray,
        rows: List<Array<String>>
    ): Result<Uri> = runCatching {
        val dir = File(context.cacheDir, "receipts").apply { mkdirs() }
        val file = File(dir, "${sanitizeFileToken(filePrefix)}_${System.currentTimeMillis()}.pdf")
        val pdfDocument = PdfDocument()

        val pageWidth = 842
        val pageHeight = 595
        val margin = 28f
        val contentWidth = pageWidth - margin * 2f

        val whitePaint = Paint().apply { color = Color.WHITE }
        val headerPaint = Paint().apply { color = COLOR_NAVY }
        val thBgPaint = Paint().apply { color = COLOR_BLUE }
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
            color = 0xFFDCEBFF.toInt()
            textSize = 11f
            textAlign = Paint.Align.RIGHT
        }
        val labelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_MUTED
            textSize = 9.5f
            textAlign = Paint.Align.CENTER
        }
        val valuePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_NAVY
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
            color = COLOR_NAVY
            textSize = 9f
            textAlign = Paint.Align.CENTER
        }

        fun clip(text: String, maxChars: Int): String =
            if (text.length <= maxChars) text else text.take(maxChars - 1) + "…"

        var pageNumber = 1
        var page = pdfDocument.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
        var canvas = page.canvas
        val bottomLimit = pageHeight - margin - 18f

        fun drawHeader(topY: Float): Float {
            val h = 24f
            canvas.drawRect(margin, topY, margin + contentWidth, topY + h, thBgPaint)
            var rightX = margin + contentWidth
            weights.forEachIndexed { idx, w ->
                val colW = contentWidth * w
                canvas.drawText(headers[idx], rightX - colW / 2f, topY + 16f, thPaint)
                rightX -= colW
            }
            return topY + h
        }

        fun drawFooter() {
            val fp = TextPaint(subtitlePaint).apply { color = COLOR_MUTED }
            canvas.drawText(
                "صفحة $pageNumber • تم التصدير في ${FormatUtils.formatDateTime(System.currentTimeMillis())}",
                margin + contentWidth,
                pageHeight - 12f,
                fp
            )
        }

        try {
            canvas.drawColor(COLOR_BG)
            val headerRect = RectF(margin, margin, margin + contentWidth, margin + 60f)
            canvas.drawRoundRect(headerRect, 10f, 10f, headerPaint)
            canvas.drawText(title, margin + contentWidth - 16f, margin + 27f, titlePaint)
            canvas.drawText(subtitle, margin + contentWidth - 16f, margin + 47f, subtitlePaint)

            val summaryTop = margin + 72f
            val gap = 10f
            val boxW = (contentWidth - gap * (boxes.size - 1)) / boxes.size
            var boxRight = margin + contentWidth
            boxes.forEach { (label, value, color) ->
                val rect = RectF(boxRight - boxW, summaryTop, boxRight, summaryTop + 48f)
                canvas.drawRoundRect(rect, 8f, 8f, whitePaint)
                canvas.drawRoundRect(rect, 8f, 8f, borderPaint)
                val cx = rect.centerX()
                canvas.drawText(label, cx, summaryTop + 18f, labelPaint)
                valuePaint.color = color
                canvas.drawText(clip(value, 24), cx, summaryTop + 37f, valuePaint)
                boxRight -= (boxW + gap)
            }

            var y = drawHeader(summaryTop + 60f)
            val rowH = 21f
            rows.forEachIndexed { idx, vals ->
                if (y + rowH > bottomLimit) {
                    drawFooter()
                    pdfDocument.finishPage(page)
                    pageNumber++
                    page = pdfDocument.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
                    canvas = page.canvas
                    canvas.drawColor(Color.WHITE)
                    y = drawHeader(margin)
                }
                canvas.drawRect(margin, y, margin + contentWidth, y + rowH, if (idx % 2 == 1) rowAltPaint else whitePaint)
                canvas.drawLine(margin, y + rowH, margin + contentWidth, y + rowH, borderPaint)
                var rightX = margin + contentWidth
                weights.forEachIndexed { colIdx, w ->
                    val colW = contentWidth * w
                    val maxC = if (colIdx == 0) 26 else 14
                    canvas.drawText(clip(vals[colIdx], maxC), rightX - colW / 2f, y + 14f, cellPaint)
                    rightX -= colW
                }
                y += rowH
            }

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
        filePrefix: String,
        csvContent: String
    ): Result<Uri> = runCatching {
        val dir = File(context.cacheDir, "receipts").apply { mkdirs() }
        val file = File(dir, "${sanitizeFileToken(filePrefix)}_${System.currentTimeMillis()}.csv")
        FileOutputStream(file).use { out -> out.write(csvContent.toByteArray(Charsets.UTF_8)) }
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

    fun shareText(context: Context, text: String, title: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, title)
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(intent, title))
    }
}
