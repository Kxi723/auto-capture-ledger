package com.itskxi.money.ui.ledger

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.itskxi.money.ui.closeAfter
import com.itskxi.money.data.AccountRepository
import com.itskxi.money.data.CategoryRepository
import com.itskxi.money.data.InMemoryUiPreferences
import com.itskxi.money.data.IouRepository
import com.itskxi.money.data.TransactionRepository
import com.itskxi.money.data.db.MoneyDatabase
import com.itskxi.money.data.testFxRates
import com.itskxi.money.data.db.TransactionEntity
import com.itskxi.money.domain.AccountDraft
import com.itskxi.money.domain.AccountType
import com.itskxi.money.domain.CategoryKind
import com.itskxi.money.ui.stats.StatsEntries
import com.itskxi.money.domain.EntryDraft
import com.itskxi.money.domain.TransactionStatus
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
class LedgerViewModelTest {

    private val clock: Clock = Clock.fixed(Instant.parse("2026-12-20T12:00:00Z"), ZoneOffset.ofHours(8))
    private val noon = LocalDateTime.of(2026, 12, 20, 12, 0)
    private lateinit var db: MoneyDatabase
    private lateinit var ledger: TransactionRepository
    private lateinit var viewModel: LedgerViewModel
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
        ledger.add(EntryDraft(TransactionType.EXPENSE, 1320, "expense.food.meals", wallet, occurredAt = noon, note = "Chicken rice"))
        ledger.add(EntryDraft(TransactionType.INCOME, 500000, "income.salary", bank, occurredAt = noon.minusDays(1)))
        ledger.add(EntryDraft(TransactionType.TRANSFER, 5000, null, bank, wallet, 0, noon.minusDays(1).plusHours(1)))
        ledger.add(EntryDraft(TransactionType.EXPENSE, 999, "expense.transport", bank, occurredAt = noon.minusMonths(1)))
        ledger.save(
            TransactionEntity(
                id = "pending-1", type = TransactionType.EXPENSE, status = TransactionStatus.PENDING,
                occurredAt = noon.plusHours(1), accountId = wallet, categoryId = "expense.food",
                amountSen = 450, createdAt = noon, updatedAt = noon,
            ),
        )
        viewModel = LedgerViewModel(ledger, accounts, categories, IouRepository(db, clock), InMemoryUiPreferences(), testFxRates(clock), clock)
    }

    @After
    fun tearDown() {
        db.closeAfter(viewModel)
        Dispatchers.resetMain()
    }

    /** Room emits from its own threads, so this waits in real time (see AccountsViewModelTest). */
    private suspend fun awaitState(predicate: (LedgerUiState) -> Boolean) = viewModel.state.first(predicate)

    @Test
    fun currentMonthIsGroupedAndSummarized() = runTest {
        val state = awaitState { !it.loading }
        assertEquals(YearMonth.of(2026, 12), state.month)
        assertTrue(state.isCurrentMonth)
        assertEquals(1320L + 450L, state.summary.spentSen)
        assertEquals(500000L, state.summary.incomeSen)
        assertEquals(1, state.pendingCount)
        assertEquals(2, state.days.size)
        val today = state.days.first()
        assertEquals(listOf("pending-1"), today.rows.take(1).map { it.id })
        val lunch = today.rows[1]
        assertEquals("Meals", lunch.categoryName)
        assertEquals("Food & Drinks", lunch.parentCategoryName)
        assertEquals("Wallet", lunch.account.name)
        assertEquals("Bank", state.days[1].rows.first { it.type == TransactionType.TRANSFER }.account.name)
    }

    @Test
    fun aCategoryFromStatsShowsItsEntriesInItsMonth() = runTest {
        awaitState { !it.loading }
        val december = YearMonth.of(2026, 12)
        fun request(id: String, whole: Boolean, visit: Int, month: YearMonth = december) = LedgerCategoryRequest(StatsEntries(CategoryKind.EXPENSE, id, whole), month, visit)
        viewModel.setCategory(request("expense.food.meals", false, 1))
        val meals = awaitState { it.categoryFilter != null }
        assertEquals(LedgerCategoryUi("Meals"), meals.categoryFilter)
        assertEquals(1320L to 1, meals.summary.spentSen to meals.days.sumOf { it.rows.size })

        viewModel.setCategory(request("expense.food", true, 2))
        assertEquals(1770L, awaitState { it.categoryFilter == LedgerCategoryUi("Food & Drinks") }.summary.spentSen)
        viewModel.setCategory(request("expense.food", false, 3))
        assertEquals(450L, awaitState { it.categoryFilter?.isGeneral == true }.summary.spentSen)

        val november = december.minusMonths(1)
        viewModel.setCategory(request("expense.transport", true, 4, november))
        assertEquals(999L, awaitState { it.month == november && it.days.isNotEmpty() }.summary.spentSen)
        // Asked for once more after looking at another month, it goes back.
        viewModel.nextMonth()
        awaitState { it.month == december && it.days.isEmpty() }
        viewModel.setCategory(request("expense.transport", true, 5, november))
        awaitState { it.month == november }

        viewModel.setCategory(null)
        assertEquals(november, awaitState { it.categoryFilter == null }.month)
    }

    @Test
    fun previousMonthShowsItsOwnEntries() = runTest {
        awaitState { !it.loading }
        viewModel.previousMonth()
        val november = awaitState { it.month == YearMonth.of(2026, 11) && it.days.isNotEmpty() }
        assertEquals(999L, november.summary.spentSen)
        assertEquals(false, november.isCurrentMonth)
    }

    @Test
    fun theMonthsAroundAreReadyForSwiping() = runTest {
        val state = awaitState { !it.loading }
        assertEquals((10..14).map { YearMonth.of(2026, 1).plusMonths(it - 1L) }.toSet() - state.month, state.nearby.keys)
        val november = state.page(YearMonth.of(2026, 11))!!
        assertEquals(999L to 1, november.summary.spentSen to november.days.size)
        assertEquals(emptyList<LedgerDayUi>(), state.page(YearMonth.of(2027, 1))!!.days)
        assertNull(state.page(YearMonth.of(2026, 9)))
        // The same page, whether swiped past or shown.
        viewModel.showMonth(november.month)
        assertEquals(november, awaitState { it.month == november.month }.page(november.month))
        // Far away: never an empty page that only waits for its entries.
        viewModel.showMonth(YearMonth.of(2020, 1))
        assertEquals(YearMonth.of(2020, 1), awaitState { it.month.year == 2020 }.month)
    }

    @Test
    fun accountFilterKeepsBothSidesOfTransfers() = runTest {
        awaitState { !it.loading }
        viewModel.setAccountFilter(wallet)
        val state = awaitState { it.accountFilter?.id == wallet }
        val types = state.days.flatMap { it.rows }.map { it.type }.toSet()
        assertEquals(setOf(TransactionType.EXPENSE, TransactionType.TRANSFER), types)
        assertEquals(0L, state.summary.incomeSen)
    }

    @Test
    fun calendarDayNarrowsTheListOnly() = runTest {
        val month = awaitState { !it.loading }
        assertEquals(1770L, month.calendar.days[19].spentSen)
        assertTrue(month.calendar.days[19].hasPending)
        assertTrue(month.calendar.days[19].isToday)

        val payday = LocalDate.of(2026, 12, 19)
        viewModel.selectDay(payday)
        val day = awaitState { it.selectedDay == payday }
        assertEquals(listOf(payday), day.days.map { it.date })
        assertEquals(month.summary, day.summary)
        assertEquals(month.calendar, day.calendar)

        viewModel.selectDay(payday)
        assertEquals(2, awaitState { it.selectedDay == null }.days.size)

        viewModel.selectDay(payday)
        awaitState { it.selectedDay == payday }
        viewModel.previousMonth()
        assertNull(awaitState { it.month == YearMonth.of(2026, 11) }.selectedDay)
        // A day of another month, which fills a week of the calendar, brings its month along.
        viewModel.selectDay(payday)
        val back = awaitState { it.selectedDay == payday }
        assertEquals(YearMonth.of(2026, 12) to listOf(payday), back.month to back.days.map { it.date })
    }

    @Test
    fun calendarHintGoesAwayAfterTheFirstOpening() = runTest {
        assertTrue(awaitState { !it.loading }.showCalendarHint)
        viewModel.calendarOpened()
        awaitState { !it.loading && !it.showCalendarHint }
    }

    @Test
    fun deleteUndoAndConfirm() = runTest {
        val first = awaitState { !it.loading }
        val lunchId = first.days.first().rows.first { it.note == "Chicken rice" }.id

        viewModel.delete(lunchId)
        assertEquals(LedgerEvent.Deleted(lunchId), viewModel.events.first())
        awaitState { state -> state.days.flatMap { it.rows }.none { it.id == lunchId } }
        viewModel.undoDelete(lunchId)
        awaitState { state -> state.days.flatMap { it.rows }.any { it.id == lunchId } }

        viewModel.confirm("pending-1")
        assertEquals(LedgerEvent.Confirmed(1), viewModel.events.first())
        assertEquals(0, awaitState { it.pendingCount == 0 }.pendingCount)
    }
}
