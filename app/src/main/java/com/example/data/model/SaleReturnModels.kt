package com.example.data.model

import com.example.data.local.DebtEntity
import com.example.data.local.InvoiceWithItems
import com.example.data.local.ProductEntity
import com.example.ui.util.FormatUtils
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

enum class ReturnReason(
    val storageKey: String,
    val arabicLabel: String
) {
    DAMAGED("damaged", "تالف"),
    WRONG_SIZE_OR_COLOR("wrong_variant", "مقاس أو لون غلط"),
    CHANGED_MIND("changed_mind", "العميل غيّر رأيه"),
    OTHER("other", "أخرى");

    companion object {
        fun fromStorageKey(raw: String?): ReturnReason =
            entries.firstOrNull {
                it.storageKey.equals(raw?.trim(), ignoreCase = true) ||
                    it.arabicLabel == raw?.trim()
            } ?: OTHER
    }
}

enum class ReturnItemCondition(
    val storageKey: String,
    val arabicLabel: String,
    val restocksInventory: Boolean
) {
    RESELLABLE("resellable", "صالح للبيع", true),
    DAMAGED("damaged", "تالف (خسارة)", false);

    companion object {
        fun fromStorageKey(raw: String?): ReturnItemCondition =
            entries.firstOrNull {
                it.storageKey.equals(raw?.trim(), ignoreCase = true)
            } ?: RESELLABLE
    }
}

enum class ReturnRefundMethod(
    val storageKey: String,
    val arabicLabel: String,
    val shortLabel: String
) {
    CASH("CASH", "كاش (رد نقدي)", "كاش"),
    DEBT_DEDUCTION("DEBT_DEDUCTION", "خصم من دين العميل", "خصم من الدين"),
    EXCHANGE("EXCHANGE", "استبدال بصنف آخر", "استبدال");

    companion object {
        fun fromStorageKey(raw: String?): ReturnRefundMethod =
            entries.firstOrNull {
                it.storageKey.equals(raw?.trim(), ignoreCase = true)
            } ?: CASH
    }
}

enum class SaleReturnStatus(
    val storageKey: String,
    val arabicLabel: String
) {
    ACTIVE("active", "ساري"),
    VOIDED("voided", "ملغي");

    companion object {
        fun fromStorageKey(raw: String?): SaleReturnStatus =
            entries.firstOrNull {
                it.storageKey.equals(raw?.trim(), ignoreCase = true)
            } ?: ACTIVE
    }
}

data class SaleReturnLineItem(
    val productId: Long = 0L,
    val productDocId: String = "",
    val productName: String = "",
    val quantity: Int = 1,
    val maxReturnableQty: Int = 1,
    val unitPrice: Double = 0.0,
    val unitCost: Double = 0.0,
    val condition: String = ReturnItemCondition.RESELLABLE.storageKey
) {
    val conditionEnum: ReturnItemCondition
        get() = ReturnItemCondition.fromStorageKey(condition)

    val lineTotal: Double
        get() = (unitPrice * quantity).coerceAtLeast(0.0)

    val lineCost: Double
        get() = (unitCost * quantity).coerceAtLeast(0.0)

    /**
     * Financial profit impact of returning this line:
     * - Resellable: item goes back into stock, so only the profit margin is lost.
     * - Damaged: item does NOT go back into stock, so the full selling price is lost (margin + cost loss).
     */
    val profitLossImpact: Double
        get() = if (conditionEnum.restocksInventory) {
            (unitPrice - unitCost) * quantity
        } else {
            unitPrice * quantity
        }

    val damagedCostLoss: Double
        get() = if (conditionEnum.restocksInventory) 0.0 else lineCost
}

data class SaleReturnReplacementItem(
    val productId: Long = 0L,
    val productDocId: String = "",
    val productName: String = "",
    val quantity: Int = 1,
    val unitPrice: Double = 0.0,
    val unitCost: Double = 0.0
) {
    val lineTotal: Double
        get() = (unitPrice * quantity).coerceAtLeast(0.0)

    val lineProfit: Double
        get() = (unitPrice - unitCost) * quantity
}

