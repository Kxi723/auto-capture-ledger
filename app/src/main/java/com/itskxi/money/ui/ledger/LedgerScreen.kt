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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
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
import androidx.compose.ui.unit.sp
import com.itskxi.money.R
import com.itskxi.money.domain.Currencies
import com.itskxi.money.domain.EntrySource
import com.itskxi.money.domain.TransactionStatus
import com.itskxi.money.domain.TransactionType
import com.itskxi.money.ui.formatMoney
import com.itskxi.money.ui.rememberMonthPager
import com.itskxi.money.ui.rememberSame
import com.itskxi.money.ui.theme.MoneySize
import com.itskxi.money.ui.theme.MoneyTheme
import com.itskxi.money.ui.turnsPages
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

private val MonthNameFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("MMMM", Locale.ENGLISH)
private val DayHeaderFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE, d MMM", Locale.ENGLISH)

/** The groove between two days. */
private val DayGap = 8.dp
private val DayHeaderHorizontalPadding = 14.dp
private val ListBottomPadding = 16.dp

/**
 * The Ledger tab (docs/DESIGN.md section 5). Shows a fixed header with month switcher,
 * pull-down calendar and summary strip above a day-grouped scrollable list.
 * Stateless with respect to persistence; see [LedgerRoute].
 *
 * @param state current month, filters, totals, grouped days and display flags.
 * @param actions callbacks wired to the ViewModel and navigation.
 */
@Composable
fun LedgerScreen(state: LedgerUiState, actions: LedgerActions, modifier: Modifier = Modifier) {
    val colors = MoneyTheme.colors
    var selectedEntryId by remember { mutableStateOf<String?>(null) }

    val today = remember { LocalDate.now() }
    val summaryCurrency = state.accountFilter?.currency ?: Currencies.home

    val pager = rememberMonthPager(state.month, onShowMonth = actions.onShowMonth)
    val month = pager.month
    val page = state.page(month)
    val selectedDay = state.selectedDay.takeIf { month == state.month }
    val calendar = rememberLedgerCalendarState(pager.listOf(month, selectedDay))
    SideEffect { calendar.locked = selectedDay != null }
    // While it is closed, the calendar can wait for the pages to come to rest.
    val calendarShows by remember(calendar) { derivedStateOf { calendar.progress > 0f } }
    val calendarPage = rememberSame(if (calendarShows) page else state.page(state.month))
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
            month = month,
            isCurrentMonth = page?.isCurrentMonth ?: state.isCurrentMonth,
            accountFilter = state.accountFilter,
            categoryFilter = state.categoryFilter,
            summary = page?.summary ?: LedgerSummary(),
            hideAmounts = state.hideAmounts,
            actions = actions,
            modifier = Modifier.onSizeChanged { calendar.headerHeightPx = it.height },
            // The open calendar marks the day itself.
            selectedDay = selectedDay.takeUnless { calendar.isOpen },
            calendar = {
                LedgerCalendar(
                    calendar = calendarPage?.calendar ?: LedgerCalendarUi(),
                    selectedDay = state.selectedDay.takeIf { calendarPage?.month == state.month },
                    hideAmounts = state.hideAmounts,
                    onSelectDay = actions.onSelectDay,
                    modifier = with(calendar) { Modifier.turnsPages(pager).calendarReveal() },
                )
                LedgerCalendarHandle(
                    open = calendar.isOpen,
                    showHint = state.showCalendarHint,
                    onToggle = calendar::toggle,
                )
            },
        )

        HorizontalPager(
            state = pager.pages,
            // Both neighbours are drawn already, so nothing has to be built while the finger moves.
            beyondViewportPageCount = 1,
            key = { it },
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(colors.bgSurface),
        ) { index ->
            val pageMonth = pager.monthAt(index)
            val pageDay = state.selectedDay.takeIf { pageMonth == state.month }
            val needed by remember(pager, index) { derivedStateOf { pager.isNeeded(index) } }
            // Nothing at all while it loads; the empty text would be wrong then.
            rememberSame(if (needed) state.page(pageMonth) else null)?.let { shown ->
                LedgerPage(
                    page = shown,
                    listState = pager.listOf(pageMonth, pageDay),
                    filtered = state.accountFilter != null || state.categoryFilter != null,
                    day = pageDay,
                    today = today,
                    currency = summaryCurrency,
                    hideAmounts = state.hideAmounts,
                    onRowClick = { row -> selectedEntryId = row.id },
                )
            }
        }
    }

    val selectedRow = selectedEntryId?.let { id ->
        page?.days.orEmpty().asSequence().flatMap { it.rows.asSequence() }.firstOrNull { it.id == id }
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
            onChangeRule = { actions.onChangeRule(selectedRow.id) },
        )
    }
}

/** The entries of one month, or a line saying there are none. */
@Composable
private fun LedgerPage(
    page: LedgerPageUi,
    listState: LazyListState,
    filtered: Boolean,
    day: LocalDate?,
    today: LocalDate,
    currency: String,
    hideAmounts: Boolean,
    onRowClick: (LedgerRowUi) -> Unit,
) {
    val daySections = remember(page.days) { page.days.map { day -> day to segmentDayRows(day.rows) } }
    if (daySections.isEmpty()) {
        Box(Modifier.fillMaxSize().padding(horizontal = 24.dp), contentAlignment = Alignment.Center) {
            Text(
                text = when {
                    day != null -> stringResource(R.string.ledger_empty_day, day.format(DayHeaderFormatter))
                    filtered -> stringResource(R.string.ledger_empty_filtered)
                    else -> stringResource(R.string.ledger_empty_month, page.month.format(MonthNameFormatter))
                },
                style = MoneyTheme.type.rowTitle.copy(fontWeight = FontWeight.Normal),
                color = MoneyTheme.colors.inkMuted,
                textAlign = TextAlign.Center,
            )
        }
    } else {
        LedgerList(listState, daySections, today, currency, hideAmounts, onRowClick, Modifier.fillMaxSize())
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
        daySections.forEachIndexed { index, (day, segments) ->
            stickyHeader(key = "day-${day.date}") {
                DayStickyHeader(
                    date = day.date,
                    today = today,
                    spentSen = if (day.repeatsItsOnlyRow) 0L else day.spentSen,
                    currency = currency,
                    hideAmounts = hideAmounts,
                )
            }
            itemsIndexed(
                items = segments,
                key = { _, segment -> segment.key },
            ) { at, segment ->
                LedgerSegmentItem(
                    segment = segment,
                    lastOfDay = at == segments.lastIndex,
                    hideAmounts = hideAmounts,
                    onRowClick = onRowClick,
                )
            }
            if (index < daySections.lastIndex) {
                item(key = "gap-${day.date}", contentType = "gap") { DayGroove() }
            }
        }
    }
}

/**
 * Lies between two days, so that each is a block of its own. A line alone gets lost there, because the cards behind
 * the rows end in a straight edge too.
 */
@Composable
private fun DayGroove() {
    val colors = MoneyTheme.colors
    Column(Modifier.fillMaxWidth().height(DayGap).background(colors.bgStage), Arrangement.SpaceBetween) {
        HorizontalDivider(thickness = 1.dp, color = colors.borderHairline)
        HorizontalDivider(thickness = 1.dp, color = colors.borderHairline)
    }
}

/** The date belongs to the rows below it: the same surface and no line between. */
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
            .background(colors.bgSurface),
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
                style = MoneyTheme.type.dayHeader.copy(fontSize = 12.5.sp, fontWeight = FontWeight.Bold),
                color = colors.inkPrimary,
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
