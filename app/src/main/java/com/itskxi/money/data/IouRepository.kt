package com.itskxi.money.data

import androidx.room.withTransaction
import com.itskxi.money.data.db.MoneyDatabase
import com.itskxi.money.data.db.PersonEntity
import com.itskxi.money.data.db.TransactionEntity
import com.itskxi.money.domain.ENTRY_NOTE_MAX
import com.itskxi.money.domain.IOU_TYPES
import com.itskxi.money.domain.IouDraft
import com.itskxi.money.domain.TransactionType
import com.itskxi.money.domain.cleanPersonName
import com.itskxi.money.domain.problems
import kotlinx.coroutines.flow.Flow
import java.time.Clock
import java.time.LocalDateTime
import java.util.UUID

/** People the owner lends to or borrows from, and the entries between them. */
class IouRepository(private val database: MoneyDatabase, private val clock: Clock) {
    private val people = database.personDao()
    private val transactions = database.transactionDao()

    /** Everyone who is not deleted, by name. */
    fun observePeople(): Flow<List<PersonEntity>> = people.observeActive()

    /** Every IOU entry with a person, oldest first. */
    fun observeEntries(): Flow<List<TransactionEntity>> = transactions.observeIous()

    /**
     * Records a new entry, creating the person when the name is new.
     *
     * @param draft must have no [problems].
     * @return the person's id.
     */
    suspend fun add(draft: IouDraft): String {
        require(draft.problems().isEmpty()) { "Invalid IOU: ${draft.problems()}" }
        return database.withTransaction {
            val now = LocalDateTime.now(clock)
            val personId = personFor(draft, now)
            transactions.upsert(
                TransactionEntity(
                    id = UUID.randomUUID().toString(),
                    type = draft.type,
                    occurredAt = draft.occurredAt,
                    accountId = requireNotNull(draft.accountId),
                    categoryId = categoryFor(draft.type),
                    personId = personId,
                    amountSen = draft.amountSen,
                    note = cleanNote(draft.note),
                    createdAt = now,
                    updatedAt = now,
                ),
            )
            personId
        }
    }

    /**
     * Saves edits to an IOU entry. Status, source and import links are kept.
     *
     * @return false when the entry does not exist, was deleted, or is not an IOU, or when it is a part of a split
     *   bill and [draft] changes its kind, amount or account. Those belong to the bill, see [SplitRepository].
     */
    suspend fun update(entryId: String, draft: IouDraft): Boolean {
        require(draft.problems().isEmpty()) { "Invalid IOU: ${draft.problems()}" }
        return database.withTransaction {
            val current = transactions.byId(entryId)?.takeIf { it.type in IOU_TYPES } ?: return@withTransaction false
            val changesBill = draft.type != current.type || draft.amountSen != current.amountSen || draft.accountId != current.accountId
            if (changesBill && isPartOfBill(current)) return@withTransaction false
            val now = LocalDateTime.now(clock)
            transactions.upsert(
                current.copy(
                    type = draft.type,
                    occurredAt = draft.occurredAt,
                    accountId = requireNotNull(draft.accountId),
                    categoryId = categoryFor(draft.type),
                    personId = personFor(draft, now),
                    amountSen = draft.amountSen,
                    note = cleanNote(draft.note),
                    updatedAt = now,
                ),
            )
            true
        }
    }

    /** True for what someone owes for a bill that is still there. */
    suspend fun isPartOfBill(entryId: String): Boolean = transactions.byId(entryId)?.let { isPartOfBill(it) } == true

    private suspend fun isPartOfBill(entry: TransactionEntity): Boolean =
        entry.splitGroupId?.let { transactions.inSplitGroup(it) }.orEmpty().any { it.type == TransactionType.EXPENSE }

    /** Result of [rename]. */
    enum class RenameResult { Renamed, NameTaken, Invalid }

    /** Renames a person. Refused when someone else has the name; [merge] joins two people. */
    suspend fun rename(personId: String, name: String): RenameResult = database.withTransaction {
        val clean = cleanPersonName(name) ?: return@withTransaction RenameResult.Invalid
        val current = people.byId(personId) ?: return@withTransaction RenameResult.Invalid
        val other = people.byName(clean)
        if (other != null && other.id != personId) return@withTransaction RenameResult.NameTaken
        people.upsert(current.copy(name = clean, updatedAt = LocalDateTime.now(clock)))
        RenameResult.Renamed
    }

    /**
     * Moves every entry of [fromId] to [intoId] and removes [fromId]. Deleted entries move too, so
     * undoing a deletion later still finds its person.
     *
     * @return false when either person does not exist or both are the same.
     */
    suspend fun merge(fromId: String, intoId: String): Boolean = database.withTransaction {
        if (fromId == intoId || people.byId(fromId) == null || people.byId(intoId) == null) return@withTransaction false
        val now = LocalDateTime.now(clock)
        transactions.movePerson(fromId, intoId, now)
        people.softDelete(fromId, now) > 0
    }

    /** Removes a person who has no entries left. @return false when there are entries or no such person. */
    suspend fun deletePerson(personId: String): Boolean =
        people.softDeleteIfUnused(personId, LocalDateTime.now(clock)) > 0

    private suspend fun personFor(draft: IouDraft, now: LocalDateTime): String {
        draft.personId?.let { return it }
        val name = requireNotNull(cleanPersonName(draft.personName))
        return people.findOrCreate(name, now)
    }

    /** Only what is written off counts as spending, so only that has a category. */
    private fun categoryFor(type: TransactionType): String? = if (type == TransactionType.WRITE_OFF) WRITE_OFF_CATEGORY else null

    private fun cleanNote(note: String?): String? = note?.trim()?.take(ENTRY_NOTE_MAX)?.takeIf { it.isNotEmpty() }

    private companion object {
        const val WRITE_OFF_CATEGORY = "expense.other"
    }
}
