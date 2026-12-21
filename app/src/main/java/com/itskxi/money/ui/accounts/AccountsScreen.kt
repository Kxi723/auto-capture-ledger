package com.itskxi.money.ui.accounts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.itskxi.money.ui.formatMoney
import com.itskxi.money.ui.theme.MoneyTheme

// TODO(task 008): temporary stand-in so the data layer can be built and tested. Gemini replaces
// this file with the real screen from docs/DESIGN.md section 7; keep this signature.

/** The Accounts tab: Total assets and the card wheel. Stateless; see [AccountsRoute]. */
@Composable
fun AccountsScreen(state: AccountsUiState, actions: AccountsActions, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(formatMoney(state.totalAssetsSen, hide = state.hideAmounts), style = MoneyTheme.type.assetsAmount)
        state.cards.forEach { Text(it.name, style = MoneyTheme.type.rowTitle) }
    }
}
