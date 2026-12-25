package com.itskxi.money.ui.accounts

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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.Alignment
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import com.itskxi.money.R
import com.itskxi.money.ui.formatMoney
import com.itskxi.money.ui.icons.MoneyIcons
import com.itskxi.money.ui.theme.MoneyRadius
import com.itskxi.money.ui.theme.MoneySize
import com.itskxi.money.ui.theme.MoneyTheme
import kotlinx.coroutines.flow.drop
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sign

/** Test tag on the area the cards slide in, used by UI and screenshot tests. */
internal const val CARD_DECK_TEST_TAG = "accounts_cards"

/** What the two ways to show the cards need. */
internal data class DeckCallbacks(
    val onOpenAccount: (String) -> Unit,
    val onSettings: (AccountCardUi) -> Unit,
    val onTransfer: (fromId: String, toId: String) -> Unit,
)

@Composable
private fun rememberCardSpin(cards: List<AccountCardUi>, endless: Boolean): CardSpin {
    val scope = rememberCoroutineScope()
    var saved by rememberSaveable { mutableIntStateOf(0) }
    val spin = remember { CardSpin(saved.coerceIn(0, cards.lastIndex).toFloat(), cards.size, scope) }
    spin.endless = endless
    SideEffect { spin.count = cards.size }
    LaunchedEffect(cards.size) { if (!endless && spin.position > cards.lastIndex) spin.bring(cards.lastIndex) }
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
    startDragImmediately = spin.moving,
    onDragStopped = { spin.release(-it / step) },
)

/**
 * Places the card without composing or measuring it again while the cards slide.
 *
 * @param order cards with a higher one lie on top.
 */
private fun Modifier.slidingLayer(order: () -> Float, block: GraphicsLayerScope.() -> Unit): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    layout(placeable.width, placeable.height) { placeable.placeWithLayer(0, 0, zIndex = order(), layerBlock = block) }
}

/**
 * The accounts on a wheel that turns up and down. One card is in front, whole; its name, balance and
 * settings are under the wheel, so nothing is written over a card. Tapping the front card opens its ledger,
 * tapping another brings it to the front.
 */
