package com.example.ui

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.firebase.FirestoreErrorHandler
import com.example.data.firebase.NetworkSyncMonitor
import com.example.data.firebase.OperationType
import com.example.data.local.DebtEntity
import com.example.data.local.DebtPaymentEntity
import com.example.data.local.DebtWithPayments
import com.example.data.local.InvoiceWithItems
import com.example.data.local.ProductEntity
import com.example.data.local.SaleEntity
import com.example.data.local.SupplierDebtEntity
import com.example.data.local.SupplierDebtWithPayments
import com.example.data.local.SupplierEntity
import com.example.data.local.SupplierPaymentEntity
import com.example.data.local.SupplierWithDebts
import com.example.data.model.AppTab
import com.example.data.model.CashierUser
import com.example.data.model.CategoryFilter
import com.example.data.model.CloudSyncStatus
import com.example.data.model.DebtPaymentMethod
import com.example.data.model.FinancialReportCalculator
import com.example.data.model.FinancialReportSnapshot
import com.example.data.model.InventoryViewMode
import com.example.data.model.PinSessionStorage
import com.example.data.model.ProductCategory
import com.example.data.model.StorePinConfig
import com.example.data.model.UserRole
import com.example.data.repository.FirestoreStoreRepository
import com.example.data.repository.InvoiceCartRequestItem
import com.example.data.repository.InvoiceResult
import com.example.data.repository.ProductImageStorage
import com.example.data.repository.SaleResult
import com.example.ui.util.FormatUtils
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Calendar

data class CartLineUi(
    val product: ProductEntity,
    val quantity: Int
) {
    val lineTotal: Double get() = product.retailPrice * quantity
    val lineProfit: Double get() = product.unitProfit * quantity
}

data class StoreUiState(
    val allProducts: List<ProductEntity> = emptyList(),
    val filteredProducts: List<ProductEntity> = emptyList(),
    val lowStockProducts: List<ProductEntity> = emptyList(),
    val totalProductsCount: Int = 0,
    val totalUnitsInStock: Int = 0,
    val totalExpectedProfit: Double = 0.0,
    val totalStockValue: Double = 0.0,
    val totalRetailValue: Double = 0.0,
    val debts: List<DebtEntity> = emptyList(),
    val visibleDebts: List<DebtEntity> = emptyList(),
    val debtsWithPayments: List<DebtWithPayments> = emptyList(),
    val visibleDebtsWithPayments: List<DebtWithPayments> = emptyList(),
    val debtPayments: List<DebtPaymentEntity> = emptyList(),
    val totalCollectedDebtPayments: Double = 0.0,
    val totalUnpaidDebts: Double = 0.0,
    val unpaidDebtsCount: Int = 0,
    val overdueDebtsCount: Int = 0,
    val recentSales: List<SaleEntity> = emptyList(),
    val allSales: List<SaleEntity> = emptyList(),
    val totalSalesCount: Int = 0,
    val totalRealizedProfit: Double = 0.0,
    val financialReport: FinancialReportSnapshot = FinancialReportSnapshot(),
    val cartLines: List<CartLineUi> = emptyList(),
    val cartTotalUnits: Int = 0,
    val cartSubtotal: Double = 0.0,
    val cartDiscount: Double = 0.0,
    val cartTotalAmount: Double = 0.0,
    val cartExpectedProfit: Double = 0.0,
    val invoices: List<InvoiceWithItems> = emptyList(),
    val invoicesCount: Int = 0,
    val totalInvoicesRevenue: Double = 0.0,
    val searchQuery: String = "",
    val selectedFilter: CategoryFilter = CategoryFilter.ALL,
    val inventoryViewMode: InventoryViewMode = InventoryViewMode.CARDS,
    val showPaidDebts: Boolean = false,
    val suppliersWithDebts: List<SupplierWithDebts> = emptyList(),
    val supplierDebtsWithPayments: List<SupplierDebtWithPayments> = emptyList(),
    val supplierPayments: List<SupplierPaymentEntity> = emptyList(),
    val totalSupplierDebtsRemaining: Double = 0.0,
    val totalPaidToSuppliers: Double = 0.0,
    val unsettledSupplierDebtsCount: Int = 0,
    val activeCashier: CashierUser = CashierUser.CASHIER_1,
    val isCashierLocked: Boolean = false,
    val syncStatus: CloudSyncStatus = CloudSyncStatus.SYNCED,
    val syncErrorMessage: String? = null
)

