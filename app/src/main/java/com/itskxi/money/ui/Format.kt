package com.itskxi.money.ui

import com.itskxi.money.domain.formatSen

/** Stands for the digits of an amount while the owner has amounts hidden (eye button on Accounts). */
const val HIDDEN_AMOUNT = "***"

/**
 * An amount as the design shows it: "RM 1,234.50", "\u2212RM 12.00" (typographic minus) or
 * "S$ 40.00".
 *
 * @param sen amount in the currency's sen.
 * @param currency "MYR" or "SGD"; anything else is shown as RM.
 * @param hide true while amounts are hidden; keeps the currency and nothing else: "RM ***".
 * @param signed true to put "+" before positive amounts (income, an adjustment up).
 */
fun formatMoney(sen: Long, currency: String = "MYR", hide: Boolean = false, signed: Boolean = false): String {
    val symbol = if (currency == "SGD") "S$" else "RM"
    if (hide) return "$symbol $HIDDEN_AMOUNT"
    val sign = when {
        sen < 0 -> "\u2212"
        signed && sen > 0 -> "+"
        else -> ""
    }
    return "$sign$symbol ${formatSen(sen).removePrefix("-")}"
}
