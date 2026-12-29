package com.itskxi.money.ui.add

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.itskxi.money.R
import com.itskxi.money.domain.Currencies
import com.itskxi.money.domain.CurrencyPair
import com.itskxi.money.domain.amountInputText
import com.itskxi.money.domain.parseAmountSen
import com.itskxi.money.domain.parseRateMicros
import com.itskxi.money.domain.rateText
import com.itskxi.money.domain.symbolOf
import com.itskxi.money.ui.icons.MoneyIcons
import com.itskxi.money.ui.theme.MoneyRadius
import com.itskxi.money.ui.theme.MoneyTheme
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

private const val MILLIS_PER_DAY = 86_400_000L
private val AccountRowMinHeight = 48.dp
private val CheckIconSize = 18.dp
private val TimeOnlyFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH)
private val DateTimeFullFormatter = DateTimeFormatter.ofPattern("EEE, d MMM HH:mm", Locale.ENGLISH)

/**
 * Formats an entry's local date and time for the time pill: "Today 13:07", "Yesterday 13:07",
 * or "Sat, 19 Dec 13:07" in English 24-hour format.
 *
 * @param occurredAt local date and time of the entry.
 * @param today reference local date used to distinguish Today and Yesterday.
 */
@Composable
fun entryDateTimeLabel(
    occurredAt: LocalDateTime,
    today: LocalDate = LocalDate.now(),
): String {
    val effective = if (occurredAt == LocalDateTime.MIN) {
        LocalDateTime.now().truncatedTo(ChronoUnit.MINUTES)
    } else {
        occurredAt
    }
    val date = effective.toLocalDate()
    val timeText = effective.format(TimeOnlyFormatter)
    return when (date) {
        today -> stringResource(R.string.add_date_today, timeText)
        today.minusDays(1) -> stringResource(R.string.add_date_yesterday, timeText)
        else -> effective.format(DateTimeFullFormatter)
    }
}

