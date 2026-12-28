package com.itskxi.money.ui.add

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.itskxi.money.data.AccountRepository
import com.itskxi.money.data.CategoryRepository
import com.itskxi.money.data.SplitRepository
import com.itskxi.money.data.TransactionRepository
import com.itskxi.money.data.db.MoneyDatabase
import com.itskxi.money.data.testFxRates
import com.itskxi.money.domain.AccountDraft
import com.itskxi.money.domain.AccountType
import com.itskxi.money.domain.AmountKeypad
import com.itskxi.money.domain.EntryDraft
import com.itskxi.money.domain.EntryProblem
import com.itskxi.money.domain.SplitShare
import com.itskxi.money.domain.TransactionType
import com.itskxi.money.ui.closeAfter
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
    fun pressingSaveTwiceAddsOneEntry() = runTest {
        repeat(2) { round ->
            viewModel.start()
            awaitState { !it.loading && it.categories.isNotEmpty() && it.amountSen == 0L }
            type("500")
            viewModel.selectCategory("expense.food")
            awaitState { it.canSave && it.amountSen == 500L }
            viewModel.save()
            viewModel.save()
            assertEquals(AddEntryEvent.Saved(wasEdit = false), viewModel.events.first())
            // The next time the sheet opens it saves again.
            assertEquals(round + 1, ledger.observeAllActive().first().count { it.type == TransactionType.EXPENSE })
        }
    }

    @Test
    fun anOldEntryKeepsItsArchivedAccountAndCategory() = runTest {
        val id = ledger.add(EntryDraft(TransactionType.EXPENSE, 700, "expense.social.treats", bank, occurredAt = LocalDateTime.now(clock)))
        accounts.archive(bank)
        CategoryRepository(db, clock).setArchived("expense.social", true)
        viewModel.start(id)
        val old = awaitState { it.isEdit && it.amountSen == 700L && it.categories.isNotEmpty() }
        assertEquals(bank, old.accounts.single { it.id == old.accountId }.id)
        assertEquals("expense.social" to "expense.social.treats", old.selectedTopCategoryId to old.selectedCategoryId)
        // A new entry is not offered them.
        viewModel.start()
        val new = awaitState { !it.isEdit && !it.loading && it.accounts.size == 1 }
        assertEquals(wallet, new.accounts.single().id)
        assertFalse(new.categories.any { it.id == "expense.social" })
    }

    @Test
    fun aSplitBillStaysSpendingInRinggit() = runTest {
        val id = ledger.add(EntryDraft(TransactionType.EXPENSE, 3000, "expense.food", wallet, occurredAt = LocalDateTime.now(clock)))
        SplitRepository(db, clock).split(id, listOf(SplitShare(null, "Alex", 1000)))
        viewModel.start(id)
        awaitState { it.isEdit && it.amountSen == 2000L && it.categories.isNotEmpty() }
        viewModel.selectType(TransactionType.INCOME)
        awaitState { it.type == TransactionType.INCOME }
        viewModel.selectCategory("income.other")
        awaitState { it.canSave }
        viewModel.save()
        assertEquals(AddEntryEvent.StaysSplit, viewModel.events.first())
        assertEquals(TransactionType.EXPENSE, ledger.byId(id)!!.type)
        // Put right, it can be saved after all.
        viewModel.selectType(TransactionType.EXPENSE)
        awaitState { it.type == TransactionType.EXPENSE }
        viewModel.selectCategory("expense.home")
        awaitState { it.canSave }
        viewModel.save()
        assertEquals(AddEntryEvent.Saved(wasEdit = true), viewModel.events.first())
        assertEquals("expense.home", ledger.byId(id)!!.categoryId)
        assertEquals(7000L, accounts.balances()[wallet])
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
    fun anEntryForNextMonthCountsInTheBalanceNow() = runTest {
        val next = LocalDateTime.of(2027, 1, 1, 9, 0)
        ledger.add(EntryDraft(TransactionType.EXPENSE, 500, "expense.other", wallet, occurredAt = LocalDateTime.of(2026, 12, 19, 9, 0)))
        ledger.add(EntryDraft(TransactionType.EXPENSE, 4000, "expense.other", bank, occurredAt = next))

        assertEquals(96000L, accounts.balances()[bank])
        // It has not happened yet, so it is not the account used last.
        assertEquals(wallet, ledger.lastAccountId(TransactionType.EXPENSE))
    }

    @Test
    fun theGivenAccountStaysThroughACategoryAndCanBeChanged() = runTest {
        val now = LocalDateTime.of(2026, 12, 20, 13, 7)
        for (week in 1L..4L) ledger.add(EntryDraft(TransactionType.EXPENSE, 900, "expense.food.meals", wallet, occurredAt = now.minusWeeks(week)))
        viewModel.start(fromId = bank)
        awaitState { !it.loading && it.accountId == bank }
        viewModel.selectCategory("expense.food.meals")
        assertEquals(bank, awaitState { it.selectedCategoryId == "expense.food.meals" }.accountId)
        viewModel.selectAccount(wallet)
        awaitState { it.accountId == wallet }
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
    fun habitsSuggestTheAccountOnly() = runTest {
        val now = LocalDateTime.of(2026, 12, 20, 13, 7)
        for (week in 1L..4L) {
            ledger.add(EntryDraft(TransactionType.EXPENSE, 900, "expense.food.meals", bank, occurredAt = now.minusWeeks(week)))
            ledger.add(EntryDraft(TransactionType.EXPENSE, 6000, "expense.transport.fuel", wallet, occurredAt = now.minusWeeks(week).withHour(21)))
        }
        viewModel.start()
        val state = awaitState { !it.loading && it.categories.isNotEmpty() && it.accounts.size == 2 }
        assertNull(state.selectedCategoryId)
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