data class SaleReturnRecord(
    val id: String = "",
    val returnNumber: String = "",
    val invoiceId: Long = 0L,
    val invoiceNumber: String = "",
    val customerName: String = "",
    val customerPhone: String = "",
    val reason: String = ReturnReason.OTHER.storageKey,
    val notes: String = "",
    val refundMethod: String = ReturnRefundMethod.CASH.storageKey,
    val items: List<SaleReturnLineItem> = emptyList(),
    val replacementItems: List<SaleReturnReplacementItem> = emptyList(),
    val totalReturnAmount: Double = 0.0,
    val replacementTotalAmount: Double = 0.0,
    val totalCostLoss: Double = 0.0,
    val totalProfitImpact: Double = 0.0,
    val cashRefundAmount: Double = 0.0,
    val exchangeCashPaidByCustomer: Double = 0.0,
    val debtId: Long = 0L,
    val debtDeductedAmount: Double = 0.0,
    val status: String = SaleReturnStatus.ACTIVE.storageKey,
    val createdByUid: String = "",
    val createdByName: String = "",
    val createdAtMillis: Long = System.currentTimeMillis(),
    val voidedByUid: String = "",
    val voidedByName: String = "",
    val voidedReason: String = "",
    val voidedAtMillis: Long = 0L
) {
    val reasonEnum: ReturnReason
        get() = ReturnReason.fromStorageKey(reason)

    val refundMethodEnum: ReturnRefundMethod
        get() = ReturnRefundMethod.fromStorageKey(refundMethod)

    val statusEnum: SaleReturnStatus
        get() = SaleReturnStatus.fromStorageKey(status)

    val isActive: Boolean
        get() = statusEnum == SaleReturnStatus.ACTIVE

    val isVoided: Boolean
        get() = statusEnum == SaleReturnStatus.VOIDED

    val totalReturnedUnits: Int
        get() = items.sumOf { it.quantity }

    val itemsSummary: String
        get() = items.joinToString("، ") { "${it.productName} ×${it.quantity}" }.ifBlank { "—" }

    val exchangeDifference: Double
        get() = replacementTotalAmount - totalReturnAmount
}

data class ReturnRefundRuleResult(
    val allowedMethods: List<ReturnRefundMethod>,
    val forcedDebtDeduction: Boolean,
    val remainingInvoiceDebt: Double,
    val explanation: String? = null
)

object SaleReturnCalculator {

