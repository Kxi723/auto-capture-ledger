package com.itskxi.money.ui.categories

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.zIndex
import com.itskxi.money.domain.moved
import com.itskxi.money.ui.theme.MoneyMotion
import kotlin.math.roundToInt

/**
 * A short list whose rows can be dragged into a new order by their handle. Rows have a fixed height, so
 * the others can glide out of the way; put it inside a scrolling parent.
 *
 * @param itemId stable id of an item.
 * @param onReorder called once when a row is dropped somewhere new, with every id in its new order.
 * @param moveUpLabel accessibility label for moving a row up without dragging; likewise [moveDownLabel].
 * @param row draws one row, filling the height given. Put `handle` on its drag handle (at least 44dp);
 *   `dragged` is true while the finger holds it.
 */
@Composable
fun <T> ReorderColumn(
    items: List<T>,
    itemId: (T) -> String,
    rowHeight: Dp,
    onReorder: (List<String>) -> Unit,
    moveUpLabel: String,
    moveDownLabel: String,
    modifier: Modifier = Modifier,
    row: @Composable (item: T, handle: Modifier, dragged: Boolean) -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    // The order on screen; starts over whenever new data arrives.
    var order by remember(items) { mutableStateOf(items) }
    var draggedId by remember(items) { mutableStateOf<String?>(null) }
    var dragPx by remember(items) { mutableFloatStateOf(0f) }
    val currentOrder by rememberUpdatedState(order)
    val currentOnReorder by rememberUpdatedState(onReorder)

    Column(modifier.fillMaxWidth()) {
        items.forEachIndexed { home, item ->
            val id = itemId(item)
            key(id) {
                val dragged = draggedId == id
                val place = order.indexOfFirst { itemId(it) == id }.coerceAtLeast(0)
                // Every row stays where it was composed and is only drawn at its new place.
                val target = rowHeight * (place - home)
                val gliding by animateDpAsState(
                    targetValue = target,
                    animationSpec = if (draggedId == null) snap() else tween(MoneyMotion.FAST_MILLIS, easing = MoneyMotion.Standard),
                    label = "reorderShift",
                )
                fun move(by: Int): Boolean {
                    val at = currentOrder.indexOfFirst { itemId(it) == id }
                    if (at + by !in currentOrder.indices) return false
                    currentOnReorder(currentOrder.moved(at, at + by).map(itemId))
                    return true
                }
                val handle = Modifier
                    .semantics {
                        customActions = listOf(
                            CustomAccessibilityAction(moveUpLabel) { move(-1) },
                            CustomAccessibilityAction(moveDownLabel) { move(1) },
                        )
                    }
                    .pointerInput(items, id) {
                        val rowPx = rowHeight.toPx()
                        fun drop() {
                            val ids = order.map(itemId)
                            draggedId = null
                            dragPx = 0f
                            if (ids != items.map(itemId)) currentOnReorder(ids)
                        }
                        detectVerticalDragGestures(
                            onDragStart = {
                                draggedId = id
                                dragPx = 0f
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            },
                            onDragEnd = ::drop,
                            onDragCancel = ::drop,
                        ) { change, amount ->
                            change.consume()
                            // dragPx is the distance from where the row was picked up.
                            dragPx = (dragPx + amount).coerceIn(-home * rowPx, (items.lastIndex - home) * rowPx)
                            val goal = home + (dragPx / rowPx).roundToInt()
                            val at = order.indexOfFirst { itemId(it) == id }
                            if (goal != at) order = order.moved(at, goal)
                        }
                    }
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(rowHeight)
                        .zIndex(if (dragged) 1f else 0f)
                        .offset {
                            val y = when (draggedId) {
                                id -> dragPx.roundToInt()
                                // Not animated: when the saved order comes back, a frame of gliding would flicker.
                                null -> target.roundToPx()
                                else -> gliding.roundToPx()
                            }
                            IntOffset(0, y)
                        },
                ) {
                    row(item, handle, dragged)
                }
            }
        }
    }
}
