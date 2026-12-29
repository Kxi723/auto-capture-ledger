package com.itskxi.money.data.importer

import androidx.room.withTransaction
import com.itskxi.money.data.AccountRepository
import com.itskxi.money.data.db.AccountEntity
import com.itskxi.money.data.db.ImportBatch
import com.itskxi.money.data.db.MoneyDatabase
import com.itskxi.money.data.db.PersonEntity
import com.itskxi.money.data.db.TransactionEntity
import com.itskxi.money.data.toBalanceEntry
import com.itskxi.money.domain.ACCOUNT_NAME_MAX
import com.itskxi.money.domain.AccountType
import com.itskxi.money.domain.CategoryKind
import com.itskxi.money.domain.Currencies
import com.itskxi.money.domain.EntrySource
import com.itskxi.money.domain.MealTag
import com.itskxi.money.domain.MmCategoryKey
import com.itskxi.money.domain.MmPlan
import com.itskxi.money.domain.TransactionType
import com.itskxi.money.domain.accountBalances
import com.itskxi.money.domain.planMoneyManagerImport
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.time.Clock
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import java.util.UUID

/** What the owner decided for one account of the file. */
data class AccountChoice(
    /** Existing account to put the entries in, or null to create one with the old name. */
    val targetId: String? = null,
    /** Create it archived: history stays in the ledger, the card is not shown. */
    val archived: Boolean = false,
    /** Real balance today; the import adds an opening balance that makes it right. Null to leave it. */
    val actualSen: Long? = null,
)

/** @property alreadyThere entries skipped because an earlier import brought them in. */
data class ImportResult(val added: Int, val alreadyThere: Int)

