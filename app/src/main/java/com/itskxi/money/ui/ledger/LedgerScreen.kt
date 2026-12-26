package com.itskxi.money.ui.ledger

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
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
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Shadow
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
import com.itskxi.money.ui.theme.MoneyMotion
import com.itskxi.money.ui.theme.MoneySize
import com.itskxi.money.ui.theme.MoneyTheme
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

private val MonthNameFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("MMMM", Locale.ENGLISH)
private val DayHeaderFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE, d MMM", Locale.ENGLISH)

private const val RING_TURN_MILLIS = 2_400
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

    val today = remember { LocalDate.now() }
    val summaryCurrency = state.accountFilter?.currency ?: "MYR"

    val pager = rememberLedgerPager(state.month, onShowMonth = actions.onShowMonth)
    val month = pager.month
    val page = state.page(month)
    val selectedDay = state.selectedDay.takeIf { month == state.month }
    val pendingShownCount = remember(page) { page?.days.orEmpty().sumOf { day -> day.rows.count { it.isPending } } }
    val calendar = rememberLedgerCalendarState(pager.listOf(month, selectedDay))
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
            summary = page?.summary ?: LedgerSummary(),
            filter = state.filter,
            pendingCount = page?.pendingCount ?: 0,
            pendingShownCount = pendingShownCount,
            hideAmounts = state.hideAmounts,
            actions = actions,
            modifier = Modifier.onSizeChanged { calendar.headerHeightPx = it.height },
            selectedDay = selectedDay,
            calendar = {
                LedgerCalendar(
                    calendar = calendarPage?.calendar ?: LedgerCalendarUi(),
                    selectedDay = state.selectedDay.takeIf { calendarPage?.month == state.month },
                    hideAmounts = state.hideAmounts,
                    onSelectDay = { day ->
                        actions.onSelectDay(day)
                        calendar.close()
                    },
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
                    filtered = state.filter != LedgerFilter.All || state.accountFilter != null || pageDay != null,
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
        )
    }
}

/** The earlier of two equal values, so what is drawn from it is not drawn again after an unrelated change. */
@Composable
private fun <T> rememberSame(value: T): T {
    val kept = remember { arrayOf<Any?>(value) }
    if (kept[0] != value) kept[0] = value
    @Suppress("UNCHECKED_CAST")
    return kept[0] as T
}

/** The entries of one month, or a line saying there are none. */
@Composable
private fun LedgerPage(
    page: LedgerPageUi,
    listState: LazyListState,
    filtered: Boolean,
    today: LocalDate,
    currency: String,
    hideAmounts: Boolean,
    onRowClick: (LedgerRowUi) -> Unit,
) {
    val daySections = remember(page.days) { page.days.map { day -> day to segmentDayRows(day.rows) } }
    if (daySections.isEmpty()) {
        Box(Modifier.fillMaxSize().padding(horizontal = 24.dp), contentAlignment = Alignment.Center) {
            Text(
                text = if (filtered) {
                    stringResource(R.string.ledger_empty_filtered)
                } else {
                    stringResource(R.string.ledger_empty_month, page.month.format(MonthNameFormatter))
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
    // The ring of what is pending turns once when the page appears, then rests, so nothing keeps drawing.
    val ringTurn = remember { Animatable(0f) }
    LaunchedEffect(ringTurn) { ringTurn.animateTo(1f, tween(RING_TURN_MILLIS, easing = MoneyMotion.Decelerate)) }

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
                    first = index == 0,
                    below = segments.firstOrNull(),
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
                    ringTurn = { ringTurn.value },
                    hideAmounts = hideAmounts,
                    onRowClick = onRowClick,
                )
            }
        }
    }
}

/** The date belongs to the rows below it: the same surface and no line between, only one above, against the day before. */
@Composable
private fun DayStickyHeader(
    date: LocalDate,
    today: LocalDate,
    spentSen: Long,
    first: Boolean,
    below: LedgerSegment?,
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
        if (!first) HorizontalDivider(thickness = 1.dp, color = colors.borderHairline)
        Box {
            CardsAbove(below, MoneySize.DayHeader, Modifier.matchParentSize())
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
                    // The glow keeps it readable over a card photo.
                    style = MoneyTheme.type.dayHeader.copy(shadow = Shadow(colors.bgSurface, Offset.Zero, blurRadius = 8f)),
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
