package com.example.data.model

import com.example.data.local.DebtPaymentEntity
import com.example.data.local.InvoiceWithItems
import com.example.data.local.ProductEntity
import com.example.data.local.SaleEntity
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

enum class ReportPeriodMode(val arabicLabel: String) {
    DAILY("يومي (آخر 7 أيام)"),
    MONTHLY("شهري (آخر 6 أشهر)")
}

enum class ProfitLogFilter(val arabicLabel: String) {
    ALL("الكل"),
    TODAY("اليوم"),
    THIS_MONTH("هذا الشهر")
}

data class FinancialPeriodBucket(
    val key: String,
    val shortLabel: String,
    val fullLabel: String,
    val revenue: Double,
    val cost: Double,
    val profit: Double,
    val salesCount: Int,
    val unitsSold: Int
) {
    val marginPercent: Double
        get() = if (revenue > 0.0) (profit / revenue) * 100.0 else 0.0
}

data class CategorySalesMetric(
    val category: ProductCategory,
    val revenue: Double,
    val cost: Double,
    val profit: Double,
    val unitsSold: Int,
    val sharePercent: Double
) {
    val marginPercent: Double
        get() = if (revenue > 0.0) (profit / revenue) * 100.0 else 0.0
}

data class TopProductMetric(
    val productId: Long,
    val productName: String,
    val revenue: Double,
    val cost: Double,
    val profit: Double,
    val unitsSold: Int
) {
    val marginPercent: Double
        get() = if (revenue > 0.0) (profit / revenue) * 100.0 else 0.0
}

data class PaymentCollectionMetric(
    val method: DebtPaymentMethod,
    val totalAmount: Double,
    val count: Int
)

/**
 * Detailed breakdown of a single sale's profit math so the store owner can clearly see
 * wholesale cost, retail gross, discount impact, unit profit, net profit, and margin %.
 */
data class ProfitOperationDetail(
    val saleId: Long,
    val productName: String,
    val quantitySold: Int,
    val unitWholesalePrice: Double,
    val unitRetailPrice: Double,
    val totalWholesaleCost: Double,
    val grossRetailAmount: Double,
    val discountAmount: Double,
    val netSaleAmount: Double,
    val unitProfit: Double,
    val netProfit: Double,
    val marginPercent: Double,
    val cashierName: String,
    val soldAt: Long
)

data class FinancialReportSnapshot(
    val todayRevenue: Double = 0.0,
    val todayCost: Double = 0.0,
    val todayProfit: Double = 0.0,
    val todaySalesCount: Int = 0,
    val todayUnitsSold: Int = 0,
    val thisMonthRevenue: Double = 0.0,
    val thisMonthCost: Double = 0.0,
    val thisMonthProfit: Double = 0.0,
    val thisMonthSalesCount: Int = 0,
    val thisMonthUnitsSold: Int = 0,
    val allTimeRevenue: Double = 0.0,
    val allTimeGrossRetail: Double = 0.0,
    val allTimeCost: Double = 0.0,
    val allTimeDiscounts: Double = 0.0,
    val allTimeProfit: Double = 0.0,
    val allTimeSalesCount: Int = 0,
    val allTimeUnitsSold: Int = 0,
    val averageProfitPerSale: Double = 0.0,
    val profitMarginPercent: Double = 0.0,
    val markupOverCostPercent: Double = 0.0,
    val cashInvoicesTotal: Double = 0.0,
    val creditInvoicesTotal: Double = 0.0,
    val dailyBuckets: List<FinancialPeriodBucket> = emptyList(),
    val monthlyBuckets: List<FinancialPeriodBucket> = emptyList(),
    val categoryBreakdown: List<CategorySalesMetric> = emptyList(),
    val topProducts: List<TopProductMetric> = emptyList(),
    val paymentCollections: List<PaymentCollectionMetric> = emptyList(),
    val profitOperations: List<ProfitOperationDetail> = emptyList()
)

object FinancialReportCalculator {

    private val arabicLocale = Locale("ar", "YE")

