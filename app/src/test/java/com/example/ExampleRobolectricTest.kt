package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.ProductEntity
import com.example.data.model.CategoryFilter
import com.example.data.model.ProductCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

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
    fun `main activity launches and renders dashboard and tabs`() {
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("متجر المصنعة").assertIsDisplayed()
        composeTestRule.onNodeWithTag("main_fab").assertIsDisplayed()

        // Open Add Product dialog
        composeTestRule.onNodeWithTag("main_fab").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("product_name_input").performTextInput("قلم حبر")
        composeTestRule.onNodeWithTag("product_wholesale_input").performTextInput("200")
        composeTestRule.onNodeWithTag("product_retail_input").performTextInput("300")
        composeTestRule.onNodeWithTag("product_stock_input").performTextInput("3")
        composeTestRule.onNodeWithTag("save_product_button").performClick()
        composeTestRule.waitForIdle()

        // Navigate to Profit Table and Debts tabs
        composeTestRule.onNodeWithTag("nav_profit_table").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("جدول الأصناف والأرباح").assertIsDisplayed()

        composeTestRule.onNodeWithTag("nav_debts").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("قسم الديون والمبيعات").assertIsDisplayed()

        composeTestRule.onNodeWithTag("nav_sales").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("نقطة البيع والفواتير").assertIsDisplayed()

        composeTestRule.onNodeWithTag("nav_ai_assistant").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("المساعد الذكي للمتجر").assertIsDisplayed()
    }
}
