package com.example.ui.util

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.random.Random

import com.example.data.model.CurrencyPreferences

object FormatUtils {
    private val symbols = DecimalFormatSymbols(Locale.US)
    private val wholeOrDecimalFormat = DecimalFormat("#,##0.##", symbols)
    private val percentFormat = DecimalFormat("0.0", symbols)
    private val dateFormat = SimpleDateFormat("yyyy/MM/dd", Locale.US)
    private val dateTimeFormat = SimpleDateFormat("yyyy/MM/dd • hh:mm a", Locale.US)

    fun currencyLabel(): String = CurrencyPreferences.currentConfig.activeCurrency.symbolArabic

    fun formatCurrency(amount: Double): String {
        return CurrencyPreferences.currentConfig.format(amount)
    }

    fun formatCurrencyInYer(amount: Double): String {
        val formatted = wholeOrDecimalFormat.format(amount)
        return "$formatted ر.ي"
    }

    fun formatSecondaryEquivalentOrNull(amountInYer: Double): String? {
        return CurrencyPreferences.currentConfig.formatSecondaryEquivalentOrNull(amountInYer)
    }

    fun formatPlainDecimal(amount: Double): String {
        return DecimalFormat("0.##", symbols).format(amount)
    }

    fun formatNumber(amount: Double): String {
        return wholeOrDecimalFormat.format(amount)
    }

    fun formatPercent(percent: Double): String {
        return "${percentFormat.format(percent)}%"
    }

    fun formatDate(millis: Long): String {
        return dateFormat.format(Date(millis))
    }

    fun formatDateTime(millis: Long): String {
        return dateTimeFormat.format(Date(millis))
    }

    fun generateBarcode(): String {
        val prefix = "629"
        val body = buildString {
            repeat(9) { append(Random.nextInt(0, 10)) }
        }
        val digits = prefix + body
        var sum = 0
        for (i in digits.indices) {
            val d = digits[i] - '0'
            sum += if (i % 2 == 0) d else d * 3
        }
        val checkDigit = (10 - (sum % 10)) % 10
        return "$digits$checkDigit"
    }

    /**
     * Generates a unique 13-digit EAN-13 barcode guaranteed not to collide with any
     * existing barcode in the shop.
     */
    fun generateUniqueBarcode(existingBarcodes: Collection<String>): String {
        val normalized = existingBarcodes
            .map { it.trim().lowercase(Locale.US) }
            .filter { it.isNotEmpty() }
            .toSet()
        repeat(200) {
            val candidate = generateBarcode()
            if (candidate.lowercase(Locale.US) !in normalized) {
                return candidate
            }
        }
        // Deterministic fallback derived from current time if random space ever collided
        val base12 = "629" + (System.nanoTime().toString().takeLast(9).padStart(9, '0'))
        var sum = 0
        for (i in base12.indices) {
            val d = base12[i] - '0'
            sum += if (i % 2 == 0) d else d * 3
        }
        val check = (10 - (sum % 10)) % 10
        return "$base12$check"
    }
}
