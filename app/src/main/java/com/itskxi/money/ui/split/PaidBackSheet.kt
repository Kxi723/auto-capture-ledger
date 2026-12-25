package com.itskxi.money.ui.split

import androidx.compose.runtime.Composable

/** Placeholder until task 024: pick who paid back; personId is null for a new name. */
@Composable
fun PaidBackSheet(
    people: List<SplitPersonUi>,
    hideAmounts: Boolean,
    onPick: (personId: String?, name: String) -> Unit,
    onDismiss: () -> Unit,
) = Unit
