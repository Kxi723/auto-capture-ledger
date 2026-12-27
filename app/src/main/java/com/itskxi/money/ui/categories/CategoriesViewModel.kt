package com.itskxi.money.ui.categories

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.itskxi.money.MoneyApplication
import com.itskxi.money.data.CategoryRepository
import com.itskxi.money.data.CategoryRepository.SaveResult
import com.itskxi.money.data.db.CategoryEntity
import com.itskxi.money.domain.CategoryKind
import com.itskxi.money.domain.cleanCategoryName
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** One category as the Categories screen shows it. */
data class CategoryItemUi(
    val id: String,
    val name: String,
    /** Key into MoneyIcons; a subcategory has its parent's. */
    val iconKey: String,
    val archived: Boolean = false,
    /** Active subcategories in order; top-level categories only. */
    val children: List<CategoryItemUi> = emptyList(),
    /** Archived subcategories; top-level categories only. */
    val archivedChildren: List<CategoryItemUi> = emptyList(),
)

/** Everything the Categories screen shows: the top level of one kind, or one opened category. */
data class CategoriesUiState(
    /** True until the first data arrives; show nothing meanwhile. */
    val loading: Boolean = true,
    val kind: CategoryKind = CategoryKind.EXPENSE,
    /** Active top-level categories in grid order. */
    val active: List<CategoryItemUi> = emptyList(),
    val archived: List<CategoryItemUi> = emptyList(),
    /** The opened top-level category, or null for the list. */
    val selected: CategoryItemUi? = null,
)

/** One-off results to show in a snackbar. */
sealed interface CategoriesEvent {
    /** Another category at the same place has this name. */
    data class NameTaken(val name: String) : CategoriesEvent

    /** Offer Undo, which calls [CategoriesViewModel.setArchived] with false. */
    data class Archived(val id: String, val name: String) : CategoriesEvent

    /** Offer Undo, which calls [CategoriesViewModel.undoMerge]. */
    data class Merged(val from: String, val into: String, val merge: CategoryRepository.Merge) : CategoriesEvent
}

/** State and actions behind the Categories screen, opened from the Me tab. */
@OptIn(ExperimentalCoroutinesApi::class)
class CategoriesViewModel(private val categories: CategoryRepository) : ViewModel() {

    private data class Controls(val kind: CategoryKind = CategoryKind.EXPENSE, val selectedId: String? = null)

    private val controls = MutableStateFlow(Controls())
    private val eventChannel = Channel<CategoriesEvent>(Channel.BUFFERED)

    /** Results of the actions below, each delivered once. */
    val events: Flow<CategoriesEvent> = eventChannel.receiveAsFlow()

    val state: StateFlow<CategoriesUiState> = combine(
        controls,
        controls.map { it.kind }.distinctUntilChanged().flatMapLatest { kind ->
            categories.observe(kind, includeArchived = true).map { kind to it }
        },
    ) { c, (kind, rows) ->
        val tops = rows.filter { it.parentId == null }.map { top -> top.toItem(rows) }
        val (archived, active) = tops.partition { it.archived }
        CategoriesUiState(
            loading = false,
            kind = kind,
            active = active,
            archived = archived,
            selected = tops.firstOrNull { it.id == c.selectedId },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CategoriesUiState())

    fun setKind(kind: CategoryKind) = controls.update { if (it.kind == kind) it else Controls(kind) }

    /** Opens a top-level category; null goes back to the list. */
    fun select(categoryId: String?) = controls.update { it.copy(selectedId = categoryId) }

    /**
     * Adds a category at the end.
     *
     * @param parentId the top-level category it goes under, or null for a new top-level one.
     * @param iconKey icon of a top-level category; ignored for subcategories.
     */
    fun add(parentId: String?, name: String, iconKey: String) = save(name) {
        categories.add(controls.value.kind, parentId, name, iconKey)
    }

    /** Changes the name, and the icon of a top-level category (its subcategories follow). */
    fun update(categoryId: String, name: String, iconKey: String) = save(name) {
        categories.update(categoryId, name, iconKey)
    }

    /** Hides a category from the add sheet, or brings it back. Entries keep it either way. */
    fun setArchived(categoryId: String, archived: Boolean) {
        val name = find(categoryId)?.name ?: return
        viewModelScope.launch {
            if (categories.setArchived(categoryId, archived) && archived) {
                eventChannel.send(CategoriesEvent.Archived(categoryId, name))
            }
        }
    }

    /** Moves everything of one subcategory to another of its group and removes it. */
    fun merge(fromId: String, intoId: String) {
        val from = find(fromId)?.name ?: return
        val into = find(intoId)?.name ?: return
        viewModelScope.launch {
            categories.merge(fromId, intoId)?.let { eventChannel.send(CategoriesEvent.Merged(from, into, it)) }
        }
    }

    fun undoMerge(merge: CategoryRepository.Merge) {
        viewModelScope.launch { categories.undoMerge(merge) }
    }

    /** Stores a new order after a drag: every active category of the list shown, top to bottom. */
    fun reorder(orderedIds: List<String>) {
        viewModelScope.launch { categories.reorder(orderedIds) }
    }

    private fun save(name: String, block: suspend () -> SaveResult) {
        viewModelScope.launch {
            if (block() == SaveResult.NameTaken) eventChannel.send(CategoriesEvent.NameTaken(cleanCategoryName(name).orEmpty()))
        }
    }

    private fun find(id: String): CategoryItemUi? = with(state.value) { active + archived }
        .flatMap { listOf(it) + it.children + it.archivedChildren }
        .firstOrNull { it.id == id }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as MoneyApplication
                CategoriesViewModel(app.container.categoryRepository)
            }
        }
    }
}

private fun CategoryEntity.toItem(all: List<CategoryEntity>): CategoryItemUi {
    val (archivedChildren, children) = all.filter { it.parentId == id }
        .map { CategoryItemUi(it.id, it.name, iconKey, it.archived) }
        .partition { it.archived }
    return CategoryItemUi(id, name, iconKey, archived, children, archivedChildren)
}
