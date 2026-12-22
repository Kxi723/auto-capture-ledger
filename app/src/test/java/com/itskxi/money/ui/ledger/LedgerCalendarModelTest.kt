package com.itskxi.money.ui.ledger

import com.itskxi.money.domain.EntrySource
import com.itskxi.money.domain.TransactionStatus
import com.itskxi.money.domain.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class LedgerCalendarModelTest {
    private val month = YearMonth.of(2026, 12)
    private val today = LocalDate.of(2026, 12, 20)
    private val savings = LedgerAccountUi("s", "Savings", null, "MYR")
    private val wallet = LedgerAccountUi("w", "Wallet", null, "MYR")

    private fun row(day: Int, type: TransactionType, sen: Long, fee: Long = 0, pending: Boolean = false) = LedgerRowUi(
        id = "$day-$type-$sen", type = type,
        status = if (pending) TransactionStatus.PENDING else TransactionStatus.CONFIRMED,
        source = EntrySource.MANUAL, occurredAt = month.atDay(day).atTime(12, 0), amountSen = sen, feeSen = fee,
        categoryName = null, parentCategoryName = null, categoryIconKey = null, note = null,
        account = savings, toAccount = if (type == TransactionType.TRANSFER) wallet else null,
    )

    @Test
    fun coversTheWholeMonthStartingOnSunday() {
        val calendar = ledgerCalendar(month, emptyList(), today)
        assertEquals(2, calendar.leadingBlanks) // 1 December 2026 is a Tuesday.
        assertEquals(31, calendar.days.size)
        assertEquals(0, ledgerCalendar(YearMonth.of(2026, 11), emptyList(), today).leadingBlanks) // A Sunday.
        assertEquals(listOf(today), calendar.days.filter { it.isToday }.map { it.date })
        assertTrue(calendar.days.all { it.heat == 0 })
    }

    @Test
    fun countsSpendingFeesAndPending() {
        val rows = listOf(
            row(3, TransactionType.EXPENSE, 1000),
            row(3, TransactionType.EXPENSE, 500, pending = true),
            row(4, TransactionType.INCOME, 9999),
            row(5, TransactionType.TRANSFER, 5000, fee = 100),
        )
        val days = ledgerCalendar(month, rows, today).days
        assertEquals(1500L, days[2].spentSen)
        assertTrue(days[2].hasPending)
        assertEquals(0L, days[3].spentSen)
        assertFalse(days[3].hasPending)
        assertEquals(100L, days[4].spentSen)
        assertEquals(0L, ledgerCalendar(month, rows, today, accountId = "w").days[4].spentSen)
    }

    @Test
    fun oneHugePaymentDoesNotPaleTheOtherDays() {
        val rows = (1..19).map { row(it, TransactionType.EXPENSE, it * 100L) } + row(20, TransactionType.EXPENSE, 500_000)
        val days = ledgerCalendar(month, rows, today).days
        assertEquals(5, days[19].heat)
        assertEquals(5, days[17].heat)
        assertEquals(1, days[0].heat)
        assertEquals(setOf(1, 2, 3, 4, 5), days.take(20).map { it.heat }.toSet())
        assertEquals(5, heatLevel(70, heatReference(listOf(70))))
    }

    @Test
    fun amountsFitACell() {
        val shown = listOf(0L, 450L, 5770L, 9999L, 12350L, 99_949L, 99_950L, 100_000L, 124_000L, 994_999L, 995_000L, 1_250_000L)
            .map { calendarAmountText(it) }
        assertEquals(listOf("", "4.50", "57.70", "99.99", "124", "999", "1k", "1k", "1.2k", "9.9k", "10k", "13k"), shown)
        assertEquals("", calendarAmountText(450, hide = true))
    }
}
