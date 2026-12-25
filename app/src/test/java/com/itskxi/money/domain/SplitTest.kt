package com.itskxi.money.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class SplitTest {
    @Test
    fun oddSenAreTheOwners() {
        assertEquals(listOf(333L, 333L), splitAmounts(1_000, listOf(null, null)))
        assertEquals(listOf(500L, 250L), splitAmounts(1_000, listOf(500, null)))
        assertEquals(emptyList<Long>(), splitAmounts(1_000, emptyList()))
        // Fixed amounts past the total leave nothing to share.
        assertEquals(listOf(1_200L, 0L), splitAmounts(1_000, listOf(1_200, null)))
    }

    private fun problems(vararg sen: Long) = splitProblems(1_000, sen.map { SplitShare("p", "", it) })

    @Test
    fun theOwnerKeepsAPart() {
        assertEquals(setOf(SplitProblem.NoPeople), problems())
        assertEquals(emptySet<SplitProblem>(), problems(999))
        assertEquals(setOf(SplitProblem.TooMuch), problems(1_000))
        assertEquals(setOf(SplitProblem.AmountMissing), problems(0, 10))
    }
}
