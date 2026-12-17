package com.example

import com.example.data.local.DebtEntity
import com.example.data.local.DebtPaymentEntity
import com.example.data.local.InvoiceEntity
import com.example.data.local.InvoiceItemEntity
import com.example.data.local.InvoiceWithItems
import com.example.data.local.ProductEntity
import com.example.data.local.SaleEntity
import com.example.data.local.SupplierDebtEntity
import com.example.data.local.SupplierEntity
import com.example.data.local.SupplierPaymentEntity
import com.example.data.model.AppTab
import com.example.data.model.DebtPaymentMethod
import com.example.data.model.ProductCategory
import com.example.data.model.StorePinConfig
import com.example.data.model.UserRole
import com.example.data.repository.DebtPaymentResult
import com.example.data.repository.InvoiceCartRequestItem
import com.example.data.repository.InvoiceResult
import com.example.data.repository.SaleResult
import com.example.data.repository.StoreDataSource
import com.example.data.repository.SupplierPaymentResult
import com.example.ui.StoreViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.atomic.AtomicLong

@OptIn(ExperimentalCoroutinesApi::class)
class SharedInventoryRoleSwitchTest {

    private val testDispatcher = UnconfinedTestDispatcher()
    private lateinit var fakeDataSource: FakeSharedStoreDataSource
    private lateinit var viewModel: StoreViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        fakeDataSource = FakeSharedStoreDataSource()
        viewModel = StoreViewModel(
            repository = fakeDataSource,
            currentUserId = "shared-store-uid-1",
            imageStorage = null,
            isOnlineFlow = MutableStateFlow(true),
            pinSessionStorage = null
        )
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `manager adds pen, cashier sees same product and sells it, manager sees deducted stock and cashier sale`() = runTest {
        // 1. Manager logs in with PIN 1111
        val managerRole = viewModel.loginWithPin("1111")
        assertEquals(UserRole.MANAGER, managerRole)
        assertEquals(UserRole.MANAGER, viewModel.activeRole.value)

        // 2. Manager adds product "قلم" to shared store inventory
        viewModel.saveProduct(
            existingProduct = null,
            name = "قلم",
            category = ProductCategory.STATIONERY,
            wholesalePrice = 100.0,
            retailPrice = 150.0,
            stockQuantity = 10,
            barcode = "6290000001111",
            pickedPhotoUri = null,
            removeExistingPhoto = false,
            packSize = 5,
            packPrice = 700.0
        )

        val managerProducts = viewModel.uiState.value.allProducts
        assertEquals(1, managerProducts.size)
        val pen = managerProducts.first()
        assertEquals("قلم", pen.name)
        assertEquals(10, pen.stockQuantity)

        // 3. Switch role on same device & account: logout PIN -> Cashier logs in with PIN 2222
        viewModel.logoutPinSession()
        assertNull(viewModel.activeRole.value)

        val cashierRole = viewModel.loginWithPin("2222")
        assertEquals(UserRole.CASHIER, cashierRole)
        assertEquals(UserRole.CASHIER, viewModel.activeRole.value)
        assertEquals(AppTab.SALES, viewModel.selectedTab.value)
        assertEquals(listOf(AppTab.SALES, AppTab.DEBTS), cashierRole?.allowedTabs)
        assertFalse(cashierRole!!.canDeleteRecords)
        assertFalse(cashierRole.canManageInventory)

        // 4. Cashier MUST immediately see the exact same shared product "قلم" with stock = 10
        val cashierProducts = viewModel.uiState.value.allProducts
        assertEquals(1, cashierProducts.size)
        assertEquals("قلم", cashierProducts.first().name)
        assertEquals(10, cashierProducts.first().stockQuantity)

        // 5. Cashier adds 1 unit of "قلم" to invoice cart and completes cash sale
        assertTrue(viewModel.addToCart(cashierProducts.first()))
        assertEquals(1, viewModel.uiState.value.cartTotalUnits)
        assertEquals(150.0, viewModel.uiState.value.cartTotalAmount, 0.01)

        viewModel.submitCartInvoice(
            customerName = "",
            recordAsDebt = false,
            dueDateMillis = null,
            notes = "بيع من شاشة الكاشير"
        )

        // Cashier immediately sees deducted stock = 9 and empty cart
        assertEquals(9, viewModel.uiState.value.allProducts.first().stockQuantity)
        assertTrue(viewModel.uiState.value.cartLines.isEmpty())

        // 6. Switch back to Manager (PIN 1111)
        viewModel.logoutPinSession()
        assertEquals(UserRole.MANAGER, viewModel.loginWithPin("1111"))

        val managerAfterSale = viewModel.uiState.value
        assertEquals(1, managerAfterSale.totalProductsCount)
        assertEquals(1, managerAfterSale.allProducts.size)
        assertEquals(1, managerAfterSale.filteredProducts.size)
        assertEquals("قلم", managerAfterSale.allProducts.first().name)
        assertEquals(9, managerAfterSale.allProducts.first().stockQuantity)
        assertEquals(1, managerAfterSale.allSales.size)
        assertEquals(1, managerAfterSale.invoices.size)

        val recordedSale = managerAfterSale.allSales.first()
        assertEquals("قلم", recordedSale.productName)
        assertEquals(1, recordedSale.quantitySold)
        assertEquals(150.0, recordedSale.totalAmount, 0.01)
        assertEquals(50.0, recordedSale.totalProfit, 0.01)
        assertEquals("الكاشير", recordedSale.cashierName)
        assertEquals("الكاشير", managerAfterSale.invoices.first().invoice.cashierName)
        assertEquals(50.0, managerAfterSale.totalRealizedProfit, 0.01)

        // 7. Switch to Cashier (PIN 2222) a SECOND time and assert Cashier sees the EXACT same stock (9) as Manager
        viewModel.logoutPinSession()
        assertEquals(UserRole.CASHIER, viewModel.loginWithPin("2222"))
        assertEquals(AppTab.SALES, viewModel.selectedTab.value)
        val cashierSecondVisit = viewModel.uiState.value
        assertEquals(1, cashierSecondVisit.totalProductsCount)
        assertEquals(1, cashierSecondVisit.allProducts.size)
        assertEquals("قلم", cashierSecondVisit.allProducts.first().name)
        assertEquals(9, cashierSecondVisit.allProducts.first().stockQuantity)
    }

