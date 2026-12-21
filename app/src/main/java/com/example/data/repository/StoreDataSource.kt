package com.example.data.repository

import android.net.Uri
import com.example.data.local.DebtEntity
import com.example.data.local.DebtPaymentEntity
import com.example.data.local.InvoiceWithItems
import com.example.data.local.ProductEntity
import com.example.data.local.SaleEntity
import com.example.data.local.SupplierDebtEntity
import com.example.data.local.SupplierEntity
import com.example.data.local.SupplierPaymentEntity
import com.example.data.model.CashHandover
import com.example.data.model.ClosedCashierStatement
import com.example.data.model.DebtPaymentMethod
import com.example.data.model.InventoryReconciliationRecord
import com.example.data.model.PurchaseInvoiceEntryMode
import com.example.data.model.PurchaseInvoiceImportResult
import com.example.data.model.PurchaseInvoiceLineDraft
import com.example.data.model.PurchaseInvoiceRecord
import com.example.data.model.ReconciliationLineItem
import com.example.data.model.ReconciliationPeriodType
import com.example.data.model.SaleReturnRecord
import com.example.data.model.ShopCategory
import com.example.data.model.StockAdjustment
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf

/**
 * Shared shop data source scoped strictly to shops/{shopId}/...
 * Role-based permissions are enforced BOTH in the UI and server-side in Firestore Security Rules:
 * - Manager: full CRUD across products, product_costs, sales, invoices, debts, suppliers, and cash handover confirmations.
 * - Cashier: read products (no wholesalePrice), add products without cost, adjust stock of own added products only,
 *   deduct stock via sales/invoices, read own invoices & handovers only, submit cash handovers, and manage customer debts (no deletes).
 */
data class StoreDataCounts(
    val products: Int = 0,
    val invoices: Int = 0,
    val sales: Int = 0,
    val purchases: Int = 0,
    val debts: Int = 0,
    val shifts: Int = 0,
    val returns: Int = 0,
    val reconciliations: Int = 0,
    val closedStatements: Int = 0
) {
    val totalCount: Int
        get() = products + invoices + sales + purchases + debts + shifts + returns + reconciliations + closedStatements
}

data class ResetProgress(
    val stepLabel: String,
    val completedCollections: Int,
    val totalCollections: Int
)

interface StoreDataSource {
    val hasPendingWrites: StateFlow<Boolean>
    val hasMoreProducts: StateFlow<Boolean>
        get() = kotlinx.coroutines.flow.MutableStateFlow(false)
    val isLoadingProducts: StateFlow<Boolean>
        get() = kotlinx.coroutines.flow.MutableStateFlow(false)

    val products: Flow<List<ProductEntity>>
    val shopCategories: Flow<List<ShopCategory>>
        get() = flowOf(emptyList())
    val stockAdjustments: Flow<List<StockAdjustment>>
        get() = flowOf(emptyList())
    val allSales: Flow<List<SaleEntity>>
    val allSalesIncludingReturns: Flow<List<SaleEntity>>
        get() = allSales
    val invoicesWithItems: Flow<List<InvoiceWithItems>>
    val cashHandovers: Flow<List<CashHandover>>
        get() = flowOf(emptyList())
    val closedCashierStatements: Flow<List<ClosedCashierStatement>>
        get() = flowOf(emptyList())
    val purchaseInvoices: Flow<List<PurchaseInvoiceRecord>>
        get() = flowOf(emptyList())
    val inventoryReconciliations: Flow<List<InventoryReconciliationRecord>>
        get() = flowOf(emptyList())
    val saleReturns: Flow<List<SaleReturnRecord>>
        get() = flowOf(emptyList())
    val debts: Flow<List<DebtEntity>>
    val debtPayments: Flow<List<DebtPaymentEntity>>
    val suppliersList: Flow<List<SupplierEntity>>
    val supplierDebtsList: Flow<List<SupplierDebtEntity>>
    val supplierPaymentsList: Flow<List<SupplierPaymentEntity>>

    suspend fun loadInitialProducts(forceServer: Boolean = false): Result<List<ProductEntity>> =
        refreshProductsFromServer()

    suspend fun loadNextProductsPage(): Result<List<ProductEntity>> =
        Result.success(emptyList())

    suspend fun findProductByBarcode(barcode: String): Result<ProductEntity?> =
        Result.success(null)

    suspend fun activateSection(section: String, forceServer: Boolean = false) {}

    fun deactivateAllListeners() {}

    suspend fun loadAllProductsForReconciliation(forceServer: Boolean = false): Result<List<ProductEntity>> =
        refreshProductsFromServer()

    suspend fun addShopCategory(name: String): Result<ShopCategory> =
        Result.failure(UnsupportedOperationException("غير مدعوم في التخزين المحلي"))
    suspend fun saveProduct(
        product: ProductEntity,
        previousImagePath: String? = null,
        pickedPhotoUri: Uri? = null,
        removeExistingPhoto: Boolean = false,
        adjustedByName: String = ""
    ): Result<Unit>
    suspend fun addProductByCashier(
        product: ProductEntity,
        addedByName: String,
        pickedPhotoUri: Uri? = null
    ): Result<Unit> =
        Result.failure(UnsupportedOperationException("غير مدعوم في التخزين المحلي"))
    suspend fun adjustProductStock(
        productId: Long,
        newStockQuantity: Int,
        adjustedByName: String,
        reason: String = "تعديل سريع للكمية"
    ): Result<Unit> =
        Result.failure(UnsupportedOperationException("تعديل الكمية من صلاحيات الإدارة، يرجى مراجعة المدير"))
    suspend fun updateCashierOwnProductStock(productId: Long, newStockQuantity: Int): Result<Unit> =
        Result.failure(SecurityException("تعديل الكمية من صلاحيات الإدارة، يرجى مراجعة المدير"))
    suspend fun deleteProduct(product: ProductEntity): Result<Unit>
    suspend fun restoreDeletedProduct(product: ProductEntity): Result<Unit> =
        saveProduct(product = product)

