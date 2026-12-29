package com.itskxi.money.domain

import java.time.LocalDateTime

/** The four kinds of entry that move money between a person and the owner. */
val IOU_MONEY_TYPES = listOf(TransactionType.LEND, TransactionType.COLLECT, TransactionType.BORROW, TransactionType.REPAY)

/** Every kind of entry that changes what a person and the owner owe each other. */
val IOU_TYPES = IOU_MONEY_TYPES + TransactionType.WRITE_OFF

/** Longest name of a person. */
const val PERSON_NAME_MAX = 40

/**
 * What an entry adds to a person's balance. A positive balance means the person owes the owner;
 * a negative one means the owner owes the person. Types outside [IOU_TYPES] add nothing.
 */
fun iouDelta(type: TransactionType, amountSen: Long): Long = when (type) {
    TransactionType.LEND, TransactionType.REPAY -> amountSen
    TransactionType.COLLECT, TransactionType.BORROW, TransactionType.WRITE_OFF -> Math.negateExact(amountSen)
    else -> 0L
}

/**
 * The two kinds of entry that make sense next, most likely first: settling the balance, then
 * adding to it. Someone who owes nothing can be lent to or borrowed from.
 */
fun iouTypeOptions(balanceSen: Long): List<TransactionType> = when {
    balanceSen > 0 -> listOf(TransactionType.COLLECT, TransactionType.LEND)
    balanceSen < 0 -> listOf(TransactionType.REPAY, TransactionType.BORROW)
    else -> listOf(TransactionType.LEND, TransactionType.BORROW)
}

/** The kinds the form offers for a balance: also giving up what will not come back. */
fun iouFormOptions(balanceSen: Long): List<TransactionType> =
    iouTypeOptions(balanceSen) + if (balanceSen > 0) listOf(TransactionType.WRITE_OFF) else emptyList()

/** Amount that settles [balanceSen] with an entry of [type]; null when that type cannot settle it. */
fun settlingAmount(balanceSen: Long, type: TransactionType): Long? = when {
    balanceSen > 0 && (type == TransactionType.COLLECT || type == TransactionType.WRITE_OFF) -> balanceSen
    balanceSen < 0 && type == TransactionType.REPAY -> Math.negateExact(balanceSen)
    else -> null
}

/** Everyone's balances added up, each side on its own. */
data class IouTotals(val owedToYouSen: Long = 0, val youOweSen: Long = 0)

fun iouTotals(balances: Iterable<Long>): IouTotals = balances.fold(IouTotals()) { sum, balance ->
    if (balance >= 0) {
        sum.copy(owedToYouSen = Math.addExact(sum.owedToYouSen, balance))
    } else {
        sum.copy(youOweSen = Math.subtractExact(sum.youOweSen, balance))
    }
}

/**
 * What the owner fills in on the IOU form.
 *
 * @property type one of [IOU_TYPES].
 * @property personId a known person, or null to use [personName].
 * @property personName name of someone new; an existing person with that name is reused.
 * @property accountId account the money leaves or enters.
 */
data class IouDraft(
    val type: TransactionType,
    val personId: String?,
    val personName: String = "",
    val amountSen: Long,
    val accountId: String?,
    val occurredAt: LocalDateTime,
    val note: String? = null,
)

/** Reasons an [IouDraft] cannot be saved. */
enum class IouProblem { UnsupportedType, PersonMissing, AmountMissing, AccountMissing }

/** Everything wrong with this draft; empty when it can be saved. */
fun IouDraft.problems(): Set<IouProblem> = buildSet {
    if (type !in IOU_TYPES) add(IouProblem.UnsupportedType)
    if (personId == null && cleanPersonName(personName) == null) add(IouProblem.PersonMissing)
    if (amountSen <= 0) add(IouProblem.AmountMissing)
    if (accountId == null) add(IouProblem.AccountMissing)
}

/** [name] trimmed, inner spaces collapsed and capped; null when nothing is left. */
fun cleanPersonName(name: String): String? =
    name.trim().replace(Regex("\\s+"), " ").take(PERSON_NAME_MAX).trim().takeIf { it.isNotEmpty() }
