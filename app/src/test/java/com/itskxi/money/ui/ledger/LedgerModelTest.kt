package com.itskxi.money.ui.ledger

import com.itskxi.money.domain.EntrySource
import com.itskxi.money.domain.TransactionStatus
import com.itskxi.money.domain.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class LedgerModelTest {

    private val wallet = LedgerAccountUi("wallet", "Wallet", null, "MYR")
    private val bank = LedgerAccountUi("bank", "Bank", null, "MYR")

    private fun row(
        id: String,
        type: TransactionType,
        amount: Long,
        at: LocalDateTime,
        pending: Boolean = false,
    ) = LedgerRowUi(
        id = id,
        type = type,
        status = if (pending) TransactionStatus.PENDING else TransactionStatus.CONFIRMED,
        source = EntrySource.MANUAL,
        occurredAt = at,
        amountSen = amount,
        feeSen = 0,
        categoryName = null,
        parentCategoryName = null,
        categoryIconKey = null,
        note = null,
        account = wallet,
        toAccount = if (type == TransactionType.TRANSFER) bank else null,
    )

    private val d19 = LocalDateTime.of(2026, 12, 19, 9, 0)
    private val d20 = LocalDateTime.of(2026, 12, 20, 9, 0)
    private val rows = listOf(
        row("a", TransactionType.EXPENSE, 1000, d19),
        row("b", TransactionType.INCOME, 5000, d19.plusHours(2)),
        row("c", TransactionType.EXPENSE, 320, d20, pending = true),
        row("d", TransactionType.TRANSFER, 2000, d20.plusHours(3)),
        row("e", TransactionType.EXPENSE, 450, d20.plusHours(1)),
        row("f", TransactionType.ADJUST_UP, 9999, d20.plusHours(4)),
    )

    @Test
    fun summaryCountsOnlyExpensesAndIncome() {
        val summary = summarize(rows)
        assertEquals(1770L, summary.spentSen)
        assertEquals(5000L, summary.incomeSen)
        assertEquals(3230L, summary.netSen)
    }

    @Test
    fun transferFeesAreSpentByThePayingAccount() {
        val transfer = row("t", TransactionType.TRANSFER, 2000, d19).copy(feeSen = 50)
        assertEquals(50L, summarize(listOf(transfer)).spentSen)
        assertEquals(50L, summarize(listOf(transfer), wallet.id).spentSen)
        assertEquals(0L, summarize(listOf(transfer), bank.id).spentSen)
        assertEquals(50L, groupByDay(listOf(transfer), listOf(transfer)).single().spentSen)
    }

    @Test
    fun filtersMatchTheirTypes() {
        assertEquals(listOf("a", "c", "e"), rows.filter { LedgerFilter.Expense.matches(it) }.map { it.id })
        assertEquals(listOf("b"), rows.filter { LedgerFilter.Income.matches(it) }.map { it.id })
        assertEquals(listOf("d"), rows.filter { LedgerFilter.Transfer.matches(it) }.map { it.id })
        assertEquals(listOf("c"), rows.filter { LedgerFilter.Pending.matches(it) }.map { it.id })
        assertEquals(rows.size, rows.count { LedgerFilter.All.matches(it) })
    }

    @Test
    fun daysAreNewestFirstWithRowsNewestFirst() {
        val days = groupByDay(rows, rows)
        assertEquals(listOf(LocalDate.of(2026, 12, 20), LocalDate.of(2026, 12, 19)), days.map { it.date })
        assertEquals(listOf("f", "d", "e", "c"), days[0].rows.map { it.id })
        assertEquals(770L, days[0].spentSen)
        assertEquals(1000L, days[1].spentSen)
    }

    @Test
    fun daySpentIgnoresTheChipFilter() {
        val incomeOnly = rows.filter { LedgerFilter.Income.matches(it) }
        val days = groupByDay(incomeOnly, rows)
        assertEquals(1, days.size)
        assertEquals(1000L, days.single().spentSen)
        assertTrue(groupByDay(emptyList(), rows).isEmpty())
    }

    @Test
    fun onlyASingleExpenseMakesTheDayTotalARepeat() {
        fun day(vararg shown: LedgerRowUi) = groupByDay(shown.toList(), rows).single()
        assertTrue(day(rows[0]).repeatsItsOnlyRow)
        assertFalse(day(rows[1]).repeatsItsOnlyRow)
        assertFalse(day(rows[4]).repeatsItsOnlyRow)
        assertFalse(day(rows[0], rows[1]).repeatsItsOnlyRow)
    }
}
