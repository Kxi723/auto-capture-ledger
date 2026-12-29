package com.itskxi.money.data

import android.content.Context
import android.content.SharedPreferences
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.itskxi.money.data.backup.BackupManager
import com.itskxi.money.data.db.MoneyDatabase
import com.itskxi.money.domain.AccountDraft
import com.itskxi.money.domain.AccountType
import com.itskxi.money.domain.AiChoices
import com.itskxi.money.domain.Currencies
import com.itskxi.money.domain.CurrencyPair
import com.itskxi.money.domain.EntryDraft
import com.itskxi.money.domain.TransactionType
import com.itskxi.money.domain.parseAiAnswer
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.time.Clock
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class CurrencySettingsTest {
    @get:Rule
    val temp = TemporaryFolder()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val clock: Clock = Clock.fixed(Instant.parse("2026-12-20T04:00:00Z"), ZoneOffset.ofHours(8))
    private lateinit var db: MoneyDatabase
    private lateinit var accounts: AccountRepository

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(context, MoneyDatabase::class.java).allowMainThreadQueries().build()
        accounts = AccountRepository(db, clock)
    }

    @After
    fun tearDown() {
        db.close()
        Currencies.use(Currencies.Usual)
    }

    private fun prefs(): SharedPreferences = context.getSharedPreferences(UUID.randomUUID().toString(), Context.MODE_PRIVATE)

    private suspend fun currencies() = accounts.observeAll().first().associate { it.name to it.currency }

    @Test
    fun anOldPhoneKeepsItsCurrenciesWhereverItIs() {
        CurrencySettings(prefs(), db, isUpdate = true, region = "THB")
        assertEquals(CurrencyPair("MYR", "SGD"), Currencies.pair)
        val fresh = prefs()
        CurrencySettings(fresh, db, isUpdate = false, region = "THB")
        assertEquals(CurrencyPair("THB", "USD"), Currencies.pair)
        // Remembered, also when the phone travels or the app is updated.
        CurrencySettings(fresh, db, isUpdate = true, region = "EUR")
        assertEquals(CurrencyPair("THB", "USD"), Currencies.pair)
    }

    @Test
    fun theMainCurrencyStaysOnceThereIsAnEntry() = runTest {
        var forgotten = 0
        CategoryRepository(db, clock).seedDefaultsIfEmpty()
        val settings = CurrencySettings(prefs(), db) { forgotten++ }
        val wallet = accounts.create(AccountDraft("Wallet", AccountType.CASH, "bank"))
        accounts.create(AccountDraft("Trips", AccountType.CASH, "bank", currency = "SGD"))
        assertTrue(settings.setHome("EUR"))
        assertEquals(CurrencyPair("EUR", "SGD"), Currencies.pair)
        assertEquals(mapOf("Wallet" to "EUR", "Trips" to "SGD"), currencies())
        // The other currency becomes the main one, and the old main one takes its place.
        assertTrue(settings.setHome("SGD"))
        assertEquals(CurrencyPair("SGD", "EUR"), Currencies.pair)
        assertEquals(setOf("SGD"), currencies().values.toSet())
        assertEquals(2 to 2, forgotten to settings.changes.value)

        val ledger = TransactionRepository(db, clock)
        val id = ledger.add(EntryDraft(TransactionType.EXPENSE, 500, "expense.other", wallet, occurredAt = LocalDateTime.of(2026, 12, 20, 9, 0)))
        assertFalse(settings.canChangeHome())
        assertFalse(settings.setHome("USD"))
        assertEquals("SGD", Currencies.home)
        ledger.delete(id)
        assertTrue(settings.setHome("USD"))
    }

    @Test
    fun theSecondCurrencyStaysWhileAnAccountIsInIt() = runTest {
        val settings = CurrencySettings(prefs(), db)
        val trips = accounts.create(AccountDraft("Trips", AccountType.CASH, "bank", currency = "SGD"))
        accounts.archive(trips)
        assertFalse(settings.setTravel("THB"))
        assertFalse(settings.setTravel("MYR"))
        settings.setHome("SGD")
        assertTrue(settings.setTravel("THB"))
        assertEquals(CurrencyPair("SGD", "THB"), Currencies.pair)
    }

    @Test
    fun theAiCanOnlyNameTheCurrenciesInUse() {
        Currencies.use(CurrencyPair("USD", "EUR"))
        val answer = """{"entries":[{"type":"expense","amount":"5.00","currency":"EUR"},{"type":"expense","amount":"6.00","currency":"SGD"}]}"""
        val read = parseAiAnswer(answer, AiChoices(emptyList(), emptyList(), emptyList()), LocalDateTime.of(2026, 12, 20, 12, 0))
        assertEquals(listOf("EUR", "USD"), read.entries.map { it.currency })
    }

    @Test
    fun aBackupBringsItsCurrencies() = runTest {
        val settings = CurrencySettings(prefs(), db)
        val backups = BackupManager(db, temp.root, clock, useCurrencies = settings::change)
        suspend fun bytes() = ByteArrayOutputStream().also { backups.write(it) }.toByteArray()
        val usual = bytes()
        settings.setHome("EUR")
        val other = bytes()
        backups.restore(backups.read(ByteArrayInputStream(usual)))
        assertEquals(CurrencyPair("MYR", "SGD"), Currencies.pair)
        backups.restore(backups.read(ByteArrayInputStream(other)))
        assertEquals(CurrencyPair("EUR", "SGD"), Currencies.pair)
    }
}
