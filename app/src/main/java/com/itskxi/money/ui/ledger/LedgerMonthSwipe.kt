package com.itskxi.money.ui.ledger

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.unit.dp
import com.itskxi.money.ui.theme.MoneyMotion
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.YearMonth
import kotlin.math.abs

/** Part of the width after which letting go changes the month. */
private const val CHANGE_SHARE = 0.25f

/** A flick faster than this (per second) decides by itself. */
private val FlickSpeed = 500.dp

/** Longest wait for the new month's entries before the page comes back in. */
private const val LOAD_MILLIS = 400L

/**
 * Swiping the ledger sideways: left goes to the next month, right to the one before. The page follows the
 * finger, leaves on one side and comes back with the other month from the other side.
 */
@Stable
internal class LedgerMonthSwipe(
    private val scope: CoroutineScope,
    private val month: () -> YearMonth,
    private val onPrevious: () -> Unit,
    private val onNext: () -> Unit,
) {
    val offset = Animatable(0f)
    private var running: Job? = null

    /** False while the page is leaving or coming in; a new swipe then would skip a month by accident. */
    private var changing = false

    /** Where the finger has taken the page; [offset] follows a moment later. */
    private var position = 0f

    fun start() {
        if (changing) return
        running?.cancel()
        position = offset.value
    }

    fun drag(byPx: Float) {
        if (changing) return
        position += byPx
        val to = position
        running = scope.launch { offset.snapTo(to) }
    }

    /** @param velocity px per second, right is positive. */
    fun release(width: Int, velocity: Float, flick: Float) {
        if (changing || width == 0) return
        val at = position
        running = scope.launch {
            offset.snapTo(at)
            val goes = when {
                abs(velocity) > flick -> velocity * at > 0
                else -> abs(at) > width * CHANGE_SHARE
            }
            if (goes) change(toNext = at < 0, width.toFloat()) else offset.animateTo(0f, tween(MoneyMotion.FAST_MILLIS))
        }
    }

    private suspend fun change(toNext: Boolean, width: Float) {
        changing = true
        try {
            val side = if (toNext) -width else width
            offset.animateTo(side, tween(MoneyMotion.FAST_MILLIS, easing = MoneyMotion.Standard))
            val old = month()
            if (toNext) onNext() else onPrevious()
            withTimeoutOrNull(LOAD_MILLIS) { snapshotFlow { month() }.first { it != old } }
            offset.snapTo(-side)
            offset.animateTo(0f, tween(MoneyMotion.MEDIUM_MILLIS, easing = MoneyMotion.Decelerate))
        } finally {
            changing = false
        }
    }
}

@Composable
internal fun rememberLedgerMonthSwipe(month: YearMonth, onPrevious: () -> Unit, onNext: () -> Unit): LedgerMonthSwipe {
    val scope = rememberCoroutineScope()
    val shown = rememberUpdatedState(month)
    val previous by rememberUpdatedState(onPrevious)
    val next by rememberUpdatedState(onNext)
    return remember(scope) { LedgerMonthSwipe(scope, { shown.value }, { previous() }, { next() }) }
}

/** Reads sideways drags. Up and down stay with the list and the calendar. */
internal fun Modifier.monthSwipeInput(swipe: LedgerMonthSwipe): Modifier = pointerInput(swipe) {
    var tracker = VelocityTracker()
    detectHorizontalDragGestures(
        onDragStart = {
            tracker = VelocityTracker()
            swipe.start()
        },
        onDragEnd = { swipe.release(size.width, tracker.calculateVelocity().x, FlickSpeed.toPx()) },
        onDragCancel = { swipe.release(size.width, 0f, FlickSpeed.toPx()) },
    ) { change, by ->
        tracker.addPointerInputChange(change)
        change.consume()
        swipe.drag(by)
    }
}

/** Moves the page with the finger. */
internal fun Modifier.monthSwipeOffset(swipe: LedgerMonthSwipe): Modifier =
    clipToBounds().graphicsLayer { translationX = swipe.offset.value }
