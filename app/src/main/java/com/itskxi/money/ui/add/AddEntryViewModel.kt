package com.itskxi.money.ui.add

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.itskxi.money.MoneyApplication
import com.itskxi.money.data.AccountRepository
import com.itskxi.money.data.CategoryRepository
import com.itskxi.money.data.TransactionRepository
import com.itskxi.money.data.db.CategoryEntity
import com.itskxi.money.domain.AmountKeypad
import com.itskxi.money.domain.CategoryKind
import com.itskxi.money.domain.ENTRY_NOTE_MAX
import com.itskxi.money.domain.EntryDraft
import com.itskxi.money.domain.EntryProblem
import com.itskxi.money.domain.TransactionType
import com.itskxi.money.domain.TransferShortcut
import com.itskxi.money.domain.problems
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

/** A category on the grid; top-level ones carry their sub-categories. */
data class CategoryOption(
    val id: String,
    val name: String,
    /** Key into ui.icons.MoneyIcons (MoneyIcons.byKey). */
    val iconKey: String,
    val children: List<CategoryOption> = emptyList(),
)

/** An account the owner can pick. */
data class AccountOption(val id: String, val name: String)

/** A one-tap transfer chip, e.g. "Savings to E-wallet RM 50.00". */
data class TransferShortcutUi(
    val fromAccountId: String,
    val fromName: String,
    val toAccountId: String,
    val toName: String,
    val amountSen: Long,
)

/** Everything the add sheet shows. */
data class AddEntryUiState(
    /** True until categories and accounts have loaded. */
    val loading: Boolean = true,
    /** True when editing an existing entry (title and Save message differ). */
    val isEdit: Boolean = false,
    /** EXPENSE, INCOME or TRANSFER (the three tabs). */
    val type: TransactionType = TransactionType.EXPENSE,
    /** Keypad text, e.g. "12.50+3"; show it with AmountKeypad.display when [showSum]. */
    val keypadText: String = "",
    /** Sum of the keypad text in sen; 0 when nothing is typed. Show with formatMoney. */
    val amountSen: Long = 0,
    /** True when the keypad text adds several amounts, so show the expression under the total. */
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
    val note: String = "",
    /** Frequent transfer routes for the Transfer tab chips. */
    val transferShortcuts: List<TransferShortcutUi> = emptyList(),
    /** What still blocks saving; empty when Save can be pressed. */
    val problems: Set<EntryProblem> = emptySet(),
) {
    val canSave: Boolean get() = !loading && problems.isEmpty()
}

/** One-off results for the screen. */
sealed interface AddEntryEvent {
    /** The entry was stored; close the sheet. */
    data class Saved(val wasEdit: Boolean) : AddEntryEvent
}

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
    val note: String = "",
    val shortcuts: List<TransferShortcut> = emptyList(),
    val started: Boolean = false,
)

/**
 * State and actions behind the add sheet (docs/DESIGN.md section 6). One instance lives as long
 * as the activity; call [start] each time the sheet opens so it begins from a clean form.
 */
