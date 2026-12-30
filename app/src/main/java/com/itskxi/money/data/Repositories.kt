package com.itskxi.money.data

import androidx.room.withTransaction
import com.itskxi.money.data.db.AccountEntity
import com.itskxi.money.data.db.CategoryEntity
import com.itskxi.money.data.db.MoneyDatabase
import com.itskxi.money.data.db.TransactionEntity
import com.itskxi.money.domain.ADD_SHEET_TYPES
import com.itskxi.money.domain.AccountDraft
import com.itskxi.money.domain.AccountFlow
import com.itskxi.money.domain.BalanceEntry
import com.itskxi.money.domain.CategoryKind
import com.itskxi.money.domain.Currencies
import com.itskxi.money.domain.DefaultCategories
import com.itskxi.money.domain.EntryAmounts
import com.itskxi.money.domain.EntryDraft
import com.itskxi.money.domain.EntrySource
import com.itskxi.money.domain.HABIT_DAYS
import com.itskxi.money.domain.MealTag
import com.itskxi.money.domain.PastEntry
import com.itskxi.money.domain.TransactionStatus
import com.itskxi.money.domain.TransactionType
import com.itskxi.money.domain.TransferShortcut
import com.itskxi.money.domain.accountBalances
import com.itskxi.money.domain.accountFlows
import com.itskxi.money.domain.amounts
import com.itskxi.money.domain.cleanCategoryName
import com.itskxi.money.domain.convertMoney
import com.itskxi.money.domain.frequentTransfers
import com.itskxi.money.domain.normalized
import com.itskxi.money.domain.problems
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Clock
import java.time.LocalDateTime
import java.time.YearMonth
import java.util.UUID

/** Categories: the one-time seeding of the built-in set, and the owner's own changes to it. */
class CategoryRepository(private val database: MoneyDatabase, private val clock: Clock) {
    private val dao = database.categoryDao()

    /**
     * Categories of [kind] in order. Archived ones are left out unless asked for: choosing needs only
     * the active ones, but showing old entries needs all of them.
     */
    fun observe(kind: CategoryKind, includeArchived: Boolean = false): Flow<List<CategoryEntity>> =
        if (includeArchived) dao.observeAllByKind(kind) else dao.observeByKind(kind)

    /** Result of [add] and [update]. */
    enum class SaveResult { Saved, NameTaken, Invalid }

    /**
     * Adds a category at the end of its list.
     *
     * @param parentId top-level category it goes under, or null for a top-level one.
     * @param iconKey used for top-level categories; subcategories take their parent's.
     */
    suspend fun add(kind: CategoryKind, parentId: String?, name: String, iconKey: String): SaveResult =
        database.withTransaction {
            val clean = cleanCategoryName(name) ?: return@withTransaction SaveResult.Invalid
            val parent = parentId?.let { dao.byId(it) ?: return@withTransaction SaveResult.Invalid }
            if (dao.byName(kind, parentId, clean) != null) return@withTransaction SaveResult.NameTaken
            val now = LocalDateTime.now(clock)
            dao.upsert(
                CategoryEntity(
                    id = UUID.randomUUID().toString(),
                    kind = kind,
                    parentId = parentId,
                    name = clean,
                    iconKey = parent?.iconKey ?: iconKey,
                    sortOrder = (dao.maxSortOrder() ?: -1) + 1,
                    createdAt = now,
                    updatedAt = now,
                ),
            )
            SaveResult.Saved
        }

    /** Changes a category's name, and for a top-level one the icon it shares with its subcategories. */
    suspend fun update(id: String, name: String, iconKey: String): SaveResult = database.withTransaction {
        val clean = cleanCategoryName(name) ?: return@withTransaction SaveResult.Invalid
        val current = dao.byId(id) ?: return@withTransaction SaveResult.Invalid
        val other = dao.byName(current.kind, current.parentId, clean)
        if (other != null && other.id != id) return@withTransaction SaveResult.NameTaken
        val now = LocalDateTime.now(clock)
        val icon = if (current.parentId == null) iconKey else current.iconKey
        dao.upsert(current.copy(name = clean, iconKey = icon, updatedAt = now))
        if (current.parentId == null && icon != current.iconKey) dao.setChildIcons(id, icon, now)
        SaveResult.Saved
    }

