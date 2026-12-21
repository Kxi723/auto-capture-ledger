package com.itskxi.money.ui.accounts

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.itskxi.money.R
import com.itskxi.money.domain.AccountType
import com.itskxi.money.ui.theme.CardSkin
import com.itskxi.money.ui.theme.MoneyMotion
import com.itskxi.money.ui.theme.MoneyRadius
import com.itskxi.money.ui.theme.MoneySize
import com.itskxi.money.ui.theme.MoneyTheme
import kotlinx.coroutines.launch
import kotlin.math.abs

// Wheel geometry from docs/DESIGN.md section 7 and design/prototypes/i-blue.html (lines 460–500, 2248–2262).
private val CardHorizontalInset = 32.dp
private val MinCardWidth = 200.dp
private val WheelOffset1 = 135.dp
private val WheelOffset2 = 204.dp
private const val WheelScale1 = 0.92f
private const val WheelScale2 = 0.82f
private const val WheelScaleMin = 0.72f
private const val WheelAlpha1 = 0.75f
private const val WheelAlpha2 = 0.40f
private const val VirtualPageCount = 20_000
private const val VirtualPageCenter = VirtualPageCount / 2
private const val BeyondViewportPages = 3

/** Cards this many positions or more from the centre are fully transparent, so not drawn. */
private const val HiddenBeyondDistance = 3f

// Position indicator dot geometry from design/prototypes/i-blue.html (.vcarousel-dots, .vc-dot).
private val DotWidth = 4.dp
private val DotIdleHeight = 4.dp
private val DotActiveHeight = 15.dp
private val DotGap = 5.dp
private const val DotIdleAlpha = 0.24f
private const val DotsBackdropAlpha = 0.62f

/** Test tag attached to the active centered card on the wheel for UI and screenshot tests. */
internal const val ACTIVE_CARD_TEST_TAG = "accounts_active_card"

/**
 * Looping vertical card wheel with flat, depth-scaled neighbors and right-edge position dots
 * (docs/DESIGN.md, section 7).
 *
 * When [cards] is empty, renders only the centered "Add account" card without looping or dots.
 *
 * @param cards active accounts in wheel order.
 * @param hideAmounts true when monetary values should be masked as "****".
 * @param onOpenCreate opens the new-account editor sheet.
 * @param onEdit opens the edit sheet for the given account.
 * @param onAdjust opens the balance adjustment dialog for the given account.
 * @param onChangeCover launches the photo picker for the given account.
 * @param onAddEntry opens the add-transaction sheet for the given account.
 * @param onTransfer opens the transfer flow from the given account.
 */
@Composable
fun CardWheel(
    cards: List<AccountCardUi>,
    hideAmounts: Boolean,
    onOpenCreate: () -> Unit,
    onEdit: (AccountCardUi) -> Unit,
    onAdjust: (AccountCardUi) -> Unit,
    onChangeCover: (AccountCardUi) -> Unit,
    onAddEntry: (String) -> Unit,
    onTransfer: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        val cardWidth = (maxWidth - CardHorizontalInset).coerceAtLeast(MinCardWidth)
        val cardHeight = cardWidth / MoneySize.CARD_ASPECT_RATIO

        if (cards.isEmpty()) {
            AddAccountCard(
                isCenter = true,
                clickEnabled = true,
                onClick = onOpenCreate,
                modifier = Modifier
                    .size(width = cardWidth, height = cardHeight)
                    .testTag(ACTIVE_CARD_TEST_TAG),
            )
        } else {
            LoopingCardWheel(
                cards = cards,
                cardWidth = cardWidth,
                cardHeight = cardHeight,
                stageHeight = maxHeight,
                hideAmounts = hideAmounts,
                onOpenCreate = onOpenCreate,
                onEdit = onEdit,
                onAdjust = onAdjust,
                onChangeCover = onChangeCover,
                onAddEntry = onAddEntry,
                onTransfer = onTransfer,
            )
        }
    }
}

