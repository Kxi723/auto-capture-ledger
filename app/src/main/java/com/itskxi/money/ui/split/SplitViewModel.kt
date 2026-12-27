package com.itskxi.money.ui.split

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.itskxi.money.MoneyApplication
import com.itskxi.money.data.IouRepository
import com.itskxi.money.data.SplitRepository
import com.itskxi.money.domain.SplitProblem
import com.itskxi.money.domain.SplitShare
import com.itskxi.money.domain.cleanPersonName
import com.itskxi.money.domain.iouDelta
import com.itskxi.money.domain.splitAmounts
import com.itskxi.money.domain.splitProblems
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Someone who can be picked. */
data class SplitPersonUi(
    val id: String,
    val name: String,
    /** Positive: owes the owner. */
    val balanceSen: Long,
)

/** Someone who shares the bill. */
data class SplitRowUi(
    /** Stays the same while the sheet is open. */
    val key: String,
    val name: String,
    val amountSen: Long,
    /** The owner typed this amount; false while it is an equal part. */
    val fixed: Boolean,
)

/** Everything the Split bill sheet shows. */
data class SplitUiState(
    /** True until the bill has loaded; show nothing meanwhile. */
    val loading: Boolean = true,
    val totalSen: Long = 0,
    val rows: List<SplitRowUi> = emptyList(),
    /** What is left for the owner; 0 or less when the others pay too much. */
    val ownSen: Long = 0,
    /** People who are not in [rows] yet, those with a recent IOU first. */
    val people: List<SplitPersonUi> = emptyList(),
    /** The bill was split before, so offer to put it back together. */
    val wasSplit: Boolean = false,
    val problems: Set<SplitProblem> = emptySet(),
) {
    val canSave: Boolean get() = !loading && problems.isEmpty()
}

/** The sheet is done; close it. */
enum class SplitDone { Split, Unsplit, PaidBack }

private data class Sharer(val key: String, val personId: String?, val name: String, val fixedSen: Long? = null)

private data class SplitForm(
    val entryId: String? = null,
    val totalSen: Long = 0,
    val wasSplit: Boolean = false,
    val sharers: List<Sharer> = emptyList(),
    val started: Boolean = false,
)

/** State and actions behind the Split bill and Paid back sheets. */
class SplitViewModel(private val splits: SplitRepository, ious: IouRepository) : ViewModel() {
    private val form = MutableStateFlow(SplitForm())
    private val doneChannel = Channel<SplitDone>(Channel.BUFFERED)

    /** Results, each delivered once. */
    val done: Flow<SplitDone> = doneChannel.receiveAsFlow()

    /** Everyone, those with a recent IOU first; also what the Paid back sheet lists. */
    val people: StateFlow<List<SplitPersonUi>> = combine(ious.observePeople(), ious.observeEntries()) { people, entries ->
        val own = entries.groupBy { it.personId }
        people.sortedWith(compareByDescending(nullsFirst()) { own[it.id]?.last()?.occurredAt })
            .map { person -> SplitPersonUi(person.id, person.name, own[person.id].orEmpty().sumOf { iouDelta(it.type, it.amountSen) }) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val state: StateFlow<SplitUiState> = combine(form, people) { f, everyone ->
        val shares = f.shares()
        val taken = f.sharers.mapNotNull { it.personId }.toSet()
        SplitUiState(
            loading = !f.started,
            totalSen = f.totalSen,
            rows = f.sharers.zip(shares) { sharer, share -> SplitRowUi(sharer.key, sharer.name, share.amountSen, sharer.fixedSen != null) },
            ownSen = f.totalSen - shares.sumOf { it.amountSen },
            people = everyone.filter { it.id !in taken },
            wasSplit = f.wasSplit,
            problems = splitProblems(f.totalSen, shares),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SplitUiState())

    /** From saving until the sheet closes, so a second press does not close the next sheet. */
    private var saving = false

    /** Loads the bill; call when the sheet opens. The same bill again keeps what was changed. */
    fun open(entryId: String) {
        if (form.value.entryId == entryId) return
        form.value = SplitForm(entryId)
        viewModelScope.launch {
            val bill = splits.bill(entryId) ?: return@launch
            val names = if (bill.parts.isEmpty()) emptyMap() else people.first { it.isNotEmpty() }.associate { it.id to it.name }
            form.value = SplitForm(
                entryId = entryId,
                totalSen = bill.totalSen,
                wasSplit = bill.parts.isNotEmpty(),
                sharers = bill.parts.map { Sharer(it.id, it.personId, names[it.personId].orEmpty(), it.amountSen) },
                started = true,
            )
        }
    }

    /** Forgets the bill; call when the sheet closes. */
    fun close() {
        saving = false
        form.value = SplitForm()
    }

    /** Adds a known person. */
    fun addPerson(personId: String) {
        val person = people.value.firstOrNull { it.id == personId } ?: return
        add(Sharer(person.id, person.id, person.name))
    }

    /** Adds someone by name; a known person with that name is used when there is one. */
    fun addName(name: String) {
        val clean = cleanPersonName(name) ?: return
        val known = people.value.firstOrNull { it.name.equals(clean, ignoreCase = true) }
        add(if (known != null) Sharer(known.id, known.id, known.name) else Sharer("new:${clean.lowercase()}", null, clean))
    }

    private fun add(sharer: Sharer) = form.update { f ->
        val there = f.sharers.any { it.key == sharer.key || (it.personId != null && it.personId == sharer.personId) }
        if (there) f else f.copy(sharers = f.sharers + sharer)
    }

    fun remove(key: String) = form.update { f -> f.copy(sharers = f.sharers.filter { it.key != key }) }

    /** Fixes someone's amount; null goes back to an equal part. */
    fun setAmount(key: String, amountSen: Long?) = form.update { f ->
        f.copy(sharers = f.sharers.map { if (it.key == key) it.copy(fixedSen = amountSen?.coerceAtLeast(0)) else it })
    }

    /** Gives everyone, the owner too, an equal part again. */
    fun splitEqually() = form.update { f -> f.copy(sharers = f.sharers.map { it.copy(fixedSen = null) }) }

    fun save() {
        val f = form.value
        val entryId = f.entryId ?: return
        val shares = f.shares()
        if (saving || !f.started || splitProblems(f.totalSen, shares).isNotEmpty()) return
        saving = true
        viewModelScope.launch {
            if (splits.split(entryId, shares)) doneChannel.send(SplitDone.Split) else saving = false
        }
    }

    fun unsplit() {
        val entryId = form.value.entryId ?: return
        viewModelScope.launch { if (splits.unsplit(entryId)) doneChannel.send(SplitDone.Unsplit) }
    }

    /** Income [entryId] was this person paying back; [personId] is null for someone new. */
    fun paidBack(entryId: String, personId: String?, name: String) {
        viewModelScope.launch { if (splits.markAsPaidBack(entryId, personId, name)) doneChannel.send(SplitDone.PaidBack) }
    }

    private fun SplitForm.shares(): List<SplitShare> =
        sharers.zip(splitAmounts(totalSen, sharers.map { it.fixedSen })) { sharer, sen -> SplitShare(sharer.personId, sharer.name, sen) }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as MoneyApplication
                with(app.container) { SplitViewModel(splitRepository, iouRepository) }
            }
        }
    }
}
