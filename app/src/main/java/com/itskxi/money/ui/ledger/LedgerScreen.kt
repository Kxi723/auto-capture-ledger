package com.itskxi.money.ui.ledger

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.itskxi.money.R
import com.itskxi.money.domain.EntrySource
import com.itskxi.money.domain.TransactionStatus
import com.itskxi.money.domain.TransactionType
import com.itskxi.money.ui.formatMoney
import com.itskxi.money.ui.theme.MoneySize
import com.itskxi.money.ui.theme.MoneyTheme
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

private val MonthNameFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("MMMM", Locale.ENGLISH)
private val DayHeaderFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE, d MMM", Locale.ENGLISH)

private val DayHeaderHorizontalPadding = 14.dp
private val ListBottomPadding = 16.dp

/**
 * The Ledger tab (docs/DESIGN.md section 5). Shows a fixed header with month switcher,
 * pull-down calendar, summary strip and filter chips above a day-grouped scrollable list.
 * Stateless with respect to persistence; see [LedgerRoute].
 *
 * @param state current month, filters, totals, grouped days and display flags.
 * @param actions callbacks wired to the ViewModel and navigation.
 */
@Composable
fun LedgerScreen(state: LedgerUiState, actions: LedgerActions, modifier: Modifier = Modifier) {
    val colors = MoneyTheme.colors
    var selectedEntryId by remember { mutableStateOf<String?>(null) }

    val pendingShownCount = remember(state.days) {
        state.days.sumOf { day -> day.rows.count { it.isPending } }
    }
    val daySections = remember(state.days) {
        state.days.map { day -> day to segmentDayRows(day.rows) }
    }
    val today = remember { LocalDate.now() }
    val summaryCurrency = state.accountFilter?.currency ?: "MYR"

    // One list state per month and day, so each opens at its top.
    val listState = remember(state.month, state.selectedDay) { LazyListState() }
    val calendar = rememberLedgerCalendarState(listState)
    val monthSwipe = rememberLedgerMonthSwipe(state.month, onPrevious = actions.onPreviousMonth, onNext = actions.onNextMonth)
    val currentOnOpened by rememberUpdatedState(actions.onCalendarOpened)
    LaunchedEffect(calendar.isOpen) { if (calendar.isOpen) currentOnOpened() }
    BackHandler(enabled = calendar.isOpen) { calendar.close() }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.bgCanvas)
            .calendarGestures(calendar),
    ) {
        LedgerHeader(
            month = state.month,
            isCurrentMonth = state.isCurrentMonth,
            accountFilter = state.accountFilter,
            summary = state.summary,
            filter = state.filter,
            pendingCount = state.pendingCount,
            pendingShownCount = pendingShownCount,
            hideAmounts = state.hideAmounts,
            actions = actions,
            modifier = Modifier.onSizeChanged { calendar.headerHeightPx = it.height },
            selectedDay = state.selectedDay,
            calendar = {
                LedgerCalendar(
                    calendar = state.calendar,
                    selectedDay = state.selectedDay,
                    hideAmounts = state.hideAmounts,
                    onSelectDay = { day ->
                        actions.onSelectDay(day)
                        calendar.close()
                    },
                    modifier = with(calendar) { Modifier.monthSwipeInput(monthSwipe).calendarReveal() },
                )
                LedgerCalendarHandle(
                    open = calendar.isOpen,
                    showHint = state.showCalendarHint,
                    onToggle = calendar::toggle,
                )
            },
        )

        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(colors.bgSurface)
                .monthSwipeInput(monthSwipe)
                .monthSwipeOffset(monthSwipe),
        ) {
            when {
                state.loading -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(colors.bgSurface),
                    )
                }
                daySections.isEmpty() -> {
                    val hasFilter = state.filter != LedgerFilter.All || state.accountFilter != null || state.selectedDay != null
                    val emptyText = if (hasFilter) {
                        stringResource(R.string.ledger_empty_filtered)
                    } else {
                        stringResource(R.string.ledger_empty_month, state.month.format(MonthNameFormatter))
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(colors.bgSurface)
                            .padding(horizontal = 24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = emptyText,
                            style = MoneyTheme.type.rowTitle.copy(fontWeight = FontWeight.Normal),
                            color = colors.inkMuted,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
                else -> {
                    LedgerList(
                        listState = listState,
                        daySections = daySections,
                        today = today,
                        currency = summaryCurrency,
                        hideAmounts = state.hideAmounts,
                        onRowClick = { row -> selectedEntryId = row.id },
                        modifier = Modifier
                            .fillMaxSize()
                            .background(colors.bgSurface),
                    )
                }
            }
        }
    }

    val selectedRow = selectedEntryId?.let { id ->
        state.days.asSequence().flatMap { it.rows.asSequence() }.firstOrNull { it.id == id }
    }
    if (selectedRow != null) {
        EntryDetailSheet(
            row = selectedRow,
            hideAmounts = state.hideAmounts,
            onConfirm = { actions.onConfirm(selectedRow.id) },
            onEdit = { actions.onEdit(selectedRow.id) },
            onDelete = { actions.onDelete(selectedRow.id) },
            onDismiss = { selectedEntryId = null },
            onSplit = { actions.onSplit(selectedRow.id) },
            onPaidBack = { actions.onPaidBack(selectedRow.id) },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LedgerList(
    listState: LazyListState,
    daySections: List<Pair<LedgerDayUi, List<LedgerSegment>>>,
    today: LocalDate,
    currency: String,
    hideAmounts: Boolean,
    onRowClick: (LedgerRowUi) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        state = listState,
        modifier = modifier,
        contentPadding = PaddingValues(bottom = ListBottomPadding),
    ) {
        daySections.forEach { (day, segments) ->
            stickyHeader(key = "day-${day.date}") {
                DayStickyHeader(
                    date = day.date,
                    today = today,
                    spentSen = day.spentSen,
                    currency = currency,
                    hideAmounts = hideAmounts,
                )
            }
            items(
                items = segments,
                key = { it.key },
            ) { segment ->
                LedgerSegmentItem(
                    segment = segment,
                    hideAmounts = hideAmounts,
                    onRowClick = onRowClick,
                )
            }
        }
    }
}

@Composable
private fun DayStickyHeader(
    date: LocalDate,
    today: LocalDate,
    spentSen: Long,
    currency: String,
    hideAmounts: Boolean,
) {
    val colors = MoneyTheme.colors
    val dateLabel = when (date) {
        today -> stringResource(R.string.ledger_day_today)
        today.minusDays(1) -> stringResource(R.string.ledger_day_yesterday)
        else -> date.format(DayHeaderFormatter)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.bgCanvas),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(MoneySize.DayHeader)
                .padding(horizontal = DayHeaderHorizontalPadding),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = dateLabel,
                style = MoneyTheme.type.dayHeader,
                color = colors.inkMuted,
                maxLines = 1,
            )
            if (spentSen > 0L) {
                Text(
                    text = stringResource(
                        R.string.ledger_day_spent,
                        formatMoney(spentSen, currency = currency, hide = hideAmounts),
                    ),
                    style = MoneyTheme.type.dayHeader,
                    color = colors.inkMuted,
                    maxLines = 1,
                )
            }
        }
        HorizontalDivider(thickness = 1.dp, color = colors.borderHairline)
    }
}

