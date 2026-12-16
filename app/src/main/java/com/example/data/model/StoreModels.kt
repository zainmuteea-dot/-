package com.example.data.model

import androidx.annotation.StringRes
import com.example.R

enum class ProductCategory(
    val storageKey: String,
    @StringRes val labelRes: Int,
    val arabicLabel: String
) {
    STATIONERY("STATIONERY", R.string.category_stationery, "أدوات مكتبية"),
    ELECTRONICS("ELECTRONICS", R.string.category_electronics, "إلكترونيات"),
    TOYS("TOYS", R.string.category_toys, "ألعاب أطفال");

    companion object {
        fun fromStorageKey(key: String): ProductCategory {
            return entries.firstOrNull { it.storageKey == key || it.arabicLabel == key } ?: STATIONERY
        }
    }
}

enum class CategoryFilter(val arabicLabel: String) {
    ALL("الكل"),
    STATIONERY("أدوات مكتبية"),
    ELECTRONICS("إلكترونيات"),
    TOYS("ألعاب أطفال"),
    LOW_STOCK("نواقص (< 5)");

    fun matches(categoryKey: String, stockQuantity: Int): Boolean {
        return when (this) {
            ALL -> true
            STATIONERY -> ProductCategory.fromStorageKey(categoryKey) == ProductCategory.STATIONERY
            ELECTRONICS -> ProductCategory.fromStorageKey(categoryKey) == ProductCategory.ELECTRONICS
            TOYS -> ProductCategory.fromStorageKey(categoryKey) == ProductCategory.TOYS
            LOW_STOCK -> stockQuantity < 5
        }
    }
}

enum class InventoryViewMode {
    CARDS,
    TABLE
}

enum class AppTab(val title: String) {
    INVENTORY("المخزون"),
    SALES("المبيعات"),
    PROFIT_TABLE("الأرباح"),
    DEBTS("الديون"),
    AI_ASSISTANT("المساعد")
}

enum class DebtPaymentMethod(
    val storageKey: String,
    val arabicLabel: String,
    val paidLabel: String
) {
    JEEB("JEEB", "محفظة جيب", "تم الدفع عبر محفظة جيب"),
    JAWALI("JAWALI", "محفظة جوالي", "تم الدفع عبر محفظة جوالي"),
    ONE_CASH("ONE_CASH", "ون كاش", "تم الدفع عبر ون كاش"),
    FLOOSAK("FLOOSAK", "فلوسك", "تم الدفع عبر فلوسك"),
    TRANSFER("TRANSFER", "حوالة", "تم الدفع عبر حوالة"),
    CASH("CASH", "نقدي", "تم الدفع نقدي");

    companion object {
        fun fromStorageKey(key: String?): DebtPaymentMethod {
            return entries.firstOrNull {
                it.storageKey == key || it.arabicLabel == key
            } ?: CASH
        }
    }
}

enum class CashierUser(
    val idKey: String,
    val arabicName: String,
    val pin: String
) {
    CASHIER_1("CASHIER_1", "كاشير 1", "123"),
    CASHIER_2("CASHIER_2", "كاشير 2", "123"),
    CASHIER_3("CASHIER_3", "كاشير 3", "123");

    companion object {
        fun verifyCredentials(user: CashierUser, enteredPin: String): Boolean {
            return enteredPin.trim() == user.pin
        }
    }
}
