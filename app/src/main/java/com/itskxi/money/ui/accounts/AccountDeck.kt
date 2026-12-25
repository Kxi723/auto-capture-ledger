package com.itskxi.money.ui.accounts

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import com.itskxi.money.R
import com.itskxi.money.ui.formatMoney
import com.itskxi.money.ui.icons.MoneyIcons
import com.itskxi.money.ui.theme.MoneyRadius
import com.itskxi.money.ui.theme.MoneyTheme
import kotlinx.coroutines.flow.drop
import kotlin.math.max

/** Test tag on the area the cards slide in, used by UI and screenshot tests. */
internal const val CARD_DECK_TEST_TAG = "accounts_cards"

/** What the page of the cards asks for. */
internal data class DeckCallbacks(
    val onOpenAccount: (String) -> Unit,
    val onSettings: (AccountCardUi) -> Unit,
    val onTransfer: (fromId: String, toId: String) -> Unit,
)

@Composable
private fun rememberCardSpin(cards: List<AccountCardUi>): CardSpin {
    val scope = rememberCoroutineScope()
    var saved by rememberSaveable { mutableIntStateOf(0) }
    val spin = remember { CardSpin(saved.coerceIn(0, cards.lastIndex).toFloat(), cards.size, scope) }
    SideEffect { spin.count = cards.size }
    LaunchedEffect(cards.size) { if (spin.position > cards.lastIndex) spin.bring(cards.lastIndex) }
    val haptics = LocalHapticFeedback.current
    LaunchedEffect(spin) {
        snapshotFlow { spin.front }.drop(1).collect {
            saved = it
            haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
        }
    }
    return spin
}

/** Slides through the cards; [step] pixels of the finger are one card. */
@Composable
private fun Modifier.slides(spin: CardSpin, step: Float): Modifier = draggable(
    state = rememberDraggableState { spin.drag(-it / step) },
    orientation = Orientation.Vertical,
    startDragImmediately = spin.moving && !spin.jumping,
    onDragStopped = { spin.release(-it / step) },
)

/** Draws the content at its place without composing or measuring it again while the cards slide. */
private fun Modifier.slidingLayer(block: GraphicsLayerScope.() -> Unit): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    layout(placeable.width, placeable.height) { placeable.placeWithLayer(0, 0, layerBlock = block) }
}

/**
 * Where the cards of the fan lie, in pixels.
 *
 * @param heights of the whole cards, which differ: a banknote is slimmer than a card.
 * @param gap air under the open card.
 */
internal class FanLayout(private val heights: List<Float>, private val gap: Float) {
    private val strips = heights.map { it * SHOWN }

    /** Height with the last card open, which is when the end of the page shows. */
    val height: Float = if (heights.isEmpty()) 0f else strips.dropLast(1).sum() + heights.last()

    fun strip(index: Int): Float = strips[index]

    /** Top of card [index]: the cards before it show a strip, and an open one all of itself. */
    fun top(index: Int, openness: (Int) -> Float): Float {
        var top = 0f
        for (i in 0 until index) top += strips[i] + (heights[i] + gap - strips[i]) * openness(i)
        return top
    }

    companion object {
        /** The part of a covered card that shows; the next one lies on the rest (the owner's choice, 2026-12-26). */
        const val SHOWN = 0.6f
    }
}

/**
 * The page of the accounts: cards fanned out on the left, with name and balance of each beside it. Sliding
 * opens one card after the other, and the page with its [header] moves along when there are more cards than fit.
 * Tapping a closed card or its text opens the card; tapping the open one opens its ledger.
 */
