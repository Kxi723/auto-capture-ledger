package com.itskxi.money.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Upsert
import com.itskxi.money.domain.CategoryKind
import com.itskxi.money.domain.PastEntry
import com.itskxi.money.domain.TransactionType
import kotlinx.coroutines.flow.Flow
import java.time.LocalDateTime

/** Accounts, excluding soft-deleted ones. */
@Dao
interface AccountDao {
    /** Also archived ones, whose balance is still shown. */
    @Query("SELECT EXISTS (SELECT 1 FROM accounts WHERE currency = :currency AND deletedAt IS NULL)")
    suspend fun hasCurrency(currency: String): Boolean

    @Query("UPDATE accounts SET currency = :to WHERE currency = :from")
    suspend fun changeCurrency(from: String, to: String)

    @Upsert
    suspend fun upsert(account: AccountEntity)

    @Query("SELECT * FROM accounts WHERE deletedAt IS NULL AND archived = 0 ORDER BY sortOrder, name")
    fun observeActive(): Flow<List<AccountEntity>>

    @Query("SELECT * FROM accounts WHERE id = :id")
    suspend fun byId(id: String): AccountEntity?

    /** Every account that is not deleted, archived ones included (the ledger still shows their names). */
    @Query("SELECT * FROM accounts WHERE deletedAt IS NULL ORDER BY sortOrder, name")
    fun observeAll(): Flow<List<AccountEntity>>

    /** Highest sortOrder in use, archived and deleted accounts included; null when there are none. */
    @Query("SELECT MAX(sortOrder) FROM accounts")
    suspend fun maxSortOrder(): Int?

    @Query("UPDATE accounts SET archived = :archived, updatedAt = :now WHERE id = :id AND deletedAt IS NULL")
    suspend fun setArchived(id: String, archived: Boolean, now: LocalDateTime): Int

    @Query("UPDATE accounts SET sortOrder = :sortOrder, updatedAt = :now WHERE id = :id")
    suspend fun setSortOrder(id: String, sortOrder: Int, now: LocalDateTime)

    @Query("UPDATE accounts SET coverImagePath = :path, updatedAt = :now WHERE id = :id AND deletedAt IS NULL")
    suspend fun setCover(id: String, path: String?, now: LocalDateTime): Int
}

/** Categories, excluding soft-deleted ones. */
@Dao
interface CategoryDao {
    @Insert
    suspend fun insertAll(categories: List<CategoryEntity>)

    @Query("SELECT COUNT(*) FROM categories")
    suspend fun count(): Int

    @Query("SELECT * FROM categories WHERE deletedAt IS NULL AND archived = 0 AND kind = :kind ORDER BY sortOrder")
    fun observeByKind(kind: CategoryKind): Flow<List<CategoryEntity>>

    /** Like [observeByKind] with archived ones too, for names of old entries and the Categories screen. */
    @Query("SELECT * FROM categories WHERE deletedAt IS NULL AND kind = :kind ORDER BY sortOrder")
    fun observeAllByKind(kind: CategoryKind): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories WHERE id = :id")
    suspend fun byId(id: String): CategoryEntity?

    /** The category with this name at the same place, ignoring upper and lower case. */
    @Query(
        "SELECT * FROM categories WHERE deletedAt IS NULL AND kind = :kind AND parentId IS :parentId " +
            "AND name = :name COLLATE NOCASE LIMIT 1",
    )
    suspend fun byName(kind: CategoryKind, parentId: String?, name: String): CategoryEntity?

    @Query("SELECT MAX(sortOrder) FROM categories")
    suspend fun maxSortOrder(): Int?

    @Upsert
    suspend fun upsert(category: CategoryEntity)

    @Query("UPDATE categories SET iconKey = :iconKey, updatedAt = :now WHERE parentId = :parentId")
    suspend fun setChildIcons(parentId: String, iconKey: String, now: LocalDateTime)

    @Query("UPDATE categories SET archived = :archived, updatedAt = :now WHERE id = :id AND deletedAt IS NULL")
    suspend fun setArchived(id: String, archived: Boolean, now: LocalDateTime): Int

    /** Hides a merged category for good, or with null brings it back. */
    @Query("UPDATE categories SET deletedAt = :deletedAt, updatedAt = :now WHERE id = :id")
    suspend fun setDeleted(id: String, deletedAt: LocalDateTime?, now: LocalDateTime)

    /** Every entry of a category, deleted ones included. */
    @Query("SELECT id FROM transactions WHERE categoryId = :categoryId")
    suspend fun entriesOf(categoryId: String): List<String>

    @Query("SELECT id FROM recurring_rules WHERE categoryId = :categoryId")
    suspend fun rulesOf(categoryId: String): List<String>

