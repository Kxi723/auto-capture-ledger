package com.itskxi.money.ui.budgets

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.itskxi.money.R

/** Placeholder until task 022. */
@Composable
fun BudgetsScreen(state: BudgetsUiState, actions: BudgetsActions, modifier: Modifier = Modifier) {
    Text(stringResource(R.string.budgets_title), modifier.fillMaxSize())
}
