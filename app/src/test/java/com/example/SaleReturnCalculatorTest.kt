package com.example

import com.example.data.local.DebtEntity
import com.example.data.local.DebtPaymentEntity
import com.example.data.local.InvoiceEntity
import com.example.data.local.InvoiceItemEntity
import com.example.data.local.InvoiceWithItems
import com.example.data.local.ProductEntity
import com.example.data.local.SaleEntity
import com.example.data.model.CashierStatementCalculator
import com.example.data.model.CashierStatementPeriod
import com.example.data.model.FinancialReportCalculator
import com.example.data.model.ReturnItemCondition
import com.example.data.model.ReturnReason
import com.example.data.model.ReturnRefundMethod
import com.example.data.model.SaleNotificationsMapper
import com.example.data.model.SaleReturnCalculator
import com.example.data.model.SaleReturnLineItem
import com.example.data.model.SaleReturnRecord
import com.example.data.model.SaleReturnReplacementItem
import com.example.data.model.SaleReturnStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SaleReturnCalculatorTest {

    private val now = 1_760_000_000_000L

    private fun sampleDebtInvoice(
        id: Long = 10L,
        total: Double = 500.0,
        cashPaid: Double = 0.0,
        debtAmount: Double = 500.0
    ): InvoiceWithItems = InvoiceWithItems(
        invoice = InvoiceEntity(
            id = id,
            invoiceNumber = "INV-100",
            customerName = "أحمد",
            paymentMethod = "DEBT",
            subtotal = total,
            totalAmount = total,
            totalProfit = total - 300.0,
            itemCount = 5,
            cashPaidAmount = cashPaid,
            debtAmount = debtAmount,
            cashierName = "سالم",
            createdAt = now
        ),
        items = listOf(
            InvoiceItemEntity(
                invoiceId = id,
                productId = 1L,
                productName = "لعبة سيارة",
                quantity = 5,
                unitRetailPrice = 100.0,
                unitWholesalePrice = 60.0,
                lineTotal = 500.0,
                lineProfit = 200.0
            )
        )
    )

    @Test
    fun unsettledDebtInvoice_forcesDebtDeductionAndBlocksCash() {
        val inv = sampleDebtInvoice(total = 500.0, debtAmount = 500.0)
        val unpaidDebt = DebtEntity(
            id = 77L,
            customerName = "أحمد",
            amount = 500.0,
            paidAmount = 100.0,
            dueDateMillis = now + 86_400_000L,
            isPaid = false,
            notes = "فاتورة INV-100"
        )
        val rule = SaleReturnCalculator.resolveAllowedRefundMethods(inv, unpaidDebt, emptyList())
        assertTrue(rule.forcedDebtDeduction)
        assertEquals(listOf(ReturnRefundMethod.DEBT_DEDUCTION), rule.allowedMethods)
        assertFalse(ReturnRefundMethod.CASH in rule.allowedMethods)
        assertEquals(400.0, rule.remainingInvoiceDebt, 0.001)
    }

    @Test
    fun settledDebtInvoice_allowsAllRefundMethods() {
        val inv = sampleDebtInvoice(total = 500.0, debtAmount = 500.0)
        val paidDebt = DebtEntity(
            id = 77L,
            customerName = "أحمد",
            amount = 500.0,
            paidAmount = 500.0,
            dueDateMillis = now + 86_400_000L,
            isPaid = true,
            notes = "فاتورة INV-100"
        )
        val priorReturn = SaleReturnRecord(
            id = "ret1",
            invoiceId = 10L,
            totalReturnAmount = 500.0,
            status = SaleReturnStatus.ACTIVE.storageKey
        )
        val rule = SaleReturnCalculator.resolveAllowedRefundMethods(inv, paidDebt, listOf(priorReturn))
        assertFalse(rule.forcedDebtDeduction)
        assertTrue(ReturnRefundMethod.CASH in rule.allowedMethods)
        assertTrue(ReturnRefundMethod.EXCHANGE in rule.allowedMethods)
    }

    @Test
    fun returnedQtyByProductForInvoice_ignoresVoidedAndCapsRemaining() {
        val inv = sampleDebtInvoice(id = 10L)
        val active = SaleReturnRecord(
            id = "r1",
            invoiceId = 10L,
            status = SaleReturnStatus.ACTIVE.storageKey,
            items = listOf(SaleReturnLineItem(productId = 1L, quantity = 2, unitPrice = 100.0, unitCost = 60.0))
        )
        val voided = SaleReturnRecord(
            id = "r2",
            invoiceId = 10L,
            status = SaleReturnStatus.VOIDED.storageKey,
            items = listOf(SaleReturnLineItem(productId = 1L, quantity = 3, unitPrice = 100.0, unitCost = 60.0))
        )
        val returnedMap = SaleReturnCalculator.returnedQtyByProductForInvoice(10L, listOf(active, voided))
        assertEquals(2, returnedMap[1L])

        val builtLines = SaleReturnCalculator.buildLinesFromInvoice(
            inv,
            mapOf(1L to ProductEntity(id = 1L, name = "لعبة سيارة", category = "toys", wholesalePrice = 60.0, retailPrice = 100.0, stockQuantity = 10, barcode = "123")),
            listOf(active, voided)
        )
        assertEquals(1, builtLines.size)
        assertEquals(3, builtLines.first().maxReturnableQty)
    }

    @Test
    fun computeBreakdown_resellableVsDamagedAndExchangeCases() {
        val resellable = SaleReturnLineItem(
            productId = 1L,
            quantity = 2,
            unitPrice = 100.0,
            unitCost = 60.0,
            condition = ReturnItemCondition.RESELLABLE.storageKey
        )
        val damaged = SaleReturnLineItem(
            productId = 2L,
            quantity = 1,
            unitPrice = 100.0,
            unitCost = 60.0,
            condition = ReturnItemCondition.DAMAGED.storageKey
        )
        // Resellable: profit impact = (100-60)*2 = 80, cost loss = 0
        // Damaged: profit impact = 100*1 = 100, cost loss = 60
        val cashBreakdown = SaleReturnCalculator.computeBreakdown(
            items = listOf(resellable, damaged),
            replacementItems = emptyList(),
            refundMethod = ReturnRefundMethod.CASH
        )
        assertEquals(300.0, cashBreakdown.totalReturnAmount, 0.001)
        assertEquals(300.0, cashBreakdown.cashRefundAmount, 0.001)
        assertEquals(60.0, cashBreakdown.totalCostLoss, 0.001)
        assertEquals(180.0, cashBreakdown.totalProfitImpact, 0.001)

        // Exchange where replacement costs more (customer pays diff)
        val payDiff = SaleReturnCalculator.computeBreakdown(
            items = listOf(resellable), // 200
            replacementItems = listOf(SaleReturnReplacementItem(productId = 3L, quantity = 1, unitPrice = 260.0, unitCost = 150.0)),
            refundMethod = ReturnRefundMethod.EXCHANGE
        )
        assertEquals(60.0, payDiff.exchangeCashPaidByCustomer, 0.001)
        assertEquals(0.0, payDiff.cashRefundAmount, 0.001)

        // Exchange where replacement costs less (shop refunds diff)
        val refundDiff = SaleReturnCalculator.computeBreakdown(
            items = listOf(resellable), // 200
            replacementItems = listOf(SaleReturnReplacementItem(productId = 3L, quantity = 1, unitPrice = 120.0, unitCost = 80.0)),
            refundMethod = ReturnRefundMethod.EXCHANGE
        )
        assertEquals(0.0, refundDiff.exchangeCashPaidByCustomer, 0.001)
        assertEquals(80.0, refundDiff.cashRefundAmount, 0.001)
    }

    @Test
    fun cashierStatement_handlesCashDebtAndExchangeWithoutDoubleCounting() {
        val saleCash = SaleEntity(
            id = 1L,
            productId = 1L,
            productName = "دمية",
            quantitySold = 2,
            unitWholesalePrice = 60.0,
            unitRetailPrice = 100.0,
            totalAmount = 200.0,
            totalProfit = 80.0,
            cashierUid = "u1",
            cashierName = "سالم",
            paymentMethod = "CASH",
            cashAmount = 200.0,
            soldAt = now
        )
        // Replacement sale logged by createSaleReturn for an exchange (price 150, cost 90, profit 60)
        val exchangeReplacementSale = SaleEntity(
            id = 2L,
            productId = 2L,
            productName = "كرة",
            quantitySold = 1,
            unitWholesalePrice = 90.0,
            unitRetailPrice = 150.0,
            totalAmount = 150.0,
            totalProfit = 60.0,
            cashierUid = "u1",
            cashierName = "سالم",
            paymentMethod = "CASH",
            cashAmount = 150.0,
            soldAt = now
        )
        // Return 1: Cash refund 50 (resellable profit impact 20)
        val retCash = SaleReturnRecord(
            id = "r1",
            returnNumber = "RET-1",
            refundMethod = ReturnRefundMethod.CASH.storageKey,
            totalReturnAmount = 50.0,
            cashRefundAmount = 50.0,
            totalProfitImpact = 20.0,
            status = SaleReturnStatus.ACTIVE.storageKey,
            createdByUid = "u1",
            createdByName = "سالم",
            createdAtMillis = now
        )
        // Return 2: Exchange returning 100 item for 150 replacement (customer paid +50 diff)
        val retExchange = SaleReturnRecord(
            id = "r2",
            returnNumber = "RET-2",
            refundMethod = ReturnRefundMethod.EXCHANGE.storageKey,
            totalReturnAmount = 100.0,
            replacementTotalAmount = 150.0,
            exchangeCashPaidByCustomer = 50.0,
            cashRefundAmount = 0.0,
            totalProfitImpact = 40.0,
            status = SaleReturnStatus.ACTIVE.storageKey,
            createdByUid = "u1",
            createdByName = "سالم",
            createdAtMillis = now
        )
        // Return 3: Debt deduction 40 (no cash out)
        val retDebt = SaleReturnRecord(
            id = "r3",
            returnNumber = "RET-3",
            refundMethod = ReturnRefundMethod.DEBT_DEDUCTION.storageKey,
            totalReturnAmount = 40.0,
            debtDeductedAmount = 40.0,
            totalProfitImpact = 15.0,
            status = SaleReturnStatus.ACTIVE.storageKey,
            createdByUid = "u1",
            createdByName = "سالم",
            createdAtMillis = now
        )
        // Debt payment created by retDebt must NOT inflate cash drawer!
        val returnDebtPayment = DebtPaymentEntity(
            id = 99L,
            debtId = 77L,
            customerName = "أحمد",
            amountPaid = 40.0,
            paymentMethod = "RETURN",
            receivedByUid = "u1",
            receivedByName = "سالم",
            paidAt = now
        )

        val snapshot = CashierStatementCalculator.calculate(
            cashierUid = "u1",
            cashierName = "سالم",
            period = CashierStatementPeriod.TODAY,
            allSalesIncludingReturns = listOf(saleCash, exchangeReplacementSale),
            allDebtPayments = listOf(returnDebtPayment),
            closedStatements = emptyList(),
            nowMillis = now,
            saleReturns = listOf(retCash, retExchange, retDebt)
        )

        // Expected cash:
        // Original cash sale (200) - cash refund (50) + exchange diff paid (+50) = 200
        // Using invariant: (200 + 150) - (50 + 100 + 0) = 200!
        assertEquals(200.0, snapshot.expectedHandoverCash, 0.001)
        assertEquals(0.0, snapshot.collectedDebtPaymentsTotal, 0.001)
        assertEquals(150.0, snapshot.cashRefundsFromReturns, 0.001)
        assertEquals(50.0, snapshot.exchangeCashPaidByCustomers, 0.001)
        assertEquals(3, snapshot.activeSaleReturns.size)
        // Net sales = (200 + 150) - (50 + 100 + 40) = 160
        assertEquals(160.0, snapshot.netSalesAmount, 0.001)
        // Total profit = (80 + 60) - (20 + 40 + 15) = 65
        assertEquals(65.0, snapshot.totalProfitAmount, 0.001)
    }

    @Test
    fun financialReport_subtractsActiveReturnsAndIgnoresVoided() {
        val sale = SaleEntity(
            id = 1L,
            productId = 1L,
            productName = "لعبة",
            quantitySold = 3,
            unitWholesalePrice = 50.0,
            unitRetailPrice = 100.0,
            totalAmount = 300.0,
            totalProfit = 150.0,
            soldAt = now
        )
        val activeRet = SaleReturnRecord(
            id = "r1",
            totalReturnAmount = 100.0,
            totalProfitImpact = 50.0,
            status = SaleReturnStatus.ACTIVE.storageKey,
            createdAtMillis = now
        )
        val voidedRet = SaleReturnRecord(
            id = "r2",
            totalReturnAmount = 200.0,
            totalProfitImpact = 100.0,
            status = SaleReturnStatus.VOIDED.storageKey,
            createdAtMillis = now
        )
        val report = FinancialReportCalculator.calculate(
            sales = listOf(sale),
            products = emptyList(),
            invoices = emptyList(),
            debtPayments = emptyList(),
            nowMillis = now,
            saleReturns = listOf(activeRet, voidedRet)
        )
        assertEquals(200.0, report.todayRevenue, 0.001)
        assertEquals(100.0, report.todayProfit, 0.001)
        assertEquals(200.0, report.allTimeRevenue, 0.001)
        assertEquals(100.0, report.allTimeProfit, 0.001)
    }

    @Test
    fun financialReport_deductsReturnsFromBreakdownsAndExcludesReturnDebtCredits() {
        val product = ProductEntity(
            id = 1L,
            name = "لعبة",
            category = "toys",
            wholesalePrice = 50.0,
            retailPrice = 100.0,
            stockQuantity = 10,
            barcode = "123"
        )
        val sale = SaleEntity(
            id = 1L,
            productId = 1L,
            productName = "لعبة",
            quantitySold = 3,
            unitWholesalePrice = 50.0,
            unitRetailPrice = 100.0,
            totalAmount = 300.0,
            totalProfit = 150.0,
            soldAt = now
        )
        val cashInvoice = InvoiceWithItems(
            invoice = InvoiceEntity(
                id = 20L,
                invoiceNumber = "INV-20",
                customerName = "علي",
                paymentMethod = "CASH",
                subtotal = 300.0,
                totalAmount = 300.0,
                totalProfit = 150.0,
                itemCount = 3,
                cashPaidAmount = 300.0,
                createdAt = now
            ),
            items = emptyList()
        )
        val activeRet = SaleReturnRecord(
            id = "r1",
            returnNumber = "RET-1",
            invoiceId = 20L,
            refundMethod = ReturnRefundMethod.CASH.storageKey,
            items = listOf(
                SaleReturnLineItem(
                    productId = 1L,
                    productName = "لعبة",
                    quantity = 1,
                    unitPrice = 100.0,
                    unitCost = 50.0,
                    condition = ReturnItemCondition.RESELLABLE.storageKey
                )
            ),
            totalReturnAmount = 100.0,
            totalProfitImpact = 50.0,
            status = SaleReturnStatus.ACTIVE.storageKey,
            createdByName = "سالم",
            createdAtMillis = now
        )
        val realCashPayment = DebtPaymentEntity(
            id = 1L,
            debtId = 5L,
            customerName = "خالد",
            amountPaid = 200.0,
            paymentMethod = "CASH",
            paidAt = now
        )
        val returnCreditPayment = DebtPaymentEntity(
            id = 2L,
            debtId = 5L,
            customerName = "خالد",
            amountPaid = 75.0,
            paymentMethod = "RETURN",
            paidAt = now
        )

        val report = FinancialReportCalculator.calculate(
            sales = listOf(sale),
            products = listOf(product),
            invoices = listOf(cashInvoice),
            debtPayments = listOf(realCashPayment, returnCreditPayment),
            nowMillis = now,
            saleReturns = listOf(activeRet)
        )

        // Daily & monthly buckets reflect net revenue (200) and net profit (100)
        assertEquals(200.0, report.dailyBuckets.last().revenue, 0.001)
        assertEquals(100.0, report.dailyBuckets.last().profit, 0.001)
        assertEquals(200.0, report.monthlyBuckets.last().revenue, 0.001)
        assertEquals(100.0, report.monthlyBuckets.last().profit, 0.001)
        // Category breakdown & top products deduct returned qty/revenue/profit
        assertEquals(200.0, report.categoryBreakdown.first().revenue, 0.001)
        assertEquals(100.0, report.categoryBreakdown.first().profit, 0.001)
        assertEquals(2, report.categoryBreakdown.first().unitsSold)
        assertEquals(200.0, report.topProducts.first().revenue, 0.001)
        assertEquals(100.0, report.topProducts.first().profit, 0.001)
        assertEquals(2, report.topProducts.first().unitsSold)
        // Cash invoice total deducts linked active return
        assertEquals(200.0, report.cashInvoicesTotal, 0.001)
        // Profit operations sum to net revenue (200) and net profit (100)
        assertEquals(2, report.profitOperations.size)
        assertEquals(200.0, report.profitOperations.sumOf { it.netSaleAmount }, 0.001)
        assertEquals(100.0, report.profitOperations.sumOf { it.netProfit }, 0.001)
        // Payment collections exclude "RETURN" debt credit rows
        assertEquals(1, report.paymentCollections.size)
        assertEquals(200.0, report.paymentCollections.first().totalAmount, 0.001)
        assertEquals(1, report.paymentCollections.first().count)
    }

    @Test
    fun notificationsMapper_mapsReturnAndRespectsClearedKeys() {
        val ret = SaleReturnRecord(
            id = "r1",
            returnNumber = "RET-20261220-0001",
            customerName = "خالد",
            reason = ReturnReason.DAMAGED.storageKey,
            refundMethod = ReturnRefundMethod.CASH.storageKey,
            items = listOf(SaleReturnLineItem(productId = 1L, productName = "سيارة", quantity = 1, unitPrice = 100.0, unitCost = 60.0)),
            totalReturnAmount = 100.0,
            totalProfitImpact = 100.0,
            createdByName = "سالم",
            createdAtMillis = now
        )
        val all = SaleNotificationsMapper.buildNotifications(
            sales = emptyList(),
            products = emptyList(),
            clearedKeys = emptySet(),
            saleReturns = listOf(ret)
        )
        assertEquals(1, all.size)
        assertTrue(all.first().isReturn)
        assertEquals("RET-20261220-0001", all.first().returnNumber)
        assertEquals("تالف", all.first().returnReasonLabel)
        assertEquals("كاش", all.first().returnMethodLabel)
        assertEquals("خالد", all.first().customerName)

        val cleared = SaleNotificationsMapper.buildNotifications(
            sales = emptyList(),
            products = emptyList(),
            clearedKeys = setOf(SaleNotificationsMapper.returnNotificationKey(ret)),
            saleReturns = listOf(ret)
        )
        assertTrue(cleared.isEmpty())
    }
}
