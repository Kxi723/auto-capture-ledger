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
import com.itskxi.money.data.capture.PaymentSource
import com.itskxi.money.data.capture.accountFor
import com.itskxi.money.data.capture.notice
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
    /** The eWallet, then every card seen in Samsung Wallet. */
    val sources: List<PaymentSourceUi> = emptyList(),
)

/** State and actions behind the Auto-add payments page, opened from the Me tab. */
class CaptureViewModel(
    private val captures: CaptureRepository,
    private val captureAccounts: CaptureAccounts,
    accounts: AccountRepository,
) : ViewModel() {

    private val allowed = MutableStateFlow(false)

    init {
        viewModelScope.launch { captures.deleteOld() }
    }

    val state: StateFlow<CaptureUiState> = combine(
        captures.observe(),
        allowed,
        accounts.observeActive(),
        captureAccounts.chosen,
    ) { rows, allowed, accountList, chosen ->
        val seen = rows.mapNotNull { row -> row.notice()?.let { it.source to (row.entryId == null) } }
        CaptureUiState(
            loading = false,
            allowed = allowed,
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
        if (source.waiting == 0) return
        viewModelScope.launch {
            val added = captures.recordWaiting(PaymentSource(source.key, source.label))
            if (added > 0) onAdded(added)
        }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as MoneyApplication
                with(app.container) { CaptureViewModel(captureRepository, captureAccounts, accountRepository) }
            }
        }
    }
}
