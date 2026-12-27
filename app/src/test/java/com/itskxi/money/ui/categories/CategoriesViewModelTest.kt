package com.itskxi.money.ui.categories

import androidx.lifecycle.ViewModel
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.itskxi.money.data.AccountRepository
import com.itskxi.money.data.BudgetRepository
import com.itskxi.money.data.CategoryRepository
import com.itskxi.money.data.CategoryRepository.SaveResult
import com.itskxi.money.data.InMemoryUiPreferences
import com.itskxi.money.data.RecurringRepository
import com.itskxi.money.data.TransactionRepository
import com.itskxi.money.data.db.MoneyDatabase
import com.itskxi.money.data.testFxRates
import com.itskxi.money.domain.AccountDraft
import com.itskxi.money.domain.AccountType
import com.itskxi.money.domain.CategoryKind
import com.itskxi.money.domain.EntryDraft
import com.itskxi.money.domain.RecurringDraft
import com.itskxi.money.domain.RepeatUnit
import com.itskxi.money.domain.TransactionType
import com.itskxi.money.domain.moved
import com.itskxi.money.ui.closeAfter
import com.itskxi.money.ui.stats.StatsViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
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
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class CategoriesViewModelTest {

    private val clock: Clock = Clock.fixed(Instant.parse("2026-12-20T12:00:00Z"), ZoneOffset.ofHours(8))
    private lateinit var db: MoneyDatabase
    private lateinit var categories: CategoryRepository
    private lateinit var viewModel: CategoriesViewModel

    /** Made inside a test, and stopped after it. */
    private val others = mutableListOf<ViewModel>()

    @Before
    fun setUp() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), MoneyDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        categories = CategoryRepository(db, clock).also { it.seedDefaultsIfEmpty() }
        viewModel = CategoriesViewModel(categories)
    }

    @After
    fun tearDown() {
        db.closeAfter(viewModel, *others.toTypedArray())
        Dispatchers.resetMain()
    }

    private suspend fun state(predicate: (CategoriesUiState) -> Boolean = { true }) =
        viewModel.state.first { !it.loading && predicate(it) }

    @Test
    fun addsAtBothLevels() = runTest {
        state()
        viewModel.add(null, "  Pets ", "tag")
        val pets = state { s -> s.active.any { it.name == "Pets" } }.active.last()
        assertEquals("Pets", pets.name)
        viewModel.add(pets.id, "Vet", "food")
        val vet = state { s -> s.active.last().children.isNotEmpty() }.active.last().children.single()
        assertEquals("tag", vet.iconKey)

        viewModel.update(pets.id, "Pets", "gem")
        state { s -> s.active.last().iconKey == "gem" }
        assertEquals("gem", db.categoryDao().byId(vet.id)?.iconKey)
        assertFalse(categories.observe(CategoryKind.INCOME).first().any { it.name == "Pets" })
    }

    @Test
    fun refusesANameUsedAtTheSamePlace() = runTest {
        state()
        viewModel.add("expense.food", "MEALS", "food")
        assertEquals(CategoriesEvent.NameTaken("MEALS"), viewModel.events.first())
        assertEquals(SaveResult.Saved, categories.add(CategoryKind.EXPENSE, "expense.transport", "Meals", "x"))
        assertEquals(SaveResult.Saved, categories.update("expense.food.meals", "meals", "food"))
        assertEquals(SaveResult.Invalid, categories.update("expense.food.meals", " ", "food"))
        assertEquals("food", db.categoryDao().byId("expense.food.meals")?.iconKey)
    }

    @Test
    fun archivedCategoriesLeaveTheGridButKeepTheirEntries() = runTest {
        val accounts = AccountRepository(db, clock)
        val wallet = accounts.create(AccountDraft("Wallet", AccountType.EWALLET, "bank"))
        val ledger = TransactionRepository(db, clock)
        ledger.add(EntryDraft(TransactionType.EXPENSE, 900, "expense.dating", wallet, occurredAt = LocalDateTime.now(clock)))

        state()
        viewModel.setArchived("expense.dating", true)
        val after = state { it.archived.isNotEmpty() }
        assertEquals("expense.dating", after.archived.single().id)
        assertTrue(viewModel.events.first() is CategoriesEvent.Archived)
        assertFalse(categories.observe(CategoryKind.EXPENSE).first().any { it.id == "expense.dating" })

        val stats = StatsViewModel(ledger, accounts, categories, InMemoryUiPreferences(), testFxRates(clock), BudgetRepository(db, clock), clock).also(others::add)
        assertEquals("Dating", stats.state.first { !it.loading }.categories.single().name)

        viewModel.setArchived("expense.dating", false)
        state { it.archived.isEmpty() }
    }

    @Test
    fun mergingMovesEverythingAndCanBeUndone() = runTest {
        val wallet = AccountRepository(db, clock).create(AccountDraft("Wallet", AccountType.EWALLET, "bank"))
        val ledger = TransactionRepository(db, clock)
        val recurring = RecurringRepository(db, testFxRates(clock), clock)
        val now = LocalDateTime.now(clock)
        // More than fit into one statement.
        repeat(1_100) { ledger.add(EntryDraft(TransactionType.EXPENSE, 100, "expense.food.snacks", wallet, occurredAt = now)) }
        val deleted = ledger.observeAllActive().first().first().id.also { ledger.delete(it) }
        ledger.add(EntryDraft(TransactionType.EXPENSE, 700, "expense.food.meals", wallet, occurredAt = now))
        recurring.add(RecurringDraft(TransactionType.EXPENSE, 300, "expense.food.snacks", wallet, unit = RepeatUnit.MONTH, startOn = LocalDate.of(2027, 1, 5)))
        suspend fun uses() = ledger.observeAllActive().first().groupingBy { it.categoryId }.eachCount()

        state()
        viewModel.merge("expense.food.snacks", "expense.food.meals")
        val event = viewModel.events.first() as CategoriesEvent.Merged
        assertEquals("Snacks & Desserts" to "Meals", event.from to event.into)
        assertEquals(mapOf<String?, Int>("expense.food.meals" to 1_100), uses())
        assertEquals("expense.food.meals", recurring.observe().first().single().categoryId)
        state { s -> s.active.first { it.id == "expense.food" }.let { f -> (f.children + f.archivedChildren).none { it.id == "expense.food.snacks" } } }

        viewModel.undoMerge(event.merge)
        state { s -> s.active.first { it.id == "expense.food" }.children.any { it.id == "expense.food.snacks" } }
        assertEquals(mapOf<String?, Int>("expense.food.snacks" to 1_099, "expense.food.meals" to 1), uses())
        assertEquals("expense.food.snacks", recurring.observe().first().single().categoryId)
        assertTrue(deleted in db.categoryDao().entriesOf("expense.food.snacks"))
    }

    @Test
    fun mergesOnlyWhatStandsSideBySide() = runTest {
        assertNull(categories.merge("expense.food.snacks", "expense.transport.fuel"))
        assertNull(categories.merge("expense.food", "expense.transport"))
        assertNull(categories.merge("expense.food.snacks", "expense.food.snacks"))
        categories.setArchived("expense.food.meals", true)
        assertNull(categories.merge("expense.food.snacks", "expense.food.meals"))
        assertNull(db.categoryDao().byId("expense.food.snacks")?.deletedAt)
    }

    @Test
    fun reorderMovesOnlyWhatWasDragged() = runTest {
        val before = state().active
        val income = categories.observe(CategoryKind.INCOME).first().map { it.id }
        val order = before.map { it.id }.moved(3, 0)
        viewModel.reorder(order)
        val after = state { s -> s.active.map { it.id } == order }
        assertEquals(before[0].children, after.active[1].children)
        assertEquals(income, categories.observe(CategoryKind.INCOME).first().map { it.id })

        viewModel.select("expense.food")
        val food = state { it.selected != null }.selected!!
        val swapped = food.children.map { it.id }.moved(0, 1)
        viewModel.reorder(swapped)
        state { s -> s.selected?.children?.map { it.id } == swapped }
        viewModel.setKind(CategoryKind.INCOME)
        assertNull(state { it.kind == CategoryKind.INCOME }.selected)
    }

    @Test
    fun movedKeepsEverythingElseInOrder() {
        assertEquals(listOf("c", "a", "b", "d"), listOf("a", "b", "c", "d").moved(2, 0))
        assertEquals(listOf("b", "c", "d", "a"), listOf("a", "b", "c", "d").moved(0, 3))
        assertEquals(listOf("a"), listOf("a").moved(0, 1))
    }
}
