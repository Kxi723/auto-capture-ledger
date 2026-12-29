package com.itskxi.money.ui

import com.itskxi.money.domain.Currencies
import com.itskxi.money.domain.formatSen
import com.itskxi.money.domain.symbolOf

/** Stands for the digits of an amount while the owner has amounts hidden (eye button on Accounts). */
const val HIDDEN_AMOUNT = "***"

/**
 * An amount as the design shows it: "RM 1,234.50", "\u2212RM 12.00" (typographic minus) or
 * "S$ 40.00".
 *
 * @param sen amount in the currency's sen.
 * @param currency its code; the main one unless given.
 * @param hide true while amounts are hidden; keeps the currency and nothing else: "RM ***".
 * @param signed true to put "+" before positive amounts (income, an adjustment up).
 */
fun formatMoney(sen: Long, currency: String = Currencies.home, hide: Boolean = false, signed: Boolean = false): String {
    val symbol = symbolOf(currency)
    if (hide) return "$symbol $HIDDEN_AMOUNT"
    val sign = when {
        sen < 0 -> "\u2212"
        signed && sen > 0 -> "+"
        else -> ""
    }
    val digits = formatSen(sen).removePrefix("-")
    return "$sign$symbol ${if (Currencies.of(currency)?.wholeOnly == true) digits.removeSuffix(".00") else digits}"
}
