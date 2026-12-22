package com.itskxi.money.ui.ledger

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.itskxi.money.MoneyApplication
import com.itskxi.money.data.AccountRepository
import com.itskxi.money.data.CategoryRepository
import com.itskxi.money.data.IouRepository
import com.itskxi.money.data.TransactionRepository
import com.itskxi.money.data.UiPreferences
import com.itskxi.money.data.db.CategoryEntity
import com.itskxi.money.data.db.TransactionEntity
import com.itskxi.money.domain.CategoryKind
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.YearMonth

/** Everything the Ledger tab shows. */
data class LedgerUiState(
    /** True until the first data arrives; show nothing (not the empty state) meanwhile. */
    val loading: Boolean = true,
    val month: YearMonth = YearMonth.of(2000, 1),
    /** True when [month] is the current month (the "next month" arrow can still be used). */
    val isCurrentMonth: Boolean = true,
    val filter: LedgerFilter = LedgerFilter.All,
    /** Set when the ledger was opened from a card on the Accounts tab; show a clearable chip. */
    val accountFilter: LedgerAccountUi? = null,
    /** Spent, Income and Net of the month (after the account filter, before the chip filter). */
    val summary: LedgerSummary = LedgerSummary(),
    /** Pending entries of the month (after the account filter), for the "Pending N" chip. */
    val pendingCount: Int = 0,
    /** Days to list, newest first, after every filter. Empty means show the empty state. */
    val days: List<LedgerDayUi> = emptyList(),
    /** Show every amount as "****" (eye button on Accounts). */
    val hideAmounts: Boolean = false,
)

/** One-off results to show in a snackbar. */
sealed interface LedgerEvent {
    /** An entry was deleted; offer Undo, which calls [LedgerViewModel.undoDelete]. */
    data class Deleted(val entryId: String) : LedgerEvent

    /** [count] pending entries were confirmed. */
    data class Confirmed(val count: Int) : LedgerEvent
}

private data class Controls(
    val month: YearMonth,
    val filter: LedgerFilter = LedgerFilter.All,
    val accountId: String? = null,
)

/**
 * State and actions behind the Ledger tab (docs/DESIGN.md section 5). Screens never touch the
 * repositories directly; they get [state] and call the functions below.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class LedgerViewModel(
    private val transactions: TransactionRepository,
    accounts: AccountRepository,
    categories: CategoryRepository,
    ious: IouRepository,
    preferences: UiPreferences,
    private val clock: Clock,
) : ViewModel() {

    private val controls = MutableStateFlow(Controls(month = YearMonth.now(clock)))
    private val eventChannel = Channel<LedgerEvent>(Channel.BUFFERED)

    /** Results of the actions below, each delivered once. */
    val events: Flow<LedgerEvent> = eventChannel.receiveAsFlow()

    private val monthEntries: Flow<Pair<Controls, List<TransactionEntity>>> =
        controls.map { it.month }.distinctUntilChanged().flatMapLatest { month ->
            transactions.observeMonth(month)
        }.let { entries -> combine(controls, entries) { c, rows -> c to rows } }

    private val categoryNames: Flow<Map<String, CategoryEntity>> =
        combine(categories.observe(CategoryKind.EXPENSE), categories.observe(CategoryKind.INCOME)) { e, i ->
            (e + i).associateBy { it.id }
        }

    val state: StateFlow<LedgerUiState> = combine(
        monthEntries,
        accounts.observeAll(),
        categoryNames,
        ious.observePeople(),
        preferences.hideAmounts,
    ) { (c, entries), accountList, cats, people, hide ->
        val personNames = people.associate { it.id to it.name }
        val accountsById = accountList.associate {
            it.id to LedgerAccountUi(it.id, it.name, it.coverImagePath, it.currency)
        }
        // Right after a month switch the old month's rows can arrive once more; drop them.
        val rows = entries.filter { YearMonth.from(it.occurredAt) == c.month }
            .mapNotNull { it.toRow(accountsById, cats, personNames) }
            .filter { c.accountId == null || it.account.id == c.accountId || it.toAccount?.id == c.accountId }
        val shown = rows.filter { c.filter.matches(it) }
        LedgerUiState(
            loading = false,
            month = c.month,
            isCurrentMonth = c.month == YearMonth.now(clock),
            filter = c.filter,
            accountFilter = c.accountId?.let(accountsById::get),
            summary = summarize(rows, c.accountId),
            pendingCount = rows.count { it.isPending },
            days = groupByDay(shown, rows, c.accountId),
            hideAmounts = hide,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LedgerUiState())

    fun previousMonth() = controls.update { it.copy(month = it.month.minusMonths(1)) }

    fun nextMonth() = controls.update { it.copy(month = it.month.plusMonths(1)) }

    /** Jumps back to the current month. */
    fun thisMonth() = controls.update { it.copy(month = YearMonth.now(clock)) }

    fun setFilter(filter: LedgerFilter) = controls.update { it.copy(filter = filter) }

    /** Shows only entries touching [accountId] (both sides of transfers); null shows all. */
    fun setAccountFilter(accountId: String?) = controls.update { it.copy(accountId = accountId) }

    /** Soft-deletes an entry and emits [LedgerEvent.Deleted] so the screen can offer Undo. */
    fun delete(entryId: String) {
        viewModelScope.launch {
            if (transactions.delete(entryId)) eventChannel.send(LedgerEvent.Deleted(entryId))
        }
    }

    fun undoDelete(entryId: String) {
        viewModelScope.launch { transactions.restore(entryId) }
    }

    /** Confirms one pending entry. */
    fun confirm(entryId: String) {
        viewModelScope.launch {
            if (transactions.confirm(entryId)) eventChannel.send(LedgerEvent.Confirmed(1))
        }
    }

    /** Confirms every pending entry currently listed ("Confirm all (N)"). */
    fun confirmAllShown() {
        val ids = state.value.days.flatMap { it.rows }.filter { it.isPending }.map { it.id }
        if (ids.isEmpty()) return
        viewModelScope.launch {
            val count = transactions.confirmAll(ids)
            if (count > 0) eventChannel.send(LedgerEvent.Confirmed(count))
        }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as MoneyApplication
                with(app.container) {
                    LedgerViewModel(transactionRepository, accountRepository, categoryRepository, iouRepository, preferences, clock)
                }
            }
        }
    }
}

private fun TransactionEntity.toRow(
    accounts: Map<String, LedgerAccountUi>,
    categories: Map<String, CategoryEntity>,
    people: Map<String, String>,
): LedgerRowUi? {
    val from = accounts[accountId] ?: return null
    val category = categoryId?.let(categories::get)
    val parent = category?.parentId?.let(categories::get)
    return LedgerRowUi(
        id = id,
        type = type,
        status = status,
        source = source,
        occurredAt = occurredAt,
        amountSen = amountSen,
        feeSen = feeSen,
        categoryName = category?.name,
        parentCategoryName = parent?.name,
        categoryIconKey = category?.iconKey,
        note = note,
        account = from,
        toAccount = toAccountId?.let(accounts::get),
        personName = personId?.let(people::get),
    )
}
