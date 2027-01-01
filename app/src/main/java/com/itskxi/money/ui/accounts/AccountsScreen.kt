package com.itskxi.money.ui.accounts

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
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
import com.itskxi.money.ui.theme.Backdrop
import com.itskxi.money.ui.theme.CardSkin
import com.itskxi.money.ui.theme.LightStrength
import com.itskxi.money.ui.theme.MoneyRadius
import com.itskxi.money.ui.theme.MoneySize
import com.itskxi.money.ui.theme.MoneyTheme
import com.itskxi.money.ui.theme.backdrop
import com.itskxi.money.ui.theme.blueLight
import com.itskxi.money.ui.theme.glass
import com.itskxi.money.ui.theme.rememberBackdrop

private val HeaderSideInset = 24.dp

/**
 * The Accounts tab: the total and the IOUs as plain text, then the account cards to
 * slide through. Nothing lies over the cards (docs/DESIGN.md, section 7). Stateless with respect to
 * persistence; see [AccountsRoute].
 *
 * @param state current accounts, totals and display flags.
 * @param actions callbacks wired to the ViewModel and navigation.
 */
@Composable
fun AccountsScreen(state: AccountsUiState, actions: AccountsActions, modifier: Modifier = Modifier) {
    var ordering by remember { mutableStateOf(false) }
    var showCreateSheet by remember { mutableStateOf(false) }
    var editingAccountId by remember { mutableStateOf<String?>(null) }
    var adjustingAccountId by remember { mutableStateOf<String?>(null) }
    val callbacks = DeckCallbacks(actions.onOpenAccount, onSettings = { editingAccountId = it.id }, actions.onTransfer)

    Column(Modifier.fillMaxSize().blueLight(LightStrength.Cards).then(modifier)) {
        // Stays in place; only the cards slide.
        AccountsHeader(state = state, actions = actions, onAdd = { showCreateSheet = true }, onOrder = { ordering = true })
        when {
            state.loading -> Unit
            state.cards.isEmpty() -> AddAccountCard(
                onClick = { showCreateSheet = true },
                modifier = Modifier.padding(horizontal = HeaderSideInset).fillMaxWidth().aspectRatio(MoneySize.CARD_ASPECT_RATIO),
            )
            else -> {
                val below = rememberBackdrop()
                Box(Modifier.fillMaxSize()) {
                    // The cards go on behind the IOUs, where they dissolve.
                    AccountFan(state.cards, state.hideAmounts, callbacks, Modifier.backdrop(below), cover = IousHeight)
                    IousLine(state.iouTotals, state.hideAmounts, actions.onOpenIous, below)
                }
            }
        }
    }
    if (ordering) AccountOrderSheet(state.cards, actions.onReorder, onDismiss = { ordering = false })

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

/** The total and the IOUs, written on the page itself. */
@Composable
private fun AccountsHeader(state: AccountsUiState, actions: AccountsActions, onAdd: () -> Unit, onOrder: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MoneyTheme.colors
    Column(modifier.fillMaxWidth().padding(top = 12.dp, bottom = 8.dp)) {
        Row(Modifier.fillMaxWidth().padding(start = HeaderSideInset, end = HeaderSideInset - 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.accounts_total_assets), fontSize = 13.sp, lineHeight = 17.sp, color = colors.inkMuted, maxLines = 1)
                Text(
                    text = if (state.loading) "" else formatMoney(state.totalAssetsSen, hide = state.hideAmounts),
                    style = MoneyTheme.type.cardBalance,
                    color = colors.inkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            HeaderButton(
                if (state.hideAmounts) MoneyIcons.EyeOff else MoneyIcons.Eye,
                stringResource(if (state.hideAmounts) R.string.accounts_show_amounts_cd else R.string.accounts_hide_amounts_cd),
                actions.onToggleHideAmounts,
            )
            if (state.cards.size > 1) HeaderButton(MoneyIcons.Sort, stringResource(R.string.accounts_order_title), onOrder)
            HeaderButton(MoneyIcons.Plus, stringResource(R.string.accounts_add_card_title), onAdd)
        }
        if (!state.loading && state.cards.isEmpty()) IousLine(state.iouTotals, state.hideAmounts, actions.onOpenIous)
    }
}

@Composable
private fun HeaderButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    IconButton(onClick = onClick) { Icon(icon, contentDescription = label, tint = MoneyTheme.colors.inkSecondary, modifier = Modifier.size(20.dp)) }
}

/** The line with the IOUs, which the cards pass below. */
private val IousHeight = 44.dp

@Composable
private fun IousLine(
    totals: IouTotals,
    hideAmounts: Boolean,
    onClick: () -> Unit,
    backdrop: Backdrop? = null,
) {
    val colors = MoneyTheme.colors
    val openLabel = stringResource(R.string.ious_bar_open_cd)
    val hasOwed = totals.owedToYouSen > 0L
    val hasOwe = totals.youOweSen > 0L
    val owedAmount = if (hasOwed) formatMoney(totals.owedToYouSen, hide = hideAmounts) else null
    val oweAmount = if (hasOwe) formatMoney(totals.youOweSen, hide = hideAmounts) else null
    val owedText = owedAmount?.let { stringResource(R.string.ious_bar_owed, it) }
    val oweText = oweAmount?.let { stringResource(R.string.ious_bar_owe, it) }
    val separator = stringResource(R.string.ious_meta_sep, "", "")

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = HeaderSideInset - 12.dp)
            .glass(backdrop, colors.stripGlass, RoundedCornerShape(MoneyRadius.Tile))
            .clickable(role = Role.Button, onClickLabel = openLabel, onClick = onClick)
            .height(IousHeight)
            .padding(horizontal = 12.dp),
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
                .size(16.dp)
                .graphicsLayer { scaleX = -1f },
        )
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
