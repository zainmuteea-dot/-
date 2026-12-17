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
import com.example.data.model.CategoryFilter
import com.example.data.model.CloudSyncStatus
import com.example.data.model.DebtPaymentMethod
import com.example.data.model.DevicePinLockGateway
import com.example.data.model.FinancialReportCalculator
import com.example.data.model.FinancialReportSnapshot
import com.example.data.model.InventoryViewMode
import com.example.data.model.ProductCategory
import com.example.data.model.ShopInvite
import com.example.data.model.ShopMember
import com.example.data.model.ShopSession
import com.example.data.model.UserRole
import com.example.data.repository.InvoiceCartRequestItem
import com.example.data.repository.InvoiceResult
import com.example.data.repository.ProductImageStorage
import com.example.data.repository.SaleResult
import com.example.data.repository.ShopMembershipRepository
import com.example.data.repository.StoreDataSource
import com.example.ui.util.FormatUtils
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Calendar

data class CartSelection(
    val quantity: Int,
    val isPack: Boolean = false
)

data class CartLineUi(
    val product: ProductEntity,
    val quantity: Int,
    val isPack: Boolean = false
) {
    val unitsPerStep: Int
        get() = if (isPack && product.packSize > 1) product.packSize else 1

    val totalBaseUnits: Int
        get() = quantity * unitsPerStep

    val unitSellingPrice: Double
        get() = if (isPack && product.packSize > 1) product.effectivePackPrice else product.retailPrice

    val unitCostPrice: Double
        get() = product.wholesalePrice * unitsPerStep

    val lineTotal: Double
        get() = unitSellingPrice * quantity

    val lineProfit: Double
        get() = (unitSellingPrice - unitCostPrice) * quantity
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
    val syncStatus: CloudSyncStatus = CloudSyncStatus.SYNCED,
    val syncErrorMessage: String? = null
)

