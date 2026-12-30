package com.itskxi.money.domain

/** Which way the money of a [PaymentNotice] went. */
enum class PaymentKind {
    /** Paid. The name of the shop is noted only when the owner wants that (see [paymentNote]). */
    PAID,

    /** Sent to a person. Their name is treated the same way. */
    SENT,

    /** Received from a person. */
    RECEIVED,

    /** Moved here from one of the owner's own accounts. */
    RELOAD,
    ;

    val type: TransactionType
        get() = when (this) {
            PAID, SENT -> TransactionType.EXPENSE
            RECEIVED -> TransactionType.INCOME
            RELOAD -> TransactionType.TRANSFER
        }

    /** True when the money arrives in the account the payment belongs to. */
    val isIncoming: Boolean get() = this == RECEIVED || this == RELOAD
}

/**
 * What a payment notification says, read by a rule of the owner.
 *
 * @property outcome what the rule makes of it.
 * @property person who the money came from, or the shop or person it went to; null when the rule does not read it.
 * @property card the card that paid; null when the rule does not read it.
 * @property currency of [amountSen]; null when the message names none, and it is the account's.
 */
data class PaymentNotice(
    val kind: PaymentKind,
    val amountSen: Long,
    val outcome: RuleOutcome,
    val person: String? = null,
    val card: String? = null,
    val currency: String? = null,
)

/**
 * The note of an entry made from a payment: who sent the money, and nothing for money going out.
 *
 * @param payees the owner wants to know who was paid as well. Off unless they turn it on.
 */
fun paymentNote(kind: PaymentKind, person: String?, payees: Boolean = false): String? = when {
    person.isNullOrBlank() -> null
    kind == PaymentKind.RECEIVED -> "From $person"
    !payees -> null
    kind == PaymentKind.PAID -> person
    kind == PaymentKind.SENT -> "To $person"
    else -> null
}