    /** Hides a category from choosing, or brings it back; entries that use it are not touched. */
    suspend fun setArchived(id: String, archived: Boolean): Boolean = dao.setArchived(id, archived, LocalDateTime.now(clock)) > 0

    /** What [merge] did, so that [undoMerge] can take exactly that back. */
    data class Merge(val fromId: String, val intoId: String, val entryIds: List<String>, val ruleIds: List<String>)

    /**
     * Moves every entry and repeating entry of one subcategory to another of the same group, and removes the
     * emptied one.
     *
     * @return null when the two do not stand side by side or one is gone; nothing changes then.
     */
    suspend fun merge(fromId: String, intoId: String): Merge? = database.withTransaction {
        val from = dao.byId(fromId)?.takeIf { it.deletedAt == null && it.parentId != null } ?: return@withTransaction null
        val into = dao.byId(intoId)?.takeIf { it.deletedAt == null && !it.archived } ?: return@withTransaction null
        if (from.id == into.id || from.parentId != into.parentId) return@withTransaction null
        val now = LocalDateTime.now(clock)
        val merge = Merge(fromId, intoId, dao.entriesOf(fromId), dao.rulesOf(fromId))
        move(merge, fromId, intoId, now)
        dao.setDeleted(fromId, now, now)
        merge
    }

    /** Gives back what [merge] moved, unless it was put elsewhere since. */
    suspend fun undoMerge(merge: Merge) = database.withTransaction {
        val now = LocalDateTime.now(clock)
        dao.setDeleted(merge.fromId, null, now)
        move(merge, merge.intoId, merge.fromId, now)
    }

    private suspend fun move(merge: Merge, fromId: String, intoId: String, now: LocalDateTime) {
        // SQLite takes only so many values in one statement.
        merge.entryIds.chunked(500).forEach { dao.moveEntries(it, fromId, intoId, now) }
        merge.ruleIds.chunked(500).forEach { dao.moveRules(it, fromId, intoId, now) }
    }

    /**
     * Puts the categories in the order of [ids]. They trade the places they already hold, so every other
     * category stays where it is.
     */
    suspend fun reorder(ids: List<String>) = database.withTransaction {
        val now = LocalDateTime.now(clock)
        val places = ids.mapNotNull { dao.byId(it)?.sortOrder }.sorted()
        if (places.size == ids.size) ids.zip(places).forEach { (id, place) -> dao.setSortOrder(id, place, now) }
    }

    /**
     * Inserts docs/CATEGORIES.md v1.0 on first launch. Does nothing once any category exists,
     * so the owner's renames and additions are never overwritten.
     *
     * @return true when the defaults were inserted.
     */
    suspend fun seedDefaultsIfEmpty(): Boolean = database.withTransaction {
        if (dao.count() > 0) return@withTransaction false
        val now = LocalDateTime.now(clock)
        dao.insertAll(
            DefaultCategories.all.mapIndexed { index, category ->
                CategoryEntity(
                    id = category.code,
                    kind = category.kind,
                    parentId = category.parentCode,
                    code = category.code,
                    name = category.name,
                    iconKey = category.iconKey,
                    sortOrder = index,
                    createdAt = now,
                    updatedAt = now,
                )
            },
        )
        true
    }
}

/** Accounts, their balances and balance corrections. */
class AccountRepository(private val database: MoneyDatabase, private val clock: Clock) {
    private val dao = database.accountDao()
    private val transactions = database.transactionDao()

    /** Accounts shown on the card wheel (not archived, not deleted), in sortOrder. */
    fun observeActive(): Flow<List<AccountEntity>> = dao.observeActive()

    suspend fun byId(id: String): AccountEntity? = dao.byId(id)

    /** Every non-deleted account, archived ones included, for showing names in the ledger. */
    fun observeAll(): Flow<List<AccountEntity>> = dao.observeAll()