    @Test
    fun `legacy migration copies missing products to unified path without duplicating existing ones`() = runTest {
        // Unified store already has "قلم"
        fakeDataSource.saveProduct(
            ProductEntity(
                name = "قلم",
                category = ProductCategory.STATIONERY.storageKey,
                wholesalePrice = 100.0,
                retailPrice = 150.0,
                stockQuantity = 10,
                barcode = "6290000001111"
            )
        )

        val legacyItems = listOf(
            // Duplicate of existing unified item -> MUST NOT be duplicated
            ProductEntity(
                id = 1L,
                name = "قلم",
                category = ProductCategory.STATIONERY.storageKey,
                wholesalePrice = 100.0,
                retailPrice = 150.0,
                stockQuantity = 10,
                barcode = "6290000001111"
            ),
            // New legacy item -> MUST be copied to unified path
            ProductEntity(
                id = 2L,
                name = "دفتر 100 ورقة",
                category = ProductCategory.STATIONERY.storageKey,
                wholesalePrice = 200.0,
                retailPrice = 300.0,
                stockQuantity = 15,
                barcode = "6290000009999"
            )
        )

        val migratedVm = StoreViewModel(
            repository = fakeDataSource,
            currentUserId = "shared-store-uid-1",
            imageStorage = null,
            isOnlineFlow = MutableStateFlow(true),
            pinSessionStorage = null,
            legacyLocalProductsProvider = { legacyItems }
        )

        // Both Manager and Cashier see exactly 2 unified products (no duplicate "قلم")
        migratedVm.loginWithPin("1111")
        assertEquals(2, migratedVm.uiState.value.totalProductsCount)
        assertEquals(setOf("قلم", "دفتر 100 ورقة"), migratedVm.uiState.value.allProducts.map { it.name }.toSet())

        // Running migration a second time creates 0 duplicates
        val secondRun = fakeDataSource.migrateLegacyProductsIfNeeded(legacyItems)
        assertEquals(0, secondRun.getOrThrow())
        assertEquals(2, migratedVm.uiState.value.totalProductsCount)

        migratedVm.logoutPinSession()
        migratedVm.loginWithPin("2222")
        assertEquals(2, migratedVm.uiState.value.allProducts.size)
        assertEquals(setOf("قلم", "دفتر 100 ورقة"), migratedVm.uiState.value.allProducts.map { it.name }.toSet())
    }

