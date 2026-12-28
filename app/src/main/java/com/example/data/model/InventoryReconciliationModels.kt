package com.example.data.model

import com.example.data.local.ProductEntity
import com.example.ui.util.FormatUtils
import kotlin.math.abs

enum class ReconciliationPeriodType(
    val storageKey: String,
    val arabicTitle: String,
    val adjustmentPrefix: String
) {
    MONTHLY("monthly", "مطابقة شهرية", "جرد شهري"),
    ANNUAL("annual", "مطابقة سنوية", "جرد سنوي");

    companion object {
        fun fromStorageKey(raw: String?): ReconciliationPeriodType =
            entries.firstOrNull { it.storageKey.equals(raw?.trim(), ignoreCase = true) } ?: MONTHLY
    }
}

enum class ReconciliationStatus(
    val storageKey: String,
    val arabicLabel: String
) {
    DRAFT("draft", "مسودة"),
    APPROVED("approved", "معتمد");

    companion object {
        fun fromStorageKey(raw: String?): ReconciliationStatus =
            entries.firstOrNull { it.storageKey.equals(raw?.trim(), ignoreCase = true) } ?: DRAFT
    }
}

data class ReconciliationLineItem(
    val productId: Long,
    val productDocId: String = "",
    val productName: String = "",
    val barcode: String = "",
    val categoryId: String = "",
    val categoryLabel: String = "",
    val systemQuantity: Int = 0,
    val actualQuantity: Int? = null,
    val unitCost: Double = 0.0
) {
    val isCounted: Boolean
        get() = actualQuantity != null

    /**
     * Difference = actual - system.
     * Negative means shortage (deficit), positive means surplus, 0 means matched.
     * Returns null if this item has not been counted yet.
     */
    val difference: Int?
        get() = actualQuantity?.let { it - systemQuantity }

    val differenceValue: Double
        get() = (difference ?: 0) * unitCost

    val systemCostValue: Double
        get() = systemQuantity * unitCost

    val hasDifference: Boolean
        get() = difference != null && difference != 0
}

/**
 * Strictly inventory-only summary (no cash, no debts, no sales, no expenses).
 */
data class ReconciliationSummary(
    val totalProductsCount: Int = 0,
    val countedProductsCount: Int = 0,
    val uncountedProductsCount: Int = 0,
    val totalInventoryCostValue: Double = 0.0,
    val shortageCount: Int = 0,
    val shortageValue: Double = 0.0,
    val surplusCount: Int = 0,
    val surplusValue: Double = 0.0,
    val matchedCount: Int = 0,
    val netDifferenceValue: Double = 0.0
)

data class InventoryReconciliationRecord(
    val id: String = "",
    val periodType: String = ReconciliationPeriodType.MONTHLY.storageKey,
    val year: Int = 2026,
    val month: Int = 1,
    val status: String = ReconciliationStatus.DRAFT.storageKey,
    val summary: ReconciliationSummary = ReconciliationSummary(),
    val items: List<ReconciliationLineItem> = emptyList(),
    val createdByUid: String = "",
    val createdByName: String = "",
    val updatedAtMillis: Long = System.currentTimeMillis(),
    val approvedByUid: String = "",
    val approvedByName: String = "",
    val approvedAtMillis: Long = 0L
) {
    val periodTypeEnum: ReconciliationPeriodType
        get() = ReconciliationPeriodType.fromStorageKey(periodType)

    val statusEnum: ReconciliationStatus
        get() = ReconciliationStatus.fromStorageKey(status)

    val isDraft: Boolean
        get() = statusEnum == ReconciliationStatus.DRAFT

    val isApproved: Boolean
        get() = statusEnum == ReconciliationStatus.APPROVED

    val periodLabel: String
        get() = InventoryReconciliationCalculator.formatPeriodLabel(periodTypeEnum, year, month)

    val adjustmentReason: String
        get() = InventoryReconciliationCalculator.formatAdjustmentReason(periodTypeEnum, year, month)
}

object InventoryReconciliationCalculator {

    private val ARABIC_MONTHS = listOf(
        "يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو",
        "يوليو", "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر"
    )

    fun arabicMonthName(month: Int): String =
        ARABIC_MONTHS.getOrElse((month - 1).coerceIn(0, 11)) { "يناير" }

    fun allArabicMonths(): List<Pair<Int, String>> =
        ARABIC_MONTHS.mapIndexed { idx, label -> (idx + 1) to label }

