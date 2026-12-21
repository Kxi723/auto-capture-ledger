package com.itskxi.money.ui.ledger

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

// TODO(task 010): temporary stand-in so the logic can be built and tested. Gemini replaces this
// file with the real screen from docs/DESIGN.md section 5; keep this signature.

/** The Ledger tab. Stateless; see [LedgerRoute]. */
@Composable
fun LedgerScreen(state: LedgerUiState, actions: LedgerActions, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(state.month.toString(), style = MoneyTheme.type.pageTitle)
        state.days.forEach { day ->
            Text(day.date.toString(), style = MoneyTheme.type.dayHeader)
            day.rows.forEach { Text("${it.categoryName ?: it.type} ${formatMoney(it.amountSen)}", style = MoneyTheme.type.rowTitle) }
        }
    }
}
