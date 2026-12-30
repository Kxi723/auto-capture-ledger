package com.itskxi.money.ui.capture

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.itskxi.money.MoneyApplication
import com.itskxi.money.domain.AccountDraft
import com.itskxi.money.domain.AccountType
import com.itskxi.money.domain.Currencies
import com.itskxi.money.domain.EntryDraft
import com.itskxi.money.domain.EntrySource
import com.itskxi.money.domain.TransactionStatus
import com.itskxi.money.domain.TransactionType
import com.itskxi.money.ui.TestApplication
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.LocalDateTime

/** The notification right after a payment, in the whole app. */
@RunWith(AndroidJUnit4::class)
@Config(application = TestApplication::class)
class PaymentPromptsTest {
    private val app = ApplicationProvider.getApplicationContext<MoneyApplication>()
    private val container get() = app.container
    private val manager = app.getSystemService(NotificationManager::class.java)
    private lateinit var wallet: String
    private lateinit var bank: String

    @Before
    fun setUp() = runBlocking {
        // The phone of the test is set to the United States.
        container.currencySettings.change(Currencies.Usual)
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        container.categoryRepository.seedDefaultsIfEmpty()
        wallet = container.accountRepository.create(AccountDraft("Wallet", AccountType.EWALLET, "bank"))
        bank = container.accountRepository.create(AccountDraft("Bank", AccountType.BANK, "bank"))
    }

    private suspend fun entry(id: String, type: TransactionType, category: String?, to: String? = null) = container.transactionRepository.addPending(
        id, EntryDraft(type, 1250, category, wallet, toAccountId = to, occurredAt = LocalDateTime.now()), EntrySource.NOTIFICATION,
    )

    private fun shown(id: String): Notification? = manager.activeNotifications.firstOrNull { it.tag == id }?.notification

    private fun Notification.says() = listOf(Notification.EXTRA_TITLE, Notification.EXTRA_TEXT).map { extras.getCharSequence(it).toString() } + actions.map { it.title.toString() }

    @After
    fun tearDown() = Currencies.use(Currencies.Usual)

    @Test
    fun saysWhatWasPaidAndWhatToDo() = runBlocking {
        entry("a", TransactionType.EXPENSE, "expense.food.drinks")
        entry("b", TransactionType.EXPENSE, "expense.other")
        entry("c", TransactionType.TRANSFER, null, bank)
        for ((id, person) in listOf("a" to "KOPI STALL", "b" to null, "c" to null)) PaymentPrompts.show(app, container, id, person)
        assertEquals(listOf("Spent RM 12.50", "Drinks \u00B7 KOPI STALL \u00B7 Wallet", "Confirm", "Choose category"), shown("a")!!.says())
        assertEquals(listOf("Spent RM 12.50", "Other \u00B7 Wallet", "Choose category", "Confirm"), shown("b")!!.says())
        assertEquals(listOf("Moved RM 12.50", "Wallet to Bank", "Confirm"), shown("c")!!.says())
        // A locked phone tells nothing.
        assertEquals(Notification.VISIBILITY_SECRET, shown("a")!!.visibility)
        assertEquals(EntryRequest("a", EntryRequest.Kind.Edit), PaymentPrompts.requestOf(shadowOf(shown("a")!!.contentIntent).savedIntent))
        assertEquals(EntryRequest("a", EntryRequest.Kind.ChooseCategory), PaymentPrompts.requestOf(shadowOf(shown("a")!!.actions[1].actionIntent).savedIntent))
        assertNull(PaymentPrompts.requestOf(Intent("com.example.OTHER").putExtra("entry", "a")))
    }

    @Test
    fun hidesAmountsAndStaysQuietWhenTurnedOff() = runBlocking {
        entry("h", TransactionType.INCOME, "income.salary")
        container.preferences.setHideAmounts(true)
        PaymentPrompts.show(app, container, "h", null)
        assertFalse(shown("h")!!.says().any { "12.50" in it })
        container.preferences.setHideAmounts(false)
        PaymentPrompts.hide(app, "h")
        container.captureAccounts.setAsksAfterPaying(false)
        PaymentPrompts.show(app, container, "h", null)
        assertNull(shown("h"))
        container.captureAccounts.setAsksAfterPaying(true)
        shadowOf(app).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        PaymentPrompts.show(app, container, "h", null)
        assertNull(shown("h"))
    }

    @Test
    fun goesAwayOnceTheEntryNoLongerWaits() = runBlocking {
        for (id in listOf("x", "y", "z")) {
            entry(id, TransactionType.EXPENSE, "expense.food")
            PaymentPrompts.show(app, container, id, null)
        }
        container.transactionRepository.confirm("x")
        container.transactionRepository.delete("y")
        PaymentPrompts.tidy(app, container)
        assertEquals(listOf("z"), listOf("x", "y", "z").filter { shown(it) != null })
        // Not again for one that is done.
        PaymentPrompts.show(app, container, "x", null)
        assertNull(shown("x"))
        // One that was changed would be confirmed by what it said before.
        val entry = container.transactionRepository.byId("z")!!
        assertEquals(TransactionStatus.PENDING, entry.status)
        container.database.transactionDao().upsert(entry.copy(amountSen = 9900, updatedAt = entry.updatedAt.plusSeconds(1)))
        PaymentPrompts.tidy(app, container)
        assertNull(shown("z"))
        PaymentPrompts.show(app, container, "z", null)
        container.preferences.setHideAmounts(true)
        PaymentPrompts.tidy(app, container)
        container.preferences.setHideAmounts(false)
        assertNull(shown("z"))
    }
}