@Composable
private fun LoopingCardWheel(
    cards: List<AccountCardUi>,
    cardWidth: Dp,
    cardHeight: Dp,
    stageHeight: Dp,
    hideAmounts: Boolean,
    onOpenCreate: () -> Unit,
    onEdit: (AccountCardUi) -> Unit,
    onAdjust: (AccountCardUi) -> Unit,
    onChangeCover: (AccountCardUi) -> Unit,
    onAddEntry: (String) -> Unit,
    onTransfer: (String) -> Unit,
) {
    val itemCount = cards.size + 1
    val pagerState = rememberPagerState(
        initialPage = centerVirtualPage(itemCount = itemCount, targetIndex = 0),
        pageCount = { VirtualPageCount },
    )
    var flipped by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    // Automatically flip back to the front whenever the wheel moves to a different card.
    LaunchedEffect(pagerState.currentPage) {
        flipped = false
    }

    // Keep selection stable when accounts are added or archived without jumping modulo indices.
    var previousIds by remember { mutableStateOf(cards.map { it.id }) }
    val currentIds = cards.map { it.id }
    LaunchedEffect(currentIds) {
        if (currentIds != previousIds) {
            val addedId = currentIds.firstOrNull { it !in previousIds }
            val targetIndex = when {
                addedId != null -> currentIds.indexOf(addedId).coerceAtLeast(0)
                else -> {
                    val prevIndex = Math.floorMod(pagerState.currentPage, previousIds.size + 1)
                    val prevId = previousIds.getOrNull(prevIndex)
                    if (prevId != null && prevId in currentIds) {
                        currentIds.indexOf(prevId)
                    } else {
                        prevIndex.coerceAtMost(currentIds.lastIndex.coerceAtLeast(0))
                    }
                }
            }
            previousIds = currentIds
            flipped = false
            pagerState.scrollToPage(centerVirtualPage(itemCount = itemCount, targetIndex = targetIndex))
        }
    }

    val density = LocalDensity.current
    val offset1Px = with(density) { WheelOffset1.toPx() }
    val offset2Px = with(density) { WheelOffset2.toPx() }
    val verticalPadding = ((stageHeight - cardHeight) / 2f).coerceAtLeast(0.dp)
    val washColor = MoneyTheme.colors.bgCanvas
    val cardRadiusPx = with(density) { MoneyRadius.Hero.toPx() }

    // Claude review fix: pager pages are not siblings of one parent, so zIndex on page content
    // cannot put near cards over far ones. The pager below only owns paging, snapping and fling
    // (it draws nothing); the cards are drawn as z-ordered siblings in the Box after it, and
    // drags on that Box scroll the same pagerState.
    Box(modifier = Modifier.fillMaxSize()) {
        VerticalPager(
            state = pagerState,
            pageSize = PageSize.Fixed(cardHeight),
            contentPadding = PaddingValues(vertical = verticalPadding),
            beyondViewportPageCount = 0,
            userScrollEnabled = false,
            modifier = Modifier.fillMaxSize(),
        ) { Box(Modifier.fillMaxSize()) }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .scrollable(
                    state = pagerState,
                    orientation = Orientation.Vertical,
                    reverseDirection = true,
                    flingBehavior = PagerDefaults.flingBehavior(state = pagerState),
                ),
            contentAlignment = Alignment.Center,
        ) {
            val currentPage = pagerState.currentPage
            for (page in (currentPage - BeyondViewportPages)..(currentPage + BeyondViewportPages)) {
                // Swiping up increases currentPageOffsetFraction toward +0.5, moving pageOffset
                // negatively so the next card (page + 1) rises from below.
                val pageOffset = (page - currentPage) - pagerState.currentPageOffsetFraction
                if (abs(pageOffset) >= HiddenBeyondDistance) continue
                key(page) {
                    val itemIndex = Math.floorMod(page, itemCount)
                    val isCenter = page == currentPage
                    val clickEnabled = abs(page - currentPage) <= 2
                    Box(
                        modifier = Modifier
                            .zIndex(10f - abs(pageOffset))
                            .size(width = cardWidth, height = cardHeight)
                            .graphicsLayer {
                                val d = abs(pageOffset)
                                val sign = if (pageOffset < 0f) -1f else 1f
                                val targetY = when {
                                    d <= 1f -> sign * lerpFloat(0f, offset1Px, d)
                                    d <= 2f -> sign * lerpFloat(offset1Px, offset2Px, d - 1f)
                                    else -> sign * (offset2Px + (d - 2f) * (offset2Px - offset1Px) * 0.5f)
                                }
                                val scale = when {
                                    d <= 1f -> lerpFloat(1f, WheelScale1, d)
                                    d <= 2f -> lerpFloat(WheelScale1, WheelScale2, d - 1f)
                                    else -> (WheelScale2 - (d - 2f) * 0.10f).coerceAtLeast(WheelScaleMin)
                                }
                                    translationY = targetY
                                scaleX = scale
                                scaleY = scale
                                // Claude review fix: a see-through neighbour let the card behind it
                                // show through (its text bled into the E-wallet card). Cards stay
                                // opaque; the fade is a canvas-coloured wash drawn below.
                                alpha = if (d <= 2f) 1f else (1f - (d - 2f)).coerceIn(0f, 1f)
                            }
                            .drawWithContent {
                                drawContent()
                                val d = abs(pageOffset)
                                val visibility = when {
                                    d <= 1f -> lerpFloat(1f, WheelAlpha1, d)
                                    else -> lerpFloat(WheelAlpha1, WheelAlpha2, (d - 1f).coerceAtMost(1f))
                                }
                                if (visibility < 1f) {
                                    drawRoundRect(
                                        color = washColor,
                                        alpha = 1f - visibility,
                                        cornerRadius = CornerRadius(cardRadiusPx),
                                    )
                                }
                            },
                    ) {
                        val slotModifier = if (isCenter) {
                            Modifier.fillMaxSize().testTag(ACTIVE_CARD_TEST_TAG)
                        } else {
                            Modifier.fillMaxSize()
                        }
                        if (itemIndex < cards.size) {
                            val card = cards[itemIndex]
                            FlippableAccountCard(
                                card = card,
                                hideAmounts = hideAmounts,
                                isCenter = isCenter,
                                isFlipped = flipped,
                                clickEnabled = clickEnabled,
                                onCardClick = {
                                    if (isCenter) {
                                        flipped = !flipped
                                    } else {
                                        scope.launch { pagerState.animateScrollToPage(page) }
                                    }
                                },
                                onChangeCover = { onChangeCover(card) },
                                onEdit = { onEdit(card) },
                                onAddEntry = { onAddEntry(card.id) },
                                onTransfer = { onTransfer(card.id) },
                                onAdjust = { onAdjust(card) },
                                modifier = slotModifier,
                            )
                        } else {
                            AddAccountCard(
                                isCenter = isCenter,
                                clickEnabled = clickEnabled,
                                onClick = {
                                    if (isCenter) {
                                        onOpenCreate()
                                    } else {
                                        scope.launch { pagerState.animateScrollToPage(page) }
                                    }
                                },
                                modifier = slotModifier,
                            )
                        }
                    }
                }
            }
        }

        val activeItemIndex = Math.floorMod(pagerState.currentPage, itemCount)
        WheelIndicatorDots(
            cards = cards,
            activeIndex = activeItemIndex,
            onSelect = { targetIndex ->
                val currentIdx = Math.floorMod(pagerState.currentPage, itemCount)
                var delta = targetIndex - currentIdx
                if (delta > itemCount / 2) delta -= itemCount
                if (delta < -itemCount / 2) delta += itemCount
                if (delta != 0) {
                    scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + delta) }
                }
            },
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 5.dp),
        )
    }
}

