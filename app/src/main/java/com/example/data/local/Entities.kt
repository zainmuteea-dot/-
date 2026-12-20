package com.example.data.local

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation
import com.example.data.model.ProductCategory

@Entity(tableName = "products")
data class ProductEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val category: String,
    val wholesalePrice: Double,
    val retailPrice: Double,
    val stockQuantity: Int,
    val barcode: String = "",
    val imagePath: String? = null,
    val imageUrl: String? = null,
    val imageBase64: String? = null,
    val updatedAt: Long = System.currentTimeMillis(),
    val packSize: Int = 1,
    val packPrice: Double = 0.0,
    val addedBy: String = "",
    val addedByName: String = "",
    val unit: String = "حبة",
    val description: String = "",
    val isAvailableForSale: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
    val wholesaleSalePrice: Double = 0.0,
    val purchasePackSize: Int = 1,
    val purchasePackPrice: Double = 0.0,
    val purchaseUnitLabel: String = "حبة",
    val categoryId: String = ""
) {
    /**
     * Authoritative compressed Base64 JPEG stored directly in Firestore (`imageBase64`).
     */
    val resolvedImageBase64: String?
        get() = imageBase64?.trim()?.takeIf { isValidBase64Image(it) }

    /**
     * Legacy cloud HTTPS image URL for backward compatibility with older records.
     * Strictly ignores local device paths (/data/..., /storage/..., file://) and content:// URIs.
     */
    val resolvedImageUrl: String?
        get() = imageUrl?.trim()?.takeIf { isCloudImageUrl(it) }
            ?: imagePath?.trim()?.takeIf { isCloudImageUrl(it) }

    /**
     * Unified display image source: prefers Firestore Base64 image, falling back to legacy HTTPS URL.
     */
    val resolvedDisplayImage: String?
        get() = resolvedImageBase64 ?: resolvedImageUrl

    val categoryEnum: ProductCategory
        get() = ProductCategory.fromStorageKey(category)

    val categoryDisplayLabel: String
        get() = ProductCategory.displayLabelFor(category)

    val unitProfit: Double
        get() = retailPrice - wholesalePrice

    val profitMarginPercent: Double
        get() = if (wholesalePrice > 0.0) (unitProfit / wholesalePrice) * 100.0 else 0.0

    val totalStockWholesaleValue: Double
        get() = wholesalePrice * stockQuantity

    val totalStockRetailValue: Double
        get() = retailPrice * stockQuantity

    val totalExpectedProfit: Double
        get() = unitProfit * stockQuantity

    val isLowStock: Boolean
        get() = stockQuantity < 5

    val hasWholesaleSalePrice: Boolean
        get() = wholesaleSalePrice > 0.0

    val hasPackConfig: Boolean
        get() = packSize > 1

    val effectivePackPrice: Double
        get() = when {
            packPrice > 0.0 -> packPrice
            packSize > 1 -> retailPrice * packSize
            else -> retailPrice
        }

    companion object {
        const val MAX_BASE64_LENGTH = 450_000

        fun isCloudImageUrl(value: String?): Boolean {
            val trimmed = value?.trim().orEmpty()
            return trimmed.startsWith("https://", ignoreCase = true)
        }

        private val BLOCKED_PATH_PREFIXES = arrayOf(
            "http://",
            "https://",
            "content://",
            "file://",
            "/data/",
            "/storage/",
            "/sdcard/",
            "/mnt/",
            "/proc/",
            "/system/",
            "/cache/",
            "/var/",
            "/tmp/",
            "/users/",
            "/home/"
        )

        fun stripBase64DataPrefix(raw: String?): String {
            val trimmed = raw?.trim().orEmpty()
            if (trimmed.isEmpty()) return ""
            val markerIndex = trimmed.indexOf("base64,", ignoreCase = true)
            val withoutPrefix = if (trimmed.startsWith("data:", ignoreCase = true) && markerIndex >= 0) {
                trimmed.substring(markerIndex + 7)
            } else {
                trimmed
            }
            // Strip any embedded CR/LF or spaces (e.g. Base64.DEFAULT encoded strings)
            val sb = StringBuilder(withoutPrefix.length)
            for (ch in withoutPrefix) {
                if (!ch.isWhitespace()) sb.append(ch)
            }
            return sb.toString()
        }

        private fun isBase64AlphabetChar(ch: Char): Boolean =
            ch in 'A'..'Z' || ch in 'a'..'z' || ch in '0'..'9' || ch == '+' || ch == '/' || ch == '='

        fun isValidBase64Image(value: String?): Boolean {
            val pure = stripBase64DataPrefix(value)
            if (pure.length < 16 || pure.length > MAX_BASE64_LENGTH) return false
            // NOTE: Do NOT reject leading '/' — every JPEG encoded in Base64 starts with "/9j/"!
            val lowerPrefix = pure.take(16).lowercase()
            for (blocked in BLOCKED_PATH_PREFIXES) {
                if (lowerPrefix.startsWith(blocked)) return false
            }
            // Verify every character belongs to the Base64 alphabet (rejects local paths with '.', ':', '-', etc.)
            for (i in pure.indices) {
                if (!isBase64AlphabetChar(pure[i])) return false
            }
            return true
        }

        fun decodeBase64ImageBytes(value: String?): ByteArray? {
            val pure = stripBase64DataPrefix(value)
            if (!isValidBase64Image(pure)) return null
            return try {
                android.util.Base64.decode(pure, android.util.Base64.DEFAULT)
            } catch (_: Throwable) {
                runCatching { java.util.Base64.getDecoder().decode(pure) }.getOrNull()
            }?.takeIf { it.isNotEmpty() }
        }
    }
}

