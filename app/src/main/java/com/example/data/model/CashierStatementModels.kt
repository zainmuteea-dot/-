package com.example.data.model

import com.example.data.local.DebtPaymentEntity
import com.example.data.local.SaleEntity
import java.util.Calendar
import kotlin.math.abs

enum class CashierStatementPeriod(val arabicLabel: String) {
    TODAY("اليوم"),
    WEEK("أسبوع"),
    MONTH("شهر"),
    CUSTOM("من تاريخ إلى تاريخ"),
    SHIFT("وردية")
}

enum class CashVarianceStatus(val arabicLabel: String) {
    MATCHED("مطابق"),
    SHORTAGE("عجز"),
    SURPLUS("زيادة")
}

data class CashierIdentity(
    val uid: String,
    val name: String
)

data class DebtSaleCustomerEntry(
    val customerName: String,
    val customerPhone: String,
    val productName: String,
    val totalAmount: Double,
    val cashPaid: Double,
    val debtAmount: Double,
    val soldAtMillis: Long
)

data class ClosedStatementOperation(
    val productName: String = "",
    val quantity: Int = 1,
    val unitPrice: Double = 0.0,
    val totalAmount: Double = 0.0,
    val profit: Double = 0.0,
    val paymentLabel: String = "كاش",
    val customerName: String = "",
    val timestampMillis: Long = 0L,
    val isReturn: Boolean = false,
    val isDebtCollection: Boolean = false
)

data class ClosedCashierStatement(
    val id: String = "",
    val cashierUid: String = "",
    val cashierName: String = "",
    val periodKey: String = CashierStatementPeriod.SHIFT.name,
    val periodLabel: String = CashierStatementPeriod.SHIFT.arabicLabel,
    val periodStartMillis: Long = 0L,
    val periodEndMillis: Long = 0L,
    val operationsCount: Int = 0,
    val totalSalesAmount: Double = 0.0,
    val totalProfitAmount: Double = 0.0,
    val cashSalesAmount: Double = 0.0,
    val debtSalesCount: Int = 0,
    val debtSalesTotal: Double = 0.0,
    val debtCustomerNames: List<String> = emptyList(),
    val collectedDebtPaymentsCount: Int = 0,
    val collectedDebtPaymentsTotal: Double = 0.0,
    val returnsCount: Int = 0,
    val returnsAmount: Double = 0.0,
    val cashRefundsFromReturns: Double = 0.0,
    val exchangeCashPaidByCustomers: Double = 0.0,
    val netSalesAmount: Double = 0.0,
    val expectedHandoverCash: Double = 0.0,
    val actualReceivedCash: Double = 0.0,
    val varianceAmount: Double = 0.0,
    val varianceStatus: String = CashVarianceStatus.MATCHED.name,
    val notes: String = "",
    val closedByUid: String = "",
    val closedByName: String = "",
    val closedAtMillis: Long = System.currentTimeMillis()
) {
    val varianceStatusEnum: CashVarianceStatus
        get() = CashVarianceStatus.entries.firstOrNull {
            it.name.equals(varianceStatus, ignoreCase = true)
        } ?: CashVarianceStatus.MATCHED
}

data class CashierStatementSnapshot(
    val cashierUid: String,
    val cashierName: String,
    val period: CashierStatementPeriod,
    val periodStartMillis: Long,
    val periodEndMillis: Long,
    val operationsCount: Int,
    val totalSalesAmount: Double,
    val totalProfitAmount: Double,
    val cashSalesAmount: Double,
    val debtSalesCount: Int,
    val debtSalesTotal: Double,
    val debtEntries: List<DebtSaleCustomerEntry>,
    val collectedDebtPayments: List<DebtPaymentEntity>,
    val collectedDebtPaymentsTotal: Double,
    val returnsCount: Int,
    val returnsAmount: Double,
    val netSalesAmount: Double,
    val expectedHandoverCash: Double,
    val completedSales: List<SaleEntity>,
    val returnedSales: List<SaleEntity>,
    val activeSaleReturns: List<SaleReturnRecord> = emptyList(),
    val cashRefundsFromReturns: Double = 0.0,
    val exchangeCashPaidByCustomers: Double = 0.0
)

data class CashVarianceResult(
    val status: CashVarianceStatus,
    val difference: Double,
    val absDifference: Double
)

object CashierStatementCalculator {

