package com.itskxi.money.domain

/**
 * Parses an amount typed by the owner into sen.
 *
 * Accepts "12", "12.5", "12.", ".5", "1,234.50" and a leading minus ("-80" or the typographic
 * "\u221280") for money owed. Commas are ignored. At most two decimals are allowed.
 *
 * @return the amount in sen, or null when the text is empty, has more than two decimals,
 *   contains anything else, or is too large to hold.
 */
fun parseAmountSen(text: String): Long? {
    val compact = text.trim().replace(",", "")
    val negative = compact.startsWith("-") || compact.startsWith("\u2212")
    val body = if (negative) compact.substring(1) else compact
    val match = AMOUNT_PATTERN.matchEntire(body) ?: return null
    val whole = match.groupValues[1]
    val fraction = match.groupValues[2]
    if (whole.isEmpty() && fraction.isEmpty()) return null
    val wholeValue = whole.ifEmpty { "0" }.toLongOrNull() ?: return null
    return try {
        val sen = Math.addExact(Math.multiplyExact(wholeValue, 100L), fraction.padEnd(2, '0').toLong())
        if (negative) Math.negateExact(sen) else sen
    } catch (_: ArithmeticException) {
        null
    }
}

/**
 * Plain editable text for an amount, the reverse of [parseAmountSen]: "1234.5" style, no commas,
 * so a prefilled text field can be parsed back unchanged.
 */
fun amountInputText(sen: Long): String = formatSen(sen).replace(",", "")

private val AMOUNT_PATTERN = Regex("""(\d*)(?:\.(\d{0,2}))?""")
