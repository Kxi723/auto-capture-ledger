package com.itskxi.money.ui.accounts

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.itskxi.money.R
import com.itskxi.money.ui.formatMoney
import com.itskxi.money.ui.icons.MoneyIcons
import com.itskxi.money.ui.theme.LocalBarRoom
import com.itskxi.money.ui.theme.MoneyRadius
import com.itskxi.money.ui.theme.MoneySize
import com.itskxi.money.ui.theme.MoneyTheme
import com.itskxi.money.ui.theme.dissolveTop
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first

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
    val spin = remember { CardSpin(saved.coerceIn(0, cards.lastIndex.coerceAtLeast(0)).toFloat(), cards.size, scope, looping = cards.size >= LOOP_FROM) }
    SideEffect {
        spin.resize(cards.size, cards.size >= LOOP_FROM)
    }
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
    // Once the cards look still, a tap is a tap.
    startDragImmediately = !spin.resting && !spin.jumping,
    onDragStopped = { spin.release(-it / step) },
)

/** Draws the content at its place without composing or measuring it again while the cards slide. */
private fun Modifier.slidingLayer(zIndex: () -> Float = { 0f }, block: GraphicsLayerScope.() -> Unit): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    layout(placeable.width, placeable.height) { placeable.placeWithLayer(0, 0, zIndex(), layerBlock = block) }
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
 * Where the cards of the fan lie when it is a loop, in pixels. The open card always has its upper edge at [anchor],
 * whichever it is, so that opening one is the same every time. One closed card looks out above it, and the others follow
 * below.
 *
 * @param lead how far the card above looks out. The same for every card, or a slim one would show what lies above it.
 */
internal class LoopLayout(private val heights: List<Float>, private val gap: Float, private val anchor: Float, private val lead: Float) {
    private val count = heights.size

    /** A card at a place of the loop: how many cards after the open one, and its upper edge. */
    class Place(val rel: Float, val top: Float)

    private fun strip(at: Int) = heights[at.mod(count)] * FanLayout.SHOWN

    /** Upper edge of the card [at] steps along the endless loop, when the fan stands at [position]. */
    private fun top(at: Int, position: Float): Float {
        val first = floor(position).toInt()
        val moved = position - first
        if (at <= first) return anchor - (moved + first - at) * lead
        var top = anchor + (1f - moved) * (heights[first.mod(count)] + gap)
        for (i in first + 1 until at) top += strip(i) + (heights[i.mod(count)] + gap - strip(i)) * (if (i == first + 1) moved else 0f)
        return top
    }

    private fun rel(index: Int, position: Float) = (index - position).mod(count.toFloat())

    /**
     * Where card [index] lies. It changes from the lower end of the loop to the upper one two steps above the open card,
     * where the next card and the line with the IOUs hide all of it, so it is never seen to appear.
     */
    fun place(index: Int, position: Float): Place {
        val after = rel(index, position)
        val rel = if (after > count - 2 + SAME) after - count else after
        return Place(rel, top((position + rel).roundToInt(), position))
    }

    /** The card that has just changed to the upper end and still dissolves at the lower one, or null. */
    fun leaving(position: Float): Pair<Int, Place>? {
        val first = ceil(position - SAME).toInt()
        val at = first + count - 2
        val rel = at - position
        if (rel <= count - 2 + SAME || rel >= count - 1) return null
        return at.mod(count) to Place(rel, top(at, position))
    }

    /** How much of the card that leaves at the lower end is still to be seen. */
    fun fading(place: Place): Float = (1f - (place.rel - (count - 2)) / 0.9f).coerceIn(0f, 1f)

    private companion object {
        /** Two positions that differ by less are the same. */
        const val SAME = 0.0005f
    }
}

/** From this many cards on the fan is a loop; fewer would be seen twice. */
internal const val LOOP_FROM = 4

/**
 * The accounts as cards fanned out on the left, with name and balance of each beside it. Sliding opens one card after the
 * other. From four cards on the fan is a loop in which the open card always lies in the same place; fewer stand still,
 * and another one opens among them. Tapping a closed card or its text opens the card. Only the space beside the open card
 * opens the ledger, not the card itself.
 *
 * @param cover how much of the top lies behind the line with the IOUs; the cards dissolve there.
 */
