package com.itskxi.money.ui.accounts

import androidx.compose.runtime.Recomposer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.itskxi.money.domain.AccountType
import com.itskxi.money.ui.theme.CardSkin
import com.itskxi.money.ui.theme.MoneyTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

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

    private fun show(layout: AccountsLayout) {
        compose.setContent {
            MoneyTheme {
                AccountsScreen(
                    state = AccountsUiState(
                        loading = false,
                        cards = listOf("a" to "Savings", "b" to "Wallet", "c" to "Cash", "d" to "Travel", "e" to "Spare").map { (id, name) -> card(id, name) },
                    ),
                    actions = AccountsActions(onOpenAccount = { opened += it }, onTransfer = { from, to -> transfers += from to to }),
                    layout = layout,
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
    fun wheelDropsOnTheNextCard() {
        show(AccountsLayout.Wheel)
        val next = cardMiddle("Wallet")
        dropOn(cardMiddle("Savings").center, Offset(next.center.x, next.bottom - 30), "accounts-wheel-drag")
        assertEquals(listOf("a" to "b"), transfers)
        assertEquals(emptyList<String>(), opened)
    }

    @Test
    fun fanDropsOnAStrip() {
        show(AccountsLayout.Fan)
        dropOn(cardMiddle("Savings").center, edge("Travel"), "accounts-fan-drag")
        assertEquals(listOf("a" to "d"), transfers)
    }

    @Test
    fun droppingOnItselfDoesNothing() {
        show(AccountsLayout.Wheel)
        val at = cardMiddle("Savings").center
        dropOn(at, at + Offset(20f, 20f), "accounts-wheel-drag-self")
        assertEquals(emptyList<Pair<String, String>>(), transfers)
        assertEquals(emptyList<String>(), opened)
    }

    @Test
    fun holdingAtTheEdgeReachesCardsFurtherDown() {
        show(AccountsLayout.Wheel)
        val from = cardMiddle("Savings").center
        val area = compose.onNodeWithTag(CARD_DECK_TEST_TAG).fetchSemanticsNode().boundsInRoot
        compose.mainClock.autoAdvance = false
        compose.onRoot().performTouchInput { down(from); advanceEventTime(700); move() }
        compose.mainClock.advanceTimeByFrame()
        compose.onRoot().performTouchInput { moveTo(Offset(from.x, area.bottom - 20)) }
        repeat(4) { compose.mainClock.advanceTimeByFrame(); compose.waitForIdle() }
        compose.mainClock.advanceTimeBy(4_000)
        compose.waitForIdle()
        compose.onRoot().performTouchInput { moveTo(area.center) }
        repeat(60) { compose.mainClock.advanceTimeByFrame() }
        compose.waitForIdle()
        compose.onRoot().performTouchInput { up() }
        compose.mainClock.advanceTimeBy(500)
        assertEquals(listOf("a" to "e"), transfers)
    }

    @Test
    fun wheelTurnsByTapAndBySwipe() {
        show(AccountsLayout.Wheel)
        compose.onRoot().performTouchInput { click(cardMiddle("Savings").center) }
        assertEquals(listOf("a"), opened)
        val next = cardMiddle("Wallet")
        compose.onRoot().performTouchInput { click(Offset(next.center.x, next.bottom - 30)) }
        compose.waitForIdle()
        assertEquals(listOf("a"), opened)
        compose.onNodeWithTag(CARD_DECK_TEST_TAG).performTouchInput { click(center) }
        assertEquals(listOf("a", "b"), opened)
        compose.onNodeWithTag(CARD_DECK_TEST_TAG).performTouchInput { swipe(center, center - Offset(0f, 130.dp.toPx()), 600) }
        compose.waitForIdle()
        compose.onNodeWithTag(CARD_DECK_TEST_TAG).performTouchInput { click(center) }
        assertEquals("c", opened.last())
        assertEquals(emptyList<Pair<String, String>>(), transfers)
    }

    @Test
    fun fanOpensTheLedgerFromTheTextAtOnce() {
        show(AccountsLayout.Fan)
        text("Cash").performClick()
        assertEquals(listOf("c"), opened)
        val before = cardMiddle("Travel").top
        compose.onRoot().performTouchInput { click(edge("Wallet")) }
        compose.waitForIdle()
        assertEquals(listOf("c"), opened)
        assertEquals(before, cardMiddle("Travel").top, 1f)
        compose.onRoot().performTouchInput { click(cardMiddle("Wallet").center) }
        assertEquals(listOf("c", "b"), opened)
    }

    @Test
    fun slidingDoesNotComposeTheCardsAgain() {
        // What made the first wheel stutter.
        show(AccountsLayout.Wheel)
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        val spinning = compose.onNodeWithTag(CARD_DECK_TEST_TAG)
        spinning.performTouchInput { down(center); moveBy(Offset(0f, -40f)) }
        compose.mainClock.advanceTimeBy(100)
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
    fun theEndlessWheelGoesTheShortWayRound() {
        val spin = CardSpin(0f, 9, CoroutineScope(Dispatchers.Unconfined)).apply { endless = true }
        assertEquals(-1f, spin.distance(8), 0.001f)
        assertEquals(4f, spin.distance(4), 0.001f)
        spin.drag(-1f)
        assertEquals(8, spin.front)
        assertEquals(0f, spin.distance(8), 0.001f)
        val ends = CardSpin(0f, 4, CoroutineScope(Dispatchers.Unconfined))
        repeat(50) { ends.drag(-1f) }
        assertTrue("${ends.position}", ends.position > -4f)
    }

    @Test
    fun theFanShowsAStripOfEveryCard() {
        val tops = (0..3).map { fanTop(it, 1f, strip = 50f, opensBy = 100f) }
        assertEquals(listOf(0f, 50f, 200f, 250f), tops)
        val between = (0..3).map { fanTop(it, 1.5f, strip = 50f, opensBy = 100f) }
        assertEquals(listOf(0f, 50f, 150f, 250f), between)
    }
}
