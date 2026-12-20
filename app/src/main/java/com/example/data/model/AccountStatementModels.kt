package com.example.data.model

import com.example.data.local.DebtPaymentEntity
import com.example.data.local.DebtWithPayments
import com.example.data.local.InvoiceWithItems
import com.example.data.local.SaleEntity
import com.example.data.local.SupplierDebtWithPayments
import com.example.data.local.SupplierPaymentEntity
import com.example.ui.util.FormatUtils
import java.util.Calendar

enum class StatementScope(val arabicLabel: String) {
    STORE_GENERAL("الصندوق العام"),
    CUSTOMERS("كشف حساب عميل"),
    SUPPLIERS("كشف حساب مورد")
}

enum class StatementPeriodFilter(val arabicLabel: String) {
    ALL("الكل"),
    TODAY("اليوم"),
    LAST_7_DAYS("آخر 7 أيام"),
    THIS_MONTH("هذا الشهر")
}

enum class LedgerDirection(val storeLabel: String, val customerLabel: String, val supplierLabel: String) {
    CREDIT(storeLabel = "وارد (دائن)", customerLabel = "سداد (له)", supplierLabel = "سداد للمورد (مدين)"),
    DEBIT(storeLabel = "منصرف (مدين)", customerLabel = "دين جديد (عليه)", supplierLabel = "فاتورة مورد (له)")
}

data class AccountStatementEntry(
    val id: String,
    val timestampMillis: Long,
    val title: String,
    val subtitle: String,
    val counterparty: String,
    val direction: LedgerDirection,
    val amount: Double,
    val paymentMethodLabel: String = "",
    val referenceNumber: String = "",
    val profitContribution: Double? = null,
    val runningBalance: Double = 0.0
)

data class AccountStatementSummary(
    val scope: StatementScope,
    val selectedEntityLabel: String,
    val periodFilter: StatementPeriodFilter,
    val totalInflowOrCredit: Double,
    val totalOutflowOrDebit: Double,
    val netBalance: Double,
    val entries: List<AccountStatementEntry>,
    val totalRealizedProfitInEntries: Double = 0.0
)

object AccountStatementBuilder {

