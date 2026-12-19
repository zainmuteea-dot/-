package com.example.data.model

import com.example.data.local.ProductEntity
import com.example.data.local.SaleEntity
import java.util.Calendar
import java.util.Locale

enum class SoldScreenTab(val arabicLabel: String) {
    SOLD("الأصناف المباعة"),
    REMAINING("الأصناف المتبقية")
}

enum class SoldPeriodFilter(val arabicLabel: String) {
    TODAY("اليوم"),
    THIS_WEEK("هذا الأسبوع"),
    THIS_MONTH("هذا الشهر"),
    ALL("الكل");

    fun startMillis(nowMillis: Long): Long = when (this) {
        TODAY -> Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        THIS_WEEK -> Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            add(Calendar.DAY_OF_YEAR, -6)
        }.timeInMillis

        THIS_MONTH -> Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        ALL -> 0L
    }
}

data class CashierFilterOption(
    val key: String,
    val displayName: String,
    val isCurrentUser: Boolean = false
)

data class CashierSaleBreakdown(
    val cashierKey: String,
    val displayName: String,
    val quantitySold: Int,
    val isOtherCashierGroup: Boolean = false
)

data class SoldProductSummary(
    val productId: Long,
    val productName: String,
    val category: String,
    val categoryLabel: String,
    val barcode: String,
    val imageSource: String?,
    val imageVersion: Long,
    val quantitySold: Int,
    val remainingStock: Int,
    val retailPrice: Double,
    val wholesalePrice: Double,
    val unitProfit: Double,
    val totalSalesAmount: Double,
    val totalProfit: Double,
    val lastSoldAt: Long,
    val cashierBreakdown: List<CashierSaleBreakdown> = emptyList(),
    val sales: List<SaleEntity> = emptyList()
)

data class SoldProductsReport(
    val items: List<SoldProductSummary> = emptyList(),
    val totalQuantitySold: Int = 0,
    val totalSalesAmount: Double = 0.0,
    val totalProfit: Double = 0.0
)

data class RemainingProductSummary(
    val productId: Long,
    val productName: String,
    val category: String,
    val categoryLabel: String,
    val barcode: String,
    val imageSource: String?,
    val imageVersion: Long,
    val stockQuantity: Int,
    val retailPrice: Double,
    val wholesalePrice: Double,
    val unitProfit: Double,
    val remainingWholesaleValue: Double,
    val isOutOfStock: Boolean
)

data class RemainingProductsReport(
    val items: List<RemainingProductSummary> = emptyList(),
    val inStockProductCount: Int = 0,
    val outOfStockProductCount: Int = 0,
    val totalRemainingQuantity: Int = 0,
    val totalRemainingWholesaleValue: Double = 0.0
)

object SoldProductsCalculator {

    private const val OTHER_CASHIERS_KEY = "__other_cashiers__"
    private const val OTHER_CASHIERS_LABEL = "بقية الكاشيرين"

    /**
     * Extracts a clean human-friendly display name from seller labels such as:
     * - "الكاشير (أحمد)" -> "أحمد"
     * - "المدير (زين)" -> "زين (المدير)"
     * - "أحمد الكاشير" -> "أحمد الكاشير"
     * - "" -> "غير محدد"
     */
    fun formatCashierDisplayName(rawName: String): String {
        val trimmed = rawName.trim()
        if (trimmed.isEmpty()) return "غير محدد"
        val parenStart = trimmed.indexOf('(')
        val parenEnd = trimmed.lastIndexOf(')')
        if (parenStart >= 0 && parenEnd > parenStart) {
            val rolePrefix = trimmed.substring(0, parenStart).trim()
            val innerName = trimmed.substring(parenStart + 1, parenEnd).trim()
            if (innerName.isNotEmpty()) {
                return if (rolePrefix.contains("المدير")) "$innerName (المدير)" else innerName
            }
        }
        return trimmed
    }

    /**
     * Normalized matching key so "الكاشير (أحمد)" and "أحمد" resolve consistently.
     */
    fun normalizeCashierKey(rawName: String): String {
        val trimmed = rawName.trim()
        if (trimmed.isEmpty()) return "غير محدد"
        val parenStart = trimmed.indexOf('(')
        val parenEnd = trimmed.lastIndexOf(')')
        val extracted = if (parenStart >= 0 && parenEnd > parenStart) {
            trimmed.substring(parenStart + 1, parenEnd).trim()
        } else {
            trimmed
        }
        return extracted.lowercase(Locale.ROOT).ifBlank { trimmed.lowercase(Locale.ROOT) }
    }

