package com.itskxi.money.data.backup

import com.itskxi.money.data.db.AccountEntity
import com.itskxi.money.data.db.BudgetEntity
import com.itskxi.money.data.db.CategoryEntity
import com.itskxi.money.data.db.PersonEntity
import com.itskxi.money.data.db.RecurringRuleEntity
import com.itskxi.money.data.db.TransactionEntity
import com.itskxi.money.domain.AccountShape
import com.itskxi.money.domain.AccountType
import com.itskxi.money.domain.CategoryKind
import com.itskxi.money.domain.Currencies
import com.itskxi.money.domain.CurrencyPair
import com.itskxi.money.domain.EntrySource
import com.itskxi.money.domain.MealTag
import com.itskxi.money.domain.RepeatUnit
import com.itskxi.money.domain.TransactionStatus
import com.itskxi.money.domain.TransactionType
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalDateTime

/** Every row of the ledger database, as one backup holds it. */
data class BackupData(
    val accounts: List<AccountEntity>,
    val categories: List<CategoryEntity>,
    val persons: List<PersonEntity>,
    val transactions: List<TransactionEntity>,
    /** Empty in backups made before recurring entries existed. */
    val recurringRules: List<RecurringRuleEntity> = emptyList(),
    /** Empty in backups made before budgets existed. */
    val budgets: List<BudgetEntity> = emptyList(),
    /** Ringgit and Singapore dollars in backups made before there was a choice. */
    val currencies: CurrencyPair = Currencies.Usual,
)

/**
 * Turns [BackupData] into JSON and back. Every column is written by name with plain values
 * (enums by name, times as ISO local date-times, money as whole sen), so a backup stays readable
 * by later versions of the app and by people.
 */
object BackupCodec {

    fun encode(data: BackupData): JSONObject = JSONObject()
        .put("accounts", JSONArray(data.accounts.map(::account)))
        .put("categories", JSONArray(data.categories.map(::category)))
        .put("persons", JSONArray(data.persons.map(::person)))
        .put("transactions", JSONArray(data.transactions.map(::transaction)))
        .put("recurringRules", JSONArray(data.recurringRules.map(::recurringRule)))
        .put("budgets", JSONArray(data.budgets.map(::budget)))
        .put("mainCurrency", data.currencies.home)
        .put("travelCurrency", data.currencies.travel)

    /** @throws org.json.JSONException or IllegalArgumentException when the JSON is not a backup. */
    fun decode(json: JSONObject): BackupData = BackupData(
        accounts = json.getJSONArray("accounts").objects().map(::account),
        categories = json.getJSONArray("categories").objects().map(::category),
        persons = json.getJSONArray("persons").objects().map(::person),
        transactions = json.getJSONArray("transactions").objects().map(::transaction),
        recurringRules = json.optJSONArray("recurringRules")?.objects().orEmpty().map(::recurringRule),
        budgets = json.optJSONArray("budgets")?.objects().orEmpty().map(::budget),
        currencies = if (json.has("mainCurrency")) CurrencyPair(json.getString("mainCurrency"), json.getString("travelCurrency")) else Currencies.Usual,
    )

    private fun account(a: AccountEntity) = JSONObject()
        .put("id", a.id).put("name", a.name).put("type", a.type.name).put("currency", a.currency)
        .put("skinKey", a.skinKey).putOpt("coverImagePath", a.coverImagePath).putOpt("last4", a.last4)
        .put("sortOrder", a.sortOrder).put("archived", a.archived).put("includeInTotal", a.includeInTotal)
        .put("shape", a.shape.name)
        .times(a.createdAt, a.updatedAt, a.deletedAt)

    private fun account(o: JSONObject) = AccountEntity(
        id = o.getString("id"),
        name = o.getString("name"),
        type = AccountType.valueOf(o.getString("type")),
        currency = o.getString("currency"),
        skinKey = o.getString("skinKey"),
        coverImagePath = o.optStringOrNull("coverImagePath"),
        last4 = o.optStringOrNull("last4"),
        sortOrder = o.getInt("sortOrder"),
        archived = o.getBoolean("archived"),
        includeInTotal = o.getBoolean("includeInTotal"),
        createdAt = o.time("createdAt")!!,
        updatedAt = o.time("updatedAt")!!,
        deletedAt = o.time("deletedAt"),
        // Not in backups made before accounts had a shape.
        shape = AccountShape.of(o.optStringOrNull("shape")),
    )

    private fun category(c: CategoryEntity) = JSONObject()
        .put("id", c.id).put("kind", c.kind.name).putOpt("parentId", c.parentId).putOpt("code", c.code)
        .put("name", c.name).put("iconKey", c.iconKey).put("sortOrder", c.sortOrder).put("archived", c.archived)
        .times(c.createdAt, c.updatedAt, c.deletedAt)

    private fun category(o: JSONObject) = CategoryEntity(
        id = o.getString("id"),
        kind = CategoryKind.valueOf(o.getString("kind")),
        parentId = o.optStringOrNull("parentId"),
        code = o.optStringOrNull("code"),
        name = o.getString("name"),
        iconKey = o.getString("iconKey"),
        sortOrder = o.getInt("sortOrder"),
        archived = o.getBoolean("archived"),
        createdAt = o.time("createdAt")!!,
        updatedAt = o.time("updatedAt")!!,
        deletedAt = o.time("deletedAt"),
    )

    private fun person(p: PersonEntity) = JSONObject()
        .put("id", p.id).put("name", p.name).putOpt("note", p.note)
        .times(p.createdAt, p.updatedAt, p.deletedAt)

