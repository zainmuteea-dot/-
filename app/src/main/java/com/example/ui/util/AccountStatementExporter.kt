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
import com.example.data.model.AccountStatementSummary
import com.example.data.model.FinancialReportCalculator.escapeCsvCell
import com.example.data.model.LedgerDirection
import com.example.data.model.StatementScope
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

object AccountStatementExporter {

    private const val COLOR_EMERALD_DARK = 0xFF064E3B.toInt()
    private const val COLOR_EMERALD = 0xFF059669.toInt()
    private const val COLOR_BG = 0xFFECFDF5.toInt()
    private const val COLOR_BORDER = 0xFFD1FAE5.toInt()
    private const val COLOR_MUTED = 0xFF4B635B.toInt()
    private const val COLOR_INK = 0xFF0F2F24.toInt()
    private const val COLOR_RED = 0xFFB71C1C.toInt()
    private const val COLOR_ROW_ALT = 0xFFF4FBF8.toInt()

    private fun sanitizeFileToken(raw: String): String =
        raw.replace(Regex("[^A-Za-z0-9_-]"), "_").trim('_').ifBlank { "statement" }.take(32)

    fun buildCsvContent(
        summary: AccountStatementSummary,
        shopName: String
    ): String = buildString {
        append('\uFEFF')
        val scopeTitle = when (summary.scope) {
            StatementScope.STORE_GENERAL -> "كشف الحساب العام للصندوق"
            StatementScope.CUSTOMERS -> "كشف حساب العميل"
            StatementScope.SUPPLIERS -> "كشف حساب المورد"
        }
        val creditLabel = when (summary.scope) {
            StatementScope.STORE_GENERAL -> "إجمالي الوارد (دائن)"
            StatementScope.CUSTOMERS -> "إجمالي المسدد (له)"
            StatementScope.SUPPLIERS -> "إجمالي المدفوع للمورد"
        }
        val debitLabel = when (summary.scope) {
            StatementScope.STORE_GENERAL -> "إجمالي المنصرف (مدين)"
            StatementScope.CUSTOMERS -> "إجمالي الديون (عليه)"
            StatementScope.SUPPLIERS -> "إجمالي المشتريات والمستحق"
        }
        val netLabel = when (summary.scope) {
            StatementScope.STORE_GENERAL -> "صافي رصيد الصندوق"
            StatementScope.CUSTOMERS -> "الرصيد المتبقي على العميل"
            StatementScope.SUPPLIERS -> "الرصيد المتبقي للمورد"
        }

        appendLine("المتجر,${escapeCsvCell(shopName.ifBlank { "متجر المصنعة" })}")
        appendLine("نوع الكشف,${escapeCsvCell(scopeTitle)}")
        appendLine("الحساب,${escapeCsvCell(summary.selectedEntityLabel)}")
        appendLine("الفترة,${escapeCsvCell(summary.periodFilter.arabicLabel)}")
        appendLine("${escapeCsvCell(creditLabel)},${String.format(Locale.US, "%.2f", summary.totalInflowOrCredit)}")
        appendLine("${escapeCsvCell(debitLabel)},${String.format(Locale.US, "%.2f", summary.totalOutflowOrDebit)}")
        appendLine("${escapeCsvCell(netLabel)},${String.format(Locale.US, "%.2f", summary.netBalance)}")
        appendLine("عدد الحركات,${summary.entries.size}")
        appendLine()
        appendLine("التاريخ,البيان,الطرف المقابل,النوع,الطريقة,المرجع,المبلغ,الرصيد المتحرك")

        summary.entries.forEach { entry ->
            val directionLabel = when (summary.scope) {
                StatementScope.STORE_GENERAL -> entry.direction.storeLabel
                StatementScope.CUSTOMERS -> entry.direction.customerLabel
                StatementScope.SUPPLIERS -> entry.direction.supplierLabel
            }
            val sign = when (summary.scope) {
                StatementScope.STORE_GENERAL -> if (entry.direction == LedgerDirection.CREDIT) "" else "-"
                StatementScope.CUSTOMERS, StatementScope.SUPPLIERS ->
                    if (entry.direction == LedgerDirection.DEBIT) "" else "-"
            }
            appendLine(
                listOf(
                    escapeCsvCell(FormatUtils.formatDateTime(entry.timestampMillis)),
                    escapeCsvCell(entry.title),
                    escapeCsvCell(entry.counterparty),
                    escapeCsvCell(directionLabel),
                    escapeCsvCell(entry.paymentMethodLabel),
                    escapeCsvCell(entry.referenceNumber),
                    "$sign${String.format(Locale.US, "%.2f", entry.amount)}",
                    String.format(Locale.US, "%.2f", entry.runningBalance)
                ).joinToString(",")
            )
        }
    }

    fun createPdfUri(
        context: Context,
        summary: AccountStatementSummary,
        shopName: String
    ): Result<Uri> = runCatching {
        val dir = File(context.cacheDir, "receipts").apply { mkdirs() }
        val safeScope = sanitizeFileToken(summary.scope.name.lowercase(Locale.US))
        val file = File(dir, "statement_${safeScope}_${System.currentTimeMillis()}.pdf")
        val pdfDocument = PdfDocument()

        val pageWidth = 842
        val pageHeight = 595
        val margin = 28f
        val contentWidth = pageWidth - margin * 2f

        val whitePaint = Paint().apply { color = Color.WHITE }
        val headerPaint = Paint().apply { color = COLOR_EMERALD_DARK }
        val tableHeaderBg = Paint().apply { color = COLOR_EMERALD }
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
            textSize = 9f
            textAlign = Paint.Align.CENTER
        }

