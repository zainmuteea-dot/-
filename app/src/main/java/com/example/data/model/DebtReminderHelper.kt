package com.example.data.model

import com.example.data.local.DebtEntity
import com.example.ui.util.FormatUtils

/**
 * Pure-JVM helpers for building polite Arabic WhatsApp debt reminders and normalizing phone numbers.
 */
object DebtReminderHelper {

    /**
     * Strips formatting characters and converts local Yemeni numbers (07.../7...) into
     * international wa.me digits (9677...). Returns null if fewer than 7 digits exist.
     */
    fun sanitizeWhatsAppPhone(rawPhone: String): String? {
        var digits = rawPhone.filter { it.isDigit() }
        if (digits.startsWith("00")) {
            digits = digits.drop(2)
        }
        if (digits.length < 7) return null
        if (digits.length == 9 && digits.startsWith("7")) {
            return "967$digits"
        }
        if (digits.length == 10 && digits.startsWith("07")) {
            return "967${digits.drop(1)}"
        }
        return digits
    }

    fun buildDebtReminderText(
        debt: DebtEntity,
        shopName: String
    ): String = buildString {
        val storeLabel = shopName.ifBlank { "متجر المصنعة" }
        appendLine("السلام عليكم أخي ${debt.customerName}،")
        appendLine("تذكير ودي من $storeLabel بخصوص الرصيد المتبقي عليكم:")
        appendLine("• المبلغ المتبقي: ${FormatUtils.formatCurrency(debt.remainingAmount)}")
        if (debt.paidAmount > 0.0) {
            appendLine("• المسدد سابقاً: ${FormatUtils.formatCurrency(debt.paidAmount)} من أصل ${FormatUtils.formatCurrency(debt.amount)}")
        }
        appendLine("• تاريخ الاستحقاق: ${FormatUtils.formatDate(debt.dueDateMillis)}")
        if (debt.itemsSummary.isNotBlank()) {
            appendLine("• التفاصيل: ${debt.itemsSummary}")
        }
        append("شاكرين تعاونكم وحسن تعاملكم، ودمتم بخير.")
    }
}
