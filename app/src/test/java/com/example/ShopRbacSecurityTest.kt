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
import com.example.data.model.DevicePinLockGateway
import com.example.data.model.DevicePinValidator
import com.example.data.model.ProductCategory
import com.example.data.model.ShopSession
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
import kotlinx.coroutines.flow.map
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
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicLong

@OptIn(ExperimentalCoroutinesApi::class)
class ShopRbacSecurityTest {

    private val testDispatcher = UnconfinedTestDispatcher()
    private lateinit var sharedBackend: FakeShopBackend

    private val managerSession = ShopSession(
        shopId = "manager-uid-1",
        shopName = "متجر المصنعة",
        role = UserRole.MANAGER,
        userId = "manager-uid-1",
        email = "zainmuteea@gmail.com",
        displayName = "المدير"
    )

    private val cashierSession = ShopSession(
        shopId = "manager-uid-1",
        shopName = "متجر المصنعة",
        role = UserRole.CASHIER,
        userId = "cashier-uid-2",
        email = "cashier1@example.com",
        displayName = "أحمد الكاشير"
    )

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        sharedBackend = FakeShopBackend()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `separate manager and cashier accounts share exact shop inventory while cashier sees zero wholesale costs or profits`() = runTest {
        val managerPinLock = InMemoryDevicePinLock()
        val cashierPinLock = InMemoryDevicePinLock()

        val managerVm = StoreViewModel(
            repository = sharedBackend.forRole(UserRole.MANAGER),
            shopSession = managerSession,
            imageStorage = null,
            isOnlineFlow = MutableStateFlow(true),
            devicePinLock = managerPinLock
        )

        val cashierVm = StoreViewModel(
            repository = sharedBackend.forRole(UserRole.CASHIER),
            shopSession = cashierSession,
            imageStorage = null,
            isOnlineFlow = MutableStateFlow(true),
            devicePinLock = cashierPinLock
        )

        // Manager adds "قلم" with wholesalePrice = 100, retailPrice = 150, stock = 10
        managerVm.saveProduct(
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

        // Manager sees wholesale cost & expected profit
        val managerProduct = managerVm.uiState.value.allProducts.single()
        assertEquals("قلم", managerProduct.name)
        assertEquals(10, managerProduct.stockQuantity)
        assertEquals(100.0, managerProduct.wholesalePrice, 0.01)
        assertEquals(500.0, managerVm.uiState.value.totalExpectedProfit, 0.01)

        // Cashier immediately sees the EXACT same shared product & quantity, with ZERO wholesale/profit exposure
        val cashierProduct = cashierVm.uiState.value.allProducts.single()
        assertEquals("قلم", cashierProduct.name)
        assertEquals(10, cashierProduct.stockQuantity)
        assertEquals(150.0, cashierProduct.retailPrice, 0.01)
        assertEquals(0.0, cashierProduct.wholesalePrice, 0.01)
        assertEquals(0.0, cashierVm.uiState.value.totalExpectedProfit, 0.01)
        assertEquals(0.0, cashierVm.uiState.value.totalStockValue, 0.01)
        assertEquals(0.0, cashierVm.uiState.value.totalRealizedProfit, 0.01)
        assertTrue(cashierVm.uiState.value.allSales.isEmpty())

        // Cashier completes cash sale of 2 units
        assertTrue(cashierVm.addToCart(cashierProduct))
        assertTrue(cashierVm.addToCart(cashierProduct))
        cashierVm.submitCartInvoice(
            customerName = "",
            recordAsDebt = false,
            dueDateMillis = null,
            notes = "بيع كاشير"
        )

        // Both Cashier and Manager see stock deducted to 8 immediately
        assertEquals(8, cashierVm.uiState.value.allProducts.single().stockQuantity)
        assertEquals(8, managerVm.uiState.value.allProducts.single().stockQuantity)

        // Cashier STILL sees zero profits & empty sales ledger
        assertEquals(0.0, cashierVm.uiState.value.totalRealizedProfit, 0.01)
        assertTrue(cashierVm.uiState.value.allSales.isEmpty())

        // Manager sees the Cashier's sale with accurate realized profit (2 * (150 - 100) = 100)
        val recordedSale = managerVm.uiState.value.allSales.single()
        assertEquals("قلم", recordedSale.productName)
        assertEquals(2, recordedSale.quantitySold)
        assertEquals(300.0, recordedSale.totalAmount, 0.01)
        assertEquals(100.0, recordedSale.totalProfit, 0.01)
        assertEquals(100.0, managerVm.uiState.value.totalRealizedProfit, 0.01)
        assertTrue(recordedSale.cashierName.contains("الكاشير"))
    }

    @Test
    fun `local device PIN rejects default weak pins and NEVER escalates cashier to manager`() = runTest {
        val cashierPinLock = InMemoryDevicePinLock()
        val cashierVm = StoreViewModel(
            repository = sharedBackend.forRole(UserRole.CASHIER),
            shopSession = cashierSession,
            imageStorage = null,
            isOnlineFlow = MutableStateFlow(true),
            devicePinLock = cashierPinLock
        )

        assertTrue(cashierVm.needsPinSetup.value)
        assertFalse(cashierVm.isDeviceUnlocked.value)

        // Weak/default PINs MUST be rejected
        assertNotNull(cashierVm.setupPersonalPin("1111"))
        assertNotNull(cashierVm.setupPersonalPin("2222"))
        assertNotNull(cashierVm.setupPersonalPin("3333"))
        assertNotNull(cashierVm.setupPersonalPin("0000"))
        assertNotNull(cashierVm.setupPersonalPin("1234"))
        assertTrue(cashierVm.needsPinSetup.value)

        // Custom strong PIN succeeds and unlocks device
        assertNull(cashierVm.setupPersonalPin("5937"))
        assertFalse(cashierVm.needsPinSetup.value)
        assertTrue(cashierVm.isDeviceUnlocked.value)

        // Lock device & attempt typing old manager PIN "1111"
        cashierVm.lockDevice()
        assertFalse(cashierVm.isDeviceUnlocked.value)
        assertFalse(cashierVm.unlockWithPersonalPin("1111"))
        assertFalse(cashierVm.isDeviceUnlocked.value)

        // Unlock with own PIN -> role remains strictly CASHIER, cannot switch to INVENTORY/PROFIT_TABLE/AI_ASSISTANT
        assertTrue(cashierVm.unlockWithPersonalPin("5937"))
        assertTrue(cashierVm.isDeviceUnlocked.value)
        assertEquals(UserRole.CASHIER, cashierVm.activeRole)
        assertEquals(listOf(AppTab.SALES, AppTab.DEBTS), cashierVm.activeRole.allowedTabs)

        cashierVm.selectTab(AppTab.INVENTORY)
        assertEquals(AppTab.SALES, cashierVm.selectedTab.value)
        cashierVm.selectTab(AppTab.PROFIT_TABLE)
        assertEquals(AppTab.SALES, cashierVm.selectedTab.value)
        cashierVm.selectTab(AppTab.AI_ASSISTANT)
        assertEquals(AppTab.SALES, cashierVm.selectedTab.value)
    }

    @Test
    fun `cashier is strictly blocked from adding products, editing prices, deleting records, or managing suppliers`() = runTest {
        val managerVm = StoreViewModel(
            repository = sharedBackend.forRole(UserRole.MANAGER),
            shopSession = managerSession,
            imageStorage = null,
            isOnlineFlow = MutableStateFlow(true),
            devicePinLock = null
        )
        val cashierVm = StoreViewModel(
            repository = sharedBackend.forRole(UserRole.CASHIER),
            shopSession = cashierSession,
            imageStorage = null,
            isOnlineFlow = MutableStateFlow(true),
            devicePinLock = null
        )

        managerVm.saveProduct(
            existingProduct = null,
            name = "دفتر",
            category = ProductCategory.STATIONERY,
            wholesalePrice = 200.0,
            retailPrice = 300.0,
            stockQuantity = 12,
            barcode = "555",
            pickedPhotoUri = null,
            removeExistingPhoto = false
        )
        val existing = managerVm.uiState.value.allProducts.single()

        // Cashier tries to edit price or delete product -> blocked
        cashierVm.saveProduct(
            existingProduct = existing,
            name = "دفتر",
            category = ProductCategory.STATIONERY,
            wholesalePrice = 1.0,
            retailPrice = 1.0,
            stockQuantity = 999,
            barcode = "555",
            pickedPhotoUri = null,
            removeExistingPhoto = false
        )
        cashierVm.deleteProduct(existing)
        cashierVm.saveSupplier(null, "مورد وهمي", "777", "قرطاسية", "")

        // Product remains untouched in shared inventory
        val after = managerVm.uiState.value.allProducts.single()
        assertEquals(300.0, after.retailPrice, 0.01)
        assertEquals(200.0, after.wholesalePrice, 0.01)
        assertEquals(12, after.stockQuantity)
        assertTrue(managerVm.uiState.value.suppliersWithDebts.isEmpty())
    }

    @Test
    fun `legacy migration copies missing products once without duplicates or deletion`() = runTest {
        val managerRepo = sharedBackend.forRole(UserRole.MANAGER)
        managerRepo.saveProduct(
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
            ProductEntity(
                id = 1L,
                name = "قلم",
                category = ProductCategory.STATIONERY.storageKey,
                wholesalePrice = 100.0,
                retailPrice = 150.0,
                stockQuantity = 10,
                barcode = "6290000001111"
            ),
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

        val managerVm = StoreViewModel(
            repository = managerRepo,
            shopSession = managerSession,
            imageStorage = null,
            isOnlineFlow = MutableStateFlow(true),
            devicePinLock = null,
            legacyLocalProductsProvider = { legacyItems }
        )
        val cashierVm = StoreViewModel(
            repository = sharedBackend.forRole(UserRole.CASHIER),
            shopSession = cashierSession,
            imageStorage = null,
            isOnlineFlow = MutableStateFlow(true),
            devicePinLock = null
        )

        assertEquals(2, managerVm.uiState.value.totalProductsCount)
        assertEquals(2, cashierVm.uiState.value.totalProductsCount)
        assertEquals(setOf("قلم", "دفتر 100 ورقة"), cashierVm.uiState.value.allProducts.map { it.name }.toSet())

        // Second migration pass adds 0 duplicates
        assertEquals(0, managerRepo.migrateLegacyProductsIfNeeded(legacyItems).getOrThrow())
        assertEquals(2, managerVm.uiState.value.totalProductsCount)
    }

    @Test
    fun `five-step E2E unified shopId flow with filter reset, cashier sale, and cold app reopen`() = runTest {
        assertEquals(managerSession.shopId, cashierSession.shopId)

        val testProductName = "منتج اختبار 2026-12-17"

        // Step 1: Manager logs in (even with stuck search/category filter), opens Inventory, adds new product qty=10
        val managerVm1 = StoreViewModel(
            repository = sharedBackend.forRole(UserRole.MANAGER),
            shopSession = managerSession,
            imageStorage = null,
            isOnlineFlow = MutableStateFlow(true),
            devicePinLock = null
        )
        managerVm1.updateSearchQuery("فلتر قديم عالق")
        managerVm1.selectCategoryFilter(com.example.data.model.CategoryFilter.ELECTRONICS)
        managerVm1.selectTab(AppTab.INVENTORY)
        assertEquals("", managerVm1.uiState.value.searchQuery)
        assertEquals(com.example.data.model.CategoryFilter.ALL, managerVm1.uiState.value.selectedFilter)

        managerVm1.saveProduct(
            existingProduct = null,
            name = testProductName,
            category = ProductCategory.STATIONERY,
            wholesalePrice = 100.0,
            retailPrice = 150.0,
            stockQuantity = 10,
            barcode = "20261217",
            pickedPhotoUri = null,
            removeExistingPhoto = false
        )
        val addedByManager = managerVm1.uiState.value.filteredProducts.single()
        assertEquals(testProductName, addedByManager.name)
        assertEquals(10, addedByManager.stockQuantity)

        // Step 2: Sign out Manager and sign in Cashier on exact same shopId -> product appears immediately with qty=10
        val cashierVm1 = StoreViewModel(
            repository = sharedBackend.forRole(UserRole.CASHIER),
            shopSession = cashierSession,
            imageStorage = null,
            isOnlineFlow = MutableStateFlow(true),
            devicePinLock = null
        )
        assertEquals(managerSession.shopId, cashierVm1.shopSession.shopId)
        val seenByCashier = cashierVm1.uiState.value.allProducts.single()
        assertEquals(testProductName, seenByCashier.name)
        assertEquals(10, seenByCashier.stockQuantity)
        assertEquals(0.0, seenByCashier.wholesalePrice, 0.01)

        // Step 3: Cashier sells 1 unit
        assertTrue(cashierVm1.addToCart(seenByCashier))
        cashierVm1.submitCartInvoice(
            customerName = "",
            recordAsDebt = false,
            dueDateMillis = null,
            notes = "اختبار بيع وحدة"
        )
        assertEquals(9, cashierVm1.uiState.value.allProducts.single().stockQuantity)

        // Step 4: Return to Manager -> stock decremented by 1 (9) and sale + realized profit appear
        assertEquals(9, managerVm1.uiState.value.allProducts.single().stockQuantity)
        val saleRecord = managerVm1.uiState.value.allSales.single()
        assertEquals(testProductName, saleRecord.productName)
        assertEquals(1, saleRecord.quantitySold)
        assertEquals(150.0, saleRecord.totalAmount, 0.01)
        assertEquals(50.0, saleRecord.totalProfit, 0.01)

        // Step 5: Cold app close & reopen -> brand-new ViewModel instances for BOTH Manager and Cashier
        val coldManagerVm = StoreViewModel(
            repository = sharedBackend.forRole(UserRole.MANAGER),
            shopSession = managerSession,
            imageStorage = null,
            isOnlineFlow = MutableStateFlow(true),
            devicePinLock = null
        )
        val coldCashierVm = StoreViewModel(
            repository = sharedBackend.forRole(UserRole.CASHIER),
            shopSession = cashierSession,
            imageStorage = null,
            isOnlineFlow = MutableStateFlow(true),
            devicePinLock = null
        )

        assertEquals(testProductName, coldManagerVm.uiState.value.filteredProducts.single().name)
        assertEquals(9, coldManagerVm.uiState.value.filteredProducts.single().stockQuantity)
        assertEquals(50.0, coldManagerVm.uiState.value.totalRealizedProfit, 0.01)

        assertEquals(testProductName, coldCashierVm.uiState.value.allProducts.single().name)
        assertEquals(9, coldCashierVm.uiState.value.allProducts.single().stockQuantity)
        assertEquals(0.0, coldCashierVm.uiState.value.totalRealizedProfit, 0.01)
    }

    private class InMemoryDevicePinLock : DevicePinLockGateway {
        private val salts = mutableMapOf<String, String>()
        private val hashes = mutableMapOf<String, String>()
        private val unlocked = mutableMapOf<String, Boolean>()

        override fun hasPin(userId: String): Boolean = !hashes[userId].isNullOrBlank()

        override fun setupPin(userId: String, newPin: String): String? {
            val err = DevicePinValidator.validateNewPin(newPin)
            if (err != null) return err
            val salt = DevicePinValidator.generateSalt()
            salts[userId] = salt
            hashes[userId] = DevicePinValidator.hashPin(newPin, salt)
            unlocked[userId] = true
            return null
        }

        override fun verifyPin(userId: String, enteredPin: String): Boolean {
            val salt = salts[userId] ?: return false
            val expected = hashes[userId] ?: return false
            val candidate = DevicePinValidator.hashPin(enteredPin, salt)
            val ok = MessageDigest.isEqual(expected.toByteArray(), candidate.toByteArray())
            if (ok) unlocked[userId] = true
            return ok
        }

        override fun changePin(userId: String, currentPin: String, newPin: String): String? {
            if (!verifyPin(userId, currentPin)) return "رمز القفل الحالي غير صحيح"
            return setupPin(userId, newPin)
        }

        override fun isUnlocked(userId: String): Boolean = hasPin(userId) && unlocked[userId] == true
        override fun setUnlocked(userId: String, unlocked: Boolean) { this.unlocked[userId] = unlocked }
        override fun clearUnlock(userId: String) { unlocked[userId] = false }
    }

    /**
     * Simulates the real Firestore split between:
     * - shops/{shopId}/products (shared, no wholesalePrice)
     * - shops/{shopId}/product_costs (manager-only wholesalePrice)
     * - shops/{shopId}/sales (manager-only read, enriched with product_costs)
     */
    private class FakeShopBackend {
        private val idGen = AtomicLong(100L)
        private val _products = MutableStateFlow<List<ProductEntity>>(emptyList())
        private val _costs = MutableStateFlow<Map<Long, Double>>(emptyMap())
        private val _sales = MutableStateFlow<List<SaleEntity>>(emptyList())
        private val _invoices = MutableStateFlow<List<InvoiceWithItems>>(emptyList())
        private val _debts = MutableStateFlow<List<DebtEntity>>(emptyList())
        private val _debtPayments = MutableStateFlow<List<DebtPaymentEntity>>(emptyList())
        private val _suppliers = MutableStateFlow<List<SupplierEntity>>(emptyList())
        private val _supplierDebts = MutableStateFlow<List<SupplierDebtEntity>>(emptyList())
        private val _supplierPayments = MutableStateFlow<List<SupplierPaymentEntity>>(emptyList())

        fun forRole(role: UserRole): StoreDataSource = object : StoreDataSource {
            override val hasPendingWrites: StateFlow<Boolean> = MutableStateFlow(false)

            override val products: Flow<List<ProductEntity>> = _products.map { list ->
                if (role.canViewProfits) {
                    val costsMap = _costs.value
                    list.map { it.copy(wholesalePrice = costsMap[it.id] ?: 0.0) }
                } else {
                    list.map { it.copy(wholesalePrice = 0.0) }
                }
            }

            override val allSales: Flow<List<SaleEntity>> =
                if (role.canViewProfits) {
                    _sales.map { salesList ->
                        val costsMap = _costs.value
                        salesList.map { sale ->
                            val cost = if (sale.unitWholesalePrice > 0.0) sale.unitWholesalePrice
                            else costsMap[sale.productId] ?: 0.0
                            val profit = sale.totalAmount - (cost * sale.quantitySold)
                            sale.copy(unitWholesalePrice = cost, totalProfit = profit)
                        }
                    }
                } else {
                    MutableStateFlow(emptyList())
                }

            override val invoicesWithItems: Flow<List<InvoiceWithItems>> = _invoices.asStateFlow()
            override val debts: Flow<List<DebtEntity>> = _debts.asStateFlow()
            override val debtPayments: Flow<List<DebtPaymentEntity>> = _debtPayments.asStateFlow()
            override val suppliersList: Flow<List<SupplierEntity>> =
                if (role.canManageSuppliers) _suppliers.asStateFlow() else MutableStateFlow(emptyList())
            override val supplierDebtsList: Flow<List<SupplierDebtEntity>> =
                if (role.canManageSuppliers) _supplierDebts.asStateFlow() else MutableStateFlow(emptyList())
            override val supplierPaymentsList: Flow<List<SupplierPaymentEntity>> =
                if (role.canManageSuppliers) _supplierPayments.asStateFlow() else MutableStateFlow(emptyList())

            override suspend fun saveProduct(product: ProductEntity, previousImagePath: String?): Result<Unit> {
                if (!role.canManageInventory) return Result.failure(SecurityException("denied"))
                val id = if (product.id == 0L) idGen.incrementAndGet() else product.id
                val publicProduct = product.copy(id = id, wholesalePrice = 0.0)
                val list = _products.value.toMutableList()
                val idx = list.indexOfFirst { it.id == id }
                if (idx >= 0) list[idx] = publicProduct else list.add(0, publicProduct)
                _costs.value = _costs.value + (id to product.wholesalePrice)
                _products.value = list
                return Result.success(Unit)
            }

            override suspend fun deleteProduct(product: ProductEntity): Result<Unit> {
                if (!role.canDeleteRecords) return Result.failure(SecurityException("denied"))
                _products.value = _products.value.filterNot { it.id == product.id }
                _costs.value = _costs.value - product.id
                return Result.success(Unit)
            }

            override suspend fun sellProduct(
                productId: Long,
                quantitySold: Int,
                debtCustomerName: String?,
                debtDueDateMillis: Long?,
                cashierName: String
            ): Result<SaleResult> = Result.failure(UnsupportedOperationException())

            override suspend fun recordInvoice(
                items: List<InvoiceCartRequestItem>,
                discount: Double,
                customerName: String,
                recordAsDebt: Boolean,
                debtDueDateMillis: Long?,
                notes: String,
                cashierName: String
            ): Result<InvoiceResult> {
                val map = _products.value.associateBy { it.id }.toMutableMap()
                val invoiceId = idGen.incrementAndGet()
                val newSales = mutableListOf<SaleEntity>()
                val newItems = mutableListOf<InvoiceItemEntity>()
                var subtotal = 0.0
                var count = 0

                for (req in items) {
                    val p = map[req.productId] ?: return Result.failure(IllegalArgumentException("missing"))
                    val units = if (req.isPack && p.packSize > 1) req.quantity * p.packSize else req.quantity
                    if (units > p.stockQuantity) return Result.failure(IllegalStateException("insufficient"))
                    val linePrice = if (req.isPack && p.packSize > 1) p.effectivePackPrice else p.retailPrice
                    val lineTotal = linePrice * req.quantity
                    map[p.id] = p.copy(stockQuantity = p.stockQuantity - units)
                    subtotal += lineTotal
                    count += req.quantity
                    newItems += InvoiceItemEntity(
                        id = idGen.incrementAndGet(),
                        invoiceId = invoiceId,
                        productId = p.id,
                        productName = p.name,
                        quantity = req.quantity,
                        unitWholesalePrice = 0.0,
                        unitRetailPrice = linePrice,
                        lineTotal = lineTotal,
                        lineProfit = 0.0
                    )
                    // Cashier writes unitWholesalePrice = 0.0 (Manager enriches from product_costs)
                    val unitCost = if (role.canViewProfits) (_costs.value[p.id] ?: 0.0) else 0.0
                    val lineProfit = if (role.canViewProfits) lineTotal - (unitCost * units) else 0.0
                    newSales += SaleEntity(
                        id = idGen.incrementAndGet(),
                        productId = p.id,
                        productName = p.name,
                        quantitySold = units,
                        unitWholesalePrice = unitCost,
                        unitRetailPrice = lineTotal / units,
                        totalAmount = lineTotal,
                        totalProfit = lineProfit,
                        cashierName = cashierName
                    )
                }

                val totalAmount = (subtotal - discount).coerceAtLeast(0.0)
                _products.value = map.values.toList()
                _sales.value = newSales + _sales.value
                _invoices.value = listOf(
                    InvoiceWithItems(
                        invoice = InvoiceEntity(
                            id = invoiceId,
                            invoiceNumber = "INV-$invoiceId",
                            customerName = customerName,
                            paymentMethod = if (recordAsDebt) "DEBT" else "CASH",
                            subtotal = subtotal,
                            discount = discount,
                            totalAmount = totalAmount,
                            totalProfit = 0.0,
                            itemCount = count,
                            cashierName = cashierName,
                            notes = notes
                        ),
                        items = newItems
                    )
                ) + _invoices.value

                return Result.success(
                    InvoiceResult(
                        invoiceId = invoiceId,
                        invoiceNumber = "INV-$invoiceId",
                        totalAmount = totalAmount,
                        totalProfit = 0.0,
                        itemCount = count,
                        addedAsDebt = recordAsDebt
                    )
                )
            }

            override suspend fun deleteInvoice(invoiceId: Long): Result<Unit> =
                if (role.canDeleteRecords) Result.success(Unit) else Result.failure(SecurityException("denied"))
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
            override suspend fun refreshProductsFromServer(): Result<List<ProductEntity>> = Result.success(_products.value)
            override suspend fun migrateLegacyProductsIfNeeded(legacyProducts: List<ProductEntity>): Result<Int> {
                if (!role.canManageInventory) return Result.success(0)
                val existingNames = _products.value.map { it.name.trim().lowercase() }.toMutableSet()
                var added = 0
                for (item in legacyProducts) {
                    val norm = item.name.trim().lowercase()
                    if (norm.isNotEmpty() && norm !in existingNames) {
                        saveProduct(item.copy(id = 0L))
                        existingNames.add(norm)
                        added++
                    }
                }
                return Result.success(added)
            }
        }
    }
}
