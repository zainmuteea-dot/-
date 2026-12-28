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
import com.example.data.model.InventoryReconciliationCalculator
import com.example.data.model.InventoryReconciliationRecord
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs

object InventoryReconciliationExporter {

    private const val COLOR_NAVY = 0xFF0B2A5B.toInt()
    private const val COLOR_BLUE = 0xFF1565D8.toInt()
    private const val COLOR_BG = 0xFFEEF5FF.toInt()
    private const val COLOR_BORDER = 0xFFD0E1FA.toInt()
    private const val COLOR_MUTED = 0xFF5A6F90.toInt()
    private const val COLOR_RED = 0xFFB71C1C.toInt()
    private const val COLOR_GREEN = 0xFF1B5E20.toInt()
    private const val COLOR_ROW_ALT = 0xFFF7FAFF.toInt()

    fun createPdfUri(
        context: Context,
        record: InventoryReconciliationRecord,
        shopName: String
    ): Result<Uri> = runCatching {
        val dir = File(context.cacheDir, "receipts").apply { mkdirs() }
        val safePeriod = record.periodType.replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "report" }
        val file = File(dir, "reconciliation_${safePeriod}_${record.year}_${record.month}_${System.currentTimeMillis()}.pdf")
        val pdfDocument = PdfDocument()

        val pageWidth = 842 // A4 landscape for clear 7-column table
        val pageHeight = 595
        val margin = 28f
        val contentWidth = pageWidth - margin * 2f