    fun buildCashierFilterOptions(
        sales: List<SaleEntity>,
        isManager: Boolean,
        currentUserDisplayName: String,
        currentUserSellerLabel: String
    ): List<CashierFilterOption> {
        val currentNameClean = currentUserDisplayName.trim().ifBlank {
            formatCashierDisplayName(currentUserSellerLabel)
        }
        val currentKey = normalizeCashierKey(currentNameClean)

        if (!isManager) {
            return listOf(
                CashierFilterOption(
                    key = currentKey,
                    displayName = currentNameClean,
                    isCurrentUser = true
                )
            )
        }

        val optionsByKey = linkedMapOf<String, CashierFilterOption>()
        for (sale in sales) {
            if (sale.quantitySold == 0) continue
            val key = normalizeCashierKey(sale.cashierName)
            if (key !in optionsByKey) {
                optionsByKey[key] = CashierFilterOption(
                    key = key,
                    displayName = formatCashierDisplayName(sale.cashierName),
                    isCurrentUser = key == currentKey
                )
            }
        }
        return optionsByKey.values.sortedBy { it.displayName }
    }

    private class MutableAccumulator(
        val productId: Long,
        var productName: String,
        var category: String,
        var categoryLabel: String,
        var barcode: String,
        var imageSource: String?,
        var imageVersion: Long,
        var remainingStock: Int,
        var retailPriceSum: Double = 0.0,
        var wholesalePriceSum: Double = 0.0,
        var positiveQtyWeight: Int = 0,
        var quantitySold: Int = 0,
        var totalSalesAmount: Double = 0.0,
        var totalProfit: Double = 0.0,
        var lastSoldAt: Long = 0L,
        val qtyByCashierKey: LinkedHashMap<String, Int> = linkedMapOf(),
        val displayByCashierKey: LinkedHashMap<String, String> = linkedMapOf(),
        val sales: MutableList<SaleEntity> = mutableListOf()
    )

    fun calculate(
        sales: List<SaleEntity>,
        products: List<ProductEntity>,
        period: SoldPeriodFilter,
        searchQuery: String,
        nowMillis: Long = System.currentTimeMillis(),
        cashierFilterKey: String? = null,
        isManager: Boolean = true,
        currentCashierKey: String? = null
    ): SoldProductsReport {
        val productsById = products.associateBy { it.id }
        val periodStart = period.startMillis(nowMillis)
        val filteredSales = sales.filter { sale ->
            val matchesPeriod = periodStart <= 0L || sale.soldAt >= periodStart
            val matchesCashier = cashierFilterKey == null ||
                normalizeCashierKey(sale.cashierName) == cashierFilterKey
            matchesPeriod && matchesCashier
        }

        val grouped = linkedMapOf<String, MutableAccumulator>()

        for (sale in filteredSales) {
            if (sale.quantitySold == 0) continue

            val matchedProduct = if (sale.productId > 0L) productsById[sale.productId] else null
            val groupKey = if (sale.productId > 0L) {
                "id:${sale.productId}"
            } else {
                "name:${sale.productName.trim().lowercase(Locale.ROOT)}"
            }

            val acc = grouped.getOrPut(groupKey) {
                val baseName = matchedProduct?.name
                    ?: sale.productName.substringBefore(" (باكت").trim().ifBlank { sale.productName }
                MutableAccumulator(
                    productId = sale.productId,
                    productName = baseName,
                    category = matchedProduct?.category ?: ProductCategory.STATIONERY.storageKey,
                    categoryLabel = matchedProduct?.categoryDisplayLabel ?: ProductCategory.STATIONERY.arabicLabel,
                    barcode = matchedProduct?.barcode.orEmpty(),
                    imageSource = matchedProduct?.resolvedDisplayImage,
                    imageVersion = matchedProduct?.updatedAt ?: 0L,
                    remainingStock = matchedProduct?.stockQuantity ?: 0
                )
            }

            // Net sold quantity, amount & profit — negative reversal/return entries subtract automatically.
            acc.quantitySold += sale.quantitySold
            acc.totalSalesAmount += sale.totalAmount
            acc.totalProfit += sale.totalProfit
            acc.sales += sale

            val rawKey = normalizeCashierKey(sale.cashierName)
            val isSelf = !currentCashierKey.isNullOrBlank() && rawKey == currentCashierKey
            val bucketKey = if (isManager || isSelf) rawKey else OTHER_CASHIERS_KEY
            val bucketDisplay = if (isManager || isSelf) {
                formatCashierDisplayName(sale.cashierName)
            } else {
                OTHER_CASHIERS_LABEL
            }
            acc.qtyByCashierKey[bucketKey] = (acc.qtyByCashierKey[bucketKey] ?: 0) + sale.quantitySold
            if (bucketKey !in acc.displayByCashierKey) {
                acc.displayByCashierKey[bucketKey] = bucketDisplay
            }

            if (sale.quantitySold > 0) {
                acc.retailPriceSum += sale.unitRetailPrice * sale.quantitySold
                acc.wholesalePriceSum += sale.unitWholesalePrice * sale.quantitySold
                acc.positiveQtyWeight += sale.quantitySold
            }
            if (sale.soldAt > acc.lastSoldAt) {
                acc.lastSoldAt = sale.soldAt
            }
        }

        val query = searchQuery.trim()
        val summaries = grouped.values
            .filter { it.quantitySold > 0 }
            .map { acc ->
                val product = if (acc.productId > 0L) productsById[acc.productId] else null
                val effectiveWholesale = when {
                    product != null && product.wholesalePrice > 0.0 -> product.wholesalePrice
                    product != null && product.wholesaleSalePrice > 0.0 -> product.wholesaleSalePrice
                    acc.positiveQtyWeight > 0 -> acc.wholesalePriceSum / acc.positiveQtyWeight
                    else -> 0.0
                }
                val effectiveRetail = when {
                    product != null && product.retailPrice > 0.0 -> product.retailPrice
                    acc.positiveQtyWeight > 0 -> acc.retailPriceSum / acc.positiveQtyWeight
                    acc.quantitySold > 0 -> acc.totalSalesAmount / acc.quantitySold
                    else -> 0.0
                }
                val unitProfit = effectiveRetail - effectiveWholesale

                val breakdown = acc.qtyByCashierKey.entries
                    .filter { it.value > 0 }
                    .map { (key, qty) ->
                        CashierSaleBreakdown(
                            cashierKey = key,
                            displayName = acc.displayByCashierKey[key] ?: key,
                            quantitySold = qty,
                            isOtherCashierGroup = key == OTHER_CASHIERS_KEY
                        )
                    }
                    .sortedWith(
                        compareBy<CashierSaleBreakdown> { it.isOtherCashierGroup }
                            .thenByDescending { it.quantitySold }
                            .thenBy { it.displayName }
                    )

                SoldProductSummary(
                    productId = acc.productId,
                    productName = acc.productName,
                    category = acc.category,
                    categoryLabel = acc.categoryLabel,
                    barcode = acc.barcode,
                    imageSource = acc.imageSource,
                    imageVersion = acc.imageVersion,
                    quantitySold = acc.quantitySold,
                    remainingStock = acc.remainingStock,
                    retailPrice = effectiveRetail,
                    wholesalePrice = effectiveWholesale,
                    unitProfit = unitProfit,
                    totalSalesAmount = acc.totalSalesAmount,
                    totalProfit = acc.totalProfit,
                    lastSoldAt = acc.lastSoldAt,
                    cashierBreakdown = breakdown,
                    sales = acc.sales.sortedByDescending { it.soldAt }
                )
            }
            .filter { item ->
                if (query.isEmpty()) true else {
                    item.productName.contains(query, ignoreCase = true) ||
                        item.barcode.contains(query, ignoreCase = true) ||
                        item.categoryLabel.contains(query, ignoreCase = true)
                }
            }
            .sortedWith(
                compareByDescending<SoldProductSummary> { it.quantitySold }
                    .thenByDescending { it.totalSalesAmount }
            )

        return SoldProductsReport(
            items = summaries,
            totalQuantitySold = summaries.sumOf { it.quantitySold },
            totalSalesAmount = summaries.sumOf { it.totalSalesAmount },
            totalProfit = summaries.sumOf { it.totalProfit }
        )
    }
}

