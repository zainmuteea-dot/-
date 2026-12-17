package com.example.data.repository

import com.example.data.local.DebtEntity
import com.example.data.local.DebtPaymentEntity
import com.example.data.local.InvoiceWithItems
import com.example.data.local.ProductEntity
import com.example.data.local.SaleEntity
import com.example.data.local.SupplierDebtEntity
import com.example.data.local.SupplierEntity
import com.example.data.local.SupplierPaymentEntity
import com.example.data.model.DebtPaymentMethod
import com.example.data.model.StorePinConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/**
 * Shared store data source scoped strictly to the authenticated store account UID.
 * All roles (Manager, Cashier, Inventory) observe and mutate the exact same shared
 * inventory, sales, invoices, debts, and suppliers streams.
 */
interface StoreDataSource {
    val hasPendingWrites: StateFlow<Boolean>

    val products: Flow<List<ProductEntity>>
    val allSales: Flow<List<SaleEntity>>
    val invoicesWithItems: Flow<List<InvoiceWithItems>>
    val debts: Flow<List<DebtEntity>>
    val debtPayments: Flow<List<DebtPaymentEntity>>
    val suppliersList: Flow<List<SupplierEntity>>
    val supplierDebtsList: Flow<List<SupplierDebtEntity>>
    val supplierPaymentsList: Flow<List<SupplierPaymentEntity>>
    val pinConfigFlow: Flow<StorePinConfig?>

    suspend fun saveProduct(product: ProductEntity, previousImagePath: String? = null): Result<Unit>
    suspend fun deleteProduct(product: ProductEntity): Result<Unit>

    suspend fun sellProduct(
        productId: Long,
        quantitySold: Int,
        debtCustomerName: String? = null,
        debtDueDateMillis: Long? = null,
        cashierName: String = "الكاشير"
    ): Result<SaleResult>

    suspend fun recordInvoice(
        items: List<InvoiceCartRequestItem>,
        discount: Double = 0.0,
        customerName: String = "",
        recordAsDebt: Boolean = false,
        debtDueDateMillis: Long? = null,
        notes: String = "",
        cashierName: String = "الكاشير"
    ): Result<InvoiceResult>

    suspend fun deleteInvoice(invoiceId: Long): Result<Unit>

    suspend fun saveDebt(debt: DebtEntity): Result<Unit>
    suspend fun recordDebtPayment(
        debtId: Long,
        amountPaid: Double,
        method: DebtPaymentMethod,
        referenceNumber: String = "",
        notes: String = ""
    ): Result<DebtPaymentResult>
    suspend fun deleteDebtPayment(paymentId: Long): Result<Unit>
    suspend fun setDebtPaid(debtId: Long, isPaid: Boolean): Result<Unit>
    suspend fun deleteDebt(debtId: Long): Result<Unit>

    suspend fun saveSupplier(supplier: SupplierEntity): Result<Long>
    suspend fun deleteSupplier(supplierId: Long): Result<Unit>
    suspend fun saveSupplierDebt(debt: SupplierDebtEntity): Result<Long>
    suspend fun deleteSupplierDebt(debtId: Long): Result<Unit>
    suspend fun recordSupplierPayment(
        supplierDebtId: Long,
        amountPaid: Double,
        method: DebtPaymentMethod,
        referenceNumber: String = "",
        notes: String = ""
    ): Result<SupplierPaymentResult>
    suspend fun deleteSupplierPayment(paymentId: Long): Result<Unit>

    suspend fun savePinConfig(config: StorePinConfig): Result<Unit>

    suspend fun refreshProductsFromServer(): Result<List<ProductEntity>> = Result.success(emptyList())

    suspend fun migrateLegacyProductsIfNeeded(legacyProducts: List<ProductEntity>): Result<Int> = Result.success(0)
}
