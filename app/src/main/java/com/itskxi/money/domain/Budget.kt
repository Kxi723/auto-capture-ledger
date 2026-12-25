package com.itskxi.money.domain

import java.time.LocalDate
import java.time.YearMonth

enum class BudgetStatus {
    /** Spending is where it should be by today, or below. */
    OnTrack,

    /** More than the day of the month allows, but the budget is not used up. */
    Ahead,

    /** More than the whole budget. */
    Over,
}

/**
 * How one monthly budget is doing. Amounts are ringgit sen.
 *
 * @property expectedSen what spending at an even pace would have used by the end of today.
 * @property perDaySen what is left for each remaining day, today included; null when nothing is left or
 *   the month is over.
 */
data class BudgetProgress(val limitSen: Long, val spentSen: Long, val expectedSen: Long, val perDaySen: Long?) {
    /** Negative when over the budget. */
    val leftSen: Long get() = limitSen - spentSen

    /** Used part of the budget; more than 1 when over it. */
    val usedShare: Float get() = (spentSen.toDouble() / limitSen).toFloat()

    /** Where the pace marker sits on the bar, 0..1. */
    val expectedShare: Float get() = (expectedSen.toDouble() / limitSen).toFloat()

    val status: BudgetStatus
        get() = when {
            spentSen > limitSen -> BudgetStatus.Over
            spentSen > expectedSen -> BudgetStatus.Ahead
            else -> BudgetStatus.OnTrack
        }
}

/** @param limitSen more than 0. */
fun budgetProgress(limitSen: Long, spentSen: Long, month: YearMonth, today: LocalDate): BudgetProgress {
    require(limitSen > 0) { "A budget must be more than 0" }
    val days = month.lengthOfMonth()
    val passed = when {
        month < YearMonth.from(today) -> days
        month > YearMonth.from(today) -> 0
        else -> today.dayOfMonth
    }
    val remaining = if (passed == days && month != YearMonth.from(today)) 0 else days - maxOf(passed, 1) + 1
    val left = limitSen - spentSen
    return BudgetProgress(
        limitSen = limitSen,
        spentSen = spentSen,
        expectedSen = Math.multiplyExact(limitSen, passed.toLong()) / days,
        perDaySen = if (left > 0 && remaining > 0) left / remaining else null,
    )
}
