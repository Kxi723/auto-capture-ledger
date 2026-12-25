package com.itskxi.money.ui.stats

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.itskxi.money.ui.closeAfter
import com.itskxi.money.data.AccountRepository
import com.itskxi.money.data.BudgetRepository
import com.itskxi.money.data.CategoryRepository
import com.itskxi.money.data.InMemoryUiPreferences
import com.itskxi.money.data.TransactionRepository
import com.itskxi.money.data.db.MoneyDatabase
import com.itskxi.money.data.testFxRates
import com.itskxi.money.domain.AccountDraft
import com.itskxi.money.domain.AccountType
import com.itskxi.money.domain.CategoryKind
import com.itskxi.money.domain.EntryDraft
import com.itskxi.money.domain.EntrySource
import com.itskxi.money.domain.TransactionType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneOffset

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class StatsTest {

    private val clock: Clock = Clock.fixed(Instant.parse("2026-12-20T12:00:00Z"), ZoneOffset.ofHours(8))
    private val noon = LocalDateTime.of(2026, 12, 20, 12, 0)
    private val december = YearMonth.of(2026, 12)
    private lateinit var db: MoneyDatabase
    private lateinit var viewModel: StatsViewModel
    private lateinit var ledger: TransactionRepository
    private val preferences = InMemoryUiPreferences()
    private lateinit var wallet: String
    private lateinit var bank: String

    @Before
    fun setUp() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), MoneyDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val categories = CategoryRepository(db, clock).also { it.seedDefaultsIfEmpty() }
        val accounts = AccountRepository(db, clock)
        ledger = TransactionRepository(db, clock)
        wallet = accounts.create(AccountDraft("Wallet", AccountType.EWALLET, "bank"))
        bank = accounts.create(AccountDraft("Bank", AccountType.BANK, "bank"))
        suspend fun expense(sen: Long, category: String, account: String, at: LocalDateTime) =
            ledger.add(EntryDraft(TransactionType.EXPENSE, sen, category, account, occurredAt = at))
        expense(3000, "expense.food.meals", wallet, noon)
        expense(2000, "expense.food.drinks", wallet, noon.minusDays(1))
        expense(1000, "expense.food", wallet, noon.minusDays(2))
        expense(3900, "expense.transport.fuel", bank, noon)
        expense(700, "expense.other", bank, noon.minusMonths(1))
        ledger.add(EntryDraft(TransactionType.INCOME, 100000, "income.salary.basic", bank, occurredAt = noon.minusYears(1)))
        ledger.add(EntryDraft(TransactionType.INCOME, 50000, "income.salary", bank, occurredAt = noon.minusDays(5)))
        ledger.add(EntryDraft(TransactionType.TRANSFER, 20000, null, bank, wallet, 100, noon.minusDays(3)))
        accounts.adjustBalance(wallet, 99999)
        viewModel = StatsViewModel(ledger, accounts, categories, preferences, testFxRates(clock), BudgetRepository(db, clock), clock)
    }

    @After
    fun tearDown() {
        db.closeAfter(viewModel)
        Dispatchers.resetMain()
    }

    private suspend fun state(predicate: (StatsUiState) -> Boolean = { true }) =
        viewModel.state.first { !it.loading && predicate(it) }

    @Test
    fun countsSpendingIncomeAndFeesOnly() = runTest {
        val state = state()
        assertEquals(StatsMonthUi(december, spentSen = 10000, incomeSen = 50000), state.summary)
        assertEquals(6, state.trend.size)
        assertEquals(StatsMonthUi(december.minusMonths(1), spentSen = 700), state.trend[4])
        assertEquals(StatsMonthUi(december.minusMonths(5)), state.trend.first())
    }

    @Test
    fun entriesToConfirmCanBeLeftOut() = runTest {
        ledger.addPending("n1", EntryDraft(TransactionType.EXPENSE, 500, "expense.food", wallet, occurredAt = noon), EntrySource.NOTIFICATION)
        val with = state { it.totalSen == 10500L }.balance.last().balanceSen
        preferences.setCountPending(false)
        assertEquals(with + 500, state { it.totalSen == 10000L }.balance.last().balanceSen)
    }

    @Test
    fun ranksCategoriesWithTheirParts() = runTest {
        val ranking = state().categories
        assertEquals(
            listOf("expense.food" to 6000L, "expense.transport" to 3900L, "expense.finance" to 100L),
            ranking.map { it.id to it.amountSen },
        )
        val food = ranking.first()
        assertEquals(0.6f, food.share, 0.0001f)
        assertEquals(listOf("Meals" to 3000L, "Drinks" to 2000L, null to 1000L), food.children.map { it.name to it.amountSen })
    }

    @Test
    fun switchesMonthKindAndCategory() = runTest {
        viewModel.toggleCategory("expense.food")
        assertEquals("expense.food", state { it.selectedCategoryId != null }.selectedCategoryId)
        viewModel.setKind(CategoryKind.INCOME)
        val income = state { it.kind == CategoryKind.INCOME }
        assertNull(income.selectedCategoryId)
        assertEquals(50000L, income.totalSen)
        // Only the top-level category was used, so there is nothing to open.
        assertEquals(emptyList<Any>(), income.categories.single().children)

        viewModel.previousMonth()
        val november = state { it.month == december.minusMonths(1) }
        assertEquals(false, november.isCurrentMonth)
        assertEquals(emptyList<Any>(), november.categories)
        viewModel.setKind(CategoryKind.EXPENSE)
        assertEquals(listOf("expense.other"), state { it.kind == CategoryKind.EXPENSE }.categories.map { it.id })
        // The bars stay put while a recent month is chosen, and follow an older one.
        assertEquals(december, november.trend.last().month)
        viewModel.selectMonth(december.minusMonths(6))
        assertEquals(december.minusMonths(6), state { it.month == december.minusMonths(6) }.trend.last().month)
    }

    @Test
    fun balanceLineEndsAtTheCurrentBalance() = runTest {
        val total = state().balance
        assertEquals(LocalDate.of(2026, 7, 1), total.first().date)
        // The salary of last year came before the line starts.
        assertEquals(100000L, total.first().balanceSen)
        assertEquals(LocalDate.of(2026, 12, 20), total.last().date)
        val bankNow = 100000L + 50000 - 700 - 3900 - 20100
        assertEquals(bankNow + 99999, total.last().balanceSen)

        viewModel.setBalanceAccount(bank)
        assertEquals(bankNow, state { it.balanceAccountId == bank }.balance.last().balanceSen)
        viewModel.selectMonth(YearMonth.of(2027, 8))
        assertEquals(emptyList<Any>(), state { it.month.year == 2027 }.balance)
    }

    @Test
    fun percentages() {
        assertEquals(listOf("0%", "<1%", "42%", "100%"), listOf(0f, 0.001f, 0.421f, 1f).map(::percentText))
    }
}
