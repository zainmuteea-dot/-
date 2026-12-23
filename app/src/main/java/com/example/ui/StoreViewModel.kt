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
import com.example.data.local.InvoiceEntity
import com.example.data.local.InvoiceItemEntity
import com.example.data.local.InvoiceWithItems
import com.example.data.local.ProductEntity
import com.example.data.local.SaleEntity
import com.example.data.local.SupplierDebtEntity
import com.example.data.local.SupplierDebtWithPayments
import com.example.data.local.SupplierEntity
import com.example.data.local.SupplierPaymentEntity
import com.example.data.local.SupplierWithDebts
import com.example.data.model.AppTab
import com.example.data.model.CashHandover
import com.example.data.model.CashHandoverStatus
import com.example.data.model.CashierIdentity
import com.example.data.model.CashierStatementCalculator
import com.example.data.model.CashierStatementSnapshot
import com.example.data.model.CategoryFilter
import com.example.data.model.ClosedCashierStatement
import com.example.data.model.CloudSyncStatus
import com.example.data.model.DebtPaymentMethod
import com.example.data.model.DevicePinLockGateway
import com.example.data.model.FinancialReportCalculator
import com.example.data.model.FinancialReportSnapshot
import com.example.data.model.InventoryReconciliationRecord
import com.example.data.model.InventoryViewMode
import com.example.data.model.ProductCategory
import com.example.data.model.ReconciliationLineItem
import com.example.data.model.ReconciliationPeriodType
import com.example.data.model.PurchaseInvoiceEntryMode
import com.example.data.model.PurchaseInvoiceImportResult
import com.example.data.model.PurchaseInvoiceLineDraft
import com.example.data.model.PurchaseInvoiceRecord
import com.example.data.model.ReturnRefundMethod
import com.example.data.model.SaleReturnRecord
import com.example.data.model.ShopCategory
import com.example.data.model.ShopCategoryMatcher
import com.example.data.model.ShopInvite
import com.example.data.model.ShopMember
import com.example.data.model.ShopSession
import com.example.data.model.StockAdjustment
import com.example.data.model.UserRole
import com.example.data.repository.InviteCashierResult
import com.example.data.repository.InvoiceCartRequestItem
import com.example.data.repository.InvoiceResult
import com.example.data.repository.ProductImageStorage
import com.example.data.repository.ResetProgress
import com.example.data.repository.StoreDataCounts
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
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Calendar

data class CartSelection(
    val quantity: Int,
    val isPack: Boolean = false,
    val priceType: String = SaleEntity.PRICE_TYPE_RETAIL
)

data class CartLineUi(
    val product: ProductEntity,
    val quantity: Int,
    val isPack: Boolean = false,
    val priceType: String = SaleEntity.PRICE_TYPE_RETAIL
) {
    val unitsPerStep: Int
        get() = if (isPack && product.packSize > 1) product.packSize else 1

    val totalBaseUnits: Int
        get() = quantity * unitsPerStep

    val isWholesalePrice: Boolean
        get() = !isPack &&
            priceType.equals(SaleEntity.PRICE_TYPE_WHOLESALE, ignoreCase = true) &&
            product.hasWholesaleSalePrice

    val unitSellingPrice: Double
        get() = when {
            isPack && product.packSize > 1 -> product.effectivePackPrice
            isWholesalePrice -> product.wholesaleSalePrice
            else -> product.retailPrice
        }

    val unitCostPrice: Double
        get() = product.wholesalePrice * unitsPerStep

    val lineTotal: Double
        get() = unitSellingPrice * quantity

    val lineProfit: Double
        get() = (unitSellingPrice - unitCostPrice) * quantity
}

enum class UndoEventType {
    DELETE_PRODUCT,
    CANCEL_ORDER
}