    fun calculate(
        sales: List<SaleEntity>,
        products: List<ProductEntity>,
        invoices: List<InvoiceWithItems>,
        debtPayments: List<DebtPaymentEntity>,
        nowMillis: Long = System.currentTimeMillis(),
        saleReturns: List<SaleReturnRecord> = emptyList()
    ): FinancialReportSnapshot {
        val productsById = products.associateBy { it.id }

        val todayCal = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val startOfToday = todayCal.timeInMillis

        val monthCal = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val startOfMonth = monthCal.timeInMillis

        val todaySales = sales.filter { it.soldAt >= startOfToday }
        val thisMonthSales = sales.filter { it.soldAt >= startOfMonth }

        val activeReturns = saleReturns.filter { it.isActive }
        val todayReturns = activeReturns.filter { it.createdAtMillis >= startOfToday }
        val thisMonthReturns = activeReturns.filter { it.createdAtMillis >= startOfMonth }

        val allTimeReturnedRev = activeReturns.sumOf { it.totalReturnAmount }
        val allTimeReturnedProfit = activeReturns.sumOf { it.totalProfitImpact }
        val todayReturnedRev = todayReturns.sumOf { it.totalReturnAmount }
        val todayReturnedProfit = todayReturns.sumOf { it.totalProfitImpact }
        val monthReturnedRev = thisMonthReturns.sumOf { it.totalReturnAmount }
        val monthReturnedProfit = thisMonthReturns.sumOf { it.totalProfitImpact }

        val allTimeRevenue = (sales.sumOf { it.totalAmount } - allTimeReturnedRev).coerceAtLeast(0.0)
        val allTimeCost = sales.sumOf { it.unitWholesalePrice * it.quantitySold }
        val allTimeGrossRetail = sales.sumOf { it.unitRetailPrice * it.quantitySold }
        val allTimeDiscounts = (allTimeGrossRetail - sales.sumOf { it.totalAmount }).coerceAtLeast(0.0)
        val allTimeProfit = sales.sumOf { it.totalProfit } - allTimeReturnedProfit

        val profitMarginPercent = if (allTimeRevenue > 0.0) {
            (allTimeProfit / allTimeRevenue) * 100.0
        } else {
            0.0
        }
        val markupOverCostPercent = if (allTimeCost > 0.0) {
            (allTimeProfit / allTimeCost) * 100.0
        } else {
            0.0
        }
        val averageProfitPerSale = if (sales.isNotEmpty()) {
            allTimeProfit / sales.size
        } else {
            0.0
        }

        val dailyBuckets = buildDailyBuckets(sales, nowMillis, days = 7)
        val monthlyBuckets = buildMonthlyBuckets(sales, nowMillis, months = 6)

        val categoryBreakdown = buildCategoryBreakdown(sales, productsById)
        val topProducts = buildTopProducts(sales)
        val paymentCollections = buildPaymentCollections(debtPayments)
        val profitOperations = buildProfitOperations(sales)

        val cashInvoicesTotal = invoices
            .filter { it.invoice.paymentMethod != "DEBT" && it.invoice.paymentMethod != "CREDIT" }
            .sumOf { it.invoice.totalAmount }
        val creditInvoicesTotal = invoices
            .filter { it.invoice.paymentMethod == "DEBT" || it.invoice.paymentMethod == "CREDIT" }
            .sumOf { it.invoice.totalAmount }

        return FinancialReportSnapshot(
            todayRevenue = (todaySales.sumOf { it.totalAmount } - todayReturnedRev).coerceAtLeast(0.0),
            todayCost = todaySales.sumOf { it.unitWholesalePrice * it.quantitySold },
            todayProfit = todaySales.sumOf { it.totalProfit } - todayReturnedProfit,
            todaySalesCount = todaySales.size,
            todayUnitsSold = todaySales.sumOf { it.quantitySold },
            thisMonthRevenue = (thisMonthSales.sumOf { it.totalAmount } - monthReturnedRev).coerceAtLeast(0.0),
            thisMonthCost = thisMonthSales.sumOf { it.unitWholesalePrice * it.quantitySold },
            thisMonthProfit = thisMonthSales.sumOf { it.totalProfit } - monthReturnedProfit,
            thisMonthSalesCount = thisMonthSales.size,
            thisMonthUnitsSold = thisMonthSales.sumOf { it.quantitySold },
            allTimeRevenue = allTimeRevenue,
            allTimeGrossRetail = allTimeGrossRetail,
            allTimeCost = allTimeCost,
            allTimeDiscounts = allTimeDiscounts,
            allTimeProfit = allTimeProfit,
            allTimeSalesCount = sales.size,
            allTimeUnitsSold = sales.sumOf { it.quantitySold },
            averageProfitPerSale = averageProfitPerSale,
            profitMarginPercent = profitMarginPercent,
            markupOverCostPercent = markupOverCostPercent,
            cashInvoicesTotal = cashInvoicesTotal,
            creditInvoicesTotal = creditInvoicesTotal,
            dailyBuckets = dailyBuckets,
            monthlyBuckets = monthlyBuckets,
            categoryBreakdown = categoryBreakdown,
            topProducts = topProducts,
            paymentCollections = paymentCollections,
            profitOperations = profitOperations
        )
    }