class StoreViewModel(
    private val repository: FirestoreStoreRepository,
    private val currentUserId: String,
    private val imageStorage: ProductImageStorage,
    private val networkMonitor: NetworkSyncMonitor,
    private val pinSessionStorage: PinSessionStorage
) : ViewModel() {

    private val _activeRole = MutableStateFlow(pinSessionStorage.getSavedRole(currentUserId))
    val activeRole: StateFlow<UserRole?> = _activeRole.asStateFlow()

    private val _selectedTab = MutableStateFlow(
        _activeRole.value?.allowedTabs?.firstOrNull() ?: AppTab.INVENTORY
    )
    val selectedTab: StateFlow<AppTab> = _selectedTab.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    private val _selectedFilter = MutableStateFlow(CategoryFilter.ALL)
    private val _inventoryViewMode = MutableStateFlow(InventoryViewMode.CARDS)
    private val _showPaidDebts = MutableStateFlow(false)

    private val _cartQuantities = MutableStateFlow<Map<Long, Int>>(emptyMap())
    private val _cartDiscount = MutableStateFlow(0.0)

    private val _lastSaleResult = MutableStateFlow<SaleResult?>(null)
    val lastSaleResult: StateFlow<SaleResult?> = _lastSaleResult.asStateFlow()

    private val _lastInvoiceResult = MutableStateFlow<InvoiceResult?>(null)
    val lastInvoiceResult: StateFlow<InvoiceResult?> = _lastInvoiceResult.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _syncError = MutableStateFlow<String?>(null)

    private val _activeCashier = MutableStateFlow(CashierUser.CASHIER_1)
    private val _isCashierLocked = MutableStateFlow(false)

    private fun <T> Flow<T>.safeFirestore(path: String, fallback: T): Flow<T> = catch { e ->
        val firestoreEx = when {
            e is FirebaseFirestoreException -> e
            e is CancellationException && e.cause is FirebaseFirestoreException ->
                e.cause as FirebaseFirestoreException
            e is CancellationException -> throw e
            else -> null
        }
        val reported = firestoreEx ?: (e as? Exception ?: Exception(e.message))
        FirestoreErrorHandler.handleFirestoreError(reported, OperationType.LIST, "users/$currentUserId/$path")
        _syncError.value = firestoreEx?.localizedMessage ?: reported.localizedMessage
        emit(fallback)
    }

    val pinConfig: StateFlow<StorePinConfig> = repository.pinConfigFlow
        .onEach { remoteConfig ->
            if (remoteConfig != null) {
                pinSessionStorage.cachePins(remoteConfig)
            }
        }
        .safeFirestore("store_config/pins", pinSessionStorage.getCachedPins())
        .combine(MutableStateFlow(pinSessionStorage.getCachedPins())) { remote, cached ->
            remote ?: cached
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = pinSessionStorage.getCachedPins()
        )

    private val syncStatusFlow: Flow<CloudSyncStatus> = combine(
        networkMonitor.isOnline,
        repository.hasPendingWrites,
        _syncError
    ) { isOnline, hasPending, syncError ->
        when {
            !isOnline -> CloudSyncStatus.OFFLINE
            syncError != null -> CloudSyncStatus.ERROR
            hasPending -> CloudSyncStatus.SYNCING
            else -> CloudSyncStatus.SYNCED
        }
    }

    private data class FilterInputs(
        val searchQuery: String,
        val selectedFilter: CategoryFilter,
        val viewMode: InventoryViewMode,
        val showPaidDebts: Boolean,
        val activeCashier: CashierUser,
        val isCashierLocked: Boolean,
        val syncStatus: CloudSyncStatus,
        val syncError: String?
    )

    private data class SalesSummary(
        val recentSales: List<SaleEntity>,
        val allSales: List<SaleEntity>,
        val totalSalesCount: Int,
        val totalRealizedProfit: Double
    )

    private data class InvoiceSummary(
        val invoices: List<InvoiceWithItems>,
        val invoicesCount: Int,
        val totalInvoicesRevenue: Double,
        val cartQuantities: Map<Long, Int>,
        val cartDiscount: Double
    )

    private data class DebtSummary(
        val debtsWithPayments: List<DebtWithPayments>,
        val debtPayments: List<DebtPaymentEntity>,
        val totalCollected: Double
    )

    private data class SupplierSummary(
        val suppliersWithDebts: List<SupplierWithDebts>,
        val supplierDebtsWithPayments: List<SupplierDebtWithPayments>,
        val supplierPayments: List<SupplierPaymentEntity>,
        val totalPaidToSuppliers: Double
    )

    private data class AccountsSummary(
        val debtSummary: DebtSummary,
        val supplierSummary: SupplierSummary
    )

    private val syncMetaFlow = combine(syncStatusFlow, _syncError) { status, err -> status to err }
    private val cashierStateFlow = combine(_activeCashier, _isCashierLocked) { user, locked -> user to locked }

    private val filterInputsFlow = combine(
        _searchQuery,
        _selectedFilter,
        _inventoryViewMode,
        _showPaidDebts,
        combine(cashierStateFlow, syncMetaFlow) { c, s -> c to s }
    ) { query, filter, viewMode, showPaid, meta ->
        FilterInputs(
            searchQuery = query,
            selectedFilter = filter,
            viewMode = viewMode,
            showPaidDebts = showPaid,
            activeCashier = meta.first.first,
            isCashierLocked = meta.first.second,
            syncStatus = meta.second.first,
            syncError = meta.second.second
        )
    }

    private val productsFlow = repository.products.safeFirestore("products", emptyList())

    private val salesSummaryFlow = combine(
        repository.recentSales.safeFirestore("sales", emptyList()),
        repository.allSales.safeFirestore("sales", emptyList()),
        repository.totalSalesCount.safeFirestore("sales", 0),
        repository.totalRealizedProfit.safeFirestore("sales", 0.0)
    ) { recentSales, allSales, totalCount, totalProfit ->
        SalesSummary(recentSales, allSales, totalCount, totalProfit)
    }

    private val invoiceAndCartFlow = combine(
        repository.invoicesWithItems.safeFirestore("invoices", emptyList()),
        repository.invoicesCount.safeFirestore("invoices", 0),
        repository.totalInvoicesRevenue.safeFirestore("invoices", 0.0),
        _cartQuantities,
        _cartDiscount
    ) { invoices, invoicesCount, totalRevenue, cartQty, discount ->
        InvoiceSummary(invoices, invoicesCount, totalRevenue, cartQty, discount)
    }

    private val debtSummaryFlow = combine(
        repository.debtsWithPayments.safeFirestore("debts", emptyList()),
        repository.debtPayments.safeFirestore("debt_payments", emptyList()),
        repository.totalCollectedDebtPayments.safeFirestore("debt_payments", 0.0)
    ) { debtsWithPayments, payments, totalCollected ->
        DebtSummary(debtsWithPayments, payments, totalCollected)
    }

    private val supplierSummaryFlow = combine(
        repository.suppliers.suppliersWithDebts.safeFirestore("suppliers", emptyList()),
        repository.suppliers.supplierDebtsWithPayments.safeFirestore("supplier_debts", emptyList()),
        repository.suppliers.supplierPayments.safeFirestore("supplier_payments", emptyList()),
        repository.suppliers.totalPaidToSuppliers.safeFirestore("supplier_payments", 0.0)
    ) { suppliers, debts, payments, totalPaid ->
        SupplierSummary(suppliers, debts, payments, totalPaid)
    }

    private val accountsSummaryFlow = combine(debtSummaryFlow, supplierSummaryFlow) { d, s ->
        AccountsSummary(d, s)
    }

    val uiState: StateFlow<StoreUiState> = combine(
        productsFlow,
        accountsSummaryFlow,
        salesSummaryFlow,
        invoiceAndCartFlow,
        filterInputsFlow
    ) { products, accountsSummary, salesSummary, invoiceSummary, filters ->
        val debtSummary = accountsSummary.debtSummary
        val supplierSummary = accountsSummary.supplierSummary
        val query = filters.searchQuery.trim()
        val filtered = products.filter { product ->
            val matchesFilter = filters.selectedFilter.matches(product.category, product.stockQuantity)
            val matchesSearch = if (query.isEmpty()) true else {
                product.name.contains(query, ignoreCase = true) ||
                    product.barcode.contains(query, ignoreCase = true)
            }
            matchesFilter && matchesSearch
        }

        val lowStock = products.filter { it.isLowStock }
        val startOfToday = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val debtsWithPayments = debtSummary.debtsWithPayments
        val debts = debtsWithPayments.map { it.debt }
        val unpaidDebts = debts.filter { !it.isPaid }
        val visibleDebtsWithPayments = if (filters.showPaidDebts) {
            debtsWithPayments
        } else {
            debtsWithPayments.filter { !it.debt.isPaid }
        }
        val visibleDebts = visibleDebtsWithPayments.map { it.debt }

        val productsById = products.associateBy { it.id }
        val cartLines = invoiceSummary.cartQuantities.mapNotNull { (productId, requestedQty) ->
            val product = productsById[productId] ?: return@mapNotNull null
            if (product.stockQuantity <= 0 || requestedQty <= 0) return@mapNotNull null
            CartLineUi(
                product = product,
                quantity = requestedQty.coerceAtMost(product.stockQuantity)
            )
        }
        val cartSubtotal = cartLines.sumOf { it.lineTotal }
        val effectiveDiscount = invoiceSummary.cartDiscount.coerceIn(0.0, cartSubtotal)
        val cartTotalAmount = (cartSubtotal - effectiveDiscount).coerceAtLeast(0.0)
        val cartExpectedProfit = cartLines.sumOf { it.lineProfit } - effectiveDiscount

        val financialReport = FinancialReportCalculator.calculate(
            sales = salesSummary.allSales,
            products = products,
            invoices = invoiceSummary.invoices,
            debtPayments = debtSummary.debtPayments
        )

        StoreUiState(
            allProducts = products,
            filteredProducts = filtered,
            lowStockProducts = lowStock,
            totalProductsCount = products.size,
            totalUnitsInStock = products.sumOf { it.stockQuantity },
            totalExpectedProfit = products.sumOf { it.totalExpectedProfit },
            totalStockValue = products.sumOf { it.totalStockWholesaleValue },
            totalRetailValue = products.sumOf { it.totalStockRetailValue },
            debts = debts,
            visibleDebts = visibleDebts,
            debtsWithPayments = debtsWithPayments,
            visibleDebtsWithPayments = visibleDebtsWithPayments,
            debtPayments = debtSummary.debtPayments,
            totalCollectedDebtPayments = debtSummary.totalCollected,
            totalUnpaidDebts = unpaidDebts.sumOf { it.remainingAmount },
            unpaidDebtsCount = unpaidDebts.size,
            overdueDebtsCount = unpaidDebts.count { it.dueDateMillis < startOfToday },
            recentSales = salesSummary.recentSales,
            allSales = salesSummary.allSales,
            totalSalesCount = salesSummary.totalSalesCount,
            totalRealizedProfit = salesSummary.totalRealizedProfit,
            financialReport = financialReport,
            cartLines = cartLines,
            cartTotalUnits = cartLines.sumOf { it.quantity },
            cartSubtotal = cartSubtotal,
            cartDiscount = effectiveDiscount,
            cartTotalAmount = cartTotalAmount,
            cartExpectedProfit = cartExpectedProfit,
            invoices = invoiceSummary.invoices,
            invoicesCount = invoiceSummary.invoicesCount,
            totalInvoicesRevenue = invoiceSummary.totalInvoicesRevenue,
            searchQuery = filters.searchQuery,
            selectedFilter = filters.selectedFilter,
            inventoryViewMode = filters.viewMode,
            showPaidDebts = filters.showPaidDebts,
            suppliersWithDebts = supplierSummary.suppliersWithDebts,
            supplierDebtsWithPayments = supplierSummary.supplierDebtsWithPayments,
            supplierPayments = supplierSummary.supplierPayments,
            totalSupplierDebtsRemaining = supplierSummary.supplierDebtsWithPayments
                .filter { !it.debt.isSettled }
                .sumOf { it.debt.remainingAmount },
            totalPaidToSuppliers = supplierSummary.totalPaidToSuppliers,
            unsettledSupplierDebtsCount = supplierSummary.supplierDebtsWithPayments.count { !it.debt.isSettled },
            activeCashier = filters.activeCashier,
            isCashierLocked = filters.isCashierLocked,
            syncStatus = filters.syncStatus,
            syncErrorMessage = filters.syncError
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = StoreUiState(
            syncStatus = if (networkMonitor.isOnline.value) CloudSyncStatus.SYNCED else CloudSyncStatus.OFFLINE
        )
    )

    // -------------------------------------------------------------------------
    // PIN Login, Role Session & PIN Management
    // -------------------------------------------------------------------------
    fun loginWithPin(enteredPin: String): UserRole? {
        val matchedRole = pinConfig.value.resolveRole(enteredPin) ?: return null
        pinSessionStorage.saveRoleSession(currentUserId, matchedRole)
        _activeRole.value = matchedRole
        _selectedTab.value = matchedRole.allowedTabs.first()
        _statusMessage.value = "مرحباً بك! تم الدخول بصلاحية: ${matchedRole.arabicTitle}"
        return matchedRole
    }

    fun logoutPinSession() {
        pinSessionStorage.clearRoleSession()
        _activeRole.value = null
        clearCart()
    }

    fun updatePinConfig(newConfig: StorePinConfig, onResult: (Result<Unit>) -> Unit = {}) {
        if (_activeRole.value?.canManagePins != true) {
            val err = IllegalAccessException("تغيير أكواد الدخول متاح للمدير فقط")
            _statusMessage.value = err.message
            onResult(Result.failure(err))
            return
        }
        viewModelScope.launch {
            val result = repository.savePinConfig(newConfig)
            result.onSuccess {
                pinSessionStorage.cachePins(newConfig)
                _statusMessage.value = "تم حفظ أكواد PIN ومزامنتها سحابياً بنجاح"
            }.onFailure { err ->
                _statusMessage.value = err.message ?: "تعذر حفظ أكواد PIN"
            }
            onResult(result)
        }
    }

    fun selectTab(tab: AppTab) {
        val allowed = _activeRole.value?.allowedTabs ?: AppTab.entries
        if (tab in allowed) {
            _selectedTab.value = tab
        }
    }

    fun updateSearchQuery(query: String) { _searchQuery.value = query }
    fun selectCategoryFilter(filter: CategoryFilter) { _selectedFilter.value = filter }
    fun setInventoryViewMode(mode: InventoryViewMode) { _inventoryViewMode.value = mode }
    fun setShowPaidDebts(show: Boolean) { _showPaidDebts.value = show }

    fun saveProduct(
        existingProduct: ProductEntity?,
        name: String,
        category: ProductCategory,
        wholesalePrice: Double,
        retailPrice: Double,
        stockQuantity: Int,
        barcode: String,
        pickedPhotoUri: Uri?,
        removeExistingPhoto: Boolean
    ) {
        viewModelScope.launch {
            val previousPath = existingProduct?.imagePath
            val finalImagePath = when {
                pickedPhotoUri != null -> imageStorage.copyImageToInternalStorage(pickedPhotoUri)
                removeExistingPhoto -> null
                else -> previousPath
            }
            val entity = ProductEntity(
                id = existingProduct?.id ?: 0L,
                name = name,
                category = category.storageKey,
                wholesalePrice = wholesalePrice,
                retailPrice = retailPrice,
                stockQuantity = stockQuantity,
                barcode = barcode,
                imagePath = finalImagePath
            )
            val result = repository.saveProduct(entity, previousImagePath = previousPath)
            _statusMessage.value = result.fold(
                onSuccess = {
                    if (existingProduct == null) "تمت إضافة الصنف ومزامنته سحابياً" else "تم تحديث الصنف ومزامنته"
                },
                onFailure = { it.message ?: "تعذر حفظ الصنف" }
            )
        }
    }

    fun deleteProduct(product: ProductEntity) {
        viewModelScope.launch {
            val result = repository.deleteProduct(product)
            _statusMessage.value = result.fold(
                onSuccess = { "تم حذف الصنف: ${product.name}" },
                onFailure = { it.message ?: "تعذر حذف الصنف" }
            )
        }
    }

    fun sellProduct(
        product: ProductEntity,
        quantitySold: Int,
        debtCustomerName: String? = null,
        debtDueDateMillis: Long? = null
    ) {
        viewModelScope.launch {
            val result = repository.sellProduct(
                productId = product.id,
                quantitySold = quantitySold,
                debtCustomerName = debtCustomerName,
                debtDueDateMillis = debtDueDateMillis,
                cashierName = _activeRole.value?.arabicTitle ?: _activeCashier.value.arabicName
            )
            result.onSuccess { _lastSaleResult.value = it }
                .onFailure { _statusMessage.value = it.message ?: "حدث خطأ أثناء إتمام البيع" }
        }
    }

    fun loginCashier(user: CashierUser, pin: String): Boolean {
        if (!CashierUser.verifyCredentials(user, pin)) return false
        _activeCashier.value = user
        _isCashierLocked.value = false
        _statusMessage.value = "تم تسجيل دخول ${user.arabicName} إلى الكاشير"
        return true
    }

    fun lockCashier() {
        _isCashierLocked.value = true
        _statusMessage.value = "تم قفل جلسة الكاشير"
    }

    fun quickCashierSell(product: ProductEntity, quantity: Int = 1) {
        if (_isCashierLocked.value) {
            _statusMessage.value = "يرجى تسجيل دخول الكاشير أولاً بالرمز 123"
            return
        }
        val cashierName = _activeCashier.value.arabicName
        viewModelScope.launch {
            val result = repository.recordInvoice(
                items = listOf(InvoiceCartRequestItem(productId = product.id, quantity = quantity)),
                discount = 0.0,
                customerName = "",
                recordAsDebt = false,
                debtDueDateMillis = null,
                notes = "بيع سريع عبر $cashierName",
                cashierName = cashierName
            )
            result.onSuccess { invoiceResult ->
                _lastInvoiceResult.value = invoiceResult
                _statusMessage.value = "تم بيع \"${product.name}\" عبر $cashierName (${FormatUtils.formatCurrency(invoiceResult.totalAmount)})"
            }.onFailure { _statusMessage.value = it.message ?: "تعذر إتمام البيع عبر الكاشير" }
        }
    }

    fun saveDebt(existingDebt: DebtEntity?, customerName: String, amount: Double, dueDateMillis: Long, notes: String) {
        viewModelScope.launch {
            val entity = DebtEntity(
                id = existingDebt?.id ?: 0L,
                customerName = customerName,
                amount = amount,
                dueDateMillis = dueDateMillis,
                notes = notes,
                isPaid = existingDebt?.isPaid ?: false,
                createdAt = existingDebt?.createdAt ?: System.currentTimeMillis(),
                paidAmount = existingDebt?.paidAmount ?: 0.0,
                lastPaymentMethod = existingDebt?.lastPaymentMethod.orEmpty(),
                lastPaidAt = existingDebt?.lastPaidAt
            )
            val result = repository.saveDebt(entity)
            _statusMessage.value = result.fold(
                onSuccess = { if (existingDebt == null) "تم تسجيل الدين على $customerName" else "تم تحديث بيانات الدين" },
                onFailure = { it.message ?: "تعذر حفظ الدين" }
            )
        }
    }

    fun recordDebtPayment(debt: DebtEntity, amountPaid: Double, method: DebtPaymentMethod, referenceNumber: String, notes: String) {
        viewModelScope.launch {
            val result = repository.recordDebtPayment(debt.id, amountPaid, method, referenceNumber, notes)
            result.onSuccess { p ->
                _statusMessage.value = if (p.isFullyPaid) {
                    "${p.method.paidLabel} • تم تسديد دين ${p.customerName} بالكامل"
                } else {
                    "${p.method.paidLabel} (${FormatUtils.formatCurrency(p.amountPaid)}) • المتبقي ${FormatUtils.formatCurrency(p.remainingAfterPayment)}"
                }
            }.onFailure { _statusMessage.value = it.message ?: "تعذر تسجيل السداد" }
        }
    }

    fun deleteDebtPayment(payment: DebtPaymentEntity) {
        viewModelScope.launch {
            repository.deleteDebtPayment(payment.id)
            _statusMessage.value = "تم حذف عملية السداد وتحديث رصيد الدين"
        }
    }

    fun toggleDebtPaid(debt: DebtEntity) {
        viewModelScope.launch {
            val nextPaid = !debt.isPaid
            repository.setDebtPaid(debt.id, nextPaid)
            _statusMessage.value = if (nextPaid) {
                "تم تسديد دين ${debt.customerName}"
            } else {
                "تمت إعادة فتح دين ${debt.customerName} مع الاحتفاظ بالدفعات السابقة"
            }
        }
    }

    fun deleteDebt(debt: DebtEntity) {
        viewModelScope.launch {
            repository.deleteDebt(debt.id)
            _statusMessage.value = "تم حذف سجل الدين"
        }
    }

    fun saveSupplier(existingSupplier: SupplierEntity?, name: String, phone: String, category: String, notes: String) {
        viewModelScope.launch {
            val entity = SupplierEntity(
                id = existingSupplier?.id ?: 0L,
                name = name,
                phone = phone,
                category = category,
                notes = notes,
                createdAt = existingSupplier?.createdAt ?: System.currentTimeMillis()
            )
            val result = repository.suppliers.saveSupplier(entity)
            _statusMessage.value = result.fold(
                onSuccess = { if (existingSupplier == null) "تمت إضافة المورد $name بنجاح" else "تم تحديث بيانات المورد" },
                onFailure = { it.message ?: "تعذر حفظ بيانات المورد" }
            )
        }
    }

    fun deleteSupplier(supplier: SupplierEntity) {
        viewModelScope.launch {
            repository.suppliers.deleteSupplier(supplier.id)
            _statusMessage.value = "تم حذف المورد: ${supplier.name}"
        }
    }

    fun saveSupplierDebt(existingDebt: SupplierDebtEntity?, supplier: SupplierEntity, description: String, totalAmount: Double, dueDateMillis: Long, notes: String) {
        viewModelScope.launch {
            val entity = SupplierDebtEntity(
                id = existingDebt?.id ?: 0L,
                supplierId = supplier.id,
                supplierName = supplier.name,
                description = description,
                totalAmount = totalAmount,
                paidAmount = existingDebt?.paidAmount ?: 0.0,
                dueDateMillis = dueDateMillis,
                isSettled = existingDebt?.isSettled ?: false,
                lastPaymentMethod = existingDebt?.lastPaymentMethod.orEmpty(),
                lastPaidAt = existingDebt?.lastPaidAt,
                notes = notes,
                createdAt = existingDebt?.createdAt ?: System.currentTimeMillis()
            )
            val result = repository.suppliers.saveSupplierDebt(entity)
            _statusMessage.value = result.fold(
                onSuccess = { if (existingDebt == null) "تم تسجيل فاتورة/دين للمورد ${supplier.name}" else "تم تحديث حساب المورد" },
                onFailure = { it.message ?: "تعذر حفظ فاتورة المورد" }
            )
        }
    }

    fun deleteSupplierDebt(debt: SupplierDebtEntity) {
        viewModelScope.launch {
            repository.suppliers.deleteSupplierDebt(debt.id)
            _statusMessage.value = "تم حذف فاتورة المورد"
        }
    }

    fun recordSupplierPayment(debt: SupplierDebtEntity, amountPaid: Double, method: DebtPaymentMethod, referenceNumber: String, notes: String) {
        viewModelScope.launch {
            val result = repository.suppliers.recordSupplierPayment(debt.id, amountPaid, method, referenceNumber, notes)
            result.onSuccess { p ->
                _statusMessage.value = if (p.isFullySettled) {
                    "${p.method.paidLabel} • تم سداد مستحق ${p.supplierName} بالكامل"
                } else {
                    "${p.method.paidLabel} للمورد (${FormatUtils.formatCurrency(p.amountPaid)}) • المتبقي ${FormatUtils.formatCurrency(p.remainingAfterPayment)}"
                }
            }.onFailure { _statusMessage.value = it.message ?: "تعذر تسجيل دفعة المورد" }
        }
    }

    fun deleteSupplierPayment(payment: SupplierPaymentEntity) {
        viewModelScope.launch {
            repository.suppliers.deleteSupplierPayment(payment.id)
            _statusMessage.value = "تم حذف الدفعة وإعادة احتساب رصيد المورد"
        }
    }

    fun addToCart(product: ProductEntity) {
        if (product.stockQuantity <= 0) {
            _statusMessage.value = "الصنف \"${product.name}\" نفد من المخزون"
            return
        }
        val currentMap = _cartQuantities.value.toMutableMap()
        val currentQty = currentMap[product.id] ?: 0
        if (currentQty >= product.stockQuantity) {
            _statusMessage.value = "وصلت للحد الأقصى المتوفر في المخزون (${product.stockQuantity})"
            return
        }
        currentMap[product.id] = currentQty + 1
        _cartQuantities.value = currentMap
    }

    fun decrementCartItem(productId: Long) {
        val currentMap = _cartQuantities.value.toMutableMap()
        val currentQty = currentMap[productId] ?: return
        if (currentQty <= 1) currentMap.remove(productId) else currentMap[productId] = currentQty - 1
        _cartQuantities.value = currentMap
    }

    fun removeFromCart(productId: Long) {
        val currentMap = _cartQuantities.value.toMutableMap()
        if (currentMap.remove(productId) != null) _cartQuantities.value = currentMap
    }

    fun updateCartDiscount(discount: Double) { _cartDiscount.value = discount.coerceAtLeast(0.0) }
    fun clearCart() { _cartQuantities.value = emptyMap(); _cartDiscount.value = 0.0 }

    fun submitCartInvoice(customerName: String, recordAsDebt: Boolean, dueDateMillis: Long?, notes: String) {
        val cartLines = uiState.value.cartLines
        if (cartLines.isEmpty()) {
            _statusMessage.value = "السلة فارغة، أضف صنفاً واحداً على الأقل"
            return
        }
        val requestItems = cartLines.map { InvoiceCartRequestItem(it.product.id, it.quantity) }
        val discount = uiState.value.cartDiscount
        viewModelScope.launch {
            val result = repository.recordInvoice(
                items = requestItems,
                discount = discount,
                customerName = customerName,
                recordAsDebt = recordAsDebt,
                debtDueDateMillis = dueDateMillis,
                notes = notes,
                cashierName = _activeCashier.value.arabicName
            )
            result.onSuccess { invoiceResult ->
                _cartQuantities.value = emptyMap()
                _cartDiscount.value = 0.0
                _lastInvoiceResult.value = invoiceResult
                _statusMessage.value = "تم تسجيل الفاتورة ${invoiceResult.invoiceNumber} ومزامنتها سحابياً"
            }.onFailure { _statusMessage.value = it.message ?: "تعذر تسجيل الفاتورة" }
        }
    }

    fun deleteInvoice(invoiceId: Long) {
        viewModelScope.launch {
            repository.deleteInvoice(invoiceId)
            _statusMessage.value = "تم حذف الفاتورة من السجل"
        }
    }

    fun dismissSaleBanner() { _lastSaleResult.value = null }
    fun dismissInvoiceBanner() { _lastInvoiceResult.value = null }
    fun dismissStatusMessage() { _statusMessage.value = null }

    override fun onCleared() {
        super.onCleared()
        networkMonitor.release()
    }
}
