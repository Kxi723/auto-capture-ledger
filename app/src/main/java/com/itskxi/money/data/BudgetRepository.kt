package com.itskxi.money.data

import com.itskxi.money.data.db.BudgetEntity
import com.itskxi.money.data.db.MoneyDatabase
import kotlinx.coroutines.flow.Flow
import java.time.Clock
import java.time.LocalDateTime

/** Monthly budgets: one for all spending, and one for any top-level category. */
class BudgetRepository(database: MoneyDatabase, private val clock: Clock) {
    private val dao = database.budgetDao()

    fun observe(): Flow<List<BudgetEntity>> = dao.observeActive()

    /**
     * Sets the budget of a category, or replaces the one it has.
     *
     * @param categoryId top-level expense category, or null for all spending.
     * @param amountSen ringgit sen a month, more than 0.
     */
    suspend fun set(categoryId: String?, amountSen: Long) {
        require(amountSen > 0) { "A budget must be more than 0" }
        val id = categoryId ?: BudgetEntity.TOTAL_ID
        val now = LocalDateTime.now(clock)
        dao.upsert(BudgetEntity(id, categoryId, amountSen, createdAt = dao.byId(id)?.createdAt ?: now, updatedAt = now))
    }

    suspend fun remove(categoryId: String?) = dao.softDelete(categoryId ?: BudgetEntity.TOTAL_ID, LocalDateTime.now(clock))
}
