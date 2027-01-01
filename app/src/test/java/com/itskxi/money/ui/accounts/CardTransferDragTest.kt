package com.itskxi.money.ui.accounts

import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.runtime.Recomposer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.itskxi.money.domain.AccountType
import com.itskxi.money.ui.theme.CardSkin
import com.itskxi.money.ui.theme.MoneyTheme
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w384dp-h832dp-xxhdpi")
class CardTransferDragTest {
    @get:Rule
    val compose = createComposeRule()

    private val transfers = mutableListOf<Pair<String, String>>()
    private val opened = mutableListOf<String>()

    /** How often anything on the page was composed again. */
    private val compositions: Long get() = Recomposer.runningRecomposers.value.sumOf { it.changeCount }

    private fun card(id: String, name: String) = AccountCardUi(
        id = id, name = name, type = AccountType.BANK, skin = CardSkin.Bank, coverImagePath = null, last4 = null,
        currency = "MYR", includeInTotal = true, balanceSen = 12_345, monthInSen = 0, monthOutSen = 0,
    )

    private fun show(more: List<String> = emptyList()) {
        compose.setContent {
            MoneyTheme {
                AccountsScreen(
                    state = AccountsUiState(
                        loading = false,
                        cards = listOf("a" to "Savings", "b" to "Wallet", "c" to "Cash", "d" to "Travel", "e" to "Spare").plus(more.map { it to it }).map { (id, name) -> card(id, name) },
                    ),
                    actions = AccountsActions(onOpenAccount = { opened += it }, onTransfer = { from, to -> transfers += from to to }),
                )
            }
        }
    }

    private fun cardMiddle(name: String) = compose.onNodeWithContentDescription("$name RM 123.45").fetchSemanticsNode().boundsInRoot

    private fun dropOn(from: Offset, to: Offset, picture: String) {
        compose.onRoot().performTouchInput {
            down(from)
            advanceEventTime(700)
            move()
        }
        compose.onRoot().performTouchInput { repeat(10) { moveBy((to - from) / 10f) } }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/$picture.png")
        compose.onRoot().performTouchInput { up() }
        compose.waitForIdle()
    }

    /** A little inside the top edge, which is what shows of a covered card. */
    private fun edge(name: String) = cardMiddle(name).let { Offset(it.center.x, it.top + 30) }

    private fun text(name: String) = compose.onNode(hasText(name) and hasClickAction(), useUnmergedTree = false)

    @Test
    fun fanDropsOnAStrip() {
        show()
        dropOn(cardMiddle("Savings").center, edge("Travel"), "accounts-fan-drag")
        assertEquals(listOf("a" to "d"), transfers)
    }

    @Test
    fun droppingOnItselfDoesNothing() {
        show()
        val at = cardMiddle("Savings").center
        dropOn(at, at + Offset(20f, 20f), "accounts-fan-drag-self")
        assertEquals(emptyList<Pair<String, String>>(), transfers)
        assertEquals(emptyList<String>(), opened)
    }

    @Test
    fun lettingGoBelowTheCardsCallsItOff() {
        show()
        val lowest = listOf("Savings", "Wallet", "Cash", "Travel", "Spare").maxOf { cardMiddle(it).bottom }
        dropOn(cardMiddle("Savings").center, Offset(300f, lowest + 90f), "accounts-fan-drag-off")
        assertEquals(emptyList<Pair<String, String>>(), transfers)
    }

    @Test
    fun slidingDoesNotComposeTheCardsAgain() {
        // What made the first wheel stutter.
        show()
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        val spinning = compose.onNodeWithTag(CARD_DECK_TEST_TAG)
        spinning.performTouchInput { down(center); moveBy(Offset(0f, -70f)) }
        compose.mainClock.advanceTimeBy(600)
        val before = compositions
        repeat(10) {
            // Less than what brings the next card to the front.
            spinning.performTouchInput { moveBy(Offset(0f, -4f)) }
            compose.mainClock.advanceTimeByFrame()
        }
        compose.waitForIdle()
        assertEquals(before, compositions)
        spinning.performTouchInput { up() }
    }

    @Test
    fun aClosedCardAndItsTextOnlyOpenTheCard() {
        show()
        text("Cash").performClick()
        compose.waitForIdle()
        assertEquals(emptyList<String>(), opened)
        text("Cash").performClick()
        assertEquals(listOf("c"), opened)
        compose.onRoot().performTouchInput { click(edge("Wallet")) }
        compose.waitForIdle()
        assertEquals(listOf("c"), opened)
        // The open card itself only gives way; the space beside it opens the ledger, down to its lower edge.
        compose.onRoot().performTouchInput { click(cardMiddle("Wallet").center) }
        compose.waitForIdle()
        assertEquals(listOf("c"), opened)
        compose.onRoot().performTouchInput { cardMiddle("Wallet").let { click(Offset(it.right + 80, it.bottom - 20)) } }
        assertEquals(listOf("c", "b"), opened)
    }

