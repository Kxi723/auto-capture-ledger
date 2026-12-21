package com.itskxi.money.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AccountDraftTest {

    private fun draft(name: String = "Savings", last4: String? = null) =
        AccountDraft(name = name, type = AccountType.BANK, skinKey = "bank", last4 = last4)

    @Test
    fun validDraftHasNoProblems() {
        assertTrue(draft().problems().isEmpty())
        assertTrue(draft(last4 = "2048").problems().isEmpty())
        assertTrue(draft(last4 = "  ").problems().isEmpty())
        assertTrue(draft(name = "x".repeat(ACCOUNT_NAME_MAX)).problems().isEmpty())
    }

    @Test
    fun nameMustBePresentAndShort() {
        assertEquals(setOf(AccountProblem.NameEmpty), draft(name = "   ").problems())
        assertEquals(setOf(AccountProblem.NameTooLong), draft(name = "x".repeat(ACCOUNT_NAME_MAX + 1)).problems())
    }

    @Test
    fun lastDigitsMustBeExactlyFourDigits() {
        listOf("123", "12345", "12a4", "-123").forEach {
            assertEquals("\"$it\"", setOf(AccountProblem.Last4Invalid), draft(last4 = it).problems())
        }
    }

    @Test
    fun normalizedTrimsAndDropsBlankDigits() {
        val clean = draft(name = "  Savings ", last4 = " ").normalized()
        assertEquals("Savings", clean.name)
        assertNull(clean.last4)
        assertEquals("2048", draft(last4 = " 2048 ").normalized().last4)
    }
}
