package com.itskxi.money.ui.ledger

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.FlingBehavior
import androidx.compose.foundation.gestures.ScrollableDefaults
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.itskxi.money.ui.theme.MoneyMotion
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sign

/** Pulling the closed calendar at least this far opens it. */
private val OpenDistance = 60.dp

/** Pushing the open calendar at least this far closes it. */
private val CloseDistance = 45.dp

/** A flick faster than this (per second) decides by itself, however short it was. */
private val FlickSpeed = 500.dp

/**
 * The pull-down calendar's position and gestures (docs/DESIGN.md section 5).
 *
 * - A drag down that starts on the header, or on the list while it is at its top, pulls the calendar
 *   open. One that starts further down the list only scrolls, so rushing back to the top never opens
 *   it by accident.
 * - Pushing up closes the calendar first, then the same drag goes on scrolling the list.
 *
 * While [locked], the calendar stays where it is and only a drag on the header itself closes it.
 *
 * The gestures are read by [calendarGestures] on the parent of header and list, which never moves. The
 * list itself slides down with the calendar, so drags measured there would lag behind the finger.
 */
@Stable
class LedgerCalendarState internal constructor(
    private val scope: CoroutineScope,
    private val density: Density,
    private val list: () -> LazyListState,
    private val fling: FlingBehavior,
) {
    /** 0 closed, 1 fully open. A fraction, so a month with more weeks simply gets taller. */
    var progress by mutableFloatStateOf(0f)
        private set

    /** Where the calendar rests, or is heading once the finger lets go. */
    var isOpen by mutableStateOf(false)
        private set

    /** True while the list shows the one day picked in the calendar: scrolling it leaves the calendar open. */
    internal var locked = false

    private var fullHeightPx = 0
    private var settling: Job? = null

    /** Height of the header, calendar included: drags that start above this line always count. */
    internal var headerHeightPx = 0

    fun open() = settle(true)

    fun close() = settle(false)

    fun toggle() = settle(!isOpen)

    /** Moves the edge by [deltaPx] (down is positive). @return how much of it was used. */
    private fun dragBy(deltaPx: Float): Float {
        if (fullHeightPx == 0) return 0f
        settling?.cancel()
        val before = progress
        progress = (before + deltaPx / fullHeightPx).coerceIn(0f, 1f)
        return (progress - before) * fullHeightPx
    }

    /** The finger let go at [velocity] (px per second, down is positive). */
    private fun release(velocity: Float) {
        val height = progress * fullHeightPx
        val flick = with(density) { FlickSpeed.toPx() }
        settle(
            when {
                progress == 0f -> false
                velocity > flick -> true
                velocity < -flick -> false
                isOpen -> height > fullHeightPx - with(density) { CloseDistance.toPx() }
                else -> height >= with(density) { OpenDistance.toPx() }
            },
        )
    }

    private fun settle(open: Boolean) {
        settling?.cancel()
        isOpen = open
        val target = if (open) 1f else 0f
        if (progress == target) return
        settling = scope.launch {
            animate(progress, target, animationSpec = tween(MoneyMotion.MEDIUM_MILLIS, easing = MoneyMotion.Decelerate)) { value, _ ->
                progress = value
            }
        }
    }

    /** Whether a drag that started at [startY] and now goes [down] (or up) is for the calendar. */
    internal fun wants(startY: Float, down: Boolean): Boolean = when {
        fullHeightPx == 0 -> false
        !down -> progress > 0f && (!locked || startY < headerHeightPx)
        progress == 1f -> false
        else -> progress > 0f || startY < headerHeightPx || !list().canScrollBackward
    }

    /** Moves the calendar and hands what is left of an upward drag to the list. */
    internal fun drag(deltaPx: Float) {
        val left = deltaPx - dragBy(deltaPx)
        if (left < 0f) {
            list().dispatchRawDelta(-left)
        }
    }

    /** End of a [drag]: the calendar settles, or the list flings when the calendar is already closed. */
    internal fun dragEnded(velocity: Float) {
        val flingList = progress == 0f && velocity < 0f
        release(velocity)
        if (flingList) scope.launch { list().scroll { with(fling) { performFling(-velocity) } } }
    }

    /** Gives the calendar its current height and hides it completely while closed. */
    internal fun Modifier.calendarReveal(): Modifier = clipToBounds().layout { measurable, constraints ->
        val placeable = measurable.measure(constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity))
        fullHeightPx = placeable.height
        val height = (placeable.height * progress).roundToInt()
        layout(placeable.width, height) {
            // Not placed while closed, so screen readers and clicks do not reach it.
            if (height > 0) placeable.place(0, 0)
        }
    }
}

/** A [LedgerCalendarState] that starts closed and stays as it is when [listState] is replaced. */
@Composable
fun rememberLedgerCalendarState(listState: LazyListState): LedgerCalendarState {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val fling = ScrollableDefaults.flingBehavior()
    val currentList by rememberUpdatedState(listState)
    return remember(scope, density, fling) { LedgerCalendarState(scope, density, { currentList }, fling) }
}

/**
 * Reads the calendar's drags; put it on the parent of the header and the list. Events are taken before
 * the children see them, but only once the drag is clearly vertical and [LedgerCalendarState.wants] it,
 * so taps, row swipes and normal scrolling are untouched.
 */
internal fun Modifier.calendarGestures(state: LedgerCalendarState): Modifier = pointerInput(state) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        val tracker = VelocityTracker().apply { addPointerInputChange(down) }
        var dragging = false
        while (true) {
            val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: break
            // Lifting counts too: after holding still, it brings the speed down to zero.
            tracker.addPointerInputChange(change)
            if (!change.pressed) {
                if (dragging) change.consume()
                break
            }
            if (dragging) {
                state.drag(change.positionChange().y)
                change.consume()
                continue
            }
            val moved = change.position - down.position
            val slop = viewConfiguration.touchSlop
            if (abs(moved.x) > slop && abs(moved.x) >= abs(moved.y)) break
            if (abs(moved.y) > slop) {
                if (!state.wants(down.position.y, down = moved.y > 0)) break
                dragging = true
                state.drag(moved.y - slop * sign(moved.y))
                change.consume()
            }
        }
        if (dragging) state.dragEnded(tracker.calculateVelocity().y)
    }
}
