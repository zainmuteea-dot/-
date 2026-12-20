package com.example.data.model

import com.example.data.local.ProductEntity
import com.example.ui.util.FormatUtils
import org.json.JSONObject
import java.util.UUID
import kotlin.math.abs
import kotlin.math.round

enum class PurchaseUnit(
    val storageKey: String,
    val arabicLabel: String,
    val shortLabel: String,
    val defaultUnitsPerPack: Int
) {
    PIECE("piece", "حبة", "حبة", 1),
    DOZEN("dozen", "درزن (12)", "درزن", 12),
    CARTON("carton", "كرتون", "كرتون", 12);

    companion object {
        fun fromRaw(raw: String?): PurchaseUnit {
            val clean = raw?.trim()?.lowercase().orEmpty()
            return when {
                clean.contains("dozen") || clean.contains("درزن") || clean.contains("دز") -> DOZEN
                clean.contains("carton") || clean.contains("كرتون") || clean.contains("كارتون") || clean.contains("box") || clean.contains("صندوق") || clean.contains("شد") -> CARTON
                else -> PIECE
            }
        }
    }
}

enum class PurchaseInvoiceEntryMode(
    val storageKey: String,
    val arabicLabel: String
) {
    OCR("ocr", "تصوير الفاتورة"),
    MANUAL("manual", "إضافة يدوية"),
    MIXED("mixed", "تصوير + يدوي");

    companion object {
        fun fromStorageKey(raw: String?): PurchaseInvoiceEntryMode =
            entries.firstOrNull { it.storageKey.equals(raw?.trim(), ignoreCase = true) } ?: MANUAL
    }
}

data class PurchaseInvoiceLineDraft(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "",
    val quantity: Int = 1,
    val purchaseUnit: PurchaseUnit = PurchaseUnit.PIECE,
    val unitsPerPack: Int = 1,
    val purchaseUnitPrice: Double = 0.0,
    val lineTotal: Double = 0.0,
    val retailPrice: Double = 0.0,
    val category: String = "",
    val barcode: String = "",
    val isUncertain: Boolean = false,
    val uncertainReason: String = "",
    val confirmedByManager: Boolean = false,
    val isFromOcr: Boolean = false
) {
    val effectiveUnitsPerPack: Int
        get() = when (purchaseUnit) {
            PurchaseUnit.PIECE -> 1
            PurchaseUnit.DOZEN -> 12
            PurchaseUnit.CARTON -> unitsPerPack.coerceAtLeast(1)
        }

    val stockUnitsToAdd: Int
        get() = quantity.coerceAtLeast(0) * effectiveUnitsPerPack

    val wholesaleUnitCostExact: Double
        get() = if (effectiveUnitsPerPack > 0) {
            purchaseUnitPrice.coerceAtLeast(0.0) / effectiveUnitsPerPack.toDouble()
        } else {
            purchaseUnitPrice.coerceAtLeast(0.0)
        }

    /**
     * Wholesale cost per single piece.
     * When buying by dozen/carton, non-integer division is rounded to the nearest riyal.
     */
    val wholesaleUnitCost: Double
        get() = if (effectiveUnitsPerPack > 1) {
            round(wholesaleUnitCostExact).coerceAtLeast(0.0)
        } else {
            purchaseUnitPrice.coerceAtLeast(0.0)
        }

    val isCostRounded: Boolean
        get() = effectiveUnitsPerPack > 1 && abs(wholesaleUnitCostExact - wholesaleUnitCost) >= 0.005

    val effectiveLineTotal: Double
        get() = if (lineTotal > 0.0) lineTotal else (quantity.coerceAtLeast(0) * purchaseUnitPrice.coerceAtLeast(0.0))

    val unitProfit: Double
        get() = retailPrice - wholesaleUnitCost

    val originalPackPrice: Double
        get() = if (effectiveUnitsPerPack > 1) purchaseUnitPrice.coerceAtLeast(0.0) else 0.0

    val requiresReview: Boolean
        get() = isUncertain && !confirmedByManager
}

