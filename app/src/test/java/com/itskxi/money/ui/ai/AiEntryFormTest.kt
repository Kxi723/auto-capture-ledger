package com.itskxi.money.ui.ai

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.itskxi.money.ui.closeAfter
import com.itskxi.money.data.AccountRepository
import com.itskxi.money.data.CategoryRepository
import com.itskxi.money.data.TransactionRepository
import com.itskxi.money.data.ai.AiKey
import com.itskxi.money.data.ai.AiReader
import com.itskxi.money.data.ai.AiResult
import com.itskxi.money.data.ai.FakeBox
import com.itskxi.money.data.ai.FakeModel
import com.itskxi.money.data.db.MoneyDatabase
import com.itskxi.money.data.testFxRates
import com.itskxi.money.domain.AccountDraft
import com.itskxi.money.domain.AccountType
import com.itskxi.money.domain.AiInput
import com.itskxi.money.domain.EntryDraft
import com.itskxi.money.domain.EntryProblem
import com.itskxi.money.domain.EntrySource
import com.itskxi.money.domain.TransactionStatus
import com.itskxi.money.domain.TransactionType
import com.itskxi.money.ui.add.AddEntryEvent
import com.itskxi.money.ui.add.AddEntryUiState
import com.itskxi.money.ui.add.AddEntryViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Clock
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class AiEntryFormTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val clock: Clock = Clock.fixed(Instant.parse("2026-12-20T05:07:00Z"), ZoneOffset.ofHours(8))
    private val now = LocalDateTime.of(2026, 12, 20, 13, 7)
    private val model = FakeModel { "" }
    private lateinit var db: MoneyDatabase
    private lateinit var ledger: TransactionRepository
    private lateinit var viewModel: AddEntryViewModel
    private lateinit var wallet: String
    private lateinit var bank: String

    @Before
    fun setUp() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        db = Room.inMemoryDatabaseBuilder(context, MoneyDatabase::class.java).allowMainThreadQueries().build()
        val categories = CategoryRepository(db, clock).also { it.seedDefaultsIfEmpty() }
        val accounts = AccountRepository(db, clock)
        ledger = TransactionRepository(db, clock)
        wallet = accounts.create(AccountDraft("Wallet", AccountType.EWALLET, "bank"))
        bank = accounts.create(AccountDraft("Bank", AccountType.BANK, "bank"))
        val key = AiKey(context.getSharedPreferences(UUID.randomUUID().toString(), Context.MODE_PRIVATE), FakeBox())
        key.set("sample-key-for-tests-only")
        viewModel = AddEntryViewModel(ledger, accounts, categories, testFxRates(clock), clock, AiReader(db, key, model, clock))
        viewModel.start()
        state { !it.loading && it.aiReady && it.accounts.size == 2 && it.categories.isNotEmpty() }
    }

    @After
    fun tearDown() {
        db.closeAfter(viewModel)
        Dispatchers.resetMain()
    }

    private suspend fun state(predicate: (AddEntryUiState) -> Boolean) = viewModel.state.first(predicate)

    private var printed = emptyList<String>()

    private suspend fun read(input: AiInput, vararg rows: String): AddEntryEvent {
        model.answer = { """{"entries":[${rows.joinToString(",")}]}""" }
        viewModel.read(input, "x/y", byteArrayOf(1), printed)
        return viewModel.events.first()
    }

    @Test
    fun oneEntryFillsTheFormToCheck() = runTest {
        val event = read(AiInput.Voice, """{"type":"expense","amount":"12.50","category":"E2","account":"A2","note":"Chicken rice"}""")
        assertEquals(AddEntryEvent.Filled, event)
        val form = state { it.amountSen == 1_250L }
        assertEquals(listOf("expense.food.meals", bank, "Chicken rice", now), listOf(form.selectedCategoryId, form.accountId, form.note, form.occurredAt))
        assertEquals(0, ledger.observeAllActive().first().size)
        viewModel.save()
        assertEquals(AddEntryEvent.Saved(wasEdit = false), viewModel.events.first())
        val saved = ledger.observeAllActive().first().single()
        assertEquals(EntrySource.VOICE to TransactionStatus.CONFIRMED, saved.source to saved.status)
    }

    @Test
    fun severalGoToTheLedgerToConfirm() = runTest {
        val event = read(AiInput.Voice, """{"type":"expense","amount":"12.50","account":"A1"}""", """{"type":"income","amount":"100","category":"I1"}""")
        assertEquals(AddEntryEvent.AddedToConfirm(2), event)
        val rows = ledger.observeAllActive().first().sortedBy { it.amountSen }
        assertEquals(listOf("expense.other", "income.salary"), rows.map { it.categoryId })
        assertTrue(rows.all { it.status == TransactionStatus.PENDING && it.source == EntrySource.VOICE })
    }

    @Test
    fun aReceiptCompletesThePaymentThatWasCaptured() = runTest {
        ledger.addPending("n1", EntryDraft(TransactionType.EXPENSE, 1_890, "expense.other", bank, occurredAt = now.minusMinutes(30)), EntrySource.NOTIFICATION)
        read(AiInput.Receipt, """{"type":"expense","amount":"18.90","category":"E5","date":"2026-12-20","time":"12:30"}""")
        val form = state { it.amountSen == 1_890L }
        assertEquals(listOf(true, bank, now.minusMinutes(30)), listOf(form.isEdit, form.accountId, form.occurredAt))
        viewModel.save()
        viewModel.events.first()
        val entry = ledger.observeAllActive().first().single()
        assertEquals(listOf("n1", "expense.food.groceries", TransactionStatus.CONFIRMED), listOf(entry.id, entry.categoryId, entry.status))
    }

    @Test
    fun whatAReceiptDoesNotShowIsAskedFor() = runTest {
        printed = listOf("Kopi Stall", "18/12/2026 08:45")
        read(AiInput.Receipt, """{"type":"expense","amount":"5.00","category":"E2","date":"2026-12-18","time":"08:45"}""")
        val sure = state { it.amountSen == 500L }
        assertEquals(listOf(false, false, true, LocalDateTime.of(2026, 12, 18, 8, 45)), listOf(sure.dateMissing, sure.timeMissing, sure.canSave, sure.occurredAt))

        // The phone reads another time than the AI, so it is left open, and saving waits for it.
        read(AiInput.Receipt, """{"type":"expense","amount":"6.00","category":"E2","date":"2026-12-18","time":"09:45"}""")
        val unsure = state { it.amountSen == 600L }
        assertEquals(listOf(false, true, setOf(EntryProblem.WhenMissing)), listOf(unsure.dateMissing, unsure.timeMissing, unsure.problems))
        viewModel.save()
        assertEquals(0, ledger.observeAllActive().first().size)
        viewModel.setOccurredAt(LocalDateTime.of(2026, 12, 18, 9, 50))
        assertTrue(state { !it.timeMissing }.canSave)

        read(AiInput.Receipt, """{"type":"expense","amount":"7.00","category":"E2"}""")
        assertEquals(true to true, state { it.amountSen == 700L }.let { it.dateMissing to it.timeMissing })
    }

    @Test
    fun problemsLeaveTheFormAlone() = runTest {
        viewModel.pressKey('7')
        assertEquals(AddEntryEvent.NotRead(AiInput.Receipt, AiResult.Nothing), read(AiInput.Receipt))
        assertEquals(700L, state { it.aiReading == null }.amountSen)
    }
}
