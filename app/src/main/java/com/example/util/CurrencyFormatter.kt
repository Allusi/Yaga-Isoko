package com.example.util

import java.text.NumberFormat
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Converts and formats marketplace prices across BIF, USD, and EUR
 * using BIF as the base Burundi Franc currency.
 */
object CurrencyFormatter {

    private const val BIF_PER_USD = 2900.0
    private const val BIF_PER_EUR = 3150.0

    fun toBif(amount: Double, sourceCurrency: String): Double {
        return when (sourceCurrency.uppercase(Locale.US)) {
            "USD" -> amount * BIF_PER_USD
            "EUR" -> amount * BIF_PER_EUR
            else -> amount
        }
    }

    fun fromBif(amountBif: Double, targetCurrency: String): Double {
        return when (targetCurrency.uppercase(Locale.US)) {
            "USD" -> amountBif / BIF_PER_USD
            "EUR" -> amountBif / BIF_PER_EUR
            else -> amountBif
        }
    }

    fun convert(amount: Double, sourceCurrency: String, targetCurrency: String): Double {
        if (sourceCurrency.equals(targetCurrency, ignoreCase = true)) return amount
        val bif = toBif(amount, sourceCurrency)
        return fromBif(bif, targetCurrency)
    }

    fun formatPrice(
        amount: Double,
        targetCurrency: String = "BIF",
        sourceCurrency: String = "BIF"
    ): String {
        val normalizedTarget = targetCurrency.uppercase(Locale.US).ifBlank { "BIF" }
        val converted = convert(amount, sourceCurrency, normalizedTarget)
        val numberFormat = NumberFormat.getNumberInstance(Locale.US)
        return when (normalizedTarget) {
            "USD" -> String.format(Locale.US, "$%,.2f USD", converted)
            "EUR" -> String.format(Locale.US, "€%,.2f EUR", converted)
            else -> "${numberFormat.format(converted.roundToInt())} BIF"
        }
    }

    fun formatCompactPrice(
        amountBif: Double,
        targetCurrency: String = "BIF"
    ): String {
        return when (targetCurrency.uppercase(Locale.US)) {
            "USD" -> String.format(Locale.US, "$%.0f USD", fromBif(amountBif, "USD"))
            "EUR" -> String.format(Locale.US, "€%.0f EUR", fromBif(amountBif, "EUR"))
            else -> "${NumberFormat.getNumberInstance(Locale.US).format(amountBif.roundToInt())} F"
        }
    }
}