@Entity(tableName = "debts")
data class DebtEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val customerName: String,
    val amount: Double,
    val dueDateMillis: Long,
    val notes: String = "",
    val isPaid: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val paidAmount: Double = 0.0,
    val lastPaymentMethod: String = "",
    val lastPaidAt: Long? = null,
    val customerPhone: String = "",
    val soldByCashierUid: String = "",
    val soldByCashierName: String = "",
    val itemsSummary: String = "",
    val initialCashPaid: Double = 0.0,
    val originalTotal: Double = 0.0
) {
    val remainingAmount: Double
        get() = if (isPaid) 0.0 else (amount - paidAmount).coerceAtLeast(0.0)

    val effectiveOriginalTotal: Double
        get() = if (originalTotal > 0.0) originalTotal else (amount + initialCashPaid)
}

@Entity(
    tableName = "debt_payments",
    foreignKeys = [
        ForeignKey(
            entity = DebtEntity::class,
            parentColumns = ["id"],
            childColumns = ["debtId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["debtId"])]
)
data class DebtPaymentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val debtId: Long,
    val customerName: String,
    val amountPaid: Double,
    val paymentMethod: String,
    val referenceNumber: String = "",
    val notes: String = "",
    val paidAt: Long = System.currentTimeMillis(),
    val receivedByUid: String = "",
    val receivedByName: String = ""
)

data class DebtWithPayments(
    @Embedded val debt: DebtEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "debtId"
    )
    val payments: List<DebtPaymentEntity>
)

@Entity(tableName = "sales")
data class SaleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val productId: Long,
    val productName: String,
    val quantitySold: Int,
    val unitWholesalePrice: Double,
    val unitRetailPrice: Double,
    val totalAmount: Double,
    val totalProfit: Double,
    val cashierName: String = "الكاشير",
    val soldAt: Long = System.currentTimeMillis(),
    val priceType: String = PRICE_TYPE_RETAIL,
    val cashierUid: String = "",
    val paymentMethod: String = PAYMENT_CASH,
    val cashAmount: Double = 0.0,
    val debtAmount: Double = 0.0,
    val customerName: String = "",
    val customerPhone: String = "",
    val status: String = STATUS_COMPLETED
) {
    val isWholesalePrice: Boolean
        get() = priceType.equals(PRICE_TYPE_WHOLESALE, ignoreCase = true)

    val isDebtSale: Boolean
        get() = paymentMethod.equals(PAYMENT_DEBT, ignoreCase = true) || debtAmount > 0.001

    val isReturnedOrCancelled: Boolean
        get() {
            val s = status.trim().lowercase()
            return s == STATUS_CANCELLED || s == "canceled" || s == STATUS_RETURNED
        }

    val effectiveDebtAmount: Double
        get() = when {
            debtAmount > 0.0 -> debtAmount.coerceAtMost(totalAmount)
            paymentMethod.equals(PAYMENT_DEBT, ignoreCase = true) -> (totalAmount - cashAmount).coerceAtLeast(0.0)
            else -> 0.0
        }

    val effectiveCashAmount: Double
        get() = when {
            cashAmount > 0.0 -> cashAmount.coerceAtMost(totalAmount)
            effectiveDebtAmount > 0.0 -> (totalAmount - effectiveDebtAmount).coerceAtLeast(0.0)
            else -> totalAmount.coerceAtLeast(0.0)
        }

    companion object {
        const val PRICE_TYPE_RETAIL = "retail"
        const val PRICE_TYPE_WHOLESALE = "wholesale"
        const val PAYMENT_CASH = "CASH"
        const val PAYMENT_DEBT = "DEBT"
        const val STATUS_COMPLETED = "completed"
        const val STATUS_CANCELLED = "cancelled"
        const val STATUS_RETURNED = "returned"

        fun normalizePriceType(raw: String?): String =
            if (raw.equals(PRICE_TYPE_WHOLESALE, ignoreCase = true)) {
                PRICE_TYPE_WHOLESALE
            } else {
                PRICE_TYPE_RETAIL
            }

        fun normalizePaymentMethod(raw: String?): String =
            if (raw.equals(PAYMENT_DEBT, ignoreCase = true)) PAYMENT_DEBT else PAYMENT_CASH
    }
}

