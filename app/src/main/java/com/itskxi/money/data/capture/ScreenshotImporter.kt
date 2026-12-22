package com.itskxi.money.data.capture

import android.content.SharedPreferences
import android.net.Uri
import androidx.core.content.edit
import androidx.room.withTransaction
import com.itskxi.money.data.TransactionRepository
import com.itskxi.money.data.db.AccountEntity
import com.itskxi.money.data.db.MoneyDatabase
import com.itskxi.money.domain.ENTRY_NOTE_MAX
import com.itskxi.money.domain.EntryDraft
import com.itskxi.money.domain.EntrySource
import com.itskxi.money.domain.MYR
import com.itskxi.money.domain.TngReceipt
import com.itskxi.money.domain.TngResult
import com.itskxi.money.domain.TransactionType
import com.itskxi.money.domain.readTngDetails
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first

/** What became of one shared screenshot. */
sealed interface ScreenshotResult {
    /** @property maybeTwice a similar entry was already there, so the owner should look before confirming. */
    data class Added(val amountSen: Long, val maybeTwice: Boolean) : ScreenshotResult

    /** This very payment was shared before. */
    data object AlreadyThere : ScreenshotResult

    /** The owner has to choose the TnG account first. */
    data object NoAccount : ScreenshotResult
    data object OtherKind : ScreenshotResult
    data object NotSuccessful : ScreenshotResult
    data object Unreadable : ScreenshotResult
}

/** Turns screenshots of the eWallet's Details page into entries waiting for confirmation. */
class ScreenshotImporter(
    private val database: MoneyDatabase,
    private val transactions: TransactionRepository,
    private val text: TextFinder,
    private val prefs: SharedPreferences,
) {
    private val chosen = MutableStateFlow(prefs.getString(KEY_TNG_ACCOUNT, null))

    /** Account the owner chose for TnG payments, or null to go by the name. See [tngAccount]. */
    val chosenAccountId: StateFlow<String?> = chosen.asStateFlow()

    fun chooseAccount(accountId: String) {
        prefs.edit { putString(KEY_TNG_ACCOUNT, accountId) }
        chosen.value = accountId
    }

    suspend fun import(picture: Uri): ScreenshotResult {
        val lines = try {
            text.find(picture)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return ScreenshotResult.Unreadable
        }
        return when (val result = readTngDetails(lines)) {
            is TngResult.Payment -> save(result.receipt)
            TngResult.OtherKind -> ScreenshotResult.OtherKind
            TngResult.NotSuccessful -> ScreenshotResult.NotSuccessful
            TngResult.Unreadable -> ScreenshotResult.Unreadable
        }
    }

    private suspend fun save(receipt: TngReceipt): ScreenshotResult = database.withTransaction {
        val account = tngAccount(database.accountDao().observeActive().first(), chosen.value)
            ?: return@withTransaction ScreenshotResult.NoAccount
        val id = "tng-${receipt.transactionNo}"
        if (transactions.byId(id) != null) return@withTransaction ScreenshotResult.AlreadyThere
        val dao = database.transactionDao()
        val maybeTwice = dao.countSimilar(
            account.id, receipt.amountSen,
            receipt.paidAt.minusMinutes(SIMILAR_MINUTES), receipt.paidAt.plusMinutes(SIMILAR_MINUTES),
        ) > 0
        val merchant = receipt.merchant.take(ENTRY_NOTE_MAX)
        transactions.addPending(
            id = id,
            draft = EntryDraft(
                type = TransactionType.EXPENSE,
                amountSen = receipt.amountSen,
                // The same shop goes where the owner put it last time.
                categoryId = merchant.takeIf { it.isNotEmpty() }?.let { dao.lastCategoryForNote(it) } ?: OTHER,
                accountId = account.id,
                occurredAt = receipt.paidAt,
                note = merchant,
            ),
            source = EntrySource.SCREENSHOT,
        )
        ScreenshotResult.Added(receipt.amountSen, maybeTwice)
    }

    companion object {
        const val FILE_NAME = "capture_settings"
        private const val KEY_TNG_ACCOUNT = "tng_account"
        private const val OTHER = "expense.other"

        /** An entry typed by hand is rarely timed to the minute. */
        private const val SIMILAR_MINUTES = 180L
    }
}

private val TNG_NAMES = Regex("""\btng\b|touch\s*['\u2019]?\s*n\s*['\u2019]?\s*go""", RegexOption.IGNORE_CASE)

/**
 * The account TnG payments come from: the [chosenId], or else the only MYR account whose name says TnG.
 * Null when the owner has to choose.
 */
fun tngAccount(accounts: List<AccountEntity>, chosenId: String?): AccountEntity? {
    val usable = accounts.filter { it.currency == MYR }
    return usable.firstOrNull { it.id == chosenId } ?: usable.filter { TNG_NAMES.containsMatchIn(it.name) }.singleOrNull()
}
