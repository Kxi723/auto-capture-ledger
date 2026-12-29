package com.itskxi.money.ui.ledger

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.itskxi.money.MoneyApplication
import com.itskxi.money.data.capture.EvidenceEntity
import com.itskxi.money.data.capture.EvidenceStore
import com.itskxi.money.data.AccountRepository
import com.itskxi.money.data.CategoryRepository
import com.itskxi.money.data.FxRates
import com.itskxi.money.data.IouRepository
import com.itskxi.money.data.TransactionRepository
import com.itskxi.money.data.UiPreferences
import com.itskxi.money.data.db.CategoryEntity
import com.itskxi.money.data.db.TransactionEntity
import com.itskxi.money.data.inMyr
import com.itskxi.money.domain.CategoryKind
import com.itskxi.money.domain.TransactionStatus
import com.itskxi.money.domain.TransactionType
import com.itskxi.money.ui.stats.StatsEntries
import com.itskxi.money.ui.stats.isPartOf
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.LocalDate
import java.time.YearMonth

/** One month of the ledger, as a page beside the shown one. */
data class LedgerPageUi(
    val month: YearMonth,
    val isCurrentMonth: Boolean,
    val calendar: LedgerCalendarUi,
    val summary: LedgerSummary,
    val pendingCount: Int,
    /** After every filter; empty means show the empty state. */
    val days: List<LedgerDayUi>,
)

/** Everything the Ledger tab shows. */
data class LedgerUiState(
    /** True until the first data arrives; show nothing (not the empty state) meanwhile. */
    val loading: Boolean = true,
    val month: YearMonth = YearMonth.of(2000, 1),
    /** True when [month] is the current month (the "next month" arrow can still be used). */
    val isCurrentMonth: Boolean = true,
    /** Set when the ledger was opened from a card on the Accounts tab; show a clearable chip. */
    val accountFilter: LedgerAccountUi? = null,
    /** Set when the ledger was opened from a category on the Stats tab; show a clearable chip. */
    val categoryFilter: LedgerCategoryUi? = null,
    /** Set when a calendar day was tapped: [days] holds only that day; show a clearable chip. */
    val selectedDay: LocalDate? = null,
    /** The pull-down calendar of [month] (after the account filter). */
    val calendar: LedgerCalendarUi = LedgerCalendarUi(),
    /** Show "Pull down for calendar" until the calendar was opened once. */
    val showCalendarHint: Boolean = false,
    /** Spent, Income and Net of the month (after the account filter). */
    val summary: LedgerSummary = LedgerSummary(),
    /** Pending entries of the month (after the account filter). */
    val pendingCount: Int = 0,
    /** Days to list, newest first, after every filter. Empty means show the empty state. */
    val days: List<LedgerDayUi> = emptyList(),
    /** The months before and after, ready for swiping to them. */
    val nearby: Map<YearMonth, LedgerPageUi> = emptyMap(),
    /** Show every amount as "RM ***" (eye button on Accounts). */
    val hideAmounts: Boolean = false,
) {
    /** What to show for [month]; null while it is not loaded. */
    fun page(month: YearMonth): LedgerPageUi? = when {
        loading -> null
        month == this.month -> LedgerPageUi(month, isCurrentMonth, calendar, summary, pendingCount, days)
        else -> nearby[month]
    }
}

/** Shows only the entries behind a number of the Stats tab. */
data class LedgerCategoryRequest(
    val entries: StatsEntries,
    val month: YearMonth,
    /** Different each time, so asking for the same entries again goes back to [month]. */
    val visit: Int,
)

