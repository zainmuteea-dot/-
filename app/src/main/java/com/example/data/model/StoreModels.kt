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
        private val TASHKEEL_REGEX = Regex("[\\u064B-\\u065F\\u0670\\u0640]")
        private val MULTI_SPACE_REGEX = Regex("\\s+")

        /**
         * Normalizes Arabic/Latin category text strictly for matching built-ins and legacy
         * records without a stored categoryId. Preserves word boundaries.
         */
        fun normalizeKey(raw: String): String {
            val cleaned = raw.trim()
                .replace(TASHKEEL_REGEX, "")
                .replace('أ', 'ا')
                .replace('إ', 'ا')
                .replace('آ', 'ا')
                .replace('ة', 'ه')
                .replace('ى', 'ي')
                .lowercase()
                .replace(MULTI_SPACE_REGEX, " ")
            return cleaned
        }

        /**
         * Matches known built-in categories (including common Arabic spelling variants like
         * "ألعاب الأطفال" vs "ألعاب أطفال"), returning null for unknown/custom categories
         * instead of silently falling back to STATIONERY.
         */
        fun fromStorageKeyOrNull(key: String): ProductCategory? {
            val trimmed = key.trim()
            if (trimmed.isEmpty()) return null
            entries.firstOrNull {
                it.storageKey.equals(trimmed, ignoreCase = true) || it.arabicLabel == trimmed
            }?.let { return it }

            val norm = normalizeKey(trimmed)
            return when (norm) {
                "stationery", "ادوات مكتبيه", "مكتبيه", "قرطاسيه", "ادوات مدرسيه" -> STATIONERY
                "electronics", "الكترونيات", "اجهزه الكترونيه" -> ELECTRONICS
                "toys", "العاب اطفال", "العاب الاطفال", "العاب", "لعب اطفال", "لعب الاطفال" -> TOYS
                else -> null
            }
        }

        fun fromStorageKey(key: String): ProductCategory {
            return fromStorageKeyOrNull(key) ?: STATIONERY
        }

        fun displayLabelFor(rawCategory: String): String {
            val trimmed = rawCategory.trim()
            if (trimmed.isEmpty()) return "بدون قسم"
            val exactStorageMatch = entries.firstOrNull {
                it.storageKey.equals(trimmed, ignoreCase = true)
            }
            return exactStorageMatch?.arabicLabel ?: trimmed
        }
    }
}

data class ShopCategory(
    val id: String,
    val name: String,
    val createdBy: String = "",
    val createdAtMillis: Long = 0L
)

data class CategoryIdentity(
    val id: String,
    val label: String,
    val builtIn: ProductCategory? = null
)

/**
 * Single source of truth for linking products to categories strictly by stable ID
 * (and only falling back safely for legacy products that lack a stored categoryId).
 * Never silently dumps unknown or toy categories into STATIONERY.
 */
object ShopCategoryMatcher {
    private const val CUSTOM_ID_PREFIX = "custom:"

    /**
     * Resolves the stable categoryId to persist on a product when saving or editing.
     * Prefers an existing ShopCategory doc ID, otherwise a built-in storageKey,
     * otherwise a deterministic custom ID derived from the normalized category label.
     */
    fun resolveIdForSave(
        explicitCategoryId: String?,
        rawCategoryName: String,
        shopCategories: List<ShopCategory>
    ): String {
        val explicit = explicitCategoryId?.trim().orEmpty()
        if (explicit.isNotEmpty()) return explicit

        val cleanName = rawCategoryName.trim()
        if (cleanName.isEmpty()) return ""

        // 1) Exact name match against shopCategories
        shopCategories.firstOrNull { it.name.trim() == cleanName }?.let { return it.id }

        // 2) Normalized name match against shopCategories
        val normName = ProductCategory.normalizeKey(cleanName)
        shopCategories.firstOrNull { ProductCategory.normalizeKey(it.name) == normName }?.let { return it.id }

        // 3) Unique built-in match in shopCategories, or built-in storageKey
        val builtIn = ProductCategory.fromStorageKeyOrNull(cleanName)
        if (builtIn != null) {
            val matchingShopCats = shopCategories.filter {
                ProductCategory.fromStorageKeyOrNull(it.name) == builtIn
            }
            return if (matchingShopCats.size == 1) matchingShopCats.first().id else builtIn.storageKey
        }

        // 4) Custom category without a Firestore category doc yet
        return "$CUSTOM_ID_PREFIX$normName"
    }

