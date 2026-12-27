package com.itskxi.money.ui.add

import androidx.compose.foundation.layout.height
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.itskxi.money.ui.theme.MoneyTheme
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Real swipes over the cards of the add sheet. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w360dp-h780dp-mdpi")
class AccountPagerTest {
    @get:Rule
    val compose = createComposeRule()

    private val names = listOf("Savings", "E-wallet", "Cash", "Debit")
    private var chosen by mutableStateOf("E-wallet")
    private val swiped = mutableListOf<String>()

    @Before
    fun setUp() {
        compose.setContent {
            MoneyTheme {
                AccountPager(names.map { AccountOption(it, it) }, chosen, onSelect = { swiped += it; chosen = it }, onPick = {}, Modifier.height(160.dp))
            }
        }
    }

    @Test
    fun swipingChoosesTheNextAccount() {
        compose.onRoot().performTouchInput { swipeLeft(startX = 260f, endX = 60f, durationMillis = 300) }
        compose.waitForIdle()
        assertEquals("Cash", chosen)
        assertEquals(listOf("Cash"), swiped)
        compose.onNodeWithContentDescription("Cash").assertIsDisplayed()
    }

    /** A category can bring its usual account along, and the list can choose any; neither counts as a swipe. */
    @Test
    fun followsAnAccountChosenElsewhere() {
        chosen = "Debit"
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Debit").assertIsDisplayed()
        chosen = "Savings"
        compose.mainClock.advanceTimeBy(80)
        chosen = "E-wallet"
        compose.waitForIdle()
        compose.onNodeWithContentDescription("E-wallet").assertIsDisplayed()
        assertEquals(emptyList<String>(), swiped)
        assertEquals("E-wallet", chosen)
    }
}
