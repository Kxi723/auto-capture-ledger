package com.itskxi.money.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class BudgetTest {
    private val december = YearMonth.of(2026, 12)

    private fun on(day: Int, spent: Long) = budgetProgress(31_000, spent, december, LocalDate.of(2026, 12, day))

    @Test
    fun comparesWithAnEvenPace() {
        assertEquals(10_000L, on(10, 0).expectedSen)
        assertEquals(BudgetStatus.OnTrack, on(10, 10_000).status)
        assertEquals(BudgetStatus.Ahead, on(10, 10_001).status)
        assertEquals(BudgetStatus.Ahead, on(10, 31_000).status)
        assertEquals(BudgetStatus.Over, on(10, 31_001).status)
        assertEquals(-1L, on(10, 31_001).leftSen)
    }

    @Test
    fun sharesWhatIsLeftOverTheRemainingDays() {
        assertEquals(1_000L, on(1, 0).perDaySen)
        assertEquals(21_000L / 22, on(10, 10_000).perDaySen)
        assertEquals(5_000L, on(31, 26_000).perDaySen)
        assertNull(on(31, 31_000).perDaySen)
    }

    @Test
    fun otherMonthsAreOverOrNotStarted() {
        val past = budgetProgress(31_000, 100, december.minusMonths(1), LocalDate.of(2026, 12, 10))
        assertEquals(31_000L to null, past.expectedSen to past.perDaySen)
        assertEquals(0L, budgetProgress(31_000, 0, december.plusMonths(1), LocalDate.of(2026, 12, 10)).expectedSen)
    }
}