object RemainingProductsCalculator {

    fun calculate(
        products: List<ProductEntity>,
        searchQuery: String,
        includeOutOfStock: Boolean
    ): RemainingProductsReport {
        val query = searchQuery.trim()
        val matchingProducts = products.filter { product ->
            if (query.isEmpty()) true else {
                product.name.contains(query, ignoreCase = true) ||
                    product.barcode.contains(query, ignoreCase = true) ||
                    product.categoryDisplayLabel.contains(query, ignoreCase = true)
            }
        }

        val mapped = matchingProducts.map { product ->
            val effectiveWholesale = when {
                product.wholesalePrice > 0.0 -> product.wholesalePrice
                product.wholesaleSalePrice > 0.0 -> product.wholesaleSalePrice
                else -> 0.0
            }
            val safeStock = product.stockQuantity.coerceAtLeast(0)
            RemainingProductSummary(
                productId = product.id,
                productName = product.name,
                category = product.category,
                categoryLabel = product.categoryDisplayLabel,
                barcode = product.barcode,
                imageSource = product.resolvedDisplayImage,
                imageVersion = product.updatedAt,
                stockQuantity = safeStock,
                retailPrice = product.retailPrice,
                wholesalePrice = effectiveWholesale,
                unitProfit = product.retailPrice - effectiveWholesale,
                remainingWholesaleValue = safeStock * effectiveWholesale,
                isOutOfStock = safeStock <= 0
            )
        }

        val inStock = mapped
            .filter { !it.isOutOfStock }
            .sortedWith(
                compareBy<RemainingProductSummary> { it.stockQuantity }
                    .thenBy { it.productName }
            )

        val outOfStock = mapped
            .filter { it.isOutOfStock }
            .sortedBy { it.productName }

        val displayed = if (includeOutOfStock) inStock + outOfStock else inStock

        return RemainingProductsReport(
            items = displayed,
            inStockProductCount = inStock.size,
            outOfStockProductCount = outOfStock.size,
            totalRemainingQuantity = inStock.sumOf { it.stockQuantity },
            totalRemainingWholesaleValue = inStock.sumOf { it.remainingWholesaleValue }
        )
    }
}