/**
 * Bottom sheet for picking one account from [accounts]. Tapping any row selects it and closes
 * the sheet immediately.
 *
 * @param title sheet header shown above the list.
 * @param accounts options to display (already filtered for transfer From/To exclusion).
 * @param selectedAccountId currently selected account id; gets a trailing check icon.
 * @param onSelect called with the tapped account's id.
 * @param onDismiss closes the sheet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountPickerSheet(
    title: String,
    accounts: List<AccountOption>,
    selectedAccountId: String?,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = MoneyTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.bgSurface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(bottom = 16.dp),
        ) {
            Text(
                text = title,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = colors.inkPrimary,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 8.dp),
            )
            if (accounts.isEmpty()) {
                Text(
                    text = stringResource(R.string.add_account_picker_empty),
                    fontSize = 13.5.sp,
                    color = colors.inkMuted,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
                )
            } else {
                accounts.forEach { account ->
                    val isSelected = account.id == selectedAccountId
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = AccountRowMinHeight)
                            .semantics { selected = isSelected }
                            .clickable(role = Role.RadioButton) {
                                onSelect(account.id)
                                onDismiss()
                            }
                            .padding(horizontal = 20.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = account.name,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isSelected) colors.accentInk else colors.inkPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            if (account.currency != Currencies.home) {
                                Text(
                                    text = account.currency,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.inkMuted,
                                    maxLines = 1,
                                )
                            }
                        }
                        if (isSelected) {
                            Icon(
                                imageVector = MoneyIcons.Check,
                                contentDescription = null,
                                tint = colors.accentInk,
                                modifier = Modifier.size(CheckIconSize),
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Two-step date and time picker: opens a Material 3 [DatePickerDialog] first (dates after
 * today only with [futureAllowed]), then a 24-hour [TimePicker] dialog. Calls [onConfirm] only after both steps are
 * confirmed.
 *
 * @param initialDateTime starting date and time to preselect.
 * @param onConfirm called with the chosen local date and time.
 * @param onDismiss called when either step is cancelled.
 * @param dateMissing true to preselect no date.
 * @param timeMissing true to start the clock at 12:00; when the date is known, only the time is asked.
 * @param futureAllowed true to take dates up to a year ahead, for money paid or received early.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EntryDateTimePicker(
    initialDateTime: LocalDateTime,
    onConfirm: (LocalDateTime) -> Unit,
    onDismiss: () -> Unit,
    dateMissing: Boolean = false,
    timeMissing: Boolean = false,
    futureAllowed: Boolean = false,
) {
    val colors = MoneyTheme.colors
    val lastDay = remember(futureAllowed) { LocalDate.now().plusYears(if (futureAllowed) 1 else 0) }
    val effectiveInitial = remember(initialDateTime) {
        if (initialDateTime == LocalDateTime.MIN) {
            LocalDateTime.now().truncatedTo(ChronoUnit.MINUTES)
        } else {
            initialDateTime
        }
    }
    // When only the time is missing, the date is right already and need not be asked again.
    var pickedDate by remember { mutableStateOf(effectiveInitial.toLocalDate().takeIf { timeMissing && !dateMissing }) }

    val dateStep = pickedDate
    if (dateStep == null) {
        val initialDateMillis = remember(effectiveInitial, lastDay) {
            minOf(effectiveInitial.toLocalDate(), lastDay).toEpochDay() * MILLIS_PER_DAY
        }
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = initialDateMillis.takeUnless { dateMissing },
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean =
                    Math.floorDiv(utcTimeMillis, MILLIS_PER_DAY) <= lastDay.toEpochDay()

                override fun isSelectableYear(year: Int): Boolean =
                    year <= lastDay.year
            },
        )
        DatePickerDialog(
            onDismissRequest = onDismiss,
            confirmButton = {
                TextButton(
                    onClick = {
                        val selectedMillis = datePickerState.selectedDateMillis
                        if (selectedMillis != null) {
                            pickedDate = LocalDate.ofEpochDay(
                                Math.floorDiv(selectedMillis, MILLIS_PER_DAY),
                            )
                        }
                    },
                    enabled = datePickerState.selectedDateMillis != null,
                ) {
                    Text(
                        text = stringResource(R.string.add_picker_next),
                        color = if (datePickerState.selectedDateMillis != null) {
                            colors.accent
                        } else {
                            colors.inkMuted
                        },
                        fontWeight = FontWeight.Bold,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = onDismiss) {
                    Text(
                        text = stringResource(R.string.add_dialog_cancel),
                        color = colors.inkSecondary,
                    )
                }
            },
        ) {
            DatePicker(state = datePickerState)
        }
    } else {
        val timePickerState = rememberTimePickerState(
            initialHour = if (timeMissing) 12 else effectiveInitial.hour,
            initialMinute = if (timeMissing) 0 else effectiveInitial.minute,
            is24Hour = true,
        )
        AlertDialog(
            onDismissRequest = onDismiss,
            containerColor = colors.bgSurface,
            title = {
                Text(
                    text = stringResource(R.string.add_time_picker_title),
                    color = colors.inkPrimary,
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    TimePicker(state = timePickerState)
                }
            },
            dismissButton = {
                TextButton(onClick = onDismiss) {
                    Text(
                        text = stringResource(R.string.add_dialog_cancel),
                        color = colors.inkSecondary,
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val chosenTime = LocalTime.of(timePickerState.hour, timePickerState.minute)
                        onConfirm(LocalDateTime.of(dateStep, chosenTime))
                    },
                ) {
                    Text(
                        text = stringResource(R.string.add_dialog_ok),
                        color = colors.accentInk,
                        fontWeight = FontWeight.Bold,
                    )
                }
            },
        )
    }
}

/**
 * Dialog for entering a transfer fee in the paying account's currency. Blank input is accepted as
 * zero sen; invalid or negative values show an inline error and disable saving.
 *
 * @param currentFeeSen current fee in minor units (0 opens with an empty field).
 * @param onConfirm called with the validated non-negative fee in minor units.
 * @param onDismiss closes the dialog without changing the fee.
 * @param currency currency code of the paying account; controls the prefix.
 */
@Composable
fun TransferFeeDialog(
    currentFeeSen: Long,
    onConfirm: (Long) -> Unit,
    onDismiss: () -> Unit,
    currency: String = Currencies.home,
) {
    val colors = MoneyTheme.colors
    var inputText by remember(currentFeeSen) {
        mutableStateOf(if (currentFeeSen > 0L) amountInputText(currentFeeSen) else "")
    }
    val parsedSen: Long? = if (inputText.isBlank()) {
        0L
    } else {
        parseAmountSen(inputText)?.takeIf { it >= 0L }
    }
    val isValid = parsedSen != null
    val isError = inputText.isNotBlank() && !isValid
    val currencyPrefix = symbolOf(currency)

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.bgSurface,
        title = {
            Text(
                text = stringResource(R.string.add_fee_dialog_title),
                color = colors.inkPrimary,
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            OutlinedTextField(
                value = inputText,
                onValueChange = { inputText = it },
                prefix = { Text(currencyPrefix) },
                singleLine = true,
                isError = isError,
                supportingText = if (isError) {
                    {
                        Text(
                            text = stringResource(R.string.add_fee_amount_error),
                            color = colors.danger,
                        )
                    }
                } else {
                    null
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth(),
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    text = stringResource(R.string.add_dialog_cancel),
                    color = colors.inkSecondary,
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (parsedSen != null) {
                        onConfirm(parsedSen)
                    }
                },
                enabled = isValid,
            ) {
                Text(
                    text = stringResource(R.string.add_dialog_save),
                    color = if (isValid) colors.accentInk else colors.inkMuted,
                    fontWeight = FontWeight.Bold,
                )
            }
        },
    )
}