    private fun person(o: JSONObject) = PersonEntity(
        id = o.getString("id"),
        name = o.getString("name"),
        note = o.optStringOrNull("note"),
        createdAt = o.time("createdAt")!!,
        updatedAt = o.time("updatedAt")!!,
        deletedAt = o.time("deletedAt"),
    )

    private fun transaction(t: TransactionEntity) = JSONObject()
        .put("id", t.id).put("type", t.type.name).put("status", t.status.name)
        .put("occurredAt", t.occurredAt.toString()).put("accountId", t.accountId)
        .putOpt("toAccountId", t.toAccountId).putOpt("categoryId", t.categoryId).putOpt("personId", t.personId)
        .put("amountSen", t.amountSen).putOpt("toAmountSen", t.toAmountSen).put("feeSen", t.feeSen)
        .putOpt("originalAmountMinor", t.originalAmountMinor).putOpt("originalCurrency", t.originalCurrency)
        .putOpt("fxRateMicros", t.fxRateMicros).putOpt("note", t.note).putOpt("mealTag", t.mealTag?.name)
        .put("source", t.source.name).putOpt("captureId", t.captureId).putOpt("splitGroupId", t.splitGroupId)
        .putOpt("importBatchId", t.importBatchId)
        .times(t.createdAt, t.updatedAt, t.deletedAt)

    private fun transaction(o: JSONObject) = TransactionEntity(
        id = o.getString("id"),
        type = TransactionType.valueOf(o.getString("type")),
        status = TransactionStatus.valueOf(o.getString("status")),
        occurredAt = o.time("occurredAt")!!,
        accountId = o.getString("accountId"),
        toAccountId = o.optStringOrNull("toAccountId"),
        categoryId = o.optStringOrNull("categoryId"),
        personId = o.optStringOrNull("personId"),
        amountSen = o.getLong("amountSen"),
        toAmountSen = o.optLongOrNull("toAmountSen"),
        feeSen = o.getLong("feeSen"),
        originalAmountMinor = o.optLongOrNull("originalAmountMinor"),
        originalCurrency = o.optStringOrNull("originalCurrency"),
        fxRateMicros = o.optLongOrNull("fxRateMicros"),
        note = o.optStringOrNull("note"),
        mealTag = o.optStringOrNull("mealTag")?.let(MealTag::valueOf),
        source = EntrySource.valueOf(o.getString("source")),
        captureId = o.optStringOrNull("captureId"),
        splitGroupId = o.optStringOrNull("splitGroupId"),
        importBatchId = o.optStringOrNull("importBatchId"),
        createdAt = o.time("createdAt")!!,
        updatedAt = o.time("updatedAt")!!,
        deletedAt = o.time("deletedAt"),
    )

    private fun recurringRule(r: RecurringRuleEntity) = JSONObject()
        .put("id", r.id).put("type", r.type.name).put("amountSen", r.amountSen).put("accountId", r.accountId)
        .putOpt("toAccountId", r.toAccountId).putOpt("categoryId", r.categoryId).putOpt("note", r.note)
        .put("unit", r.unit.name).put("every", r.every).put("startOn", r.startOn.toString())
        .putOpt("endOn", r.endOn?.toString()).putOpt("nextOn", r.nextOn?.toString())
        .put("needsConfirm", r.needsConfirm).put("paused", r.paused)
        .times(r.createdAt, r.updatedAt, r.deletedAt)

    private fun recurringRule(o: JSONObject) = RecurringRuleEntity(
        id = o.getString("id"),
        type = TransactionType.valueOf(o.getString("type")),
        amountSen = o.getLong("amountSen"),
        accountId = o.getString("accountId"),
        toAccountId = o.optStringOrNull("toAccountId"),
        categoryId = o.optStringOrNull("categoryId"),
        note = o.optStringOrNull("note"),
        unit = RepeatUnit.valueOf(o.getString("unit")),
        every = o.getInt("every"),
        startOn = o.date("startOn")!!,
        endOn = o.date("endOn"),
        nextOn = o.date("nextOn"),
        needsConfirm = o.getBoolean("needsConfirm"),
        paused = o.getBoolean("paused"),
        createdAt = o.time("createdAt")!!,
        updatedAt = o.time("updatedAt")!!,
        deletedAt = o.time("deletedAt"),
    )

    private fun budget(b: BudgetEntity) = JSONObject()
        .put("id", b.id).putOpt("categoryId", b.categoryId).put("amountSen", b.amountSen)
        .times(b.createdAt, b.updatedAt, b.deletedAt)

    private fun budget(o: JSONObject) = BudgetEntity(
        id = o.getString("id"),
        categoryId = o.optStringOrNull("categoryId"),
        amountSen = o.getLong("amountSen"),
        createdAt = o.time("createdAt")!!,
        updatedAt = o.time("updatedAt")!!,
        deletedAt = o.time("deletedAt"),
    )

    private fun JSONObject.date(key: String): LocalDate? = optStringOrNull(key)?.let(LocalDate::parse)

    private fun JSONObject.times(created: LocalDateTime, updated: LocalDateTime, deleted: LocalDateTime?) =
        put("createdAt", created.toString()).put("updatedAt", updated.toString()).putOpt("deletedAt", deleted?.toString())

    private fun JSONObject.time(key: String): LocalDateTime? = optStringOrNull(key)?.let(LocalDateTime::parse)

    private fun JSONObject.optStringOrNull(key: String): String? = if (isNull(key)) null else getString(key)

    private fun JSONObject.optLongOrNull(key: String): Long? = if (isNull(key)) null else getLong(key)

    private fun JSONArray.objects(): List<JSONObject> = (0 until length()).map { getJSONObject(it) }
}
