package com.itskxi.money.ui.capture

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.itskxi.money.MoneyApplication
import com.itskxi.money.data.AccountRepository
import com.itskxi.money.data.capture.CaptureAccounts
import com.itskxi.money.data.capture.CaptureApp
import com.itskxi.money.data.capture.CaptureApps
import com.itskxi.money.data.capture.CaptureRepository
import com.itskxi.money.data.capture.PaymentRecorder
import com.itskxi.money.data.capture.PaymentSource
import com.itskxi.money.data.capture.accountFor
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
    /** Accounts that payments can go to; empty until there is one. */
    val accounts: List<AccountOption> = emptyList(),
    /** The owner's name as banks write it, or empty. */
    val ownName: String = "",
    /** Account the owner's own transfers come from; null when it has to be chosen. */
    val ownBankId: String? = null,
    /** The chosen apps, then every card seen in one of them. */
    val sources: List<PaymentSourceUi> = emptyList(),
    /** Apps that are read. */
    val apps: List<CaptureApp> = emptyList(),
    /** Shops and people who were paid are noted too. */
    val notesPayees: Boolean = false,
    /** A notification asks to confirm each payment right after it. */
    val asksAfterPaying: Boolean = true,
    /** Without one nothing is added. */
    val hasRules: Boolean = false,
    /** Notifications of the last week that no rule fits. */
    val unread: Int = 0,
    /** A rule names an archived account, so its payments wait. */
    val ruleLacksAccount: Boolean = false,
)

/** State and actions behind the Auto-add payments page, opened from the Me tab. */
class CaptureViewModel(
    private val captures: CaptureRepository,
    private val captureAccounts: CaptureAccounts,
    private val recorder: PaymentRecorder,
    accounts: AccountRepository,
    private val captureApps: CaptureApps,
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
        combine(captureAccounts.chosen, combine(captures.rules, captureApps.chosen, ::Pair), captures.observeUnread(), ::Triple),
    ) { rows, allowed, accountList, (chosen, rulesAndApps, unread) ->
        val (rules, apps) = rulesAndApps
        // A rule that names its accounts needs none from here.
        val seen = rows.mapNotNull { row -> captures.notice(row)?.takeIf { it.outcome.accountIds.isEmpty() }?.let { captures.source(row, it) to (row.entryId == null) } }
        // Where every rule of an app reads the card or names an account, the app itself pays for nothing.
        val payers = apps.filter { app ->
            val adding = rules.own.filter { it.packageName == app.packageName && it.outcome.result.isPayment }
            adding.isEmpty() || adding.any { it.card == null && it.outcome.accountId == null }
        }.map { PaymentSource.app(it) }
        val sources = (payers + seen.map { it.first }).distinctBy { it.key }.map { source ->
            val account = accountFor(source, accountList, chosen[source.key])?.id
            val waiting = if (account != null) 0 else seen.count { (from, open) -> open && from.key == source.key }
            PaymentSourceUi(source.key, source.label, account, waiting)
        }
        CaptureUiState(
            loading = false,
            notesPayees = captureAccounts.notesPayees,
            asksAfterPaying = captureAccounts.asksAfterPaying,
            allowed = allowed,
            unread = unread.size,
            ruleLacksAccount = rules.own.any { rule -> rule.outcome.accountIds.any { id -> accountList.none { it.id == id } } },
            hasRules = rules.own.isNotEmpty(),
            apps = apps,
            ownName = chosen[CaptureAccounts.OWN_NAME].orEmpty(),
            ownBankId = chosen[CaptureAccounts.OWN_BANK]?.takeIf { id -> accountList.any { it.id == id } } ?: sources.firstNotNullOfOrNull { source -> source.accountId?.let { recorder.ownBank(it) } },
            accounts = accountList.map { AccountOption(it.id, it.name, it.currency) },
            sources = sources,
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

    /** Starts reading an app. @return the source to choose an account for. */
    fun addApp(app: CaptureApp): String {
        captureApps.add(app)
        return PaymentSource.app(app).key
    }

    fun setAsksAfterPaying(on: Boolean) = captureAccounts.setAsksAfterPaying(on)

    fun setNotesPayees(on: Boolean) = captureAccounts.setNotesPayees(on)

    /** Stops reading it; its rules go too. */
    fun removeApp(packageName: String) {
        viewModelScope.launch { captures.removeApp(packageName) }
    }

    fun setOwnName(name: String, onAdded: (Int) -> Unit) {
        captureAccounts.setOwnName(name)
        addWaiting(onAdded)
    }

    /** Sets where the owner's own transfers come from. */
    fun chooseOwnBank(accountId: String, onAdded: (Int) -> Unit) {
        captureAccounts.choose(CaptureAccounts.OWN_BANK, accountId)
        addWaiting(onAdded)
    }

    private fun addWaiting(onAdded: (Int) -> Unit) {
        viewModelScope.launch {
            val added = captures.recordWaiting()
            if (added > 0) onAdded(added)
        }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as MoneyApplication
                with(app.container) { CaptureViewModel(captureRepository, captureAccounts, paymentRecorder, accountRepository, captureApps) }
            }
        }
    }
}
