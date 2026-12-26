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
import com.itskxi.money.domain.MYR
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
    /** The opened category (highlighted in the ring, its parts listed), or null. */
    val selectedCategoryId: String? = null,
    /** Six months, oldest first; one of them is [month]. */
    val trend: List<StatsMonthUi> = emptyList(),
    /** Accounts the balance line can show. */
    val accounts: List<StatsAccountUi> = emptyList(),
    /** Account shown in the balance line, or null for total assets. */
    val balanceAccountId: String? = null,
    /** Currency of [balance]: the chosen account's, or MYR for total assets. */
    val balanceCurrency: String = MYR,
    /** One point per day over the same six months; empty for months in the future. */
    val balance: List<StatsBalancePoint> = emptyList(),
    /** The overall budget of the shown month, or null when none is set or the month is not the current one. */
    val budget: BudgetUi? = null,
    /** Show every amount as "RM ***" (eye button on Accounts). */
    val hideAmounts: Boolean = false,
) {
    val month: YearMonth get() = summary.month

    /** The month's total for [kind]. */
    val totalSen: Long get() = if (kind == CategoryKind.EXPENSE) summary.spentSen else summary.incomeSen
}

private data class StatsControls(
    val month: YearMonth,
    val kind: CategoryKind = CategoryKind.EXPENSE,
    val categoryId: String? = null,
    val accountId: String? = null,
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

    val state: StateFlow<StatsUiState> = combine(
        controls,
        transactions.observeAllActive(),
        accounts.observeAll(),
        categoriesById,
        combine(combine(preferences.hideAmounts, preferences.countPending, ::Pair), fxRates.state, budgets.observe(), ::Triple),
    ) { c, allEntries, accountList, cats, (shown, fx, budgetList) ->
        val (hide, countPending) = shown
        val entries = allEntries.counted(countPending)
        val current = YearMonth.now(clock)
        val end = chartEnd(c.month, current)
        val inMyr = entriesInMyr(entries, accountList, fx.rateMicros)
        val trend = monthTotals(inMyr, end)
        val ranking = categoryRanking(inMyr, c.month, c.kind, cats)
        val shownAccounts = accountList.filter { !it.archived }
        val accountId = c.accountId?.takeIf { id -> shownAccounts.any { it.id == id } }
        StatsUiState(
            loading = false,
            summary = trend.first { it.month == c.month },
            isCurrentMonth = c.month == current,
            kind = c.kind,
            categories = ranking,
            selectedCategoryId = c.categoryId?.takeIf { id -> ranking.any { it.id == id } },
            trend = trend,
            accounts = shownAccounts.map { StatsAccountUi(it.id, it.name) },
            balanceAccountId = accountId,
            balanceCurrency = accountList.firstOrNull { it.id == accountId }?.currency ?: MYR,
            balance = balanceLine(entries, accountList, accountId, end, LocalDate.now(clock), fx.rateMicros),
            budget = if (c.month == current) monthBudgets(budgetList, inMyr, cats, c.month, LocalDate.now(clock)).total else null,
            hideAmounts = hide,
        )
    }.flowOn(dispatcher).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), StatsUiState())

    fun previousMonth() = selectMonth(controls.value.month.minusMonths(1))

    fun nextMonth() = selectMonth(controls.value.month.plusMonths(1))

    /** Jumps back to the current month. */
    fun thisMonth() = selectMonth(YearMonth.now(clock))

    /** Shows [month], e.g. after tapping its bar. */
    fun selectMonth(month: YearMonth) = controls.update { it.copy(month = month, categoryId = null) }

    /** Switches the ranking between spending and income. */
    fun setKind(kind: CategoryKind) = controls.update { it.copy(kind = kind, categoryId = null) }

    /** Opens a category, or closes it when it is already open. */
    fun toggleCategory(categoryId: String) =
        controls.update { it.copy(categoryId = categoryId.takeIf { id -> id != it.categoryId }) }

    /** Chooses the account of the balance line; null for total assets. */
    fun setBalanceAccount(accountId: String?) = controls.update { it.copy(accountId = accountId) }

    companion object {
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
