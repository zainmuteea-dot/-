package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.DebtEntity
import com.example.data.local.DebtPaymentEntity
import com.example.data.local.DebtWithPayments
import com.example.data.local.InvoiceWithItems
import com.example.data.local.ProductEntity
import com.example.data.local.SaleEntity
import com.example.data.local.StoreDatabase
import com.example.data.local.SupplierDebtEntity
import com.example.data.local.SupplierDebtWithPayments
import com.example.data.local.SupplierEntity
import com.example.data.local.SupplierPaymentEntity
import com.example.data.local.SupplierWithDebts
import com.example.data.model.AppTab
import com.example.data.model.CashierUser
import com.example.data.model.CategoryFilter
import com.example.data.model.DebtPaymentMethod
import com.example.data.model.FinancialReportCalculator
import com.example.data.model.FinancialReportSnapshot
import com.example.data.model.InventoryViewMode
import com.example.data.model.ProductCategory
import com.example.data.repository.InvoiceCartRequestItem
import com.example.data.repository.InvoiceResult
import com.example.data.repository.ProductImageStorage
import com.example.data.repository.SaleResult
import com.example.data.repository.StoreRepository
import com.example.ui.util.FormatUtils
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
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
    val isCashierLocked: Boolean = false
)

class StoreViewModel(application: Application) : AndroidViewModel(application) {

    private val imageStorage = ProductImageStorage(application)
    private val repository = StoreRepository(
        database = StoreDatabase.getInstance(application),
        imageStorage = imageStorage
    )

    private val _selectedTab = MutableStateFlow(AppTab.INVENTORY)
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

    private val _activeCashier = MutableStateFlow(CashierUser.CASHIER_1)
    private val _isCashierLocked = MutableStateFlow(false)

