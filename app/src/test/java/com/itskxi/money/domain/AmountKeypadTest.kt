package com.itskxi.money.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AmountKeypadTest {

    private fun type(keys: String, start: String = ""): String =
        keys.fold(start) { text, key -> AmountKeypad.press(text, key) }

    private fun total(keys: String) = AmountKeypad.totalSen(type(keys))

    @Test
    fun amountsGrowFromTheLastSen() {
        assertEquals(listOf(1L, 10L, 100L, 1000L), listOf("1", "10", "100", "1000").map(::total))
        assertEquals(1250L, total("1250"))
        assertEquals("", type("000"))
        assertEquals("5", type("05"))
        assertEquals(500L, total("5H"))
        assertEquals("", type("H"))
        assertEquals("99999999999", type("999999999999"))
    }

    @Test
    fun worksOutSums() {
        assertEquals(1575L, total("1250+300+25"))
        assertEquals(950L, total("1250-300"))
        assertEquals(1350L, total("450*3"))
        assertEquals(1450L, total("450*3+100"))
        // Multiplying comes before adding, wherever it stands.
        assertEquals(1450L, total("100+450*3"))
        assertEquals(333L, total("1000/3"))
        // Rounded once at the end, so splitting and joining again loses nothing.
        assertEquals(1000L, total("1000/3*3"))
        assertEquals(-50L, total("100-150"))
        assertEquals(99_999_999_999L, total("99999999999*9999"))
    }

    @Test
    fun operatorsNeedANumberAndCorrectEachOther() {
        assertEquals("", type("+*-/"))
        assertEquals("5*", type("5+-*"))
        assertFalse(AmountKeypad.hasSum("5*"))
        assertEquals(5L, AmountKeypad.totalSen("5*"))
        assertEquals("5/", type("5/0"))
        assertEquals("5/1234", type("5/12345"))
        assertNull(AmountKeypad.totalSen(""))
    }

    @Test
    fun equalsPutsTheResultInPlaceOfTheSum() {
        assertEquals("1350", type("450*3="))
        assertEquals("1450", type("450*3=+100="))
        assertEquals("450", type("450="))
        assertEquals("", type("100-150="))
    }

    @Test
    fun backspaceAndClear() {
        assertEquals("12", type("123<"))
        assertEquals("12", type("12+<"))
        assertEquals("", type("123C"))
        assertEquals("", type("<"))
    }

    @Test
    fun showsAmountsAsMoneyAndCountsAsNumbers() {
        assertTrue(AmountKeypad.hasSum("450*3"))
        assertEquals("4.50 \u00D7 3 + 1,000.00", AmountKeypad.display("450*3+100000"))
        assertEquals("10.00 \u00F7 4 \u2212 0.05", AmountKeypad.display("1000/4-5"))
        assertEquals("4.50 \u00D7", AmountKeypad.display("450*"))
    }

    @Test
    fun fromSenRoundTrips() {
        assertEquals("", AmountKeypad.fromSen(0))
        listOf(1L, 99L, 100L, 123456L, 99999999999L).forEach {
            assertEquals(it, AmountKeypad.totalSen(AmountKeypad.fromSen(it)))
        }
    }
}