@Composable
internal fun AccountFan(
    cards: List<AccountCardUi>,
    hideAmounts: Boolean,
    callbacks: DeckCallbacks,
    modifier: Modifier = Modifier,
    cover: Dp = 0.dp,
) {
    val spin = rememberCardSpin(cards)
    val drag = remember { CardTransferDrag() }
    val light = rememberCardLight()
    val front by remember(spin) { derivedStateOf { spin.front } }
    val colors = MoneyTheme.colors
    // One flash over a card that has just been opened.
    val glint = remember { Animatable(0f) }
    LaunchedEffect(spin) {
        snapshotFlow { spin.front }.drop(1).collectLatest {
            glint.snapTo(0f)
            snapshotFlow { spin.resting }.first { it }
            glint.animateTo(1f, tween(GLINT_MILLIS, easing = LinearOutSlowInEasing))
        }
    }
    BoxWithConstraints(modifier.fillMaxSize().clipToBounds()) {
        val density = LocalDensity.current
        val cardWidth = maxWidth * FAN_CARD_WIDTH
        val heights = remember(cards.map { it.shape }, cardWidth, density) { with(density) { cards.map { cardWidth.toPx() / it.shape.aspectRatio } } }
        val gap = with(density) { FanGap.toPx() }
        val air = with(density) { (cover + FanTop).toPx() }
        val fan = remember(heights, gap) { FanLayout(heights, gap) }
        val loop = remember(heights, gap, air) {
            val lead = with(density) { (cardWidth / MoneySize.CARD_ASPECT_RATIO).toPx() } * FanLayout.SHOWN
            LoopLayout(heights, gap, anchor = air + lead, lead)
        }
        val looping = cards.size >= LOOP_FROM
        val height = with(density) { maxHeight.toPx() }
        val last = (cards.size - 1).coerceAtLeast(1)
        // What does not fit on the screen.
        val rest = max(0f, air + fan.height + with(density) { (FanBottom + LocalBarRoom.current).toPx() } - height)
        val step = with(density) { FanStep.toPx() }
        fun scrolled() = rest * (spin.position / last).coerceIn(0f, 1f)
        fun top(index: Int) = if (looping) loop.place(index, spin.position).top else air + fan.top(index, spin::openness) - scrolled()
        fun openness(index: Int) = if (looping) (1f - abs(loop.place(index, spin.position).rel)).coerceIn(0f, 1f) else spin.openness(index)

        val list by rememberUpdatedState(cards)
        val covered = with(density) { cover.toPx() }
        // Letting go beside the cards, or above them, calls a transfer off.
        drag.cardAt = { at -> if (at.y < covered) null else list.indices.filter { at.y >= top(it) && at.y <= top(it) + heights[it] }.maxByOrNull { top(it) }?.let { list[it].id } }
        SpinWhileDragging(drag, spin, height)
        val pictures = remember(cards.map { it.id }) { arrayOfNulls<GraphicsLayer>(cards.size) }
        val leaving = rememberGraphicsLayer()
        Box(
            Modifier
                .fillMaxSize()
                .dissolveTop(cover, if (cover > 0.dp) cover + FadeBelowCover else 0.dp)
                .testTag(CARD_DECK_TEST_TAG)
                .slides(spin, step)
                .cardTransferArea(drag, enabled = cards.size > 1, onTransfer = callbacks.onTransfer),
        ) {
            cards.forEachIndexed { index, card ->
                key(card.id) {
                    val open = index == front
                    val balance = formatMoney(card.balanceSen, card.currency, hide = hideAmounts)
                    val bring = stringResource(R.string.accounts_draw_action)
                    val cardHeight = cardWidth / card.shape.aspectRatio
                    // Sliding is not possible with a screen reader, so the open card offers the next ones.
                    val next = stringResource(R.string.accounts_next_action)
                    val previous = stringResource(R.string.accounts_previous_action)
                    fun turn(by: Int): Boolean {
                        val to = if (looping) (index + by).mod(cards.size) else index + by
                        if (to !in cards.indices) return false
                        spin.bring(to)
                        return true
                    }
                    val picture = rememberGraphicsLayer()
                    // Changes only when a card goes from one end of the loop to the other.
                    val order by remember(loop, looping, index) { derivedStateOf { if (looping) ceil(loop.place(index, spin.position).rel - 0.001f) else index.toFloat() } }
                    Box(
                        Modifier
                            .slidingLayer(zIndex = { order }) {
                                translationY = top(index)
                                if (looping) alpha = ((loop.place(index, spin.position).rel + 2f) / 0.2f).coerceIn(0f, 1f)
                            }
                            .fillMaxWidth()
                            .height(cardHeight)
                            .drawWithContent {
                                if (looping) {
                                    picture.record { this@drawWithContent.drawContent() }
                                    pictures[index] = picture
                                    drawLayer(picture)
                                } else {
                                    drawContent()
                                }
                            },
                    ) {
                        PlainCard(
                            card = card,
                            balance = balance,
                            onClickLabel = if (open) null else bring,
                            onClick = { if (index != spin.front) spin.bring(index) },
                            light = light,
                            phase = lightPhase(index),
                            // Comes back to the same after one turn, so both ends of the loop shine alike.
                            shift = { sin((spin.position - index) / cards.size * 2f * PI.toFloat()) * 0.16f },
                            glint = { if (index == spin.front) glint.value else 0f },
                            modifier = Modifier
                                .padding(start = FanInset)
                                .slidingLayer {
                                    // The open card comes forward on both sides, the others lie back.
                                    val scale = FAN_CLOSED_SCALE + (1f - FAN_CLOSED_SCALE) * openness(index)
                                    scaleX = scale
                                    scaleY = scale
                                    transformOrigin = TransformOrigin(0.5f, 0f)
                                }
                                .size(cardWidth, cardHeight)
                                .cardTransferLook(drag, card.id),
                        )
                        Box(
                            Modifier
                                .padding(start = FanInset + cardWidth + 6.dp, end = 8.dp)
                                .fillMaxWidth()
                                .height(if (open) cardHeight else with(density) { fan.strip(index).toDp() })
                                .clip(RoundedCornerShape(MoneyRadius.Tile))
                                .semantics { if (open && cards.size > 1) customActions = listOf(CustomAccessibilityAction(next) { turn(1) }, CustomAccessibilityAction(previous) { turn(-1) }) }
                                .clickable(
                                    role = Role.Button,
                                    onClickLabel = if (open) stringResource(R.string.accounts_open_ledger_action) else bring,
                                ) { if (index == spin.front) callbacks.onOpenAccount(card.id) else spin.bring(index) },
                        ) {
                            Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp)) {
                                Text(card.name, fontSize = 12.5.sp, lineHeight = 16.sp, color = colors.inkMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    balance,
                                    style = MoneyTheme.type.cardBalance.copy(fontSize = 17.sp, lineHeight = 1.25.em),
                                    autoSize = TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = 17.sp, stepSize = 0.5.sp),
                                    color = if (open) colors.accentInk else colors.inkPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            // Only once the cards rest: it would flash by on every card they pass.
                            androidx.compose.animation.AnimatedVisibility(
                                visible = open && spin.resting,
                                enter = fadeIn(tween(110)),
                                exit = fadeOut(tween(60)),
                                modifier = Modifier.align(Alignment.BottomEnd),
                            ) { SettingsButton { callbacks.onSettings(card) } }
                        }
                    }
                }
            }
            // The same card once more while it dissolves at the lower end, from the picture of the one above.
            if (looping) Spacer(
                Modifier.zIndex(cards.size.toFloat()).fillMaxSize().graphicsLayer { }.drawBehind {
                    val (index, place) = loop.leaving(spin.position) ?: return@drawBehind
                    val picture = pictures.getOrNull(index) ?: return@drawBehind
                    if (place.top >= size.height || picture.size.height == 0) return@drawBehind
                    leaving.alpha = loop.fading(place)
                    leaving.record(size = picture.size) { drawLayer(picture) }
                    translate(top = place.top) { drawLayer(leaving) }
                },
            )
        }
        DraggedCard(drag, cards, cardWidth)
    }
}

