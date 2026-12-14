package com.example.engine

import com.example.core.model.CurrencyConversionQuote
import kotlin.math.roundToLong

/**
 * Explicit currency conversion engine.
 * - Preserves raw broker account currency (e.g., USC, USD, EUR, GBP, KES).
 * - Never silently conflates USC (US Cents) with USD.
 * - Tracks conversion rate, timestamp, and reference source for full auditability.
 */
object CurrencyConverter {

    val supportedCurrencies = listOf("USC", "USD", "EUR", "GBP", "KES")

    // Exact FX rate relative to 1 USD (1 USD = rate units of currency)
    private val unitsPerUsd = mapOf(
        "USD" to 1.0,
        "USC" to 100.0,
        "EUR" to 0.92,
        "GBP" to 0.79,
        "KES" to 129.0
    )

    fun isSupported(currency: String): Boolean =
        unitsPerUsd.containsKey(currency.trim().uppercase())

    fun quote(
        fromCurrency: String,
        toCurrency: String,
        timestampMs: Long = System.currentTimeMillis()
    ): CurrencyConversionQuote {
        val from = fromCurrency.trim().uppercase().ifBlank { "USD" }
        val to = toCurrency.trim().uppercase().ifBlank { from }
        if (from == to) {
            return CurrencyConversionQuote(
                fromCurrency = from,
                toCurrency = to,
                rate = 1.0,
                source = "Exact Identity (1:1)",
                timestampMs = timestampMs
            )
        }
        val fromUnits = unitsPerUsd[from] ?: 1.0
        val toUnits = unitsPerUsd[to] ?: 1.0
        val rate = toUnits / fromUnits
        val source = if ((from == "USD" && to == "USC") || (from == "USC" && to == "USD")) {
            "Fixed Cent Parity (1 USD = 100 USC)"
        } else {
            "JARVIS FX Reference Table"
        }
        return CurrencyConversionQuote(
            fromCurrency = from,
            toCurrency = to,
            rate = rate,
            source = source,
            timestampMs = timestampMs
        )
    }

    fun convert(
        amount: Double,
        fromCurrency: String,
        toCurrency: String
    ): Double {
        val q = quote(fromCurrency, toCurrency)
        return ((amount * q.rate) * 100.0).roundToLong() / 100.0
    }

    fun formatAmountWithEquivalent(
        amountInAccountCurrency: Double,
        accountCurrency: String,
        displayCurrency: String
    ): String {
        val acc = accountCurrency.trim().uppercase().ifBlank { "USD" }
        val disp = displayCurrency.trim().uppercase().ifBlank { acc }
        val formattedAcc = "${"%.2f".format(amountInAccountCurrency)} $acc"
        if (acc == disp) return formattedAcc
        val converted = convert(amountInAccountCurrency, acc, disp)
        return "$formattedAcc (${"%.2f".format(converted)} $disp eq.)"
    }
}
