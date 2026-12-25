package com.itskxi.money.ui.capture

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.itskxi.money.MoneyApplication
import com.itskxi.money.data.capture.CaptureAccounts
import com.itskxi.money.data.capture.CaptureEntity
import com.itskxi.money.data.AccountRepository
import com.itskxi.money.data.capture.CaptureRepository
import com.itskxi.money.data.capture.PaymentSource
import com.itskxi.money.data.capture.RecordResult
import com.itskxi.money.data.capture.accountFor
import com.itskxi.money.data.capture.notice
import com.itskxi.money.data.capture.source
import com.itskxi.money.domain.MYR
import com.itskxi.money.ui.add.AccountOption
import com.itskxi.money.domain.PaymentApp
import com.itskxi.money.domain.maskDigits
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDateTime

/** What the ledger knows about a notification. */
enum class CaptureStatus {
    /** It is in the ledger. */
    InLedger,

    /** A payment that can be added, but is not in the ledger: it came before its account was chosen. */
    CanAdd,

    /** Not a payment, or worded in a way the app does not know. */
    NotRead,
}

/** Something that pays, and the account its payments go to. */
data class PaymentSourceUi(
    val key: String,
    val label: String,
    /** Null when the owner has to choose. */
    val accountId: String?,
)

/** One captured notification. */
data class CaptureUi(
    val id: String,
    val app: PaymentApp,
    val title: String,
    val text: String,
    val postedAt: LocalDateTime,
    val status: CaptureStatus = CaptureStatus.NotRead,
) {
    /** App, title and text with every digit turned into 9; the owner edits out names before sharing. */
    val sample: String
        get() = maskDigits(listOf("[${app.label}]", title, text).filter { it.isNotEmpty() }.joinToString("\n"))
}

/** Everything the Payment notifications screen shows. */
data class CaptureUiState(
    /** True until the first data arrives; show nothing (not the empty state) meanwhile. */
    val loading: Boolean = true,
    /** The owner allowed notification access in the phone's settings. */
    val allowed: Boolean = false,
    /** Newest first. */
    val captures: List<CaptureUi> = emptyList(),
    /** MYR accounts that payments can go to; empty until there is one. */
    val accounts: List<AccountOption> = emptyList(),
    /** The eWallet, then every card seen in Samsung Wallet. */
    val sources: List<PaymentSourceUi> = emptyList(),
)

/** State and actions behind the Payment notifications screen, opened from the Me tab. */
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
        CaptureUiState(
            loading = false,
            allowed = allowed,
            captures = rows.mapNotNull { it.toUi() },
            accounts = accountList.filter { it.currency == MYR }.map { AccountOption(it.id, it.name) },
            sources = (listOf(PaymentSource.Tng) + rows.mapNotNull { it.notice()?.source }).distinctBy { it.key }.map {
                PaymentSourceUi(it.key, it.label, accountFor(it, accountList, chosen[it.key])?.id)
            },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CaptureUiState())

    /** The route checks the permission each time the screen comes to the front. */
    fun setAllowed(allowed: Boolean) {
        this.allowed.value = allowed
    }

    /** Account that payments of a [PaymentSourceUi] are recorded in from now on. */
    fun chooseAccount(sourceKey: String, accountId: String) = captureAccounts.choose(sourceKey, accountId)

    /** Records a [CaptureStatus.CanAdd] notification. */
    fun addToLedger(id: String, onResult: (RecordResult) -> Unit) {
        viewModelScope.launch { captures.record(id)?.let(onResult) }
    }

    fun delete(id: String) {
        viewModelScope.launch { captures.delete(id) }
    }

    fun clear() {
        viewModelScope.launch { captures.clear() }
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

private fun CaptureEntity.toUi(): CaptureUi? = PaymentApp.of(packageName)?.let { app ->
    val status = when {
        entryId != null -> CaptureStatus.InLedger
        notice() != null -> CaptureStatus.CanAdd
        else -> CaptureStatus.NotRead
    }
    CaptureUi(id, app, title, text, postedAt, status)
}
