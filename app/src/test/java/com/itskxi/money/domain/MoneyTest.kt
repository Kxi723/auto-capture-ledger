package com.itskxi.money.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class MoneyTest {

    @Test
    fun formatsWithThousandsSeparator() {
        assertEquals("1,234.50", formatSen(123_450))
        assertEquals("1,234,567.89", formatSen(123_456_789))
    }

    @Test
    fun formatsAmountsBelowOneUnit() {
        assertEquals("0.00", formatSen(0))
        assertEquals("0.05", formatSen(5))
        assertEquals("0.50", formatSen(50))
    }

    @Test
    fun formatsNegativeAmounts() {
        assertEquals("-987.00", formatSen(-98_700))
        assertEquals("-0.05", formatSen(-5))
    }

    @Test
    fun handlesExtremeValuesWithoutOverflow() {
        assertEquals("92,233,720,368,547,758.07", formatSen(Long.MAX_VALUE))
        assertEquals("-92,233,720,368,547,758.08", formatSen(Long.MIN_VALUE))
    }
}
