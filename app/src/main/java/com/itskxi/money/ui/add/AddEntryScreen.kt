package com.itskxi.money.ui.add

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.itskxi.money.ui.formatMoney
import com.itskxi.money.ui.theme.MoneyTheme

// TODO(task 009): temporary stand-in so the logic can be built and tested. Gemini replaces this
// file with the real sheet from docs/DESIGN.md section 6; keep this signature.

/** The add sheet: full screen over the app. Stateless; see [AddEntryRoute]. */
@Composable
fun AddEntryScreen(state: AddEntryUiState, actions: AddEntryActions, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxSize().background(MoneyTheme.colors.bgSurface).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(formatMoney(state.amountSen), style = MoneyTheme.type.assetsAmount)
        TextButton(onClick = actions.onClose) { Text("Close") }
    }
}
