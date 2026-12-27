package com.itskxi.money.ui.split

import androidx.lifecycle.ViewModel
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.itskxi.money.data.AccountRepository
import com.itskxi.money.data.CategoryRepository
import com.itskxi.money.data.InMemoryUiPreferences
import com.itskxi.money.data.IouRepository
import com.itskxi.money.data.SplitRepository
import com.itskxi.money.data.TransactionRepository
import com.itskxi.money.data.db.MoneyDatabase
import com.itskxi.money.data.testFxRates
import com.itskxi.money.domain.AccountDraft
import com.itskxi.money.domain.AccountType
import com.itskxi.money.domain.EntryDraft
import com.itskxi.money.domain.EntrySource
import com.itskxi.money.domain.IouDraft
import com.itskxi.money.domain.SplitShare
import com.itskxi.money.domain.TransactionStatus
import com.itskxi.money.domain.TransactionType
import com.itskxi.money.ui.closeAfter
import com.itskxi.money.ui.ledger.LedgerSplitUi
import com.itskxi.money.ui.ledger.LedgerViewModel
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
class SplitBillTest {
    private val clock: Clock = Clock.fixed(Instant.parse("2026-12-20T05:07:00Z"), ZoneOffset.ofHours(8))
    private val noon = LocalDateTime.of(2026, 12, 20, 12, 0)
    private lateinit var db: MoneyDatabase
    private lateinit var accounts: AccountRepository
    private lateinit var ledger: TransactionRepository
    private lateinit var ious: IouRepository
    private lateinit var splits: SplitRepository
    private lateinit var wallet: String
    private lateinit var bill: String

    /** Made inside a test, and stopped after it. */
    private val others = mutableListOf<ViewModel>()

