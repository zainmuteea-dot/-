package com.example.ui.util

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.random.Random

object FormatUtils {
    private val symbols = DecimalFormatSymbols(Locale.US)
    private val wholeOrDecimalFormat = DecimalFormat("#,##0.##", symbols)
    private val percentFormat = DecimalFormat("0.0", symbols)
    private val dateFormat = SimpleDateFormat("yyyy/MM/dd", Locale.US)
    private val dateTimeFormat = SimpleDateFormat("yyyy/MM/dd • hh:mm a", Locale.US)

    fun formatCurrency(amount: Double): String {
        val formatted = wholeOrDecimalFormat.format(amount)
        return "$formatted ر.ي"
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
}
