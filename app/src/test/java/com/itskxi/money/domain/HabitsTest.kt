package com.itskxi.money.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDateTime

class HabitsTest {
    private val noon = LocalDateTime.of(2026, 12, 23, 12, 30)

    private fun daily(category: String, account: String, hour: Int, days: IntRange) =
        days.map { PastEntry(category, account, noon.minusDays(it.toLong()).withHour(hour)) }

    private val past = daily("lunch", "wallet", 12, 1..10) + daily("fuel", "bank", 21, 1..10) + daily("rare", "bank", 12, 3..3)

    @Test
    fun theTimeOfDayDecides() {
        assertEquals(listOf("lunch", "fuel"), suggestCategories(past, noon))
        assertEquals(listOf("fuel", "lunch"), suggestCategories(past, noon.withHour(21)))
        assertEquals(listOf("lunch"), suggestCategories(past, noon, limit = 1))
        assertEquals(emptyList<String>(), suggestCategories(emptyList(), noon))
    }

    @Test
    fun midnightIsNotAWall() {
        val supper = daily("supper", "wallet", 23, 1..5) + daily("lunch", "wallet", 12, 1..5)
        assertEquals("supper", suggestCategories(supper, noon.withHour(0)).first())
    }

    @Test
    fun recentHabitsWin() {
        val changed = daily("old", "a", 12, 60..80) + daily("new", "a", 12, 1..8)
        assertEquals("new", suggestCategories(changed, noon).first())
    }

    @Test
    fun guessesOnlyWhatStandsOut() {
        assertEquals("lunch", guessCategory(past, noon, "wallet"))
        assertNull(guessCategory(past, noon, "unknown"))
        assertEquals("wallet", guessAccount(past, noon))
        assertEquals("bank", guessAccount(past, noon, setOf("fuel")))
        assertNull(guessAccount(past, noon, setOf("rare")))
        val split = daily("lunch", "a", 12, 1..6) + daily("lunch", "b", 12, 1..6)
        assertNull(guessAccount(split, noon))
    }
}
