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
 * A rule of the owner: notifications of the app [packageName] that contain [words] are recorded as [outcome].
 *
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
    fun matches(packageName: String, title: String, text: String): Boolean =
        packageName == this.packageName && words.squeezed().length >= RULE_WORDS_MIN && noticeWords(title, text).contains(words.squeezed(), ignoreCase = true)
}

/** The messages the app knows by itself. The owner can change what each becomes. */
enum class BuiltInRule(
    val app: PaymentApp,
    val usual: RuleResult,
    /** The words it goes by, which the owner can change when the app words it differently; null when it has none of its own. */
    val words: String? = null,
) {
    TNG_PAID(PaymentApp.TNG, RuleResult.EXPENSE, "You have paid"),
    TNG_SENT(PaymentApp.TNG, RuleResult.EXPENSE, "has been successfully transferred to"),
    TNG_RECEIVED(PaymentApp.TNG, RuleResult.INCOME, "has transferred"),

    /** Received from the owner's own name. */
    TNG_OWN(PaymentApp.TNG, RuleResult.TRANSFER),
    WALLET_PAID(PaymentApp.SAMSUNG_WALLET, RuleResult.EXPENSE),
}

/**
 * Everything that decides what a notification becomes.
 *
 * @property own the owner's rules. They come before the built-in ones, and of two that fit, the one with more words.
 * @property changed built-in rules the owner changed.
 * @property words the owner's words for built-in rules, instead of the sentence the app knows.
 */
data class PaymentRules(
    val own: List<PaymentRule> = emptyList(),
    val changed: Map<BuiltInRule, RuleOutcome> = emptyMap(),
    val words: Map<BuiltInRule, String> = emptyMap(),
) {
    fun ownFor(packageName: String, title: String, text: String): PaymentRule? =
        own.filter { it.matches(packageName, title, text) }.maxByOrNull { it.words.squeezed().length }
}

/** What reading a notification led to. */
sealed interface NoticeReading {
    /** @property rule the built-in rule that read it; null for one of the owner's. */
    data class Payment(val notice: PaymentNotice, val rule: BuiltInRule?) : NoticeReading

    /** A rule says not to record it. */
    data object Ignored : NoticeReading

    /** No rule fits, or one does but there is no amount to record. The owner may want to make a rule. */
    data object Unread : NoticeReading

    /** Empty, or a message with a one-time code. It is let go of at once. */
    data object Nothing : NoticeReading
}

/**
 * Reads a notification of [packageName], an app the owner chose, by [rules].
 *
 * @param isOwner whether money from this person is the owner's own.
 */
fun readNotice(packageName: String, title: String, text: String, rules: PaymentRules = PaymentRules(), isOwner: (String?) -> Boolean = { false }): NoticeReading {
    // Before every rule: these are never kept.
    if (looksLikeSecurityCode("$title $text")) return NoticeReading.Nothing
    val app = PaymentApp.of(packageName)
    val words = rules.words.filterValues { it.squeezed().length >= RULE_WORDS_MIN }
    val sentence = app?.let { readPaymentNotice(it, title, text, reworded = words.keys) }
    // Nothing is known about any other message, so a rule does not make it safe to keep either.
    if (sentence == null && mayHoldCode("$title $text")) return NoticeReading.Nothing
    val known = sentence ?: app?.let { readReworded(it, title, text, words) }
    rules.ownFor(packageName, title, text)?.let { rule ->
        if (rule.outcome.result == RuleResult.IGNORE) return NoticeReading.Ignored
        val name = rule.name?.find(title, text)
        fun PaymentNotice.byRule(): PaymentNotice {
            val notice = by(rule.outcome).let { if (name == null) it else it.copy(person = name) }
            // Only a name the owner pointed out can turn income into their own money.
            val own = name != null && notice.kind == PaymentKind.RECEIVED && isOwner(name)
            return if (own) notice.copy(kind = PaymentKind.RELOAD) else notice
        }
        if (known != null) return NoticeReading.Payment(known.byRule(), null)
        val amount = noticeAmount(title, text) ?: return NoticeReading.Unread
        val card = if (app == PaymentApp.SAMSUNG_WALLET) title.trim().ifEmpty { null } else rule.card?.find(title, text)
        return NoticeReading.Payment(PaymentNotice(PaymentKind.PAID, amount.minor, card = card, currency = amount.currency).byRule(), null)
    }
    if (known == null) return if ("$title$text".isBlank()) NoticeReading.Nothing else NoticeReading.Unread
    val rule = when {
        app == PaymentApp.SAMSUNG_WALLET -> BuiltInRule.WALLET_PAID
        known.kind == PaymentKind.SENT -> BuiltInRule.TNG_SENT
        known.kind == PaymentKind.RECEIVED -> if (isOwner(known.person)) BuiltInRule.TNG_OWN else BuiltInRule.TNG_RECEIVED
        else -> BuiltInRule.TNG_PAID
    }
    val outcome = rules.changed[rule] ?: return NoticeReading.Payment(known, rule)
    return if (outcome.result == RuleResult.IGNORE) NoticeReading.Ignored else NoticeReading.Payment(known.by(outcome), rule)
}

