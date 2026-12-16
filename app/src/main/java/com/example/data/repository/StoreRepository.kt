package com.example.data.repository

import androidx.room.withTransaction
import com.example.data.local.DebtEntity
import com.example.data.local.ProductEntity
import com.example.data.local.SaleEntity
import com.example.data.local.StoreDatabase
import kotlinx.coroutines.flow.Flow

data class SaleResult(
    val productName: String,
    val quantitySold: Int,
    val totalAmount: Double,
    val saleProfit: Double,
    val remainingStock: Int,
    val addedAsDebt: Boolean
)

class StoreRepository(
    private val database: StoreDatabase,
    private val imageStorage: ProductImageStorage
) {
    private val productDao = database.productDao()
    private val debtDao = database.debtDao()
    private val saleDao = database.saleDao()

    val products: Flow<List<ProductEntity>> = productDao.getAllProducts()
    val debts: Flow<List<DebtEntity>> = debtDao.getAllDebts()
    val recentSales: Flow<List<SaleEntity>> = saleDao.getRecentSales()
    val totalRealizedProfit: Flow<Double> = saleDao.getTotalRealizedProfit()
    val totalSalesCount: Flow<Int> = saleDao.getTotalSalesCount()

    suspend fun saveProduct(product: ProductEntity, previousImagePath: String? = null) {
        val normalized = product.copy(
            name = product.name.trim(),
            barcode = product.barcode.trim(),
            updatedAt = System.currentTimeMillis()
        )
        if (normalized.id == 0L) {
            productDao.insertProduct(normalized)
        } else {
            productDao.updateProduct(normalized)
        }
        if (previousImagePath != null && previousImagePath != normalized.imagePath) {
            imageStorage.deleteLocalImageIfOwned(previousImagePath)
        }
    }

    suspend fun deleteProduct(product: ProductEntity) {
        productDao.deleteProductById(product.id)
        imageStorage.deleteLocalImageIfOwned(product.imagePath)
    }

    suspend fun sellProduct(
        productId: Long,
        quantitySold: Int,
        debtCustomerName: String? = null,
        debtDueDateMillis: Long? = null
    ): Result<SaleResult> {
        if (quantitySold <= 0) {
            return Result.failure(IllegalArgumentException("الكمية المباعة يجب أن تكون 1 على الأقل"))
        }

        return try {
            val result = database.withTransaction {
                val current = productDao.getProductById(productId)
                    ?: throw IllegalStateException("الصنف غير موجود")
                if (current.stockQuantity < quantitySold) {
                    throw IllegalStateException("الكمية المتوفرة في المخزون غير كافية (${current.stockQuantity})")
                }
                val now = System.currentTimeMillis()
                val updatedRows = productDao.decreaseStock(productId, quantitySold, now)
                if (updatedRows == 0) {
                    throw IllegalStateException("تعذر خصم الكمية من المخزون")
                }

                val totalAmount = current.retailPrice * quantitySold
                val saleProfit = current.unitProfit * quantitySold
                val remaining = current.stockQuantity - quantitySold

                saleDao.insertSale(
                    SaleEntity(
                        productId = current.id,
                        productName = current.name,
                        quantitySold = quantitySold,
                        unitWholesalePrice = current.wholesalePrice,
                        unitRetailPrice = current.retailPrice,
                        totalAmount = totalAmount,
                        totalProfit = saleProfit,
                        soldAt = now
                    )
                )

                val trimmedCustomer = debtCustomerName?.trim().orEmpty()
                val addDebt = trimmedCustomer.isNotEmpty()
                if (addDebt) {
                    debtDao.insertDebt(
                        DebtEntity(
                            customerName = trimmedCustomer,
                            amount = totalAmount,
                            dueDateMillis = debtDueDateMillis ?: (now + 7L * 24L * 60L * 60L * 1000L),
                            notes = "مبيعات آجل: ${current.name} (×$quantitySold)",
                            isPaid = false,
                            createdAt = now
                        )
                    )
                }

                SaleResult(
                    productName = current.name,
                    quantitySold = quantitySold,
                    totalAmount = totalAmount,
                    saleProfit = saleProfit,
                    remainingStock = remaining,
                    addedAsDebt = addDebt
                )
            }
            Result.success(result)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun saveDebt(debt: DebtEntity) {
        val cleaned = debt.copy(
            customerName = debt.customerName.trim(),
            notes = debt.notes.trim()
        )
        if (cleaned.id == 0L) {
            debtDao.insertDebt(cleaned)
        } else {
            debtDao.updateDebt(cleaned)
        }
    }

    suspend fun setDebtPaid(debtId: Long, isPaid: Boolean) {
        debtDao.setDebtPaid(debtId, isPaid)
    }

    suspend fun deleteDebt(debtId: Long) {
        debtDao.deleteDebtById(debtId)
    }
}
