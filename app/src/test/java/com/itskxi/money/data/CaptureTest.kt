package com.itskxi.money.data

import android.app.Notification
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.itskxi.money.data.capture.CaptureAccounts
import com.itskxi.money.data.capture.CaptureDatabase
import com.itskxi.money.data.capture.CaptureEntity
import com.itskxi.money.data.capture.CaptureRepository
import com.itskxi.money.data.capture.CapturedPayment
import com.itskxi.money.data.capture.PaymentRecorder
import com.itskxi.money.data.capture.PaymentRuleStore
import com.itskxi.money.data.capture.PaymentSource
import com.itskxi.money.data.capture.RecordResult
import com.itskxi.money.data.capture.words
import com.itskxi.money.data.db.MoneyDatabase
import com.itskxi.money.domain.AccountDraft
import com.itskxi.money.domain.AccountType
import com.itskxi.money.domain.EntryDraft
import com.itskxi.money.domain.EntrySource
import com.itskxi.money.domain.BuiltInRule
import com.itskxi.money.domain.PaymentKind
import com.itskxi.money.domain.PaymentRule
import com.itskxi.money.domain.RuleOutcome
import com.itskxi.money.domain.RuleResult
import com.itskxi.money.domain.TransactionStatus
import com.itskxi.money.domain.TransactionType
import com.itskxi.money.domain.PaymentApp
import com.itskxi.money.domain.looksLikeSecurityCode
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
    private lateinit var rules: PaymentRuleStore
    private lateinit var captures: CaptureRepository

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(context, CaptureDatabase::class.java).allowMainThreadQueries().build()
        money = Room.inMemoryDatabaseBuilder(context, MoneyDatabase::class.java).allowMainThreadQueries().build()
        ledger = TransactionRepository(money, clock)
        accounts = AccountRepository(money, clock)
        choices = CaptureAccounts(context.getSharedPreferences(UUID.randomUUID().toString(), Context.MODE_PRIVATE))
        rules = PaymentRuleStore(context.getSharedPreferences(UUID.randomUUID().toString(), Context.MODE_PRIVATE))
        captures = CaptureRepository(db, PaymentRecorder(money, ledger, choices), ledger, rules, clock)
    }

    @After
    fun tearDown() {
        db.close()
        money.close()
    }

    private suspend fun kept() = captures.observe().first().map { it.text }

    private fun paid(amount: String) = "You have paid RM$amount to KOPI STALL"

    @Test
    fun keepsOnlyPayments() = runTest {
        assertTrue(captures.capture(tng, "Payment", " ${paid("4.50")} ", noon))
        assertFalse(captures.capture("com.example.chat", "Alex", paid("4.50"), noon))
        assertFalse(captures.capture("$tng.fake", "Payment", paid("1.00"), noon))
        assertFalse(captures.capture(tng, "Promo", "Enjoy RM5.00 off today", noon))
        assertFalse(captures.capture(tng, " ", "", noon))
        assertEquals(listOf(paid("4.50")), kept())
    }

    @Test
    fun neverKeepsSecurityCodes() = runTest {
        for (text in listOf("Your TAC is 123456", "123456 is your one-time password", "OTP: 9921", "您的验证码是 1234")) {
            assertTrue(text, looksLikeSecurityCode(text))
            assertFalse(captures.capture(tng, "TnG", text, noon))
        }
        assertFalse(captures.capture(tng, "Payment", "${paid("5.20")}. Never share your TAC.", noon))
        assertFalse(looksLikeSecurityCode("Paid RM 12.00 at Tactical Store, Pacific Mall"))
        assertEquals(emptyList<String>(), kept())
    }

    @Test
    fun repeatsAreKeptOnceButEqualPaymentsLaterCount() = runTest {
        assertTrue(captures.capture(tng, "Payment", paid("1.00"), noon))
        assertFalse(captures.capture(tng, "Payment", paid("1.00"), noon.plusSeconds(5)))
        assertTrue(captures.capture(tng, "Payment", paid("1.00"), noon.plusMinutes(10)))
        assertEquals(2, kept().size)
    }

    @Test
    fun twoEqualPaymentsAMinuteApartAreTwo() = runTest {
        setUpAccounts()
        captures.capture(tng, "Payment", paid("2.00"), noon)
        captures.capture(tng, "Payment", paid("2.00"), noon.plusSeconds(50))
        assertEquals(2, entries().size)
        // Their screenshots add nothing.
        val recorder = PaymentRecorder(money, ledger, choices)
        fun shot(number: Int) = CapturedPayment("tng-$number", PaymentKind.PAID, 200, null, PaymentSource.Tng, noon, EntrySource.SCREENSHOT)
        val shown = listOf(1, 2).map { (recorder.record(shot(it)) as RecordResult.AlreadyThere).entryId }
        assertEquals(entries().map { it.id }.toSet(), shown.toSet())
        assertEquals(RecordResult.AlreadyThere(shown[0]), recorder.record(shot(1)))
        // A third one was not heard at all, so its screenshot adds it.
        assertTrue(recorder.record(shot(3)) is RecordResult.Added)
        assertEquals(RecordResult.AlreadyThere("tng-3"), recorder.record(shot(3)))
        assertEquals(3, entries().size)
    }

    @Test
    fun paymentsWaitUntilAnAccountFits() = runTest {
        CategoryRepository(money, clock).seedDefaultsIfEmpty()
        captures.capture(tng, "Payment", paid("2.00"), noon)
        assertEquals(0, captures.recordWaiting())
        accounts.create(AccountDraft("TnG eWallet", AccountType.EWALLET, "bank"))
        // The next payment brings the earlier one along, and so does opening the app.
        captures.capture(tng, "Payment", paid("3.00"), noon.plusMinutes(5))
        assertEquals(listOf(200L, 300L), entries().map { it.amountSen })
        assertEquals(0, captures.recordWaiting())
    }

    @Test
    fun whatTheOldAppRecordedAlreadyIsNotAddedAgain() = runTest {
        // Both apps heard the payment; then the backup of the old one was restored here.
        captures.capture(tng, "Payment", paid("2.00"), noon)
        val (wallet, _) = setUpAccounts()
        ledger.addPending("capture-old", EntryDraft(TransactionType.EXPENSE, 200, "expense.food", wallet, occurredAt = noon), EntrySource.NOTIFICATION)
        assertEquals(0, captures.recordWaiting())
        assertEquals(listOf("capture-old"), entries().map { it.id })
        assertEquals("capture-old", captures.observe().first().single().entryId)
    }

    @Test
    fun forgetsAfterThirtyDaysAndDropsWhatIsNotAPayment() = runTest {
        captures.capture(tng, "Payment", paid("1.00"), noon.minusDays(31))
        captures.capture(tng, "Payment", paid("2.00"), noon.minusDays(29))
        // Earlier versions kept every message of the payment apps.
        db.captureDao().insert(CaptureEntity("old-1", tng, "Promo", "Enjoy RM5.00 off today", noon.minusDays(1)))
        db.captureDao().insert(CaptureEntity("old-2", "my.com.hongleongconnect.mobileconnect", "Card", "RM 5.00", noon.minusDays(1)))
        captures.deleteOld()
        assertEquals(listOf(paid("2.00")), kept())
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
        assertEquals(0, captures.observe().first().count { it.entryId == null })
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
    fun moneyFromTheOwnerIsATransfer() = runTest {
        val (wallet, bank) = setUpAccounts()
        fun received(name: String) = "$name has transferred RM 45.00 to you. Tap here."
        choices.setOwnName(" Alex  Sample Tan ")
        captures.capture(tng, "", received("ALEX SAMPLE TAN"), noon)
        // Nothing says yet which bank it came from, so it waits and is not taken for income.
        assertEquals(0, entries().size)
        choices.choose(CaptureAccounts.OWN_BANK, bank)
        assertEquals(1, captures.recordWaiting(PaymentSource.Tng))
        captures.capture(tng, "", received("ALEX SAMPLE TANG"), noon.plusMinutes(30))
        assertEquals(
            listOf(listOf(TransactionType.TRANSFER, bank, wallet, null), listOf(TransactionType.INCOME, wallet, null, "From ALEX SAMPLE TANG")),
            entries().map { listOf(it.type, it.accountId, it.toAccountId, it.note) },
        )
        assertTrue(entries().all { it.status == TransactionStatus.PENDING })
    }

    @Test
    fun waitsForTheAccountOfAnUnknownCard() = runTest {
        val (_, bank) = setUpAccounts()
        captures.capture(card, "Other Credit Card", "SAMPLE_SHOP RM8.90", noon)
        captures.capture(card, "Third Card", "SAMPLE_SHOP RM3.00", noon)
        val other = PaymentSource.card("Other Credit Card")
        assertEquals(0, captures.recordWaiting(other))
        assertEquals(0, entries().size)
        choices.choose(other.key, bank)
        assertEquals(1, captures.recordWaiting(other))
        assertEquals(listOf(bank to 890L), entries().map { it.accountId to it.amountSen })
        assertEquals(0, captures.recordWaiting(other))
        assertEquals(1, captures.observe().first().count { it.entryId == null })
    }

    private suspend fun unread() = captures.observeUnread().first().map { it.text }

    private fun rule(words: String, outcome: RuleOutcome, id: String = "r") = PaymentRule(id, PaymentApp.TNG, words, outcome)

    @Test
    fun keepsWhatItCannotReadForAWeek() = runTest {
        setUpAccounts()
        captures.capture(tng, "Promo", "Enjoy RM5.00 off today", noon.minusDays(8))
        captures.capture(tng, "Cashback", "You got RM0.30 cashback", noon.minusDays(6))
        captures.capture(tng, "Cashback", "You got RM0.30 cashback", noon.minusDays(5))
        captures.capture(tng, "Hello", "No amount here", noon)
        captures.capture(tng, "Code", "Your TAC for RM5.00 is 123456", noon)
        captures.capture("com.example.chat", "Alex", "You got RM9.00 cashback", noon)
        captures.deleteOld()
        assertEquals(listOf("You got RM0.30 cashback"), unread())
        assertEquals(noon.minusDays(5), captures.observeUnread().first().single().postedAt)
        assertEquals(0, entries().size)
    }

    @Test
    fun aRuleAddsWhatWasMissedAndWhatComesNext() = runTest {
        val (wallet, _) = setUpAccounts()
        captures.capture(tng, "Cashback", "You got RM0.30 cashback", noon.minusDays(2))
        captures.capture(tng, "Promo", "Enjoy RM5.00 off today", noon.minusDays(1))
        assertEquals(1, captures.saveRule(rule("cashback", RuleOutcome(RuleResult.INCOME, categoryId = "income.cashback"))))
        assertEquals(listOf("Enjoy RM5.00 off today"), unread())
        captures.capture(tng, "Cashback", "You got RM 1 cashback", noon)
        assertEquals(
            listOf(listOf(TransactionType.INCOME, 30L, wallet, "income.cashback"), listOf(TransactionType.INCOME, 100L, wallet, "income.cashback")),
            entries().map { listOf(it.type, it.amountSen, it.accountId, it.categoryId) },
        )
        assertTrue(entries().all { it.status == TransactionStatus.PENDING })
        assertEquals(0, captures.saveRule(rule("off today", RuleOutcome(RuleResult.IGNORE), "i")))
        assertEquals(emptyList<String>(), unread())
        captures.capture(tng, "Promo", "Enjoy RM6.00 off today", noon)
        assertEquals(emptyList<String>(), unread())
        assertEquals(2, entries().size)
    }

    @Test
    fun aRuleMadeFromAnEntryMakesItAgain() = runTest {
        val (wallet, bank) = setUpAccounts()
        captures.capture(tng, "Payment", "You have paid RM20.00 to RELOAD SAMPLE", noon)
        val id = entries().single().id
        captures.saveRule(rule("RELOAD SAMPLE", RuleOutcome(RuleResult.TRANSFER, wallet, bank)), id)
        val moved = entries().single()
        assertEquals(listOf(id, TransactionType.TRANSFER, wallet, bank, 2000L), listOf(moved.id, moved.type, moved.accountId, moved.toAccountId, moved.amountSen))
        assertEquals(TransactionStatus.PENDING, moved.status)

        captures.saveRule(rule("RELOAD SAMPLE", RuleOutcome(RuleResult.IGNORE)), id)
        assertEquals(0, entries().size)
        assertEquals(emptyList<String>(), kept())
    }

    @Test
    fun aConfirmedEntryStaysAsItIs() = runTest {
        setUpAccounts()
        captures.capture(tng, "Payment", paid("20.00"), noon)
        val id = entries().single().id
        ledger.confirm(id)
        captures.saveRule(rule("KOPI STALL", RuleOutcome(RuleResult.IGNORE)), id)
        assertEquals(listOf(id), entries().map { it.id })
        captures.capture(tng, "Payment", paid("21.00"), noon.plusHours(1))
        assertEquals(1, entries().size)
    }

    @Test
    fun anEntryStaysWhenTheNewRuleHasNoAccount() = runTest {
        val (wallet, _) = setUpAccounts()
        captures.capture(tng, "Payment", paid("20.00"), noon)
        val before = entries().single()
        captures.saveRule(rule("KOPI STALL", RuleOutcome(RuleResult.TRANSFER, wallet, "gone")), before.id)
        assertEquals(before.type to before.accountId, entries().single().let { it.type to it.accountId })
    }

    @Test
    fun builtInRulesCanBeChangedAndPutBack() = runTest {
        val (wallet, bank) = setUpAccounts()
        captures.changeBuiltIn(BuiltInRule.TNG_SENT, RuleOutcome(RuleResult.TRANSFER, wallet, bank))
        captures.changeBuiltIn(BuiltInRule.WALLET_PAID, RuleOutcome(RuleResult.IGNORE))
        captures.capture(tng, "", "RM 20.00 has been successfully transferred to TAN SAMPLE NAME.", noon)
        captures.capture(card, "HLB Debit Card", "SAMPLE_SHOP RM8.90", noon)
        assertEquals(listOf(TransactionType.TRANSFER to bank), entries().map { it.type to it.toAccountId })
        captures.changeBuiltIn(BuiltInRule.WALLET_PAID, null)
        captures.capture(card, "HLB Debit Card", "SAMPLE_SHOP RM8.90", noon.plusMinutes(1))
        assertEquals(TransactionType.EXPENSE to bank, entries().last().let { it.type to it.accountId })
    }

    @Test
    fun aRuleForATransferMeetsTheOtherNotificationOfIt() = runTest {
        val (wallet, bank) = setUpAccounts()
        choices.setOwnName("Alex Sample Tan")
        choices.choose(CaptureAccounts.OWN_BANK, bank)
        captures.saveRule(PaymentRule("w", PaymentApp.SAMSUNG_WALLET, "TOPUP SAMPLE", RuleOutcome(RuleResult.TRANSFER, bank, wallet)))
        captures.capture(card, "HLB Debit Card", "TOPUP SAMPLE RM45.00", noon)
        captures.capture(tng, "", "ALEX SAMPLE TAN has transferred RM 45.00 to you.", noon.plusSeconds(40))
        // Two notifications of one kind are two payments, as everywhere; the owner sees both and deletes one.
        assertEquals(List(2) { listOf(TransactionType.TRANSFER, bank, wallet) }, entries().map { listOf(it.type, it.accountId, it.toAccountId) })
    }

    @Test
    fun rulesAreRemembered() {
        val prefs = context.getSharedPreferences(UUID.randomUUID().toString(), Context.MODE_PRIVATE)
        val first = PaymentRuleStore(prefs)
        first.save(rule("cashback", RuleOutcome(RuleResult.INCOME, "a", null, "c")))
        first.save(rule("CASHBACK", RuleOutcome(RuleResult.EXPENSE), "newer"))
        first.change(BuiltInRule.TNG_PAID, RuleOutcome(RuleResult.IGNORE))
        assertEquals(first.rules.value, PaymentRuleStore(prefs).rules.value)
        assertEquals(listOf("newer"), first.rules.value.own.map { it.id })
        first.delete("newer")
        first.change(BuiltInRule.TNG_PAID, null)
        assertEquals(com.itskxi.money.domain.PaymentRules(), PaymentRuleStore(prefs).rules.value)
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
}