    @Test
    fun `pack sale deducts packSize base units and enforces stock limit`() = runTest {
        viewModel.loginWithPin("1111")
        viewModel.saveProduct(
            existingProduct = null,
            name = "قلم",
            category = ProductCategory.STATIONERY,
            wholesalePrice = 100.0,
            retailPrice = 150.0,
            stockQuantity = 7,
            barcode = "6290000002222",
            pickedPhotoUri = null,
            removeExistingPhoto = false,
            packSize = 5,
            packPrice = 700.0
        )

        viewModel.logoutPinSession()
        viewModel.loginWithPin("2222")

        val pen = viewModel.uiState.value.allProducts.single()
        assertTrue(viewModel.addToCart(pen))

        // Switch cart line to pack mode (1 pack = 5 units, 700 ر.ي)
        viewModel.toggleCartItemPackMode(pen.id, toPack = true)
        val packLine = viewModel.uiState.value.cartLines.single()
        assertTrue(packLine.isPack)
        assertEquals(1, packLine.quantity)
        assertEquals(5, packLine.totalBaseUnits)
        assertEquals(700.0, packLine.lineTotal, 0.01)

        // Adding a 2nd pack requires 10 units > 7 available -> MUST be blocked with clear stock message
        val addedSecondPack = viewModel.addToCart(pen)
        assertFalse(addedSecondPack)
        assertEquals("الكمية المتوفرة 7 فقط", viewModel.statusMessage.value)

        // Complete sale of 1 pack -> stock drops from 7 to 2
        viewModel.submitCartInvoice(
            customerName = "",
            recordAsDebt = false,
            dueDateMillis = null,
            notes = ""
        )

        val updatedPen = viewModel.uiState.value.allProducts.single()
        assertEquals(2, updatedPen.stockQuantity)
        val sale = viewModel.uiState.value.allSales.single()
        assertEquals(5, sale.quantitySold)
        assertEquals(700.0, sale.totalAmount, 0.01)
        assertEquals(200.0, sale.totalProfit, 0.01)
    }

    @Test
    fun `inventory role 3333 sees exact same shared products and search filter resets on role switch`() = runTest {
        viewModel.loginWithPin("1111")
        viewModel.saveProduct(
            existingProduct = null,
            name = "قلم",
            category = ProductCategory.STATIONERY,
            wholesalePrice = 50.0,
            retailPrice = 80.0,
            stockQuantity = 20,
            barcode = "112233",
            pickedPhotoUri = null,
            removeExistingPhoto = false
        )
        // Manager leaves a non-matching search query active before switching roles
        viewModel.updateSearchQuery("غير موجود")
        assertTrue(viewModel.uiState.value.filteredProducts.isEmpty())

        // Switch to Inventory role (3333)
        viewModel.logoutPinSession()
        val inventoryRole = viewModel.loginWithPin("3333")
        assertEquals(UserRole.INVENTORY, inventoryRole)
        assertEquals("", viewModel.uiState.value.searchQuery)
        assertEquals(1, viewModel.uiState.value.allProducts.size)
        assertEquals(1, viewModel.uiState.value.filteredProducts.size)
        assertEquals("قلم", viewModel.uiState.value.filteredProducts.single().name)
    }

