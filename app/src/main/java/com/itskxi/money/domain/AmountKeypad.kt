package com.itskxi.money.domain

import java.math.BigDecimal
import java.math.RoundingMode

/**
 * The add sheet's number pad (docs/DESIGN.md section 6). Amounts are typed from the last sen on, as on a payment
 * terminal: 1, 0, 0 is 1.00, so there is no key for a decimal point. "+" and "\u2212" are followed by another amount,
 * "\u00D7" and "\u00F7" by a plain number: 4.50 \u00D7 3. Multiplying and dividing come first, as in any sum.
 *
 * The typed text is kept as digits and operators, such as "450*3+100", and every key goes through [press], so it can
 * never become invalid.
 */
object AmountKeypad {
    /** Keys of the pad, besides the digits. */
    const val BACKSPACE = '<'
    const val CLEAR = 'C'
    const val PLUS = '+'
    const val MINUS = '-'
    const val TIMES = '*'
    const val DIVIDE = '/'
    const val EQUALS = '='

    /** Two zeros at once. */
    const val DOUBLE_ZERO = 'H'

    /** Digits of one amount: 999,999,999.99. */
    const val MAX_AMOUNT_DIGITS = 11

    /** Digits of a number to multiply or divide by. */
    const val MAX_COUNT_DIGITS = 4

    /** Most numbers in one sum. */
    const val MAX_TERMS = 20

    private const val MAX_SEN = 99_999_999_999L
    private val OPERATORS = setOf(PLUS, MINUS, TIMES, DIVIDE)
    private val NUMBERS = Regex("[+\\-*/]")

    /**
     * @param expression current text, as returned by an earlier [press] (empty to start).
     * @return the new text; unchanged when the key would make it invalid.
     */
    fun press(expression: String, key: Char): String = when (key) {
        CLEAR -> ""
        BACKSPACE -> expression.dropLast(1)
        EQUALS -> if (hasSum(expression)) fromSen(totalSen(expression) ?: 0) else expression
        DOUBLE_ZERO -> press(press(expression, '0'), '0')
        in OPERATORS -> when {
            expression.isEmpty() -> expression
            // Another operator corrects the one just pressed.
            expression.last() in OPERATORS -> expression.dropLast(1) + key
            expression.count { it in OPERATORS } + 1 >= MAX_TERMS -> expression
            else -> expression + key
        }
        in '0'..'9' -> {
            val digits = expression.takeLastWhile { it.isDigit() }
            val counts = expression.dropLast(digits.length).lastOrNull().let { it == TIMES || it == DIVIDE }
            when {
                // Leading zeros say nothing, and this way nothing is ever divided by zero.
                key == '0' && digits.isEmpty() -> expression
                digits.length >= if (counts) MAX_COUNT_DIGITS else MAX_AMOUNT_DIGITS -> expression
                else -> expression + key
            }
        }
        else -> expression
    }

    /**
     * What [expression] comes to, in sen, rounded to the nearest one. It can be zero or less after "\u2212".
     *
     * @return null when nothing has been typed yet; an operator at the end is ignored.
     */
    fun totalSen(expression: String): Long? {
        val text = expression.trimEnd { it in OPERATORS }
        if (text.isEmpty()) return null
        val numbers = text.split(NUMBERS).map { BigDecimal(it) }
        val operators = text.filter { it in OPERATORS }
        var sum = BigDecimal.ZERO
        var term = numbers.first()
        operators.forEachIndexed { i, operator ->
            val number = numbers[i + 1]
            when (operator) {
                TIMES -> term = term.multiply(number)
                DIVIDE -> term = term.divide(number, 10, RoundingMode.HALF_UP)
                else -> {
                    sum += term
                    term = if (operator == MINUS) number.negate() else number
                }
            }
        }
        val limit = BigDecimal(MAX_SEN)
        return (sum + term).setScale(0, RoundingMode.HALF_UP).min(limit).max(limit.negate()).toLong()
    }

    /** True when there is something to work out, so the screen should show the sum. */
    fun hasSum(expression: String): Boolean = expression.trimEnd { it in OPERATORS }.any { it in OPERATORS }

    /** The sum for display, e.g. "4.50 \u00D7 3 + 1.00". */
    fun display(expression: String): String = buildString {
        var counts = false
        var digits = ""
        fun flush() {
            if (digits.isNotEmpty()) append(if (counts) digits else formatSen(digits.toLong()))
            digits = ""
        }
        expression.forEach { char ->
            if (char.isDigit()) {
                digits += char
            } else {
                flush()
                append(when (char) { TIMES -> " \u00D7 "; DIVIDE -> " \u00F7 "; MINUS -> " \u2212 "; else -> " + " })
                counts = char == TIMES || char == DIVIDE
            }
        }
        flush()
    }.trimEnd()

    /** Keypad text that reproduces [sen], e.g. when editing an existing entry. */
    fun fromSen(sen: Long): String = if (sen <= 0) "" else sen.toString()
}
