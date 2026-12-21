package com.itskxi.money.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query

/**
 * Whole-table access for backup and restore only. Unlike the other DAOs it includes soft-deleted
 * rows, so a restored backup is an exact copy (Undo history, import batches and all).
 */
@Dao
interface BackupDao {
    @Query("SELECT * FROM accounts") suspend fun accounts(): List<AccountEntity>
    @Query("SELECT * FROM categories") suspend fun categories(): List<CategoryEntity>
    @Query("SELECT * FROM persons") suspend fun persons(): List<PersonEntity>
    @Query("SELECT * FROM transactions") suspend fun transactions(): List<TransactionEntity>

    @Query("DELETE FROM transactions") suspend fun clearTransactions()
    @Query("DELETE FROM persons") suspend fun clearPersons()
    @Query("DELETE FROM categories") suspend fun clearCategories()
    @Query("DELETE FROM accounts") suspend fun clearAccounts()

    @Insert suspend fun insertAccounts(rows: List<AccountEntity>)
    @Insert suspend fun insertCategories(rows: List<CategoryEntity>)
    @Insert suspend fun insertPersons(rows: List<PersonEntity>)
    @Insert suspend fun insertTransactions(rows: List<TransactionEntity>)
}
