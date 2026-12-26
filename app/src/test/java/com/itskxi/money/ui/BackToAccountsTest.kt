package com.itskxi.money.ui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.Configuration
import androidx.work.WorkManager
import com.itskxi.money.MainActivity
import com.itskxi.money.MoneyApplication
import com.itskxi.money.domain.AccountDraft
import com.itskxi.money.domain.AccountType
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The app's own [MoneyApplication]; on the JVM nothing else starts the scheduler of the daily backup. */
class TestApplication : MoneyApplication() {
    override fun onCreate() {
        WorkManager.initialize(this, Configuration.Builder().build())
        super.onCreate()
    }
}

/** The whole app, with its own database: from a card to its ledger and back. */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = TestApplication::class, qualifiers = "w384dp-h832dp-xxhdpi")
class BackToAccountsTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private fun back() = compose.runOnIdle { compose.activity.onBackPressedDispatcher.onBackPressed() }
    private fun text(name: String) = compose.onNode(hasText(name) and hasClickAction())
    private fun waitFor(text: String) = compose.waitUntilAtLeastOneExists(hasText(text), 10_000)

    @Test
    fun backReturnsToTheCardItCameFrom() {
        val accounts = (compose.activity.application as MoneyApplication).container.accountRepository
        runBlocking { listOf("One", "Two", "Three").forEach { accounts.create(AccountDraft(it, AccountType.BANK, "bank")) } }
        compose.onNodeWithText("Accounts").performClick()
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
        compose.onNodeWithText("Ledger").performClick()
        back()
        compose.waitForIdle()
        compose.onNodeWithText("Total assets").assertDoesNotExist()
    }
}
