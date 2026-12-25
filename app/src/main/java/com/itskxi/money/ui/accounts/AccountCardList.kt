package com.itskxi.money.ui.accounts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.itskxi.money.domain.AccountType
import com.itskxi.money.ui.theme.CardSkin
import com.itskxi.money.ui.theme.MoneySize
import com.itskxi.money.ui.theme.MoneyTheme

// Owner's request (2026-12-21): a plain vertical list of full-size cards, no overlap, no flip.
private val ListSideInset = 16.dp
private val CardGap = 12.dp
private val ListBottomInset = 24.dp

/** Test tag on the first card in the list, used by UI and screenshot tests. */
internal const val ACTIVE_CARD_TEST_TAG = "accounts_active_card"

/**
 * The owner's accounts as a vertical list of full-size cards, followed by an "Add account" card.
 *
 * @param cards active accounts in display order.
 * @param hideAmounts true when balances should be masked as "****".
 * @param topInset space kept free above the first card for the floating Total assets block;
 *   cards scroll underneath it.
 * @param bottomInset space kept free below the last card for the floating IOUs bar so the
 *   Add account card can scroll completely clear of it.
 * @param onOpenCreate opens the new-account sheet.
 * @param onOpenAccount opens the ledger of the tapped account.
 * @param onTransfer called when a card was held, dragged and dropped on another one.
 * @param onSettings opens the settings sheet of the account whose gear was tapped.
 */
@Composable
fun AccountCardList(
    cards: List<AccountCardUi>,
    hideAmounts: Boolean,
    topInset: Dp,
    onOpenCreate: () -> Unit,
    onOpenAccount: (String) -> Unit,
    onSettings: (AccountCardUi) -> Unit,
    modifier: Modifier = Modifier,
    bottomInset: Dp = ListBottomInset,
    onTransfer: (fromId: String, toId: String) -> Unit = { _, _ -> },
) {
    val cardModifier = Modifier.fillMaxWidth().aspectRatio(MoneySize.CARD_ASPECT_RATIO)
    val drag = rememberCardTransferDrag(cards)
    Box(modifier.fillMaxSize()) {
        LazyColumn(
            state = drag.list,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = ListSideInset,
                end = ListSideInset,
                top = topInset,
                bottom = bottomInset,
            ),
            verticalArrangement = Arrangement.spacedBy(CardGap),
        ) {
            items(cards, key = { it.id }) { card ->
                AccountCard(
                    card = card,
                    hideAmounts = hideAmounts,
                    onClick = { onOpenAccount(card.id) },
                    onSettings = { onSettings(card) },
                    modifier = (if (card.id == cards.first().id) cardModifier.testTag(ACTIVE_CARD_TEST_TAG) else cardModifier)
                        .cardTransferLook(drag, card.id)
                        .cardTransferSource(drag, card.id, enabled = cards.size > 1, onTransfer = onTransfer),
                )
            }
            item(key = "add-account") {
                AddAccountCard(
                    onClick = onOpenCreate,
                    modifier = if (cards.isEmpty()) cardModifier.testTag(ACTIVE_CARD_TEST_TAG) else cardModifier,
                )
            }
        }
        DraggedCard(drag, cards, hideAmounts, topInset, bottomInset)
    }
}

@Preview(widthDp = 384, heightDp = 640, showBackground = true)
@Composable
private fun AccountCardListPreview() {
    MoneyTheme {
        AccountCardList(
            cards = listOf(
                AccountCardUi(
                    id = "1", name = "Savings", type = AccountType.BANK, skin = CardSkin.Bank,
                    coverImagePath = null, last4 = null, currency = "MYR", includeInTotal = true,
                    balanceSen = 481_255L, monthInSen = 0L, monthOutSen = 0L,
                ),
                AccountCardUi(
                    id = "2", name = "E-wallet", type = AccountType.EWALLET, skin = CardSkin.Bank,
                    coverImagePath = null, last4 = null, currency = "MYR", includeInTotal = true,
                    balanceSen = 23_640L, monthInSen = 0L, monthOutSen = 0L,
                ),
            ),
            hideAmounts = false,
            topInset = 8.dp,
            onOpenCreate = {},
            onOpenAccount = {},
            onSettings = {},
        )
    }
}
