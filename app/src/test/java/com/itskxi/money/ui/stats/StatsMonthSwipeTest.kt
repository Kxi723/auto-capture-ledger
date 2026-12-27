package com.itskxi.money.ui.stats

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.itskxi.money.ui.theme.MoneyTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.YearMonth

/** Real drags on the whole screen; 1dp is 1px here. Every month has two categories named after it. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w384dp-h600dp-mdpi")
class StatsMonthSwipeTest {
    @get:Rule
    val compose = createComposeRule()

    private val december = YearMonth.of(2026, 12)
    private var month by mutableStateOf(december)
    private val opened = mutableListOf<String>()

    private fun page(month: YearMonth) = StatsPageUi(
        summary = StatsMonthUi(month, spentSen = 10_000),
        isCurrentMonth = month == december,
        categories = listOf(
            StatsCategoryUi("big", "Big $month", "food", 7_000, 0.7f, 2, emptyList()),
            StatsCategoryUi("small", "Small $month", "home", 3_000, 0.3f, 1, emptyList()),
        ),
        trend = (5L downTo 0L).map { StatsMonthUi(chartEnd(month, december).minusMonths(it), 10_000, 20_000) },
        pace = StatsPaceUi(month, month.lengthOfMonth(), List(month.lengthOfMonth()) { it * 300L }, null).takeIf { month <= december },
        budget = null,
    )

    /** As the ViewModel gives it: the shown month and two on each side. */
    private fun state(month: YearMonth) = page(month).let {
        StatsUiState(
            loading = false, summary = it.summary, isCurrentMonth = it.isCurrentMonth, categories = it.categories, trend = it.trend, pace = it.pace,
            nearby = (-2L..2L).filter { away -> away != 0L }.map(month::plusMonths).associateWith(::page),
        )
    }

    @Before
    fun setUp() = compose.setContent {
        MoneyTheme {
            StatsScreen(
                state(month),
                StatsActions(
                    onSelectMonth = { month = it },
                    onPreviousMonth = { month = month.minusMonths(1) },
                    onNextMonth = { month = month.plusMonths(1) },
                    onToggleCategory = { opened += it },
                ),
            )
        }
    }

    private fun drag(byX: Float, byY: Float = 0f, holdFirst: Boolean = false, at: Offset? = null) {
        compose.onRoot().performTouchInput {
            down(at ?: center)
            if (holdFirst) advanceEventTime(800)
            repeat(20) { moveBy(Offset(byX / 20, byY / 20), delayMillis = 16) }
            repeat(10) { moveBy(Offset.Zero, delayMillis = 30) }
            up()
        }
        compose.waitForIdle()
    }

    /** A tile says its name, share and amount in one. */
    private fun tile(name: String) = compose.onNodeWithContentDescription(name, substring = true)

    private fun top(name: String) = tile(name).getUnclippedBoundsInRoot().top.value

    @Test
    fun leftIsTheNextMonthAndRightTheOneBefore() {
        tile("Big 2026-12").assertIsDisplayed()
        drag(220f)
        assertEquals(december.minusMonths(1), month)
        tile("Big 2026-11").assertIsDisplayed()
        compose.onNodeWithText("November 2026").assertIsDisplayed()
        drag(-220f)
        drag(-220f)
        assertEquals(december.plusMonths(1), month)
        tile("Big 2027-01").assertIsDisplayed()
        // Swiping over the tiles opens none of them.
        assertEquals(emptyList<String>(), opened)
    }

    @Test
    fun aShortDragAndAnUprightOneStayInTheMonth() {
        drag(60f)
        drag(30f, byY = -200f)
        assertEquals(december, month)
    }

    @Test
    fun theOtherMonthIsThereWhileTheFingerStillMoves() {
        compose.onRoot().performTouchInput {
            down(center)
            repeat(10) { moveBy(Offset(25f, 0f), delayMillis = 16) }
        }
        compose.waitForIdle()
        tile("Big 2026-11").assertIsDisplayed()
        compose.onNodeWithText("November 2026").assertIsDisplayed()
        assertEquals(december, month)
        compose.onRoot().performTouchInput { up() }
        compose.waitForIdle()
        assertEquals(december.minusMonths(1), month)
    }

    @Test
    fun theNextPageIsScrolledToTheSamePlace() {
        val start = top("Small 2026-12")
        drag(0f, byY = -150f)
        val scrolled = top("Small 2026-12")
        assertTrue("$start $scrolled", scrolled < start - 50)
        drag(220f)
        assertEquals(scrolled, top("Small 2026-11"), 1f)
        // Also after a jump to a month that was never drawn.
        month = YearMonth.of(2024, 5)
        compose.waitForIdle()
        assertEquals(scrolled, top("Small 2024-05"), 1f)
        drag(0f, byY = 400f)
        drag(-220f)
        assertEquals(start, top("Small 2024-06"), 1f)
    }

    @Test
    fun aHeldFingerOnThePaceChartReadsDaysInstead() {
        repeat(4) { drag(0f, byY = -280f) }
        val charts = compose.onAllNodesWithContentDescription("No earlier months to compare with yet")
        val shown = charts.fetchSemanticsNodes().indices.map { charts[it].getUnclippedBoundsInRoot() }.first { it.left.value in 0f..384f }
        val chart = Offset(300f, (shown.top + shown.bottom).value / 2)
        assertTrue("$shown", chart.y < 600f)
        drag(-200f, holdFirst = true, at = chart)
        assertEquals(december, month)
        // Without holding, the same movement turns the page.
        drag(200f, at = chart.copy(x = 100f))
        assertEquals(december.minusMonths(1), month)
    }
}
