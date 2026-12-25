package com.itskxi.money.ui.ledger

import java.time.LocalDate
import java.time.YearMonth

/** One day of the pull-down calendar. */
data class LedgerCalendarDayUi(
    val date: LocalDate,
    /** Spent on that day (expenses and transfer fees), whatever chip is selected. */
    val spentSen: Long = 0,
    /** Colour level: 0 for no spending, else 1 (light) to 5 (dark), an index into colors.heat plus 1. */
    val heat: Int = 0,
    val hasPending: Boolean = false,
    val isToday: Boolean = false,
)

/** The pull-down calendar of one month; weeks start on Sunday. */
data class LedgerCalendarUi(
    /** Empty cells before the 1st (0 to 6). */
    val leadingBlanks: Int = 0,
    val days: List<LedgerCalendarDayUi> = emptyList(),
)

/**
 * Builds the calendar of [month] from its [rows] (after the account filter, before the others).
 *
 * @param accountId the account filter, so a transfer fee counts only for the account that paid it.
 * @param countPending false to leave entries to confirm out of the amounts; their mark stays.
 */
internal fun ledgerCalendar(
    month: YearMonth,
    rows: List<LedgerRowUi>,
    today: LocalDate,
    accountId: String? = null,
    countPending: Boolean = true,
): LedgerCalendarUi {
    val byDay = rows.groupBy { it.occurredAt.toLocalDate() }
    val spent = byDay.mapValues { (_, own) -> summarize(own.filter { countPending || !it.isPending }, accountId).spentSen }
    val reference = heatReference(spent.values)
    return LedgerCalendarUi(
        leadingBlanks = month.atDay(1).dayOfWeek.value % 7,
        days = (1..month.lengthOfMonth()).map { day ->
            val date = month.atDay(day)
            val sen = spent[date] ?: 0L
            LedgerCalendarDayUi(
                date = date,
                spentSen = sen,
                heat = heatLevel(sen, reference),
                hasPending = byDay[date].orEmpty().any { it.isPending },
                isToday = date == today,
            )
        },
    )
}

/**
 * The spending that counts as "a lot" this month. It is the 90th percentile of the days with
 * spending, not the maximum, so one rent or tuition payment does not turn every other day pale.
 */
internal fun heatReference(spentPerDay: Collection<Long>): Long {
    val sorted = spentPerDay.filter { it > 0 }.sorted()
    return if (sorted.isEmpty()) 0L else sorted[(sorted.size * 9 + 9) / 10 - 1]
}

/** Level 1 to 5 of [sen] against [reference]; 0 when nothing was spent. */
internal fun heatLevel(sen: Long, reference: Long): Int {
    if (sen <= 0 || reference <= 0) return 0
    val ratio = sen.toDouble() / reference
    return when {
        ratio <= 0.20 -> 1
        ratio <= 0.42 -> 2
        ratio <= 0.65 -> 3
        ratio <= 0.85 -> 4
        else -> 5
    }
}

/**
 * An amount short enough for a calendar cell, without currency: "4.50", "124", "1.2k", "12k".
 * Empty for zero, and while amounts are hidden.
 */
fun calendarAmountText(sen: Long, hide: Boolean = false): String {
    if (hide || sen <= 0) return ""
    val ringgit = (sen + 50) / 100
    val tenthsOfThousand = (sen + 5_000) / 10_000
    return when {
        sen < 10_000 -> "${sen / 100}.${(sen % 100).toString().padStart(2, '0')}"
        ringgit < 1_000 -> ringgit.toString()
        tenthsOfThousand < 100 ->
            if (tenthsOfThousand % 10 == 0L) "${tenthsOfThousand / 10}k" else "${tenthsOfThousand / 10}.${tenthsOfThousand % 10}k"
        else -> "${(sen + 50_000) / 100_000}k"
    }
}