data class PurchaseInvoiceSavedLine(
    val name: String = "",
    val quantity: Int = 1,
    val purchaseUnit: String = PurchaseUnit.PIECE.storageKey,
    val purchaseUnitLabel: String = PurchaseUnit.PIECE.shortLabel,
    val unitsPerPack: Int = 1,
    val purchaseUnitPrice: Double = 0.0,
    val lineTotal: Double = 0.0,
    val wholesaleUnitCost: Double = 0.0,
    val retailPrice: Double = 0.0,
    val category: String = "",
    val addedUnits: Int = 1,
    val barcode: String = "",
    val matchedExisting: Boolean = false
)

data class PurchaseInvoiceRecord(
    val id: String = "",
    val supplierName: String = "",
    val invoiceDateMillis: Long = System.currentTimeMillis(),
    val entryMode: String = PurchaseInvoiceEntryMode.MANUAL.storageKey,
    val declaredTotal: Double = 0.0,
    val computedTotal: Double = 0.0,
    val totalMismatchConfirmed: Boolean = false,
    val imageBase64: String? = null,
    val itemsCount: Int = 0,
    val totalUnitsAdded: Int = 0,
    val items: List<PurchaseInvoiceSavedLine> = emptyList(),
    val createdByUid: String = "",
    val createdByName: String = "",
    val createdAtMillis: Long = System.currentTimeMillis()
) {
    val entryModeEnum: PurchaseInvoiceEntryMode
        get() = PurchaseInvoiceEntryMode.fromStorageKey(entryMode)

    val resolvedImageBase64: String?
        get() = imageBase64?.trim()?.takeIf { ProductEntity.isValidBase64Image(it) }

    val totalsMatched: Boolean
        get() = abs(declaredTotal - computedTotal) < 0.01
}

data class InvoiceTotalComparison(
    val declaredTotal: Double?,
    val itemsSum: Double,
    val difference: Double,
    val absDifference: Double,
    val isMatched: Boolean,
    val hasDeclaredTotal: Boolean
)

data class SubmitGateResult(
    val canSubmit: Boolean,
    val blockerMessage: String? = null
)

data class ParsedInvoiceOcrResult(
    val supplierName: String,
    val declaredTotal: Double?,
    val items: List<PurchaseInvoiceLineDraft>
)

data class PurchaseInvoiceImportResult(
    val invoiceId: String,
    val createdCount: Int,
    val updatedCount: Int,
    val totalUnitsAdded: Int
)

object PurchaseInvoiceCalculator {

    fun compareTotals(
        declaredTotal: Double?,
        items: List<PurchaseInvoiceLineDraft>
    ): InvoiceTotalComparison {
        val itemsSum = items.sumOf { it.effectiveLineTotal.coerceAtLeast(0.0) }
        if (declaredTotal == null || declaredTotal <= 0.0) {
            return InvoiceTotalComparison(
                declaredTotal = declaredTotal,
                itemsSum = itemsSum,
                difference = 0.0,
                absDifference = 0.0,
                isMatched = false,
                hasDeclaredTotal = false
            )
        }
        val diff = itemsSum - declaredTotal
        val absDiff = abs(diff)
        val matched = absDiff < 0.01
        return InvoiceTotalComparison(
            declaredTotal = declaredTotal,
            itemsSum = itemsSum,
            difference = if (matched) 0.0 else diff,
            absDifference = if (matched) 0.0 else absDiff,
            isMatched = matched,
            hasDeclaredTotal = true
        )
    }

