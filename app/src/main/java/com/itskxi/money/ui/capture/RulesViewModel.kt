package com.itskxi.money.ui.capture

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.itskxi.money.MoneyApplication
import com.itskxi.money.data.AccountRepository
import com.itskxi.money.data.CategoryRepository
import com.itskxi.money.data.capture.CaptureAccounts
import com.itskxi.money.data.capture.CaptureApps
import com.itskxi.money.data.capture.CaptureRepository
import com.itskxi.money.data.capture.PaymentRecorder
import com.itskxi.money.data.capture.PaymentSource
import com.itskxi.money.data.capture.accountFor
import com.itskxi.money.domain.BuiltInRule
import com.itskxi.money.domain.CategoryKind
import com.itskxi.money.domain.NoticeAmount
import com.itskxi.money.domain.NoticeReading
import com.itskxi.money.domain.PaymentApp
import com.itskxi.money.domain.PaymentRule
import com.itskxi.money.domain.PaymentRules
import com.itskxi.money.domain.RULE_WORDS_MAX
import com.itskxi.money.domain.RULE_WORDS_MIN
import com.itskxi.money.domain.RuleOutcome
import com.itskxi.money.domain.RuleResult
import com.itskxi.money.domain.WordPlace
import com.itskxi.money.domain.noticeAmount
import com.itskxi.money.domain.ruleWordChoices
import com.itskxi.money.ui.add.AccountOption
import com.itskxi.money.ui.add.CategoryOption
import com.itskxi.money.ui.add.categoryTree
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import java.util.UUID

/** A notification a rule can be made from, word for word. */
data class RuleSampleUi(val id: String, val packageName: String, val title: String, val text: String, val at: LocalDateTime)

/** Everything the Rules page shows. */
data class RulesUiState(
    val loading: Boolean = true,
    val rules: PaymentRules = PaymentRules(),
    /** Notifications of the last week that no rule fits, newest first. */
    val unread: List<RuleSampleUi> = emptyList(),
    /** Apps that are read, by package name and with the name to show. */
    val apps: Map<String, String> = emptyMap(),
    val accounts: List<AccountOption> = emptyList(),
    val expenseCategories: List<CategoryOption> = emptyList(),
    val incomeCategories: List<CategoryOption> = emptyList(),
    /** Shops and people who were paid are noted, so a rule can say where their name is. */
    val notesPayees: Boolean = false,
) {
    /** True when [outcome] names an account that was archived, so its payments wait. */
    fun lacksAccount(outcome: RuleOutcome): Boolean = outcome.accountIds.any { id -> accounts.none { it.id == id } }
}

/**
 * The rule being written.
 *
 * @property id the rule being edited; null for a new one.
 * @property builtIn the built-in rule being changed.
 * @property changed whether [builtIn] was changed before, so it can be put back.
 * @property sample the notification it is made from.
 * @property entryId the ledger entry it is made from.
 */
data class RuleForm(
    val id: String? = null,
    val builtIn: BuiltInRule? = null,
    val changed: Boolean = false,
    val packageName: String = "",
    val words: String = "",
    val outcome: RuleOutcome = RuleOutcome(RuleResult.EXPENSE),
    val name: WordPlace? = null,
    val card: WordPlace? = null,
    val sample: RuleSampleUi? = null,
    val entryId: String? = null,
) {
    /** Null without a [sample] to compare with. */
    val fitsSample: Boolean? get() = sample?.let { PaymentRule("", packageName, words.trim(), outcome).matches(it.packageName, it.title, it.text) }
    val sampleAmount: NoticeAmount? get() = sample?.let { noticeAmount(it.title, it.text) }

    /** Without an amount there is nothing to record, only something to ignore. */
    val lacksAmount: Boolean get() = sample != null && sampleAmount == null && outcome.result != RuleResult.IGNORE
    val wordChoices: List<String> get() = sample?.let { ruleWordChoices(it.title, it.text) }.orEmpty()
    val canSave: Boolean
        get() = outcome.isComplete && !lacksAmount && when {
            builtIn != null -> builtIn.words == null || words.trim().length >= RULE_WORDS_MIN
            else -> packageName.isNotEmpty() && words.trim().length >= RULE_WORDS_MIN && fitsSample != false
        }

    /** Samsung Wallet always names the card, and an account of the rule makes it matter no more. */
    val asksCard: Boolean get() = builtIn == null && outcome.result.isPayment && outcome.accountId == null && PaymentApp.of(packageName) == null

    /** Null when nothing is read, or without a [sample] to read it from. */
    fun found(place: WordPlace?): String? = sample?.let { place?.find(it.title, it.text) }
}

