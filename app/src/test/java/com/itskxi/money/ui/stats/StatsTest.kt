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
import org.junit.Assert.assertTrue
import com.itskxi.money.data.db.TransactionEntity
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
        assertEquals(10500L, state { it.totalSen == 10500L }.pace!!.spent.last())
        preferences.setCountPending(false)
        assertEquals(10000L, state { it.totalSen == 10000L }.pace!!.spent.last())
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

    /** What a tap opens in the ledger must add up to the number that was tapped. */
    @Test
    fun everyNumberIsMadeOfTheEntriesItOpens() = runTest {
        ledger.save(TransactionEntity(id = "lost", type = TransactionType.WRITE_OFF, occurredAt = noon, accountId = bank, categoryId = "expense.other", amountSen = 250, createdAt = noon, updatedAt = noon))
        ledger.save(TransactionEntity(id = "odd", type = TransactionType.EXPENSE, occurredAt = noon, accountId = bank, categoryId = null, amountSen = 40, createdAt = noon, updatedAt = noon))
        val all = ledger.observeAllActive().first().filter { YearMonth.from(it.occurredAt) == december }
        val categories = (db.categoryDao().observeAllByKind(CategoryKind.EXPENSE).first() + db.categoryDao().observeAllByKind(CategoryKind.INCOME).first()).associateBy { it.id }
        fun opened(entries: StatsEntries) = all.filter { it.isPartOf(entries, categories) }
        for (kind in CategoryKind.entries) {
            val ranking = categoryRanking(all, december, kind, categories)
            assertTrue(ranking.isNotEmpty())
            for (category in ranking) {
                assertEquals(category.name, category.entries, opened(StatsEntries(kind, category.id, whole = true)).size)
                for (part in category.children) {
                    val rows = opened(StatsEntries(kind, part.id, whole = false))
                    assertEquals(category.name + part.name, part.entries to part.amountSen, rows.size to rows.sumOf { if (it.type == TransactionType.TRANSFER) it.feeSen else it.amountSen })
                }
            }
        }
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
        viewModel.selectMonth(december.minusMonths(5))
        assertTrue(state { it.month == december.minusMonths(5) }.let { it.trendIsLatest && it.trend.last().month == december })
        // An older one stands among its neighbours: June between March and August.
        viewModel.selectMonth(december.minusMonths(6))
        val june = state { it.month == december.minusMonths(6) }
        assertEquals((3..8).map { YearMonth.of(2026, it) }, june.trend.map { it.month })
        assertEquals(false, june.trendIsLatest)
        viewModel.selectMonth(december.plusMonths(1))
        assertEquals(december.plusMonths(1), state { it.month == december.plusMonths(1) }.trend.last().month)
    }

    @Test
    fun theMonthsBesideAreReadyAndTheSameAsWhenShown() = runTest {
        val december = state()
        assertEquals((-2L..2L).filter { it != 0L }.map { this@StatsTest.december.plusMonths(it) }.toSet(), december.nearby.keys)
        for (month in december.nearby.keys) {
            viewModel.selectMonth(month)
            assertEquals(december.page(month), state { it.month == month }.page(month))
        }
    }

    @Test
    fun paceComparesWithTheMonthsBefore() = runTest {
        val pace = state().pace!!
        assertEquals(31 to 20, pace.days to pace.spent.size)
        // The transfer fee of the 17th, then food on the 18th, 19th and 20th.
        assertEquals(listOf(0L, 100L, 1100L, 3100L, 10000L), pace.spent.takeLast(5))
        // Only November had spending, 7.00 on the 20th; the empty months do not pull the average down.
        assertEquals(listOf(0L, 700L, 700L), listOf(18, 19, 30).map { pace.usual!![it] })
        assertEquals(9300L, pace.differenceSen)

        viewModel.previousMonth()
        val november = state { it.month == december.minusMonths(1) }.pace!!
        assertEquals(30, november.spent.size)
        assertNull(november.usual)
        viewModel.selectMonth(december.plusMonths(1))
        assertNull(state { it.month.year == 2027 }.pace)
    }

    @Test
    fun aLongMonthAgainstAShortOneKeepsItsTotal() = runTest {
        val rows = ledger.observeAllActive().first().filter { it.type == TransactionType.EXPENSE }.take(1)
            .flatMap { listOf(it.copy(amountSen = 900, occurredAt = LocalDateTime.of(2026, 2, 28, 9, 0)), it.copy(amountSen = 100, occurredAt = LocalDateTime.of(2026, 3, 1, 9, 0))) }
        val march = spendingPace(rows, YearMonth.of(2026, 3), LocalDate.of(2026, 5, 1))!!
        assertEquals(listOf(0L, 900L, 900L), listOf(26, 27, 30).map { march.usual!![it] })
        assertEquals(-800L, march.differenceSen)
    }

    private fun categories(vararg shares: Float) = shares.mapIndexed { i, share -> StatsCategoryUi("c$i", "C$i", "other", 100, share, 1, emptyList()) }

    @Test
    fun smallCategoriesShareATile() {
        fun sizes(vararg shares: Float) = tileCategories(categories(*shares)).let { (tiles, small) -> tiles.size to small.size }
        assertEquals(4 to 3, sizes(0.5f, 0.3f, 0.1f, 0.05f, 0.03f, 0.01f, 0.01f))
        assertEquals(3 to 0, sizes(0.94f, 0.04f, 0.02f))
        assertEquals(7 to 0, sizes(0.4f, 0.2f, 0.1f, 0.1f, 0.1f, 0.07f, 0.03f))
        assertEquals(7 to 5, sizes(*FloatArray(12) { 1f / 12 }))
    }

    @Test
    fun theMoreTheDarker() {
        assertEquals(listOf(0, 1, 2, 3, 4), listOf(0.4f, 0.2f, 0.13f, 0.08f, 0.02f).map { tileShade(it, 0.4f) })
        assertEquals(4, tileShade(0.04f, 0.94f))
    }

    @Test
    fun tilesFillTheAreaWithoutOverlap() {
        val height = 282f
        for (weights in listOf(listOf(1f), listOf(0.94f, 0.04f, 0.02f), listOf(0.34f, 0.17f, 0.13f, 0.1f, 0.08f, 0.06f, 0.05f, 0.07f), listOf(0.38f, 0.24f, 0.15f, 0.11f, 0.07f, 0.045f, 0.005f), listOf(0.6f, 0.4f), List(8) { 0.125f })) {
            val places = placeTiles(weights, 332f, height)
            assertEquals(weights.size, places.size)
            assertEquals(1f, places.sumOf { (it.width * it.height).toDouble() }.toFloat(), 0.001f)
            assertTrue(places.all { it.left >= -0.001f && it.top >= -0.001f && it.left + it.width <= 1.001f && it.top + it.height <= 1.001f })
            for ((i, a) in places.withIndex()) for (b in places.drop(i + 1)) {
                val apart = a.left + a.width <= b.left + 0.001f || b.left + b.width <= a.left + 0.001f || a.top + a.height <= b.top + 0.001f || b.top + b.height <= a.top + 0.001f
                assertTrue("$a $b", apart)
            }
            // More money never gets clearly less room.
            assertTrue("$places", places.map { it.width * it.height }.zipWithNext().all { (more, less) -> less <= more * 1.15f })
            // Room for an icon, a name and an amount in each.
            assertTrue(places.all { it.width * 332f >= 77.9f && it.height * height >= 63.9f })
        }
    }

    @Test
    fun percentages() {
        assertEquals(listOf("0%", "<1%", "42%", "100%"), listOf(0f, 0.001f, 0.421f, 1f).map(::percentText))
    }
}