    suspend fun sellProduct(
        productId: Long,
        quantitySold: Int,
        debtCustomerName: String? = null,
        debtDueDateMillis: Long? = null,
        cashierName: String = "الكاشير",
        debtCustomerPhone: String = "",
        cashPaidNow: Double = 0.0
    ): Result<SaleResult>

    suspend fun recordInvoice(
        items: List<InvoiceCartRequestItem>,
        discount: Double = 0.0,
        customerName: String = "",
        recordAsDebt: Boolean = false,
        debtDueDateMillis: Long? = null,
        notes: String = "",
        cashierName: String = "الكاشير",
        customerPhone: String = "",
        cashPaidNow: Double = 0.0
    ): Result<InvoiceResult>

    suspend fun deleteInvoice(invoiceId: Long): Result<Unit>

    suspend fun submitCashHandover(
        amount: Double,
        notes: String,
        cashierName: String
    ): Result<Unit> = Result.failure(UnsupportedOperationException("غير مدعوم في التخزين المحلي"))

    suspend fun confirmCashHandover(
        handoverId: String,
        managerName: String
    ): Result<Unit> = Result.failure(UnsupportedOperationException("غير مدعوم في التخزين المحلي"))

    suspend fun rejectCashHandover(
        handoverId: String,
        managerName: String,
        reason: String
    ): Result<Unit> = Result.failure(UnsupportedOperationException("غير مدعوم في التخزين المحلي"))

    suspend fun closeCashierStatement(statement: ClosedCashierStatement): Result<ClosedCashierStatement> =
        Result.failure(UnsupportedOperationException("إغلاق الوردية غير مدعوم في هذا الوضع"))

    suspend fun importPurchaseInvoice(
        supplierName: String,
        invoiceDateMillis: Long,
        entryMode: PurchaseInvoiceEntryMode,
        declaredTotal: Double,
        totalMismatchConfirmed: Boolean,
        invoiceImageUri: Uri?,
        lines: List<PurchaseInvoiceLineDraft>,
        managerName: String
    ): Result<PurchaseInvoiceImportResult> =
        Result.failure(UnsupportedOperationException("إضافة من فاتورة متاحة للمدير فقط في وضع المزامنة السحابية"))

    suspend fun deletePurchaseInvoice(invoiceId: String): Result<Unit> =
        Result.failure(UnsupportedOperationException("حذف فواتير الشراء متاح للمدير فقط"))

    suspend fun saveReconciliationDraft(
        periodType: ReconciliationPeriodType,
        year: Int,
        month: Int,
        items: List<ReconciliationLineItem>,
        managerName: String
    ): Result<InventoryReconciliationRecord> =
        Result.failure(UnsupportedOperationException("حفظ مسودة الجرد متاح للمدير فقط في وضع المزامنة السحابية"))

    suspend fun deleteReconciliationDraft(draftId: String): Result<Unit> =
        Result.failure(UnsupportedOperationException("إلغاء مسودة الجرد متاح للمدير فقط"))

    suspend fun approveReconciliation(
        periodType: ReconciliationPeriodType,
        year: Int,
        month: Int,
        items: List<ReconciliationLineItem>,
        managerName: String
    ): Result<InventoryReconciliationRecord> =
        Result.failure(UnsupportedOperationException("اعتماد الجرد متاح للمدير فقط"))

    suspend fun createSaleReturn(
        record: SaleReturnRecord,
        actorName: String
    ): Result<SaleReturnRecord> =
        Result.failure(UnsupportedOperationException("المرتجعات متاحة في وضع المزامنة السحابية فقط"))

    suspend fun voidSaleReturn(
        returnId: String,
        reason: String,
        managerName: String
    ): Result<Unit> =
        Result.failure(UnsupportedOperationException("إلغاء المرتجع متاح للمدير فقط"))

    suspend fun saveDebt(debt: DebtEntity): Result<Unit>
    suspend fun recordDebtPayment(
        debtId: Long,
        amountPaid: Double,
        method: DebtPaymentMethod,
        referenceNumber: String = "",
        notes: String = "",
        receivedByName: String = ""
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

    suspend fun refreshProductsFromServer(): Result<List<ProductEntity>> = Result.success(emptyList())

    suspend fun migrateLegacyProductsIfNeeded(legacyProducts: List<ProductEntity>): Result<Int> = Result.success(0)

    suspend fun migrateLocalProductImagesToStorage(): Result<Int> = Result.success(0)

    suspend fun exportBackupJson(): Result<String> =
        Result.failure(UnsupportedOperationException("النسخ الاحتياطي غير مدعوم في هذا الوضع"))

    suspend fun importBackupJson(jsonContent: String): Result<Int> =
        Result.failure(UnsupportedOperationException("استعادة النسخة الاحتياطية متاحة لمالك المتجر فقط"))

    suspend fun resetAllShopData(
        onProgress: (ResetProgress) -> Unit = {}
    ): Result<StoreDataCounts> =
        Result.failure(UnsupportedOperationException("تصفير البيانات متاح لمالك المتجر فقط"))
}