/**
 * Dialog for entering a custom exchange rate for the current entry, or reverting to
 * the latest downloaded rate when a custom rate is active.
 *
 * @param currentRateMicros current rate in micros to prefill, or null when no rate is set yet.
 * @param rateDate date of the downloaded rate, or null when using a manually entered rate.
 * @param onConfirm called with the validated rate in micros from [parseRateMicros].
 * @param onUseToday reverts to the downloaded rate (passes null to the ViewModel).
 * @param onDismiss closes the dialog without changing the rate.
 * @param foreign the currency the rate is for one of.
 */
@Composable
fun ExchangeRateDialog(
    currentRateMicros: Long?,
    rateDate: LocalDate?,
    onConfirm: (Long) -> Unit,
    onUseToday: () -> Unit,
    onDismiss: () -> Unit,
    foreign: String = Currencies.travel,
) {
    Dialog(onDismissRequest = onDismiss) {
        ExchangeRateDialogContent(
            currentRateMicros = currentRateMicros,
            rateDate = rateDate,
            onConfirm = onConfirm,
            onUseToday = onUseToday,
            onDismiss = onDismiss,
            foreign = foreign,
        )
    }
}

/**
 * Card body of [ExchangeRateDialog], exposed directly so previews and screenshot tests can render
 * it without a separate dialog window.
 *
 * @param currentRateMicros current rate in micros to prefill, or null when unset.
 * @param rateDate date of the downloaded rate; when null and [currentRateMicros] is non-null,
 *   offers the "Use today's rate" button.
 * @param onConfirm called with the validated rate in micros.
 * @param onUseToday called when "Use today's rate" is tapped.
 * @param onDismiss called when Cancel is tapped.
 */
@Composable
fun ExchangeRateDialogContent(
    currentRateMicros: Long?,
    rateDate: LocalDate?,
    onConfirm: (Long) -> Unit,
    onUseToday: () -> Unit,
    onDismiss: () -> Unit,
    foreign: String = Currencies.travel,
    modifier: Modifier = Modifier,
) {
    val colors = MoneyTheme.colors
    var inputText by remember(currentRateMicros) {
        mutableStateOf(currentRateMicros?.let(::rateText).orEmpty())
    }
    val pair = CurrencyPair(Currencies.home, foreign)
    val parsedRate = parseRateMicros(inputText, pair)
    val isValid = parsedRate != null
    val isError = inputText.isNotBlank() && !isValid
    val showUseToday = rateDate == null && currentRateMicros != null

    Surface(
        shape = RoundedCornerShape(MoneyRadius.Hero),
        color = colors.bgSurface,
        shadowElevation = 6.dp,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
        ) {
            Text(
                text = stringResource(R.string.add_rate_dialog_title),
                style = MoneyTheme.type.pageTitle,
                color = colors.inkPrimary,
            )
            Spacer(Modifier.height(16.dp))
            OutlinedTextField(
                value = inputText,
                onValueChange = { inputText = it },
                prefix = {
                    Text(
                        text = stringResource(R.string.add_rate_prefix, foreign, symbolOf(Currencies.home)),
                        modifier = Modifier.padding(end = 4.dp),
                    )
                },
                singleLine = true,
                isError = isError,
                textStyle = MoneyTheme.type.rowAmount.copy(
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    color = colors.inkPrimary,
                ),
                supportingText = if (!isValid) {
                    {
                        Text(
                            text = stringResource(if (pair == Currencies.Usual) R.string.add_rate_error else R.string.add_rate_error_other),
                            color = if (isError) colors.danger else colors.inkMuted,
                        )
                    }
                } else {
                    null
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth(),
            )
            if (showUseToday) {
                Spacer(Modifier.height(4.dp))
                TextButton(
                    onClick = onUseToday,
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = stringResource(R.string.add_rate_use_today),
                        color = colors.accentInk,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
            Spacer(Modifier.height(if (showUseToday) 8.dp else 16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = onDismiss) {
                    Text(
                        text = stringResource(R.string.add_dialog_cancel),
                        color = colors.inkSecondary,
                    )
                }
                Spacer(Modifier.width(8.dp))
                TextButton(
                    onClick = { parsedRate?.let(onConfirm) },
                    enabled = isValid,
                ) {
                    Text(
                        text = stringResource(R.string.add_dialog_save),
                        color = if (isValid) colors.accentInk else colors.inkMuted,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun TransferFeeDialogPreview() {
    MoneyTheme {
        TransferFeeDialog(
            currentFeeSen = 50L,
            onConfirm = {},
            onDismiss = {},
        )
    }
}

@Preview(widthDp = 360, showBackground = true)
@Composable
private fun ExchangeRateDialogPreview() {
    MoneyTheme {
        Box(modifier = Modifier.padding(16.dp)) {
            ExchangeRateDialogContent(
                currentRateMicros = 3_209_100L,
                rateDate = null,
                onConfirm = {},
                onUseToday = {},
                onDismiss = {},
            )
        }
    }
}