@Composable
private fun WheelIndicatorDots(
    cards: List<AccountCardUi>,
    activeIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MoneyTheme.colors
    Column(
        modifier = modifier
            .clip(CircleShape)
            .background(colors.bgCanvas.copy(alpha = DotsBackdropAlpha))
            .padding(horizontal = 2.dp, vertical = 5.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(DotGap),
    ) {
        cards.forEachIndexed { index, card ->
            val isActive = index == activeIndex
            val dotHeight by animateDpAsState(
                targetValue = if (isActive) DotActiveHeight else DotIdleHeight,
                animationSpec = tween(
                    durationMillis = MoneyMotion.MEDIUM_MILLIS,
                    easing = MoneyMotion.Standard,
                ),
                label = "wheelDotHeight",
            )
            val dotColor by animateColorAsState(
                targetValue = if (isActive) {
                    colors.accent
                } else {
                    colors.inkPrimary.copy(alpha = DotIdleAlpha)
                },
                animationSpec = tween(
                    durationMillis = MoneyMotion.MEDIUM_MILLIS,
                    easing = MoneyMotion.Standard,
                ),
                label = "wheelDotColor",
            )
            val description = stringResource(R.string.accounts_show_card_cd, card.name)
            Box(
                modifier = Modifier
                    .width(DotWidth)
                    .height(dotHeight)
                    .clip(CircleShape)
                    .background(dotColor)
                    .semantics { contentDescription = description }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.Button,
                        onClickLabel = description,
                        onClick = { onSelect(index) },
                    ),
            )
        }
    }
}

private fun centerVirtualPage(itemCount: Int, targetIndex: Int): Int {
    val base = VirtualPageCenter - (VirtualPageCenter % itemCount)
    return base + Math.floorMod(targetIndex, itemCount)
}

private fun lerpFloat(start: Float, stop: Float, fraction: Float): Float =
    start + (stop - start) * fraction

@Preview(widthDp = 384, heightDp = 640, showBackground = true)
@Composable
private fun CardWheelPreview() {
    MoneyTheme {
        Box(Modifier.fillMaxSize().background(MoneyTheme.colors.bgCanvas)) {
            CardWheel(
                cards = listOf(
                    AccountCardUi(
                        id = "1",
                        name = "Savings",
                        type = AccountType.BANK,
                        skin = CardSkin.Bank,
                        coverImagePath = null,
                        last4 = "2048",
                        currency = "MYR",
                        includeInTotal = true,
                        balanceSen = 481_255L,
                        monthInSen = 250_000L,
                        monthOutSen = 118_730L,
                    ),
                    AccountCardUi(
                        id = "2",
                        name = "E-wallet",
                        type = AccountType.EWALLET,
                        skin = CardSkin.EWallet,
                        coverImagePath = null,
                        last4 = null,
                        currency = "MYR",
                        includeInTotal = true,
                        balanceSen = 23_640L,
                        monthInSen = 15_000L,
                        monthOutSen = 12_400L,
                    ),
                    AccountCardUi(
                        id = "3",
                        name = "Cash",
                        type = AccountType.CASH,
                        skin = CardSkin.Cash,
                        coverImagePath = null,
                        last4 = null,
                        currency = "MYR",
                        includeInTotal = true,
                        balanceSen = 5_800L,
                        monthInSen = 0L,
                        monthOutSen = 4_200L,
                    ),
                ),
                hideAmounts = false,
                onOpenCreate = {},
                onEdit = {},
                onAdjust = {},
                onChangeCover = {},
                onAddEntry = {},
                onTransfer = {},
            )
        }
    }
}
