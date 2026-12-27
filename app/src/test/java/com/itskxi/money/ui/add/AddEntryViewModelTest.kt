package com.itskxi.money.ui.add

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.itskxi.money.ui.closeAfter
import com.itskxi.money.data.AccountRepository
import com.itskxi.money.data.CategoryRepository
import com.itskxi.money.data.TransactionRepository
import com.itskxi.money.data.db.MoneyDatabase
import com.itskxi.money.data.testFxRates
import com.itskxi.money.domain.AccountDraft
import com.itskxi.money.domain.AccountType
import com.itskxi.money.domain.AmountKeypad
import com.itskxi.money.domain.EntryDraft
import com.itskxi.money.domain.EntryProblem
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

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class AddEntryViewModelTest {

    private val clock: Clock = Clock.fixed(Instant.parse("2026-12-20T05:07:42Z"), ZoneOffset.ofHours(8))
    private lateinit var db: MoneyDatabase
    private lateinit var accounts: AccountRepository
    private lateinit var ledger: TransactionRepository
    private lateinit var viewModel: AddEntryViewModel
    private lateinit var wallet: String
    private lateinit var bank: String

    @Before
    fun setUp() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), MoneyDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val categories = CategoryRepository(db, clock).also { it.seedDefaultsIfEmpty() }
        accounts = AccountRepository(db, clock)
        ledger = TransactionRepository(db, clock)
        wallet = accounts.create(AccountDraft("Wallet", AccountType.EWALLET, "bank"), 10000)
        bank = accounts.create(AccountDraft("Bank", AccountType.BANK, "bank"), 100000)
        viewModel = AddEntryViewModel(ledger, accounts, categories, testFxRates(clock), clock)
    }

    @After
    fun tearDown() {
        db.closeAfter(viewModel)
        Dispatchers.resetMain()
    }

    /** Room emits from its own threads, so this waits in real time (see AccountsViewModelTest). */
    private suspend fun awaitState(predicate: (AddEntryUiState) -> Boolean) = viewModel.state.first(predicate)

    private fun type(keys: String) = keys.forEach(viewModel::pressKey)

    @Test
    fun newEntryStartsAsAnExpenseNowInTheFirstAccount() = runTest {
        viewModel.start()
        val state = awaitState { !it.loading && it.categories.isNotEmpty() && it.accounts.size == 2 }
        assertEquals(TransactionType.EXPENSE, state.type)
        assertEquals(LocalDateTime.of(2026, 12, 20, 13, 7), state.occurredAt)
        assertEquals(wallet, state.accountId)
        assertEquals(12, state.categories.size)
        assertEquals(setOf(EntryProblem.AmountMissing, EntryProblem.CategoryMissing), state.problems)
        assertFalse(state.canSave)
    }

    @Test
    fun keypadCategoryAndSaveAddAnEntry() = runTest {
        viewModel.start()
        awaitState { !it.loading && it.categories.isNotEmpty() }
        type("1250+300")
        viewModel.selectCategory("expense.food")
        viewModel.selectCategory("expense.food.meals")
        val ready = awaitState { it.selectedCategoryId == "expense.food.meals" && it.amountSen == 1550L }
        assertEquals("expense.food", ready.selectedTopCategoryId)
        assertTrue(ready.showSum)
        assertTrue(ready.canSave)

        viewModel.save()
        assertEquals(AddEntryEvent.Saved(wasEdit = false), viewModel.events.first())
        assertEquals(10000L - 1550, accounts.balances()[wallet])
    }

    @Test
    fun tappingTheSelectedSubCategoryGoesBackToItsParent() = runTest {
        viewModel.start()
        awaitState { !it.loading && it.categories.isNotEmpty() }
        viewModel.selectCategory("expense.food.meals")
        awaitState { it.selectedCategoryId == "expense.food.meals" }
        viewModel.selectCategory("expense.food.meals")
        assertEquals("expense.food", awaitState { it.selectedCategoryId == "expense.food" }.selectedTopCategoryId)
    }

    @Test
    fun transferTabPicksAnotherAccountAndSwaps() = runTest {
        viewModel.start()
        awaitState { !it.loading && it.accounts.size == 2 }
        viewModel.selectType(TransactionType.TRANSFER)
        val transfer = awaitState { it.type == TransactionType.TRANSFER }
        assertTrue(transfer.categories.isEmpty())
        assertEquals(wallet, transfer.accountId)
        assertEquals(bank, transfer.toAccountId)

        viewModel.swapAccounts()
        val swapped = awaitState { it.accountId == bank }
        assertEquals(wallet, swapped.toAccountId)
    }

    @Test
    fun habitsSuggestCategoriesAndTheAccount() = runTest {
        val now = LocalDateTime.of(2026, 12, 20, 13, 7)
        for (week in 1L..4L) {
            ledger.add(EntryDraft(TransactionType.EXPENSE, 900, "expense.food.meals", bank, occurredAt = now.minusWeeks(week)))
            ledger.add(EntryDraft(TransactionType.EXPENSE, 6000, "expense.transport.fuel", wallet, occurredAt = now.minusWeeks(week).withHour(21)))
        }
        viewModel.start()
        val state = awaitState { !it.loading && it.suggestions.isNotEmpty() && it.accounts.size == 2 }
        assertEquals(listOf("Meals", "Fuel"), state.suggestions.map { it.name })
        assertEquals(bank, state.accountId)

        viewModel.selectCategory("expense.transport")
        assertEquals(wallet, awaitState { it.selectedCategoryId == "expense.transport" }.accountId)
        // Once the owner picks an account, it stays.
        viewModel.selectAccount(wallet)
        viewModel.selectCategory("expense.food.meals")
        assertEquals(wallet, awaitState { it.selectedCategoryId == "expense.food.meals" }.accountId)
    }

    @Test
    fun opensAsAnyKind() = runTest {
        viewModel.open(1, null, TransactionType.TRANSFER)
        val state = awaitState { !it.loading && it.accounts.size == 2 }
        assertEquals(listOf(TransactionType.TRANSFER, wallet, bank), listOf(state.type, state.accountId, state.toAccountId))
    }

    @Test
    fun editingLoadsAndUpdatesTheEntry() = runTest {
        viewModel.start()
        awaitState { !it.loading && it.categories.isNotEmpty() }
        type("800")
        viewModel.selectCategory("expense.transport")
        awaitState { it.canSave }
        viewModel.save()
        viewModel.events.first()
        val id = db.transactionDao().allActive().single { it.amountSen == 800L }.id

        viewModel.start(id)
        val editing = awaitState { it.isEdit && !it.loading }
        assertEquals("800", editing.keypadText)
        assertEquals("expense.transport", editing.selectedCategoryId)

        viewModel.pressKey(AmountKeypad.CLEAR)
        type("990")
        awaitState { it.amountSen == 990L }
        viewModel.save()
        assertEquals(AddEntryEvent.Saved(wasEdit = true), viewModel.events.first())
        assertEquals(990L, ledger.byId(id)!!.amountSen)
        assertNull(ledger.byId(id)!!.mealTag)
    }
}
