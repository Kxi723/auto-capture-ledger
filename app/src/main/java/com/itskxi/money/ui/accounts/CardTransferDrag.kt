package com.itskxi.money.ui.accounts

import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.itskxi.money.ui.theme.MoneyRadius
import com.itskxi.money.ui.theme.MoneySize
import com.itskxi.money.ui.theme.MoneyTheme

/**
 * Dragging one account card onto another to transfer between them. Hold a card to lift it; [finger] is
 * inside the area of the cards, and [targetId] is the card under it.
 */
internal class CardTransferDrag {
    /** Card being dragged, or null. */
    var fromId by mutableStateOf<String?>(null)
        private set

    var finger by mutableStateOf(Offset.Zero)
        private set

    /** Which card can be seen at a point; set by the layout that shows them. */
    var cardAt: (Offset) -> String? = { null }

    val targetId: String?
        get() = fromId?.let { from -> cardAt(finger)?.takeIf { it != from } }

    /** @return false when there is no card at [at]. */
    fun start(at: Offset): Boolean {
        val id = cardAt(at) ?: return false
        finger = at
        fromId = id
        return true
    }

    fun move(by: Offset) {
        finger += by
    }

    /** @return the pair of accounts when the card was let go over another one. */
    fun end(): Pair<String, String>? {
        val result = fromId?.let { from -> targetId?.let { from to it } }
        fromId = null
        return result
    }

    fun cancel() {
        fromId = null
    }
}

/** Lets the cards inside be held and dragged; [onTransfer] gets the two accounts when one lands on another. */
internal fun Modifier.cardTransferArea(
    drag: CardTransferDrag,
    enabled: Boolean,
    onTransfer: (fromId: String, toId: String) -> Unit,
): Modifier = composed {
    val haptics = LocalHapticFeedback.current
    val transfer by rememberUpdatedState(onTransfer)
    if (!enabled) return@composed Modifier
    Modifier.pointerInput(drag) {
        detectDragGesturesAfterLongPress(
            onDragStart = { if (drag.start(it)) haptics.performHapticFeedback(HapticFeedbackType.LongPress) },
            onDrag = { change, by ->
                change.consume()
                val before = drag.targetId
                drag.move(by)
                val now = drag.targetId
                if (now != null && now != before) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
            },
            onDragEnd = { drag.end()?.let { (from, to) -> transfer(from, to) } },
            onDragCancel = drag::cancel,
        )
    }
}

/** Slides on through the cards while one is held near the top or bottom of an area [height] pixels high. */
@Composable
internal fun SpinWhileDragging(drag: CardTransferDrag, spin: CardSpin, height: Float) {
    val edge = with(LocalDensity.current) { 56.dp.toPx() }
    val direction by remember(drag, height) {
        derivedStateOf {
            when {
                drag.fromId == null -> 0
                drag.finger.y < edge -> -1
                drag.finger.y > height - edge -> 1
                else -> 0
            }
        }
    }
    LaunchedEffect(direction) {
        if (direction == 0) return@LaunchedEffect
        try {
            var last = withFrameNanos { it }
            while (true) {
                val now = withFrameNanos { it }
                val next = spin.position + direction * CARDS_PER_SECOND * (now - last) / 1e9f
                last = now
                if (!spin.endless && (next < 0f || next > spin.count - 1)) break
                spin.drag(next - spin.position)
            }
        } finally {
            spin.release(0f)
        }
    }
}

private const val CARDS_PER_SECOND = 2.4f

/** While a card is dragged, its place fades, and the card it would land on gets a ring. */
@Composable
internal fun Modifier.cardTransferLook(drag: CardTransferDrag, cardId: String): Modifier {
    val target by remember(drag) { derivedStateOf { drag.targetId } }
    val colors = MoneyTheme.colors
    return when (cardId) {
        drag.fromId -> alpha(0.35f)
        target -> drawWithContent {
            drawContent()
            // Two lines, so one of them shows on every photo.
            for ((color, width) in listOf(colors.onAccent to 6.dp.toPx(), colors.accent to 3.dp.toPx())) {
                drawRoundRect(
                    color = color,
                    topLeft = Offset(width / 2, width / 2),
                    size = Size(size.width - width, size.height - width),
                    cornerRadius = CornerRadius(MoneyRadius.Card.toPx() - width / 2),
                    style = Stroke(width),
                )
            }
        }
        else -> this
    }
}

/** The small copy of the card that follows the finger. */
@Composable
internal fun DraggedCard(drag: CardTransferDrag, cards: List<AccountCardUi>, cardWidth: Dp) {
    val card = cards.firstOrNull { it.id == drag.fromId } ?: return
    PlainCard(
        card = card,
        modifier = Modifier
            .width(cardWidth)
            .aspectRatio(MoneySize.CARD_ASPECT_RATIO)
            .graphicsLayer {
                val scale = DRAGGED_WIDTH_DP.dp.toPx() / size.width
                scaleX = scale
                scaleY = scale
                rotationZ = -4f
                // Above the finger, so the card it would land on stays visible.
                translationX = drag.finger.x - size.width / 2
                translationY = drag.finger.y - size.height * (0.5f + scale * 0.6f)
                alpha = 0.95f
            },
    )
}

private const val DRAGGED_WIDTH_DP = 160
