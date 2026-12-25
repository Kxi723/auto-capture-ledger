package com.itskxi.money.ui.budgets

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.itskxi.money.data.AccountRepository
import com.itskxi.money.data.BudgetRepository
import com.itskxi.money.data.CategoryRepository
import com.itskxi.money.data.TransactionRepository
import com.itskxi.money.data.db.MoneyDatabase
import com.itskxi.money.domain.AccountDraft
import com.itskxi.money.domain.AccountType
import com.itskxi.money.domain.CategoryKind
import com.itskxi.money.domain.EntryDraft
import com.itskxi.money.domain.TransactionType
import com.itskxi.money.domain.budgetProgress
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneOffset
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class BudgetsTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val clock: Clock = Clock.fixed(Instant.parse("2026-12-20T04:00:00Z"), ZoneOffset.ofHours(8))
    private val today = LocalDate.of(2026, 12, 20)
    private val december = YearMonth.of(2026, 12)
    private lateinit var db: MoneyDatabase
    private lateinit var budgets: BudgetRepository
    private lateinit var ledger: TransactionRepository
    private lateinit var wallet: String

    @Before
    fun setUp() = runTest {
        db = Room.inMemoryDatabaseBuilder(context, MoneyDatabase::class.java).allowMainThreadQueries().build()
        CategoryRepository(db, clock).seedDefaultsIfEmpty()
        budgets = BudgetRepository(db, clock)
        ledger = TransactionRepository(db, clock)
        wallet = AccountRepository(db, clock).create(AccountDraft("Wallet", AccountType.EWALLET, "bank"))
    }

    @After
    fun tearDown() = db.close()

    private suspend fun spend(sen: Long, category: String, at: LocalDateTime = today.atTime(9, 0)) =
        ledger.add(EntryDraft(TransactionType.EXPENSE, sen, category, wallet, occurredAt = at))

    private suspend fun categories() = CategoryRepository(db, clock).observe(CategoryKind.EXPENSE, true).first().associateBy { it.id }

    private suspend fun month() = monthBudgets(budgets.observe().first(), ledger.observeAllActive().first(), categories(), december, today)

    @Test
    fun countsSubcategoriesAndSortsTheFullestFirst() = runTest {
        budgets.set(null, 100_000)
        budgets.set("expense.transport", 10_000)
        budgets.set("expense.food", 10_000)
        spend(3_000, "expense.food.meals")
        spend(4_000, "expense.food")
        spend(1_000, "expense.transport.fuel")
        spend(9_999, "expense.food", today.minusMonths(1).atStartOfDay())
        val month = month()
        assertEquals(8_000L, month.spentSen)
        assertEquals(8_000L, month.total!!.progress.spentSen)
        assertEquals(listOf("expense.food" to 7_000L, "expense.transport" to 1_000L), month.categories.map { it.categoryId to it.progress.spentSen })
    }

    @Test
    fun oneBudgetEachAndRemovedOnesComeBack() = runTest {
        budgets.set("expense.food", 10_000)
        budgets.set("expense.food", 20_000)
        assertEquals(listOf(20_000L), budgets.observe().first().map { it.amountSen })
        budgets.remove("expense.food")
        assertEquals(0, budgets.observe().first().size)
        budgets.set("expense.food", 5_000)
        assertEquals(listOf(5_000L), budgets.observe().first().map { it.amountSen })
    }

    @Test
    fun offersWhatHasNoBudgetWithItsUsualAmount() = runTest {
        budgets.set("expense.food", 10_000)
        for (back in 1L..3L) spend(3_000 * back, "expense.transport.fuel", today.minusMonths(back).atStartOfDay())
        val choices = budgetChoices(budgets.observe().first(), ledger.observeAllActive().first(), categories(), december)
        assertEquals(listOf(null, "expense.transport", "expense.home"), choices.take(3).map { it.categoryId })
        assertEquals(listOf(6_000L, 6_000L, 0L), choices.take(3).map { it.averageSen })
    }

    private fun used(sen: Long, limit: Long = 10_000, month: YearMonth = december) = MonthBudgets(
        month, sen, BudgetUi(null, "", "bills", budgetProgress(limit, sen, month, today)),
    )

    @Test
    fun alertsOnceAtEachLevel() {
        val shown = mutableListOf<Int>()
        val alerts = BudgetAlerts(context.getSharedPreferences(UUID.randomUUID().toString(), Context.MODE_PRIVATE)) { shown += it.percent }
        alerts.check(used(9_000))
        assertEquals(emptyList<Int>(), shown)
        alerts.setEnabled(true)
        // Known when turned on.
        alerts.check(used(8_500))
        alerts.check(used(9_000))
        assertEquals(emptyList<Int>(), shown)
        alerts.check(used(10_000))
        alerts.check(used(7_000))
        alerts.check(used(8_100))
        alerts.check(used(10_500))
        assertEquals(listOf(100), shown)
        // A new month, and straight past both levels.
        alerts.check(used(100, month = december.plusMonths(1)))
        alerts.check(used(20_000, month = december.plusMonths(1)))
        assertEquals(listOf(100, 100), shown)
        // A higher budget counts afresh.
        alerts.check(used(20_000, limit = 24_000, month = december.plusMonths(1)))
        assertEquals(listOf(100, 100, 80), shown)
    }
}
