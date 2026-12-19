package com.example.data.model

import com.example.data.local.ProductEntity
import com.example.data.local.SaleEntity
import java.util.Calendar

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
    val lastSoldAt: Long
)

data class SoldProductsReport(
    val items: List<SoldProductSummary> = emptyList(),
    val totalQuantitySold: Int = 0,
    val totalSalesAmount: Double = 0.0,
    val totalProfit: Double = 0.0
)

object SoldProductsCalculator {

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
        var lastSoldAt: Long = 0L
    )

    fun calculate(
        sales: List<SaleEntity>,
        products: List<ProductEntity>,
        period: SoldPeriodFilter,
        searchQuery: String,
        nowMillis: Long = System.currentTimeMillis()
    ): SoldProductsReport {
        val productsById = products.associateBy { it.id }
        val periodStart = period.startMillis(nowMillis)
        val filteredSales = if (periodStart > 0L) {
            sales.filter { it.soldAt >= periodStart }
        } else {
            sales
        }

        val grouped = linkedMapOf<String, MutableAccumulator>()

        for (sale in filteredSales) {
            if (sale.quantitySold == 0) continue

            val matchedProduct = if (sale.productId > 0L) productsById[sale.productId] else null
            val groupKey = if (sale.productId > 0L) {
                "id:${sale.productId}"
            } else {
                "name:${sale.productName.trim().lowercase()}"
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
                    lastSoldAt = acc.lastSoldAt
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
