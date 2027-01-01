package com.itskxi.money.ui.stats

import org.junit.Assert.assertEquals
import org.junit.Test

class ShortAmountTest {
    @Test
    fun amountsFitOverANarrowBlock() {
        val expected = mapOf(
            0L to "0", 49L to "0", 50L to "1", 85_000L to "850", 99_949L to "999", 99_950L to "1k", 100_000L to "1k", 160_000L to "1.6k",
            176_000L to "1.8k", 995_000L to "10k", 1_234_500L to "12k", 99_949_900L to "999k", 99_950_000L to "1M", 123_000_000L to "1.2M",
        )
        expected.forEach { (sen, text) -> assertEquals("$sen", text, shortAmount(sen)) }
    }
}