    private class FakeSharedStoreDataSource : StoreDataSource {
        private val idGen = AtomicLong(100L)

        private val _hasPendingWrites = MutableStateFlow(false)
        override val hasPendingWrites: StateFlow<Boolean> = _hasPendingWrites.asStateFlow()

        private val _products = MutableStateFlow<List<ProductEntity>>(emptyList())
        override val products: Flow<List<ProductEntity>> = _products.asStateFlow()

        private val _sales = MutableStateFlow<List<SaleEntity>>(emptyList())
        override val allSales: Flow<List<SaleEntity>> = _sales.asStateFlow()

        private val _invoices = MutableStateFlow<List<InvoiceWithItems>>(emptyList())
        override val invoicesWithItems: Flow<List<InvoiceWithItems>> = _invoices.asStateFlow()

        private val _debts = MutableStateFlow<List<DebtEntity>>(emptyList())
        override val debts: Flow<List<DebtEntity>> = _debts.asStateFlow()

        private val _debtPayments = MutableStateFlow<List<DebtPaymentEntity>>(emptyList())
        override val debtPayments: Flow<List<DebtPaymentEntity>> = _debtPayments.asStateFlow()

        private val _suppliers = MutableStateFlow<List<SupplierEntity>>(emptyList())
        override val suppliersList: Flow<List<SupplierEntity>> = _suppliers.asStateFlow()

        private val _supplierDebts = MutableStateFlow<List<SupplierDebtEntity>>(emptyList())
        override val supplierDebtsList: Flow<List<SupplierDebtEntity>> = _supplierDebts.asStateFlow()

        private val _supplierPayments = MutableStateFlow<List<SupplierPaymentEntity>>(emptyList())
        override val supplierPaymentsList: Flow<List<SupplierPaymentEntity>> = _supplierPayments.asStateFlow()

        private val _pinConfig = MutableStateFlow<StorePinConfig?>(StorePinConfig())
        override val pinConfigFlow: Flow<StorePinConfig?> = _pinConfig.asStateFlow()

        override suspend fun saveProduct(product: ProductEntity, previousImagePath: String?): Result<Unit> {
            val isNew = product.id == 0L
            val saved = if (isNew) {
                product.copy(id = idGen.incrementAndGet(), updatedAt = System.currentTimeMillis())
            } else {
                product.copy(updatedAt = System.currentTimeMillis())
            }
            val list = _products.value.toMutableList()
            val idx = list.indexOfFirst { it.id == saved.id }
            if (idx >= 0) list[idx] = saved else list.add(0, saved)
            _products.value = list
            return Result.success(Unit)
        }

        override suspend fun deleteProduct(product: ProductEntity): Result<Unit> {
            _products.value = _products.value.filterNot { it.id == product.id }
            return Result.success(Unit)
        }

        override suspend fun sellProduct(
            productId: Long,
            quantitySold: Int,
            debtCustomerName: String?,
            debtDueDateMillis: Long?,
            cashierName: String
        ): Result<SaleResult> {
            val product = _products.value.firstOrNull { it.id == productId }
                ?: return Result.failure(IllegalArgumentException("الصنف غير موجود"))
            if (quantitySold > product.stockQuantity) {
                return Result.failure(IllegalStateException("الكمية المتوفرة ${product.stockQuantity} فقط"))
            }
            val remaining = product.stockQuantity - quantitySold
            _products.value = _products.value.map {
                if (it.id == productId) it.copy(stockQuantity = remaining) else it
            }
            val totalAmount = product.retailPrice * quantitySold
            val profit = (product.retailPrice - product.wholesalePrice) * quantitySold
            val sale = SaleEntity(
                id = idGen.incrementAndGet(),
                productId = product.id,
                productName = product.name,
                quantitySold = quantitySold,
                unitWholesalePrice = product.wholesalePrice,
                unitRetailPrice = product.retailPrice,
                totalAmount = totalAmount,
                totalProfit = profit,
                cashierName = cashierName
            )
            _sales.value = listOf(sale) + _sales.value
            return Result.success(
                SaleResult(
                    productName = product.name,
                    quantitySold = quantitySold,
                    totalAmount = totalAmount,
                    saleProfit = profit,
                    remainingStock = remaining,
                    addedAsDebt = !debtCustomerName.isNullOrBlank()
                )
            )
        }

