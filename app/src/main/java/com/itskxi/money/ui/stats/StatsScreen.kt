package com.itskxi.money.ui.stats

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** Stand-in until task 013 draws the real screen. */
@Composable
fun StatsScreen(state: StatsUiState, actions: StatsActions, modifier: Modifier = Modifier) {
    Text(state.month.toString(), modifier)
}
