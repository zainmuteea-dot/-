package com.example.data.model

import android.content.Context
import com.example.data.local.ProductEntity
import com.example.data.local.SaleEntity

data class SaleNotificationItem(
    val key: String,
    val saleId: Long,
    val productId: Long,
    val productName: String,
    val category: String,
    val categoryLabel: String,
    val imageSource: String?,
    val imageVersion: Long,
    val quantitySold: Int,
    val unitRetailPrice: Double,
    val unitWholesalePrice: Double,
    val totalAmount: Double,
    val totalProfit: Double,
    val cashierName: String,
    val soldAt: Long,
    val remainingStock: Int? = null,
    val isReturn: Boolean = false,
    val returnNumber: String = "",
    val returnMethodLabel: String = "",
    val returnReasonLabel: String = "",
    val customerName: String = "",
    val isVoidedReturn: Boolean = false
)

object SaleNotificationsMapper {

    fun notificationKey(sale: SaleEntity): String = "${sale.id}_${sale.soldAt}"

    fun returnNotificationKey(ret: SaleReturnRecord): String = "ret_${ret.id}_${ret.createdAtMillis}"

    fun buildNotifications(
        sales: List<SaleEntity>,
        products: List<ProductEntity>,
        clearedKeys: Set<String>,
        saleReturns: List<SaleReturnRecord> = emptyList()
    ): List<SaleNotificationItem> {
        val productsById = products.associateBy { it.id }
        val saleItems = sales
            .asSequence()
            .filter { it.quantitySold > 0 }
            .map { sale ->
                val key = notificationKey(sale)
                val product = if (sale.productId > 0L) productsById[sale.productId] else null
                val cleanName = product?.name
                    ?: sale.productName.trim().ifBlank { "منتج" }
                val effectiveWholesale = when {
                    sale.unitWholesalePrice > 0.0 -> sale.unitWholesalePrice
                    product != null && product.wholesalePrice > 0.0 -> product.wholesalePrice
                    else -> 0.0
                }
                val computedProfit = if (sale.totalProfit != 0.0) {
                    sale.totalProfit
                } else if (effectiveWholesale > 0.0) {
                    sale.totalAmount - (effectiveWholesale * sale.quantitySold)
                } else {
                    0.0
                }
                SaleNotificationItem(
                    key = key,
                    saleId = sale.id,
                    productId = sale.productId,
                    productName = cleanName,
                    category = product?.category ?: ProductCategory.STATIONERY.storageKey,
                    categoryLabel = product?.categoryDisplayLabel ?: ProductCategory.STATIONERY.arabicLabel,
                    imageSource = product?.resolvedDisplayImage,
                    imageVersion = product?.updatedAt ?: 0L,
                    quantitySold = sale.quantitySold,
                    unitRetailPrice = sale.unitRetailPrice,
                    unitWholesalePrice = effectiveWholesale,
                    totalAmount = sale.totalAmount,
                    totalProfit = computedProfit,
                    cashierName = SoldProductsCalculator.formatCashierDisplayName(sale.cashierName),
                    soldAt = sale.soldAt,
                    remainingStock = product?.stockQuantity
                )
            }
            .filter { it.key !in clearedKeys }
            .toList()

        val returnItems = saleReturns
            .asSequence()
            .map { ret ->
                val firstItem = ret.items.firstOrNull()
                val product = firstItem?.productId?.takeIf { it > 0L }?.let { productsById[it] }
                val title = if (ret.items.size <= 1 && firstItem != null) {
                    "مرتجع: ${firstItem.productName}"
                } else {
                    "مرتجع ${ret.returnNumber} (${ret.items.size} أصناف)"
                }
                SaleNotificationItem(
                    key = returnNotificationKey(ret),
                    saleId = -kotlin.math.abs(ret.createdAtMillis % 1_000_000_000L).coerceAtLeast(1L),
                    productId = firstItem?.productId ?: 0L,
                    productName = title,
                    category = product?.category ?: ProductCategory.STATIONERY.storageKey,
                    categoryLabel = if (ret.isVoided) "مرتجع ملغي" else "مرتجع",
                    imageSource = product?.resolvedDisplayImage,
                    imageVersion = product?.updatedAt ?: 0L,
                    quantitySold = ret.totalReturnedUnits.coerceAtLeast(1),
                    unitRetailPrice = firstItem?.unitPrice ?: ret.totalReturnAmount,
                    unitWholesalePrice = firstItem?.unitCost ?: 0.0,
                    totalAmount = ret.totalReturnAmount,
                    totalProfit = -ret.totalProfitImpact,
                    cashierName = SoldProductsCalculator.formatCashierDisplayName(ret.createdByName),
                    soldAt = ret.createdAtMillis,
                    remainingStock = product?.stockQuantity,
                    isReturn = true,
                    returnNumber = ret.returnNumber,
                    returnMethodLabel = ret.refundMethodEnum.shortLabel,
                    returnReasonLabel = ret.reasonEnum.arabicLabel,
                    customerName = ret.customerName,
                    isVoidedReturn = ret.isVoided
                )
            }
            .filter { it.key !in clearedKeys }
            .toList()

        return (saleItems + returnItems).sortedByDescending { it.soldAt }
    }

    fun countUnread(
        notifications: List<SaleNotificationItem>,
        readKeys: Set<String>
    ): Int = notifications.count { it.key !in readKeys }
}

/**
 * Lightweight per-user local storage for read/cleared notification keys so unread counts
 * stay accurate across restarts without clock-skew issues between multiple devices.
 */
class SaleNotificationPrefsStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun prefix(shopId: String, userId: String): String =
        "${shopId.ifBlank { "default" }}_${userId.ifBlank { "anon" }}"

    fun isInitialized(shopId: String, userId: String): Boolean =
        prefs.getBoolean("${prefix(shopId, userId)}_init", false)

    fun loadReadKeys(shopId: String, userId: String): Set<String> =
        prefs.getStringSet("${prefix(shopId, userId)}_read", emptySet()).orEmpty().toSet()

    fun loadClearedKeys(shopId: String, userId: String): Set<String> =
        prefs.getStringSet("${prefix(shopId, userId)}_cleared", emptySet()).orEmpty().toSet()

    fun saveReadKeys(shopId: String, userId: String, keys: Set<String>, initialized: Boolean = true) {
        val capped = trimKeys(keys)
        prefs.edit()
            .putBoolean("${prefix(shopId, userId)}_init", initialized)
            .putStringSet("${prefix(shopId, userId)}_read", capped)
            .apply()
    }

    fun saveClearedKeys(shopId: String, userId: String, clearedKeys: Set<String>, readKeys: Set<String>) {
        prefs.edit()
            .putBoolean("${prefix(shopId, userId)}_init", true)
            .putStringSet("${prefix(shopId, userId)}_cleared", trimKeys(clearedKeys))
            .putStringSet("${prefix(shopId, userId)}_read", trimKeys(readKeys))
            .apply()
    }

    private fun trimKeys(keys: Set<String>): Set<String> {
        if (keys.size <= MAX_STORED_KEYS) return keys
        return keys.toList().takeLast(MAX_STORED_KEYS).toSet()
    }

    companion object {
        private const val PREFS_NAME = "sale_notifications_prefs"
        private const val MAX_STORED_KEYS = 500
    }
}