    /**
     * Resolves the authoritative grouping ID for a product.
     * If the product has a saved categoryId, it is always honored verbatim so
     * two distinct categories with similar names or changed order can never collide.
     */
    fun resolveProductCategoryId(
        productCategoryId: String,
        productCategoryRaw: String,
        shopCategories: List<ShopCategory>
    ): String {
        val explicit = productCategoryId.trim()
        if (explicit.isNotEmpty()) {
            // Keep exact Firestore doc ID or built-in key strictly verbatim.
            val builtInById = ProductCategory.entries.firstOrNull {
                it.storageKey.equals(explicit, ignoreCase = true)
            }
            return builtInById?.storageKey ?: explicit
        }

        val cleanRaw = productCategoryRaw.trim()
        if (cleanRaw.isEmpty()) return "${CUSTOM_ID_PREFIX}uncategorized"

        // Legacy fallback when categoryId is missing on older Firestore docs:
        shopCategories.firstOrNull { it.name.trim() == cleanRaw }?.let { return it.id }

        val normRaw = ProductCategory.normalizeKey(cleanRaw)
        shopCategories.firstOrNull { ProductCategory.normalizeKey(it.name) == normRaw }?.let { return it.id }

        val builtIn = ProductCategory.fromStorageKeyOrNull(cleanRaw)
        if (builtIn != null) {
            val matchingShopCats = shopCategories.filter {
                ProductCategory.fromStorageKeyOrNull(it.name) == builtIn
            }
            return if (matchingShopCats.size == 1) matchingShopCats.first().id else builtIn.storageKey
        }

        return "$CUSTOM_ID_PREFIX$normRaw"
    }

    /**
     * Resolves the display label consistent with resolveProductCategoryId.
     */
    fun resolveProductCategoryLabel(
        productCategoryId: String,
        productCategoryRaw: String,
        shopCategories: List<ShopCategory>
    ): String {
        val explicit = productCategoryId.trim()
        if (explicit.isNotEmpty()) {
            shopCategories.firstOrNull { it.id == explicit }?.let { return it.name }
            ProductCategory.entries.firstOrNull {
                it.storageKey.equals(explicit, ignoreCase = true)
            }?.let { return it.arabicLabel }
        }
        val cleanRaw = productCategoryRaw.trim()
        if (cleanRaw.isEmpty()) return "بدون قسم"
        val resolvedId = resolveProductCategoryId(explicit, cleanRaw, shopCategories)
        shopCategories.firstOrNull { it.id == resolvedId }?.let { return it.name }
        return ProductCategory.displayLabelFor(cleanRaw)
    }

    /**
     * Builds the ordered, deduplicated-by-ID list of sections for ProfitTableScreen.
     * Preserves distinct ShopCategory IDs even when names look similar, and ensures
     * built-in sections remain visible (showing 0 when empty) if no ShopCategory covers them.
     */
    fun buildTableSections(
        productCategories: List<Pair<String, String>>,
        shopCategories: List<ShopCategory>
    ): List<CategoryIdentity> {
        val sectionsById = linkedMapOf<String, CategoryIdentity>()

        // 1) All real ShopCategory docs keyed strictly by immutable doc ID
        shopCategories.forEach { cat ->
            val cleanId = cat.id.trim()
            val cleanName = cat.name.trim()
            if (cleanId.isNotEmpty() && cleanName.isNotEmpty() && cleanName != "الكل") {
                sectionsById[cleanId] = CategoryIdentity(
                    id = cleanId,
                    label = cleanName,
                    builtIn = ProductCategory.fromStorageKeyOrNull(cleanName)
                )
            }
        }

        // 2) Ensure the 3 core built-in departments are present if not uniquely covered by a ShopCategory
        ProductCategory.entries.forEach { builtIn ->
            val coveredByShopCat = sectionsById.values.any { it.builtIn == builtIn }
            val hasDirectBuiltInProducts = productCategories.any { (catId, catRaw) ->
                resolveProductCategoryId(catId, catRaw, shopCategories) == builtIn.storageKey
            }
            if (!coveredByShopCat || hasDirectBuiltInProducts) {
                sectionsById.putIfAbsent(
                    builtIn.storageKey,
                    CategoryIdentity(
                        id = builtIn.storageKey,
                        label = builtIn.arabicLabel,
                        builtIn = builtIn
                    )
                )
            }
        }

        // 3) Any remaining custom/legacy product category IDs not yet represented
        productCategories.forEach { (catId, catRaw) ->
            val resolvedId = resolveProductCategoryId(catId, catRaw, shopCategories)
            if (!sectionsById.containsKey(resolvedId)) {
                val label = resolveProductCategoryLabel(catId, catRaw, shopCategories)
                sectionsById[resolvedId] = CategoryIdentity(
                    id = resolvedId,
                    label = label,
                    builtIn = ProductCategory.fromStorageKeyOrNull(label)
                )
            }
        }

        return sectionsById.values.toList()
    }
}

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
            STATIONERY -> ProductCategory.fromStorageKeyOrNull(categoryKey) == ProductCategory.STATIONERY
            ELECTRONICS -> ProductCategory.fromStorageKeyOrNull(categoryKey) == ProductCategory.ELECTRONICS
            TOYS -> ProductCategory.fromStorageKeyOrNull(categoryKey) == ProductCategory.TOYS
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