    @Query("UPDATE transactions SET categoryId = :intoId, updatedAt = :now WHERE categoryId = :fromId AND id IN (:ids)")
    suspend fun moveEntries(ids: List<String>, fromId: String, intoId: String, now: LocalDateTime)

    @Query("UPDATE recurring_rules SET categoryId = :intoId, updatedAt = :now WHERE categoryId = :fromId AND id IN (:ids)")
    suspend fun moveRules(ids: List<String>, fromId: String, intoId: String, now: LocalDateTime)

    @Query("UPDATE categories SET sortOrder = :sortOrder, updatedAt = :now WHERE id = :id")
    suspend fun setSortOrder(id: String, sortOrder: Int, now: LocalDateTime)
}

/** People for IOUs, excluding soft-deleted ones. */
@Dao
interface PersonDao {
    @Upsert
    suspend fun upsert(person: PersonEntity)

    @Query("SELECT * FROM persons WHERE deletedAt IS NULL ORDER BY name")
    fun observeActive(): Flow<List<PersonEntity>>

    @Query("SELECT * FROM persons WHERE id = :id AND deletedAt IS NULL")
    suspend fun byId(id: String): PersonEntity?

    /** The person with this name, ignoring upper and lower case; null when there is none. */
    @Query("SELECT * FROM persons WHERE name = :name COLLATE NOCASE AND deletedAt IS NULL LIMIT 1")
    suspend fun byName(name: String): PersonEntity?

    @Query("UPDATE persons SET deletedAt = :now, updatedAt = :now WHERE id = :id AND deletedAt IS NULL")
    suspend fun softDelete(id: String, now: LocalDateTime): Int

    @Query(
        "UPDATE persons SET deletedAt = :now, updatedAt = :now WHERE id = :id AND deletedAt IS NULL " +
            "AND NOT EXISTS (SELECT 1 FROM transactions t WHERE t.deletedAt IS NULL AND t.personId = :id)",
    )
    suspend fun softDeleteIfUnused(id: String, now: LocalDateTime): Int
}

/** Ledger entries, excluding soft-deleted ones, newest first. */
@Dao
interface TransactionDao {
    @Query("SELECT EXISTS (SELECT 1 FROM transactions WHERE deletedAt IS NULL)")
    suspend fun hasAny(): Boolean

    @Upsert
    suspend fun upsert(transaction: TransactionEntity)

    /** Entries with [from] <= occurredAt < [until]. */
    @Query(
        "SELECT * FROM transactions WHERE deletedAt IS NULL AND occurredAt >= :from AND occurredAt < :until " +
            "ORDER BY occurredAt DESC",
    )
    fun observeBetween(from: LocalDateTime, until: LocalDateTime): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions WHERE deletedAt IS NULL")
    suspend fun allActive(): List<TransactionEntity>

    @Query("SELECT * FROM transactions WHERE id = :id AND deletedAt IS NULL")
    suspend fun byId(id: String): TransactionEntity?

    /** Account of the newest entry of [type] up to [until]; null when there is none. */
    @Query(
        "SELECT accountId FROM transactions WHERE deletedAt IS NULL AND type = :type AND occurredAt <= :until " +
            "ORDER BY occurredAt DESC, createdAt DESC LIMIT 1",
    )
    suspend fun lastAccountId(type: TransactionType, until: LocalDateTime): String?

    /** Newest entries of [type], newest first. */
    @Query(
        "SELECT * FROM transactions WHERE deletedAt IS NULL AND type = :type " +
            "ORDER BY occurredAt DESC, createdAt DESC LIMIT :limit",
    )
    suspend fun recentOfType(type: TransactionType, limit: Int): List<TransactionEntity>

    /** Every active entry, re-emitted whenever the table changes; for live balances. */
    @Query("SELECT * FROM transactions WHERE deletedAt IS NULL")
    fun observeAllActive(): Flow<List<TransactionEntity>>

    /** Entries between the owner and a person, oldest first. */
    @Query(
        "SELECT * FROM transactions WHERE deletedAt IS NULL AND personId IS NOT NULL " +
            "AND type IN ('LEND', 'COLLECT', 'BORROW', 'REPAY', 'WRITE_OFF') ORDER BY occurredAt, createdAt",
    )
    fun observeIous(): Flow<List<TransactionEntity>>

    /** The entry that stands for this screenshot although something else made it; see [setCapture]. */
    @Query("SELECT id FROM transactions WHERE deletedAt IS NULL AND captureId = :captureId LIMIT 1")
    suspend fun idOfCapture(captureId: String): String?

    /** Notes that the screenshot [captureId] shows the payment of entry [id], so no other screenshot can be it too. */
    @Query("UPDATE transactions SET captureId = :captureId WHERE id = :id AND captureId IS NULL")
    suspend fun setCapture(id: String, captureId: String)