class StoreViewModel(
    private val repository: StoreDataSource,
    val shopSession: ShopSession,
    private val imageStorage: ProductImageStorage?,
    private val isOnlineFlow: StateFlow<Boolean>,
    private val devicePinLock: DevicePinLockGateway?,
    private val membershipRepository: ShopMembershipRepository? = null,
    private val onReleaseResources: () -> Unit = {},
    private val legacyLocalProductsProvider: (suspend () -> List<ProductEntity>)? = null
) : ViewModel() {

    constructor(
        repository: StoreDataSource,
        shopSession: ShopSession,
        imageStorage: ProductImageStorage,
        networkMonitor: NetworkSyncMonitor,
        devicePinLock: DevicePinLockGateway,
        membershipRepository: ShopMembershipRepository,
        legacyLocalProductsProvider: (suspend () -> List<ProductEntity>)? = null
    ) : this(
        repository = repository,
        shopSession = shopSession,
        imageStorage = imageStorage,
        isOnlineFlow = networkMonitor.isOnline,
        devicePinLock = devicePinLock,
        membershipRepository = membershipRepository,
        onReleaseResources = { networkMonitor.release() },
        legacyLocalProductsProvider = legacyLocalProductsProvider
    )

    // Authoritative immutable role verified from Firestore shops/{shopId}/members/{uid}.
    // Can NEVER be escalated or switched via PIN.
    val activeRole: UserRole = shopSession.role

    private val _needsPinSetup = MutableStateFlow(
        devicePinLock?.let { !it.hasPin(shopSession.userId) } ?: false
    )
    val needsPinSetup: StateFlow<Boolean> = _needsPinSetup.asStateFlow()

    private val _isDeviceUnlocked = MutableStateFlow(
        devicePinLock?.isUnlocked(shopSession.userId) ?: true
    )
    val isDeviceUnlocked: StateFlow<Boolean> = _isDeviceUnlocked.asStateFlow()

    private val _selectedTab = MutableStateFlow(activeRole.allowedTabs.first())
    val selectedTab: StateFlow<AppTab> = _selectedTab.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    private val _selectedFilter = MutableStateFlow(CategoryFilter.ALL)
    private val _inventoryViewMode = MutableStateFlow(InventoryViewMode.CARDS)
    private val _showPaidDebts = MutableStateFlow(false)

    private val _cartSelections = MutableStateFlow<Map<Long, CartSelection>>(emptyMap())
    private val _cartDiscount = MutableStateFlow(0.0)

    private val _lastSaleResult = MutableStateFlow<SaleResult?>(null)
    val lastSaleResult: StateFlow<SaleResult?> = _lastSaleResult.asStateFlow()

    private val _lastInvoiceResult = MutableStateFlow<InvoiceResult?>(null)
    val lastInvoiceResult: StateFlow<InvoiceResult?> = _lastInvoiceResult.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _syncError = MutableStateFlow<String?>(null)

    private fun <T> Flow<T>.resilientState(path: String, initialValue: T): StateFlow<T> =
        this
            .onEach { _syncError.value = null }
            .retryWhen { cause, attempt ->
                if (cause is CancellationException) return@retryWhen false
                val firestoreEx = cause as? FirebaseFirestoreException
                val reported = firestoreEx ?: (cause as? Exception ?: Exception(cause.message))
                FirestoreErrorHandler.handleFirestoreError(reported, OperationType.LIST, "shops/${shopSession.shopId}/$path")
                _syncError.value = firestoreEx?.localizedMessage ?: reported.localizedMessage
                if (attempt < 5L) {
                    delay(1500L * (attempt + 1L))
                    true
                } else {
                    false
                }
            }
            .catch { /* Preserve last emitted value */ }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.Eagerly,
                initialValue = initialValue
            )

    val shopMembers: StateFlow<List<ShopMember>> =
        (membershipRepository?.observeMembers(shopSession.shopId, activeRole) ?: flowOf(emptyList()))
            .resilientState("members", emptyList())

    val shopInvites: StateFlow<List<ShopInvite>> =
        (membershipRepository?.observeInvites(shopSession.shopId, activeRole) ?: flowOf(emptyList()))
            .resilientState("invites", emptyList())

    private val sharedProductsFlow: StateFlow<List<ProductEntity>> =
        repository.products.resilientState("products", emptyList())

    private val sharedSalesFlow: StateFlow<List<SaleEntity>> =
        if (activeRole.canViewProfits) {
            repository.allSales.resilientState("sales", emptyList())
        } else {
            MutableStateFlow(emptyList())
        }

    private val sharedInvoicesFlow: StateFlow<List<InvoiceWithItems>> =
        repository.invoicesWithItems.resilientState("invoices", emptyList())

    private val sharedDebtsFlow: StateFlow<List<DebtEntity>> =
        repository.debts.resilientState("debts", emptyList())

    private val sharedDebtPaymentsFlow: StateFlow<List<DebtPaymentEntity>> =
        repository.debtPayments.resilientState("debt_payments", emptyList())

    private val sharedSuppliersFlow: StateFlow<List<SupplierEntity>> =
        if (activeRole.canManageSuppliers) {
            repository.suppliersList.resilientState("suppliers", emptyList())
        } else {
            MutableStateFlow(emptyList())
        }

    private val sharedSupplierDebtsFlow: StateFlow<List<SupplierDebtEntity>> =
        if (activeRole.canManageSuppliers) {
            repository.supplierDebtsList.resilientState("supplier_debts", emptyList())
        } else {
            MutableStateFlow(emptyList())
        }

    private val sharedSupplierPaymentsFlow: StateFlow<List<SupplierPaymentEntity>> =
        if (activeRole.canManageSuppliers) {
            repository.supplierPaymentsList.resilientState("supplier_payments", emptyList())
        } else {
            MutableStateFlow(emptyList())
        }

    private val syncStatusFlow: Flow<CloudSyncStatus> = combine(
        isOnlineFlow,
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
        val syncStatus: CloudSyncStatus,
        val syncError: String?
    )

    private data class InvoiceSummary(
        val invoices: List<InvoiceWithItems>,
        val cartSelections: Map<Long, CartSelection>,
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

    private val filterInputsFlow = combine(
        _searchQuery,
        _selectedFilter,
        _inventoryViewMode,
        _showPaidDebts,
        syncMetaFlow
    ) { query, filter, viewMode, showPaid, syncMeta ->
        FilterInputs(
            searchQuery = query,
            selectedFilter = filter,
            viewMode = viewMode,
            showPaidDebts = showPaid,
            syncStatus = syncMeta.first,
            syncError = syncMeta.second
        )
    }

    private val invoiceAndCartFlow = combine(
        sharedInvoicesFlow,
        _cartSelections,
        _cartDiscount
    ) { invoices, cartSel, discount ->
        InvoiceSummary(invoices, cartSel, discount)
    }

    private val debtSummaryFlow = combine(
        sharedDebtsFlow,
        sharedDebtPaymentsFlow
    ) { debtList, payList ->
        val grouped = payList.groupBy { it.debtId }
        val debtsWithPayments = debtList.map { debt ->
            DebtWithPayments(
                debt = debt,
                payments = grouped[debt.id].orEmpty().sortedByDescending { it.paidAt }
            )
        }
        DebtSummary(
            debtsWithPayments = debtsWithPayments,
            debtPayments = payList,
            totalCollected = payList.sumOf { it.amountPaid }
        )
    }

    private val supplierSummaryFlow = combine(
        sharedSuppliersFlow,
        sharedSupplierDebtsFlow,
        sharedSupplierPaymentsFlow
    ) { suppliersList, debtsList, paymentsList ->
        val debtsBySupplier = debtsList.groupBy { it.supplierId }
        val suppliersWithDebts = suppliersList.map { supplier ->
            SupplierWithDebts(
                supplier = supplier,
                debts = debtsBySupplier[supplier.id].orEmpty()
            )
        }
        val paymentsByDebt = paymentsList.groupBy { it.supplierDebtId }
        val supplierDebtsWithPayments = debtsList.map { debt ->
            SupplierDebtWithPayments(
                debt = debt,
                payments = paymentsByDebt[debt.id].orEmpty().sortedByDescending { it.paidAt }
            )
        }
        SupplierSummary(
            suppliersWithDebts = suppliersWithDebts,
            supplierDebtsWithPayments = supplierDebtsWithPayments,
            supplierPayments = paymentsList,
            totalPaidToSuppliers = paymentsList.sumOf { it.amountPaid }
        )
    }

    private val accountsSummaryFlow = combine(debtSummaryFlow, supplierSummaryFlow) { d, s ->
        AccountsSummary(d, s)
    }

    val uiState: StateFlow<StoreUiState> = combine(
        sharedProductsFlow,
        accountsSummaryFlow,
        sharedSalesFlow,
        invoiceAndCartFlow,
        filterInputsFlow
    ) { products, accountsSummary, allSales, invoiceSummary, filters ->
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
        val cartLines = invoiceSummary.cartSelections.mapNotNull { (productId, sel) ->
            val product = productsById[productId] ?: return@mapNotNull null
            if (product.stockQuantity <= 0 || sel.quantity <= 0) return@mapNotNull null
            val effectivePack = sel.isPack && product.packSize > 1 && product.stockQuantity >= product.packSize
            val step = if (effectivePack) product.packSize else 1
            val maxQty = (product.stockQuantity / step).coerceAtLeast(1)
            CartLineUi(
                product = product,
                quantity = sel.quantity.coerceAtMost(maxQty),
                isPack = effectivePack
            )
        }
        val cartSubtotal = cartLines.sumOf { it.lineTotal }
        val effectiveDiscount = invoiceSummary.cartDiscount.coerceIn(0.0, cartSubtotal)
        val cartTotalAmount = (cartSubtotal - effectiveDiscount).coerceAtLeast(0.0)
        val cartExpectedProfit = if (activeRole.canViewProfits) {
            cartLines.sumOf { it.lineProfit } - effectiveDiscount
        } else {
            0.0
        }

        val financialReport = if (activeRole.canViewProfits) {
            FinancialReportCalculator.calculate(
                sales = allSales,
                products = products,
                invoices = invoiceSummary.invoices,
                debtPayments = debtSummary.debtPayments
            )
        } else {
            FinancialReportSnapshot()
        }

        StoreUiState(
            allProducts = products,
            filteredProducts = filtered,
            lowStockProducts = lowStock,
            totalProductsCount = products.size,
            totalUnitsInStock = products.sumOf { it.stockQuantity },
            totalExpectedProfit = if (activeRole.canViewProfits) products.sumOf { it.totalExpectedProfit } else 0.0,
            totalStockValue = if (activeRole.canViewProfits) products.sumOf { it.totalStockWholesaleValue } else 0.0,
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
            recentSales = if (activeRole.canViewProfits) allSales.take(30) else emptyList(),
            allSales = if (activeRole.canViewProfits) allSales else emptyList(),
            totalSalesCount = if (activeRole.canViewProfits) allSales.size else 0,
            totalRealizedProfit = if (activeRole.canViewProfits) allSales.sumOf { it.totalProfit } else 0.0,
            financialReport = financialReport,
            cartLines = cartLines,
            cartTotalUnits = cartLines.sumOf { it.quantity },
            cartSubtotal = cartSubtotal,
            cartDiscount = effectiveDiscount,
            cartTotalAmount = cartTotalAmount,
            cartExpectedProfit = cartExpectedProfit,
            invoices = invoiceSummary.invoices,
            invoicesCount = invoiceSummary.invoices.size,
            totalInvoicesRevenue = invoiceSummary.invoices.sumOf { it.invoice.totalAmount },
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
            syncStatus = filters.syncStatus,
            syncErrorMessage = filters.syncError
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = StoreUiState(
            syncStatus = if (isOnlineFlow.value) CloudSyncStatus.SYNCED else CloudSyncStatus.OFFLINE
        )
    )

    private fun currentSellerLabel(): String {
        val name = shopSession.displayName.trim()
        return when (activeRole) {
            UserRole.MANAGER -> if (name.isNotBlank()) "المدير ($name)" else "المدير"
            UserRole.CASHIER -> if (name.isNotBlank()) "الكاشير ($name)" else "الكاشير"
        }
    }

    init {
        viewModelScope.launch {
            if (activeRole == UserRole.MANAGER) {
                val legacyProducts = runCatching {
                    legacyLocalProductsProvider?.invoke().orEmpty()
                }.getOrDefault(emptyList())
                if (legacyProducts.isNotEmpty()) {
                    repository.migrateLegacyProductsIfNeeded(legacyProducts)
                }
            }
            repository.refreshProductsFromServer()
        }
    }

    fun refreshSharedInventory() {
        viewModelScope.launch {
            repository.refreshProductsFromServer()
        }
    }

    private fun resetInventoryFilters() {
        _searchQuery.value = ""
        _selectedFilter.value = CategoryFilter.ALL
    }

    // -------------------------------------------------------------------------
    // Local Device PIN Lock ONLY (Bound strictly to current account; NEVER changes role)
    // -------------------------------------------------------------------------
    fun setupPersonalPin(newPin: String): String? {
        val lock = devicePinLock ?: return null
        val err = lock.setupPin(shopSession.userId, newPin)
        if (err != null) return err
        _needsPinSetup.value = false
        _isDeviceUnlocked.value = true
        resetInventoryFilters()
        _statusMessage.value = "تم تعيين رمز قفل الجهاز بنجاح (${activeRole.arabicTitle})"
        refreshSharedInventory()
        return null
    }

    fun unlockWithPersonalPin(enteredPin: String): Boolean {
        val lock = devicePinLock ?: return true
        val ok = lock.verifyPin(shopSession.userId, enteredPin)
        if (ok) {
            _isDeviceUnlocked.value = true
            resetInventoryFilters()
            refreshSharedInventory()
        }
        return ok
    }

    fun lockDevice() {
        devicePinLock?.clearUnlock(shopSession.userId)
        _isDeviceUnlocked.value = false
        clearCart()
    }

    fun changePersonalPin(currentPin: String, newPin: String): String? {
        val lock = devicePinLock ?: return "قفل الجهاز غير مفعل"
        val err = lock.changePin(shopSession.userId, currentPin, newPin)
        if (err == null) {
            _statusMessage.value = "تم تحديث رمز قفل جهازك بنجاح"
        }
        return err
    }

    // -------------------------------------------------------------------------
    // Manager-Only Team Management (Invite / Revoke / Remove Cashier)
    // -------------------------------------------------------------------------
    fun inviteCashier(employeeEmail: String, employeeName: String, onDone: (Result<Unit>) -> Unit = {}) {
        if (!activeRole.canManageTeam) {
            val err = SecurityException("إدارة الموظفين متاحة للمدير فقط")
            _statusMessage.value = err.message
            onDone(Result.failure(err))
            return
        }
        val repo = membershipRepository ?: return
        viewModelScope.launch {
            val result = repo.inviteCashier(
                shopId = shopSession.shopId,
                shopName = shopSession.shopName,
                managerUid = shopSession.userId,
                managerEmail = shopSession.email,
                employeeEmail = employeeEmail,
                employeeName = employeeName
            )
            _statusMessage.value = result.fold(
                onSuccess = { "تمت إضافة دعوة الكاشير ($employeeEmail) بنجاح — يمكنه الآن الدخول بإيميله" },
                onFailure = { it.message ?: "تعذر إضافة الموظف" }
            )
            onDone(result)
        }
    }

    fun revokeInvite(employeeEmail: String) {
        if (!activeRole.canManageTeam) {
            _statusMessage.value = "إدارة الموظفين متاحة للمدير فقط"
            return
        }
        val repo = membershipRepository ?: return
        viewModelScope.launch {
            val result = repo.revokeInvite(shopSession.shopId, employeeEmail)
            _statusMessage.value = result.fold(
                onSuccess = { "تم إلغاء دعوة $employeeEmail" },
                onFailure = { it.message ?: "تعذر إلغاء الدعوة" }
            )
        }
    }

    fun removeMember(member: ShopMember) {
        if (!activeRole.canManageTeam) {
            _statusMessage.value = "إزالة الموظفين متاحة للمدير فقط"
            return
        }
        val repo = membershipRepository ?: return
        viewModelScope.launch {
            val result = repo.removeMember(shopSession.shopId, member)
            _statusMessage.value = result.fold(
                onSuccess = { "تم إيقاف وإزالة الموظف (${member.email}) فوراً" },
                onFailure = { it.message ?: "تعذر إزالة الموظف" }
            )
        }
    }

    fun selectTab(tab: AppTab) {
        if (tab in activeRole.allowedTabs) {
            _selectedTab.value = tab
            if (tab == AppTab.INVENTORY) {
                resetInventoryFilters()
                refreshSharedInventory()
            } else if (tab == AppTab.SALES) {
                refreshSharedInventory()
            }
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
        removeExistingPhoto: Boolean,
        packSize: Int = existingProduct?.packSize ?: 1,
        packPrice: Double = existingProduct?.packPrice ?: 0.0
    ) {
        if (!activeRole.canManageInventory) {
            _statusMessage.value = "إضافة وتعديل الأصناف والأسعار متاحة للمدير فقط"
            return
        }
        viewModelScope.launch {
            val previousPath = existingProduct?.imagePath
            val finalImagePath = when {
                pickedPhotoUri != null -> imageStorage?.copyImageToInternalStorage(pickedPhotoUri)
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
                imagePath = finalImagePath,
                packSize = packSize.coerceIn(1, 10000),
                packPrice = packPrice.coerceAtLeast(0.0)
            )
            val result = repository.saveProduct(entity, previousImagePath = previousPath)
            _statusMessage.value = result.fold(
                onSuccess = {
                    if (existingProduct == null) {
                        resetInventoryFilters()
                        "تمت إضافة الصنف ومزامنته سحابياً"
                    } else {
                        "تم تحديث الصنف ومزامنته"
                    }
                },
                onFailure = { it.message ?: "تعذر حفظ الصنف" }
            )
        }
    }

    fun deleteProduct(product: ProductEntity) {
        if (!activeRole.canDeleteRecords) {
            _statusMessage.value = "الحذف متاح للمدير فقط"
            return
        }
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
                cashierName = currentSellerLabel()
            )
            result.onSuccess { _lastSaleResult.value = it }
                .onFailure { _statusMessage.value = it.message ?: "حدث خطأ أثناء إتمام البيع" }
        }
    }

    fun saveDebt(existingDebt: DebtEntity?, customerName: String, amount: Double, dueDateMillis: Long, notes: String) {
        if (existingDebt != null && !activeRole.canManageInventory) {
            _statusMessage.value = "تعديل أصل الدين متاح للمدير فقط"
            return
        }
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
        if (!activeRole.canDeleteRecords) {
            _statusMessage.value = "الحذف متاح للمدير فقط"
            return
        }
        viewModelScope.launch {
            val result = repository.deleteDebtPayment(payment.id)
            _statusMessage.value = result.fold(
                onSuccess = { "تم حذف عملية السداد وتحديث رصيد الدين" },
                onFailure = { it.message ?: "تعذر حذف الدفعة" }
            )
        }
    }

    fun toggleDebtPaid(debt: DebtEntity) {
        val nextPaid = !debt.isPaid
        if (!nextPaid && !activeRole.canDeleteRecords) {
            _statusMessage.value = "إعادة فتح الدين متاح للمدير فقط"
            return
        }
        viewModelScope.launch {
            val result = repository.setDebtPaid(debt.id, nextPaid)
            _statusMessage.value = result.fold(
                onSuccess = {
                    if (nextPaid) "تم تسديد دين ${debt.customerName}"
                    else "تمت إعادة فتح دين ${debt.customerName}"
                },
                onFailure = { it.message ?: "تعذر تحديث حالة الدين" }
            )
        }
    }

    fun deleteDebt(debt: DebtEntity) {
        if (!activeRole.canDeleteRecords) {
            _statusMessage.value = "الحذف متاح للمدير فقط"
            return
        }
        viewModelScope.launch {
            val result = repository.deleteDebt(debt.id)
            _statusMessage.value = result.fold(
                onSuccess = { "تم حذف سجل الدين" },
                onFailure = { it.message ?: "تعذر حذف سجل الدين" }
            )
        }
    }

    fun saveSupplier(existingSupplier: SupplierEntity?, name: String, phone: String, category: String, notes: String) {
        if (!activeRole.canManageSuppliers) {
            _statusMessage.value = "إدارة الموردين متاحة للمدير فقط"
            return
        }
        viewModelScope.launch {
            val entity = SupplierEntity(
                id = existingSupplier?.id ?: 0L,
                name = name,
                phone = phone,
                category = category,
                notes = notes,
                createdAt = existingSupplier?.createdAt ?: System.currentTimeMillis()
            )
            val result = repository.saveSupplier(entity)
            _statusMessage.value = result.fold(
                onSuccess = { if (existingSupplier == null) "تمت إضافة المورد $name بنجاح" else "تم تحديث بيانات المورد" },
                onFailure = { it.message ?: "تعذر حفظ بيانات المورد" }
            )
        }
    }

    fun deleteSupplier(supplier: SupplierEntity) {
        if (!activeRole.canManageSuppliers) {
            _statusMessage.value = "الحذف متاح للمدير فقط"
            return
        }
        viewModelScope.launch {
            repository.deleteSupplier(supplier.id)
            _statusMessage.value = "تم حذف المورد: ${supplier.name}"
        }
    }

    fun saveSupplierDebt(existingDebt: SupplierDebtEntity?, supplier: SupplierEntity, description: String, totalAmount: Double, dueDateMillis: Long, notes: String) {
        if (!activeRole.canManageSuppliers) {
            _statusMessage.value = "إدارة الموردين متاحة للمدير فقط"
            return
        }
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
            val result = repository.saveSupplierDebt(entity)
            _statusMessage.value = result.fold(
                onSuccess = { if (existingDebt == null) "تم تسجيل فاتورة/دين للمورد ${supplier.name}" else "تم تحديث حساب المورد" },
                onFailure = { it.message ?: "تعذر حفظ فاتورة المورد" }
            )
        }
    }

    fun deleteSupplierDebt(debt: SupplierDebtEntity) {
        if (!activeRole.canManageSuppliers) {
            _statusMessage.value = "الحذف متاح للمدير فقط"
            return
        }
        viewModelScope.launch {
            repository.deleteSupplierDebt(debt.id)
            _statusMessage.value = "تم حذف فاتورة المورد"
        }
    }

    fun recordSupplierPayment(debt: SupplierDebtEntity, amountPaid: Double, method: DebtPaymentMethod, referenceNumber: String, notes: String) {
        if (!activeRole.canManageSuppliers) {
            _statusMessage.value = "إدارة الموردين متاحة للمدير فقط"
            return
        }
        viewModelScope.launch {
            val result = repository.recordSupplierPayment(debt.id, amountPaid, method, referenceNumber, notes)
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
        if (!activeRole.canManageSuppliers) {
            _statusMessage.value = "الحذف متاح للمدير فقط"
            return
        }
        viewModelScope.launch {
            repository.deleteSupplierPayment(payment.id)
            _statusMessage.value = "تم حذف الدفعة وإعادة احتساب رصيد المورد"
        }
    }

    fun addToCart(product: ProductEntity): Boolean {
        if (product.stockQuantity <= 0) {
            _statusMessage.value = "الصنف \"${product.name}\" نفد من المخزون"
            return false
        }
        val currentMap = _cartSelections.value.toMutableMap()
        val current = currentMap[product.id]
        val isPack = current?.isPack == true && product.packSize > 1
        val step = if (isPack) product.packSize else 1
        val nextQty = (current?.quantity ?: 0) + 1
        val requiredUnits = nextQty * step
        if (requiredUnits > product.stockQuantity) {
            _statusMessage.value = "الكمية المتوفرة ${product.stockQuantity} فقط"
            return false
        }
        currentMap[product.id] = CartSelection(quantity = nextQty, isPack = isPack)
        _cartSelections.value = currentMap
        return true
    }

    fun toggleCartItemPackMode(productId: Long, toPack: Boolean) {
        val product = uiState.value.allProducts.firstOrNull { it.id == productId } ?: return
        val currentMap = _cartSelections.value.toMutableMap()
        val current = currentMap[productId] ?: return
        if (toPack) {
            if (product.packSize <= 1) {
                _statusMessage.value = "يرجى تحديد عدد حبات الباكت للصنف من المخزون أولاً"
                return
            }
            if (product.stockQuantity < product.packSize) {
                _statusMessage.value = "الكمية المتوفرة ${product.stockQuantity} فقط (الباكت يحتاج ${product.packSize} حبة)"
                return
            }
            val maxPacks = product.stockQuantity / product.packSize
            val adjustedQty = current.quantity.coerceAtMost(maxPacks).coerceAtLeast(1)
            if (current.quantity > maxPacks) {
                _statusMessage.value = "الكمية المتوفرة ${product.stockQuantity} فقط — تم ضبط العدد إلى $adjustedQty باكت"
            }
            currentMap[productId] = CartSelection(quantity = adjustedQty, isPack = true)
        } else {
            val clampedQty = current.quantity.coerceIn(1, product.stockQuantity.coerceAtLeast(1))
            currentMap[productId] = CartSelection(quantity = clampedQty, isPack = false)
        }
        _cartSelections.value = currentMap
    }

    fun addByBarcode(rawBarcode: String): Boolean {
        val code = rawBarcode.trim()
        if (code.isBlank()) return false
        val matched = uiState.value.allProducts.firstOrNull {
            it.barcode.trim().equals(code, ignoreCase = true)
        }
        if (matched == null) {
            _statusMessage.value = "لم يتم العثور على منتج بالباركود: $code"
            return false
        }
        val added = addToCart(matched)
        if (added) {
            _statusMessage.value = "تمت إضافة \"${matched.name}\" إلى الفاتورة"
        }
        return added
    }

    fun decrementCartItem(productId: Long) {
        val currentMap = _cartSelections.value.toMutableMap()
        val current = currentMap[productId] ?: return
        if (current.quantity <= 1) {
            currentMap.remove(productId)
        } else {
            currentMap[productId] = current.copy(quantity = current.quantity - 1)
        }
        _cartSelections.value = currentMap
    }

    fun removeFromCart(productId: Long) {
        val currentMap = _cartSelections.value.toMutableMap()
        if (currentMap.remove(productId) != null) _cartSelections.value = currentMap
    }

    fun updateCartDiscount(discount: Double) { _cartDiscount.value = discount.coerceAtLeast(0.0) }
    fun clearCart() { _cartSelections.value = emptyMap(); _cartDiscount.value = 0.0 }

    fun submitCartInvoice(customerName: String, recordAsDebt: Boolean, dueDateMillis: Long?, notes: String) {
        val cartLines = uiState.value.cartLines
        if (cartLines.isEmpty()) {
            _statusMessage.value = "السلة فارغة، أضف صنفاً واحداً على الأقل"
            return
        }
        val requestItems = cartLines.map {
            InvoiceCartRequestItem(
                productId = it.product.id,
                quantity = it.quantity,
                isPack = it.isPack
            )
        }
        val discount = uiState.value.cartDiscount
        val sellerLabel = currentSellerLabel()
        viewModelScope.launch {
            val result = repository.recordInvoice(
                items = requestItems,
                discount = discount,
                customerName = customerName,
                recordAsDebt = recordAsDebt,
                debtDueDateMillis = dueDateMillis,
                notes = notes,
                cashierName = sellerLabel
            )
            result.onSuccess { invoiceResult ->
                _cartSelections.value = emptyMap()
                _cartDiscount.value = 0.0
                _lastInvoiceResult.value = invoiceResult
                _statusMessage.value = "تم تسجيل الفاتورة ${invoiceResult.invoiceNumber} ومزامنتها سحابياً"
            }.onFailure { _statusMessage.value = it.message ?: "تعذر تسجيل الفاتورة" }
        }
    }

    fun deleteInvoice(invoiceId: Long) {
        if (!activeRole.canDeleteRecords) {
            _statusMessage.value = "الحذف متاح للمدير فقط"
            return
        }
        viewModelScope.launch {
            val result = repository.deleteInvoice(invoiceId)
            _statusMessage.value = result.fold(
                onSuccess = { "تم حذف الفاتورة من السجل" },
                onFailure = { it.message ?: "تعذر حذف الفاتورة" }
            )
        }
    }

    fun dismissSaleBanner() { _lastSaleResult.value = null }
    fun dismissInvoiceBanner() { _lastInvoiceResult.value = null }
    fun showStatusMessage(message: String) { _statusMessage.value = message }
    fun dismissStatusMessage() { _statusMessage.value = null }

    override fun onCleared() {
        super.onCleared()
        onReleaseResources()
    }
}
