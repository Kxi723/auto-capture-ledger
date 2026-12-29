package com.itskxi.money.domain

/**
 * The parts of a ledger entry that affect account balances.
 *
 * @property amountSen amount leaving or entering [accountId], in that account's currency (sen).
 * @property toAmountSen amount arriving in [toAccountId] for transfers; defaults to [amountSen]
 *   when both accounts use the same currency.
 * @property feeSen transfer fee charged to [accountId] on top of [amountSen].
 */
data class BalanceEntry(
    val type: TransactionType,
    val status: TransactionStatus,
    val accountId: String,
    val toAccountId: String? = null,
    val amountSen: Long,
    val toAmountSen: Long? = null,
    val feeSen: Long = 0,
)

/**
 * Sums entries into a balance per account.
 *
 * @param entries active (not deleted) entries; opening balances are ADJUST_UP entries.
 * @param includePending pending entries count by default (decided 2026-12-20, PLAN.md section 16).
 * @return account id to balance in sen; accounts without entries are absent.
 */
fun accountBalances(entries: Iterable<BalanceEntry>, includePending: Boolean = true): Map<String, Long> {
    val balances = HashMap<String, Long>()
    fun add(accountId: String, delta: Long) {
        balances[accountId] = Math.addExact(balances[accountId] ?: 0L, delta)
    }
    for (entry in entries) {
        if (!includePending && entry.status == TransactionStatus.PENDING) continue
        when (entry.type) {
            TransactionType.EXPENSE,
            TransactionType.ADJUST_DOWN,
            TransactionType.LEND,
            TransactionType.REPAY,
            -> add(entry.accountId, -entry.amountSen)

            TransactionType.INCOME,
            TransactionType.ADJUST_UP,
            TransactionType.COLLECT,
            TransactionType.BORROW,
            -> add(entry.accountId, entry.amountSen)

            TransactionType.WRITE_OFF -> Unit

            TransactionType.TRANSFER -> {
                val to = requireNotNull(entry.toAccountId) { "A transfer needs a destination account" }
                add(entry.accountId, -Math.addExact(entry.amountSen, entry.feeSen))
                add(to, entry.toAmountSen ?: entry.amountSen)
            }
        }
    }
    return balances
}