    suspend fun save(account: AccountEntity) = dao.upsert(account)

    /**
     * Current balance of every account in sen. Pending entries are included by default
     * (owner's decision, PLAN.md section 16).
     */
    suspend fun balances(includePending: Boolean = true): Map<String, Long> =
        accountBalances(transactions.allActive().map { it.toBalanceEntry() }, includePending)

    /** [balances], kept up to date as entries change. Accounts without entries are absent (0). */
    fun observeBalances(includePending: Boolean = true): Flow<Map<String, Long>> =
        transactions.observeAllActive().map { rows -> accountBalances(rows.map { it.toBalanceEntry() }, includePending) }

    /** Money in and out of every account during [month], kept up to date. Adjustments are excluded. */
    fun observeMonthFlows(month: YearMonth, includePending: Boolean = true): Flow<Map<String, AccountFlow>> =
        transactions.observeBetween(month.atDay(1).atStartOfDay(), month.plusMonths(1).atDay(1).atStartOfDay())
            .map { rows -> accountFlows(rows.map { it.toBalanceEntry() }, includePending) }

    /**
     * Adds an account at the end of the wheel. A non-zero [openingBalanceSen] is recorded as an
     * adjustment entry dated now, so balances stay a plain sum of entries.
     *
     * @param draft must have no [problems].
     * @return the new account's id.
     */
    suspend fun create(draft: AccountDraft, openingBalanceSen: Long = 0L): String {
        require(draft.problems().isEmpty()) { "Invalid account: ${draft.problems()}" }
        val clean = draft.normalized()
        val id = UUID.randomUUID().toString()
        database.withTransaction {
            val now = LocalDateTime.now(clock)
            dao.upsert(
                AccountEntity(
                    id = id,
                    name = clean.name,
                    type = clean.type,
                    currency = clean.currency,
                    skinKey = clean.skinKey,
                    last4 = clean.last4,
                    sortOrder = (dao.maxSortOrder() ?: -1) + 1,
                    includeInTotal = clean.includeInTotal,
                    createdAt = now,
                    updatedAt = now,
                    shape = clean.shape,
                ),
            )
            if (openingBalanceSen != 0L) {
                transactions.upsert(adjustmentEntry(id, openingBalanceSen, now, OPENING_BALANCE_NOTE))
            }
        }
        return id
    }

    /**
     * Changes what [draft] covers (name, type, card face, last digits, total flag). The balance
     * is changed only through [adjustBalance].
     *
     * @return false when the account does not exist or was deleted.
     */
    suspend fun update(id: String, draft: AccountDraft): Boolean {
        require(draft.problems().isEmpty()) { "Invalid account: ${draft.problems()}" }
        val clean = draft.normalized()
        val current = dao.byId(id)?.takeIf { it.deletedAt == null } ?: return false
        dao.upsert(
            current.copy(
                name = clean.name,
                type = clean.type,
                skinKey = clean.skinKey,
                last4 = clean.last4,
                includeInTotal = clean.includeInTotal,
                shape = clean.shape,
                updatedAt = LocalDateTime.now(clock),
            ),
        )
        return true
    }

    /**
     * Records an adjustment so the account's balance (pending entries as the owner sees it) becomes
     * [actualSen], e.g. what the bank app shows.
     *
     * @return the difference recorded in sen; 0 means the balance already matched and nothing
     *   was written.
     */
    suspend fun adjustBalance(id: String, actualSen: Long, includePending: Boolean = true): Long = database.withTransaction {
        val current = accountBalances(transactions.allActive().map { it.toBalanceEntry() }, includePending)[id] ?: 0L
        val difference = Math.subtractExact(actualSen, current)
        if (difference != 0L) {
            transactions.upsert(adjustmentEntry(id, difference, LocalDateTime.now(clock), ADJUSTMENT_NOTE))
        }
        difference
    }

