package com.example.data.model

import android.content.Context
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

enum class CurrencyCode(
    val code: String,
    val symbolArabic: String,
    val displayNameArabic: String,
    val defaultRatePerOneInYer: Double
) {
    YER("YER", "ر.ي", "ريال يمني", 1.0),
    SAR("SAR", "ر.س", "ريال سعودي", 140.0),
    USD("USD", "$", "دولار أمريكي", 535.0);

    companion object {
        fun fromCode(raw: String?): CurrencyCode =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: YER
    }
}

data class CurrencyConfig(
    val activeCurrency: CurrencyCode = CurrencyCode.YER,
    val sarToYerRate: Double = 140.0,
    val usdToYerRate: Double = 535.0,
    val showSecondaryCurrency: Boolean = false,
    val secondaryCurrency: CurrencyCode = CurrencyCode.SAR
) {
    fun rateInYer(currency: CurrencyCode): Double = when (currency) {
        CurrencyCode.YER -> 1.0
        CurrencyCode.SAR -> sarToYerRate.coerceAtLeast(0.01)
        CurrencyCode.USD -> usdToYerRate.coerceAtLeast(0.01)
    }

    /**
     * Converts an amount stored in base shop currency (YER) into [target].
     */
    fun convertFromYer(amountInYer: Double, target: CurrencyCode = activeCurrency): Double {
        if (target == CurrencyCode.YER) return amountInYer
        return amountInYer / rateInYer(target)
    }

    /**
     * Converts an amount from [from] into [to] using the configured exchange rates.
     */
    fun convert(amount: Double, from: CurrencyCode, to: CurrencyCode): Double {
        if (from == to) return amount
        val inYer = amount * rateInYer(from)
        return convertFromYer(inYer, to)
    }

    fun format(amountInYer: Double, currency: CurrencyCode = activeCurrency): String {
        val converted = convertFromYer(amountInYer, currency)
        val symbols = DecimalFormatSymbols(Locale.US)
        val pattern = if (currency == CurrencyCode.YER) "#,##0.##" else "#,##0.00"
        val formatted = DecimalFormat(pattern, symbols).format(converted)
        return if (currency == CurrencyCode.USD) "$$formatted" else "$formatted ${currency.symbolArabic}"
    }

    fun formatSecondaryEquivalentOrNull(amountInYer: Double): String? {
        if (!showSecondaryCurrency || secondaryCurrency == activeCurrency) return null
        return format(amountInYer, secondaryCurrency)
    }
}

object CurrencyPreferences {
    private const val PREFS_NAME = "almasnaa_currency_prefs"
    private const val KEY_ACTIVE = "active_currency"
    private const val KEY_SAR_RATE = "sar_to_yer_rate"
    private const val KEY_USD_RATE = "usd_to_yer_rate"
    private const val KEY_SHOW_SECONDARY = "show_secondary_currency"
    private const val KEY_SECONDARY = "secondary_currency"

    @Volatile
    var currentConfig: CurrencyConfig = CurrencyConfig()

    fun load(context: Context): CurrencyConfig {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val config = CurrencyConfig(
            activeCurrency = CurrencyCode.fromCode(prefs.getString(KEY_ACTIVE, CurrencyCode.YER.code)),
            sarToYerRate = prefs.getFloat(KEY_SAR_RATE, 140f).toDouble().takeIf { it > 0.0 } ?: 140.0,
            usdToYerRate = prefs.getFloat(KEY_USD_RATE, 535f).toDouble().takeIf { it > 0.0 } ?: 535.0,
            showSecondaryCurrency = prefs.getBoolean(KEY_SHOW_SECONDARY, false),
            secondaryCurrency = CurrencyCode.fromCode(prefs.getString(KEY_SECONDARY, CurrencyCode.SAR.code))
        )
        currentConfig = config
        return config
    }

    fun save(context: Context, config: CurrencyConfig): CurrencyConfig {
        val safeConfig = config.copy(
            sarToYerRate = config.sarToYerRate.coerceIn(1.0, 1_000_000.0),
            usdToYerRate = config.usdToYerRate.coerceIn(1.0, 1_000_000.0)
        )
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_ACTIVE, safeConfig.activeCurrency.code)
            .putFloat(KEY_SAR_RATE, safeConfig.sarToYerRate.toFloat())
            .putFloat(KEY_USD_RATE, safeConfig.usdToYerRate.toFloat())
            .putBoolean(KEY_SHOW_SECONDARY, safeConfig.showSecondaryCurrency)
            .putString(KEY_SECONDARY, safeConfig.secondaryCurrency.code)
            .apply()
        currentConfig = safeConfig
        return safeConfig
    }
}
