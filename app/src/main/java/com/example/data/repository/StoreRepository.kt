package com.example.data.repository

import androidx.room.withTransaction
import com.example.data.local.DebtEntity
import com.example.data.local.InvoiceEntity
import com.example.data.local.InvoiceItemEntity
import com.example.data.local.InvoiceWithItems
import com.example.data.local.ProductEntity
import com.example.data.local.SaleEntity
import com.example.data.local.StoreDatabase
import kotlinx.coroutines.flow.Flow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class SaleResult(
    val productName: String,
    val quantitySold: Int,
    val totalAmount: Double,
    val saleProfit: Double,
    val remainingStock: Int,
    val addedAsDebt: Boolean
)

data class InvoiceCartRequestItem(
    val productId: Long,
    val quantity: Int
)

data class InvoiceResult(
    val invoiceId: Long,
    val invoiceNumber: String,
    val totalAmount: Double,
    val totalProfit: Double,
    val itemCount: Int,
    val addedAsDebt: Boolean
)

class StoreRepository(
    private val database: StoreDatabase,
    private val imageStorage: ProductImageStorage
) {
    private val productDao = database.productDao()
    private val debtDao = database.debtDao()
    private val saleDao = database.saleDao()
    private val invoiceDao = database.invoiceDao()

    val products: Flow<List<ProductEntity>> = productDao.getAllProducts()
    val debts: Flow<List<DebtEntity>> = debtDao.getAllDebts()
    val recentSales: Flow<List<SaleEntity>> = saleDao.getRecentSales()
    val totalRealizedProfit: Flow<Double> = saleDao.getTotalRealizedProfit()
    val totalSalesCount: Flow<Int> = saleDao.getTotalSalesCount()
    val invoicesWithItems: Flow<List<InvoiceWithItems>> = invoiceDao.getAllInvoicesWithItems()
    val invoicesCount: Flow<Int> = invoiceDao.getInvoicesCount()
    val totalInvoicesRevenue: Flow<Double> = invoiceDao.getTotalInvoicesRevenue()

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

    suspend fun recordInvoice(
        items: List<InvoiceCartRequestItem>,
        discount: Double = 0.0,
        customerName: String = "",
        recordAsDebt: Boolean = false,
        debtDueDateMillis: Long? = null,
        notes: String = ""
    ): Result<InvoiceResult> {
        if (items.isEmpty()) {
            return Result.failure(IllegalArgumentException("السلة فارغة، أضف صنفاً واحداً على الأقل"))
        }
        if (discount < 0.0) {
            return Result.failure(IllegalArgumentException("قيمة الخصم غير صالحة"))
        }
        val trimmedCustomer = customerName.trim()
        if (recordAsDebt && trimmedCustomer.isEmpty()) {
            return Result.failure(IllegalArgumentException("يرجى إدخال اسم الزبون لتسجيل الفاتورة الآجلة"))
        }

        return try {
            val result = database.withTransaction {
                val now = System.currentTimeMillis()
                val resolvedLines = mutableListOf<InvoiceItemEntity>()
                var subtotal = 0.0
                var grossProfit = 0.0
                var totalUnits = 0

                for (requestItem in items) {
                    if (requestItem.quantity <= 0) {
                        throw IllegalArgumentException("الكمية يجب أن تكون 1 على الأقل")
                    }
                    val product = productDao.getProductById(requestItem.productId)
                        ?: throw IllegalStateException("أحد الأصناف لم يعد موجوداً في المخزون")
                    if (product.stockQuantity < requestItem.quantity) {
                        throw IllegalStateException(
                            "الكمية المتوفرة من \"${product.name}\" هي ${product.stockQuantity} فقط"
                        )
                    }
                    val decreased = productDao.decreaseStock(product.id, requestItem.quantity, now)
                    if (decreased == 0) {
                        throw IllegalStateException("تعذر خصم المخزون للصنف \"${product.name}\"")
                    }

                    val lineTotal = product.retailPrice * requestItem.quantity
                    val lineProfit = product.unitProfit * requestItem.quantity
                    subtotal += lineTotal
                    grossProfit += lineProfit
                    totalUnits += requestItem.quantity

                    resolvedLines += InvoiceItemEntity(
                        invoiceId = 0L,
                        productId = product.id,
                        productName = product.name,
                        quantity = requestItem.quantity,
                        unitWholesalePrice = product.wholesalePrice,
                        unitRetailPrice = product.retailPrice,
                        lineTotal = lineTotal,
                        lineProfit = lineProfit
                    )
                }

                if (discount > subtotal) {
                    throw IllegalArgumentException("الخصم لا يمكن أن يتجاوز المجموع الفرعي للسلة")
                }

                val netTotal = (subtotal - discount).coerceAtLeast(0.0)
                val netProfit = grossProfit - discount
                val invoiceNumber = generateInvoiceNumber(now)

                val invoiceId = invoiceDao.insertInvoice(
                    InvoiceEntity(
                        invoiceNumber = invoiceNumber,
                        customerName = trimmedCustomer,
                        paymentMethod = if (recordAsDebt) "DEBT" else "CASH",
                        subtotal = subtotal,
                        discount = discount,
                        totalAmount = netTotal,
                        totalProfit = netProfit,
                        itemCount = totalUnits,
                        notes = notes.trim(),
                        createdAt = now
                    )
                )

                val linkedItems = resolvedLines.map { it.copy(invoiceId = invoiceId) }
                invoiceDao.insertInvoiceItems(linkedItems)

                // Record proportional realized sales entries so overall store profit & sales log remain accurate.
                val discountRatio = if (subtotal > 0.0) discount / subtotal else 0.0
                for (line in linkedItems) {
                    val lineDiscount = line.lineTotal * discountRatio
                    saleDao.insertSale(
                        SaleEntity(
                            productId = line.productId,
                            productName = line.productName,
                            quantitySold = line.quantity,
                            unitWholesalePrice = line.unitWholesalePrice,
                            unitRetailPrice = line.unitRetailPrice,
                            totalAmount = (line.lineTotal - lineDiscount).coerceAtLeast(0.0),
                            totalProfit = line.lineProfit - lineDiscount,
                            soldAt = now
                        )
                    )
                }

                if (recordAsDebt) {
                    debtDao.insertDebt(
                        DebtEntity(
                            customerName = trimmedCustomer,
                            amount = netTotal,
                            dueDateMillis = debtDueDateMillis ?: (now + 7L * 24L * 60L * 60L * 1000L),
                            notes = "فاتورة آجل #$invoiceNumber ($totalUnits قطعة)",
                            isPaid = false,
                            createdAt = now
                        )
                    )
                }

                InvoiceResult(
                    invoiceId = invoiceId,
                    invoiceNumber = invoiceNumber,
                    totalAmount = netTotal,
                    totalProfit = netProfit,
                    itemCount = totalUnits,
                    addedAsDebt = recordAsDebt
                )
            }
            Result.success(result)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteInvoice(invoiceId: Long) {
        invoiceDao.deleteInvoiceById(invoiceId)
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

    private fun generateInvoiceNumber(timestampMillis: Long): String {
        val formatter = SimpleDateFormat("yyMMdd-HHmmss", Locale.US)
        val suffix = (timestampMillis % 1000L).toString().padStart(3, '0')
        return "INV-${formatter.format(Date(timestampMillis))}-$suffix"
    }
}
