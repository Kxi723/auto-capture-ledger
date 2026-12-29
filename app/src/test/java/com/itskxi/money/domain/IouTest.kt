package com.itskxi.money.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDateTime

class IouTest {
    private val draft = IouDraft(TransactionType.LEND, null, "Alex", 500, "a", LocalDateTime.of(2026, 12, 20, 12, 0))

    @Test
    fun deltaFollowsWhoOwesWhom() {
        assertEquals(
            listOf(100L, -100L, -100L, 100L, -100L),
            IOU_TYPES.map { iouDelta(it, 100) },
        )
        assertEquals(0L, iouDelta(TransactionType.EXPENSE, 100))
    }

    @Test
    fun offersSettlingFirst() {
        assertEquals(listOf(TransactionType.COLLECT, TransactionType.LEND), iouTypeOptions(1))
        assertEquals(listOf(TransactionType.REPAY, TransactionType.BORROW), iouTypeOptions(-1))
        assertEquals(listOf(TransactionType.LEND, TransactionType.BORROW), iouTypeOptions(0))
        assertEquals(576L, settlingAmount(576, TransactionType.COLLECT))
        // Only what is owed to the owner can be given up.
        assertEquals(listOf(TransactionType.COLLECT, TransactionType.LEND, TransactionType.WRITE_OFF), iouFormOptions(1))
        assertEquals(iouTypeOptions(-1), iouFormOptions(-1))
        assertEquals(iouTypeOptions(0), iouFormOptions(0))
        assertEquals(576L, settlingAmount(576, TransactionType.WRITE_OFF))
        assertNull(settlingAmount(-576, TransactionType.WRITE_OFF))
        assertEquals(2000L, settlingAmount(-2000, TransactionType.REPAY))
        assertNull(settlingAmount(576, TransactionType.LEND))
        assertNull(settlingAmount(0, TransactionType.REPAY))
    }

    @Test
    fun totalsKeepBothSidesApart() {
        assertEquals(IouTotals(owedToYouSen = 1500, youOweSen = 2000), iouTotals(listOf(1000L, 500L, -2000L, 0L)))
    }

    @Test
    fun findsWhatIsMissing() {
        assertEquals(emptySet<IouProblem>(), draft.problems())
        assertEquals(setOf(IouProblem.PersonMissing), draft.copy(personName = "  ").problems())
        assertEquals(emptySet<IouProblem>(), draft.copy(personId = "p", personName = "").problems())
        assertEquals(
            setOf(IouProblem.UnsupportedType, IouProblem.AmountMissing, IouProblem.AccountMissing),
            draft.copy(type = TransactionType.EXPENSE, amountSen = 0, accountId = null).problems(),
        )
    }

    @Test
    fun cleansNames() {
        assertEquals("Alex Tan", cleanPersonName("  Alex   Tan "))
        assertNull(cleanPersonName("   "))
        assertEquals(PERSON_NAME_MAX, cleanPersonName("x".repeat(99))?.length)
    }
}
