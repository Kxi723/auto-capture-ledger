package com.itskxi.money.domain

/** What a matching notification becomes. */
enum class RuleResult {
    EXPENSE,
    INCOME,
    TRANSFER,

    /** Never recorded. */
    IGNORE,
    ;

    /** Money that came from or went to someone. */
    val isPayment: Boolean get() = this == EXPENSE || this == INCOME
}

/**
 * How a rule records a payment.
 *
 * @property accountId account to use instead of the one of the payment app; for a transfer the one it leaves.
 * @property toAccountId where a transfer arrives.
 * @property categoryId null lets the app choose from habits, as without a rule.
 */
data class RuleOutcome(val result: RuleResult, val accountId: String? = null, val toAccountId: String? = null, val categoryId: String? = null) {
    /** A transfer needs two different accounts; everything else is complete as it is. */
    val isComplete: Boolean get() = result != RuleResult.TRANSFER || (accountId != null && toAccountId != null && accountId != toAccountId)

    /** The accounts it names; a rule waits when one of them is archived. */
    val accountIds: List<String> get() = listOfNotNull(accountId, toAccountId)

    /** Without what this kind of result has no use for. */
    fun tidy(): RuleOutcome = when (result) {
        RuleResult.IGNORE -> RuleOutcome(result)
        RuleResult.TRANSFER -> copy(categoryId = null)
        RuleResult.EXPENSE, RuleResult.INCOME -> copy(toAccountId = null)
    }
}

/**
 * A rule of the owner: notifications of the app [packageName] that contain [words] are recorded as [outcome]. The app
 * knows no message by itself, whatever the payment app or its language.
 *
 * @property words blank for every notification with an amount.
 * @property name where they name who sent the money or who was paid.
 * @property card where they name the card that paid, so every card can have its own account.
 */
data class PaymentRule(
    val id: String,
    val packageName: String,
    val words: String,
    val outcome: RuleOutcome,
    val name: WordPlace? = null,
    val card: WordPlace? = null,
) {
    fun matches(packageName: String, title: String, text: String): Boolean = packageName == this.packageName &&
        (words.isBlank() || ruleWordsFit(words) && noticeWords(title, text).contains(words.squeezed(), ignoreCase = true)) &&
        // Without an amount there is nothing to record, and a rule below may ignore it.
        (words.isNotBlank() && outcome.result == RuleResult.IGNORE || noticeAmount(title, text) != null)
}

/** Shorter words would fit nearly every notification. Two characters say as much in Chinese as a word does in English. */
fun ruleWordsFit(words: String): Boolean = words.squeezed().let { it.length >= RULE_WORDS_MIN || it.length >= RULE_WORDS_MIN_DENSE && it.hasDenseScript() }

/**
 * The rules that decide what a notification becomes, all of them made by the owner.
 *
 * @property own the newest last.
 */
data class PaymentRules(val own: List<PaymentRule> = emptyList()) {
    /**
     * The first one that fits counts. The newest is on top, because exceptions such as one shop are made after the
     * rule for all others; one for every notification only gets what is left.
     */
    val ranked: List<PaymentRule> = own.asReversed().sortedBy { it.words.isBlank() }

    fun ownFor(packageName: String, title: String, text: String): PaymentRule? = ranked.firstOrNull { it.matches(packageName, title, text) }
}

/** What reading a notification led to. */
sealed interface NoticeReading {
    data class Payment(val notice: PaymentNotice) : NoticeReading

    /** A rule says not to record it. */
    data object Ignored : NoticeReading

    /** No rule fits. The owner may want to make a rule. */
    data object Unread : NoticeReading

    /** Empty, or a message with a one-time code. It is let go of at once. */
    data object Nothing : NoticeReading
}

/**
 * Reads a notification of [packageName], an app the owner chose, by [rules].
 *
 * @param isOwner whether money from this person is the owner's own.
 */
fun readNotice(packageName: String, title: String, text: String, rules: PaymentRules, isOwner: (String?) -> Boolean = { false }): NoticeReading {
    val all = "$title $text"
    // Before every rule: a rule does not make a code safe to keep.
    if (all.isBlank() || looksLikeSecurityCode(all) || mayHoldCode(all)) return NoticeReading.Nothing
    val rule = rules.ownFor(packageName, title, text) ?: return NoticeReading.Unread
    val outcome = rule.outcome
    if (outcome.result == RuleResult.IGNORE) return NoticeReading.Ignored
    val amount = noticeAmount(title, text) ?: return NoticeReading.Unread
    val name = if (outcome.result.isPayment) rule.name?.find(title, text) else null
    val card = if (outcome.result.isPayment && outcome.accountId == null) rule.card?.find(title, text) else null
    val kind = when (outcome.result) {
        // Money the owner sent to themselves only changes place.
        RuleResult.INCOME -> if (name != null && isOwner(name)) PaymentKind.RELOAD else PaymentKind.RECEIVED
        RuleResult.TRANSFER -> PaymentKind.RELOAD
        else -> PaymentKind.PAID
    }
    return NoticeReading.Payment(PaymentNotice(kind, amount.minor, outcome, name, card, amount.currency))
}

