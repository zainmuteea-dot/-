package com.example.data.model

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

enum class ExpenseCategory(
    val storageKey: String,
    val arabicLabel: String
) {
    RENT("rent", "إيجار"),
    ELECTRICITY("electricity", "كهرباء ومياه"),
    SALARIES("salaries", "رواتب وأجور"),
    SUPPLIES("supplies", "مستلزمات متجر"),
    TRANSPORT("transport", "نقل وتوصيل"),
    MAINTENANCE("maintenance", "صيانة"),
    OTHER("other", "مصروفات أخرى");

    companion object {
        fun fromStorageKey(raw: String?): ExpenseCategory =
            entries.firstOrNull { it.storageKey.equals(raw?.trim(), ignoreCase = true) } ?: OTHER
    }
}

data class ExpenseRecord(
    val id: String = "",
    val title: String = "",
    val category: String = ExpenseCategory.OTHER.storageKey,
    val amount: Double = 0.0,
    val notes: String = "",
    val paidAtMillis: Long = 0L,
    val createdByUid: String = "",
    val createdByName: String = "",
    val createdAtMillis: Long = 0L
) {
    val categoryEnum: ExpenseCategory
        get() = ExpenseCategory.fromStorageKey(category)
}

data class ExpenseSummary(
    val todayTotal: Double = 0.0,
    val thisMonthTotal: Double = 0.0,
    val allTimeTotal: Double = 0.0,
    val byCategory: List<Pair<ExpenseCategory, Double>> = emptyList(),
    val count: Int = 0
)

object ExpenseCalculator {

    fun summarize(
        expenses: List<ExpenseRecord>,
        nowMillis: Long = System.currentTimeMillis()
    ): ExpenseSummary {
        if (expenses.isEmpty()) return ExpenseSummary()

        val todayStart = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val monthStart = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val todayTotal = expenses.filter { it.paidAtMillis >= todayStart }.sumOf { it.amount }
        val monthTotal = expenses.filter { it.paidAtMillis >= monthStart }.sumOf { it.amount }
        val allTimeTotal = expenses.sumOf { it.amount }
        val byCat = expenses
            .groupBy { it.categoryEnum }
            .map { (cat, list) -> cat to list.sumOf { it.amount } }
            .sortedByDescending { it.second }

        return ExpenseSummary(
            todayTotal = todayTotal,
            thisMonthTotal = monthTotal,
            allTimeTotal = allTimeTotal,
            byCategory = byCat,
            count = expenses.size
        )
    }

    fun buildCsvContent(
        expenses: List<ExpenseRecord>,
        shopName: String
    ): String = buildString {
        append('\uFEFF')
        val dateFmt = SimpleDateFormat("yyyy/MM/dd", Locale.US)
        appendLine("المتجر,${FinancialReportCalculator.escapeCsvCell(shopName.ifBlank { "متجر المصنعة" })}")
        appendLine("التقرير,${FinancialReportCalculator.escapeCsvCell("سجل المصروفات التشغيلية")}")
        appendLine("إجمالي المصروفات,${String.format(Locale.US, "%.2f", expenses.sumOf { it.amount })}")
        appendLine("عدد السجلات,${expenses.size}")
        appendLine()
        appendLine("التاريخ,البند,التصنيف,المبلغ,بواسطة,ملاحظات")
        expenses.sortedByDescending { it.paidAtMillis }.forEach { e ->
            appendLine(
                listOf(
                    dateFmt.format(Date(e.paidAtMillis)),
                    FinancialReportCalculator.escapeCsvCell(e.title),
                    FinancialReportCalculator.escapeCsvCell(e.categoryEnum.arabicLabel),
                    String.format(Locale.US, "%.2f", e.amount),
                    FinancialReportCalculator.escapeCsvCell(e.createdByName),
                    FinancialReportCalculator.escapeCsvCell(e.notes)
                ).joinToString(",")
            )
        }
    }
}
