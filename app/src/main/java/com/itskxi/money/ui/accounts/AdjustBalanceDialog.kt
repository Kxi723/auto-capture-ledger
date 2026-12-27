package com.itskxi.money.ui.accounts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itskxi.money.R
import com.itskxi.money.domain.AccountType
import com.itskxi.money.domain.amountInputText
import com.itskxi.money.domain.parseAmountSen
import com.itskxi.money.ui.formatMoney
import com.itskxi.money.ui.theme.CardSkin
import com.itskxi.money.ui.theme.MoneyTheme

/**
 * Dialog for aligning an account's recorded balance to the actual figure shown by the bank or
 * wallet app. Displays the resulting adjustment in real time before saving.
 *
 * @param card account to adjust.
 * @param hideAmounts when true, leaves the input blank instead of prefilling the current balance.
 * @param onConfirm called with the validated actual balance in sen.
 * @param onDismiss closes the dialog without saving.
 */
@Composable
fun AdjustBalanceDialog(
    card: AccountCardUi,
    hideAmounts: Boolean,
    onConfirm: (actualSen: Long) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = MoneyTheme.colors
    var inputText by remember(card.id, hideAmounts) {
        mutableStateOf(if (hideAmounts) "" else amountInputText(card.balanceSen))
    }
    val parsedSen = parseAmountSen(inputText)
    val diffSen = parsedSen?.let { actual ->
        try {
            Math.subtractExact(actual, card.balanceSen)
        } catch (_: ArithmeticException) {
            null
        }
    }
    val isValid = parsedSen != null && diffSen != null
    val isError = inputText.isNotBlank() && !isValid
    val currencyPrefix = stringResource(
        if (card.currency == "SGD") R.string.accounts_currency_sgd else R.string.accounts_currency_rm,
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.bgSurface,
        title = {
            Text(
                text = stringResource(R.string.accounts_adjust_title),
                color = colors.inkPrimary,
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = stringResource(R.string.accounts_adjust_body, card.name),
                    fontSize = 13.5.sp,
                    color = colors.inkSecondary,
                )
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    prefix = { Text(currencyPrefix) },
                    singleLine = true,
                    isError = isError,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    supportingText = {
                        when {
                            diffSen == null -> {
                                Text(
                                    text = stringResource(R.string.accounts_editor_amount_error),
                                    color = if (isError) colors.danger else colors.inkMuted,
                                )
                            }
                            diffSen == 0L -> {
                                Text(
                                    text = stringResource(R.string.accounts_adjust_no_change),
                                    color = colors.inkMuted,
                                )
                            }
                            else -> {
                                val formattedDiff = formatMoney(
                                    sen = diffSen,
                                    currency = card.currency,
                                    // The difference would give the hidden balance away.
                                    hide = hideAmounts,
                                    signed = true,
                                )
                                Text(
                                    text = stringResource(R.string.accounts_adjust_diff, formattedDiff),
                                    color = if (diffSen > 0L) colors.accentInk else colors.inkPrimary,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    text = stringResource(R.string.accounts_dialog_cancel),
                    color = colors.inkSecondary,
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (parsedSen != null && diffSen != null) {
                        onConfirm(parsedSen)
                    }
                },
                enabled = isValid,
            ) {
                Text(
                    text = stringResource(R.string.accounts_editor_save),
                    color = if (isValid) colors.accentInk else colors.inkMuted,
                    fontWeight = FontWeight.Bold,
                )
            }
        },
    )
}

@Preview(showBackground = true)
@Composable
private fun AdjustBalanceDialogPreview() {
    MoneyTheme {
        AdjustBalanceDialog(
            card = AccountCardUi(
                id = "preview-1",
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
            hideAmounts = false,
            onConfirm = {},
            onDismiss = {},
        )
    }
}
