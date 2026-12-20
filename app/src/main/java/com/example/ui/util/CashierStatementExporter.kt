package com.example.ui.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import androidx.core.content.FileProvider
import com.example.data.model.CashVarianceStatus
import com.example.data.model.CashierStatementCalculator
import com.example.data.model.CashierStatementSnapshot
import com.example.data.model.ClosedCashierStatement
import com.example.data.model.DebtPaymentMethod
import java.io.File
import java.io.FileOutputStream
import kotlin.math.roundToInt

object CashierStatementExporter {

    private const val COLOR_NAVY = 0xFF0B2A5B.toInt()
    private const val COLOR_BLUE = 0xFF1565D8.toInt()
    private const val COLOR_BLUE_TINT = 0xFFE0ECFF.toInt()
    private const val COLOR_ORANGE = 0xFFFF7A00.toInt()
    private const val COLOR_ORANGE_TINT = 0xFFFFEFE0.toInt()
    private const val COLOR_ERROR = 0xFFD32F2F.toInt()
    private const val COLOR_ERROR_TINT = 0xFFFFEBEE.toInt()
    private const val COLOR_BG = 0xFFEEF5FF.toInt()
    private const val COLOR_WHITE = 0xFFFFFFFF.toInt()
    private const val COLOR_MUTED = 0xFF5A6F90.toInt()
    private const val COLOR_OUTLINE = 0xFFD0E1FA.toInt()

    private data class PrintableStatement(
        val shopName: String,
        val cashierName: String,
        val periodLabel: String,
        val periodStartMillis: Long,
        val periodEndMillis: Long,
        val isClosed: Boolean,
        val closedByName: String,
        val closedAtMillis: Long?,
        val operationsCount: Int,
        val totalSalesAmount: Double,
        val totalProfitAmount: Double,
        val includeProfit: Boolean,
        val cashSalesAmount: Double,
        val collectedDebtPaymentsTotal: Double,
        val debtSalesCount: Int,
        val debtSalesTotal: Double,
        val debtCustomers: List<String>,
        val returnsCount: Int,
        val returnsAmount: Double,
        val netSalesAmount: Double,
        val expectedHandoverCash: Double,
        val actualReceivedCash: Double?,
        val varianceStatus: CashVarianceStatus?,
        val varianceAbsAmount: Double,
        val notes: String,
        val operationLines: List<String>
    )

