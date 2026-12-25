package com.itskxi.money.domain

import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDateTime
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.pow

/** One earlier entry, as far as habits go. */
data class PastEntry(val categoryId: String, val accountId: String, val occurredAt: LocalDateTime)

/** How many days back habits are read from. */
const val HABIT_DAYS = 120L

/** How much [past] says about an entry made at [at]: recent ones at the same time of day say most. */
private fun weight(past: PastEntry, at: LocalDateTime): Double {
    val days = Duration.between(past.occurredAt, at).toMinutes().coerceAtLeast(0) / MINUTES_PER_DAY
    val apart = abs(past.occurredAt.toLocalTime().toSecondOfDay() - at.toLocalTime().toSecondOfDay()) / 60.0
    val minutes = min(apart, MINUTES_PER_DAY - apart)
    val time = exp(-(minutes / 90).pow(2)) + 0.05
    val day = if (past.occurredAt.isWeekend() == at.isWeekend()) 1.0 else 0.6
    return 0.5.pow(days / 30) * time * day
}

private fun LocalDateTime.isWeekend() = dayOfWeek == DayOfWeek.SATURDAY || dayOfWeek == DayOfWeek.SUNDAY

private fun ranked(past: List<PastEntry>, at: LocalDateTime, key: (PastEntry) -> String): List<Pair<String, Double>> =
    past.groupBy(key).map { (id, uses) -> id to uses.sumOf { weight(it, at) } }.sortedByDescending { it.second }

/** Categories most likely wanted at [at], best first. A single past use is not a habit yet. */
fun suggestCategories(past: List<PastEntry>, at: LocalDateTime, limit: Int = 4): List<String> {
    val uses = past.groupingBy { it.categoryId }.eachCount()
    return ranked(past, at) { it.categoryId }.filter { uses.getValue(it.first) > 1 }.take(limit).map { it.first }
}

/** The one category that stands out for a payment from [accountId] at [at], or null when none does. */
fun guessCategory(past: List<PastEntry>, at: LocalDateTime, accountId: String): String? =
    standout(past.filter { it.accountId == accountId }, at, share = 0.4) { it.categoryId }

/** The account that nearly always pays at this time, or for one of [categoryIds] when given; null when unclear. */
fun guessAccount(past: List<PastEntry>, at: LocalDateTime, categoryIds: Set<String>? = null): String? =
    standout(past.filter { categoryIds == null || it.categoryId in categoryIds }, at, share = 0.6) { it.accountId }

private fun standout(past: List<PastEntry>, at: LocalDateTime, share: Double, key: (PastEntry) -> String): String? {
    if (past.size < MIN_USES) return null
    val ranking = ranked(past, at, key)
    val (id, weight) = ranking.first()
    return id.takeIf { weight >= share * ranking.sumOf { it.second } }
}

private const val MINUTES_PER_DAY = 1440.0
private const val MIN_USES = 3
