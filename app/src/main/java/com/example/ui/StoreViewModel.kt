package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.DebtEntity
import com.example.data.local.ProductEntity
import com.example.data.local.SaleEntity
import com.example.data.local.StoreDatabase
import com.example.data.model.AppTab
import com.example.data.model.CategoryFilter
import com.example.data.model.InventoryViewMode
import com.example.data.model.ProductCategory
import com.example.data.repository.ProductImageStorage
import com.example.data.repository.SaleResult
import com.example.data.repository.StoreRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Calendar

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
    val totalUnpaidDebts: Double = 0.0,
    val unpaidDebtsCount: Int = 0,
    val overdueDebtsCount: Int = 0,
    val recentSales: List<SaleEntity> = emptyList(),
    val totalSalesCount: Int = 0,
    val totalRealizedProfit: Double = 0.0,
    val searchQuery: String = "",
    val selectedFilter: CategoryFilter = CategoryFilter.ALL,
    val inventoryViewMode: InventoryViewMode = InventoryViewMode.CARDS,
    val showPaidDebts: Boolean = false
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

    private val _lastSaleResult = MutableStateFlow<SaleResult?>(null)
    val lastSaleResult: StateFlow<SaleResult?> = _lastSaleResult.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private data class FilterInputs(
        val searchQuery: String,
        val selectedFilter: CategoryFilter,
        val viewMode: InventoryViewMode,
        val showPaidDebts: Boolean
    )

    private data class SalesSummary(
        val recentSales: List<SaleEntity>,
        val totalSalesCount: Int,
        val totalRealizedProfit: Double
    )

    private val filterInputsFlow = combine(
        _searchQuery,
        _selectedFilter,
        _inventoryViewMode,
        _showPaidDebts
    ) { query, filter, viewMode, showPaid ->
        FilterInputs(query, filter, viewMode, showPaid)
    }

    private val salesSummaryFlow = combine(
        repository.recentSales,
        repository.totalSalesCount,
        repository.totalRealizedProfit
    ) { recentSales, totalCount, totalProfit ->
        SalesSummary(recentSales, totalCount, totalProfit)
    }

    val uiState: StateFlow<StoreUiState> = combine(
        repository.products,
        repository.debts,
        salesSummaryFlow,
        filterInputsFlow
    ) { products, debts, salesSummary, filters ->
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

        val unpaidDebts = debts.filter { !it.isPaid }
        val visibleDebts = if (filters.showPaidDebts) debts else unpaidDebts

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
            totalUnpaidDebts = unpaidDebts.sumOf { it.amount },
            unpaidDebtsCount = unpaidDebts.size,
            overdueDebtsCount = unpaidDebts.count { it.dueDateMillis < startOfToday },
            recentSales = salesSummary.recentSales,
            totalSalesCount = salesSummary.totalSalesCount,
            totalRealizedProfit = salesSummary.totalRealizedProfit,
            searchQuery = filters.searchQuery,
            selectedFilter = filters.selectedFilter,
            inventoryViewMode = filters.viewMode,
            showPaidDebts = filters.showPaidDebts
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
                debtDueDateMillis = debtDueDateMillis
            )
            result.onSuccess { sale ->
                _lastSaleResult.value = sale
            }.onFailure { error ->
                _statusMessage.value = error.message ?: "حدث خطأ أثناء إتمام البيع"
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
                createdAt = existingDebt?.createdAt ?: System.currentTimeMillis()
            )
            repository.saveDebt(entity)
            _statusMessage.value = if (existingDebt == null) {
                "تم تسجيل الدين على $customerName"
            } else {
                "تم تحديث بيانات الدين"
            }
        }
    }

    fun toggleDebtPaid(debt: DebtEntity) {
        viewModelScope.launch {
            val nextPaid = !debt.isPaid
            repository.setDebtPaid(debt.id, nextPaid)
            _statusMessage.value = if (nextPaid) {
                "تم تسديد دين ${debt.customerName}"
            } else {
                "تمت إعادة فتح دين ${debt.customerName}"
            }
        }
    }

    fun deleteDebt(debt: DebtEntity) {
        viewModelScope.launch {
            repository.deleteDebt(debt.id)
            _statusMessage.value = "تم حذف سجل الدين"
        }
    }

    fun dismissSaleBanner() {
        _lastSaleResult.value = null
    }

    fun dismissStatusMessage() {
        _statusMessage.value = null
    }
}
