package com.itskxi.money.ui.stats

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.itskxi.money.domain.CategoryKind
import java.time.YearMonth

/** Callbacks of the Stats screen; do-nothing defaults for previews and screenshot tests. */
@Immutable
data class StatsActions(
    val onPreviousMonth: () -> Unit = {},
    val onNextMonth: () -> Unit = {},
    /** Tapping the month title jumps back to the current month. */
    val onThisMonth: () -> Unit = {},
    /** Swiping to a month, or tapping it in the bar chart. */
    val onSelectMonth: (YearMonth) -> Unit = {},
    val onSetKind: (CategoryKind) -> Unit = {},
    /** Tapping a category: opens the category, or closes the open one. */
    val onToggleCategory: (categoryId: String) -> Unit = {},
    /** Tapping a subcategory, or "See all" of a category: shows those entries of the month in the ledger. */
    val onOpenEntries: (YearMonth, StatsEntries) -> Unit = { _, _ -> },
    /** Tapping the budget card. */
    val onOpenBudgets: () -> Unit = {},
)

/** The Stats tab wired to its [StatsViewModel]. */
@Composable
fun StatsRoute(
    onOpenBudgets: () -> Unit,
    onOpenEntries: (YearMonth, StatsEntries) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: StatsViewModel = viewModel(factory = StatsViewModel.Factory),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val openBudgets by rememberUpdatedState(onOpenBudgets)
    val openEntries by rememberUpdatedState(onOpenEntries)
    val actions = remember(viewModel) {
        StatsActions(
            onPreviousMonth = viewModel::previousMonth,
            onNextMonth = viewModel::nextMonth,
            onThisMonth = viewModel::thisMonth,
            onSelectMonth = viewModel::selectMonth,
            onSetKind = viewModel::setKind,
            onToggleCategory = viewModel::toggleCategory,
            onOpenEntries = { month, entries -> openEntries(month, entries) },
            onOpenBudgets = { openBudgets() },
        )
    }
    StatsScreen(state = state, actions = actions, modifier = modifier)
}