    private fun buildProfitOperations(sales: List<SaleEntity>): List<ProfitOperationDetail> {
        return sales
            .sortedByDescending { it.soldAt }
            .map { sale ->
                val totalCost = sale.unitWholesalePrice * sale.quantitySold
                val grossRetail = sale.unitRetailPrice * sale.quantitySold
                val discount = (grossRetail - sale.totalAmount).coerceAtLeast(0.0)
                val unitProfit = if (sale.quantitySold > 0) {
                    sale.totalProfit / sale.quantitySold
                } else {
                    sale.unitRetailPrice - sale.unitWholesalePrice
                }
                val margin = if (sale.totalAmount > 0.0) {
                    (sale.totalProfit / sale.totalAmount) * 100.0
                } else {
                    0.0
                }
                ProfitOperationDetail(
                    saleId = sale.id,
                    productName = sale.productName,
                    quantitySold = sale.quantitySold,
                    unitWholesalePrice = sale.unitWholesalePrice,
                    unitRetailPrice = sale.unitRetailPrice,
                    totalWholesaleCost = totalCost,
                    grossRetailAmount = grossRetail,
                    discountAmount = discount,
                    netSaleAmount = sale.totalAmount,
                    unitProfit = unitProfit,
                    netProfit = sale.totalProfit,
                    marginPercent = margin,
                    cashierName = sale.cashierName,
                    soldAt = sale.soldAt
                )
            }
    }

    private fun buildDailyBuckets(
        sales: List<SaleEntity>,
        nowMillis: Long,
        days: Int
    ): List<FinancialPeriodBucket> {
        val keyFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val shortFormat = SimpleDateFormat("dd/MM", Locale.US)
        val fullFormat = SimpleDateFormat("EEE dd/MM", arabicLocale)

        val grouped = sales.groupBy { keyFormat.format(Date(it.soldAt)) }

        return (days - 1 downTo 0).map { offset ->
            val cal = Calendar.getInstance().apply {
                timeInMillis = nowMillis
                add(Calendar.DAY_OF_YEAR, -offset)
            }
            val date = cal.time
            val key = keyFormat.format(date)
            val daySales = grouped[key].orEmpty()
            FinancialPeriodBucket(
                key = key,
                shortLabel = if (offset == 0) "اليوم" else shortFormat.format(date),
                fullLabel = if (offset == 0) "اليوم (${shortFormat.format(date)})" else fullFormat.format(date),
                revenue = daySales.sumOf { it.totalAmount },
                cost = daySales.sumOf { it.unitWholesalePrice * it.quantitySold },
                profit = daySales.sumOf { it.totalProfit },
                salesCount = daySales.size,
                unitsSold = daySales.sumOf { it.quantitySold }
            )
        }
    }

