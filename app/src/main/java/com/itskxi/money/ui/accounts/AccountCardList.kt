package com.itskxi.money.ui.accounts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.itskxi.money.domain.AccountType
import com.itskxi.money.ui.theme.CardSkin
import com.itskxi.money.ui.theme.MoneySize
import com.itskxi.money.ui.theme.MoneyTheme

// Owner's request (2026-12-21): the overlapping wheel felt crowded and janky, so the cards are
// a plain vertical list. Each card keeps its full size and the bottom-to-top flip.
private val ListSideInset = 16.dp
private val CardGap = 12.dp
private val ListBottomInset = 24.dp

/** Test tag on the first card in the list, used by UI and screenshot tests. */
internal const val ACTIVE_CARD_TEST_TAG = "accounts_active_card"

/**
 * The owner's accounts as a vertical list of full-size cards, followed by an "Add account" card.
 * Tapping a card flips it to show its balance and actions; only one card is flipped at a time,
 * and tapping it again flips it back.
 *
 * @param cards active accounts in display order.
 * @param hideAmounts true when monetary values should be masked as "****".
 * @param onOpenCreate opens the new-account editor sheet.
 * @param onEdit opens the edit sheet for the given account (gear on the card back).
 * @param onAdjust opens the balance adjustment dialog for the given account.
 * @param onAddEntry opens the add-transaction sheet for the given account.
 * @param onTransfer opens the transfer flow from the given account.
 */
@Composable
fun AccountCardList(
    cards: List<AccountCardUi>,
    hideAmounts: Boolean,
    onOpenCreate: () -> Unit,
    onEdit: (AccountCardUi) -> Unit,
    onAdjust: (AccountCardUi) -> Unit,
    onAddEntry: (String) -> Unit,
    onTransfer: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var flippedId by rememberSaveable { mutableStateOf<String?>(null) }
    val cardModifier = Modifier.fillMaxWidth().aspectRatio(MoneySize.CARD_ASPECT_RATIO)

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = ListSideInset, end = ListSideInset, top = 4.dp, bottom = ListBottomInset),
        verticalArrangement = Arrangement.spacedBy(CardGap),
    ) {
        items(cards, key = { it.id }) { card ->
            val flipped = flippedId == card.id
            FlippableAccountCard(
                card = card,
                hideAmounts = hideAmounts,
                isCenter = true,
                isFlipped = flipped,
                clickEnabled = true,
                onCardClick = { flippedId = if (flipped) null else card.id },
                onChangeCover = {},
                onEdit = { onEdit(card) },
                onAddEntry = { onAddEntry(card.id) },
                onTransfer = { onTransfer(card.id) },
                onAdjust = { onAdjust(card) },
                modifier = if (card.id == cards.first().id) cardModifier.testTag(ACTIVE_CARD_TEST_TAG) else cardModifier,
            )
        }
        item(key = "add-account") {
            AddAccountCard(
                isCenter = true,
                clickEnabled = true,
                onClick = onOpenCreate,
                modifier = if (cards.isEmpty()) cardModifier.testTag(ACTIVE_CARD_TEST_TAG) else cardModifier,
            )
        }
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
                    coverImagePath = null, last4 = "2048", currency = "MYR", includeInTotal = true,
                    balanceSen = 481_255L, monthInSen = 250_000L, monthOutSen = 118_730L,
                ),
                AccountCardUi(
                    id = "2", name = "E-wallet", type = AccountType.EWALLET, skin = CardSkin.EWallet,
                    coverImagePath = null, last4 = null, currency = "MYR", includeInTotal = true,
                    balanceSen = 23_640L, monthInSen = 15_000L, monthOutSen = 12_400L,
                ),
            ),
            hideAmounts = false,
            onOpenCreate = {},
            onEdit = {},
            onAdjust = {},
            onAddEntry = {},
            onTransfer = {},
        )
    }
}
