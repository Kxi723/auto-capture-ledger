package com.itskxi.money.ui.ledger

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itskxi.money.R
import com.itskxi.money.ui.formatMoney
import com.itskxi.money.ui.icons.MoneyIcons
import com.itskxi.money.ui.theme.MoneyRadius
import com.itskxi.money.ui.theme.MoneyTheme
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

private val MonthYearFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH)
private val DayChipFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE, d MMM", Locale.ENGLISH)

private val HeaderHorizontalPadding = 12.dp
private val MonthArrowTouchSize = 40.dp
private val MonthArrowIconSize = 20.dp
private val FilterChipHeight = 28.dp
private val PendingDotSize = 7.dp
private val ConfirmAllButtonHeight = 28.dp

/**
 * Fixed top chrome of the Ledger screen: month switcher, optional account filter pill,
 * Spent/Income/Net strip, filter chips, and the "Confirm all (N)" bar when reviewing pending rows.
 *
 * @param month currently displayed year and month.
 * @param isCurrentMonth true when [month] is the current month; tapping the title jumps back otherwise.
 * @param accountFilter active account filter from the Accounts tab, or null for all accounts.
 * @param summary monthly Spent, Income and Net totals.
 * @param filter currently selected filter chip.
 * @param pendingCount number of pending entries in the month; hides the Pending chip when 0.
 * @param pendingShownCount number of pending entries currently listed, for the confirm-all bar.
 * @param hideAmounts true when every amount should render as "****".
 * @param actions screen callbacks wired to the ViewModel.
 * @param selectedDay active calendar day filter, or null when showing the whole month.
 * @param calendar the pull-down calendar and its handle, between the month and the summary.
 */
@Composable
fun LedgerHeader(
    month: YearMonth,
    isCurrentMonth: Boolean,
    accountFilter: LedgerAccountUi?,
    summary: LedgerSummary,
    filter: LedgerFilter,
    pendingCount: Int,
    pendingShownCount: Int,
    hideAmounts: Boolean,
    actions: LedgerActions,
    modifier: Modifier = Modifier,
    selectedDay: LocalDate? = null,
    calendar: @Composable () -> Unit = {},
) {
    val colors = MoneyTheme.colors
    val summaryCurrency = accountFilter?.currency ?: "MYR"

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.bgCanvas),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = HeaderHorizontalPadding, vertical = 4.dp),
        ) {
            MonthSwitcher(
                month = month,
                isCurrentMonth = isCurrentMonth,
                onPreviousMonth = actions.onPreviousMonth,
                onNextMonth = actions.onNextMonth,
                onThisMonth = actions.onThisMonth,
            )

            calendar()

            if (accountFilter != null) {
                Spacer(Modifier.height(2.dp))
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    AccountFilterPill(
                        accountName = accountFilter.name,
                        onClear = actions.onClearAccountFilter,
                    )
                }
                Spacer(Modifier.height(6.dp))
            } else {
                Spacer(Modifier.height(4.dp))
            }

            SummaryStrip(
                summary = summary,
                currency = summaryCurrency,
                hideAmounts = hideAmounts,
            )

            Spacer(Modifier.height(6.dp))

            FilterChipRow(
                selectedDay = selectedDay,
                selectedFilter = filter,
                pendingCount = pendingCount,
                onClearDay = { actions.onSelectDay(null) },
                onSelectFilter = actions.onSetFilter,
            )

            Spacer(Modifier.height(2.dp))
        }

        HorizontalDivider(thickness = 1.dp, color = colors.borderHairline)

        if (filter == LedgerFilter.Pending && pendingShownCount > 0) {
            ConfirmAllBar(
                count = pendingShownCount,
                onConfirmAll = actions.onConfirmAll,
            )
        }
    }
}

@Composable
private fun MonthSwitcher(
    month: YearMonth,
    isCurrentMonth: Boolean,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onThisMonth: () -> Unit,
) {
    val colors = MoneyTheme.colors
    val jumpLabel = stringResource(R.string.ledger_this_month_action)

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(
            onClick = onPreviousMonth,
            modifier = Modifier.size(MonthArrowTouchSize),
        ) {
            Icon(
                imageVector = MoneyIcons.ChevronLeft,
                contentDescription = stringResource(R.string.ledger_prev_month_cd),
                tint = colors.inkSecondary,
                modifier = Modifier.size(MonthArrowIconSize),
            )
        }

        Box(
            modifier = Modifier
                .clip(CircleShape)
                .then(
                    if (!isCurrentMonth) {
                        Modifier.clickable(
                            role = Role.Button,
                            onClickLabel = jumpLabel,
                            onClick = onThisMonth,
                        )
                    } else {
                        Modifier
                    },
                )
                .padding(horizontal = 10.dp, vertical = 4.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = month.format(MonthYearFormatter),
                style = MoneyTheme.type.pageTitle,
                color = colors.inkPrimary,
                maxLines = 1,
            )
        }

        IconButton(
            onClick = onNextMonth,
            modifier = Modifier.size(MonthArrowTouchSize),
        ) {
            Icon(
                imageVector = MoneyIcons.ChevronLeft,
                contentDescription = stringResource(R.string.ledger_next_month_cd),
                tint = colors.inkSecondary,
                modifier = Modifier
                    .size(MonthArrowIconSize)
                    .graphicsLayer { scaleX = -1f },
            )
        }
    }
}

