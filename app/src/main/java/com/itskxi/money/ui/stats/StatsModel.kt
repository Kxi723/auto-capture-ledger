package com.itskxi.money.ui.stats

import com.itskxi.money.data.db.AccountEntity
import com.itskxi.money.data.db.CategoryEntity
import com.itskxi.money.data.db.TransactionEntity
import com.itskxi.money.data.inMyr
import com.itskxi.money.domain.CategoryKind
import com.itskxi.money.domain.Currencies
import com.itskxi.money.domain.TransactionType
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.abs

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

/** How many months after an older one the bar chart goes on. */
private const val MONTHS_AFTER = 2L

/** How many months before make up the usual pace. */
internal const val PACE_MONTHS = 3L

/** Category that transfer fees are counted under (docs/CATEGORIES.md: a fee is spending). */
private const val FEE_CATEGORY = "expense.finance.bankfees"

/** The entries with amounts and fees in ringgit, for [monthTotals] and [categoryRanking]. */
internal fun entriesInMyr(entries: List<TransactionEntity>, accounts: List<AccountEntity>, latestRate: Long?): List<TransactionEntity> {
    val foreign = accounts.filter { it.currency != Currencies.home }.associate { it.id to it.currency }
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
    type.isSpending -> Counted(CategoryKind.EXPENSE, categoryId, amountSen)
    type == TransactionType.INCOME -> Counted(CategoryKind.INCOME, categoryId, amountSen)
    type == TransactionType.TRANSFER && feeSen > 0 -> Counted(CategoryKind.EXPENSE, FEE_CATEGORY, feeSen)
    else -> null
}

/**
 * Entries behind a number of the Stats tab.
 *
 * @property categoryId a top-level category or a subcategory.
 * @property whole true for everything under a top-level category; false for [categoryId] alone, which for a
 *   top-level one is what was put directly on it.
 */
data class StatsEntries(val kind: CategoryKind, val categoryId: String, val whole: Boolean)

/** True when this entry is part of the number [wanted] stands for, by the same rules as [categoryRanking]. */
internal fun TransactionEntity.isPartOf(wanted: StatsEntries, categories: Map<String, CategoryEntity>): Boolean {
    val item = counted()?.takeIf { it.kind == wanted.kind } ?: return false
    val category = item.categoryId?.let(categories::get)
    val top = category?.parentId ?: category?.id ?: otherOf(wanted.kind)
    return wanted.categoryId == if (wanted.whole) top else category?.id ?: top
}

/** Where entries without a known category are counted. */
private fun otherOf(kind: CategoryKind) = if (kind == CategoryKind.EXPENSE) "expense.other" else "income.other"

/**
 * Last month of the charts. It stays on the current month while [chosen] is within the last
 * [STATS_MONTHS] months, so tapping a bar does not move the bars. An older month stands among its neighbours, three
 * before it and two after; a month still to come is the last one itself.
 */
internal fun chartEnd(chosen: YearMonth, current: YearMonth): YearMonth = when {
    chosen > current -> chosen
    chosen > current.minusMonths(STATS_MONTHS.toLong()) -> current
    else -> chosen.plusMonths(MONTHS_AFTER)
}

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
    val other = otherOf(kind)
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

/** The categories that get a tile of their own, and the small rest that shares one. */
internal fun tileCategories(categories: List<StatsCategoryUi>): Pair<List<StatsCategoryUi>, List<StatsCategoryUi>> {
    val large = categories.takeWhile { it.share >= TILE_MIN_SHARE }.take(MAX_TILES).ifEmpty { categories.take(1) }
    val small = categories.drop(large.size)
    // One or two small ones can stand for themselves while there is room.
    return if (small.size <= 1 || small.size == 2 && large.size <= 5) categories to emptyList() else large to small
}

private const val TILE_MIN_SHARE = 0.04f
private const val MAX_TILES = 7

/** A tile's place, as parts of the whole width and height. */
internal data class TilePlace(val left: Float, val top: Float, val width: Float, val height: Float)

/**
 * Fills an area of [width] by [height] with a tile for each of [weights] (largest first), as large as its part of the
 * total. The first ones stand in a column on the left, the others in rows of up to three beside it. Of all such
 * layouts the one is taken that keeps sizes true and tiles close to squares, while every tile has room for its words,
 * [TILE_MIN_WIDTH] by [TILE_MIN_HEIGHT].
 */