class AddEntryViewModel(
    private val transactions: TransactionRepository,
    private val accounts: AccountRepository,
    categories: CategoryRepository,
    private val clock: Clock,
) : ViewModel() {

    private val form = MutableStateFlow(Form())
    private val eventChannel = Channel<AddEntryEvent>(Channel.BUFFERED)

    /** Results of [save], each delivered once. */
    val events: Flow<AddEntryEvent> = eventChannel.receiveAsFlow()

    val state: StateFlow<AddEntryUiState> = combine(
        form,
        categories.observe(CategoryKind.EXPENSE),
        categories.observe(CategoryKind.INCOME),
        accounts.observeActive(),
    ) { f, expense, income, accountList ->
        val tree = when (f.type) {
            TransactionType.EXPENSE -> categoryTree(expense)
            TransactionType.INCOME -> categoryTree(income)
            else -> emptyList()
        }
        val names = accountList.associate { it.id to it.name }
        val draft = f.toDraft()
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
            accounts = accountList.map { AccountOption(it.id, it.name) },
            accountId = f.accountId,
            toAccountId = f.toAccountId,
            feeSen = f.feeSen,
            occurredAt = f.occurredAt,
            note = f.note,
            transferShortcuts = f.shortcuts.mapNotNull { s ->
                val from = names[s.fromAccountId] ?: return@mapNotNull null
                val to = names[s.toAccountId] ?: return@mapNotNull null
                TransferShortcutUi(s.fromAccountId, from, s.toAccountId, to, s.amountSen)
            },
            problems = draft.problems(),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AddEntryUiState())

    /**
     * Opens the sheet with a clean form.
     *
     * @param entryId entry to edit, or null for a new expense dated now in the last used account.
     */
    fun start(entryId: String? = null) {
        form.value = Form()
        viewModelScope.launch {
            val shortcuts = transactions.frequentTransfers()
            val existing = entryId?.let { transactions.byId(it) }
            form.value = if (existing != null) {
                Form(
                    editingId = existing.id,
                    type = existing.type,
                    keypadText = AmountKeypad.fromSen(existing.amountSen),
                    categoryId = existing.categoryId,
                    accountId = existing.accountId,
                    toAccountId = existing.toAccountId,
                    feeSen = existing.feeSen,
                    occurredAt = existing.occurredAt,
                    note = existing.note.orEmpty(),
                    shortcuts = shortcuts,
                    started = true,
                )
            } else {
                Form(
                    accountId = defaultAccount(TransactionType.EXPENSE),
                    occurredAt = LocalDateTime.now(clock).truncatedTo(ChronoUnit.MINUTES),
                    shortcuts = shortcuts,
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

    /** One keypad key: '0'..'9', '.', '+', AmountKeypad.BACKSPACE or AmountKeypad.CLEAR. */
    fun pressKey(key: Char) = form.update { it.copy(keypadText = AmountKeypad.press(it.keypadText, key)) }

    /**
     * Tapping a top-level tile selects it; tapping a sub-category chip selects that; tapping the
     * selected chip again goes back to its top-level category.
     */
    fun selectCategory(categoryId: String) = form.update { f ->
        val tree = state.value.categories
        val isSelectedChild = f.categoryId == categoryId && tree.none { it.id == categoryId }
        f.copy(categoryId = if (isSelectedChild) topOf(categoryId, tree) else categoryId)
    }

    fun selectAccount(accountId: String) = form.update { it.copy(accountId = accountId) }

    fun selectToAccount(accountId: String) = form.update { it.copy(toAccountId = accountId) }

    /** Swaps the From and To accounts of a transfer. */
    fun swapAccounts() = form.update { it.copy(accountId = it.toAccountId, toAccountId = it.accountId) }

    /** Fills a transfer from a chip: both accounts and the amount. */
    fun applyShortcut(shortcut: TransferShortcutUi) = form.update {
        it.copy(
            accountId = shortcut.fromAccountId,
            toAccountId = shortcut.toAccountId,
            keypadText = AmountKeypad.fromSen(shortcut.amountSen),
        )
    }

    /** Transfer fee in sen (0 for none). Negative values are ignored. */
    fun setFee(feeSen: Long) {
        if (feeSen >= 0) form.update { it.copy(feeSen = feeSen) }
    }

    fun setOccurredAt(occurredAt: LocalDateTime) =
        form.update { it.copy(occurredAt = occurredAt.truncatedTo(ChronoUnit.MINUTES)) }

    /** Note text; anything past [ENTRY_NOTE_MAX] characters is cut off. */
    fun setNote(note: String) = form.update { it.copy(note = note.take(ENTRY_NOTE_MAX)) }

    /** Stores the entry when nothing blocks it; the screen closes on [AddEntryEvent.Saved]. */
    fun save() {
        val f = form.value
        val draft = f.toDraft()
        if (!f.started || draft.problems().isNotEmpty()) return
        viewModelScope.launch {
            if (f.editingId != null) transactions.update(f.editingId, draft) else transactions.add(draft)
            eventChannel.send(AddEntryEvent.Saved(wasEdit = f.editingId != null))
        }
    }

    private suspend fun defaultAccount(type: TransactionType): String? {
        val active = accounts.observeActive().first()
        val last = transactions.lastAccountId(type)
        return last?.takeIf { id -> active.any { it.id == id } } ?: active.firstOrNull()?.id
    }

    private fun Form.toDraft() = EntryDraft(
        type = type,
        amountSen = AmountKeypad.totalSen(keypadText) ?: 0L,
        categoryId = categoryId,
        accountId = accountId,
        toAccountId = toAccountId,
        feeSen = feeSen,
        occurredAt = occurredAt,
        note = note,
    )

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as MoneyApplication
                with(app.container) {
                    AddEntryViewModel(transactionRepository, accountRepository, categoryRepository, clock)
                }
            }
        }
    }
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
