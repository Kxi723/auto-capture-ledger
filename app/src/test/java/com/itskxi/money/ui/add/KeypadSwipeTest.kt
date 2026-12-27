package com.itskxi.money.ui.add

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.itskxi.money.domain.AmountKeypad
import com.itskxi.money.ui.theme.MoneyTheme
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The operators come in with a swipe over the keys. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w384dp-h832dp-mdpi")
class KeypadSwipeTest {
    @get:Rule
    val compose = createComposeRule()

    private var typed = ""

    @Before
    fun setUp() = compose.setContent { MoneyTheme { AmountKeypadPad(true, true, onKey = { typed += it }, onSave = {}, onBlockedSave = {}) } }

    private fun tap(key: String) = compose.onNodeWithContentDescription(key).performClick()

    @Test
    fun aSwipeToEitherSideBringsThemAndSendsThemAway() {
        compose.onNodeWithContentDescription("Times").assertDoesNotExist()
        compose.onRoot().performTouchInput { swipeRight(startX = 60f, endX = 220f) }
        compose.onNodeWithContentDescription("Times").assertIsDisplayed()
        compose.onRoot().performTouchInput { swipeLeft(startX = 220f, endX = 60f) }
        compose.onNodeWithContentDescription("Times").assertDoesNotExist()
        compose.onRoot().performTouchInput { swipeLeft(startX = 220f, endX = 60f) }
        compose.onNodeWithContentDescription("Times").assertIsDisplayed()
        // Swiping types nothing.
        assertEquals("", typed)
    }

    @Test
    fun aFingerThatSlipsStillTypes() {
        // A little within the key, and half a swipe that ends on another one.
        compose.onNodeWithContentDescription("5").performTouchInput { swipeRight(startX = centerX - 12f, endX = centerX + 12f, durationMillis = 60) }
        assertEquals("5", typed)
        compose.onRoot().performTouchInput { swipeRight(startX = 60f, endX = 150f) }
        // Mostly up or down is no swipe either.
        compose.onRoot().performTouchInput { swipe(Offset(60f, 30f), Offset(190f, 160f)) }
        compose.onNodeWithContentDescription("Times").assertDoesNotExist()
        assertEquals("5", typed)
    }

    @Test
    fun theyStayUntilTheSumIsDone() {
        tap("4")
        tap("Calculate")
        tap("Times")
        tap("3")
        tap("Equals")
        assertEquals("4${AmountKeypad.TIMES}3${AmountKeypad.EQUALS}", typed)
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Times").assertDoesNotExist()
    }
}
