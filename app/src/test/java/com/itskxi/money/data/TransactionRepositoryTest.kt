package com.itskxi.money.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.itskxi.money.data.db.MoneyDatabase
import com.itskxi.money.domain.AccountDraft
import com.itskxi.money.domain.AccountType
import com.itskxi.money.domain.EntryDraft
import com.itskxi.money.domain.EntrySource
import com.itskxi.money.domain.MealTag
import com.itskxi.money.domain.TransactionStatus
import com.itskxi.money.domain.TransactionType
import com.itskxi.money.domain.TransferShortcut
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
import java.time.ZoneOffset

/** Adding and editing entries from the add sheet against the real Room schema. */
@RunWith(AndroidJUnit4::class)
class TransactionRepositoryTest {

    private val clock: Clock = Clock.fixed(Instant.parse("2026-12-20T12:00:00Z"), ZoneOffset.ofHours(8))
    private val lunchTime = LocalDateTime.of(2026, 12, 20, 13, 5)
    private lateinit var db: MoneyDatabase
    private lateinit var ledger: TransactionRepository
    private lateinit var accounts: AccountRepository
    private lateinit var wallet: String
    private lateinit var bank: String

    @Before
    fun setUp() = runTest {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), MoneyDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        CategoryRepository(db, clock).seedDefaultsIfEmpty()
        accounts = AccountRepository(db, clock)
        ledger = TransactionRepository(db, clock)
        wallet = accounts.create(AccountDraft("Wallet", AccountType.EWALLET, "bank"), 10000)
        bank = accounts.create(AccountDraft("Bank", AccountType.BANK, "bank"), 100000)
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun addStoresAConfirmedManualEntryWithMealTag() = runTest {
        val id = ledger.add(
            EntryDraft(TransactionType.EXPENSE, 1320, "expense.food.meals", wallet, occurredAt = lunchTime, note = " Chicken rice "),
        )
        val stored = ledger.byId(id)!!
        assertEquals(TransactionStatus.CONFIRMED, stored.status)
        assertEquals(EntrySource.MANUAL, stored.source)
        assertEquals(MealTag.LUNCH, stored.mealTag)
        assertEquals("Chicken rice", stored.note)
        assertEquals(10000L - 1320, accounts.balances()[wallet])
    }

    @Test
    fun nonFoodExpensesAndIncomeHaveNoMealTag() = runTest {
        val bus = ledger.add(EntryDraft(TransactionType.EXPENSE, 200, "expense.transport", wallet, occurredAt = lunchTime))
        val pay = ledger.add(EntryDraft(TransactionType.INCOME, 500000, "income.salary", bank, occurredAt = lunchTime))
        assertNull(ledger.byId(bus)!!.mealTag)
        assertNull(ledger.byId(pay)!!.mealTag)
    }

    @Test
    fun transferMovesMoneyWithFee() = runTest {
        ledger.add(EntryDraft(TransactionType.TRANSFER, 5000, null, bank, wallet, 50, lunchTime))
        val balances = accounts.balances()
        assertEquals(100000L - 5050, balances[bank])
        assertEquals(10000L + 5000, balances[wallet])
    }

    @Test
    fun updateRewritesTheEntryAndKeepsItsStatus() = runTest {
        val id = ledger.add(EntryDraft(TransactionType.EXPENSE, 1320, "expense.food.meals", wallet, occurredAt = lunchTime))
        val changed = EntryDraft(TransactionType.TRANSFER, 2000, null, bank, wallet, 0, lunchTime.withHour(18))
        assertTrue(ledger.update(id, changed))
        val stored = ledger.byId(id)!!
        assertEquals(TransactionType.TRANSFER, stored.type)
        assertNull(stored.categoryId)
        assertNull(stored.mealTag)
        assertEquals(TransactionStatus.CONFIRMED, stored.status)
        assertFalse(ledger.update("missing", changed))
    }

    @Test
    fun lastAccountAndFrequentTransfers() = runTest {
        assertNull(ledger.lastAccountId(TransactionType.EXPENSE))
        ledger.add(EntryDraft(TransactionType.EXPENSE, 100, "expense.other", bank, occurredAt = lunchTime))
        ledger.add(EntryDraft(TransactionType.EXPENSE, 100, "expense.other", wallet, occurredAt = lunchTime.plusMinutes(1)))
        assertEquals(wallet, ledger.lastAccountId(TransactionType.EXPENSE))

        ledger.add(EntryDraft(TransactionType.TRANSFER, 3000, null, bank, wallet, 0, lunchTime))
        ledger.add(EntryDraft(TransactionType.TRANSFER, 5000, null, bank, wallet, 0, lunchTime.plusHours(1)))
        assertEquals(listOf(TransferShortcut(bank, wallet, 5000)), ledger.frequentTransfers())
    }
}
