package com.itskxi.money.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.itskxi.money.domain.AccountShape
import com.itskxi.money.domain.AccountType
import com.itskxi.money.domain.CategoryKind
import com.itskxi.money.domain.EntrySource
import com.itskxi.money.domain.MealTag
import com.itskxi.money.domain.RepeatUnit
import com.itskxi.money.domain.TransactionStatus
import com.itskxi.money.domain.TransactionType
import java.time.LocalDate
import java.time.LocalDateTime

// Schema v3 (docs/PLAN.md, section 6); v2 added recurring_rules, v3 budgets. Rules for every table:
// - ids are UUID strings (built-in categories use their stable code as id);
// - money is a whole number of sen in a Long, never a floating point number;
// - times are local date-times without a time zone;
// - rows are never hard-deleted: deletedAt marks them, so backups and imports stay consistent.

/** One of the owner's accounts: a bank card, e-wallet, cash, transit card or investment. */
@Entity(tableName = "accounts")
data class AccountEntity(
    @PrimaryKey val id: String,
    val name: String,
    val type: AccountType,
    /** ISO 4217 code: "MYR" or "SGD". */
    val currency: String,
    /** Preset card face key (see ui.theme.CardSkin). */
    val skinKey: String,
    /** App-private path of an uploaded card photo, drawn instead of the preset. */
    val coverImagePath: String? = null,
    /** Last four digits shown on the card face; display only. */
    val last4: String? = null,
    val sortOrder: Int = 0,
    val archived: Boolean = false,
    val includeInTotal: Boolean = true,
    val createdAt: LocalDateTime,
    val updatedAt: LocalDateTime,
    val deletedAt: LocalDateTime? = null,
    /** Proportions of its picture. Added in version 4. */
    @ColumnInfo(defaultValue = "CARD") val shape: AccountShape = AccountShape.CARD,
)

/** A two-level category; [parentId] is null for top-level ones. */
@Entity(
    tableName = "categories",
    foreignKeys = [
        ForeignKey(entity = CategoryEntity::class, parentColumns = ["id"], childColumns = ["parentId"]),
    ],
    indices = [Index("parentId"), Index(value = ["code"], unique = true)],
)
data class CategoryEntity(
    @PrimaryKey val id: String,
    val kind: CategoryKind,
    val parentId: String? = null,
    /** Stable code of a built-in category (e.g. "expense.food.meals"); null for user-made ones. */
    val code: String? = null,
    val name: String,
    /** Key into ui.icons.MoneyIcons. */
    val iconKey: String,
    val sortOrder: Int = 0,
    val archived: Boolean = false,
    val createdAt: LocalDateTime,
    val updatedAt: LocalDateTime,
    val deletedAt: LocalDateTime? = null,
)

/** Someone the owner lends to or borrows from (IOUs). */
@Entity(tableName = "persons")
data class PersonEntity(
    @PrimaryKey val id: String,
    val name: String,
    val note: String? = null,
    val createdAt: LocalDateTime,
    val updatedAt: LocalDateTime,
    val deletedAt: LocalDateTime? = null,
)

/** An entry that repeats, e.g. rent on the 1st of every month. See domain.RecurringDraft for the fields. */
@Entity(
    tableName = "recurring_rules",
    foreignKeys = [
        ForeignKey(entity = AccountEntity::class, parentColumns = ["id"], childColumns = ["accountId"]),
        ForeignKey(entity = AccountEntity::class, parentColumns = ["id"], childColumns = ["toAccountId"]),
        ForeignKey(entity = CategoryEntity::class, parentColumns = ["id"], childColumns = ["categoryId"]),
    ],
    indices = [Index("accountId"), Index("toAccountId"), Index("categoryId")],
)
data class RecurringRuleEntity(
    @PrimaryKey val id: String,
    val type: TransactionType,
    /** In the currency of [accountId]. */
    val amountSen: Long,
    val accountId: String,
    val toAccountId: String? = null,
    val categoryId: String? = null,
    val note: String? = null,
    val unit: RepeatUnit,
    val every: Int = 1,
    val startOn: LocalDate,
    val endOn: LocalDate? = null,
    /** Date of the next entry to make; null when the rule is over. */
    val nextOn: LocalDate?,
    val needsConfirm: Boolean = false,
    val paused: Boolean = false,
    val createdAt: LocalDateTime,
    val updatedAt: LocalDateTime,
    val deletedAt: LocalDateTime? = null,
)

/** What the owner wants to spend at most in every month. */
@Entity(
    tableName = "budgets",
    foreignKeys = [ForeignKey(entity = CategoryEntity::class, parentColumns = ["id"], childColumns = ["categoryId"])],
    indices = [Index("categoryId")],
)
data class BudgetEntity(
    /** The category's id, or [TOTAL_ID]: so each has one budget at most. */
    @PrimaryKey val id: String,
    /** Top-level expense category; null for all spending. */
    val categoryId: String? = null,
    /** In ringgit sen. */
    val amountSen: Long,
    val createdAt: LocalDateTime,
    val updatedAt: LocalDateTime,
    val deletedAt: LocalDateTime? = null,
) {
    companion object {
        const val TOTAL_ID = "total"
    }
}

/** One ledger entry. See [TransactionType] for how each type moves money. */
@Entity(
    tableName = "transactions",
    foreignKeys = [
        ForeignKey(entity = AccountEntity::class, parentColumns = ["id"], childColumns = ["accountId"]),
        ForeignKey(entity = AccountEntity::class, parentColumns = ["id"], childColumns = ["toAccountId"]),
        ForeignKey(entity = CategoryEntity::class, parentColumns = ["id"], childColumns = ["categoryId"]),
        ForeignKey(entity = PersonEntity::class, parentColumns = ["id"], childColumns = ["personId"]),
    ],
    indices = [
        Index("occurredAt"),
        Index("accountId"),
        Index("toAccountId"),
        Index("categoryId"),
        Index("personId"),
        Index("status"),
    ],
)
data class TransactionEntity(
    @PrimaryKey val id: String,
    val type: TransactionType,
    val status: TransactionStatus = TransactionStatus.CONFIRMED,
    val occurredAt: LocalDateTime,
    val accountId: String,
    /** Destination account; transfers only. */
    val toAccountId: String? = null,
    /** Null for transfers, adjustments and IOU entries. */
    val categoryId: String? = null,
    /** Counterparty for LEND, COLLECT, BORROW and REPAY. */
    val personId: String? = null,
    /** Positive amount in the account's currency, in sen. */
    val amountSen: Long,
    /** Amount arriving in [toAccountId] when its currency differs; null means the same as [amountSen]. */
    val toAmountSen: Long? = null,
    /** Transfer fee charged to [accountId]. */
    val feeSen: Long = 0,
    /** Amount as entered in a foreign currency (e.g. SGD), in that currency's minor unit. */
    val originalAmountMinor: Long? = null,
    val originalCurrency: String? = null,
    /** Exchange rate used, times 1,000,000 (3.30 is stored as 3,300,000). */
    val fxRateMicros: Long? = null,
    val note: String? = null,
    val mealTag: MealTag? = null,
    val source: EntrySource = EntrySource.MANUAL,
    /** Screenshot that showed this payment, in entries of versions before 1.8.0. */
    val captureId: String? = null,
    /** Groups the pieces of one split bill (phase 3). */
    val splitGroupId: String? = null,
    /** Money Manager import batch, so a whole import can be undone. */
    val importBatchId: String? = null,
    val createdAt: LocalDateTime,
    val updatedAt: LocalDateTime,
    val deletedAt: LocalDateTime? = null,
)
