package com.itskxi.money.domain

/** Which way the money of a [PaymentNotice] went. */
enum class PaymentKind {
    /** Paid to a shop. Its name is noted only when the owner wants that (see [paymentNote]). */
    PAID,

    /** Sent to a person. Their name is treated the same way. */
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
 * @property person who the money came from, or the shop or person it went to; null when it is not named.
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
 *
 * @param reworded built-in rules that go by words of the owner instead, so their usual sentence no longer counts.
 */
fun readPaymentNotice(app: PaymentApp, title: String, text: String, reworded: Set<BuiltInRule> = emptySet()): PaymentNotice? {
    val words = text.trim().replace(Regex("\\s+"), " ")
    val all = "$title $words"
    if (looksLikeSecurityCode(all) || moneyDidNotMove(all)) return null
    return when (app) {
        PaymentApp.TNG -> readTng(words, reworded)
        PaymentApp.SAMSUNG_WALLET -> readSamsungWallet(title.trim(), words)
    }
}

private fun readTng(text: String, reworded: Set<BuiltInRule>): PaymentNotice? {
    fun Regex.unless(rule: BuiltInRule) = if (rule in reworded) null else find(text)
    TNG_PAID.unless(BuiltInRule.TNG_PAID)?.let { return notice(PaymentKind.PAID, it.groupValues[1], person = firstSentence(it.groupValues[2])) }
    TNG_SENT.unless(BuiltInRule.TNG_SENT)?.let { return notice(PaymentKind.SENT, it.groupValues[1], person = firstSentence(it.groupValues[2])) }
    TNG_RECEIVED.unless(BuiltInRule.TNG_RECEIVED)?.let { return notice(PaymentKind.RECEIVED, it.groupValues[2], person = it.groupValues[1]) }
    return null
}

/** True for messages about money that did not move, or came back. */
internal fun moneyDidNotMove(text: String) = UNDONE.containsMatchIn(text)

/** Up to a full stop that a new sentence follows, so "SDN. BHD." stays whole. */
internal fun firstSentence(text: String) = text.split(NEXT_SENTENCE, 2).first()

private fun readSamsungWallet(title: String, text: String): PaymentNotice? {
    if (title.isEmpty()) return null
    WALLET_PAID.matchEntire(text)?.let { return notice(PaymentKind.PAID, it.groupValues[2], it.groupValues[1], title) }
    // In Singapore the same message names dollars.
    val (shop, dollars) = WALLET_PAID_SGD.matchEntire(text)?.destructured ?: return null
    return notice(PaymentKind.PAID, dollars, shop, title)?.copy(currency = SGD)
}

private fun notice(kind: PaymentKind, amount: String, person: String? = null, card: String? = null): PaymentNotice? {
    val sen = parseAmountSen(amount)?.takeIf { it > 0 } ?: return null
    return PaymentNotice(kind, sen, person?.trim(' ', '.')?.takeIf { it.isNotEmpty() }, card)
}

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

private const val DECIMALS = """(\d{1,3}(?:,\d{3})+\.\d{2}|\d+\.\d{2})(?!\d)"""
private const val AMOUNT = "RM ?$DECIMALS"
private val TNG_PAID = Regex("^You have paid $AMOUNT (?:to|for) (\\S.*)", RegexOption.IGNORE_CASE)
private val TNG_SENT = Regex("^$AMOUNT has been successfully transferred to (\\S.*)", RegexOption.IGNORE_CASE)
private val TNG_RECEIVED = Regex("^(.+?) has transferred $AMOUNT to you\\b", RegexOption.IGNORE_CASE)

/** Shop, then amount, and nothing after it. */
private val WALLET_PAID = Regex("^(.*[^\\s\\-+]) $AMOUNT$", RegexOption.IGNORE_CASE)
private val WALLET_PAID_SGD = Regex("^(.*[^\\s\\-+]) (?:SGD|S\\$|\\$) ?$DECIMALS$", RegexOption.IGNORE_CASE)

private val NEXT_SENTENCE = Regex("""[.!]\s+(?=[A-Z][a-z]+\s+[a-z])""")

private val UNDONE = Regex(
    """\b(refund(ed)?|revers(ed|al)|declined|cancel(l?ed|lation)|failed|unsuccessful|rejected|void(ed)?)\b""",
    RegexOption.IGNORE_CASE,
)
