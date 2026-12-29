package com.itskxi.money.domain

/** What a matching notification becomes. */
enum class RuleResult {
    EXPENSE,
    INCOME,
    TRANSFER,

    /** Never recorded. */
    IGNORE,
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

    /** Without what this kind of result has no use for. */
    fun tidy(): RuleOutcome = when (result) {
        RuleResult.IGNORE -> RuleOutcome(result)
        RuleResult.TRANSFER -> copy(categoryId = null)
        RuleResult.EXPENSE, RuleResult.INCOME -> copy(toAccountId = null)
    }
}

/** A rule of the owner: notifications of [app] that contain [words] are recorded as [outcome]. */
data class PaymentRule(val id: String, val app: PaymentApp, val words: String, val outcome: RuleOutcome) {
    fun matches(app: PaymentApp, title: String, text: String): Boolean =
        app == this.app && words.length >= RULE_WORDS_MIN && noticeWords(title, text).contains(words.squeezed(), ignoreCase = true)
}

/** The messages the app knows by itself. The owner can change what each becomes. */
enum class BuiltInRule(val app: PaymentApp, val usual: RuleResult) {
    TNG_PAID(PaymentApp.TNG, RuleResult.EXPENSE),
    TNG_SENT(PaymentApp.TNG, RuleResult.EXPENSE),
    TNG_RECEIVED(PaymentApp.TNG, RuleResult.INCOME),

    /** Received from the owner's own name. */
    TNG_OWN(PaymentApp.TNG, RuleResult.TRANSFER),
    WALLET_PAID(PaymentApp.SAMSUNG_WALLET, RuleResult.EXPENSE),
}

/**
 * Everything that decides what a notification becomes.
 *
 * @property own the owner's rules. They come before the built-in ones, and of two that fit, the one with more words.
 * @property changed built-in rules the owner changed.
 */
data class PaymentRules(val own: List<PaymentRule> = emptyList(), val changed: Map<BuiltInRule, RuleOutcome> = emptyMap()) {
    fun ownFor(app: PaymentApp, title: String, text: String): PaymentRule? =
        own.filter { it.matches(app, title, text) }.maxByOrNull { it.words.squeezed().length }
}

/** What reading a notification led to. */
sealed interface NoticeReading {
    /** @property rule the built-in rule that read it; null for one of the owner's. */
    data class Payment(val notice: PaymentNotice, val rule: BuiltInRule?) : NoticeReading

    /** A rule says not to record it. */
    data object Ignored : NoticeReading

    /** Has an amount, but no rule fits. The owner may want to make one. */
    data object Unread : NoticeReading

    /** Nothing about money, or a message with a one-time code. It is let go of at once. */
    data object Nothing : NoticeReading
}

/**
 * Reads a notification by [rules].
 *
 * @param isOwner whether money from this person is the owner's own.
 */
fun readNotice(app: PaymentApp, title: String, text: String, rules: PaymentRules = PaymentRules(), isOwner: (String?) -> Boolean = { false }): NoticeReading {
    // Before every rule: these are never kept.
    if (looksLikeSecurityCode("$title $text")) return NoticeReading.Nothing
    val known = readPaymentNotice(app, title, text)
    rules.ownFor(app, title, text)?.let { rule ->
        if (rule.outcome.result == RuleResult.IGNORE) return NoticeReading.Ignored
        val amount = known?.amountSen ?: firstAmountSen(text) ?: firstAmountSen(title) ?: return NoticeReading.Nothing
        val card = known?.card ?: title.trim().takeIf { app == PaymentApp.SAMSUNG_WALLET && it.isNotEmpty() }
        return NoticeReading.Payment((known ?: PaymentNotice(PaymentKind.PAID, amount, card = card)).by(rule.outcome), null)
    }
    if (known == null) {
        val hasAmount = (firstAmountSen(text) ?: firstAmountSen(title)) != null
        return if (hasAmount && !mayHoldCode("$title $text")) NoticeReading.Unread else NoticeReading.Nothing
    }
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
    outcome = outcome,
)

/** Stricter than [looksLikeSecurityCode], for messages that are kept although nothing is known about them. */
private fun mayHoldCode(text: String) = CODE_HINT.containsMatchIn(text) && CODE_NUMBER.containsMatchIn(text)

/** The first ringgit amount in [text], in sen; the owner confirms every entry, so the first one will do. */
fun firstAmountSen(text: String): Long? =
    ANY_AMOUNT.findAll(text).firstNotNullOfOrNull { match -> parseAmountSen(match.groupValues[1])?.takeIf { it > 0 } }

/**
 * Pieces of a notification that could be the words of a rule: what is left when amounts and full stops are cut out,
 * the most telling last part first.
 */
fun ruleWordChoices(title: String, text: String): List<String> =
    (ANY_AMOUNT.split(text).flatMap(WORD_BREAK::split).asReversed() + title)
        .map { it.squeezed().trim('.', ',', '-', '+', '!', ':', ' ') }
        .filter { piece -> piece.length in RULE_WORDS_MIN..RULE_WORDS_MAX && piece.any { it.isLetter() } }
        .distinctBy { it.lowercase() }

private fun noticeWords(title: String, text: String) = "$title $text".squeezed()

private fun String.squeezed() = trim().replace(SPACES, " ")

/** Shorter words would fit nearly every notification. */
const val RULE_WORDS_MIN = 3
const val RULE_WORDS_MAX = 80

private val CODE_HINT = Regex("""\b(codes?|kod|pin|token|login|log in)\b|码|碼""", RegexOption.IGNORE_CASE)
private val CODE_NUMBER = Regex("""(?<![\d.,])\d{3}[ -]?\d{1,5}(?![\d.,]\d|\d)""")
private val SPACES = Regex("\\s+")
private val WORD_BREAK = Regex("""[!\n]|\.(?=\s|$)""")
private val ANY_AMOUNT = Regex("""\b(?:RM|MYR) ?(\d{1,3}(?:,\d{3})+(?:\.\d{1,2})?|\d+(?:\.\d{1,2})?)(?![\d,]*\d|\.\d)""", RegexOption.IGNORE_CASE)
