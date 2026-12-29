package com.itskxi.money.ui.add

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.itskxi.money.MoneyApplication
import com.itskxi.money.data.AccountRepository
import com.itskxi.money.data.CategoryRepository
import com.itskxi.money.data.FxRates
import com.itskxi.money.data.TransactionRepository
import com.itskxi.money.data.ai.AiReader
import com.itskxi.money.data.ai.AiResult
import com.itskxi.money.data.capture.EvidenceEntity
import com.itskxi.money.data.capture.EvidenceStore
import com.itskxi.money.data.db.CategoryEntity
import com.itskxi.money.domain.AccountShape
import com.itskxi.money.domain.AiEntry
import com.itskxi.money.domain.AiInput
import com.itskxi.money.domain.AmountKeypad
import com.itskxi.money.domain.CategoryKind
import com.itskxi.money.domain.Currencies
import com.itskxi.money.domain.ENTRY_NOTE_MAX
import com.itskxi.money.domain.EntryDraft
import com.itskxi.money.domain.EntryProblem
import com.itskxi.money.domain.EntrySource
import com.itskxi.money.domain.PastEntry
import com.itskxi.money.domain.TransactionType
import com.itskxi.money.domain.TransferShortcut
import com.itskxi.money.domain.convertMoney
import com.itskxi.money.domain.foreignCurrencies
import com.itskxi.money.domain.guessAccount
import com.itskxi.money.domain.isTimePrinted
import com.itskxi.money.domain.problems
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Clock
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import java.util.UUID

/** A category on the grid; top-level ones carry their sub-categories. */
data class CategoryOption(
    val id: String,
    val name: String,
    /** Key into ui.icons.MoneyIcons (MoneyIcons.byKey). */
    val iconKey: String,
    val children: List<CategoryOption> = emptyList(),
)

/** An account the owner can pick. */
data class AccountOption(
    val id: String,
    val name: String,
    val currency: String = Currencies.home,
    /** App-private photo of its card; null for the plain one. */
    val coverImagePath: String? = null,
    val shape: AccountShape = AccountShape.CARD,
)

/** An amount worked out with the exchange rate, e.g. about RM 38.51 for S$ 12.00. */
data class ConvertedAmountUi(val sen: Long, val currency: String)

/** A one-tap transfer chip, e.g. "Savings to E-wallet RM 50.00". */
data class TransferShortcutUi(
    val fromAccountId: String,
    val fromName: String,
    val toAccountId: String,
    val toName: String,
    val amountSen: Long,
    /** Currency of the From account, which [amountSen] is in. */
    val currency: String = Currencies.home,
)

