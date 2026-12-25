package com.itskxi.money.data

import android.app.Notification
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.itskxi.money.data.capture.CaptureAccounts
import com.itskxi.money.data.capture.CaptureDatabase
import com.itskxi.money.data.capture.CaptureRepository
import com.itskxi.money.data.capture.CapturedPayment
import com.itskxi.money.data.capture.PaymentRecorder
import com.itskxi.money.data.capture.PaymentSource
import com.itskxi.money.data.capture.RecordResult
import com.itskxi.money.data.capture.words
import com.itskxi.money.data.db.MoneyDatabase
import com.itskxi.money.domain.AccountDraft
import com.itskxi.money.domain.AccountType
import com.itskxi.money.domain.EntryDraft
import com.itskxi.money.domain.EntrySource
import com.itskxi.money.domain.PaymentKind
import com.itskxi.money.domain.TransactionStatus
import com.itskxi.money.domain.TransactionType
import com.itskxi.money.domain.PaymentApp
import com.itskxi.money.domain.looksLikeSecurityCode
import com.itskxi.money.domain.maskDigits
import com.itskxi.money.ui.capture.CaptureUi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Clock
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.UUID

/** Every message here is made up. */
@RunWith(AndroidJUnit4::class)
class CaptureTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val clock: Clock = Clock.fixed(Instant.parse("2026-12-20T04:00:00Z"), ZoneOffset.ofHours(8))
    private val noon = LocalDateTime.of(2026, 12, 20, 12, 0)
    private val tng = PaymentApp.TNG.packageName
    private lateinit var db: CaptureDatabase
    private lateinit var money: MoneyDatabase
    private lateinit var ledger: TransactionRepository
    private lateinit var accounts: AccountRepository
    private lateinit var choices: CaptureAccounts
    private lateinit var captures: CaptureRepository

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(context, CaptureDatabase::class.java).allowMainThreadQueries().build()
        money = Room.inMemoryDatabaseBuilder(context, MoneyDatabase::class.java).allowMainThreadQueries().build()
        ledger = TransactionRepository(money, clock)
        accounts = AccountRepository(money, clock)
        choices = CaptureAccounts(context.getSharedPreferences(UUID.randomUUID().toString(), Context.MODE_PRIVATE))
        captures = CaptureRepository(db, PaymentRecorder(money, ledger, choices), clock)
    }

    @After
    fun tearDown() {
        db.close()
        money.close()
    }

    private suspend fun kept() = captures.observe().first().map { it.text }

    @Test
    fun keepsOnlyPaymentApps() = runTest {
        assertTrue(captures.capture(tng, "Payment", " Paid RM 4.50 to Kopi Stall ", noon))
        assertFalse(captures.capture("com.example.chat", "Alex", "See you at 7", noon))
        assertFalse(captures.capture("$tng.fake", "Payment", "Paid RM 1", noon))
        assertFalse(captures.capture(tng, " ", "", noon))
        assertEquals(listOf("Paid RM 4.50 to Kopi Stall"), kept())
    }

    @Test
    fun neverKeepsSecurityCodes() = runTest {
        for (text in listOf("Your TAC is 123456", "123456 is your one-time password", "OTP: 9921", "您的验证码是 1234")) {
            assertTrue(text, looksLikeSecurityCode(text))
            captures.capture(tng, "TnG", text, noon)
        }
        captures.capture(tng, "Verification code", "123456", noon)
        captures.capture(tng, "Payment 77", "Paid RM 5.20. Never share your TAC.", noon)
        assertFalse(looksLikeSecurityCode("Paid RM 12.00 at Tactical Store, Pacific Mall"))
        val rows = captures.observe().first()
        assertEquals(6, rows.size)
        assertTrue(rows.all { row -> (row.title + row.text).all { !it.isDigit() || it == '9' } })
        assertTrue("Paid RM 9.99. Never share your TAC." in rows.map { it.text })
    }

    @Test
    fun repeatsAreKeptOnceButEqualPaymentsLaterCount() = runTest {
        assertTrue(captures.capture(tng, "Payment", "Paid RM 1.00", noon))
        assertFalse(captures.capture(tng, "Payment", "Paid RM 1.00", noon.plusSeconds(5)))
        assertTrue(captures.capture(tng, "Payment", "Paid RM 1.00", noon.plusMinutes(10)))
        assertEquals(2, kept().size)
    }

    @Test
    fun forgetsAfterThirtyDays() = runTest {
        captures.capture(tng, "Payment", "Old", noon.minusDays(31))
        captures.capture(tng, "Payment", "Recent", noon.minusDays(29))
        captures.deleteOld()
        assertEquals(listOf("Recent"), kept())
        captures.clear()
        assertEquals(emptyList<String>(), kept())
    }

    private suspend fun setUpAccounts(): Pair<String, String> {
        CategoryRepository(money, clock).seedDefaultsIfEmpty()
        val wallet = accounts.create(AccountDraft("TnG", AccountType.EWALLET, "bank"))
        val bank = accounts.create(AccountDraft("Hong Leong Savings", AccountType.BANK, "bank"))
        return wallet to bank
    }

    private suspend fun entries() = ledger.observeAllActive().first().sortedBy { it.occurredAt }

    private val card = PaymentApp.SAMSUNG_WALLET.packageName

    @Test
    fun recordsPaymentsAndMoneyReceivedToConfirm() = runTest {
        val (wallet, bank) = setUpAccounts()
        captures.capture(tng, "DuitNow Payment", "You have paid RM12.50 to KOPI STALL SDN BHD 2", noon)
        captures.capture(tng, "You\u2019ve received money!", "TAN SAMPLE NAME has transferred RM 45.00 to you. Tap here.", noon.plusMinutes(5))
        captures.capture(card, "HLB Debit Card", "SAMPLE_SHOP RM8.90", noon.plusMinutes(9))
        captures.capture(tng, "TnG eWallet", "Enjoy RM5.00 off today", noon.plusMinutes(20))
        assertEquals(
            listOf(
                listOf(TransactionType.EXPENSE, 1250L, wallet, "expense.other", null),
                listOf(TransactionType.INCOME, 4500L, wallet, "income.other", "From TAN SAMPLE NAME"),
                listOf(TransactionType.EXPENSE, 890L, bank, "expense.other", null),
            ),
            entries().map { listOf(it.type, it.amountSen, it.accountId, it.categoryId, it.note) },
        )
        assertTrue(entries().all { it.status == TransactionStatus.PENDING && it.source == EntrySource.NOTIFICATION })
        assertEquals(1, captures.observe().first().count { it.entryId == null })
    }

    @Test
    fun remembersWhereMoneyFromAPersonGoes() = runTest {
        val (wallet, _) = setUpAccounts()
        ledger.add(EntryDraft(TransactionType.INCOME, 100, "income.family", wallet, occurredAt = noon.minusDays(9), note = "From TAN SAMPLE NAME"))
        captures.capture(tng, "", "TAN SAMPLE NAME has transferred RM 45.00 to you.", noon)
        assertEquals("income.family", entries().last().categoryId)
    }

    @Test
    fun oneManualEntryStandsForOnePayment() = runTest {
        val (wallet, _) = setUpAccounts()
        val typed = ledger.add(EntryDraft(TransactionType.EXPENSE, 200, "expense.transport.parking", wallet, occurredAt = noon.minusMinutes(1)))
        captures.capture(tng, "Payment", "You have paid RM2.00 for PARKING", noon)
        assertEquals(listOf(typed), entries().map { it.id })
        captures.capture(tng, "Payment", "You have paid RM2.00 for PARKING", noon.plusMinutes(4))
        assertEquals(2, entries().size)
    }

    @Test
    fun aScreenshotOfARecordedPaymentAddsNothing() = runTest {
        setUpAccounts()
        captures.capture(tng, "Payment", "You have paid RM2.00 for PARKING", noon)
        val shared = CapturedPayment("tng-1", PaymentKind.PAID, 200, null, PaymentSource.Tng, noon.minusMinutes(1), EntrySource.SCREENSHOT)
        val recorder = PaymentRecorder(money, ledger, choices)
        assertEquals(RecordResult.AlreadyThere(entries().single().id), recorder.record(shared))
        // Received, not paid: something else.
        assertTrue(recorder.record(shared.copy(id = "tng-2", kind = PaymentKind.RECEIVED)) is RecordResult.Added)
    }

    @Test
    fun aReloadIsATransferFromTheUsualAccount() = runTest {
        val (wallet, bank) = setUpAccounts()
        val recorder = PaymentRecorder(money, ledger, choices)
        val reload = CapturedPayment("tng-9", PaymentKind.RELOAD, 5_000, null, PaymentSource.Tng, noon, EntrySource.SCREENSHOT)
        assertEquals(RecordResult.NoAccount, recorder.record(reload))
        ledger.add(EntryDraft(TransactionType.TRANSFER, 2_000, null, bank, wallet, occurredAt = noon.minusDays(3)))
        assertTrue(recorder.record(reload) is RecordResult.Added)
        val entry = entries().last()
        assertEquals(listOf(TransactionType.TRANSFER, bank, wallet, null), listOf(entry.type, entry.accountId, entry.toAccountId, entry.categoryId))
    }

    @Test
    fun waitsForTheAccountOfAnUnknownCard() = runTest {
        val (_, bank) = setUpAccounts()
        captures.capture(card, "Other Credit Card", "SAMPLE_SHOP RM8.90", noon)
        assertEquals(0, entries().size)
        val id = captures.observe().first().single().id
        assertEquals(RecordResult.NoAccount, captures.record(id))
        choices.choose(PaymentSource.card("Other Credit Card").key, bank)
        assertTrue(captures.record(id) is RecordResult.Added)
        assertEquals(bank, entries().single().accountId)
        assertTrue(captures.record(id) is RecordResult.AlreadyThere)
    }

    @Test
    fun readsTheFullestText() {
        val plain = Notification.Builder(context, "c").setContentTitle("Card").setContentText("RM 5.00 at ...").build()
        assertEquals("Card" to "RM 5.00 at ...", plain.words())
        val big = Notification.Builder(context, "c").setContentTitle("Card").setContentText("RM 5.00 at ...")
            .setStyle(Notification.BigTextStyle().bigText("RM 5.00 at Kopi Stall on 20/12/2026")).build()
        assertEquals("RM 5.00 at Kopi Stall on 20/12/2026", big.words().second)
        assertEquals("" to "", Notification.Builder(context, "c").build().words())
    }

    @Test
    fun samplesHideEveryNumber() {
        assertEquals("RM 9,999.99 on 99/99, card 9999", maskDigits("RM 1,234.50 on 20/12, card 8842"))
        val sample = CaptureUi("1", PaymentApp.HLB, "Card 8842", "RM 5.00 paid", noon).sample
        assertEquals("[HLB Connect]\nCard 9999\nRM 9.99 paid", sample)
    }
}
