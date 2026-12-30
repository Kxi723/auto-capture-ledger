package com.itskxi.money.ui.capture

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.itskxi.money.data.AccountRepository
import com.itskxi.money.data.CategoryRepository
import com.itskxi.money.data.TransactionRepository
import com.itskxi.money.data.capture.CaptureAccounts
import com.itskxi.money.data.capture.CaptureApp
import com.itskxi.money.data.capture.CaptureApps
import com.itskxi.money.data.capture.CaptureDatabase
import com.itskxi.money.data.capture.CaptureRepository
import com.itskxi.money.data.capture.PaymentRecorder
import com.itskxi.money.data.capture.PaymentRuleStore
import com.itskxi.money.data.db.MoneyDatabase
import com.itskxi.money.domain.AccountDraft
import com.itskxi.money.domain.AccountType
import com.itskxi.money.domain.PaymentRule
import com.itskxi.money.domain.RuleOutcome
import com.itskxi.money.domain.RuleResult
import com.itskxi.money.domain.WordPlace
import com.itskxi.money.domain.TransactionType
import com.itskxi.money.ui.closeAfter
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
import java.util.UUID

/** Writing rules, from a notification, an entry and the list. Every message here is made up. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class RulesViewModelTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val clock: Clock = Clock.fixed(Instant.parse("2026-12-20T04:00:00Z"), ZoneOffset.ofHours(8))
    private val noon = LocalDateTime.of(2026, 12, 20, 12, 0)
    private val tng = "my.com.tngdigital.ewallet"
    private lateinit var db: CaptureDatabase
    private lateinit var money: MoneyDatabase
    private lateinit var ledger: TransactionRepository
    private lateinit var captures: CaptureRepository
    private lateinit var viewModel: RulesViewModel
    private lateinit var wallet: String
    private lateinit var bank: String
    private lateinit var apps: CaptureApps

    private fun prefs() = context.getSharedPreferences(UUID.randomUUID().toString(), Context.MODE_PRIVATE)

    @Before
    fun setUp() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        db = Room.inMemoryDatabaseBuilder(context, CaptureDatabase::class.java).allowMainThreadQueries().build()
        money = Room.inMemoryDatabaseBuilder(context, MoneyDatabase::class.java).allowMainThreadQueries().build()
        ledger = TransactionRepository(money, clock)
        val categories = CategoryRepository(money, clock).also { it.seedDefaultsIfEmpty() }
        val accounts = AccountRepository(money, clock)
        wallet = accounts.create(AccountDraft("TnG", AccountType.EWALLET, "bank"))
        bank = accounts.create(AccountDraft("Savings", AccountType.BANK, "bank"))
        val choices = CaptureAccounts(prefs()).also { it.choose(CaptureAccounts.OWN_BANK, bank) }
        apps = CaptureApps(prefs())
        val recorder = PaymentRecorder(money, ledger, choices)
        captures = CaptureRepository(db, recorder, ledger, PaymentRuleStore(prefs()), apps, clock)
        viewModel = RulesViewModel(captures, choices, accounts, categories, apps)
    }

    @After
    fun tearDown() {
        money.closeAfter(viewModel)
        db.close()
        Dispatchers.resetMain()
    }

    private suspend fun form() = viewModel.form.first { it != null }!!

    private suspend fun entry() = ledger.observeAllActive().first().single()

    @Test
    fun anUnreadNotificationBecomesARule() = runTest {
        captures.capture(tng, "Cashback", "You got RM0.30 cashback", noon)
        viewModel.makeFrom(viewModel.state.first { it.unread.isNotEmpty() }.unread.single())
        assertEquals(listOf("cashback", 30L, true), form().let { listOf(it.words, it.sampleAmount?.minor, it.canSave) })
        viewModel.setWords("something else")
        assertFalse(form().canSave)
        assertTrue(form().wrongWords)
        // Too short is not the same as wrong.
        viewModel.setWords("Yo")
        assertEquals(false to false, form().let { it.wrongWords to it.canSave })
        viewModel.setWords("You got")
        viewModel.setResult(RuleResult.TRANSFER)
        assertFalse(form().canSave)
        viewModel.setCategory("expense.food")
        viewModel.setResult(RuleResult.INCOME)
        assertNull(form().outcome.categoryId)
        viewModel.save()
        assertEquals(RuleEvent.Saved(1), viewModel.events.first())
        assertNull(viewModel.form.value)
        assertEquals(TransactionType.INCOME to 30L, entry().let { it.type to it.amountSen })
    }

    @Test
    fun withoutAnAmountItCanOnlyBeIgnored() = runTest {
        captures.capture(tng, "News", "Try the new page", noon)
        viewModel.makeFrom(viewModel.state.first { it.unread.isNotEmpty() }.unread.single())
        assertEquals(RuleResult.IGNORE to true, form().let { it.outcome.result to it.canSave })
        viewModel.setResult(RuleResult.EXPENSE)
        assertEquals(true to false, form().let { it.lacksAmount to it.canSave })
        viewModel.setResult(RuleResult.IGNORE)
        viewModel.save()
        viewModel.events.first()
        viewModel.state.first { it.unread.isEmpty() }
    }

    @Test
    fun anEntryOpensItsRuleAndCanHaveOneOfItsOwn() = runTest {
        captures.saveRule(PaymentRule("all", tng, "You have paid", RuleOutcome(RuleResult.EXPENSE)))
        captures.capture(tng, "Payment", "You have paid RM12.50 to KOPI STALL", noon)
        val id = entry().id
        viewModel.openEntry(id)
        assertEquals(listOf("all", "You have paid", id), form().let { listOf(it.id, it.words, it.entryId) })
        viewModel.separate()
        assertEquals(listOf(null, "to KOPI STALL", id, true), form().let { listOf(it.id, it.words, it.entryId, it.canSave) })
        viewModel.setResult(RuleResult.TRANSFER)
        viewModel.setAccount(wallet)
        viewModel.setToAccount(bank)
        viewModel.save()
        assertEquals(RuleEvent.Saved(0), viewModel.events.first())
        assertEquals(TransactionType.TRANSFER to bank, entry().let { it.type to it.toAccountId })

        // Now that one opens. The rule for all others stays.
        viewModel.openEntry(id)
        assertEquals("to KOPI STALL", form().words)
        assertEquals(2, captures.rules.value.own.size)
        viewModel.remove()
        assertEquals(RuleEvent.Deleted, viewModel.events.first())
        assertEquals(listOf("all"), captures.rules.value.own.map { it.id })

        viewModel.openEntry("capture-gone")
        assertEquals(RuleEvent.NoMessage, viewModel.events.first())
    }

    @Test
    fun aRuleForEveryNotificationNeedsNoWords() = runTest {
        captures.capture(tng, "Sample Card", "KOPI STALL RM8.90", noon)
        captures.capture(tng, "Sample Card", "TEH HOUSE RM5.00", noon.minusHours(1))
        viewModel.makeFrom(viewModel.state.first { it.unread.size == 2 }.unread.first())
        viewModel.setWords("")
        assertFalse(form().canSave)
        viewModel.setEvery(true)
        assertTrue(form().canSave)
        viewModel.setCard(WordPlace.of("Sample Card", "KOPI STALL RM8.90", true, 0, 1))
        viewModel.setAccount(wallet)
        viewModel.save()
        assertEquals(RuleEvent.Saved(2), viewModel.events.first())
        val rule = captures.rules.value.own.single()
        // One account for all of them, so the card is left out.
        assertEquals("" to null, rule.words to rule.card)
        viewModel.edit(rule)
        assertTrue(form().every)
    }

    @Test
    fun aRuleMovesToTheTop() = runTest {
        captures.saveRule(PaymentRule("a", tng, "cashback", RuleOutcome(RuleResult.INCOME)))
        captures.saveRule(PaymentRule("b", tng, "promo", RuleOutcome(RuleResult.IGNORE)))
        val state = viewModel.state.first { it.rules.own.size == 2 }
        assertEquals(listOf("b", "a"), state.rules.ranked.map { it.id })
        viewModel.edit(state.rules.ranked.last())
        form()
        // What was changed is saved with it.
        viewModel.setWords("money back")
        viewModel.putFirst()
        viewModel.events.first()
        assertEquals(listOf("a" to "money back", "b" to "promo"), captures.rules.value.ranked.map { it.id to it.words })
    }

    @Test
    fun anArchivedAccountHasToBeChosenAgain() = runTest {
        val outcome = RuleOutcome(RuleResult.TRANSFER, wallet, bank)
        captures.saveRule(PaymentRule("r", tng, "RELOAD", outcome))
        viewModel.state.first { it.rules.own.isNotEmpty() && !it.lacksAccount(outcome) }
        AccountRepository(money, clock).archive(bank)
        val state = viewModel.state.first { it.lacksAccount(outcome) }
        viewModel.edit(state.rules.own.single())
        assertEquals(listOf(wallet, null, false), form().let { listOf(it.outcome.accountId, it.outcome.toAccountId, it.canSave) })
    }

    @Test
    fun namesAndCardsArePointedOutInTheNotification() = runTest {
        val app = CaptureApp("com.example.bank", "Sample Bank").also(apps::add)
        captures.capture(app.packageName, "", "RM5.00 sent by ALEX with card 4321", noon)
        viewModel.makeFrom(viewModel.state.first { it.unread.isNotEmpty() }.unread.single())
        val sample = form().sample!!
        assertTrue(form().asksCard)
        viewModel.setCard(WordPlace.of("", sample.text, false, 6, 6))
        viewModel.setName(WordPlace.of("", sample.text, false, 3, 3))
        // Neither stays in the words, or the rule would fit only this one.
        assertEquals("sent by", form().words)
        assertEquals("4321" to "ALEX", form().let { it.found(it.card) to it.found(it.name) })
        // An account for every card makes the card matter no more.
        viewModel.setAccount(bank)
        assertFalse(form().asksCard)
        viewModel.setResult(RuleResult.INCOME)
        viewModel.save()
        viewModel.events.first()
        val rule = captures.rules.value.own.single()
        assertEquals("sent by" to null, rule.name?.before to rule.card)
        assertEquals("From ALEX", entry().note)
        viewModel.edit(rule)
        assertEquals(rule.name, form().name)
    }

    @Test
    fun aNewRuleStartsWithAnAppThatIsRead() = runTest {
        captures.removeApp(tng)
        viewModel.state.first { tng !in it.apps && !it.loading }
        viewModel.newRule()
        assertEquals("com.samsung.android.spay", form().packageName)
    }

    @Test
    fun aRuleOfTheListComesWithANotificationItReads() = runTest {
        captures.saveRule(PaymentRule("all", tng, "You have paid", RuleOutcome(RuleResult.EXPENSE)))
        captures.capture(tng, "Payment", "You have paid RM12.50 to KOPI STALL", noon)
        viewModel.edit(captures.rules.value.own.single())
        assertEquals("You have paid RM12.50 to KOPI STALL" to true, form().let { it.sample?.text to it.canSave })
        viewModel.setName(WordPlace.of("", form().sample!!.text, false, 5, 6))
        viewModel.save()
        viewModel.events.first()
        assertEquals("KOPI STALL", captures.rules.value.own.single().name?.find("", "You have paid RM1.00 to KOPI STALL"))
    }
}
