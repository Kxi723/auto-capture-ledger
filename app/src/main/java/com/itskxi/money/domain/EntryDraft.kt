package com.itskxi.money.domain

import java.time.LocalDateTime

/** The three kinds of entry the add sheet makes (IOUs and adjustments are made elsewhere). */
val ADD_SHEET_TYPES = listOf(TransactionType.EXPENSE, TransactionType.INCOME, TransactionType.TRANSFER)

/**
 * What the owner fills in on the add sheet.
 *
 * @property type one of [ADD_SHEET_TYPES].
 * @property amountSen the typed amount, in [currency]; see [amounts] for what is stored.
 * @property categoryId chosen category (top level or sub); expenses and income only.
 * @property accountId account paying or receiving; for transfers the "From" account.
 * @property toAccountId "To" account; transfers only.
 * @property feeSen transfer fee charged to [accountId], in that account's currency; transfers only.
 * @property currency whichever the amount was typed in.
 * @property rateMicros main currency for one of the other, times 1,000,000; needed only when another one is involved.
 */
data class EntryDraft(
    val type: TransactionType,
    val amountSen: Long,
    val categoryId: String?,
    val accountId: String?,
    val toAccountId: String? = null,
    val feeSen: Long = 0,
    val occurredAt: LocalDateTime,
    val note: String? = null,
    val currency: String = Currencies.home,
    val rateMicros: Long? = null,
)

/** Reasons an [EntryDraft] cannot be saved. */
enum class EntryProblem { UnsupportedType, AmountMissing, CategoryMissing, AccountMissing, ToAccountMissing, SameAccount, FeeInvalid, RateMissing, WhenMissing }

/** Longest note; it must fit on one ledger row. */
const val ENTRY_NOTE_MAX = 60

/** Everything wrong with this draft; empty when it can be saved. */
fun EntryDraft.problems(): Set<EntryProblem> = buildSet {
    if (type !in ADD_SHEET_TYPES) add(EntryProblem.UnsupportedType)
    if (amountSen <= 0) add(EntryProblem.AmountMissing)
    if (accountId == null) add(EntryProblem.AccountMissing)
    if (type == TransactionType.TRANSFER) {
        if (toAccountId == null) add(EntryProblem.ToAccountMissing)
        if (accountId != null && accountId == toAccountId) add(EntryProblem.SameAccount)
        if (feeSen < 0) add(EntryProblem.FeeInvalid)
    } else if (categoryId == null) {
        add(EntryProblem.CategoryMissing)
    }
}

/** The draft as it is stored: note trimmed and capped, fields that do not apply cleared. */
fun EntryDraft.normalized(): EntryDraft {
    val cleanNote = note?.trim()?.take(ENTRY_NOTE_MAX)?.takeIf { it.isNotEmpty() }
    return if (type == TransactionType.TRANSFER) {
        copy(categoryId = null, note = cleanNote)
    } else {
        copy(toAccountId = null, feeSen = 0, note = cleanNote)
    }
}

/** A frequent transfer offered as a one-tap chip ("Savings to E-wallet RM 50"). */
data class TransferShortcut(val fromAccountId: String, val toAccountId: String, val amountSen: Long)

/**
 * Picks the most frequent transfer routes from recent transfers, newest first.
 *
 * @param recent recent transfers as (from, to, amount), newest first.
 * @return up to [limit] routes, most used first (ties: most recent first), each with the amount
 *   of its latest transfer.
 */
fun frequentTransfers(recent: List<Triple<String, String, Long>>, limit: Int = 3): List<TransferShortcut> =
    recent.withIndex()
        .groupBy { it.value.first to it.value.second }
        .map { (route, uses) -> Triple(route, uses.size, uses.first()) }
        .sortedWith(compareByDescending<Triple<Pair<String, String>, Int, IndexedValue<Triple<String, String, Long>>>> { it.second }.thenBy { it.third.index })
        .take(limit)
        .map { (route, _, latest) -> TransferShortcut(route.first, route.second, latest.value.third) }