sealed interface RuleEvent {
    /** @property added payments added to the ledger because of it. */
    data class Saved(val added: Int) : RuleEvent
    data object Deleted : RuleEvent

    /** The notification an entry was made from is not kept any more. */
    data object NoMessage : RuleEvent
}

/** State and actions behind the Rules page of Auto-add payments, and behind "Change rule" in an entry's details. */
class RulesViewModel(
    private val captures: CaptureRepository,
    private val captureAccounts: CaptureAccounts,
    private val recorder: PaymentRecorder,
    private val accounts: AccountRepository,
    categories: CategoryRepository,
    private val apps: CaptureApps,
) : ViewModel() {
    private val mutableForm = MutableStateFlow<RuleForm?>(null)

    /** The rule in the open sheet; null while it is closed. */
    val form: StateFlow<RuleForm?> = mutableForm.asStateFlow()

    private val eventChannel = Channel<RuleEvent>(Channel.BUFFERED)
    val events: Flow<RuleEvent> = eventChannel.receiveAsFlow()

    val state: StateFlow<RulesUiState> = combine(
        combine(captures.rules, apps.chosen, captureAccounts.chosen, ::Triple),
        captures.observeUnread(),
        accounts.observeActive(),
        categories.observe(CategoryKind.EXPENSE),
        categories.observe(CategoryKind.INCOME),
    ) { (rules, chosen), unread, accountList, expense, income ->
        RulesUiState(
            loading = false,
            rules = rules,
            unread = unread.map { RuleSampleUi(it.id, it.packageName, it.title, it.text, it.postedAt) },
            apps = chosen.associate { it.packageName to it.label },
            notesPayees = captureAccounts.notesPayees,
            accounts = accountList.map { AccountOption(it.id, it.name, it.currency) },
            expenseCategories = categoryTree(expense),
            incomeCategories = categoryTree(income),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RulesUiState())

    init {
        viewModelScope.launch { captures.deleteOld() }
    }

    fun newRule() {
        mutableForm.value = RuleForm(packageName = state.value.apps.keys.firstOrNull().orEmpty())
    }

    fun edit(rule: PaymentRule) {
        viewModelScope.launch { mutableForm.value = rule.toForm().withoutArchived() }
    }

    fun edit(rule: BuiltInRule) {
        val changed = captures.rules.value.changed[rule]
        val words = captures.rules.value.words[rule]
        viewModelScope.launch {
            // Shows what the app does by itself, so a transfer names its accounts.
            val usual = if (rule == BuiltInRule.TNG_OWN && changed == null) ownTransfer() else RuleOutcome(rule.usual)
            mutableForm.value = RuleForm(builtIn = rule, changed = changed != null || words != null, packageName = rule.app.packageName, words = words ?: rule.words.orEmpty(), outcome = changed ?: usual).withoutArchived()
        }
    }

    /** A rule for a notification that none fits. */
    fun makeFrom(sample: RuleSampleUi) {
        mutableForm.value = RuleForm(packageName = sample.packageName, sample = sample).withFirstWords().let { if (it.lacksAmount) it.copy(outcome = RuleOutcome(RuleResult.IGNORE)) else it }
    }

    /** A rule for the notification an entry was made from; the one that read it, when it is the owner's. */
    fun openEntry(entryId: String) {
        mutableForm.value = null
        viewModelScope.launch {
            val capture = captures.ofEntry(entryId)
            if (capture == null || !apps.reads(capture.packageName)) {
                eventChannel.send(RuleEvent.NoMessage)
                return@launch
            }
            val sample = RuleSampleUi(capture.id, capture.packageName, capture.title, capture.text, capture.postedAt)
            val own = captures.rules.value.ownFor(capture.packageName, capture.title, capture.text)
            val reading = captures.read(capture)
            val outcome = when {
                reading !is NoticeReading.Payment -> RuleOutcome(RuleResult.EXPENSE)
                reading.notice.outcome != null -> reading.notice.outcome
                reading.rule == BuiltInRule.TNG_OWN -> ownTransfer()
                else -> RuleOutcome(reading.rule?.usual ?: RuleResult.EXPENSE)
            }
            mutableForm.value = own?.toForm()?.copy(sample = sample, entryId = entryId)?.withoutArchived()
                ?: RuleForm(packageName = capture.packageName, sample = sample, entryId = entryId, outcome = outcome).withFirstWords()
        }
    }

    fun setApp(packageName: String) = mutableForm.update { it?.copy(packageName = packageName) }

    fun setWords(words: String) = mutableForm.update { it?.copy(words = words.replace('\n', ' ').take(RULE_WORDS_MAX)) }

    /** Changes the kind of entry; a category of the other kind is let go. */
    fun setResult(result: RuleResult) = mutableForm.update { form ->
        if (form == null || form.outcome.result == result) form else form.copy(outcome = form.outcome.copy(result = result, categoryId = null))
    }

    fun setAccount(id: String?) = mutableForm.update { it?.copy(outcome = it.outcome.copy(accountId = id)) }

    fun setToAccount(id: String?) = mutableForm.update { it?.copy(outcome = it.outcome.copy(toAccountId = id)) }

    fun setCategory(id: String?) = mutableForm.update { it?.copy(outcome = it.outcome.copy(categoryId = id)) }

    fun setName(place: WordPlace?) = mutableForm.update { it?.copy(name = place)?.withoutInWords(place) }

    fun setCard(place: WordPlace?) = mutableForm.update { it?.copy(card = place)?.withoutInWords(place) }

    fun close() {
        mutableForm.value = null
    }

    fun save() {
        val form = form.value?.takeIf { it.canSave } ?: return
        close()
        viewModelScope.launch {
            val outcome = form.outcome.tidy()
            val added = if (form.builtIn != null) {
                captures.changeBuiltIn(
                    form.builtIn,
                    outcome.takeUnless { it == RuleOutcome(form.builtIn.usual) },
                    form.words.trim().takeUnless { form.builtIn.words == null || it.equals(form.builtIn.words, ignoreCase = true) },
                )
            } else {
                captures.saveRule(PaymentRule(form.id ?: UUID.randomUUID().toString(), form.packageName, form.words.trim(), outcome, form.name.takeIf { outcome.result.isPayment }, form.card.takeIf { form.asksCard }), form.entryId)
            }
            eventChannel.send(RuleEvent.Saved(added))
        }
    }

    /** Deletes the owner's rule, or puts a built-in one back as it was. */
    fun remove() {
        val form = form.value ?: return
        close()
        viewModelScope.launch {
            if (form.builtIn != null) {
                eventChannel.send(RuleEvent.Saved(captures.changeBuiltIn(form.builtIn, null)))
            } else if (form.id != null) {
                captures.deleteRule(form.id)
                eventChannel.send(RuleEvent.Deleted)
            }
        }
    }

    /** Empties the list of notifications no rule fits. */
    fun clearUnread() {
        viewModelScope.launch { captures.clearUnread() }
    }

    private suspend fun ownTransfer(): RuleOutcome {
        val wallet = accountFor(PaymentSource.Tng, accounts.observeActive().first(), captureAccounts.chosen.value[PaymentSource.Tng.key])?.id
        return RuleOutcome(RuleResult.TRANSFER, wallet?.let { recorder.ownBank(it) }, wallet)
    }

    private fun PaymentRule.toForm() = RuleForm(id = id, packageName = packageName, words = words, outcome = outcome, name = name, card = card)

    /** An account that is gone has to be chosen again, not saved again. */
    private suspend fun RuleForm.withoutArchived(): RuleForm {
        val active = accounts.observeActive().first().map { it.id }
        return copy(outcome = outcome.copy(accountId = outcome.accountId?.takeIf { it in active }, toAccountId = outcome.toAccountId?.takeIf { it in active }))
    }

    /** A name or card differs every time, so the words of the rule must not include it. */
    private fun RuleForm.withoutInWords(place: WordPlace?): RuleForm {
        val value = found(place)?.takeIf { words.contains(it, ignoreCase = true) } ?: return this
        val pieces = words.split(value, ignoreCase = true).map(String::trim).filter { it.length >= RULE_WORDS_MIN }
        return copy(words = pieces.firstOrNull { piece -> piece.none(Char::isDigit) } ?: pieces.firstOrNull() ?: words)
    }

    private fun RuleForm.withFirstWords() = copy(words = wordChoices.firstOrNull().orEmpty())

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as MoneyApplication
                with(app.container) { RulesViewModel(captureRepository, captureAccounts, paymentRecorder, accountRepository, categoryRepository, captureApps) }
            }
        }
    }
}
