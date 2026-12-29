package com.itskxi.money.ui.ious

import com.itskxi.money.data.db.PersonEntity
import com.itskxi.money.data.db.TransactionEntity
import com.itskxi.money.domain.TransactionStatus
import com.itskxi.money.domain.TransactionType
import com.itskxi.money.domain.iouDelta
import java.time.LocalDateTime

/** One entry on a person's timeline. */
data class IouEntryUi(
    val id: String,
    /** One of IOU_TYPES. */
    val type: TransactionType,
    val occurredAt: LocalDateTime,
    /** Always positive. */
    val amountSen: Long,
    val accountId: String,
    /** Empty for what was written off, which moves nothing in an account. */
    val accountName: String,
    /** Null when empty or when it only repeats the person's name (imported entries). */
    val note: String?,
    val isPending: Boolean = false,
) {
    /** True when the owner's money went out: draw it on the right, like a sent message. */
    val isOut: Boolean get() = type == TransactionType.LEND || type == TransactionType.REPAY
}

/** One person with their balance and timeline. */
data class IouPersonUi(
    val id: String,
    val name: String,
    /** Positive: owes the owner. Negative: the owner owes them. Zero: settled. */
    val balanceSen: Long,
    /** Oldest first. */
    val entries: List<IouEntryUi>,
) {
    /** First letter for the round avatar. */
    val initial: String
        get() = name.firstOrNull { it.isLetterOrDigit() }?.uppercase() ?: "?"

    val lastEntry: IouEntryUi? get() = entries.lastOrNull()
}

/**
 * Puts each person together with their entries.
 *
 * @param entries oldest first.
 * @return open balances first (largest first), then settled people, most recent first.
 */
internal fun iouPeople(
    people: List<PersonEntity>,
    entries: List<TransactionEntity>,
    accountNames: Map<String, String>,
): List<IouPersonUi> {
    val byPerson = entries.groupBy { it.personId }
    return people.map { person ->
        val rows = byPerson[person.id].orEmpty()
        IouPersonUi(
            id = person.id,
            name = person.name,
            balanceSen = rows.fold(0L) { sum, row -> Math.addExact(sum, iouDelta(row.type, row.amountSen)) },
            entries = rows.map { row ->
                IouEntryUi(
                    id = row.id,
                    type = row.type,
                    occurredAt = row.occurredAt,
                    amountSen = row.amountSen,
                    accountId = row.accountId,
                    accountName = accountNames[row.accountId].takeUnless { row.type == TransactionType.WRITE_OFF }.orEmpty(),
                    note = row.note?.trim()?.takeIf { it.isNotEmpty() && !it.equals(person.name, ignoreCase = true) },
                    isPending = row.status == TransactionStatus.PENDING,
                )
            },
        )
    }.sortedWith(
        compareBy<IouPersonUi> { it.balanceSen == 0L }
            .thenByDescending { kotlin.math.abs(it.balanceSen) }
            .thenByDescending { it.lastEntry?.occurredAt ?: LocalDateTime.MIN }
            .thenBy { it.name.lowercase() },
    )
}
