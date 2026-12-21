package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.ProductEntity
import com.example.data.model.CategoryFilter
import com.example.data.model.ProductCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `read string from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("متجر المصنعة", appName)
    }

    @Test
    fun `product calculates profit margin and low stock accurately`() {
        val product = ProductEntity(
            id = 1,
            name = "دفتر رسم",
            category = ProductCategory.STATIONERY.storageKey,
            wholesalePrice = 1000.0,
            retailPrice = 1350.0,
            stockQuantity = 4
        )
        assertEquals(350.0, product.unitProfit, 0.01)
        assertEquals(35.0, product.profitMarginPercent, 0.01)
        assertEquals(4000.0, product.totalStockWholesaleValue, 0.01)
        assertEquals(1400.0, product.totalExpectedProfit, 0.01)
        assertTrue(product.isLowStock)
        assertTrue(CategoryFilter.TOYS.matches(ProductCategory.TOYS.storageKey, 10))
        assertFalse(CategoryFilter.ELECTRONICS.matches(ProductCategory.TOYS.storageKey, 10))
    }

    @Test
    fun `app metadata strings for tabs are localized in Arabic`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("المخزون", context.getString(R.string.tab_inventory))
        assertEquals("المبيعات", context.getString(R.string.tab_sales))
        assertEquals("الديون", context.getString(R.string.tab_debts))
        assertEquals("المساعد الذكي", context.getString(R.string.tab_ai))
    }
}
