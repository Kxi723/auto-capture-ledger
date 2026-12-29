package com.itskxi.money.ui.ledger

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.itskxi.money.R
import com.itskxi.money.ui.capture.EntryRuleRoute
import com.itskxi.money.ui.split.PaidBackRoute
import com.itskxi.money.ui.split.SplitRoute
import java.time.LocalDate
import java.time.YearMonth

/**
 * Callbacks of the Ledger screen. Every one has a do-nothing default so previews and screenshot
 * tests can pass only what they need.
 */
@Immutable
data class LedgerActions(
    /** Swiping sideways ended on another month. */
    val onShowMonth: (YearMonth) -> Unit = {},
    val onPreviousMonth: () -> Unit = {},
    val onNextMonth: () -> Unit = {},
    /** Tapping the month title jumps back to the current month. */
    val onThisMonth: () -> Unit = {},
    /** The ✕ on the account chip: show every account again. */
    val onClearAccountFilter: () -> Unit = {},
    /** The ✕ on the category chip. */
    val onClearCategory: () -> Unit = {},
    /** "Edit" in the detail sheet: opens the add sheet for this entry. */
    val onEdit: (entryId: String) -> Unit = {},
    /** "Delete" in the detail sheet. */
    val onDelete: (entryId: String) -> Unit = {},
    /** "Confirm" in the detail sheet. */
    val onConfirm: (entryId: String) -> Unit = {},
    /** "Split bill" in the detail sheet of an expense. */
    val onSplit: (entryId: String) -> Unit = {},
    /** "Someone paid me back" in the detail sheet of income. */
    val onPaidBack: (entryId: String) -> Unit = {},
    /** "Change rule" in the detail sheet of an entry made from a notification. */
    val onChangeRule: (entryId: String) -> Unit = {},
    /** Tapping a calendar day; the selected day again, or null (the ✕ on the day chip), shows the month. */
    val onSelectDay: (LocalDate?) -> Unit = {},
    /** The pull-down calendar was opened. */
    val onCalendarOpened: () -> Unit = {},
)

/**
 * The Ledger tab wired to its [LedgerViewModel].
 *
 * @param accountFilterId account chosen on the Accounts tab, or null for all accounts.
 * @param onClearAccountFilter clears [accountFilterId] in the app shell.
 * @param category entries chosen on the Stats tab, or null for all.
 * @param onClearCategory clears [category] in the app shell.
 * @param onEdit opens the add sheet to edit an entry.
 * @param onMessage shows a one-line result.
 * @param onUndoMessage shows a result with an Undo action that calls the given function.
 */
@Composable
fun LedgerRoute(
    accountFilterId: String?,
    onClearAccountFilter: () -> Unit,
    onEdit: (entryId: String) -> Unit,
    onMessage: (String) -> Unit,
    onUndoMessage: (text: String, undo: () -> Unit) -> Unit,
    modifier: Modifier = Modifier,
    category: LedgerCategoryRequest? = null,
    onClearCategory: () -> Unit = {},
    viewModel: LedgerViewModel = viewModel(factory = LedgerViewModel.Factory),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val resources = LocalResources.current
    val showMessage by rememberUpdatedState(onMessage)
    val showUndo by rememberUpdatedState(onUndoMessage)

    LaunchedEffect(accountFilterId) { viewModel.setAccountFilter(accountFilterId) }
    LaunchedEffect(category) { viewModel.setCategory(category) }
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is LedgerEvent.Deleted -> showUndo(resources.getString(R.string.ledger_msg_deleted)) {
                    viewModel.undoDelete(event.entryId)
                }
                is LedgerEvent.Confirmed -> showMessage(
                    resources.getQuantityString(R.plurals.ledger_msg_confirmed, event.count, event.count),
                )
            }
        }
    }

    var splittingId by rememberSaveable { mutableStateOf<String?>(null) }
    var paidBackId by rememberSaveable { mutableStateOf<String?>(null) }
    var ruleOfId by rememberSaveable { mutableStateOf<String?>(null) }
    ruleOfId?.let { EntryRuleRoute(it, onClose = { ruleOfId = null }, onMessage = onMessage) }
    splittingId?.let { SplitRoute(it, state.hideAmounts, onClose = { splittingId = null }, onMessage = onMessage) }
    paidBackId?.let { PaidBackRoute(it, state.hideAmounts, onClose = { paidBackId = null }, onMessage = onMessage) }

    val actions = remember(viewModel, onClearAccountFilter, onClearCategory, onEdit) {
        LedgerActions(
            onShowMonth = viewModel::showMonth,
            onPreviousMonth = viewModel::previousMonth,
            onNextMonth = viewModel::nextMonth,
            onThisMonth = viewModel::thisMonth,
            onClearAccountFilter = onClearAccountFilter,
            onClearCategory = onClearCategory,
            onEdit = onEdit,
            onDelete = viewModel::delete,
            onConfirm = viewModel::confirm,
            onSplit = { splittingId = it },
            onPaidBack = { paidBackId = it },
            onChangeRule = { ruleOfId = it },
            onSelectDay = viewModel::selectDay,
            onCalendarOpened = viewModel::calendarOpened,
        )
    }
    LedgerScreen(state = state, actions = actions, modifier = modifier)
}