    @Before
    fun setUp() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), MoneyDatabase::class.java)
            .allowMainThreadQueries().build()
        CategoryRepository(db, clock).seedDefaultsIfEmpty()
        accounts = AccountRepository(db, clock)
        ledger = TransactionRepository(db, clock)
        ious = IouRepository(db, clock)
        splits = SplitRepository(db, clock)
        wallet = accounts.create(AccountDraft("Wallet", AccountType.EWALLET, "bank"), 10_000)
        bill = "bill"
        ledger.addPending(bill, EntryDraft(TransactionType.EXPENSE, 1_000, "expense.food", wallet, occurredAt = noon), EntrySource.NOTIFICATION)
    }

    @After
    fun tearDown() {
        db.closeAfter(*others.toTypedArray())
        Dispatchers.resetMain()
    }

    private suspend fun balance() = accounts.balances().getValue(wallet)

    /** What each person owes, by name. */
    private suspend fun owed(): Map<String, Long> {
        val names = ious.observePeople().first().associate { it.id to it.name }
        return ious.observeEntries().first().groupBy { names.getValue(it.personId!!) }
            .mapValues { (_, own) -> own.sumOf { com.itskxi.money.domain.iouDelta(it.type, it.amountSen) } }
    }

    private suspend fun splitWith(vararg parts: Pair<String, Long>) =
        splits.split(bill, parts.map { (name, sen) -> SplitShare(null, name, sen) })

    @Test
    fun whatABillConsistsOfChangesOnlyInTheBill() = runTest {
        splitWith("Alex" to 300)
        val dollars = accounts.create(AccountDraft("Trip", AccountType.BANK, "bank", currency = "SGD"))
        val other = accounts.create(AccountDraft("Bank", AccountType.BANK, "bank"))
        val same = EntryDraft(TransactionType.EXPENSE, 700, "expense.food", wallet, occurredAt = noon)
        assertEquals(false, ledger.update(bill, same.copy(accountId = dollars, rateMicros = 3_000_000)))
        assertEquals(false, ledger.update(bill, same.copy(currency = "SGD", rateMicros = 3_000_000)))
        assertEquals(false, ledger.update(bill, same.copy(type = TransactionType.TRANSFER, toAccountId = other)))
        val part = ious.observeEntries().first().single()
        val owed = IouDraft(TransactionType.LEND, part.personId, "", 300, wallet, noon)
        assertEquals(false, ious.update(part.id, owed.copy(amountSen = 500)))
        assertEquals(false, ious.update(part.id, owed.copy(accountId = other)))
        assertEquals(false, ious.update(part.id, owed.copy(type = TransactionType.BORROW)))
        assertTrue(ious.isPartOfBill(part.id) && ledger.isSplit(bill))
        assertEquals(9_000L to mapOf("Alex" to 300L), balance() to owed())

        // The note is free, and another ringgit account takes the parts along.
        assertTrue(ious.update(part.id, owed.copy(note = "Dinner")))
        assertTrue(ledger.update(bill, same.copy(accountId = other)))
        assertEquals(10_000L to -1_000L, balance() to accounts.balances().getValue(other))
        assertTrue(splits.unsplit(bill))
        assertTrue(ledger.update(bill, same.copy(amountSen = 1_000, type = TransactionType.TRANSFER, toAccountId = other)))
    }

    @Test
    fun aPartIsNotTakenBackFromASmallerBill() = runTest {
        splitWith("Alex" to 300)
        val part = ious.observeEntries().first().single().id
        ledger.delete(part)
        assertEquals(1_000L, ledger.byId(bill)!!.amountSen)
        ledger.update(bill, EntryDraft(TransactionType.EXPENSE, 200, "expense.food", wallet, occurredAt = noon))
        assertEquals(false, ledger.restore(part))
        assertEquals(200L, ledger.byId(bill)!!.amountSen)
        // Nor from one that is something else by now.
        ledger.update(bill, EntryDraft(TransactionType.INCOME, 1_000, "income.other", wallet, occurredAt = noon))
        assertEquals(false, ledger.restore(part))
        assertEquals(emptyMap<String, Long>(), owed())
        // As it was, Undo works.
        ledger.update(bill, EntryDraft(TransactionType.EXPENSE, 1_000, "expense.food", wallet, occurredAt = noon))
        assertTrue(ledger.restore(part))
        assertEquals(700L to mapOf("Alex" to 300L), ledger.byId(bill)!!.amountSen to owed())
    }

    @Test
    fun keepsTheBalanceAndOnlyTheOwnersPart() = runTest {
        assertTrue(splitWith("Alex" to 300, "Ben" to 300))
        assertEquals(9_000L, balance())
        assertEquals(mapOf("Alex" to 300L, "Ben" to 300L), owed())
        val expense = ledger.byId(bill)!!
        assertEquals(400L to TransactionStatus.CONFIRMED, expense.amountSen to expense.status)

        // Again, differently.
        assertTrue(splitWith("alex" to 700))
        assertEquals(mapOf("Alex" to 700L), owed())
        assertEquals(1_000L, splits.bill(bill)!!.totalSen)
        assertEquals(9_000L, balance())

        assertTrue(splits.unsplit(bill))
        assertEquals(1_000L, ledger.byId(bill)!!.amountSen)
        assertEquals(emptyMap<String, Long>(), owed())
        assertFalse(splits.unsplit(bill))
    }

    @Test
    fun deletingAndUndoingKeepThePiecesTogether() = runTest {
        splitWith("Alex" to 300, "Ben" to 200)
        ledger.delete(bill)
        assertEquals(10_000L to emptyMap<String, Long>(), balance() to owed())
        assertTrue(ledger.restore(bill))
        assertEquals(9_000L to mapOf("Alex" to 300L, "Ben" to 200L), balance() to owed())

        // Alex need not pay: the owner's part grows, the balance stays.
        val part = ious.observeEntries().first().first { it.amountSen == 300L }.id
        ledger.delete(part)
        assertEquals(9_000L to 800L, balance() to ledger.byId(bill)!!.amountSen)
        ledger.restore(part)
        assertEquals(9_000L to 500L, balance() to ledger.byId(bill)!!.amountSen)
    }

    @Test
    fun editingMovesEveryPiece() = runTest {
        val bank = accounts.create(AccountDraft("Bank", AccountType.BANK, "bank"), 5_000)
        splitWith("Alex" to 300)
        ledger.update(bill, EntryDraft(TransactionType.EXPENSE, 700, "expense.food", bank, occurredAt = noon.minusDays(1)))
        assertEquals(10_000L, balance())
        assertEquals(4_000L, accounts.balances().getValue(bank))
        assertEquals(noon.minusDays(1), ious.observeEntries().first().single().occurredAt)
    }

    @Test
    fun paidBackSettlesInsteadOfCountingAsIncome() = runTest {
        splitWith("Alex" to 300)
        val income = ledger.add(EntryDraft(TransactionType.INCOME, 300, "income.other", wallet, occurredAt = noon, note = "From ALEX SAMPLE"))
        val alex = ious.observePeople().first().single().id
        assertTrue(splits.markAsPaidBack(income, alex, ""))
        val entry = ledger.byId(income)!!
        assertEquals(TransactionType.COLLECT, entry.type)
        assertNull(entry.categoryId)
        assertEquals(mapOf("Alex" to 0L), owed())
        assertEquals(9_300L, balance())
        assertFalse(splits.markAsPaidBack(bill, alex, ""))
        assertFalse(splits.markAsPaidBack(ledger.add(EntryDraft(TransactionType.INCOME, 1, "income.other", wallet, occurredAt = noon)), null, " "))
    }

    @Test
    fun onlyRinggitBills() = runTest {
        val trip = accounts.create(AccountDraft("Trip", AccountType.CASH, "bank", currency = "SGD"))
        val meal = ledger.add(EntryDraft(TransactionType.EXPENSE, 500, "expense.food", trip, occurredAt = noon, currency = "SGD", rateMicros = 3_300_000))
        assertNull(splits.bill(meal))
        assertFalse(splits.split(meal, listOf(SplitShare(null, "Alex", 100))))
    }

    @Test
    fun theSheetSharesEquallyUntilAnAmountIsTyped() = runTest {
        val ben = ious.add(IouDraft(TransactionType.LEND, null, "Ben", 100, wallet, noon.minusDays(3)))
        val viewModel = SplitViewModel(splits, ious).also(others::add)
        viewModel.open(bill)
        viewModel.state.first { !it.loading && it.people.size == 1 }
        viewModel.addPerson(ben)
        viewModel.addName(" alex ")
        viewModel.addName("BEN")
        val equal = viewModel.state.first { it.rows.size == 2 }
        assertEquals(listOf("Ben" to 333L, "alex" to 333L), equal.rows.map { it.name to it.amountSen })
        assertEquals(334L, equal.ownSen)
        assertTrue(equal.people.isEmpty())

        viewModel.setAmount(ben, 600)
        val typed = viewModel.state.first { it.rows.first().fixed }
        assertEquals(listOf(600L, 200L, 200L), typed.rows.map { it.amountSen } + typed.ownSen)
        viewModel.setAmount(ben, 1_000)
        assertFalse(viewModel.state.first { it.rows.first().amountSen == 1_000L }.canSave)
        viewModel.setAmount(ben, null)
        viewModel.state.first { it.canSave }
        viewModel.save()
        assertEquals(SplitDone.Split, viewModel.done.first())
        assertEquals(mapOf("Ben" to 433L, "alex" to 333L), owed())

        viewModel.close()
        viewModel.open(bill)
        val again = viewModel.state.first { it.wasSplit && it.rows.size == 2 }
        assertEquals(1_000L to 334L, again.totalSen to again.ownSen)
    }

    @Test
    fun theLedgerShowsTheSplitAndCanLeavePendingOut() = runTest {
        val prefs = InMemoryUiPreferences()
        val viewModel = LedgerViewModel(ledger, accounts, CategoryRepository(db, clock), ious, prefs, testFxRates(clock), clock, Dispatchers.Main).also(others::add)
        assertEquals(1_000L, viewModel.state.first { it.pendingCount == 1 }.summary.spentSen)
        prefs.setCountPending(false)
        val without = viewModel.state.first { it.summary.spentSen == 0L && !it.loading }
        assertEquals(1, without.pendingCount)
        assertEquals(0L, without.calendar.days[19].spentSen)
        assertTrue(without.calendar.days[19].hasPending)

        splitWith("Alex" to 300)
        val state = viewModel.state.first { it.summary.spentSen == 700L }
        val row = state.days.flatMap { it.rows }.single { it.id == bill }
        assertEquals(listOf(LedgerSplitUi("Alex", 300)) to 1_000L, row.split to row.totalPaidSen)
    }
}
