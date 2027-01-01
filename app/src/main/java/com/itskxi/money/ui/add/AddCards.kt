package com.itskxi.money.ui.add

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtMost
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import com.itskxi.money.R
import com.itskxi.money.domain.AccountShape
import com.itskxi.money.ui.accounts.CardLight
import com.itskxi.money.ui.accounts.DefaultCardSkin
import com.itskxi.money.ui.accounts.cardLight
import com.itskxi.money.ui.accounts.lightPhase
import com.itskxi.money.ui.accounts.rememberCardLight
import com.itskxi.money.ui.accounts.rememberCoverBitmap
import com.itskxi.money.ui.theme.MoneySize
import com.itskxi.money.ui.theme.MoneyTheme
import kotlin.math.abs
import kotlinx.coroutines.flow.drop

/** Room around a card for its shadow. */
internal val CardMargin = 5.dp
private val CardGap = 14.dp

/** How much of the page's width the card takes at most. */
internal const val CARD_WIDTH = 0.66f

/** Height of both transfer cards together, in cards. */
private const val TRANSFER_STACK = 1.74f

/**
 * The accounts as cards beside each other; the one in the middle pays or receives. It takes the height it is given,
 * so the card is as large as the phone allows.
 *
 * @param onSelect the owner swiped to another account.
 * @param onPick the card was tapped: choose from the whole list.
 */
@Composable
internal fun AccountPager(accounts: List<AccountOption>, accountId: String?, onSelect: (String) -> Unit, onPick: () -> Unit, modifier: Modifier = Modifier) {
    val chosen = accounts.indexOfFirst { it.id == accountId }.coerceAtLeast(0)
    val pager = rememberPagerState(initialPage = chosen) { accounts.size }
    val shown by rememberUpdatedState(chosen)
    val currentAccounts by rememberUpdatedState(accounts)
    val select by rememberUpdatedState(onSelect)
    LaunchedEffect(pager) {
        snapshotFlow { pager.settledPage }.drop(1).collect { page ->
            if (page != shown) currentAccounts.getOrNull(page)?.let { select(it.id) }
        }
    }
    val light = rememberCardLight()
    LaunchedEffect(chosen) { if (pager.settledPage != chosen) pager.animateScrollToPage(chosen) }

    BoxWithConstraints(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val height = (maxHeight - CardMargin * 2).coerceAtLeast(0.dp)
        val width = (height * MoneySize.CARD_ASPECT_RATIO).coerceAtMost(maxWidth * CARD_WIDTH)
        val side = (maxWidth - width) / 2
        HorizontalPager(
            state = pager,
            pageSize = PageSize.Fixed(width),
            pageSpacing = CardGap,
            contentPadding = PaddingValues(horizontal = side),
            beyondViewportPageCount = 1,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxSize(),
        ) { page ->
            Box(
                Modifier.fillMaxSize().graphicsLayer {
                    // Read while drawing, so swiping does not build anything anew.
                    val away = abs(pager.currentPage - page + pager.currentPageOffsetFraction).coerceAtMost(1f)
                    alpha = 1f - 0.45f * away
                    scaleX = 1f - 0.08f * away
                    scaleY = scaleX
                },
                contentAlignment = Alignment.Center,
            ) {
                EntryCard(accounts[page], width, onClick = onPick, light = light, phase = lightPhase(page), shift = { (pager.currentPage - page + pager.currentPageOffsetFraction).coerceIn(-1f, 1f) * 0.35f })
            }
        }
    }
}

/** The picture of an account's card, or the plain card with its name. */
@Composable
private fun EntryCard(account: AccountOption?, width: Dp, onClick: () -> Unit, modifier: Modifier = Modifier, light: CardLight, phase: Float = 0f, shift: () -> Float = { 0f }) {
    val colors = MoneyTheme.colors
    val photo = rememberCoverBitmap(account?.coverImagePath)
    val shape = RoundedCornerShape(width * 0.055f)
    val name = account?.name ?: stringResource(R.string.add_select_account)
    // A banknote is as wide as a card but less high.
    val height = width / if (account?.shape == AccountShape.NOTE) AccountShape.NOTE.aspectRatio else MoneySize.CARD_ASPECT_RATIO
    Box(
        modifier
            .size(width, height)
            .shadow(6.dp, shape, ambientColor = colors.shade.copy(alpha = 0.3f), spotColor = colors.shade.copy(alpha = 0.3f))
            .clip(shape)
            .cardLight(light, width * 0.055f, phase, shift)
            .drawBehind { if (photo == null) drawRect(DefaultCardSkin.brush(size.width, size.height)) }
            .clickable(role = Role.Button, onClickLabel = stringResource(R.string.add_account_picker_title), onClick = onClick)
            .semantics { contentDescription = name },
    ) {
        if (photo != null) {
            Image(photo, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            Text(
                name.uppercase(),
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.05.em,
                color = colors.onAccent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            )
        }
    }
}

/** The card the money leaves and, over its corner, the one it goes to. Tapping a card chooses another account. */
@Composable
internal fun TransferCards(
    from: AccountOption?,
    to: AccountOption?,
    onPickFrom: () -> Unit,
    onPickTo: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val light = rememberCardLight()
    BoxWithConstraints(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val areaWidth = maxWidth
        // The two overlap by a corner: together they are less than twice as high as one.
        val width = min(areaWidth * 0.66f, (maxHeight - CardMargin * 2) / TRANSFER_STACK * MoneySize.CARD_ASPECT_RATIO)
        val height = width / MoneySize.CARD_ASPECT_RATIO * TRANSFER_STACK
        Box(Modifier.size(areaWidth, height)) {
            EntryCard(from, width, onPickFrom, Modifier.align(Alignment.TopStart), light, lightPhase(0))
            EntryCard(to, width, onPickTo, Modifier.align(Alignment.BottomEnd), light, lightPhase(1))
            val room = areaWidth - width - 14.dp
            CardLabel(R.string.add_transfer_from, from, Modifier.align(Alignment.TopEnd).widthIn(max = room).padding(top = 10.dp), Alignment.End)
            CardLabel(R.string.add_transfer_to, to, Modifier.align(Alignment.BottomStart).widthIn(max = room).padding(bottom = 10.dp), Alignment.Start)
        }
    }
}

@Composable
private fun CardLabel(label: Int, account: AccountOption?, modifier: Modifier, side: Alignment.Horizontal) {
    val colors = MoneyTheme.colors
    Column(modifier, horizontalAlignment = side) {
        Text(stringResource(label), fontSize = 11.5.sp, color = colors.inkMuted, maxLines = 1)
        Text(
            account?.name ?: stringResource(R.string.add_select_account),
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            color = colors.inkPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