    fun startOfDayMillis(timeMillis: Long): Long = Calendar.getInstance().apply {
        timeInMillis = timeMillis
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    fun endOfDayMillis(timeMillis: Long): Long = Calendar.getInstance().apply {
        timeInMillis = timeMillis
        set(Calendar.HOUR_OF_DAY, 23)
        set(Calendar.MINUTE, 59)
        set(Calendar.SECOND, 59)
        set(Calendar.MILLISECOND, 999)
    }.timeInMillis

    fun resolvePeriodWindow(
        period: CashierStatementPeriod,
        nowMillis: Long,
        customStartMillis: Long,
        customEndMillis: Long,
        lastClosedShiftEndMillis: Long?
    ): Pair<Long, Long> {
        return when (period) {
            CashierStatementPeriod.TODAY -> {
                startOfDayMillis(nowMillis) to endOfDayMillis(nowMillis)
            }
            CashierStatementPeriod.WEEK -> {
                val start = Calendar.getInstance().apply {
                    timeInMillis = nowMillis
                    add(Calendar.DAY_OF_YEAR, -6)
                    set(Calendar.HOUR_OF_DAY, 0)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }.timeInMillis
                start to endOfDayMillis(nowMillis)
            }
            CashierStatementPeriod.MONTH -> {
                val start = Calendar.getInstance().apply {
                    timeInMillis = nowMillis
                    set(Calendar.DAY_OF_MONTH, 1)
                    set(Calendar.HOUR_OF_DAY, 0)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }.timeInMillis
                start to endOfDayMillis(nowMillis)
            }
            CashierStatementPeriod.CUSTOM -> {
                val from = startOfDayMillis(minOf(customStartMillis, customEndMillis))
                val to = endOfDayMillis(maxOf(customStartMillis, customEndMillis))
                from to to
            }
            CashierStatementPeriod.SHIFT -> {
                val start = if (lastClosedShiftEndMillis != null && lastClosedShiftEndMillis > 0L) {
                    lastClosedShiftEndMillis + 1L
                } else {
                    startOfDayMillis(nowMillis)
                }
                start to maxOf(nowMillis, start)
            }
        }
    }

    fun matchesCashier(
        entryUid: String,
        entryName: String,
        targetUid: String,
        targetName: String
    ): Boolean {
        val cleanTargetUid = targetUid.trim()
        val cleanEntryUid = entryUid.trim()
        if (cleanTargetUid.isNotEmpty() && cleanEntryUid.isNotEmpty()) {
            return cleanEntryUid == cleanTargetUid
        }
        val cleanTargetName = targetName.trim()
        val cleanEntryName = entryName.trim()
        return cleanTargetName.isNotEmpty() && cleanEntryName.equals(cleanTargetName, ignoreCase = true)
    }

    fun calculate(
        cashierUid: String,
        cashierName: String,
        period: CashierStatementPeriod,
        allSalesIncludingReturns: List<SaleEntity>,
        allDebtPayments: List<DebtPaymentEntity>,
        closedStatements: List<ClosedCashierStatement>,
        nowMillis: Long = System.currentTimeMillis(),
        customStartMillis: Long = nowMillis,
        customEndMillis: Long = nowMillis,
        saleReturns: List<SaleReturnRecord> = emptyList()
    ): CashierStatementSnapshot {
        val lastClosedForCashier = closedStatements
            .filter { matchesCashier(it.cashierUid, it.cashierName, cashierUid, cashierName) }
            .maxOfOrNull { it.periodEndMillis }

        val (startMillis, endMillis) = resolvePeriodWindow(
            period = period,
            nowMillis = nowMillis,
            customStartMillis = customStartMillis,
            customEndMillis = customEndMillis,
            lastClosedShiftEndMillis = lastClosedForCashier
        )

        val cashierSalesInPeriod = allSalesIncludingReturns
            .filter {
                matchesCashier(it.cashierUid, it.cashierName, cashierUid, cashierName) &&
                    it.soldAt in startMillis..endMillis
            }
            .sortedByDescending { it.soldAt }

        val completedSales = cashierSalesInPeriod.filter { !it.isReturnedOrCancelled }
        val returnedSales = cashierSalesInPeriod.filter { it.isReturnedOrCancelled }

        val activeSaleReturnsInPeriod = saleReturns
            .filter {
                it.isActive &&
                    it.createdAtMillis in startMillis..endMillis &&
                    matchesCashier(it.createdByUid, it.createdByName, cashierUid, cashierName)
            }
            .sortedByDescending { it.createdAtMillis }

        val totalSalesAmount = completedSales.sumOf { it.totalAmount }
        val totalProfitAmount = completedSales.sumOf { it.totalProfit } -
            activeSaleReturnsInPeriod.sumOf { it.totalProfitImpact }

        val cashSalesAmount = completedSales.sumOf { it.effectiveCashAmount }

        val debtSales = completedSales.filter { it.effectiveDebtAmount > 0.001 || it.isDebtSale }
        val debtSalesTotal = debtSales.sumOf { it.effectiveDebtAmount }
        val debtEntries = debtSales.map { sale ->
            DebtSaleCustomerEntry(
                customerName = sale.customerName.ifBlank { "زبون بدون اسم" },
                customerPhone = sale.customerPhone,
                productName = sale.productName,
                totalAmount = sale.totalAmount,
                cashPaid = sale.effectiveCashAmount,
                debtAmount = sale.effectiveDebtAmount,
                soldAtMillis = sale.soldAt
            )
        }

        val collectedDebtPayments = allDebtPayments
            .filter { payment ->
                payment.paidAt in startMillis..endMillis &&
                    !payment.paymentMethod.equals("RETURN", ignoreCase = true) &&
                    matchesCashier(payment.receivedByUid, payment.receivedByName, cashierUid, cashierName)
            }
            .sortedByDescending { it.paidAt }

        // Only CASH repayments collected by this cashier enter the physical handover drawer.
        // Legacy wallet/transfer repayments and RETURN credits never inflate physical cash.
        val cashCollectedDebtPayments = collectedDebtPayments.filter {
            !it.paymentMethod.equals("RETURN", ignoreCase = true) &&
                DebtPaymentMethod.fromStorageKey(it.paymentMethod) == DebtPaymentMethod.CASH
        }
        val collectedDebtPaymentsTotal = cashCollectedDebtPayments.sumOf { it.amountPaid }

        val cashRefundsFromReturns = activeSaleReturnsInPeriod.sumOf {
            when (it.refundMethodEnum) {
                ReturnRefundMethod.CASH -> it.cashRefundAmount
                ReturnRefundMethod.EXCHANGE -> it.totalReturnAmount
                ReturnRefundMethod.DEBT_DEDUCTION -> 0.0
            }
        }
        val exchangeCashFromCustomers = activeSaleReturnsInPeriod.sumOf { it.exchangeCashPaidByCustomer }
        val returnsAmount = returnedSales.sumOf { it.totalAmount } +
            activeSaleReturnsInPeriod.sumOf { it.totalReturnAmount }
        val returnedCashAmount = returnedSales.sumOf { it.effectiveCashAmount } + cashRefundsFromReturns
        val netSalesAmount = (totalSalesAmount - returnsAmount).coerceAtLeast(0.0)

        // Expected handover cash: cash sales (including exchange replacement sales) + cash debt repayments - returned cash/exchange credit
        val expectedHandoverCash = (
            cashSalesAmount + collectedDebtPaymentsTotal - returnedCashAmount
            ).coerceAtLeast(0.0)

        return CashierStatementSnapshot(
            cashierUid = cashierUid,
            cashierName = cashierName,
            period = period,
            periodStartMillis = startMillis,
            periodEndMillis = endMillis,
            operationsCount = completedSales.size,
            totalSalesAmount = totalSalesAmount,
            totalProfitAmount = totalProfitAmount,
            cashSalesAmount = cashSalesAmount,
            debtSalesCount = debtSales.size,
            debtSalesTotal = debtSalesTotal,
            debtEntries = debtEntries,
            collectedDebtPayments = collectedDebtPayments,
            collectedDebtPaymentsTotal = collectedDebtPaymentsTotal,
            returnsCount = returnedSales.size + activeSaleReturnsInPeriod.size,
            returnsAmount = returnsAmount,
            netSalesAmount = netSalesAmount,
            expectedHandoverCash = expectedHandoverCash,
            completedSales = completedSales,
            returnedSales = returnedSales,
            activeSaleReturns = activeSaleReturnsInPeriod,
            cashRefundsFromReturns = cashRefundsFromReturns,
            exchangeCashPaidByCustomers = exchangeCashFromCustomers
        )
    }

    fun calculateVariance(expectedCash: Double, actualReceivedCash: Double): CashVarianceResult {
        val diff = actualReceivedCash - expectedCash
        val absDiff = abs(diff)
        val status = when {
            absDiff < 0.01 -> CashVarianceStatus.MATCHED
            diff < 0.0 -> CashVarianceStatus.SHORTAGE
            else -> CashVarianceStatus.SURPLUS
        }
        return CashVarianceResult(
            status = status,
            difference = if (status == CashVarianceStatus.MATCHED) 0.0 else diff,
            absDifference = if (status == CashVarianceStatus.MATCHED) 0.0 else absDiff
        )
    }

    fun buildAvailableCashiers(
        members: List<ShopMember>,
        sales: List<SaleEntity>,
        debtPayments: List<DebtPaymentEntity>,
        closedStatements: List<ClosedCashierStatement>,
        currentSession: ShopSession
    ): List<CashierIdentity> {
        val byKey = linkedMapOf<String, CashierIdentity>()
        fun put(uid: String, name: String) {
            val cleanUid = uid.trim()
            val cleanName = name.trim().ifBlank { "الكاشير" }
            val key = if (cleanUid.isNotEmpty()) "uid:$cleanUid" else "name:${cleanName.lowercase()}"
            val existing = byKey[key]
            if (existing == null || (existing.name == "الكاشير" && cleanName != "الكاشير")) {
                byKey[key] = CashierIdentity(uid = cleanUid, name = cleanName)
            }
        }
        if (currentSession.role == UserRole.CASHIER) {
            put(currentSession.userId, currentSession.displayName.ifBlank { currentSession.email })
            return byKey.values.toList()
        }
        members.filter { it.active }.forEach { m ->
            put(m.uid, m.displayName.ifBlank { m.email })
        }
        put(currentSession.userId, currentSession.displayName.ifBlank { currentSession.email })
        sales.forEach { s ->
            put(s.cashierUid, s.cashierName)
        }
        debtPayments.forEach { p ->
            if (p.receivedByUid.isNotBlank() || p.receivedByName.isNotBlank()) {
                put(p.receivedByUid, p.receivedByName)
            }
        }
        closedStatements.forEach { c ->
            put(c.cashierUid, c.cashierName)
        }
        return byKey.values.toList()
    }

    fun toClosedStatement(
        snapshot: CashierStatementSnapshot,
        actualReceivedCash: Double,
        notes: String,
        closedByUid: String,
        closedByName: String,
        closedAtMillis: Long = System.currentTimeMillis()
    ): ClosedCashierStatement {
        val variance = calculateVariance(snapshot.expectedHandoverCash, actualReceivedCash)
        val uniqueDebtCustomers = snapshot.debtEntries
            .map { it.customerName.trim() }
            .filter { it.isNotBlank() }
            .distinct()
        return ClosedCashierStatement(
            cashierUid = snapshot.cashierUid,
            cashierName = snapshot.cashierName,
            periodKey = snapshot.period.name,
            periodLabel = snapshot.period.arabicLabel,
            periodStartMillis = snapshot.periodStartMillis,
            periodEndMillis = snapshot.periodEndMillis,
            operationsCount = snapshot.operationsCount,
            totalSalesAmount = snapshot.totalSalesAmount,
            totalProfitAmount = snapshot.totalProfitAmount,
            cashSalesAmount = snapshot.cashSalesAmount,
            debtSalesCount = snapshot.debtSalesCount,
            debtSalesTotal = snapshot.debtSalesTotal,
            debtCustomerNames = uniqueDebtCustomers,
            collectedDebtPaymentsCount = snapshot.collectedDebtPayments.size,
            collectedDebtPaymentsTotal = snapshot.collectedDebtPaymentsTotal,
            returnsCount = snapshot.returnsCount,
            returnsAmount = snapshot.returnsAmount,
            cashRefundsFromReturns = snapshot.cashRefundsFromReturns,
            exchangeCashPaidByCustomers = snapshot.exchangeCashPaidByCustomers,
            netSalesAmount = snapshot.netSalesAmount,
            expectedHandoverCash = snapshot.expectedHandoverCash,
            actualReceivedCash = actualReceivedCash,
            varianceAmount = variance.difference,
            varianceStatus = variance.status.name,
            notes = notes.trim().take(500),
            closedByUid = closedByUid,
            closedByName = closedByName.trim().ifBlank { "المدير" },
            closedAtMillis = closedAtMillis
        )
    }

    /**
     * Cash debt repayments collected today by a specific cashier are automatically included
     * in their expected handover cash on the repayment day.
     */
    fun cashDebtRepaymentsCollectedToday(
        debtPayments: List<DebtPaymentEntity>,
        cashierUid: String,
        cashierName: String,
        nowMillis: Long = System.currentTimeMillis()
    ): Double {
        val start = startOfDayMillis(nowMillis)
        val end = endOfDayMillis(nowMillis)
        return debtPayments
            .filter { payment ->
                payment.paidAt in start..end &&
                    !payment.paymentMethod.equals("RETURN", ignoreCase = true) &&
                    DebtPaymentMethod.fromStorageKey(payment.paymentMethod) == DebtPaymentMethod.CASH &&
                    matchesCashier(payment.receivedByUid, payment.receivedByName, cashierUid, cashierName)
            }
            .sumOf { it.amountPaid }
    }

    fun allCashDebtRepaymentsCollectedByCashier(
        debtPayments: List<DebtPaymentEntity>,
        cashierUid: String,
        cashierName: String
    ): Double {
        return debtPayments
            .filter { payment ->
                !payment.paymentMethod.equals("RETURN", ignoreCase = true) &&
                    DebtPaymentMethod.fromStorageKey(payment.paymentMethod) == DebtPaymentMethod.CASH &&
                    matchesCashier(payment.receivedByUid, payment.receivedByName, cashierUid, cashierName)
            }
            .sumOf { it.amountPaid }
    }
}