/** Width of a card as a part of the screen. */
private const val FAN_CARD_WIDTH = 0.6f
private const val FAN_CLOSED_SCALE = 0.92f
private val FanInset = 14.dp

/** Air over the first card, for its shadow. */
private val FanTop = 4.dp

/** Air under the open card, and under the last one. */
private val FanGap = 14.dp
private val FanBottom = 24.dp

/** Finger travel for one card; long, so the next one does not open by accident. */
private val FanStep = 104.dp

/** Below the line with the IOUs, until a card is whole. */
private val FadeBelowCover = 36.dp
private const val GLINT_MILLIS = 900

@Composable
private fun SettingsButton(onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(MoneyIcons.Settings, stringResource(R.string.accounts_edit_account_cd), tint = MoneyTheme.colors.inkMuted, modifier = Modifier.size(20.dp))
    }
}

/**
 * A card as it is: the photo and nothing over it. Without a photo, the blue card with the account's name.
 *
 * It gives way a little under the finger.
 *
 * @param onClickLabel what a tap does, for screen readers; null when it does nothing more.
 * @param light shines on the card, see [cardLight]; null for none.
 */
@Composable
internal fun PlainCard(
    card: AccountCardUi,
    modifier: Modifier = Modifier,
    balance: String = "",
    onClickLabel: String? = null,
    light: CardLight? = null,
    phase: Float = 0f,
    shift: () -> Float = { 0f },
    glint: () -> Float = { 0f },
    onClick: (() -> Unit)? = null,
) {
    val colors = MoneyTheme.colors
    val photo = rememberCoverBitmap(card.coverImagePath)
    val shape = CardShape
    val touches = remember { MutableInteractionSource() }
    val give = remember { Animatable(1f) }
    val haptics = LocalHapticFeedback.current
    LaunchedEffect(touches) {
        // Not from the pressed state: a quick tap is over before that could be seen.
        touches.interactions.collectLatest { touch ->
            when (touch) {
                is PressInteraction.Press -> give.animateTo(PRESSED_SCALE, tween(90))
                is PressInteraction.Release -> {
                    haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                    give.animateTo(PRESSED_SCALE, tween(70))
                    give.animateTo(1f, spring(dampingRatio = 0.42f, stiffness = 420f))
                }
                is PressInteraction.Cancel -> give.animateTo(1f, spring(dampingRatio = 0.8f, stiffness = 420f))
            }
        }
    }
    Box(
        modifier
            .graphicsLayer {
                scaleX = give.value
                scaleY = give.value
            }
            .shadow(8.dp, shape, ambientColor = colors.shade.copy(alpha = 0.3f), spotColor = colors.shade.copy(alpha = 0.3f))
            .clip(shape)
            .then(if (light != null) Modifier.cardLight(light, MoneyRadius.Card, phase, shift, glint) else Modifier)
            .drawBehind { if (photo == null) drawRect(DefaultCardSkin.brush(size.width, size.height)) }
            .then(
                if (onClick == null) {
                    Modifier
                } else {
                    // Without a ripple: it would lie over the photo while the card moves.
                    Modifier.clickable(touches, indication = null, role = Role.Button, onClickLabel = onClickLabel, onClick = onClick)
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

/** How small a card gets under the finger. */
private const val PRESSED_SCALE = 0.93f

/** The face of a card alone, small, for lists. */
@Composable
internal fun CardPicture(card: AccountCardUi, modifier: Modifier = Modifier) {
    val photo = rememberCoverBitmap(card.coverImagePath)
    Box(modifier.clip(RoundedCornerShape(6.dp)).drawBehind { if (photo == null) drawRect(DefaultCardSkin.brush(size.width, size.height)) }) {
        if (photo != null) Image(photo, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
    }
}

private val CardShape = RoundedCornerShape(MoneyRadius.Card)
