package com.itskxi.money.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.itskxi.money.data.db.AccountEntity
import com.itskxi.money.data.db.MoneyDatabase
import com.itskxi.money.data.db.TransactionEntity
import com.itskxi.money.domain.AccountType
import com.itskxi.money.domain.CategoryKind
import com.itskxi.money.domain.EntrySource
import com.itskxi.money.domain.TransactionStatus
import com.itskxi.money.domain.TransactionType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Clock
import java.time.Instant
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneOffset

/** Runs the real Room schema against an in-memory database (Robolectric, no device needed). */
@RunWith(AndroidJUnit4::class)
class DatabaseTest {

    private val clock: Clock = Clock.fixed(Instant.parse("2026-12-20T12:00:00Z"), ZoneOffset.ofHours(8))
    private val now: LocalDateTime = LocalDateTime.now(clock)
    private lateinit var db: MoneyDatabase

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), MoneyDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun seedsDefaultCategoriesOnlyOnce() = runTest {
        val categories = CategoryRepository(db, clock)

        assertTrue(categories.seedDefaultsIfEmpty())
        assertFalse(categories.seedDefaultsIfEmpty())
        assertEquals(76, db.categoryDao().count())

        val expense = categories.observe(CategoryKind.EXPENSE).first()
        assertEquals("Food & Drinks", expense.first().name)
        assertEquals("expense.food", db.categoryDao().byId("expense.food.meals")?.parentId)
    }

    @Test
    fun monthQueryPendingConfirmationAndSoftDelete() = runTest {
        CategoryRepository(db, clock).seedDefaultsIfEmpty()
        val accounts = AccountRepository(db, clock)
        val ledger = TransactionRepository(db, clock)
        accounts.save(account("wallet", AccountType.EWALLET))
        accounts.save(account("bank", AccountType.BANK))

        ledger.save(tx("opening", TransactionType.ADJUST_UP, "2026-11-01T00:00:00", "wallet", 10_000))
        ledger.save(
            tx("kopi", TransactionType.EXPENSE, "2026-12-20T15:10:00", "wallet", 320, TransactionStatus.PENDING)
                .copy(categoryId = "expense.food.drinks", source = EntrySource.NOTIFICATION),
        )
        ledger.save(
            tx("topUp", TransactionType.TRANSFER, "2026-12-20T19:30:00", "bank", 5_000)
                .copy(toAccountId = "wallet"),
        )

        val december = ledger.observeMonth(YearMonth.of(2026, 12)).first()
        assertEquals(listOf("topUp", "kopi"), december.map { it.id })
        assertEquals(1, ledger.observePendingCount().first())

        // Pending entries count in balances by default.
        assertEquals(mapOf("wallet" to 14_680L, "bank" to -5_000L), accounts.balances())
        assertEquals(15_000L, accounts.balances(includePending = false).getValue("wallet"))

        assertTrue(ledger.confirm("kopi"))
        assertFalse(ledger.confirm("kopi"))
        assertEquals(0, ledger.observePendingCount().first())

        assertTrue(ledger.delete("kopi"))
        assertEquals(listOf("topUp"), ledger.observeMonth(YearMonth.of(2026, 12)).first().map { it.id })
        assertEquals(15_000L, accounts.balances().getValue("wallet"))
    }

    private fun account(id: String, type: AccountType) = AccountEntity(
        id = id, name = id, type = type, currency = "MYR", skinKey = "bank", createdAt = now, updatedAt = now,
    )

    private fun tx(
        id: String,
        type: TransactionType,
        at: String,
        account: String,
        amountSen: Long,
        status: TransactionStatus = TransactionStatus.CONFIRMED,
    ) = TransactionEntity(
        id = id, type = type, status = status, occurredAt = LocalDateTime.parse(at), accountId = account,
        amountSen = amountSen, createdAt = now, updatedAt = now,
    )
}
