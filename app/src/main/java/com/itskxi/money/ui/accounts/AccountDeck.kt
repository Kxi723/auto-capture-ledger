package com.itskxi.money.ui.accounts

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.itskxi.money.R
import com.itskxi.money.ui.formatMoney
import com.itskxi.money.ui.icons.MoneyIcons
import com.itskxi.money.ui.theme.MoneyRadius
import com.itskxi.money.ui.theme.MoneySize
import com.itskxi.money.ui.theme.MoneyTheme
import kotlin.math.roundToInt

/** Test tag on the first card, used by UI and screenshot tests. */
internal const val ACTIVE_CARD_TEST_TAG = "accounts_active_card"

/** The part of a covered card that shows, with its balance. It grows a little when there are few cards. */
private val StripHeight = 54.dp
private val StripHeightMax = 76.dp

/** Air under a drawn card. */
private val DrawnGap = 12.dp
private val DeckSideInset = 24.dp
private val RowSideInset = 24.dp
private val RowHeight = 68.dp
private val RowGap = 12.dp
private val RowShape = RoundedCornerShape(10.dp)

/** Where the cards of a stack lie, in pixels from its top. */
internal class StackLayout(count: Int, drawn: Int?, private val strip: Float, private val card: Float, private val gap: Float) {
    /** The last card lies on top, so it is whole without being drawn. */
    private val open = drawn?.takeIf { it < count - 1 }

    val tops: List<Float> = List(count) { i -> i * strip + if (open != null && i > open) card - strip + gap else 0f }
    val height: Float = if (count == 0) 0f else tops.last() + card

    /** Bottom of what can be seen of each card. */
    val bottoms: List<Float> = List(count) { i -> if (isWhole(i, count)) tops[i] + card else tops[i] + strip }

    fun isWhole(index: Int, count: Int = tops.size): Boolean = index == count - 1 || index == open
}

/**
 * The accounts as cards in a wallet: each covers the one before, up to a strip with its balance. Tapping a
 * strip draws that card out of the stack; tapping a whole card opens its ledger.
 *
 * @param viewport height of the part of the page left for the stack, to spread few cards out.
 * @param onDrawn gets top and bottom of a drawn card, to bring it into view.
 */
@Composable
internal fun AccountStack(
    cards: List<AccountCardUi>,
    hideAmounts: Boolean,
    drag: CardTransferDrag,
    drawnId: String?,
    viewport: Dp,
    cardWidth: Dp,
    onDraw: (String) -> Unit,
    onOpenAccount: (String) -> Unit,
    onSettings: (AccountCardUi) -> Unit,
    onTransfer: (fromId: String, toId: String) -> Unit,
    onDrawn: suspend (top: Float, bottom: Float) -> Unit,
) {
    val density = LocalDensity.current
    val cardHeight = cardWidth / MoneySize.CARD_ASPECT_RATIO
    val strip = if (cards.size < 2) StripHeight else ((viewport - cardHeight) / (cards.size - 1)).coerceIn(StripHeight, StripHeightMax)
    val drawn = cards.indexOfFirst { it.id == drawnId }.takeIf { it >= 0 }
    val stack = remember(cards.size, drawn, strip, cardHeight, density) {
        with(density) { StackLayout(cards.size, drawn, strip.toPx(), cardHeight.toPx(), DrawnGap.toPx()) }
    }
    drag.slots = cards.mapIndexed { i, card -> CardSlot(card.id, stack.tops[i], stack.bottoms[i]) }
    LaunchedEffect(drawnId) { if (drawn != null) onDrawn(stack.tops[drawn], stack.bottoms[drawn]) }

    // Room for the new place of the cards at once, but taken back slowly, so the page does not jump.
    val settled by animateFloatAsState(stack.height, DrawSpring, label = "stack height")
    Box(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = DeckSideInset)
            .layout { measurable, constraints ->
                val height = maxOf(stack.height, settled).roundToInt()
                val placeable = measurable.measure(constraints.copy(minHeight = height, maxHeight = height))
                layout(placeable.width, height) { placeable.place(0, 0) }
            },
    ) {
        cards.forEachIndexed { index, card ->
            androidx.compose.runtime.key(card.id) {
                val top by animateFloatAsState(stack.tops[index], DrawSpring, label = "card top")
                val whole = stack.isWhole(index)
                val pull = pullOf(card.id == drawnId)
                DeckCard(
                    card = card,
                    hideAmounts = hideAmounts,
                    stripHeight = strip,
                    whole = whole,
                    onClick = { if (whole) onOpenAccount(card.id) else onDraw(card.id) },
                    onSettings = { onSettings(card) },
                    modifier = Modifier
                        .then(if (index == 0) Modifier.testTag(ACTIVE_CARD_TEST_TAG) else Modifier)
                        .offset { IntOffset(0, top.roundToInt()) }
                        .fillMaxWidth()
                        .height(cardHeight)
                        .graphicsLayer {
                            // Lifted a little out of the stack, then let go.
                            translationY = -PULL_DP.dp.toPx() * pull.value
                            rotationZ = PULL_DEGREES * pull.value
                        }
                        .cardTransferLook(drag, card.id, if (whole) cardHeight else strip, MoneyRadius.Card)
                        .cardTransferSource(drag, card.id, enabled = cards.size > 1, onTransfer = onTransfer),
                )
            }
        }
    }
}

