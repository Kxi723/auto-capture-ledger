package com.itskxi.money.domain

/** Money that moved into and out of one account over a period, in sen. */
data class AccountFlow(val inSen: Long = 0, val outSen: Long = 0)

/**
 * Sums entries into money in and money out per account, for the back of an account card.
 *
 * Every real movement counts: expenses, income, both sides of a transfer (the fee counts as
 * money out) and IOU entries. Balance adjustments are corrections, not movements, so they are
 * left out.
 *
 * @param entries active entries of the period.
 * @param includePending pending entries count by default, as for balances.
 */
fun accountFlows(entries: Iterable<BalanceEntry>, includePending: Boolean = true): Map<String, AccountFlow> {
    val inSen = HashMap<String, Long>()
    val outSen = HashMap<String, Long>()
    fun add(map: HashMap<String, Long>, account: String, sen: Long) {
        map[account] = Math.addExact(map[account] ?: 0L, sen)
    }
    for (entry in entries) {
        if (!includePending && entry.status == TransactionStatus.PENDING) continue
        when (entry.type) {
            TransactionType.EXPENSE, TransactionType.LEND, TransactionType.REPAY ->
                add(outSen, entry.accountId, entry.amountSen)
            TransactionType.INCOME, TransactionType.COLLECT, TransactionType.BORROW ->
                add(inSen, entry.accountId, entry.amountSen)
            TransactionType.TRANSFER -> {
                val to = requireNotNull(entry.toAccountId) { "A transfer needs a destination account" }
                add(outSen, entry.accountId, Math.addExact(entry.amountSen, entry.feeSen))
                add(inSen, to, entry.toAmountSen ?: entry.amountSen)
            }
            TransactionType.ADJUST_UP, TransactionType.ADJUST_DOWN, TransactionType.WRITE_OFF -> Unit
        }
    }
    return (inSen.keys + outSen.keys).associateWith { AccountFlow(inSen[it] ?: 0L, outSen[it] ?: 0L) }
}
