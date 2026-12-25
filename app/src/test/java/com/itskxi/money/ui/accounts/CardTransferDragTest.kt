package com.itskxi.money.ui.accounts

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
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
import org.junit.Before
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

    @Before
    fun setUp() {
        compose.setContent {
            MoneyTheme {
                AccountCardList(
                    cards = listOf("a" to "Savings", "b" to "Wallet", "c" to "Cash", "d" to "Travel", "e" to "Spare").map { (id, name) -> card(id, name) },
                    hideAmounts = false,
                    topInset = 80.dp,
                    onOpenCreate = {},
                    onOpenAccount = { opened += it },
                    onSettings = {},
                    onTransfer = { from, to -> transfers += from to to },
                )
            }
        }
    }

    private fun hold(name: String) = compose.onNodeWithText(name, ignoreCase = true).performTouchInput {
        down(center)
        advanceEventTime(700)
        move()
    }

    @Test
    fun droppingOnAnotherCardStartsATransfer() {
        hold("Savings")
        compose.onNodeWithText("Wallet", ignoreCase = true).assertExists()
        compose.onRoot().performTouchInput { repeat(10) { moveBy(Offset(0f, 24.dp.toPx())) } }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/accounts-drag.png")
        compose.onRoot().performTouchInput { up() }
        compose.waitForIdle()
        assertEquals(listOf("a" to "b"), transfers)
        assertEquals(emptyList<String>(), opened)
    }

    @Test
    fun droppingOnItselfDoesNothingAndTappingStillOpens() {
        hold("Savings")
        compose.onRoot().performTouchInput {
            moveBy(Offset(0f, 40f))
            moveBy(Offset(0f, -40f))
            up()
        }
        compose.waitForIdle()
        assertEquals(emptyList<Pair<String, String>>(), transfers)
        compose.onNodeWithText("Wallet", ignoreCase = true).performClick()
        assertEquals(listOf("b"), opened)
    }

    @Test
    fun aQuickSwipeOnlyScrolls() {
        compose.onNodeWithText("Wallet", ignoreCase = true).performTouchInput {
            down(center)
            repeat(8) { moveBy(Offset(0f, -30.dp.toPx())) }
            up()
        }
        compose.waitForIdle()
        assertEquals(emptyList<Pair<String, String>>(), transfers)
    }

    @Test
    fun holdingAtTheEdgeReachesCardsFurtherDown() {
        compose.mainClock.autoAdvance = false
        hold("Savings")
        compose.mainClock.advanceTimeByFrame()
        compose.onRoot().performTouchInput { repeat(10) { moveBy(Offset(0f, 64.dp.toPx())) } }
        // The clock stands still here, so the list has to be told about the finger before time goes on.
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(4_000)
        compose.waitForIdle()
        compose.onRoot().performTouchInput { moveBy(Offset(0f, -300.dp.toPx())) }
        compose.mainClock.advanceTimeByFrame()
        compose.onRoot().performTouchInput { up() }
        compose.mainClock.advanceTimeBy(500)
        assertEquals("a", transfers.single().first)
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/accounts-drag-end.png")
        assertEquals("e", transfers.single().second)
    }
}
