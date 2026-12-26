package com.itskxi.money.ui.stats

import com.itskxi.money.data.db.AccountEntity
import com.itskxi.money.data.db.CategoryEntity
import com.itskxi.money.data.db.TransactionEntity
import com.itskxi.money.data.inMyr
import com.itskxi.money.domain.CategoryKind
import com.itskxi.money.domain.MYR
import com.itskxi.money.domain.TransactionType
import java.time.LocalDate
import java.time.YearMonth

/** Spent, received and what is left of one month. Transfers, adjustments and IOUs never count. */
data class StatsMonthUi(val month: YearMonth, val spentSen: Long = 0, val incomeSen: Long = 0) {
    val netSen: Long get() = Math.subtractExact(incomeSen, spentSen)
}

/** One top-level category of the month, largest first. */
data class StatsCategoryUi(
    val id: String,
    val name: String,
    /** Key into MoneyIcons. */
    val iconKey: String,
    val amountSen: Long,
    /** Part of the month's total, 0..1. */
    val share: Float,
    val entries: Int,
    /** What it is made of, largest first; empty when no entry uses a subcategory. */
    val children: List<StatsSubcategoryUi>,
)

data class StatsSubcategoryUi(
    val id: String,
    /** Null for entries put directly on the top-level category. */
    val name: String?,
    val amountSen: Long,
    /** Part of its top-level category, 0..1. */
    val share: Float,
    val entries: Int,
)

/** How fast the money goes in one month, day by day. */
data class StatsPaceUi(
    val month: YearMonth,
    /** Days of the month. */
    val days: Int,
    /** Spent from the 1st up to each day; ends today in the current month. */
    val spent: List<Long>,
    /** The same for the average of up to [PACE_MONTHS] months before, for every day; null when there are none. */
    val usual: List<Long>?,
) {
    /** How much more (or, below 0, less) was spent than usual by the last day of [spent]. */
    val differenceSen: Long? get() = usual?.let { spent.last() - it[spent.lastIndex] }
}

/** How many months the bar chart covers. */
const val STATS_MONTHS = 6

/** How many months before make up the usual pace. */
private const val PACE_MONTHS = 3L

/** Category that transfer fees are counted under (docs/CATEGORIES.md: a fee is spending). */
private const val FEE_CATEGORY = "expense.finance.bankfees"

/** The entries with amounts and fees in ringgit, for [monthTotals] and [categoryRanking]. */
internal fun entriesInMyr(entries: List<TransactionEntity>, accounts: List<AccountEntity>, latestRate: Long?): List<TransactionEntity> {
    val foreign = accounts.filter { it.currency != MYR }.associate { it.id to it.currency }
    if (foreign.isEmpty()) return entries
    return entries.map { entry ->
        val currency = foreign[entry.accountId] ?: return@map entry
        entry.copy(
            amountSen = entry.inMyr(entry.amountSen, currency, latestRate),
            feeSen = entry.inMyr(entry.feeSen, currency, latestRate),
        )
    }
}

/** An amount that counts in the statistics. */
private class Counted(val kind: CategoryKind, val categoryId: String?, val sen: Long)

private fun TransactionEntity.counted(): Counted? = when {
    type == TransactionType.EXPENSE -> Counted(CategoryKind.EXPENSE, categoryId, amountSen)
    type == TransactionType.INCOME -> Counted(CategoryKind.INCOME, categoryId, amountSen)
    type == TransactionType.TRANSFER && feeSen > 0 -> Counted(CategoryKind.EXPENSE, FEE_CATEGORY, feeSen)
    else -> null
}

/**
 * Last month of the charts. It stays on the current month while [chosen] is within the last
 * [STATS_MONTHS] months, so tapping a bar does not move the bars; otherwise it is [chosen].
 */
internal fun chartEnd(chosen: YearMonth, current: YearMonth): YearMonth =
    if (chosen <= current && chosen > current.minusMonths(STATS_MONTHS.toLong())) current else chosen

/** Totals of the [STATS_MONTHS] months ending with [last], oldest first; months without entries are 0. */
internal fun monthTotals(entries: List<TransactionEntity>, last: YearMonth): List<StatsMonthUi> {
    val byMonth = entries.groupBy { YearMonth.from(it.occurredAt) }
    return (STATS_MONTHS - 1 downTo 0).map { back ->
        val month = last.minusMonths(back.toLong())
        byMonth[month].orEmpty().mapNotNull { it.counted() }.fold(StatsMonthUi(month)) { sum, item ->
            if (item.kind == CategoryKind.EXPENSE) {
                sum.copy(spentSen = Math.addExact(sum.spentSen, item.sen))
            } else {
                sum.copy(incomeSen = Math.addExact(sum.incomeSen, item.sen))
            }
        }
    }
}

/**
 * Ranks the top-level categories of [month].
 *
 * @param categories every category by id; entries whose category is gone fall under "Other".
 */
