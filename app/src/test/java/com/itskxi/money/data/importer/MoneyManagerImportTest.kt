package com.itskxi.money.data.importer

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.itskxi.money.data.AccountRepository
import com.itskxi.money.data.CategoryRepository
import com.itskxi.money.data.TransactionRepository
import com.itskxi.money.data.db.MoneyDatabase
import com.itskxi.money.domain.AccountDraft
import com.itskxi.money.domain.AccountType
import com.itskxi.money.domain.EntryDraft
import com.itskxi.money.domain.MealTag
import com.itskxi.money.domain.MmSkipReason
import com.itskxi.money.domain.TransactionType
import com.itskxi.money.domain.suggestCategory
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** All rows here are made up; the owner's real export never enters the repository. */
@RunWith(AndroidJUnit4::class)
class MoneyManagerImportTest {

    private val clock: Clock = Clock.fixed(Instant.parse("2026-12-22T04:00:00Z"), ZoneOffset.ofHours(8))
    private lateinit var db: MoneyDatabase
    private lateinit var importer: MoneyManagerImporter
    private lateinit var accounts: AccountRepository

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), MoneyDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        importer = MoneyManagerImporter(db, clock)
        accounts = AccountRepository(db, clock)
    }

    @After
    fun tearDown() = db.close()

    private val sample = listOf(
        // serial 46000 is 2025-12-09; .5 is noon
        row("46000.5", "Wallet", "Food & Dining", "Dining Out", "Rice", "Expense", "12.30", "with tea"),
        row("46000.6", "Bank", "Salary", "Basic", "", "Income", "2000"),
        row("46001.5", "Bank", "Wallet", "", "", "Transfer-Out", "100"),
        row("46002.5", "Wallet", "Receivables", "", "", "Transfer-Out", "5.5", "Alex"),
        row("46003.5", "Bank", "Balance", "Wallet", "", "Expense", "50"),
        row("46003.5002", "Wallet", "转账-From", "Bank", "", "Income", "50"),
        row("46004.5", "Wallet", "Balance", "Shop", "top up", "Expense", "20"),
        row("46005.5", "Wallet", "Modified Bal.", "", "Difference", "Income", "0.02"),
        row("46006.5", "Wallet", "Others", "", "", "Expense", "0"),
        row("46007.5", "Wallet", "Wallet", "", "", "Transfer-Out", "15"),
        row("46388.0", "Bank", "Bills", "Internet", "", "Expense", "99"),
    )

    private suspend fun plan(rows: List<String> = sample) = importer.read(ByteArrayInputStream(xlsx(rows)))

    @Test
    fun turnsRowsIntoEntries() = runTest {
        val plan = plan()
        assertEquals(1, plan.count(TransactionType.EXPENSE))
        assertEquals(1, plan.count(TransactionType.INCOME))
        assertEquals(2, plan.count(TransactionType.TRANSFER))
        assertEquals(1, plan.count(TransactionType.LEND))
        assertEquals(1, plan.count(TransactionType.ADJUST_UP))
        assertEquals(1, plan.count(TransactionType.ADJUST_DOWN))

        val meal = plan.entries.first { it.type == TransactionType.EXPENSE }
        assertEquals(LocalDateTime.of(2025, 12, 9, 12, 0), meal.at)
        assertEquals(1230L, meal.amountSen)
        assertEquals("Rice · with tea", meal.note)
        assertEquals("Alex", plan.entries.first { it.type == TransactionType.LEND }.person)
        val paired = plan.entries.last { it.type == TransactionType.TRANSFER }
        assertEquals("Bank" to "Wallet", paired.account to paired.toAccount)

        assertEquals(
            listOf(MmSkipReason.ZeroAmount, MmSkipReason.SameAccount, MmSkipReason.FutureDate),
            plan.skipped.map { it.reason },
        )
    }

    @Test
    fun rejectsOtherFiles() = runTest {
        assertThrows(InvalidMoneyManagerFileException::class.java) {
            MoneyManagerFile.read(ByteArrayInputStream("hello".toByteArray()))
        }
        assertThrows(InvalidMoneyManagerFileException::class.java) {
            MoneyManagerFile.read(ByteArrayInputStream(xlsx(sample, header = listOf("A", "B"))))
        }
    }

    @Test
    fun importsMatchesBalancesAndUndoes() = runTest {
        CategoryRepository(db, clock).seedDefaultsIfEmpty()
        val bank = accounts.create(AccountDraft("My bank", AccountType.BANK, "bank"), 1000)
        val plan = plan()
        val choices = mapOf("Bank" to AccountChoice(targetId = bank, actualSen = 300000), "Wallet" to AccountChoice(actualSen = 4000))
        val categories = plan.categories.associate { it.key to suggestCategory(it.key).categoryId }

        assertEquals(ImportResult(added = 7, alreadyThere = 0), importer.import(plan, choices, categories))
        val wallet = accounts.observeActive().first().single { it.name == "Wallet" }
        assertEquals(mapOf(bank to 300000L, wallet.id to 4000L), accounts.balances())
        val rows = db.transactionDao().allActive()
        val meal = rows.single { it.type == TransactionType.EXPENSE }
        assertEquals("expense.food.meals", meal.categoryId)
        assertEquals(MealTag.LUNCH, meal.mealTag)
        assertNotNull(rows.single { it.type == TransactionType.LEND }.personId)

        // The same file again adds nothing, even for an entry the owner deleted since.
        TransactionRepository(db, clock).delete(meal.id)
        assertEquals(ImportResult(added = 0, alreadyThere = 7), importer.import(plan, mapOf("Bank" to AccountChoice(bank)), categories))
        assertEquals(1, accounts.observeActive().first().count { it.name == "Wallet" })

        val batch = requireNotNull(importer.observeLastBatch().first())
        importer.undo(batch.batchId)
        assertEquals(listOf(bank), accounts.observeActive().first().map { it.id })
        assertEquals(mapOf(bank to 1000L), accounts.balances())
        assertEquals(0, db.importDao().persons().size)
        assertNull(importer.observeLastBatch().first())

        // After an undo the file can be imported again.
        assertEquals(7, importer.import(plan, choices, categories).added)
        assertEquals(300000L, accounts.balances()[bank])
    }

    @Test
    fun undoKeepsAccountsUsedSince() = runTest {
        CategoryRepository(db, clock).seedDefaultsIfEmpty()
        importer.import(plan(), emptyMap(), emptyMap())
        val wallet = accounts.observeActive().first().single { it.name == "Wallet" }.id
        TransactionRepository(db, clock).add(
            EntryDraft(TransactionType.EXPENSE, 500, "expense.food", wallet, occurredAt = LocalDateTime.of(2026, 12, 22, 9, 0)),
        )
        importer.undo(requireNotNull(importer.observeLastBatch().first()).batchId)
        assertEquals(mapOf(wallet to -500L), accounts.balances())
        assertEquals(listOf(wallet), accounts.observeActive().first().map { it.id })
    }

    /** Local check against a real export: set MM_EXPORT to its path. Prints totals only. */
    @Test
    fun realExport() = runTest {
        val path = System.getenv("MM_EXPORT")
        assumeTrue(path != null)
        CategoryRepository(db, clock).seedDefaultsIfEmpty()
        val plan = File(requireNotNull(path)).inputStream().use { importer.read(it) }
        val known = db.importDao().categoryIds().toSet()
        val suggestions = plan.categories.associate { it.key to suggestCategory(it.key) }
        assertEquals(emptySet<String>(), suggestions.values.map { it.categoryId }.toSet() - known)
        val result = importer.import(plan, emptyMap(), suggestions.mapValues { it.value.categoryId })
        assertEquals(plan.entries.size, result.added)
        val names = accounts.observeAll().first().associate { it.name to it.id }
        assertEquals(plan.accounts.associate { names.getValue(it.name) to it.balanceSen }, accounts.balances())
        File(requireNotNull(System.getenv("MM_REPORT"))).writeText(
            buildString {
                appendLine("entries ${plan.entries.size} types ${plan.entries.groupingBy { it.type }.eachCount()}")
                appendLine("skipped ${plan.skipped.groupingBy { it.reason }.eachCount()}")
                plan.accounts.forEach { appendLine(it) }
                plan.categories.sortedBy { suggestions.getValue(it.key).sure }.forEach { appendLine("${suggestions[it.key]} <- ${it.key.kind} ${it.key.category} / ${it.key.subcategory} x${it.entries}") }
            },
        )
    }

    private fun row(vararg cells: String): String {
        val (date, account, category, sub, note) = cells
        val kind = cells[5]
        val amount = cells[6]
        val description = cells.getOrElse(7) { "" }
        return listOf(date, account, category, sub, note, amount, kind, "", description, amount, "MYR", amount).joinToString("|")
    }

    /** A minimal workbook laid out like Money Manager's: numbers for dates, shared strings for text. */
    private fun xlsx(rows: List<String>, header: List<String> = Header): ByteArray {
        val strings = LinkedHashMap<String, Int>()
        val sheet = buildString {
            append("<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\"><sheetData>")
            (listOf(header) + rows.map { it.split("|") }).forEachIndexed { index, cells ->
                append("<row r=\"${index + 1}\">")
                cells.forEachIndexed { column, value ->
                    val ref = "${'A' + column}${index + 1}"
                    if (index > 0 && column == 0) {
                        append("<c r=\"$ref\"><v>$value</v></c>")
                    } else {
                        append("<c r=\"$ref\" t=\"s\"><v>${strings.getOrPut(value) { strings.size }}</v></c>")
                    }
                }
                append("</row>")
            }
            append("</sheetData></worksheet>")
        }
        val shared = strings.keys.joinToString("", "<sst xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">", "</sst>") {
            "<si><t>${it.replace("&", "&amp;")}</t></si>"
        }
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            listOf("xl/worksheets/sheet1.xml" to sheet, "xl/sharedStrings.xml" to shared).forEach { (name, text) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(text.toByteArray())
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }

    private companion object {
        val Header = listOf(
            "Date", "Account", "Category", "Subcategory", "Note", "MYR",
            "Income/Expense", "Tag", "Description", "Amount", "Currency", "Account",
        )
    }
}