    /** Puts the accounts in the order of [ids]. Accounts that are not named, such as archived ones, keep their places. */
    suspend fun reorder(ids: List<String>) = database.withTransaction {
        val now = LocalDateTime.now(clock)
        val places = ids.mapNotNull { dao.byId(it)?.sortOrder }.sorted()
        // Accounts from a backup or an import can share a place; then the order would stay as it is.
        val distinct = places.runningFold(Int.MIN_VALUE) { last, place -> maxOf(last + 1, place) }.drop(1)
        if (places.size == ids.size) ids.zip(distinct).forEach { (id, place) -> dao.setSortOrder(id, place, now) }
    }

    /** Hides the account from the wheel; its entries and history stay. @return false if not found. */
    suspend fun archive(id: String): Boolean = dao.setArchived(id, true, LocalDateTime.now(clock)) > 0

    /** Brings an archived account back. @return false if not found. */
    suspend fun unarchive(id: String): Boolean = dao.setArchived(id, false, LocalDateTime.now(clock)) > 0

    /**
     * Stores (or with null, clears) the account's card photo path.
     *
     * @return the previous path, so the caller can delete that file; null if there was none.
     */
    suspend fun setCover(id: String, path: String?): String? = database.withTransaction {
        val previous = dao.byId(id)?.coverImagePath
        dao.setCover(id, path, LocalDateTime.now(clock))
        previous
    }

    private fun adjustmentEntry(accountId: String, differenceSen: Long, now: LocalDateTime, note: String) =
        TransactionEntity(
            id = UUID.randomUUID().toString(),
            type = if (differenceSen > 0) TransactionType.ADJUST_UP else TransactionType.ADJUST_DOWN,
            occurredAt = now,
            accountId = accountId,
            amountSen = if (differenceSen > 0) differenceSen else Math.negateExact(differenceSen),
            note = note,
            createdAt = now,
            updatedAt = now,
        )

    companion object {
        /** Note on the adjustment entry made from a new account's opening balance. */
        const val OPENING_BALANCE_NOTE = "Opening balance"

        /** Note on the adjustment entry made by "Adjust" on the card back. */
        const val ADJUSTMENT_NOTE = "Balance adjustment"
    }
}

/** Ledger entries: listing, pending confirmation and soft deletion. */
class TransactionRepository(private val database: MoneyDatabase, private val clock: Clock) {
    private val dao = database.transactionDao()

    /** Entries of one calendar month, newest first. */
    fun observeMonth(month: YearMonth): Flow<List<TransactionEntity>> =
        dao.observeBetween(month.atDay(1).atStartOfDay(), month.plusMonths(1).atDay(1).atStartOfDay())

    /** Entries from the start of [first] to the end of [last], newest first. */
    fun observeMonths(first: YearMonth, last: YearMonth): Flow<List<TransactionEntity>> =
        dao.observeBetween(first.atDay(1).atStartOfDay(), last.plusMonths(1).atDay(1).atStartOfDay())

    /** Every entry of every month, kept up to date; for statistics. */
    fun observeAllActive(): Flow<List<TransactionEntity>> = dao.observeAllActive()

    fun observePendingCount(): Flow<Int> = dao.observePendingCount()

    /** True when any entry is waiting for confirmation. */
    fun observeHasPending(): Flow<Boolean> = observePendingCount().map { it > 0 }

    suspend fun save(transaction: TransactionEntity) =
        dao.upsert(transaction.copy(updatedAt = LocalDateTime.now(clock)))

    suspend fun byId(id: String): TransactionEntity? = dao.byId(id)

    /** Those of [ids] that exist. SQLite takes only so many values at once. */
    suspend fun byIds(ids: List<String>): List<TransactionEntity> = ids.distinct().chunked(500).flatMap { dao.byIds(it) }

