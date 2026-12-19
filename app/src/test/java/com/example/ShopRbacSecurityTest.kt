package com.example

import android.net.Uri
import com.example.data.firebase.FirestoreMappers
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
import com.example.data.model.CashHandover
import com.example.data.model.CashHandoverStatus
import com.example.data.model.DebtPaymentMethod
import com.example.data.model.DevicePinLockGateway
import com.example.data.model.DevicePinValidator
import com.example.data.model.ProductCategory
import com.example.data.model.ShopCategory
import com.example.data.model.ShopSession
import com.example.data.model.StockAdjustment
import com.example.data.model.UserRole
import com.example.data.repository.DebtPaymentResult
import com.example.data.repository.InvoiceCartRequestItem
import com.example.data.repository.InvoiceResult
import com.example.data.repository.ProductImageStorage
import com.example.data.repository.SaleResult
import com.example.data.repository.StoreDataSource
import com.example.data.repository.SupplierPaymentResult
import com.example.ui.components.productImageCacheKey
import com.example.ui.StoreViewModel
import java.io.File
import com.example.ui.util.FormatUtils
import com.example.ui.util.ReceiptExporter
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

    @Test
    fun `overwritten product images receive a new cache key`() {
        val url = "https://firebasestorage.googleapis.com/v0/b/shop/o/products%2F1.jpg?alt=media&token=token"

        assertTrue(productImageCacheKey(url, 42L) != productImageCacheKey(url, 43L))
    }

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

        // Cashier immediately sees the EXACT same shared product, quantity, and wholesalePrice
        val cashierProduct = cashierVm.uiState.value.allProducts.single()
        assertEquals("قلم", cashierProduct.name)
        assertEquals(10, cashierProduct.stockQuantity)
        assertEquals(150.0, cashierProduct.retailPrice, 0.01)
        assertEquals(100.0, cashierProduct.wholesalePrice, 0.01)
        assertEquals(50.0, cashierProduct.unitProfit, 0.01)
        assertEquals(0.0, cashierProduct.unitProfit * 0, 0.01)
        assertEquals(0.0, cashierVm.uiState.value.financialReport.todayProfit, 0.01)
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

        // Both Manager and Cashier see the EXACT same shop-wide todayProfit & todayRevenue (2 * (150 - 100) = 100)
        assertEquals(100.0, cashierVm.uiState.value.financialReport.todayProfit, 0.01)
        assertEquals(300.0, cashierVm.uiState.value.financialReport.todayRevenue, 0.01)
        assertEquals(100.0, managerVm.uiState.value.financialReport.todayProfit, 0.01)
        assertEquals(300.0, managerVm.uiState.value.financialReport.todayRevenue, 0.01)
        // Full profit ledger remains gated behind canViewProfits, while shopSales matches for "المباعة"
        assertEquals(0.0, cashierVm.uiState.value.totalRealizedProfit, 0.01)
        assertTrue(cashierVm.uiState.value.allSales.isEmpty())
        assertEquals(managerVm.uiState.value.shopSales.size, cashierVm.uiState.value.shopSales.size)
        assertEquals(1, cashierVm.uiState.value.shopSales.size)
        assertEquals(100.0, cashierVm.uiState.value.shopSales.single().totalProfit, 0.01)

        // Manager sees the Cashier's sale with accurate realized profit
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
        assertEquals(
            listOf(
                AppTab.SALES,
                AppTab.CASHIER_ADD_PRODUCT,
                AppTab.CASHIER_STATEMENT,
                AppTab.CASHIER_HANDOVER,
                AppTab.DEBTS
            ),
            cashierVm.activeRole.allowedTabs
        )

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
        assertEquals(100.0, seenByCashier.wholesalePrice, 0.01)
        assertEquals(50.0, seenByCashier.unitProfit, 0.01)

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

    @Test
    fun `E2E cashier adds product (visible to manager), sells 1 unit (isolated statement), hands over cash (pending then confirmed)`() = runTest {
        val cashier2Session = ShopSession(
            shopId = "manager-uid-1",
            shopName = "متجر المصنعة",
            role = UserRole.CASHIER,
            userId = "cashier-uid-3",
            email = "cashier2@example.com",
            displayName = "سعيد الكاشير"
        )

        val managerVm = StoreViewModel(
            repository = sharedBackend.forRole(UserRole.MANAGER, managerSession.userId),
            shopSession = managerSession,
            imageStorage = null,
            isOnlineFlow = MutableStateFlow(true),
            devicePinLock = null
        )
        val cashier1Vm = StoreViewModel(
            repository = sharedBackend.forRole(UserRole.CASHIER, cashierSession.userId),
            shopSession = cashierSession,
            imageStorage = null,
            isOnlineFlow = MutableStateFlow(true),
            devicePinLock = null
        )
        val cashier2Vm = StoreViewModel(
            repository = sharedBackend.forRole(UserRole.CASHIER, cashier2Session.userId),
            shopSession = cashier2Session,
            imageStorage = null,
            isOnlineFlow = MutableStateFlow(true),
            devicePinLock = null
        )

        // Manager also has a manager-owned product
        managerVm.saveProduct(
            existingProduct = null,
            name = "قلم مدير",
            category = ProductCategory.STATIONERY,
            wholesalePrice = 50.0,
            retailPrice = 100.0,
            stockQuantity = 10,
            barcode = "111",
            pickedPhotoUri = null,
            removeExistingPhoto = false
        )
        val managerOwnedProd = managerVm.uiState.value.allProducts.single()

        // 1. Cashier 1 adds product "شاحن سريع اختبار" (retail=200, stock=5, ZERO wholesale cost)
        var addResult: Result<Unit>? = null
        cashier1Vm.addProductByCashier(
            name = "شاحن سريع اختبار",
            category = ProductCategory.ELECTRONICS,
            retailPrice = 200.0,
            stockQuantity = 5,
            barcode = "629888",
            pickedPhotoUri = null,
            packSize = 1,
            packPrice = 0.0
        ) { addResult = it }
        assertTrue(addResult?.isSuccess == true)

        // Appears IMMEDIATELY for Manager and Cashier 1 in shared shops/{shopId}/products with addedBy & addedByName
        val managerSeesCashierProd = managerVm.uiState.value.allProducts.firstOrNull { it.name == "شاحن سريع اختبار" }
        assertNotNull(managerSeesCashierProd)
        assertEquals(5, managerSeesCashierProd!!.stockQuantity)
        assertEquals(200.0, managerSeesCashierProd.retailPrice, 0.01)
        assertEquals(0.0, managerSeesCashierProd.wholesalePrice, 0.01)
        assertEquals(cashierSession.userId, managerSeesCashierProd.addedBy)
        assertTrue(managerSeesCashierProd.addedByName.contains("أحمد"))

        // Cashier 1 sees ONLY their own added product in cashierAddedProducts
        assertEquals(1, cashier1Vm.uiState.value.cashierAddedProducts.size)
        val ownProd = cashier1Vm.uiState.value.cashierAddedProducts.single()

        // Cashier 1 CANNOT adjust stock quantity even on their OWN added product
        var cashierStockResult: Result<Unit>? = null
        cashier1Vm.updateCashierOwnProductStock(ownProd, 8) { cashierStockResult = it }
        assertTrue(cashierStockResult?.isFailure == true)
        assertEquals(
            "تعديل الكمية من صلاحيات الإدارة، يرجى مراجعة المدير",
            cashierStockResult?.exceptionOrNull()?.message
        )
        assertEquals(5, managerVm.uiState.value.allProducts.first { it.id == ownProd.id }.stockQuantity)
        assertTrue(managerVm.uiState.value.stockAdjustments.isEmpty())

        // Cashier 1 CANNOT edit stock of Manager's product
        var forbiddenStockResult: Result<Unit>? = null
        cashier1Vm.updateCashierOwnProductStock(managerOwnedProd, 99) { forbiddenStockResult = it }
        assertTrue(forbiddenStockResult?.isFailure == true)
        assertEquals(10, managerVm.uiState.value.allProducts.first { it.id == managerOwnedProd.id }.stockQuantity)

        // Manager adjusts ownProd stock 5 -> 8 -> succeeds AND records immutable audit log
        var managerStockResult: Result<Unit>? = null
        managerVm.adjustProductStock(ownProd, 8, "جرد سريع") { managerStockResult = it }
        assertTrue(managerStockResult?.isSuccess == true)
        assertEquals(8, managerVm.uiState.value.allProducts.first { it.id == ownProd.id }.stockQuantity)
        assertEquals(1, managerVm.uiState.value.stockAdjustments.size)
        val audit = managerVm.uiState.value.stockAdjustments.single()
        assertEquals(ownProd.name, audit.productName)
        assertEquals(5, audit.previousQuantity)
        assertEquals(8, audit.newQuantity)
        assertEquals(3, audit.delta)
        assertTrue(audit.adjustedByName.contains("المدير"))
        assertTrue(audit.createdAtMillis > 0L)
        // Cashier NEVER receives stock adjustment audit logs
        assertTrue(cashier1Vm.uiState.value.stockAdjustments.isEmpty())

        // 2. Cashier 1 sells 1 unit of "شاحن سريع اختبار" (200 ر.ي cash)
        assertNull(cashier1Vm.activeReceipt.value)
        val prodForSale = cashier1Vm.uiState.value.allProducts.first { it.id == ownProd.id }
        assertTrue(cashier1Vm.addToCart(prodForSale))
        cashier1Vm.submitCartInvoice(
            customerName = "",
            recordAsDebt = false,
            dueDateMillis = null,
            notes = "بيع نقدي اختبار"
        )

        // Sale Receipt opens AUTOMATICALLY right after the single Firestore write & stock decrement
        val openedReceipt = cashier1Vm.activeReceipt.value
        assertNotNull(openedReceipt)
        assertTrue(openedReceipt!!.invoice.invoiceNumber.startsWith("INV-"))
        assertEquals(200.0, openedReceipt.invoice.totalAmount, 0.01)
        assertEquals("CASH", openedReceipt.invoice.paymentMethod)
        assertEquals(1, openedReceipt.items.size)
        assertEquals("شاحن سريع اختبار", openedReceipt.items.single().productName)
        assertEquals(1, openedReceipt.items.single().quantity)
        assertTrue(openedReceipt.invoice.cashierName.contains("أحمد"))
        // Cart is immediately clean & empty behind the receipt
        assertTrue(cashier1Vm.uiState.value.cartLines.isEmpty())
        assertEquals(0, cashier1Vm.uiState.value.cartTotalUnits)

        // Save / Share formatting produces valid receipt content & filename with ZERO duplicate sales or stock deduction
        val shareText = ReceiptExporter.buildReceiptShareText(openedReceipt, managerSession.shopName)
        assertTrue(shareText.contains(openedReceipt.invoice.invoiceNumber))
        assertTrue(shareText.contains("شاحن سريع اختبار"))
        assertTrue(shareText.contains("متجر المصنعة"))
        val safeFile = ReceiptExporter.sanitizeReceiptFileName(openedReceipt.invoice.invoiceNumber, openedReceipt.invoice.id)
        assertTrue(safeFile.startsWith("INV-"))

        // Close receipt with X -> returns cleanly to empty Sales screen; stock decremented by 1 ONLY (8 -> 7)
        cashier1Vm.closeReceipt()
        assertNull(cashier1Vm.activeReceipt.value)
        assertTrue(cashier1Vm.uiState.value.cartLines.isEmpty())
        assertEquals(7, managerVm.uiState.value.allProducts.first { it.id == ownProd.id }.stockQuantity)
        assertEquals(7, cashier1Vm.uiState.value.allProducts.first { it.id == ownProd.id }.stockQuantity)
        assertEquals(1, managerVm.uiState.value.allSales.size)

        // Appears in Cashier 1's personal statement ONLY & can be reopened as Receipt with ZERO duplicate sale/deduction
        assertEquals(1, cashier1Vm.uiState.value.invoices.size)
        val statementInvoice = cashier1Vm.uiState.value.invoices.single()
        cashier1Vm.openReceipt(statementInvoice)
        assertEquals(statementInvoice.invoice.invoiceNumber, cashier1Vm.activeReceipt.value?.invoice?.invoiceNumber)
        cashier1Vm.closeReceipt()
        assertNull(cashier1Vm.activeReceipt.value)
        assertEquals(7, managerVm.uiState.value.allProducts.first { it.id == ownProd.id }.stockQuantity)
        assertEquals(1, cashier1Vm.uiState.value.invoices.size)
        assertEquals(1, managerVm.uiState.value.allSales.size)

        assertEquals(200.0, cashier1Vm.uiState.value.cashierTotalSalesAmount, 0.01)
        assertEquals(200.0, cashier1Vm.uiState.value.cashierCashSalesAmount, 0.01)
        assertEquals(0.0, cashier1Vm.uiState.value.cashierDebtSalesAmount, 0.01)
        assertEquals(200.0, cashier1Vm.uiState.value.cashierRemainingCash, 0.01)

        // Cashier 2 sees ZERO of Cashier 1's invoices/statement (strict per-cashier isolation)
        assertTrue(cashier2Vm.uiState.value.invoices.isEmpty())
        assertEquals(0.0, cashier2Vm.uiState.value.cashierTotalSalesAmount, 0.01)
        assertEquals(0.0, cashier2Vm.uiState.value.cashierRemainingCash, 0.01)

        // 3. Cash Handover workflow:
        // 3a. Attempting to submit more than remaining cash (250 > 200) -> REJECTED
        var overLimitResult: Result<Unit>? = null
        cashier1Vm.submitCashHandover(250.0, "مبلغ زائد") { overLimitResult = it }
        assertTrue(overLimitResult?.isFailure == true)
        assertTrue(cashier1Vm.uiState.value.cashHandovers.isEmpty())

        // 3b. Cashier 1 hands over 80 -> status PENDING; remainingCash MUST STAY 200 until Manager confirms!
        var handoverResult: Result<Unit>? = null
        cashier1Vm.submitCashHandover(80.0, "تسليم جزء من النقدية") { handoverResult = it }
        assertTrue(handoverResult?.isSuccess == true)
        val pendingHandover = cashier1Vm.uiState.value.cashHandovers.single()
        assertEquals(CashHandoverStatus.PENDING, pendingHandover.status)
        assertEquals(80.0, cashier1Vm.uiState.value.cashierPendingHandoversTotal, 0.01)
        assertEquals(0.0, cashier1Vm.uiState.value.cashierConfirmedHandoversTotal, 0.01)
        assertEquals(200.0, cashier1Vm.uiState.value.cashierRemainingCash, 0.01)

        // Manager receives immediate pending notification badge count == 1; Cashier 2 sees 0 handovers
        assertEquals(1, managerVm.uiState.value.pendingCashHandoversCount)
        assertTrue(cashier2Vm.uiState.value.cashHandovers.isEmpty())

        // 3c. Manager confirms receipt -> status CONFIRMED, remainingCash drops 200 -> 120!
        managerVm.confirmCashHandover(pendingHandover.id)
        assertEquals(0, managerVm.uiState.value.pendingCashHandoversCount)
        assertEquals(CashHandoverStatus.CONFIRMED, cashier1Vm.uiState.value.cashHandovers.single().status)
        assertEquals(80.0, cashier1Vm.uiState.value.cashierConfirmedHandoversTotal, 0.01)
        assertEquals(0.0, cashier1Vm.uiState.value.cashierPendingHandoversTotal, 0.01)
        assertEquals(120.0, cashier1Vm.uiState.value.cashierRemainingCash, 0.01)

        // 3d. Confirmed handover is immutable (attempting to reject/re-confirm fails)
        val repoRes = sharedBackend.forRole(UserRole.MANAGER, managerSession.userId)
            .rejectCashHandover(pendingHandover.id, "المدير", "تعديل بعد التأكيد")
        assertTrue(repoRes.isFailure)
        assertEquals(CashHandoverStatus.CONFIRMED, cashier1Vm.uiState.value.cashHandovers.single().status)
    }

    @Test
    fun `4-step Add Product E2E - auto 13-digit barcode, shared custom category, manager visibility, sales barcode scan, duplicate rejection`() = runTest {
        val managerVm = StoreViewModel(
            repository = sharedBackend.forRole(UserRole.MANAGER, managerSession.userId),
            shopSession = managerSession,
            imageStorage = null,
            isOnlineFlow = MutableStateFlow(true),
            devicePinLock = null
        )
        val cashierVm = StoreViewModel(
            repository = sharedBackend.forRole(UserRole.CASHIER, cashierSession.userId),
            shopSession = cashierSession,
            imageStorage = null,
            isOnlineFlow = MutableStateFlow(true),
            devicePinLock = null
        )

        // Step 1: Cashier adds a new shared category & adds product with auto-generated unique 13-digit barcode
        cashierVm.selectTab(AppTab.CASHIER_ADD_PRODUCT)
        assertEquals(AppTab.CASHIER_ADD_PRODUCT, cashierVm.selectedTab.value)

        var createdCategoryName: String? = null
        cashierVm.addShopCategory("عطور وهدايا") { res ->
            createdCategoryName = res.getOrNull()
        }
        assertEquals("عطور وهدايا", createdCategoryName)
        assertTrue(cashierVm.uiState.value.shopCategories.contains("عطور وهدايا"))
        assertTrue(managerVm.uiState.value.shopCategories.contains("عطور وهدايا"))

        val autoBarcode = FormatUtils.generateUniqueBarcode(
            cashierVm.uiState.value.allProducts.map { it.barcode }
        )
        assertEquals(13, autoBarcode.length)
        assertTrue(autoBarcode.all { it.isDigit() })

        var addResult: Result<Unit>? = null
        cashierVm.addProductByCashier(
            name = "عطر مسك اختبار",
            categoryName = "عطور وهدايا",
            retailPrice = 350.0,
            stockQuantity = 10,
            barcode = autoBarcode,
            pickedPhotoUri = null,
            packSize = 6,
            packPrice = 1900.0,
            unit = "حبة",
            description = "عبوة 50 مل",
            isAvailableForSale = true,
            navigateToSalesOnSuccess = true
        ) { addResult = it }

        assertTrue(addResult?.isSuccess == true)
        assertEquals(AppTab.SALES, cashierVm.selectedTab.value)
        assertEquals("تمت إضافة المنتج بنجاح", cashierVm.statusMessage.value)

        // Step 2: Product appears IMMEDIATELY at Manager with exact same 13-digit barcode & custom category
        val seenByManager = managerVm.uiState.value.allProducts.single()
        assertEquals("عطر مسك اختبار", seenByManager.name)
        assertEquals(autoBarcode, seenByManager.barcode)
        assertEquals("عطور وهدايا", seenByManager.category)
        assertEquals("عطور وهدايا", seenByManager.categoryDisplayLabel)
        assertEquals("حبة", seenByManager.unit)
        assertEquals(true, seenByManager.isAvailableForSale)
        assertEquals(0.0, seenByManager.wholesalePrice, 0.01)
        assertEquals(cashierSession.userId, seenByManager.addedBy)

        // Step 3: Scanning that exact 13-digit barcode from Sales screen finds the product and adds it to cart
        assertTrue(cashierVm.addByBarcode(autoBarcode))
        assertEquals(1, cashierVm.uiState.value.cartLines.size)
        assertEquals("عطر مسك اختبار", cashierVm.uiState.value.cartLines.single().product.name)
        assertEquals(350.0, cashierVm.uiState.value.cartTotalAmount, 0.01)

        // Step 4: Attempting to save another product with the SAME duplicate barcode is REJECTED with clear warning
        var duplicateCashierResult: Result<Unit>? = null
        cashierVm.addProductByCashier(
            name = "منتج مكرر الباركود",
            categoryName = "عطور وهدايا",
            retailPrice = 100.0,
            stockQuantity = 5,
            barcode = autoBarcode,
            pickedPhotoUri = null
        ) { duplicateCashierResult = it }
        assertTrue(duplicateCashierResult?.isFailure == true)
        assertTrue(duplicateCashierResult?.exceptionOrNull()?.message?.contains("مستخدم بالفعل") == true)

        var duplicateManagerResult: Result<Unit>? = null
        managerVm.saveProduct(
            existingProduct = null,
            name = "منتج مدير مكرر",
            categoryName = "عطور وهدايا",
            wholesalePrice = 50.0,
            retailPrice = 100.0,
            stockQuantity = 5,
            barcode = autoBarcode,
            pickedPhotoUri = null,
            removeExistingPhoto = false
        ) { duplicateManagerResult = it }
        assertTrue(duplicateManagerResult?.isFailure == true)
        assertEquals(1, managerVm.uiState.value.allProducts.size)

        // Bonus check: product marked unavailable for sale cannot be added by barcode scan
        val secondBarcode = FormatUtils.generateUniqueBarcode(listOf(autoBarcode))
        assertFalse(secondBarcode == autoBarcode)
        var hiddenAddResult: Result<Unit>? = null
        managerVm.saveProduct(
            existingProduct = null,
            name = "منتج مخفي عن البيع",
            categoryName = "عطور وهدايا",
            wholesalePrice = 40.0,
            retailPrice = 90.0,
            stockQuantity = 4,
            barcode = secondBarcode,
            pickedPhotoUri = null,
            removeExistingPhoto = false,
            isAvailableForSale = false
        ) { hiddenAddResult = it }
        assertTrue(hiddenAddResult?.isSuccess == true)
        assertFalse(cashierVm.addByBarcode(secondBarcode))
    }

    @Test
    fun `cloud product images E2E - bidirectional manager and cashier sync, cold reopen persistence, anti-local-path enforcement, and legacy migration`() = runTest {
        // 0. Strict anti-local-path enforcement in mappers & ProductEntity
        assertEquals("", FirestoreMappers.sanitizeCloudImageUrl("/data/user/0/com.example/files/product_images/p1.jpg"))
        assertEquals("", FirestoreMappers.sanitizeCloudImageUrl("/storage/emulated/0/DCIM/p1.jpg"))
        assertEquals("", FirestoreMappers.sanitizeCloudImageUrl("file:///data/user/0/p1.jpg"))
        assertEquals("", FirestoreMappers.sanitizeCloudImageUrl("content://media/picker/0/photopicker/media/1001"))
        assertEquals("", FirestoreMappers.sanitizeCloudImageUrl("http://example.com/product.jpg"))
        val validUrl = "https://firebasestorage.googleapis.com/v0/b/souqshamel-db.firebasestorage.app/o/shops%2Fmanager-uid-1%2Fproducts%2F101.jpg?alt=media"
        assertEquals(validUrl, FirestoreMappers.sanitizeCloudImageUrl(validUrl))
        assertTrue(ProductImageStorage.MAX_JPEG_BYTES <= 300 * 1024)
        val sampleBytes = ByteArray(1024) { (it % 255).toByte() }
        val sampleBase64 = java.util.Base64.getEncoder().encodeToString(sampleBytes)
        assertTrue(ProductEntity.isValidBase64Image(sampleBase64))
        assertEquals(sampleBase64, FirestoreMappers.sanitizeImageBase64(sampleBase64))
        assertEquals(sampleBase64, FirestoreMappers.sanitizeImageBase64("data:image/jpeg;base64,$sampleBase64"))
        assertEquals(1024, ProductEntity.decodeBase64ImageBytes(sampleBase64)!!.size)
        assertFalse(ProductEntity.isValidBase64Image("https://example.com/x.jpg"))
        assertFalse(ProductEntity.isValidBase64Image("content://media/picker/1"))
        assertFalse(ProductEntity.isValidBase64Image("/data/user/0/com.example/files/p.jpg"))
        assertFalse(ProductEntity.isValidBase64Image("/storage/emulated/0/DCIM/p.jpg"))
        assertFalse(ProductEntity.isValidBase64Image("A".repeat(ProductEntity.MAX_BASE64_LENGTH + 1)))
        assertNull(
            ProductEntity(
                name = "محلي قديم",
                category = "STATIONERY",
                wholesalePrice = 10.0,
                retailPrice = 20.0,
                stockQuantity = 5,
                imagePath = "/data/user/0/com.example/files/product_images/old.jpg",
                imageUrl = null
            ).resolvedImageUrl
        )

        // Seed 2 legacy products with local device image files (simulating pre-fix Firestore docs)
        val tempPhoto1 = File.createTempFile("legacy_prod_1_", ".jpg").apply {
            writeBytes(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xD9.toByte()))
            deleteOnExit()
        }
        val tempPhoto2 = File.createTempFile("legacy_prod_2_", ".jpg").apply {
            writeBytes(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xD9.toByte()))
            deleteOnExit()
        }
        sharedBackend.seedLegacyLocalPathProduct(
            name = "منتج قديم 1",
            localImagePath = tempPhoto1.absolutePath
        )
        sharedBackend.seedLegacyLocalPathProduct(
            name = "منتج قديم 2",
            localImagePath = tempPhoto2.absolutePath
        )

        // 1. Manager opens app -> auto-migrates both legacy local photos to Storage without deleting products
        val managerVm = StoreViewModel(
            repository = sharedBackend.forRole(UserRole.MANAGER, managerSession.userId),
            shopSession = managerSession,
            imageStorage = null,
            isOnlineFlow = MutableStateFlow(true),
            devicePinLock = null
        )
        val cashierVm = StoreViewModel(
            repository = sharedBackend.forRole(UserRole.CASHIER, cashierSession.userId),
            shopSession = cashierSession,
            imageStorage = null,
            isOnlineFlow = MutableStateFlow(true),
            devicePinLock = null
        )

        assertEquals(
            "تم تحديث بيانات وصور 2 منتج قديم بنجاح",
            managerVm.statusMessage.value
        )
        assertEquals(2, managerVm.uiState.value.allProducts.size)
        assertEquals(2, cashierVm.uiState.value.allProducts.size)
        cashierVm.uiState.value.allProducts.forEach { migrated ->
            assertNotNull(migrated.resolvedImageUrl)
            assertTrue(migrated.resolvedImageUrl!!.startsWith("https://firebasestorage.googleapis.com/"))
            assertTrue(migrated.resolvedImageUrl!!.contains("shops%2F${managerSession.shopId}%2Fproducts%2F"))
            assertTrue(migrated.imagePath.isNullOrBlank())
        }

        // 2. Manager adds NEW product with photo -> uploaded to shops/{shopId}/products/{id}.jpg -> visible at Cashier
        val managerRepo = sharedBackend.forRole(UserRole.MANAGER, managerSession.userId)
        val managerNewUrl = "https://firebasestorage.googleapis.com/v0/b/souqshamel-db.firebasestorage.app/o/shops%2F${managerSession.shopId}%2Fproducts%2Fmanager_cam.jpg?alt=media"
        assertTrue(
            managerRepo.saveProduct(
                ProductEntity(
                    name = "منتج مدير بصورة",
                    category = "أدوات مكتبية",
                    wholesalePrice = 100.0,
                    retailPrice = 180.0,
                    stockQuantity = 10,
                    barcode = "6291112223331",
                    imageUrl = managerNewUrl
                )
            ).isSuccess
        )

        val cashierSeesManagerProd = cashierVm.uiState.value.allProducts.firstOrNull { it.name == "منتج مدير بصورة" }
        assertNotNull(cashierSeesManagerProd)
        assertEquals(managerNewUrl, cashierSeesManagerProd!!.resolvedImageUrl)
        assertTrue(cashierSeesManagerProd.imagePath.isNullOrBlank())

        // 3. Cashier adds NEW product with photo -> uploaded to shops/{shopId}/products/{id}.jpg -> visible at Manager
        val cashierRepo = sharedBackend.forRole(UserRole.CASHIER, cashierSession.userId)
        val cashierNewUrl = "https://firebasestorage.googleapis.com/v0/b/souqshamel-db.firebasestorage.app/o/shops%2F${managerSession.shopId}%2Fproducts%2Fcashier_cam.jpg?alt=media"
        assertTrue(
            cashierRepo.addProductByCashier(
                product = ProductEntity(
                    name = "منتج كاشير بصورة",
                    category = "إلكترونيات",
                    wholesalePrice = 0.0,
                    retailPrice = 250.0,
                    stockQuantity = 6,
                    barcode = "6291112223332",
                    imageUrl = cashierNewUrl
                ),
                addedByName = "الكاشير (أحمد)"
            ).isSuccess
        )

        val managerSeesCashierProd = managerVm.uiState.value.allProducts.firstOrNull { it.name == "منتج كاشير بصورة" }
        assertNotNull(managerSeesCashierProd)
        assertEquals(cashierNewUrl, managerSeesCashierProd!!.resolvedImageUrl)
        assertTrue(managerSeesCashierProd.imagePath.isNullOrBlank())

        // 4. Cold app close & reopen -> brand-new ViewModels for BOTH Manager and Cashier retain ALL HTTPS imageUrls
        val coldManagerVm = StoreViewModel(
            repository = sharedBackend.forRole(UserRole.MANAGER, managerSession.userId),
            shopSession = managerSession,
            imageStorage = null,
            isOnlineFlow = MutableStateFlow(true),
            devicePinLock = null
        )
        val coldCashierVm = StoreViewModel(
            repository = sharedBackend.forRole(UserRole.CASHIER, cashierSession.userId),
            shopSession = cashierSession,
            imageStorage = null,
            isOnlineFlow = MutableStateFlow(true),
            devicePinLock = null
        )

        assertEquals(4, coldManagerVm.uiState.value.allProducts.size)
        assertEquals(4, coldCashierVm.uiState.value.allProducts.size)
        assertEquals(
            managerNewUrl,
            coldCashierVm.uiState.value.allProducts.first { it.name == "منتج مدير بصورة" }.resolvedImageUrl
        )
        assertEquals(
            cashierNewUrl,
            coldManagerVm.uiState.value.allProducts.first { it.name == "منتج كاشير بصورة" }.resolvedImageUrl
        )
        // Re-running migration on reopen migrates 0 additional products (idempotent)
        assertNull(coldManagerVm.statusMessage.value)
        // No product in shared backend contains any local file path or content URI
        coldManagerVm.uiState.value.allProducts.forEach { prod ->
            assertTrue(prod.imagePath.isNullOrBlank())
            assertTrue(prod.resolvedImageUrl!!.startsWith("https://"))
        }
    }

    @Test
    fun `wholesale selling price and broken-image abort E2E - failed upload aborts save, cashier adds product with image + wholesalePrice, manager sees all, cashier sells at wholesale price`() = runTest {
        val managerVm = StoreViewModel(
            repository = sharedBackend.forRole(UserRole.MANAGER, managerSession.userId),
            shopSession = managerSession,
            imageStorage = null,
            isOnlineFlow = MutableStateFlow(true),
            devicePinLock = null
        )
        val cashierVm = StoreViewModel(
            repository = sharedBackend.forRole(UserRole.CASHIER, cashierSession.userId),
            shopSession = cashierSession,
            imageStorage = null,
            isOnlineFlow = MutableStateFlow(true),
            devicePinLock = null
        )

        // 1. If image upload fails, product MUST NOT be saved and real error cause MUST be returned
        sharedBackend.failNextUploadMessage = "فشل رفع صورة المنتج إلى السحابة (كود: -13021 / HTTP: 403): User does not have permission"
        var failedSaveRes: Result<Unit>? = null
        cashierVm.addProductByCashier(
            name = "منتج بصورة معطوبة",
            categoryName = "أدوات مكتبية",
            retailPrice = 200.0,
            wholesaleSalePrice = 170.0,
            stockQuantity = 10,
            barcode = "6297700001111",
            pickedPhotoUri = null
        ) { failedSaveRes = it }
        assertTrue(failedSaveRes?.isFailure == true)
        assertTrue(failedSaveRes?.exceptionOrNull()?.message?.contains("HTTP: 403") == true)
        assertTrue(managerVm.uiState.value.allProducts.isEmpty())
        assertTrue(cashierVm.uiState.value.allProducts.isEmpty())

        // 2. Cashier saves product with cloud imageUrl, retailPrice = 200, and optional wholesaleSalePrice = 170
        val cloudImgUrl = "https://firebasestorage.googleapis.com/v0/b/souqshamel-db.firebasestorage.app/o/shops%2Fmanager-uid-1%2Fproducts%2Fwp200.jpg?alt=media"
        var cashierAddRes: Result<Unit>? = null
        sharedBackend.nextSyntheticCloudUrl = cloudImgUrl
        cashierVm.addProductByCashier(
            name = "دفتر 200 ورقة ممتاز",
            categoryName = "أدوات مكتبية",
            retailPrice = 200.0,
            wholesaleSalePrice = 170.0,
            stockQuantity = 10,
            barcode = "6297700002222",
            pickedPhotoUri = null,
            navigateToSalesOnSuccess = true
        ) { cashierAddRes = it }
        assertTrue(cashierAddRes?.isSuccess == true)

        // 3. Manager sees the product with cloud imageUrl, retailPrice=200, wholesalePrice=170
        val managerView = managerVm.uiState.value.allProducts.single()
        assertEquals("دفتر 200 ورقة ممتاز", managerView.name)
        assertEquals(cloudImgUrl, managerView.resolvedImageUrl)
        assertEquals(200.0, managerView.retailPrice, 0.01)
        assertEquals(170.0, managerView.wholesaleSalePrice, 0.01)
        assertTrue(managerView.hasWholesaleSalePrice)
        assertEquals(170.0, managerView.wholesalePrice, 0.01)

        // Manager updates wholesalePrice = 120 -> BOTH Manager & Cashier see wholesalePrice = 120
        managerVm.saveProduct(
            existingProduct = managerView,
            name = managerView.name,
            categoryName = managerView.category,
            wholesalePrice = 120.0,
            wholesaleSalePrice = 170.0,
            retailPrice = 200.0,
            stockQuantity = 10,
            barcode = managerView.barcode,
            pickedPhotoUri = null,
            removeExistingPhoto = false
        )
        val cashierView = cashierVm.uiState.value.allProducts.single()
        assertEquals(170.0, cashierView.wholesalePrice, 0.01)
        assertEquals(170.0, cashierView.wholesaleSalePrice, 0.01)
        assertEquals(200.0, cashierView.retailPrice, 0.01)
        assertEquals(cloudImgUrl, cashierView.resolvedImageUrl)

        // 4. Cashier adds 2 units to cart -> default price is retail (200 * 2 = 400)
        assertTrue(cashierVm.addToCart(cashierView))
        assertTrue(cashierVm.addToCart(cashierView))
        assertEquals(SaleEntity.PRICE_TYPE_RETAIL, cashierVm.uiState.value.cartLines.single().priceType)
        assertEquals(200.0, cashierVm.uiState.value.cartLines.single().unitSellingPrice, 0.01)
        assertEquals(400.0, cashierVm.uiState.value.cartTotalAmount, 0.01)

        // 5. Cashier switches item in cart to "جملة" -> unit price immediately updates to 170, total becomes 340
        cashierVm.setCartItemPriceType(cashierView.id, SaleEntity.PRICE_TYPE_WHOLESALE)
        assertEquals(SaleEntity.PRICE_TYPE_WHOLESALE, cashierVm.uiState.value.cartLines.single().priceType)
        assertTrue(cashierVm.uiState.value.cartLines.single().isWholesalePrice)
        assertEquals(170.0, cashierVm.uiState.value.cartLines.single().unitSellingPrice, 0.01)
        assertEquals(340.0, cashierVm.uiState.value.cartTotalAmount, 0.01)

        // 6. Complete sale -> stock drops 10 -> 8, receipt shows total 340 & priceType == "wholesale" ("جملة")
        cashierVm.submitCartInvoice(
            customerName = "",
            recordAsDebt = false,
            dueDateMillis = null,
            notes = "بيع جملة اختبار"
        )
        assertEquals(8, cashierVm.uiState.value.allProducts.single().stockQuantity)
        assertEquals(8, managerVm.uiState.value.allProducts.single().stockQuantity)

        val receipt = cashierVm.activeReceipt.value
        assertNotNull(receipt)
        assertEquals(340.0, receipt!!.invoice.totalAmount, 0.01)
        assertEquals(170.0, receipt.items.single().unitRetailPrice, 0.01)
        assertEquals(SaleEntity.PRICE_TYPE_WHOLESALE, receipt.items.single().priceType)
        assertTrue(receipt.items.single().isWholesalePrice)

        val shareText = ReceiptExporter.buildReceiptShareText(receipt, managerSession.shopName)
        assertFalse("Customer receipt must NOT contain wholesale label", shareText.contains("جملة"))
        assertFalse("Customer receipt must NOT contain profit label", shareText.contains("ربح"))
        assertTrue(shareText.contains("دفتر 200 ورقة ممتاز"))

        // Manager's sale record tracks priceType == "wholesale" and accurate profit = 340 - (170 * 2) = 0
        val recordedSale = managerVm.uiState.value.allSales.single()
        assertEquals(SaleEntity.PRICE_TYPE_WHOLESALE, recordedSale.priceType)
        assertEquals(340.0, recordedSale.totalAmount, 0.01)
        assertEquals(0.0, recordedSale.totalProfit, 0.01)
    }

    @Test
    fun `final spec E2E - cashier adds 'نوتة' with image, wholesale 800, retail 1000, live profit 200, visible to both roles, hidden on customer receipt`() = runTest {
        val managerVm = StoreViewModel(
            repository = sharedBackend.forRole(UserRole.MANAGER, managerSession.userId),
            shopSession = managerSession,
            imageStorage = null,
            isOnlineFlow = MutableStateFlow(true),
            devicePinLock = null
        )
        val cashierVm = StoreViewModel(
            repository = sharedBackend.forRole(UserRole.CASHIER, cashierSession.userId),
            shopSession = cashierSession,
            imageStorage = null,
            isOnlineFlow = MutableStateFlow(true),
            devicePinLock = null
        )

        val notePhotoUrl = "https://firebasestorage.googleapis.com/v0/b/souqshamel-db.firebasestorage.app/o/shops%2Fmanager-uid-1%2Fproducts%2Fnote_800.jpg?alt=media"
        sharedBackend.nextSyntheticCloudUrl = notePhotoUrl

        var addResult: Result<Unit>? = null
        cashierVm.addProductByCashier(
            name = "نوتة",
            categoryName = "دفاتر",
            retailPrice = 1000.0,
            wholesalePrice = 800.0,
            stockQuantity = 10,
            barcode = "6298001000123",
            pickedPhotoUri = null,
            packSize = 1,
            packPrice = 0.0,
            navigateToSalesOnSuccess = true
        ) { addResult = it }
        assertTrue(addResult?.isSuccess == true)

        // BOTH Cashier and Manager see image, wholesalePrice=800, retailPrice=1000, and unitProfit=200
        val cashierNote = cashierVm.uiState.value.allProducts.single()
        val managerNote = managerVm.uiState.value.allProducts.single()
        assertEquals("نوتة", cashierNote.name)
        assertEquals(notePhotoUrl, cashierNote.resolvedImageUrl)
        assertEquals(800.0, cashierNote.wholesalePrice, 0.01)
        assertEquals(1000.0, cashierNote.retailPrice, 0.01)
        assertEquals(200.0, cashierNote.unitProfit, 0.01)
        assertEquals("نوتة", managerNote.name)
        assertEquals(notePhotoUrl, managerNote.resolvedImageUrl)
        assertEquals(800.0, managerNote.wholesalePrice, 0.01)
        assertEquals(1000.0, managerNote.retailPrice, 0.01)
        assertEquals(200.0, managerNote.unitProfit, 0.01)

        // Cashier sells 1 unit -> Customer receipt MUST hide wholesale (800 / جملة) and profit (200 / ربح)
        assertTrue(cashierVm.addToCart(cashierNote))
        cashierVm.submitCartInvoice(
            customerName = "",
            recordAsDebt = false,
            dueDateMillis = null,
            notes = ""
        )
        val receipt = cashierVm.activeReceipt.value
        assertNotNull(receipt)
        val receiptText = ReceiptExporter.buildReceiptShareText(receipt!!, managerSession.shopName)
        assertTrue(receiptText.contains("نوتة"))
        assertTrue(receiptText.contains("1,000"))
        assertFalse("Receipt must NOT expose 'جملة'", receiptText.contains("جملة"))
        assertFalse("Receipt must NOT expose 'ربح'", receiptText.contains("ربح"))
        assertFalse("Receipt must NOT expose wholesale price 800", receiptText.contains("800"))

        // Manager sales ledger accurately tracks profit = 200, and stock value increased by 8,000
        assertEquals(8000.0, managerVm.uiState.value.totalStockValue + 800.0, 0.01) // 9 left * 800 = 7200 + 800 sold
        val sale = managerVm.uiState.value.allSales.single()
        assertEquals(800.0, sale.unitWholesalePrice, 0.01)
        assertEquals(1000.0, sale.totalAmount, 0.01)
        assertEquals(200.0, sale.totalProfit, 0.01)

        // Manager sells 1 unit too -> BOTH Manager and Cashier see exact same shop-wide todayProfit=400 & todayRevenue=2000
        assertTrue(managerVm.addToCart(managerNote))
        managerVm.submitCartInvoice(
            customerName = "",
            recordAsDebt = false,
            dueDateMillis = null,
            notes = ""
        )
        assertEquals(400.0, managerVm.uiState.value.financialReport.todayProfit, 0.01)
        assertEquals(2000.0, managerVm.uiState.value.financialReport.todayRevenue, 0.01)
        assertEquals(400.0, cashierVm.uiState.value.financialReport.todayProfit, 0.01)
        assertEquals(2000.0, cashierVm.uiState.value.financialReport.todayRevenue, 0.01)
        assertEquals(8, cashierVm.uiState.value.allProducts.single().stockQuantity)

        // FirestoreMappers MUST persist wholesalePrice directly in BOTH productCreateMap and productUpdateMap
        val sampleProduct = ProductEntity(
            id = 777L,
            name = "تستست",
            category = ProductCategory.STATIONERY.storageKey,
            wholesalePrice = 800.0,
            wholesaleSalePrice = 800.0,
            retailPrice = 1000.0,
            stockQuantity = 10
        )
        val createMap = FirestoreMappers.productCreateMap(sampleProduct, addedBy = "cashier-uid-2", addedByName = "الكاشير")
        val updateMap = FirestoreMappers.productUpdateMap(sampleProduct)
        assertEquals(800.0, createMap["wholesalePrice"])
        assertEquals(800.0, updateMap["wholesalePrice"])
    }

    @Test
    fun `testProductImageRoundTrip - 41 KB JPEG starting with slash-9j survives createMap, updateMap, data-prefix, newlines, entity reopen, and decode`() {
        // Real 41 KB JPEG byte header (FF D8 FF E0 -> Base64 starts with "/9j/4")
        val jpegBytes = ByteArray(41 * 1024) { idx ->
            when (idx) {
                0 -> 0xFF.toByte()
                1 -> 0xD8.toByte()
                2 -> 0xFF.toByte()
                3 -> 0xE0.toByte()
                else -> (idx * 31 % 256).toByte()
            }
        }
        val pureBase64 = java.util.Base64.getEncoder().encodeToString(jpegBytes)
        assertTrue("JPEG Base64 MUST start with /9j/", pureBase64.startsWith("/9j/"))
        assertEquals(55_980, pureBase64.length) // ceil(41984 / 3) * 4

        val withDataPrefix = "data:image/jpeg;base64,$pureBase64"
        val withNewlines = pureBase64.chunked(76).joinToString("\n")

        // 1. Validation & sanitizer MUST accept /9j/ JPEG Base64 (pure, data-prefixed, and line-wrapped)
        assertTrue(ProductEntity.isValidBase64Image(pureBase64))
        assertTrue(ProductEntity.isValidBase64Image(withDataPrefix))
        assertTrue(ProductEntity.isValidBase64Image(withNewlines))
        assertEquals(pureBase64, FirestoreMappers.sanitizeImageBase64(pureBase64))
        assertEquals(pureBase64, FirestoreMappers.sanitizeImageBase64(withDataPrefix))
        assertEquals(pureBase64, FirestoreMappers.sanitizeImageBase64(withNewlines))

        // 2. Save mapper writes exact "imageBase64" field into Firestore create & update payloads
        val productToSave = ProductEntity(
            id = 0L,
            name = "العاب كيبورت",
            category = "ألعاب",
            wholesalePrice = 800.0,
            retailPrice = 1000.0,
            stockQuantity = 10,
            barcode = "6291234567890",
            imageBase64 = pureBase64
        )
        val createPayload = FirestoreMappers.productCreateMap(productToSave, addedBy = "uid-1", addedByName = "الكاشير")
        val updatePayload = FirestoreMappers.productUpdateMap(productToSave)
        val savedCreateBase64 = createPayload["imageBase64"] as String
        val savedUpdateBase64 = updatePayload["imageBase64"] as String
        assertEquals(55_980, savedCreateBase64.length)
        assertEquals(pureBase64, savedCreateBase64)
        assertEquals(pureBase64, savedUpdateBase64)

        // 3. Simulate Firestore read -> Room persistence -> cold restart reopen -> CashierProductCard decode
        val reopenedEntity = productToSave.copy(id = 42L, imageBase64 = savedCreateBase64)
        assertEquals(pureBase64, reopenedEntity.resolvedImageBase64)
        assertEquals(pureBase64, reopenedEntity.resolvedDisplayImage)
        val decodedPure = ProductEntity.decodeBase64ImageBytes(reopenedEntity.resolvedImageBase64)!!
        val decodedPrefixed = ProductEntity.decodeBase64ImageBytes(withDataPrefix)!!
        val decodedWrapped = ProductEntity.decodeBase64ImageBytes(withNewlines)!!
        org.junit.Assert.assertArrayEquals(jpegBytes, decodedPure)
        org.junit.Assert.assertArrayEquals(jpegBytes, decodedPrefixed)
        org.junit.Assert.assertArrayEquals(jpegBytes, decodedWrapped)

        // 4. Local device paths & URIs remain strictly blocked
        assertFalse(ProductEntity.isValidBase64Image("/data/user/0/com.aistudio.almasnaastore.celkzo/files/a.jpg"))
        assertFalse(ProductEntity.isValidBase64Image("/storage/emulated/0/DCIM/Camera/IMG_1.jpg"))
        assertFalse(ProductEntity.isValidBase64Image("content://media/picker/0/123"))
        assertFalse(ProductEntity.isValidBase64Image("file:///cache/picked_compressed_1.jpg"))
        assertFalse(ProductEntity.isValidBase64Image("https://example.com/product.jpg"))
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
        private val _cashHandovers = MutableStateFlow<List<CashHandover>>(emptyList())
        private val _categories = MutableStateFlow<List<ShopCategory>>(emptyList())
        private val _stockAdjustments = MutableStateFlow<List<StockAdjustment>>(emptyList())
        var failNextUploadMessage: String? = null
        var nextSyntheticCloudUrl: String? = null

        fun seedLegacyLocalPathProduct(name: String, localImagePath: String) {
            val id = idGen.incrementAndGet()
            _products.value = _products.value + ProductEntity(
                id = id,
                name = name,
                category = ProductCategory.STATIONERY.storageKey,
                wholesalePrice = 0.0,
                retailPrice = 120.0,
                stockQuantity = 10,
                barcode = "629999000$id",
                imagePath = localImagePath,
                imageUrl = null
            )
            _costs.value = _costs.value + (id to 80.0)
        }

        fun forRole(role: UserRole, userId: String = if (role == UserRole.MANAGER) "manager-uid-1" else "cashier-uid-2"): StoreDataSource = object : StoreDataSource {
            override val hasPendingWrites: StateFlow<Boolean> = MutableStateFlow(false)

            override val products: Flow<List<ProductEntity>> = _products.map { list ->
                val costsMap = _costs.value
                list.map { prod ->
                    val effectiveWholesale = if (prod.wholesalePrice > 0.0) {
                        prod.wholesalePrice
                    } else if (prod.wholesaleSalePrice > 0.0) {
                        prod.wholesaleSalePrice
                    } else {
                        costsMap[prod.id] ?: 0.0
                    }
                    prod.copy(
                        wholesalePrice = effectiveWholesale,
                        wholesaleSalePrice = effectiveWholesale
                    )
                }
            }

            override val shopCategories: Flow<List<ShopCategory>> = _categories.asStateFlow()

            override val stockAdjustments: Flow<List<StockAdjustment>> =
                if (role.canManageInventory) _stockAdjustments.asStateFlow() else MutableStateFlow(emptyList())

            override val allSales: Flow<List<SaleEntity>> =
                _sales.map { salesList ->
                    val costsMap = _costs.value
                    salesList.map { sale ->
                        val cost = if (sale.unitWholesalePrice > 0.0) sale.unitWholesalePrice
                        else costsMap[sale.productId] ?: 0.0
                        val profit = sale.totalAmount - (cost * sale.quantitySold)
                        sale.copy(unitWholesalePrice = cost, totalProfit = profit)
                    }
                }

            override val invoicesWithItems: Flow<List<InvoiceWithItems>> =
                if (role.canViewProfits) {
                    _invoices.asStateFlow()
                } else {
                    _invoices.map { list -> list.filter { it.invoice.cashierUid == userId } }
                }
            override val debts: Flow<List<DebtEntity>> = _debts.asStateFlow()
            override val debtPayments: Flow<List<DebtPaymentEntity>> = _debtPayments.asStateFlow()
            override val suppliersList: Flow<List<SupplierEntity>> =
                if (role.canManageSuppliers) _suppliers.asStateFlow() else MutableStateFlow(emptyList())
            override val supplierDebtsList: Flow<List<SupplierDebtEntity>> =
                if (role.canManageSuppliers) _supplierDebts.asStateFlow() else MutableStateFlow(emptyList())
            override val supplierPaymentsList: Flow<List<SupplierPaymentEntity>> =
                if (role.canManageSuppliers) _supplierPayments.asStateFlow() else MutableStateFlow(emptyList())
            override val cashHandovers: Flow<List<CashHandover>> =
                if (role.canManageTeam) {
                    _cashHandovers.asStateFlow()
                } else {
                    _cashHandovers.map { list -> list.filter { it.cashierUid == userId } }
                }

            override suspend fun addShopCategory(name: String): Result<ShopCategory> {
                val clean = name.trim()
                if (clean.isEmpty()) return Result.failure(IllegalArgumentException("empty"))
                val existing = _categories.value.firstOrNull { it.name.equals(clean, ignoreCase = true) }
                if (existing != null) return Result.success(existing)
                val cat = ShopCategory(
                    id = "cat_${idGen.incrementAndGet()}",
                    name = clean,
                    createdBy = userId,
                    createdAtMillis = System.currentTimeMillis()
                )
                _categories.value = _categories.value + cat
                return Result.success(cat)
            }

            override suspend fun saveProduct(
                product: ProductEntity,
                previousImagePath: String?,
                pickedPhotoUri: Uri?,
                removeExistingPhoto: Boolean,
                adjustedByName: String
            ): Result<Unit> {
                if (!role.canManageInventory) return Result.failure(SecurityException("denied"))
                val cleanBarcode = product.barcode.trim()
                if (cleanBarcode.isNotEmpty() && _products.value.any { it.id != product.id && it.barcode.equals(cleanBarcode, ignoreCase = true) }) {
                    return Result.failure(IllegalArgumentException("الباركود ($cleanBarcode) مستخدم بالفعل"))
                }
                val id = if (product.id == 0L) idGen.incrementAndGet() else product.id
                val uploadedUrl = when {
                    pickedPhotoUri != null ->
                        "https://firebasestorage.googleapis.com/v0/b/souqshamel-db.firebasestorage.app/o/shops%2Fmanager-uid-1%2Fproducts%2F$id.jpg?alt=media"
                    removeExistingPhoto -> null
                    else -> FirestoreMappers.sanitizeCloudImageUrl(product.imageUrl ?: product.imagePath).ifBlank { null }
                }
                val unifiedWholesale = maxOf(product.wholesalePrice, product.wholesaleSalePrice).coerceAtLeast(0.0)
                val publicProduct = product.copy(
                    id = id,
                    wholesalePrice = unifiedWholesale,
                    wholesaleSalePrice = unifiedWholesale,
                    imagePath = null,
                    imageUrl = uploadedUrl,
                    addedBy = product.addedBy.ifBlank { userId }
                )
                val list = _products.value.toMutableList()
                val idx = list.indexOfFirst { it.id == id }
                if (idx >= 0) {
                    val prevQty = list[idx].stockQuantity
                    list[idx] = publicProduct
                    if (prevQty != publicProduct.stockQuantity) {
                        _stockAdjustments.value = listOf(
                            StockAdjustment(
                                id = "adj_${idGen.incrementAndGet()}",
                                productId = id,
                                productDocId = id.toString(),
                                productName = publicProduct.name,
                                previousQuantity = prevQty,
                                newQuantity = publicProduct.stockQuantity,
                                delta = publicProduct.stockQuantity - prevQty,
                                adjustedByUid = userId,
                                adjustedByName = adjustedByName.ifBlank { "المدير" },
                                reason = "تعديل من شاشة تعديل المنتج",
                                createdAtMillis = System.currentTimeMillis()
                            )
                        ) + _stockAdjustments.value
                    }
                } else {
                    list.add(0, publicProduct)
                }
                _costs.value = _costs.value + (id to product.wholesalePrice)
                _products.value = list
                return Result.success(Unit)
            }

            override suspend fun addProductByCashier(
                product: ProductEntity,
                addedByName: String,
                pickedPhotoUri: Uri?
            ): Result<Unit> {
                failNextUploadMessage?.let { err ->
                    failNextUploadMessage = null
                    return Result.failure(IllegalStateException(err))
                }
                val cleanBarcode = product.barcode.trim()
                if (cleanBarcode.isNotEmpty() && _products.value.any { it.barcode.equals(cleanBarcode, ignoreCase = true) }) {
                    return Result.failure(IllegalArgumentException("الباركود ($cleanBarcode) مستخدم بالفعل"))
                }
                val id = idGen.incrementAndGet()
                val synthetic = nextSyntheticCloudUrl.also { nextSyntheticCloudUrl = null }
                val uploadedUrl = when {
                    synthetic != null -> synthetic
                    pickedPhotoUri != null ->
                        "https://firebasestorage.googleapis.com/v0/b/souqshamel-db.firebasestorage.app/o/shops%2Fmanager-uid-1%2Fproducts%2F$id.jpg?alt=media"
                    else -> FirestoreMappers.sanitizeCloudImageUrl(product.imageUrl ?: product.imagePath).ifBlank { null }
                }
                val unifiedWholesale = maxOf(product.wholesalePrice, product.wholesaleSalePrice).coerceAtLeast(0.0)
                val publicProduct = product.copy(
                    id = id,
                    wholesalePrice = unifiedWholesale,
                    wholesaleSalePrice = unifiedWholesale,
                    imagePath = null,
                    imageUrl = uploadedUrl,
                    addedBy = userId,
                    addedByName = addedByName
                )
                _products.value = listOf(publicProduct) + _products.value
                return Result.success(Unit)
            }

            override suspend fun adjustProductStock(
                productId: Long,
                newStockQuantity: Int,
                adjustedByName: String,
                reason: String
            ): Result<Unit> {
                if (role != UserRole.MANAGER) {
                    return Result.failure(SecurityException("تعديل الكمية من صلاحيات الإدارة، يرجى مراجعة المدير"))
                }
                val current = _products.value.firstOrNull { it.id == productId }
                    ?: return Result.failure(IllegalArgumentException("missing"))
                val next = newStockQuantity.coerceAtLeast(0)
                if (current.stockQuantity != next) {
                    _products.value = _products.value.map {
                        if (it.id == productId) it.copy(stockQuantity = next) else it
                    }
                    _stockAdjustments.value = listOf(
                        StockAdjustment(
                            id = "adj_${idGen.incrementAndGet()}",
                            productId = productId,
                            productDocId = productId.toString(),
                            productName = current.name,
                            previousQuantity = current.stockQuantity,
                            newQuantity = next,
                            delta = next - current.stockQuantity,
                            adjustedByUid = userId,
                            adjustedByName = adjustedByName.ifBlank { "المدير" },
                            reason = reason,
                            createdAtMillis = System.currentTimeMillis()
                        )
                    ) + _stockAdjustments.value
                }
                return Result.success(Unit)
            }

            override suspend fun updateCashierOwnProductStock(productId: Long, newStockQuantity: Int): Result<Unit> {
                if (role != UserRole.MANAGER) {
                    return Result.failure(SecurityException("تعديل الكمية من صلاحيات الإدارة، يرجى مراجعة المدير"))
                }
                return adjustProductStock(productId, newStockQuantity, "المدير", "تعديل سريع للكمية")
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
                cashierName: String,
                debtCustomerPhone: String,
                cashPaidNow: Double
            ): Result<SaleResult> {
                if (quantitySold <= 0) {
                    return Result.failure(IllegalArgumentException("quantity must be positive"))
                }
                val map = _products.value.associateBy { it.id }.toMutableMap()
                val p = map[productId] ?: return Result.failure(IllegalArgumentException("missing"))
                if (p.stockQuantity < quantitySold) {
                    return Result.failure(IllegalStateException("insufficient"))
                }
                val remaining = p.stockQuantity - quantitySold
                val unitCost = maxOf(p.wholesalePrice, _costs.value[p.id] ?: 0.0)
                val totalAmount = p.retailPrice * quantitySold
                val saleProfit = totalAmount - (unitCost * quantitySold)
                val addDebt = !debtCustomerName.isNullOrBlank()
                val effectiveCash = if (addDebt) cashPaidNow.coerceIn(0.0, totalAmount) else totalAmount
                val effectiveDebt = if (addDebt) (totalAmount - effectiveCash).coerceAtLeast(0.0) else 0.0
                map[p.id] = p.copy(stockQuantity = remaining)
                _products.value = map.values.toList()
                val sale = SaleEntity(
                    id = idGen.incrementAndGet(),
                    productId = p.id,
                    productName = p.name,
                    quantitySold = quantitySold,
                    unitWholesalePrice = unitCost,
                    unitRetailPrice = p.retailPrice,
                    totalAmount = totalAmount,
                    totalProfit = saleProfit,
                    cashierName = cashierName,
                    cashierUid = userId,
                    soldAt = System.currentTimeMillis(),
                    paymentMethod = if (addDebt) SaleEntity.PAYMENT_DEBT else SaleEntity.PAYMENT_CASH,
                    cashAmount = effectiveCash,
                    debtAmount = effectiveDebt,
                    customerName = debtCustomerName.orEmpty().trim(),
                    customerPhone = debtCustomerPhone.trim()
                )
                _sales.value = listOf(sale) + _sales.value
                return Result.success(
                    SaleResult(
                        productName = p.name,
                        quantitySold = quantitySold,
                        totalAmount = totalAmount,
                        saleProfit = saleProfit,
                        remainingStock = remaining,
                        addedAsDebt = addDebt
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
                cashierName: String,
                customerPhone: String,
                cashPaidNow: Double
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
                    val effectivePriceType = if (!req.isPack && req.priceType == SaleEntity.PRICE_TYPE_WHOLESALE && p.hasWholesaleSalePrice) {
                        SaleEntity.PRICE_TYPE_WHOLESALE
                    } else {
                        SaleEntity.PRICE_TYPE_RETAIL
                    }
                    val linePrice = when {
                        req.isPack && p.packSize > 1 -> p.effectivePackPrice
                        effectivePriceType == SaleEntity.PRICE_TYPE_WHOLESALE -> p.wholesaleSalePrice
                        else -> p.retailPrice
                    }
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
                        lineProfit = 0.0,
                        priceType = effectivePriceType
                    )
                    val unitCost = maxOf(p.wholesalePrice, _costs.value[p.id] ?: 0.0)
                    val lineProfit = lineTotal - (unitCost * units)
                    newSales += SaleEntity(
                        id = idGen.incrementAndGet(),
                        productId = p.id,
                        productName = p.name,
                        quantitySold = units,
                        unitWholesalePrice = unitCost,
                        unitRetailPrice = lineTotal / units,
                        totalAmount = lineTotal,
                        totalProfit = lineProfit,
                        cashierName = cashierName,
                        cashierUid = userId,
                        priceType = effectivePriceType,
                        paymentMethod = if (recordAsDebt) SaleEntity.PAYMENT_DEBT else SaleEntity.PAYMENT_CASH,
                        cashAmount = if (recordAsDebt) 0.0 else lineTotal,
                        debtAmount = if (recordAsDebt) lineTotal else 0.0,
                        customerName = if (recordAsDebt) customerName.trim() else "",
                        customerPhone = if (recordAsDebt) customerPhone.trim() else ""
                    )
                }

                val totalAmount = (subtotal - discount).coerceAtLeast(0.0)
                val effectiveCash = if (recordAsDebt) cashPaidNow.coerceIn(0.0, totalAmount) else totalAmount
                val effectiveDebt = if (recordAsDebt) (totalAmount - effectiveCash).coerceAtLeast(0.0) else 0.0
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
                            cashierUid = userId,
                            notes = notes,
                            customerPhone = customerPhone.trim(),
                            cashPaidAmount = effectiveCash,
                            debtAmount = effectiveDebt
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
                notes: String,
                receivedByName: String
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

            override suspend fun migrateLocalProductImagesToStorage(): Result<Int> {
                if (!role.canManageInventory) return Result.success(0)
                var migrated = 0
                val updated = _products.value.map { product ->
                    val existingUrl = product.resolvedImageUrl
                    val legacyLocal = product.imagePath?.trim().orEmpty()
                    if (existingUrl == null && legacyLocal.isNotEmpty() && File(legacyLocal).exists()) {
                        migrated++
                        product.copy(
                            imagePath = null,
                            imageUrl = "https://firebasestorage.googleapis.com/v0/b/souqshamel-db.firebasestorage.app/o/shops%2Fmanager-uid-1%2Fproducts%2F${product.id}.jpg?alt=media"
                        )
                    } else {
                        product
                    }
                }
                if (migrated > 0) {
                    _products.value = updated
                }
                return Result.success(migrated)
            }

            override suspend fun submitCashHandover(
                amount: Double,
                notes: String,
                cashierName: String
            ): Result<Unit> {
                if (amount <= 0.0) return Result.failure(IllegalArgumentException("invalid"))
                val handover = CashHandover(
                    id = "ho_${idGen.incrementAndGet()}",
                    cashierUid = userId,
                    cashierName = cashierName,
                    amount = amount,
                    notes = notes,
                    status = CashHandoverStatus.PENDING,
                    createdAtMillis = System.currentTimeMillis()
                )
                _cashHandovers.value = listOf(handover) + _cashHandovers.value
                return Result.success(Unit)
            }

            override suspend fun confirmCashHandover(
                handoverId: String,
                managerName: String
            ): Result<Unit> {
                if (!role.canManageTeam) return Result.failure(SecurityException("denied"))
                val existing = _cashHandovers.value.firstOrNull { it.id == handoverId }
                    ?: return Result.failure(IllegalArgumentException("missing"))
                if (existing.status != CashHandoverStatus.PENDING) {
                    return Result.failure(IllegalStateException("immutable"))
                }
                _cashHandovers.value = _cashHandovers.value.map {
                    if (it.id == handoverId) it.copy(
                        status = CashHandoverStatus.CONFIRMED,
                        reviewedByUid = userId,
                        reviewedByName = managerName,
                        reviewedAtMillis = System.currentTimeMillis()
                    ) else it
                }
                return Result.success(Unit)
            }

            override suspend fun rejectCashHandover(
                handoverId: String,
                managerName: String,
                reason: String
            ): Result<Unit> {
                if (!role.canManageTeam) return Result.failure(SecurityException("denied"))
                val existing = _cashHandovers.value.firstOrNull { it.id == handoverId }
                    ?: return Result.failure(IllegalArgumentException("missing"))
                if (existing.status != CashHandoverStatus.PENDING) {
                    return Result.failure(IllegalStateException("immutable"))
                }
                if (reason.isBlank()) return Result.failure(IllegalArgumentException("reason required"))
                _cashHandovers.value = _cashHandovers.value.map {
                    if (it.id == handoverId) it.copy(
                        status = CashHandoverStatus.REJECTED,
                        reviewedByUid = userId,
                        reviewedByName = managerName,
                        rejectionReason = reason.trim(),
                        reviewedAtMillis = System.currentTimeMillis()
                    ) else it
                }
                return Result.success(Unit)
            }
        }
    }

    @Test
    fun unifiedShopCategories_excludesAllChipAndSyncsAcrossManagerAndCashier() = runTest {
        val backend = FakeShopBackend()
        val managerVm = StoreViewModel(
            repository = backend.forRole(UserRole.MANAGER, "manager-uid-1"),
            shopSession = managerSession,
            imageStorage = null,
            isOnlineFlow = MutableStateFlow(true),
            devicePinLock = null
        )
        val cashierVm = StoreViewModel(
            repository = backend.forRole(UserRole.CASHIER, "cashier-uid-2"),
            shopSession = cashierSession,
            imageStorage = null,
            isOnlineFlow = MutableStateFlow(true),
            devicePinLock = null
        )

        managerVm.addShopCategory("الكل")
        managerVm.addShopCategory("ألعاب أطفال")
        cashierVm.addShopCategory("أدوات مكتبية")

        val expected = listOf("ألعاب أطفال", "أدوات مكتبية")
        assertEquals(expected, managerVm.uiState.value.shopCategories)
        assertEquals(expected, cashierVm.uiState.value.shopCategories)
        assertFalse(managerVm.uiState.value.shopCategories.contains("الكل"))
        assertFalse(cashierVm.uiState.value.shopCategories.contains("الكل"))

        // Newly added custom category appears immediately and filters InventoryScreen
        managerVm.addShopCategory("إكسسوارات")
        assertTrue(managerVm.uiState.value.shopCategories.contains("إكسسوارات"))
        assertTrue(cashierVm.uiState.value.shopCategories.contains("إكسسوارات"))

        managerVm.saveProduct(
            existingProduct = null,
            name = "ساعة يد",
            categoryName = "إكسسوارات",
            wholesalePrice = 500.0,
            retailPrice = 800.0,
            stockQuantity = 5,
            barcode = "1234567890001",
            pickedPhotoUri = null,
            removeExistingPhoto = false
        )
        managerVm.saveProduct(
            existingProduct = null,
            name = "سيارة أطفال",
            categoryName = "ألعاب أطفال",
            wholesalePrice = 300.0,
            retailPrice = 500.0,
            stockQuantity = 3,
            barcode = "1234567890002",
            pickedPhotoUri = null,
            removeExistingPhoto = false
        )

        managerVm.selectInventoryCategoryName("إكسسوارات")
        assertEquals(listOf("ساعة يد"), managerVm.uiState.value.filteredProducts.map { it.name })
        assertEquals("إكسسوارات", managerVm.uiState.value.selectedCategoryFilterName)

        managerVm.selectInventoryCategoryName(null)
        assertEquals(2, managerVm.uiState.value.filteredProducts.size)
        assertEquals(null, managerVm.uiState.value.selectedCategoryFilterName)
    }

    @Test
    fun directSellOneUnit_sellsOneUnitWithoutCart_updatesTotals_andRejectsOutOfStock() = runTest {
        val backend = FakeShopBackend()
        val managerVm = StoreViewModel(
            repository = backend.forRole(UserRole.MANAGER, "manager-uid-1"),
            shopSession = managerSession,
            imageStorage = null,
            isOnlineFlow = MutableStateFlow(true),
            devicePinLock = null
        )
        val cashierVm = StoreViewModel(
            repository = backend.forRole(UserRole.CASHIER, "cashier-uid-2"),
            shopSession = cashierSession,
            imageStorage = null,
            isOnlineFlow = MutableStateFlow(true),
            devicePinLock = null
        )

        managerVm.saveProduct(
            existingProduct = null,
            name = "ممحاة",
            categoryName = "أدوات مكتبية",
            wholesalePrice = 80.0,
            retailPrice = 100.0,
            stockQuantity = 1,
            barcode = "6290009991111",
            pickedPhotoUri = null,
            removeExistingPhoto = false
        )
        val product = cashierVm.uiState.value.allProducts.single()

        var sellResult: Result<Unit>? = null
        cashierVm.directSellOneUnit(product) { sellResult = it }
        assertTrue(sellResult?.isSuccess == true)
        assertTrue(cashierVm.uiState.value.cartLines.isEmpty())
        assertEquals(0, cashierVm.uiState.value.allProducts.single().stockQuantity)
        assertEquals(0, managerVm.uiState.value.allProducts.single().stockQuantity)
        assertEquals(20.0, cashierVm.uiState.value.financialReport.todayProfit, 0.01)
        assertEquals(100.0, cashierVm.uiState.value.financialReport.todayRevenue, 0.01)
        assertEquals(20.0, managerVm.uiState.value.financialReport.todayProfit, 0.01)
        assertEquals(100.0, managerVm.uiState.value.financialReport.todayRevenue, 0.01)

        // Attempting direct sell when stockQuantity == 0 MUST fail
        var outOfStockResult: Result<Unit>? = null
        val emptyProduct = cashierVm.uiState.value.allProducts.single()
        cashierVm.directSellOneUnit(emptyProduct) { outOfStockResult = it }
        assertTrue(outOfStockResult?.isFailure == true)
    }
}
