package com.example.data.repository

import androidx.room.withTransaction
import com.example.data.local.DebtEntity
import com.example.data.local.DebtPaymentEntity
import com.example.data.local.DebtWithPayments
import com.example.data.local.InvoiceEntity
import com.example.data.local.InvoiceItemEntity
import com.example.data.local.InvoiceWithItems
import com.example.data.local.ProductEntity
import com.example.data.local.SaleEntity
import com.example.data.local.StoreDatabase
import com.example.data.local.SupplierDebtEntity
import com.example.data.local.SupplierDebtWithPayments
import com.example.data.local.SupplierEntity
import com.example.data.local.SupplierPaymentEntity
import com.example.data.local.SupplierWithDebts
import com.example.data.model.DebtPaymentMethod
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
    val quantity: Int,
    val isPack: Boolean = false,
    val priceType: String = SaleEntity.PRICE_TYPE_RETAIL
)

data class InvoiceResult(
    val invoiceId: Long,
    val invoiceNumber: String,
    val totalAmount: Double,
    val totalProfit: Double,
    val itemCount: Int,
    val addedAsDebt: Boolean
)

data class DebtPaymentResult(
    val customerName: String,
    val amountPaid: Double,
    val remainingAfterPayment: Double,
    val method: DebtPaymentMethod,
    val isFullyPaid: Boolean
)

data class SupplierPaymentResult(
    val supplierName: String,
    val amountPaid: Double,
    val remainingAfterPayment: Double,
    val method: DebtPaymentMethod,
    val isFullySettled: Boolean
)

