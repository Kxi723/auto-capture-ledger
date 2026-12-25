package com.itskxi.money.ui.ledger

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.itskxi.money.domain.EntrySource
import com.itskxi.money.domain.TransactionStatus
import com.itskxi.money.domain.TransactionType
import com.itskxi.money.ui.theme.MoneyTheme
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.YearMonth

/** Real drags on the whole screen; 1dp is 1px here. Every month has one entry named after it. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w384dp-h832dp-mdpi")
class LedgerMonthSwipeTest {
    @get:Rule
    val compose = createComposeRule()

    private val december = YearMonth.of(2026, 12)
    private var month by mutableStateOf(december)
    private val changed = mutableListOf<String>()
    private val ledgerMonth get() = month

    /** The ledger has not taken over the new month yet. */
    private var slowLedger = false

    private fun page(month: YearMonth): LedgerPageUi {
        val row = LedgerRowUi(
            id = "row-$month", type = TransactionType.EXPENSE, status = TransactionStatus.PENDING, source = EntrySource.NOTIFICATION,
            occurredAt = month.atDay(5).atTime(9, 0), amountSen = 500, feeSen = 0, categoryName = "Entry $month", parentCategoryName = null,
            categoryIconKey = "food", note = null, account = LedgerAccountUi("a", "Wallet", null, "MYR"), toAccount = null,
        )
        return LedgerPageUi(month, month == december, LedgerCalendarUi(), LedgerSummary(), 1, listOf(LedgerDayUi(month.atDay(5), 500, listOf(row))))
    }

    /** As the ViewModel gives it: the shown month and two on each side. */
    private fun state(month: YearMonth) = LedgerUiState(
        loading = false, month = month, days = page(month).days,
        nearby = (-2L..2L).filter { it != 0L }.map { month.plusMonths(it) }.associateWith(::page),
    )

    @Before
    fun setUp() {
        compose.setContent {
            MoneyTheme {
                LedgerScreen(
                    state = state(ledgerMonth),
                    actions = LedgerActions(
                        onShowMonth = { changed += "shown $it"; if (!slowLedger) month = it },
                        onPreviousMonth = { month = month.minusMonths(1) },
                        onNextMonth = { month = month.plusMonths(1) },
                        onDelete = { changed += "deleted $it" },
                        onConfirm = { changed += "confirmed $it" },
                    ),
                )
            }
        }
    }

    /** Across the row itself; held still at the end when [slow], so it is no flick. */
    private fun swipe(byX: Float, byY: Float = 0f, slow: Boolean = true) {
        val row = compose.onNodeWithText("Entry $month")
        row.assertIsDisplayed()
        row.performTouchInput { drag(byX, byY, slow) }
        compose.waitForIdle()
    }

    private fun TouchInjectionScope.drag(byX: Float, byY: Float, slow: Boolean) {
        val steps = if (slow) 20 else 4
        down(center)
        repeat(steps) { moveBy(Offset(byX / steps, byY / steps), delayMillis = if (slow) 16 else 10) }
        if (slow) repeat(10) { moveBy(Offset.Zero, delayMillis = 30) }
        up()
    }

    @Test
    fun leftIsTheNextMonthAndRightTheOneBefore() {
        swipe(-200f)
        assertEquals(december.plusMonths(1), month)
        compose.onNodeWithText("Entry 2027-01").assertIsDisplayed()
        swipe(200f)
        swipe(200f)
        assertEquals(december.minusMonths(1), month)
        // Rows are neither deleted nor confirmed by it.
        assertEquals(listOf("shown 2027-01", "shown 2026-12", "shown 2026-11"), changed)
    }

    @Test
    fun aFlickIsEnoughAndAShortDragComesBack() {
        swipe(-60f, slow = false)
        assertEquals(december.plusMonths(1), month)
        swipe(-60f)
        assertEquals(december.plusMonths(1), month)
        compose.onNodeWithText("Entry 2027-01").assertIsDisplayed()
    }

    @Test
    fun scrollingUpAndDownStaysInTheMonth() {
        swipe(30f, byY = -200f)
        swipe(-30f, byY = 200f)
        assertEquals(december, month)
    }

    @Test
    fun theOtherMonthIsThereWhileTheFingerStillMoves() {
        compose.onNodeWithText("Entry 2026-12").performTouchInput {
            down(center)
            repeat(10) { moveBy(Offset(-25f, 0f), delayMillis = 16) }
        }
        compose.waitForIdle()
        // Not let go yet: both months are on the screen, and the title is ahead already.
        compose.onNodeWithText("Entry 2027-01").assertIsDisplayed()
        compose.onNodeWithText("January 2027").assertIsDisplayed()
        assertEquals(emptyList<String>(), changed)
        compose.onRoot().performTouchInput { up() }
        compose.waitForIdle()
        assertEquals(december.plusMonths(1), month)
    }

    @Test
    fun nothingJumpsBackWhileTheLedgerCatchesUp() {
        slowLedger = true
        swipe(-250f)
        compose.onNodeWithText("Entry 2027-01").assertIsDisplayed()
        compose.onNodeWithText("January 2027").assertIsDisplayed()
        slowLedger = false
        month = december.plusMonths(1)
        compose.waitForIdle()
        compose.onNodeWithText("Entry 2027-01").assertIsDisplayed()
    }

    @Test
    fun arrowsAndJumpsMoveThePagesToo() {
        month = december.minusMonths(1)
        compose.waitForIdle()
        compose.onNodeWithText("Entry 2026-11").assertIsDisplayed()
        // Two quick presses.
        compose.mainClock.autoAdvance = false
        month = december.minusMonths(2)
        compose.mainClock.advanceTimeBy(60)
        month = december.minusMonths(3)
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        compose.onNodeWithText("Entry 2026-09").assertIsDisplayed()
        month = YearMonth.of(2023, 5)
        compose.waitForIdle()
        compose.onNodeWithText("Entry 2023-05").assertIsDisplayed()
        assertEquals(emptyList<String>(), changed)
    }
}
