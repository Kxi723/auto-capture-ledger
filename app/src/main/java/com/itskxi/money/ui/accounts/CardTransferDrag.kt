package com.itskxi.money.ui.accounts

import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.ui.layout.LocalPinnableContainer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.itskxi.money.ui.theme.MoneyRadius
import com.itskxi.money.ui.theme.MoneySize
import com.itskxi.money.ui.theme.MoneyTheme

/**
 * Dragging one account card onto another to transfer between them. Hold a card to lift it; [finger] is
 * inside the list's viewport, and [targetId] is the card under it.
 */
internal class CardTransferDrag(val list: LazyListState) {
    /** Card being dragged, or null. */
    var fromId by mutableStateOf<String?>(null)
        private set

    var finger by mutableStateOf(Offset.Zero)
        private set

    /** Set by the list: cards in order. Anything else in the list is no target. */
    var cardIds: List<String> = emptyList()

    val targetId: String?
        get() {
            val from = fromId ?: return null
            val y = finger.y + list.layoutInfo.viewportStartOffset
            val item = list.layoutInfo.visibleItemsInfo.firstOrNull { y >= it.offset && y < it.offset + it.size }
            return (item?.key as? String)?.takeIf { it != from && it in cardIds }
        }

    /** @param within where the finger is inside the card. */
    fun start(cardId: String, within: Offset) {
        val item = list.layoutInfo.visibleItemsInfo.firstOrNull { it.key == cardId } ?: return
        finger = Offset(within.x, within.y + item.offset - list.layoutInfo.viewportStartOffset)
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

/** Keeps the list moving while a card is held near its top or bottom edge. */
@Composable
internal fun ScrollWhileDragging(drag: CardTransferDrag, topInsetPx: Float, bottomInsetPx: Float) {
    val step = with(LocalDensity.current) { 7.dp.toPx() }
    val edge = with(LocalDensity.current) { 64.dp.toPx() }
    val direction by remember(drag, topInsetPx, bottomInsetPx) {
        derivedStateOf {
            when {
                drag.fromId == null -> 0
                drag.finger.y < topInsetPx + edge -> -1
                drag.finger.y > drag.list.layoutInfo.viewportSize.height - bottomInsetPx - edge -> 1
                else -> 0
            }
        }
    }
    LaunchedEffect(direction) {
        // Runs only near an edge, and stops at the end of the list.
        while (if (direction > 0) drag.list.canScrollForward else direction < 0 && drag.list.canScrollBackward) {
            withFrameNanos { }
            drag.list.scrollBy(direction * step)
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
    // Without this the list would drop the card, and the gesture with it, once it scrolls out of view.
    val pinnable = LocalPinnableContainer.current
    val transfer by rememberUpdatedState(onTransfer)
    if (!enabled) return@composed Modifier
    val dragging = drag.fromId == cardId
    LaunchedEffect(dragging) {
        if (!dragging) return@LaunchedEffect
        val pin = pinnable?.pin()
        try {
            kotlinx.coroutines.awaitCancellation()
        } finally {
            pin?.release()
        }
    }
    remember(cardId) { Modifier }.pointerInput(cardId) {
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

@Composable
internal fun rememberCardTransferDrag(cards: List<AccountCardUi>): CardTransferDrag {
    val list = rememberLazyListState()
    return remember(list) { CardTransferDrag(list) }.also { drag -> drag.cardIds = cards.map { it.id } }
}

/** While a card is dragged, its place in the list fades, and the card it would land on gets a ring. */
@Composable
internal fun Modifier.cardTransferLook(drag: CardTransferDrag, cardId: String): Modifier {
    val target by remember(drag) { derivedStateOf { drag.targetId } }
    val ring = MoneyTheme.colors.onAccent
    return when (cardId) {
        drag.fromId -> alpha(0.35f)
        target -> drawWithContent {
            drawContent()
            // Over the card, a little inside its edge, so it shows on every photo.
            val inset = 5.dp.toPx()
            drawRoundRect(
                color = ring,
                topLeft = Offset(inset, inset),
                size = Size(size.width - inset * 2, size.height - inset * 2),
                cornerRadius = CornerRadius(MoneyRadius.Hero.toPx() - inset),
                style = Stroke(3.dp.toPx()),
            )
        }
        else -> this
    }
}

/** The small copy of the card that follows the finger. */
@Composable
internal fun DraggedCard(drag: CardTransferDrag, cards: List<AccountCardUi>, hideAmounts: Boolean, topInset: Dp, bottomInset: Dp) {
    val density = LocalDensity.current
    ScrollWhileDragging(drag, with(density) { topInset.toPx() }, with(density) { bottomInset.toPx() })
    val card = cards.firstOrNull { it.id == drag.fromId } ?: return
    AccountCard(
        card = card,
        hideAmounts = hideAmounts,
        onClick = {},
        onSettings = {},
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .aspectRatio(MoneySize.CARD_ASPECT_RATIO)
            .graphicsLayer {
                // Above the finger, so the card it would land on stays visible.
                scaleX = DRAGGED_SCALE
                scaleY = DRAGGED_SCALE
                translationX = drag.finger.x - size.width / 2
                translationY = drag.finger.y - size.height * (0.5f + DRAGGED_SCALE * 0.6f)
                alpha = 0.95f
            },
    )
}

private const val DRAGGED_SCALE = 0.45f
