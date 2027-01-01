package com.itskxi.money.ui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.Configuration
import androidx.work.WorkManager
import com.itskxi.money.MainActivity
import com.itskxi.money.MoneyApplication
import com.itskxi.money.domain.AccountDraft
import com.itskxi.money.domain.AccountType
import com.itskxi.money.domain.Currencies
import com.itskxi.money.domain.EntryDraft
import com.itskxi.money.domain.TransactionType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDateTime

/** The app's own [MoneyApplication]; on the JVM nothing else starts the scheduler of the daily backup. */
class TestApplication : MoneyApplication() {
    override fun onCreate() {
        // It outlives the first test of a class.
        if (!WorkManager.isInitialized()) WorkManager.initialize(this, Configuration.Builder().build())
        super.onCreate()
    }
}

/** The whole app, with its own database: from a card to its ledger, adding to it, and back. */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = TestApplication::class, qualifiers = "w384dp-h832dp-xxhdpi")
class BackToAccountsTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    /** The real app takes the currency of the place the phone is set to; other tests expect the usual ones. */
    @After
    fun tearDown() = Currencies.use(Currencies.Usual)

    @Test
    fun anotherMainCurrencyStartsTheScreensAgain() {
        val app = compose.activity.application as MoneyApplication
        // A new phone, set to the United States by the test.
        assertEquals("USD", Currencies.home)
        assertEquals(emptyList<Any>(), app.container.captureApps.chosen.value)
        runBlocking { app.container.accountRepository.create(AccountDraft("Wallet", AccountType.CASH, "bank")) }
        tab("Settings").performClick()
        waitFor("Currencies")
        text("Currencies").performClick()
        waitFor("Main currency")
        compose.waitUntilAtLeastOneExists(hasText("US dollar") and hasClickAction() and isEnabled(), 10_000)
        text("US dollar").performClick()
        waitFor("Australian dollar")
        text("Australian dollar").performClick()
        compose.waitUntil(10_000) { Currencies.home == "AUD" }
        compose.waitForIdle()
        val next = shadowOf(app).nextStartedActivity
        assertEquals(MainActivity::class.java.name, next.component?.className)
        assertEquals(listOf("AUD"), runBlocking { app.container.accountRepository.observeActive().first() }.map { it.currency })
    }

    private fun back() = compose.runOnIdle { compose.activity.onBackPressedDispatcher.onBackPressed() }
    /** The bottom bar has icons only. */
    private fun tab(name: String) = compose.onNode(hasContentDescription(name) and hasClickAction())
    private fun text(name: String) = compose.onNode(hasText(name) and hasClickAction())
    private fun waitFor(text: String) = compose.waitUntilAtLeastOneExists(hasText(text), 10_000)

    @Test
    fun backReturnsToTheCardItCameFrom() {
        val accounts = (compose.activity.application as MoneyApplication).container.accountRepository
        runBlocking { listOf("One", "Two", "Three").forEach { accounts.create(AccountDraft(it, AccountType.BANK, "bank")) } }
        tab("Accounts").performClick()
        waitFor("Two")
        text("Two").performClick()
        compose.waitForIdle()
        text("Two").performClick()
        compose.waitUntilDoesNotExist(hasText("Total assets"), 10_000)

        back()
        waitFor("Total assets")
        // The same card is open, so one tap is enough again.
        text("Two").performClick()
        compose.waitUntilDoesNotExist(hasText("Total assets"), 10_000)

        // After going elsewhere by hand, Back has nothing to do with the accounts any more.
        tab("Ledger").performClick()
        back()
        compose.waitForIdle()
        compose.onNodeWithText("Total assets").assertDoesNotExist()
    }

    @Test
    fun aPartOfACategoryOpensItsEntriesAndBackReturnsToStats() {
        val container = (compose.activity.application as MoneyApplication).container
        runBlocking {
            container.categoryRepository.seedDefaultsIfEmpty()
            val account = container.accountRepository.create(AccountDraft("One", AccountType.BANK, "bank"))
            fun entry(category: String, note: String) = EntryDraft(TransactionType.EXPENSE, 1000, category, account, occurredAt = LocalDateTime.now(), note = note)
            container.transactionRepository.add(entry("expense.food.meals", "Sample rice"))
            container.transactionRepository.add(entry("expense.food.drinks", "Sample tea"))
        }
        tab("Stats").performClick()
        val tile = hasContentDescription("Food & Drinks", substring = true) and hasClickAction()
        compose.waitUntilAtLeastOneExists(tile, 10_000)
        compose.onNode(tile).performClick()
        waitFor("Meals")
        text("Meals").performClick()
        waitFor("Meals \u00B7 Sample rice")
        compose.onNodeWithText("Meals \u00B7 Sample rice").assertIsDisplayed()
        compose.onNodeWithText("Drinks \u00B7 Sample tea").assertDoesNotExist()

        back()
        waitFor("Meals")
        compose.onNode(hasText("See all")).performClick()
        waitFor("Drinks \u00B7 Sample tea")
        // The chip gives the whole ledger back, and then Back does not lead to Stats any more.
        compose.onNodeWithContentDescription("Clear Food & Drinks filter").performClick()
        compose.waitUntilDoesNotExist(hasContentDescription("Clear Food & Drinks filter"), 10_000)
        compose.onNodeWithText("Meals \u00B7 Sample rice").assertIsDisplayed()
    }

    /** Opens the add sheet and tells whether [name] is the card in the middle; it closes again. */
    private fun assertAddsTo(name: String) {
        compose.onNodeWithContentDescription("Add transaction").performClick()
        compose.waitUntilAtLeastOneExists(hasContentDescription(name), 10_000)
        compose.waitForIdle()
        val card = compose.onNodeWithContentDescription(name).getUnclippedBoundsInRoot()
        assertEquals(192f, (card.left.value + card.right.value) / 2, 2f)
        back()
        compose.waitUntilDoesNotExist(hasContentDescription(name), 10_000)
    }

    @Test
    fun addingFromTheLedgerOfAnAccountStartsWithIt() {
        val accounts = (compose.activity.application as MoneyApplication).container.accountRepository
        runBlocking { listOf("One", "Two", "Three").forEach { accounts.create(AccountDraft(it, AccountType.BANK, "bank")) } }
        assertAddsTo("One")

        tab("Accounts").performClick()
        waitFor("Two")
        text("Two").performClick()
        compose.waitForIdle()
        text("Two").performClick()
        compose.waitUntilDoesNotExist(hasText("Total assets"), 10_000)
        assertAddsTo("Two")

        // Elsewhere the ledger that was open does not matter.
        tab("Stats").performClick()
        assertAddsTo("One")
    }
}
