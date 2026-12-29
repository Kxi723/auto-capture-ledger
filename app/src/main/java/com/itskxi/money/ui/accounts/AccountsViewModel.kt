package com.itskxi.money.ui.accounts

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.itskxi.money.MoneyApplication
import com.itskxi.money.data.AccountRepository
import com.itskxi.money.data.CoverStore
import com.itskxi.money.data.FxRates
import com.itskxi.money.data.IouRepository
import com.itskxi.money.data.UiPreferences
import com.itskxi.money.data.db.AccountEntity
import com.itskxi.money.domain.AccountDraft
import com.itskxi.money.domain.AccountFlow
import com.itskxi.money.domain.AccountShape
import com.itskxi.money.domain.AccountType
import com.itskxi.money.domain.Currencies
import com.itskxi.money.domain.IouTotals
import com.itskxi.money.domain.MYR
import com.itskxi.money.domain.SGD
import com.itskxi.money.domain.convertMoney
import com.itskxi.money.domain.iouDelta
import com.itskxi.money.domain.iouTotals
import com.itskxi.money.domain.normalized
import com.itskxi.money.domain.problems
import com.itskxi.money.ui.theme.CardSkin
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.YearMonth

/** One card on the wheel: the account plus its live numbers. */
data class AccountCardUi(
    val id: String,
    val name: String,
    val type: AccountType,
    val skin: CardSkin,
    /** App-private photo drawn instead of [skin]; load it with [rememberCoverBitmap]. */
    val coverImagePath: String?,
    val last4: String?,
    /** "MYR" or "SGD". */
    val currency: String,
    val includeInTotal: Boolean,
    /** Current balance, pending entries included; negative for money owed (credit cards). */
    val balanceSen: Long,
    /** Money in and out during the current month (card back); adjustments excluded. */
    val monthInSen: Long,
    val monthOutSen: Long,
    val shape: AccountShape = AccountShape.CARD,
)

/** Everything the Accounts screen shows. */
data class AccountsUiState(
    /** True until the first data arrives; show nothing (not an empty state) meanwhile. */
    val loading: Boolean = true,
    /** Show every amount as "RM ***". */
    val hideAmounts: Boolean = false,
    /** Sum of the accounts that count in the total, in MYR (SGD at the latest rate). */
    val totalAssetsSen: Long = 0,
    /** Wheel order. Empty means the owner has no accounts yet. */
    val cards: List<AccountCardUi> = emptyList(),
    /** What people owe the owner and the other way round, for the IOUs bar. */
    val iouTotals: IouTotals = IouTotals(),
)

/** One-off results to show in a snackbar. */
sealed interface AccountsMessage {
    data class Created(val name: String) : AccountsMessage
    data class Updated(val name: String) : AccountsMessage
    data class Archived(val name: String) : AccountsMessage
    data class Adjusted(val differenceSen: Long, val currency: String) : AccountsMessage
    data object AlreadyMatches : AccountsMessage
    data object CoverFailed : AccountsMessage
}