@Composable
internal fun AccountFan(
    cards: List<AccountCardUi>,
    hideAmounts: Boolean,
    callbacks: DeckCallbacks,
    modifier: Modifier = Modifier,
    header: @Composable () -> Unit = {},
) {
    val spin = rememberCardSpin(cards)
    val drag = remember { CardTransferDrag() }
    val front by remember(spin) { derivedStateOf { spin.front } }
    val colors = MoneyTheme.colors
    var headerHeight by remember { mutableIntStateOf(0) }
    BoxWithConstraints(modifier.fillMaxSize().clipToBounds()) {
        val density = LocalDensity.current
        val cardWidth = maxWidth * FAN_CARD_WIDTH
        val fan = remember(cards.map { it.shape }, cardWidth, density) {
            with(density) { FanLayout(cards.map { cardWidth.toPx() / it.shape.aspectRatio }, FanGap.toPx()) }
        }
        val height = with(density) { maxHeight.toPx() }
        val last = (cards.size - 1).coerceAtLeast(1)
        // What does not fit on the screen.
        val rest = max(0f, headerHeight + fan.height + with(density) { FanBottom.toPx() } - height)
        val step = max(with(density) { FanStep.toPx() }, rest / last)
        fun scrolled() = rest * (spin.position / last).coerceIn(0f, 1f)
        fun top(index: Int) = headerHeight + fan.top(index, spin::openness) - scrolled()

        val list by rememberUpdatedState(cards)
        drag.cardAt = { at -> list.indices.lastOrNull { at.y >= top(it) }?.let { list[it].id } }
        SpinWhileDragging(drag, spin, height)
        Box(
            Modifier
                .fillMaxSize()
                .testTag(CARD_DECK_TEST_TAG)
                .slides(spin, step)
                .cardTransferArea(drag, enabled = cards.size > 1, onTransfer = callbacks.onTransfer),
        ) {
            Box(Modifier.slidingLayer { translationY = -scrolled() }.onSizeChanged { headerHeight = it.height }) { header() }
            cards.forEachIndexed { index, card ->
                key(card.id) {
                    val open = index == front
                    val balance = formatMoney(card.balanceSen, card.currency, hide = hideAmounts)
                    val onClick = { if (index == spin.front) callbacks.onOpenAccount(card.id) else spin.bring(index) }
                    PlainCard(
                        card = card,
                        balance = balance,
                        opens = open,
                        onClick = onClick,
                        modifier = Modifier
                            .padding(start = FanInset)
                            .slidingLayer {
                                translationY = top(index)
                                // The open card comes forward on both sides, the others lie back.
                                val scale = FAN_CLOSED_SCALE + (1f - FAN_CLOSED_SCALE) * spin.openness(index)
                                scaleX = scale
                                scaleY = scale
                                transformOrigin = TransformOrigin(0.5f, 0f)
                            }
                            .size(cardWidth, cardWidth / card.shape.aspectRatio)
                            .cardTransferLook(drag, card.id),
                    )
                    Column(
                        Modifier
                            .padding(start = FanInset + cardWidth + 6.dp, end = 6.dp)
                            .slidingLayer { translationY = top(index) }
                            .fillMaxWidth(),
                    ) {
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(MoneyRadius.Tile))
                                .clickable(
                                    role = Role.Button,
                                    onClickLabel = stringResource(if (open) R.string.accounts_open_ledger_action else R.string.accounts_draw_action),
                                    onClick = onClick,
                                )
                                .height(min(FanTextHeight, with(density) { fan.strip(index).toDp() }))
                                .padding(horizontal = 8.dp),
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Text(card.name, fontSize = 12.5.sp, lineHeight = 16.sp, color = colors.inkMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                balance,
                                style = MoneyTheme.type.cardBalance.copy(fontSize = 17.sp, lineHeight = 22.sp),
                                autoSize = TextAutoSize.StepBased(minFontSize = 11.sp, maxFontSize = 17.sp, stepSize = 0.5.sp),
                                color = if (open) colors.accentInk else colors.inkPrimary,
                                maxLines = 1,
                            )
                        }
                        // Only once the cards rest: it would flash by on every card they pass.
                        AnimatedVisibility(open && spin.resting, enter = fadeIn(tween(160)), exit = fadeOut(tween(60))) {
                            SettingsButton { callbacks.onSettings(card) }
                        }
                    }
                }
            }
        }
        DraggedCard(drag, cards, cardWidth)
    }
}

/** Width of a card as a part of the screen. */
private const val FAN_CARD_WIDTH = 0.6f
private const val FAN_CLOSED_SCALE = 0.92f
private val FanInset = 14.dp
private val FanTextHeight = 64.dp

/** Air under the open card, and under the last one. */
private val FanGap = 14.dp
private val FanBottom = 24.dp

/** Finger travel for one card, unless the page has to move further. */
private val FanStep = 60.dp

@Composable
private fun SettingsButton(onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(MoneyIcons.Settings, stringResource(R.string.accounts_edit_account_cd), tint = MoneyTheme.colors.inkMuted, modifier = Modifier.size(20.dp))
    }
}

/**
 * A card as it is: the photo and nothing over it. Without a photo, the blue card with the account's name.
 *
 * @param opens true when tapping opens the ledger, false when it brings the card to the front.
 */
@Composable
internal fun PlainCard(card: AccountCardUi, modifier: Modifier = Modifier, balance: String = "", opens: Boolean = true, onClick: (() -> Unit)? = null) {
    val colors = MoneyTheme.colors
    val photo = rememberCoverBitmap(card.coverImagePath)
    val shape = CardShape
    val label = stringResource(if (opens) R.string.accounts_open_ledger_action else R.string.accounts_draw_action)
    Box(
        modifier
            .shadow(8.dp, shape, ambientColor = colors.shade.copy(alpha = 0.3f), spotColor = colors.shade.copy(alpha = 0.3f))
            .clip(shape)
            .drawBehind { if (photo == null) drawRect(DefaultCardSkin.brush(size.width, size.height)) }
            .then(
                if (onClick == null) {
                    Modifier
                } else {
                    // Without a ripple: it would lie over the photo while the card moves.
                    Modifier.clickable(remember { MutableInteractionSource() }, indication = null, role = Role.Button, onClickLabel = label, onClick = onClick)
                },
            )
            .semantics { contentDescription = "${card.name} $balance".trim() },
    ) {
        if (photo != null) {
            Image(photo, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            Text(
                card.name.uppercase(),
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.05.em,
                color = colors.onAccent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            )
        }
        // A thin light edge tells dark cards apart where they overlap.
        Box(Modifier.fillMaxSize().border(1.dp, colors.onAccent.copy(alpha = 0.16f), shape))
    }
}

/** The face of a card alone, small, for lists. */
@Composable
internal fun CardPicture(card: AccountCardUi, modifier: Modifier = Modifier) {
    val photo = rememberCoverBitmap(card.coverImagePath)
    Box(modifier.clip(RoundedCornerShape(6.dp)).drawBehind { if (photo == null) drawRect(DefaultCardSkin.brush(size.width, size.height)) }) {
        if (photo != null) Image(photo, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
    }
}

private val CardShape = RoundedCornerShape(MoneyRadius.Card)
