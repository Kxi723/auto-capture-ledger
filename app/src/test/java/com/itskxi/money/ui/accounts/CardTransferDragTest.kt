package com.itskxi.money.ui.accounts

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.itskxi.money.domain.AccountType
import com.itskxi.money.ui.theme.CardSkin
import com.itskxi.money.ui.theme.MoneyTheme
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

    /** The name is in the part of a card that is never covered. */
    private fun name(name: String) = compose.onNode(hasText(name, ignoreCase = true), useUnmergedTree = true)

    private fun hold(name: String) = name(name).performTouchInput {
        down(center)
        advanceEventTime(700)
        move()
    }

    private fun dropOn(target: String) {
        val to = name(target).fetchSemanticsNode().boundsInRoot.center
        val from = name("Savings").fetchSemanticsNode().boundsInRoot.center
        hold("Savings")
        compose.onRoot().performTouchInput { repeat(10) { moveBy((to - from) / 10f) } }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/accounts-drag-$target.png")
        compose.onRoot().performTouchInput { up() }
        compose.waitForIdle()
    }

    @Test
    fun droppingOnAStripStartsATransfer() {
        show(AccountsLayout.Stack)
        dropOn("Cash")
        assertEquals(listOf("a" to "c"), transfers)
        assertEquals(emptyList<String>(), opened)
    }

    @Test
    fun droppingOnARowStartsATransfer() {
        show(AccountsLayout.List)
        dropOn("Travel")
        assertEquals(listOf("a" to "d"), transfers)
    }

    @Test
    fun droppingOnItselfDoesNothing() {
        show(AccountsLayout.Stack)
        hold("Savings")
        compose.onRoot().performTouchInput {
            moveBy(Offset(0f, 20f))
            moveBy(Offset(0f, -20f))
            up()
        }
        compose.waitForIdle()
        assertEquals(emptyList<Pair<String, String>>(), transfers)
    }

    @Test
    fun aStripIsDrawnFirstAndOpenedNext() {
        show(AccountsLayout.Stack)
        val before = name("Cash").fetchSemanticsNode().boundsInRoot.top
        name("Wallet").performClick()
        compose.waitForIdle()
        assertEquals(emptyList<String>(), opened)
        assertTrue(name("Cash").fetchSemanticsNode().boundsInRoot.top > before + 200)
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/accounts-drawn.png")
        name("Wallet").performClick()
        // Drawing another card puts the first one back.
        name("Savings").performClick()
        compose.waitForIdle()
        name("Wallet").performClick()
        assertEquals(listOf("b"), opened)
        // The last card is whole from the start.
        name("Spare").performClick()
        assertEquals(listOf("b", "e"), opened)
    }

    @Test
    fun aRowOpensAtOnce() {
        show(AccountsLayout.List)
        name("Wallet").performClick()
        assertEquals(listOf("b"), opened)
    }

    @Test
    fun aQuickSwipeOnlyScrolls() {
        show(AccountsLayout.Stack)
        name("Wallet").performTouchInput {
            down(center)
            repeat(8) { moveBy(Offset(0f, -30.dp.toPx())) }
            up()
        }
        compose.waitForIdle()
        assertEquals(emptyList<Pair<String, String>>(), transfers)
        assertEquals(emptyList<String>(), opened)
    }

    @Test
    fun theStackLeavesRoomUnderTheDrawnCard() {
        val closed = StackLayout(4, null, strip = 50f, card = 200f, gap = 10f)
        assertEquals(listOf(0f, 50f, 100f, 150f), closed.tops)
        assertEquals(350f, closed.height)
        val open = StackLayout(4, 1, strip = 50f, card = 200f, gap = 10f)
        assertEquals(listOf(0f, 50f, 260f, 310f), open.tops)
        assertEquals(listOf(50f, 250f, 310f, 510f), open.bottoms)
        // The last one is on top already.
        assertEquals(closed.tops, StackLayout(4, 3, strip = 50f, card = 200f, gap = 10f).tops)
    }
}