internal fun placeTiles(weights: List<Float>, width: Float, height: Float): List<TilePlace> {
    val total = weights.sum().takeIf { it > 0f } ?: return emptyList()
    val parts = weights.map { it / total }
    return (0..minOf(3, parts.size)).asSequence()
        .flatMap { column -> rowCounts(parts.size - column).map { rows -> column to rows } }
        .mapNotNull { (column, rows) -> layOut(parts, column, rows, width, height) }
        .minByOrNull { tileFaults(parts, it, width, height) }
        .orEmpty()
}

/** Every way to put [count] tiles into rows of one to three. */
private fun rowCounts(count: Int): List<List<Int>> =
    if (count == 0) listOf(emptyList()) else (1..minOf(3, count)).flatMap { first -> rowCounts(count - first).map { listOf(first) + it } }

/** The tiles with the first [column] on the left and the others in [rows]; null when they do not fit. */
private fun layOut(parts: List<Float>, column: Int, rows: List<Int>, width: Float, height: Float): List<TilePlace>? {
    val beside = parts.drop(column)
    val groups = rows.scan(0, Int::plus).zipWithNext { from, to -> beside.subList(from, to) }
    val leftWidth = when {
        rows.isEmpty() -> width
        column == 0 -> 0f
        else -> splitLength(listOf(parts.take(column).sum(), beside.sum()), width, listOf(TILE_MIN_WIDTH, TILE_MIN_WIDTH * rows.max()))?.first() ?: return null
    }
    val places = ArrayList<TilePlace>(parts.size)
    var top = 0f
    splitLength(parts.take(column), height, List(column) { TILE_MIN_HEIGHT })?.forEach { tall ->
        places += TilePlace(0f, top / height, leftWidth / width, tall / height)
        top += tall
    } ?: return null
    top = 0f
    val rowHeights = splitLength(groups.map { it.sum() }, height, List(rows.size) { TILE_MIN_HEIGHT }) ?: return null
    groups.zip(rowHeights) { group, tall ->
        var left = leftWidth
        splitLength(group, width - leftWidth, List(group.size) { TILE_MIN_WIDTH })?.forEach { wide ->
            places += TilePlace(left / width, top / height, wide / width, tall / height)
            left += wide
        } ?: return null
        top += tall
    }
    return places
}

/** Splits [length] in proportion to [parts], but gives each at least its minimum; null when that is impossible. */
private fun splitLength(parts: List<Float>, length: Float, minimums: List<Float>): List<Float>? {
    if (minimums.sum() > length + 0.01f) return null
    val fixed = BooleanArray(parts.size)
    while (true) {
        val free = length - minimums.filterIndexed { i, _ -> fixed[i] }.sum()
        val sum = parts.filterIndexed { i, _ -> !fixed[i] }.sum().coerceAtLeast(0.0001f)
        val split = parts.indices.map { if (fixed[it]) minimums[it] else parts[it] / sum * free }
        val short = split.indices.firstOrNull { !fixed[it] && split[it] < minimums[it] - 0.001f } ?: return split
        fixed[short] = true
    }
}

/** How far [places] are from true sizes, from their order by size, and from squares; less is better. */
private fun tileFaults(parts: List<Float>, places: List<TilePlace>, width: Float, height: Float): Float {
    val areas = places.map { it.width * it.height }
    val size = parts.indices.sumOf { abs(areas[it] - parts[it]).toDouble() }.toFloat()
    val order = areas.zipWithNext { larger, smaller -> maxOf(0f, smaller - larger) }.sum()
    val shape = parts.indices.sumOf { i ->
        val ratio = places[i].width * width / (places[i].height * height)
        (maxOf(ratio, 1 / ratio) - 1.3f).coerceAtLeast(0f).toDouble()
    }.toFloat() / parts.size
    return size * 3f + order * 6f + shape * 0.35f
}

private const val TILE_MIN_WIDTH = 78f
private const val TILE_MIN_HEIGHT = 64f

/** Index of the tile colour, dark to light, for [share] next to the [largest] one. */
internal fun tileShade(share: Float, largest: Float): Int = when (share / largest.coerceAtLeast(0.0001f)) {
    in 0.75f..Float.MAX_VALUE -> 0
    in 0.45f..0.75f -> 1
    in 0.28f..0.45f -> 2
    in 0.15f..0.28f -> 3
    else -> 4
}

/** "42%", "<1%" for something tiny but not nothing. */
fun percentText(share: Float): String {
    val percent = Math.round(share * 100)
    return if (percent == 0 && share > 0f) "<1%" else "$percent%"
}
