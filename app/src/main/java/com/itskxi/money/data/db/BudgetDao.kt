package com.itskxi.money.data.db

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import java.time.LocalDateTime

@Dao
interface BudgetDao {
    @Upsert
    suspend fun upsert(budget: BudgetEntity)

    @Query("SELECT * FROM budgets WHERE id = :id")
    suspend fun byId(id: String): BudgetEntity?

    @Query("SELECT * FROM budgets WHERE deletedAt IS NULL ORDER BY createdAt, id")
    fun observeActive(): Flow<List<BudgetEntity>>

    @Query("UPDATE budgets SET deletedAt = :now, updatedAt = :now WHERE id = :id AND deletedAt IS NULL")
    suspend fun softDelete(id: String, now: LocalDateTime): Int
}