/**
 * State and actions behind the Accounts tab (docs/DESIGN.md, section 7). Screens never touch the
 * repositories directly; they get [state] and call the functions below.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class AccountsViewModel(
    private val accounts: AccountRepository,
    private val covers: CoverStore,
    ious: IouRepository,
    private val preferences: UiPreferences,
    fxRates: FxRates,
    clock: Clock,
) : ViewModel() {

    private val messageChannel = Channel<AccountsMessage>(Channel.BUFFERED)

    /** Results of the actions below, each delivered once. */
    val messages: Flow<AccountsMessage> = messageChannel.receiveAsFlow()

    val state: StateFlow<AccountsUiState> = combine(
        accounts.observeActive(),
        preferences.countPending.flatMapLatest { accounts.observeBalances(it) },
        preferences.countPending.flatMapLatest { accounts.observeMonthFlows(YearMonth.now(clock), it) },
        ious.observeEntries().map { rows ->
            iouTotals(rows.groupBy { it.personId }.values.map { own -> own.sumOf { iouDelta(it.type, it.amountSen) } })
        },
        combine(preferences.hideAmounts, fxRates.state, ::Pair),
    ) { list, balances, flows, iouTotals, (hide, fx) ->
        val cards = list.map { it.toCardUi(balances[it.id] ?: 0L, flows[it.id] ?: AccountFlow()) }
        AccountsUiState(
            loading = false,
            hideAmounts = hide,
            totalAssetsSen = totalAssetsSen(cards, fx.rateMicros),
            cards = cards,
            iouTotals = iouTotals,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AccountsUiState())

    fun toggleHideAmounts() = preferences.setHideAmounts(!preferences.hideAmounts.value)

    /**
     * Adds an account. Invalid drafts are ignored, so check [problems] in the form first.
     *
     * @param coverSource photo picked in the editor before the account existed, or null.
     */
    fun create(draft: AccountDraft, openingBalanceSen: Long, coverSource: Uri?) {
        if (draft.problems().isNotEmpty()) return
        viewModelScope.launch {
            val id = accounts.create(draft, openingBalanceSen)
            if (coverSource != null) applyCover(id, coverSource)
            messageChannel.send(AccountsMessage.Created(draft.normalized().name))
        }
    }

    /** Saves edits from the editor. Invalid drafts are ignored. */
    fun update(accountId: String, draft: AccountDraft) {
        if (draft.problems().isNotEmpty()) return
        viewModelScope.launch {
            if (accounts.update(accountId, draft)) {
                messageChannel.send(AccountsMessage.Updated(draft.normalized().name))
            }
        }
    }

    /** Removes the account from the wheel, keeping its history. */
    fun archive(accountId: String) {
        viewModelScope.launch {
            val name = accounts.byId(accountId)?.name ?: return@launch
            if (accounts.archive(accountId)) messageChannel.send(AccountsMessage.Archived(name))
        }
    }

    /** Saves a new order; [ids] are all accounts on the page. */
    fun reorder(ids: List<String>) {
        viewModelScope.launch { accounts.reorder(ids) }
    }

    /** Records an adjustment so the balance becomes [actualSen]. */
    fun adjustBalance(accountId: String, actualSen: Long) {
        viewModelScope.launch {
            val currency = accounts.byId(accountId)?.currency ?: return@launch
            val difference = accounts.adjustBalance(accountId, actualSen, preferences.countPending.value)
            messageChannel.send(
                if (difference == 0L) AccountsMessage.AlreadyMatches else AccountsMessage.Adjusted(difference, currency),
            )
        }
    }

    /** Replaces the card face with the photo at [source] (system photo picker result). */
    fun changeCover(accountId: String, source: Uri) {
        viewModelScope.launch { applyCover(accountId, source) }
    }

    /** Goes back to the preset card face. */
    fun removeCover(accountId: String) {
        viewModelScope.launch { covers.delete(accounts.setCover(accountId, null)) }
    }

    private suspend fun applyCover(accountId: String, source: Uri) {
        val path = covers.import(source, accountId)
        if (path == null) {
            messageChannel.send(AccountsMessage.CoverFailed)
            return
        }
        covers.delete(accounts.setCover(accountId, path))
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as MoneyApplication
                with(app.container) { AccountsViewModel(accountRepository, coverStore, iouRepository, preferences, fxRates, clock) }
            }
        }
    }
}

/** Total assets in the main currency. Other accounts join at [rateMicros], or not at all while no rate is known. */
internal fun totalAssetsSen(cards: List<AccountCardUi>, rateMicros: Long?): Long {
    val byCurrency = cards.filter { it.includeInTotal }.groupBy({ it.currency }, { it.balanceSen })
    return byCurrency.entries.fold(0L) { sum, (currency, balances) -> Math.addExact(sum, toMyr(balances.sum(), currency, rateMicros)) }
}

/** [sen] of an account in the main currency; 0 for another one while no rate is known. */
internal fun toMyr(sen: Long, currency: String, rateMicros: Long?): Long = when {
    currency == Currencies.home -> sen
    rateMicros == null -> 0L
    else -> convertMoney(sen, currency, Currencies.home, rateMicros)
}

private fun AccountEntity.toCardUi(balanceSen: Long, flow: AccountFlow) = AccountCardUi(
    id = id,
    name = name,
    type = type,
    skin = CardSkin.fromKey(skinKey),
    coverImagePath = coverImagePath,
    last4 = last4,
    currency = currency,
    includeInTotal = includeInTotal,
    balanceSen = balanceSen,
    monthInSen = flow.inSen,
    monthOutSen = flow.outSen,
    shape = shape,
)
