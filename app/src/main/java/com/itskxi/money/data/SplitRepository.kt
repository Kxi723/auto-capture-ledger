package com.itskxi.money.data

import androidx.room.withTransaction
import com.itskxi.money.data.db.MoneyDatabase
import com.itskxi.money.data.db.PersonDao
import com.itskxi.money.data.db.PersonEntity
import com.itskxi.money.data.db.TransactionEntity
import com.itskxi.money.domain.Currencies
import com.itskxi.money.domain.SplitShare
import com.itskxi.money.domain.TransactionStatus
import com.itskxi.money.domain.TransactionType
import com.itskxi.money.domain.cleanPersonName
import com.itskxi.money.domain.splitProblems
import java.time.Clock
import java.time.LocalDateTime
import java.util.UUID

/** An expense with the parts others owe for it. */
data class SplitBill(val expense: TransactionEntity, val parts: List<TransactionEntity>) {
    /** What was paid in all. */
    val totalSen: Long get() = expense.amountSen + parts.sumOf { it.amountSen }
}

/**
 * Shared bills. The expense keeps only the owner's part, and each other person's part is money lent to
 * them, so the account's balance stays what it was. All pieces carry the same splitGroupId.
 */
class SplitRepository(private val database: MoneyDatabase, private val clock: Clock) {
    private val dao = database.transactionDao()
    private val people = database.personDao()

    /** The expense [entryId] with its parts, or null when it cannot be split. */
    suspend fun bill(entryId: String): SplitBill? = database.withTransaction {
        val expense = dao.byId(entryId)?.takeIf { it.type == TransactionType.EXPENSE && isPlainRinggit(it) } ?: return@withTransaction null
        SplitBill(expense, partsOf(expense))
    }

    /**
     * Splits an expense, or splits it anew. It also confirms the expense: the owner has looked at it.
     *
     * @param shares must have no [splitProblems] with the bill's total.
     * @return false when the expense is gone or cannot be split.
     */
    suspend fun split(entryId: String, shares: List<SplitShare>): Boolean = database.withTransaction {
        val bill = bill(entryId) ?: return@withTransaction false
        val problems = splitProblems(bill.totalSen, shares)
        require(problems.isEmpty()) { "Invalid split: $problems" }
        val now = LocalDateTime.now(clock)
        val expense = bill.expense
        val group = expense.splitGroupId ?: UUID.randomUUID().toString()
        bill.parts.forEach { dao.softDelete(it.id, now) }
        shares.forEach { share ->
            dao.upsert(
                TransactionEntity(
                    id = UUID.randomUUID().toString(),
                    type = TransactionType.LEND,
                    occurredAt = expense.occurredAt,
                    accountId = expense.accountId,
                    personId = share.personId ?: people.findOrCreate(requireNotNull(cleanPersonName(share.personName)), now),
                    amountSen = share.amountSen,
                    note = expense.note,
                    splitGroupId = group,
                    createdAt = now,
                    updatedAt = now,
                ),
            )
        }
        dao.upsert(
            expense.copy(
                amountSen = bill.totalSen - shares.sumOf { it.amountSen },
                status = TransactionStatus.CONFIRMED,
                splitGroupId = group,
                updatedAt = now,
            ),
        )
        true
    }

    /** Puts a split bill back together. @return false when it was not split. */
    suspend fun unsplit(entryId: String): Boolean = database.withTransaction {
        val bill = bill(entryId)?.takeIf { it.parts.isNotEmpty() } ?: return@withTransaction false
        val now = LocalDateTime.now(clock)
        bill.parts.forEach { dao.softDelete(it.id, now) }
        dao.upsert(bill.expense.copy(amountSen = bill.totalSen, splitGroupId = null, updatedAt = now))
        true
    }

    /**
     * Turns income into money that a person paid back, so it settles what they owe and no longer counts
     * as income. It also confirms the entry.
     *
     * @return false when the entry is gone or is not income in ringgit.
     */
    suspend fun markAsPaidBack(entryId: String, personId: String?, personName: String): Boolean = database.withTransaction {
        val entry = dao.byId(entryId)?.takeIf { it.type == TransactionType.INCOME && isPlainRinggit(it) } ?: return@withTransaction false
        val name = cleanPersonName(personName)
        if (personId == null && name == null) return@withTransaction false
        val now = LocalDateTime.now(clock)
        dao.upsert(
            entry.copy(
                type = TransactionType.COLLECT,
                status = TransactionStatus.CONFIRMED,
                categoryId = null,
                personId = personId ?: people.findOrCreate(name!!, now),
                updatedAt = now,
            ),
        )
        true
    }

    private suspend fun partsOf(expense: TransactionEntity): List<TransactionEntity> =
        expense.splitGroupId?.let { dao.inSplitGroup(it) }.orEmpty().filter { it.id != expense.id }

    /** IOUs are in ringgit only. */
    private suspend fun isPlainRinggit(entry: TransactionEntity): Boolean =
        entry.originalCurrency == null && database.accountDao().byId(entry.accountId)?.currency == Currencies.home
}

/** The id of the person called [name] (cleaned already), adding them when they are new. */
internal suspend fun PersonDao.findOrCreate(name: String, now: LocalDateTime): String {
    byName(name)?.let { return it.id }
    val id = UUID.randomUUID().toString()
    upsert(PersonEntity(id = id, name = name, createdAt = now, updatedAt = now))
    return id
}
