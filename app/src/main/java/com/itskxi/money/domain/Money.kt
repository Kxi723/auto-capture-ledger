package com.itskxi.money.domain

/**
 * Formats an amount held in sen (1/100 of the currency unit) as "1,234.50".
 *
 * Money is always stored and calculated as whole sen in a [Long], never as a
 * floating point number, so 0.1 + 0.2 style rounding errors cannot happen.
 *
 * @param sen amount in sen; may be negative.
 * @return the amount with thousands separators and exactly two decimals, e.g. "-987.00".
 */
fun formatSen(sen: Long): String {
    // Work on the decimal text so Long.MIN_VALUE needs no special case.
    val digits = sen.toString().removePrefix("-").padStart(3, '0')
    val whole = digits.dropLast(2)
    val cents = digits.takeLast(2)
    val grouped = whole.reversed().chunked(3).joinToString(",").reversed()
    val sign = if (sen < 0) "-" else ""
    return "$sign$grouped.$cents"
}
