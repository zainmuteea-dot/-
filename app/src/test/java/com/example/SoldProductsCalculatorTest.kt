package com.example

import com.example.data.local.ProductEntity
import com.example.data.local.SaleEntity
import com.example.data.model.SoldPeriodFilter
import com.example.data.model.SoldProductsCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class SoldProductsCalculatorTest {

    private fun millisAgo(daysAgo: Int, now: Long): Long {
        val cal = Calendar.getInstance()
        cal.timeInMillis = now
        cal.add(Calendar.DAY_OF_YEAR, -daysAgo)
        return cal.timeInMillis
    }

    @Test
    fun aggregatesSales_sortsMostSoldFirst_subtractsReturns_andExcludesZeroNet() {
        val now = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 19, 14, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val pen = ProductEntity(
            id = 1L,
            name = "قلم أزرق",
            category = "أدوات مكتبية",
            wholesalePrice = 80.0,
            retailPrice = 100.0,
            stockQuantity = 15,
            barcode = "629001"
        )
        val notebook = ProductEntity(
            id = 2L,
            name = "دفتر سلك",
            category = "دفاتر",
            wholesalePrice = 800.0,
            retailPrice = 1000.0,
            stockQuantity = 4,
            barcode = "629002"
        )
        val toy = ProductEntity(
            id = 3L,
            name = "لعبة سيارة",
            category = "ألعاب أطفال",
            wholesalePrice = 500.0,
            retailPrice = 700.0,
            stockQuantity = 10,
            barcode = "629003"
        )
        val products = listOf(pen, notebook, toy)

        val sales = listOf(
            // Pen: 5 sold + 3 sold (pack merged by productId) - 1 returned = 7 net sold
            SaleEntity(id = 1, productId = 1, productName = "قلم أزرق", quantitySold = 5, unitWholesalePrice = 80.0, unitRetailPrice = 100.0, totalAmount = 500.0, totalProfit = 100.0, soldAt = now),
            SaleEntity(id = 2, productId = 1, productName = "قلم أزرق (باكت ×3)", quantitySold = 3, unitWholesalePrice = 80.0, unitRetailPrice = 100.0, totalAmount = 300.0, totalProfit = 60.0, soldAt = now),
            SaleEntity(id = 3, productId = 1, productName = "قلم أزرق", quantitySold = -1, unitWholesalePrice = 80.0, unitRetailPrice = 100.0, totalAmount = -100.0, totalProfit = -20.0, soldAt = now),
            // Notebook: 2 sold today -> profit = 400
            SaleEntity(id = 4, productId = 2, productName = "دفتر سلك", quantitySold = 2, unitWholesalePrice = 800.0, unitRetailPrice = 1000.0, totalAmount = 2000.0, totalProfit = 400.0, soldAt = now),
            // Toy: 2 sold then 2 returned -> net 0 -> MUST BE EXCLUDED!
            SaleEntity(id = 5, productId = 3, productName = "لعبة سيارة", quantitySold = 2, unitWholesalePrice = 500.0, unitRetailPrice = 700.0, totalAmount = 1400.0, totalProfit = 400.0, soldAt = now),
            SaleEntity(id = 6, productId = 3, productName = "لعبة سيارة", quantitySold = -2, unitWholesalePrice = 500.0, unitRetailPrice = 700.0, totalAmount = -1400.0, totalProfit = -400.0, soldAt = now)
        )

        val report = SoldProductsCalculator.calculate(
            sales = sales,
            products = products,
            period = SoldPeriodFilter.ALL,
            searchQuery = "",
            nowMillis = now
        )

        // Toy excluded (net 0); sorted most sold first: Pen (7), Notebook (2)
        assertEquals(listOf("قلم أزرق", "دفتر سلك"), report.items.map { it.productName })
        assertEquals(9, report.totalQuantitySold)
        assertEquals(2700.0, report.totalSalesAmount, 0.01)
        assertEquals(540.0, report.totalProfit, 0.01)

        val penSummary = report.items[0]
        assertEquals(7, penSummary.quantitySold)
        assertEquals(15, penSummary.remainingStock)
        assertEquals(100.0, penSummary.retailPrice, 0.01)
        assertEquals(80.0, penSummary.wholesalePrice, 0.01)
        assertEquals(20.0, penSummary.unitProfit, 0.01)
        assertEquals(140.0, penSummary.totalProfit, 0.01)

        val nbSummary = report.items[1]
        assertEquals(2, nbSummary.quantitySold)
        assertEquals(4, nbSummary.remainingStock)
        assertEquals(200.0, nbSummary.unitProfit, 0.01)
        assertEquals(400.0, nbSummary.totalProfit, 0.01)

        // Search by barcode
        val byBarcode = SoldProductsCalculator.calculate(
            sales = sales,
            products = products,
            period = SoldPeriodFilter.ALL,
            searchQuery = "629002",
            nowMillis = now
        )
        assertEquals(listOf("دفتر سلك"), byBarcode.items.map { it.productName })
        assertEquals(2, byBarcode.totalQuantitySold)
        assertEquals(400.0, byBarcode.totalProfit, 0.01)
    }

    @Test
    fun filtersByPeriod_today_thisWeek_thisMonth_all() {
        val now = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 19, 14, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val p1 = ProductEntity(id = 1, name = "اليوم", category = "عام", wholesalePrice = 10.0, retailPrice = 20.0, stockQuantity = 5)
        val p2 = ProductEntity(id = 2, name = "الأسبوع", category = "عام", wholesalePrice = 10.0, retailPrice = 20.0, stockQuantity = 5)
        val p3 = ProductEntity(id = 3, name = "الشهر", category = "عام", wholesalePrice = 10.0, retailPrice = 20.0, stockQuantity = 5)
        val p4 = ProductEntity(id = 4, name = "قديم", category = "عام", wholesalePrice = 10.0, retailPrice = 20.0, stockQuantity = 5)
        val products = listOf(p1, p2, p3, p4)

        val sales = listOf(
            SaleEntity(id = 1, productId = 1, productName = "اليوم", quantitySold = 1, unitWholesalePrice = 10.0, unitRetailPrice = 20.0, totalAmount = 20.0, totalProfit = 10.0, soldAt = now),
            SaleEntity(id = 2, productId = 2, productName = "الأسبوع", quantitySold = 1, unitWholesalePrice = 10.0, unitRetailPrice = 20.0, totalAmount = 20.0, totalProfit = 10.0, soldAt = millisAgo(3, now)),
            SaleEntity(id = 3, productId = 3, productName = "الشهر", quantitySold = 1, unitWholesalePrice = 10.0, unitRetailPrice = 20.0, totalAmount = 20.0, totalProfit = 10.0, soldAt = millisAgo(12, now)),
            SaleEntity(id = 4, productId = 4, productName = "قديم", quantitySold = 1, unitWholesalePrice = 10.0, unitRetailPrice = 20.0, totalAmount = 20.0, totalProfit = 10.0, soldAt = millisAgo(45, now))
        )

        val today = SoldProductsCalculator.calculate(sales, products, SoldPeriodFilter.TODAY, "", now)
        assertEquals(listOf("اليوم"), today.items.map { it.productName })

        val week = SoldProductsCalculator.calculate(sales, products, SoldPeriodFilter.THIS_WEEK, "", now)
        assertTrue(week.items.map { it.productName }.containsAll(listOf("اليوم", "الأسبوع")))
        assertEquals(2, week.items.size)

        val month = SoldProductsCalculator.calculate(sales, products, SoldPeriodFilter.THIS_MONTH, "", now)
        assertEquals(3, month.items.size)

        val all = SoldProductsCalculator.calculate(sales, products, SoldPeriodFilter.ALL, "", now)
        assertEquals(4, all.items.size)
        assertEquals(40.0, all.totalProfit, 0.01)
    }

    @Test
    fun tracksCashierBreakdown_filtersByCashier_andProtectsCashierNamesForNonManagers() {
        val now = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 19, 14, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val pen = ProductEntity(
            id = 1L,
            name = "قلم حبر",
            category = "أدوات مكتبية",
            wholesalePrice = 80.0,
            retailPrice = 100.0,
            stockQuantity = 10,
            barcode = "111"
        )
        val sales = listOf(
            SaleEntity(id = 1, productId = 1, productName = "قلم حبر", quantitySold = 2, unitWholesalePrice = 80.0, unitRetailPrice = 100.0, totalAmount = 200.0, totalProfit = 40.0, cashierName = "الكاشير (أحمد)", soldAt = now - 60_000),
            SaleEntity(id = 2, productId = 1, productName = "قلم حبر", quantitySold = 1, unitWholesalePrice = 80.0, unitRetailPrice = 100.0, totalAmount = 100.0, totalProfit = 20.0, cashierName = "الكاشير (أحمد)", soldAt = now),
            SaleEntity(id = 3, productId = 1, productName = "قلم حبر", quantitySold = 2, unitWholesalePrice = 80.0, unitRetailPrice = 100.0, totalAmount = 200.0, totalProfit = 40.0, cashierName = "الكاشير (محمد)", soldAt = now - 30_000)
        )

        // Manager sees all cashiers individually: أحمد (3), محمد (2)
        val managerOptions = SoldProductsCalculator.buildCashierFilterOptions(
            sales = sales,
            isManager = true,
            currentUserDisplayName = "زين",
            currentUserSellerLabel = "المدير (زين)"
        )
        assertEquals(listOf("أحمد", "محمد"), managerOptions.map { it.displayName })

        val managerReport = SoldProductsCalculator.calculate(
            sales = sales,
            products = listOf(pen),
            period = SoldPeriodFilter.ALL,
            searchQuery = "",
            nowMillis = now,
            isManager = true,
            currentCashierKey = SoldProductsCalculator.normalizeCashierKey("زين")
        )
        val breakdown = managerReport.items.single().cashierBreakdown
        assertEquals(listOf("أحمد", "محمد"), breakdown.map { it.displayName })
        assertEquals(listOf(3, 2), breakdown.map { it.quantitySold })
        assertEquals(3, managerReport.items.single().sales.size)

        // Filtering by أحمد updates totals cleanly
        val ahmedKey = SoldProductsCalculator.normalizeCashierKey("أحمد")
        val ahmedOnly = SoldProductsCalculator.calculate(
            sales = sales,
            products = listOf(pen),
            period = SoldPeriodFilter.ALL,
            searchQuery = "",
            nowMillis = now,
            cashierFilterKey = ahmedKey,
            isManager = true,
            currentCashierKey = SoldProductsCalculator.normalizeCashierKey("زين")
        )
        assertEquals(3, ahmedOnly.totalQuantitySold)
        assertEquals(300.0, ahmedOnly.totalSalesAmount, 0.01)
        assertEquals(60.0, ahmedOnly.totalProfit, 0.01)
        assertEquals(2, ahmedOnly.items.single().sales.size)

        // Cashier sees only own filter chip and own name in breakdown
        val cashierOptions = SoldProductsCalculator.buildCashierFilterOptions(
            sales = sales,
            isManager = false,
            currentUserDisplayName = "أحمد",
            currentUserSellerLabel = "الكاشير (أحمد)"
        )
        assertEquals(listOf("أحمد"), cashierOptions.map { it.displayName })
        assertTrue(cashierOptions.single().isCurrentUser)

        val cashierViewAll = SoldProductsCalculator.calculate(
            sales = sales,
            products = listOf(pen),
            period = SoldPeriodFilter.ALL,
            searchQuery = "",
            nowMillis = now,
            isManager = false,
            currentCashierKey = ahmedKey
        )
        val cashierBreakdown = cashierViewAll.items.single().cashierBreakdown
        assertEquals(listOf("أحمد", "بقية الكاشيرين"), cashierBreakdown.map { it.displayName })
        assertEquals(listOf(3, 2), cashierBreakdown.map { it.quantitySold })
        assertEquals(5, cashierViewAll.totalQuantitySold)
    }

    @Test
    fun remainingProducts_sortsLowestFirst_computesWholesaleValue_andHandlesOutOfStock() {
        val products = listOf(
            ProductEntity(id = 1, name = "كبير", category = "عام", wholesalePrice = 100.0, retailPrice = 150.0, stockQuantity = 20, barcode = "B1"),
            ProductEntity(id = 2, name = "نفد", category = "عام", wholesalePrice = 50.0, retailPrice = 80.0, stockQuantity = 0, barcode = "B2"),
            ProductEntity(id = 3, name = "قليل", category = "عام", wholesalePrice = 200.0, retailPrice = 250.0, stockQuantity = 2, barcode = "B3"),
            ProductEntity(id = 4, name = "وسط", category = "عام", wholesalePrice = 100.0, retailPrice = 140.0, stockQuantity = 5, barcode = "B4")
        )

        val hidden = com.example.data.model.RemainingProductsCalculator.calculate(
            products = products,
            searchQuery = "",
            includeOutOfStock = false
        )
        assertEquals(listOf("قليل", "وسط", "كبير"), hidden.items.map { it.productName })
        assertEquals(3, hidden.inStockProductCount)
        assertEquals(1, hidden.outOfStockProductCount)
        assertEquals(27, hidden.totalRemainingQuantity)
        // 2*200 + 5*100 + 20*100 = 400 + 500 + 2000 = 2900
        assertEquals(2900.0, hidden.totalRemainingWholesaleValue, 0.01)

        val shown = com.example.data.model.RemainingProductsCalculator.calculate(
            products = products,
            searchQuery = "",
            includeOutOfStock = true
        )
        assertEquals(listOf("قليل", "وسط", "كبير", "نفد"), shown.items.map { it.productName })
        assertTrue(shown.items.last().isOutOfStock)

        val byBarcode = com.example.data.model.RemainingProductsCalculator.calculate(
            products = products,
            searchQuery = "B3",
            includeOutOfStock = true
        )
        assertEquals(listOf("قليل"), byBarcode.items.map { it.productName })
        assertEquals(50.0, byBarcode.items.single().unitProfit, 0.01)
        assertEquals(400.0, byBarcode.items.single().remainingWholesaleValue, 0.01)
    }
}