@Preview(widthDp = 384, heightDp = 832, showBackground = true)
@Composable
private fun LedgerScreenPreview() {
    val savings = LedgerAccountUi("acc-savings", "Savings", null, "MYR")
    val ewallet = LedgerAccountUi("acc-ewallet", "E-wallet", null, "MYR")
    val cash = LedgerAccountUi("acc-cash", "Cash", null, "MYR")
    val dec20 = LocalDate.of(2026, 12, 20)
    val dec19 = LocalDate.of(2026, 12, 19)

    val day20Rows = listOf(
        LedgerRowUi(
            id = "row-1",
            type = TransactionType.EXPENSE,
            status = TransactionStatus.PENDING,
            source = EntrySource.NOTIFICATION,
            occurredAt = LocalDateTime.of(2026, 12, 20, 15, 20),
            amountSen = 950L,
            feeSen = 0L,
            categoryName = "Drinks",
            parentCategoryName = "Food & Drinks",
            categoryIconKey = "food",
            note = "Iced latte",
            account = ewallet,
            toAccount = null,
        ),
        LedgerRowUi(
            id = "row-2",
            type = TransactionType.EXPENSE,
            status = TransactionStatus.CONFIRMED,
            source = EntrySource.MANUAL,
            occurredAt = LocalDateTime.of(2026, 12, 20, 13, 7),
            amountSen = 1_320L,
            feeSen = 0L,
            categoryName = "Meals",
            parentCategoryName = "Food & Drinks",
            categoryIconKey = "food",
            note = "Chicken rice",
            account = ewallet,
            toAccount = null,
        ),
        LedgerRowUi(
            id = "row-3",
            type = TransactionType.EXPENSE,
            status = TransactionStatus.CONFIRMED,
            source = EntrySource.MANUAL,
            occurredAt = LocalDateTime.of(2026, 12, 20, 11, 15),
            amountSen = 400L,
            feeSen = 0L,
            categoryName = "Parking",
            parentCategoryName = "Transport",
            categoryIconKey = "transport",
            note = null,
            account = ewallet,
            toAccount = null,
        ),
        LedgerRowUi(
            id = "row-4",
            type = TransactionType.TRANSFER,
            status = TransactionStatus.CONFIRMED,
            source = EntrySource.MANUAL,
            occurredAt = LocalDateTime.of(2026, 12, 20, 9, 30),
            amountSen = 5_000L,
            feeSen = 0L,
            categoryName = null,
            parentCategoryName = null,
            categoryIconKey = null,
            note = null,
            account = savings,
            toAccount = ewallet,
        ),
    )

    val day19Rows = listOf(
        LedgerRowUi(
            id = "row-5",
            type = TransactionType.INCOME,
            status = TransactionStatus.CONFIRMED,
            source = EntrySource.MANUAL,
            occurredAt = LocalDateTime.of(2026, 12, 19, 10, 0),
            amountSen = 500_000L,
            feeSen = 0L,
            categoryName = "Salary",
            parentCategoryName = null,
            categoryIconKey = "salary",
            note = "December payroll",
            account = savings,
            toAccount = null,
        ),
        LedgerRowUi(
            id = "row-6",
            type = TransactionType.ADJUST_UP,
            status = TransactionStatus.CONFIRMED,
            source = EntrySource.MANUAL,
            occurredAt = LocalDateTime.of(2026, 12, 19, 8, 45),
            amountSen = 1_200L,
            feeSen = 0L,
            categoryName = null,
            parentCategoryName = null,
            categoryIconKey = null,
            note = "Wallet count",
            account = cash,
            toAccount = null,
        ),
    )

    MoneyTheme {
        LedgerScreen(
            state = LedgerUiState(
                loading = false,
                month = YearMonth.of(2026, 12),
                isCurrentMonth = true,
                filter = LedgerFilter.All,
                accountFilter = null,
                summary = LedgerSummary(spentSen = 2_670L, incomeSen = 500_000L),
                pendingCount = 1,
                days = listOf(
                    LedgerDayUi(dec20, spentSen = 2_670L, rows = day20Rows),
                    LedgerDayUi(dec19, spentSen = 0L, rows = day19Rows),
                ),
                hideAmounts = false,
            ),
            actions = LedgerActions(),
        )
    }
}

@Preview(widthDp = 384, heightDp = 832, showBackground = true)
@Composable
private fun LedgerScreenEmptyPreview() {
    MoneyTheme {
        LedgerScreen(
            state = LedgerUiState(
                loading = false,
                month = YearMonth.of(2026, 11),
                isCurrentMonth = false,
                filter = LedgerFilter.All,
                accountFilter = null,
                summary = LedgerSummary(),
                pendingCount = 0,
                days = emptyList(),
                hideAmounts = false,
            ),
            actions = LedgerActions(),
        )
    }
}
