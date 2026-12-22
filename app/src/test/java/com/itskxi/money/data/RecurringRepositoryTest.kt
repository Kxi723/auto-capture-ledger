package com.itskxi.money.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.itskxi.money.data.db.MoneyDatabase
import com.itskxi.money.domain.AccountDraft
import com.itskxi.money.domain.AccountType
import com.itskxi.money.domain.EntrySource
import com.itskxi.money.domain.RecurringDraft
import com.itskxi.money.domain.RepeatUnit
import com.itskxi.money.domain.SGD
import com.itskxi.money.domain.TransactionStatus
import com.itskxi.money.domain.TransactionType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

@RunWith(AndroidJUnit4::class)
class RecurringRepositoryTest {

    /** A clock the test can move forward. */
    private class MovableClock(var day: LocalDate) : Clock() {
        override fun getZone(): ZoneId = ZoneOffset.UTC
        override fun withZone(zone: ZoneId): Clock = this
        override fun instant(): Instant = day.atTime(12, 0).toInstant(ZoneOffset.UTC)
    }

    private val clock = MovableClock(LocalDate.of(2026, 12, 20))
    private lateinit var db: MoneyDatabase
    private lateinit var rates: FxRates
    private lateinit var recurring: RecurringRepository
    private lateinit var ledger: TransactionRepository
    private lateinit var bank: String
    private lateinit var rent: RecurringDraft

    @Before
    fun setUp() = runTest {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), MoneyDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        CategoryRepository(db, clock).seedDefaultsIfEmpty()
        bank = AccountRepository(db, clock).create(AccountDraft("Bank", AccountType.BANK, "bank"))
        ledger = TransactionRepository(db, clock)
        rates = testFxRates(clock)
        recurring = RecurringRepository(db, rates, clock)
        rent = RecurringDraft(TransactionType.EXPENSE, 80_000, "expense.home", bank, note = " Rent ", startOn = LocalDate.of(2026, 10, 25))
    }

    @After
    fun tearDown() = db.close()

    private suspend fun dates() = ledger.observeAllActive().first().map { it.occurredAt.toLocalDate().toString() }.sorted()

    private suspend fun rule() = recurring.observe().first().single()

    @Test
    fun pastDatesOnlySetTheRhythm() = runTest {
        recurring.add(rent)
        assertTrue(dates().isEmpty())
        assertEquals(LocalDate.of(2026, 12, 25), rule().nextOn)
    }

    @Test
    fun catchesUpOnceWhenTheAppWasClosed() = runTest {
        recurring.add(rent)
        clock.day = LocalDate.of(2027, 2, 26)
        assertEquals(3, recurring.generateDue())
        assertEquals(0, recurring.generateDue())
        assertEquals(listOf("2026-12-25", "2027-01-25", "2027-02-25"), dates())
        val entry = ledger.observeAllActive().first().first()
        assertEquals("Rent", entry.note)
        assertEquals(EntrySource.RECURRING, entry.source)
        assertEquals(TransactionStatus.CONFIRMED, entry.status)
        assertEquals(LocalDate.of(2027, 3, 25), rule().nextOn)
    }

    @Test
    fun deletedEntriesStayDeletedEvenAfterEditing() = runTest {
        val id = recurring.add(rent.copy(startOn = clock.day, needsConfirm = true))
        val entry = ledger.observeAllActive().first().single()
        assertEquals(TransactionStatus.PENDING, entry.status)
        ledger.delete(entry.id)
        recurring.update(id, rent.copy(startOn = clock.day, amountSen = 90_000))
        assertTrue(dates().isEmpty())
        assertEquals(LocalDate.of(2027, 1, 20), rule().nextOn)
    }

    @Test
    fun pausedDatesAreSkipped() = runTest {
        val id = recurring.add(rent)
        recurring.setPaused(id, true)
        clock.day = LocalDate.of(2027, 1, 30)
        assertEquals(0, recurring.generateDue())
        recurring.setPaused(id, false)
        assertTrue(dates().isEmpty())
        assertEquals(LocalDate.of(2027, 2, 25), rule().nextOn)
    }

    @Test
    fun endsAndCanBeDeletedAndRestored() = runTest {
        val id = recurring.add(rent.copy(unit = RepeatUnit.WEEK, startOn = LocalDate.of(2026, 12, 21), endOn = LocalDate.of(2026, 12, 28)))
        recurring.delete(id)
        clock.day = LocalDate.of(2027, 1, 30)
        assertEquals(0, recurring.generateDue())
        recurring.restore(id)
        assertEquals(2, recurring.generateDue())
        assertNull(rule().nextOn)
    }

    @Test
    fun sgdRulesWaitForARate() = runTest {
        val sg = AccountRepository(db, clock).create(AccountDraft("SG", AccountType.BANK, "bank", currency = SGD))
        recurring.add(rent.copy(accountId = sg, amountSen = 1000, startOn = clock.day))
        assertTrue(dates().isEmpty())
        rates.refresh()
        assertEquals(1, recurring.generateDue())
        val entry = ledger.observeAllActive().first().single()
        assertEquals(1000L, entry.amountSen)
        assertEquals(3_209_100L, entry.fxRateMicros)
    }
}
