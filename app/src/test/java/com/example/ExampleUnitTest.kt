package com.example

import com.example.data.local.DebtEntity
import com.example.data.model.DebtPaymentMethod
import org.junit.Assert.assertEquals
import org.junit.Test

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
}
