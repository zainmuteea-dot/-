package com.example

import com.example.data.local.ProductEntity
import com.example.data.model.InventoryReconciliationCalculator
import com.example.data.model.InventoryReconciliationRecord
import com.example.data.model.ReconciliationLineItem
import com.example.data.model.ReconciliationPeriodType
import com.example.data.model.ReconciliationStatus
import com.example.data.model.ShopCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InventoryReconciliationCalculatorTest {

    private val toysCategory = ShopCategory(id = "cat_toys", name = "ألعاب أطفال")
    private val stationeryCategory = ShopCategory(id = "cat_stat", name = "أدوات مكتبية")
    private val categories = listOf(toysCategory, stationeryCategory)

    @Test
    fun lineItemDifference_computesShortageSurplusMatchedAndUncounted() {
        val shortage = ReconciliationLineItem(
            productId = 1L,
            productName = "دب كبير",
            systemQuantity = 10,
            actualQuantity = 7,
            unitCost = 15.0
        )
        assertEquals(-3, shortage.difference)
        assertEquals(-45.0, shortage.differenceValue, 0.001)
        assertTrue(shortage.hasDifference)

        val surplus = ReconciliationLineItem(
            productId = 2L,
            productName = "سيارة ريموت",
            systemQuantity = 5,
            actualQuantity = 8,
            unitCost = 20.0
        )
        assertEquals(3, surplus.difference)
        assertEquals(60.0, surplus.differenceValue, 0.001)
        assertTrue(surplus.hasDifference)

        val matched = ReconciliationLineItem(
            productId = 3L,
            productName = "دفتر",
            systemQuantity = 12,
            actualQuantity = 12,
            unitCost = 4.0
        )
        assertEquals(0, matched.difference)
        assertEquals(0.0, matched.differenceValue, 0.001)
        assertFalse(matched.hasDifference)

        val uncounted = ReconciliationLineItem(
            productId = 4L,
            productName = "قلم",
            systemQuantity = 20,
            actualQuantity = null,
            unitCost = 2.0
        )
        assertNull(uncounted.difference)
        assertEquals(0.0, uncounted.differenceValue, 0.001)
        assertFalse(uncounted.hasDifference)
        assertFalse(uncounted.isCounted)
    }

    @Test
    fun summarize_returnsInventoryOnlyTotals() {
        val lines = listOf(
            ReconciliationLineItem(
                productId = 1L,
                systemQuantity = 10,
                actualQuantity = 7,
                unitCost = 10.0 // system cost = 100, diff = -3, val = -30
            ),
            ReconciliationLineItem(
                productId = 2L,
                systemQuantity = 5,
                actualQuantity = 7,
                unitCost = 20.0 // system cost = 100, diff = +2, val = +40
            ),
            ReconciliationLineItem(
                productId = 3L,
                systemQuantity = 4,
                actualQuantity = 4,
                unitCost = 5.0 // system cost = 20, diff = 0
            ),
            ReconciliationLineItem(
                productId = 4L,
                systemQuantity = 6,
                actualQuantity = null,
                unitCost = 10.0 // system cost = 60, uncounted
            )
        )

        val summary = InventoryReconciliationCalculator.summarize(lines)
        assertEquals(4, summary.totalProductsCount)
        assertEquals(3, summary.countedProductsCount)
        assertEquals(1, summary.uncountedProductsCount)
        assertEquals(280.0, summary.totalInventoryCostValue, 0.001)
        assertEquals(1, summary.shortageCount)
        assertEquals(-30.0, summary.shortageValue, 0.001)
        assertEquals(1, summary.surplusCount)
        assertEquals(40.0, summary.surplusValue, 0.001)
        assertEquals(1, summary.matchedCount)
        assertEquals(10.0, summary.netDifferenceValue, 0.001)
    }

    @Test
    fun filterLines_usesCategoryIdSearchBarcodeAndDifferencesOnly() {
        val products = listOf(
            ProductEntity(
                id = 1L,
                name = "دب قطني",
                category = "ألعاب الأطفال",
                categoryId = "cat_toys",
                wholesalePrice = 10.0,
                retailPrice = 20.0,
                stockQuantity = 10,
                barcode = "6280000000011"
            ),
            ProductEntity(
                id = 2L,
                name = "دمية رقم 1",
                category = "ألعاب أطفال",
                categoryId = "cat_toys",
                wholesalePrice = 12.0,
                retailPrice = 25.0,
                stockQuantity = 5,
                barcode = "6280000000028"
            ),
            ProductEntity(
                id = 3L,
                name = "دفتر عربي",
                category = "أدوات مكتبية",
                categoryId = "cat_stat",
                wholesalePrice = 3.0,
                retailPrice = 6.0,
                stockQuantity = 20,
                barcode = "6280000000035"
            )
        )

        val lines = InventoryReconciliationCalculator.buildLiveLines(
            products = products,
            shopCategories = categories,
            actualCountsByProductId = mapOf(1L to 8, 2L to 5, 3L to 22)
        )

        val toysOnly = InventoryReconciliationCalculator.filterLines(
            lines = lines,
            searchQuery = "",
            selectedCategoryId = "cat_toys",
            differencesOnly = false
        )
        assertEquals(2, toysOnly.size)
        assertTrue(toysOnly.all { it.categoryId == "cat_toys" })

        val toysWithDiff = InventoryReconciliationCalculator.filterLines(
            lines = lines,
            searchQuery = "",
            selectedCategoryId = "cat_toys",
            differencesOnly = true
        )
        assertEquals(1, toysWithDiff.size)
        assertEquals(1L, toysWithDiff.first().productId)

        val byBarcode = InventoryReconciliationCalculator.filterLines(
            lines = lines,
            searchQuery = "0000000035",
            selectedCategoryId = null,
            differencesOnly = false
        )
        assertEquals(1, byBarcode.size)
        assertEquals("دفتر عربي", byBarcode.first().productName)

        val byName = InventoryReconciliationCalculator.filterLines(
            lines = lines,
            searchQuery = "دمية",
            selectedCategoryId = null,
            differencesOnly = false
        )
        assertEquals(1, byName.size)
        assertEquals(2L, byName.first().productId)
    }

    @Test
    fun docIdsAndAdjustmentReasons_matchMonthlyAndAnnualFormats() {
        assertEquals(
            "draft_monthly_2026_12",
            InventoryReconciliationCalculator.buildDraftDocId(ReconciliationPeriodType.MONTHLY, 2026, 12)
        )
        assertEquals(
            "draft_monthly_2026_03",
            InventoryReconciliationCalculator.buildDraftDocId(ReconciliationPeriodType.MONTHLY, 2026, 3)
        )
        assertEquals(
            "draft_annual_2026",
            InventoryReconciliationCalculator.buildDraftDocId(ReconciliationPeriodType.ANNUAL, 2026, 12)
        )

        assertEquals(
            "جرد شهري (ديسمبر 2026)",
            InventoryReconciliationCalculator.formatAdjustmentReason(ReconciliationPeriodType.MONTHLY, 2026, 12)
        )
        assertEquals(
            "جرد سنوي (2026)",
            InventoryReconciliationCalculator.formatAdjustmentReason(ReconciliationPeriodType.ANNUAL, 2026, 1)
        )
    }

    @Test
    fun exports_includeUtf8BomInventoryOnlySummaryAndExcludeFinancialSections() {
        val line = ReconciliationLineItem(
            productId = 1L,
            productName = "لعبة خشبية",
            barcode = "6281111111112",
            categoryId = "cat_toys",
            categoryLabel = "ألعاب أطفال",
            systemQuantity = 10,
            actualQuantity = 8,
            unitCost = 15.0
        )
        val record = InventoryReconciliationRecord(
            id = "rec_1",
            periodType = ReconciliationPeriodType.MONTHLY.storageKey,
            year = 2026,
            month = 12,
            status = ReconciliationStatus.APPROVED.storageKey,
            summary = InventoryReconciliationCalculator.summarize(listOf(line)),
            items = listOf(line),
            approvedByName = "المدير أحمد",
            approvedAtMillis = 1797750000000L
        )

        val csv = InventoryReconciliationCalculator.buildCsvContent(record, "المصنع")
        assertTrue(csv.startsWith("\uFEFF"))
        assertTrue(csv.contains("كمية النظام"))
        assertTrue(csv.contains("الكمية الفعلية"))
        assertTrue(csv.contains("الفرق"))
        assertTrue(csv.contains("سعر التكلفة"))
        assertTrue(csv.contains("قيمة الفرق"))
        assertTrue(csv.contains("لعبة خشبية"))
        assertTrue(csv.contains("-2"))
        assertFalse(csv.contains("المصروفات"))
        assertFalse(csv.contains("التسليمات"))
        assertFalse(csv.contains("الديون"))

        val whatsapp = InventoryReconciliationCalculator.buildWhatsAppText(record, "المصنع")
        assertTrue(whatsapp.contains("عدد الأصناف"))
        assertTrue(whatsapp.contains("قيمة المخزون بالتكلفة"))
        assertTrue(whatsapp.contains("الأصناف الناقصة"))
        assertTrue(whatsapp.contains("الأصناف الزائدة"))
        assertTrue(whatsapp.contains("الأصناف المطابقة"))
        assertFalse(whatsapp.contains("المصروفات"))
        assertFalse(whatsapp.contains("الديون المتبقية"))
        assertFalse(whatsapp.contains("التسليمات المستلمة"))
        assertFalse(whatsapp.contains("إجمالي المبيعات"))
    }

    @Test
    fun csvExport_neutralizesFormulaInjectionInTextCells() {
        val line = ReconciliationLineItem(
            productId = 2L,
            productName = "=CMD|' /C calc'!A0",
            barcode = "+12345",
            categoryId = "cat_1",
            categoryLabel = "@SUM(1+1)",
            systemQuantity = 5,
            actualQuantity = 3,
            unitCost = 10.0
        )
        val record = InventoryReconciliationRecord(
            id = "rec_2",
            periodType = ReconciliationPeriodType.MONTHLY.storageKey,
            year = 2026,
            month = 12,
            status = ReconciliationStatus.DRAFT.storageKey,
            summary = InventoryReconciliationCalculator.summarize(listOf(line)),
            items = listOf(line)
        )
        val csv = InventoryReconciliationCalculator.buildCsvContent(record, "-متجر")
        assertTrue(csv.contains("\"'=CMD|' /C calc'!A0\""))
        assertTrue(csv.contains("\"'+12345\""))
        assertTrue(csv.contains("\"'@SUM(1+1)\""))
        assertTrue(csv.contains("\"'-متجر\""))
    }
}