    /**
     * Records a new confirmed entry from the add sheet. Food expenses get a meal tag
     * from their time (docs/CATEGORIES.md).
     *
     * @param draft must have no [problems].
     * @return the new entry's id.
     */
    suspend fun add(draft: EntryDraft, source: EntrySource = EntrySource.MANUAL): String {
        require(draft.problems().isEmpty()) { "Invalid entry: ${draft.problems()}" }
        val clean = draft.normalized()
        val now = LocalDateTime.now(clock)
        val id = UUID.randomUUID().toString()
        val amounts = amountsOf(clean)
        dao.upsert(
            TransactionEntity(
                id = id,
                type = clean.type,
                occurredAt = clean.occurredAt,
                accountId = requireNotNull(clean.accountId),
                toAccountId = clean.toAccountId,
                categoryId = clean.categoryId,
                amountSen = amounts.amountSen,
                toAmountSen = amounts.toAmountSen,
                feeSen = clean.feeSen,
                originalAmountMinor = amounts.originalAmountMinor,
                originalCurrency = amounts.originalCurrency,
                fxRateMicros = amounts.fxRateMicros,
                note = clean.note,
                mealTag = mealTagFor(clean),
                source = source,
                createdAt = now,
                updatedAt = now,
            ),
        )
        return id
    }

    /**
     * Records an entry made by the app itself, waiting for the owner to confirm it.
     *
     * @param id made from where it came from, so the same payment is never recorded twice. One the owner
     *   deleted comes back, because sharing it again means it is wanted.
     */
    suspend fun addPending(id: String, draft: EntryDraft, source: EntrySource) {
        require(draft.problems().isEmpty()) { "Invalid entry: ${draft.problems()}" }
        val clean = draft.normalized()
        val amounts = amountsOf(clean)
        val now = LocalDateTime.now(clock)
        dao.upsert(
            TransactionEntity(
                id = id,
                type = clean.type,
                status = TransactionStatus.PENDING,
                occurredAt = clean.occurredAt,
                accountId = requireNotNull(clean.accountId),
                toAccountId = clean.toAccountId,
                categoryId = clean.categoryId,
                amountSen = amounts.amountSen,
                toAmountSen = amounts.toAmountSen,
                feeSen = clean.feeSen,
                originalAmountMinor = amounts.originalAmountMinor,
                originalCurrency = amounts.originalCurrency,
                fxRateMicros = amounts.fxRateMicros,
                note = clean.note,
                mealTag = mealTagFor(clean),
                source = source,
                createdAt = now,
                updatedAt = now,
            ),
        )
    }

    /**
     * Saves edits to an entry made in the add sheet. Status, source and capture links are kept.
     *
     * @return false when the entry does not exist, was deleted, is not an expense, income or transfer, or is a
     *   split bill that [draft] would make something else than spending in the main currency; the parts lent to others
     *   depend on that.
     */
    suspend fun update(id: String, draft: EntryDraft): Boolean = database.withTransaction {
        require(draft.problems().isEmpty()) { "Invalid entry: ${draft.problems()}" }
        val current = dao.byId(id)?.takeIf { it.type in ADD_SHEET_TYPES } ?: return@withTransaction false
        val clean = draft.normalized()
        val parts = otherParts(current)
        val inHome = clean.currency == Currencies.home && database.accountDao().byId(requireNotNull(clean.accountId))?.currency == Currencies.home
        if (parts.isNotEmpty() && (clean.type != TransactionType.EXPENSE || !inHome)) return@withTransaction false
        val amounts = amountsOf(clean)
        dao.upsert(
            current.copy(
                type = clean.type,
                occurredAt = clean.occurredAt,
                accountId = requireNotNull(clean.accountId),
                toAccountId = clean.toAccountId,
                categoryId = clean.categoryId,
                amountSen = amounts.amountSen,
                toAmountSen = amounts.toAmountSen,
                feeSen = clean.feeSen,
                originalAmountMinor = amounts.originalAmountMinor,
                originalCurrency = amounts.originalCurrency,
                fxRateMicros = amounts.fxRateMicros,
                note = clean.note,
                mealTag = mealTagFor(clean),
                updatedAt = LocalDateTime.now(clock),
            ),
        )
        // The other parts of a split bill were paid at the same moment from the same account.
        parts.forEach { part ->
            dao.upsert(
                part.copy(accountId = requireNotNull(clean.accountId), occurredAt = clean.occurredAt, updatedAt = LocalDateTime.now(clock)),
            )
        }
        true
    }

