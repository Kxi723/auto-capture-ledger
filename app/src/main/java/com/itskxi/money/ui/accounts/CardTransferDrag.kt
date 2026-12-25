package com.itskxi.money.ui.accounts

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.itskxi.money.ui.theme.MoneySize
import com.itskxi.money.ui.theme.MoneyTheme

/** Where a card can be seen on the page, in pixels from the top of the first card. */
internal data class CardSlot(val id: String, val top: Float, val bottom: Float)

/**
 * Dragging one account card onto another to transfer between them. Hold a card to lift it; [finger] is
 * inside the page's viewport, and [targetId] is the card under it.
 */
internal class CardTransferDrag(val scroll: ScrollState) {
    /** Card being dragged, or null. */
    var fromId by mutableStateOf<String?>(null)
        private set

    var finger by mutableStateOf(Offset.Zero)
        private set

    /** Set by the layout that shows the cards. */
    var slots by mutableStateOf(emptyList<CardSlot>())

    /** Where the first card starts on the page: below the total. */
    var cardsTop by mutableFloatStateOf(0f)

    val targetId: String?
        get() {
            val from = fromId ?: return null
            val y = finger.y + scroll.value - cardsTop
            return slots.firstOrNull { y >= it.top && y < it.bottom }?.id?.takeIf { it != from }
        }

    /** @param within where the finger is inside the card. */
    fun start(cardId: String, within: Offset) {
        val slot = slots.firstOrNull { it.id == cardId } ?: return
        finger = Offset(within.x, within.y + slot.top + cardsTop - scroll.value)
        fromId = cardId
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

/** Keeps the page moving while a card is held near its top or bottom edge. */
@Composable
internal fun ScrollWhileDragging(drag: CardTransferDrag) {
    val step = with(LocalDensity.current) { 7.dp.toPx() }
    val edge = with(LocalDensity.current) { 64.dp.toPx() }
    val direction by remember(drag) {
        derivedStateOf {
            when {
                drag.fromId == null -> 0
                drag.finger.y < edge -> -1
                drag.finger.y > drag.scroll.viewportSize - edge -> 1
                else -> 0
            }
        }
    }
    LaunchedEffect(direction) {
        // Runs only near an edge, and stops at the end of the page.
        while (if (direction > 0) drag.scroll.canScrollForward else direction < 0 && drag.scroll.canScrollBackward) {
            withFrameNanos { }
            drag.scroll.scrollBy(direction * step)
        }
    }
}

/** Lets a card of the list be dragged; [onTransfer] gets the two accounts when it lands on another card. */
internal fun Modifier.cardTransferSource(
    drag: CardTransferDrag,
    cardId: String,
    enabled: Boolean,
    onTransfer: (fromId: String, toId: String) -> Unit,
): Modifier = composed {
    val haptics = LocalHapticFeedback.current
    val transfer by rememberUpdatedState(onTransfer)
    if (!enabled) return@composed Modifier
    Modifier.pointerInput(cardId) {
        detectDragGesturesAfterLongPress(
            onDragStart = {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                drag.start(cardId, it)
            },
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

/**
 * While a card is dragged, its place fades, and the card it would land on gets a ring.
 *
 * @param visible how much of the card can be seen from its top.
 */
@Composable
internal fun Modifier.cardTransferLook(
    drag: CardTransferDrag,
    cardId: String,
    visible: Dp,
    corner: Dp,
    ring: Color = MoneyTheme.colors.onAccent,
): Modifier {
    val target by remember(drag) { derivedStateOf { drag.targetId } }
    return when (cardId) {
        drag.fromId -> alpha(0.35f)
        target -> drawWithContent {
            drawContent()
            // Over the card, a little inside its edge, so it shows on every photo.
            val inset = 4.dp.toPx()
            drawRoundRect(
                color = ring,
                topLeft = Offset(inset, inset),
                size = Size(size.width - inset * 2, minOf(size.height, visible.toPx()) - inset * 2),
                cornerRadius = CornerRadius(corner.toPx() - inset),
                style = Stroke(2.5.dp.toPx()),
            )
        }
        else -> this
    }
}

/** The small copy of the card that follows the finger. */
@Composable
internal fun DraggedCard(drag: CardTransferDrag, cards: List<AccountCardUi>, hideAmounts: Boolean, cardWidth: Dp) {
    ScrollWhileDragging(drag)
    val card = cards.firstOrNull { it.id == drag.fromId } ?: return
    DeckCard(
        card = card,
        hideAmounts = hideAmounts,
        stripHeight = 54.dp,
        whole = false,
        onClick = {},
        onSettings = {},
        modifier = Modifier
            .width(cardWidth)
            .aspectRatio(MoneySize.CARD_ASPECT_RATIO)
            .graphicsLayer {
                // Above the finger, so the card it would land on stays visible.
                scaleX = DRAGGED_SCALE
                scaleY = DRAGGED_SCALE
                rotationZ = -4f
                translationX = drag.finger.x - size.width / 2
                translationY = drag.finger.y - size.height * (0.5f + DRAGGED_SCALE * 0.6f)
                alpha = 0.95f
            },
    )
}

private const val DRAGGED_SCALE = 0.45f
