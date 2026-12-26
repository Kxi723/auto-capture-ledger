package com.itskxi.money.ui.ledger

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Real drags on a 300dp calendar above a long list; 1dp is 1px here. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w384dp-h832dp-mdpi")
class LedgerCalendarGestureTest {

    @get:Rule
    val compose = createComposeRule()

    private val list = LazyListState()
    private lateinit var state: LedgerCalendarState

    @Before
    fun setUp() {
        compose.setContent {
            state = rememberLedgerCalendarState(list)
            Column(Modifier.fillMaxSize().calendarGestures(state)) {
                Column(Modifier.fillMaxWidth().onSizeChanged { state.headerHeightPx = it.height }) {
                    Box(Modifier.fillMaxWidth().height(50.dp))
                    Box(with(state) { Modifier.calendarReveal() }.fillMaxWidth().height(300.dp))
                }
                LazyColumn(Modifier.weight(1f).fillMaxWidth(), list) {
                    items(100) { Box(Modifier.fillMaxWidth().height(48.dp)) }
                }
            }
        }
    }

    /** A slow drag in small steps, held still at the end so it does not count as a flick. */
    private fun TouchInjectionScope.drag(fromY: Float, byY: Float, release: Boolean = true) {
        down(Offset(centerX, fromY))
        repeat(40) { moveBy(Offset(0f, byY / 40), delayMillis = 16) }
        if (release) {
            repeat(10) { moveBy(Offset.Zero, delayMillis = 30) }
            up()
        }
    }

    private fun touch(block: TouchInjectionScope.() -> Unit) {
        compose.onRoot().performTouchInput(block)
        compose.waitForIdle()
    }

    private fun scrolledPx() = list.firstVisibleItemIndex * 48 + list.firstVisibleItemScrollOffset

    @Test
    fun followsTheFingerWithoutJitter() {
        touch { drag(500f, 160f, release = false) }
        val pulled = state.progress * 300
        touch { up() }
        // The list moves down with the calendar; the finger's distance must still count once.
        assertEquals(160f, pulled, 25f)
    }

    @Test
    fun headerDragFollowsTheFingerToo() {
        touch { drag(20f, 160f, release = false) }
        val pulled = state.progress * 300
        touch { up() }
        assertEquals(160f, pulled, 25f)
    }

    @Test
    fun shortPullSnapsBackAndLongPullOpens() {
        touch { drag(400f, 50f) }
        assertEquals(0f, state.progress, 0f)
        touch { drag(400f, 130f) }
        assertEquals(1f, state.progress, 0f)
        assertTrue(state.isOpen)
        assertEquals(0, scrolledPx())
    }

    @Test
    fun pushingUpClosesBeforeTheListScrolls() {
        compose.runOnIdle { state.open() }
        compose.waitForIdle()
        touch { drag(700f, -200f) }
        assertEquals(0f, state.progress, 0f)
        assertFalse(state.isOpen)
        assertEquals(0, scrolledPx())
        touch { drag(700f, -200f) }
        assertTrue(scrolledPx() > 150)
    }

    @Test
    fun staysOpenAboveThePickedDayUntilTheHeaderIsPushed() {
        compose.runOnIdle { state.open(); state.locked = true }
        compose.waitForIdle()
        touch { drag(700f, -200f) }
        assertEquals(1f, state.progress, 0f)
        assertTrue(scrolledPx() > 150)
        touch { drag(300f, -200f) }
        assertFalse(state.isOpen)
    }

    @Test
    fun oneLongPushClosesAndGoesOnScrolling() {
        compose.runOnIdle { state.open() }
        compose.waitForIdle()
        touch { drag(750f, -500f) }
        assertFalse(state.isOpen)
        assertEquals(200f, scrolledPx().toFloat(), 25f)
    }

    @Test
    fun headerOpensItEvenWhenTheListIsScrolled() {
        touch { drag(700f, -200f) }
        val scrolled = scrolledPx()
        touch { drag(20f, 200f) }
        assertTrue(state.isOpen)
        assertEquals(scrolled, scrolledPx())
    }

    @Test
    fun dragThatBeganFurtherDownOnlyScrolls() {
        touch { drag(700f, -150f) }
        val scrolled = scrolledPx()
        assertTrue(scrolled > 100)
        touch { drag(300f, scrolled + 200f) }
        assertEquals(0, scrolledPx())
        assertEquals(0f, state.progress, 0f)
        touch { drag(300f, 200f) }
        assertTrue(state.isOpen)
    }

    @Test
    fun aQuickFlickOpensAndCloses() {
        touch { swipe(Offset(centerX, 400f), Offset(centerX, 455f), durationMillis = 50) }
        assertTrue(state.isOpen)
        touch { swipe(Offset(centerX, 600f), Offset(centerX, 560f), durationMillis = 40) }
        assertFalse(state.isOpen)
        assertEquals(0, scrolledPx())
    }
}