    private fun fromSnapshot(
        snapshot: CashierStatementSnapshot,
        shopName: String,
        actualReceivedCash: Double?,
        notes: String,
        includeProfit: Boolean
    ): PrintableStatement {
        val variance = actualReceivedCash?.let {
            CashierStatementCalculator.calculateVariance(snapshot.expectedHandoverCash, it)
        }
        val lines = buildList {
            snapshot.completedSales.take(30).forEach { sale ->
                val methodTag = when {
                    sale.isDebtSale && sale.effectiveCashAmount > 0.01 -> "جزئي"
                    sale.isDebtSale -> "دين"
                    else -> "كاش"
                }
                val profitPart = if (includeProfit) " | ربح ${FormatUtils.formatNumber(sale.totalProfit)}" else ""
                val custPart = if (sale.customerName.isNotBlank()) " (${sale.customerName})" else ""
                add(
                    "${sale.productName} ×${sale.quantitySold} [$methodTag]$custPart • ${FormatUtils.formatCurrency(sale.totalAmount)}$profitPart"
                )
            }
            snapshot.collectedDebtPayments.take(20).forEach { pay ->
                val methodLabel = if (pay.paymentMethod.equals("RETURN", ignoreCase = true)) {
                    "خصم مرتجع"
                } else {
                    DebtPaymentMethod.fromStorageKey(pay.paymentMethod).arabicLabel
                }
                add("تحصيل دين [$methodLabel]: ${pay.customerName} • ${FormatUtils.formatCurrency(pay.amountPaid)}")
            }
            snapshot.activeSaleReturns.take(20).forEach { ret ->
                val label = when (ret.refundMethodEnum) {
                    com.example.data.model.ReturnRefundMethod.CASH -> "مرتجع نقدي"
                    com.example.data.model.ReturnRefundMethod.DEBT_DEDUCTION -> "مرتجع خصم دين"
                    com.example.data.model.ReturnRefundMethod.EXCHANGE -> "مرتجع استبدال"
                }
                add("$label (${ret.returnNumber}): ${ret.itemsSummary} • -${FormatUtils.formatCurrency(ret.totalReturnAmount)}")
            }
            snapshot.returnedSales.take(15).forEach { ret ->
                add("مرتجع/ملغي: ${ret.productName} ×${ret.quantitySold} • -${FormatUtils.formatCurrency(ret.totalAmount)}")
            }
        }
        return PrintableStatement(
            shopName = shopName.ifBlank { "متجر المصنعة" },
            cashierName = snapshot.cashierName.ifBlank { "الكاشير" },
            periodLabel = snapshot.period.arabicLabel,
            periodStartMillis = snapshot.periodStartMillis,
            periodEndMillis = snapshot.periodEndMillis,
            isClosed = false,
            closedByName = "",
            closedAtMillis = null,
            operationsCount = snapshot.operationsCount,
            totalSalesAmount = snapshot.totalSalesAmount,
            totalProfitAmount = snapshot.totalProfitAmount,
            includeProfit = includeProfit,
            cashSalesAmount = snapshot.cashSalesAmount,
            collectedDebtPaymentsTotal = snapshot.collectedDebtPaymentsTotal,
            debtSalesCount = snapshot.debtSalesCount,
            debtSalesTotal = snapshot.debtSalesTotal,
            debtCustomers = snapshot.debtEntries.map {
                val base = "${it.customerName} (${FormatUtils.formatCurrency(it.debtAmount)})"
                if (it.cashPaid > 0.01) "$base - دفع كاش ${FormatUtils.formatCurrency(it.cashPaid)}" else base
            },
            returnsCount = snapshot.returnsCount,
            returnsAmount = snapshot.returnsAmount,
            netSalesAmount = snapshot.netSalesAmount,
            expectedHandoverCash = snapshot.expectedHandoverCash,
            actualReceivedCash = actualReceivedCash,
            varianceStatus = variance?.status,
            varianceAbsAmount = variance?.absDifference ?: 0.0,
            notes = notes.trim(),
            operationLines = lines
        )
    }

    private fun fromClosed(
        statement: ClosedCashierStatement,
        shopName: String,
        includeProfit: Boolean
    ): PrintableStatement {
        val variance = CashierStatementCalculator.calculateVariance(
            statement.expectedHandoverCash,
            statement.actualReceivedCash
        )
        return PrintableStatement(
            shopName = shopName.ifBlank { "متجر المصنعة" },
            cashierName = statement.cashierName.ifBlank { "الكاشير" },
            periodLabel = statement.periodLabel.ifBlank { "وردية" },
            periodStartMillis = statement.periodStartMillis,
            periodEndMillis = statement.periodEndMillis,
            isClosed = true,
            closedByName = statement.closedByName,
            closedAtMillis = statement.closedAtMillis,
            operationsCount = statement.operationsCount,
            totalSalesAmount = statement.totalSalesAmount,
            totalProfitAmount = statement.totalProfitAmount,
            includeProfit = includeProfit,
            cashSalesAmount = statement.cashSalesAmount,
            collectedDebtPaymentsTotal = statement.collectedDebtPaymentsTotal,
            debtSalesCount = statement.debtSalesCount,
            debtSalesTotal = statement.debtSalesTotal,
            debtCustomers = statement.debtCustomerNames,
            returnsCount = statement.returnsCount,
            returnsAmount = statement.returnsAmount,
            netSalesAmount = statement.netSalesAmount,
            expectedHandoverCash = statement.expectedHandoverCash,
            actualReceivedCash = statement.actualReceivedCash,
            varianceStatus = variance.status,
            varianceAbsAmount = variance.absDifference,
            notes = statement.notes.trim(),
            operationLines = emptyList()
        )
    }