/** 0 at rest; rises and falls back when the card is [drawn]. */
@Composable
private fun pullOf(drawn: Boolean): Animatable<Float, *> {
    val pull = remember { Animatable(0f) }
    var before by remember { mutableStateOf(drawn) }
    LaunchedEffect(drawn) {
        val now = drawn && !before
        before = drawn
        if (now) pull.animateTo(1f, tween(110))
        pull.animateTo(0f, spring(dampingRatio = 0.62f, stiffness = 340f))
    }
    return pull
}

private val DrawSpring = spring<Float>(dampingRatio = 0.85f, stiffness = 420f)
private const val PULL_DP = 16
private const val PULL_DEGREES = -1.6f

/**
 * One card of the stack. Everything that must be seen while it is covered is in its top [stripHeight].
 *
 * @param whole true when nothing covers it; only then it has a settings button.
 */
@Composable
internal fun DeckCard(
    card: AccountCardUi,
    hideAmounts: Boolean,
    stripHeight: Dp,
    whole: Boolean,
    onClick: () -> Unit,
    onSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MoneyTheme.colors
    val shape = RoundedCornerShape(MoneyRadius.Card)
    val photo = rememberCoverBitmap(card.coverImagePath)
    Box(
        modifier
            .shadow(6.dp, shape, ambientColor = colors.shade.copy(alpha = 0.28f), spotColor = colors.shade.copy(alpha = 0.28f))
            .clip(shape)
            .drawBehind { if (photo == null) drawRect(DefaultCardSkin.brush(size.width, size.height)) }
            .clickable(
                role = Role.Button,
                onClickLabel = stringResource(if (whole) R.string.accounts_open_ledger_action else R.string.accounts_draw_action),
                onClick = onClick,
            ),
    ) {
        if (photo != null) {
            Image(photo, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            // Dark behind the balance only: the bank's name on the left keeps its own colours.
            val shade = colors.shade
            Box(
                Modifier.fillMaxSize().drawWithCache {
                    val wash = Brush.radialGradient(
                        0f to shade.copy(alpha = 0.72f),
                        0.45f to shade.copy(alpha = 0.5f),
                        1f to shade.copy(alpha = 0f),
                        center = Offset(size.width * 0.86f, stripHeight.toPx() * 0.3f),
                        radius = size.width * 0.55f,
                    )
                    onDrawBehind { drawRect(wash) }
                },
            )
        }
        // A thin light edge tells dark cards apart where they overlap.
        Box(Modifier.fillMaxSize().border(1.dp, colors.onAccent.copy(alpha = 0.16f), shape))
        Row(
            Modifier.fillMaxWidth().height(stripHeight.coerceAtMost(StripHeight)).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (photo == null) {
                Text(
                    card.name.uppercase(),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.05.em,
                    color = colors.onAccent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            } else {
                Box(Modifier.weight(1f).semantics { contentDescription = card.name })
            }
            Text(
                formatMoney(card.balanceSen, card.currency, hide = hideAmounts),
                style = MoneyTheme.type.cardBalance.copy(
                    fontSize = 20.sp,
                    lineHeight = 24.sp,
                    shadow = Shadow(colors.shade.copy(alpha = 0.45f), blurRadius = 6f),
                ),
                color = colors.onAccent,
                maxLines = 1,
            )
        }
        if (whole) {
            IconButton(onClick = onSettings, modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp).size(48.dp)) {
                Box(Modifier.size(36.dp).clip(CircleShape).background(colors.shade.copy(alpha = 0.38f)), contentAlignment = Alignment.Center) {
                    Icon(MoneyIcons.Settings, stringResource(R.string.accounts_edit_account_cd), tint = colors.onAccent, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

/** The accounts as a list: a small whole card, the name and the balance. Tapping a row opens its ledger. */
@Composable
internal fun AccountRows(
    cards: List<AccountCardUi>,
    hideAmounts: Boolean,
    drag: CardTransferDrag,
    onOpenAccount: (String) -> Unit,
    onSettings: (AccountCardUi) -> Unit,
    onTransfer: (fromId: String, toId: String) -> Unit,
) {
    val colors = MoneyTheme.colors
    with(LocalDensity.current) {
        val step = (RowHeight + RowGap).toPx()
        drag.slots = cards.mapIndexed { i, card -> CardSlot(card.id, i * step, i * step + RowHeight.toPx()) }
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = RowSideInset - 8.dp), verticalArrangement = Arrangement.spacedBy(RowGap)) {
        cards.forEachIndexed { index, card ->
            androidx.compose.runtime.key(card.id) {
                Row(
                    Modifier
                        .then(if (index == 0) Modifier.testTag(ACTIVE_CARD_TEST_TAG) else Modifier)
                        .fillMaxWidth()
                        .height(RowHeight)
                        .cardTransferLook(drag, card.id, RowHeight, MoneyRadius.Tile, ring = colors.accent)
                        .cardTransferSource(drag, card.id, enabled = cards.size > 1, onTransfer = onTransfer)
                        .clip(RoundedCornerShape(MoneyRadius.Tile))
                        .clickable(role = Role.Button, onClickLabel = stringResource(R.string.accounts_open_ledger_action)) { onOpenAccount(card.id) }
                        .padding(start = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    MiniCard(card)
                    Column(Modifier.weight(1f).padding(start = 16.dp)) {
                        Text(card.name, fontSize = 13.sp, lineHeight = 17.sp, color = colors.inkMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            formatMoney(card.balanceSen, card.currency, hide = hideAmounts),
                            style = MoneyTheme.type.cardBalance.copy(fontSize = 20.sp, lineHeight = 26.sp),
                            color = colors.inkPrimary,
                            maxLines = 1,
                        )
                    }
                    IconButton(onClick = { onSettings(card) }) {
                        Icon(MoneyIcons.Settings, stringResource(R.string.accounts_edit_account_cd), tint = colors.inkMuted, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniCard(card: AccountCardUi) {
    val colors = MoneyTheme.colors
    val photo = rememberCoverBitmap(card.coverImagePath)
    Box(
        Modifier
            .height(RowHeight)
            .width(RowHeight * MoneySize.CARD_ASPECT_RATIO)
            .shadow(3.dp, RowShape, ambientColor = colors.shade.copy(alpha = 0.3f), spotColor = colors.shade.copy(alpha = 0.3f))
            .clip(RowShape)
            .drawBehind { if (photo == null) drawRect(DefaultCardSkin.brush(size.width, size.height)) },
    ) {
        if (photo != null) Image(photo, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
    }
}
