package com.itskxi.money.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.itskxi.money.data.db.MoneyDatabase
import com.itskxi.money.data.db.TransactionEntity
import com.itskxi.money.domain.AccountDraft
import com.itskxi.money.domain.AccountFlow
import com.itskxi.money.domain.AccountType
import com.itskxi.money.domain.TransactionType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Clock
import java.time.Instant
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneOffset

/** Account creation, editing, adjustments and archiving against the real Room schema. */
@RunWith(AndroidJUnit4::class)
class AccountRepositoryTest {

    private val clock: Clock = Clock.fixed(Instant.parse("2026-12-20T12:00:00Z"), ZoneOffset.ofHours(8))
    private val now: LocalDateTime = LocalDateTime.now(clock)
    private lateinit var db: MoneyDatabase
    private lateinit var accounts: AccountRepository

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), MoneyDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        accounts = AccountRepository(db, clock)
    }

    @After
    fun tearDown() = db.close()

    private fun draft(name: String, type: AccountType = AccountType.BANK) =
        AccountDraft(name = name, type = type, skinKey = "bank", last4 = " 2048 ")

    private suspend fun entriesOf(accountId: String) =
        db.transactionDao().allActive().filter { it.accountId == accountId }

    @Test
    fun createStoresCleanFieldsAndOpeningBalanceAsAdjustment() = runTest {
        val id = accounts.create(draft("  Savings "), openingBalanceSen = 481255)

        val stored = accounts.byId(id)!!
        assertEquals("Savings", stored.name)
        assertEquals("2048", stored.last4)
        assertEquals("MYR", stored.currency)
        assertEquals(now, stored.createdAt)

        val opening = entriesOf(id).single()
        assertEquals(TransactionType.ADJUST_UP, opening.type)
        assertEquals(481255L, opening.amountSen)
        assertEquals(AccountRepository.OPENING_BALANCE_NOTE, opening.note)
        assertEquals(481255L, accounts.balances()[id])
    }

    @Test
    fun negativeOpeningBalanceIsMoneyOwed() = runTest {
        val id = accounts.create(draft("Card", AccountType.CREDIT_CARD), openingBalanceSen = -12000)
        assertEquals(TransactionType.ADJUST_DOWN, entriesOf(id).single().type)
        assertEquals(-12000L, accounts.balances()[id])
    }

    @Test
    fun zeroOpeningBalanceWritesNoEntry() = runTest {
        val id = accounts.create(draft("Cash", AccountType.CASH))
        assertTrue(entriesOf(id).isEmpty())
    }

    @Test
    fun newAccountsGoToTheEndOfTheWheel() = runTest {
        val first = accounts.create(draft("First"))
        val second = accounts.create(draft("Second"))
        assertEquals(listOf(first, second), accounts.observeActive().first().map { it.id })
        assertEquals(1, accounts.byId(second)!!.sortOrder)
    }

    @Test
    fun updateChangesDetailsButNotBalance() = runTest {
        val id = accounts.create(draft("Savings"), openingBalanceSen = 1000)
        val edited = AccountDraft("Main bank", AccountType.BANK, "silver", last4 = null, includeInTotal = false)

        assertTrue(accounts.update(id, edited))
        val stored = accounts.byId(id)!!
        assertEquals("Main bank", stored.name)
        assertEquals("silver", stored.skinKey)
        assertNull(stored.last4)
        assertFalse(stored.includeInTotal)
        assertEquals(1000L, accounts.balances()[id])
        assertFalse(accounts.update("missing", edited))
    }

    @Test
    fun adjustBalanceRecordsOnlyTheDifference() = runTest {
        val id = accounts.create(draft("Wallet", AccountType.EWALLET), openingBalanceSen = 10000)

        assertEquals(-2360L, accounts.adjustBalance(id, 7640))
        assertEquals(7640L, accounts.balances()[id])
        assertEquals(500L, accounts.adjustBalance(id, 8140))
        assertEquals(8140L, accounts.balances()[id])

        assertEquals(0L, accounts.adjustBalance(id, 8140))
        val adjustments = entriesOf(id).filter { it.note == AccountRepository.ADJUSTMENT_NOTE }
        assertEquals(
            setOf(TransactionType.ADJUST_DOWN to 2360L, TransactionType.ADJUST_UP to 500L),
            adjustments.map { it.type to it.amountSen }.toSet(),
        )
        assertEquals(2, adjustments.size)
    }

    @Test
    fun archiveHidesFromWheelAndKeepsEntries() = runTest {
        val id = accounts.create(draft("Old card"), openingBalanceSen = 500)

        assertTrue(accounts.archive(id))
        assertTrue(accounts.observeActive().first().isEmpty())
        assertEquals(500L, accounts.balances()[id])

        assertTrue(accounts.unarchive(id))
        assertEquals(listOf(id), accounts.observeActive().first().map { it.id })
        assertFalse(accounts.archive("missing"))
    }

    @Test
    fun setCoverReturnsThePreviousPath() = runTest {
        val id = accounts.create(draft("Savings"))
        assertNull(accounts.setCover(id, "/covers/a.jpg"))
        assertEquals("/covers/a.jpg", accounts.setCover(id, "/covers/b.jpg"))
        assertEquals("/covers/b.jpg", accounts.setCover(id, null))
        assertNull(accounts.byId(id)!!.coverImagePath)
    }

    @Test
    fun liveBalancesAndMonthFlows() = runTest {
        val wallet = accounts.create(draft("Wallet", AccountType.EWALLET), openingBalanceSen = 20000)
        val bank = accounts.create(draft("Bank"), openingBalanceSen = 100000)
        val ledger = TransactionRepository(db, clock)
        fun tx(id: String, type: TransactionType, account: String, amount: Long, at: LocalDateTime, to: String? = null) =
            TransactionEntity(
                id = id, type = type, occurredAt = at, accountId = account, toAccountId = to,
                amountSen = amount, createdAt = now, updatedAt = now,
            )
        ledger.save(tx("t1", TransactionType.TRANSFER, bank, 5000, now.minusDays(1), to = wallet))
        ledger.save(tx("t2", TransactionType.EXPENSE, wallet, 1320, now))
        ledger.save(tx("t3", TransactionType.EXPENSE, wallet, 999, now.minusMonths(1)))

        val balances = accounts.observeBalances().first()
        assertEquals(20000L + 5000 - 1320 - 999, balances[wallet])
        assertEquals(100000L - 5000, balances[bank])

        val flows = accounts.observeMonthFlows(YearMonth.of(2026, 12)).first()
        assertEquals(AccountFlow(inSen = 5000, outSen = 1320), flows[wallet])
        assertEquals(AccountFlow(inSen = 0, outSen = 5000), flows[bank])
    }
}