/**
 * An amount in a notification.
 *
 * @property minor in sen or cents.
 * @property currency null when the message names none; it is the account's then.
 */
data class NoticeAmount(val minor: Long, val currency: String?)

/**
 * The amount a rule records: the first one in one of the two [Currencies], or else the first number with two
 * decimals, unless it belongs to another currency. The owner confirms every entry, so the first one will do.
 */
fun noticeAmount(title: String, text: String): NoticeAmount? {
    fun sen(digits: String) = parseAmountSen(digits)?.takeIf { it > 0 }
    val patterns = AmountPatterns.now
    val parts = listOf(text, title).map { it.replace(BLANKS, " ").replace(SPLIT_AMOUNT, "$1 ") }
    for (part in parts) {
        patterns.any.findAll(part).firstNotNullOfOrNull { match ->
            val (before, digits, decimals, afterDecimals, whole, afterWhole, counted, unit) = match.destructured
            sen(digits + decimals + whole + counted)?.let { NoticeAmount(it, patterns.currencyOf(before + afterDecimals + afterWhole + unit)) }
        }?.let { return it }
    }
    for (part in parts) {
        patterns.plain.findAll(part).firstNotNullOfOrNull { sen(it.groupValues[1]) }?.let { return NoticeAmount(it, null) }
    }
    return null
}

/**
 * Pieces of a notification that could be the words of a rule: what is left when amounts and full stops are cut out,
 * the most telling last part first.
 */
fun ruleWordChoices(title: String, text: String): List<String> =
    (AmountPatterns.now.any.split(text.replace(BLANKS, " ")).flatMap(AmountPatterns.now.plain::split).flatMap(WORD_BREAK::split).asReversed() + title)
        .map { it.squeezed().firstWords().trim { char -> char in " .,-+!:" || char in WIDE_MARKS } }
        .filter { piece -> ruleWordsFit(piece) && piece.length <= RULE_WORDS_MAX && piece.any { it.isLetter() } }
        .distinctBy { it.lowercase() }

/**
 * The one of [ruleWordChoices] to begin with: a piece that [others] of the same app have too, for it stays the same
 * from one payment to the next, and rather none in capitals, which is often a name.
 *
 * @param others titles and texts of other notifications.
 */
fun likelyRuleWords(title: String, text: String, others: List<Pair<String, String>>): String? {
    val all = others.filter { it != title to text }.map { noticeWords(it.first, it.second) }
    return ruleWordChoices(title, text).maxWithOrNull(
        compareBy<String> { piece -> if (all.none { it.contains(piece, ignoreCase = true) }) 0 else if (piece.equals(title.squeezed(), ignoreCase = true)) 1 else 2 }
            .thenBy { piece -> if (CAPITALS.containsMatchIn(piece)) 0 else 1 },
    )
}

/** A long sentence is cut after a whole word, so it still fits a rule. */
private fun String.firstWords() = if (length <= CHOICE_MAX) this else take(CHOICE_MAX + 1).substringBeforeLast(' ').take(CHOICE_MAX)

private fun noticeWords(title: String, text: String) = "$title $text".squeezed()

const val RULE_WORDS_MIN = 3
const val RULE_WORDS_MIN_DENSE = 2
const val RULE_WORDS_MAX = 80
private const val CHOICE_MAX = 40

private const val WIDE_MARKS = "\u3002\uFF01\uFF0C\uFF1B\uFF1A\u3001\u3010\u3011\uFF08\uFF09"
private val BLANKS = Regex("[ \\t\u00A0\u202F\u3000]+")

/** "Amount SGD" on one line and "12.50" on the next; a line that has a number already is complete. */
private val SPLIT_AMOUNT = Regex("""(?<![^\n])([^\d\n]*)\n(?=\d)""")
private val CAPITALS = Regex("""(?<![A-Za-z])[A-Z]{2,}""")
private val WORD_BREAK = Regex("""[!\n\u3002\uFF01\uFF0C\uFF1B]|\.(?=\s|$)""")