/** Everything the add sheet shows. */
data class AddEntryUiState(
    /** True until categories and accounts have loaded. */
    val loading: Boolean = true,
    /** True when editing an existing entry (title and Save message differ). */
    val isEdit: Boolean = false,
    /** EXPENSE, INCOME or TRANSFER (the three tabs). */
    val type: TransactionType = TransactionType.EXPENSE,
    /** Keypad text, e.g. "1250+300"; show it with AmountKeypad.display when [showSum]. */
    val keypadText: String = "",
    /** What the keypad text comes to, in the minor unit of [currency]; 0 when nothing is typed. Show with formatMoney. */
    val amountSen: Long = 0,
    /** True when the keypad text is something to work out, so show it under the total. */
    val showSum: Boolean = false,
    /** Top-level categories for the current tab (empty for Transfer), in grid order. */
    val categories: List<CategoryOption> = emptyList(),
    /** Highlighted top-level category; its children are the sub-category chips. */
    val selectedTopCategoryId: String? = null,
    /** Category that will be saved: the selected sub-category, or the top-level one. */
    val selectedCategoryId: String? = null,
    /** Active accounts, in the Accounts page order. Empty means the owner must add one first. */
    val accounts: List<AccountOption> = emptyList(),
    /** Paying or receiving account; the "From" account for transfers. */
    val accountId: String? = null,
    /** "To" account; transfers only. */
    val toAccountId: String? = null,
    val feeSen: Long = 0,
    val occurredAt: LocalDateTime = LocalDateTime.MIN,
    /** The date of [occurredAt] could not be read from a receipt, so ask for it instead of showing it. */
    val dateMissing: Boolean = false,
    /** The same for its time. */
    val timeMissing: Boolean = false,
    val note: String = "",
    /** Frequent transfer routes for the Transfer tab chips. */
    val transferShortcuts: List<TransferShortcutUi> = emptyList(),
    /** Currency being typed; the button beside the amount switches between the main one and [foreign]. */
    val currency: String = Currencies.home,
    /** The other one: that for trips, or the one the edited entry was made in. */
    val foreign: String = Currencies.travel,
    /** [amountSen] in the other currency; null unless [foreign] is involved and a rate is known. */
    val converted: ConvertedAmountUi? = null,
    /** True when [foreign] is involved: show the rate, or a request for one when it is null. */
    val usesRate: Boolean = false,
    /** Main currency for one of [foreign], times 1,000,000 (show with rateText): the owner's own for this entry, or the latest. */
    val rateMicros: Long? = null,
    /** The day of the downloaded rate; null when the owner typed this rate. */
    val rateDate: LocalDate? = null,
    /** Currency of the paying account, which the transfer fee is in. */
    val accountCurrency: String = Currencies.home,
    /** Receipts and voice can be read, because there is a key. */
    val aiReady: Boolean = false,
    /** What the AI is reading now, or null. */
    val aiReading: AiInput? = null,
    /** What still blocks saving; empty when Save can be pressed. */
    val problems: Set<EntryProblem> = emptySet(),
) {
    val canSave: Boolean get() = !loading && problems.isEmpty()
}

/** One-off results for the screen. */
sealed interface AddEntryEvent {
    /** The entry was stored; close the sheet. */
    data class Saved(val wasEdit: Boolean) : AddEntryEvent

    /** What was read fills the form, because it cannot be stored before the owner sets the exchange rate. */
    data object Filled : AddEntryEvent

    /** What was read waits in the ledger to be confirmed, so close the sheet. */
    data class AddedToConfirm(val count: Int, val heard: String? = null) : AddEntryEvent

    /** Not saved: a split bill has to stay spending in ringgit. */
    data object StaysSplit : AddEntryEvent

    /** The photo could not be opened. */
    data object PhotoUnreadable : AddEntryEvent

    /** Nothing came of reading [input]; the form is as it was. */
    data class NotRead(val input: AiInput, val why: AiResult) : AddEntryEvent
}

/** A receipt photo ready to send, and the words the phone itself read from it. */
class ReceiptShot(val bytes: ByteArray, val printed: List<String>)

/** The parts of the form the owner edits. */
private data class Form(
    val editingId: String? = null,
    val type: TransactionType = TransactionType.EXPENSE,
    val keypadText: String = "",
    val categoryId: String? = null,
    val accountId: String? = null,
    val toAccountId: String? = null,
    val feeSen: Long = 0,
    val occurredAt: LocalDateTime = LocalDateTime.MIN,
    val dateMissing: Boolean = false,
    val timeMissing: Boolean = false,
    val note: String = "",
    val shortcuts: List<TransferShortcut> = emptyList(),
    /** Earlier entries, to suggest the account from. */
    val habits: Map<TransactionType, List<PastEntry>> = emptyMap(),
    /** The owner picked the account (or is editing), so choosing a category leaves it alone. */
    val accountChosen: Boolean = false,
    val started: Boolean = false,
    val currency: String = Currencies.home,
    /** The other currency; [ownRate] is for one of it. */
    val foreign: String = Currencies.travel,
    /** The owner pressed the currency button (or is editing), so choosing an account leaves it alone. */
    val currencyChosen: Boolean = false,
    /** Rate typed by the owner, or the one the edited entry was made with. */
    val ownRate: Long? = null,
    /** How a new entry came to be. */
    val source: EntrySource = EntrySource.MANUAL,
    /** Accounts and category of the edited entry; they are offered although they were archived since. */
    val keptAccounts: Set<String> = emptySet(),
    val keptCategory: String? = null,
)

