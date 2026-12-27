package com.itskxi.money.ui.ai

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.itskxi.money.data.AccountRepository
import com.itskxi.money.data.CategoryRepository
import com.itskxi.money.data.FxRates
import com.itskxi.money.data.RATE_JSON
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
import com.itskxi.money.ui.add.ReceiptShot
import com.itskxi.money.ui.closeAfter
import kotlinx.coroutines.CompletableDeferred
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
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import java.io.IOException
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
    private var online = true
    private var slow: CompletableDeferred<Unit>? = null
    private val rates = FxRates(context.getSharedPreferences(UUID.randomUUID().toString(), Context.MODE_PRIVATE), clock) { slow?.await(); if (online) RATE_JSON else throw IOException("offline") }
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
        viewModel = AddEntryViewModel(ledger, accounts, categories, rates, clock, AiReader(db, key, model, clock), evidence)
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
    fun aReceiptOfAnotherPaymentStandsAlone() = runTest {
        suspend fun captured(id: String, sen: Long) =
            ledger.addPending(id, EntryDraft(TransactionType.EXPENSE, sen, "expense.other", wallet, occurredAt = now.withHour(9)), EntrySource.NOTIFICATION)
        captured("n1", 1_250)
        captured("n2", 600)
        // Hours later, by the time on the receipt.
        printed = listOf("12:55")
        read(AiInput.Receipt, """{"type":"expense","amount":"12.50","category":"E2","date":"2026-12-20","time":"12:55"}""")
        assertEquals(listOf(9, 12), entries().filter { it.amountSen == 1_250L }.map { it.occurredAt.hour }.sorted())
        // Without a time, but the owner said it was another account.
        printed = emptyList()
        viewModel.selectAccount(bank)
        read(AiInput.Receipt, """{"type":"expense","amount":"6","category":"E2","date":"2026-12-20"}""")
        assertEquals(setOf(wallet, bank), entries().filter { it.amountSen == 600L }.map { it.accountId }.toSet())
    }

    @Test
    fun aReceiptNeverChoosesTheAccount() = runTest {
        viewModel.selectAccount(bank)
        read(AiInput.Receipt, """{"type":"expense","amount":"7","category":"E2","account":"A1"}""")
        assertEquals(bank, entries().single().accountId)
    }

    @Test
    fun severalInDollarsNeedARateOrNoneIsKept() = runTest {
        val both = arrayOf("""{"type":"expense","amount":"5","category":"E2"}""", """{"type":"expense","amount":"3","currency":"SGD","category":"E2"}""")
        online = false
        assertEquals(AddEntryEvent.NotRead(AiInput.Voice, AiResult.NoRate), read(AiInput.Voice, *both))
        assertEquals(0, entries().size)
        assertEquals(0, folder.root.listFiles()!!.size)
        state { it.aiReading == null }
        online = true
        assertEquals(AddEntryEvent.AddedToConfirm(2), read(AiInput.Voice, *both))
        assertEquals(2, entries().size)
    }

    @Test
    fun closingWhileTheRateLoadsLeavesTheNextFormAlone() = runTest {
        slow = CompletableDeferred()
        model.answer = { """{"heard":null,"entries":[{"type":"expense","amount":"3","currency":"SGD","category":"E2"}]}""" }
        viewModel.read(AiInput.Voice, "x/y", byteArrayOf(1))
        state { it.aiReading != null }
        viewModel.start()
        state { it.aiReading == null && !it.loading }
        slow!!.complete(Unit)
        "700".forEach(viewModel::pressKey)
        assertEquals(700L, state { it.amountSen == 700L }.amountSen)
        assertEquals(0, entries().size)
    }

    @Test
    fun aPhotoIsReadFromTheMomentItIsPicked() = runTest {
        val open = CompletableDeferred<ReceiptShot?>()
        viewModel.readReceipt("x/y") { open.await() }
        assertEquals(AiInput.Receipt, state { it.aiReading != null }.aiReading)
        // A second one has to wait.
        viewModel.readReceipt("x/y") { error("Not opened") }
        open.complete(null)
        assertEquals(AddEntryEvent.PhotoUnreadable, viewModel.events.first())
        state { it.aiReading == null }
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