    fun canSubmitAll(
        items: List<PurchaseInvoiceLineDraft>,
        comparison: InvoiceTotalComparison,
        totalMismatchConfirmed: Boolean
    ): SubmitGateResult {
        if (items.isEmpty()) {
            return SubmitGateResult(false, "أضف صنفًا واحدًا على الأقل من الفاتورة")
        }
        val unreviewedCount = items.count { it.requiresReview }
        if (unreviewedCount > 0) {
            return SubmitGateResult(
                false,
                "يوجد $unreviewedCount صنف غير مؤكد باللون الأصفر — يرجى مراجعته وتأكيده قبل الإضافة"
            )
        }
        val missingName = items.indexOfFirst { it.name.trim().isEmpty() }
        if (missingName >= 0) {
            return SubmitGateResult(false, "أدخل اسم الصنف رقم ${missingName + 1}")
        }
        val invalidQty = items.indexOfFirst { it.quantity <= 0 || it.effectiveUnitsPerPack <= 0 }
        if (invalidQty >= 0) {
            return SubmitGateResult(false, "تحقق من كمية ووحدة الصنف: ${items[invalidQty].name}")
        }
        val invalidPrice = items.indexOfFirst { it.purchaseUnitPrice <= 0.0 }
        if (invalidPrice >= 0) {
            return SubmitGateResult(false, "أدخل سعر الشراء للصنف: ${items[invalidPrice].name}")
        }
        val missingRetail = items.indexOfFirst { it.retailPrice <= 0.0 }
        if (missingRetail >= 0) {
            return SubmitGateResult(false, "أدخل سعر البيع للصنف: ${items[missingRetail].name}")
        }
        val missingCategory = items.indexOfFirst { it.category.trim().isEmpty() }
        if (missingCategory >= 0) {
            return SubmitGateResult(false, "اختر القسم للصنف: ${items[missingCategory].name}")
        }
        if (comparison.hasDeclaredTotal && !comparison.isMatched && !totalMismatchConfirmed) {
            return SubmitGateResult(
                false,
                "إجمالي الفاتورة غير مطابق لمجموع الأصناف (الفرق: ${FormatUtils.formatCurrency(comparison.absDifference)}) — صحح الأرقام أو أكد الإجمالي للمتابعة"
            )
        }
        return SubmitGateResult(true, null)
    }

    fun normalizeNameForMatch(raw: String): String =
        raw.trim().replace(Regex("\\s+"), " ").lowercase()

    fun findMatchingProduct(
        draft: PurchaseInvoiceLineDraft,
        existingProducts: List<ProductEntity>
    ): ProductEntity? {
        val cleanBarcode = draft.barcode.trim()
        if (cleanBarcode.isNotEmpty()) {
            val byBarcode = existingProducts.firstOrNull {
                it.barcode.trim().equals(cleanBarcode, ignoreCase = true)
            }
            if (byBarcode != null) return byBarcode
        }
        val cleanName = normalizeNameForMatch(draft.name)
        if (cleanName.isNotEmpty()) {
            return existingProducts.firstOrNull {
                normalizeNameForMatch(it.name) == cleanName
            }
        }
        return null
    }

    fun buildWholesaleFormulaExplanation(draft: PurchaseInvoiceLineDraft): String {
        val qty = draft.quantity.coerceAtLeast(0)
        val unitLabel = draft.purchaseUnit.shortLabel
        val pack = draft.effectiveUnitsPerPack
        val stockAdded = draft.stockUnitsToAdd
        val unitPriceStr = FormatUtils.formatNumber(draft.purchaseUnitPrice)
        val pieceCostStr = FormatUtils.formatNumber(draft.wholesaleUnitCost)
        return if (pack > 1) {
            val roundNote = if (draft.isCostRounded) " (مقرّب لأقرب ريال)" else ""
            "$qty $unitLabel × $pack = $stockAdded حبة • جملة الحبة: $unitPriceStr ÷ $pack = $pieceCostStr ر.ي$roundNote"
        } else {
            "$qty حبة • جملة الحبة: $pieceCostStr ر.ي"
        }
    }