    private fun renderBitmap(data: PrintableStatement): Bitmap {
        val width = 1080
        val cardMargin = 40f
        val contentLeft = cardMargin + 36f
        val contentRight = width - cardMargin - 36f

        val debtLinesCount = data.debtCustomers.take(20).size
        val opLinesCount = data.operationLines.size
        val summaryRows = if (data.includeProfit) 9 else 8
        val extraVariance = if (data.actualReceivedCash != null) 145f else 0f
        val extraDebt = if (debtLinesCount > 0) 90f + (debtLinesCount * 42f) else 0f
        val extraOps = if (opLinesCount > 0) 90f + (opLinesCount * 44f) else 0f
        val extraNotes = if (data.notes.isNotBlank()) 90f else 0f

        val height = (460f + (summaryRows * 60f) + extraVariance + extraDebt + extraOps + extraNotes)
            .roundToInt()
            .coerceAtLeast(1100)

        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(COLOR_BG)

        val cardRect = RectF(cardMargin, 32f, width - cardMargin, height - 32f)
        canvas.drawRoundRect(cardRect, 36f, 36f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_WHITE })
        canvas.drawRoundRect(
            cardRect,
            36f,
            36f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = COLOR_OUTLINE
                style = Paint.Style.STROKE
                strokeWidth = 3f
            }
        )

        val centerX = width / 2f
        val headerBg = RectF(contentLeft, 68f, contentRight, 250f)
        canvas.drawRoundRect(headerBg, 26f, 26f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_NAVY })

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_WHITE
            textSize = 40f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_BLUE_TINT
            textSize = 24f
            textAlign = Paint.Align.CENTER
        }
        val statusBadgeText = if (data.isClosed) "كشف وردية مغلق ونهائي" else "كشف حساب الكاشير"
        canvas.drawText(statusBadgeText, centerX, 128f, titlePaint)
        canvas.drawText("${data.shopName} • ${data.cashierName}", centerX, 174f, subPaint)
        val rangeText = "${data.periodLabel}: ${FormatUtils.formatDate(data.periodStartMillis)} - ${FormatUtils.formatDate(data.periodEndMillis)}"
        canvas.drawText(rangeText, centerX, 218f, subPaint)

        var y = 304f
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_MUTED
            textSize = 26f
            textAlign = Paint.Align.RIGHT
        }
        val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_NAVY
            textSize = 27f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.LEFT
        }
        val sectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_NAVY
            textSize = 30f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_OUTLINE
            strokeWidth = 2f
        }

        fun drawRow(label: String, value: String, valueColor: Int = COLOR_NAVY, boldLabel: Boolean = false) {
            labelPaint.color = if (boldLabel) COLOR_NAVY else COLOR_MUTED
            labelPaint.typeface = Typeface.create(Typeface.DEFAULT, if (boldLabel) Typeface.BOLD else Typeface.NORMAL)
            valuePaint.color = valueColor
            canvas.drawText(label, contentRight, y, labelPaint)
            canvas.drawText(value, contentLeft, y, valuePaint)
            y += 18f
            canvas.drawLine(contentLeft, y, contentRight, y, dividerPaint)
            y += 40f
        }

        canvas.drawText("ملخص الحساب", contentRight, y, sectionPaint)
        y += 46f
        drawRow("عدد العمليات", "${data.operationsCount} عملية")
        drawRow("إجمالي المبيعات (كاش + دين)", FormatUtils.formatCurrency(data.totalSalesAmount), COLOR_BLUE, true)
        if (data.includeProfit) {
            drawRow("إجمالي الربح (كاش + دين)", FormatUtils.formatCurrency(data.totalProfitAmount), COLOR_BLUE)
        }
        drawRow("مبيعات الكاش", FormatUtils.formatCurrency(data.cashSalesAmount), COLOR_NAVY)
        drawRow("تحصيل ديون كاش خلال الفترة", FormatUtils.formatCurrency(data.collectedDebtPaymentsTotal), COLOR_NAVY)
        drawRow("مبيعات الدين (${data.debtSalesCount} عملية - خارج التسليم)", FormatUtils.formatCurrency(data.debtSalesTotal), COLOR_ORANGE)
        drawRow("المرتجعات والملغي (${data.returnsCount})", "- ${FormatUtils.formatCurrency(data.returnsAmount)}", COLOR_ERROR)
        drawRow("صافي المبيعات", FormatUtils.formatCurrency(data.netSalesAmount), COLOR_NAVY, true)

        // Expected Handover Cash Highlight Box
        val boxRect = RectF(contentLeft, y, contentRight, y + 86f)
        canvas.drawRoundRect(boxRect, 20f, 20f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_ORANGE_TINT })
        canvas.drawRoundRect(
            boxRect,
            20f,
            20f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = COLOR_ORANGE
                style = Paint.Style.STROKE
                strokeWidth = 3f
            }
        )
        canvas.drawText(
            "المبلغ المفروض تسليمه",
            contentRight - 24f,
            y + 52f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = COLOR_NAVY
                textSize = 28f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.RIGHT
            }
        )
        canvas.drawText(
            FormatUtils.formatCurrency(data.expectedHandoverCash),
            contentLeft + 24f,
            y + 54f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = COLOR_ORANGE
                textSize = 34f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.LEFT
            }
        )
        y += 116f

        if (data.actualReceivedCash != null && data.varianceStatus != null) {
            val varColor = when (data.varianceStatus) {
                CashVarianceStatus.MATCHED -> COLOR_BLUE
                CashVarianceStatus.SHORTAGE -> COLOR_ERROR
                CashVarianceStatus.SURPLUS -> COLOR_ORANGE
            }
            val varBg = when (data.varianceStatus) {
                CashVarianceStatus.MATCHED -> COLOR_BLUE_TINT
                CashVarianceStatus.SHORTAGE -> COLOR_ERROR_TINT
                CashVarianceStatus.SURPLUS -> COLOR_ORANGE_TINT
            }
            val vRect = RectF(contentLeft, y, contentRight, y + 116f)
            canvas.drawRoundRect(vRect, 20f, 20f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = varBg })
            canvas.drawText("المبلغ المستلم فعليًا: ${FormatUtils.formatCurrency(data.actualReceivedCash)}", contentRight - 24f, y + 46f, sectionPaint.apply { textSize = 26f })
            val statusLine = if (data.varianceStatus == CashVarianceStatus.MATCHED) {
                "الحالة: مطابق تمامًا"
            } else {
                "الحالة: ${data.varianceStatus.arabicLabel} بمبلغ ${FormatUtils.formatCurrency(data.varianceAbsAmount)}"
            }
            canvas.drawText(
                statusLine,
                contentRight - 24f,
                y + 90f,
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = varColor
                    textSize = 27f
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                    textAlign = Paint.Align.RIGHT
                }
            )
            sectionPaint.textSize = 30f
            y += 142f
        }

        if (debtLinesCount > 0) {
            canvas.drawText("عملاء مبيعات الدين", contentRight, y, sectionPaint)
            y += 38f
            val rowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = COLOR_NAVY
                textSize = 23f
                textAlign = Paint.Align.RIGHT
            }
            data.debtCustomers.take(20).forEach { line ->
                canvas.drawText("• ${line.take(64)}", contentRight - 10f, y, rowPaint)
                y += 40f
            }
            y += 14f
        }

        if (opLinesCount > 0) {
            canvas.drawText("تفاصيل العمليات", contentRight, y, sectionPaint)
            y += 38f
            val opPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = COLOR_MUTED
                textSize = 21f
                textAlign = Paint.Align.RIGHT
            }
            data.operationLines.forEach { line ->
                canvas.drawText("• ${line.take(78)}", contentRight - 8f, y, opPaint)
                y += 42f
            }
            y += 14f
        }

        if (data.notes.isNotBlank()) {
            val notesPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = COLOR_MUTED
                textSize = 23f
                textAlign = Paint.Align.RIGHT
            }
            canvas.drawText("ملاحظات: ${data.notes.take(90)}", contentRight, y, notesPaint)
            y += 48f
        }

        val footerText = if (data.isClosed && data.closedAtMillis != null) {
            "أُغلقت بواسطة ${data.closedByName} • ${FormatUtils.formatDateTime(data.closedAtMillis)}"
        } else {
            "تاريخ الطباعة: ${FormatUtils.formatDateTime(System.currentTimeMillis())}"
        }
        canvas.drawText(
            footerText,
            centerX,
            height - 62f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = COLOR_MUTED
                textSize = 21f
                textAlign = Paint.Align.CENTER
            }
        )

        return bitmap
    }

    private fun savePng(context: Context, bitmap: Bitmap, fileName: String): Uri {
        val dir = File(context.cacheDir, "receipts").apply { mkdirs() }
        val file = File(dir, fileName)
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 95, out)
        }
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }

    private fun savePdf(context: Context, bitmap: Bitmap, fileName: String): File {
        val dir = File(context.cacheDir, "receipts").apply { mkdirs() }
        val file = File(dir, fileName)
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
            FileOutputStream(file).use { out ->
                pdfDocument.writeTo(out)
            }
        } finally {
            pdfDocument.close()
        }
        return file
    }

    private fun sanitize(raw: String): String =
        raw.replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "statement" }

    fun createSnapshotImageUri(
        context: Context,
        snapshot: CashierStatementSnapshot,
        shopName: String,
        actualReceivedCash: Double?,
        notes: String,
        includeProfit: Boolean
    ): Result<Uri> = runCatching {
        val data = fromSnapshot(snapshot, shopName, actualReceivedCash, notes, includeProfit)
        val bitmap = renderBitmap(data)
        try {
            savePng(context, bitmap, "cashier_stmt_${sanitize(snapshot.cashierName)}_${System.currentTimeMillis()}.png")
        } finally {
            bitmap.recycle()
        }
    }

    fun createSnapshotPdfUri(
        context: Context,
        snapshot: CashierStatementSnapshot,
        shopName: String,
        actualReceivedCash: Double?,
        notes: String,
        includeProfit: Boolean
    ): Result<Uri> = runCatching {
        val data = fromSnapshot(snapshot, shopName, actualReceivedCash, notes, includeProfit)
        val bitmap = renderBitmap(data)
        try {
            val file = savePdf(context, bitmap, "cashier_stmt_${sanitize(snapshot.cashierName)}_${System.currentTimeMillis()}.pdf")
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        } finally {
            bitmap.recycle()
        }
    }

    fun printSnapshot(
        context: Context,
        snapshot: CashierStatementSnapshot,
        shopName: String,
        actualReceivedCash: Double?,
        notes: String,
        includeProfit: Boolean
    ): Result<Unit> = runCatching {
        val data = fromSnapshot(snapshot, shopName, actualReceivedCash, notes, includeProfit)
        printData(context, data, "cashier_stmt_${sanitize(snapshot.cashierName)}.pdf")
    }

    fun createClosedImageUri(
        context: Context,
        statement: ClosedCashierStatement,
        shopName: String,
        includeProfit: Boolean
    ): Result<Uri> = runCatching {
        val data = fromClosed(statement, shopName, includeProfit)
        val bitmap = renderBitmap(data)
        try {
            savePng(context, bitmap, "closed_stmt_${sanitize(statement.id)}.png")
        } finally {
            bitmap.recycle()
        }
    }

    fun createClosedPdfUri(
        context: Context,
        statement: ClosedCashierStatement,
        shopName: String,
        includeProfit: Boolean
    ): Result<Uri> = runCatching {
        val data = fromClosed(statement, shopName, includeProfit)
        val bitmap = renderBitmap(data)
        try {
            val file = savePdf(context, bitmap, "closed_stmt_${sanitize(statement.id)}.pdf")
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        } finally {
            bitmap.recycle()
        }
    }

    fun printClosed(
        context: Context,
        statement: ClosedCashierStatement,
        shopName: String,
        includeProfit: Boolean
    ): Result<Unit> = runCatching {
        val data = fromClosed(statement, shopName, includeProfit)
        printData(context, data, "closed_stmt_${sanitize(statement.id)}.pdf")
    }

    private fun printData(context: Context, data: PrintableStatement, fileName: String) {
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager
            ?: throw IllegalStateException("خدمة الطباعة غير متوفرة على هذا الجهاز")
        val bitmap = renderBitmap(data)
        val pdfFile = try {
            savePdf(context, bitmap, fileName)
        } finally {
            bitmap.recycle()
        }
        val adapter = object : PrintDocumentAdapter() {
            override fun onLayout(
                oldAttributes: PrintAttributes?,
                newAttributes: PrintAttributes?,
                cancellationSignal: CancellationSignal?,
                callback: LayoutResultCallback,
                extras: Bundle?
            ) {
                if (cancellationSignal?.isCanceled == true) {
                    callback.onLayoutCancelled()
                    return
                }
                val info = PrintDocumentInfo.Builder(fileName)
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .setPageCount(1)
                    .build()
                callback.onLayoutFinished(info, true)
            }

            override fun onWrite(
                pages: Array<out PageRange>?,
                destination: ParcelFileDescriptor,
                cancellationSignal: CancellationSignal?,
                callback: WriteResultCallback
            ) {
                try {
                    pdfFile.inputStream().use { input ->
                        FileOutputStream(destination.fileDescriptor).use { output ->
                            input.copyTo(output)
                        }
                    }
                    callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                } catch (e: Exception) {
                    callback.onWriteFailed(e.localizedMessage ?: "تعذرت الطباعة")
                }
            }
        }
        printManager.print("كشف حساب الكاشير - ${data.cashierName}", adapter, null)
    }
}
