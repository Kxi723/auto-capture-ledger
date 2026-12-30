package com.itskxi.money.data.capture

import android.content.SharedPreferences
import androidx.core.content.edit
import androidx.room.withTransaction
import com.itskxi.money.data.TransactionRepository
import com.itskxi.money.data.db.AccountEntity
import com.itskxi.money.data.db.MoneyDatabase
import com.itskxi.money.data.db.TransactionEntity
import com.itskxi.money.domain.CategoryKind
import com.itskxi.money.domain.Currencies
import com.itskxi.money.domain.ENTRY_NOTE_MAX
import com.itskxi.money.domain.EntryDraft
import com.itskxi.money.domain.EntrySource
import com.itskxi.money.domain.MYR
import com.itskxi.money.domain.PaymentKind
import com.itskxi.money.domain.RuleOutcome
import com.itskxi.money.domain.RuleResult
import com.itskxi.money.domain.TransactionType
import com.itskxi.money.domain.convertMoney
import com.itskxi.money.domain.guessCategory
import com.itskxi.money.domain.paymentNote
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import java.time.Duration
import java.time.LocalDateTime

/** Something that pays: an app, or one of its cards. */
data class PaymentSource(
    /** Name of the setting that remembers its account. */
    val key: String,
    val label: String,
    /** What the name of its account is compared with: a card has nothing to do with the account of the app. */
    val name: String = label,
) {
    companion object {
        /** Where the payments of shared TnG screenshots go: the same place as those of its notifications. */
        val Tng = app(CaptureApp("my.com.tngdigital.ewallet", "TnG eWallet"))

        fun app(app: CaptureApp, card: String? = null) =
            if (card == null) PaymentSource("app:${app.packageName}", app.label) else PaymentSource("app:${app.packageName}:${card.lowercase()}", "${app.label} $card", card)
    }
}

/** Which account each [PaymentSource] belongs to: the owner's choice, or else the one whose name fits. */
class CaptureAccounts(private val prefs: SharedPreferences) {
    init {
        OldCapture.moveAccounts(prefs)
    }

    private val state = MutableStateFlow(prefs.all.mapNotNull { (key, value) -> (value as? String)?.let { key to it } }.toMap())

    /** Account ids the owner chose, by [PaymentSource.key]. */
    val chosen: StateFlow<Map<String, String>> = state.asStateFlow()

    fun choose(sourceKey: String, accountId: String) {
        prefs.edit { putString(sourceKey, accountId) }
        state.value += sourceKey to accountId
    }

    /** The owner's name as banks write it; money from this name comes from their own account. */
    fun setOwnName(name: String) {
        val clean = name.trim().replace(Regex("\\s+"), " ")
        prefs.edit { putString(OWN_NAME, clean) }
        state.value += OWN_NAME to clean
    }

    /** True when [person] is the owner, however the name is spaced or capitalised. */
    fun isOwner(person: String?): Boolean {
        val own = state.value[OWN_NAME].orEmpty().lettersOnly()
        return own.isNotEmpty() && own == person.orEmpty().lettersOnly()
    }

    /** Also note who was paid, not only who sent money. */
    val notesPayees: Boolean get() = state.value[NOTE_PAYEES] == YES

    fun setNotesPayees(on: Boolean) {
        val value = if (on) YES else "no"
        prefs.edit { putString(NOTE_PAYEES, value) }
        state.value += NOTE_PAYEES to value
    }

    private fun String.lettersOnly() = lowercase().filter { it.isLetter() }

    fun accountFor(source: PaymentSource, accounts: List<AccountEntity>): AccountEntity? =
        accountFor(source, accounts, state.value[source.key])

    companion object {
        const val FILE_NAME = "capture_settings"

        /** Key of the owner's name in [chosen]. It stays on this phone. */
        const val OWN_NAME = "own_name"

        /** Key of the account the owner's own transfers come from; unset means the usual one. */
        const val OWN_BANK = "own_bank"

        private const val NOTE_PAYEES = "note_payees"
        private const val YES = "yes"
    }
}

/**
 * The account [source] pays from: the [chosenId], or else the only account whose name fits. Null when
 * the owner has to choose.
 */