    fun periodStartMillis(filter: StatementPeriodFilter, nowMillis: Long = System.currentTimeMillis()): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return when (filter) {
            StatementPeriodFilter.ALL -> 0L
            StatementPeriodFilter.TODAY -> cal.timeInMillis
            StatementPeriodFilter.LAST_7_DAYS -> {
                cal.add(Calendar.DAY_OF_YEAR, -6)
                cal.timeInMillis
            }
            StatementPeriodFilter.THIS_MONTH -> {
                cal.set(Calendar.DAY_OF_MONTH, 1)
                cal.timeInMillis
            }
        }
    }

    fun buildGeneralStoreStatement(
        invoices: List<InvoiceWithItems>,
        sales: List<SaleEntity>,
        debtPayments: List<DebtPaymentEntity>,
        supplierPayments: List<SupplierPaymentEntity>,
        periodFilter: StatementPeriodFilter,
        nowMillis: Long = System.currentTimeMillis()
    ): AccountStatementSummary {
        val minTime = periodStartMillis(periodFilter, nowMillis)
        val rawEntries = mutableListOf<AccountStatementEntry>()

        // Track timestamps covered by invoices so direct single-item sales aren't double-counted.
        val invoiceTimestamps = invoices.map { it.invoice.createdAt }.toSet()

        // 1. Cash Invoices = Cash Inflow (Credit to store treasury)
        invoices.forEach { invoiceWithItems ->
            val inv = invoiceWithItems.invoice
            if (inv.createdAt < minTime) return@forEach
            val isCreditInvoice = inv.paymentMethod == "DEBT" || inv.paymentMethod == "CREDIT"
            if (!isCreditInvoice) {
                val itemsPreview = invoiceWithItems.items
                    .take(2)
                    .joinToString("، ") { "${it.productName} ×${it.quantity}" }
                val moreSuffix = if (invoiceWithItems.items.size > 2) " +${invoiceWithItems.items.size - 2}" else ""
                rawEntries += AccountStatementEntry(
                    id = "inv_${inv.id}",
                    timestampMillis = inv.createdAt,
                    title = "فاتورة مبيعات نقدية ${inv.invoiceNumber}",
                    subtitle = buildString {
                        if (itemsPreview.isNotBlank()) append("$itemsPreview$moreSuffix • ")
                        append(inv.cashierName)
                        if (inv.discount > 0.0) {
                            append(" • خصم ${FormatUtils.formatNumber(inv.discount)}")
                        }
                    },
                    counterparty = inv.customerName.ifBlank { "عميل نقدي" },
                    direction = LedgerDirection.CREDIT,
                    amount = inv.totalAmount,
                    paymentMethodLabel = "نقدي (كاشير)",
                    profitContribution = inv.totalProfit
                )
            }
        }

        // 2. Standalone cash sales not created through an invoice (direct sell from inventory)
        sales.forEach { sale ->
            if (sale.soldAt < minTime) return@forEach
            if (sale.soldAt in invoiceTimestamps) return@forEach
            rawEntries += AccountStatementEntry(
                id = "sale_${sale.id}",
                timestampMillis = sale.soldAt,
                title = "بيع صنف: ${sale.productName} (×${sale.quantitySold})",
                subtitle = "جملة ${FormatUtils.formatNumber(sale.unitWholesalePrice)} • بيع ${FormatUtils.formatNumber(sale.unitRetailPrice)} • ${sale.cashierName}",
                counterparty = "مبيعات المخزون",
                direction = LedgerDirection.CREDIT,
                amount = sale.totalAmount,
                paymentMethodLabel = "نقدي / مباشر",
                profitContribution = sale.totalProfit
            )
        }

        // 3. Customer Debt Collections = Inflow (Credit to store treasury)
        debtPayments.forEach { payment ->
            if (payment.paidAt < minTime) return@forEach
            if (payment.paymentMethod.equals("RETURN", ignoreCase = true)) return@forEach
            val method = DebtPaymentMethod.fromStorageKey(payment.paymentMethod)
            rawEntries += AccountStatementEntry(
                id = "dpay_${payment.id}",
                timestampMillis = payment.paidAt,
                title = "تحصيل دين من ${payment.customerName}",
                subtitle = payment.notes.ifBlank { method.paidLabel },
                counterparty = payment.customerName,
                direction = LedgerDirection.CREDIT,
                amount = payment.amountPaid,
                paymentMethodLabel = method.arabicLabel,
                referenceNumber = payment.referenceNumber
            )
        }

        // 4. Payments to Suppliers = Outflow (Debit from store treasury)
        supplierPayments.forEach { payment ->
            if (payment.paidAt < minTime) return@forEach
            val method = DebtPaymentMethod.fromStorageKey(payment.paymentMethod)
            rawEntries += AccountStatementEntry(
                id = "spay_${payment.id}",
                timestampMillis = payment.paidAt,
                title = "سداد للمورد: ${payment.supplierName}",
                subtitle = payment.notes.ifBlank { method.paidLabel },
                counterparty = payment.supplierName,
                direction = LedgerDirection.DEBIT,
                amount = payment.amountPaid,
                paymentMethodLabel = method.arabicLabel,
                referenceNumber = payment.referenceNumber
            )
        }

        val sortedChronological = rawEntries.sortedBy { it.timestampMillis }
        var running = 0.0
        val withRunning = sortedChronological.map { entry ->
            running += if (entry.direction == LedgerDirection.CREDIT) entry.amount else -entry.amount
            entry.copy(runningBalance = running)
        }.reversed() // Newest first for display

        val totalInflow = rawEntries.filter { it.direction == LedgerDirection.CREDIT }.sumOf { it.amount }
        val totalOutflow = rawEntries.filter { it.direction == LedgerDirection.DEBIT }.sumOf { it.amount }
        val totalProfit = rawEntries.mapNotNull { it.profitContribution }.sum()

        return AccountStatementSummary(
            scope = StatementScope.STORE_GENERAL,
            selectedEntityLabel = "الصندوق العام لمتجر المصنعة",
            periodFilter = periodFilter,
            totalInflowOrCredit = totalInflow,
            totalOutflowOrDebit = totalOutflow,
            netBalance = totalInflow - totalOutflow,
            entries = withRunning,
            totalRealizedProfitInEntries = totalProfit
        )
    }

    fun buildCustomerStatement(
        debtsWithPayments: List<DebtWithPayments>,
        selectedCustomer: String?, // null = all customers
        periodFilter: StatementPeriodFilter,
        nowMillis: Long = System.currentTimeMillis()
    ): AccountStatementSummary {
        val minTime = periodStartMillis(periodFilter, nowMillis)
        val filteredDebts = if (selectedCustomer.isNullOrBlank()) {
            debtsWithPayments
        } else {
            debtsWithPayments.filter { it.debt.customerName.trim().equals(selectedCustomer.trim(), ignoreCase = true) }
        }

        val rawEntries = mutableListOf<AccountStatementEntry>()

        filteredDebts.forEach { dwp ->
            val debt = dwp.debt
            if (debt.createdAt >= minTime) {
                rawEntries += AccountStatementEntry(
                    id = "cdebt_${debt.id}",
                    timestampMillis = debt.createdAt,
                    title = "تسجيل دين: ${debt.customerName}",
                    subtitle = debt.notes.ifBlank { "استحقاق ${FormatUtils.formatDate(debt.dueDateMillis)}" },
                    counterparty = debt.customerName,
                    direction = LedgerDirection.DEBIT, // Customer owes us (+balance owed)
                    amount = debt.amount,
                    paymentMethodLabel = "آجل"
                )
            }
            dwp.payments.forEach { payment ->
                if (payment.paidAt >= minTime) {
                    val isReturnCredit = payment.paymentMethod.equals("RETURN", ignoreCase = true)
                    val method = DebtPaymentMethod.fromStorageKey(payment.paymentMethod)
                    val methodLabel = if (isReturnCredit) "خصم مرتجع" else method.arabicLabel
                    val paidLabel = if (isReturnCredit) "خصم مرتجع من الدين" else method.paidLabel
                    rawEntries += AccountStatementEntry(
                        id = "cpay_${payment.id}",
                        timestampMillis = payment.paidAt,
                        title = if (isReturnCredit) "مرتجع مخصوم من ${payment.customerName}" else "سداد من ${payment.customerName}",
                        subtitle = payment.notes.ifBlank { paidLabel },
                        counterparty = payment.customerName,
                        direction = LedgerDirection.CREDIT, // Reduces customer debt
                        amount = payment.amountPaid,
                        paymentMethodLabel = methodLabel,
                        referenceNumber = payment.referenceNumber
                    )
                }
            }
        }

        val sortedChronological = rawEntries.sortedBy { it.timestampMillis }
        var runningOwed = 0.0
        val withRunning = sortedChronological.map { entry ->
            runningOwed += if (entry.direction == LedgerDirection.DEBIT) entry.amount else -entry.amount
            entry.copy(runningBalance = runningOwed.coerceAtLeast(0.0))
        }.reversed()

        val totalDebits = rawEntries.filter { it.direction == LedgerDirection.DEBIT }.sumOf { it.amount }
        val totalCredits = rawEntries.filter { it.direction == LedgerDirection.CREDIT }.sumOf { it.amount }

        return AccountStatementSummary(
            scope = StatementScope.CUSTOMERS,
            selectedEntityLabel = selectedCustomer?.takeIf { it.isNotBlank() } ?: "جميع العملاء",
            periodFilter = periodFilter,
            totalInflowOrCredit = totalCredits,
            totalOutflowOrDebit = totalDebits,
            netBalance = (totalDebits - totalCredits).coerceAtLeast(0.0),
            entries = withRunning
        )
    }

    fun buildSupplierStatement(
        supplierDebtsWithPayments: List<SupplierDebtWithPayments>,
        selectedSupplierName: String?, // null = all suppliers
        periodFilter: StatementPeriodFilter,
        nowMillis: Long = System.currentTimeMillis()
    ): AccountStatementSummary {
        val minTime = periodStartMillis(periodFilter, nowMillis)
        val filtered = if (selectedSupplierName.isNullOrBlank()) {
            supplierDebtsWithPayments
        } else {
            supplierDebtsWithPayments.filter {
                it.debt.supplierName.trim().equals(selectedSupplierName.trim(), ignoreCase = true)
            }
        }

        val rawEntries = mutableListOf<AccountStatementEntry>()

        filtered.forEach { sdwp ->
            val debt = sdwp.debt
            if (debt.createdAt >= minTime) {
                rawEntries += AccountStatementEntry(
                    id = "sdebt_${debt.id}",
                    timestampMillis = debt.createdAt,
                    title = "فاتورة مورد: ${debt.supplierName}",
                    subtitle = debt.description.ifBlank { debt.notes }.ifBlank { "استحقاق ${FormatUtils.formatDate(debt.dueDateMillis)}" },
                    counterparty = debt.supplierName,
                    direction = LedgerDirection.DEBIT, // Amount we owe supplier
                    amount = debt.totalAmount,
                    paymentMethodLabel = "مشتريات آجلة"
                )
            }
            sdwp.payments.forEach { payment ->
                if (payment.paidAt >= minTime) {
                    val method = DebtPaymentMethod.fromStorageKey(payment.paymentMethod)
                    rawEntries += AccountStatementEntry(
                        id = "suppay_${payment.id}",
                        timestampMillis = payment.paidAt,
                        title = "دفعة للمورد ${payment.supplierName}",
                        subtitle = payment.notes.ifBlank { method.paidLabel },
                        counterparty = payment.supplierName,
                        direction = LedgerDirection.CREDIT, // Reduces payable to supplier
                        amount = payment.amountPaid,
                        paymentMethodLabel = method.arabicLabel,
                        referenceNumber = payment.referenceNumber
                    )
                }
            }
        }

        val sortedChronological = rawEntries.sortedBy { it.timestampMillis }
        var runningPayable = 0.0
        val withRunning = sortedChronological.map { entry ->
            runningPayable += if (entry.direction == LedgerDirection.DEBIT) entry.amount else -entry.amount
            entry.copy(runningBalance = runningPayable.coerceAtLeast(0.0))
        }.reversed()

        val totalOwed = rawEntries.filter { it.direction == LedgerDirection.DEBIT }.sumOf { it.amount }
        val totalPaid = rawEntries.filter { it.direction == LedgerDirection.CREDIT }.sumOf { it.amount }

        return AccountStatementSummary(
            scope = StatementScope.SUPPLIERS,
            selectedEntityLabel = selectedSupplierName?.takeIf { it.isNotBlank() } ?: "جميع الموردين",
            periodFilter = periodFilter,
            totalInflowOrCredit = totalPaid,
            totalOutflowOrDebit = totalOwed,
            netBalance = (totalOwed - totalPaid).coerceAtLeast(0.0),
            entries = withRunning
        )
    }

    fun formatShareableStatementText(summary: AccountStatementSummary): String {
        val headerTitle = when (summary.scope) {
            StatementScope.STORE_GENERAL -> "كشف الحساب العام — متجر المصنعة"
            StatementScope.CUSTOMERS -> "كشف حساب عميل — متجر المصنعة"
            StatementScope.SUPPLIERS -> "كشف حساب مورد — متجر المصنعة"
        }
        val creditLabel = when (summary.scope) {
            StatementScope.STORE_GENERAL -> "إجمالي الوارد (دائن)"
            StatementScope.CUSTOMERS -> "إجمالي المسدد (له)"
            StatementScope.SUPPLIERS -> "إجمالي المدفوع للمورد"
        }
        val debitLabel = when (summary.scope) {
            StatementScope.STORE_GENERAL -> "إجمالي المنصرف (مدين)"
            StatementScope.CUSTOMERS -> "إجمالي الديون (عليه)"
            StatementScope.SUPPLIERS -> "إجمالي المشتريات/المستحق"
        }
        val netLabel = when (summary.scope) {
            StatementScope.STORE_GENERAL -> "صافي رصيد الصندوق"
            StatementScope.CUSTOMERS -> "الرصيد المتبقي على العميل"
            StatementScope.SUPPLIERS -> "الرصيد المتبقي للمورد"
        }

        return buildString {
            appendLine(headerTitle)
            appendLine("الحساب: ${summary.selectedEntityLabel}")
            appendLine("الفترة: ${summary.periodFilter.arabicLabel}")
            appendLine("تاريخ الكشف: ${FormatUtils.formatDateTime(System.currentTimeMillis())}")
            appendLine("━━━━━━━━━━━━━━━━━━━━")
            appendLine("$creditLabel: ${FormatUtils.formatCurrency(summary.totalInflowOrCredit)}")
            appendLine("$debitLabel: ${FormatUtils.formatCurrency(summary.totalOutflowOrDebit)}")
            appendLine("$netLabel: ${FormatUtils.formatCurrency(summary.netBalance)}")
            appendLine("عدد الحركات: ${summary.entries.size}")
            appendLine("━━━━━━━━━━━━━━━━━━━━")
            if (summary.entries.isEmpty()) {
                appendLine("لا توجد حركات مالية خلال هذه الفترة.")
            } else {
                summary.entries.take(30).forEachIndexed { idx, entry ->
                    val sign = when (summary.scope) {
                        StatementScope.STORE_GENERAL -> if (entry.direction == LedgerDirection.CREDIT) "+" else "-"
                        StatementScope.CUSTOMERS, StatementScope.SUPPLIERS ->
                            if (entry.direction == LedgerDirection.DEBIT) "+" else "-"
                    }
                    appendLine("${idx + 1}. ${entry.title}")
                    appendLine("   التاريخ: ${FormatUtils.formatDateTime(entry.timestampMillis)}")
                    appendLine("   المبلغ: $sign${FormatUtils.formatCurrency(entry.amount)} | الرصيد: ${FormatUtils.formatCurrency(entry.runningBalance)}")
                    if (entry.paymentMethodLabel.isNotBlank()) {
                        val refPart = if (entry.referenceNumber.isNotBlank()) " (مرجع: ${entry.referenceNumber})" else ""
                        appendLine("   الطريقة: ${entry.paymentMethodLabel}$refPart")
                    }
                }
                if (summary.entries.size > 30) {
                    appendLine("... وعدد ${summary.entries.size - 30} حركة إضافية في التطبيق.")
                }
            }
        }
    }

    fun formatShareableFinancialReport(
        report: FinancialReportSnapshot,
        totalExpectedInventoryProfit: Double,
        totalUnpaidCustomerDebts: Double,
        totalUnpaidSupplierDebts: Double
    ): String {
        return buildString {
            appendLine("التقرير المالي وتفاصيل الأرباح — متجر المصنعة")
            appendLine("تاريخ التقرير: ${FormatUtils.formatDateTime(System.currentTimeMillis())}")
            appendLine("━━━━━━━━━━━━━━━━━━━━")
            appendLine("أرباح اليوم: ${FormatUtils.formatCurrency(report.todayProfit)} (مبيعات: ${FormatUtils.formatCurrency(report.todayRevenue)})")
            appendLine("أرباح الشهر الحالي: ${FormatUtils.formatCurrency(report.thisMonthProfit)} (مبيعات: ${FormatUtils.formatCurrency(report.thisMonthRevenue)})")
            appendLine("━━━━━━━━━━━━━━━━━━━━")
            appendLine("معادلة الأرباح التراكمية:")
            appendLine("• إجمالي البيع (قبل الخصم): ${FormatUtils.formatCurrency(report.allTimeGrossRetail)}")
            appendLine("• (-) تكلفة الجملة: ${FormatUtils.formatCurrency(report.allTimeCost)}")
            appendLine("• (-) الخصومات: ${FormatUtils.formatCurrency(report.allTimeDiscounts)}")
            appendLine("• (=) صافي الربح المحقق: ${FormatUtils.formatCurrency(report.allTimeProfit)}")
            appendLine("• نسبة هامش الربح: ${FormatUtils.formatPercent(report.profitMarginPercent)}")
            appendLine("• الربح المتوقع في المخزون الحالي: ${FormatUtils.formatCurrency(totalExpectedInventoryProfit)}")
            appendLine("━━━━━━━━━━━━━━━━━━━━")
            appendLine("موقف الحسابات:")
            appendLine("• فواتير نقدية: ${FormatUtils.formatCurrency(report.cashInvoicesTotal)}")
            appendLine("• فواتير آجلة: ${FormatUtils.formatCurrency(report.creditInvoicesTotal)}")
            appendLine("• ديون مستحقة لنا عند العملاء: ${FormatUtils.formatCurrency(totalUnpaidCustomerDebts)}")
            appendLine("• ديون مستحقة علينا للموردين: ${FormatUtils.formatCurrency(totalUnpaidSupplierDebts)}")
        }
    }
}
