package com.itskxi.money.data

import com.itskxi.money.data.capture.ShopMemory
import android.app.Notification
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.itskxi.money.data.capture.CaptureAccounts
import com.itskxi.money.data.capture.CaptureApp
import com.itskxi.money.data.capture.CaptureApps
import com.itskxi.money.data.capture.CaptureDatabase
import com.itskxi.money.data.capture.CaptureEntity
import com.itskxi.money.data.capture.CaptureRepository
import com.itskxi.money.data.capture.PaymentRecorder
import com.itskxi.money.data.capture.PaymentRuleStore
import com.itskxi.money.data.capture.PaymentSource
import com.itskxi.money.data.capture.words
import com.itskxi.money.data.db.MoneyDatabase
import com.itskxi.money.domain.AccountDraft
import com.itskxi.money.domain.AccountType
import com.itskxi.money.domain.EntryDraft
import com.itskxi.money.domain.EntrySource
import com.itskxi.money.domain.PaymentRule
import com.itskxi.money.domain.RuleOutcome
import com.itskxi.money.domain.RuleResult
import com.itskxi.money.domain.WordPlace
import com.itskxi.money.domain.TransactionStatus
import com.itskxi.money.domain.TransactionType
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
    private val tng = "my.com.tngdigital.ewallet"
    private lateinit var db: CaptureDatabase
    private lateinit var money: MoneyDatabase
    private lateinit var ledger: TransactionRepository
    private lateinit var accounts: AccountRepository
    private lateinit var choices: CaptureAccounts
    private lateinit var rules: PaymentRuleStore
    private lateinit var apps: CaptureApps
    private var rate: Long? = 3_200_000L
    private lateinit var captures: CaptureRepository
    private val shopPrefs = prefs()
    private val shops = ShopMemory(shopPrefs)
    private val asked = mutableListOf<Pair<String, String?>>()

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(context, CaptureDatabase::class.java).allowMainThreadQueries().build()
        money = Room.inMemoryDatabaseBuilder(context, MoneyDatabase::class.java).allowMainThreadQueries().build()
        ledger = TransactionRepository(money, clock)
        accounts = AccountRepository(money, clock)
        choices = CaptureAccounts(context.getSharedPreferences(UUID.randomUUID().toString(), Context.MODE_PRIVATE))
        rules = PaymentRuleStore(context.getSharedPreferences(UUID.randomUUID().toString(), Context.MODE_PRIVATE))
        apps = CaptureApps(context.getSharedPreferences(UUID.randomUUID().toString(), Context.MODE_PRIVATE))
        captures = CaptureRepository(db, PaymentRecorder(money, ledger, choices) { rate }, ledger, rules, apps, clock, shops) { id, person -> asked += id to person }
        // What somebody with these two apps would set up.
        rules.save(PaymentRule("paid", tng, "You have paid", RuleOutcome(RuleResult.EXPENSE)))
        rules.save(PaymentRule("got", tng, "has transferred", RuleOutcome(RuleResult.INCOME), name = WordPlace(false, "", "has transferred")))
        rules.save(PaymentRule("card", card, "", RuleOutcome(RuleResult.EXPENSE), card = WordPlace(true, "", "")))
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

    private val card = "com.samsung.android.spay"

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

    /** Versions before 1.8.0 read them. */
    @Test
    fun anOldScreenshotOfThePaymentStandsForIt() = runTest {
        val (wallet, _) = setUpAccounts()
        ledger.addPending("tng-1", EntryDraft(TransactionType.EXPENSE, 200, "expense.food", wallet, occurredAt = noon.minusMinutes(1)), EntrySource.SCREENSHOT)
        captures.capture(tng, "Payment", paid("2.00"), noon)
        assertEquals(listOf("tng-1"), entries().map { it.id })
        // Received, not paid: something else.
        captures.capture(tng, "", "MEI has transferred RM 2.00 to you.", noon)
        assertEquals(2, entries().size)
    }

    @Test
    fun theOwnersMoneyComesFromTheUsualAccount() = runTest {
        val (wallet, bank) = setUpAccounts()
        choices.setOwnName("ALEX")
        captures.capture(tng, "", "ALEX has transferred RM 50.00 to you.", noon)
        assertEquals(0, entries().size)
        ledger.add(EntryDraft(TransactionType.TRANSFER, 2_000, null, bank, wallet, occurredAt = noon.minusDays(3)))
        assertEquals(1, captures.recordWaiting())
        val entry = entries().last()
        assertEquals(listOf(TransactionType.TRANSFER, bank, wallet, null), listOf(entry.type, entry.accountId, entry.toAccountId, entry.categoryId))
    }

    @Test
    fun learnsTheCategoryUntilItIsArchived() = runTest {
        val (wallet, _) = setUpAccounts()
        for (day in 1L..3L) ledger.add(EntryDraft(TransactionType.EXPENSE, 500, "expense.food.drinks", wallet, occurredAt = noon.minusDays(day), note = "kopi stall"))
        captures.capture(tng, "Payment", paid("4.00"), noon)
        assertEquals("expense.food.drinks", entries().last().categoryId)
        val categories = CategoryRepository(money, clock)
        categories.setArchived("expense.food.drinks", true)
        captures.capture(tng, "Payment", paid("5.00"), noon.plusMinutes(20))
        assertEquals("expense.other", entries().last().categoryId)
        // The same when only its group is archived.
        categories.setArchived("expense.food.drinks", false)
        assertEquals("expense.food.drinks", ledger.categoryOfNote(TransactionType.EXPENSE, "Kopi stall"))
        categories.setArchived("expense.food", true)
        assertEquals(null, ledger.categoryOfNote(TransactionType.EXPENSE, "Kopi stall"))
        captures.capture(tng, "Payment", paid("6.00"), noon.plusMinutes(40))
        assertEquals("expense.other", entries().last().categoryId)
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
        assertEquals(1, captures.recordWaiting(PaymentSource.app(CaptureApp(tng, "TnG eWallet"))))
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
        val other = PaymentSource.app(CaptureApp(card, "Samsung Wallet"), "Other Credit Card")
        assertEquals(0, captures.recordWaiting(other))
        assertEquals(0, entries().size)
        choices.choose(other.key, bank)
        assertEquals(1, captures.recordWaiting(other))
        assertEquals(listOf(bank to 890L), entries().map { it.accountId to it.amountSen })
        assertEquals(0, captures.recordWaiting(other))
        assertEquals(1, captures.observe().first().count { it.entryId == null })
    }

    private suspend fun unread() = captures.observeUnread().first().map { it.text }

    private fun rule(words: String, outcome: RuleOutcome, id: String = "r") = PaymentRule(id, tng, words, outcome)

    @Test
    fun keepsWhatItCannotReadForAWeek() = runTest {
        setUpAccounts()
        captures.capture(tng, "Promo", "Enjoy RM5.00 off today", noon.minusDays(8))
        captures.capture(tng, "Cashback", "You got RM0.30 cashback", noon.minusDays(6))
        captures.capture(tng, "Cashback", "You got RM0.30 cashback", noon.minusDays(5))
        captures.capture(tng, "Cashback", "You got RM0.30 cashback", noon.minusDays(5).plusSeconds(3))
        captures.capture(tng, "Hello", "No amount here", noon.minusDays(2))
        captures.capture(tng, "Hello", "No amount here", noon.minusDays(1))
        captures.capture(tng, "Code", "Your TAC for RM5.00 is 123456", noon)
        captures.capture("com.example.chat", "Alex", "You got RM9.00 cashback", noon)
        captures.deleteOld()
        assertEquals(listOf("No amount here", "You got RM0.30 cashback", "You got RM0.30 cashback"), unread())
        assertEquals(listOf(5L, 6L), captures.observeUnread().first().drop(1).map { noon.toLocalDate().toEpochDay() - it.postedAt.toLocalDate().toEpochDay() })
        captures.clearUnread()
        assertEquals(emptyList<String>(), unread())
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
    fun aRuleForATransferMeetsTheOtherNotificationOfIt() = runTest {
        val (wallet, bank) = setUpAccounts()
        choices.setOwnName("Alex Sample Tan")
        choices.choose(CaptureAccounts.OWN_BANK, bank)
        captures.saveRule(PaymentRule("w", card, "TOPUP SAMPLE", RuleOutcome(RuleResult.TRANSFER, bank, wallet)))
        captures.capture(card, "HLB Debit Card", "TOPUP SAMPLE RM45.00", noon)
        captures.capture(tng, "", "ALEX SAMPLE TAN has transferred RM 45.00 to you.", noon.plusSeconds(40))
        assertEquals(listOf(listOf(TransactionType.TRANSFER, bank, wallet)), entries().map { listOf(it.type, it.accountId, it.toAccountId) })
    }

    private val bankApp = CaptureApp("com.example.bank", "HLB Connect")

    @Test
    fun onlyChosenAppsAreRead() = runTest {
        val (_, bank) = setUpAccounts()
        captures.capture(bankApp.packageName, "Card", "Spent RM8.90 at SAMPLE SHOP", noon)
        assertEquals(emptyList<String>(), unread())
        apps.add(bankApp)
        captures.capture(bankApp.packageName, "Card", "Spent RM8.90 at SAMPLE SHOP", noon)
        captures.capture(bankApp.packageName, "News", "The branch is closed on Friday", noon.minusMinutes(1))
        captures.capture(bankApp.packageName, "Code", "Your code is 123456", noon)
        assertEquals(listOf("Spent RM8.90 at SAMPLE SHOP", "The branch is closed on Friday"), unread())
        // Its name fits one account.
        assertEquals(1, captures.saveRule(PaymentRule("b", bankApp.packageName, "Spent", RuleOutcome(RuleResult.EXPENSE))))
        assertEquals(bank to 890L, entries().single().let { it.accountId to it.amountSen })

        captures.removeApp(bankApp.packageName)
        assertEquals(emptyList<String>(), unread())
        assertTrue(rules.rules.value.own.none { it.packageName == bankApp.packageName })
        captures.capture(bankApp.packageName, "Card", "Spent RM9.90 at SAMPLE SHOP", noon)
        assertEquals(1, entries().size)
    }

    @Test
    fun twoAppsThatTellOfOnePaymentAddOneEntry() = runTest {
        setUpAccounts()
        apps.add(bankApp)
        captures.saveRule(PaymentRule("b", bankApp.packageName, "Spent", RuleOutcome(RuleResult.EXPENSE)))
        captures.capture(card, "HLB Debit Card", "SAMPLE_SHOP RM8.90", noon)
        captures.capture(bankApp.packageName, "Card", "Spent RM8.90 at SAMPLE SHOP", noon.plusMinutes(2))
        assertEquals(1, entries().size)
        // The next equal payment is a new one, whichever app speaks first.
        captures.capture(bankApp.packageName, "Card", "Spent RM8.90 at SAMPLE SHOP", noon.plusMinutes(3))
        assertEquals(2, entries().size)
        captures.capture(card, "HLB Debit Card", "SAMPLE_SHOP RM8.90", noon.plusMinutes(3))
        assertEquals(2, entries().size)
        // Much later it is something else.
        captures.capture(card, "HLB Debit Card", "SAMPLE_SHOP RM8.90", noon.plusMinutes(20))
        assertEquals(3, entries().size)
    }

    /** The owner ignores one app because the other tells of the same payments. */
    @Test
    fun ignoringOneOfTwoAppsKeepsThePayment() = runTest {
        setUpAccounts()
        apps.add(bankApp)
        captures.saveRule(PaymentRule("b", bankApp.packageName, "Spent", RuleOutcome(RuleResult.EXPENSE)))
        captures.capture(bankApp.packageName, "Card", "Spent RM8.90 at SAMPLE SHOP", noon)
        captures.capture(card, "HLB Debit Card", "SAMPLE_SHOP RM8.90", noon.plusMinutes(1))
        val first = entries().single().id
        assertEquals("Spent RM8.90 at SAMPLE SHOP", captures.ofEntry(first)!!.text)
        captures.saveRule(PaymentRule("b", bankApp.packageName, "Spent", RuleOutcome(RuleResult.IGNORE)), first)
        val left = entries().single()
        assertEquals(890L to "SAMPLE_SHOP RM8.90", left.amountSen to captures.ofEntry(left.id)!!.text)
        assertTrue(left.id != first)
    }

    @Test
    fun aRuleChangesTheEntryOfTwoAppsOnce() = runTest {
        val (wallet, bank) = setUpAccounts()
        apps.add(bankApp)
        captures.saveRule(PaymentRule("b", bankApp.packageName, "Spent", RuleOutcome(RuleResult.EXPENSE)))
        captures.capture(card, "HLB Debit Card", "SAMPLE_SHOP RM8.90", noon)
        captures.capture(bankApp.packageName, "Card", "Spent RM8.90 at SAMPLE SHOP", noon.minusMinutes(1))
        val id = entries().single().id
        // Made by the card, although the bank's notification is older.
        assertEquals("SAMPLE_SHOP RM8.90", captures.ofEntry(id)!!.text)
        captures.saveRule(PaymentRule("s", card, "SAMPLE_SHOP", RuleOutcome(RuleResult.TRANSFER, bank, wallet)), id)
        assertEquals(listOf(listOf(id, TransactionType.TRANSFER, wallet)), entries().map { listOf(it.id, it.type, it.toAccountId) })
        // Income is not even like what the bank says, and still it is one payment.
        captures.saveRule(PaymentRule("s", card, "SAMPLE_SHOP", RuleOutcome(RuleResult.INCOME, bank)), id)
        assertEquals(listOf(id to TransactionType.INCOME), entries().map { it.id to it.type })
        assertEquals(0, captures.recordWaiting())
    }

    @Test
    fun aRuleWithAnArchivedAccountWaits() = runTest {
        val (_, bank) = setUpAccounts()
        val old = accounts.create(AccountDraft("Old card", AccountType.BANK, "bank"))
        captures.saveRule(rule("KOPI", RuleOutcome(RuleResult.EXPENSE, old)))
        accounts.archive(old)
        captures.capture(tng, "Payment", paid("5.00"), noon)
        assertEquals(0, entries().size)
        assertEquals(1, captures.saveRule(rule("KOPI", RuleOutcome(RuleResult.EXPENSE, bank))))
        assertEquals(bank, entries().single().accountId)
    }

    @Test
    fun singaporeDollarsAreConverted() = runTest {
        val (wallet, bank) = setUpAccounts()
        val dollars = accounts.create(AccountDraft("SG Cash", AccountType.CASH, "bank", currency = "SGD"))
        apps.add(bankApp)
        choices.choose(PaymentSource.app(bankApp).key, dollars)
        captures.saveRule(PaymentRule("b", bankApp.packageName, "Spent", RuleOutcome(RuleResult.EXPENSE)))
        captures.capture(card, "HLB Debit Card", "SAMPLE_SHOP S$10.00", noon)
        captures.capture(bankApp.packageName, "Card", "Spent S$2.50 at SAMPLE SHOP", noon.plusMinutes(10))
        captures.capture(bankApp.packageName, "Card", "Spent 3.50 at SAMPLE SHOP", noon.plusMinutes(20))
        assertEquals(
            listOf(listOf(bank, 3200L, 1000L, "SGD"), listOf(dollars, 250L, null, null), listOf(dollars, 350L, null, null)),
            entries().map { listOf(it.accountId, it.amountSen, it.originalAmountMinor, it.originalCurrency) },
        )
        captures.saveRule(PaymentRule("t", bankApp.packageName, "Moved", RuleOutcome(RuleResult.TRANSFER, dollars, wallet)))
        captures.capture(bankApp.packageName, "Card", "Moved S$10.00", noon.plusMinutes(30))
        assertEquals(listOf(1000L, 3200L), entries().last().let { listOf(it.amountSen, it.toAmountSen) })
    }

    @Test
    fun dollarsWaitForARate() = runTest {
        setUpAccounts()
        rate = null
        captures.capture(card, "HLB Debit Card", "SAMPLE_SHOP S$10.00", noon)
        assertEquals(0, entries().size)
        rate = 3_300_000L
        assertEquals(1, captures.recordWaiting())
        assertEquals(3300L, entries().single().amountSen)
    }

    @Test
    fun aChattyAppDoesNotFillThePhone() = runTest {
        apps.add(bankApp)
        for (number in 1..205) captures.capture(bankApp.packageName, "News", "Message number $number", noon.minusMinutes(300L - number))
        assertEquals("Message number 205" to 200, unread().let { it.first() to it.size })
    }

    @Test
    fun rulesOfTheVersionBeforeAreRead() {
        val prefs = context.getSharedPreferences(UUID.randomUUID().toString(), Context.MODE_PRIVATE)
        prefs.edit().putString("payment_rules", """{"own":[{"result":"IGNORE","id":"1","app":"TNG","words":"off today"}],"changed":{}}""").commit()
        assertEquals(listOf(rule("off today", RuleOutcome(RuleResult.IGNORE), "1")), PaymentRuleStore(prefs).rules.value.own)
        val stored = CaptureApps(prefs).also { it.add(bankApp); it.add(bankApp); it.add(CaptureApp(tng, "TnG")) }
        val known = listOf(CaptureApp(tng, "TnG eWallet"), CaptureApp(card, "Samsung Wallet"))
        assertEquals(known + bankApp, CaptureApps(prefs).chosen.value)
        stored.remove(bankApp.packageName)
        stored.remove(tng)
        assertEquals(known.drop(1), CaptureApps(prefs).chosen.value)
        // Once decided, it stays that way whatever the phone says later.
        assertEquals(known.drop(1), CaptureApps(prefs, isUpdate = false).chosen.value)
    }

    @Test
    fun rulesAreRemembered() {
        val prefs = context.getSharedPreferences(UUID.randomUUID().toString(), Context.MODE_PRIVATE)
        val first = PaymentRuleStore(prefs)
        first.save(rule("cashback", RuleOutcome(RuleResult.INCOME, "a", null, "c")))
        first.save(rule("CASHBACK", RuleOutcome(RuleResult.EXPENSE), "newer"))
        first.save(rule("", RuleOutcome(RuleResult.EXPENSE), "every"))
        assertEquals(first.rules.value, PaymentRuleStore(prefs).rules.value)
        assertEquals(listOf("newer", "every"), first.rules.value.own.map { it.id })
        first.delete("newer")
        first.delete("every")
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

    private fun prefs() = context.getSharedPreferences(UUID.randomUUID().toString(), Context.MODE_PRIVATE)

    @Test
    fun aNewPhoneStartsWithoutAppsAndAnOldOneKeepsThem() {
        val fresh = prefs()
        assertEquals(emptyList<CaptureApp>(), CaptureApps(fresh, isUpdate = false).chosen.value)
        // The next version finds a decision, not an update from before.
        assertEquals(emptyList<CaptureApp>(), CaptureApps(fresh, isUpdate = true).chosen.value)

        val old = prefs()
        old.edit().putString("payment_apps", """[{"package":"com.example.bank","label":"Sample Bank"}]""").commit()
        assertEquals(listOf(tng, card, "com.example.bank"), CaptureApps(old, isUpdate = false).chosen.value.map { it.packageName })
    }

    @Test
    fun aRuleReadsNamesAndCardsOfAnyApp() = runTest {
        val (_, bank) = setUpAccounts()
        val visa = accounts.create(AccountDraft("Holiday money", AccountType.CREDIT_CARD, "bank", last4 = "4321"))
        val app = CaptureApp("com.example.bank", "Sample Bank").also(apps::add)
        choices.choose(PaymentSource.app(app).key, bank)
        choices.choose(CaptureAccounts.OWN_BANK, visa)
        choices.setOwnName("ALEX SAMPLE TAN")
        val received = "RM50.00 received from MEI LING on 3 Jan"
        val from = WordPlace.of("", received, false, 3, 4)
        captures.saveRule(PaymentRule("in", app.packageName, "received from", RuleOutcome(RuleResult.INCOME), name = from))
        captures.capture(app.packageName, "", received, noon)
        captures.capture(app.packageName, "", "RM70.00 received from ALEX SAMPLE TAN on 4 Jan", noon.plusMinutes(5))

        val spent = "RM9.00 spent at KOPI STALL with card 1111"
        captures.saveRule(PaymentRule("out", app.packageName, "spent at", RuleOutcome(RuleResult.EXPENSE), WordPlace.of("", spent, false, 3, 4), WordPlace.of("", spent, false, 7, 7)))
        captures.capture(app.packageName, "", "RM8.00 spent at TEH HOUSE with card 4321", noon.plusMinutes(10))
        choices.setNotesPayees(true)
        captures.capture(app.packageName, "", "RM6.00 spent at TEH HOUSE with card 4321", noon.plusMinutes(20))
        // An unknown card waits for its account.
        captures.capture(app.packageName, "", spent, noon.plusMinutes(30))

        assertEquals(
            listOf(
                listOf(TransactionType.INCOME, bank, null, "From MEI LING"),
                listOf(TransactionType.TRANSFER, visa, bank, null),
                listOf(TransactionType.EXPENSE, visa, null, null),
                listOf(TransactionType.EXPENSE, visa, null, "TEH HOUSE"),
            ),
            entries().map { listOf(it.type, it.accountId, it.toAccountId, it.note) },
        )
        val unknown = PaymentSource.app(app, "1111")
        assertEquals(1, captures.observe().first().count { it.entryId == null })
        choices.choose(unknown.key, bank)
        assertEquals(1, captures.recordWaiting(unknown))
    }

    @Test
    fun banksAreFoundByTheirOtherName() = runTest {
        suspend fun fits(account: String, card: String): Boolean {
            val id = accounts.create(AccountDraft(account, AccountType.BANK, "bank"))
            val found = choices.accountFor(PaymentSource.app(CaptureApp("com.example.wallet", "Samsung Wallet"), card), money.accountDao().observeActive().first())?.id == id
            accounts.archive(id)
            return found
        }
        assertTrue(fits("Maybank savings", "MBB Debit Card"))
        assertTrue(fits("UOB One", "United Overseas Bank Card"))
        assertTrue(fits("Public Bank", "PBB Visa"))
        assertTrue(fits("HLB", "Hong Leong Debit Card"))
        assertFalse(fits("Maybank", "CIMB Debit Card"))
        // Another card of the same bank waits for its own account.
        val sample = CaptureApp("com.example.bank", "Maybank")
        accounts.create(AccountDraft("Maybank savings", AccountType.BANK, "bank", last4 = "1111"))
        assertEquals(null, choices.accountFor(PaymentSource.app(sample, "4321"), money.accountDao().observeActive().first()))
        assertEquals("1111", choices.accountFor(PaymentSource.app(sample, "1111"), money.accountDao().observeActive().first())?.last4)
        assertFalse(fits("Cash", "Sample Visa Card"))
        // On the phone too, where a Chinese character is no edge of a word.
        assertTrue(fits("\u6211\u7684CIMB\u5361", "CIMB Debit Card"))
        assertTrue(fits("\u62DB\u5546\u94F6\u884C\u50A8\u84C4", "\u62DB\u5546\u94F6\u884C"))
        assertFalse(fits("Go Savings", "Touch 'n Go eWallet"))
        assertTrue(fits("TNG", "Touch 'n Go eWallet"))
        assertTrue(fits("Touch 'n Go", "TnG eWallet"))
        // A card is not the account of the app it is in.
        val grab = accounts.create(AccountDraft("Grab", AccountType.EWALLET, "bank"))
        val app = CaptureApp("com.example.grab", "Grab")
        assertEquals(grab, choices.accountFor(PaymentSource.app(app), money.accountDao().observeActive().first())?.id)
        assertEquals(null, choices.accountFor(PaymentSource.app(app, "CIMB Visa"), money.accountDao().observeActive().first()))
    }

    @Test
    fun namesPlacesAndWordsAreRemembered() {
        val prefs = prefs()
        val first = PaymentRuleStore(prefs)
        first.save(PaymentRule("a", tng, "cashback", RuleOutcome(RuleResult.INCOME), WordPlace(false, "from", ""), WordPlace(true, "", "card")))
        assertEquals(first.rules.value, PaymentRuleStore(prefs).rules.value)
        first.deleteOf(tng)
        assertEquals(com.itskxi.money.domain.PaymentRules(), PaymentRuleStore(prefs).rules.value)
    }

    /** Version 1.6.0 knew two apps by itself. Its rules are gone, the settings of the owner are not. */
    @Test
    fun settingsOfTheVersionBeforeComeAlong() = runTest {
        val (wallet, bank) = setUpAccounts()
        val prefs = prefs()
        prefs.edit().putString("tng_account", wallet).putString("card:sample credit card", bank).putString("own_name", "ALEX").putString(
            "payment_rules",
            """{"own":[{"result":"EXPENSE","id":"long","app":"$card","words":"SAMPLE SHOP"},{"result":"IGNORE","id":"short","app":"$tng","words":"SAMPLE"}],"changed":{"TNG_PAID":{"result":"IGNORE"}},"words":{"TNG_SENT":"moved"}}""",
        ).commit()
        val moved = CaptureAccounts(prefs)
        val active = money.accountDao().observeActive().first()
        assertEquals(wallet, moved.accountFor(PaymentSource.app(CaptureApp(tng, "TnG eWallet")), active)?.id)
        assertEquals(bank, moved.accountFor(PaymentSource.app(CaptureApp(card, "Samsung Wallet"), "Sample Credit Card"), active)?.id)
        assertTrue(moved.isOwner("Alex"))
        assertEquals(moved.chosen.value, CaptureAccounts(prefs).chosen.value)
        assertFalse(prefs.contains("tng_account"))

        val store = PaymentRuleStore(prefs)
        // The one with more words counted first, and the card was read without asking.
        assertEquals(listOf("long", "short"), store.rules.value.ranked.map { it.id })
        assertEquals(WordPlace(true, "", ""), store.rules.value.ranked.first().card)
        store.putFirst("short")
        assertEquals(listOf("short", "long"), PaymentRuleStore(prefs).rules.value.ranked.map { it.id })
    }

    @Test
    fun whatWaitsWithoutItsRuleIsUnreadAgain() = runTest {
        captures.capture(tng, "Payment", paid("4.50"), noon.minusHours(1))
        assertEquals(listOf(paid("4.50")), kept())
        // Too old for the list, but not lost.
        captures.capture(tng, "Payment", paid("9.00"), noon.minusDays(10))
        captures.deleteRule("paid")
        assertEquals(listOf(paid("9.00")) to listOf(paid("4.50")), kept() to unread())
        captures.deleteOld()
        assertEquals(1 to 1, kept().size to unread().size)
        val (wallet, _) = setUpAccounts()
        assertEquals(2, captures.saveRule(rule("You have paid", RuleOutcome(RuleResult.EXPENSE))))
        assertEquals(listOf(wallet to 900L, wallet to 450L), entries().map { it.accountId to it.amountSen })
    }

    @Test
    fun anAppTakenOffStartsAgainWithoutRules() = runTest {
        setUpAccounts()
        captures.removeApp(tng)
        captures.capture(tng, "Payment", paid("4.50"), noon)
        assertEquals(0, entries().size + unread().size)
        apps.add(CaptureApp(tng, "TnG eWallet"))
        captures.capture(tng, "Payment", paid("4.50"), noon.plusMinutes(1))
        assertEquals(0 to 1, entries().size to unread().size)
    }

    @Test
    fun noticesAnAppThatChangedItsWords() = runTest {
        setUpAccounts()
        suspend fun missing() = captures.appsMissingPayments().map { it.packageName }
        fun changed(amount: Int) = "Payment of RM$amount.00 done"
        for (minute in 1..2L) captures.capture(tng, "Payment", changed(minute.toInt()), noon.plusMinutes(minute))
        captures.capture(tng, "News", "Try the new page", noon.plusMinutes(3))
        assertEquals(emptyList<String>(), missing())
        captures.capture(tng, "Payment", changed(3), noon.plusMinutes(4))
        assertEquals(listOf(tng), missing())
        // One that is read shows that the rules still fit.
        captures.capture(tng, "Payment", paid("4.00"), noon.plusMinutes(5))
        assertEquals(emptyList<String>(), missing())
        // Without a rule for payments nothing is expected of an app.
        apps.add(bankApp)
        for (minute in 1..4L) captures.capture(bankApp.packageName, "Card", changed(minute.toInt()), noon.plusMinutes(minute))
        captures.saveRule(PaymentRule("i", bankApp.packageName, "promo", RuleOutcome(RuleResult.IGNORE)))
        assertEquals(emptyList<String>(), missing())
    }

    @Test
    fun theRulesOfABackupReadWhatIsStillUnread() = runTest {
        setUpAccounts()
        captures.capture(tng, "Payment", "Payment of RM3.00 done", noon)
        rules.replace(com.itskxi.money.domain.PaymentRules(listOf(rule("Payment of", RuleOutcome(RuleResult.EXPENSE)))))
        assertEquals(1, captures.rulesReplaced())
        assertEquals(listOf(300L), entries().map { it.amountSen })
    }

    /** The shop is pointed out, so its category can be learned. */
    private suspend fun readShops() = captures.saveRule(
        PaymentRule("paid", tng, "You have paid", RuleOutcome(RuleResult.EXPENSE), name = WordPlace(false, "RM1.00 to", "")),
    )

    private suspend fun pay(shop: String, at: LocalDateTime): com.itskxi.money.data.db.TransactionEntity {
        captures.capture(tng, "Payment", "You have paid RM5.00 to $shop", at)
        return ledger.byId(asked.last().first)!!
    }

    @Test
    fun aShopKeepsTheCategoryTheOwnerConfirmed() = runTest {
        setUpAccounts()
        readShops()
        val first = pay("KOPI STALL", noon)
        assertEquals("expense.other", first.categoryId)
        // Not confirmed yet, so nothing is learned.
        assertEquals("expense.other", pay("KOPI STALL", noon.plusMinutes(20)).categoryId)
        assertTrue(ledger.confirm(first.id, "expense.food.drinks"))
        assertEquals("expense.food.drinks", pay("Kopi  Stall", noon.plusMinutes(40)).categoryId)
        assertEquals("expense.other", pay("TEH HOUSE", noon.plusMinutes(60)).categoryId)
        // Changed later: the newest payment of the shop counts.
        val next = pay("KOPI STALL", noon.plusMinutes(80))
        ledger.confirm(next.id, "expense.food.meals")
        assertEquals("expense.food.meals", pay("KOPI STALL", noon.plusMinutes(100)).categoryId)
        // Neither the note nor the memory holds the name.
        assertTrue(entries().all { it.note == null })
        assertFalse(shopPrefs.all.toString().contains("kopi", ignoreCase = true))
        // An archived category is not given to anything new.
        CategoryRepository(money, clock).setArchived("expense.food.meals", true)
        assertEquals("expense.other", pay("KOPI STALL", noon.plusMinutes(120)).categoryId)
    }

    @Test
    fun aShopIsRememberedAfterItsNotificationIsGone() = runTest {
        setUpAccounts()
        readShops()
        ledger.confirm(pay("KOPI STALL", noon.minusDays(31)).id, "expense.food.drinks")
        captures.deleteOld()
        assertEquals(emptyList<String>(), kept())
        assertEquals("expense.food.drinks", ShopMemory(shopPrefs).categoryOf("KOPI STALL"))
        // The category of a rule comes first.
        captures.saveRule(PaymentRule("k", tng, "KOPI STALL", RuleOutcome(RuleResult.EXPENSE, categoryId = "expense.food.meals"), name = WordPlace(false, "RM1.00 to", "")))
        assertEquals("expense.food.meals", pay("KOPI STALL", noon).categoryId)
    }

    @Test
    fun theLastChoiceForAShopCountsHoweverItIsWritten() = runTest {
        setUpAccounts()
        readShops()
        for ((minute, pay) in listOf("Grab" to "expense.transport", "GRAB" to "expense.food", "Grab" to "expense.shopping").withIndex()) {
            ledger.confirm(pay(pay.first, noon.plusMinutes(minute * 20L)).id, pay.second)
        }
        repeat(2) { assertEquals("expense.shopping", pay("GRAB", noon.plusMinutes(100L + it * 20)).categoryId) }
    }

    @Test
    fun whatWasLearnedOutlivesTheRule() = runTest {
        setUpAccounts()
        readShops()
        ledger.confirm(pay("KOPI STALL", noon).id, "expense.food.drinks")
        captures.deleteRule("paid")
        assertEquals("expense.food.drinks", shops.categoryOf("KOPI STALL"))
        readShops()
        ledger.confirm(pay("TEH HOUSE", noon.plusMinutes(20)).id, "expense.food.meals")
        captures.removeApp(tng)
        assertEquals("expense.food.meals", shops.categoryOf("TEH HOUSE"))
    }

    @Test
    fun asksOnlyAboutAPaymentThatWasJustMade() = runTest {
        captures.capture(tng, "Payment", paid("2.00"), noon.minusMinutes(9))
        assertEquals(0, asked.size)
        val (wallet, _) = setUpAccounts()
        // Added now, but it was made before.
        assertEquals(1, captures.recordWaiting())
        captures.capture(tng, "Payment", "Payment of RM3.00 done", noon.minusMinutes(8))
        captures.saveRule(rule("Payment of", RuleOutcome(RuleResult.EXPENSE)))
        assertEquals(0, asked.size)
        captures.capture(tng, "", "MEI has transferred RM 4.00 to you.", noon)
        assertEquals(listOf("MEI"), asked.map { it.second })
        // Told twice, or typed by hand already.
        captures.capture(tng, "", "MEI has transferred RM 4.00 to you.", noon.plusSeconds(3))
        ledger.add(EntryDraft(TransactionType.EXPENSE, 700, "expense.food", wallet, occurredAt = noon))
        captures.capture(tng, "Payment", paid("7.00"), noon.plusMinutes(1))
        assertEquals(1, asked.size)
    }

    @Test
    fun confirmsWithACategoryOnlyWhatWaits() = runTest {
        setUpAccounts()
        captures.capture(tng, "Payment", paid("4.50"), noon)
        val id = entries().single().id
        assertTrue(ledger.confirm(id, "expense.food.meals"))
        assertEquals(listOf(TransactionStatus.CONFIRMED, "expense.food.meals"), entries().single().let { listOf(it.status, it.categoryId) })
        assertEquals(com.itskxi.money.domain.MealTag.LUNCH, entries().single().mealTag)
        assertFalse(ledger.confirm(id, "expense.food.drinks"))
        assertFalse(ledger.confirm("gone", "expense.food.drinks"))
        assertEquals("expense.food.meals", entries().single().categoryId)
    }
}
