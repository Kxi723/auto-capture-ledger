package com.itskxi.money.ui.ious

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import com.itskxi.money.domain.IouDraft

/** Callbacks of the IOUs screen; do-nothing defaults for previews and screenshot tests. */
@Immutable
data class IousActions(
    /** The header's back arrow: from a person to the list, from the list to Accounts. */
    val onBack: () -> Unit = {},
    val onOpenPerson: (personId: String) -> Unit = {},
    /** Save the form; [entryId] is null for a new entry. The person's timeline opens afterwards. */
    val onSave: (entryId: String?, draft: IouDraft) -> Unit = { _, _ -> },
    /** Delete one entry; the route offers Undo. */
    val onDeleteEntry: (entryId: String) -> Unit = {},
    val onRename: (personId: String, name: String) -> Unit = { _, _ -> },
    /** Move every entry of the first person to the second. Cannot be undone, so confirm first. */
    val onMerge: (fromId: String, intoId: String) -> Unit = { _, _ -> },
    /** Only works for a person without entries. */
    val onDeletePerson: (personId: String) -> Unit = {},
)

/**
 * The IOUs screen wired to its [IousViewModel]. It takes the place of the Accounts tab's content.
 *
 * @param onClose goes back to the account cards.
 * @param onMessage shows a one-line result.
 * @param onUndoMessage shows a result with an Undo action that calls the given function.
 */
@Composable
fun IousRoute(
    onClose: () -> Unit,
    onMessage: (String) -> Unit,
    onUndoMessage: (text: String, undo: () -> Unit) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: IousViewModel = viewModel(factory = IousViewModel.Factory),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val resources = LocalResources.current
    val close by rememberUpdatedState(onClose)
    val showMessage by rememberUpdatedState(onMessage)
    val showUndo by rememberUpdatedState(onUndoMessage)
    val personOpen by rememberUpdatedState(state.selected != null)

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is IousEvent.Saved -> showMessage(
                    resources.getString(if (event.wasEdit) R.string.ious_msg_updated else R.string.ious_msg_saved),
                )
                is IousEvent.Deleted -> showUndo(resources.getString(R.string.ious_msg_deleted)) {
                    viewModel.undoDelete(event.entryId)
                }
                is IousEvent.Renamed -> showMessage(resources.getString(R.string.ious_msg_renamed, event.name))
                is IousEvent.NameTaken -> showMessage(resources.getString(R.string.ious_msg_name_taken, event.name))
                is IousEvent.Merged -> showMessage(resources.getString(R.string.ious_msg_merged, event.intoName))
                IousEvent.PartOfBill -> showMessage(resources.getString(R.string.ious_msg_part_of_bill))
                is IousEvent.PersonDeleted -> showMessage(resources.getString(R.string.ious_msg_person_deleted, event.name))
            }
        }
    }
    // The next visit starts at the list, not at the person looked at last time.
    DisposableEffect(viewModel) { onDispose { viewModel.select(null) } }

    val actions = remember(viewModel) {
        IousActions(
            onBack = { if (personOpen) viewModel.select(null) else close() },
            onOpenPerson = viewModel::select,
            onSave = viewModel::save,
            onDeleteEntry = viewModel::deleteEntry,
            onRename = viewModel::rename,
            onMerge = viewModel::merge,
            onDeletePerson = viewModel::deletePerson,
        )
    }
    BackHandler(onBack = actions.onBack)
    IousScreen(state = state, actions = actions, modifier = modifier)
}