    /** Entries of exactly this amount in or out of this account around this time; to notice doubles. */
    @Query(
        "SELECT * FROM transactions WHERE deletedAt IS NULL AND (accountId = :accountId OR toAccountId = :accountId) " +
            "AND amountSen = :amountSen AND occurredAt BETWEEN :from AND :until",
    )
    suspend fun withAmount(accountId: String, amountSen: Long, from: LocalDateTime, until: LocalDateTime): List<TransactionEntity>

    /** Spending that was captured by the app, is not confirmed yet, and has exactly this amount. */
    @Query(
        "SELECT * FROM transactions WHERE deletedAt IS NULL AND status = 'PENDING' AND type = 'EXPENSE' " +
            "AND source IN ('NOTIFICATION', 'SCREENSHOT') AND amountSen = :amountSen AND occurredAt >= :from AND occurredAt < :until",
    )
    suspend fun pendingCaptured(amountSen: Long, from: LocalDateTime, until: LocalDateTime): List<TransactionEntity>

    /** The category the owner last gave an entry with this [note], unless it or its group was archived since; null when there is none. */
    @Query(
        "SELECT t.categoryId FROM transactions t JOIN categories c ON c.id = t.categoryId LEFT JOIN categories p ON p.id = c.parentId " +
            "WHERE t.deletedAt IS NULL AND t.status = 'CONFIRMED' " +
            "AND t.type = :type AND t.note = :note COLLATE NOCASE AND c.archived = 0 AND c.deletedAt IS NULL " +
            "AND (p.id IS NULL OR p.archived = 0) ORDER BY t.occurredAt DESC LIMIT 1",
    )
    suspend fun categoryOfNote(type: TransactionType, note: String): String?

    /** What the owner confirmed between [from] and [until], for habits; made by hand or by paying, not by a rule. */
    @Query(
        "SELECT t.categoryId, t.accountId, t.occurredAt FROM transactions t JOIN categories c ON c.id = t.categoryId " +
            "LEFT JOIN categories p ON p.id = c.parentId " +
            "WHERE t.deletedAt IS NULL AND t.status = 'CONFIRMED' AND t.type = :type AND t.source != 'RECURRING' " +
            "AND t.occurredAt BETWEEN :from AND :until AND c.archived = 0 AND c.deletedAt IS NULL AND (p.id IS NULL OR p.archived = 0)",
    )
    suspend fun habits(type: TransactionType, from: LocalDateTime, until: LocalDateTime): List<PastEntry>

    /** Hands every entry of one person, deleted ones included, to another. */
    @Query("UPDATE transactions SET personId = :intoId, updatedAt = :now WHERE personId = :fromId")
    suspend fun movePerson(fromId: String, intoId: String, now: LocalDateTime): Int

    @Query("SELECT COUNT(*) FROM transactions WHERE deletedAt IS NULL AND status = 'PENDING'")
    fun observePendingCount(): Flow<Int>

    @Query("UPDATE transactions SET status = 'CONFIRMED', updatedAt = :now WHERE id = :id AND status = 'PENDING'")
    suspend fun confirm(id: String, now: LocalDateTime): Int

    /** Every piece of one split bill: the expense and the parts lent to others. */
    @Query("SELECT * FROM transactions WHERE splitGroupId = :groupId AND deletedAt IS NULL ORDER BY createdAt, rowid")
    suspend fun inSplitGroup(groupId: String): List<TransactionEntity>

    /** A deleted entry; null when it is active. */
    @Query("SELECT * FROM transactions WHERE id = :id AND deletedAt IS NOT NULL")
    suspend fun deletedById(id: String): TransactionEntity?

    /** Undoes the deletion of the pieces that were deleted together at [deletedAt]. */
    @Query("UPDATE transactions SET deletedAt = NULL, updatedAt = :now WHERE splitGroupId = :groupId AND deletedAt = :deletedAt")
    suspend fun restoreSplitGroup(groupId: String, deletedAt: LocalDateTime, now: LocalDateTime): Int

    @Query("UPDATE transactions SET amountSen = amountSen + :deltaSen, updatedAt = :now WHERE id = :id")
    suspend fun addToAmount(id: String, deltaSen: Long, now: LocalDateTime)

    @Query("UPDATE transactions SET deletedAt = :now, updatedAt = :now WHERE id = :id AND deletedAt IS NULL")
    suspend fun softDelete(id: String, now: LocalDateTime): Int

    /** Undoes [softDelete]. */
    @Query("UPDATE transactions SET deletedAt = NULL, updatedAt = :now WHERE id = :id AND deletedAt IS NOT NULL")
    suspend fun restore(id: String, now: LocalDateTime): Int
}