    fun generateReturnNumber(nowMillis: Long = System.currentTimeMillis()): String {
        val datePart = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date(nowMillis))
        val suffix = ((nowMillis % 10000L).toInt()).toString().padStart(4, '0')
        return "RET-$datePart-$suffix"
    }

    /**
     * Computes already-returned quantities per productId for a given invoice
     * using ONLY active (non-voided) return records.
     */
    fun returnedQtyByProductForInvoice(
        invoiceId: Long,
        existingReturns: List<SaleReturnRecord>
    ): Map<Long, Int> {
        if (invoiceId <= 0L) return emptyMap()
        val totals = mutableMapOf<Long, Int>()
        existingReturns
            .asSequence()
            .filter { it.isActive && it.invoiceId == invoiceId }
            .forEach { ret ->
                ret.items.forEach { line ->
                    if (line.productId > 0L) {
                        totals[line.productId] = (totals[line.productId] ?: 0) + line.quantity
                    }
                }
            }
        return totals
    }

    fun returnedTotalForInvoice(
        invoiceId: Long,
        existingReturns: List<SaleReturnRecord>
    ): Double {
        if (invoiceId <= 0L) return 0.0
        return existingReturns
            .asSequence()
            .filter { it.isActive && it.invoiceId == invoiceId }
            .sumOf { it.totalReturnAmount }
    }

    fun invoiceHasActiveReturn(
        invoiceId: Long,
        existingReturns: List<SaleReturnRecord>
    ): Boolean {
        if (invoiceId <= 0L) return false
        return existingReturns.any { it.isActive && it.invoiceId == invoiceId }
    }

    /**
     * Finds the best matching unpaid debt for an invoice by customer name or invoice number in notes.
     */
    fun findMatchingUnpaidDebt(
        invoiceWithItems: InvoiceWithItems?,
        customerName: String,
        debts: List<DebtEntity>
    ): DebtEntity? {
        val unpaid = debts.filter { !it.isPaid && it.remainingAmount > 0.001 }
        if (unpaid.isEmpty()) return null
        val invNum = invoiceWithItems?.invoice?.invoiceNumber?.trim().orEmpty()
        if (invNum.isNotEmpty()) {
            unpaid.firstOrNull { it.notes.contains(invNum, ignoreCase = true) }?.let { return it }
        }
        val cleanName = customerName.trim().ifBlank { invoiceWithItems?.invoice?.customerName?.trim().orEmpty() }
        if (cleanName.isNotEmpty()) {
            unpaid.firstOrNull { it.customerName.trim().equals(cleanName, ignoreCase = true) }?.let { return it }
        }
        return null
    }

    /**
     * Enforces the critical rule:
     * If the original sale was on debt and has NOT been settled yet, refund MUST be deducted
     * from debt rather than paid in cash, so the customer cannot take cash they never paid.
     */
    fun resolveAllowedRefundMethods(
        invoiceWithItems: InvoiceWithItems?,
        matchingDebt: DebtEntity?,
        existingReturns: List<SaleReturnRecord>
    ): ReturnRefundRuleResult {
        if (invoiceWithItems != null) {
            val inv = invoiceWithItems.invoice
            val isDebtInv = inv.isDebtInvoice
            val priorReturned = returnedTotalForInvoice(inv.id, existingReturns)
            val remainingDebtEstimate = when {
                matchingDebt != null && !matchingDebt.isPaid -> matchingDebt.remainingAmount
                isDebtInv -> (inv.effectiveDebtAmount - priorReturned).coerceAtLeast(0.0)
                else -> 0.0
            }
            if (isDebtInv && remainingDebtEstimate > 0.01) {
                return ReturnRefundRuleResult(
                    allowedMethods = listOf(ReturnRefundMethod.DEBT_DEDUCTION),
                    forcedDebtDeduction = true,
                    remainingInvoiceDebt = remainingDebtEstimate,
                    explanation = "هذه الفاتورة بيع بالدين ولم تُسدد بعد (المتبقي: ${FormatUtils.formatCurrency(remainingDebtEstimate)}). يجب أن يكون الرد خصمًا من الدين لا كاش."
                )
            }
        }
        return ReturnRefundRuleResult(
            allowedMethods = listOf(
                ReturnRefundMethod.CASH,
                ReturnRefundMethod.DEBT_DEDUCTION,
                ReturnRefundMethod.EXCHANGE
            ),
            forcedDebtDeduction = false,
            remainingInvoiceDebt = matchingDebt?.remainingAmount ?: 0.0
        )
    }

    data class ReturnFinancialBreakdown(
        val totalReturnAmount: Double,
        val replacementTotalAmount: Double,
        val totalCostLoss: Double,
        val totalProfitImpact: Double,
        val cashRefundAmount: Double,
        val exchangeCashPaidByCustomer: Double,
        val debtDeductedAmount: Double
    )

    fun computeBreakdown(
        items: List<SaleReturnLineItem>,
        replacementItems: List<SaleReturnReplacementItem>,
        refundMethod: ReturnRefundMethod,
        maxDebtDeduction: Double = Double.MAX_VALUE
    ): ReturnFinancialBreakdown {
        val totalReturn = items.sumOf { it.lineTotal }.coerceAtLeast(0.0)
        val totalCostLoss = items.sumOf { it.damagedCostLoss }.coerceAtLeast(0.0)
        val totalProfitImpact = items.sumOf { it.profitLossImpact }
        val replacementTotal = if (refundMethod == ReturnRefundMethod.EXCHANGE) {
            replacementItems.sumOf { it.lineTotal }.coerceAtLeast(0.0)
        } else {
            0.0
        }

        val cashRefund: Double
        val customerPays: Double
        val debtDeducted: Double

        when (refundMethod) {
            ReturnRefundMethod.CASH -> {
                cashRefund = totalReturn
                customerPays = 0.0
                debtDeducted = 0.0
            }
            ReturnRefundMethod.DEBT_DEDUCTION -> {
                debtDeducted = totalReturn.coerceAtMost(maxDebtDeduction.coerceAtLeast(0.0))
                cashRefund = 0.0
                customerPays = 0.0
            }
            ReturnRefundMethod.EXCHANGE -> {
                val diff = replacementTotal - totalReturn
                if (diff > 0.001) {
                    customerPays = diff
                    cashRefund = 0.0
                } else if (diff < -0.001) {
                    customerPays = 0.0
                    cashRefund = abs(diff)
                } else {
                    customerPays = 0.0
                    cashRefund = 0.0
                }
                debtDeducted = 0.0
            }
        }

        return ReturnFinancialBreakdown(
            totalReturnAmount = totalReturn,
            replacementTotalAmount = replacementTotal,
            totalCostLoss = totalCostLoss,
            totalProfitImpact = totalProfitImpact,
            cashRefundAmount = cashRefund,
            exchangeCashPaidByCustomer = customerPays,
            debtDeductedAmount = debtDeducted
        )
    }

    fun filterInvoices(
        invoices: List<InvoiceWithItems>,
        query: String,
        todayOnly: Boolean,
        nowMillis: Long = System.currentTimeMillis()
    ): List<InvoiceWithItems> {
        val clean = query.trim()
        val startOfToday = CashierStatementCalculator.startOfDayMillis(nowMillis)
        return invoices
            .filter { entry ->
                val matchesToday = !todayOnly || entry.invoice.createdAt >= startOfToday
                val matchesQuery = if (clean.isEmpty()) true else {
                    entry.invoice.invoiceNumber.contains(clean, ignoreCase = true) ||
                        entry.invoice.customerName.contains(clean, ignoreCase = true) ||
                        entry.items.any { it.productName.contains(clean, ignoreCase = true) }
                }
                matchesToday && matchesQuery
            }
            .sortedByDescending { it.invoice.createdAt }
    }

    fun buildLinesFromInvoice(
        invoiceWithItems: InvoiceWithItems,
        productsById: Map<Long, ProductEntity>,
        existingReturns: List<SaleReturnRecord>
    ): List<SaleReturnLineItem> {
        val alreadyReturned = returnedQtyByProductForInvoice(invoiceWithItems.invoice.id, existingReturns)
        return invoiceWithItems.items.mapNotNull { invItem ->
            val returnedSoFar = alreadyReturned[invItem.productId] ?: 0
            val maxQty = (invItem.quantity - returnedSoFar).coerceAtLeast(0)
            if (maxQty <= 0) return@mapNotNull null
            val product = productsById[invItem.productId]
            val unitCost = when {
                invItem.unitWholesalePrice > 0.0 -> invItem.unitWholesalePrice
                product != null && product.wholesalePrice > 0.0 -> product.wholesalePrice
                else -> 0.0
            }
            SaleReturnLineItem(
                productId = invItem.productId,
                productDocId = "",
                productName = invItem.productName,
                quantity = 1.coerceAtMost(maxQty),
                maxReturnableQty = maxQty,
                unitPrice = invItem.unitRetailPrice,
                unitCost = unitCost,
                condition = ReturnItemCondition.RESELLABLE.storageKey
            )
        }
    }
}