data class UndoSnackbarEvent(
    val message: String,
    val actionLabel: String = "تراجع",
    val type: UndoEventType = UndoEventType.DELETE_PRODUCT,
    val id: Long = System.nanoTime()
)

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
    val shopSales: List<SaleEntity> = emptyList(),
    val allSalesIncludingReturns: List<SaleEntity> = emptyList(),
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
    val selectedCategoryFilterName: String? = null,
    val inventoryViewMode: InventoryViewMode = InventoryViewMode.CARDS,
    val showPaidDebts: Boolean = false,
    val suppliersWithDebts: List<SupplierWithDebts> = emptyList(),
    val supplierDebtsWithPayments: List<SupplierDebtWithPayments> = emptyList(),
    val supplierPayments: List<SupplierPaymentEntity> = emptyList(),
    val totalSupplierDebtsRemaining: Double = 0.0,
    val totalPaidToSuppliers: Double = 0.0,
    val unsettledSupplierDebtsCount: Int = 0,
    val cashHandovers: List<CashHandover> = emptyList(),
    val pendingCashHandoversCount: Int = 0,
    val closedCashierStatements: List<ClosedCashierStatement> = emptyList(),
    val availableCashiers: List<CashierIdentity> = emptyList(),
    val cashierAddedProducts: List<ProductEntity> = emptyList(),
    val cashierTotalSalesAmount: Double = 0.0,
    val cashierCashSalesAmount: Double = 0.0,
    val cashierDebtSalesAmount: Double = 0.0,
    val cashierCollectedDebtCashTotal: Double = 0.0,
    val cashierConfirmedHandoversTotal: Double = 0.0,
    val cashierPendingHandoversTotal: Double = 0.0,
    val cashierRemainingCash: Double = 0.0,
    val shopCategories: List<String> = emptyList(),
    val shopCategoryEntities: List<ShopCategory> = emptyList(),
    val stockAdjustments: List<StockAdjustment> = emptyList(),
    val purchaseInvoices: List<PurchaseInvoiceRecord> = emptyList(),
    val inventoryReconciliations: List<InventoryReconciliationRecord> = emptyList(),
    val saleReturns: List<SaleReturnRecord> = emptyList(),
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
    private val legacyLocalProductsProvider: (suspend () -> List<ProductEntity>)? = null,
    private val localProductDeleter: (suspend (ProductEntity) -> Unit)? = null,
    private val localClearAllCallback: (suspend () -> Unit)? = null
) : ViewModel() {

    constructor(
        repository: StoreDataSource,
        shopSession: ShopSession,
        imageStorage: ProductImageStorage,
        networkMonitor: NetworkSyncMonitor,
        devicePinLock: DevicePinLockGateway,
        membershipRepository: ShopMembershipRepository,
        legacyLocalProductsProvider: (suspend () -> List<ProductEntity>)? = null,
        localProductDeleter: (suspend (ProductEntity) -> Unit)? = null,
        localClearAllCallback: (suspend () -> Unit)? = null
    ) : this(
        repository = repository,
        shopSession = shopSession,
        imageStorage = imageStorage,
        isOnlineFlow = networkMonitor.isOnline,
        devicePinLock = devicePinLock,
        membershipRepository = membershipRepository,
        onReleaseResources = { networkMonitor.release() },
        legacyLocalProductsProvider = legacyLocalProductsProvider,
        localProductDeleter = localProductDeleter,
        localClearAllCallback = localClearAllCallback
    )

    // Authoritative immutable role verified from Firestore shops/{shopId}/members/{uid}.
    // Can NEVER be escalated or switched via PIN.
    val activeRole: UserRole = shopSession.role
    val isOwner: Boolean = shopSession.role == UserRole.MANAGER && shopSession.userId == shopSession.shopId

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
    private val _selectedCategoryFilterName = MutableStateFlow<String?>(null)
    private val _inventoryViewMode = MutableStateFlow(InventoryViewMode.CARDS)
    private val _showPaidDebts = MutableStateFlow(false)

    private val _cartSelections = MutableStateFlow<Map<Long, CartSelection>>(emptyMap())
    private val _cartDiscount = MutableStateFlow(0.0)

    private val _lastSaleResult = MutableStateFlow<SaleResult?>(null)
    val lastSaleResult: StateFlow<SaleResult?> = _lastSaleResult.asStateFlow()

    private val _lastInvoiceResult = MutableStateFlow<InvoiceResult?>(null)
    val lastInvoiceResult: StateFlow<InvoiceResult?> = _lastInvoiceResult.asStateFlow()

    private val _activeReceipt = MutableStateFlow<InvoiceWithItems?>(null)
    val activeReceipt: StateFlow<InvoiceWithItems?> = _activeReceipt.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _undoEvent = MutableStateFlow<UndoSnackbarEvent?>(null)
    val undoEvent: StateFlow<UndoSnackbarEvent?> = _undoEvent.asStateFlow()
    private var lastDeletedProduct: ProductEntity? = null
    private var lastCancelledCartSelections: Map<Long, CartSelection>? = null
    private var lastCancelledCartDiscount: Double = 0.0

    private val _isResettingData = MutableStateFlow(false)
    val isResettingData: StateFlow<Boolean> = _isResettingData.asStateFlow()

    private val _resetProgress = MutableStateFlow<ResetProgress?>(null)
    val resetProgress: StateFlow<ResetProgress?> = _resetProgress.asStateFlow()

    private val _syncError = MutableStateFlow<String?>(null)

    private fun <T> Flow<T>.resilientState(path: String, initialValue: T): StateFlow<T> =
        this
            .onEach { _syncError.value = null }
            .retryWhen { cause, attempt ->
                if (cause is CancellationException) return@retryWhen false
                val firestoreEx = cause as? FirebaseFirestoreException
                val reported = firestoreEx ?: (cause as? Exception ?: Exception(cause.message))
                FirestoreErrorHandler.handleFirestoreError(reported, OperationType.LIST, "shops/${shopSession.shopId}/$path")
                val isQuota = FirestoreErrorHandler.isQuotaExceededError(cause)
                _syncError.value = if (isQuota) {
                    FirestoreErrorHandler.QUOTA_EXCEEDED_MESSAGE_AR
                } else {
                    firestoreEx?.localizedMessage ?: reported.localizedMessage
                }
                if (isQuota) {
                    false
                } else if (attempt < 5L) {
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

    private val sharedCategoriesFlow: StateFlow<List<ShopCategory>> =
        repository.shopCategories.resilientState("categories", emptyList())

    private val sharedStockAdjustmentsFlow: StateFlow<List<StockAdjustment>> =
        if (activeRole.canManageInventory) {
            repository.stockAdjustments.resilientState("stock_adjustments", emptyList())
        } else {
            MutableStateFlow(emptyList())
        }

    private val sharedAllSalesWithReturnsFlow: StateFlow<List<SaleEntity>> =
        repository.allSalesIncludingReturns.resilientState("sales", emptyList())

    private val sharedSalesFlow: StateFlow<List<SaleEntity>> =
        sharedAllSalesWithReturnsFlow
            .map { list -> list.filter { !it.isReturnedOrCancelled } }
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val sharedClosedStatementsFlow: StateFlow<List<ClosedCashierStatement>> =
        repository.closedCashierStatements.resilientState("closed_cashier_statements", emptyList())

    private val sharedPurchaseInvoicesFlow: StateFlow<List<PurchaseInvoiceRecord>> =
        if (activeRole.canManageInventory) {
            repository.purchaseInvoices.resilientState("purchase_invoices", emptyList())
        } else {
            MutableStateFlow(emptyList())
        }

    private val sharedReconciliationsFlow: StateFlow<List<InventoryReconciliationRecord>> =
        if (activeRole.canManageInventory) {
            repository.inventoryReconciliations.resilientState("inventory_reconciliations", emptyList())
        } else {
            MutableStateFlow(emptyList())
        }

    private val sharedSaleReturnsFlow: StateFlow<List<SaleReturnRecord>> =
        repository.saleReturns.resilientState("sale_returns", emptyList())

    private val sharedInvoicesFlow: StateFlow<List<InvoiceWithItems>> =
        repository.invoicesWithItems.resilientState("invoices", emptyList())

    private val sharedCashHandoversFlow: StateFlow<List<CashHandover>> =
        repository.cashHandovers.resilientState("cash_handovers", emptyList())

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
        _syncError,
        FirestoreErrorHandler.isQuotaExceeded
    ) { isOnline, hasPending, syncError, quotaExceeded ->
        when {
            !isOnline || quotaExceeded -> CloudSyncStatus.OFFLINE
            syncError != null -> CloudSyncStatus.ERROR
            hasPending -> CloudSyncStatus.SYNCING
            else -> CloudSyncStatus.SYNCED
        }
    }

    private data class FilterInputs(
        val searchQuery: String,
        val selectedFilter: CategoryFilter,
        val selectedCategoryFilterName: String?,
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

    private data class SalesBundle(
        val activeSales: List<SaleEntity>,
        val allSalesWithReturns: List<SaleEntity>,
        val closedStatements: List<ClosedCashierStatement>,
        val members: List<ShopMember>,
        val purchaseInvoices: List<PurchaseInvoiceRecord>,
        val inventoryReconciliations: List<InventoryReconciliationRecord>,
        val saleReturns: List<SaleReturnRecord>
    )

    private data class AccountsSummary(
        val debtSummary: DebtSummary,
        val supplierSummary: SupplierSummary,
        val cashHandovers: List<CashHandover>,
        val shopCategories: List<ShopCategory>,
        val stockAdjustments: List<StockAdjustment>
    )

    private val syncMetaFlow = combine(syncStatusFlow, _syncError) { status, err -> status to err }
    private val categorySelectionFlow = combine(_selectedFilter, _selectedCategoryFilterName) { filter, catName ->
        filter to catName
    }

    private val filterInputsFlow = combine(
        _searchQuery,
        categorySelectionFlow,
        _inventoryViewMode,
        _showPaidDebts,
        syncMetaFlow
    ) { query, categorySelection, viewMode, showPaid, syncMeta ->
        FilterInputs(
            searchQuery = query,
            selectedFilter = categorySelection.first,
            selectedCategoryFilterName = categorySelection.second,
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

    private val accountsSummaryFlow = combine(
        debtSummaryFlow,
        supplierSummaryFlow,
        sharedCashHandoversFlow,
        sharedCategoriesFlow,
        sharedStockAdjustmentsFlow
    ) { d, s, handovers, categories, stockAdjustments ->
        AccountsSummary(d, s, handovers, categories, stockAdjustments)
    }

    private val managerDocsPairFlow = combine(
        sharedPurchaseInvoicesFlow,
        sharedReconciliationsFlow,
        sharedSaleReturnsFlow
    ) { purchaseInvoices, reconciliations, saleReturns ->
        Triple(purchaseInvoices, reconciliations, saleReturns)
    }

    private val salesBundleFlow = combine(
        sharedSalesFlow,
        sharedAllSalesWithReturnsFlow,
        sharedClosedStatementsFlow,
        shopMembers,
        managerDocsPairFlow
    ) { activeSales, allWithReturns, closedStatements, members, docsTriple ->
        SalesBundle(
            activeSales = activeSales,
            allSalesWithReturns = allWithReturns,
            closedStatements = closedStatements,
            members = members,
            purchaseInvoices = docsTriple.first,
            inventoryReconciliations = docsTriple.second,
            saleReturns = docsTriple.third
        )
    }

    val uiState: StateFlow<StoreUiState> = combine(
        sharedProductsFlow,
        accountsSummaryFlow,
        salesBundleFlow,
        invoiceAndCartFlow,
        filterInputsFlow
    ) { products, accountsSummary, salesBundle, invoiceSummary, filters ->
        val allSales = salesBundle.activeSales
        val allSalesWithReturns = salesBundle.allSalesWithReturns
        val closedStatements = salesBundle.closedStatements
        val debtSummary = accountsSummary.debtSummary
        val supplierSummary = accountsSummary.supplierSummary
        val allHandovers = accountsSummary.cashHandovers
        val mergedCategories = linkedMapOf<String, String>()
        accountsSummary.shopCategories.forEach { cat ->
            val label = cat.name.trim()
            if (label.isNotBlank() && !label.equals("الكل", ignoreCase = true)) {
                mergedCategories.putIfAbsent(label.lowercase(), label)
            }
        }
        products.forEach { product ->
            val label = product.categoryDisplayLabel.trim()
            if (label.isNotBlank() && !label.equals("الكل", ignoreCase = true)) {
                mergedCategories.putIfAbsent(label.lowercase(), label)
            }
        }
        val shopCategoryNames = mergedCategories.values.toList()
        val query = filters.searchQuery.trim()
        val selectedCatName = filters.selectedCategoryFilterName?.trim()?.takeIf { it.isNotEmpty() }
        val filtered = products.filter { product ->
            val matchesFilter = if (selectedCatName != null) {
                val targetId = ShopCategoryMatcher.resolveIdForSave(
                    explicitCategoryId = null,
                    rawCategoryName = selectedCatName,
                    shopCategories = accountsSummary.shopCategories
                )
                val productCatId = ShopCategoryMatcher.resolveProductCategoryId(
                    productCategoryId = product.categoryId,
                    productCategoryRaw = product.category,
                    shopCategories = accountsSummary.shopCategories
                )
                productCatId == targetId ||
                    product.categoryDisplayLabel.equals(selectedCatName, ignoreCase = true) ||
                    product.category.equals(selectedCatName, ignoreCase = true)
            } else {
                filters.selectedFilter.matches(product.category, product.stockQuantity)
            }
            val matchesSearch = if (query.isEmpty()) true else {
                product.name.contains(query, ignoreCase = true) ||
                    product.barcode.contains(query, ignoreCase = true) ||
                    product.categoryDisplayLabel.contains(query, ignoreCase = true)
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
            val effectivePriceType = if (!effectivePack &&
                sel.priceType.equals(SaleEntity.PRICE_TYPE_WHOLESALE, ignoreCase = true) &&
                product.hasWholesaleSalePrice
            ) {
                SaleEntity.PRICE_TYPE_WHOLESALE
            } else {
                SaleEntity.PRICE_TYPE_RETAIL
            }
            CartLineUi(
                product = product,
                quantity = sel.quantity.coerceAtMost(maxQty),
                isPack = effectivePack,
                priceType = effectivePriceType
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

        val financialReport = FinancialReportCalculator.calculate(
            sales = allSales,
            products = products,
            invoices = invoiceSummary.invoices,
            debtPayments = debtSummary.debtPayments,
            saleReturns = salesBundle.saleReturns
        )

        val myCashierInvoices = if (activeRole == UserRole.CASHIER) {
            invoiceSummary.invoices.filter {
                it.invoice.cashierUid.isBlank() || it.invoice.cashierUid == shopSession.userId
            }
        } else {
            invoiceSummary.invoices
        }
        val cashierTotalSales = myCashierInvoices.sumOf { it.invoice.totalAmount }
        val cashierCashSales = myCashierInvoices.sumOf { it.invoice.effectiveCashAmount }
        val cashierDebtSales = myCashierInvoices.sumOf { it.invoice.effectiveDebtAmount }
        val sellerLabelNow = currentSellerLabel()
        val cashierCollectedDebtCash = CashierStatementCalculator.allCashDebtRepaymentsCollectedByCashier(
            debtPayments = debtSummary.debtPayments,
            cashierUid = shopSession.userId,
            cashierName = sellerLabelNow
        )
        val cashierCashReturnsTotal = salesBundle.saleReturns
            .filter { ret ->
                ret.isActive &&
                    CashierStatementCalculator.matchesCashier(
                        entryUid = ret.createdByUid,
                        entryName = ret.createdByName,
                        targetUid = shopSession.userId,
                        targetName = sellerLabelNow
                    )
            }
            .sumOf { ret ->
                when (ret.refundMethodEnum) {
                    ReturnRefundMethod.CASH -> ret.cashRefundAmount
                    ReturnRefundMethod.EXCHANGE -> ret.totalReturnAmount
                    ReturnRefundMethod.DEBT_DEDUCTION -> 0.0
                }
            }

        val myHandovers = if (activeRole == UserRole.CASHIER) {
            allHandovers.filter { it.cashierUid == shopSession.userId }
        } else {
            allHandovers
        }
        val confirmedHandoversTotal = myHandovers
            .filter { it.status == CashHandoverStatus.CONFIRMED }
            .sumOf { it.amount }
        val pendingHandoversTotal = myHandovers
            .filter { it.status == CashHandoverStatus.PENDING }
            .sumOf { it.amount }
        val cashierRemainingCash = (cashierCashSales + cashierCollectedDebtCash - cashierCashReturnsTotal - confirmedHandoversTotal)
            .coerceAtLeast(0.0)
        val pendingHandoversCount = allHandovers.count { it.status == CashHandoverStatus.PENDING }
        val cashierAddedProducts = products.filter { it.addedBy == shopSession.userId }
        val availableCashiers = CashierStatementCalculator.buildAvailableCashiers(
            members = salesBundle.members,
            sales = allSalesWithReturns,
            debtPayments = debtSummary.debtPayments,
            closedStatements = closedStatements,
            currentSession = shopSession
        )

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
            shopSales = allSales,
            allSalesIncludingReturns = allSalesWithReturns,
            totalSalesCount = if (activeRole.canViewProfits) allSales.size else 0,
            totalRealizedProfit = if (activeRole.canViewProfits) allSales.sumOf { it.totalProfit } else 0.0,
            financialReport = financialReport,
            cartLines = cartLines,
            cartTotalUnits = cartLines.sumOf { it.quantity },
            cartSubtotal = cartSubtotal,
            cartDiscount = effectiveDiscount,
            cartTotalAmount = cartTotalAmount,
            cartExpectedProfit = cartExpectedProfit,
            invoices = myCashierInvoices,
            invoicesCount = myCashierInvoices.size,
            totalInvoicesRevenue = myCashierInvoices.sumOf { it.invoice.totalAmount },
            searchQuery = filters.searchQuery,
            selectedFilter = filters.selectedFilter,
            selectedCategoryFilterName = filters.selectedCategoryFilterName,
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
            cashHandovers = myHandovers,
            pendingCashHandoversCount = pendingHandoversCount,
            closedCashierStatements = closedStatements,
            availableCashiers = availableCashiers,
            cashierAddedProducts = cashierAddedProducts,
            cashierTotalSalesAmount = cashierTotalSales,
            cashierCashSalesAmount = cashierCashSales,
            cashierDebtSalesAmount = cashierDebtSales,
            cashierCollectedDebtCashTotal = cashierCollectedDebtCash,
            cashierConfirmedHandoversTotal = confirmedHandoversTotal,
            cashierPendingHandoversTotal = pendingHandoversTotal,
            cashierRemainingCash = cashierRemainingCash,
            shopCategories = shopCategoryNames,
            shopCategoryEntities = accountsSummary.shopCategories,
            stockAdjustments = if (activeRole.canManageInventory) accountsSummary.stockAdjustments else emptyList(),
            purchaseInvoices = if (activeRole.canManageInventory) salesBundle.purchaseInvoices else emptyList(),
            inventoryReconciliations = if (activeRole.canManageInventory) salesBundle.inventoryReconciliations else emptyList(),
            saleReturns = salesBundle.saleReturns,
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
                var migratedImageCount = 0
                val migrationErrors = mutableListOf<String>()
                val legacyProducts = try {
                    legacyLocalProductsProvider?.invoke().orEmpty()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    migrationErrors += "تعذر قراءة صور المنتجات المحلية: ${e.message ?: "خطأ غير معروف"}"
                    emptyList()
                }
                repository.migrateLegacyProductsIfNeeded(legacyProducts).fold(
                    onSuccess = { migratedImageCount += it },
                    onFailure = { error ->
                        migrationErrors +=
                            "تعذر فحص المنتجات القديمة: ${error.message ?: "خطأ غير معروف"}"
                    }
                )
                repository.migrateLocalProductImagesToStorage().fold(
                    onSuccess = { migratedImageCount += it },
                    onFailure = { error ->
                        migrationErrors +=
                            "تعذر تحديث صور المنتجات: ${error.message ?: "خطأ غير معروف"}"
                    }
                )
                _statusMessage.value = when {
                    migrationErrors.isNotEmpty() -> migrationErrors.joinToString("\n")
                    migratedImageCount > 0 ->
                        "تم تحديث بيانات وصور $migratedImageCount منتج قديم بنجاح"
                    else -> _statusMessage.value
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
        _selectedCategoryFilterName.value = null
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
    fun inviteCashier(
        employeeEmail: String,
        employeeName: String,
        employeePassword: String = "",
        onDone: (Result<InviteCashierResult>) -> Unit = {}
    ) {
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
                employeeName = employeeName,
                employeePassword = employeePassword
            )
            _statusMessage.value = result.fold(
                onSuccess = { it.statusMessage },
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
    fun selectCategoryFilter(filter: CategoryFilter) {
        _selectedFilter.value = filter
        _selectedCategoryFilterName.value = null
    }

    fun selectInventoryCategoryName(categoryName: String?) {
        _selectedCategoryFilterName.value = categoryName?.trim()?.takeIf { it.isNotEmpty() }
        _selectedFilter.value = CategoryFilter.ALL
    }
    fun setInventoryViewMode(mode: InventoryViewMode) { _inventoryViewMode.value = mode }
    fun setShowPaidDebts(show: Boolean) { _showPaidDebts.value = show }

    fun findDuplicateBarcodeProduct(barcode: String, excludeProductId: Long? = null): ProductEntity? {
        val clean = barcode.trim()
        if (clean.isEmpty()) return null
        return uiState.value.allProducts.firstOrNull { product ->
            product.id != excludeProductId &&
                product.barcode.trim().equals(clean, ignoreCase = true)
        }
    }

    fun addShopCategory(name: String, onResult: (Result<String>) -> Unit = {}) {
        val cleanName = name.trim().take(60)
        if (cleanName.isEmpty()) {
            val err = IllegalArgumentException("يرجى إدخال اسم القسم الجديد")
            _statusMessage.value = err.message
            onResult(Result.failure(err))
            return
        }
        viewModelScope.launch {
            val result = repository.addShopCategory(cleanName)
            val mapped = result.map { it.name }
            _statusMessage.value = mapped.fold(
                onSuccess = { "تمت إضافة القسم \"$it\" بنجاح" },
                onFailure = { it.message ?: "تعذر إضافة القسم الجديد" }
            )
            onResult(mapped)
        }
    }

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
        packPrice: Double = existingProduct?.packPrice ?: 0.0,
        wholesaleSalePrice: Double = existingProduct?.wholesaleSalePrice ?: 0.0
    ) {
        saveProduct(
            existingProduct = existingProduct,
            name = name,
            categoryName = category.arabicLabel,
            wholesalePrice = wholesalePrice,
            retailPrice = retailPrice,
            stockQuantity = stockQuantity,
            barcode = barcode,
            pickedPhotoUri = pickedPhotoUri,
            removeExistingPhoto = removeExistingPhoto,
            packSize = packSize,
            packPrice = packPrice,
            wholesaleSalePrice = wholesaleSalePrice,
            unit = existingProduct?.unit ?: "حبة",
            description = existingProduct?.description ?: "",
            isAvailableForSale = existingProduct?.isAvailableForSale ?: true,
            navigateToSalesOnCreate = false
        )
    }

    fun saveProduct(
        existingProduct: ProductEntity?,
        name: String,
        categoryName: String,
        wholesalePrice: Double,
        retailPrice: Double,
        stockQuantity: Int,
        barcode: String,
        pickedPhotoUri: Uri?,
        removeExistingPhoto: Boolean,
        packSize: Int = existingProduct?.packSize ?: 1,
        packPrice: Double = existingProduct?.packPrice ?: 0.0,
        wholesaleSalePrice: Double = existingProduct?.wholesaleSalePrice ?: 0.0,
        unit: String = existingProduct?.unit ?: "حبة",
        description: String = existingProduct?.description ?: "",
        isAvailableForSale: Boolean = existingProduct?.isAvailableForSale ?: true,
        navigateToSalesOnCreate: Boolean = true,
        onResult: (Result<Unit>) -> Unit = {}
    ) {
        if (!activeRole.canManageInventory) {
            val err = SecurityException("إضافة وتعديل الأصناف والأسعار متاحة للمدير فقط")
            _statusMessage.value = err.message
            onResult(Result.failure(err))
            return
        }
        val cleanName = name.trim()
        val cleanCategory = categoryName.trim().take(60)
        val cleanBarcode = barcode.trim()
        val duplicate = findDuplicateBarcodeProduct(cleanBarcode, excludeProductId = existingProduct?.id)
        if (duplicate != null) {
            val err = IllegalArgumentException(
                "الباركود ($cleanBarcode) مستخدم بالفعل للمنتج \"${duplicate.name}\"، يرجى توليد رقم جديد"
            )
            _statusMessage.value = err.message
            onResult(Result.failure(err))
            return
        }
        val unifiedWholesale = maxOf(wholesalePrice, wholesaleSalePrice).coerceAtLeast(0.0)
        viewModelScope.launch {
            val previousPath = existingProduct?.imagePath
            val existingCloudUrl = if (removeExistingPhoto) null else existingProduct?.resolvedImageUrl
            val existingBase64 = if (removeExistingPhoto) null else existingProduct?.resolvedImageBase64
            val resolvedCategoryId = ShopCategoryMatcher.resolveIdForSave(
                explicitCategoryId = existingProduct?.categoryId?.takeIf {
                    existingProduct.category.equals(cleanCategory, ignoreCase = true)
                },
                rawCategoryName = cleanCategory,
                shopCategories = sharedCategoriesFlow.value
            )
            val entity = ProductEntity(
                id = existingProduct?.id ?: 0L,
                name = cleanName,
                category = cleanCategory,
                wholesalePrice = unifiedWholesale,
                retailPrice = retailPrice.coerceAtLeast(0.0),
                stockQuantity = stockQuantity.coerceAtLeast(0),
                barcode = cleanBarcode,
                imagePath = null,
                imageUrl = existingCloudUrl,
                imageBase64 = existingBase64,
                packSize = packSize.coerceIn(1, 10000),
                packPrice = packPrice.coerceAtLeast(0.0),
                addedBy = existingProduct?.addedBy?.ifBlank { shopSession.userId } ?: shopSession.userId,
                addedByName = existingProduct?.addedByName?.ifBlank { currentSellerLabel() } ?: currentSellerLabel(),
                unit = unit.trim().take(30).ifBlank { "حبة" },
                description = description.trim().take(200),
                isAvailableForSale = isAvailableForSale,
                createdAt = existingProduct?.createdAt ?: System.currentTimeMillis(),
                wholesaleSalePrice = unifiedWholesale,
                categoryId = resolvedCategoryId
            )
            val result = repository.saveProduct(
                product = entity,
                previousImagePath = previousPath,
                pickedPhotoUri = pickedPhotoUri,
                removeExistingPhoto = removeExistingPhoto,
                adjustedByName = currentSellerLabel()
            )
            _statusMessage.value = result.fold(
                onSuccess = {
                    if (existingProduct == null) {
                        resetInventoryFilters()
                        if (navigateToSalesOnCreate && AppTab.SALES in activeRole.allowedTabs) {
                            _selectedTab.value = AppTab.SALES
                        }
                        "تمت إضافة المنتج بنجاح"
                    } else {
                        "تم تحديث المنتج بنجاح"
                    }
                },
                onFailure = { it.message ?: "تعذر حفظ المنتج" }
            )
            onResult(result)
        }
    }

    fun addProductByCashier(
        name: String,
        category: ProductCategory,
        retailPrice: Double,
        stockQuantity: Int,
        barcode: String,
        pickedPhotoUri: Uri?,
        packSize: Int = 1,
        packPrice: Double = 0.0,
        wholesaleSalePrice: Double = 0.0,
        onResult: (Result<Unit>) -> Unit = {}
    ) {
        addProductByCashier(
            name = name,
            categoryName = category.arabicLabel,
            retailPrice = retailPrice,
            stockQuantity = stockQuantity,
            barcode = barcode,
            pickedPhotoUri = pickedPhotoUri,
            packSize = packSize,
            packPrice = packPrice,
            wholesaleSalePrice = wholesaleSalePrice,
            unit = "حبة",
            description = "",
            isAvailableForSale = true,
            navigateToSalesOnSuccess = true,
            onResult = onResult
        )
    }

    fun addProductByCashier(
        name: String,
        categoryName: String,
        retailPrice: Double,
        stockQuantity: Int,
        barcode: String,
        pickedPhotoUri: Uri?,
        packSize: Int = 1,
        packPrice: Double = 0.0,
        wholesaleSalePrice: Double = 0.0,
        wholesalePrice: Double = wholesaleSalePrice,
        unit: String = "حبة",
        description: String = "",
        isAvailableForSale: Boolean = true,
        navigateToSalesOnSuccess: Boolean = true,
        onResult: (Result<Unit>) -> Unit = {}
    ) {
        val cleanName = name.trim()
        val cleanCategory = categoryName.trim().take(60)
        val cleanBarcode = barcode.trim()
        val duplicate = findDuplicateBarcodeProduct(cleanBarcode, excludeProductId = null)
        if (duplicate != null) {
            val err = IllegalArgumentException(
                "الباركود ($cleanBarcode) مستخدم بالفعل للمنتج \"${duplicate.name}\"، يرجى توليد رقم جديد"
            )
            _statusMessage.value = err.message
            onResult(Result.failure(err))
            return
        }
        val unifiedWholesale = maxOf(wholesalePrice, wholesaleSalePrice).coerceAtLeast(0.0)
        viewModelScope.launch {
            val resolvedCategoryId = ShopCategoryMatcher.resolveIdForSave(
                explicitCategoryId = null,
                rawCategoryName = cleanCategory,
                shopCategories = sharedCategoriesFlow.value
            )
            val entity = ProductEntity(
                id = 0L,
                name = cleanName,
                category = cleanCategory,
                wholesalePrice = unifiedWholesale,
                retailPrice = retailPrice.coerceAtLeast(0.0),
                stockQuantity = stockQuantity.coerceAtLeast(0),
                barcode = cleanBarcode,
                imagePath = null,
                imageUrl = null,
                packSize = packSize.coerceIn(1, 10000),
                packPrice = packPrice.coerceAtLeast(0.0),
                addedBy = shopSession.userId,
                addedByName = currentSellerLabel(),
                unit = unit.trim().take(30).ifBlank { "حبة" },
                description = description.trim().take(200),
                isAvailableForSale = isAvailableForSale,
                createdAt = System.currentTimeMillis(),
                wholesaleSalePrice = unifiedWholesale,
                categoryId = resolvedCategoryId
            )
            val result = repository.addProductByCashier(
                product = entity,
                addedByName = currentSellerLabel(),
                pickedPhotoUri = pickedPhotoUri
            )
            _statusMessage.value = result.fold(
                onSuccess = {
                    if (navigateToSalesOnSuccess && AppTab.SALES in activeRole.allowedTabs) {
                        _selectedTab.value = AppTab.SALES
                    }
                    "تمت إضافة المنتج بنجاح"
                },
                onFailure = { it.message ?: "تعذر إضافة المنتج" }
            )
            onResult(result)
        }
    }

    fun adjustProductStock(
        product: ProductEntity,
        newStockQuantity: Int,
        reason: String = "تعديل سريع للكمية",
        onResult: (Result<Unit>) -> Unit = {}
    ) {
        if (!activeRole.canManageInventory) {
            val err = SecurityException("تعديل الكمية من صلاحيات الإدارة، يرجى مراجعة المدير")
            _statusMessage.value = err.message
            onResult(Result.failure(err))
            return
        }
        viewModelScope.launch {
            val result = repository.adjustProductStock(
                productId = product.id,
                newStockQuantity = newStockQuantity,
                adjustedByName = currentSellerLabel(),
                reason = reason
            )
            _statusMessage.value = result.fold(
                onSuccess = { "تم تحديث كمية \"${product.name}\" إلى $newStockQuantity" },
                onFailure = { it.message ?: "تعذر تحديث الكمية" }
            )
            onResult(result)
        }
    }

    fun updateCashierOwnProductStock(
        product: ProductEntity,
        newStockQuantity: Int,
        onResult: (Result<Unit>) -> Unit = {}
    ) {
        if (!activeRole.canManageInventory) {
            val err = SecurityException("تعديل الكمية من صلاحيات الإدارة، يرجى مراجعة المدير")
            _statusMessage.value = err.message
            onResult(Result.failure(err))
            return
        }
        adjustProductStock(
            product = product,
            newStockQuantity = newStockQuantity,
            reason = "تعديل سريع للكمية",
            onResult = onResult
        )
    }

    fun submitCashHandover(
        amount: Double,
        notes: String,
        onResult: (Result<Unit>) -> Unit = {}
    ) {
        if (activeRole != UserRole.CASHIER) {
            val err = SecurityException("تسليم النقدية متاح لحساب الكاشير فقط")
            _statusMessage.value = err.message
            onResult(Result.failure(err))
            return
        }
        if (amount <= 0.0) {
            val err = IllegalArgumentException("يرجى إدخال مبلغ صحيح أكبر من صفر")
            _statusMessage.value = err.message
            onResult(Result.failure(err))
            return
        }
        val state = uiState.value
        val availableToSubmit = (state.cashierRemainingCash - state.cashierPendingHandoversTotal).coerceAtLeast(0.0)
        if (amount > state.cashierRemainingCash + 0.001) {
            val err = IllegalArgumentException(
                "ممنوع تسليم مبلغ أكبر من المتبقي عندك (${FormatUtils.formatCurrency(state.cashierRemainingCash)})"
            )
            _statusMessage.value = err.message
            onResult(Result.failure(err))
            return
        }
        if (amount > availableToSubmit + 0.001) {
            val err = IllegalArgumentException(
                "لديك تسليم معلق بقيمة ${FormatUtils.formatCurrency(state.cashierPendingHandoversTotal)} — المتاح لإرسال طلب جديد ${FormatUtils.formatCurrency(availableToSubmit)}"
            )
            _statusMessage.value = err.message
            onResult(Result.failure(err))
            return
        }
        viewModelScope.launch {
            val result = repository.submitCashHandover(
                amount = amount,
                notes = notes.trim(),
                cashierName = currentSellerLabel()
            )
            _statusMessage.value = result.fold(
                onSuccess = { "تم إرسال طلب تسليم ${FormatUtils.formatCurrency(amount)} وبانتظار تأكيد المدير" },
                onFailure = { it.message ?: "تعذر إرسال طلب التسليم" }
            )
            onResult(result)
        }
    }

    fun confirmCashHandover(handoverId: String) {
        if (!activeRole.canManageTeam) {
            _statusMessage.value = "تأكيد استلام النقدية متاح للمدير فقط"
            return
        }
        viewModelScope.launch {
            val result = repository.confirmCashHandover(
                handoverId = handoverId,
                managerName = currentSellerLabel()
            )
            _statusMessage.value = result.fold(
                onSuccess = { "تم تأكيد استلام النقدية وخصمها من رصيد الكاشير" },
                onFailure = { it.message ?: "تعذر تأكيد الاستلام" }
            )
        }
    }

    fun rejectCashHandover(handoverId: String, reason: String) {
        if (!activeRole.canManageTeam) {
            _statusMessage.value = "رفض طلبات التسليم متاح للمدير فقط"
            return
        }
        viewModelScope.launch {
            val result = repository.rejectCashHandover(
                handoverId = handoverId,
                managerName = currentSellerLabel(),
                reason = reason
            )
            _statusMessage.value = result.fold(
                onSuccess = { "تم رفض طلب التسليم مع إرسال السبب للكاشير" },
                onFailure = { it.message ?: "تعذر رفض الطلب" }
            )
        }
    }

    fun dismissUndoEvent() {
        val currentType = _undoEvent.value?.type
        _undoEvent.value = null
        if (currentType == UndoEventType.CANCEL_ORDER) {
            lastCancelledCartSelections = null
            lastCancelledCartDiscount = 0.0
        }
    }

    fun deleteProduct(product: ProductEntity) {
        if (!activeRole.canDeleteRecords) {
            _statusMessage.value = "الحذف متاح للمدير فقط"
            return
        }
        viewModelScope.launch {
            val result = repository.deleteProduct(product)
            result.fold(
                onSuccess = {
                    // Delete from local Room ONLY after Firestore deletion succeeded.
                    runCatching { localProductDeleter?.invoke(product) }
                    lastDeletedProduct = product
                    _undoEvent.value = UndoSnackbarEvent(
                        message = "تم حذف المنتج",
                        actionLabel = "تراجع"
                    )
                },
                onFailure = { error ->
                    _statusMessage.value = error.message ?: "فشل حذف المنتج من السحابة"
                }
            )
        }
    }

    fun undoDeleteProduct() {
        val product = lastDeletedProduct ?: return
        lastDeletedProduct = null
        if (!activeRole.canManageInventory) {
            _statusMessage.value = "استعادة الأصناف متاحة للمدير فقط"
            return
        }
        viewModelScope.launch {
            val result = repository.restoreDeletedProduct(product)
            _statusMessage.value = result.fold(
                onSuccess = { "تمت استعادة المنتج: ${product.name}" },
                onFailure = { "تعذر استعادة المنتج: ${it.message ?: "خطأ غير معروف"}" }
            )
        }
    }

    fun currentDataCounts(): StoreDataCounts {
        val state = uiState.value
        return StoreDataCounts(
            products = state.allProducts.size,
            invoices = state.invoices.size,
            sales = state.allSales.size,
            purchases = state.supplierDebtsWithPayments.size + state.suppliersWithDebts.size,
            debts = state.debts.size,
            shifts = state.cashHandovers.size
        )
    }

    fun exportBackupJson(onResult: (Result<String>) -> Unit) {
        if (!isOwner) {
            val err = SecurityException("تصدير النسخة الاحتياطية متاح لمالك المتجر فقط")
            _statusMessage.value = err.message
            onResult(Result.failure(err))
            return
        }
        viewModelScope.launch {
            onResult(repository.exportBackupJson())
        }
    }

    fun importBackupJson(jsonContent: String, onResult: (Result<Int>) -> Unit) {
        if (!isOwner) {
            val err = SecurityException("استعادة النسخة الاحتياطية متاحة لمالك المتجر فقط")
            _statusMessage.value = err.message
            onResult(Result.failure(err))
            return
        }
        viewModelScope.launch {
            val result = repository.importBackupJson(jsonContent)
            result.fold(
                onSuccess = { count -> _statusMessage.value = "تمت استعادة $count سجل من النسخة الاحتياطية بنجاح" },
                onFailure = { err -> _statusMessage.value = err.message ?: "تعذر استعادة النسخة الاحتياطية" }
            )
            onResult(result)
        }
    }

    fun resetAllShopData(onResult: (Result<StoreDataCounts>) -> Unit) {
        if (!isOwner) {
            val err = SecurityException("تصفير البيانات متاح لمالك المتجر فقط")
            _statusMessage.value = err.message
            onResult(Result.failure(err))
            return
        }
        if (_isResettingData.value) return
        viewModelScope.launch {
            _isResettingData.value = true
            _resetProgress.value = ResetProgress(
                stepLabel = "جاري تجهيز عملية التصفير...",
                completedCollections = 0,
                totalCollections = 11
            )
            try {
                val result = repository.resetAllShopData { progress ->
                    _resetProgress.value = progress
                }
                result.fold(
                    onSuccess = { remaining ->
                        // Wipe local Room database ONLY after Firestore wipe succeeded.
                        runCatching { localClearAllCallback?.invoke() }
                        _cartSelections.value = emptyMap()
                        _cartDiscount.value = 0.0
                        _lastSaleResult.value = null
                        _lastInvoiceResult.value = null
                        _activeReceipt.value = null
                        lastDeletedProduct = null
                        _undoEvent.value = null
                        repository.refreshProductsFromServer()
                        if (remaining.totalCount == 0) {
                            _statusMessage.value = "تم تصفير البيانات، بداية موفقة"
                        } else {
                            _statusMessage.value =
                                "اكتمل التصفير مع بقاء ${remaining.totalCount} سجل — يرجى المحاولة مرة أخرى"
                        }
                        onResult(Result.success(remaining))
                    },
                    onFailure = { error ->
                        _statusMessage.value = error.message ?: "فشل تصفير البيانات"
                        onResult(Result.failure(error))
                    }
                )
            } finally {
                _isResettingData.value = false
                _resetProgress.value = null
            }
        }
    }

    fun sellProduct(
        product: ProductEntity,
        quantitySold: Int,
        debtCustomerName: String? = null,
        debtDueDateMillis: Long? = null,
        debtCustomerPhone: String = "",
        cashPaidNow: Double = 0.0
    ) {
        viewModelScope.launch {
            val result = repository.sellProduct(
                productId = product.id,
                quantitySold = quantitySold,
                debtCustomerName = debtCustomerName,
                debtDueDateMillis = debtDueDateMillis,
                cashierName = currentSellerLabel(),
                debtCustomerPhone = debtCustomerPhone,
                cashPaidNow = cashPaidNow
            )
            result.onSuccess { _lastSaleResult.value = it }
                .onFailure { _statusMessage.value = it.message ?: "حدث خطأ أثناء إتمام البيع" }
        }
    }

    fun directSellOneUnit(
        product: ProductEntity,
        debtCustomerName: String? = null,
        debtCustomerPhone: String = "",
        cashPaidNow: Double = 0.0,
        debtDueDateMillis: Long? = null,
        onResult: (Result<Unit>) -> Unit
    ) {
        if (product.stockQuantity <= 0) {
            val err = IllegalStateException("المنتج غير متوفر في المخزون")
            _statusMessage.value = err.message
            onResult(Result.failure(err))
            return
        }
        val trimmedCustomer = debtCustomerName?.trim()?.takeIf { it.isNotEmpty() }
        if (trimmedCustomer != null && cashPaidNow >= product.retailPrice - 0.001) {
            val err = IllegalArgumentException("المبلغ المدفوع كاش يغطي كامل السعر؛ اختر كاش بدلاً من الدين")
            _statusMessage.value = err.message
            onResult(Result.failure(err))
            return
        }
        viewModelScope.launch {
            val result = repository.sellProduct(
                productId = product.id,
                quantitySold = 1,
                debtCustomerName = trimmedCustomer,
                debtDueDateMillis = debtDueDateMillis,
                cashierName = currentSellerLabel(),
                debtCustomerPhone = debtCustomerPhone.trim(),
                cashPaidNow = if (trimmedCustomer != null) cashPaidNow.coerceAtLeast(0.0) else 0.0
            )
            result.onSuccess { saleResult ->
                _lastSaleResult.value = saleResult
                _statusMessage.value = if (saleResult.addedAsDebt) "تم البيع وتسجيل الدين" else "تم البيع"
                onResult(Result.success(Unit))
            }.onFailure { err ->
                _statusMessage.value = err.message ?: "حدث خطأ أثناء إتمام البيع"
                onResult(Result.failure(err))
            }
        }
    }

    fun closeCashierStatement(
        snapshot: CashierStatementSnapshot,
        actualReceivedCash: Double,
        notes: String,
        onResult: (Result<ClosedCashierStatement>) -> Unit = {}
    ) {
        if (activeRole == UserRole.CASHIER &&
            snapshot.cashierUid.isNotBlank() &&
            snapshot.cashierUid != shopSession.userId
        ) {
            val err = SecurityException("يمكنك إغلاق ورديتك الخاصة فقط")
            _statusMessage.value = err.message
            onResult(Result.failure(err))
            return
        }
        viewModelScope.launch {
            val statement = CashierStatementCalculator.toClosedStatement(
                snapshot = snapshot,
                actualReceivedCash = actualReceivedCash.coerceAtLeast(0.0),
                notes = notes,
                closedByUid = shopSession.userId,
                closedByName = currentSellerLabel()
            )
            val result = repository.closeCashierStatement(statement)
            _statusMessage.value = result.fold(
                onSuccess = { "تم إغلاق الوردية وحفظ الكشف نهائياً بنجاح" },
                onFailure = { it.message ?: "تعذر إغلاق الوردية" }
            )
            onResult(result)
        }
    }

    fun saveDebt(
        existingDebt: DebtEntity?,
        customerName: String,
        amount: Double,
        dueDateMillis: Long,
        notes: String,
        customerPhone: String = existingDebt?.customerPhone.orEmpty()
    ) {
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
                lastPaidAt = existingDebt?.lastPaidAt,
                customerPhone = customerPhone.trim(),
                soldByCashierUid = existingDebt?.soldByCashierUid?.ifBlank { shopSession.userId } ?: shopSession.userId,
                soldByCashierName = existingDebt?.soldByCashierName?.ifBlank { currentSellerLabel() } ?: currentSellerLabel(),
                itemsSummary = existingDebt?.itemsSummary.orEmpty(),
                initialCashPaid = existingDebt?.initialCashPaid ?: 0.0,
                originalTotal = existingDebt?.originalTotal ?: amount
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
            val result = repository.recordDebtPayment(
                debtId = debt.id,
                amountPaid = amountPaid,
                method = method,
                referenceNumber = referenceNumber,
                notes = notes,
                receivedByName = currentSellerLabel()
            )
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
        if (!product.isAvailableForSale) {
            _statusMessage.value = "المنتج \"${product.name}\" غير متاح للبيع حالياً"
            return false
        }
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
        currentMap[product.id] = CartSelection(
            quantity = nextQty,
            isPack = isPack,
            priceType = if (isPack) SaleEntity.PRICE_TYPE_RETAIL else (current?.priceType ?: SaleEntity.PRICE_TYPE_RETAIL)
        )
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
            currentMap[productId] = CartSelection(
                quantity = adjustedQty,
                isPack = true,
                priceType = SaleEntity.PRICE_TYPE_RETAIL
            )
        } else {
            val clampedQty = current.quantity.coerceIn(1, product.stockQuantity.coerceAtLeast(1))
            currentMap[productId] = CartSelection(
                quantity = clampedQty,
                isPack = false,
                priceType = current.priceType
            )
        }
        _cartSelections.value = currentMap
    }

    fun setCartItemPriceType(productId: Long, priceType: String) {
        val product = uiState.value.allProducts.firstOrNull { it.id == productId } ?: return
        val currentMap = _cartSelections.value.toMutableMap()
        val current = currentMap[productId] ?: return
        val normalized = SaleEntity.normalizePriceType(priceType)
        if (normalized == SaleEntity.PRICE_TYPE_WHOLESALE && !product.hasWholesaleSalePrice) {
            _statusMessage.value = "لا يوجد سعر جملة محدد لهذا المنتج"
            return
        }
        val clampedQty = current.quantity.coerceIn(1, product.stockQuantity.coerceAtLeast(1))
        currentMap[productId] = CartSelection(
            quantity = clampedQty,
            isPack = false,
            priceType = normalized
        )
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
        if (!matched.isAvailableForSale) {
            _statusMessage.value = "المنتج \"${matched.name}\" غير متاح للبيع حالياً"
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
    fun clearCart() {
        _cartSelections.value = emptyMap()
        _cartDiscount.value = 0.0
    }

    fun cancelOrderWithUndo() {
        val currentSelections = _cartSelections.value
        if (currentSelections.isEmpty()) return
        lastCancelledCartSelections = currentSelections.toMap()
        lastCancelledCartDiscount = _cartDiscount.value
        _cartSelections.value = emptyMap()
        _cartDiscount.value = 0.0
        _undoEvent.value = UndoSnackbarEvent(
            message = "تم إلغاء الطلب",
            actionLabel = "تراجع",
            type = UndoEventType.CANCEL_ORDER
        )
    }

    fun undoCancelOrder() {
        val snapshot = lastCancelledCartSelections ?: return
        val savedDiscount = lastCancelledCartDiscount
        lastCancelledCartSelections = null
        lastCancelledCartDiscount = 0.0
        val current = _cartSelections.value
        _cartSelections.value = if (current.isEmpty()) snapshot else (snapshot + current)
        if (_cartDiscount.value <= 0.0 && savedDiscount > 0.0) {
            _cartDiscount.value = savedDiscount
        }
    }

    fun submitCartInvoice(
        customerName: String,
        recordAsDebt: Boolean,
        dueDateMillis: Long?,
        notes: String,
        customerPhone: String = "",
        cashPaidNow: Double = 0.0
    ) {
        val cartLines = uiState.value.cartLines
        if (cartLines.isEmpty()) {
            _statusMessage.value = "السلة فارغة، أضف صنفاً واحداً على الأقل"
            return
        }
        val requestItems = cartLines.map {
            InvoiceCartRequestItem(
                productId = it.product.id,
                quantity = it.quantity,
                isPack = it.isPack,
                priceType = if (it.isWholesalePrice) SaleEntity.PRICE_TYPE_WHOLESALE else SaleEntity.PRICE_TYPE_RETAIL
            )
        }
        val discount = uiState.value.cartDiscount
        val subtotal = uiState.value.cartSubtotal
        val netTotal = (subtotal - discount.coerceIn(0.0, subtotal)).coerceAtLeast(0.0)
        val safeCashPaid = if (recordAsDebt) cashPaidNow.coerceAtLeast(0.0) else netTotal
        if (recordAsDebt && safeCashPaid >= netTotal - 0.001) {
            _statusMessage.value = "المبلغ المدفوع كاش يغطي كامل الفاتورة؛ اختر الدفع كاش بدلاً من الدين"
            return
        }
        val sellerLabel = currentSellerLabel()
        val trimmedCustomer = customerName.trim()
        val trimmedPhone = customerPhone.trim()
        val trimmedNotes = notes.trim()
        viewModelScope.launch {
            val result = repository.recordInvoice(
                items = requestItems,
                discount = discount,
                customerName = trimmedCustomer,
                recordAsDebt = recordAsDebt,
                debtDueDateMillis = dueDateMillis,
                notes = trimmedNotes,
                cashierName = sellerLabel,
                customerPhone = trimmedPhone,
                cashPaidNow = if (recordAsDebt) safeCashPaid else 0.0
            )
            result.onSuccess { invoiceResult ->
                val createdAt = System.currentTimeMillis()
                val receiptItems = cartLines.mapIndexed { idx, line ->
                    InvoiceItemEntity(
                        id = (idx + 1).toLong(),
                        invoiceId = invoiceResult.invoiceId,
                        productId = line.product.id,
                        productName = if (line.isPack && line.product.packSize > 1) {
                            "${line.product.name} (باكت ${line.product.packSize})"
                        } else {
                            line.product.name
                        },
                        quantity = line.quantity,
                        unitWholesalePrice = if (activeRole.canViewProfits) line.unitCostPrice else 0.0,
                        unitRetailPrice = line.unitSellingPrice,
                        lineTotal = line.lineTotal,
                        lineProfit = if (activeRole.canViewProfits) line.lineProfit else 0.0,
                        priceType = if (line.isWholesalePrice) SaleEntity.PRICE_TYPE_WHOLESALE else SaleEntity.PRICE_TYPE_RETAIL
                    )
                }
                val receiptDebtAmount = if (recordAsDebt) (invoiceResult.totalAmount - safeCashPaid).coerceAtLeast(0.0) else 0.0
                val receiptInvoice = InvoiceEntity(
                    id = invoiceResult.invoiceId,
                    invoiceNumber = invoiceResult.invoiceNumber,
                    customerName = trimmedCustomer,
                    paymentMethod = if (recordAsDebt) SaleEntity.PAYMENT_DEBT else SaleEntity.PAYMENT_CASH,
                    subtotal = subtotal,
                    discount = discount.coerceIn(0.0, subtotal),
                    totalAmount = invoiceResult.totalAmount,
                    totalProfit = if (activeRole.canViewProfits) invoiceResult.totalProfit else 0.0,
                    itemCount = invoiceResult.itemCount,
                    cashierName = sellerLabel,
                    cashierUid = shopSession.userId,
                    notes = trimmedNotes,
                    createdAt = createdAt,
                    customerPhone = if (recordAsDebt) trimmedPhone else "",
                    cashPaidAmount = if (recordAsDebt) safeCashPaid else invoiceResult.totalAmount,
                    debtAmount = receiptDebtAmount
                )
                _cartSelections.value = emptyMap()
                _cartDiscount.value = 0.0
                lastCancelledCartSelections = null
                lastCancelledCartDiscount = 0.0
                _lastInvoiceResult.value = invoiceResult
                _activeReceipt.value = InvoiceWithItems(
                    invoice = receiptInvoice,
                    items = receiptItems
                )
                _statusMessage.value = "تم تسجيل الفاتورة ${invoiceResult.invoiceNumber} ومزامنتها سحابياً"
            }.onFailure { _statusMessage.value = it.message ?: "تعذر تسجيل الفاتورة" }
        }
    }

    fun openReceipt(invoice: InvoiceWithItems) {
        _activeReceipt.value = invoice
    }

    fun closeReceipt() {
        _activeReceipt.value = null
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

    fun importPurchaseInvoice(
        supplierName: String,
        invoiceDateMillis: Long,
        entryMode: PurchaseInvoiceEntryMode,
        declaredTotal: Double,
        totalMismatchConfirmed: Boolean,
        invoiceImageUri: Uri?,
        lines: List<PurchaseInvoiceLineDraft>,
        onResult: (Result<PurchaseInvoiceImportResult>) -> Unit
    ) {
        if (!activeRole.canManageInventory) {
            val err = SecurityException("إضافة المنتجات من فاتورة متاحة للمدير فقط")
            _statusMessage.value = err.message
            onResult(Result.failure(err))
            return
        }
        val managerLabel = shopSession.displayName.ifBlank { shopSession.email }.ifBlank { "المدير" }
        viewModelScope.launch {
            val result = repository.importPurchaseInvoice(
                supplierName = supplierName,
                invoiceDateMillis = invoiceDateMillis,
                entryMode = entryMode,
                declaredTotal = declaredTotal,
                totalMismatchConfirmed = totalMismatchConfirmed,
                invoiceImageUri = invoiceImageUri,
                lines = lines,
                managerName = managerLabel
            )
            result.onSuccess { summary ->
                val msg = buildString {
                    append("تم حفظ الفاتورة: ")
                    if (summary.createdCount > 0) append("${summary.createdCount} منتج جديد ")
                    if (summary.updatedCount > 0) {
                        if (summary.createdCount > 0) append("و")
                        append("${summary.updatedCount} محدّث ")
                    }
                    append("(+${summary.totalUnitsAdded} حبة)")
                }
                _statusMessage.value = msg
            }.onFailure { err ->
                _statusMessage.value = err.message ?: "تعذر حفظ فاتورة الشراء"
            }
            onResult(result)
        }
    }

    fun deletePurchaseInvoice(invoiceId: String) {
        if (!activeRole.canDeleteRecords) {
            _statusMessage.value = "الحذف متاح للمدير فقط"
            return
        }
        viewModelScope.launch {
            val result = repository.deletePurchaseInvoice(invoiceId)
            _statusMessage.value = result.fold(
                onSuccess = { "تم حذف فاتورة الشراء من السجل" },
                onFailure = { it.message ?: "تعذر حذف فاتورة الشراء" }
            )
        }
    }

    fun saveReconciliationDraft(
        periodType: ReconciliationPeriodType,
        year: Int,
        month: Int,
        items: List<ReconciliationLineItem>,
        onResult: (Result<InventoryReconciliationRecord>) -> Unit = {}
    ) {
        if (!activeRole.canManageInventory) {
            val err = SecurityException("حفظ مسودة الجرد متاح للمدير فقط")
            _statusMessage.value = err.message
            onResult(Result.failure(err))
            return
        }
        val managerLabel = shopSession.displayName.ifBlank { shopSession.email }.ifBlank { "المدير" }
        viewModelScope.launch {
            val result = repository.saveReconciliationDraft(
                periodType = periodType,
                year = year,
                month = month,
                items = items,
                managerName = managerLabel
            )
            _statusMessage.value = result.fold(
                onSuccess = { "تم حفظ مسودة الجرد بنجاح دون تغيير المخزون" },
                onFailure = { it.message ?: "تعذر حفظ مسودة الجرد" }
            )
            onResult(result)
        }
    }

    fun deleteReconciliationDraft(
        draftId: String,
        onResult: (Result<Unit>) -> Unit = {}
    ) {
        if (!activeRole.canManageInventory) {
            val err = SecurityException("إلغاء مسودة الجرد متاح للمدير فقط")
            _statusMessage.value = err.message
            onResult(Result.failure(err))
            return
        }
        viewModelScope.launch {
            val result = repository.deleteReconciliationDraft(draftId)
            _statusMessage.value = result.fold(
                onSuccess = { "تم إلغاء المسودة دون تغيير أي كمية في المخزون" },
                onFailure = { it.message ?: "تعذر إلغاء المسودة" }
            )
            onResult(result)
        }
    }

    fun approveReconciliation(
        periodType: ReconciliationPeriodType,
        year: Int,
        month: Int,
        items: List<ReconciliationLineItem>,
        onResult: (Result<InventoryReconciliationRecord>) -> Unit = {}
    ) {
        if (activeRole != UserRole.MANAGER || !activeRole.canManageInventory) {
            val err = SecurityException("اعتماد الجرد متاح للمدير فقط")
            _statusMessage.value = err.message
            onResult(Result.failure(err))
            return
        }
        val managerLabel = shopSession.displayName.ifBlank { shopSession.email }.ifBlank { "المدير" }
        viewModelScope.launch {
            val result = repository.approveReconciliation(
                periodType = periodType,
                year = year,
                month = month,
                items = items,
                managerName = managerLabel
            )
            _statusMessage.value = result.fold(
                onSuccess = { "تم اعتماد الجرد وتحديث كميات المخزون وتسجيل الفروقات" },
                onFailure = { it.message ?: "تعذر اعتماد الجرد" }
            )
            onResult(result)
        }
    }

    fun createSaleReturn(
        record: SaleReturnRecord,
        onResult: (Result<SaleReturnRecord>) -> Unit = {}
    ) {
        val actorLabel = currentSellerLabel()
        viewModelScope.launch {
            val result = repository.createSaleReturn(
                record = record,
                actorName = actorLabel
            )
            _statusMessage.value = result.fold(
                onSuccess = { saved -> "تم حفظ المرتجع رقم ${saved.returnNumber} بنجاح" },
                onFailure = { it.message ?: "تعذر حفظ المرتجع" }
            )
            onResult(result)
        }
    }

    fun voidSaleReturn(
        returnId: String,
        reason: String,
        onResult: (Result<Unit>) -> Unit = {}
    ) {
        if (activeRole != UserRole.MANAGER) {
            val err = SecurityException("إلغاء المرتجع متاح للمدير فقط")
            _statusMessage.value = err.message
            onResult(Result.failure(err))
            return
        }
        val managerLabel = currentSellerLabel()
        viewModelScope.launch {
            val result = repository.voidSaleReturn(
                returnId = returnId,
                reason = reason,
                managerName = managerLabel
            )
            _statusMessage.value = result.fold(
                onSuccess = { "تم إلغاء المرتجع وتسجيل ذلك في السجل" },
                onFailure = { it.message ?: "تعذر إلغاء المرتجع" }
            )
            onResult(result)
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