private fun PaymentNotice.by(outcome: RuleOutcome) = copy(
    kind = when (outcome.result) {
        RuleResult.INCOME -> PaymentKind.RECEIVED
        RuleResult.TRANSFER -> PaymentKind.RELOAD
        else -> if (kind.isIncoming) PaymentKind.PAID else kind
    },
    // Whoever was paid did not send the money, and the other way round.
    person = person.takeIf { kind.isIncoming == (outcome.result == RuleResult.INCOME) },
    outcome = outcome,
)

/** Reads a message by the owner's [words] for a built-in rule. It still has to name an amount, and money that came back or did not move is left out. */
private fun readReworded(app: PaymentApp, title: String, text: String, words: Map<BuiltInRule, String>): PaymentNotice? {
    val all = noticeWords(title, text)
    if (moneyDidNotMove(all)) return null
    // Of two that fit, the one with more words, as with the owner's own rules.
    val (rule, found) = words.mapValues { it.value.squeezed() }.filter { (rule, words) -> rule.app == app && all.contains(words, ignoreCase = true) }
        .maxByOrNull { it.value.length } ?: return null
    val amount = noticeAmount(title, text) ?: return null
    val line = text.squeezed()
    val (kind, person) = when (rule) {
        BuiltInRule.TNG_RECEIVED -> PaymentKind.RECEIVED to line.take(maxOf(0, line.indexOf(found, ignoreCase = true))).cleanName()
        BuiltInRule.TNG_SENT -> PaymentKind.SENT to payeeIn(line)
        else -> PaymentKind.PAID to payeeIn(line)
    }
    return PaymentNotice(kind, amount.minor, person, currency = amount.currency ?: MYR)
}

/** "to KOPI STALL" up to the end of the sentence. */
private fun payeeIn(line: String) = PAYEE.find(line)?.groupValues?.get(1)?.let(::firstSentence)?.cleanName()

/** Stricter than [looksLikeSecurityCode], for messages that are kept although nothing is known about them. */
private fun mayHoldCode(text: String) = CODE_HINT.containsMatchIn(text) && CODE_NUMBER.containsMatchIn(text)

/**
 * An amount in a notification.
 *
 * @property minor in sen or cents.
 * @property currency null when the message names none; it is the account's then.
 */
data class NoticeAmount(val minor: Long, val currency: String?)

/**
 * The amount a rule records: the first one in ringgit or Singapore dollars, or else the first number with two
 * decimals, unless it belongs to another currency. The owner confirms every entry, so the first one will do.
 */
fun noticeAmount(title: String, text: String): NoticeAmount? {
    fun sen(digits: String) = parseAmountSen(digits)?.takeIf { it > 0 }
    for (part in listOf(text, title)) {
        ANY_AMOUNT.findAll(part).firstNotNullOfOrNull { match ->
            val (before, digits, decimals, afterDecimals, whole, afterWhole) = match.destructured
            sen(digits + decimals + whole)?.let { NoticeAmount(it, currencyOf(before + afterDecimals + afterWhole)) }
        }?.let { return it }
    }
    for (part in listOf(text, title)) {
        PLAIN_AMOUNT.findAll(part).firstNotNullOfOrNull { sen(it.groupValues[1]) }?.let { return NoticeAmount(it, null) }
    }
    return null
}

