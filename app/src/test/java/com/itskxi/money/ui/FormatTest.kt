package com.itskxi.money.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class FormatTest {

    @Test
    fun formatsRinggitAndSingaporeDollars() {
        assertEquals("RM 1,234.50", formatMoney(123450))
        assertEquals("RM 0.00", formatMoney(0))
        assertEquals("S$ 40.00", formatMoney(4000, currency = "SGD"))
    }

    @Test
    fun negativeAmountsUseTypographicMinus() {
        assertEquals("\u2212RM 12.00", formatMoney(-1200))
    }

    @Test
    fun signedAddsPlusToPositiveOnly() {
        assertEquals("+RM 12.00", formatMoney(1200, signed = true))
        assertEquals("\u2212RM 12.00", formatMoney(-1200, signed = true))
        assertEquals("RM 0.00", formatMoney(0, signed = true))
    }

    @Test
    fun hiddenAmountsShowStars() {
        assertEquals("RM ***" to "S$ ***", formatMoney(-123450, hide = true) to formatMoney(1, "SGD", hide = true))
    }
}