/**
 * State and actions behind the add sheet (docs/DESIGN.md section 6). One instance lives as long
 * as the activity; call [start] each time the sheet opens so it begins from a clean form.
 */
class AddEntryViewModel(
    private val transactions: TransactionRepository,
    private val accounts: AccountRepository,
    categories: CategoryRepository,
    private val fxRates: FxRates,
    private val clock: Clock,
    /** Null where receipts and voice are not offered. */
    private val ai: AiReader? = null,
    /** Keeps the photo or recording until the entry is confirmed. */
    private val evidence: EvidenceStore? = null,
) : ViewModel() {

    private val form = MutableStateFlow(Form())
    private val eventChannel = Channel<AddEntryEvent>(Channel.BUFFERED)

    /** Results of [save], each delivered once. */
    val events: Flow<AddEntryEvent> = eventChannel.receiveAsFlow()

    private val aiReading = MutableStateFlow<AiInput?>(null)
    private var aiJob: Job? = null

    private val formState: Flow<AddEntryUiState> = combine(
        form,
        categories.observe(CategoryKind.EXPENSE, includeArchived = true),
        categories.observe(CategoryKind.INCOME, includeArchived = true),
        accounts.observeAll(),
        fxRates.state,
    ) { f, expense, income, allAccounts, fx ->
        val accountList = allAccounts.filter { !it.archived || it.id in f.keptAccounts }
        val tree = when (f.type) {
            TransactionType.EXPENSE -> categoryTree(expense.offered(f.keptCategory))
            TransactionType.INCOME -> categoryTree(income.offered(f.keptCategory))
            else -> emptyList()
        }
        val names = accountList.associate { it.id to it.name }
        val currencies = accountList.associate { it.id to it.currency }
        val accountCurrency = currencies[f.accountId] ?: Currencies.home
        val draft = f.toDraft(fx.rateMicros, accountCurrency, currencies[f.toAccountId])
        val involved = draft.foreignCurrencies(accountCurrency, currencies[f.toAccountId])
        val usesRate = involved.isNotEmpty()
        // Another account can bring in another currency than the entry was made in.
        val foreign = involved.singleOrNull() ?: f.foreign
        AddEntryUiState(
            loading = !f.started,
            isEdit = f.editingId != null,
            type = f.type,
            keypadText = f.keypadText,
            amountSen = draft.amountSen,
            showSum = AmountKeypad.hasSum(f.keypadText),
            categories = tree,
            selectedTopCategoryId = f.categoryId?.let { id -> topOf(id, tree) },
            selectedCategoryId = f.categoryId,
            accounts = accountList.map { AccountOption(it.id, it.name, it.currency, it.coverImagePath, it.shape) },
            accountId = f.accountId,
            toAccountId = f.toAccountId,
            feeSen = f.feeSen,
            occurredAt = f.occurredAt,
            dateMissing = f.dateMissing,
            timeMissing = f.timeMissing,
            note = f.note,
            transferShortcuts = f.shortcuts.mapNotNull { s ->
                val from = names[s.fromAccountId] ?: return@mapNotNull null
                val to = names[s.toAccountId] ?: return@mapNotNull null
                TransferShortcutUi(s.fromAccountId, from, s.toAccountId, to, s.amountSen, currencies[s.fromAccountId] ?: Currencies.home)
            },
            currency = f.currency,
            foreign = foreign,
            converted = draft.rateMicros?.takeIf { usesRate && draft.amountSen > 0 }?.let { rate ->
                val other = if (f.currency == Currencies.home) foreign else Currencies.home
                ConvertedAmountUi(convertMoney(draft.amountSen, f.currency, other, rate), other)
            },
            usesRate = usesRate,
            rateMicros = draft.rateMicros,
            rateDate = fx.rateDate.takeIf { f.ownRate == null || foreign != f.foreign },
            accountCurrency = accountCurrency,
            problems = draft.problems() + if (usesRate && draft.rateMicros == null) setOf(EntryProblem.RateMissing) else emptySet(),
        ).let { if (f.dateMissing || f.timeMissing) it.copy(problems = it.problems + EntryProblem.WhenMissing) else it }
    }

    val state: StateFlow<AddEntryUiState> = combine(formState, aiReading, ai?.isReady ?: flowOf(false)) { state, reading, ready ->
        state.copy(aiReady = ready, aiReading = reading)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AddEntryUiState())

    private var session: Int? = null

    /** From pressing Save until the sheet opens again, so a second press does not add the entry twice. */
    private var saving = false

    /** Counts the openings, so what was read for one form never changes the next. */
    private var opened = 0

    /**
     * [start]s once per opening of the sheet, so coming back to it (after the app lock or a rotation)
     * keeps what was typed.
     */
    fun open(
        session: Int,
        entryId: String?,
        type: TransactionType = TransactionType.EXPENSE,
        accountId: String? = null,
        toAccountId: String? = null,
    ) {
        if (this.session == session) return
        this.session = session
        start(entryId, type, accountId, toAccountId)
    }

    /**
     * Opens the sheet with a clean form.
     *
     * @param entryId entry to edit, or null for a new one dated now, in the account usually used at this time
     *   or else the last used one.
     * @param type kind of a new entry.
     * @param fromId account of a new entry, instead of the usual one.
     * @param toId "To" account of a new transfer.
     */
    fun start(
        entryId: String? = null,
        type: TransactionType = TransactionType.EXPENSE,
        fromId: String? = null,
        toId: String? = null,
    ) {
        stopReading()
        saving = false
        opened += 1
        // What the last sheet did not hear any more must not close this one.
        while (eventChannel.tryReceive().isSuccess) Unit
        form.value = Form()
        viewModelScope.launch {
            val shortcuts = transactions.frequentTransfers()
            val now = LocalDateTime.now(clock).truncatedTo(ChronoUnit.MINUTES)
            val habits = listOf(TransactionType.EXPENSE, TransactionType.INCOME).associateWith { transactions.habits(it, now) }
            val existing = entryId?.let { transactions.byId(it) }
            val proof = entryId?.let { evidence?.of(it) }
            form.value = if (existing != null) {
                Form(
                    editingId = existing.id,
                    type = existing.type,
                    keypadText = AmountKeypad.fromSen(existing.originalAmountMinor ?: existing.amountSen),
                    currency = existing.originalCurrency ?: currencyOf(existing.accountId),
                    foreign = listOf(existing.originalCurrency, currencyOf(existing.accountId), existing.toAccountId?.let { currencyOf(it) })
                        .firstOrNull { it != null && it != Currencies.home } ?: Currencies.travel,
                    currencyChosen = true,
                    ownRate = existing.fxRateMicros,
                    categoryId = existing.categoryId,
                    accountId = existing.accountId,
                    toAccountId = existing.toAccountId,
                    feeSen = existing.feeSen,
                    occurredAt = existing.occurredAt,
                    dateMissing = proof?.dateMissing == true,
                    timeMissing = proof?.timeMissing == true,
                    note = existing.note.orEmpty(),
                    shortcuts = shortcuts,
                    habits = habits,
                    accountChosen = true,
                    started = true,
                    keptAccounts = setOfNotNull(existing.accountId, existing.toAccountId),
                    keptCategory = existing.categoryId,
                )
            } else {
                val active = accounts.observeActive().first().map { it.id }
                val account = fromId?.takeIf { it in active } ?: guessAccount(habits[type].orEmpty(), now)?.takeIf { it in active } ?: defaultAccount(type)
                Form(
                    type = type,
                    toAccountId = if (type == TransactionType.TRANSFER) toId?.takeIf { it in active } ?: active.firstOrNull { it != account } else null,
                    accountId = account,
                    accountChosen = fromId != null && account == fromId,
                    currency = if (fxRates.state.value.travelMode) Currencies.travel else currencyOf(account),
                    occurredAt = now,
                    shortcuts = shortcuts,
                    habits = habits,
                    started = true,
                )
            }
        }
    }

    /** Switches the Expense / Income / Transfer tab. The amount, account, time and note stay. */
    fun selectType(type: TransactionType) {
        val current = form.value
        if (current.type == type) return
        val active = state.value.accounts.map { it.id }
        form.update {
            it.copy(
                type = type,
                categoryId = null,
                toAccountId = if (type == TransactionType.TRANSFER) {
                    it.toAccountId ?: active.firstOrNull { id -> id != it.accountId }
                } else {
                    it.toAccountId
                },
            )
        }
    }

    /** One keypad key: '0'..'9' or one of the keys of [AmountKeypad]. */
    fun pressKey(key: Char) = form.update { it.copy(keypadText = AmountKeypad.press(it.keypadText, key)) }

    /**
     * Tapping a top-level tile selects it; tapping a sub-category chip selects that; tapping the
     * selected chip again goes back to its top-level category.
     */
    fun selectCategory(categoryId: String) = form.update { f ->
        val tree = state.value.categories
        val isSelectedChild = f.categoryId == categoryId && tree.none { it.id == categoryId }
        f.copy(categoryId = if (isSelectedChild) topOf(categoryId, tree) else categoryId).withUsualAccount()
    }

    /** The account this category is nearly always paid from, unless the owner picked one. */
    private fun Form.withUsualAccount(): Form {
        if (accountChosen) return this
        val top = state.value.categories.firstOrNull { it.id == categoryId }
        val ids = (listOfNotNull(categoryId) + top?.children.orEmpty().map { it.id }).toSet()
        val usual = guessAccount(habits[type].orEmpty(), occurredAt, ids) ?: return this
        if (state.value.accounts.none { it.id == usual }) return this
        return copy(accountId = usual).withAccountCurrency()
    }

    /** The amount follows the account's currency, unless the owner chose one or uses the one for trips. */
    fun selectAccount(accountId: String) = form.update { it.copy(accountId = accountId, accountChosen = true).withAccountCurrency() }

    /** Switches between typing the main currency and the other one; the digits stay. */
    fun toggleCurrency() {
        val foreign = state.value.foreign
        form.update { it.copy(currency = if (it.currency == Currencies.home) foreign else Currencies.home, currencyChosen = true).withForeign(foreign) }
    }

    /** The rate the owner typed was for the currency before. */
    private fun Form.withForeign(foreign: String) = if (foreign == this.foreign) this else copy(foreign = foreign, ownRate = null)

    /** Uses the bank's own rate for this entry (see parseRateMicros); null goes back to the latest one. */
    fun setRate(rateMicros: Long?) {
        val foreign = state.value.foreign
        form.update { it.copy(foreign = foreign, ownRate = rateMicros) }
    }

    private fun Form.withAccountCurrency(): Form {
        if (currencyChosen || fxRates.state.value.travelMode) return this
        return copy(currency = state.value.accounts.firstOrNull { it.id == accountId }?.currency ?: currency)
    }

    private suspend fun currencyOf(accountId: String?): String = accountId?.let { accounts.byId(it)?.currency } ?: Currencies.home

    fun selectToAccount(accountId: String) = form.update { it.copy(toAccountId = accountId) }

    /** Swaps the From and To accounts of a transfer. */
    fun swapAccounts() = form.update { it.copy(accountId = it.toAccountId, toAccountId = it.accountId).withAccountCurrency() }

    /** Fills a transfer from a chip: both accounts and the amount. */
    fun applyShortcut(shortcut: TransferShortcutUi) = form.update {
        it.copy(
            accountId = shortcut.fromAccountId,
            toAccountId = shortcut.toAccountId,
            keypadText = AmountKeypad.fromSen(shortcut.amountSen),
            currency = shortcut.currency,
        )
    }

    /** Transfer fee in sen (0 for none). Negative values are ignored. */
    fun setFee(feeSen: Long) {
        if (feeSen >= 0) form.update { it.copy(feeSen = feeSen) }
    }

    fun setOccurredAt(occurredAt: LocalDateTime) =
        form.update { it.copy(occurredAt = occurredAt.truncatedTo(ChronoUnit.MINUTES), dateMissing = false, timeMissing = false) }

    /** Note text; anything past [ENTRY_NOTE_MAX] characters is cut off. */
    fun setNote(note: String) = form.update { it.copy(note = note.take(ENTRY_NOTE_MAX)) }

    /** Stores the entry when nothing blocks it; the screen closes on [AddEntryEvent.Saved]. */
    fun save() {
        val f = form.value
        val currencies = state.value.accounts.associate { it.id to it.currency }
        val accountCurrency = currencies[f.accountId] ?: Currencies.home
        val draft = f.toDraft(fxRates.state.value.rateMicros, accountCurrency, currencies[f.toAccountId])
        val needsRate = draft.foreignCurrencies(accountCurrency, currencies[f.toAccountId]).isNotEmpty()
        if (saving || f.dateMissing || f.timeMissing) return
        if (!f.started || draft.problems().isNotEmpty() || (needsRate && draft.rateMicros == null)) return
        saving = true
        viewModelScope.launch {
            if (f.editingId != null) {
                if (!transactions.update(f.editingId, draft) && transactions.isSplit(f.editingId)) {
                    saving = false
                    eventChannel.send(AddEntryEvent.StaysSplit)
                    return@launch
                }
                evidence?.timeIsSet(f.editingId)
            } else {
                transactions.add(draft, f.source)
            }
            eventChannel.send(AddEntryEvent.Saved(wasEdit = f.editingId != null))
        }
    }

    /**
     * Reads a receipt photo or a recording. The entries go to the ledger, where the owner looks at them beside the
     * photo or recording and confirms them.
     *
     * @param printed what the phone itself read from the photo, to check the time against.
     */
    fun read(input: AiInput, mimeType: String, bytes: ByteArray, printed: List<String> = emptyList()) =
        whileReading(input) { ask(it, input, mimeType, bytes, printed) }

    /**
     * Like [read], for a photo that still has to be opened. The buttons are off from the start, so a second photo
     * cannot take the place of the first.
     *
     * @param open gives null when the photo cannot be opened.
     */
    fun readReceipt(mimeType: String, open: suspend () -> ReceiptShot?) = whileReading(AiInput.Receipt) { reader ->
        val shot = open()
        if (shot == null) eventChannel.send(AddEntryEvent.PhotoUnreadable) else ask(reader, AiInput.Receipt, mimeType, shot.bytes, shot.printed)
    }

    private fun whileReading(input: AiInput, action: suspend (AiReader) -> Unit) {
        val reader = ai ?: return
        if (aiReading.value != null) return
        aiReading.value = input
        aiJob = viewModelScope.launch {
            try {
                action(reader)
            } finally {
                aiReading.value = null
            }
        }
    }

    private suspend fun ask(reader: AiReader, input: AiInput, mimeType: String, bytes: ByteArray, printed: List<String>) {
        when (val result = reader.read(input, mimeType, bytes)) {
            is AiResult.Entries -> {
                // A receipt does not say which of the owner's accounts paid, whatever the AI makes of it.
                val entries = if (input == AiInput.Voice) result.entries else result.entries.map { it.withPrintedTime(printed).copy(accountId = null) }
                if (fxRates.state.value.rateMicros == null && entries.any { it.needsRate() }) {
                    fxRates.refresh()
                    // The form can ask for the rate of one entry. Of several, none is kept rather than only some.
                    if (fxRates.state.value.rateMicros == null && entries.size > 1) {
                        eventChannel.send(AddEntryEvent.NotRead(input, AiResult.NoRate))
                        return
                    }
                }
                // Closing the sheet from here on must not leave entries without their photo or recording.
                withContext(NonCancellable) { use(input, entries, result.heard, bytes) }
            }
            else -> eventChannel.send(AddEntryEvent.NotRead(input, result))
        }
    }

    /** Gives up on what is being read, e.g. because the sheet was closed. */
    fun stopReading() {
        aiJob?.cancel()
    }

    private fun AiEntry.withPrintedTime(printed: List<String>) = if (time != null && isTimePrinted(time, printed)) this else copy(time = null)

    /** When it happened, with the present for what is not known. Saying nothing about when means now. */
    private fun AiEntry.at(): LocalDateTime {
        val now = LocalDateTime.now(clock).truncatedTo(ChronoUnit.MINUTES)
        return minOf(LocalDateTime.of(date ?: now.toLocalDate(), time ?: now.toLocalTime()), now)
    }

    private suspend fun use(input: AiInput, entries: List<AiEntry>, heard: String?, bytes: ByteArray) {
        val source = if (input == AiInput.Receipt) EntrySource.RECEIPT else EntrySource.VOICE
        val sheet = opened
        val proofs = entries.mapNotNull { entry -> store(entry, source)?.copy(heard = heard, why = entry.why) }
        if (proofs.isNotEmpty()) {
            evidence?.keep(bytes, if (input == AiInput.Receipt) "jpg" else "aac", proofs)
            if (sheet == opened) eventChannel.send(AddEntryEvent.AddedToConfirm(proofs.size, heard))
            return
        }
        // Only a missing exchange rate stops an entry; the form asks for that.
        if (sheet != opened) return
        fill(entries.first(), source)
        eventChannel.send(AddEntryEvent.Filled)
    }

    private suspend fun AiEntry.needsRate(): Boolean = currency != Currencies.home || currencyOf(accountFor(this)) != Currencies.home

    /** Puts [entry] into the ledger to be confirmed. @return what is still open about it, or null when it needs a rate first. */
    private suspend fun store(entry: AiEntry, source: EntrySource): EvidenceEntity? {
        // Paying already made an entry from the notification; the receipt completes that one.
        val captured = if (source == EntrySource.RECEIPT && entry.type == TransactionType.EXPENSE && entry.currency == Currencies.home) {
            val chosen = form.value.accountId.takeIf { form.value.accountChosen }
            transactions.capturedLike(entry.amountSen, entry.at(), timeKnown = entry.date != null && entry.time != null, chosen)
        } else {
            null
        }
        val account = captured?.accountId ?: accountFor(entry) ?: return null
        val rate = fxRates.state.value.rateMicros
        val draft = EntryDraft(
            type = entry.type,
            amountSen = entry.amountSen,
            categoryId = entry.categoryId ?: transactions.categoryOfNote(entry.type, entry.note) ?: captured?.categoryId
                ?: if (entry.type == TransactionType.INCOME) "income.other" else "expense.other",
            accountId = account,
            occurredAt = captured?.occurredAt ?: entry.at(),
            note = entry.note ?: captured?.note,
            currency = entry.currency,
            rateMicros = rate,
        )
        if (rate == null && draft.foreignCurrencies(currencyOf(account), null).isNotEmpty()) return null
        val id = captured?.id ?: "ai-${UUID.randomUUID()}"
        if (captured != null) transactions.update(id, draft) else transactions.addPending(id, draft, source)
        // Someone talking means now unless they say otherwise; a receipt has its own time, so ask for it.
        val asks = source == EntrySource.RECEIPT && captured == null
        return EvidenceEntity(id, fileName = null, heard = null, why = null, dateMissing = asks && entry.date == null, timeMissing = asks && entry.time == null)
    }

    private suspend fun accountFor(entry: AiEntry): String? =
        entry.accountId ?: form.value.accountId.takeIf { form.value.accountChosen } ?: usualAccount(entry)

    private suspend fun usualAccount(entry: AiEntry): String? {
        val active = accounts.observeActive().first().map { it.id }
        return guessAccount(form.value.habits[entry.type].orEmpty(), entry.at(), entry.categoryId?.let(::setOf))
            ?.takeIf { it in active } ?: defaultAccount(entry.type)
    }

    private suspend fun fill(entry: AiEntry, source: EntrySource) {
        val account = accountFor(entry)
        form.update {
            it.copy(
                type = entry.type,
                keypadText = AmountKeypad.fromSen(entry.amountSen),
                currency = entry.currency,
                foreign = Currencies.travel,
                currencyChosen = true,
                categoryId = entry.categoryId,
                accountId = account,
                accountChosen = true,
                occurredAt = entry.at(),
                dateMissing = source == EntrySource.RECEIPT && entry.date == null,
                timeMissing = source == EntrySource.RECEIPT && entry.time == null,
                note = entry.note ?: it.note,
                source = source,
            )
        }
    }

    private suspend fun defaultAccount(type: TransactionType): String? {
        val active = accounts.observeActive().first()
        val last = transactions.lastAccountId(type)
        return last?.takeIf { id -> active.any { it.id == id } } ?: active.firstOrNull()?.id
    }

    /** The rate for what is involved: the owner's own for [Form.foreign], or [latestRate] for the currency for trips. */
    private fun Form.toDraft(latestRate: Long?, accountCurrency: String, toCurrency: String?): EntryDraft {
        val draft = toDraft()
        val involved = draft.foreignCurrencies(accountCurrency, toCurrency)
        val rate = when {
            // Two would need two rates; one of them has to go.
            involved.size > 1 -> null
            ownRate != null && (involved.isEmpty() || foreign in involved) -> ownRate
            involved.isEmpty() || Currencies.travel in involved -> latestRate
            else -> null
        }
        return draft.copy(rateMicros = rate)
    }

    private fun Form.toDraft() = EntryDraft(
        type = type,
        amountSen = AmountKeypad.totalSen(keypadText)?.coerceAtLeast(0) ?: 0L,
        categoryId = categoryId,
        accountId = accountId,
        toAccountId = toAccountId,
        feeSen = feeSen,
        occurredAt = occurredAt,
        note = note,
        currency = currency,
    )

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as MoneyApplication
                with(app.container) {
                    AddEntryViewModel(transactionRepository, accountRepository, categoryRepository, fxRates, clock, aiReader, evidenceStore)
                }
            }
        }
    }
}

/** The active categories, and [keptId] with its group when an entry that has it is edited. */
private fun List<CategoryEntity>.offered(keptId: String?): List<CategoryEntity> {
    val kept = keptId?.let { id -> firstOrNull { it.id == id } }
    return filter { !it.archived || it.id == kept?.id || it.id == kept?.parentId }
}

/** Builds the two-level grid from a flat list (already in sortOrder). */
internal fun categoryTree(flat: List<CategoryEntity>): List<CategoryOption> {
    val children = flat.filter { it.parentId != null }.groupBy { it.parentId }
    return flat.filter { it.parentId == null }.map { top ->
        CategoryOption(
            id = top.id,
            name = top.name,
            iconKey = top.iconKey,
            children = children[top.id].orEmpty().map { CategoryOption(it.id, it.name, it.iconKey) },
        )
    }
}

private fun topOf(categoryId: String, tree: List<CategoryOption>): String? =
    tree.firstOrNull { top -> top.id == categoryId || top.children.any { it.id == categoryId } }?.id
