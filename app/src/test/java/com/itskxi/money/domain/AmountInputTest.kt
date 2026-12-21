package com.itskxi.money.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AmountInputTest {

    @Test
    fun parsesWholeAndDecimalAmounts() {
        assertEquals(1200L, parseAmountSen("12"))
        assertEquals(1250L, parseAmountSen("12.5"))
        assertEquals(1234L, parseAmountSen("12.34"))
        assertEquals(1200L, parseAmountSen("12."))
        assertEquals(50L, parseAmountSen(".5"))
        assertEquals(0L, parseAmountSen("0"))
        assertEquals(123450L, parseAmountSen(" 1,234.50 "))
    }

    @Test
    fun parsesMoneyOwedWithEitherMinus() {
        assertEquals(-8000L, parseAmountSen("-80"))
        assertEquals(-8050L, parseAmountSen("\u221280.50"))
    }

    @Test
    fun rejectsInvalidText() {
        listOf("", " ", ".", "-", "1.234", "12a", "1.2.3", "+5", "--5", "RM 5", "1 000").forEach {
            assertNull("\"$it\" should be rejected", parseAmountSen(it))
        }
    }

    @Test
    fun rejectsAmountsTooLargeToHold() {
        assertNull(parseAmountSen("99999999999999999999"))
        assertNull(parseAmountSen("92233720368547758.08"))
        assertEquals(Long.MAX_VALUE, parseAmountSen("92233720368547758.07"))
    }

    @Test
    fun inputTextRoundTrips() {
        listOf(0L, 5L, 1234L, 123450L, -8050L, 1_000_000_00L).forEach {
            assertEquals(it, parseAmountSen(amountInputText(it)))
        }
        assertEquals("1234.50", amountInputText(123450L))
    }
}
