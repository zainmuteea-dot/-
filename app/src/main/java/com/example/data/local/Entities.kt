package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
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
    val updatedAt: Long = System.currentTimeMillis()
) {
    val categoryEnum: ProductCategory
        get() = ProductCategory.fromStorageKey(category)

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
}

@Entity(tableName = "debts")
data class DebtEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val customerName: String,
    val amount: Double,
    val dueDateMillis: Long,
    val notes: String = "",
    val isPaid: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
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
    val soldAt: Long = System.currentTimeMillis()
)
