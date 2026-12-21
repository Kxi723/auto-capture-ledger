package com.itskxi.money.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AmountKeypadTest {

    private fun type(keys: String, start: String = ""): String =
        keys.fold(start) { text, key -> AmountKeypad.press(text, key) }

    @Test
    fun typesWholeAndDecimalAmounts() {
        assertEquals("12.5", type("12.5"))
        assertEquals(1250L, AmountKeypad.totalSen(type("12.5")))
        assertEquals("0.5", type(".5"))
        assertEquals("7", type("07"))
        assertEquals("12.34", type("12.345"))
        assertEquals("12.3", type("12..3"))
    }

    @Test
    fun capsWholeDigits() {
        assertEquals("999999999", type("9999999999"))
        assertEquals("999999999.99", type("9999999999.99"))
    }

    @Test
    fun addsSeveralAmounts() {
        val text = type("12.5+3+0.25")
        assertEquals("12.5+3+0.25", text)
        assertEquals(1575L, AmountKeypad.totalSen(text))
        assertTrue(AmountKeypad.hasSum(text))
        assertEquals("12.5 + 3 + 0.25", AmountKeypad.display(text))
    }

    @Test
    fun plusIsIgnoredAtTheStartOrTwiceInARow() {
        assertEquals("", type("+"))
        assertEquals("5+", type("5++"))
        assertFalse(AmountKeypad.hasSum("5+"))
        assertEquals(500L, AmountKeypad.totalSen("5+"))
    }

    @Test
    fun backspaceAndClear() {
        assertEquals("12", type("123<"))
        assertEquals("", type("123C"))
        assertEquals("", type("<"))
    }

    @Test
    fun emptyTextHasNoTotal() {
        assertNull(AmountKeypad.totalSen(""))
        assertNull(AmountKeypad.totalSen("+"))
    }

    @Test
    fun fromSenRoundTrips() {
        assertEquals("12.5", AmountKeypad.fromSen(1250))
        assertEquals("12", AmountKeypad.fromSen(1200))
        assertEquals("0.05", AmountKeypad.fromSen(5))
        assertEquals("", AmountKeypad.fromSen(0))
        listOf(1L, 99L, 100L, 123456L, 99999999999L).forEach {
            assertEquals(it, AmountKeypad.totalSen(AmountKeypad.fromSen(it)))
        }
    }
}
