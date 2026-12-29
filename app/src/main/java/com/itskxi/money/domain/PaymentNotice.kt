package com.itskxi.money.domain

/** Which way the money of a [PaymentNotice] went. */
enum class PaymentKind {
    /** Paid to a shop. Its name is not kept (the owner's decision, 2026-12-25). */
    PAID,

    /** Sent to a person. Their name is not kept either. */
    SENT,

    /** Received from a person. */
    RECEIVED,

    /** The eWallet was topped up from one of the owner's own accounts. */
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
 * What a payment notification says.
 *
 * @property person who the money came from; null for money going out.
 * @property card name of the card that paid, from Samsung Wallet; null for the eWallet's own balance.
 * @property outcome what a rule of the owner makes of it; null for the usual way.
 */
data class PaymentNotice(
    val kind: PaymentKind,
    val amountSen: Long,
    val person: String? = null,
    val card: String? = null,
    val outcome: RuleOutcome? = null,
    /** Of [amountSen]; null when the message names none, and it is the account's. */
    val currency: String? = MYR,
)

/**
 * Reads a notification of [app], written the way the owner's samples are. Anything worded differently is
 * null: with money, nothing is guessed, and the owner can make a rule for it (see [readNotice]). Messages that mention one-time codes are null too.
 */
fun readPaymentNotice(app: PaymentApp, title: String, text: String): PaymentNotice? {
    val words = text.trim().replace(Regex("\\s+"), " ")
    val all = "$title $words"
    if (looksLikeSecurityCode(all) || UNDONE.containsMatchIn(all)) return null
    return when (app) {
        PaymentApp.TNG -> readTng(words)
        PaymentApp.SAMSUNG_WALLET -> readSamsungWallet(title.trim(), words)
    }
}

private fun readTng(text: String): PaymentNotice? {
    TNG_PAID.find(text)?.let { return notice(PaymentKind.PAID, it.groupValues[1]) }
    TNG_SENT.find(text)?.let { return notice(PaymentKind.SENT, it.groupValues[1]) }
    TNG_RECEIVED.find(text)?.let { return notice(PaymentKind.RECEIVED, it.groupValues[2], person = it.groupValues[1]) }
    return null
}

private fun readSamsungWallet(title: String, text: String): PaymentNotice? {
    if (title.isEmpty()) return null
    WALLET_PAID.matchEntire(text)?.let { return notice(PaymentKind.PAID, it.groupValues[1], card = title) }
    // In Singapore the same message names dollars.
    val dollars = WALLET_PAID_SGD.matchEntire(text)?.groupValues?.get(1) ?: return null
    return notice(PaymentKind.PAID, dollars, card = title)?.copy(currency = SGD)
}

private fun notice(kind: PaymentKind, amount: String, person: String? = null, card: String? = null): PaymentNotice? {
    val sen = parseAmountSen(amount)?.takeIf { it > 0 } ?: return null
    return PaymentNotice(kind, sen, person?.trim(' ', '.')?.takeIf { it.isNotEmpty() }, card)
}

/** The note of an entry made from a payment: who sent the money, and nothing for money going out. */
fun paymentNote(kind: PaymentKind, person: String?): String? =
    if (person.isNullOrBlank() || kind != PaymentKind.RECEIVED) null else "From $person"

private const val DECIMALS = """(\d{1,3}(?:,\d{3})+\.\d{2}|\d+\.\d{2})(?!\d)"""
private const val AMOUNT = "RM ?$DECIMALS"
private val TNG_PAID = Regex("^You have paid $AMOUNT (?:to|for) \\S", RegexOption.IGNORE_CASE)
private val TNG_SENT = Regex("^$AMOUNT has been successfully transferred to \\S", RegexOption.IGNORE_CASE)
private val TNG_RECEIVED = Regex("^(.+?) has transferred $AMOUNT to you\\b", RegexOption.IGNORE_CASE)

/** Shop, then amount, and nothing after it. */
private val WALLET_PAID = Regex("^.*[^\\s\\-+] $AMOUNT$", RegexOption.IGNORE_CASE)
private val WALLET_PAID_SGD = Regex("^.*[^\\s\\-+] (?:SGD|S\\$|\\$) ?$DECIMALS$", RegexOption.IGNORE_CASE)

/** Money that did not move, or came back. */
private val UNDONE = Regex(
    """\b(refund(ed)?|revers(ed|al)|declined|cancel(l?ed|lation)|failed|unsuccessful|rejected|void(ed)?)\b""",
    RegexOption.IGNORE_CASE,
)
