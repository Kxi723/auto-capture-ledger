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

    private fun page(month: YearMonth): LedgerUiState {
        val row = LedgerRowUi(
            id = "row-$month", type = TransactionType.EXPENSE, status = TransactionStatus.PENDING, source = EntrySource.NOTIFICATION,
            occurredAt = month.atDay(5).atTime(9, 0), amountSen = 500, feeSen = 0, categoryName = "Entry $month", parentCategoryName = null,
            categoryIconKey = "food", note = null, account = LedgerAccountUi("a", "Wallet", null, "MYR"), toAccount = null,
        )
        return LedgerUiState(loading = false, month = month, days = listOf(LedgerDayUi(month.atDay(5), 500, listOf(row))))
    }

    @Before
    fun setUp() {
        compose.setContent {
            MoneyTheme {
                LedgerScreen(
                    state = page(month),
                    actions = LedgerActions(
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
        assertEquals(emptyList<String>(), changed)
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
    fun everySwipeCountsOnce() {
        // The second one comes while the page still moves.
        compose.mainClock.autoAdvance = false
        repeat(2) { compose.onRoot().performTouchInput { down(Offset(300f, 600f)); repeat(5) { moveBy(Offset(-50f, 0f)) }; up() } }
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        assertEquals(december.plusMonths(1), month)
    }
}
