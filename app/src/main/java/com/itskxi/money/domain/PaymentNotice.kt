package com.itskxi.money.domain

/** Which way the money of a [PaymentNotice] went. */
enum class PaymentKind {
    /** Paid to a shop. Its name is not kept (the owner's decision, 2026-12-25). */
    PAID,

    /** Sent to a person. */
    SENT,

    /** Received from a person. */
    RECEIVED,
    ;

    val type: TransactionType get() = if (this == RECEIVED) TransactionType.INCOME else TransactionType.EXPENSE
}

/**
 * What a payment notification says.
 *
 * @property person who the money came from or went to; null for shops.
 * @property card name of the card that paid, from Samsung Wallet; null for the eWallet's own balance.
 */
data class PaymentNotice(val kind: PaymentKind, val amountSen: Long, val person: String? = null, val card: String? = null)

/**
 * Reads a notification of [app], written the way the owner's samples are. Anything worded differently is
 * null and stays in the list of notifications: with money, nothing is guessed. Messages that mention
 * one-time codes are null too, because their digits were hidden before they were stored.
 */
fun readPaymentNotice(app: PaymentApp, title: String, text: String): PaymentNotice? {
    val words = text.trim().replace(Regex("\\s+"), " ")
    val all = "$title $words"
    if (looksLikeSecurityCode(all) || UNDONE.containsMatchIn(all)) return null
    return when (app) {
        PaymentApp.TNG -> readTng(words)
        PaymentApp.SAMSUNG_WALLET -> readSamsungWallet(title.trim(), words)
        // No sample yet.
        PaymentApp.HLB -> null
    }
}

private fun readTng(text: String): PaymentNotice? {
    TNG_PAID.find(text)?.let { return notice(PaymentKind.PAID, it.groupValues[1]) }
    TNG_SENT.find(text)?.let { return notice(PaymentKind.SENT, it.groupValues[1], person = it.groupValues[2]) }
    TNG_RECEIVED.find(text)?.let { return notice(PaymentKind.RECEIVED, it.groupValues[2], person = it.groupValues[1]) }
    return null
}

private fun readSamsungWallet(title: String, text: String): PaymentNotice? {
    if (title.isEmpty()) return null
    val amount = WALLET_PAID.matchEntire(text)?.groupValues?.get(1) ?: return null
    return notice(PaymentKind.PAID, amount, card = title)
}

private fun notice(kind: PaymentKind, amount: String, person: String? = null, card: String? = null): PaymentNotice? {
    val sen = parseAmountSen(amount)?.takeIf { it > 0 } ?: return null
    return PaymentNotice(kind, sen, person?.trim(' ', '.')?.takeIf { it.isNotEmpty() }, card)
}

/** The note of an entry made from a payment: the person, never the shop. */
fun paymentNote(kind: PaymentKind, person: String?): String? = when {
    person.isNullOrBlank() || kind == PaymentKind.PAID -> null
    kind == PaymentKind.RECEIVED -> "From $person"
    else -> "To $person"
}

private const val AMOUNT = """RM ?(\d{1,3}(?:,\d{3})+\.\d{2}|\d+\.\d{2})(?!\d)"""
private val TNG_PAID = Regex("^You have paid $AMOUNT (?:to|for) \\S", RegexOption.IGNORE_CASE)
private val TNG_SENT = Regex("^$AMOUNT has been successfully transferred to (.+)$", RegexOption.IGNORE_CASE)
private val TNG_RECEIVED = Regex("^(.+?) has transferred $AMOUNT to you\\b", RegexOption.IGNORE_CASE)

/** Shop, then amount, and nothing after it. */
private val WALLET_PAID = Regex("^.*[^\\s\\-+] $AMOUNT$", RegexOption.IGNORE_CASE)

/** Money that did not move, or came back. */
private val UNDONE = Regex(
    """\b(refund(ed)?|revers(ed|al)|declined|cancel(l?ed|lation)|failed|unsuccessful|rejected|void(ed)?)\b""",
    RegexOption.IGNORE_CASE,
)
