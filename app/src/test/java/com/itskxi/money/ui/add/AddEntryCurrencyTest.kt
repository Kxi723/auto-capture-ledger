package com.itskxi.money.ui.add

import androidx.lifecycle.ViewModel
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.itskxi.money.data.AccountRepository
import com.itskxi.money.data.BudgetRepository
import com.itskxi.money.data.CategoryRepository
import com.itskxi.money.data.CoverStore
import com.itskxi.money.data.FxRates
import com.itskxi.money.data.InMemoryUiPreferences
import com.itskxi.money.data.IouRepository
import com.itskxi.money.data.TransactionRepository
import com.itskxi.money.data.db.MoneyDatabase
import com.itskxi.money.data.testFxRates
import com.itskxi.money.domain.AccountDraft
import com.itskxi.money.domain.AccountType
import com.itskxi.money.domain.Currencies
import com.itskxi.money.domain.CurrencyPair
import com.itskxi.money.domain.EntryProblem
import com.itskxi.money.domain.MYR
import com.itskxi.money.domain.SGD
import com.itskxi.money.domain.TransactionType
import com.itskxi.money.ui.accounts.AccountsViewModel
import com.itskxi.money.ui.closeAfter
import com.itskxi.money.ui.ledger.LedgerViewModel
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
import java.time.ZoneOffset