/** The app knows two currencies, so a dollar without a country is Singapore's. */
private fun currencyOf(sign: String) = if (sign.uppercase() in setOf("RM", "MYR")) MYR else SGD

/**
 * Pieces of a notification that could be the words of a rule: what is left when amounts and full stops are cut out,
 * the most telling last part first.
 */
fun ruleWordChoices(title: String, text: String): List<String> =
    (ANY_AMOUNT.split(text).flatMap(WORD_BREAK::split).asReversed() + title)
        .map { it.squeezed().firstWords().trim('.', ',', '-', '+', '!', ':', ' ') }
        .filter { piece -> piece.length in RULE_WORDS_MIN..RULE_WORDS_MAX && piece.any { it.isLetter() } }
        .distinctBy { it.lowercase() }

/** A long sentence is cut after a whole word, so it still fits a rule. */
private fun String.firstWords() = if (length <= CHOICE_MAX) this else take(CHOICE_MAX + 1).substringBeforeLast(' ').take(CHOICE_MAX)

private fun noticeWords(title: String, text: String) = "$title $text".squeezed()

/** Shorter words would fit nearly every notification. */
const val RULE_WORDS_MIN = 3
const val RULE_WORDS_MAX = 80
private const val CHOICE_MAX = 40

private val CODE_HINT = Regex("""\b(codes?|kod|pin|token|login|log in)\b|码|碼""", RegexOption.IGNORE_CASE)
private val CODE_NUMBER = Regex("""(?<![\d.,])\d{3}[ -]?\d{1,5}(?![\d.,]\d|\d)""")
private val PAYEE = Regex("""\b(?:to|for) (\S.*)$""", RegexOption.IGNORE_CASE)
private val WORD_BREAK = Regex("""[!\n]|\.(?=\s|$)""")
private const val DIGITS = """(\d{1,3}(?:,\d{3})+(?:\.\d{1,2})?|\d+(?:\.\d{1,2})?)(?![\d,]*\d|\.\d)"""

private const val FOREIGN = "USD|EUR|GBP|IDR|THB|JPY|AUD|CNY|RMB|HKD|TWD|KRW|PHP|VND|INR|NZD|CAD|CHF|BND"

/**
 * "RM 12.50", "S$12.50" and "$5", or "12.50 SGD"; not the dollars of other countries, as in "$5 USD" or "US $5".
 * A number before the currency is no amount when a better one comes right after it, as in "card 4321 RM 12.50", but
 * a date or time after it changes nothing, as in "12.50 SGD 14:30".
 */
private val ANY_AMOUNT = Regex(
    """(?<![A-Za-z$])(RM|MYR|SGD|S\$|(?<!\b(?:US|AU|HK|NZ|CA|NT|$FOREIGN) )\$) ?$DIGITS(?! ?(?:$FOREIGN)\b)|""" +
        """(?<![\d.,:/])(\d{1,3}(?:,\d{3})+\.\d{1,2}|\d+\.\d{1,2})(?![\d,]*\d|\.\d) ?(RM|MYR|SGD)\b(?! ?\d[\d,]*\.\d{2}(?!\d))|""" +
        """(?<![\d.,:/])(\d{1,3}(?:,\d{3})+|\d+)(?![\d,.]*\d) ?(RM|MYR|SGD)\b(?! ?\d[\d,]*(?:\.\d{1,2})?(?![\d,.]*[-/:\d]))""",
    RegexOption.IGNORE_CASE,
)
private val PLAIN_AMOUNT = Regex(
    """(?<![\d.,:/])(?<!(?:$FOREIGN) ?)(?<!(?:Rp|[A-Z]\$|[$\u20AC\u00A3\u00A5\u0E3F]) ?)(\d{1,3}(?:,\d{3})+\.\d{2}|\d+\.\d{2})(?![\d%:/]|\.\d| ?(?:$FOREIGN|%))""",
    RegexOption.IGNORE_CASE,
)