fun accountFor(source: PaymentSource, accounts: List<AccountEntity>, chosenId: String?): AccountEntity? {
    accounts.firstOrNull { it.id == chosenId }?.let { return it }
    // "Card ending 4321" of an app is the account with those last digits.
    val digits = LAST_DIGITS.find(source.name)?.value
    if (digits != null) accounts.filter { it.last4 == digits }.singleOrNull()?.let { return it }
    // An account with other digits is another card of the same bank.
    val named = accounts.filter { digits == null || it.last4 == null }
    fun only(name: Regex?) = name?.let { named.filter { account -> it.containsMatchIn(account.name) }.singleOrNull() }
    return only(cardNames(source.name)) ?: only(bankNames(source.name))
}

private val LAST_DIGITS = Regex("""(?<!\d)\d{4}$""")

private val CARD_WORDS = setOf("debit", "credit", "card", "visa", "mastercard", "master", "platinum", "gold", "bank", "the", "connect", "app", "mobile", "malaysia", "singapore", "sg", "my", "pay", "wallet", "ewallet", "samsung", "google", "apple")
private val HONG_LEONG = setOf("hlb", "hong", "leong")

/** The bank words of a card's name: "HLB Debit Card" fits accounts called HLB or Hong Leong. */
private fun cardNames(card: String): Regex? {
    val words = NAME_WORD.findAll(card.lowercase().replace(TOUCH_N_GO, "tng")).map { it.value }.filter { it !in CARD_WORDS }.toMutableSet()
    if (words.any { it in HONG_LEONG }) {
        words -= HONG_LEONG
        words += listOf("hlb", """hong\s*leong""")
    }
    if ("tng" in words) words += TOUCH_N_GO.pattern
    if (words.isEmpty()) return null
    return Regex(words.joinToString("|", START, END), RegexOption.IGNORE_CASE)
}

private val TOUCH_N_GO = Regex("""touch[\s'\u2019]*n[\s'\u2019]*go""")

/** Also words of other scripts, which need no spaces around them. */
private val NAME_WORD = Regex("""[a-z]{2,}|[^\x00-\x7F\s]{2,}""")

/** No \b: on the phone a Chinese character beside a Latin word would be part of it. */
private const val START = "(?<![A-Za-z0-9])("
private const val END = ")(?![A-Za-z0-9])"

/** Banks and wallets that go by two names. The first ones are written as they are, the others as patterns. */
private val BANKS = listOf(
    listOf("tng", "touch n go"),
    listOf("maybank", "malayan banking", "mbb", "mae"),
    listOf("public bank", "pbb", "pbe"),
    listOf("hong leong", "hlb"),
    listOf("ambank", "am bank"),
    listOf("bank islam", "bimb"),
    listOf("bank rakyat", "bkrm"),
    listOf("bank simpanan nasional", "bsn"),
    listOf("alliance bank", "abmb"),
    listOf("standard chartered", "scb", "sc"),
    listOf("united overseas", "uob"),
    listOf("oversea chinese", "ocbc"),
    listOf("american express", "amex"),
    listOf("bank central asia", "bca"),
    listOf("bank negara indonesia", "bni"),
    listOf("bank rakyat indonesia", "bri"),
).map { names -> Regex(names.joinToString("|", START, END) { it.replace(" ", """[\s'\u2019-]*""") }, RegexOption.IGNORE_CASE) }

/** Every name of the bank a card is from; null when it is not one of [BANKS]. */
private fun bankNames(card: String): Regex? = BANKS.firstOrNull { it.containsMatchIn(card) }

/** A payment that was read from a notification or a screenshot. */
data class CapturedPayment(
    /** Made from where it came from, so the same one is never recorded twice. */
    val id: String,
    val kind: PaymentKind,
    val amountSen: Long,
    val person: String?,
    val source: PaymentSource,
    val at: LocalDateTime,
    val entrySource: EntrySource,
    /** What a rule of the owner makes of it; null for the usual way. */
    val outcome: RuleOutcome? = null,
    /** Of [amountSen]; null for the account's own. */
    val currency: String? = null,
)

sealed interface RecordResult {
    /** @property maybeTwice a similar entry was already there, so the owner should look before confirming. */
    data class Added(val entryId: String, val maybeTwice: Boolean) : RecordResult

