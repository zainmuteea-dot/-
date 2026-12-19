package com.example

import com.example.data.local.DebtPaymentEntity
import com.example.data.local.SaleEntity
import com.example.data.model.CashVarianceStatus
import com.example.data.model.CashierStatementCalculator
import com.example.data.model.CashierStatementPeriod
import com.example.data.model.ClosedCashierStatement
import com.example.data.model.DebtPaymentMethod
import com.example.data.model.ShopMember
import com.example.data.model.ShopSession
import com.example.data.model.UserRole
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class CashierStatementCalculatorTest {

    private fun timeAt(year: Int, monthZeroBased: Int, day: Int, hour: Int, minute: Int): Long {
        return Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, monthZeroBased)
            set(Calendar.DAY_OF_MONTH, day)
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    @Test
    fun `separates cash, debt, and partial sales while totaling sales and profit together`() {
        val now = timeAt(2026, Calendar.DECEMBER, 19, 15, 0)
        val sales = listOf(
            // Pure cash sale: 200 total, 60 profit
            SaleEntity(
                id = 1L,
                productId = 10L,
                productName = "شاحن سريع",
                quantitySold = 1,
                unitWholesalePrice = 140.0,
                unitRetailPrice = 200.0,
                totalAmount = 200.0,
                totalProfit = 60.0,
                cashierUid = "c1",
                cashierName = "أحمد",
                soldAt = timeAt(2026, Calendar.DECEMBER, 19, 10, 0),
                paymentMethod = SaleEntity.PAYMENT_CASH,
                cashAmount = 200.0,
                debtAmount = 0.0
            ),
            // Pure debt sale: 300 total, 100 profit (excluded from handover cash)
            SaleEntity(
                id = 2L,
                productId = 11L,
                productName = "سماعة",
                quantitySold = 1,
                unitWholesalePrice = 200.0,
                unitRetailPrice = 300.0,
                totalAmount = 300.0,
                totalProfit = 100.0,
                cashierUid = "c1",
                cashierName = "أحمد",
                soldAt = timeAt(2026, Calendar.DECEMBER, 19, 11, 0),
                paymentMethod = SaleEntity.PAYMENT_DEBT,
                cashAmount = 0.0,
                debtAmount = 300.0,
                customerName = "محمد علي",
                customerPhone = "777111222"
            ),
            // Partial cash+debt sale: 500 total, 150 profit, 200 cash paid now + 300 debt
            SaleEntity(
                id = 3L,
                productId = 12L,
                productName = "حقيبة",
                quantitySold = 1,
                unitWholesalePrice = 350.0,
                unitRetailPrice = 500.0,
                totalAmount = 500.0,
                totalProfit = 150.0,
                cashierUid = "c1",
                cashierName = "أحمد",
                soldAt = timeAt(2026, Calendar.DECEMBER, 19, 12, 0),
                paymentMethod = SaleEntity.PAYMENT_DEBT,
                cashAmount = 200.0,
                debtAmount = 300.0,
                customerName = "سالم ناصر"
            ),
            // Another cashier's sale (must be excluded)
            SaleEntity(
                id = 4L,
                productId = 13L,
                productName = "دفتر",
                quantitySold = 2,
                unitWholesalePrice = 50.0,
                unitRetailPrice = 100.0,
                totalAmount = 200.0,
                totalProfit = 100.0,
                cashierUid = "c2",
                cashierName = "سعيد",
                soldAt = timeAt(2026, Calendar.DECEMBER, 19, 12, 30),
                paymentMethod = SaleEntity.PAYMENT_CASH,
                cashAmount = 200.0
            )
        )

        val snapshot = CashierStatementCalculator.calculate(
            cashierUid = "c1",
            cashierName = "أحمد",
            period = CashierStatementPeriod.TODAY,
            allSalesIncludingReturns = sales,
            allDebtPayments = emptyList(),
            closedStatements = emptyList(),
            nowMillis = now
        )

        assertEquals(3, snapshot.operationsCount)
        assertEquals(1000.0, snapshot.totalSalesAmount, 0.001)
        assertEquals(310.0, snapshot.totalProfitAmount, 0.001)
        assertEquals(400.0, snapshot.cashSalesAmount, 0.001)
        assertEquals(2, snapshot.debtSalesCount)
        assertEquals(600.0, snapshot.debtSalesTotal, 0.001)
        assertEquals(400.0, snapshot.expectedHandoverCash, 0.001)
        assertEquals(listOf("سالم ناصر", "محمد علي"), snapshot.debtEntries.map { it.customerName })
    }

    @Test
    fun `includes cash debt repayments in handover cash and ignores legacy wallet repayments`() {
        val now = timeAt(2026, Calendar.DECEMBER, 19, 16, 0)
        val payments = listOf(
            DebtPaymentEntity(
                id = 1L,
                debtId = 100L,
                customerName = "خالد",
                amountPaid = 150.0,
                paymentMethod = DebtPaymentMethod.CASH.storageKey,
                paidAt = timeAt(2026, Calendar.DECEMBER, 19, 13, 0),
                receivedByUid = "c1",
                receivedByName = "أحمد"
            ),
            DebtPaymentEntity(
                id = 2L,
                debtId = 101L,
                customerName = "ياسر",
                amountPaid = 250.0,
                paymentMethod = DebtPaymentMethod.JEEB.storageKey,
                paidAt = timeAt(2026, Calendar.DECEMBER, 19, 14, 0),
                receivedByUid = "c1",
                receivedByName = "أحمد"
            ),
            // Yesterday's repayment should not enter TODAY
            DebtPaymentEntity(
                id = 3L,
                debtId = 102L,
                customerName = "عمر",
                amountPaid = 90.0,
                paymentMethod = DebtPaymentMethod.CASH.storageKey,
                paidAt = timeAt(2026, Calendar.DECEMBER, 18, 14, 0),
                receivedByUid = "c1",
                receivedByName = "أحمد"
            )
        )

        val snapshot = CashierStatementCalculator.calculate(
            cashierUid = "c1",
            cashierName = "أحمد",
            period = CashierStatementPeriod.TODAY,
            allSalesIncludingReturns = emptyList(),
            allDebtPayments = payments,
            closedStatements = emptyList(),
            nowMillis = now
        )

        assertEquals(2, snapshot.collectedDebtPayments.size)
        assertEquals(150.0, snapshot.collectedDebtPaymentsTotal, 0.001)
        assertEquals(150.0, snapshot.expectedHandoverCash, 0.001)
        assertEquals(
            150.0,
            CashierStatementCalculator.cashDebtRepaymentsCollectedToday(payments, "c1", "أحمد", now),
            0.001
        )
    }

    @Test
    fun `deducts returned and cancelled sales from net sales and expected handover cash`() {
        val now = timeAt(2026, Calendar.DECEMBER, 19, 17, 0)
        val sales = listOf(
            SaleEntity(
                id = 1L,
                productId = 1L,
                productName = "كتاب",
                quantitySold = 1,
                unitWholesalePrice = 100.0,
                unitRetailPrice = 300.0,
                totalAmount = 300.0,
                totalProfit = 200.0,
                cashierUid = "c1",
                cashierName = "أحمد",
                soldAt = timeAt(2026, Calendar.DECEMBER, 19, 9, 0),
                paymentMethod = SaleEntity.PAYMENT_CASH,
                cashAmount = 300.0,
                status = SaleEntity.STATUS_COMPLETED
            ),
            SaleEntity(
                id = 2L,
                productId = 2L,
                productName = "قلم فاخر",
                quantitySold = 1,
                unitWholesalePrice = 40.0,
                unitRetailPrice = 100.0,
                totalAmount = 100.0,
                totalProfit = 60.0,
                cashierUid = "c1",
                cashierName = "أحمد",
                soldAt = timeAt(2026, Calendar.DECEMBER, 19, 10, 0),
                paymentMethod = SaleEntity.PAYMENT_CASH,
                cashAmount = 100.0,
                status = SaleEntity.STATUS_RETURNED
            )
        )

        val snapshot = CashierStatementCalculator.calculate(
            cashierUid = "c1",
            cashierName = "أحمد",
            period = CashierStatementPeriod.TODAY,
            allSalesIncludingReturns = sales,
            allDebtPayments = emptyList(),
            closedStatements = emptyList(),
            nowMillis = now
        )

        assertEquals(1, snapshot.operationsCount)
        assertEquals(1, snapshot.returnsCount)
        assertEquals(100.0, snapshot.returnsAmount, 0.001)
        assertEquals(200.0, snapshot.netSalesAmount, 0.001)
        assertEquals(200.0, snapshot.expectedHandoverCash, 0.001)
    }

    @Test
    fun `shift period starts strictly after last closed statement end millis`() {
        val lastClosedEnd = timeAt(2026, Calendar.DECEMBER, 19, 12, 0)
        val now = timeAt(2026, Calendar.DECEMBER, 19, 18, 0)
        val closed = listOf(
            ClosedCashierStatement(
                id = "st-1",
                cashierUid = "c1",
                cashierName = "أحمد",
                periodEndMillis = lastClosedEnd
            )
        )
        val sales = listOf(
            SaleEntity(
                id = 1L,
                productId = 1L,
                productName = "قبل الإغلاق",
                quantitySold = 1,
                unitWholesalePrice = 50.0,
                unitRetailPrice = 100.0,
                totalAmount = 100.0,
                totalProfit = 50.0,
                cashierUid = "c1",
                cashierName = "أحمد",
                soldAt = lastClosedEnd,
                paymentMethod = SaleEntity.PAYMENT_CASH,
                cashAmount = 100.0
            ),
            SaleEntity(
                id = 2L,
                productId = 2L,
                productName = "بعد الإغلاق",
                quantitySold = 1,
                unitWholesalePrice = 100.0,
                unitRetailPrice = 250.0,
                totalAmount = 250.0,
                totalProfit = 150.0,
                cashierUid = "c1",
                cashierName = "أحمد",
                soldAt = lastClosedEnd + 60_000L,
                paymentMethod = SaleEntity.PAYMENT_CASH,
                cashAmount = 250.0
            )
        )

        val snapshot = CashierStatementCalculator.calculate(
            cashierUid = "c1",
            cashierName = "أحمد",
            period = CashierStatementPeriod.SHIFT,
            allSalesIncludingReturns = sales,
            allDebtPayments = emptyList(),
            closedStatements = closed,
            nowMillis = now
        )

        assertEquals(lastClosedEnd + 1L, snapshot.periodStartMillis)
        assertEquals(1, snapshot.operationsCount)
        assertEquals("بعد الإغلاق", snapshot.completedSales.single().productName)
        assertEquals(250.0, snapshot.expectedHandoverCash, 0.001)
    }

    @Test
    fun `custom, week, and month period windows bound records properly`() {
        val now = timeAt(2026, Calendar.DECEMBER, 19, 15, 0)
        val customStart = timeAt(2026, Calendar.DECEMBER, 10, 8, 0)
        val customEnd = timeAt(2026, Calendar.DECEMBER, 12, 8, 0)

        val (cFrom, cTo) = CashierStatementCalculator.resolvePeriodWindow(
            CashierStatementPeriod.CUSTOM, now, customStart, customEnd, null
        )
        assertEquals(CashierStatementCalculator.startOfDayMillis(customStart), cFrom)
        assertEquals(CashierStatementCalculator.endOfDayMillis(customEnd), cTo)

        val (wFrom, wTo) = CashierStatementCalculator.resolvePeriodWindow(
            CashierStatementPeriod.WEEK, now, customStart, customEnd, null
        )
        assertEquals(timeAt(2026, Calendar.DECEMBER, 13, 0, 0), wFrom)
        assertEquals(CashierStatementCalculator.endOfDayMillis(now), wTo)

        val (mFrom, mTo) = CashierStatementCalculator.resolvePeriodWindow(
            CashierStatementPeriod.MONTH, now, customStart, customEnd, null
        )
        assertEquals(timeAt(2026, Calendar.DECEMBER, 1, 0, 0), mFrom)
        assertEquals(CashierStatementCalculator.endOfDayMillis(now), mTo)
    }

    @Test
    fun `variance calculation and toClosedStatement lock unique debt customers and metadata`() {
        val matched = CashierStatementCalculator.calculateVariance(500.0, 500.0)
        assertEquals(CashVarianceStatus.MATCHED, matched.status)
        assertEquals(0.0, matched.difference, 0.001)

        val shortage = CashierStatementCalculator.calculateVariance(500.0, 450.0)
        assertEquals(CashVarianceStatus.SHORTAGE, shortage.status)
        assertEquals(-50.0, shortage.difference, 0.001)
        assertEquals(50.0, shortage.absDifference, 0.001)

        val surplus = CashierStatementCalculator.calculateVariance(500.0, 575.0)
        assertEquals(CashVarianceStatus.SURPLUS, surplus.status)
        assertEquals(75.0, surplus.difference, 0.001)

        val now = timeAt(2026, Calendar.DECEMBER, 19, 19, 0)
        val sales = listOf(
            SaleEntity(
                id = 1L,
                productId = 1L,
                productName = "صنف 1",
                quantitySold = 1,
                unitWholesalePrice = 50.0,
                unitRetailPrice = 100.0,
                totalAmount = 100.0,
                totalProfit = 50.0,
                cashierUid = "c1",
                cashierName = "أحمد",
                soldAt = now - 2_000L,
                paymentMethod = SaleEntity.PAYMENT_DEBT,
                cashAmount = 0.0,
                debtAmount = 100.0,
                customerName = "علي حسن"
            ),
            SaleEntity(
                id = 2L,
                productId = 2L,
                productName = "صنف 2",
                quantitySold = 1,
                unitWholesalePrice = 50.0,
                unitRetailPrice = 120.0,
                totalAmount = 120.0,
                totalProfit = 70.0,
                cashierUid = "c1",
                cashierName = "أحمد",
                soldAt = now - 1_000L,
                paymentMethod = SaleEntity.PAYMENT_DEBT,
                cashAmount = 20.0,
                debtAmount = 100.0,
                customerName = "علي حسن"
            )
        )
        val snapshot = CashierStatementCalculator.calculate(
            cashierUid = "c1",
            cashierName = "أحمد",
            period = CashierStatementPeriod.SHIFT,
            allSalesIncludingReturns = sales,
            allDebtPayments = emptyList(),
            closedStatements = emptyList(),
            nowMillis = now
        )
        val closed = CashierStatementCalculator.toClosedStatement(
            snapshot = snapshot,
            actualReceivedCash = 15.0,
            notes = "إغلاق مسائي",
            closedByUid = "m1",
            closedByName = "المدير",
            closedAtMillis = now
        )

        assertEquals(listOf("علي حسن"), closed.debtCustomerNames)
        assertEquals(20.0, closed.expectedHandoverCash, 0.001)
        assertEquals(15.0, closed.actualReceivedCash, 0.001)
        assertEquals(-5.0, closed.varianceAmount, 0.001)
        assertEquals(CashVarianceStatus.SHORTAGE.name, closed.varianceStatus)
        assertEquals("m1", closed.closedByUid)
        assertEquals("المدير", closed.closedByName)
    }

    @Test
    fun `buildAvailableCashiers shows all cashiers for manager and only self for cashier`() {
        val managerSession = ShopSession(
            shopId = "shop-1",
            shopName = "متجر",
            role = UserRole.MANAGER,
            userId = "m1",
            email = "m@example.com",
            displayName = "المدير"
        )
        val cashierSession = ShopSession(
            shopId = "shop-1",
            shopName = "متجر",
            role = UserRole.CASHIER,
            userId = "c1",
            email = "c1@example.com",
            displayName = "أحمد"
        )
        val members = listOf(
            ShopMember(uid = "c1", email = "c1@example.com", displayName = "أحمد", role = UserRole.CASHIER, active = true, addedByUid = "m1"),
            ShopMember(uid = "c2", email = "c2@example.com", displayName = "سعيد", role = UserRole.CASHIER, active = true, addedByUid = "m1")
        )
        val sales = listOf(
            SaleEntity(
                id = 1L,
                productId = 1L,
                productName = "قلم",
                quantitySold = 1,
                unitWholesalePrice = 10.0,
                unitRetailPrice = 20.0,
                totalAmount = 20.0,
                totalProfit = 10.0,
                cashierUid = "c3",
                cashierName = "خالد"
            )
        )

        val managerCashiers = CashierStatementCalculator.buildAvailableCashiers(
            members, sales, emptyList(), emptyList(), managerSession
        )
        assertTrue(managerCashiers.map { it.uid }.containsAll(listOf("m1", "c1", "c2", "c3")))

        val cashierOnly = CashierStatementCalculator.buildAvailableCashiers(
            members, sales, emptyList(), emptyList(), cashierSession
        )
        assertEquals(1, cashierOnly.size)
        assertEquals("c1", cashierOnly.single().uid)
    }
}
