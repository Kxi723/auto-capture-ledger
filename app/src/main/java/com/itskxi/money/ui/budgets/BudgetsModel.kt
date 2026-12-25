package com.itskxi.money.ui.budgets

import com.itskxi.money.AppContainer
import com.itskxi.money.data.db.AccountEntity
import com.itskxi.money.data.db.BudgetEntity
import com.itskxi.money.data.db.CategoryEntity
import com.itskxi.money.data.db.TransactionEntity
import com.itskxi.money.data.counted
import com.itskxi.money.domain.BudgetProgress
import com.itskxi.money.domain.CategoryKind
import com.itskxi.money.domain.budgetProgress
import com.itskxi.money.ui.stats.categoryRanking
import com.itskxi.money.ui.stats.entriesInMyr
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import java.time.LocalDate
import java.time.YearMonth

/** One budget this month. */
data class BudgetUi(
    /** Top-level category, or null for all spending. */
    val categoryId: String?,
    /** Category name; empty for all spending. */
    val name: String,
    /** Key into MoneyIcons. */
    val iconKey: String,
    val progress: BudgetProgress,
)

/** Something a budget can be set for. */
data class BudgetChoiceUi(
    /** Top-level category, or null for all spending. */
    val categoryId: String?,
    val name: String,
    val iconKey: String,
    /** Average of the last three full months, as a hint; 0 when nothing was spent. */
    val averageSen: Long,
)

/** The budgets of one month. */
data class MonthBudgets(
    val month: YearMonth,
    /** All spending of the month, with or without a budget. */
    val spentSen: Long = 0,
    val total: BudgetUi? = null,
    /** Fullest first. */
    val categories: List<BudgetUi> = emptyList(),
) {
    val all: List<BudgetUi> get() = listOfNotNull(total) + categories
}

private const val AVERAGE_MONTHS = 3

/**
 * Works out [month].
 *
 * @param entries with amounts in ringgit already, see [entriesInMyr].
 * @param categories every category by id, archived ones included.
 */
internal fun monthBudgets(
    budgets: List<BudgetEntity>,
    entries: List<TransactionEntity>,
    categories: Map<String, CategoryEntity>,
    month: YearMonth,
    today: LocalDate,
): MonthBudgets {
    val spent = categoryRanking(entries, month, CategoryKind.EXPENSE, categories).associate { it.id to it.amountSen }
    val total = spent.values.sum()
    val rows = budgets.mapNotNull { budget ->
        val category = budget.categoryId?.let { categories[it] ?: return@mapNotNull null }
        BudgetUi(
            categoryId = budget.categoryId,
            name = category?.name.orEmpty(),
            iconKey = category?.iconKey ?: "bills",
            progress = budgetProgress(budget.amountSen, if (category == null) total else spent[category.id] ?: 0, month, today),
        )
    }
    return MonthBudgets(
        month = month,
        spentSen = total,
        total = rows.firstOrNull { it.categoryId == null },
        categories = rows.filter { it.categoryId != null }.sortedByDescending { it.progress.usedShare },
    )
}

/** What has no budget yet: all spending first, then the active top-level categories in their order. */
internal fun budgetChoices(
    budgets: List<BudgetEntity>,
    entries: List<TransactionEntity>,
    categories: Map<String, CategoryEntity>,
    month: YearMonth,
): List<BudgetChoiceUi> {
    val taken = budgets.map { it.categoryId }.toSet()
    val past = (1L..AVERAGE_MONTHS).map { back ->
        categoryRanking(entries, month.minusMonths(back), CategoryKind.EXPENSE, categories).associate { it.id to it.amountSen }
    }
    val total = BudgetChoiceUi(null, "", "bills", past.sumOf { it.values.sum() } / AVERAGE_MONTHS)
    val tops = categories.values.filter { it.kind == CategoryKind.EXPENSE && it.parentId == null && !it.archived }
        .sortedBy { it.sortOrder }
        .map { top -> BudgetChoiceUi(top.id, top.name, top.iconKey, past.sumOf { it[top.id] ?: 0L } / AVERAGE_MONTHS) }
    return (listOf(total) + tops).filter { it.categoryId !in taken }
}

/** Everything budgets are worked out from, amounts in ringgit. */
internal class BudgetInput(
    val budgets: List<BudgetEntity>,
    val entries: List<TransactionEntity>,
    val categories: Map<String, CategoryEntity>,
)

/** [BudgetInput], again after every change. */
internal fun AppContainer.observeBudgetInput(): Flow<BudgetInput> = combine(
    budgetRepository.observe(),
    transactionRepository.observeAllActive(),
    accountRepository.observeAll(),
    categoryRepository.observe(CategoryKind.EXPENSE, includeArchived = true),
    combine(fxRates.state, preferences.countPending, ::Pair),
) { budgets, entries, accounts: List<AccountEntity>, categories, (fx, countPending) ->
    BudgetInput(budgets, entriesInMyr(entries.counted(countPending), accounts, fx.rateMicros), categories.associateBy { it.id })
}

/** This month's budgets, again after every change, also of how they are shown; for the widget and the alerts. */
internal fun AppContainer.observeThisMonth(): Flow<MonthBudgets> = combine(observeBudgetInput(), preferences.hideAmounts, preferences.paletteName) { input, _, _ ->
    val today = LocalDate.now(clock)
    monthBudgets(input.budgets, input.entries, input.categories, YearMonth.from(today), today)
}