internal fun categoryRanking(
    entries: List<TransactionEntity>,
    month: YearMonth,
    kind: CategoryKind,
    categories: Map<String, CategoryEntity>,
): List<StatsCategoryUi> {
    val other = if (kind == CategoryKind.EXPENSE) "expense.other" else "income.other"
    val items = entries.filter { YearMonth.from(it.occurredAt) == month }
        .mapNotNull { it.counted() }
        .filter { it.kind == kind }
    val total = items.sumOf { it.sen }
    return items
        .groupBy { item ->
            val category = item.categoryId?.let(categories::get)
            category?.parentId ?: category?.id ?: other
        }
        .map { (topId, group) ->
            val top = categories[topId]
            val sum = group.sumOf { it.sen }
            val parts = group.groupBy { item -> item.categoryId?.takeIf { it in categories } ?: topId }
                .map { (id, part) ->
                    val partSum = part.sumOf { it.sen }
                    StatsSubcategoryUi(
                        id = id,
                        name = if (id == topId) null else categories.getValue(id).name,
                        amountSen = partSum,
                        share = share(partSum, sum),
                        entries = part.size,
                    )
                }
                .sortedByDescending { it.amountSen }
            StatsCategoryUi(
                id = topId,
                name = top?.name ?: "Other",
                iconKey = top?.iconKey ?: "other",
                amountSen = sum,
                share = share(sum, total),
                entries = group.size,
                children = parts.takeUnless { it.size == 1 && it.single().name == null }.orEmpty(),
            )
        }
        .sortedByDescending { it.amountSen }
}

private fun share(part: Long, whole: Long): Float = if (whole == 0L) 0f else (part.toDouble() / whole).toFloat()

/**
 * The spending pace of [month], or null for a month that has not begun.
 *
 * @param entries with amounts in ringgit. Months without any spending do not count towards the usual pace.
 */
internal fun spendingPace(entries: List<TransactionEntity>, month: YearMonth, today: LocalDate): StatsPaceUi? {
    val lastDay = minOf(month.atEndOfMonth(), today)
    if (lastDay < month.atDay(1)) return null
    val earliest = month.minusMonths(PACE_MONTHS)
    val byMonth = entries.filter { YearMonth.from(it.occurredAt) in earliest..month }.groupBy { YearMonth.from(it.occurredAt) }

    /** Spent up to each of [days] days; a shorter month stays at its total. */
    fun spentUpTo(of: YearMonth, days: Int): List<Long> {
        val perDay = LongArray(days)
        byMonth[of].orEmpty().forEach { entry ->
            val item = entry.counted()?.takeIf { it.kind == CategoryKind.EXPENSE } ?: return@forEach
            val index = entry.occurredAt.dayOfMonth - 1
            if (index < days) perDay[index] = Math.addExact(perDay[index], item.sen)
        }
        return perDay.asList().runningReduce(Math::addExact)
    }

    val days = month.lengthOfMonth()
    val before = (1..PACE_MONTHS).map { spentUpTo(month.minusMonths(it), days) }.filter { it.last() > 0 }
    return StatsPaceUi(
        month = month,
        days = days,
        spent = spentUpTo(month, lastDay.dayOfMonth),
        usual = if (before.isEmpty()) null else List(days) { day -> before.sumOf { it[day] } / before.size },
    )
}

/** The hue of the categories people use most, by id. They keep it from month to month. */
private val HomeSlots = mapOf(
    "expense.home" to 0, "expense.food" to 1, "expense.transport" to 2, "expense.bills" to 3,
    "expense.shopping" to 4, "expense.entertainment" to 5, "expense.health" to 6, "expense.finance" to 7,
    "expense.dating" to 7, "expense.social" to 6, "expense.education" to 0,
    "income.salary" to 0, "income.family" to 1, "income.interest" to 2, "income.cashback" to 3,
    "income.gifts" to 5, "income.education" to 4,
)

/**
 * Deals [hues] hues out to the categories [ids] (largest first): each its own when that is free, else the next free
 * one. "Other" and what is left over get null, which means grey.
 */
internal fun categoryColorSlots(ids: List<String>, hues: Int): Map<String, Int?> {
    val taken = BooleanArray(hues)
    val slots = HashMap<String, Int?>()
    ids.forEach { id -> HomeSlots[id]?.takeIf { it < hues && !taken[it] }?.let { taken[it] = true; slots[id] = it } }
    ids.filter { it !in slots }.forEach { id ->
        val free = if (id.endsWith(".other")) -1 else taken.indexOfFirst { !it }
        if (free >= 0) taken[free] = true
        slots[id] = free.takeIf { it >= 0 }
    }
    return slots
}

/** "42%", "<1%" for something tiny but not nothing. */
fun percentText(share: Float): String {
    val percent = Math.round(share * 100)
    return if (percent == 0 && share > 0f) "<1%" else "$percent%"
}