    fun buildDraftDocId(periodType: ReconciliationPeriodType, year: Int, month: Int): String =
        when (periodType) {
            ReconciliationPeriodType.MONTHLY -> "draft_monthly_${year}_${month.toString().padStart(2, '0')}"
            ReconciliationPeriodType.ANNUAL -> "draft_annual_$year"
        }

    fun formatPeriodLabel(periodType: ReconciliationPeriodType, year: Int, month: Int): String =
        when (periodType) {
            ReconciliationPeriodType.MONTHLY -> "${arabicMonthName(month)} $year"
            ReconciliationPeriodType.ANNUAL -> "سنة $year"
        }

    fun formatAdjustmentReason(periodType: ReconciliationPeriodType, year: Int, month: Int): String =
        when (periodType) {
            ReconciliationPeriodType.MONTHLY ->
                "${periodType.adjustmentPrefix} (${arabicMonthName(month)} $year)"
            ReconciliationPeriodType.ANNUAL ->
                "${periodType.adjustmentPrefix} ($year)"
        }

    fun buildLiveLines(
        products: List<ProductEntity>,
        shopCategories: List<ShopCategory>,
        actualCountsByProductId: Map<Long, Int>,
        productDocIds: Map<Long, String> = emptyMap()
    ): List<ReconciliationLineItem> {
        return products
            .sortedBy { it.name.lowercase() }
            .map { product ->
                val resolvedCategoryId = ShopCategoryMatcher.resolveProductCategoryId(
                    productCategoryId = product.categoryId,
                    productCategoryRaw = product.category,
                    shopCategories = shopCategories
                )
                val resolvedCategoryLabel = ShopCategoryMatcher.resolveProductCategoryLabel(
                    productCategoryId = product.categoryId,
                    productCategoryRaw = product.category,
                    shopCategories = shopCategories
                )
                ReconciliationLineItem(
                    productId = product.id,
                    productDocId = productDocIds[product.id].orEmpty().ifBlank { product.id.toString() },
                    productName = product.name,
                    barcode = product.barcode,
                    categoryId = resolvedCategoryId,
                    categoryLabel = resolvedCategoryLabel,
                    systemQuantity = product.stockQuantity.coerceAtLeast(0),
                    actualQuantity = actualCountsByProductId[product.id],
                    unitCost = product.wholesalePrice.coerceAtLeast(0.0)
                )
            }
    }

    fun summarize(lines: List<ReconciliationLineItem>): ReconciliationSummary {
        var counted = 0
        var uncounted = 0
        var totalCostValue = 0.0
        var shortageCount = 0
        var shortageValue = 0.0
        var surplusCount = 0
        var surplusValue = 0.0
        var matchedCount = 0

        lines.forEach { line ->
            totalCostValue += line.systemCostValue
            val diff = line.difference
            if (diff == null) {
                uncounted++
            } else {
                counted++
                when {
                    diff < 0 -> {
                        shortageCount++
                        shortageValue += diff * line.unitCost
                    }
                    diff > 0 -> {
                        surplusCount++
                        surplusValue += diff * line.unitCost
                    }
                    else -> matchedCount++
                }
            }
        }

        return ReconciliationSummary(
            totalProductsCount = lines.size,
            countedProductsCount = counted,
            uncountedProductsCount = uncounted,
            totalInventoryCostValue = totalCostValue,
            shortageCount = shortageCount,
            shortageValue = shortageValue,
            surplusCount = surplusCount,
            surplusValue = surplusValue,
            matchedCount = matchedCount,
            netDifferenceValue = shortageValue + surplusValue
        )
    }

    fun filterLines(
        lines: List<ReconciliationLineItem>,
        searchQuery: String,
        selectedCategoryId: String?,
        differencesOnly: Boolean
    ): List<ReconciliationLineItem> {
        val cleanQuery = searchQuery.trim()
        return lines.filter { line ->
            val matchesSearch = if (cleanQuery.isEmpty()) true else {
                line.productName.contains(cleanQuery, ignoreCase = true) ||
                    line.barcode.contains(cleanQuery, ignoreCase = true) ||
                    line.categoryLabel.contains(cleanQuery, ignoreCase = true)
            }
            val matchesCategory = selectedCategoryId == null || line.categoryId == selectedCategoryId
            val matchesDiff = !differencesOnly || line.hasDifference
            matchesSearch && matchesCategory && matchesDiff
        }
    }