    /** The ledger has this payment already, as [entryId]. */
    data class AlreadyThere(val entryId: String) : RecordResult

    /** The owner has to choose an account for this source first. */
    data object NoAccount : RecordResult
}

/** Turns payments that were read by the app into entries waiting for confirmation. */
class PaymentRecorder(
    private val database: MoneyDatabase,
    private val transactions: TransactionRepository,
    val accounts: CaptureAccounts,
    /** Main currency for one of the other, times 1,000,000; null without a rate yet. */
    private val rate: () -> Long? = { null },
) {
    /**
     * @param taken entries that already stand for another payment, so two equal payments minutes apart are
     *   not taken for one.
     * @param heardElsewhere entries made from a notification of another app, which may tell of the same payment.
     */
    suspend fun record(payment: CapturedPayment, taken: Set<String> = emptySet(), heardElsewhere: Set<String> = emptySet()): RecordResult = database.withTransaction {
        // Money the owner sent from their bank is no income, it only changes place.
        val own = payment.outcome == null && payment.kind == PaymentKind.RECEIVED && accounts.isOwner(payment.person)
        recordAs(if (own) payment.copy(kind = PaymentKind.RELOAD) else payment, taken, heardElsewhere)
    }

    /** The account the owner's own money comes from: the chosen one, or else the usual one. */
    suspend fun ownBank(walletId: String): String? {
        val chosen = accounts.chosen.value[CaptureAccounts.OWN_BANK]
        return database.accountDao().observeActive().first().firstOrNull { it.id == chosen && it.id != walletId && it.currency == Currencies.home }?.id
            ?: transactions.usualSourceOf(walletId)
    }

    private suspend fun recordAs(payment: CapturedPayment, taken: Set<String>, heardElsewhere: Set<String>): RecordResult = database.withTransaction {
        val active = database.accountDao().observeActive().first()
        val outcome = payment.outcome
        fun chosen(id: String?) = active.firstOrNull { it.id == id }
        // The side of a transfer that it arrives in; for all else the account that paid or received. When a rule names
        // one that is archived, the payment waits: another account would be wrong.
        val account = (if (outcome?.result == RuleResult.TRANSFER) chosen(outcome.toAccountId) else if (outcome?.accountId != null) chosen(outcome.accountId) else accounts.accountFor(payment.source, active))
            ?: return@withTransaction RecordResult.NoAccount
        if (transactions.byId(payment.id) != null) return@withTransaction RecordResult.AlreadyThere(payment.id)

        // Entries hold the amount in the currency of the account it leaves.
        val payer = if (outcome?.result == RuleResult.TRANSFER) chosen(outcome.accountId) ?: return@withTransaction RecordResult.NoAccount else account
        val currency = payment.currency ?: payer.currency
        val rateNow = rate()
        val involved = setOf(currency, payer.currency, account.currency)
        // Nothing is known about what others are worth.
        if (involved.any { it !in Currencies }) return@withTransaction RecordResult.NoAccount
        val needsRate = Currencies.travel in involved
        // It waits for the first download of a rate, like one without an account.
        if (needsRate && rateNow == null) return@withTransaction RecordResult.NoAccount
        val moved = if (currency == payer.currency) payment.amountSen else convertMoney(payment.amountSen, currency, payer.currency, requireNotNull(rateNow)).coerceAtLeast(1)

        val dao = database.transactionDao()
        dao.idOfCapture(payment.id)?.let { return@withTransaction RecordResult.AlreadyThere(it) }
        val similar = dao.withAmount(
            account.id, moved, payment.at.minusMinutes(SIMILAR_MINUTES), payment.at.plusMinutes(SIMILAR_MINUTES),
        ).filter { it.movesLike(payment.kind, account.id) }
        similar.filter { it.id !in taken && it.isSamePayment(payment, heardElsewhere) }
            .minByOrNull { it.minutesFrom(payment.at) }
            ?.let {
                if (payment.entrySource == EntrySource.SCREENSHOT) dao.setCapture(it.id, payment.id)
                return@withTransaction RecordResult.AlreadyThere(it.id)
            }

        val type = payment.kind.type
        // A reload comes from the account that usually fills this one; without a usual one, nothing is guessed.
        val from = if (payment.kind == PaymentKind.RELOAD) {
            (if (outcome?.result == RuleResult.TRANSFER) chosen(outcome.accountId)?.id else ownBank(account.id)) ?: return@withTransaction RecordResult.NoAccount
        } else {
            null
        }
        val note = paymentNote(payment.kind, payment.person, accounts.notesPayees)?.take(ENTRY_NOTE_MAX)
        val category = if (payment.kind == PaymentKind.RELOAD) {
            null
        } else {
            // The same person or shop goes where the owner put them last time.
            note?.let { dao.categoryOfNote(type, it) }
                ?: if (payment.kind == PaymentKind.PAID) guessCategory(transactions.habits(type, payment.at), payment.at, account.id) else null
        }
        val wanted = outcome?.categoryId?.takeIf { usableCategory(it, type) }
        transactions.addPending(
            id = payment.id,
            draft = EntryDraft(
                type = type,
                amountSen = payment.amountSen,
                categoryId = wanted ?: category ?: if (type == TransactionType.INCOME) "income.other" else "expense.other",
                accountId = from ?: account.id,
                toAccountId = account.id.takeIf { from != null },
                occurredAt = payment.at,
                note = note,
                currency = currency,
                rateMicros = rateNow,
            ),
            source = payment.entrySource,
        )
        RecordResult.Added(payment.id, maybeTwice = similar.isNotEmpty())
    }

    /** A rule can outlive its category, or have one of the other kind. */
    private suspend fun usableCategory(id: String, type: TransactionType): Boolean {
        val kind = if (type == TransactionType.INCOME) CategoryKind.INCOME else CategoryKind.EXPENSE
        val all = database.categoryDao().observeByKind(kind).first()
        val category = all.firstOrNull { it.id == id } ?: return false
        return type != TransactionType.TRANSFER && (category.parentId == null || all.any { it.id == category.parentId })
    }

    /** Entered by another way at nearly the same time: a notification and a screenshot, or typed by hand. */
    private fun TransactionEntity.isSamePayment(payment: CapturedPayment, heardElsewhere: Set<String>): Boolean {
        // Another screenshot showed this one already, and every payment has its own.
        if (payment.entrySource == EntrySource.SCREENSHOT && captureId != null) return false
        val minutes = when (source) {
            // The bank and the wallet both tell of it.
            payment.entrySource if id in heardElsewhere -> SAME_CAPTURE_MINUTES
            // Not one of this app's own notifications, or it would be taken: the entry came with a backup of the
            // app this one replaces, which heard the same notification.
            payment.entrySource -> if (source == EntrySource.NOTIFICATION) 0L else return false
            EntrySource.NOTIFICATION, EntrySource.SCREENSHOT -> SAME_CAPTURE_MINUTES
            // Only a notification is sure to arrive at the moment of paying.
            EntrySource.MANUAL, EntrySource.RECEIPT, EntrySource.VOICE -> if (payment.entrySource == EntrySource.NOTIFICATION) SAME_MANUAL_MINUTES else return false
            else -> return false
        }
        return minutesFrom(payment.at) <= minutes
    }

    private fun TransactionEntity.minutesFrom(at: LocalDateTime) = Duration.between(occurredAt, at).abs().toMinutes()

    private fun TransactionEntity.movesLike(kind: PaymentKind, account: String): Boolean = when (type) {
        TransactionType.EXPENSE, TransactionType.LEND, TransactionType.REPAY -> !kind.isIncoming
        TransactionType.INCOME, TransactionType.COLLECT, TransactionType.BORROW -> kind.isIncoming
        TransactionType.TRANSFER -> (toAccountId == account) == kind.isIncoming
        TransactionType.ADJUST_UP, TransactionType.ADJUST_DOWN, TransactionType.WRITE_OFF -> false
    }

    private companion object {
        /** An entry typed by hand is rarely timed to the minute. */
        const val SIMILAR_MINUTES = 180L
        const val SAME_CAPTURE_MINUTES = 3L
        const val SAME_MANUAL_MINUTES = 10L
    }
}
