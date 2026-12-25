package com.itskxi.money.ui.ledger

import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.ScrollableDefaults
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import kotlin.math.abs

private val FirstMonth: YearMonth = YearMonth.of(2000, 1)
private const val MONTHS = 1_200

/** A drag moves the pages at once; this only guards against one that never does. */
private const val START_MILLIS = 300L

private fun pageOf(month: YearMonth): Int = ChronoUnit.MONTHS.between(FirstMonth, month).toInt().coerceIn(0, MONTHS - 1)

private fun monthOf(page: Int): YearMonth = FirstMonth.plusMonths(page.toLong())

/**
 * The months side by side: one page each, the ones beside the shown page ready before a finger touches it.
 *
 * Two things turn pages. A finger does, and then the ledger is told which month it ended on. The ledger's
 * own month does too (the arrows, the title), and then the pages follow it.
 */
@Stable
internal class LedgerPager(val pages: PagerState, private val ledgerMonth: () -> YearMonth) {
    /** From the first touch until the ledger has taken over the month the finger chose. */
    internal var byFinger by mutableStateOf(false)

    /**
     * The page that last lay still in its place. Not PagerState.settledPage, which already moves on in the
     * short moment between letting go and gliding.
     */
    internal var restingPage by mutableIntStateOf(pages.currentPage)

    /** Drags on the open calendar, which move the pages below it. */
    internal val calendarDrags = MutableInteractionSource()

    private val lists = HashMap<Pair<YearMonth, LocalDate?>, LazyListState>()

    /** The month the header belongs to: it changes as soon as its page fills more than half the width. */
    val month: YearMonth by derivedStateOf { if (byFinger) monthOf(pages.currentPage) else ledgerMonth() }

    /** True when a page lies exactly in its place and nothing moves it. */
    internal val isResting: Boolean get() = !pages.isScrollInProgress && abs(pages.currentPageOffsetFraction) < 0.001f

    fun monthAt(page: Int): YearMonth = monthOf(page)

    /**
     * Whether the entries of [page] should be built now: when it can be seen, or lies beside the page at
     * rest. A page further on waits until the movement is over, because building it would interrupt that.
     */
    fun isNeeded(page: Int): Boolean =
        abs(page - restingPage) <= 1 || pages.layoutInfo.visiblePagesInfo.any { it.index == page }

    /** One list state per month and chosen day, so each opens at its top. */
    fun listOf(month: YearMonth, day: LocalDate?): LazyListState = lists.getOrPut(month to day) { LazyListState() }
}

@Composable
internal fun rememberLedgerPager(month: YearMonth, onShowMonth: (YearMonth) -> Unit): LedgerPager {
    val ledgerMonth = rememberUpdatedState(month)
    val show by rememberUpdatedState(onShowMonth)
    val pages = rememberPagerState(initialPage = pageOf(month)) { MONTHS }
    val pager = remember(pages) { LedgerPager(pages) { ledgerMonth.value } }

    LaunchedEffect(pager) {
        merge(pages.interactionSource.interactions, pager.calendarDrags.interactions).filterIsInstance<DragInteraction.Start>().collectLatest {
            pager.byFinger = true
            withTimeoutOrNull(START_MILLIS) { snapshotFlow { pages.isScrollInProgress }.first { it } }
            // Between letting go and gliding on there is a moment without movement, but the page is not in place then.
            snapshotFlow { pager.isResting }.first { it }
            val chosen = monthOf(pages.currentPage)
            if (chosen != ledgerMonth.value) show(chosen)
            snapshotFlow { ledgerMonth.value }.first { it == chosen }
            pager.byFinger = false
        }
    }
    LaunchedEffect(pager) {
        snapshotFlow { if (pager.isResting) pages.currentPage else null }.filterNotNull().collect { pager.restingPage = it }
    }
    LaunchedEffect(pager, month) {
        val target = pageOf(month)
        if (pager.byFinger || target == pages.currentPage && !pages.isScrollInProgress) return@LaunchedEffect
        if (abs(target - pages.currentPage) <= 2) pages.animateScrollToPage(target) else pages.scrollToPage(target)
    }
    return pager
}

/** Lets a sideways drag on this element turn the pages of [pager]. */
@Composable
internal fun Modifier.turnsPages(pager: LedgerPager): Modifier = scrollable(
    state = pager.pages,
    orientation = Orientation.Horizontal,
    reverseDirection = ScrollableDefaults.reverseDirection(LocalLayoutDirection.current, Orientation.Horizontal, reverseScrolling = false),
    flingBehavior = PagerDefaults.flingBehavior(pager.pages),
    interactionSource = pager.calendarDrags,
)