/** Imports a Money Manager export (PLAN.md, section 11) and can undo a whole import. */
class MoneyManagerImporter(
    private val database: MoneyDatabase,
    private val clock: Clock,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    private val dao = database.importDao()
    private val accountDao = database.accountDao()

    /** The newest import that can be undone. */
    fun observeLastBatch(): Flow<ImportBatch?> = dao.observeLastBatch()

    /**
     * Reads a file without changing anything.
     *
     * @throws InvalidMoneyManagerFileException when it is not a Money Manager export.
     */
    suspend fun read(input: InputStream): MmPlan = withContext(ioDispatcher) {
        planMoneyManagerImport(MoneyManagerFile.read(input), LocalDateTime.now(clock))
    }

    /**
     * Writes the plan in one database transaction: all of it or nothing.
     *
     * @param accounts choices by account name; accounts without one are created.
     * @param categories category id by old category; missing or unknown ids become "Other".
     */
    suspend fun import(
        plan: MmPlan,
        accounts: Map<String, AccountChoice>,
        categories: Map<MmCategoryKey, String>,
    ): ImportResult = database.withTransaction {
        // Whole seconds, as stored: undo finds what this import created by this exact time.
        val now = LocalDateTime.now(clock).truncatedTo(ChronoUnit.SECONDS)
        val batchId = UUID.randomUUID().toString()
        val known = dao.importedIds().toHashSet()
        val fresh = plan.entries.filter { it.id !in known }

        val used = fresh.flatMapTo(HashSet()) { listOfNotNull(it.account, it.toAccount) }
        val accountIds = HashMap<String, String>()
        var sortOrder = accountDao.maxSortOrder() ?: -1
        // Accounts still in use come first on the Accounts tab.
        for (account in plan.accounts.sortedBy { accounts[it.name]?.archived == true }) {
            val choice = accounts[account.name] ?: AccountChoice()
            val target = choice.targetId
            if (target != null) {
                accountIds[account.name] = target
            } else if (account.name in used) {
                val id = UUID.randomUUID().toString()
                accountDao.upsert(
                    AccountEntity(
                        id = id,
                        name = account.name.take(ACCOUNT_NAME_MAX),
                        type = guessAccountType(account.name),
                        currency = Currencies.home,
                        skinKey = "bank",
                        sortOrder = ++sortOrder,
                        archived = choice.archived,
                        createdAt = now,
                        updatedAt = now,
                    ),
                )
                accountIds[account.name] = id
            }
        }

        val personIds = dao.persons().associateTo(HashMap()) { it.name.lowercase() to it.id }
        for (name in fresh.mapNotNull { it.person }.distinctBy { it.lowercase() }) {
            if (name.lowercase() in personIds) continue
            val id = UUID.randomUUID().toString()
            database.personDao().upsert(PersonEntity(id = id, name = name, createdAt = now, updatedAt = now))
            personIds[name.lowercase()] = id
        }

        val categoryIds = dao.categoryIds().toHashSet()
        val rows = fresh.mapNotNull { entry ->
            val from = accountIds.getValue(entry.account)
            val to = entry.toAccount?.let(accountIds::getValue)
            // Two old accounts put into the same new one: moving money between them changes nothing.
            if (to == from) return@mapNotNull null
            val categoryId = entry.category?.let { key ->
                categories[key]?.takeIf { it in categoryIds }
                    ?: if (key.kind == CategoryKind.EXPENSE) "expense.other" else "income.other"
            }
            val isFood = categoryId == FOOD || categoryId?.startsWith("$FOOD.") == true
            TransactionEntity(
                id = entry.id,
                type = entry.type,
                occurredAt = entry.at,
                accountId = from,
                toAccountId = to,
                categoryId = categoryId,
                personId = entry.person?.let { personIds.getValue(it.lowercase()) },
                amountSen = entry.amountSen,
                note = entry.note,
                mealTag = if (isFood) MealTag.forTime(entry.at.toLocalTime()) else null,
                source = EntrySource.IMPORT,
                importBatchId = batchId,
                createdAt = now,
                updatedAt = now,
            )
        }
        dao.upsertAll(rows)

        val balances = accountBalances(database.transactionDao().allActive().map { it.toBalanceEntry() })
        val actual = LinkedHashMap<String, Long>()
        accounts.forEach { (name, choice) ->
            val id = accountIds[name]
            if (id != null && choice.actualSen != null) actual[id] = choice.actualSen
        }
        val openings = actual.mapNotNull { (id, actualSen) ->
            val difference = Math.subtractExact(actualSen, balances[id] ?: 0L)
            if (difference == 0L) return@mapNotNull null
            val first = rows.filter { it.accountId == id || it.toAccountId == id }.minOfOrNull { it.occurredAt }
            TransactionEntity(
                id = UUID.randomUUID().toString(),
                type = if (difference > 0) TransactionType.ADJUST_UP else TransactionType.ADJUST_DOWN,
                occurredAt = first?.minusSeconds(1) ?: now,
                accountId = id,
                amountSen = Math.abs(difference),
                note = AccountRepository.OPENING_BALANCE_NOTE,
                source = EntrySource.IMPORT,
                importBatchId = batchId,
                createdAt = now,
                updatedAt = now,
            )
        }
        dao.upsertAll(openings)
        ImportResult(added = rows.size, alreadyThere = plan.entries.size - fresh.size)
    }

    /**
     * Removes everything an import brought in, edits included. Accounts and people it created go
     * too, unless other entries use them.
     *
     * @return how many entries were removed.
     */
    suspend fun undo(batchId: String): Int = database.withTransaction {
        val createdAt = dao.batchCreatedAt(batchId) ?: return@withTransaction 0
        val now = LocalDateTime.now(clock)
        val removed = dao.removeBatch(batchId, now)
        dao.removeUnusedAccounts(createdAt, now)
        dao.removeUnusedPersons(createdAt, now)
        removed
    }

    private companion object {
        const val FOOD = "expense.food"
    }
}

/** A first guess from the name; the type is not shown on the card. */
internal fun guessAccountType(name: String): AccountType {
    val text = name.lowercase()
    return when {
        "wallet" in text || "grab" in text || "boost" in text -> AccountType.EWALLET
        "cash" in text || "现金" in text || "現金" in text -> AccountType.CASH
        "gold" in text || "invest" in text -> AccountType.INVESTMENT
        "card" in text -> AccountType.TRANSIT_CARD
        else -> AccountType.BANK
    }
}
