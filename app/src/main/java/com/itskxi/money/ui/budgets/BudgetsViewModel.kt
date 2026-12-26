package com.itskxi.money.ui.budgets

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.itskxi.money.MoneyApplication
import com.itskxi.money.data.BudgetRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.LocalDate
import java.time.YearMonth

/** Everything the Budgets screen shows. */
data class BudgetsUiState(
    /** True until the first data arrives; show nothing (not the empty state) meanwhile. */
    val loading: Boolean = true,
    val budgets: MonthBudgets = MonthBudgets(YearMonth.of(2000, 1)),
    /** What a new budget can be for; empty when everything has one. */
    val choices: List<BudgetChoiceUi> = emptyList(),
    /** Notify at 80% and when a budget is used up. */
    val alertsOn: Boolean = false,
    /** Show every amount as "RM ***" (eye button on Accounts). */
    val hideAmounts: Boolean = false,
)

/** State and actions behind the Budgets screen. */
class BudgetsViewModel internal constructor(
    input: Flow<BudgetInput>,
    hideAmounts: Flow<Boolean>,
    private val budgets: BudgetRepository,
    private val alerts: BudgetAlerts,
    private val clock: Clock,
    dispatcher: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {

    val state: StateFlow<BudgetsUiState> = combine(input, hideAmounts, alerts.enabled) { data, hide, alertsOn ->
        val today = LocalDate.now(clock)
        val month = YearMonth.from(today)
        BudgetsUiState(
            loading = false,
            budgets = monthBudgets(data.budgets, data.entries, data.categories, month, today),
            choices = budgetChoices(data.budgets, data.entries, data.categories, month),
            alertsOn = alertsOn,
            hideAmounts = hide,
        )
    }.flowOn(dispatcher).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BudgetsUiState())

    /** Sets or changes a budget; null for all spending. */
    fun setBudget(categoryId: String?, amountSen: Long) {
        if (amountSen <= 0) return
        // The owner is looking at it now, so what it already used needs no alert.
        alerts.startOver()
        viewModelScope.launch { budgets.set(categoryId, amountSen) }
    }

    fun removeBudget(categoryId: String?) {
        viewModelScope.launch { budgets.remove(categoryId) }
    }

    fun setAlerts(on: Boolean) = alerts.setEnabled(on)

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as MoneyApplication
                with(app.container) {
                    BudgetsViewModel(observeBudgetInput(), preferences.hideAmounts, budgetRepository, budgetAlerts, clock)
                }
            }
        }
    }
}
