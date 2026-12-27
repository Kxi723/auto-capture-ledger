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
import com.itskxi.money.data.capture.CaptureDatabase
import com.itskxi.money.data.capture.EvidenceStore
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
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import java.time.Clock
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class AiEntryFormTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val clock: Clock = Clock.fixed(Instant.parse("2026-12-20T05:07:00Z"), ZoneOffset.ofHours(8))
    private val now = LocalDateTime.of(2026, 12, 20, 13, 7)
    private val model = FakeModel { "" }
    private lateinit var db: MoneyDatabase
    private lateinit var captures: CaptureDatabase
    private lateinit var evidence: EvidenceStore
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
        captures = Room.inMemoryDatabaseBuilder(context, CaptureDatabase::class.java).allowMainThreadQueries().build()
        evidence = EvidenceStore({ captures }, db.transactionDao(), folder.root)
        val key = AiKey(context.getSharedPreferences(UUID.randomUUID().toString(), Context.MODE_PRIVATE), FakeBox())
        key.set("sample-key-for-tests-only")
        viewModel = AddEntryViewModel(ledger, accounts, categories, testFxRates(clock), clock, AiReader(db, key, model, clock), evidence)
        viewModel.start()
        state { !it.loading && it.aiReady && it.accounts.size == 2 && it.categories.isNotEmpty() }
    }

    @After
    fun tearDown() {
        db.closeAfter(viewModel)
        captures.close()
        Dispatchers.resetMain()
    }

    private suspend fun state(predicate: (AddEntryUiState) -> Boolean) = viewModel.state.first(predicate)

    private var printed = emptyList<String>()

    private var heard = "null"

    private suspend fun read(input: AiInput, vararg rows: String): AddEntryEvent {
        model.answer = { """{"heard":$heard,"entries":[${rows.joinToString(",")}]}""" }
        viewModel.read(input, "x/y", byteArrayOf(1), printed)
        return viewModel.events.first()
    }

    private suspend fun entries() = ledger.observeAllActive().first()

    @Test
    fun whatWasSaidWaitsWithItsRecording() = runTest {
        heard = "\"chicken rice twelve fifty\""
        val event = read(AiInput.Voice, """{"type":"expense","amount":"12.50","category":"E2","account":"A2","note":"Chicken rice","why":"a dish is a meal"}""")
        assertEquals(AddEntryEvent.AddedToConfirm(1, "chicken rice twelve fifty"), event)
        val entry = entries().single()
        assertEquals(listOf("expense.food.meals", bank, "Chicken rice", now), listOf(entry.categoryId, entry.accountId, entry.note, entry.occurredAt))
        assertEquals(EntrySource.VOICE to TransactionStatus.PENDING, entry.source to entry.status)
        val proof = evidence.of(entry.id)!!
        assertEquals("chicken rice twelve fifty" to "a dish is a meal", proof.heard to proof.why)
        assertEquals(1, evidence.file(proof)!!.readBytes().size)
        assertTrue(proof.fileName!!.endsWith(".aac"))

        // Confirming needs no proof any more.
        ledger.confirm(entry.id)
        evidence.drop(entry.id)
        assertNull(evidence.of(entry.id))
        assertEquals(0, folder.root.listFiles()!!.size)
    }

    @Test
    fun entriesOfOneRecordingShareItUntilTheLastIsDone() = runTest {
        read(AiInput.Voice, """{"type":"expense","amount":"3"}""", """{"type":"expense","amount":"4"}""")
        val (first, second) = entries().map { it.id }
        evidence.drop(first)
        assertEquals(1, folder.root.listFiles()!!.size)
        // Deleted entries keep theirs for Undo, until the app starts the next time.
        ledger.delete(second)
        assertEquals(second, evidence.of(second)!!.entryId)
        evidence.clean()
        assertNull(evidence.of(second))
        assertEquals(0, folder.root.listFiles()!!.size)
    }

    @Test
    fun withoutACategoryTheSameNoteDecides() = runTest {
        ledger.add(EntryDraft(TransactionType.EXPENSE, 700, "expense.food.drinks", bank, occurredAt = now.minusDays(9), note = "Teh ais"))
        read(AiInput.Voice, """{"type":"expense","amount":"2.50","note":"teh ais"}""")
        assertEquals("expense.food.drinks", entries().single { it.amountSen == 250L }.categoryId)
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
        read(AiInput.Receipt, """{"type":"expense","amount":"18.90","category":"E5","date":"2026-12-20"}""")
        val entry = entries().single()
        assertEquals(listOf("n1", "expense.food.groceries", bank, now.minusMinutes(30), TransactionStatus.PENDING), listOf(entry.id, entry.categoryId, entry.accountId, entry.occurredAt, entry.status))
        // The notification knows when it was, so nothing is asked.
        assertEquals(false to false, evidence.of("n1")!!.let { it.dateMissing to it.timeMissing })
    }

    @Test
    fun whatAReceiptDoesNotShowIsAskedForBeforeConfirming() = runTest {
        printed = listOf("Kopi Stall", "18/12/2026 08:45")
        read(AiInput.Receipt, """{"type":"expense","amount":"5.00","category":"E2","date":"2026-12-18","time":"08:45"}""")
        val sure = entries().single()
        assertEquals(LocalDateTime.of(2026, 12, 18, 8, 45), sure.occurredAt)
        assertEquals(false to false, evidence.of(sure.id)!!.let { it.dateMissing to it.timeMissing })
        assertTrue(evidence.of(sure.id)!!.fileName!!.endsWith(".jpg"))

        // The phone reads another time than the AI, so it is left open.
        read(AiInput.Receipt, """{"type":"expense","amount":"6.00","category":"E2","date":"2026-12-18","time":"09:45"}""")
        val unsure = entries().single { it.amountSen == 600L }
        assertEquals(false to true, evidence.of(unsure.id)!!.let { it.dateMissing to it.timeMissing })
        viewModel.start(unsure.id)
        val form = state { it.isEdit && it.amountSen == 600L }
        assertEquals(true to setOf(EntryProblem.WhenMissing), form.timeMissing to form.problems)
        viewModel.setOccurredAt(LocalDateTime.of(2026, 12, 18, 9, 50))
        state { it.canSave }
        viewModel.save()
        assertEquals(AddEntryEvent.Saved(wasEdit = true), viewModel.events.first())
        assertEquals(false, evidence.of(unsure.id)!!.timeMissing)
        assertEquals(TransactionStatus.PENDING, ledger.byId(unsure.id)!!.status)
    }

    @Test
    fun problemsLeaveTheFormAlone() = runTest {
        "700".forEach(viewModel::pressKey)
        assertEquals(AddEntryEvent.NotRead(AiInput.Receipt, AiResult.Nothing), read(AiInput.Receipt))
        assertEquals(700L, state { it.aiReading == null }.amountSen)
    }
}
