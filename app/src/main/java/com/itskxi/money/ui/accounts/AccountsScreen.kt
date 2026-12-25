package com.itskxi.money.ui.accounts

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itskxi.money.R
import com.itskxi.money.domain.AccountType
import com.itskxi.money.domain.IouTotals
import com.itskxi.money.ui.formatMoney
import com.itskxi.money.ui.icons.MoneyIcons
import com.itskxi.money.ui.theme.CardSkin
import com.itskxi.money.ui.theme.MoneyRadius
import com.itskxi.money.ui.theme.MoneySize
import com.itskxi.money.ui.theme.MoneyTheme

private val AssetsWrapHorizontalPadding = 16.dp
private val AssetsWrapTopPadding = 12.dp
private val AssetsWrapBottomPadding = 8.dp
private val EyeButtonTouchSize = 48.dp
private val EyeIconSize = 20.dp
private val IouBarHeight = 48.dp
private val IouBarHorizontalPadding = 16.dp
private val IouBarBottomPadding = 12.dp
private val IouBarChevronSize = 18.dp
private val IouBarListClearance = 16.dp

/** Opacity of the floating Total assets background; cards stay faintly visible beneath it. */
private const val FloatingAssetsAlpha = 0.78f

/**
 * The Accounts tab: a floating Total assets summary over a vertical list of account cards
 * (docs/DESIGN.md, section 7). Stateless with respect to persistence; see [AccountsRoute].
 *
 * @param state current accounts, totals and display flags.
 * @param actions callbacks wired to the ViewModel and navigation.
 */
