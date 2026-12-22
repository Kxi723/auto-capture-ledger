package com.itskxi.money.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class RecurringTest {
    private fun day(text: String) = LocalDate.parse(text)

    @Test
    fun the31stUsesShortMonthsAndComesBack() {
        val start = day("2027-01-31")
        val dates = generateSequence(start) { nextRepeat(start, RepeatUnit.MONTH, 1, null, it.plusDays(1)) }.take(4).toList()
        assertEquals(listOf("2027-01-31", "2027-02-28", "2027-03-31", "2027-04-30").map(::day), dates)
    }

    @Test
    fun findsTheNextDateFromAnyDay() {
        val start = day("2024-05-10")
        assertEquals(start, nextRepeat(start, RepeatUnit.MONTH, 1, null, day("2020-01-01")))
        assertEquals(day("2027-01-10"), nextRepeat(start, RepeatUnit.MONTH, 1, null, day("2026-12-20")))
        assertEquals(day("2026-12-10"), nextRepeat(start, RepeatUnit.MONTH, 1, null, day("2026-12-10")))
        assertEquals(day("2027-02-10"), nextRepeat(start, RepeatUnit.MONTH, 3, null, day("2026-12-20")))
        assertEquals(day("2027-05-10"), nextRepeat(start, RepeatUnit.YEAR, 1, null, day("2026-12-20")))
        assertEquals(day("2026-12-25"), nextRepeat(start, RepeatUnit.WEEK, 1, null, day("2026-12-20")))
        assertEquals(day("2028-02-29"), nextRepeat(day("2024-02-29"), RepeatUnit.YEAR, 1, null, day("2027-03-01")))
    }

    @Test
    fun endsAfterTheLastDay() {
        val start = day("2026-10-01")
        assertEquals(day("2026-12-01"), nextRepeat(start, RepeatUnit.MONTH, 1, day("2026-12-01"), day("2026-11-02")))
        assertNull(nextRepeat(start, RepeatUnit.MONTH, 1, day("2026-12-31"), day("2026-12-02")))
    }

    @Test
    fun findsWhatIsMissing() {
        val rent = RecurringDraft(TransactionType.EXPENSE, 80_000, "expense.home", "a", startOn = day("2026-12-01"))
        assertEquals(emptySet<RecurringProblem>(), rent.problems())
        assertEquals(
            setOf(RecurringProblem.AmountMissing, RecurringProblem.CategoryMissing, RecurringProblem.EveryInvalid, RecurringProblem.EndBeforeStart),
            rent.copy(amountSen = 0, categoryId = null, every = 0, endOn = day("2026-11-30")).problems(),
        )
        assertEquals(
            setOf(RecurringProblem.SameAccount),
            rent.copy(type = TransactionType.TRANSFER, categoryId = null, toAccountId = "a").problems(),
        )
    }
}
