package com.itskxi.money.ui.ledger

import com.itskxi.money.domain.EntrySource
import com.itskxi.money.domain.MYR
import com.itskxi.money.domain.TransactionStatus
import com.itskxi.money.domain.TransactionType
import java.time.LocalDate
import java.time.LocalDateTime

/** The filter chips above the list (docs/DESIGN.md section 5). */
enum class LedgerFilter { All, Expense, Income, Transfer, Pending }

/** An account as a ledger row shows it: the mini card behind the row and the name in line two. */
data class LedgerAccountUi(
    val id: String,
    val name: String,
    /** App-private card photo; null means the default card gradient (ui.accounts.DefaultCardSkin). */
    val coverImagePath: String?,
    val currency: String,
)

/** Another person's part of a split bill. */
data class LedgerSplitUi(val personName: String, val amountSen: Long)

/** One ledger row. Line one is "category · note", line two is "time · account". */
data class LedgerRowUi(
    val id: String,
    val type: TransactionType,
    val status: TransactionStatus,
    val source: EntrySource,
    val occurredAt: LocalDateTime,
    /** Positive amount; the row adds the sign from [type]. */
    val amountSen: Long,
    val feeSen: Long,
    /** Sub-category (or top-level) name; null for transfers, adjustments and IOUs. */
    val categoryName: String?,
    /** Top-level name when [categoryName] is a sub-category, for the detail sheet. */
    val parentCategoryName: String?,
    /** Key into MoneyIcons for the detail sheet; null when there is no category. */
    val categoryIconKey: String?,
    val note: String?,
    /** Paying or receiving account; the "From" account of a transfer. */
    val account: LedgerAccountUi,
    /** "To" account of a transfer, else null. */
    val toAccount: LedgerAccountUi?,
    /** Who an IOU is with, else null. */
    val personName: String? = null,
    /** [amountSen] and [feeSen] in ringgit, for totals; null when the account is in ringgit already. */
    val amountMyrSen: Long? = null,
    val feeMyrSen: Long? = null,
    /** What was typed when that was not the account's currency, e.g. S$ 12.00 paid from a MYR card. */
    val originalAmountMinor: Long? = null,
    val originalCurrency: String? = null,
    /** What arrived in [toAccount] when its currency differs from [account]'s. */
    val toAmountSen: Long? = null,
    /** MYR per SGD times 1,000,000, when the entry used one. */
    val fxRateMicros: Long? = null,
    /** What others owe for a split bill; [amountSen] is only the owner's part. */
    val split: List<LedgerSplitUi> = emptyList(),
) {
    /** What was paid in all, the parts of the others included. */
    val totalPaidSen: Long get() = amountSen + split.sumOf { it.amountSen }

    private val isPlainRinggit: Boolean get() = account.currency == MYR && originalCurrency == null

    /** An expense that can be shared with others, or is already. */
    val canSplit: Boolean get() = type == TransactionType.EXPENSE && isPlainRinggit

    /** Income that may really be someone paying the owner back. */
    val canBePaidBack: Boolean get() = type == TransactionType.INCOME && isPlainRinggit

    val isPending: Boolean get() = status == TransactionStatus.PENDING
}

/** One day of the list: the sticky header and its rows, newest first. */
data class LedgerDayUi(
    val date: LocalDate,
    /** Expenses of the day (header right side, "Spent RM 57.70"). */
    val spentSen: Long,
    val rows: List<LedgerRowUi>,
) {
    /** True when the day's total only says again what its single expense says. */
    val repeatsItsOnlyRow: Boolean
        get() = rows.singleOrNull()?.let { it.type == TransactionType.EXPENSE && it.amountSen == spentSen } ?: false
}

/** Spent, Income and Net for the summary strip. Transfers, adjustments and IOUs never count. */
data class LedgerSummary(val spentSen: Long = 0, val incomeSen: Long = 0) {
    val netSen: Long get() = Math.subtractExact(incomeSen, spentSen)
}

/** True when [row] passes [filter]. */
internal fun LedgerFilter.matches(row: LedgerRowUi): Boolean = when (this) {
    LedgerFilter.All -> true
    LedgerFilter.Expense -> row.type == TransactionType.EXPENSE
    LedgerFilter.Income -> row.type == TransactionType.INCOME
    LedgerFilter.Transfer -> row.type == TransactionType.TRANSFER
    LedgerFilter.Pending -> row.isPending
}

/**
 * What this row adds to "Spent": an expense, or the fee of a transfer (docs/CATEGORIES.md). With an
 * [accountId] filter, only the account that paid the fee counts it, and amounts stay in that account's
 * currency; without one everything is in ringgit.
 */
private fun LedgerRowUi.spentSen(accountId: String?): Long = when {
    type == TransactionType.EXPENSE -> if (accountId == null) amountMyrSen ?: amountSen else amountSen
    type == TransactionType.TRANSFER && accountId == null -> feeMyrSen ?: feeSen
    type == TransactionType.TRANSFER && account.id == accountId -> feeSen
    else -> 0L
}

/** Spent and income over [rows]. */
internal fun summarize(rows: Iterable<LedgerRowUi>, accountId: String? = null): LedgerSummary = rows.fold(LedgerSummary()) { sum, row ->
    when (row.type) {
        TransactionType.EXPENSE, TransactionType.TRANSFER ->
            sum.copy(spentSen = Math.addExact(sum.spentSen, row.spentSen(accountId)))
        TransactionType.INCOME -> sum.copy(incomeSen = Math.addExact(sum.incomeSen, if (accountId == null) row.amountMyrSen ?: row.amountSen else row.amountSen))
        else -> sum
    }
}

/**
 * Groups rows into days, newest day first and newest row first within a day. Each day's
 * "Spent" counts every expense of that day in [allRows], whatever chip is selected, so the
 * header does not change when the owner filters.
 *
 * @param shownRows rows that pass the filter chip.
 * @param allRows every row of the month that counts (after the account filter).
 * @param accountId the account filter, if any.
 */
internal fun groupByDay(
    shownRows: List<LedgerRowUi>,
    allRows: List<LedgerRowUi>,
    accountId: String? = null,
): List<LedgerDayUi> {
    val spentByDay = allRows.groupBy { it.occurredAt.toLocalDate() }
        .mapValues { (_, rows) -> rows.fold(0L) { sum, row -> Math.addExact(sum, row.spentSen(accountId)) } }
    return shownRows.groupBy { it.occurredAt.toLocalDate() }
        .toSortedMap(compareByDescending { it })
        .map { (date, rows) ->
            LedgerDayUi(date, spentByDay[date] ?: 0L, rows.sortedByDescending { it.occurredAt })
        }
}