    /** True for a bill that was split, as long as others have a part of it. */
    suspend fun isSplit(id: String): Boolean = dao.byId(id)?.let { otherParts(it) }.orEmpty().isNotEmpty()

    private suspend fun otherParts(entry: TransactionEntity): List<TransactionEntity> =
        entry.splitGroupId?.let { dao.inSplitGroup(it) }.orEmpty().filter { it.id != entry.id }

    /** Account of the newest entry of [type] that has happened, to preselect in the add sheet; null if none. */
    suspend fun lastAccountId(type: TransactionType): String? = dao.lastAccountId(type, LocalDateTime.now(clock))

    /** Entries of [type] in the [HABIT_DAYS] days before [at], to suggest categories and accounts from. */
    suspend fun habits(type: TransactionType, at: LocalDateTime): List<PastEntry> = dao.habits(type, at.minusDays(HABIT_DAYS), at)

    /** The category the owner last gave an entry with this note; null when there is none. */
    suspend fun categoryOfNote(type: TransactionType, note: String?): String? =
        note?.trim()?.takeIf { it.isNotEmpty() }?.let { dao.categoryOfNote(type, it) }

    /** Up to [limit] transfer routes the owner uses most, for one-tap chips. */
    suspend fun frequentTransfers(limit: Int = 3): List<TransferShortcut> =
        frequentTransfers(
            dao.recentOfType(TransactionType.TRANSFER, RECENT_TRANSFERS)
                .mapNotNull { tx -> tx.toAccountId?.let { Triple(tx.accountId, it, tx.amountSen) } },
            limit,
        )

    /** The account that most often fills [accountId] by transfer; null when none does. */
    suspend fun usualSourceOf(accountId: String): String? {
        val sources = dao.recentOfType(TransactionType.TRANSFER, RECENT_TRANSFERS).filter { it.toAccountId == accountId }.map { it.accountId }
        val most = sources.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key ?: return null
        return most.takeIf { id -> database.accountDao().byId(id)?.let { it.deletedAt == null && !it.archived && it.currency == Currencies.home } == true }
    }

    /**
     * The one captured entry waiting for confirmation that a receipt of this amount must be; null when unsure.
     *
     * @param timeKnown [at] is when it was paid. Otherwise only its day counts.
     * @param accountId the account the owner says it was paid from, or null when they did not say.
     */
    suspend fun capturedLike(amountSen: Long, at: LocalDateTime, timeKnown: Boolean, accountId: String?): TransactionEntity? {
        val (from, until) = if (timeKnown) {
            at.minusMinutes(RECEIPT_MINUTES) to at.plusMinutes(RECEIPT_MINUTES + 1)
        } else {
            at.toLocalDate().atStartOfDay() to at.toLocalDate().plusDays(1).atStartOfDay()
        }
        return dao.pendingCaptured(amountSen, from, until).filter { accountId == null || it.accountId == accountId }.singleOrNull()
    }

    private suspend fun amountsOf(draft: EntryDraft): EntryAmounts {
        suspend fun currencyOf(accountId: String?) = accountId?.let { database.accountDao().byId(it)?.currency }
        return draft.amounts(currencyOf(draft.accountId) ?: Currencies.home, currencyOf(draft.toAccountId))
    }

    private suspend fun mealTagFor(draft: EntryDraft): MealTag? {
        if (draft.type != TransactionType.EXPENSE) return null
        val code = draft.categoryId?.let { database.categoryDao().byId(it)?.code } ?: return null
        return if (code == FOOD_CODE || code.startsWith("$FOOD_CODE.")) MealTag.forTime(draft.occurredAt.toLocalTime()) else null
    }

    private companion object {
        const val FOOD_CODE = "expense.food"

        /** How many recent transfers [frequentTransfers] looks at. */
        const val RECENT_TRANSFERS = 60

        /** A shop's clock can be off, and a bill is often printed before it is paid. */
        const val RECEIPT_MINUTES = 60L
    }

