package com.itskxi.money.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Upsert
import com.itskxi.money.domain.CategoryKind
import com.itskxi.money.domain.TransactionType
import kotlinx.coroutines.flow.Flow
import java.time.LocalDateTime

/** Accounts, excluding soft-deleted ones. */
@Dao
interface AccountDao {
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

    @Query("SELECT * FROM categories WHERE id = :id")
    suspend fun byId(id: String): CategoryEntity?
}

/** People for IOUs, excluding soft-deleted ones. */
@Dao
interface PersonDao {
    @Upsert
    suspend fun upsert(person: PersonEntity)

    @Query("SELECT * FROM persons WHERE deletedAt IS NULL ORDER BY name")
    fun observeActive(): Flow<List<PersonEntity>>
}

/** Ledger entries, excluding soft-deleted ones, newest first. */
@Dao
interface TransactionDao {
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

    /** Account of the newest entry of [type]; null when there is none. */
    @Query(
        "SELECT accountId FROM transactions WHERE deletedAt IS NULL AND type = :type " +
            "ORDER BY occurredAt DESC, createdAt DESC LIMIT 1",
    )
    suspend fun lastAccountId(type: TransactionType): String?

    /** Newest entries of [type], newest first. */
    @Query(
        "SELECT * FROM transactions WHERE deletedAt IS NULL AND type = :type " +
            "ORDER BY occurredAt DESC, createdAt DESC LIMIT :limit",
    )
    suspend fun recentOfType(type: TransactionType, limit: Int): List<TransactionEntity>

    /** Every active entry, re-emitted whenever the table changes; for live balances. */
    @Query("SELECT * FROM transactions WHERE deletedAt IS NULL")
    fun observeAllActive(): Flow<List<TransactionEntity>>

    @Query("SELECT COUNT(*) FROM transactions WHERE deletedAt IS NULL AND status = 'PENDING'")
    fun observePendingCount(): Flow<Int>

    @Query("UPDATE transactions SET status = 'CONFIRMED', updatedAt = :now WHERE id = :id AND status = 'PENDING'")
    suspend fun confirm(id: String, now: LocalDateTime): Int

    @Query("UPDATE transactions SET deletedAt = :now, updatedAt = :now WHERE id = :id AND deletedAt IS NULL")
    suspend fun softDelete(id: String, now: LocalDateTime): Int

    /** Undoes [softDelete]. */
    @Query("UPDATE transactions SET deletedAt = NULL, updatedAt = :now WHERE id = :id AND deletedAt IS NOT NULL")
    suspend fun restore(id: String, now: LocalDateTime): Int
}