    private fun buildMonthlyBuckets(
        sales: List<SaleEntity>,
        nowMillis: Long,
        months: Int
    ): List<FinancialPeriodBucket> {
        val keyFormat = SimpleDateFormat("yyyy-MM", Locale.US)
        val fullFormat = SimpleDateFormat("MMMM yyyy", arabicLocale)

        val grouped = sales.groupBy { keyFormat.format(Date(it.soldAt)) }

        return (months - 1 downTo 0).map { offset ->
            val cal = Calendar.getInstance().apply {
                timeInMillis = nowMillis
                set(Calendar.DAY_OF_MONTH, 1)
                add(Calendar.MONTH, -offset)
            }
            val date = cal.time
            val key = keyFormat.format(date)
            val monthSales = grouped[key].orEmpty()
            val shortName = arabicMonthName(cal.get(Calendar.MONTH))
            FinancialPeriodBucket(
                key = key,
                shortLabel = shortName,
                fullLabel = fullFormat.format(date),
                revenue = monthSales.sumOf { it.totalAmount },
                cost = monthSales.sumOf { it.unitWholesalePrice * it.quantitySold },
                profit = monthSales.sumOf { it.totalProfit },
                salesCount = monthSales.size,
                unitsSold = monthSales.sumOf { it.quantitySold }
            )
        }
    }

    private fun buildCategoryBreakdown(
        sales: List<SaleEntity>,
        productsById: Map<Long, ProductEntity>
    ): List<CategorySalesMetric> {
        if (sales.isEmpty()) return emptyList()
        val totalRevenue = sales.sumOf { it.totalAmount }.coerceAtLeast(1.0)
        return sales
            .groupBy { sale ->
                productsById[sale.productId]?.categoryEnum ?: ProductCategory.STATIONERY
            }
            .map { (category, catSales) ->
                val revenue = catSales.sumOf { it.totalAmount }
                CategorySalesMetric(
                    category = category,
                    revenue = revenue,
                    cost = catSales.sumOf { it.unitWholesalePrice * it.quantitySold },
                    profit = catSales.sumOf { it.totalProfit },
                    unitsSold = catSales.sumOf { it.quantitySold },
                    sharePercent = (revenue / totalRevenue) * 100.0
                )
            }
            .sortedByDescending { it.revenue }
    }

    private fun buildTopProducts(sales: List<SaleEntity>): List<TopProductMetric> {
        return sales
            .groupBy { it.productId to it.productName }
            .map { (key, productSales) ->
                TopProductMetric(
                    productId = key.first,
                    productName = key.second,
                    revenue = productSales.sumOf { it.totalAmount },
                    cost = productSales.sumOf { it.unitWholesalePrice * it.quantitySold },
                    profit = productSales.sumOf { it.totalProfit },
                    unitsSold = productSales.sumOf { it.quantitySold }
                )
            }
            .sortedByDescending { it.profit }
            .take(5)
    }

    private fun buildPaymentCollections(
        debtPayments: List<DebtPaymentEntity>
    ): List<PaymentCollectionMetric> {
        if (debtPayments.isEmpty()) return emptyList()
        return debtPayments
            .groupBy { DebtPaymentMethod.fromStorageKey(it.paymentMethod) }
            .map { (method, list) ->
                PaymentCollectionMetric(
                    method = method,
                    totalAmount = list.sumOf { it.amountPaid },
                    count = list.size
                )
            }
            .sortedByDescending { it.totalAmount }
    }

    private fun arabicMonthName(monthIndex: Int): String {
        return when (monthIndex) {
            Calendar.JANUARY -> "يناير"
            Calendar.FEBRUARY -> "فبراير"
            Calendar.MARCH -> "مارس"
            Calendar.APRIL -> "أبريل"
            Calendar.MAY -> "مايو"
            Calendar.JUNE -> "يونيو"
            Calendar.JULY -> "يوليو"
            Calendar.AUGUST -> "أغسطس"
            Calendar.SEPTEMBER -> "سبتمبر"
            Calendar.OCTOBER -> "أكتوبر"
            Calendar.NOVEMBER -> "نوفمبر"
            Calendar.DECEMBER -> "ديسمبر"
            else -> ""
        }
    }
}