    /** @return true when a pending entry was confirmed. */
    suspend fun confirm(id: String): Boolean = dao.confirm(id, LocalDateTime.now(clock)) > 0

    /**
     * Confirms a pending expense or income in the category [categoryId].
     *
     * @return false when it is no longer pending, or is neither.
     */
    suspend fun confirm(id: String, categoryId: String): Boolean = database.withTransaction {
        val current = dao.byId(id)?.takeIf { it.status == TransactionStatus.PENDING && it.deletedAt == null } ?: return@withTransaction false
        if (current.type != TransactionType.EXPENSE && current.type != TransactionType.INCOME) return@withTransaction false
        val draft = EntryDraft(current.type, current.amountSen, categoryId, current.accountId, occurredAt = current.occurredAt)
        val now = LocalDateTime.now(clock)
        dao.upsert(current.copy(categoryId = categoryId, mealTag = mealTagFor(draft), updatedAt = now))
        dao.confirm(id, now) > 0
    }

    /** Hides an entry everywhere without erasing it. @return true when it was deleted. */
    suspend fun delete(id: String): Boolean = database.withTransaction {
        val entry = dao.byId(id) ?: return@withTransaction false
        val now = LocalDateTime.now(clock)
        val group = entry.splitGroupId?.let { dao.inSplitGroup(it) }.orEmpty()
        when {
            // The whole bill goes, or the parts of the others would stay without it.
            entry.type == TransactionType.EXPENSE -> group.filter { it.id != id }.forEach { dao.softDelete(it.id, now) }
            // The money was still paid, so what the other person no longer owes is the owner's own.
            else -> group.firstOrNull { it.type == TransactionType.EXPENSE }?.let { dao.addToAmount(it.id, entry.amountSen, now) }
        }
        dao.softDelete(id, now) > 0
    }

    /** Brings back an entry removed by [delete] (snackbar Undo). @return true when restored. */
    suspend fun restore(id: String): Boolean = database.withTransaction {
        val entry = dao.deletedById(id) ?: return@withTransaction false
        val now = LocalDateTime.now(clock)
        val groupId = entry.splitGroupId
        if (groupId != null && entry.type == TransactionType.EXPENSE) {
            dao.restoreSplitGroup(groupId, requireNotNull(entry.deletedAt), now)
        } else if (groupId != null) {
            val expense = dao.inSplitGroup(groupId).firstOrNull { it.type == TransactionType.EXPENSE }
            // The bill was changed since, so this part can no longer be taken back out of it.
            val fits = expense != null && expense.amountSen > entry.amountSen && expense.originalCurrency == null &&
                database.accountDao().byId(expense.accountId)?.currency == Currencies.home
            if (expense == null || !fits) return@withTransaction false
            dao.addToAmount(expense.id, -entry.amountSen, now)
        }
        dao.restore(id, now) > 0 || dao.byId(id) != null
    }
}

/**
 * [sen] of this entry (its amount or fee, in the account's currency) in the main currency. Entries keep the rate
 * they were made with; [latestRate] only helps those without one.
 */
internal fun TransactionEntity.inMyr(sen: Long, accountCurrency: String?, latestRate: Long?): Long = when {
    accountCurrency == null || accountCurrency == Currencies.home -> sen
    sen == amountSen && originalCurrency == Currencies.home && originalAmountMinor != null -> originalAmountMinor
    else -> (fxRateMicros ?: latestRate)?.let { convertMoney(sen, accountCurrency, Currencies.home, it) } ?: 0L
}

/** The entries that count in totals: all of them, or only confirmed ones when [countPending] is off. */
internal fun List<TransactionEntity>.counted(countPending: Boolean): List<TransactionEntity> =
    if (countPending) this else filter { it.status != TransactionStatus.PENDING }

internal fun TransactionEntity.toBalanceEntry() = BalanceEntry(
    type = type,
    status = status,
    accountId = accountId,
    toAccountId = toAccountId,
    amountSen = amountSen,
    toAmountSen = toAmountSen,
    feeSen = feeSen,
)
