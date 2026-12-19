package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.DebtEntity
import com.example.data.local.ProductEntity
import com.example.data.local.StoreDatabase
import com.example.data.local.SupplierDebtEntity
import com.example.data.local.SupplierEntity
import com.example.data.model.DebtPaymentMethod
import com.example.data.model.ProductCategory
import com.example.data.repository.InvoiceCartRequestItem
import com.example.data.repository.ProductImageStorage
import com.example.data.repository.StoreRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class StoreDatabaseTest {

    private lateinit var database: StoreDatabase
    private lateinit var repository: StoreRepository

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, StoreDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = StoreRepository(
            database = database,
            imageStorage = ProductImageStorage(context)
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `save, query by barcode, update, and delete product in Room`() = runBlocking {
        repository.saveProduct(
            ProductEntity(
                name = "سماعة بلوتوث",
                category = ProductCategory.ELECTRONICS.storageKey,
                wholesalePrice = 3500.0,
                retailPrice = 5000.0,
                stockQuantity = 10,
                barcode = "6291234567890"
            )
        )

        val products = repository.products.first()
        assertEquals(1, products.size)
        val saved = products.first()
        assertEquals("سماعة بلوتوث", saved.name)
        assertEquals(1500.0, saved.unitProfit, 0.01)

        val byBarcode = database.productDao().getProductByBarcode("6291234567890")
        assertNotNull(byBarcode)
        assertEquals(saved.id, byBarcode?.id)

        repository.saveProduct(saved.copy(stockQuantity = 15, retailPrice = 5200.0))
        val updated = database.productDao().getProductById(saved.id)
        assertEquals(15, updated?.stockQuantity)
        assertEquals(5200.0, updated?.retailPrice ?: 0.0, 0.01)

        repository.deleteProduct(saved)
        assertTrue(repository.products.first().isEmpty())
    }

    @Test
    fun `cash and credit sales update stock, sales totals, and debts atomically`() = runBlocking {
        val productId = database.productDao().insertProduct(
            ProductEntity(
                name = "لعبة تركيب للأطفال",
                category = ProductCategory.TOYS.storageKey,
                wholesalePrice = 2000.0,
                retailPrice = 2800.0,
                stockQuantity = 8,
                barcode = "6290000000012"
            )
        )

        // Cash sale of 3 units
        val cashResult = repository.sellProduct(productId = productId, quantitySold = 3)
        assertTrue(cashResult.isSuccess)
        assertEquals(5, cashResult.getOrThrow().remainingStock)
        assertEquals(8400.0, cashResult.getOrThrow().totalAmount, 0.01)
        assertEquals(2400.0, cashResult.getOrThrow().saleProfit, 0.01)

        // Credit sale of 2 units
        val creditResult = repository.sellProduct(
            productId = productId,
            quantitySold = 2,
            debtCustomerName = "أحمد علي",
            debtDueDateMillis = System.currentTimeMillis() + 86_400_000L
        )
        assertTrue(creditResult.isSuccess)
        assertTrue(creditResult.getOrThrow().addedAsDebt)
        assertEquals(3, creditResult.getOrThrow().remainingStock)

        // Over-selling fails without mutating stock or sales
        val failedResult = repository.sellProduct(productId = productId, quantitySold = 10)
        assertTrue(failedResult.isFailure)

        val storedProduct = database.productDao().getProductById(productId)
        assertEquals(3, storedProduct?.stockQuantity)

        val sales = repository.recentSales.first()
        assertEquals(2, sales.size)
        assertEquals(2, repository.totalSalesCount.first())
        assertEquals(4000.0, repository.totalRealizedProfit.first(), 0.01)

        val debts = repository.debts.first()
        assertEquals(1, debts.size)
        assertEquals("أحمد علي", debts.first().customerName)
        assertEquals(5600.0, debts.first().amount, 0.01)
    }

    @Test
    fun `save, mark paid, and delete debt in Room`() = runBlocking {
        val debt = DebtEntity(
            customerName = "محمد صالح",
            amount = 4500.0,
            dueDateMillis = System.currentTimeMillis() + 3_600_000L,
            notes = "دفاتر مدرسية"
        )
        repository.saveDebt(debt)

        val inserted = repository.debts.first().single()
        assertEquals(false, inserted.isPaid)

        repository.setDebtPaid(inserted.id, true)
        val paid = database.debtDao().getDebtById(inserted.id)
        assertEquals(true, paid?.isPaid)

        repository.deleteDebt(inserted.id)
        assertNull(database.debtDao().getDebtById(inserted.id))
    }

    @Test
    fun `record multi-item invoice updates stock, saves items, and creates debt when credit`() = runBlocking {
        val p1 = database.productDao().insertProduct(
            ProductEntity(
                name = "حقيبة مدرسية",
                category = ProductCategory.STATIONERY.storageKey,
                wholesalePrice = 4000.0,
                retailPrice = 5500.0,
                stockQuantity = 6
            )
        )
        val p2 = database.productDao().insertProduct(
            ProductEntity(
                name = "شاحن سريع",
                category = ProductCategory.ELECTRONICS.storageKey,
                wholesalePrice = 1500.0,
                retailPrice = 2500.0,
                stockQuantity = 10
            )
        )

        val result = repository.recordInvoice(
            items = listOf(
                InvoiceCartRequestItem(productId = p1, quantity = 2),
                InvoiceCartRequestItem(productId = p2, quantity = 3)
            ),
            discount = 500.0,
            customerName = "خالد منصور",
            recordAsDebt = true,
            notes = "فاتورة تجريبية"
        )

        assertTrue(result.isSuccess)
        val invoiceResult = result.getOrThrow()
        assertEquals(5, invoiceResult.itemCount)
        assertEquals(18000.0, invoiceResult.totalAmount, 0.01)
        assertEquals(5500.0, invoiceResult.totalProfit, 0.01)
        assertTrue(invoiceResult.addedAsDebt)

        assertEquals(4, database.productDao().getProductById(p1)?.stockQuantity)
        assertEquals(7, database.productDao().getProductById(p2)?.stockQuantity)

        val storedInvoices = repository.invoicesWithItems.first()
        assertEquals(1, storedInvoices.size)
        assertEquals(2, storedInvoices.first().items.size)
        assertEquals(1, repository.invoicesCount.first())
        assertEquals(18000.0, repository.totalInvoicesRevenue.first(), 0.01)

        val debts = repository.debts.first()
        assertEquals(1, debts.size)
        assertEquals(18000.0, debts.first().amount, 0.01)

        repository.deleteInvoice(invoiceResult.invoiceId)
        assertTrue(repository.invoicesWithItems.first().isEmpty())
    }

    @Test
    fun `record partial and full debt payments via wallets and transfer and recalculate on delete`() = runBlocking {
        repository.saveDebt(
            DebtEntity(
                customerName = "سعيد باوزير",
                amount = 10000.0,
                dueDateMillis = System.currentTimeMillis() + 86_400_000L,
                notes = "مشتريات متفرقة"
            )
        )
        val debt = repository.debts.first().single()
        assertEquals(10000.0, debt.remainingAmount, 0.01)

        val p1 = repository.recordDebtPayment(debt.id, 2000.0, DebtPaymentMethod.JEEB, "JB-101", "")
        assertTrue(p1.isSuccess)
        assertEquals(8000.0, p1.getOrThrow().remainingAfterPayment, 0.01)

        val p2 = repository.recordDebtPayment(debt.id, 1500.0, DebtPaymentMethod.JAWALI, "JW-202", "")
        assertTrue(p2.isSuccess)
        assertEquals(6500.0, p2.getOrThrow().remainingAfterPayment, 0.01)

        val p3 = repository.recordDebtPayment(debt.id, 2500.0, DebtPaymentMethod.ONE_CASH, "OC-303", "")
        assertTrue(p3.isSuccess)
        assertEquals(4000.0, p3.getOrThrow().remainingAfterPayment, 0.01)

        val p4 = repository.recordDebtPayment(debt.id, 1000.0, DebtPaymentMethod.FLOOSAK, "FL-404", "")
        assertTrue(p4.isSuccess)
        assertEquals(3000.0, p4.getOrThrow().remainingAfterPayment, 0.01)

        val p5 = repository.recordDebtPayment(debt.id, 3000.0, DebtPaymentMethod.TRANSFER, "TR-505", "حوالة كريمي")
        assertTrue(p5.isSuccess)
        assertTrue(p5.getOrThrow().isFullyPaid)
        assertEquals(0.0, p5.getOrThrow().remainingAfterPayment, 0.01)

        assertEquals(10000.0, repository.totalCollectedDebtPayments.first(), 0.01)

        val debtWithPayments = repository.debtsWithPayments.first().single()
        assertTrue(debtWithPayments.debt.isPaid)
        assertEquals(5, debtWithPayments.payments.size)
        assertEquals(DebtPaymentMethod.TRANSFER.storageKey, debtWithPayments.debt.lastPaymentMethod)

        // Delete the transfer payment and verify debt re-opens with 3000 remaining
        val transferPayment = debtWithPayments.payments.first { it.referenceNumber == "TR-505" }
        repository.deleteDebtPayment(transferPayment.id)

        val updatedDebt = database.debtDao().getDebtById(debt.id)!!
        assertEquals(false, updatedDebt.isPaid)
        assertEquals(7000.0, updatedDebt.paidAmount, 0.01)
        assertEquals(3000.0, updatedDebt.remainingAmount, 0.01)
        assertEquals(DebtPaymentMethod.FLOOSAK.storageKey, updatedDebt.lastPaymentMethod)
        assertEquals(7000.0, repository.totalCollectedDebtPayments.first(), 0.01)
    }

    @Test
    fun `save supplier, record supplier debt and payments, and recalculate on payment delete`() = runBlocking {
        repository.saveSupplier(
            SupplierEntity(
                name = "شركة الخليج للتوريد",
                phone = "777123456",
                category = "إلكترونيات"
            )
        )
        val supplier = repository.suppliersWithDebts.first().single().supplier

        repository.saveSupplierDebt(
            SupplierDebtEntity(
                supplierId = supplier.id,
                supplierName = supplier.name,
                description = "شحنة سماعات وشواحن",
                totalAmount = 25000.0,
                dueDateMillis = System.currentTimeMillis() + 86_400_000L
            )
        )

        val debt = repository.supplierDebtsWithPayments.first().single().debt
        assertEquals(25000.0, debt.remainingAmount, 0.01)

        val partial = repository.recordSupplierPayment(
            supplierDebtId = debt.id,
            amountPaid = 10000.0,
            method = DebtPaymentMethod.JEEB,
            referenceNumber = "SUP-101",
            notes = "دفعة أولى"
        )
        assertTrue(partial.isSuccess)
        assertEquals(15000.0, partial.getOrThrow().remainingAfterPayment, 0.01)

        val finalPay = repository.recordSupplierPayment(
            supplierDebtId = debt.id,
            amountPaid = 15000.0,
            method = DebtPaymentMethod.TRANSFER,
            referenceNumber = "SUP-102",
            notes = "تصفية الحساب"
        )
        assertTrue(finalPay.isSuccess)
        assertTrue(finalPay.getOrThrow().isFullySettled)
        assertEquals(25000.0, repository.totalPaidToSuppliers.first(), 0.01)

        val payments = repository.supplierPayments.first()
        assertEquals(2, payments.size)
        val transferPayment = payments.first { it.referenceNumber == "SUP-102" }
        repository.deleteSupplierPayment(transferPayment.id)

        val recalculated = database.supplierDebtDao().getSupplierDebtById(debt.id)!!
        assertEquals(false, recalculated.isSettled)
        assertEquals(15000.0, recalculated.remainingAmount, 0.01)
        assertEquals(10000.0, repository.totalPaidToSuppliers.first(), 0.01)
    }

    @Test
    fun `record invoice persists selected cashier name`() = runBlocking {
        val productId = database.productDao().insertProduct(
            ProductEntity(
                name = "قلم حبر",
                category = ProductCategory.STATIONERY.storageKey,
                wholesalePrice = 100.0,
                retailPrice = 200.0,
                stockQuantity = 10
            )
        )

        val result = repository.recordInvoice(
            items = listOf(InvoiceCartRequestItem(productId = productId, quantity = 2)),
            discount = 0.0,
            customerName = "",
            recordAsDebt = false,
            notes = "",
            cashierName = "كاشير 2"
        )
        assertTrue(result.isSuccess)
        val savedInvoice = repository.invoicesWithItems.first().single().invoice
        assertEquals("كاشير 2", savedInvoice.cashierName)
    }

    @Test
    fun `deleteProductByBarcodeOrName cleans up legacy local product row`() = runBlocking {
        database.productDao().insertProduct(
            ProductEntity(
                name = "كيبورد ألعاب",
                category = ProductCategory.ELECTRONICS.storageKey,
                wholesalePrice = 2500.0,
                retailPrice = 3500.0,
                stockQuantity = 4,
                barcode = "6299990001112"
            )
        )
        database.productDao().insertProduct(
            ProductEntity(
                name = "ماوس قديم",
                category = ProductCategory.ELECTRONICS.storageKey,
                wholesalePrice = 800.0,
                retailPrice = 1200.0,
                stockQuantity = 2,
                barcode = ""
            )
        )
        assertEquals(2, repository.products.first().size)

        database.productDao().deleteProductByBarcodeOrName(barcode = "6299990001112", name = "كيبورد ألعاب")
        assertEquals(1, repository.products.first().size)

        database.productDao().deleteProductByBarcodeOrName(barcode = "", name = "  ماوس قديم  ")
        assertTrue(repository.products.first().isEmpty())
    }

    @Test
    fun `clearAllData removes all local rows across all tables`() = runBlocking {
        val productId = database.productDao().insertProduct(
            ProductEntity(
                name = "دفتر عربي",
                category = ProductCategory.STATIONERY.storageKey,
                wholesalePrice = 100.0,
                retailPrice = 150.0,
                stockQuantity = 20
            )
        )
        assertTrue(
            repository.recordInvoice(
                items = listOf(InvoiceCartRequestItem(productId = productId, quantity = 2)),
                customerName = "عميل تجربة",
                recordAsDebt = true,
                cashierName = "المدير"
            ).isSuccess
        )
        val supplierId = database.supplierDao().insertSupplier(
            SupplierEntity(name = "مورد تجربة", phone = "770000000", category = "عام")
        )
        database.supplierDebtDao().insertSupplierDebt(
            SupplierDebtEntity(
                supplierId = supplierId,
                supplierName = "مورد تجربة",
                description = "مشتريات",
                totalAmount = 5000.0,
                paidAmount = 0.0,
                dueDateMillis = System.currentTimeMillis() + 86_400_000L
            )
        )

        database.clearAllData()

        assertTrue(database.productDao().getAllProducts().first().isEmpty())
        assertTrue(database.saleDao().getAllSales().first().isEmpty())
        assertTrue(database.invoiceDao().getAllInvoicesWithItems().first().isEmpty())
        assertTrue(database.debtDao().getAllDebts().first().isEmpty())
        assertTrue(database.debtPaymentDao().getAllPayments().first().isEmpty())
        assertTrue(database.supplierDao().getAllSuppliers().first().isEmpty())
        assertTrue(database.supplierDebtDao().getAllSupplierDebtsWithPayments().first().isEmpty())
        assertTrue(database.supplierPaymentDao().getAllSupplierPayments().first().isEmpty())
    }
}
