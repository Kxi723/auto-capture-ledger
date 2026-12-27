package com.itskxi.money.ui.stats

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.itskxi.money.MoneyApplication
import com.itskxi.money.data.AccountRepository
import com.itskxi.money.data.BudgetRepository
import com.itskxi.money.data.CategoryRepository
import com.itskxi.money.data.FxRates
import com.itskxi.money.data.TransactionRepository
import com.itskxi.money.data.UiPreferences
import com.itskxi.money.data.counted
import com.itskxi.money.domain.CategoryKind
import com.itskxi.money.ui.budgets.BudgetUi
import com.itskxi.money.ui.budgets.monthBudgets
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import java.time.Clock
import java.time.LocalDate
import java.time.YearMonth

/** One month of the statistics, as a page beside the shown one. */
data class StatsPageUi(
    val summary: StatsMonthUi,
    val isCurrentMonth: Boolean,
    val categories: List<StatsCategoryUi>,
    val trend: List<StatsMonthUi>,
    val pace: StatsPaceUi?,
    val budget: BudgetUi?,
    /** Whether [trend] ends with the current month. */
    val trendIsLatest: Boolean = true,
) {
    val month: YearMonth get() = summary.month

    /** The month's total for [kind]. */
    fun totalSen(kind: CategoryKind): Long = if (kind == CategoryKind.EXPENSE) summary.spentSen else summary.incomeSen
}

/** Everything the Stats tab shows. */
data class StatsUiState(
    /** True until the first data arrives; show nothing meanwhile. */
    val loading: Boolean = true,
    val summary: StatsMonthUi = StatsMonthUi(YearMonth.of(2000, 1)),
    val isCurrentMonth: Boolean = true,
    /** Whether [categories] and the highlighted bars are about spending or income. */
    val kind: CategoryKind = CategoryKind.EXPENSE,
    /** Top-level categories of the month, largest first; empty when there is nothing to show. */
    val categories: List<StatsCategoryUi> = emptyList(),
    /** The opened category (its parts are listed), or null. */
    val selectedCategoryId: String? = null,
    /** Six months, oldest first; one of them is [month]. */
    val trend: List<StatsMonthUi> = emptyList(),
    /** How fast the month's money goes against the months before; null for a month in the future. */
    val pace: StatsPaceUi? = null,
    /** The overall budget of the shown month, or null when none is set or the month is not the current one. */
    val budget: BudgetUi? = null,
    /** Show every amount as "RM ***" (eye button on Accounts). */
    val hideAmounts: Boolean = false,
    /** The months before and after, ready for swiping to them. */
    val nearby: Map<YearMonth, StatsPageUi> = emptyMap(),
    /** Whether [trend] ends with the current month. */
    val trendIsLatest: Boolean = true,
) {
    val month: YearMonth get() = summary.month

    /** The month's total for [kind]. */
    val totalSen: Long get() = if (kind == CategoryKind.EXPENSE) summary.spentSen else summary.incomeSen

    /** What to show for [month]; null while it is not loaded. */
    fun page(month: YearMonth): StatsPageUi? = when {
        loading -> null
        month == this.month -> StatsPageUi(summary, isCurrentMonth, categories, trend, pace, budget, trendIsLatest)
        else -> nearby[month]
    }
}

private data class StatsControls(
    val month: YearMonth,
    val kind: CategoryKind = CategoryKind.EXPENSE,
    val categoryId: String? = null,
)

/** State and actions behind the Stats tab (docs/DESIGN.md, section 8). */
class StatsViewModel(
    transactions: TransactionRepository,
    accounts: AccountRepository,
    categories: CategoryRepository,
    preferences: UiPreferences,
    fxRates: FxRates,
    budgets: BudgetRepository,
    private val clock: Clock,
    /** Years of entries are added up here, off the main thread. */
    dispatcher: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {

    private val controls = MutableStateFlow(StatsControls(month = YearMonth.now(clock)))

    private val categoriesById = combine(
        categories.observe(CategoryKind.EXPENSE, includeArchived = true),
        categories.observe(CategoryKind.INCOME, includeArchived = true),
    ) { expense, income -> (expense + income).associateBy { it.id } }

    /** The entries that count, in ringgit and by month. Kept apart from the controls, so a tap does not convert years of them again. */
    private val entriesByMonth = combine(
        transactions.observeAllActive(),
        accounts.observeAll(),
        preferences.countPending,
        fxRates.state,
    ) { entries, accountList, countPending, fx ->
        entriesInMyr(entries.counted(countPending), accountList, fx.rateMicros).groupBy { YearMonth.from(it.occurredAt) }
    }

    val state: StateFlow<StatsUiState> = combine(
        controls,
        entriesByMonth,
        categoriesById,
        preferences.hideAmounts,
        budgets.observe(),
    ) { c, byMonth, cats, hide, budgetList ->
        val today = LocalDate.now(clock)
        val current = YearMonth.from(today)
        fun page(month: YearMonth): StatsPageUi {
            val own = byMonth[month].orEmpty()
            val end = chartEnd(month, current)
            // The bars and the usual pace look back over a few months only.
            val recent = (0L until STATS_MONTHS).flatMap { byMonth[end.minusMonths(it)].orEmpty() }
            val before = (0L..PACE_MONTHS).flatMap { byMonth[month.minusMonths(it)].orEmpty() }
            val trend = monthTotals(recent, end)
            return StatsPageUi(
                summary = trend.first { it.month == month },
                isCurrentMonth = month == current,
                categories = categoryRanking(own, month, c.kind, cats),
                trend = trend,
                pace = spendingPace(before, month, today),
                budget = if (month == current) monthBudgets(budgetList, own, cats, month, today).total else null,
                trendIsLatest = end == current,
            )
        }
        val shown = page(c.month)
        StatsUiState(
            loading = false,
            summary = shown.summary,
            isCurrentMonth = shown.isCurrentMonth,
            kind = c.kind,
            categories = shown.categories,
            selectedCategoryId = c.categoryId?.takeIf { id -> shown.categories.any { it.id == id } },
            trend = shown.trend,
            pace = shown.pace,
            budget = shown.budget,
            hideAmounts = hide,
            nearby = (-NEARBY..NEARBY).filter { it != 0L }.map { c.month.plusMonths(it) }.associateWith(::page),
            trendIsLatest = shown.trendIsLatest,
        )
    }.flowOn(dispatcher).stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        StatsUiState(summary = StatsMonthUi(YearMonth.now(clock))),
    )

    fun previousMonth() = selectMonth(controls.value.month.minusMonths(1))

    fun nextMonth() = selectMonth(controls.value.month.plusMonths(1))

    /** Jumps back to the current month. */
    fun thisMonth() = selectMonth(YearMonth.now(clock))

    /** Shows [month], e.g. after swiping to it or tapping its bar. */
    fun selectMonth(month: YearMonth) = controls.update { it.copy(month = month, categoryId = null) }

    /** Switches the ranking between spending and income. */
    fun setKind(kind: CategoryKind) = controls.update { it.copy(kind = kind, categoryId = null) }

    /** Opens a category, or closes it when it is already open. */
    fun toggleCategory(categoryId: String) =
        controls.update { it.copy(categoryId = categoryId.takeIf { id -> id != it.categoryId }) }

    companion object {
        /** Months kept ready on each side: enough for two quick swipes in a row. */
        private const val NEARBY = 2L

        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as MoneyApplication
                with(app.container) {
                    StatsViewModel(transactionRepository, accountRepository, categoryRepository, preferences, fxRates, budgetRepository, clock)
                }
            }
        }
    }
}
