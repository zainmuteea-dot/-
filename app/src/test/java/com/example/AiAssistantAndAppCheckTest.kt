package com.example

import com.example.ai.isValidAppCheckDebugToken
import com.example.data.local.DebtEntity
import com.example.data.local.ProductEntity
import com.example.data.model.ProductCategory
import com.example.ui.AiUiState
import com.example.ui.StoreAiViewModel
import com.example.ui.StoreUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.UnknownHostException

class AiAssistantAndAppCheckTest {

    private fun sampleStoreState(): StoreUiState {
        val product = ProductEntity(
            id = 1L,
            name = "قلم حبر أزرق",
            category = ProductCategory.STATIONERY.name,
            wholesalePrice = 150.0,
            retailPrice = 300.0,
            stockQuantity = 3,
            unit = "قطعة"
        )
        val debt = DebtEntity(
            id = 10L,
            customerName = "أحمد علي",
            amount = 5000.0,
            dueDateMillis = 1_800_000_000_000L,
            isPaid = false
        )
        return StoreUiState(
            allProducts = listOf(product),
            lowStockProducts = listOf(product),
            debts = listOf(debt),
            totalProductsCount = 1,
            totalUnitsInStock = 3,
            totalStockValue = 450.0,
            totalExpectedProfit = 450.0,
            totalSalesCount = 12,
            totalRealizedProfit = 9000.0,
            totalUnpaidDebts = 5000.0,
            unpaidDebtsCount = 1,
            overdueDebtsCount = 0
        )
    }

    @Test
    fun `isValidAppCheckDebugToken accepts valid UUID and rejects malformed input`() {
        assertTrue(isValidAppCheckDebugToken("123a4567-b89c-12d3-e456-789012345678"))
        assertTrue(isValidAppCheckDebugToken("  123A4567-B89C-12D3-E456-789012345678  "))

        assertFalse(isValidAppCheckDebugToken(""))
        assertFalse(isValidAppCheckDebugToken("   "))
        assertFalse(isValidAppCheckDebugToken("not-a-uuid"))
        assertFalse(isValidAppCheckDebugToken("123a4567-b89c-12d3-e456-78901234567"))
        assertFalse(isValidAppCheckDebugToken("123a4567-b89c-12d3-e456-78901234567g"))
    }

    @Test
    fun `sendMessage when offline immediately returns Arabic offline error without calling AI`() {
        val viewModel = StoreAiViewModel()

        viewModel.sendMessage(
            userPrompt = "كم سعر القلم؟",
            storeState = sampleStoreState(),
            isNetworkAvailable = false,
            canViewProfits = false
        )

        val state = viewModel.uiState.value
        assertTrue("Expected AiUiState.Error, got $state", state is AiUiState.Error)
        assertEquals("المساعد يحتاج اتصال بالإنترنت", (state as AiUiState.Error).message)
        assertTrue("Offline prompt should not spam chat history", viewModel.messages.value.isEmpty())
    }

    @Test
    fun `mapAiErrorMessage translates App Check, network, quota, and permission errors into Arabic`() {
        val viewModel = StoreAiViewModel()

        val appCheckMsg = viewModel.mapAiErrorMessage(
            Exception("Firebase App Check token is invalid.")
        )
        assertTrue(appCheckMsg.contains("App Check"))
        assertTrue(appCheckMsg.contains("Manage debug tokens") || appCheckMsg.contains("Firebase Console"))
        assertFalse(appCheckMsg.contains("token is invalid", ignoreCase = true))

        val networkMsg = viewModel.mapAiErrorMessage(UnknownHostException("Unable to resolve host"))
        assertEquals("المساعد يحتاج اتصال بالإنترنت", networkMsg)

        val quotaMsg = viewModel.mapAiErrorMessage(Exception("HTTP 429 RESOURCE_EXHAUSTED quota exceeded"))
        assertTrue(quotaMsg.contains("الحد اليومي"))
        assertTrue(quotaMsg.contains("البيانات المحلية محفوظة"))

        val forbiddenMsg = viewModel.mapAiErrorMessage(Exception("HTTP 403 PERMISSION_DENIED"))
        assertTrue(forbiddenMsg.contains("صلاحية الوصول"))

        val fallbackMsg = viewModel.mapAiErrorMessage(Exception("Unexpected internal error"))
        assertFalse(fallbackMsg.contains("Unexpected internal error"))
        assertTrue(fallbackMsg.contains("تعذر الاتصال"))
    }

    @Test
    fun `buildGroundedPrompt for Cashier strips wholesale prices and profits completely`() {
        val viewModel = StoreAiViewModel()
        val prompt = viewModel.buildGroundedPrompt(
            userQuestion = "كم سعر البيع وتوفر القلم؟",
            state = sampleStoreState(),
            canViewProfits = false
        )

        // Must include retail info, stock, low stock, and customer debt
        assertTrue(prompt.contains("قلم حبر أزرق"))
        assertTrue(prompt.contains("300"))
        assertTrue(prompt.contains("أحمد علي"))
        assertTrue(prompt.contains("سؤال الكاشير"))

        // Must NOT leak wholesale cost, expected profit, realized profit, or sales count
        assertFalse(prompt.contains("سعر الجملة"))
        assertFalse(prompt.contains("الربح المتوقع"))
        assertFalse(prompt.contains("الأرباح المحققة"))
        assertFalse(prompt.contains("ربح القطعة"))
        assertFalse(prompt.contains("9,000"))
        assertFalse(prompt.contains("9000"))
        assertFalse(prompt.contains("150"))
    }

    @Test
    fun `buildGroundedPrompt for Manager includes wholesale value and profit summary`() {
        val viewModel = StoreAiViewModel()
        val prompt = viewModel.buildGroundedPrompt(
            userQuestion = "حلل الأرباح والمخزون",
            state = sampleStoreState(),
            canViewProfits = true
        )

        assertTrue(prompt.contains("قيمة المخزون بسعر الجملة"))
        assertTrue(prompt.contains("الربح المتوقع من المخزون"))
        assertTrue(prompt.contains("الأرباح المحققة"))
        assertTrue(prompt.contains("ربح القطعة"))
        assertTrue(prompt.contains("سؤال التاجر"))
    }

    @Test
    fun `syncRole clears conversation state when role switches`() {
        val viewModel = StoreAiViewModel()

        viewModel.syncRole(canViewProfits = true)
        viewModel.sendMessage(
            userPrompt = "اختبار",
            storeState = sampleStoreState(),
            isNetworkAvailable = false,
            canViewProfits = true
        )
        assertTrue(viewModel.uiState.value is AiUiState.Error)

        // Switching from Manager to Cashier must reset UI state to Idle
        viewModel.syncRole(canViewProfits = false)
        assertEquals(AiUiState.Idle, viewModel.uiState.value)
        assertTrue(viewModel.messages.value.isEmpty())
    }

    @Test
    fun `syncSession clears conversation state when switching between two different accounts of same role`() {
        val viewModel = StoreAiViewModel()

        viewModel.syncSession(userId = "cashier-1", canViewProfits = false)
        viewModel.sendMessage(
            userPrompt = "اختبار",
            storeState = sampleStoreState(),
            isNetworkAvailable = false,
            canViewProfits = false
        )
        assertTrue(viewModel.uiState.value is AiUiState.Error)

        // Different cashier UID with same role must still reset conversation state
        viewModel.syncSession(userId = "cashier-2", canViewProfits = false)
        assertEquals(AiUiState.Idle, viewModel.uiState.value)
        assertTrue(viewModel.messages.value.isEmpty())
    }
}
