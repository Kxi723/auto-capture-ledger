package com.itskxi.money.ui.ious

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
import com.itskxi.money.domain.AccountDraft
import com.itskxi.money.domain.AccountType
import com.itskxi.money.domain.IouDraft
import com.itskxi.money.domain.IouTotals
import com.itskxi.money.domain.TransactionType
import com.itskxi.money.ui.stats.monthTotals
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
class IousViewModelTest {

    private val clock: Clock = Clock.fixed(Instant.parse("2026-12-20T12:00:00Z"), ZoneOffset.ofHours(8))
    private val noon = LocalDateTime.of(2026, 12, 20, 12, 0)
    private lateinit var db: MoneyDatabase
    private lateinit var accounts: AccountRepository
    private lateinit var ledger: TransactionRepository
    private lateinit var ious: IouRepository
    private lateinit var viewModel: IousViewModel
    private lateinit var wallet: String
    private lateinit var bank: String

    @Before
    fun setUp() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), MoneyDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        accounts = AccountRepository(db, clock)
        ledger = TransactionRepository(db, clock)
        ious = IouRepository(db, clock)
        wallet = accounts.create(AccountDraft("Wallet", AccountType.EWALLET, "bank"))
        bank = accounts.create(AccountDraft("Bank", AccountType.BANK, "bank"))
        viewModel = IousViewModel(ious, ledger, accounts, InMemoryUiPreferences())
    }

    @After
    fun tearDown() {
        db.closeAfter(viewModel)
        Dispatchers.resetMain()
    }

    private suspend fun state(predicate: (IousUiState) -> Boolean = { true }) =
        viewModel.state.first { !it.loading && predicate(it) }

    private fun draft(type: TransactionType, sen: Long, name: String, at: LocalDateTime = noon, note: String? = null) =
        IouDraft(type, null, name, sen, bank, at, note)

    @Test
    fun startsEmptyWithTheFirstAccountChosen() = runTest {
        val state = state()
        assertTrue(state.people.isEmpty())
        assertEquals(wallet, state.defaultAccountId)
    }

    @Test
    fun addsUpEachPersonAndMovesTheAccount() = runTest {
        ious.add(draft(TransactionType.LEND, 1000, "Alex", noon.minusDays(3), note = "alex"))
        ious.add(draft(TransactionType.COLLECT, 400, " alex ", noon.minusDays(1), note = "Half"))
        ious.add(draft(TransactionType.BORROW, 2000, "Mei"))
        ious.add(draft(TransactionType.LEND, 300, "Sam"))
        ious.add(draft(TransactionType.COLLECT, 300, "Sam"))

        val state = state { it.settled.isNotEmpty() && it.open.size == 2 }
        assertEquals(listOf("Mei" to -2000L, "Alex" to 600L), state.open.map { it.name to it.balanceSen })
        assertEquals(listOf("Sam"), state.settled.map { it.name })
        assertEquals(IouTotals(owedToYouSen = 600, youOweSen = 2000), state.totals)
        assertEquals(listOf(null, "Half"), state.open[1].entries.map { it.note })
        assertEquals(listOf(true, false), state.open[1].entries.map { it.isOut })
        assertEquals(bank, state.defaultAccountId)
        assertEquals(-1000L + 400 + 2000, accounts.balances()[bank])
    }

    @Test
    fun saveOpensThePersonAndEditsKeepThem() = runTest {
        viewModel.save(null, draft(TransactionType.LEND, 1000, "Alex"))
        val person = state { it.selected != null }.selected!!
        assertEquals(IousEvent.Saved(wasEdit = false), viewModel.events.first())

        val edited = draft(TransactionType.LEND, 1500, "").copy(personId = person.id, accountId = wallet)
        viewModel.save(person.entries.single().id, edited)
        val after = state { it.selected?.balanceSen == 1500L }.selected!!
        assertEquals("Wallet", after.entries.single().accountName)
        assertEquals(IousEvent.Saved(wasEdit = true), viewModel.events.first())
    }

    @Test
    fun writingOffSettlesAndCountsAsSpendingWithoutMovingTheAccount() = runTest {
        CategoryRepository(db, clock).seedDefaultsIfEmpty()
        val alex = ious.add(draft(TransactionType.LEND, 1000, "Alex", noon.minusDays(3)))
        viewModel.save(null, IouDraft(TransactionType.WRITE_OFF, alex, "", 600, bank, noon))
        assertEquals(IousEvent.Saved(wasEdit = false), viewModel.events.first())
        val person = state { it.selected?.balanceSen == 400L }.selected!!
        assertEquals(TransactionType.WRITE_OFF to "", person.entries.last().let { it.type to it.accountName })
        assertEquals(-1000L, accounts.balances()[bank])

        val all = ledger.observeAllActive().first()
        val december = java.time.YearMonth.of(2026, 12)
        assertEquals(600L, monthTotals(all, december).last().spentSen)
        assertEquals("expense.other", all.single { it.type == TransactionType.WRITE_OFF }.categoryId)

        // It turned out to come back after all.
        viewModel.save(person.entries.last().id, IouDraft(TransactionType.COLLECT, alex, "", 600, bank, noon))
        assertEquals(IousEvent.Saved(wasEdit = true), viewModel.events.first())
        assertEquals(-400L, accounts.balances()[bank])
        assertEquals(0L, monthTotals(ledger.observeAllActive().first(), december).last().spentSen)
        assertTrue(ledger.observeAllActive().first().all { it.categoryId == null })
    }

    @Test
    fun deleteCanBeUndone() = runTest {
        viewModel.save(null, draft(TransactionType.LEND, 1000, "Alex"))
        val entry = state { it.selected?.entries?.size == 1 }.selected!!.entries.single()
        viewModel.deleteEntry(entry.id)
        assertEquals(0L, state { it.selected?.entries?.isEmpty() == true }.selected!!.balanceSen)
        viewModel.undoDelete(entry.id)
        assertEquals(1000L, state { it.selected?.entries?.size == 1 }.selected!!.balanceSen)
    }

    @Test
    fun renameRefusesSomeoneElsesName() = runTest {
        val alex = ious.add(draft(TransactionType.LEND, 1000, "Alex"))
        ious.add(draft(TransactionType.LEND, 1000, "Mei"))
        assertEquals(IouRepository.RenameResult.NameTaken, ious.rename(alex, "MEI"))
        assertEquals(IouRepository.RenameResult.Invalid, ious.rename(alex, " "))
        assertEquals(IouRepository.RenameResult.Renamed, ious.rename(alex, "ALEX"))
        assertEquals(listOf("ALEX", "Mei"), state { s -> s.people.any { it.name == "ALEX" } }.people.map { it.name }.sorted())
    }

    @Test
    fun mergeMovesEverythingIncludingDeletedEntries() = runTest {
        val from = ious.add(draft(TransactionType.LEND, 1000, "Alex (work)"))
        ious.add(draft(TransactionType.LEND, 50, "Alex (work)"))
        val into = ious.add(draft(TransactionType.BORROW, 300, "Alex"))
        val deleted = state { it.open.size == 2 }.open.first { it.id == from }.entries.first { it.amountSen == 50L }
        ledger.delete(deleted.id)
        state { s -> s.open.first { it.id == from }.entries.size == 1 }

        viewModel.merge(from, into)
        // People and entries arrive one after the other, so wait for both.
        val merged = state { it.people.size == 1 && it.selected?.entries?.size == 2 }.selected!!
        assertEquals(700L, merged.balanceSen)
        ledger.restore(deleted.id)
        assertEquals(750L, state { it.selected?.entries?.size == 3 }.selected!!.balanceSen)
        assertFalse(ious.merge(into, into))
    }

    @Test
    fun onlyAPersonWithoutEntriesCanBeRemoved() = runTest {
        val alex = ious.add(draft(TransactionType.LEND, 1000, "Alex"))
        assertFalse(ious.deletePerson(alex))
        val entry = state { it.open.size == 1 }.open.single().entries.single()
        ledger.delete(entry.id)
        state { it.settled.size == 1 }
        viewModel.select(alex)
        viewModel.deletePerson(alex)
        assertNull(state { it.people.isEmpty() }.selected)
    }
}