/** The chosen category, for the chip that clears it. */
data class LedgerCategoryUi(
    val name: String,
    /** Only what was put directly on the top-level category. */
    val isGeneral: Boolean = false,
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
    val accountId: String? = null,
    val category: LedgerCategoryRequest? = null,
    val day: LocalDate? = null,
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
    private val preferences: UiPreferences,
    fxRates: FxRates,
    private val clock: Clock,
    /** Several months are put together here, off the main thread, so swiping stays smooth. */
    dispatcher: CoroutineDispatcher = Dispatchers.Default,
    /** Photos and recordings of entries to confirm; null where there are none. */
    private val evidence: EvidenceStore? = null,
) : ViewModel() {

    private val controls = MutableStateFlow(Controls(month = YearMonth.now(clock)))
    private val eventChannel = Channel<LedgerEvent>(Channel.BUFFERED)

    /** Results of the actions below, each delivered once. */
    val events: Flow<LedgerEvent> = eventChannel.receiveAsFlow()

    /** Entries of the shown month and [NEARBY] months on both sides. */
    private class Loaded(val center: YearMonth, val entries: List<TransactionEntity>) {
        operator fun contains(month: YearMonth) = month in center.minusMonths(NEARBY)..center.plusMonths(NEARBY)
    }

    private val monthEntries: Flow<Pair<Controls, Loaded>> =
        controls.map { it.month }.distinctUntilChanged().flatMapLatest { month ->
            // One more on each side: the calendar shows a few days of the months around its own.
            transactions.observeMonths(month.minusMonths(NEARBY + 1), month.plusMonths(NEARBY + 1)).map { Loaded(month, it) }
        }.let { loaded -> combine(controls, loaded, ::Pair) }
            // After a jump far away the old months arrive once more; they have nothing to show for it.
            .filter { (c, loaded) -> c.month in loaded }

    private val categoryNames: Flow<Map<String, CategoryEntity>> =
        combine(
            categories.observe(CategoryKind.EXPENSE, includeArchived = true),
            categories.observe(CategoryKind.INCOME, includeArchived = true),
        ) { e, i ->
            (e + i).associateBy { it.id }
        }

    val state: StateFlow<LedgerUiState> = combine(
        monthEntries,
        accounts.observeAll(),
        categoryNames,
        ious.observePeople(),
        combine(combine(preferences.hideAmounts, preferences.countPending, evidence?.observe() ?: flowOf(emptyMap()), ::Triple), preferences.calendarHintSeen, fxRates.state, ::Triple),
    ) { (c, loaded), accountList, cats, people, (show, hintSeen, fx) ->
        val (hide, countPending, proofs) = show
        val personNames = people.associate { it.id to it.name }
        val accountsById = accountList.associate {
            it.id to LedgerAccountUi(it.id, it.name, it.coverImagePath, it.currency)
        }
        val entries = loaded.entries
        val splits = entries.filter { it.splitGroupId != null && it.type == TransactionType.LEND }
            .groupBy({ it.splitGroupId }, { LedgerSplitUi(personNames[it.personId].orEmpty(), it.amountSen) })
        val today = LocalDate.now(clock)
        val wanted = c.category?.entries
        val rowsByMonth = entries.filter { wanted == null || it.isPartOf(wanted, cats) }.mapNotNull { entry ->
                val split = if (entry.type == TransactionType.EXPENSE) entry.splitGroupId?.let(splits::get) else null
                entry.toRow(accountsById, cats, personNames, fx.rateMicros)?.copy(split = split.orEmpty(), evidence = proofs[entry.id]?.takeIf { entry.status == TransactionStatus.PENDING }?.toUi())
            }
            // What is written off belongs to a person, not to an account.
            .filter { c.accountId == null || it.type != TransactionType.WRITE_OFF && it.account.id == c.accountId || it.toAccount?.id == c.accountId }
            .groupBy { YearMonth.from(it.occurredAt) }
        fun page(month: YearMonth): LedgerPageUi {
            val rows = rowsByMonth[month].orEmpty()
            val counted = rows.filter { countPending || !it.isPending }
            val day = c.day.takeIf { month == c.month }
            val shown = rows.filter { day == null || it.occurredAt.toLocalDate() == day }
            return LedgerPageUi(
                month = month,
                isCurrentMonth = month == YearMonth.from(today),
                calendar = ledgerCalendar(
                    month, rows, today, c.accountId, countPending,
                    around = rowsByMonth[month.minusMonths(1)].orEmpty() + rowsByMonth[month.plusMonths(1)].orEmpty(),
                ),
                summary = summarize(counted, c.accountId),
                pendingCount = rows.count { it.isPending },
                days = groupByDay(shown, counted, c.accountId),
            )
        }
        val current = page(c.month)
        LedgerUiState(
            loading = false,
            month = c.month,
            isCurrentMonth = current.isCurrentMonth,
            accountFilter = c.accountId?.let(accountsById::get),
            categoryFilter = wanted?.let { LedgerCategoryUi(cats[it.categoryId]?.name ?: "Other", isGeneral = !it.whole && cats[it.categoryId]?.parentId == null) },
            selectedDay = c.day,
            calendar = current.calendar,
            showCalendarHint = !hintSeen,
            summary = current.summary,
            pendingCount = current.pendingCount,
            days = current.days,
            nearby = (-NEARBY..NEARBY).map { c.month.plusMonths(it) }.filter { it != c.month && it in loaded }.associateWith(::page),
            hideAmounts = hide,
        )
    }.flowOn(dispatcher).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LedgerUiState(month = YearMonth.now(clock)))

    fun previousMonth() = controls.update { it.copy(month = it.month.minusMonths(1), day = null) }

    fun nextMonth() = controls.update { it.copy(month = it.month.plusMonths(1), day = null) }

    /** Shows [month], e.g. after swiping to it. */
    fun showMonth(month: YearMonth) = controls.update { if (it.month == month) it else it.copy(month = month, day = null) }

    /** Jumps back to the current month. */
    fun thisMonth() = controls.update { it.copy(month = YearMonth.now(clock), day = null) }

    /** Shows only [day], in its month; the same day again, or null, shows the whole month. */
    fun selectDay(day: LocalDate?) = controls.update {
        if (day == null || day == it.day) it.copy(day = null) else it.copy(month = YearMonth.from(day), day = day)
    }

    /** The calendar was opened; its hint has done its job. */
    fun calendarOpened() = preferences.setCalendarHintSeen()

    /** Shows only entries touching [accountId] (both sides of transfers); null shows all. */
    fun setAccountFilter(accountId: String?) = controls.update {
        if (it.accountId == accountId) it else it.copy(accountId = accountId, day = null)
    }

    /** Shows only the entries of [request], in its month; null shows all again and stays where it is. */
    fun setCategory(request: LedgerCategoryRequest?) = controls.update {
        if (it.category == request) it else it.copy(category = request, month = request?.month ?: it.month, day = null)
    }

    /** Soft-deletes an entry and emits [LedgerEvent.Deleted] so the screen can offer Undo. */
    fun delete(entryId: String) {
        viewModelScope.launch {
            if (transactions.delete(entryId)) eventChannel.send(LedgerEvent.Deleted(entryId))
        }
    }

    fun undoDelete(entryId: String) {
        viewModelScope.launch { transactions.restore(entryId) }
    }

    /** Confirms one pending entry; what it was made from is deleted then. One without a time must be edited first. */
    fun confirm(entryId: String) {
        viewModelScope.launch {
            if (evidence?.of(entryId)?.run { dateMissing || timeMissing } == true) return@launch
            if (transactions.confirm(entryId)) {
                evidence?.drop(entryId)
                eventChannel.send(LedgerEvent.Confirmed(1))
            }
        }
    }

    private fun EvidenceEntity.toUi(): LedgerEvidenceUi {
        val file = evidence?.file(this)?.path
        val isPhoto = file?.endsWith(".jpg") == true
        return LedgerEvidenceUi(file.takeIf { isPhoto }, file.takeIf { !isPhoto }, heard, why, whenMissing = dateMissing || timeMissing)
    }

    companion object {
        /** Months kept ready on each side: enough for two quick swipes in a row. */
        private const val NEARBY = 2L

        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as MoneyApplication
                with(app.container) {
                    LedgerViewModel(transactionRepository, accountRepository, categoryRepository, iouRepository, preferences, fxRates, clock, evidence = evidenceStore)
                }
            }
        }
    }
}

private fun TransactionEntity.toRow(
    accounts: Map<String, LedgerAccountUi>,
    categories: Map<String, CategoryEntity>,
    people: Map<String, String>,
    latestRate: Long?,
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
        amountMyrSen = inMyr(amountSen, from.currency, latestRate),
        feeMyrSen = inMyr(feeSen, from.currency, latestRate),
        originalAmountMinor = originalAmountMinor,
        originalCurrency = originalCurrency,
        toAmountSen = toAmountSen,
        fxRateMicros = fxRateMicros,
    )
}
