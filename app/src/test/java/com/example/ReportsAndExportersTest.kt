package com.example

import com.example.data.local.DebtEntity
import com.example.data.local.ProductEntity
import com.example.data.local.SaleEntity
import com.example.data.model.AccountStatementEntry
import com.example.data.model.AccountStatementSummary
import com.example.data.model.DebtReminderHelper
import com.example.data.model.FinancialReportCalculator
import com.example.data.model.LedgerDirection
import com.example.data.model.ProductCategory
import com.example.data.model.RemainingProductSummary
import com.example.data.model.RemainingProductsReport
import com.example.data.model.SaleReturnRecord
import com.example.data.model.SaleReturnStatus
import com.example.data.model.SoldProductSummary
import com.example.data.model.SoldProductsReport
import com.example.data.model.StatementPeriodFilter
import com.example.data.model.StatementScope
import com.example.ui.util.AccountStatementExporter
import com.example.ui.util.SoldProductsExporter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class ReportsAndExportersTest {

    private fun timeAt(year: Int, monthZeroBased: Int, day: Int, hour: Int = 12): Long =
        Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, monthZeroBased)
            set(Calendar.DAY_OF_MONTH, day)
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

    private fun sampleProduct(id: Long = 1L, name: String = "دفتر عربي") = ProductEntity(
        id = id,
        name = name,
        category = ProductCategory.STATIONERY.storageKey,
        wholesalePrice = 60.0,
        retailPrice = 100.0,
        stockQuantity = 20
    )

    @Test
    fun yearlyBuckets_contains12MonthsAndIncludesOldSales() {
        val now = timeAt(2026, Calendar.DECEMBER, 28)
        val marchSale = SaleEntity(
            id = 1L,
            productId = 1L,
            productName = "دفتر عربي",
            quantitySold = 3,
            unitWholesalePrice = 60.0,
            unitRetailPrice = 100.0,
            totalAmount = 300.0,
            totalProfit = 120.0,
            cashierName = "أحمد",
            soldAt = timeAt(2026, Calendar.MARCH, 15)
        )
        val decSale = SaleEntity(
            id = 2L,
            productId = 1L,
            productName = "دفتر عربي",
            quantitySold = 2,
            unitWholesalePrice = 60.0,
            unitRetailPrice = 100.0,
            totalAmount = 200.0,
            totalProfit = 80.0,
            cashierName = "الكاشير (أحمد)",
            soldAt = now
        )

        val snapshot = FinancialReportCalculator.calculate(
            sales = listOf(marchSale, decSale),
            products = listOf(sampleProduct()),
            invoices = emptyList(),
            debtPayments = emptyList(),
            nowMillis = now
        )

        assertEquals(12, snapshot.yearlyBuckets.size)
        val marchBucket = snapshot.yearlyBuckets.first { it.key == "2026-03" }
        assertEquals(300.0, marchBucket.revenue, 0.001)
        assertEquals(120.0, marchBucket.profit, 0.001)
        // Cashier alias merging: "أحمد" + "الكاشير (أحمد)"
        assertEquals(1, snapshot.cashierPerformance.size)
        assertEquals(500.0, snapshot.cashierPerformance.first().revenue, 0.001)
        assertEquals(100.0, snapshot.cashierPerformance.first().sharePercent, 0.001)
    }

    @Test
    fun customRangeReport_filtersByDatesAndDeductsActiveReturnsOnly() {
        val start = timeAt(2026, Calendar.NOVEMBER, 1, 0)
        val end = timeAt(2026, Calendar.NOVEMBER, 10, 23)
        val sales = listOf(
            SaleEntity(
                id = 1L,
                productId = 1L,
                productName = "قلم حبر",
                quantitySold = 5,
                unitWholesalePrice = 40.0,
                unitRetailPrice = 100.0,
                totalAmount = 500.0,
                totalProfit = 300.0,
                cashierName = "أحمد",
                soldAt = timeAt(2026, Calendar.NOVEMBER, 5)
            ),
            SaleEntity(
                id = 2L,
                productId = 1L,
                productName = "خارج الفترة",
                quantitySold = 10,
                unitWholesalePrice = 40.0,
                unitRetailPrice = 100.0,
                totalAmount = 1000.0,
                totalProfit = 600.0,
                cashierName = "سالم",
                soldAt = timeAt(2026, Calendar.OCTOBER, 20)
            )
        )
        val returns = listOf(
            SaleReturnRecord(
                id = "r1",
                status = SaleReturnStatus.ACTIVE.storageKey,
                totalReturnAmount = 100.0,
                totalProfitImpact = 60.0,
                createdByName = "أحمد",
                createdAtMillis = timeAt(2026, Calendar.NOVEMBER, 6)
            ),
            SaleReturnRecord(
                id = "r2",
                status = SaleReturnStatus.VOIDED.storageKey,
                totalReturnAmount = 200.0,
                totalProfitImpact = 120.0,
                createdByName = "أحمد",
                createdAtMillis = timeAt(2026, Calendar.NOVEMBER, 7)
            )
        )

        val summary = FinancialReportCalculator.buildCustomRangeReport(
            sales = sales,
            products = listOf(sampleProduct()),
            saleReturns = returns,
            startMillis = start,
            endMillis = end
        )

        assertEquals(1, summary.salesCount)
        assertEquals(400.0, summary.revenue, 0.001)
        assertEquals(240.0, summary.profit, 0.001)
        assertEquals(100.0, summary.returnedAmount, 0.001)
        assertEquals(10, summary.buckets.size)

        // Long span (>31 days) switches to monthly buckets
        val longSummary = FinancialReportCalculator.buildCustomRangeReport(
            sales = sales,
            products = listOf(sampleProduct()),
            saleReturns = returns,
            startMillis = timeAt(2026, Calendar.SEPTEMBER, 1),
            endMillis = timeAt(2026, Calendar.DECEMBER, 15)
        )
        assertEquals(4, longSummary.buckets.size)
        assertEquals(2, longSummary.salesCount)
    }

    @Test
    fun cashierPerformance_sortsByRevenueAndCalculatesShares() {
        val sales = listOf(
            SaleEntity(
                id = 1L,
                productId = 1L,
                productName = "صنف أ",
                quantitySold = 1,
                unitWholesalePrice = 50.0,
                unitRetailPrice = 100.0,
                totalAmount = 100.0,
                totalProfit = 50.0,
                cashierName = "سالم",
                soldAt = 1000L
            ),
            SaleEntity(
                id = 2L,
                productId = 1L,
                productName = "صنف ب",
                quantitySold = 3,
                unitWholesalePrice = 50.0,
                unitRetailPrice = 100.0,
                totalAmount = 300.0,
                totalProfit = 150.0,
                cashierName = "الكاشير (خالد)",
                soldAt = 2000L
            )
        )
        val perf = FinancialReportCalculator.buildCashierPerformance(sales, emptyList())
        assertEquals(2, perf.size)
        assertEquals("خالد", perf[0].displayName)
        assertEquals(75.0, perf[0].sharePercent, 0.001)
        assertEquals("سالم", perf[1].displayName)
        assertEquals(25.0, perf[1].sharePercent, 0.001)
    }

    @Test
    fun csvExporters_prependBomAndNeutralizeFormulaInjection() {
        assertEquals("'=SUM(A1:A2)", FinancialReportCalculator.escapeCsvCell("=SUM(A1:A2)"))
        assertEquals("'+cmd", FinancialReportCalculator.escapeCsvCell("+cmd"))
        assertEquals("\"'=1+1,2\"", FinancialReportCalculator.escapeCsvCell("=1+1,2"))

        val evilShop = "=HYPERLINK(\"http://evil\")"
        val evilName = "@CMD|test"

        val report = FinancialReportCalculator.calculate(
            sales = listOf(
                SaleEntity(
                    id = 1L,
                    productId = 1L,
                    productName = evilName,
                    quantitySold = 1,
                    unitWholesalePrice = 10.0,
                    unitRetailPrice = 20.0,
                    totalAmount = 20.0,
                    totalProfit = 10.0,
                    cashierName = "+cashier",
                    soldAt = timeAt(2026, Calendar.DECEMBER, 28)
                )
            ),
            products = listOf(sampleProduct(name = evilName)),
            invoices = emptyList(),
            debtPayments = emptyList(),
            nowMillis = timeAt(2026, Calendar.DECEMBER, 28)
        )
        val finCsv = FinancialReportCalculator.buildCsvContent(
            report = report,
            shopName = evilShop,
            periodLabel = "سنوي",
            buckets = report.yearlyBuckets
        )
        assertTrue(finCsv.startsWith("\uFEFF"))
        assertTrue(finCsv.contains("'=HYPERLINK"))
        assertTrue(finCsv.contains("'@CMD|test"))
        assertTrue(finCsv.contains("'+cashier"))

        val statement = AccountStatementSummary(
            scope = StatementScope.CUSTOMERS,
            selectedEntityLabel = evilName,
            periodFilter = StatementPeriodFilter.ALL,
            totalInflowOrCredit = 0.0,
            totalOutflowOrDebit = 500.0,
            netBalance = 500.0,
            entries = listOf(
                AccountStatementEntry(
                    id = "1",
                    timestampMillis = 1000L,
                    title = "=DANGEROUS()",
                    subtitle = "",
                    counterparty = evilName,
                    direction = LedgerDirection.DEBIT,
                    amount = 500.0,
                    runningBalance = 500.0
                )
            )
        )
        val stCsv = AccountStatementExporter.buildCsvContent(statement, evilShop)
        assertTrue(stCsv.startsWith("\uFEFF"))
        assertTrue(stCsv.contains("'=DANGEROUS()"))
        assertFalse(stCsv.contains(",=DANGEROUS()"))

        val soldCsv = SoldProductsExporter.buildSoldCsvContent(
            report = SoldProductsReport(
                items = listOf(
                    SoldProductSummary(
                        productId = 1L,
                        productName = "=EVIL",
                        category = "stationery",
                        categoryLabel = "قرطاسية",
                        barcode = "+123",
                        imageSource = null,
                        imageVersion = 0L,
                        quantitySold = 2,
                        remainingStock = 5,
                        retailPrice = 100.0,
                        wholesalePrice = 60.0,
                        unitProfit = 40.0,
                        totalSalesAmount = 200.0,
                        totalProfit = 80.0,
                        lastSoldAt = 1000L
                    )
                ),
                totalQuantitySold = 2,
                totalSalesAmount = 200.0,
                totalProfit = 80.0
            ),
            shopName = evilShop,
            periodLabel = "الكل"
        )
        assertTrue(soldCsv.startsWith("\uFEFF"))
        assertTrue(soldCsv.contains("'=EVIL"))
        assertTrue(soldCsv.contains("'+123"))

        val remCsv = SoldProductsExporter.buildRemainingCsvContent(
            report = RemainingProductsReport(
                items = listOf(
                    RemainingProductSummary(
                        productId = 1L,
                        productName = "-item",
                        category = "stationery",
                        categoryLabel = "قرطاسية",
                        barcode = "",
                        imageSource = null,
                        imageVersion = 0L,
                        stockQuantity = 3,
                        retailPrice = 100.0,
                        wholesalePrice = 60.0,
                        unitProfit = 40.0,
                        remainingWholesaleValue = 180.0,
                        isOutOfStock = false
                    )
                ),
                inStockProductCount = 1,
                outOfStockProductCount = 0,
                totalRemainingQuantity = 3,
                totalRemainingWholesaleValue = 180.0
            ),
            shopName = "متجر المصنعة"
        )
        assertTrue(remCsv.startsWith("\uFEFF"))
        assertTrue(remCsv.contains("'-item"))
    }

    @Test
    fun debtReminderHelper_normalizesPhonesAndBuildsArabicMessage() {
        assertEquals("967771234567", DebtReminderHelper.sanitizeWhatsAppPhone("771234567"))
        assertEquals("967771234567", DebtReminderHelper.sanitizeWhatsAppPhone("0771234567"))
        assertEquals("967771234567", DebtReminderHelper.sanitizeWhatsAppPhone("00967 771-234-567"))
        assertEquals("967771234567", DebtReminderHelper.sanitizeWhatsAppPhone("+967 771 234 567"))
        assertNull(DebtReminderHelper.sanitizeWhatsAppPhone("12345"))
        assertNull(DebtReminderHelper.sanitizeWhatsAppPhone(""))

        val debt = DebtEntity(
            id = 5L,
            customerName = "علي حسن",
            customerPhone = "771234567",
            amount = 1000.0,
            paidAmount = 300.0,
            dueDateMillis = timeAt(2026, Calendar.DECEMBER, 30),
            itemsSummary = "دفاتر ×5",
            isPaid = false
        )
        val msg = DebtReminderHelper.buildDebtReminderText(debt, "متجر المصنعة")
        assertTrue(msg.contains("علي حسن"))
        assertTrue(msg.contains("متجر المصنعة"))
        assertTrue(msg.contains("700"))
        assertTrue(msg.contains("300"))
        assertTrue(msg.contains("دفاتر ×5"))
    }
}