@Entity(tableName = "invoices")
data class InvoiceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val invoiceNumber: String,
    val customerName: String = "",
    val paymentMethod: String = "CASH",
    val subtotal: Double,
    val discount: Double = 0.0,
    val totalAmount: Double,
    val totalProfit: Double,
    val itemCount: Int,
    val cashierName: String = "الكاشير",
    val cashierUid: String = "",
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val customerPhone: String = "",
    val cashPaidAmount: Double = 0.0,
    val debtAmount: Double = 0.0
) {
    val isDebtInvoice: Boolean
        get() = paymentMethod.equals(SaleEntity.PAYMENT_DEBT, ignoreCase = true) || debtAmount > 0.001

    val effectiveDebtAmount: Double
        get() = when {
            debtAmount > 0.0 -> debtAmount.coerceAtMost(totalAmount)
            paymentMethod.equals(SaleEntity.PAYMENT_DEBT, ignoreCase = true) -> (totalAmount - cashPaidAmount).coerceAtLeast(0.0)
            else -> 0.0
        }

    val effectiveCashAmount: Double
        get() = when {
            cashPaidAmount > 0.0 -> cashPaidAmount.coerceAtMost(totalAmount)
            effectiveDebtAmount > 0.0 -> (totalAmount - effectiveDebtAmount).coerceAtLeast(0.0)
            else -> totalAmount.coerceAtLeast(0.0)
        }
}

@Entity(
    tableName = "invoice_items",
    foreignKeys = [
        ForeignKey(
            entity = InvoiceEntity::class,
            parentColumns = ["id"],
            childColumns = ["invoiceId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["invoiceId"])]
)
data class InvoiceItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val invoiceId: Long,
    val productId: Long,
    val productName: String,
    val quantity: Int,
    val unitWholesalePrice: Double,
    val unitRetailPrice: Double,
    val lineTotal: Double,
    val lineProfit: Double,
    val priceType: String = SaleEntity.PRICE_TYPE_RETAIL
) {
    val isWholesalePrice: Boolean
        get() = priceType.equals(SaleEntity.PRICE_TYPE_WHOLESALE, ignoreCase = true)
}

data class InvoiceWithItems(
    @Embedded val invoice: InvoiceEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "invoiceId"
    )
    val items: List<InvoiceItemEntity>
)

@Entity(tableName = "suppliers")
data class SupplierEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val phone: String = "",
    val category: String = "",
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "supplier_debts",
    foreignKeys = [
        ForeignKey(
            entity = SupplierEntity::class,
            parentColumns = ["id"],
            childColumns = ["supplierId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["supplierId"])]
)
data class SupplierDebtEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val supplierId: Long,
    val supplierName: String,
    val description: String,
    val totalAmount: Double,
    val paidAmount: Double = 0.0,
    val dueDateMillis: Long,
    val isSettled: Boolean = false,
    val lastPaymentMethod: String = "",
    val lastPaidAt: Long? = null,
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis()
) {
    val remainingAmount: Double
        get() = if (isSettled) 0.0 else (totalAmount - paidAmount).coerceAtLeast(0.0)
}

@Entity(
    tableName = "supplier_payments",
    foreignKeys = [
        ForeignKey(
            entity = SupplierDebtEntity::class,
            parentColumns = ["id"],
            childColumns = ["supplierDebtId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["supplierDebtId"]),
        Index(value = ["supplierId"])
    ]
)
data class SupplierPaymentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val supplierId: Long,
    val supplierDebtId: Long,
    val supplierName: String,
    val amountPaid: Double,
    val paymentMethod: String,
    val referenceNumber: String = "",
    val notes: String = "",
    val paidAt: Long = System.currentTimeMillis()
)

data class SupplierWithDebts(
    @Embedded val supplier: SupplierEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "supplierId"
    )
    val debts: List<SupplierDebtEntity>
) {
    val totalPurchased: Double get() = debts.sumOf { it.totalAmount }
    val totalPaid: Double get() = debts.sumOf { if (it.isSettled) it.totalAmount else it.paidAmount }
    val totalRemaining: Double get() = debts.sumOf { it.remainingAmount }
    val unsettledCount: Int get() = debts.count { !it.isSettled }
}

data class SupplierDebtWithPayments(
    @Embedded val debt: SupplierDebtEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "supplierDebtId"
    )
    val payments: List<SupplierPaymentEntity>
)
