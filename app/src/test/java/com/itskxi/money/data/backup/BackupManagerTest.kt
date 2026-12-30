package com.itskxi.money.data.backup

import org.json.JSONObject
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.itskxi.money.data.AccountRepository
import com.itskxi.money.data.BudgetRepository
import com.itskxi.money.data.CategoryRepository
import com.itskxi.money.data.TransactionRepository
import com.itskxi.money.data.db.MoneyDatabase
import com.itskxi.money.data.db.RecurringRuleEntity
import com.itskxi.money.domain.RepeatUnit
import com.itskxi.money.domain.AccountDraft
import com.itskxi.money.domain.AccountShape
import com.itskxi.money.domain.AccountType
import com.itskxi.money.domain.EntryDraft
import com.itskxi.money.domain.TransactionType
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(AndroidJUnit4::class)
class BackupManagerTest {

    @get:Rule
    val temp = TemporaryFolder()

    private val clock: Clock = Clock.fixed(Instant.parse("2026-12-21T07:30:00Z"), ZoneOffset.ofHours(8))
    private val noon = LocalDateTime.of(2026, 12, 21, 12, 0)
    private lateinit var db: MoneyDatabase
    private lateinit var covers: File
    private lateinit var backups: BackupManager
    private lateinit var accounts: AccountRepository
    private lateinit var ledger: TransactionRepository

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), MoneyDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        covers = temp.newFolder("covers")
        backups = BackupManager(db, covers, clock)
        accounts = AccountRepository(db, clock)
        ledger = TransactionRepository(db, clock)
    }

    @After
    fun tearDown() = db.close()

    private suspend fun snapshot() = with(db.backupDao()) {
        listOf(accounts().sortedBy { it.id }, categories().sortedBy { it.id }, persons(), transactions().sortedBy { it.id }, recurringRules(), budgets())
    }

    private suspend fun backupBytes(): ByteArray = ByteArrayOutputStream().also { backups.write(it) }.toByteArray()

    @Test
    fun roundTripRestoresEveryRowAndPhoto() = runTest {
        CategoryRepository(db, clock).seedDefaultsIfEmpty()
        val wallet = accounts.create(AccountDraft("Wallet", AccountType.EWALLET, "bank", shape = AccountShape.NOTE), 10000)
        val bank = accounts.create(AccountDraft("Bank", AccountType.BANK, "bank"), 50000)
        val photo = File(covers, "$bank-1.jpg").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        accounts.setCover(bank, photo.absolutePath)
        val lunch = ledger.add(EntryDraft(TransactionType.EXPENSE, 1320, "expense.food.meals", wallet, occurredAt = noon, note = "Chicken rice"))
        val gone = ledger.add(EntryDraft(TransactionType.TRANSFER, 5000, null, bank, wallet, 50, noon))
        ledger.delete(gone)
        db.recurringDao().upsert(
            RecurringRuleEntity(
                id = "rent", type = TransactionType.EXPENSE, amountSen = 80_000, accountId = bank,
                categoryId = "expense.home", note = "Rent", unit = RepeatUnit.MONTH, every = 2,
                startOn = LocalDate.of(2026, 1, 31), endOn = LocalDate.of(2027, 12, 31), nextOn = LocalDate.of(2027, 1, 31),
                needsConfirm = true, paused = true, createdAt = noon, updatedAt = noon,
            ),
        )
        BudgetRepository(db, clock).run { set(null, 200_000); set("expense.food", 60_000); set("expense.home", 1); remove("expense.home") }
        val before = snapshot()

        val bytes = backupBytes()
        val parsed = backups.read(ByteArrayInputStream(bytes))
        assertEquals(2, parsed.info.accounts)
        assertEquals(4, parsed.info.transactions)
        assertEquals(1, parsed.info.covers)
        assertEquals(LocalDateTime.of(2026, 12, 21, 15, 30), parsed.info.createdAt)

        // Change everything, then restore.
        ledger.delete(lunch)
        accounts.create(AccountDraft("Extra", AccountType.CASH, "bank"))
        photo.delete()
        File(covers, "stale.jpg").writeBytes(byteArrayOf(9))
        backups.restore(parsed)

        assertEquals(before, snapshot())
        assertTrue(photo.isFile)
        assertEquals(listOf<Byte>(1, 2, 3), photo.readBytes().toList())
        assertFalse(File(covers, "stale.jpg").exists())
        assertEquals(10000L - 1320, accounts.balances()[wallet])
    }

    @Test
    fun restoreIntoAnEmptyLedger() = runTest {
        CategoryRepository(db, clock).seedDefaultsIfEmpty()
        accounts.create(AccountDraft("Wallet", AccountType.EWALLET, "bank"), 2500)
        val bytes = backupBytes()
        val before = snapshot()

        db.backupDao().clearTransactions()
        db.backupDao().clearCategories()
        db.backupDao().clearAccounts()
        backups.restore(backups.read(ByteArrayInputStream(bytes)))
        assertEquals(before, snapshot())
    }

    @Test
    fun fileNameCarriesTheTime() {
        assertEquals("backup-20261221-1530.zip", backups.fileName())
        val test = BackupManager(db, covers, clock, prefix = BackupManager.prefixFor("com.itskxi.money.dev"))
        assertEquals("backup-dev-20261221-1530.zip", test.fileName())
        assertEquals("backup-", BackupManager.prefixFor("com.itskxi.money"))
        assertEquals(listOf(true, false), listOf(backups, test).map { it.isOwn(backups.fileName()) })
        assertEquals(listOf(false, true), listOf(backups, test).map { it.isOwn(test.fileName()) })
        // Names from before, and other files in the folder.
        assertEquals(listOf(true, false), listOf(backups, test).map { it.isOwn("money-backup-20261227-1935.zip") })
        assertEquals(listOf(false, true), listOf(backups, test).map { it.isOwn("money-backup-dev-20261227-1922.zip") })
        assertTrue(BackupManager.isFromTestApp("money-backup-dev-20261227-1922.zip") && BackupManager.isFromTestApp(test.fileName()))
        assertEquals(listOf(true, true, false, false), listOf("money-backup-20261227-1935.zip", "backup-20261228-0900.zip", "money.zip", "my-backup-1.zip").map(BackupManager::isBackup))
    }

    @Test
    fun rejectsFilesThatAreNotBackups() = runTest {
        assertInvalid(byteArrayOf(1, 2, 3, 4))
        assertInvalid(zipOf("hello.txt" to "hi"))
        accounts.create(AccountDraft("Wallet", AccountType.EWALLET, "bank"), 2500)
        val whole = backupBytes()
        assertInvalid(whole.copyOf(whole.size / 2))
        val account = """{"id":"a","name":"A","type":"BANK","currency":"MYR","skinKey":"bank","sortOrder":0,"archived":false,"includeInTotal":true"""
        val manifest = """{"format":"money-backup","formatVersion":1,"createdAt":"2026-12-21T15:30:00"}"""
        for (dates in listOf("", ""","createdAt":"yesterday","updatedAt":"today"""")) {
            assertInvalid(zipOf("manifest.json" to manifest, "data.json" to """{"accounts":[$account$dates}],"categories":[],"persons":[],"transactions":[]}"""))
        }
        assertInvalid(zipOf("manifest.json" to """{"format":"other"}""", "data.json" to "{}"))
        assertInvalid(zipOf("manifest.json" to """{"format":"money-backup","formatVersion":99,"createdAt":"2026-12-21T15:30"}"""))
        assertInvalid(zipOf("manifest.json" to """{"format":"money-backup","formatVersion":1,"createdAt":"2026-12-21T15:30"}""", "data.json" to "not json"))
    }

    @Test
    fun coverNamesCannotEscapeTheCoversFolder() = runTest {
        val good = backupBytes()
        val parsed = backups.read(ByteArrayInputStream(good))
        assertNotNull(parsed)
        val evil = zipOf(
            "manifest.json" to """{"format":"money-backup","formatVersion":1,"createdAt":"2026-12-21T15:30"}""",
            "data.json" to """{"accounts":[],"categories":[],"persons":[],"transactions":[]}""",
            "covers/../../evil.jpg" to "x",
        )
        val read = backups.read(ByteArrayInputStream(evil))
        backups.restore(read)
        assertFalse(File(covers.parentFile, "evil.jpg").exists())
        assertNull(covers.listFiles()?.firstOrNull { it.name.contains("..") })
    }

    private suspend fun assertInvalid(bytes: ByteArray) {
        try {
            backups.read(ByteArrayInputStream(bytes))
            fail("expected InvalidBackupException")
        } catch (_: InvalidBackupException) {
        }
    }

    private fun zipOf(vararg entries: Pair<String, String>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            entries.forEach { (name, text) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(text.toByteArray())
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }

    @Test
    fun takesTheSettingsForAutomaticPaymentsAlong() = runTest {
        accounts.create(AccountDraft("Bank", AccountType.BANK, "bank"), 100)
        var saved: JSONObject? = JSONObject("""{"apps":[],"rules":{"own":[{"result":"IGNORE","id":"1","app":"a","words":"promo"}]},"accounts":{}}""")
        val restored = mutableListOf<String>()
        val manager = BackupManager(db, covers, clock, autoAdd = { saved }, useAutoAdd = { restored += it.toString() })
        suspend fun bytes() = ByteArrayOutputStream().also { manager.write(it) }.toByteArray()
        val parsed = manager.read(ByteArrayInputStream(bytes()))
        assertEquals(1, parsed.info.rules)
        manager.restore(parsed)
        assertEquals(listOf(saved.toString()), restored)
        // Nothing set up, or something this version cannot read: the ledger is restored all the same.
        for (other in listOf(null, JSONObject("""{"rules":{"own":[{"result":"NEW"}]}}"""))) {
            saved = other
            val next = manager.read(ByteArrayInputStream(bytes()))
            assertEquals(null to 1, next.info.rules to next.info.accounts)
            manager.restore(next)
        }
        assertEquals(1, restored.size)
        assertEquals(1, db.backupDao().accounts().size)
    }
}
