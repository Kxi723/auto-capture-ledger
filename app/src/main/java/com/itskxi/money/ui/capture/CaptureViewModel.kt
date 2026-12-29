package com.itskxi.money.ui.capture

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.itskxi.money.MoneyApplication
import com.itskxi.money.data.capture.CaptureAccounts
import com.itskxi.money.data.AccountRepository
import com.itskxi.money.data.capture.CaptureRepository
import com.itskxi.money.data.capture.PaymentRecorder
import com.itskxi.money.data.capture.PaymentSource
import com.itskxi.money.data.capture.accountFor
import com.itskxi.money.data.capture.source
import com.itskxi.money.domain.MYR
import com.itskxi.money.ui.add.AccountOption
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Something that pays, and the account its payments go to. */
data class PaymentSourceUi(
    val key: String,
    val label: String,
    /** Null when the owner has to choose. */
    val accountId: String?,
    /** Payments that came before it had an account; they are added once it is chosen. */
    val waiting: Int = 0,
)

/** Everything the Auto-add payments page shows. */
data class CaptureUiState(
    /** True until the first data arrives; show nothing (not the empty state) meanwhile. */
    val loading: Boolean = true,
    /** The owner allowed notification access in the phone's settings. */
    val allowed: Boolean = false,
    /** MYR accounts that payments can go to; empty until there is one. */
    val accounts: List<AccountOption> = emptyList(),
    /** The owner's name as banks write it, or empty. */
    val ownName: String = "",
    /** Account the owner's own transfers to the eWallet come from; null when it has to be chosen. */
    val ownBankId: String? = null,
    /** The eWallet, then every card seen in Samsung Wallet. */
    val sources: List<PaymentSourceUi> = emptyList(),
    /** Notifications of the last week that no rule fits. */
    val unread: Int = 0,
)

/** State and actions behind the Auto-add payments page, opened from the Me tab. */
class CaptureViewModel(
    private val captures: CaptureRepository,
    private val captureAccounts: CaptureAccounts,
    private val recorder: PaymentRecorder,
    accounts: AccountRepository,
) : ViewModel() {

    private val allowed = MutableStateFlow(false)

    init {
        viewModelScope.launch {
            captures.deleteOld()
            captures.recordWaiting()
        }
    }

    val state: StateFlow<CaptureUiState> = combine(
        captures.observe(),
        allowed,
        accounts.observeActive(),
        combine(captureAccounts.chosen, captures.rules, captures.observeUnread(), ::Triple),
    ) { rows, allowed, accountList, (chosen, _, unread) ->
        val seen = rows.mapNotNull { row -> captures.notice(row)?.let { it.source to (row.entryId == null) } }
        CaptureUiState(
            loading = false,
            allowed = allowed,
            unread = unread.size,
            ownName = chosen[CaptureAccounts.OWN_NAME].orEmpty(),
            ownBankId = accountFor(PaymentSource.Tng, accountList, chosen[PaymentSource.Tng.key])?.let { recorder.ownBank(it.id) },
            accounts = accountList.filter { it.currency == MYR }.map { AccountOption(it.id, it.name) },
            sources = (listOf(PaymentSource.Tng) + seen.map { it.first }).distinctBy { it.key }.map { source ->
                val account = accountFor(source, accountList, chosen[source.key])?.id
                val waiting = if (account != null) 0 else seen.count { (from, open) -> open && from.key == source.key }
                PaymentSourceUi(source.key, source.label, account, waiting)
            },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CaptureUiState())

    /** The route checks the permission each time the screen comes to the front. */
    fun setAllowed(allowed: Boolean) {
        this.allowed.value = allowed
    }

    /**
     * Sets the [accountId] that payments of [source] are recorded in from now on, and records those that
     * were waiting for it.
     *
     * @param onAdded gets the number of entries added, when there are any.
     */
    fun chooseAccount(source: PaymentSourceUi, accountId: String, onAdded: (Int) -> Unit) {
        captureAccounts.choose(source.key, accountId)
        viewModelScope.launch {
            val added = captures.recordWaiting(PaymentSource(source.key, source.label))
            if (added > 0) onAdded(added)
        }
    }

    fun setOwnName(name: String, onAdded: (Int) -> Unit) {
        captureAccounts.setOwnName(name)
        addWaiting(onAdded)
    }

    /** Sets where the owner's own transfers to the eWallet come from. */
    fun chooseOwnBank(accountId: String, onAdded: (Int) -> Unit) {
        captureAccounts.choose(CaptureAccounts.OWN_BANK, accountId)
        addWaiting(onAdded)
    }

    private fun addWaiting(onAdded: (Int) -> Unit) {
        viewModelScope.launch {
            val added = captures.recordWaiting(PaymentSource.Tng)
            if (added > 0) onAdded(added)
        }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as MoneyApplication
                with(app.container) { CaptureViewModel(captureRepository, captureAccounts, paymentRecorder, accountRepository) }
            }
        }
    }
}
