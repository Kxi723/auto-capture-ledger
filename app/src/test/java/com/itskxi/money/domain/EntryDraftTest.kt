package com.itskxi.money.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class EntryDraftTest {

    private val at = LocalDateTime.of(2026, 12, 20, 13, 0)

    private fun expense(amount: Long = 1200, category: String? = "expense.food.meals", account: String? = "wallet") =
        EntryDraft(TransactionType.EXPENSE, amount, category, account, occurredAt = at)

    private fun transfer(from: String? = "bank", to: String? = "wallet", fee: Long = 0) =
        EntryDraft(TransactionType.TRANSFER, 5000, null, from, to, fee, at)

    @Test
    fun completeDraftsHaveNoProblems() {
        assertTrue(expense().problems().isEmpty())
        assertTrue(transfer().problems().isEmpty())
        assertTrue(transfer(fee = 50).problems().isEmpty())
    }

    @Test
    fun expenseNeedsAmountCategoryAndAccount() {
        assertEquals(setOf(EntryProblem.AmountMissing), expense(amount = 0).problems())
        assertEquals(setOf(EntryProblem.CategoryMissing), expense(category = null).problems())
        assertEquals(setOf(EntryProblem.AccountMissing), expense(account = null).problems())
    }

    @Test
    fun transferNeedsTwoDifferentAccounts() {
        assertEquals(setOf(EntryProblem.ToAccountMissing), transfer(to = null).problems())
        assertEquals(setOf(EntryProblem.SameAccount), transfer(to = "bank").problems())
        assertEquals(setOf(EntryProblem.FeeInvalid), transfer(fee = -1).problems())
    }

    @Test
    fun onlyAddSheetTypesAreAllowed() {
        val lend = expense().copy(type = TransactionType.LEND)
        assertTrue(EntryProblem.UnsupportedType in lend.problems())
    }

    @Test
    fun normalizedClearsFieldsThatDoNotApply() {
        val expense = expense().copy(toAccountId = "bank", feeSen = 30, note = "  lunch  ").normalized()
        assertNull(expense.toAccountId)
        assertEquals(0L, expense.feeSen)
        assertEquals("lunch", expense.note)
        assertNull(transfer().copy(categoryId = "x", note = "   ").normalized().categoryId)
        assertNull(transfer().copy(note = "   ").normalized().note)
        assertEquals(ENTRY_NOTE_MAX, expense().copy(note = "n".repeat(99)).normalized().note!!.length)
    }

    @Test
    fun frequentTransfersRankByUseThenRecency() {
        val recent = listOf(
            Triple("bank", "wallet", 5000L),
            Triple("wallet", "cash", 2000L),
            Triple("bank", "wallet", 3000L),
            Triple("bank", "transit", 3000L),
            Triple("wallet", "cash", 1000L),
            Triple("bank", "wallet", 1000L),
        )
        assertEquals(
            listOf(
                TransferShortcut("bank", "wallet", 5000),
                TransferShortcut("wallet", "cash", 2000),
                TransferShortcut("bank", "transit", 3000),
            ),
            frequentTransfers(recent),
        )
        assertEquals(1, frequentTransfers(recent, limit = 1).size)
        assertTrue(frequentTransfers(emptyList()).isEmpty())
    }
}
