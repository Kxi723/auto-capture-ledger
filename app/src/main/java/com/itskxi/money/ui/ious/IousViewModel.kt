package com.itskxi.money.ui.ious

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.itskxi.money.MoneyApplication
import com.itskxi.money.data.AccountRepository
import com.itskxi.money.data.IouRepository
import com.itskxi.money.data.TransactionRepository
import com.itskxi.money.data.UiPreferences
import com.itskxi.money.domain.Currencies
import com.itskxi.money.domain.IouDraft
import com.itskxi.money.domain.IouTotals
import com.itskxi.money.domain.iouTotals
import com.itskxi.money.domain.problems
import com.itskxi.money.ui.add.AccountOption
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Everything the IOUs screen shows: the list of people, or one person's timeline. */
data class IousUiState(
    /** True until the first data arrives; show nothing (not the empty state) meanwhile. */
    val loading: Boolean = true,
    val totals: IouTotals = IouTotals(),
    /** People with an open balance, largest first. */
    val open: List<IouPersonUi> = emptyList(),
    /** People who are even, most recent first. */
    val settled: List<IouPersonUi> = emptyList(),
    /** The person whose timeline is open; null shows the list. */
    val selected: IouPersonUi? = null,
    /** Active accounts for the form. Empty means the owner must add one first. */
    val accounts: List<AccountOption> = emptyList(),
    /** Account to preselect in the form: the one used by the latest IOU, or the first. */
    val defaultAccountId: String? = null,
    val hideAmounts: Boolean = false,
) {
    /** Everyone, for picking a person in the form or a merge target. */
    val people: List<IouPersonUi> get() = open + settled
}

/** One-off results to show in a snackbar. */
sealed interface IousEvent {
    data class Saved(val wasEdit: Boolean) : IousEvent

    /** An entry was deleted; offer Undo, which calls [IousViewModel.undoDelete]. */
    data class Deleted(val entryId: String) : IousEvent
    data class Renamed(val name: String) : IousEvent

    /** The new name belongs to someone else. */
    data class NameTaken(val name: String) : IousEvent
    data class Merged(val intoName: String) : IousEvent
    data class PersonDeleted(val name: String) : IousEvent

    /** Not saved: the amount and account belong to a split bill. */
    data object PartOfBill : IousEvent
}

/** State and actions behind the IOUs screen (docs/PLAN.md, section 9). */
class IousViewModel(
    private val ious: IouRepository,
    private val transactions: TransactionRepository,
    accounts: AccountRepository,
    preferences: UiPreferences,
) : ViewModel() {

    private val selectedId = MutableStateFlow<String?>(null)
    private val eventChannel = Channel<IousEvent>(Channel.BUFFERED)

    /** Results of the actions below, each delivered once. */
    val events: Flow<IousEvent> = eventChannel.receiveAsFlow()

    val state: StateFlow<IousUiState> = combine(
        ious.observePeople(),
        ious.observeEntries(),
        accounts.observeAll(),
        selectedId,
        preferences.hideAmounts,
    ) { people, entries, accountList, selected, hide ->
        val everyone = iouPeople(people, entries, accountList.associate { it.id to it.name })
        val (settled, open) = everyone.partition { it.balanceSen == 0L }
        // Balances with people are in the main currency, so other accounts are not offered.
        val usable = accountList.filter { !it.archived && it.currency == Currencies.home }
        IousUiState(
            loading = false,
            totals = iouTotals(everyone.map { it.balanceSen }),
            open = open,
            settled = settled,
            selected = everyone.firstOrNull { it.id == selected },
            accounts = usable.map { AccountOption(it.id, it.name) },
            defaultAccountId = entries.lastOrNull { row -> usable.any { it.id == row.accountId } }?.accountId
                ?: usable.firstOrNull()?.id,
            hideAmounts = hide,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), IousUiState())

    /** Opens a person's timeline; null goes back to the list. */
    fun select(personId: String?) {
        selectedId.value = personId
    }

    /**
     * Saves the form and opens that person's timeline. Invalid drafts are ignored, so check
     * [problems] in the form first.
     *
     * @param entryId the entry being edited, or null for a new one.
     */
    fun save(entryId: String?, draft: IouDraft) {
        if (draft.problems().isNotEmpty()) return
        viewModelScope.launch {
            if (entryId == null) {
                selectedId.value = ious.add(draft)
                eventChannel.send(IousEvent.Saved(wasEdit = false))
            } else if (ious.update(entryId, draft)) {
                eventChannel.send(IousEvent.Saved(wasEdit = true))
            } else if (ious.isPartOfBill(entryId)) {
                eventChannel.send(IousEvent.PartOfBill)
            }
        }
    }

    fun deleteEntry(entryId: String) {
        viewModelScope.launch {
            if (transactions.delete(entryId)) eventChannel.send(IousEvent.Deleted(entryId))
        }
    }

    fun undoDelete(entryId: String) {
        viewModelScope.launch { transactions.restore(entryId) }
    }

    fun rename(personId: String, name: String) {
        viewModelScope.launch {
            when (ious.rename(personId, name)) {
                IouRepository.RenameResult.Renamed -> eventChannel.send(IousEvent.Renamed(name.trim()))
                IouRepository.RenameResult.NameTaken -> eventChannel.send(IousEvent.NameTaken(name.trim()))
                IouRepository.RenameResult.Invalid -> Unit
            }
        }
    }

    /** Moves everything from [fromId] to [intoId], then opens [intoId]. */
    fun merge(fromId: String, intoId: String) {
        val intoName = state.value.people.firstOrNull { it.id == intoId }?.name ?: return
        viewModelScope.launch {
            if (ious.merge(fromId, intoId)) {
                selectedId.value = intoId
                eventChannel.send(IousEvent.Merged(intoName))
            }
        }
    }

    /** Removes a person without entries and goes back to the list. */
    fun deletePerson(personId: String) {
        val name = state.value.people.firstOrNull { it.id == personId }?.name ?: return
        viewModelScope.launch {
            if (ious.deletePerson(personId)) {
                selectedId.value = null
                eventChannel.send(IousEvent.PersonDeleted(name))
            }
        }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as MoneyApplication
                with(app.container) {
                    IousViewModel(iouRepository, transactionRepository, accountRepository, preferences)
                }
            }
        }
    }
}
