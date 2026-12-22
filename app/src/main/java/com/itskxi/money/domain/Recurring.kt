package com.itskxi.money.domain

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** How often a recurring entry repeats, together with "every N". */
enum class RepeatUnit { WEEK, MONTH, YEAR }

/** Largest "every N"; plenty for bills. */
const val REPEAT_EVERY_MAX = 24

/**
 * The first date on or after [from] of a schedule that starts on [start] and repeats every [every]
 * [unit]s.
 *
 * Dates are counted from [start], not from the previous one, so a rule for the 31st uses the last day
 * of short months and goes back to the 31st afterwards.
 *
 * @param end last day allowed, or null for no end.
 * @return null when the schedule is over.
 */
fun nextRepeat(start: LocalDate, unit: RepeatUnit, every: Int, end: LocalDate?, from: LocalDate): LocalDate? {
    require(every > 0) { "A repeat needs a positive step" }
    fun date(index: Long): LocalDate = when (unit) {
        RepeatUnit.WEEK -> start.plusWeeks(index * every)
        RepeatUnit.MONTH -> start.plusMonths(index * every)
        RepeatUnit.YEAR -> start.plusYears(index * every)
    }
    var index = 0L
    if (from > start) {
        val passed = when (unit) {
            RepeatUnit.WEEK -> ChronoUnit.WEEKS.between(start, from)
            RepeatUnit.MONTH -> ChronoUnit.MONTHS.between(start, from)
            RepeatUnit.YEAR -> ChronoUnit.YEARS.between(start, from)
        }
        index = passed / every
        while (date(index) < from) index++
    }
    return date(index).takeIf { end == null || it <= end }
}

/**
 * What the owner fills in for a recurring entry.
 *
 * @property type one of [ADD_SHEET_TYPES].
 * @property amountSen in the currency of [accountId].
 * @property startOn the first date, which also sets the weekday or the day of the month.
 * @property endOn last day it may repeat, or null.
 * @property needsConfirm true to add entries as pending, for bills whose amount changes.
 */
data class RecurringDraft(
    val type: TransactionType,
    val amountSen: Long,
    val categoryId: String?,
    val accountId: String?,
    val toAccountId: String? = null,
    val note: String? = null,
    val unit: RepeatUnit = RepeatUnit.MONTH,
    val every: Int = 1,
    val startOn: LocalDate,
    val endOn: LocalDate? = null,
    val needsConfirm: Boolean = false,
)

/** Reasons a [RecurringDraft] cannot be saved. */
enum class RecurringProblem { AmountMissing, CategoryMissing, AccountMissing, ToAccountMissing, SameAccount, EveryInvalid, EndBeforeStart }

/** Everything wrong with this draft; empty when it can be saved. */
fun RecurringDraft.problems(): Set<RecurringProblem> = buildSet {
    if (amountSen <= 0) add(RecurringProblem.AmountMissing)
    if (accountId == null) add(RecurringProblem.AccountMissing)
    if (type == TransactionType.TRANSFER) {
        if (toAccountId == null) add(RecurringProblem.ToAccountMissing)
        if (accountId != null && accountId == toAccountId) add(RecurringProblem.SameAccount)
    } else if (categoryId == null) {
        add(RecurringProblem.CategoryMissing)
    }
    if (every !in 1..REPEAT_EVERY_MAX) add(RecurringProblem.EveryInvalid)
    if (endOn != null && endOn < startOn) add(RecurringProblem.EndBeforeStart)
}
