package com.example

import com.example.data.local.DebtEntity
import com.example.data.local.DebtPaymentEntity
import com.example.data.local.ProductEntity
import com.example.data.local.SaleEntity
import com.example.data.local.SupplierDebtEntity
import com.example.data.local.SupplierEntity
import com.example.data.local.SupplierWithDebts
import com.example.data.model.AppTab
import com.example.data.model.DevicePinValidator
import com.example.data.model.UserRole
import com.example.data.model.DebtPaymentMethod
import com.example.data.model.FinancialReportCalculator
import com.example.data.model.ProductCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class ExampleUnitTest {
  @Test
  fun addition_isCorrect() {
    assertEquals(4, 2 + 2)
  }

  @Test
  fun debtPaymentMethods_exposeExpectedArabicLabels() {
    assertEquals("تم الدفع عبر محفظة جيب", DebtPaymentMethod.JEEB.paidLabel)
    assertEquals("تم الدفع عبر محفظة جوالي", DebtPaymentMethod.JAWALI.paidLabel)
    assertEquals("تم الدفع عبر ون كاش", DebtPaymentMethod.ONE_CASH.paidLabel)
    assertEquals("تم الدفع عبر فلوسك", DebtPaymentMethod.FLOOSAK.paidLabel)
    assertEquals("تم الدفع عبر حوالة", DebtPaymentMethod.TRANSFER.paidLabel)
    assertEquals(DebtPaymentMethod.CASH, DebtPaymentMethod.fromStorageKey("unknown"))
  }

  @Test
  fun debtEntity_calculatesRemainingAmountAccurately() {
    val partial = DebtEntity(
      customerName = "علي",
      amount = 5000.0,
      paidAmount = 2000.0,
      dueDateMillis = 0L
    )
    assertEquals(3000.0, partial.remainingAmount, 0.01)

    val paid = partial.copy(isPaid = true)
    assertEquals(0.0, paid.remainingAmount, 0.01)
  }

  @Test
  fun financialReportCalculator_aggregatesDailyMonthlyAndCategories() {
    val now = Calendar.getInstance().apply {
      set(2026, Calendar.DECEMBER, 15, 14, 0, 0)
      set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    val twoDaysAgo = Calendar.getInstance().apply {
      timeInMillis = now
      add(Calendar.DAY_OF_YEAR, -2)
    }.timeInMillis

    val lastMonth = Calendar.getInstance().apply {
      timeInMillis = now
      add(Calendar.MONTH, -1)
    }.timeInMillis

    val products = listOf(
      ProductEntity(
        id = 1,
        name = "دفتر",
        category = ProductCategory.STATIONERY.storageKey,
        wholesalePrice = 300.0,
        retailPrice = 500.0,
        stockQuantity = 10
      ),
      ProductEntity(
        id = 2,
        name = "سماعة",
        category = ProductCategory.ELECTRONICS.storageKey,
        wholesalePrice = 2000.0,
        retailPrice = 3000.0,
        stockQuantity = 5
      )
    )

    val sales = listOf(
      SaleEntity(
        id = 1,
        productId = 1,
        productName = "دفتر",
        quantitySold = 4,
        unitWholesalePrice = 300.0,
        unitRetailPrice = 500.0,
        totalAmount = 2000.0,
        totalProfit = 800.0,
        soldAt = now
      ),
      SaleEntity(
        id = 2,
        productId = 2,
        productName = "سماعة",
        quantitySold = 1,
        unitWholesalePrice = 2000.0,
        unitRetailPrice = 3000.0,
        totalAmount = 3000.0,
        totalProfit = 1000.0,
        soldAt = twoDaysAgo
      ),
      SaleEntity(
        id = 3,
        productId = 2,
        productName = "سماعة",
        quantitySold = 2,
        unitWholesalePrice = 2000.0,
        unitRetailPrice = 3000.0,
        totalAmount = 6000.0,
        totalProfit = 2000.0,
        soldAt = lastMonth
      )
    )

    val payments = listOf(
      DebtPaymentEntity(
        id = 1,
        debtId = 1,
        customerName = "أحمد",
        amountPaid = 1500.0,
        paymentMethod = DebtPaymentMethod.JEEB.storageKey,
        paidAt = now
      )
    )

    val report = FinancialReportCalculator.calculate(
      sales = sales,
      products = products,
      invoices = emptyList(),
      debtPayments = payments,
      nowMillis = now
    )

    assertEquals(2000.0, report.todayRevenue, 0.01)
    assertEquals(800.0, report.todayProfit, 0.01)
    assertEquals(5000.0, report.thisMonthRevenue, 0.01)
    assertEquals(1800.0, report.thisMonthProfit, 0.01)
    assertEquals(11000.0, report.allTimeRevenue, 0.01)
    assertEquals(3800.0, report.allTimeProfit, 0.01)
    assertEquals(7, report.dailyBuckets.size)
    assertEquals(6, report.monthlyBuckets.size)
    assertEquals(800.0, report.dailyBuckets.last().profit, 0.01)
    assertEquals(1800.0, report.monthlyBuckets.last().profit, 0.01)
    assertEquals(2, report.categoryBreakdown.size)
    assertEquals(ProductCategory.ELECTRONICS, report.categoryBreakdown.first().category)
    assertEquals(1, report.paymentCollections.size)
  }

  @Test
  fun userRoleAndLocalDevicePin_enforceStrictCashierPermissionsAndRejectWeakPins() {
    // Weak/default PINs MUST be rejected
    assertTrue(DevicePinValidator.validateNewPin("1111") != null)
    assertTrue(DevicePinValidator.validateNewPin("2222") != null)
    assertTrue(DevicePinValidator.validateNewPin("3333") != null)
    assertTrue(DevicePinValidator.validateNewPin("0000") != null)
    assertTrue(DevicePinValidator.validateNewPin("1234") != null)
    assertTrue(DevicePinValidator.validateNewPin("123") != null)
    // Custom strong PIN accepted
    assertEquals(null, DevicePinValidator.validateNewPin("4829"))

    // Strict Cashier vs Manager RBAC
    assertEquals(
      listOf(
        AppTab.SALES,
        AppTab.CASHIER_ADD_PRODUCT,
        AppTab.CASHIER_STATEMENT,
        AppTab.CASHIER_HANDOVER,
        AppTab.DEBTS
      ),
      UserRole.CASHIER.allowedTabs
    )
    assertFalse(UserRole.CASHIER.canDeleteRecords)
    assertFalse(UserRole.CASHIER.canManageInventory)
    assertFalse(UserRole.CASHIER.canViewProfits)
    assertFalse(UserRole.CASHIER.canManageSuppliers)
    assertFalse(UserRole.CASHIER.canManageTeam)
    assertFalse(UserRole.CASHIER.canAccessSettings)

    assertTrue(UserRole.MANAGER.canViewProfits)
    assertTrue(UserRole.MANAGER.canManageTeam)
    assertTrue(UserRole.MANAGER.canDeleteRecords)
    assertTrue(UserRole.MANAGER.canAccessSettings)
  }

  @Test
  fun supplierWithDebts_computesPurchasedPaidAndRemainingTotals() {
    val supplier = SupplierEntity(id = 1, name = "مؤسسة الأمل التجارية")
    val d1 = SupplierDebtEntity(
      id = 10,
      supplierId = 1,
      supplierName = supplier.name,
      description = "دفعة قرطاسية",
      totalAmount = 20000.0,
      paidAmount = 5000.0,
      dueDateMillis = 0L
    )
    val d2 = SupplierDebtEntity(
      id = 11,
      supplierId = 1,
      supplierName = supplier.name,
      description = "دفعة إكسسوارات",
      totalAmount = 10000.0,
      paidAmount = 10000.0,
      dueDateMillis = 0L,
      isSettled = true
    )

    val summary = SupplierWithDebts(supplier = supplier, debts = listOf(d1, d2))
    assertEquals(30000.0, summary.totalPurchased, 0.01)
    assertEquals(15000.0, summary.totalPaid, 0.01)
    assertEquals(15000.0, summary.totalRemaining, 0.01)
    assertEquals(1, summary.unsettledCount)
  }
}