@Composable
internal fun AccountWheel(cards: List<AccountCardUi>, hideAmounts: Boolean, callbacks: DeckCallbacks, modifier: Modifier = Modifier) {
    val spin = rememberCardSpin(cards, endless = cards.size >= WHEEL_ENDLESS_FROM)
    val drag = remember { CardTransferDrag() }
    val front by remember(spin) { derivedStateOf { spin.front } }
    Column(modifier.fillMaxSize()) {
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            val density = LocalDensity.current
            // As large as fits with two cards behind it on both sides.
            val cardWidth = min(maxWidth - 72.dp, (maxHeight - 24.dp) / WHEEL_CARDS_HIGH * MoneySize.CARD_ASPECT_RATIO)
            val height = with(density) { maxHeight.toPx() }
            val cardHeight = with(density) { cardWidth.toPx() } / MoneySize.CARD_ASPECT_RATIO
            val cardWidthPx = cardHeight * MoneySize.CARD_ASPECT_RATIO
            val left = with(density) { (maxWidth.toPx() - cardWidthPx) / 2 }
            val list by rememberUpdatedState(cards)
            drag.cardAt = { at ->
                list.indices.filter { abs(spin.distance(it)) < WHEEL_HIDDEN }.sortedBy { abs(spin.distance(it)) }.firstOrNull { i ->
                    val d = spin.distance(i)
                    val scale = wheelScale(d)
                    abs(at.y - height / 2 - wheelOffset(d) * cardHeight) < cardHeight * scale / 2 && abs(at.x - left - cardWidthPx / 2) < cardWidthPx * scale / 2
                }?.let { list[it].id }
            }
            SpinWhileDragging(drag, spin, height)
            Box(
                Modifier
                    .fillMaxSize()
                    .testTag(CARD_DECK_TEST_TAG)
                    .slides(spin, step = cardHeight * WHEEL_STEP)
                    .cardTransferArea(drag, enabled = cards.size > 1, onTransfer = callbacks.onTransfer),
                contentAlignment = Alignment.Center,
            ) {
                cards.forEachIndexed { index, card ->
                    key(card.id) {
                        PlainCard(
                            card = card,
                            balance = formatMoney(card.balanceSen, card.currency, hide = hideAmounts),
                            opens = index == front,
                            onClick = { if (index == spin.front) callbacks.onOpenAccount(card.id) else spin.bring(index) },
                            modifier = Modifier
                                .slidingLayer(order = { -abs(spin.distance(index, spin.position)) }) {
                                    val d = spin.distance(index)
                                    val scale = wheelScale(d)
                                    translationY = wheelOffset(d) * cardHeight
                                    scaleX = scale
                                    scaleY = scale
                                    // Leans back like the rim of a wheel.
                                    rotationX = (-d * WHEEL_LEAN).coerceIn(-WHEEL_LEAN * 2, WHEEL_LEAN * 2)
                                    cameraDistance = 14f * density.density
                                    alpha = ((WHEEL_HIDDEN - abs(d)) / 0.5f).coerceIn(0f, 1f)
                                }
                                .size(cardWidth, cardWidth / MoneySize.CARD_ASPECT_RATIO)
                                .cardTransferLook(drag, card.id),
                        )
                    }
                }
            }
            Box(Modifier.fillMaxSize()) { DraggedCard(drag, cards, cardWidth) }
        }
        cards.getOrNull(front)?.let { card ->
            Row(
                Modifier.fillMaxWidth().padding(start = 72.dp, end = 24.dp, top = 4.dp, bottom = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(card.name, fontSize = 14.sp, lineHeight = 18.sp, color = MoneyTheme.colors.inkMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        formatMoney(card.balanceSen, card.currency, hide = hideAmounts),
                        style = MoneyTheme.type.cardBalance.copy(fontSize = 28.sp),
                        color = MoneyTheme.colors.inkPrimary,
                        maxLines = 1,
                    )
                }
                SettingsButton { callbacks.onSettings(card) }
            }
        }
    }
}

private const val WHEEL_ENDLESS_FROM = 6

/** Height of the wheel in cards, from the top of the second card above to the bottom of the second below. */
private const val WHEEL_CARDS_HIGH = 2.55f

/** Finger travel for one card, in card heights. */
private const val WHEEL_STEP = 0.62f
private const val WHEEL_HIDDEN = 2.9f
private const val WHEEL_LEAN = 9f

/** Middle of a card [d] cards away, in card heights from the middle of the wheel. */
internal fun wheelOffset(d: Float): Float {
    val far = abs(d)
    return sign(d) * if (far <= 1f) far * 0.56f else 0.56f + (far - 1f) * 0.33f
}

internal fun wheelScale(d: Float): Float = max(0.6f, 1f - 0.1f * abs(d))

/**
 * The accounts as cards fanned out on the left, with name and balance of each beside it. Sliding opens one
 * card after the other. Tapping the text opens the ledger at once; tapping a covered card opens the card
 * first.
 */