@Composable
fun AccountsScreen(state: AccountsUiState, actions: AccountsActions, modifier: Modifier = Modifier) {
    val colors = MoneyTheme.colors
    var showCreateSheet by remember { mutableStateOf(false) }
    var editingAccountId by remember { mutableStateOf<String?>(null) }
    var adjustingAccountId by remember { mutableStateOf<String?>(null) }

    // Owner's request (2026-12-21): Total assets floats, half see-through, over the card list so
    // the cards scroll underneath it instead of being cut off by a solid bar.
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.bgCanvas),
    ) {
        if (!state.loading) {
            AccountCardList(
                cards = state.cards,
                hideAmounts = state.hideAmounts,
                topInset = AssetsWrapTopPadding + MoneySize.AssetsBlock + AssetsWrapBottomPadding + 4.dp,
                bottomInset = IouBarHeight + IouBarBottomPadding + IouBarListClearance,
                onOpenCreate = { showCreateSheet = true },
                onOpenAccount = actions.onOpenAccount,
                onTransfer = actions.onTransfer,
                onSettings = { card -> editingAccountId = card.id },
            )
        }
        TotalAssetsBlock(
            totalAssetsSen = state.totalAssetsSen,
            loading = state.loading,
            hideAmounts = state.hideAmounts,
            onToggleHideAmounts = actions.onToggleHideAmounts,
        )
        if (!state.loading) {
            IousDockBar(
                totals = state.iouTotals,
                hideAmounts = state.hideAmounts,
                onClick = actions.onOpenIous,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }

    val editingCard = editingAccountId?.let { id -> state.cards.firstOrNull { it.id == id } }
    if (showCreateSheet) {
        AccountEditorSheet(
            existing = null,
            onCreate = actions.onCreate,
            onUpdate = actions.onUpdate,
            onArchive = actions.onArchive,
            onChangeCover = actions.onChangeCover,
            onRemoveCover = actions.onRemoveCover,
            onAdjustBalance = {},
            onDismiss = { showCreateSheet = false },
        )
    } else if (editingCard != null) {
        AccountEditorSheet(
            existing = editingCard,
            onCreate = actions.onCreate,
            onUpdate = actions.onUpdate,
            onArchive = actions.onArchive,
            onChangeCover = actions.onChangeCover,
            onRemoveCover = actions.onRemoveCover,
            onAdjustBalance = {
                adjustingAccountId = editingCard.id
                editingAccountId = null
            },
            onDismiss = { editingAccountId = null },
        )
    }

    val adjustingCard = adjustingAccountId?.let { id -> state.cards.firstOrNull { it.id == id } }
    if (adjustingCard != null) {
        AdjustBalanceDialog(
            card = adjustingCard,
            hideAmounts = state.hideAmounts,
            onConfirm = { actualSen ->
                actions.onAdjust(adjustingCard.id, actualSen)
                adjustingAccountId = null
            },
            onDismiss = { adjustingAccountId = null },
        )
    }
}

@Composable
private fun TotalAssetsBlock(
    totalAssetsSen: Long,
    loading: Boolean,
    hideAmounts: Boolean,
    onToggleHideAmounts: () -> Unit,
) {
    val colors = MoneyTheme.colors
    val cardShape = RoundedCornerShape(MoneyRadius.Card)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = AssetsWrapHorizontalPadding,
                top = AssetsWrapTopPadding,
                end = AssetsWrapHorizontalPadding,
                bottom = AssetsWrapBottomPadding,
            ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = MoneySize.AssetsBlock)
                .shadow(
                    elevation = 2.dp,
                    shape = cardShape,
                    ambientColor = colors.inkPrimary.copy(alpha = 0.08f),
                    spotColor = colors.inkPrimary.copy(alpha = 0.08f),
                )
                .clip(cardShape)
                .background(colors.bgSurface.copy(alpha = FloatingAssetsAlpha))
                .border(1.dp, colors.borderHairline.copy(alpha = FloatingAssetsAlpha), cardShape),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, top = 9.dp, end = 52.dp, bottom = 9.dp),
            ) {
                Text(
                    text = stringResource(R.string.accounts_total_assets),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    lineHeight = 16.sp,
                    color = colors.inkMuted,
                    maxLines = 1,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = if (loading) "" else formatMoney(totalAssetsSen, hide = hideAmounts),
                    style = MoneyTheme.type.assetsAmount,
                    color = colors.inkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            IconButton(
                onClick = onToggleHideAmounts,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(EyeButtonTouchSize),
            ) {
                Icon(
                    imageVector = if (hideAmounts) MoneyIcons.EyeOff else MoneyIcons.Eye,
                    contentDescription = stringResource(
                        if (hideAmounts) {
                            R.string.accounts_show_amounts_cd
                        } else {
                            R.string.accounts_hide_amounts_cd
                        },
                    ),
                    tint = colors.inkSecondary,
                    modifier = Modifier.size(EyeIconSize),
                )
            }
        }
    }
}

