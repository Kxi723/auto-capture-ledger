package com.itskxi.money.domain

import java.time.Duration
import java.time.LocalDateTime
import java.util.UUID

/** The three kinds of rows Money Manager exports. */
enum class MmKind { EXPENSE, INCOME, TRANSFER_OUT }

/** One readable row of the export, still in Money Manager's own terms. Amounts are above zero. */
data class MmRow(
    /** Row number in the spreadsheet. */
    val line: Int,
    val at: LocalDateTime,
    val account: String,
    /** The destination account for [MmKind.TRANSFER_OUT]. */
    val category: String,
    val subcategory: String = "",
    val note: String = "",
    val description: String = "",
    val kind: MmKind,
    val amountSen: Long,
)

/** Why a row is left out of the import. */
enum class MmSkipReason { ZeroAmount, FutureDate, SameAccount, OtherCurrency, Unreadable }

/** A row that is left out, listed in the preview so nothing disappears silently. */
data class MmSkipped(
    val line: Int,
    val reason: MmSkipReason,
    val at: LocalDateTime?,
    val label: String,
    val amountSen: Long?,
)

/** What was read from the file. */
data class MmFile(val rows: List<MmRow>, val skipped: List<MmSkipped>)

/** An old category, mapped as a whole to one of the app's categories. */
data class MmCategoryKey(val kind: CategoryKind, val category: String, val subcategory: String)

/** A ledger entry to be, with account, category and person still as names from the file. */
data class MmEntry(
    /** Same row, same id, every time: importing a file twice adds nothing. */
    val id: String,
    val type: TransactionType,
    val at: LocalDateTime,
    val account: String,
    val toAccount: String? = null,
    val category: MmCategoryKey? = null,
    val person: String? = null,
    val amountSen: Long,
    val note: String? = null,
)

/** An account named in the file. */
data class MmAccount(
    val name: String,
    val entries: Int,
    val first: LocalDateTime,
    val last: LocalDateTime,
    /** Sum of its entries. Opening balances are not in the export, so this is often off. */
    val balanceSen: Long,
)

data class MmCategory(val key: MmCategoryKey, val entries: Int)

/** Everything the import would do, before the owner makes any choices. */
data class MmPlan(
    val entries: List<MmEntry>,
    /** Most used first. */
    val accounts: List<MmAccount>,
    /** Most used first. */
    val categories: List<MmCategory>,
    val skipped: List<MmSkipped>,
) {
    val from: LocalDateTime? = entries.minOfOrNull { it.at }
    val to: LocalDateTime? = entries.maxOfOrNull { it.at }
    fun count(vararg types: TransactionType): Int = entries.count { it.type in types }
}

/**
 * Turns export rows into ledger entries (PLAN.md, section 11):
 * - a transfer to "Receivables" is money lent to the person in the description;
 * - before Money Manager transfers were used, a transfer was typed as an expense "Balance" plus an
 *   income "转账-From"; two such rows with the same amount within [PairWindow] become one transfer;
 * - whatever is left of those, and "Modified Bal.", are balance corrections;
 * - rows after [now] come from Money Manager's repeat feature and have not happened yet.
 */
