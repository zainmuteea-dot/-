package com.example

import com.example.data.local.InvoiceEntity
import com.example.data.local.InvoiceItemEntity
import com.example.data.local.InvoiceWithItems
import com.example.data.model.CurrencyCode
import com.example.data.model.CurrencyConfig
import com.example.data.model.CurrencyPreferences
import com.example.data.model.ExpenseCalculator
import com.example.data.model.ExpenseCategory
import com.example.data.model.ExpenseRecord
import com.example.ui.util.BluetoothThermalPrinter
import com.example.ui.util.ThermalPaperWidth
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class NewFeaturesTest {

    @After
    fun resetCurrency() {
        CurrencyPreferences.currentConfig = CurrencyConfig()
    }

    @Test
    fun currencyConfig_convertsAndFormatsAcrossYerSarUsd() {
        val cfg = CurrencyConfig(
            activeCurrency = CurrencyCode.YER,
            sarToYerRate = 140.0,
            usdToYerRate = 535.0,
            showSecondaryCurrency = true,
            secondaryCurrency = CurrencyCode.SAR
        )

        assertEquals(1400.0, cfg.convertFromYer(1400.0, CurrencyCode.YER), 0.001)
        assertEquals(10.0, cfg.convertFromYer(1400.0, CurrencyCode.SAR), 0.001)
        assertEquals(2.0, cfg.convertFromYer(1070.0, CurrencyCode.USD), 0.001)
        assertEquals(1400.0, cfg.convert(10.0, CurrencyCode.SAR, CurrencyCode.YER), 0.001)

        assertEquals("1,400 ر.ي", cfg.format(1400.0, CurrencyCode.YER))
        assertEquals("10.00 ر.س", cfg.format(1400.0, CurrencyCode.SAR))
        assertEquals("$2.00", cfg.format(1070.0, CurrencyCode.USD))

        val secondary = cfg.formatSecondaryEquivalentOrNull(1400.0)
        assertEquals("10.00 ر.س", secondary)

        val sameSecondary = cfg.copy(secondaryCurrency = CurrencyCode.YER)
        assertNull(sameSecondary.formatSecondaryEquivalentOrNull(1400.0))

        val hiddenSecondary = cfg.copy(showSecondaryCurrency = false)
        assertNull(hiddenSecondary.formatSecondaryEquivalentOrNull(1400.0))
    }

    @Test
    fun escPosReceipt_containsInitInvoiceTotalsSecondaryAndCutCommands() {
        CurrencyPreferences.currentConfig = CurrencyConfig(
            activeCurrency = CurrencyCode.YER,
            sarToYerRate = 140.0,
            usdToYerRate = 535.0,
            showSecondaryCurrency = true,
            secondaryCurrency = CurrencyCode.SAR
        )

        val invoiceWithItems = InvoiceWithItems(
            invoice = InvoiceEntity(
                id = 7L,
                invoiceNumber = "INV-2026-007",
                customerName = "Ahmed",
                paymentMethod = "DEBT",
                subtotal = 1500.0,
                discount = 100.0,
                totalAmount = 1400.0,
                totalProfit = 350.0,
                itemCount = 2,
                cashierName = "Saleh",
                createdAt = 1_767_000_000_000L,
                cashPaidAmount = 400.0,
                debtAmount = 1000.0
            ),
            items = listOf(
                InvoiceItemEntity(
                    id = 1L,
                    invoiceId = 7L,
                    productId = 10L,
                    productName = "Notebook A4",
                    quantity = 2,
                    unitWholesalePrice = 575.0,
                    unitRetailPrice = 750.0,
                    lineTotal = 1500.0,
                    lineProfit = 350.0
                )
            )
        )

        val bytes = BluetoothThermalPrinter.buildEscPosReceiptBytes(
            invoiceWithItems = invoiceWithItems,
            shopName = "Almasnaa Store",
            paperWidth = ThermalPaperWidth.MM_58
        )

        // Starts with ESC @ (init: 0x1B 0x40)
        assertTrue(bytes.size > 20)
        assertEquals(0x1B.toByte(), bytes[0])
        assertEquals(0x40.toByte(), bytes[1])

        // Ends with GS V B 0 (partial cut: 0x1D 0x56 0x42 0x00)
        val tail = bytes.takeLast(4)
        assertEquals(listOf(0x1D.toByte(), 0x56.toByte(), 0x42.toByte(), 0x00.toByte()), tail)

        val text = String(bytes, Charsets.UTF_8)
        assertTrue(text.contains("Almasnaa Store"))
        assertTrue(text.contains("INV-2026-007"))
        assertTrue(text.contains("Notebook A4"))
        assertTrue(text.contains("TOTAL:"))
        assertTrue(text.contains("1,400"))
        assertTrue(text.contains("Equivalent:"))
        assertTrue(text.contains("10.00"))
        assertTrue(text.contains("Remaining Debt:"))
    }

    @Test
    fun escPosTestPage_containsInitWidthAndCutCommand() {
        val bytes = BluetoothThermalPrinter.buildEscPosTestPageBytes(
            shopName = "Test Shop",
            paperWidth = ThermalPaperWidth.MM_80
        )
        assertEquals(0x1B.toByte(), bytes[0])
        assertEquals(0x40.toByte(), bytes[1])
        val tail = bytes.takeLast(4)
        assertEquals(listOf(0x1D.toByte(), 0x56.toByte(), 0x42.toByte(), 0x00.toByte()), tail)
        val text = String(bytes, Charsets.UTF_8)
        assertTrue(text.contains("Thermal Printer Test OK"))
        assertTrue(text.contains("48 chars/line"))
    }

    @Test
    fun expenseCalculator_summarizesPeriodsAndNeutralizesCsvFormulas() {
        val cal = Calendar.getInstance().apply {
            set(2026, Calendar.MAY, 15, 12, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val now = cal.timeInMillis

        val earlierThisMonth = Calendar.getInstance().apply {
            timeInMillis = now
            set(Calendar.DAY_OF_MONTH, 2)
        }.timeInMillis

        val lastMonth = Calendar.getInstance().apply {
            timeInMillis = now
            add(Calendar.MONTH, -1)
        }.timeInMillis

        val expenses = listOf(
            ExpenseRecord(
                id = "e1",
                title = "=CMD|' /C calc'!A0",
                category = ExpenseCategory.ELECTRICITY.storageKey,
                amount = 12000.0,
                notes = "+dangerous",
                paidAtMillis = now,
                createdByName = "Manager"
            ),
            ExpenseRecord(
                id = "e2",
                title = "Shop Rent",
                category = ExpenseCategory.RENT.storageKey,
                amount = 80000.0,
                notes = "-note",
                paidAtMillis = earlierThisMonth,
                createdByName = "@admin"
            ),
            ExpenseRecord(
                id = "e3",
                title = "Previous Month Transport",
                category = ExpenseCategory.TRANSPORT.storageKey,
                amount = 5000.0,
                notes = "",
                paidAtMillis = lastMonth,
                createdByName = "Manager"
            )
        )

        val summary = ExpenseCalculator.summarize(expenses, nowMillis = now)
        assertEquals(3, summary.count)
        assertEquals(12000.0, summary.todayTotal, 0.001)
        assertEquals(92000.0, summary.thisMonthTotal, 0.001)
        assertEquals(97000.0, summary.allTimeTotal, 0.001)
        assertEquals(ExpenseCategory.RENT, summary.byCategory.first().first)
        assertEquals(80000.0, summary.byCategory.first().second, 0.001)

        val csv = ExpenseCalculator.buildCsvContent(expenses, shopName = "متجر المصنعة")
        assertNotNull(csv)
        assertTrue("CSV must start with UTF-8 BOM", csv.startsWith("\uFEFF"))
        assertFalse("Raw formula prefix must be neutralized", csv.contains(",=CMD"))
        assertFalse("Raw + formula must be neutralized", csv.contains(",+dangerous"))
        assertFalse("Raw - formula must be neutralized", csv.contains(",-note"))
        assertFalse("Raw @ formula must be neutralized", csv.contains(",@admin"))
        assertTrue(csv.contains("'=CMD"))
    }
}