    @Test
    fun aFarCardOpensInTheSameTimeAndTheOnesBetweenStayClosed() {
        val frames = BroadcastFrameClock()
        val clock = TestScope(frames)
        val spin = CardSpin(0f, 9, clock)
        spin.bring(8)
        assertEquals(8, spin.front)
        fun frameAt(millis: Long) {
            clock.runCurrent()
            frames.sendFrame(millis * 1_000_000)
            clock.runCurrent()
        }
        frameAt(0)
        frameAt(CardSpin.JUMP_MILLIS / 2L)
        assertTrue(spin.openness(0) in 0.05f..0.95f && spin.openness(8) in 0.05f..0.95f)
        for (i in 1..7) assertEquals(0f, spin.openness(i), 0.001f)
        frameAt(CardSpin.JUMP_MILLIS + 1L)
        assertEquals(1f, spin.openness(8), 0.001f)
        assertEquals(8f, spin.position, 0.001f)
        assertFalse(spin.jumping)
    }

    @Test
    fun theSettingsButtonWaitsUntilTheCardsRest() {
        show()
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Edit account").assertExists()
        compose.mainClock.autoAdvance = false
        val area = compose.onNodeWithTag(CARD_DECK_TEST_TAG)
        area.performTouchInput { down(center) }
        repeat(20) {
            area.performTouchInput { moveBy(Offset(0f, -12.dp.toPx())) }
            compose.mainClock.advanceTimeByFrame()
        }
        compose.mainClock.advanceTimeBy(1_000)
        // Held still by the finger, which is no rest yet.
        compose.onNodeWithContentDescription("Edit account").assertDoesNotExist()
        area.performTouchInput { up() }
        compose.mainClock.advanceTimeBy(3_000)
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Edit account").assertExists()
    }

    @Test
    fun aQuickTapIsSeenAndTheButtonComesAtOnce() {
        show()
        fun width() = compose.onNodeWithContentDescription("Savings RM 123.45").fetchSemanticsNode().boundsInRoot.width
        val whole = width()
        compose.mainClock.autoAdvance = false
        val at = cardMiddle("Savings").center
        // Down and up between two frames.
        compose.onRoot().performTouchInput { down(at); up() }
        var least = whole
        repeat(12) { compose.mainClock.advanceTimeByFrame(); compose.waitForIdle(); least = minOf(least, width()) }
        assertTrue("$least of $whole", least < whole * 0.95f)
        compose.mainClock.advanceTimeBy(1_500)
        assertEquals(whole, width(), 2f)

        compose.onRoot().performTouchInput { click(edge("Wallet")) }
        compose.mainClock.advanceTimeBy(CardSpin.JUMP_MILLIS + 60L)
        compose.onNodeWithContentDescription("Edit account").assertExists()
    }

    @Test
    fun thePageMovesAlongToTheLastCard() {
        show(more = listOf("Joint", "Fixed", "Bonus", "Final"))
        val page = compose.onNodeWithTag(CARD_DECK_TEST_TAG).fetchSemanticsNode().boundsInRoot
        val total = compose.onNodeWithText("Total assets")
        assertEquals(page.bottom, cardMiddle("Fixed").bottom, 1f)
        text("Fixed").performClick()
        compose.waitForIdle()
        text("Final").performClick()
        compose.waitForIdle()
        assertTrue("${cardMiddle("Final")} in $page", cardMiddle("Final").bottom < page.bottom - 30 && cardMiddle("Final").height > 300)
        assertTrue("the total stays", total.fetchSemanticsNode().positionInRoot.y >= 0)
    }

    @Test
    fun aShortSlideFallsBack() {
        show()
        val area = compose.onNodeWithTag(CARD_DECK_TEST_TAG)
        fun slide(by: Dp) {
            area.performTouchInput { swipe(center, center - Offset(0f, by.toPx()), 800) }
            compose.waitForIdle()
        }
        slide(50.dp)
        text("Savings").performClick()
        assertEquals(listOf("a"), opened)
        slide(120.dp)
        text("Wallet").performClick()
        assertEquals(listOf("a", "b"), opened)
    }

    @Test
    fun coveredCardsShowSixtyPercent() {
        val fan = FanLayout(listOf(100f, 50f, 100f, 100f), gap = 10f)
        fun tops(vararg open: Float) = (0..3).map { fan.top(it) { i -> open[i] }.roundToInt().toFloat() }
        assertEquals(listOf(0f, 60f, 90f, 150f), tops(0f, 0f, 0f, 1f))
        assertEquals(listOf(0f, 110f, 140f, 200f), tops(1f, 0f, 0f, 0f))
        assertEquals(listOf(0f, 60f, 120f, 180f), tops(0f, 1f, 0f, 0f))
        assertEquals(250f, fan.height, 0.01f)
    }
}
