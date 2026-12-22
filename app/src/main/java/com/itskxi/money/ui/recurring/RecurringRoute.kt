package com.itskxi.money.ui.recurring

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.itskxi.money.R
import com.itskxi.money.domain.RecurringDraft

/** Callbacks of the Recurring screen; do-nothing defaults for previews and screenshot tests. */
@Immutable
data class RecurringActions(
    val onBack: () -> Unit = {},
    /** Save the form; [ruleId] is null for a new rule. */
    val onSave: (ruleId: String?, draft: RecurringDraft) -> Unit = { _, _ -> },
    val onSetPaused: (ruleId: String, paused: Boolean) -> Unit = { _, _ -> },
    /** Delete a rule; the route offers Undo. Entries it made stay. */
    val onDelete: (ruleId: String) -> Unit = {},
)

/** The Recurring screen wired to its [RecurringViewModel]. It takes the place of the Me tab's content. */
@Composable
fun RecurringRoute(
    onClose: () -> Unit,
    onMessage: (String) -> Unit,
    onUndoMessage: (text: String, undo: () -> Unit) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: RecurringViewModel = viewModel(factory = RecurringViewModel.Factory),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val resources = LocalResources.current
    val close by rememberUpdatedState(onClose)
    val showMessage by rememberUpdatedState(onMessage)
    val showUndo by rememberUpdatedState(onUndoMessage)

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is RecurringEvent.Saved -> showMessage(
                    resources.getString(if (event.wasEdit) R.string.recurring_msg_updated else R.string.recurring_msg_saved),
                )
                is RecurringEvent.Deleted -> showUndo(resources.getString(R.string.recurring_msg_deleted)) {
                    viewModel.undoDelete(event.ruleId)
                }
            }
        }
    }
    val actions = remember(viewModel) {
        RecurringActions(
            onBack = { close() },
            onSave = viewModel::save,
            onSetPaused = viewModel::setPaused,
            onDelete = viewModel::delete,
        )
    }
    BackHandler(onBack = actions.onBack)
    RecurringScreen(state = state, actions = actions, modifier = modifier)
}
