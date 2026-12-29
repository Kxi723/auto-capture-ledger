package com.itskxi.money.data

import androidx.room.withTransaction
import com.itskxi.money.data.db.MoneyDatabase
import com.itskxi.money.data.db.RecurringRuleEntity
import com.itskxi.money.data.db.TransactionEntity
import com.itskxi.money.domain.ADD_SHEET_TYPES
import com.itskxi.money.domain.ENTRY_NOTE_MAX
import com.itskxi.money.domain.EntryDraft
import com.itskxi.money.domain.EntrySource
import com.itskxi.money.domain.RecurringDraft
import com.itskxi.money.domain.TransactionStatus
import com.itskxi.money.domain.TransactionType
import com.itskxi.money.domain.amounts
import com.itskxi.money.domain.foreignCurrencies
import com.itskxi.money.domain.nextRepeat
import com.itskxi.money.domain.problems
import kotlinx.coroutines.flow.Flow
import java.time.Clock
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.UUID

/** Rules for entries that repeat, and the entries made from them. */
class RecurringRepository(
    private val database: MoneyDatabase,
    private val fxRates: FxRates,
    private val clock: Clock,
) {
    private val dao = database.recurringDao()

    /** Every rule that is not deleted, soonest first; paused and finished ones last. */
    fun observe(): Flow<List<RecurringRuleEntity>> = dao.observeActive()

    /**
     * Saves a new rule. Its first entry falls on or after today: dates before today only set the
     * rhythm, so nothing is added for months the owner has already recorded.
     *
     * @param draft must have no [problems].
     */
    suspend fun add(draft: RecurringDraft): String {
        val now = LocalDateTime.now(clock)
        val id = UUID.randomUUID().toString()
        dao.upsert(
            RecurringRuleEntity(
                id = id, type = draft.type, amountSen = draft.amountSen, accountId = "",
                unit = draft.unit, startOn = draft.startOn, nextOn = null, createdAt = now, updatedAt = now,
            ).with(draft, now),
        )
        generateDue()
        return id
    }

    /** Changes a rule from today on; entries already made stay as they are. @return false if not found. */
    suspend fun update(id: String, draft: RecurringDraft): Boolean {
        val current = dao.byId(id) ?: return false
        dao.upsert(current.with(draft, LocalDateTime.now(clock)))
        generateDue()
        return true
    }

    /** Stops or resumes a rule. Dates that passed while it was paused are skipped. */
    suspend fun setPaused(id: String, paused: Boolean): Boolean {
        val current = dao.byId(id) ?: return false
        dao.upsert(
            current.copy(
                paused = paused,
                nextOn = if (paused) current.nextOn else current.nextFrom(LocalDate.now(clock)),
                updatedAt = LocalDateTime.now(clock),
            ),
        )
        generateDue()
        return true
    }

    /** Removes a rule; the entries it made stay. */
    suspend fun delete(id: String): Boolean = dao.setDeleted(id, LocalDateTime.now(clock), LocalDateTime.now(clock)) > 0

    /** Undoes [delete]. */
    suspend fun restore(id: String): Boolean = dao.setDeleted(id, null, LocalDateTime.now(clock)) > 0

    /**
     * Adds every entry that is due up to today, catching up on days the app was not opened. Safe to
     * call at any time: an entry's id comes from its rule and date, so none is ever added twice, not
     * even one the owner deleted.
     *
     * @return how many entries were added.
     */
    suspend fun generateDue(): Int = database.withTransaction {
        val today = LocalDate.now(clock)
        dao.due(today).sumOf { rule -> generate(rule, today) }
    }

    private suspend fun generate(rule: RecurringRuleEntity, today: LocalDate): Int {
        val accounts = database.accountDao()
        val from = accounts.byId(rule.accountId)?.takeIf { it.deletedAt == null } ?: return 0
        val to = rule.toAccountId?.let { id -> accounts.byId(id)?.takeIf { it.deletedAt == null } ?: return 0 }
        val now = LocalDateTime.now(clock)
        val draft = EntryDraft(
            type = rule.type, amountSen = rule.amountSen, categoryId = rule.categoryId, accountId = rule.accountId,
            toAccountId = rule.toAccountId, occurredAt = now, currency = from.currency,
            rateMicros = fxRates.state.value.rateMicros,
        )
        // Without a rate yet, wait: the rule stays due and is made after the first download.
        if (draft.foreignCurrencies(from.currency, to?.currency).isNotEmpty() && draft.rateMicros == null) return 0
        val amounts = draft.amounts(from.currency, to?.currency)
        var next = rule.nextOn
        var added = 0
        while (next != null && next <= today) {
            val id = dao.insertEntry(
                TransactionEntity(
                    id = "recurring-${rule.id}-$next",
                    type = rule.type,
                    status = if (rule.needsConfirm) TransactionStatus.PENDING else TransactionStatus.CONFIRMED,
                    occurredAt = next.atStartOfDay(),
                    accountId = rule.accountId,
                    toAccountId = rule.toAccountId,
                    categoryId = rule.categoryId,
                    amountSen = amounts.amountSen,
                    toAmountSen = amounts.toAmountSen,
                    fxRateMicros = amounts.fxRateMicros,
                    note = rule.note,
                    source = EntrySource.RECURRING,
                    createdAt = now,
                    updatedAt = now,
                ),
            )
            if (id != -1L) added++
            next = rule.nextFrom(next.plusDays(1))
        }
        dao.upsert(rule.copy(nextOn = next, updatedAt = now))
        return added
    }

    private fun RecurringRuleEntity.nextFrom(date: LocalDate) = nextRepeat(startOn, unit, every, endOn, date)

    private fun RecurringRuleEntity.with(draft: RecurringDraft, now: LocalDateTime): RecurringRuleEntity {
        require(draft.problems().isEmpty() && draft.type in ADD_SHEET_TYPES) { "Invalid recurring entry: ${draft.problems()}" }
        val transfer = draft.type == TransactionType.TRANSFER
        val changed = copy(
            type = draft.type,
            amountSen = draft.amountSen,
            accountId = requireNotNull(draft.accountId),
            toAccountId = draft.toAccountId.takeIf { transfer },
            categoryId = draft.categoryId.takeUnless { transfer },
            note = draft.note?.trim()?.take(ENTRY_NOTE_MAX)?.takeIf { it.isNotEmpty() },
            unit = draft.unit,
            every = draft.every,
            startOn = draft.startOn,
            endOn = draft.endOn,
            needsConfirm = draft.needsConfirm,
            updatedAt = now,
        )
        return changed.copy(nextOn = changed.nextFrom(LocalDate.now(clock)))
    }
}