    fun buildCsvContent(
        record: InventoryReconciliationRecord,
        shopName: String
    ): String {
        fun esc(value: String): String {
            val safe = if (value.isNotEmpty() && value[0] in charArrayOf('=', '+', '-', '@', '\t', '\r')) {
                "'$value"
            } else {
                value
            }
            val escaped = safe.replace("\"", "\"\"")
            return "\"$escaped\""
        }
        val sb = StringBuilder()
        // UTF-8 BOM so Microsoft Excel opens Arabic text correctly
        sb.append('\uFEFF')
        sb.appendLine("${esc("تقرير المطابقة والجرد")},${esc(shopName)}")
        sb.appendLine("${esc("النوع")},${esc(record.periodTypeEnum.arabicTitle)}")
        sb.appendLine("${esc("الفترة")},${esc(record.periodLabel)}")
        sb.appendLine("${esc("الحالة")},${esc(record.statusEnum.arabicLabel)}")
        if (record.isApproved) {
            sb.appendLine("${esc("معتمد بواسطة")},${esc(record.approvedByName)}")
            sb.appendLine("${esc("تاريخ الاعتماد")},${esc(FormatUtils.formatDateTime(record.approvedAtMillis))}")
        }
        sb.appendLine()
        sb.appendLine("${esc("ملخص الجرد")}")
        sb.appendLine("${esc("عدد الأصناف")},${record.summary.totalProductsCount}")
        sb.appendLine("${esc("قيمة المخزون بالتكلفة")},${FormatUtils.formatPlainDecimal(record.summary.totalInventoryCostValue)}")
        sb.appendLine("${esc("الأصناف الناقصة")},${record.summary.shortageCount},${esc("قيمة النقص")},${FormatUtils.formatPlainDecimal(record.summary.shortageValue)}")
        sb.appendLine("${esc("الأصناف الزائدة")},${record.summary.surplusCount},${esc("قيمة الزيادة")},${FormatUtils.formatPlainDecimal(record.summary.surplusValue)}")
        sb.appendLine("${esc("الأصناف المطابقة")},${record.summary.matchedCount}")
        sb.appendLine()
        sb.appendLine(
            listOf("المنتج", "الباركود", "القسم", "كمية النظام", "الكمية الفعلية", "الفرق", "سعر التكلفة", "قيمة الفرق")
                .joinToString(",") { esc(it) }
        )
        record.items.forEach { item ->
            val actualStr = item.actualQuantity?.toString() ?: ""
            val diffStr = item.difference?.let { if (it > 0) "+$it" else "$it" } ?: ""
            val diffValStr = if (item.difference != null) FormatUtils.formatPlainDecimal(item.differenceValue) else ""
            sb.appendLine(
                listOf(
                    esc(item.productName),
                    esc(item.barcode),
                    esc(item.categoryLabel),
                    item.systemQuantity.toString(),
                    actualStr,
                    diffStr,
                    FormatUtils.formatPlainDecimal(item.unitCost),
                    diffValStr
                ).joinToString(",")
            )
        }
        return sb.toString()
    }

    fun buildWhatsAppText(
        record: InventoryReconciliationRecord,
        shopName: String
    ): String {
        val s = record.summary
        return buildString {
            appendLine("📋 *${record.periodTypeEnum.arabicTitle} - ${record.periodLabel}*")
            if (shopName.isNotBlank()) appendLine("🏪 المتجر: $shopName")
            appendLine("📌 الحالة: ${record.statusEnum.arabicLabel}")
            appendLine("━━━━━━━━━━━━━━")
            appendLine("• عدد الأصناف: ${s.totalProductsCount} (تم عد: ${s.countedProductsCount})")
            appendLine("• قيمة المخزون بالتكلفة: ${FormatUtils.formatCurrency(s.totalInventoryCostValue)}")
            appendLine("• الأصناف الناقصة: ${s.shortageCount} (${FormatUtils.formatCurrency(s.shortageValue)})")
            appendLine("• الأصناف الزائدة: ${s.surplusCount} (+${FormatUtils.formatCurrency(abs(s.surplusValue))})")
            appendLine("• الأصناف المطابقة: ${s.matchedCount}")
            if (record.isApproved) {
                appendLine("━━━━━━━━━━━━━━")
                appendLine("✅ معتمد بواسطة: ${record.approvedByName}")
                appendLine("🕒 ${FormatUtils.formatDateTime(record.approvedAtMillis)}")
            }
            val diffs = record.items.filter { it.hasDifference }.take(10)
            if (diffs.isNotEmpty()) {
                appendLine("━━━━━━━━━━━━━━")
                appendLine("أبرز الفروقات:")
                diffs.forEach { item ->
                    val d = item.difference ?: 0
                    val sign = if (d > 0) "+" else ""
                    appendLine("- ${item.productName}: نظام ${item.systemQuantity} / فعلي ${item.actualQuantity} ($sign$d)")
                }
            }
        }.trim()
    }
}