        val bgPaint = Paint().apply { color = COLOR_BG }
        val whitePaint = Paint().apply { color = Color.WHITE }
        val headerPaint = Paint().apply { color = COLOR_NAVY }
        val borderPaint = Paint().apply {
            color = COLOR_BORDER
            style = Paint.Style.STROKE
            strokeWidth = 1f
        }
        val rowAltPaint = Paint().apply { color = COLOR_ROW_ALT }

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
        val tableHeaderPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 10f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val cellPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_NAVY
            textSize = 9.5f
            textAlign = Paint.Align.CENTER
        }

        // RTL column order (right -> left): المنتج | القسم | النظام | الفعلي | الفرق | التكلفة | قيمة الفرق
        val colWeights = floatArrayOf(0.26f, 0.16f, 0.10f, 0.10f, 0.10f, 0.13f, 0.15f)
        val colHeaders = arrayOf("المنتج", "القسم", "النظام", "الفعلي", "الفرق", "سعر التكلفة", "قيمة الفرق")

        fun drawTableHeader(canvas: Canvas, topY: Float): Float {
            val h = 26f
            canvas.drawRect(margin, topY, margin + contentWidth, topY + h, Paint().apply { color = COLOR_BLUE })
            var rightX = margin + contentWidth
            colWeights.forEachIndexed { idx, w ->
                val colW = contentWidth * w
                val centerX = rightX - colW / 2f
                canvas.drawText(colHeaders[idx], centerX, topY + 17f, tableHeaderPaint)
                rightX -= colW
            }
            return topY + h
        }

        fun clipText(text: String, maxChars: Int): String =
            if (text.length <= maxChars) text else text.take(maxChars - 1) + "…"

        try {
            var pageNumber = 1
            var page = pdfDocument.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
            var canvas = page.canvas
            canvas.drawColor(COLOR_BG)

            // Header Banner
            val headerRect = RectF(margin, margin, margin + contentWidth, margin + 62f)
            canvas.drawRoundRect(headerRect, 10f, 10f, headerPaint)
            canvas.drawText(
                "${record.periodTypeEnum.arabicTitle} - ${record.periodLabel}",
                margin + contentWidth - 16f,
                margin + 28f,
                titlePaint
            )
            val metaLine = buildString {
                if (shopName.isNotBlank()) append("$shopName  •  ")
                append("الحالة: ${record.statusEnum.arabicLabel}")
                if (record.isApproved) {
                    append("  •  معتمد بواسطة: ${record.approvedByName} (${FormatUtils.formatDate(record.approvedAtMillis)})")
                }
            }
            canvas.drawText(metaLine, margin + contentWidth - 16f, margin + 48f, subtitlePaint)

            // 5-box Inventory-Only Summary Row
            val s = record.summary
            val summaryTop = margin + 74f
            val summaryHeight = 48f
            val boxes = listOf(
                Triple("عدد الأصناف", "${s.totalProductsCount}", COLOR_NAVY),
                Triple("قيمة المخزون بالتكلفة", FormatUtils.formatCurrency(s.totalInventoryCostValue), COLOR_BLUE),
                Triple("النقص (${s.shortageCount})", FormatUtils.formatCurrency(s.shortageValue), COLOR_RED),
                Triple("الزيادة (${s.surplusCount})", "+${FormatUtils.formatCurrency(abs(s.surplusValue))}", COLOR_GREEN),
                Triple("المطابقة", "${s.matchedCount}", COLOR_NAVY)
            )
            val gap = 8f
            val boxW = (contentWidth - gap * (boxes.size - 1)) / boxes.size
            var boxRight = margin + contentWidth
            boxes.forEach { (label, value, color) ->
                val rect = RectF(boxRight - boxW, summaryTop, boxRight, summaryTop + summaryHeight)
                canvas.drawRoundRect(rect, 8f, 8f, whitePaint)
                canvas.drawRoundRect(rect, 8f, 8f, borderPaint)
                val cx = rect.centerX()
                canvas.drawText(label, cx, summaryTop + 18f, labelPaint)
                valuePaint.color = color
                canvas.drawText(clipText(value, 22), cx, summaryTop + 37f, valuePaint)
                boxRight -= (boxW + gap)
            }

            var y = drawTableHeader(canvas, summaryTop + summaryHeight + 12f)
            val rowH = 22f
            val bottomLimit = pageHeight - margin - 18f

            record.items.forEachIndexed { idx, item ->
                if (y + rowH > bottomLimit) {
                    pdfDocument.finishPage(page)
                    pageNumber++
                    page = pdfDocument.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
                    canvas = page.canvas
                    canvas.drawColor(Color.WHITE)
                    y = drawTableHeader(canvas, margin)
                }

                canvas.drawRect(margin, y, margin + contentWidth, y + rowH, if (idx % 2 == 1) rowAltPaint else whitePaint)
                canvas.drawLine(margin, y + rowH, margin + contentWidth, y + rowH, borderPaint)

                val diff = item.difference
                val diffStr = when {
                    diff == null -> "—"
                    diff > 0 -> "+$diff"
                    else -> "$diff"
                }
                val diffColor = when {
                    diff == null || diff == 0 -> COLOR_NAVY
                    diff < 0 -> COLOR_RED
                    else -> COLOR_GREEN
                }
                val diffValStr = when {
                    diff == null -> "—"
                    diff > 0 -> "+${FormatUtils.formatNumber(abs(item.differenceValue))}"
                    diff < 0 -> FormatUtils.formatNumber(item.differenceValue)
                    else -> "0"
                }
                val values = arrayOf(
                    clipText(item.productName, 26),
                    clipText(item.categoryLabel, 16),
                    item.systemQuantity.toString(),
                    item.actualQuantity?.toString() ?: "—",
                    diffStr,
                    FormatUtils.formatNumber(item.unitCost),
                    diffValStr
                )
                var rightX = margin + contentWidth
                colWeights.forEachIndexed { colIdx, w ->
                    val colW = contentWidth * w
                    val cx = rightX - colW / 2f
                    cellPaint.color = if (colIdx == 4 || colIdx == 6) diffColor else COLOR_NAVY
                    cellPaint.typeface = if (colIdx == 4 || colIdx == 6) {
                        Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                    } else {
                        Typeface.DEFAULT
                    }
                    canvas.drawText(values[colIdx], cx, y + 14.5f, cellPaint)
                    rightX -= colW
                }
                y += rowH
            }

            // Footer
            canvas.drawText(
                "صفحة $pageNumber • تم التصدير في ${FormatUtils.formatDateTime(System.currentTimeMillis())}",
                margin + contentWidth,
                pageHeight - 12f,
                subtitlePaint.apply { color = COLOR_MUTED }
            )
            pdfDocument.finishPage(page)

            FileOutputStream(file).use { out ->
                pdfDocument.writeTo(out)
            }
        } finally {
            pdfDocument.close()
        }

        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }

    fun createExcelCsvUri(
        context: Context,
        record: InventoryReconciliationRecord,
        shopName: String
    ): Result<Uri> = runCatching {
        val dir = File(context.cacheDir, "receipts").apply { mkdirs() }
        val safePeriod = record.periodType.replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "report" }
        val file = File(dir, "reconciliation_${safePeriod}_${record.year}_${record.month}_${System.currentTimeMillis()}.csv")
        val csv = InventoryReconciliationCalculator.buildCsvContent(record, shopName)
        FileOutputStream(file).use { out ->
            out.write(csv.toByteArray(Charsets.UTF_8))
        }
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }

    fun shareFile(
        context: Context,
        uri: Uri,
        mimeType: String,
        title: String
    ) {
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(sendIntent, title))
    }

    fun shareWhatsAppSummary(
        context: Context,
        record: InventoryReconciliationRecord,
        shopName: String
    ) {
        val text = InventoryReconciliationCalculator.buildWhatsAppText(record, shopName)
        val pm = context.packageManager
        val whatsappPackage = listOf("com.whatsapp", "com.whatsapp.w4b").firstOrNull { pkg ->
            runCatching { pm.getPackageInfo(pkg, 0) }.isSuccess
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
            if (whatsappPackage != null) {
                `package` = whatsappPackage
            }
        }
        runCatching {
            if (whatsappPackage != null) {
                context.startActivity(intent)
            } else {
                context.startActivity(Intent.createChooser(intent, "مشاركة تقرير المطابقة والجرد"))
            }
        }.onFailure {
            val fallback = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, text)
            }
            context.startActivity(Intent.createChooser(fallback, "مشاركة تقرير المطابقة والجرد"))
        }
    }
}
