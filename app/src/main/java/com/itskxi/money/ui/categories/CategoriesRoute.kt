package com.itskxi.money.ui.categories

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
import com.itskxi.money.domain.CategoryKind

/** Callbacks of the Categories screen; do-nothing defaults for previews and screenshot tests. */
@Immutable
data class CategoriesActions(
    /** The header's back arrow: from a category to the list, from the list to Me. */
    val onBack: () -> Unit = {},
    val onSetKind: (CategoryKind) -> Unit = {},
    val onOpen: (categoryId: String) -> Unit = {},
    /** Add a category; [parentId] null makes a top-level one. */
    val onAdd: (parentId: String?, name: String, iconKey: String) -> Unit = { _, _, _ -> },
    val onUpdate: (categoryId: String, name: String, iconKey: String) -> Unit = { _, _, _ -> },
    /** Archive (the route offers Undo) or restore. */
    val onSetArchived: (categoryId: String, archived: Boolean) -> Unit = { _, _ -> },
    /** Move everything of a subcategory to another of its group; the route offers Undo. */
    val onMerge: (fromId: String, intoId: String) -> Unit = { _, _ -> },
    /** After a drag: the ids of the active categories in their new order. */
    val onReorder: (orderedIds: List<String>) -> Unit = {},
)

/** The Categories screen wired to its [CategoriesViewModel]. It takes the place of the Me tab's content. */
@Composable
fun CategoriesRoute(
    onClose: () -> Unit,
    onMessage: (String) -> Unit,
    onUndoMessage: (text: String, undo: () -> Unit) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: CategoriesViewModel = viewModel(factory = CategoriesViewModel.Factory),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val resources = LocalResources.current
    val close by rememberUpdatedState(onClose)
    val showMessage by rememberUpdatedState(onMessage)
    val showUndo by rememberUpdatedState(onUndoMessage)
    val categoryOpen by rememberUpdatedState(state.selected != null)

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is CategoriesEvent.NameTaken -> showMessage(resources.getString(R.string.categories_msg_name_taken, event.name))
                is CategoriesEvent.Archived -> showUndo(resources.getString(R.string.categories_msg_archived, event.name)) {
                    viewModel.setArchived(event.id, false)
                }
                is CategoriesEvent.Merged -> showUndo(resources.getString(R.string.categories_msg_merged, event.from, event.into)) {
                    viewModel.undoMerge(event.merge)
                }
            }
        }
    }
    DisposableEffect(viewModel) { onDispose { viewModel.select(null) } }

    val actions = remember(viewModel) {
        CategoriesActions(
            onBack = { if (categoryOpen) viewModel.select(null) else close() },
            onSetKind = viewModel::setKind,
            onOpen = viewModel::select,
            onAdd = viewModel::add,
            onUpdate = viewModel::update,
            onSetArchived = viewModel::setArchived,
            onMerge = viewModel::merge,
            onReorder = viewModel::reorder,
        )
    }
    BackHandler(onBack = actions.onBack)
    CategoriesScreen(state = state, actions = actions, modifier = modifier)
}
