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
import com.itskxi.money.domain.CategoryKind
import com.itskxi.money.domain.NoticeAmount
import com.itskxi.money.domain.NoticeReading
import com.itskxi.money.domain.PaymentRule
import com.itskxi.money.domain.PaymentRules
import com.itskxi.money.domain.RULE_WORDS_MAX
import com.itskxi.money.domain.RuleOutcome
import com.itskxi.money.domain.RuleResult
import com.itskxi.money.domain.WordPlace
import com.itskxi.money.domain.likelyRuleWords
import com.itskxi.money.domain.noticeAmount
import com.itskxi.money.domain.ruleWordChoices
import com.itskxi.money.domain.ruleWordsFit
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
) {
    /** True when [outcome] names an account that was archived, so its payments wait. */
    fun lacksAccount(outcome: RuleOutcome): Boolean = outcome.accountIds.any { id -> accounts.none { it.id == id } }
}

/**
 * The rule being written.
 *
 * @property id the rule being edited; null for a new one.
 * @property every it is for every notification with an amount, so [words] do not matter.
 * @property sample the notification it is made from.
 * @property entryId the ledger entry it is made from.
 */
data class RuleForm(
    val id: String? = null,
    val packageName: String = "",
    val words: String = "",
    val every: Boolean = false,
    val outcome: RuleOutcome = RuleOutcome(RuleResult.EXPENSE),
    val name: WordPlace? = null,
    val card: WordPlace? = null,
    val sample: RuleSampleUi? = null,
    val entryId: String? = null,
) {
    private val ruleWords: String get() = if (every) "" else words.trim()

    /** Null without a [sample] to compare with. */
    val fitsSample: Boolean? get() = sample?.let { fits(it) }

    fun fits(sample: RuleSampleUi): Boolean = (every || ruleWordsFit(words)) && toRule("").matches(sample.packageName, sample.title, sample.text)

    val sampleAmount: NoticeAmount? get() = sample?.let { noticeAmount(it.title, it.text) }

    /** They are long enough, but not in the [sample]. */
    val wrongWords: Boolean get() = ruleWordsFit(words) && !lacksAmount && fitsSample == false

    /** Without an amount there is nothing to record, only something to ignore. */
    val lacksAmount: Boolean get() = sample != null && sampleAmount == null && outcome.result != RuleResult.IGNORE
    val wordChoices: List<String> get() = sample?.let { ruleWordChoices(it.title, it.text) }.orEmpty()
    val canSave: Boolean
        get() = outcome.isComplete && !lacksAmount && packageName.isNotEmpty() && (every || ruleWordsFit(words)) && fitsSample != false

    /** An account of the rule makes the card matter no more. */
    val asksCard: Boolean get() = outcome.result.isPayment && outcome.accountId == null

    fun toRule(newId: String) = PaymentRule(id ?: newId, packageName, ruleWords, outcome.tidy(), name.takeIf { outcome.result.isPayment }, card.takeIf { asksCard })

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

    /** Opens a rule of the list. */
    fun edit(rule: PaymentRule) {
        viewModelScope.launch {
            // With a notification it reads, names and cards can be pointed out in it.
            val sample = captures.sampleOf(rule)?.let { RuleSampleUi(it.id, it.packageName, it.title, it.text, it.postedAt) }
            mutableForm.value = rule.toForm().copy(sample = sample).withoutArchived()
        }
    }

    /** A rule for a notification that none fits. */
    fun makeFrom(sample: RuleSampleUi) {
        mutableForm.value = RuleForm(packageName = sample.packageName, sample = sample).withFirstWords(state.value.unread).let { if (it.lacksAmount) it.copy(outcome = RuleOutcome(RuleResult.IGNORE)) else it }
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
            mutableForm.value = own?.toForm()?.copy(sample = sample, entryId = entryId)?.withoutArchived()
                ?: RuleForm(packageName = capture.packageName, sample = sample, entryId = entryId).withFirstWords(state.value.unread)
        }
    }

    /** A second rule beside the one that made the entry, for messages like this one only, such as those of one shop. */
    fun separate() = mutableForm.update { form ->
        form?.copy(id = null, every = false, words = form.wordChoices.firstOrNull { it != form.words && !form.words.contains(it, ignoreCase = true) }.orEmpty())
    }

    fun setEvery(every: Boolean) = mutableForm.update { it?.copy(every = every) }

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
            val added = captures.saveRule(form.toRule(UUID.randomUUID().toString()), form.entryId)
            eventChannel.send(RuleEvent.Saved(added))
        }
    }

    /** Saves the rule and puts it on top of the list. */
    fun putFirst() {
        val form = form.value?.takeIf { it.canSave } ?: return
        val id = form.id ?: return
        close()
        viewModelScope.launch {
            val added = captures.saveRule(form.toRule(id))
            eventChannel.send(RuleEvent.Saved(added + captures.putRuleFirst(id)))
        }
    }

    /** Deletes the rule. */
    fun remove() {
        val id = form.value?.id ?: return
        close()
        viewModelScope.launch {
            captures.deleteRule(id)
            eventChannel.send(RuleEvent.Deleted)
        }
    }

    /** Empties the list of notifications no rule fits. */
    fun clearUnread() {
        viewModelScope.launch { captures.clearUnread() }
    }

    private fun PaymentRule.toForm() = RuleForm(id = id, packageName = packageName, words = words, every = words.isBlank(), outcome = outcome, name = name, card = card)

    /** An account that is gone has to be chosen again, not saved again. */
    private suspend fun RuleForm.withoutArchived(): RuleForm {
        val active = accounts.observeActive().first().map { it.id }
        return copy(outcome = outcome.copy(accountId = outcome.accountId?.takeIf { it in active }, toAccountId = outcome.toAccountId?.takeIf { it in active }))
    }

    /** A name or card differs every time, so the words of the rule must not include it. */
    private fun RuleForm.withoutInWords(place: WordPlace?): RuleForm {
        val value = found(place)?.takeIf { words.contains(it, ignoreCase = true) } ?: return this
        val pieces = words.split(value, ignoreCase = true).map(String::trim).filter { ruleWordsFit(it) }
        return copy(words = pieces.firstOrNull { piece -> piece.none(Char::isDigit) } ?: pieces.firstOrNull() ?: words)
    }

    private fun RuleForm.withFirstWords(unread: List<RuleSampleUi>) = copy(
        words = sample?.let { now -> likelyRuleWords(now.title, now.text, unread.filter { it.packageName == packageName && it.id != now.id }.map { it.title to it.text }) }.orEmpty(),
    )

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as MoneyApplication
                with(app.container) { RulesViewModel(captureRepository, captureAccounts, accountRepository, categoryRepository, captureApps) }
            }
        }
    }
}