@Composable
private fun AccountFilterPill(
    accountName: String,
    onClear: () -> Unit,
) {
    val colors = MoneyTheme.colors
    val clearLabel = stringResource(R.string.ledger_clear_account_filter_cd, accountName)

    Row(
        modifier = Modifier
            .defaultMinSize(minHeight = FilterChipHeight)
            .clip(CircleShape)
            .background(colors.bgAccentSoft)
            .border(1.dp, colors.borderStrong, CircleShape)
            .semantics { contentDescription = clearLabel }
            .clickable(role = Role.Button, onClickLabel = clearLabel, onClick = onClear)
            .padding(horizontal = 11.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Text(
            text = accountName,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = colors.accentInk,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Icon(
            imageVector = MoneyIcons.X,
            contentDescription = null,
            tint = colors.accentInk,
            modifier = Modifier.size(13.dp),
        )
    }
}

@Composable
private fun SummaryStrip(
    summary: LedgerSummary,
    currency: String,
    hideAmounts: Boolean,
) {
    val colors = MoneyTheme.colors
    val shape = RoundedCornerShape(MoneyRadius.Tile)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .shadow(
                elevation = 1.dp,
                shape = shape,
                ambientColor = colors.inkPrimary.copy(alpha = 0.06f),
                spotColor = colors.inkPrimary.copy(alpha = 0.06f),
            )
            .clip(shape)
            .background(colors.bgSurface)
            .border(1.dp, colors.borderHairline, shape)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SummaryCell(
            label = stringResource(R.string.ledger_summary_spent),
            value = formatMoney(summary.spentSen, currency = currency, hide = hideAmounts),
            valueColor = colors.inkPrimary,
            modifier = Modifier.weight(1f),
        )
        Box(
            modifier = Modifier
                .width(1.dp)
                .fillMaxHeight()
                .padding(vertical = 2.dp)
                .background(colors.borderHairline),
        )
        SummaryCell(
            label = stringResource(R.string.ledger_summary_income),
            value = formatMoney(summary.incomeSen, currency = currency, hide = hideAmounts),
            valueColor = colors.accentInk,
            modifier = Modifier.weight(1f),
        )
        Box(
            modifier = Modifier
                .width(1.dp)
                .fillMaxHeight()
                .padding(vertical = 2.dp)
                .background(colors.borderHairline),
        )
        SummaryCell(
            label = stringResource(R.string.ledger_summary_net),
            value = formatMoney(summary.netSen, currency = currency, hide = hideAmounts),
            valueColor = colors.inkPrimary,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun SummaryCell(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.padding(horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = label,
            fontSize = 10.5.sp,
            lineHeight = 13.sp,
            color = MoneyTheme.colors.inkMuted,
            maxLines = 1,
        )
        Spacer(Modifier.height(1.dp))
        Text(
            text = value,
            style = MoneyTheme.type.rowAmount.copy(fontSize = 13.sp, lineHeight = 17.sp),
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun FilterChipRow(
    selectedDay: LocalDate?,
    selectedFilter: LedgerFilter,
    pendingCount: Int,
    onClearDay: () -> Unit,
    onSelectFilter: (LedgerFilter) -> Unit,
) {
    val scrollState = rememberScrollState()
    LaunchedEffect(selectedDay) {
        if (selectedDay != null) scrollState.animateScrollTo(0)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(scrollState)
            .padding(vertical = 1.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (selectedDay != null) {
            DayFilterChip(
                day = selectedDay,
                onClear = onClearDay,
            )
        }
        LedgerFilterChip(
            label = stringResource(R.string.ledger_filter_all),
            selected = selectedFilter == LedgerFilter.All,
            isPending = false,
            onClick = { onSelectFilter(LedgerFilter.All) },
        )
        LedgerFilterChip(
            label = stringResource(R.string.ledger_filter_expense),
            selected = selectedFilter == LedgerFilter.Expense,
            isPending = false,
            onClick = { onSelectFilter(LedgerFilter.Expense) },
        )
        LedgerFilterChip(
            label = stringResource(R.string.ledger_filter_income),
            selected = selectedFilter == LedgerFilter.Income,
            isPending = false,
            onClick = { onSelectFilter(LedgerFilter.Income) },
        )
        LedgerFilterChip(
            label = stringResource(R.string.ledger_filter_transfer),
            selected = selectedFilter == LedgerFilter.Transfer,
            isPending = false,
            onClick = { onSelectFilter(LedgerFilter.Transfer) },
        )
        if (pendingCount > 0) {
            LedgerFilterChip(
                label = stringResource(R.string.ledger_filter_pending, pendingCount),
                selected = selectedFilter == LedgerFilter.Pending,
                isPending = true,
                onClick = { onSelectFilter(LedgerFilter.Pending) },
            )
        }
    }
}

@Composable
private fun DayFilterChip(
    day: LocalDate,
    onClear: () -> Unit,
) {
    val colors = MoneyTheme.colors
    val clearLabel = stringResource(R.string.ledger_cal_clear_day_cd)

    Row(
        modifier = Modifier
            .defaultMinSize(minHeight = FilterChipHeight)
            .clip(CircleShape)
            .background(colors.bgAccentSoft)
            .border(1.dp, colors.borderStrong, CircleShape)
            .semantics { contentDescription = clearLabel }
            .clickable(role = Role.Button, onClickLabel = clearLabel, onClick = onClear)
            .padding(horizontal = 11.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Text(
            text = day.format(DayChipFormatter),
            style = MoneyTheme.type.dayHeader,
            color = colors.accentInk,
            maxLines = 1,
            softWrap = false,
        )
        Icon(
            imageVector = MoneyIcons.X,
            contentDescription = null,
            tint = colors.accentInk,
            modifier = Modifier.size(13.dp),
        )
    }
}

@Composable
private fun LedgerFilterChip(
    label: String,
    selected: Boolean,
    isPending: Boolean,
    onClick: () -> Unit,
) {
    val colors = MoneyTheme.colors
    val backgroundColor = when {
        isPending && selected -> colors.pendingAccent
        isPending -> colors.pendingBg
        selected -> colors.accent
        else -> colors.bgSurface
    }
    val borderColor = when {
        isPending && selected -> colors.pendingAccent
        isPending -> colors.pendingBorder
        selected -> colors.accent
        else -> colors.borderHairline
    }
    val contentColor = when {
        selected -> colors.onAccent
        isPending -> colors.pendingInk
        else -> colors.inkSecondary
    }

    Box(
        modifier = Modifier
            .defaultMinSize(minHeight = FilterChipHeight)
            .clip(CircleShape)
            .background(backgroundColor)
            .border(1.dp, borderColor, CircleShape)
            .semantics { this.selected = selected }
            .clickable(role = Role.Tab, onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MoneyTheme.type.dayHeader,
            color = contentColor,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
private fun ConfirmAllBar(
    count: Int,
    onConfirmAll: () -> Unit,
) {
    val colors = MoneyTheme.colors

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.pendingBg),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(PendingDotSize)
                        .clip(CircleShape)
                        .background(colors.pendingAccent),
                )
                Text(
                    text = stringResource(R.string.ledger_pending_to_review, count),
                    style = MoneyTheme.type.dayHeader.copy(fontSize = 12.sp),
                    color = colors.pendingInk,
                    maxLines = 1,
                )
            }

            Row(
                modifier = Modifier
                    .defaultMinSize(minHeight = ConfirmAllButtonHeight)
                    .clip(CircleShape)
                    .background(colors.pendingAccent)
                    .clickable(role = Role.Button, onClick = onConfirmAll)
                    .padding(horizontal = 12.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(
                    imageVector = MoneyIcons.Check,
                    contentDescription = null,
                    tint = colors.onAccent,
                    modifier = Modifier.size(13.dp),
                )
                Text(
                    text = stringResource(R.string.ledger_confirm_all_btn, count),
                    style = MoneyTheme.type.dayHeader.copy(fontWeight = FontWeight.Bold),
                    color = colors.onAccent,
                    maxLines = 1,
                )
            }
        }
        HorizontalDivider(thickness = 1.dp, color = colors.borderHairline)
    }
}

@Preview(widthDp = 384, showBackground = true)
@Composable
private fun LedgerHeaderPreview() {
    MoneyTheme {
        LedgerHeader(
            month = YearMonth.of(2026, 12),
            isCurrentMonth = false,
            accountFilter = LedgerAccountUi("acc-ewallet", "E-wallet", null, "MYR"),
            summary = LedgerSummary(spentSen = 142_350L, incomeSen = 500_000L),
            filter = LedgerFilter.Pending,
            pendingCount = 2,
            pendingShownCount = 2,
            hideAmounts = false,
            actions = LedgerActions(),
        )
    }
}
