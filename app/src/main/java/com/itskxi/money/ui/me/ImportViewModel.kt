package com.itskxi.money.ui.me

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.itskxi.money.MoneyApplication
import com.itskxi.money.data.AccountRepository
import com.itskxi.money.data.CategoryRepository
import com.itskxi.money.data.db.CategoryEntity
import com.itskxi.money.data.db.ImportBatch
import com.itskxi.money.data.importer.AccountChoice
import com.itskxi.money.data.importer.InvalidMoneyManagerFileException
import com.itskxi.money.data.importer.MoneyManagerImporter
import com.itskxi.money.domain.CategoryKind
import com.itskxi.money.domain.MmAccount
import com.itskxi.money.domain.MmCategory
import com.itskxi.money.domain.MmCategoryKey
import com.itskxi.money.domain.MmPlan
import com.itskxi.money.domain.parseAmountSen
import com.itskxi.money.domain.suggestCategory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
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
import kotlinx.coroutines.withContext
import java.io.IOException
import java.io.InputStream

/** Pages of the import, in order. */
enum class ImportStep { Overview, Accounts, Categories }

/** An account the owner can put old entries into. */
data class ImportTarget(val id: String, val name: String)

data class ImportAccountRow(
    val account: MmAccount,
    /** Existing account, or null for a new one with the old name. */
    val target: ImportTarget? = null,
    /** Create it archived. Only for new accounts. */
    val archived: Boolean = false,
    /** Real balance today as typed; empty to leave the balance as it adds up. */
    val balanceText: String = "",
) {
    val balanceInvalid: Boolean get() = balanceText.isNotBlank() && parseAmountSen(balanceText) == null
}

data class ImportCategoryRow(
    val category: MmCategory,
    val categoryId: String,
    /** True while the suggestion is only a guess the owner has not looked at. */
    val needsCheck: Boolean,
)

/** An import being prepared. Nothing is written until the owner presses Import. */
data class ImportSession(
    val plan: MmPlan,
    val step: ImportStep = ImportStep.Overview,
    val accounts: List<ImportAccountRow>,
    val categories: List<ImportCategoryRow>,
    val targets: List<ImportTarget>,
    /** The app's categories, for names and the picker. */
    val choices: List<CategoryEntity>,
) {
    val canContinue: Boolean get() = step != ImportStep.Accounts || accounts.none { it.balanceInvalid }
}

data class ImportUiState(
    val busy: Boolean = false,
    /** The newest import, which can be undone; null when there is none. */
    val lastImport: ImportBatch? = null,
    val session: ImportSession? = null,
)

/** One-off results to show in a snackbar. */
sealed interface ImportMessage {
    data class Imported(val added: Int, val alreadyThere: Int) : ImportMessage
    data class Undone(val entries: Int) : ImportMessage
    data object NotAnExport : ImportMessage
    data class Failed(val detail: String?) : ImportMessage
}

/** State and actions behind Me, Import from Money Manager. */
class ImportViewModel(
    private val importer: MoneyManagerImporter,
    private val accounts: AccountRepository,
    private val categories: CategoryRepository,
) : ViewModel() {

    private val busy = MutableStateFlow(false)
    private val session = MutableStateFlow<ImportSession?>(null)
    private val messageChannel = Channel<ImportMessage>(Channel.BUFFERED)

    /** Results of the actions below, each delivered once. */
    val messages: Flow<ImportMessage> = messageChannel.receiveAsFlow()

    val state: StateFlow<ImportUiState> = combine(busy, importer.observeLastBatch(), session, ::ImportUiState)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ImportUiState())

    /** Reads the picked file and opens the preview. [source] can fail. */
    fun open(source: () -> InputStream?) = work {
        val input = withContext(Dispatchers.IO) { source() } ?: throw IOException()
        val plan = input.use { importer.read(it) }
        val targets = accounts.observeActive().first().map { ImportTarget(it.id, it.name) }
        val newest = plan.to
        session.value = ImportSession(
            plan = plan,
            accounts = plan.accounts.map { account ->
                val same = targets.firstOrNull { it.name.trim().equals(account.name, ignoreCase = true) }
                ImportAccountRow(
                    account = account,
                    target = same,
                    // Not used for a year: keep the history, leave the card off the Accounts tab.
                    archived = same == null && newest != null && account.last < newest.minusYears(1),
                )
            },
            categories = plan.categories.map { category ->
                val guess = suggestCategory(category.key)
                ImportCategoryRow(category, guess.categoryId, needsCheck = !guess.sure)
            }.sortedByDescending { it.needsCheck },
            targets = targets,
            choices = CategoryKind.entries.flatMap { categories.observe(it).first() },
        )
    }

    fun next() = edit { it.copy(step = ImportStep.entries.getOrElse(it.step.ordinal + 1) { _ -> it.step }) }

    /** Previous page, or closes the import on the first one. */
    fun back() {
        if (busy.value) return
        session.update { current ->
            current?.takeIf { it.step != ImportStep.Overview }
                ?.let { it.copy(step = ImportStep.entries[it.step.ordinal - 1]) }
        }
    }

    fun setTarget(accountName: String, target: ImportTarget?) =
        editAccount(accountName) { it.copy(target = target, archived = it.archived && target == null) }

    fun setArchived(accountName: String, archived: Boolean) = editAccount(accountName) { it.copy(archived = archived) }

    fun setBalance(accountName: String, text: String) = editAccount(accountName) { it.copy(balanceText = text) }

    fun setCategory(key: MmCategoryKey, categoryId: String) = edit { current ->
        current.copy(
            categories = current.categories.map {
                if (it.category.key == key) it.copy(categoryId = categoryId, needsCheck = false) else it
            },
        )
    }

    /** Writes the import. */
    fun confirm() {
        val current = session.value ?: return
        if (current.accounts.any { it.balanceInvalid }) return
        work {
            val result = importer.import(
                plan = current.plan,
                accounts = current.accounts.associate { row ->
                    row.account.name to AccountChoice(
                        targetId = row.target?.id,
                        archived = row.archived,
                        actualSen = parseAmountSen(row.balanceText).takeUnless { row.archived },
                    )
                },
                categories = current.categories.associate { it.category.key to it.categoryId },
            )
            session.value = null
            messageChannel.send(ImportMessage.Imported(result.added, result.alreadyThere))
        }
    }

    /** Removes everything the newest import brought in. */
    fun undoLast() {
        val batch = state.value.lastImport ?: return
        work { messageChannel.send(ImportMessage.Undone(importer.undo(batch.batchId))) }
    }

    private fun editAccount(name: String, change: (ImportAccountRow) -> ImportAccountRow) = edit { current ->
        current.copy(accounts = current.accounts.map { if (it.account.name == name) change(it) else it })
    }

    private fun edit(change: (ImportSession) -> ImportSession) {
        if (!busy.value) session.update { it?.let(change) }
    }

    private fun work(action: suspend () -> Unit) {
        if (!busy.compareAndSet(expect = false, update = true)) return
        viewModelScope.launch {
            try {
                action()
            } catch (e: CancellationException) {
                throw e
            } catch (_: InvalidMoneyManagerFileException) {
                messageChannel.send(ImportMessage.NotAnExport)
            } catch (e: Exception) {
                messageChannel.send(ImportMessage.Failed(e.message ?: e.javaClass.simpleName))
            } finally {
                busy.value = false
            }
        }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as MoneyApplication
                with(app.container) { ImportViewModel(moneyManagerImporter, accountRepository, categoryRepository) }
            }
        }
    }
}