    /**
     * Parses raw JSON returned by Gemini structured OCR into invoice drafts.
     * Automatically flags any item with low confidence, missing fields, or arithmetic mismatch.
     */
    fun parseOcrJson(
        rawJson: String,
        defaultCategory: String
    ): ParsedInvoiceOcrResult {
        val root = JSONObject(rawJson)
        val supplierName = root.optString("supplierName", "").trim().take(120)
        val declaredTotal = if (root.has("invoiceTotal") && !root.isNull("invoiceTotal")) {
            root.optDouble("invoiceTotal", -1.0).takeIf { it.isFinite() && it > 0.0 }
        } else {
            null
        }
        val itemsArray = root.optJSONArray("items")
        val parsedItems = mutableListOf<PurchaseInvoiceLineDraft>()
        if (itemsArray != null) {
            for (i in 0 until itemsArray.length()) {
                val obj = itemsArray.optJSONObject(i) ?: continue
                val name = obj.optString("name", "").trim().take(150)
                val qtyRaw = obj.optDouble("quantity", 0.0)
                val qty = if (qtyRaw.isFinite() && qtyRaw >= 1.0) round(qtyRaw).toInt() else 1
                val unit = PurchaseUnit.fromRaw(obj.optString("unit", "piece"))
                val unitsPerPackRaw = obj.optInt("unitsPerPack", unit.defaultUnitsPerPack)
                val unitsPerPack = when (unit) {
                    PurchaseUnit.PIECE -> 1
                    PurchaseUnit.DOZEN -> 12
                    PurchaseUnit.CARTON -> unitsPerPackRaw.coerceIn(1, 1000)
                }
                val unitPrice = obj.optDouble("unitPrice", 0.0).let {
                    if (it.isFinite() && it > 0.0) it else 0.0
                }
                val rawLineTotal = obj.optDouble("lineTotal", 0.0).let {
                    if (it.isFinite() && it > 0.0) it else 0.0
                }
                val effectiveLineTotal = when {
                    rawLineTotal > 0.0 -> rawLineTotal
                    unitPrice > 0.0 -> qty * unitPrice
                    else -> 0.0
                }
                val effectiveUnitPrice = when {
                    unitPrice > 0.0 -> unitPrice
                    rawLineTotal > 0.0 && qty > 0 -> rawLineTotal / qty
                    else -> 0.0
                }
                val barcode = obj.optString("barcode", "").trim().take(80)
                val aiUncertain = obj.optBoolean("isUncertain", false)
                val aiReason = obj.optString("uncertainReason", "").trim().take(160)

                val reasons = mutableListOf<String>()
                if (aiUncertain) {
                    reasons.add(aiReason.ifBlank { "القراءة غير واضحة وتحتاج مراجعة" })
                }
                if (name.isBlank()) {
                    reasons.add("اسم الصنف غير واضح")
                }
                if (!qtyRaw.isFinite() || qtyRaw <= 0.0 || abs(qtyRaw - qty) > 0.01) {
                    reasons.add("الكمية غير مؤكدة")
                }
                if (effectiveUnitPrice <= 0.0) {
                    reasons.add("سعر الوحدة غير واضح")
                }
                if (unitPrice > 0.0 && rawLineTotal > 0.0) {
                    val expectedTotal = qty * unitPrice
                    if (abs(expectedTotal - rawLineTotal) > maxOf(1.0, rawLineTotal * 0.02)) {
                        reasons.add(
                            "الإجمالي المكتوب (${FormatUtils.formatNumber(rawLineTotal)}) لا يطابق الكمية × السعر (${FormatUtils.formatNumber(expectedTotal)})"
                        )
                    }
                }
                val finalUncertain = reasons.isNotEmpty()
                parsedItems.add(
                    PurchaseInvoiceLineDraft(
                        name = name,
                        quantity = qty,
                        purchaseUnit = unit,
                        unitsPerPack = unitsPerPack,
                        purchaseUnitPrice = effectiveUnitPrice,
                        lineTotal = effectiveLineTotal,
                        retailPrice = 0.0,
                        category = defaultCategory.trim(),
                        barcode = barcode,
                        isUncertain = finalUncertain,
                        uncertainReason = reasons.distinct().joinToString(" • "),
                        confirmedByManager = false,
                        isFromOcr = true
                    )
                )
            }
        }
        return ParsedInvoiceOcrResult(
            supplierName = supplierName,
            declaredTotal = declaredTotal,
            items = parsedItems
        )
    }

    fun generateBatchBarcodes(
        lines: List<PurchaseInvoiceLineDraft>,
        existingProducts: List<ProductEntity>
    ): Map<String, String> {
        val used = existingProducts
            .map { it.barcode.trim() }
            .filter { it.isNotEmpty() }
            .toMutableSet()
        val result = linkedMapOf<String, String>()
        lines.forEach { line ->
            val matched = findMatchingProduct(line, existingProducts)
            val chosen = when {
                line.barcode.trim().isNotEmpty() -> line.barcode.trim()
                matched != null && matched.barcode.trim().isNotEmpty() -> matched.barcode.trim()
                else -> FormatUtils.generateUniqueBarcode(used)
            }
            used.add(chosen)
            result[line.id] = chosen
        }
        return result
    }
}