    private data class FilterInputs(
        val searchQuery: String,
        val selectedFilter: CategoryFilter,
        val viewMode: InventoryViewMode,
        val showPaidDebts: Boolean,
        val activeCashier: CashierUser,
        val isCashierLocked: Boolean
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

    private val cashierStateFlow = combine(_activeCashier, _isCashierLocked) { user, locked ->
        user to locked
    }

    private val filterInputsFlow = combine(
        _searchQuery,
        _selectedFilter,
        _inventoryViewMode,
        _showPaidDebts,
        cashierStateFlow
    ) { query, filter, viewMode, showPaid, cashier ->
        FilterInputs(query, filter, viewMode, showPaid, cashier.first, cashier.second)
    }

    private val salesSummaryFlow = combine(
        repository.recentSales,
        repository.allSales,
        repository.totalSalesCount,
        repository.totalRealizedProfit
    ) { recentSales, allSales, totalCount, totalProfit ->
        SalesSummary(recentSales, allSales, totalCount, totalProfit)
    }

    private val invoiceAndCartFlow = combine(
        repository.invoicesWithItems,
        repository.invoicesCount,
        repository.totalInvoicesRevenue,
        _cartQuantities,
        _cartDiscount
    ) { invoices, invoicesCount, totalRevenue, cartQty, discount ->
        InvoiceSummary(invoices, invoicesCount, totalRevenue, cartQty, discount)
    }

    private val debtSummaryFlow = combine(
        repository.debtsWithPayments,
        repository.debtPayments,
        repository.totalCollectedDebtPayments
    ) { debtsWithPayments, payments, totalCollected ->
        DebtSummary(debtsWithPayments, payments, totalCollected)
    }

    private val supplierSummaryFlow = combine(
        repository.suppliersWithDebts,
        repository.supplierDebtsWithPayments,
        repository.supplierPayments,
        repository.totalPaidToSuppliers
    ) { suppliers, debts, payments, totalPaid ->
        SupplierSummary(suppliers, debts, payments, totalPaid)
    }

    private val accountsSummaryFlow = combine(
        debtSummaryFlow,
        supplierSummaryFlow
    ) { debtSummary, supplierSummary ->
        AccountsSummary(debtSummary, supplierSummary)
    }

    val uiState: StateFlow<StoreUiState> = combine(
        repository.products,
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
            val matchesSearch = if (query.isEmpty()) {
                true
            } else {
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
            isCashierLocked = filters.isCashierLocked
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = StoreUiState()
    )

    fun selectTab(tab: AppTab) {
        _selectedTab.value = tab
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun selectCategoryFilter(filter: CategoryFilter) {
        _selectedFilter.value = filter
    }

    fun setInventoryViewMode(mode: InventoryViewMode) {
        _inventoryViewMode.value = mode
    }

    fun setShowPaidDebts(show: Boolean) {
        _showPaidDebts.value = show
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
            repository.saveProduct(entity, previousImagePath = previousPath)
            _statusMessage.value = if (existingProduct == null) {
                "تمت إضافة الصنف بنجاح"
            } else {
                "تم تحديث بيانات الصنف"
            }
        }
    }

    fun deleteProduct(product: ProductEntity) {
        viewModelScope.launch {
            repository.deleteProduct(product)
            _statusMessage.value = "تم حذف الصنف: ${product.name}"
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
                cashierName = _activeCashier.value.arabicName
            )
            result.onSuccess { sale ->
                _lastSaleResult.value = sale
            }.onFailure { error ->
                _statusMessage.value = error.message ?: "حدث خطأ أثناء إتمام البيع"
            }
        }
    }

    fun loginCashier(user: CashierUser, pin: String): Boolean {
        if (!CashierUser.verifyCredentials(user, pin)) {
            return false
        }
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
            }.onFailure { error ->
                _statusMessage.value = error.message ?: "تعذر إتمام البيع عبر الكاشير"
            }
        }
    }

    fun saveDebt(
        existingDebt: DebtEntity?,
        customerName: String,
        amount: Double,
        dueDateMillis: Long,
        notes: String
    ) {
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
            repository.saveDebt(entity)
            _statusMessage.value = if (existingDebt == null) {
                "تم تسجيل الدين على $customerName"
            } else {
                "تم تحديث بيانات الدين"
            }
        }
    }

    fun recordDebtPayment(
        debt: DebtEntity,
        amountPaid: Double,
        method: DebtPaymentMethod,
        referenceNumber: String,
        notes: String
    ) {
        viewModelScope.launch {
            val result = repository.recordDebtPayment(
                debtId = debt.id,
                amountPaid = amountPaid,
                method = method,
                referenceNumber = referenceNumber,
                notes = notes
            )
            result.onSuccess { paymentResult ->
                _statusMessage.value = if (paymentResult.isFullyPaid) {
                    "${paymentResult.method.paidLabel} • تم تسديد دين ${paymentResult.customerName} بالكامل"
                } else {
                    "${paymentResult.method.paidLabel} (${FormatUtils.formatCurrency(paymentResult.amountPaid)}) • المتبقي ${FormatUtils.formatCurrency(paymentResult.remainingAfterPayment)}"
                }
            }.onFailure { error ->
                _statusMessage.value = error.message ?: "تعذر تسجيل السداد"
            }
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

    fun saveSupplier(
        existingSupplier: SupplierEntity?,
        name: String,
        phone: String,
        category: String,
        notes: String
    ) {
        viewModelScope.launch {
            val entity = SupplierEntity(
                id = existingSupplier?.id ?: 0L,
                name = name,
                phone = phone,
                category = category,
                notes = notes,
                createdAt = existingSupplier?.createdAt ?: System.currentTimeMillis()
            )
            repository.saveSupplier(entity)
            _statusMessage.value = if (existingSupplier == null) {
                "تمت إضافة المورد $name بنجاح"
            } else {
                "تم تحديث بيانات المورد"
            }
        }
    }

    fun deleteSupplier(supplier: SupplierEntity) {
        viewModelScope.launch {
            repository.deleteSupplier(supplier.id)
            _statusMessage.value = "تم حذف المورد: ${supplier.name}"
        }
    }

    fun saveSupplierDebt(
        existingDebt: SupplierDebtEntity?,
        supplier: SupplierEntity,
        description: String,
        totalAmount: Double,
        dueDateMillis: Long,
        notes: String
    ) {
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
            repository.saveSupplierDebt(entity)
            _statusMessage.value = if (existingDebt == null) {
                "تم تسجيل فاتورة/دين للمورد ${supplier.name}"
            } else {
                "تم تحديث حساب المورد"
            }
        }
    }

    fun deleteSupplierDebt(debt: SupplierDebtEntity) {
        viewModelScope.launch {
            repository.deleteSupplierDebt(debt.id)
            _statusMessage.value = "تم حذف فاتورة المورد"
        }
    }

    fun recordSupplierPayment(
        debt: SupplierDebtEntity,
        amountPaid: Double,
        method: DebtPaymentMethod,
        referenceNumber: String,
        notes: String
    ) {
        viewModelScope.launch {
            val result = repository.recordSupplierPayment(
                supplierDebtId = debt.id,
                amountPaid = amountPaid,
                method = method,
                referenceNumber = referenceNumber,
                notes = notes
            )
            result.onSuccess { paymentResult ->
                _statusMessage.value = if (paymentResult.isFullySettled) {
                    "${paymentResult.method.paidLabel} • تم سداد مستحق ${paymentResult.supplierName} بالكامل"
                } else {
                    "${paymentResult.method.paidLabel} للمورد (${FormatUtils.formatCurrency(paymentResult.amountPaid)}) • المتبقي ${FormatUtils.formatCurrency(paymentResult.remainingAfterPayment)}"
                }
            }.onFailure { error ->
                _statusMessage.value = error.message ?: "تعذر تسجيل دفعة المورد"
            }
        }
    }

    fun deleteSupplierPayment(payment: SupplierPaymentEntity) {
        viewModelScope.launch {
            repository.deleteSupplierPayment(payment.id)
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
        if (currentQty <= 1) {
            currentMap.remove(productId)
        } else {
            currentMap[productId] = currentQty - 1
        }
        _cartQuantities.value = currentMap
    }

    fun removeFromCart(productId: Long) {
        val currentMap = _cartQuantities.value.toMutableMap()
        if (currentMap.remove(productId) != null) {
            _cartQuantities.value = currentMap
        }
    }

    fun updateCartDiscount(discount: Double) {
        _cartDiscount.value = discount.coerceAtLeast(0.0)
    }

    fun clearCart() {
        _cartQuantities.value = emptyMap()
        _cartDiscount.value = 0.0
    }

    fun submitCartInvoice(
        customerName: String,
        recordAsDebt: Boolean,
        dueDateMillis: Long?,
        notes: String
    ) {
        val cartLines = uiState.value.cartLines
        if (cartLines.isEmpty()) {
            _statusMessage.value = "السلة فارغة، أضف صنفاً واحداً على الأقل"
            return
        }
        val requestItems = cartLines.map { line ->
            InvoiceCartRequestItem(productId = line.product.id, quantity = line.quantity)
        }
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
                _statusMessage.value = "تم تسجيل الفاتورة ${invoiceResult.invoiceNumber} بنجاح"
            }.onFailure { error ->
                _statusMessage.value = error.message ?: "تعذر تسجيل الفاتورة"
            }
        }
    }

    fun deleteInvoice(invoiceId: Long) {
        viewModelScope.launch {
            repository.deleteInvoice(invoiceId)
            _statusMessage.value = "تم حذف الفاتورة من السجل"
        }
    }

    fun dismissSaleBanner() {
        _lastSaleResult.value = null
    }

    fun dismissInvoiceBanner() {
        _lastInvoiceResult.value = null
    }

    fun dismissStatusMessage() {
        _statusMessage.value = null
    }
}
