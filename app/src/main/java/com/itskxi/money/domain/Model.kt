package com.itskxi.money.domain

/** Kind of account (docs/PLAN.md, section 6). */
enum class AccountType { CASH, BANK, EWALLET, TRANSIT_CARD, CREDIT_CARD, INVESTMENT }

/** Whether a category belongs to spending or income. */
enum class CategoryKind { EXPENSE, INCOME }

/**
 * What a ledger entry does to money. Amounts are always positive; the type decides the direction.
 * Only [EXPENSE] and [INCOME] count in income/expense statistics.
 */
enum class TransactionType {
    EXPENSE,
    INCOME,

    /** Between two of the owner's own accounts. */
    TRANSFER,

    /** Corrects a balance upwards without counting as income. */
    ADJUST_UP,

    /** Corrects a balance downwards without counting as spending. */
    ADJUST_DOWN,

    /** Money lent to a person (leaves the account). */
    LEND,

    /** Money a person paid back (enters the account). */
    COLLECT,

    /** Money borrowed from a person (enters the account). */
    BORROW,

    /** Money paid back to a person (leaves the account). */
    REPAY,

    /**
     * Lent money that will not come back. It settles what the person owes and counts as spending, but moves
     * nothing in an account, because the money left when it was lent.
     */
    WRITE_OFF,
    ;

    /** True for what counts as spending. */
    val isSpending: Boolean get() = this == EXPENSE || this == WRITE_OFF
}

/** Auto-captured and AI entries start as [PENDING] until the owner confirms them. */
enum class TransactionStatus { CONFIRMED, PENDING }

/** Where an entry came from. */
enum class EntrySource { MANUAL, NOTIFICATION, SCREENSHOT, RECEIPT, VOICE, RECURRING, IMPORT }
