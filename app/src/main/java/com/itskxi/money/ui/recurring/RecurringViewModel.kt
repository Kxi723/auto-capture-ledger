package com.itskxi.money.ui.recurring

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.itskxi.money.MoneyApplication
import com.itskxi.money.data.AccountRepository
import com.itskxi.money.data.CategoryRepository
import com.itskxi.money.data.RecurringRepository
import com.itskxi.money.data.UiPreferences
import com.itskxi.money.data.db.RecurringRuleEntity
import com.itskxi.money.domain.CategoryKind
import com.itskxi.money.domain.Currencies
import com.itskxi.money.domain.RecurringDraft
import com.itskxi.money.domain.problems
import com.itskxi.money.ui.add.AccountOption
import com.itskxi.money.ui.add.CategoryOption
import com.itskxi.money.ui.add.categoryTree
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.LocalDate

/** One rule on the list. */
data class RecurringRuleUi(
    val id: String,
    /** Everything the form needs to edit it. */
    val draft: RecurringDraft,
    /** Sub-category (or top-level) name; null for transfers. */
    val categoryName: String?,
    /** Key into MoneyIcons; null for transfers. */
    val categoryIconKey: String?,
    val accountName: String,
    val toAccountName: String?,
    /** Currency of the amount. */
    val currency: String,
    /** Date of the next entry; null when the rule is over. */
    val nextOn: LocalDate?,
    val paused: Boolean,
)

/** Everything the Recurring screen shows. */
data class RecurringUiState(
    /** True until the first data arrives; show nothing (not the empty state) meanwhile. */
    val loading: Boolean = true,
    /** Running rules, soonest first. */
    val running: List<RecurringRuleUi> = emptyList(),
    /** Paused rules and rules that are over. */
    val stopped: List<RecurringRuleUi> = emptyList(),
    /** Active accounts for the form. */
    val accounts: List<AccountOption> = emptyList(),
    val expenseCategories: List<CategoryOption> = emptyList(),
    val incomeCategories: List<CategoryOption> = emptyList(),
    val today: LocalDate = LocalDate.of(2000, 1, 1),
    val hideAmounts: Boolean = false,
)

/** One-off results to show in a snackbar. */
sealed interface RecurringEvent {
    data class Saved(val wasEdit: Boolean) : RecurringEvent

    /** A rule was deleted; offer Undo, which calls [RecurringViewModel.undoDelete]. */
    data class Deleted(val ruleId: String) : RecurringEvent
}

/** State and actions behind the Recurring screen, opened from the Me tab. */
class RecurringViewModel(
    private val recurring: RecurringRepository,
    accounts: AccountRepository,
    categories: CategoryRepository,
    preferences: UiPreferences,
    private val clock: Clock,
) : ViewModel() {

    private val eventChannel = Channel<RecurringEvent>(Channel.BUFFERED)

    /** Results of the actions below, each delivered once. */
    val events: Flow<RecurringEvent> = eventChannel.receiveAsFlow()

    val state: StateFlow<RecurringUiState> = combine(
        recurring.observe(),
        accounts.observeAll(),
        categories.observe(CategoryKind.EXPENSE, includeArchived = true),
        categories.observe(CategoryKind.INCOME, includeArchived = true),
        preferences.hideAmounts,
    ) { rules, accountList, expense, income, hide ->
        val accountsById = accountList.associateBy { it.id }
        val categoriesById = (expense + income).associateBy { it.id }
        val (running, stopped) = rules.map { rule ->
            val category = rule.categoryId?.let(categoriesById::get)
            RecurringRuleUi(
                id = rule.id,
                draft = rule.toDraft(),
                categoryName = category?.name,
                categoryIconKey = category?.iconKey,
                accountName = accountsById[rule.accountId]?.name.orEmpty(),
                toAccountName = rule.toAccountId?.let { accountsById[it]?.name },
                currency = accountsById[rule.accountId]?.currency ?: Currencies.home,
                nextOn = rule.nextOn,
                paused = rule.paused,
            )
        }.partition { !it.paused && it.nextOn != null }
        RecurringUiState(
            loading = false,
            running = running,
            stopped = stopped,
            accounts = accountList.filter { !it.archived }.map { AccountOption(it.id, it.name, it.currency) },
            expenseCategories = categoryTree(expense.filter { !it.archived }),
            incomeCategories = categoryTree(income.filter { !it.archived }),
            today = LocalDate.now(clock),
            hideAmounts = hide,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RecurringUiState())

    /**
     * Saves the form. Invalid drafts are ignored, so check [problems] in the form first.
     *
     * @param ruleId the rule being edited, or null for a new one.
     */
    fun save(ruleId: String?, draft: RecurringDraft) {
        if (draft.problems().isNotEmpty()) return
        viewModelScope.launch {
            if (ruleId == null) recurring.add(draft) else recurring.update(ruleId, draft)
            eventChannel.send(RecurringEvent.Saved(wasEdit = ruleId != null))
        }
    }

    fun setPaused(ruleId: String, paused: Boolean) {
        viewModelScope.launch { recurring.setPaused(ruleId, paused) }
    }

    fun delete(ruleId: String) {
        viewModelScope.launch {
            if (recurring.delete(ruleId)) eventChannel.send(RecurringEvent.Deleted(ruleId))
        }
    }

    fun undoDelete(ruleId: String) {
        viewModelScope.launch { recurring.restore(ruleId) }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as MoneyApplication
                with(app.container) {
                    RecurringViewModel(recurringRepository, accountRepository, categoryRepository, preferences, clock)
                }
            }
        }
    }
}

private fun RecurringRuleEntity.toDraft() = RecurringDraft(
    type = type,
    amountSen = amountSen,
    categoryId = categoryId,
    accountId = accountId,
    toAccountId = toAccountId,
    note = note,
    unit = unit,
    every = every,
    startOn = startOn,
    endOn = endOn,
    needsConfirm = needsConfirm,
)
