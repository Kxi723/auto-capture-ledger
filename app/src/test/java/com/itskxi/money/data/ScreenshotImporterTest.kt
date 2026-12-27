package com.itskxi.money.data

import android.content.Context
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.itskxi.money.data.capture.CaptureAccounts
import com.itskxi.money.data.capture.PaymentRecorder
import com.itskxi.money.data.capture.PaymentSource
import com.itskxi.money.data.capture.ScreenshotImporter
import com.itskxi.money.data.capture.ScreenshotResult
import com.itskxi.money.data.db.MoneyDatabase
import com.itskxi.money.domain.AccountDraft
import com.itskxi.money.domain.AccountType
import com.itskxi.money.domain.EntryDraft
import com.itskxi.money.domain.EntrySource
import com.itskxi.money.domain.OcrLine
import com.itskxi.money.domain.TransactionStatus
import com.itskxi.money.domain.TransactionType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.IOException
import java.time.Clock
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class ScreenshotImporterTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val clock: Clock = Clock.fixed(Instant.parse("2026-12-20T12:00:00Z"), ZoneOffset.ofHours(8))
    private val paidAt = LocalDateTime.of(2026, 12, 20, 13, 7)
    private lateinit var db: MoneyDatabase
    private lateinit var accounts: AccountRepository
    private lateinit var ledger: TransactionRepository
    private lateinit var importer: ScreenshotImporter
    private lateinit var choices: CaptureAccounts
    private var lines: () -> List<OcrLine> = { page("T000011112222") }

    private fun page(number: String) = listOf(
        "Transaction Type" to "Payment", "Merchant" to "Kopi Stall Sdn Bhd", "Date/Time" to "20/12/2026 13:07:45",
        "Status" to "Successful", "Transaction No." to number,
    ).flatMapIndexed { i, (label, value) ->
        val y = 300 + i * 120
        listOf(OcrLine(label, 40, y, 300, y + 40), OcrLine(value, 500, y, 980, y + 40))
    } + OcrLine("-RM18.90", 40, 200, 400, 270)

    @Before
    fun setUp() = runTest {
        db = Room.inMemoryDatabaseBuilder(context, MoneyDatabase::class.java).allowMainThreadQueries().build()
        CategoryRepository(db, clock).seedDefaultsIfEmpty()
        accounts = AccountRepository(db, clock)
        ledger = TransactionRepository(db, clock)
        val prefs = context.getSharedPreferences(UUID.randomUUID().toString(), Context.MODE_PRIVATE)
        choices = CaptureAccounts(prefs)
        importer = ScreenshotImporter(PaymentRecorder(db, ledger, choices)) { lines() }
        accounts.create(AccountDraft("Bank", AccountType.BANK, "bank"))
    }

    @After
    fun tearDown() = db.close()

    private suspend fun share() = importer.import(Uri.EMPTY)

    private suspend fun wallet(name: String = "TnG eWallet") = accounts.create(AccountDraft(name, AccountType.EWALLET, "bank"))

    private suspend fun entries() = ledger.observeAllActive().first()

    @Test
    fun addsOneEntryToConfirmHoweverOftenItIsShared() = runTest {
        val wallet = wallet()
        assertEquals(ScreenshotResult.Added(1890, maybeTwice = false), share())
        assertEquals(ScreenshotResult.AlreadyThere, share())
        val entry = entries().single()
        assertEquals(
            listOf<Any?>(TransactionStatus.PENDING, EntrySource.SCREENSHOT, wallet, 1890L, null, paidAt, "expense.other"),
            with(entry) { listOf(status, source, accountId, amountSen, note, occurredAt, categoryId) },
        )
        // Deleted by mistake: sharing it again brings it back.
        ledger.delete(entry.id)
        assertEquals(ScreenshotResult.Added(1890, maybeTwice = false), share())
        assertEquals(entry.id, entries().single().id)
    }

    @Test
    fun learnsTheCategoryAndNoticesDoubles() = runTest {
        val wallet = wallet()
        for (day in 1L..3L) {
            ledger.add(EntryDraft(TransactionType.EXPENSE, 500, "expense.food.drinks", wallet, occurredAt = paidAt.minusDays(day)))
        }
        ledger.add(EntryDraft(TransactionType.EXPENSE, 1890, "expense.food.drinks", wallet, occurredAt = paidAt.plusMinutes(40), note = "kopi stall"))
        assertEquals(ScreenshotResult.Added(1890, maybeTwice = true), share())
        val added = entries().single { it.source == EntrySource.SCREENSHOT }
        assertEquals("expense.food.drinks", added.categoryId)
        val categories = CategoryRepository(db, clock)
        categories.setArchived("expense.food.drinks", true)
        lines = { page("T999988887777") }
        share()
        assertEquals("expense.other", entries().single { it.id == "tng-T999988887777" }.categoryId)
        // The same when only its group is archived.
        categories.setArchived("expense.food.drinks", false)
        assertEquals("expense.food.drinks", ledger.categoryOfNote(TransactionType.EXPENSE, "Kopi stall"))
        categories.setArchived("expense.food", true)
        assertEquals(null, ledger.categoryOfNote(TransactionType.EXPENSE, "Kopi stall"))
        lines = { page("T999988886666") }
        share()
        assertEquals("expense.other", entries().single { it.id == "tng-T999988886666" }.categoryId)
    }

    @Test
    fun asksForTheAccountWhenTheNameDoesNotTell() = runTest {
        assertEquals(ScreenshotResult.NoAccount, share())
        val spare = wallet("Spare")
        assertEquals(ScreenshotResult.NoAccount, share())
        choices.choose(PaymentSource.Tng.key, spare)
        share()
        assertEquals(spare, entries().single().accountId)
    }

    @Test
    fun recognisesTheUsualNames() = runTest {
        val id = wallet("Touch 'n Go")
        share()
        assertEquals(id, entries().single().accountId)
        // Two that fit: the owner decides.
        wallet("TNG card")
        lines = { page("T999988887777") }
        assertEquals(ScreenshotResult.NoAccount, share())
    }

    @Test
    fun addsNothingWhenThePictureCannotBeRead() = runTest {
        wallet()
        lines = { throw IOException("gone") }
        assertEquals(ScreenshotResult.Unreadable, share())
        lines = { emptyList() }
        assertEquals(ScreenshotResult.Unreadable, share())
        assertEquals(0, entries().size)
    }
}