        override suspend fun recordInvoice(
            items: List<InvoiceCartRequestItem>,
            discount: Double,
            customerName: String,
            recordAsDebt: Boolean,
            debtDueDateMillis: Long?,
            notes: String,
            cashierName: String
        ): Result<InvoiceResult> {
            val currentProducts = _products.value.associateBy { it.id }.toMutableMap()
            val invoiceId = idGen.incrementAndGet()
            val invoiceNumber = "INV-$invoiceId"
            val newSales = mutableListOf<SaleEntity>()
            val newItems = mutableListOf<InvoiceItemEntity>()
            var subtotal = 0.0
            var grossProfit = 0.0
            var totalItemCount = 0

            for (req in items) {
                val product = currentProducts[req.productId]
                    ?: return Result.failure(IllegalArgumentException("أحد الأصناف غير موجود"))
                val usePack = req.isPack && product.packSize > 1
                val unitsToDeduct = if (usePack) req.quantity * product.packSize else req.quantity
                if (unitsToDeduct > product.stockQuantity) {
                    return Result.failure(
                        IllegalStateException("الكمية المتوفرة من \"${product.name}\" (${product.stockQuantity}) لا تكفي")
                    )
                }
                val lineUnitPrice = if (usePack) product.effectivePackPrice else product.retailPrice
                val lineTotal = lineUnitPrice * req.quantity
                val lineCost = product.wholesalePrice * unitsToDeduct
                val lineProfit = lineTotal - lineCost
                val effectiveUnitRetail = if (unitsToDeduct > 0) lineTotal / unitsToDeduct else product.retailPrice

                currentProducts[product.id] = product.copy(stockQuantity = product.stockQuantity - unitsToDeduct)
                subtotal += lineTotal
                grossProfit += lineProfit
                totalItemCount += req.quantity

                newItems += InvoiceItemEntity(
                    id = idGen.incrementAndGet(),
                    invoiceId = invoiceId,
                    productId = product.id,
                    productName = if (usePack) "${product.name} (باكت ×${product.packSize})" else product.name,
                    quantity = req.quantity,
                    unitWholesalePrice = if (usePack) product.wholesalePrice * product.packSize else product.wholesalePrice,
                    unitRetailPrice = lineUnitPrice,
                    lineTotal = lineTotal,
                    lineProfit = lineProfit
                )
                newSales += SaleEntity(
                    id = idGen.incrementAndGet(),
                    productId = product.id,
                    productName = product.name,
                    quantitySold = unitsToDeduct,
                    unitWholesalePrice = product.wholesalePrice,
                    unitRetailPrice = effectiveUnitRetail,
                    totalAmount = lineTotal,
                    totalProfit = lineProfit,
                    cashierName = cashierName
                )
            }

            val totalAmount = (subtotal - discount).coerceAtLeast(0.0)
            val totalProfit = grossProfit - discount
            _products.value = currentProducts.values.toList()
            _sales.value = newSales + _sales.value

            val invoiceEntity = InvoiceEntity(
                id = invoiceId,
                invoiceNumber = invoiceNumber,
                customerName = customerName,
                paymentMethod = if (recordAsDebt) "DEBT" else "CASH",
                subtotal = subtotal,
                discount = discount,
                totalAmount = totalAmount,
                totalProfit = totalProfit,
                itemCount = totalItemCount,
                cashierName = cashierName,
                notes = notes
            )
            _invoices.value = listOf(InvoiceWithItems(invoice = invoiceEntity, items = newItems)) + _invoices.value

            if (recordAsDebt && customerName.isNotBlank()) {
                _debts.value = listOf(
                    DebtEntity(
                        id = idGen.incrementAndGet(),
                        customerName = customerName,
                        amount = totalAmount,
                        dueDateMillis = debtDueDateMillis ?: System.currentTimeMillis(),
                        notes = notes
                    )
                ) + _debts.value
            }

            return Result.success(
                InvoiceResult(
                    invoiceId = invoiceId,
                    invoiceNumber = invoiceNumber,
                    totalAmount = totalAmount,
                    totalProfit = totalProfit,
                    itemCount = totalItemCount,
                    addedAsDebt = recordAsDebt
                )
            )
        }