class StoreRepository(
    private val database: StoreDatabase,
    private val imageStorage: ProductImageStorage
) {
    private val productDao = database.productDao()
    private val debtDao = database.debtDao()
    private val debtPaymentDao = database.debtPaymentDao()
    private val saleDao = database.saleDao()
    private val invoiceDao = database.invoiceDao()
    private val supplierDao = database.supplierDao()
    private val supplierDebtDao = database.supplierDebtDao()
    private val supplierPaymentDao = database.supplierPaymentDao()

    val products: Flow<List<ProductEntity>> = productDao.getAllProducts()
    val debts: Flow<List<DebtEntity>> = debtDao.getAllDebts()
    val debtsWithPayments: Flow<List<DebtWithPayments>> = debtDao.getAllDebtsWithPayments()
    val debtPayments: Flow<List<DebtPaymentEntity>> = debtPaymentDao.getAllPayments()
    val totalCollectedDebtPayments: Flow<Double> = debtPaymentDao.getTotalCollectedPayments()
    val recentSales: Flow<List<SaleEntity>> = saleDao.getRecentSales()
    val allSales: Flow<List<SaleEntity>> = saleDao.getAllSales()
    val totalRealizedProfit: Flow<Double> = saleDao.getTotalRealizedProfit()
    val totalSalesCount: Flow<Int> = saleDao.getTotalSalesCount()
    val invoicesWithItems: Flow<List<InvoiceWithItems>> = invoiceDao.getAllInvoicesWithItems()
    val invoicesCount: Flow<Int> = invoiceDao.getInvoicesCount()
    val totalInvoicesRevenue: Flow<Double> = invoiceDao.getTotalInvoicesRevenue()
    val suppliersWithDebts: Flow<List<SupplierWithDebts>> = supplierDao.getSuppliersWithDebts()
    val supplierDebtsWithPayments: Flow<List<SupplierDebtWithPayments>> = supplierDebtDao.getAllSupplierDebtsWithPayments()
    val supplierPayments: Flow<List<SupplierPaymentEntity>> = supplierPaymentDao.getAllSupplierPayments()
    val totalPaidToSuppliers: Flow<Double> = supplierPaymentDao.getTotalPaidToSuppliers()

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
        debtDueDateMillis: Long? = null,
        cashierName: String = "الكاشير"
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
                        cashierName = cashierName,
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
        notes: String = "",
        cashierName: String = "الكاشير"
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

                    val isPackSale = requestItem.isPack && product.packSize > 1
                    val useWholesale = !isPackSale &&
                        requestItem.priceType.equals(SaleEntity.PRICE_TYPE_WHOLESALE, ignoreCase = true) &&
                        product.hasWholesaleSalePrice
                    val resolvedPriceType = if (useWholesale) {
                        SaleEntity.PRICE_TYPE_WHOLESALE
                    } else {
                        SaleEntity.PRICE_TYPE_RETAIL
                    }
                    val unitSellingPrice = when {
                        isPackSale -> product.effectivePackPrice
                        useWholesale -> product.wholesaleSalePrice
                        else -> product.retailPrice
                    }
                    val lineTotal = unitSellingPrice * requestItem.quantity
                    val lineCost = product.wholesalePrice * requestItem.quantity * (if (isPackSale) product.packSize else 1)
                    val lineProfit = lineTotal - lineCost
                    subtotal += lineTotal
                    grossProfit += lineProfit
                    totalUnits += requestItem.quantity

                    resolvedLines += InvoiceItemEntity(
                        invoiceId = 0L,
                        productId = product.id,
                        productName = product.name,
                        quantity = requestItem.quantity,
                        unitWholesalePrice = product.wholesalePrice,
                        unitRetailPrice = unitSellingPrice,
                        lineTotal = lineTotal,
                        lineProfit = lineProfit,
                        priceType = resolvedPriceType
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
                        cashierName = cashierName,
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
                            cashierName = cashierName,
                            soldAt = now,
                            priceType = line.priceType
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
            notes = debt.notes.trim(),
            isPaid = debt.isPaid || (debt.paidAmount >= debt.amount - 0.01 && debt.amount > 0.0)
        )
        if (cleaned.id == 0L) {
            debtDao.insertDebt(cleaned)
        } else {
            debtDao.updateDebt(cleaned)
        }
    }

    suspend fun recordDebtPayment(
        debtId: Long,
        amountPaid: Double,
        method: DebtPaymentMethod,
        referenceNumber: String = "",
        notes: String = ""
    ): Result<DebtPaymentResult> {
        if (amountPaid <= 0.0) {
            return Result.failure(IllegalArgumentException("مبلغ السداد يجب أن يكون أكبر من 0"))
        }

        return try {
            val result = database.withTransaction {
                val current = debtDao.getDebtById(debtId)
                    ?: throw IllegalStateException("سجل الدين غير موجود")
                val remaining = current.remainingAmount
                if (remaining <= 0.0 || current.isPaid) {
                    throw IllegalStateException("هذا الدين مسدد بالكامل بالفعل")
                }
                if (amountPaid > remaining + 0.01) {
                    throw IllegalArgumentException("مبلغ السداد يتجاوز المتبقي (${remaining})")
                }

                val now = System.currentTimeMillis()
                val effectivePayment = amountPaid.coerceAtMost(remaining)

                debtPaymentDao.insertPayment(
                    DebtPaymentEntity(
                        debtId = current.id,
                        customerName = current.customerName,
                        amountPaid = effectivePayment,
                        paymentMethod = method.storageKey,
                        referenceNumber = referenceNumber.trim(),
                        notes = notes.trim(),
                        paidAt = now
                    )
                )

                val newPaidAmount = (current.paidAmount + effectivePayment).coerceAtMost(current.amount)
                val fullyPaid = newPaidAmount >= current.amount - 0.01
                val finalPaidAmount = if (fullyPaid) current.amount else newPaidAmount

                debtDao.updateDebt(
                    current.copy(
                        paidAmount = finalPaidAmount,
                        isPaid = fullyPaid,
                        lastPaymentMethod = method.storageKey,
                        lastPaidAt = now
                    )
                )

                DebtPaymentResult(
                    customerName = current.customerName,
                    amountPaid = effectivePayment,
                    remainingAfterPayment = (current.amount - finalPaidAmount).coerceAtLeast(0.0),
                    method = method,
                    isFullyPaid = fullyPaid
                )
            }
            Result.success(result)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteDebtPayment(paymentId: Long) {
        database.withTransaction {
            val payment = debtPaymentDao.getPaymentById(paymentId) ?: return@withTransaction
            debtPaymentDao.deletePaymentById(paymentId)
            val debt = debtDao.getDebtById(payment.debtId) ?: return@withTransaction
            val remainingPayments = debtPaymentDao.getPaymentsForDebt(debt.id)
            val newPaidAmount = remainingPayments.sumOf { it.amountPaid }.coerceAtMost(debt.amount)
            val latestPayment = remainingPayments.firstOrNull()
            debtDao.updateDebt(
                debt.copy(
                    paidAmount = newPaidAmount,
                    isPaid = newPaidAmount >= debt.amount - 0.01 && debt.amount > 0.0,
                    lastPaymentMethod = latestPayment?.paymentMethod.orEmpty(),
                    lastPaidAt = latestPayment?.paidAt
                )
            )
        }
    }

    suspend fun setDebtPaid(debtId: Long, isPaid: Boolean) {
        database.withTransaction {
            val current = debtDao.getDebtById(debtId) ?: return@withTransaction
            if (isPaid) {
                val remaining = current.remainingAmount
                val now = System.currentTimeMillis()
                if (remaining > 0.0) {
                    debtPaymentDao.insertPayment(
                        DebtPaymentEntity(
                            debtId = current.id,
                            customerName = current.customerName,
                            amountPaid = remaining,
                            paymentMethod = DebtPaymentMethod.CASH.storageKey,
                            notes = "تسديد مباشر",
                            paidAt = now
                        )
                    )
                }
                debtDao.updateDebt(
                    current.copy(
                        paidAmount = current.amount,
                        isPaid = true,
                        lastPaymentMethod = current.lastPaymentMethod.ifBlank { DebtPaymentMethod.CASH.storageKey },
                        lastPaidAt = now
                    )
                )
            } else {
                // إعادة الفتح تحتفظ بسجل الدفعات السابقة، وتلغي فقط آخر دفعة
                // (الدفعة التي أكملت سداد الدين) حتى يعود للدين مبلغ متبقٍ.
                val payments = debtPaymentDao.getPaymentsForDebt(current.id)
                val closingPayment = payments.firstOrNull()
                if (closingPayment != null) {
                    debtPaymentDao.deletePaymentById(closingPayment.id)
                }
                val keptPayments = payments.drop(1)
                val keptPaidAmount = keptPayments.sumOf { it.amountPaid }
                    .coerceAtMost(current.amount)
                    .coerceAtLeast(0.0)
                val latestKept = keptPayments.firstOrNull()
                debtDao.updateDebt(
                    current.copy(
                        paidAmount = keptPaidAmount,
                        isPaid = false,
                        lastPaymentMethod = latestKept?.paymentMethod.orEmpty(),
                        lastPaidAt = latestKept?.paidAt
                    )
                )
            }
        }
    }

    suspend fun deleteDebt(debtId: Long) {
        debtDao.deleteDebtById(debtId)
    }

    suspend fun saveSupplier(supplier: SupplierEntity): Long {
        val cleaned = supplier.copy(
            name = supplier.name.trim(),
            phone = supplier.phone.trim(),
            category = supplier.category.trim(),
            notes = supplier.notes.trim()
        )
        return database.withTransaction {
            if (cleaned.id == 0L) {
                supplierDao.insertSupplier(cleaned)
            } else {
                supplierDao.updateSupplier(cleaned)
                supplierDebtDao.updateSupplierNameForDebts(cleaned.id, cleaned.name)
                supplierPaymentDao.updateSupplierNameForPayments(cleaned.id, cleaned.name)
                cleaned.id
            }
        }
    }

    suspend fun deleteSupplier(supplierId: Long) {
        supplierDao.deleteSupplierById(supplierId)
    }

    suspend fun saveSupplierDebt(debt: SupplierDebtEntity): Long {
        val cleaned = debt.copy(
            supplierName = debt.supplierName.trim(),
            description = debt.description.trim(),
            notes = debt.notes.trim(),
            isSettled = debt.isSettled || (debt.paidAmount >= debt.totalAmount - 0.01 && debt.totalAmount > 0.0)
        )
        return if (cleaned.id == 0L) {
            supplierDebtDao.insertSupplierDebt(cleaned)
        } else {
            supplierDebtDao.updateSupplierDebt(cleaned)
            cleaned.id
        }
    }

    suspend fun deleteSupplierDebt(debtId: Long) {
        supplierDebtDao.deleteSupplierDebtById(debtId)
    }

    suspend fun recordSupplierPayment(
        supplierDebtId: Long,
        amountPaid: Double,
        method: DebtPaymentMethod,
        referenceNumber: String = "",
        notes: String = ""
    ): Result<SupplierPaymentResult> {
        if (amountPaid <= 0.0) {
            return Result.failure(IllegalArgumentException("مبلغ الدفعة يجب أن يكون أكبر من 0"))
        }

        return try {
            val result = database.withTransaction {
                val current = supplierDebtDao.getSupplierDebtById(supplierDebtId)
                    ?: throw IllegalStateException("حساب الدين للمورد غير موجود")
                val remaining = current.remainingAmount
                if (remaining <= 0.0 || current.isSettled) {
                    throw IllegalStateException("هذا المستحق مسدد للمورد بالكامل بالفعل")
                }
                if (amountPaid > remaining + 0.01) {
                    throw IllegalArgumentException("مبلغ الدفعة يتجاوز المستحق (${remaining})")
                }

                val now = System.currentTimeMillis()
                val effectivePayment = amountPaid.coerceAtMost(remaining)

                supplierPaymentDao.insertSupplierPayment(
                    SupplierPaymentEntity(
                        supplierId = current.supplierId,
                        supplierDebtId = current.id,
                        supplierName = current.supplierName,
                        amountPaid = effectivePayment,
                        paymentMethod = method.storageKey,
                        referenceNumber = referenceNumber.trim(),
                        notes = notes.trim(),
                        paidAt = now
                    )
                )

                val newPaid = (current.paidAmount + effectivePayment).coerceAtMost(current.totalAmount)
                val settled = newPaid >= current.totalAmount - 0.01
                val finalPaid = if (settled) current.totalAmount else newPaid

                supplierDebtDao.updateSupplierDebt(
                    current.copy(
                        paidAmount = finalPaid,
                        isSettled = settled,
                        lastPaymentMethod = method.storageKey,
                        lastPaidAt = now
                    )
                )

                SupplierPaymentResult(
                    supplierName = current.supplierName,
                    amountPaid = effectivePayment,
                    remainingAfterPayment = (current.totalAmount - finalPaid).coerceAtLeast(0.0),
                    method = method,
                    isFullySettled = settled
                )
            }
            Result.success(result)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteSupplierPayment(paymentId: Long) {
        database.withTransaction {
            val payment = supplierPaymentDao.getPaymentById(paymentId) ?: return@withTransaction
            supplierPaymentDao.deleteSupplierPaymentById(paymentId)
            val debt = supplierDebtDao.getSupplierDebtById(payment.supplierDebtId) ?: return@withTransaction
            val remainingPayments = supplierPaymentDao.getPaymentsForSupplierDebt(debt.id)
            val newPaid = remainingPayments.sumOf { it.amountPaid }.coerceAtMost(debt.totalAmount)
            val latest = remainingPayments.firstOrNull()
            supplierDebtDao.updateSupplierDebt(
                debt.copy(
                    paidAmount = newPaid,
                    isSettled = newPaid >= debt.totalAmount - 0.01 && debt.totalAmount > 0.0,
                    lastPaymentMethod = latest?.paymentMethod.orEmpty(),
                    lastPaidAt = latest?.paidAt
                )
            )
        }
    }

    private fun generateInvoiceNumber(timestampMillis: Long): String {
        val formatter = SimpleDateFormat("yyMMdd-HHmmss", Locale.US)
        val suffix = (timestampMillis % 1000L).toString().padStart(3, '0')
        return "INV-${formatter.format(Date(timestampMillis))}-$suffix"
    }
}
