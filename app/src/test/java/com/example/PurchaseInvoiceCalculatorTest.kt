package com.example

import com.example.data.local.ProductEntity
import com.example.data.model.PurchaseInvoiceCalculator
import com.example.data.model.PurchaseInvoiceLineDraft
import com.example.data.model.PurchaseUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PurchaseInvoiceCalculatorTest {

    @Test
    fun dozenConversion_exactDivision_preservesPackPriceAndKeepsLineTotal() {
        val draft = PurchaseInvoiceLineDraft(
            name = "شاي كبوس",
            quantity = 2,
            purchaseUnit = PurchaseUnit.DOZEN,
            unitsPerPack = 12,
            purchaseUnitPrice = 1200.0,
            lineTotal = 2400.0,
            retailPrice = 150.0,
            category = "مشروبات"
        )

        assertEquals(24, draft.stockUnitsToAdd)
        assertEquals(100.0, draft.wholesaleUnitCost, 0.001)
        assertFalse(draft.isCostRounded)
        assertEquals(1200.0, draft.originalPackPrice, 0.001)
        assertEquals(2400.0, draft.effectiveLineTotal, 0.001)
        assertEquals(50.0, draft.unitProfit, 0.001)
    }

    @Test
    fun dozenConversion_nonInteger_roundsToNearestRiyalAndUsesRoundedCostForProfit() {
        val draft = PurchaseInvoiceLineDraft(
            name = "بسكويت أبو ولد",
            quantity = 1,
            purchaseUnit = PurchaseUnit.DOZEN,
            unitsPerPack = 12,
            purchaseUnitPrice = 1000.0,
            lineTotal = 1000.0,
            retailPrice = 100.0,
            category = "بسكويت"
        )

        assertEquals(12, draft.stockUnitsToAdd)
        assertEquals(83.0, draft.wholesaleUnitCost, 0.001) // 1000 / 12 = 83.333 -> 83
        assertTrue(draft.isCostRounded)
        assertEquals(17.0, draft.unitProfit, 0.001) // 100 - 83
        assertEquals(1000.0, draft.originalPackPrice, 0.001)
        assertEquals(1000.0, draft.effectiveLineTotal, 0.001)
        assertTrue(
            PurchaseInvoiceCalculator.buildWholesaleFormulaExplanation(draft)
                .contains("مقرّب لأقرب ريال")
        )
    }

    @Test
    fun cartonConversion_customPackSize_calculatesStockAndCost() {
        val draft = PurchaseInvoiceLineDraft(
            name = "مياه شملان",
            quantity = 3,
            purchaseUnit = PurchaseUnit.CARTON,
            unitsPerPack = 24,
            purchaseUnitPrice = 2400.0,
            lineTotal = 7200.0,
            retailPrice = 150.0,
            category = "مياه"
        )

        assertEquals(72, draft.stockUnitsToAdd)
        assertEquals(100.0, draft.wholesaleUnitCost, 0.001)
        assertEquals(50.0, draft.unitProfit, 0.001)
    }

    @Test
    fun compareTotals_andSubmitGate_blocksMismatchAndUncertainItems() {
        val goodLine = PurchaseInvoiceLineDraft(
            name = "سكر الأسرة",
            quantity = 2,
            purchaseUnit = PurchaseUnit.PIECE,
            purchaseUnitPrice = 500.0,
            lineTotal = 1000.0,
            retailPrice = 600.0,
            category = "مواد غذائية"
        )

        val matched = PurchaseInvoiceCalculator.compareTotals(1000.0, listOf(goodLine))
        assertTrue(matched.isMatched)
        assertEquals(0.0, matched.absDifference, 0.001)
        assertTrue(PurchaseInvoiceCalculator.canSubmitAll(listOf(goodLine), matched, false).canSubmit)

        val mismatch = PurchaseInvoiceCalculator.compareTotals(1250.0, listOf(goodLine))
        assertFalse(mismatch.isMatched)
        assertEquals(250.0, mismatch.absDifference, 0.001)
        assertFalse(PurchaseInvoiceCalculator.canSubmitAll(listOf(goodLine), mismatch, false).canSubmit)
        assertTrue(PurchaseInvoiceCalculator.canSubmitAll(listOf(goodLine), mismatch, true).canSubmit)

        val uncertainLine = goodLine.copy(
            isUncertain = true,
            uncertainReason = "الرقم غير واضح",
            confirmedByManager = false
        )
        assertFalse(PurchaseInvoiceCalculator.canSubmitAll(listOf(uncertainLine), matched, false).canSubmit)
        assertTrue(
            PurchaseInvoiceCalculator.canSubmitAll(
                listOf(uncertainLine.copy(confirmedByManager = true)),
                matched,
                false
            ).canSubmit
        )
    }

    @Test
    fun findMatchingProduct_matchesByBarcodeOrNormalizedName() {
        val existing = listOf(
            ProductEntity(
                id = 1,
                name = "  حليب   المراعي ",
                category = "ألبان",
                wholesalePrice = 400.0,
                retailPrice = 500.0,
                stockQuantity = 10,
                barcode = "6291111111111"
            )
        )

        val byBarcode = PurchaseInvoiceLineDraft(name = "اسم مختلف", barcode = "6291111111111")
        assertNotNull(PurchaseInvoiceCalculator.findMatchingProduct(byBarcode, existing))

        val byName = PurchaseInvoiceLineDraft(name = "حليب المراعي", barcode = "")
        assertNotNull(PurchaseInvoiceCalculator.findMatchingProduct(byName, existing))

        val noMatch = PurchaseInvoiceLineDraft(name = "جبن بوك", barcode = "6292222222222")
        assertNull(PurchaseInvoiceCalculator.findMatchingProduct(noMatch, existing))
    }

    @Test
    fun parseOcrJson_flagsUncertainAndArithmeticMismatch() {
        val json = """
            {
              "supplierName": "مؤسسة الأمل",
              "invoiceTotal": 5000,
              "items": [
                {
                  "name": "زيت عافية",
                  "quantity": 2,
                  "unit": "piece",
                  "unitsPerPack": 1,
                  "unitPrice": 1500,
                  "lineTotal": 3000,
                  "barcode": "",
                  "isUncertain": false,
                  "uncertainReason": ""
                },
                {
                  "name": "صابون لوكس",
                  "quantity": 2,
                  "unit": "dozen",
                  "unitsPerPack": 12,
                  "unitPrice": 1000,
                  "lineTotal": 2500,
                  "barcode": "",
                  "isUncertain": false,
                  "uncertainReason": ""
                }
              ]
            }
        """.trimIndent()

        val parsed = PurchaseInvoiceCalculator.parseOcrJson(json, defaultCategory = "عام")
        assertEquals("مؤسسة الأمل", parsed.supplierName)
        assertEquals(5000.0, parsed.declaredTotal ?: 0.0, 0.001)
        assertEquals(2, parsed.items.size)
        assertFalse(parsed.items[0].requiresReview)
        assertTrue(parsed.items[1].requiresReview)
        assertEquals(PurchaseUnit.DOZEN, parsed.items[1].purchaseUnit)
        assertEquals(24, parsed.items[1].stockUnitsToAdd)
    }

    @Test
    fun generateBatchBarcodes_generates9DistinctEan13For9Lines() {
        val lines = (1..9).map { idx ->
            PurchaseInvoiceLineDraft(
                id = "line_$idx",
                name = "منتج مستقل رقم $idx",
                quantity = 1,
                purchaseUnit = PurchaseUnit.PIECE,
                purchaseUnitPrice = 100.0,
                lineTotal = 100.0,
                retailPrice = 150.0,
                category = "عام"
            )
        }
        val map = PurchaseInvoiceCalculator.generateBatchBarcodes(lines, emptyList())
        assertEquals(9, map.size)
        val barcodes = map.values.toSet()
        assertEquals(9, barcodes.size)
        assertTrue(barcodes.all { it.length == 13 && it.all(Char::isDigit) })
    }
}