        override suspend fun deleteInvoice(invoiceId: Long): Result<Unit> {
            _invoices.value = _invoices.value.filterNot { it.invoice.id == invoiceId }
            return Result.success(Unit)
        }

        override suspend fun saveDebt(debt: DebtEntity): Result<Unit> = Result.success(Unit)

        override suspend fun recordDebtPayment(
            debtId: Long,
            amountPaid: Double,
            method: DebtPaymentMethod,
            referenceNumber: String,
            notes: String
        ): Result<DebtPaymentResult> = Result.failure(UnsupportedOperationException())

        override suspend fun deleteDebtPayment(paymentId: Long): Result<Unit> = Result.success(Unit)
        override suspend fun setDebtPaid(debtId: Long, isPaid: Boolean): Result<Unit> = Result.success(Unit)
        override suspend fun deleteDebt(debtId: Long): Result<Unit> = Result.success(Unit)
        override suspend fun saveSupplier(supplier: SupplierEntity): Result<Long> = Result.success(idGen.incrementAndGet())
        override suspend fun deleteSupplier(supplierId: Long): Result<Unit> = Result.success(Unit)
        override suspend fun saveSupplierDebt(debt: SupplierDebtEntity): Result<Long> = Result.success(idGen.incrementAndGet())
        override suspend fun deleteSupplierDebt(debtId: Long): Result<Unit> = Result.success(Unit)

        override suspend fun recordSupplierPayment(
            supplierDebtId: Long,
            amountPaid: Double,
            method: DebtPaymentMethod,
            referenceNumber: String,
            notes: String
        ): Result<SupplierPaymentResult> = Result.failure(UnsupportedOperationException())

        override suspend fun deleteSupplierPayment(paymentId: Long): Result<Unit> = Result.success(Unit)

        override suspend fun savePinConfig(config: StorePinConfig): Result<Unit> {
            _pinConfig.value = config
            return Result.success(Unit)
        }

        override suspend fun refreshProductsFromServer(): Result<List<ProductEntity>> =
            Result.success(_products.value)

        override suspend fun migrateLegacyProductsIfNeeded(legacyProducts: List<ProductEntity>): Result<Int> {
            val existingNames = _products.value.map { it.name.trim().lowercase() }.toMutableSet()
            val existingBarcodes = _products.value
                .map { it.barcode.trim().lowercase() }
                .filter { it.isNotEmpty() }
                .toMutableSet()
            var count = 0
            for (legacy in legacyProducts) {
                val normName = legacy.name.trim().lowercase()
                val normBarcode = legacy.barcode.trim().lowercase()
                if (normName.isEmpty()) continue
                if (normName in existingNames || (normBarcode.isNotEmpty() && normBarcode in existingBarcodes)) {
                    continue
                }
                saveProduct(legacy.copy(id = 0L))
                existingNames.add(normName)
                if (normBarcode.isNotEmpty()) existingBarcodes.add(normBarcode)
                count++
            }
            return Result.success(count)
        }
    }
}