@Composable
private fun IousDockBar(
    totals: IouTotals,
    hideAmounts: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MoneyTheme.colors
    val cardShape = RoundedCornerShape(MoneyRadius.Card)
    val openLabel = stringResource(R.string.ious_bar_open_cd)
    val hasOwed = totals.owedToYouSen > 0L
    val hasOwe = totals.youOweSen > 0L
    val owedAmount = if (hasOwed) formatMoney(totals.owedToYouSen, hide = hideAmounts) else null
    val oweAmount = if (hasOwe) formatMoney(totals.youOweSen, hide = hideAmounts) else null
    val owedText = owedAmount?.let { stringResource(R.string.ious_bar_owed, it) }
    val oweText = oweAmount?.let { stringResource(R.string.ious_bar_owe, it) }
    val separator = stringResource(R.string.ious_meta_sep, "", "")

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(
                start = IouBarHorizontalPadding,
                end = IouBarHorizontalPadding,
                bottom = IouBarBottomPadding,
            ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IouBarHeight)
                .shadow(
                    elevation = 2.dp,
                    shape = cardShape,
                    ambientColor = colors.inkPrimary.copy(alpha = 0.08f),
                    spotColor = colors.inkPrimary.copy(alpha = 0.08f),
                )
                .clip(cardShape)
                .background(colors.bgSurface.copy(alpha = FloatingAssetsAlpha))
                .border(1.dp, colors.borderHairline.copy(alpha = FloatingAssetsAlpha), cardShape)
                .clickable(
                    role = Role.Button,
                    onClickLabel = openLabel,
                    onClick = onClick,
                )
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(R.string.ious_bar_title),
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = colors.inkPrimary,
                maxLines = 1,
            )

            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterEnd,
            ) {
                if (owedText != null || oweText != null) {
                    val summary = buildAnnotatedString {
                        if (owedText != null) {
                            val start = length
                            append(owedText)
                            addStyle(SpanStyle(color = colors.inkSecondary), start, length)
                            val amountStart = owedText.indexOf(owedAmount)
                            if (amountStart >= 0) {
                                addStyle(
                                    SpanStyle(color = colors.accentInk, fontWeight = FontWeight.Bold),
                                    start + amountStart,
                                    start + amountStart + owedAmount.length,
                                )
                            }
                        }
                        if (owedText != null && oweText != null) {
                            val sepStart = length
                            append(separator)
                            addStyle(SpanStyle(color = colors.inkMuted), sepStart, length)
                        }
                        if (oweText != null) {
                            val start = length
                            append(oweText)
                            addStyle(SpanStyle(color = colors.inkSecondary), start, length)
                            val amountStart = oweText.indexOf(oweAmount)
                            if (amountStart >= 0) {
                                addStyle(
                                    SpanStyle(color = colors.inkPrimary, fontWeight = FontWeight.Bold),
                                    start + amountStart,
                                    start + amountStart + oweAmount.length,
                                )
                            }
                        }
                    }
                    Text(
                        text = summary,
                        style = MoneyTheme.type.rowAmount.copy(
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Normal,
                            lineHeight = 16.sp,
                        ),
                        textAlign = TextAlign.End,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Icon(
                imageVector = MoneyIcons.ChevronLeft,
                contentDescription = null,
                tint = colors.inkMuted,
                modifier = Modifier
                    .size(IouBarChevronSize)
                    .graphicsLayer { scaleX = -1f },
            )
        }
    }
}

@Preview(widthDp = 384, heightDp = 832, showBackground = true)
@Composable
private fun AccountsScreenPreview() {
    val cards = listOf(
        AccountCardUi(
            id = "savings",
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
            id = "ewallet",
            name = "E-wallet",
            type = AccountType.EWALLET,
            skin = CardSkin.EWallet,
            coverImagePath = null,
            last4 = null,
            currency = "MYR",
            includeInTotal = true,
            balanceSen = 23_640L,
            monthInSen = 30_000L,
            monthOutSen = 21_500L,
        ),
        AccountCardUi(
            id = "cash",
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
        AccountCardUi(
            id = "transit",
            name = "Transit card",
            type = AccountType.TRANSIT_CARD,
            skin = CardSkin.Transit,
            coverImagePath = null,
            last4 = "7731",
            currency = "MYR",
            includeInTotal = true,
            balanceSen = 2_310L,
            monthInSen = 3_000L,
            monthOutSen = 1_850L,
        ),
    )
    MoneyTheme {
        AccountsScreen(
            state = AccountsUiState(
                loading = false,
                hideAmounts = false,
                totalAssetsSen = 513_005L,
                cards = cards,
                iouTotals = IouTotals(owedToYouSen = 2_576L, youOweSen = 2_000L),
            ),
            actions = AccountsActions(),
        )
    }
}

@Preview(widthDp = 384, heightDp = 832, showBackground = true)
@Composable
private fun AccountsScreenEmptyPreview() {
    MoneyTheme {
        AccountsScreen(
            state = AccountsUiState(
                loading = false,
                hideAmounts = false,
                totalAssetsSen = 0L,
                cards = emptyList(),
            ),
            actions = AccountsActions(),
        )
    }
}
