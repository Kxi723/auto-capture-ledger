package com.itskxi.money.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate
import java.time.LocalDateTime

/** Rules for recurring entries, excluding soft-deleted ones. */
@Dao
interface RecurringDao {
    @Upsert
    suspend fun upsert(rule: RecurringRuleEntity)

    @Query("SELECT * FROM recurring_rules WHERE id = :id AND deletedAt IS NULL")
    suspend fun byId(id: String): RecurringRuleEntity?

    @Query("SELECT * FROM recurring_rules WHERE deletedAt IS NULL ORDER BY paused, nextOn IS NULL, nextOn, createdAt")
    fun observeActive(): Flow<List<RecurringRuleEntity>>

    /** Running rules whose next date is [today] or earlier. */
    @Query("SELECT * FROM recurring_rules WHERE deletedAt IS NULL AND paused = 0 AND nextOn <= :today")
    suspend fun due(today: LocalDate): List<RecurringRuleEntity>

    @Query("UPDATE recurring_rules SET deletedAt = :deletedAt, updatedAt = :now WHERE id = :id")
    suspend fun setDeleted(id: String, deletedAt: LocalDateTime?, now: LocalDateTime): Int

    /** @return -1 when an entry with this id exists already, deleted or not. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertEntry(entry: TransactionEntity): Long
}