/** Singapore dollars from the add sheet through to the ledger, accounts and statistics. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class AddEntryCurrencyTest {

    private val clock: Clock = Clock.fixed(Instant.parse("2026-12-20T12:00:00Z"), ZoneOffset.ofHours(8))
    private lateinit var db: MoneyDatabase
    private lateinit var accounts: AccountRepository
    private lateinit var categories: CategoryRepository
    private lateinit var ledger: TransactionRepository
    private lateinit var rates: FxRates
    private lateinit var viewModel: AddEntryViewModel
    private lateinit var card: String
    private lateinit var sgCash: String

    /** Made inside a test, and stopped after it. */
    private val others = mutableListOf<ViewModel>()

    @Before
    fun setUp() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), MoneyDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        accounts = AccountRepository(db, clock)
        categories = CategoryRepository(db, clock).also { it.seedDefaultsIfEmpty() }
        ledger = TransactionRepository(db, clock)
        rates = testFxRates(clock)
        card = accounts.create(AccountDraft("Card", AccountType.BANK, "bank"))
        sgCash = accounts.create(AccountDraft("SG cash", AccountType.CASH, "bank", currency = SGD), openingBalanceSen = 10_000)
        viewModel = AddEntryViewModel(ledger, accounts, categories, rates, clock)
    }

    @After
    fun tearDown() {
        db.closeAfter(viewModel, *others.toTypedArray())
        Dispatchers.resetMain()
    }

    private suspend fun state(predicate: (AddEntryUiState) -> Boolean) = viewModel.state.first { !it.loading && predicate(it) }

    private suspend fun openWith(amount: String) {
        viewModel.start()
        state { it.accounts.size == 2 && it.categories.isNotEmpty() }
        amount.forEach(viewModel::pressKey)
        viewModel.selectCategory("expense.food")
    }

    @Test
    fun sgdOnARinggitCardKeepsBothAmounts() = runTest {
        rates.refresh()
        openWith("1200")
        assertFalse(state { it.amountSen == 1200L }.usesRate)
        viewModel.toggleCurrency()
        val typed = state { it.currency == SGD }
        assertEquals(ConvertedAmountUi(3851, MYR), typed.converted)
        assertEquals(LocalDate.of(2026, 12, 18), typed.rateDate)
        assertTrue(typed.canSave)

        viewModel.setRate(3_300_000)
        val own = state { it.rateMicros == 3_300_000L }
        assertNull(own.rateDate)
        assertEquals(3960L, own.converted?.sen)
        viewModel.save()
        viewModel.events.first()

        val saved = ledger.observeAllActive().first().single { it.type == TransactionType.EXPENSE }
        assertEquals(listOf<Any?>(3960L, 1200L, SGD, 3_300_000L), listOf(saved.amountSen, saved.originalAmountMinor, saved.originalCurrency, saved.fxRateMicros))

        // Editing shows what was typed, with the rate of that day.
        viewModel.start(saved.id)
        val edit = state { it.isEdit }
        assertEquals(listOf<Any?>("1200", SGD, 3_300_000L), listOf(edit.keypadText, edit.currency, edit.rateMicros))
    }

    @Test
    fun needsARateBeforeTheFirstDownload() = runTest {
        openWith("1200")
        viewModel.toggleCurrency()
        val blocked = state { it.currency == SGD }
        assertEquals(setOf(EntryProblem.RateMissing), blocked.problems)
        viewModel.setRate(3_200_000)
        assertTrue(state { it.rateMicros != null }.canSave)
    }

    @Test
    fun currencyFollowsTheAccountUntilTheOwnerChooses() = runTest {
        rates.refresh()
        openWith("500")
        viewModel.selectAccount(sgCash)
        state { it.currency == SGD }
        viewModel.selectAccount(card)
        state { it.currency == MYR }
        viewModel.toggleCurrency()
        viewModel.selectAccount(card)
        state { it.currency == SGD && it.accountId == card }

        rates.setTravelMode(true)
        viewModel.start()
        assertEquals(SGD, state { it.amountSen == 0L }.currency)
    }

    @Test
    fun totalsAreInRinggitEverywhere() = runTest {
        rates.refresh()
        openWith("1200")
        viewModel.selectAccount(sgCash)
        state { it.accountId == sgCash && it.canSave }
        viewModel.save()
        viewModel.events.first()

        val prefs = InMemoryUiPreferences()
        val ious = IouRepository(db, clock)
        val home = AccountsViewModel(accounts, CoverStore(ApplicationProvider.getApplicationContext()), ious, prefs, rates, clock).also(others::add)
            .state.first { !it.loading }
        assertEquals(8_800L, home.cards.single { it.id == sgCash }.balanceSen)
        assertEquals(28_240L, home.totalAssetsSen) // 88.00 x 3.2091

        val book = LedgerViewModel(ledger, accounts, categories, ious, prefs, rates, clock, Dispatchers.Main).also(others::add)
        assertEquals(3851L, book.state.first { !it.loading }.summary.spentSen)
        book.setAccountFilter(sgCash)
        assertEquals(1200L, book.state.first { it.accountFilter != null }.summary.spentSen)

        val stats = StatsViewModel(ledger, accounts, categories, prefs, rates, BudgetRepository(db, clock), clock).also(others::add)
        val all = stats.state.first { !it.loading }
        assertEquals(3851L, all.summary.spentSen)
        assertEquals(3851L, all.categories.single().amountSen)
        assertEquals(all.summary.spentSen, all.pace!!.spent.last())
    }

    @Test
    fun anEntryOfAnEarlierTripKeepsItsCurrencyAndRate() = runTest {
        rates.refresh()
        openWith("1200")
        viewModel.selectAccount(card)
        viewModel.toggleCurrency()
        state { it.currency == SGD && it.rateMicros != null }
        viewModel.save()
        viewModel.events.first()
        val old = ledger.observeAllActive().first().single { it.type == TransactionType.EXPENSE }
        try {
            // Now the owner goes somewhere else.
            Currencies.use(CurrencyPair(MYR, "THB"))
            rates.forget()
            viewModel.start(old.id)
            val edit = state { it.isEdit }
            assertEquals(listOf<Any?>("1200", SGD, SGD, 3_209_100L, true), listOf(edit.keypadText, edit.currency, edit.foreign, edit.rateMicros, edit.canSave))
            viewModel.pressKey('0')
            state { it.amountSen == 12_000L }
            viewModel.save()
            viewModel.events.first()
            val saved = ledger.byId(old.id)!!
            assertEquals(listOf<Any?>(38_509L, 12_000L, SGD, 3_209_100L), listOf(saved.amountSen, saved.originalAmountMinor, saved.originalCurrency, saved.fxRateMicros))

            // Two currencies beside the main one would need two rates, so that cannot be saved.
            viewModel.start(old.id)
            state { it.isEdit && it.currency == SGD }
            val baht = accounts.create(AccountDraft("Baht", AccountType.CASH, "bank", currency = "THB"))
            state { it.accounts.any { account -> account.id == baht } }
            viewModel.selectAccount(baht)
            assertFalse(state { it.accountId == baht }.canSave)
            // The rate of that trip is not taken for another currency.
            viewModel.toggleCurrency()
            val other = state { it.currency == MYR }
            assertNull(other.rateMicros)
            assertEquals("THB", other.foreign)
            viewModel.setRate(130_000)
            val typed = state { it.rateMicros == 130_000L }
            assertEquals("THB" to true, typed.converted?.currency to typed.canSave)
        } finally {
            Currencies.use(Currencies.Usual)
        }
    }
}