fun planMoneyManagerImport(file: MmFile, now: LocalDateTime): MmPlan {
    val skipped = file.skipped.toMutableList()
    fun skip(row: MmRow, reason: MmSkipReason) {
        val label = listOf(row.category, row.subcategory, noteOf(row).orEmpty()).filter { it.isNotEmpty() }.joinToString(" · ")
        skipped += MmSkipped(row.line, reason, row.at, label, row.amountSen)
    }

    val rows = file.rows.filter { row ->
        val reason = when {
            row.at > now -> MmSkipReason.FutureDate
            row.kind == MmKind.TRANSFER_OUT && row.category == row.account -> MmSkipReason.SameAccount
            row.kind == MmKind.TRANSFER_OUT && row.category.isEmpty() -> MmSkipReason.Unreadable
            else -> null
        }
        if (reason != null) skip(row, reason)
        reason == null
    }

    // Pair each hand-made "transfer out" with the closest matching "transfer in".
    val unpairedIn = rows.filter { it.kind == MmKind.INCOME && it.category in TransferInNames }.toMutableList()
    val pairs = HashMap<Int, MmRow>()
    for (out in rows.filter { it.kind == MmKind.EXPENSE && it.category in TransferOutNames }) {
        val match = unpairedIn
            .filter { it.amountSen == out.amountSen && it.account != out.account && gap(it, out) <= PairWindow }
            .minByOrNull { gap(it, out) } ?: continue
        unpairedIn.remove(match)
        pairs[out.line] = match
    }
    val pairedIn = pairs.values.mapTo(HashSet()) { it.line }

    val seen = HashMap<String, Int>()
    val entries = rows.filter { it.line !in pairedIn }.map { row ->
        val base = MmEntry(idOf(row, seen), TransactionType.EXPENSE, row.at, row.account, amountSen = row.amountSen, note = noteOf(row))
        val pair = pairs[row.line]
        when {
            pair != null -> base.copy(
                type = TransactionType.TRANSFER,
                toAccount = pair.account,
                note = listOfNotNull(base.note, noteOf(pair)).distinct().joinToString(" · ").ifEmpty { null },
            )
            row.kind == MmKind.TRANSFER_OUT && row.category in ReceivableNames ->
                base.copy(type = TransactionType.LEND, person = personOf(row))
            row.kind == MmKind.TRANSFER_OUT -> base.copy(type = TransactionType.TRANSFER, toAccount = row.category)
            row.category in AdjustmentNames || row.category in TransferOutNames || row.category in TransferInNames ->
                base.copy(type = if (row.kind == MmKind.INCOME) TransactionType.ADJUST_UP else TransactionType.ADJUST_DOWN)
            row.kind == MmKind.INCOME -> base.copy(
                type = TransactionType.INCOME,
                category = MmCategoryKey(CategoryKind.INCOME, row.category, row.subcategory),
            )
            else -> base.copy(category = MmCategoryKey(CategoryKind.EXPENSE, row.category, row.subcategory))
        }
    }

    return MmPlan(
        entries = entries,
        accounts = accountsOf(entries),
        categories = entries.mapNotNull { it.category }.groupingBy { it }.eachCount()
            .map { (key, count) -> MmCategory(key, count) }.sortedByDescending { it.entries },
        skipped = skipped.sortedBy { it.line },
    )
}

private fun accountsOf(entries: List<MmEntry>): List<MmAccount> {
    val balances = accountBalances(
        entries.map { BalanceEntry(it.type, TransactionStatus.CONFIRMED, it.account, it.toAccount, it.amountSen) },
    )
    return entries.flatMap { entry -> listOfNotNull(entry.account, entry.toAccount).map { it to entry.at } }
        .groupBy({ it.first }, { it.second })
        .map { (name, times) -> MmAccount(name, times.size, times.min(), times.max(), balances[name] ?: 0L) }
        .sortedByDescending { it.entries }
}

/** Money Manager has two text fields, the app has one note. */
private fun noteOf(row: MmRow): String? =
    listOf(row.note, row.description).filter { it.isNotEmpty() }.distinct().joinToString(" · ").ifEmpty { null }

private fun personOf(row: MmRow): String = row.description.ifEmpty { row.note }.ifEmpty { UNKNOWN_PERSON }

private fun gap(a: MmRow, b: MmRow): Duration = Duration.between(a.at, b.at).abs()

private fun idOf(row: MmRow, seen: MutableMap<String, Int>): String {
    val content = with(row) {
        listOf(at, account, category, subcategory, note, description, kind, amountSen).joinToString("\u001F")
    }
    // Identical rows are told apart by their position among each other.
    val copy = seen.merge(content, 1, Int::plus)
    return UUID.nameUUIDFromBytes("money-manager\u001F$content\u001F$copy".toByteArray()).toString()
}

private val PairWindow: Duration = Duration.ofMinutes(5)
private const val UNKNOWN_PERSON = "Unknown"
private val ReceivableNames = setOf("Receivables", "Receivable", "应收款", "應收款")
private val AdjustmentNames = setOf("Modified Bal.")
private val TransferOutNames = setOf("Balance")
private val TransferInNames = setOf("转账-From")
