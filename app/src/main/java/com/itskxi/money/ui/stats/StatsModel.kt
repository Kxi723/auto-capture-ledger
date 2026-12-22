package com.itskxi.money.ui.stats

import com.itskxi.money.data.db.AccountEntity
import com.itskxi.money.data.db.CategoryEntity
import com.itskxi.money.data.db.TransactionEntity
import com.itskxi.money.data.inMyr
import com.itskxi.money.data.toBalanceEntry
import com.itskxi.money.domain.CategoryKind
import com.itskxi.money.domain.MYR
import com.itskxi.money.domain.TransactionType
import com.itskxi.money.domain.accountBalances
import com.itskxi.money.ui.accounts.toMyr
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

/** Balance at the end of a day. */
data class StatsBalancePoint(val date: LocalDate, val balanceSen: Long)

data class StatsAccountUi(val id: String, val name: String)

/** How many months the bar chart and the balance line cover. */
const val STATS_MONTHS = 6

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
 * Closing balance of every day over the [STATS_MONTHS] months ending with [last], but never past
 * [today].
 *
 * @param accountId one account (in its own currency), or null for total assets in ringgit (same
 *   accounts as on the Accounts tab).
 * @param rateMicros latest MYR per SGD, for SGD accounts in the total.
 */
internal fun balanceLine(
    entries: List<TransactionEntity>,
    accounts: List<AccountEntity>,
    accountId: String?,
    last: YearMonth,
    today: LocalDate,
    rateMicros: Long? = null,
): List<StatsBalancePoint> {
    val shown = accounts.filter { if (accountId != null) it.id == accountId else !it.archived && it.includeInTotal }
    val currencies = shown.associate { it.id to it.currency }
    val start = last.minusMonths(STATS_MONTHS - 1L).atDay(1)
    val end = minOf(last.atEndOfMonth(), today)
    if (start > end) return emptyList()

    // Added up per currency and converted only for showing, so rounding never piles up.
    val balances = HashMap<String, Long>()
    fun add(rows: List<TransactionEntity>) =
        accountBalances(rows.map { it.toBalanceEntry() }).forEach { (id, sen) ->
            currencies[id]?.let { balances[it] = Math.addExact(balances[it] ?: 0L, sen) }
        }

    fun total(): Long = if (accountId != null) {
        balances.values.sum()
    } else {
        balances.entries.sumOf { (currency, sen) -> toMyr(sen, currency, rateMicros) }
    }

    val (before, during) = entries.partition { it.occurredAt < start.atStartOfDay() }
    val byDay = during.groupBy { it.occurredAt.toLocalDate() }
    add(before)
    return generateSequence(start) { it.plusDays(1) }.takeWhile { it <= end }.map { day ->
        byDay[day]?.let(::add)
        StatsBalancePoint(day, total())
    }.toList()
}

/** "42%", "<1%" for something tiny but not nothing. */
fun percentText(share: Float): String {
    val percent = Math.round(share * 100)
    return if (percent == 0 && share > 0f) "<1%" else "$percent%"
}