        val colWeights = floatArrayOf(0.15f, 0.28f, 0.14f, 0.12f, 0.10f, 0.10f, 0.11f)
        val colHeaders = arrayOf("التاريخ", "البيان", "النوع", "الطريقة", "المرجع", "المبلغ", "الرصيد")

        fun clip(text: String, maxChars: Int): String =
            if (text.length <= maxChars) text else text.take(maxChars - 1) + "…"

        var pageNumber = 1
        var page = pdfDocument.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
        var canvas = page.canvas
        val bottomLimit = pageHeight - margin - 18f

        fun drawHeader(topY: Float): Float {
            val h = 24f
            canvas.drawRect(margin, topY, margin + contentWidth, topY + h, tableHeaderBg)
            var rightX = margin + contentWidth
            colWeights.forEachIndexed { idx, w ->
                val colW = contentWidth * w
                canvas.drawText(colHeaders[idx], rightX - colW / 2f, topY + 16f, thPaint)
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
            canvas.drawText(
                "${summary.scope.arabicLabel} — ${shopName.ifBlank { "متجر المصنعة" }}",
                margin + contentWidth - 16f,
                margin + 27f,
                titlePaint
            )
            canvas.drawText(
                "الحساب: ${summary.selectedEntityLabel}  •  الفترة: ${summary.periodFilter.arabicLabel}",
                margin + contentWidth - 16f,
                margin + 47f,
                subtitlePaint
            )

            val summaryTop = margin + 72f
            val creditLabel = when (summary.scope) {
                StatementScope.STORE_GENERAL -> "إجمالي الوارد"
                StatementScope.CUSTOMERS -> "إجمالي المسدد"
                StatementScope.SUPPLIERS -> "المدفوع للمورد"
            }
            val debitLabel = when (summary.scope) {
                StatementScope.STORE_GENERAL -> "إجمالي المنصرف"
                StatementScope.CUSTOMERS -> "إجمالي الديون"
                StatementScope.SUPPLIERS -> "المشتريات والمستحق"
            }
            val netLabel = when (summary.scope) {
                StatementScope.STORE_GENERAL -> "صافي الصندوق"
                StatementScope.CUSTOMERS -> "المتبقي على العميل"
                StatementScope.SUPPLIERS -> "المتبقي للمورد"
            }
            val boxes = listOf(
                Triple(creditLabel, FormatUtils.formatCurrency(summary.totalInflowOrCredit), COLOR_EMERALD_DARK),
                Triple(debitLabel, FormatUtils.formatCurrency(summary.totalOutflowOrDebit), COLOR_RED),
                Triple(netLabel, FormatUtils.formatCurrency(summary.netBalance), COLOR_INK),
                Triple("عدد الحركات", summary.entries.size.toString(), COLOR_MUTED)
            )
            val gap = 8f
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
            summary.entries.forEachIndexed { idx, entry ->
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

                val directionLabel = when (summary.scope) {
                    StatementScope.STORE_GENERAL -> entry.direction.storeLabel
                    StatementScope.CUSTOMERS -> entry.direction.customerLabel
                    StatementScope.SUPPLIERS -> entry.direction.supplierLabel
                }
                val isPositive = entry.direction == LedgerDirection.CREDIT
                val sign = when (summary.scope) {
                    StatementScope.STORE_GENERAL -> if (isPositive) "+" else "-"
                    StatementScope.CUSTOMERS, StatementScope.SUPPLIERS -> if (isPositive) "-" else "+"
                }
                val vals = arrayOf(
                    clip(FormatUtils.formatDate(entry.timestampMillis), 14),
                    clip(entry.title, 30),
                    clip(directionLabel, 14),
                    clip(entry.paymentMethodLabel.ifBlank { "—" }, 12),
                    clip(entry.referenceNumber.ifBlank { "—" }, 12),
                    "$sign${FormatUtils.formatNumber(entry.amount)}",
                    FormatUtils.formatNumber(entry.runningBalance)
                )
                var rightX = margin + contentWidth
                colWeights.forEachIndexed { colIdx, w ->
                    val colW = contentWidth * w
                    cellPaint.color = if (colIdx == 5) {
                        if (isPositive) COLOR_EMERALD_DARK else COLOR_RED
                    } else {
                        COLOR_INK
                    }
                    canvas.drawText(vals[colIdx], rightX - colW / 2f, y + 14f, cellPaint)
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
        summary: AccountStatementSummary,
        shopName: String
    ): Result<Uri> = runCatching {
        val dir = File(context.cacheDir, "receipts").apply { mkdirs() }
        val safeScope = sanitizeFileToken(summary.scope.name.lowercase(Locale.US))
        val file = File(dir, "statement_${safeScope}_${System.currentTimeMillis()}.csv")
        val csv = buildCsvContent(summary, shopName)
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
