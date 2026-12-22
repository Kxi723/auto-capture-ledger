package com.itskxi.money.data.db

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import java.time.LocalDateTime

/** One finished import that can still be undone. */
data class ImportBatch(
    val batchId: String,
    val entries: Int,
    val importedAt: LocalDateTime,
)

/**
 * Bulk access for the Money Manager import. A batch has no table of its own: its entries carry
 * [TransactionEntity.importBatchId], and everything it created (accounts and people too) has the
 * same createdAt.
 */
@Dao
interface ImportDao {
    /** Ids of entries from imports that were not undone, including ones the owner deleted since. */
    @Query("SELECT id FROM transactions WHERE importBatchId IS NOT NULL")
    suspend fun importedIds(): List<String>

    @Upsert
    suspend fun upsertAll(rows: List<TransactionEntity>)

    @Query("SELECT * FROM persons WHERE deletedAt IS NULL")
    suspend fun persons(): List<PersonEntity>

    @Query("SELECT id FROM categories WHERE deletedAt IS NULL")
    suspend fun categoryIds(): List<String>

    /** The newest import, or null when there is none to undo. */
    @Query(
        "SELECT importBatchId AS batchId, COUNT(*) AS entries, MIN(createdAt) AS importedAt FROM transactions " +
            "WHERE importBatchId IS NOT NULL AND deletedAt IS NULL " +
            "GROUP BY importBatchId ORDER BY importedAt DESC LIMIT 1",
    )
    fun observeLastBatch(): Flow<ImportBatch?>

    @Query("SELECT MIN(createdAt) FROM transactions WHERE importBatchId = :batchId")
    suspend fun batchCreatedAt(batchId: String): LocalDateTime?

    /** Hides the batch and forgets its id, so the same file can be imported again. */
    @Query(
        "UPDATE transactions SET deletedAt = COALESCE(deletedAt, :now), updatedAt = :now, importBatchId = NULL " +
            "WHERE importBatchId = :batchId",
    )
    suspend fun removeBatch(batchId: String, now: LocalDateTime): Int

    /** Hides accounts created by the import, unless the owner has used them since. */
    @Query(
        "UPDATE accounts SET deletedAt = :now, updatedAt = :now WHERE createdAt = :createdAt AND deletedAt IS NULL " +
            "AND NOT EXISTS (SELECT 1 FROM transactions t WHERE t.deletedAt IS NULL " +
            "AND (t.accountId = accounts.id OR t.toAccountId = accounts.id))",
    )
    suspend fun removeUnusedAccounts(createdAt: LocalDateTime, now: LocalDateTime): Int

    /** Hides people created by the import, unless the owner has used them since. */
    @Query(
        "UPDATE persons SET deletedAt = :now, updatedAt = :now WHERE createdAt = :createdAt AND deletedAt IS NULL " +
            "AND NOT EXISTS (SELECT 1 FROM transactions t WHERE t.deletedAt IS NULL AND t.personId = persons.id)",
    )
    suspend fun removeUnusedPersons(createdAt: LocalDateTime, now: LocalDateTime): Int
}
