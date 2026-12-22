package com.itskxi.money.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDateTime

class FxTest {
    private val rate = 3_209_100L
    private val spend = EntryDraft(TransactionType.EXPENSE, 1200, "c", "a", occurredAt = LocalDateTime.of(2026, 12, 20, 12, 0))
    private val inSgd = spend.copy(currency = SGD, rateMicros = rate)

    @Test
    fun convertsBothWaysRoundingHalfUp() {
        assertEquals(3851L, convertMoney(1200, SGD, MYR, rate)) // 38.5092
        assertEquals(1200L, convertMoney(3851, MYR, SGD, rate))
        assertEquals(77L, convertMoney(77, MYR, MYR, rate))
        assertEquals(-3851L, convertMoney(-1200, SGD, MYR, rate))
    }

    @Test
    fun readsAndShowsRates() {
        assertEquals(rate, parseRateMicros(" 3.2091 "))
        assertEquals(3_000_000L, parseRateMicros("3"))
        listOf("", "abc", "0.9", "11", "3.2.1", "-3").forEach { assertNull(it, parseRateMicros(it)) }
        assertEquals("3.2091", rateText(rate))
        assertEquals("3.0500", rateText(3_050_000))
    }

    @Test
    fun storesAmountsInTheAccountsCurrency() {
        assertEquals(EntryAmounts(1200), spend.amounts(MYR))
        assertEquals(EntryAmounts(3851, null, 1200, SGD, rate), inSgd.amounts(MYR))
        assertEquals(EntryAmounts(1200, fxRateMicros = rate), inSgd.amounts(SGD))
        assertEquals(EntryAmounts(1200, null, 3851, MYR, rate), spend.copy(amountSen = 3851, rateMicros = rate).amounts(SGD))
    }

    @Test
    fun transfersBetweenCurrenciesKeepBothSides() {
        val transfer = spend.copy(type = TransactionType.TRANSFER, toAccountId = "b", rateMicros = rate)
        assertEquals(EntryAmounts(3851, 1200, fxRateMicros = rate), transfer.copy(amountSen = 3851).amounts(MYR, SGD))
        assertEquals(EntryAmounts(3851, 1200, 1200, SGD, rate), transfer.copy(currency = SGD).amounts(MYR, SGD))
        assertEquals(EntryAmounts(1200), transfer.amounts(MYR, MYR))
    }
}
