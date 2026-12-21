package com.itskxi.money.domain

/**
 * The add sheet's number pad (docs/DESIGN.md section 6): digits, a decimal point, "+" to add
 * several amounts, backspace and clear. The typed text is kept as a plain expression such as
 * "12.50+3", and every key goes through [press] so the text can never become invalid.
 */
object AmountKeypad {
    /** Keys of the pad. */
    const val BACKSPACE = '<'
    const val CLEAR = 'C'
    const val PLUS = '+'
    const val DOT = '.'

    /** Longest whole-number part of one amount (999,999,999). */
    const val MAX_WHOLE_DIGITS = 9

    /** Most amounts that can be added together in one entry. */
    const val MAX_TERMS = 20

    /**
     * @param expression current text, as returned by an earlier [press] (empty to start).
     * @param key '0'..'9', [DOT], [PLUS], [BACKSPACE] or [CLEAR].
     * @return the new text; unchanged when the key would make it invalid.
     */
    fun press(expression: String, key: Char): String {
        val term = expression.substringAfterLast(PLUS)
        return when (key) {
            CLEAR -> ""
            BACKSPACE -> expression.dropLast(1)
            PLUS -> when {
                expression.isEmpty() || expression.endsWith(PLUS) -> expression
                expression.count { it == PLUS } + 1 >= MAX_TERMS -> expression
                else -> expression + PLUS
            }
            DOT -> when {
                DOT in term -> expression
                term.isEmpty() -> expression + "0."
                else -> expression + DOT
            }
            in '0'..'9' -> when {
                DOT in term && term.substringAfter(DOT).length >= 2 -> expression
                term == "0" -> expression.dropLast(1) + key
                DOT !in term && term.length >= MAX_WHOLE_DIGITS -> expression
                else -> expression + key
            }
            else -> expression
        }
    }

    /**
     * The sum of every amount in [expression], in sen.
     *
     * @return null when nothing has been typed yet; a trailing "+" or "." is ignored.
     */
    fun totalSen(expression: String): Long? {
        val terms = expression.split(PLUS).filter { it.isNotEmpty() && it != "." }
        if (terms.isEmpty()) return null
        return terms.fold(0L) { sum, term -> Math.addExact(sum, parseAmountSen(term) ?: 0L) }
    }

    /** True when the text adds more than one amount, so the screen should show the sum. */
    fun hasSum(expression: String): Boolean = expression.trimEnd(PLUS).contains(PLUS)

    /** The expression for display, e.g. "12.50 + 3". */
    fun display(expression: String): String = expression.replace("+", " + ")

    /** Keypad text that reproduces [sen] when editing an existing entry, e.g. "12.5". */
    fun fromSen(sen: Long): String {
        if (sen <= 0) return ""
        val whole = sen / 100
        val cents = sen % 100
        return when {
            cents == 0L -> whole.toString()
            cents % 10 == 0L -> "$whole.${cents / 10}"
            else -> "$whole.${cents.toString().padStart(2, '0')}"
        }
    }
}
