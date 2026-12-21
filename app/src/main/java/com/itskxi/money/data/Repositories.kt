package com.itskxi.money.data

import androidx.room.withTransaction
import com.itskxi.money.data.db.AccountEntity
import com.itskxi.money.data.db.CategoryEntity
import com.itskxi.money.data.db.MoneyDatabase
import com.itskxi.money.data.db.TransactionEntity
import com.itskxi.money.domain.BalanceEntry
import com.itskxi.money.domain.CategoryKind
import com.itskxi.money.domain.DefaultCategories
import com.itskxi.money.domain.accountBalances
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Clock
import java.time.LocalDateTime
import java.time.YearMonth

/** Categories, including the one-time seeding of the built-in set. */
class CategoryRepository(private val database: MoneyDatabase, private val clock: Clock) {
    private val dao = database.categoryDao()

    fun observe(kind: CategoryKind): Flow<List<CategoryEntity>> = dao.observeByKind(kind)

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

/** Accounts and their balances. */
class AccountRepository(private val database: MoneyDatabase) {
    private val dao = database.accountDao()

    fun observeActive(): Flow<List<AccountEntity>> = dao.observeActive()

    suspend fun save(account: AccountEntity) = dao.upsert(account)

    /**
     * Current balance of every account in sen. Pending entries are included by default
     * (owner's decision, PLAN.md section 16).
     */
    suspend fun balances(includePending: Boolean = true): Map<String, Long> =
        accountBalances(database.transactionDao().allActive().map { it.toBalanceEntry() }, includePending)
}

/** Ledger entries: listing, pending confirmation and soft deletion. */
class TransactionRepository(private val database: MoneyDatabase, private val clock: Clock) {
    private val dao = database.transactionDao()

    /** Entries of one calendar month, newest first. */
    fun observeMonth(month: YearMonth): Flow<List<TransactionEntity>> =
        dao.observeBetween(month.atDay(1).atStartOfDay(), month.plusMonths(1).atDay(1).atStartOfDay())

    fun observePendingCount(): Flow<Int> = dao.observePendingCount()

    /** True when any entry is waiting for confirmation. */
    fun observeHasPending(): Flow<Boolean> = observePendingCount().map { it > 0 }

    suspend fun save(transaction: TransactionEntity) =
        dao.upsert(transaction.copy(updatedAt = LocalDateTime.now(clock)))

    /** @return true when a pending entry was confirmed. */
    suspend fun confirm(id: String): Boolean = dao.confirm(id, LocalDateTime.now(clock)) > 0

    /** Hides an entry everywhere without erasing it. @return true when it was deleted. */
    suspend fun delete(id: String): Boolean = dao.softDelete(id, LocalDateTime.now(clock)) > 0
}

internal fun TransactionEntity.toBalanceEntry() = BalanceEntry(
    type = type,
    status = status,
    accountId = accountId,
    toAccountId = toAccountId,
    amountSen = amountSen,
    toAmountSen = toAmountSen,
    feeSen = feeSen,
)
