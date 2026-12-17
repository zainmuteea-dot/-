package com.example.ui.util

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.example.data.local.InvoiceWithItems
import java.io.File
import java.io.FileOutputStream
import kotlin.math.roundToInt

object ReceiptExporter {

    private const val COLOR_NAVY = 0xFF0B2A5B.toInt()
    private const val COLOR_BLUE = 0xFF1565D8.toInt()
    private const val COLOR_BLUE_TINT = 0xFFE0ECFF.toInt()
    private const val COLOR_ORANGE = 0xFFFF7A00.toInt()
    private const val COLOR_ORANGE_TINT = 0xFFFFEFE0.toInt()
    private const val COLOR_BG = 0xFFEEF5FF.toInt()
    private const val COLOR_WHITE = 0xFFFFFFFF.toInt()
    private const val COLOR_MUTED = 0xFF5A6F90.toInt()
    private const val COLOR_OUTLINE = 0xFFD0E1FA.toInt()

    fun sanitizeReceiptFileName(invoiceNumber: String, invoiceId: Long): String {
        val raw = invoiceNumber.ifBlank { "INV-$invoiceId" }
        return raw.replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "INV_$invoiceId" }
    }

    fun buildReceiptShareText(
        invoiceWithItems: InvoiceWithItems,
        shopName: String
    ): String {
        val invoice = invoiceWithItems.invoice
        val displayShop = shopName.ifBlank { "متجر المصنعة" }
        val receiptCode = invoice.invoiceNumber.ifBlank { "INV-${invoice.id}" }
        val isDebt = invoice.paymentMethod.equals("DEBT", ignoreCase = true)
        val paymentLabel = if (isDebt) {
            if (invoice.customerName.isNotBlank()) "دين آجل (${invoice.customerName})" else "دين آجل"
        } else {
            "نقدي (مدفوع)"
        }
        return buildString {
            appendLine("سند بيع - $displayShop")
            appendLine("رقم السند: #$receiptCode")
            appendLine("التاريخ: ${FormatUtils.formatDateTime(invoice.createdAt)}")
            appendLine("الكاشير: ${invoice.cashierName.ifBlank { "الكاشير" }}")
            appendLine("-------------------------")
            invoiceWithItems.items.forEach { item ->
                appendLine("• ${item.productName} × ${item.quantity} = ${FormatUtils.formatCurrency(item.lineTotal)}")
            }
            appendLine("-------------------------")
            if (invoice.discount > 0.0) {
                appendLine("المجموع الفرعي: ${FormatUtils.formatCurrency(invoice.subtotal)}")
                appendLine("الخصم: ${FormatUtils.formatCurrency(invoice.discount)}")
            }
            appendLine("الإجمالي: ${FormatUtils.formatCurrency(invoice.totalAmount)}")
            appendLine("طريقة الدفع: $paymentLabel")
            append("نتشرف بزيارتكم مرة أخرى")
        }
    }

    fun renderReceiptBitmap(
        invoiceWithItems: InvoiceWithItems,
        shopName: String
    ): Bitmap {
        val invoice = invoiceWithItems.invoice
        val items = invoiceWithItems.items
        val displayShop = shopName.ifBlank { "متجر المصنعة" }
        val receiptCode = invoice.invoiceNumber.ifBlank { "INV-${invoice.id}" }
        val isDebt = invoice.paymentMethod.equals("DEBT", ignoreCase = true)

        val width = 1080
        val cardMargin = 48f
        val cardLeft = cardMargin
        val cardRight = width - cardMargin
        val contentLeft = cardLeft + 44f
        val contentRight = cardRight - 44f

        val itemRowHeight = 104f
        val calculatedHeight = (1060f + (items.size.coerceAtLeast(1) * itemRowHeight) +
            if (invoice.customerName.isNotBlank()) 52f else 0f).roundToInt()

        val bitmap = Bitmap.createBitmap(width, calculatedHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        // Ice-blue outer backdrop
        canvas.drawColor(COLOR_BG)

        // White rounded receipt card
        val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_WHITE }
        val cardStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_OUTLINE
            style = Paint.Style.STROKE
            strokeWidth = 3f
        }
        val cardRect = RectF(cardLeft, 36f, cardRight, calculatedHeight - 36f)
        canvas.drawRoundRect(cardRect, 44f, 44f, cardPaint)
        canvas.drawRoundRect(cardRect, 44f, 44f, cardStroke)

        // Top success badge (Blue halo + Primary Blue circle + white check - ZERO green)
        var y = 136f
        val centerX = width / 2f
        val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_BLUE_TINT }
        val circlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_BLUE }
        canvas.drawCircle(centerX, y, 66f, haloPaint)
        canvas.drawCircle(centerX, y, 48f, circlePaint)

        val checkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_WHITE
            style = Paint.Style.STROKE
            strokeWidth = 9f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        canvas.drawLine(centerX - 20f, y + 2f, centerX - 5f, y + 17f, checkPaint)
        canvas.drawLine(centerX - 5f, y + 17f, centerX + 22f, y - 15f, checkPaint)

        // Title & Subtitle
        y += 108f
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_NAVY
            textSize = 46f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("تم البيع بنجاح", centerX, y, titlePaint)

        y += 44f
        val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_MUTED
            textSize = 27f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("شكراً لثقتكم بـ $displayShop", centerX, y, subtitlePaint)

        // Store + Receipt Meta Band (#EEF5FF)
        y += 38f
        val metaTop = y
        val metaBottom = metaTop + 210f
        val metaBandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_BG }
        canvas.drawRoundRect(RectF(contentLeft, metaTop, contentRight, metaBottom), 26f, 26f, metaBandPaint)

        val rightBoldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_NAVY
            textSize = 36f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        val rightBluePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_BLUE
            textSize = 26f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        val leftMutedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_MUTED
            textSize = 23f
            textAlign = Paint.Align.LEFT
        }
        val leftNavyBoldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_NAVY
            textSize = 28f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.LEFT
        }
        val leftBlueBoldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_BLUE
            textSize = 25f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.LEFT
        }

        // Right side: Shop Name & سند بيع + Orange underline accent
        canvas.drawText(displayShop, contentRight - 28f, metaTop + 78f, rightBoldPaint)
        canvas.drawText("سند بيع", contentRight - 28f, metaTop + 122f, rightBluePaint)
        val orangeAccentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_ORANGE
            strokeWidth = 6f
            strokeCap = Paint.Cap.ROUND
        }
        canvas.drawLine(contentRight - 140f, metaTop + 140f, contentRight - 28f, metaTop + 140f, orangeAccentPaint)

        // Left side: Receipt number, Date & Time, Cashier
        canvas.drawText("رقم السند", contentLeft + 28f, metaTop + 42f, leftMutedPaint)
        canvas.drawText("#$receiptCode", contentLeft + 28f, metaTop + 74f, leftNavyBoldPaint)
        canvas.drawText(FormatUtils.formatDateTime(invoice.createdAt), contentLeft + 28f, metaTop + 114f, leftMutedPaint)
        canvas.drawText("الكاشير: ${invoice.cashierName.ifBlank { "الكاشير" }}", contentLeft + 28f, metaTop + 162f, leftBlueBoldPaint)

        // Dashed separator
        y = metaBottom + 30f
        val dashPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_OUTLINE
            style = Paint.Style.STROKE
            strokeWidth = 3f
            pathEffect = DashPathEffect(floatArrayOf(14f, 10f), 0f)
        }
        canvas.drawLine(contentLeft, y, contentRight, y, dashPaint)

        // Section header: تفاصيل الأصناف + count pill
        y += 46f
        val sectionRightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_NAVY
            textSize = 28f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        canvas.drawText("تفاصيل الأصناف", contentRight, y, sectionRightPaint)
        val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_BLUE_TINT }
        val countText = "عدد الأصناف: ${items.size}"
        val pillRect = RectF(contentLeft, y - 34f, contentLeft + 230f, y + 12f)
        canvas.drawRoundRect(pillRect, 22f, 22f, pillPaint)
        val pillTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_BLUE
            textSize = 23f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(countText, pillRect.centerX(), y - 3f, pillTextPaint)

        // Items rows
        y += 28f
        val rowBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_WHITE }
        val rowBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_OUTLINE
            style = Paint.Style.STROKE
            strokeWidth = 2f
        }
        val itemNamePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_NAVY
            textSize = 28f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        val itemUnitPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_MUTED
            textSize = 22f
            textAlign = Paint.Align.RIGHT
        }
        val itemTotalPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_NAVY
            textSize = 29f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.LEFT
        }
        val qtyPillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_BG }

        items.forEach { item ->
            val rowRect = RectF(contentLeft, y, contentRight, y + 88f)
            canvas.drawRoundRect(rowRect, 20f, 20f, rowBgPaint)
            canvas.drawRoundRect(rowRect, 20f, 20f, rowBorderPaint)

            val truncatedName = if (item.productName.length > 26) {
                item.productName.take(25) + "…"
            } else {
                item.productName
            }
            canvas.drawText(truncatedName, contentRight - 24f, y + 40f, itemNamePaint)
            canvas.drawText(
                "سعر الوحدة: ${FormatUtils.formatCurrency(item.unitRetailPrice)}",
                contentRight - 24f,
                y + 72f,
                itemUnitPaint
            )

            // Qty pill in the middle-left
            val qtyRect = RectF(contentLeft + 240f, y + 22f, contentLeft + 340f, y + 66f)
            canvas.drawRoundRect(qtyRect, 14f, 14f, qtyPillPaint)
            canvas.drawText("× ${item.quantity}", qtyRect.centerX(), y + 52f, pillTextPaint)

            // Line total on the left
            canvas.drawText(FormatUtils.formatCurrency(item.lineTotal), contentLeft + 24f, y + 54f, itemTotalPaint)
            y += itemRowHeight
        }

        // Dashed separator before totals
        y += 12f
        canvas.drawLine(contentLeft, y, contentRight, y, dashPaint)
        y += 46f

        // Subtotal & Discount
        val labelRightMuted = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_MUTED
            textSize = 27f
            textAlign = Paint.Align.RIGHT
        }
        canvas.drawText("المجموع الفرعي", contentRight, y, labelRightMuted)
        canvas.drawText(FormatUtils.formatCurrency(invoice.subtotal), contentLeft, y, leftNavyBoldPaint)
        y += 44f

        canvas.drawText("الخصم", contentRight, y, labelRightMuted)
        canvas.drawText(FormatUtils.formatCurrency(invoice.discount), contentLeft, y, leftMutedPaint)
        y += 32f

        // Highlighted Orange Total Box (#FFEFE0 + #FF7A00)
        val totalRect = RectF(contentLeft, y, contentRight, y + 96f)
        val totalFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_ORANGE_TINT }
        val totalBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_ORANGE
            style = Paint.Style.STROKE
            strokeWidth = 3f
        }
        canvas.drawRoundRect(totalRect, 24f, 24f, totalFillPaint)
        canvas.drawRoundRect(totalRect, 24f, 24f, totalBorderPaint)

        val totalLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_NAVY
            textSize = 36f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        val totalValuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_ORANGE
            textSize = 42f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.LEFT
        }
        canvas.drawText("الإجمالي", contentRight - 28f, y + 60f, totalLabelPaint)
        canvas.drawText(FormatUtils.formatCurrency(invoice.totalAmount), contentLeft + 28f, y + 62f, totalValuePaint)

        // Payment Method Card
        y += 118f
        val paymentCardHeight = if (invoice.customerName.isNotBlank()) 128f else 88f
        val payRect = RectF(contentLeft, y, contentRight, y + paymentCardHeight)
        canvas.drawRoundRect(payRect, 22f, 22f, rowBgPaint)
        canvas.drawRoundRect(payRect, 22f, 22f, rowBorderPaint)

        canvas.drawText("طريقة الدفع", contentRight - 24f, y + 36f, itemUnitPaint)
        canvas.drawText(if (isDebt) "دين آجل" else "نقدي", contentRight - 24f, y + 72f, itemNamePaint)
        if (invoice.customerName.isNotBlank()) {
            canvas.drawText("العميل: ${invoice.customerName}", contentRight - 24f, y + 108f, itemUnitPaint)
        }

        val statusPillBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (isDebt) COLOR_ORANGE_TINT else COLOR_BLUE_TINT
        }
        val statusPillText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (isDebt) COLOR_ORANGE else COLOR_BLUE
            textSize = 24f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val statusRect = RectF(contentLeft + 24f, y + 20f, contentLeft + 188f, y + 68f)
        canvas.drawRoundRect(statusRect, 20f, 20f, statusPillBg)
        canvas.drawText(if (isDebt) "دين آجل" else "مدفوع ✓", statusRect.centerX(), y + 52f, statusPillText)

        // Barcode Visual
        y += paymentCardHeight + 36f
        val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_NAVY }
        val barcodeWidth = 420f
        var bx = centerX - (barcodeWidth / 2f)
        val seedStr = receiptCode.ifBlank { "INV0001" }
        var barIdx = 0
        while (bx < centerX + (barcodeWidth / 2f) - 8f) {
            val ch = seedStr[barIdx % seedStr.length].code
            val barW = if ((ch + barIdx) % 3 == 0) 6f else if ((ch + barIdx) % 2 == 0) 4f else 2.5f
            val gapW = if ((ch + barIdx * 3) % 4 == 0) 6f else 3.5f
            canvas.drawRect(bx, y, bx + barW, y + 62f, barPaint)
            bx += barW + gapW
            barIdx++
        }

        y += 94f
        val codeFooterPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_MUTED
            textSize = 23f
            letterSpacing = 0.14f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(receiptCode, centerX, y, codeFooterPaint)

        y += 46f
        canvas.drawText("نتشرف بزيارتكم مرة أخرى", centerX, y, subtitlePaint)

        return bitmap
    }

    /**
     * Saves receipt as PDF to device Downloads via MediaStore (API 29+, ZERO storage permissions)
     * or app external documents directory on older Android versions.
     * Pure local export — NEVER modifies Firestore or inventory.
     */
    fun saveReceiptPdfToDevice(
        context: Context,
        invoiceWithItems: InvoiceWithItems,
        shopName: String
    ): Result<String> = runCatching {
        val safeCode = sanitizeReceiptFileName(
            invoiceWithItems.invoice.invoiceNumber,
            invoiceWithItems.invoice.id
        )
        val fileName = "Almasnaa_Receipt_${safeCode}.pdf"
        val bitmap = renderReceiptBitmap(invoiceWithItems, shopName)

        val pdfDocument = PdfDocument()
        try {
            val pageWidth = 595
            val scale = pageWidth.toFloat() / bitmap.width.toFloat()
            val pageHeight = (bitmap.height * scale).roundToInt().coerceAtLeast(842)
            val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, 1).create()
            val page = pdfDocument.startPage(pageInfo)
            val destRect = RectF(0f, 0f, pageWidth.toFloat(), bitmap.height * scale)
            page.canvas.drawColor(COLOR_BG)
            page.canvas.drawBitmap(bitmap, null, destRect, Paint(Paint.FILTER_BITMAP_FLAG))
            pdfDocument.finishPage(page)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                    put(MediaStore.Downloads.MIME_TYPE, "application/pdf")
                    put(
                        MediaStore.Downloads.RELATIVE_PATH,
                        Environment.DIRECTORY_DOWNLOADS + "/AlmasnaaReceipts"
                    )
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: throw IllegalStateException("تعذر إنشاء ملف السند في التنزيلات")
                try {
                    resolver.openOutputStream(uri)?.use { out ->
                        pdfDocument.writeTo(out)
                    } ?: throw IllegalStateException("تعذر الكتابة في ملف السند")
                    values.clear()
                    values.put(MediaStore.Downloads.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                } catch (t: Throwable) {
                    resolver.delete(uri, null, null)
                    throw t
                }
            } else {
                val dir = context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS) ?: context.filesDir
                val receiptsDir = File(dir, "AlmasnaaReceipts").apply { mkdirs() }
                val outFile = File(receiptsDir, fileName)
                FileOutputStream(outFile).use { out ->
                    pdfDocument.writeTo(out)
                }
            }
        } finally {
            pdfDocument.close()
            bitmap.recycle()
        }
        fileName
    }

    /**
     * Generates a shareable PNG image in cacheDir/receipts/ wrapped with FileProvider URI
     * for WhatsApp and other Android share targets.
     * Pure local export — NEVER modifies Firestore or inventory.
     */
    fun createShareableReceiptImageUri(
        context: Context,
        invoiceWithItems: InvoiceWithItems,
        shopName: String
    ): Result<Uri> = runCatching {
        val safeCode = sanitizeReceiptFileName(
            invoiceWithItems.invoice.invoiceNumber,
            invoiceWithItems.invoice.id
        )
        val receiptsDir = File(context.cacheDir, "receipts").apply { mkdirs() }
        val outFile = File(receiptsDir, "receipt_${safeCode}.png")
        val bitmap = renderReceiptBitmap(invoiceWithItems, shopName)
        try {
            FileOutputStream(outFile).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 96, out)
            }
        } finally {
            bitmap.recycle()
        }
        FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            outFile
        )
    }
}
