package com.itskxi.money.domain

/**
 * What the owner fills in when adding or editing an account. The balance is not part of it:
 * a new account's opening balance and later corrections are recorded as adjustment entries.
 *
 * @property skinKey preset card face key (see ui.theme.CardSkin).
 * @property last4 last four digits for the card face, or null.
 * @property currency one of [Currencies]; fixed once the account exists, so editing ignores it.
 */
data class AccountDraft(
    val name: String,
    val type: AccountType,
    val skinKey: String,
    val last4: String? = null,
    val includeInTotal: Boolean = true,
    val currency: String = Currencies.home,
    val shape: AccountShape = AccountShape.CARD,
)

/** What an account looks like: its picture keeps the proportions of the real thing. */
enum class AccountShape(val aspectRatio: Float) {
    /** A bank card, 85.60 x 53.98 mm. */
    CARD(1.586f),

    /** A banknote, longer and slimmer; for cash. RM 1 is 120 x 65 mm. */
    NOTE(1.85f),
    ;

    companion object {
        /** [CARD] for null and for names this version does not know. */
        fun of(name: String?): AccountShape = entries.firstOrNull { it.name == name } ?: CARD
    }
}

/** Reasons an [AccountDraft] cannot be saved. */
enum class AccountProblem { NameEmpty, NameTooLong, Last4Invalid }

/** Longest account name; it must fit on the card face at 22sp. */
const val ACCOUNT_NAME_MAX = 24

/** Everything wrong with this draft; empty when it can be saved. */
fun AccountDraft.problems(): Set<AccountProblem> = buildSet {
    val trimmed = name.trim()
    if (trimmed.isEmpty()) add(AccountProblem.NameEmpty)
    if (trimmed.length > ACCOUNT_NAME_MAX) add(AccountProblem.NameTooLong)
    val digits = last4?.trim().orEmpty()
    if (digits.isNotEmpty() && !LAST4_PATTERN.matches(digits)) add(AccountProblem.Last4Invalid)
}

/** The draft as it is stored: name trimmed, blank last digits dropped. */
fun AccountDraft.normalized(): AccountDraft =
    copy(name = name.trim(), last4 = last4?.trim()?.takeIf { it.isNotEmpty() })

private val LAST4_PATTERN = Regex("""\d{4}""")