@Composable
internal fun AccountFan(cards: List<AccountCardUi>, hideAmounts: Boolean, callbacks: DeckCallbacks, modifier: Modifier = Modifier) {
    val spin = rememberCardSpin(cards, endless = false)
    val drag = remember { CardTransferDrag() }
    val front by remember(spin) { derivedStateOf { spin.front } }
    val colors = MoneyTheme.colors
    BoxWithConstraints(modifier.fillMaxSize().clipToBounds()) {
        val density = LocalDensity.current
        val cardWidth = maxWidth * 0.52f
        val cardHeight = cardWidth / MoneySize.CARD_ASPECT_RATIO
        val strip: Dp = if (cards.size < 2) FanStripMax else ((maxHeight - cardHeight - FanGap - 8.dp) / (cards.size - 1)).coerceIn(FanStripMin, FanStripMax)
        val stripPx = with(density) { strip.toPx() }
        val opensBy = with(density) { (cardHeight + FanGap).toPx() } - stripPx
        val total = stripPx * cards.size + opensBy
        val height = with(density) { maxHeight.toPx() }
        // With more cards than fit, the fan moves up as the front goes down.
        val hidden = max(0f, total - height)
        fun top(index: Int): Float {
            val last = (cards.size - 1).coerceAtLeast(1)
            val at = spin.position.coerceIn(0f, last.toFloat())
            return fanTop(index, spin.position, stripPx, opensBy) - hidden * at / last
        }
        val list by rememberUpdatedState(cards)
        drag.cardAt = { at -> list.indices.lastOrNull { at.y >= top(it) }?.let { list[it].id } }
        SpinWhileDragging(drag, spin, height)
        Box(
            Modifier
                .fillMaxSize()
                .testTag(CARD_DECK_TEST_TAG)
                .slides(spin, step = with(density) { FanStep.toPx() })
                .cardTransferArea(drag, enabled = cards.size > 1, onTransfer = callbacks.onTransfer),
        ) {
            cards.forEachIndexed { index, card ->
                key(card.id) {
                    val open = index == front
                    val balance = formatMoney(card.balanceSen, card.currency, hide = hideAmounts)
                    PlainCard(
                        card = card,
                        balance = balance,
                        opens = open,
                        onClick = { if (index == spin.front) callbacks.onOpenAccount(card.id) else spin.bring(index) },
                        modifier = Modifier
                            .padding(start = 24.dp)
                            .slidingLayer(order = { index.toFloat() }) {
                                val near = (1f - abs(index - spin.position)).coerceIn(0f, 1f)
                                translationY = top(index)
                                // The open card comes a little forward, the others lie back.
                                val scale = 0.95f + 0.05f * near
                                scaleX = scale
                                scaleY = scale
                                transformOrigin = TransformOrigin(0f, 0f)
                            }
                            .size(cardWidth, cardHeight)
                            .cardTransferLook(drag, card.id),
                    )
                    Column(
                        Modifier
                            .padding(start = 24.dp + cardWidth + 8.dp, end = 12.dp)
                            .slidingLayer(order = { index.toFloat() }) { translationY = top(index) }
                            .fillMaxWidth(),
                    ) {
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(MoneyRadius.Tile))
                                .clickable(role = Role.Button, onClickLabel = stringResource(R.string.accounts_open_ledger_action)) { callbacks.onOpenAccount(card.id) }
                                .height(strip.coerceIn(FanStripMin, 56.dp))
                                .padding(horizontal = 8.dp),
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Text(card.name, fontSize = 12.sp, lineHeight = 15.sp, color = colors.inkMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                balance,
                                style = MoneyTheme.type.cardBalance.copy(fontSize = 17.sp, lineHeight = 21.sp),
                                color = if (open) colors.accentInk else colors.inkPrimary,
                                maxLines = 1,
                            )
                        }
                        if (open && !spin.moving) SettingsButton { callbacks.onSettings(card) }
                    }
                }
            }
        }
        DraggedCard(drag, cards, cardWidth)
    }
}

private val FanStripMin = 44.dp
private val FanStripMax = 72.dp

/** Air under the open card. */
private val FanGap = 14.dp

/** Finger travel for one card. */
private val FanStep = 64.dp

/** Top of card [index] when [position] is open: every card shows a strip, and the open one [opensBy] more. */
internal fun fanTop(index: Int, position: Float, strip: Float, opensBy: Float): Float = index * strip + opensBy * (index - position).coerceIn(0f, 1f)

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

private val CardShape = RoundedCornerShape(MoneyRadius.Card)
