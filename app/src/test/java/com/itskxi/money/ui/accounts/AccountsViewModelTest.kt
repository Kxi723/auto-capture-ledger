package com.itskxi.money.ui.accounts

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.itskxi.money.ui.closeAfter
import com.itskxi.money.data.AccountRepository
import com.itskxi.money.data.CoverStore
import com.itskxi.money.data.IouRepository
import com.itskxi.money.data.InMemoryUiPreferences
import com.itskxi.money.data.db.MoneyDatabase
import com.itskxi.money.data.testFxRates
import com.itskxi.money.domain.AccountDraft
import com.itskxi.money.domain.AccountShape
import com.itskxi.money.domain.AccountType
import com.itskxi.money.ui.theme.CardSkin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import com.itskxi.money.data.CategoryRepository
import com.itskxi.money.data.TransactionRepository
import com.itskxi.money.domain.EntryDraft
import com.itskxi.money.domain.EntrySource
import com.itskxi.money.domain.TransactionType
import java.time.LocalDateTime
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class AccountsViewModelTest {

    private val clock: Clock = Clock.fixed(Instant.parse("2026-12-20T12:00:00Z"), ZoneOffset.ofHours(8))
    private lateinit var db: MoneyDatabase
    private lateinit var accounts: AccountRepository
    private val preferences = InMemoryUiPreferences()
    private lateinit var viewModel: AccountsViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), MoneyDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        accounts = AccountRepository(db, clock)
        viewModel = AccountsViewModel(
            accounts,
            CoverStore(ApplicationProvider.getApplicationContext()),
            IouRepository(db, clock),
            preferences,
            testFxRates(clock),
            clock,
        )
    }

    @After
    fun tearDown() {
        db.closeAfter(viewModel)
        Dispatchers.resetMain()
    }

    /**
     * Waits for a state matching [predicate]. Room emits from its own threads, so this waits in
     * real time (bounded by runTest's timeout); withTimeout would use virtual time and fire at once.
     */
    private suspend fun awaitState(predicate: (AccountsUiState) -> Boolean): AccountsUiState =
        viewModel.state.first(predicate)

    @Test
    fun keepsANewOrderAndTheShape() = runTest {
        val ids = listOf("One", "Two", "Three").map { accounts.create(AccountDraft(it, AccountType.BANK, "bank")) }
        val old = accounts.create(AccountDraft("Old", AccountType.BANK, "bank")).also { accounts.archive(it) }
        // Two in the same place, as after an import.
        accounts.save(accounts.byId(ids[1])!!.copy(sortOrder = 0))
        viewModel.reorder(listOf(ids[2], ids[0], ids[1]))
        awaitState { state -> state.cards.map { it.name } == listOf("Three", "One", "Two") }
        assertEquals(3, accounts.byId(old)!!.sortOrder)
        viewModel.update(ids[0], AccountDraft("One", AccountType.CASH, "bank", shape = AccountShape.NOTE))
        awaitState { state -> state.cards[1].shape == AccountShape.NOTE }
    }

    @Test
    fun startsLoadingThenShowsEmptyWheel() = runTest {
        assertTrue(viewModel.state.value.loading)
        val state = awaitState { !it.loading }
        assertTrue(state.cards.isEmpty())
        assertEquals(0L, state.totalAssetsSen)
    }

    @Test
    fun cardsCarryBalancesAndTotalSkipsExcludedAccounts() = runTest {
        val wallet = accounts.create(AccountDraft("Wallet", AccountType.EWALLET, "ewallet"), 23640)
        accounts.create(AccountDraft("Card", AccountType.CREDIT_CARD, "silver"), -12000)
        accounts.create(AccountDraft("Gold", AccountType.INVESTMENT, "gold", includeInTotal = false), 110520)

        val state = awaitState { it.cards.size == 3 }
        val first = state.cards.first()
        assertEquals(wallet, first.id)
        assertEquals(CardSkin.EWallet, first.skin)
        assertEquals(23640L, first.balanceSen)
        assertEquals(0L, first.monthInSen)
        assertEquals(23640L - 12000L, state.totalAssetsSen)
    }

    @Test
    fun entriesToConfirmCanBeLeftOut() = runTest {
        val wallet = accounts.create(AccountDraft("Wallet", AccountType.EWALLET, "ewallet"), 10000)
        val category = CategoryRepository(db, clock).also { it.seedDefaultsIfEmpty() }.let { "expense.food" }
        TransactionRepository(db, clock).addPending(
            "n1", EntryDraft(TransactionType.EXPENSE, 1500, category, wallet, occurredAt = LocalDateTime.now(clock)), EntrySource.NOTIFICATION,
        )
        assertEquals(1500L, awaitState { it.totalAssetsSen == 8500L }.cards.single().monthOutSen)
        preferences.setCountPending(false)
        val without = awaitState { it.totalAssetsSen == 10000L && it.cards.single().monthOutSen == 0L }
        assertEquals(10000L, without.cards.single().balanceSen)
        // Adjusting starts from the balance that is shown.
        viewModel.adjustBalance(wallet, 9000)
        assertEquals(9000L, awaitState { it.totalAssetsSen == 9000L }.cards.single().balanceSen)
    }

    @Test
    fun eyeButtonTogglesHiddenAmounts() = runTest {
        awaitState { !it.loading }
        viewModel.toggleHideAmounts()
        assertTrue(awaitState { it.hideAmounts }.hideAmounts)
        assertTrue(preferences.hideAmounts.value)
        viewModel.toggleHideAmounts()
        assertFalse(awaitState { !it.hideAmounts }.hideAmounts)
    }

    @Test
    fun actionsReportTheirResult() = runTest {
        awaitState { !it.loading }
        viewModel.create(AccountDraft(" Savings ", AccountType.BANK, "bank"), 10000, coverSource = null)
        assertEquals(AccountsMessage.Created("Savings"), viewModel.messages.first())

        val id = awaitState { it.cards.size == 1 }.cards.single().id
        viewModel.adjustBalance(id, 12500)
        assertEquals(AccountsMessage.Adjusted(2500, "MYR"), viewModel.messages.first())
        viewModel.adjustBalance(id, 12500)
        assertEquals(AccountsMessage.AlreadyMatches, viewModel.messages.first())

        viewModel.archive(id)
        assertEquals(AccountsMessage.Archived("Savings"), viewModel.messages.first())
        assertTrue(awaitState { it.cards.isEmpty() }.cards.isEmpty())
    }

    @Test
    fun invalidDraftsAreIgnored() = runTest {
        awaitState { !it.loading }
        viewModel.create(AccountDraft("   ", AccountType.CASH, "cash"), 0, coverSource = null)
        assertTrue(accounts.observeActive().first().isEmpty())
    }
}
