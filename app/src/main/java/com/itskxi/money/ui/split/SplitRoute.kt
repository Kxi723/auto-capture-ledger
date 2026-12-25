package com.itskxi.money.ui.split

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalResources
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.itskxi.money.R

/** Callbacks of the Split bill sheet; do-nothing defaults for previews and screenshot tests. */
@Immutable
data class SplitActions(
    val onAddPerson: (personId: String) -> Unit = {},
    /** Adds someone who is not in the list. */
    val onAddName: (name: String) -> Unit = {},
    val onRemove: (key: String) -> Unit = {},
    /** Null goes back to an equal part. */
    val onSetAmount: (key: String, amountSen: Long?) -> Unit = { _, _ -> },
    val onSplitEqually: () -> Unit = {},
    val onSave: () -> Unit = {},
    /** Puts the bill back together. */
    val onUnsplit: () -> Unit = {},
    val onDismiss: () -> Unit = {},
)

/** The Split bill sheet for expense [entryId], wired to its [SplitViewModel]. */
@Composable
fun SplitRoute(
    entryId: String,
    hideAmounts: Boolean,
    onClose: () -> Unit,
    onMessage: (String) -> Unit,
    viewModel: SplitViewModel = viewModel(factory = SplitViewModel.Factory),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(entryId) { viewModel.open(entryId) }
    DisposableEffect(viewModel) { onDispose { viewModel.close() } }
    CloseWhenDone(viewModel, onClose, onMessage)
    SplitSheet(
        state = state,
        hideAmounts = hideAmounts,
        actions = SplitActions(
            onAddPerson = viewModel::addPerson,
            onAddName = viewModel::addName,
            onRemove = viewModel::remove,
            onSetAmount = viewModel::setAmount,
            onSplitEqually = viewModel::splitEqually,
            onSave = viewModel::save,
            onUnsplit = viewModel::unsplit,
            onDismiss = onClose,
        ),
    )
}

/** Asks who paid the owner back with income [entryId]. */
@Composable
fun PaidBackRoute(
    entryId: String,
    hideAmounts: Boolean,
    onClose: () -> Unit,
    onMessage: (String) -> Unit,
    viewModel: SplitViewModel = viewModel(factory = SplitViewModel.Factory),
) {
    val people by viewModel.people.collectAsStateWithLifecycle()
    CloseWhenDone(viewModel, onClose, onMessage)
    PaidBackSheet(
        people = people,
        hideAmounts = hideAmounts,
        onPick = { personId, name -> viewModel.paidBack(entryId, personId, name) },
        onDismiss = onClose,
    )
}

@Composable
private fun CloseWhenDone(viewModel: SplitViewModel, onClose: () -> Unit, onMessage: (String) -> Unit) {
    val resources = LocalResources.current
    val close by rememberUpdatedState(onClose)
    val showMessage by rememberUpdatedState(onMessage)
    LaunchedEffect(viewModel) {
        viewModel.done.collect { done ->
            val text = when (done) {
                SplitDone.Split -> R.string.split_msg_done
                SplitDone.Unsplit -> R.string.split_msg_undone
                SplitDone.PaidBack -> R.string.split_msg_paid_back
            }
            showMessage(resources.getString(text))
            close()
        }
    }
}
