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
            val trimmed = key.trim()
            return entries.firstOrNull {
                it.storageKey.equals(trimmed, ignoreCase = true) || it.arabicLabel == trimmed
            } ?: STATIONERY
        }

        fun displayLabelFor(rawCategory: String): String {
            val trimmed = rawCategory.trim()
            if (trimmed.isEmpty()) return STATIONERY.arabicLabel
            val builtIn = entries.firstOrNull {
                it.storageKey.equals(trimmed, ignoreCase = true) || it.arabicLabel == trimmed
            }
            return builtIn?.arabicLabel ?: trimmed
        }
    }
}

data class ShopCategory(
    val id: String,
    val name: String,
    val createdBy: String = "",
    val createdAtMillis: Long = 0L
)

enum class ProductUnit(val arabicLabel: String) {
    PIECE("حبة"),
    PACK("باكت"),
    CARTON("كرتون"),
    KILO("كيلو");

    companion object {
        fun fromLabel(raw: String?): ProductUnit {
            val trimmed = raw?.trim().orEmpty()
            return entries.firstOrNull { it.arabicLabel == trimmed || it.name.equals(trimmed, ignoreCase = true) }
                ?: PIECE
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
            STATIONERY -> ProductCategory.displayLabelFor(categoryKey) == ProductCategory.STATIONERY.arabicLabel
            ELECTRONICS -> ProductCategory.displayLabelFor(categoryKey) == ProductCategory.ELECTRONICS.arabicLabel
            TOYS -> ProductCategory.displayLabelFor(categoryKey) == ProductCategory.TOYS.arabicLabel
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
    AI_ASSISTANT("المساعد"),
    CASHIER_ADD_PRODUCT("إضافة منتج"),
    CASHIER_STATEMENT("كشف حسابي"),
    CASHIER_HANDOVER("تسليم نقدية")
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
