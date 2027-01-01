package com.itskxi.money.ui.stats

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.itskxi.money.R
import com.itskxi.money.domain.CategoryKind
import com.itskxi.money.ui.budgets.BudgetStatsCard
import com.itskxi.money.ui.icons.MoneyIcons
import com.itskxi.money.ui.rememberMonthPager
import com.itskxi.money.ui.rememberSame
import com.itskxi.money.ui.theme.LightStrength
import com.itskxi.money.ui.theme.LocalBarRoom
import com.itskxi.money.ui.theme.MoneySize
import com.itskxi.money.ui.theme.MoneyTheme
import com.itskxi.money.ui.theme.blueLight
import com.itskxi.money.ui.theme.dissolveTop
import com.itskxi.money.ui.theme.topPanel
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.flow.filterNotNull

private val MonthYearFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH)

private val HeaderHorizontalPadding = 12.dp
private val MonthArrowTouchSize = 40.dp
private val MonthArrowIconSize = 20.dp
private val CardGap = 10.dp
private val CardModifier = Modifier.padding(bottom = CardGap)

/**
 * The Stats tab (docs/DESIGN.md section 8). Keeps the month switcher fixed at the top above one page per month,
 * turned by a sideways swipe: the category tiles, six months of income and spending, the spending pace, and a footnote.
 * Stateless with respect to persistence; see [StatsRoute].
 *
 * @param state precomputed statistics of the shown month and those beside it, and display flags.
 * @param actions callbacks wired to [StatsViewModel].
 */
@Composable
fun StatsScreen(state: StatsUiState, actions: StatsActions, modifier: Modifier = Modifier) {
    val pager = rememberMonthPager(state.month, onShowMonth = actions.onSelectMonth)
    val month = pager.month
    // Coming back from the entries of a category finds the page where it was.
    val places = rememberSaveable(saver = StatsPlaces.Saver) { StatsPlaces() }

    // Every month opens at the part that was being read, so one card can be compared from month to month.
    LaunchedEffect(pager, places) {
        snapshotFlow { places.at(pager.month).takeUnless { it.isScrollInProgress || !pager.isResting }?.place() }
            .filterNotNull()
            .collect { places.moveOthers(pager.month, it) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .blueLight(LightStrength.Quiet)
            .then(modifier),
    ) {
        StatsMonthSwitcher(
            month = month,
            isCurrentMonth = state.page(month)?.isCurrentMonth ?: state.isCurrentMonth,
            onPreviousMonth = actions.onPreviousMonth,
            onNextMonth = actions.onNextMonth,
            onThisMonth = actions.onThisMonth,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = HeaderHorizontalPadding)
                .padding(top = 8.dp)
                .topPanel()
                .padding(vertical = 4.dp),
        )

        HorizontalPager(
            state = pager.pages,
            // Both neighbours are drawn already, so nothing has to be built while the finger moves.
            beyondViewportPageCount = 1,
            key = { it },
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .dissolveTop(cover = 0.dp, height = 12.dp),
        ) { index ->
            val pageMonth = pager.monthAt(index)
            val needed by remember(pager, index) { derivedStateOf { pager.isNeeded(index) } }
            // Nothing at all while it loads; the empty text would be wrong then.
            rememberSame(if (needed) state.page(pageMonth) else null)?.let { page ->
                StatsPage(
                    page = page,
                    kind = state.kind,
                    selectedCategoryId = state.selectedCategoryId.takeIf { pageMonth == state.month },
                    hideAmounts = state.hideAmounts,
                    listState = places.at(pageMonth),
                    actions = actions,
                )
            }
        }
    }
}

/** Where each month's page is scrolled to. */
private class StatsPlaces(private var last: Pair<Int, Int> = 0 to 0) {
    private val lists = HashMap<YearMonth, LazyListState>()

    fun at(month: YearMonth): LazyListState = lists.getOrPut(month) { LazyListState(last.first, last.second) }

    fun moveOthers(shown: YearMonth, place: Pair<Int, Int>) {
        last = place
        lists.forEach { (month, list) -> if (month != shown && list.place() != place) list.requestScrollToItem(place.first, place.second) }
    }

    companion object {
        val Saver: Saver<StatsPlaces, Any> = listSaver({ listOf(it.last.first, it.last.second) }, { StatsPlaces(it[0] to it[1]) })
    }
}

private fun LazyListState.place(): Pair<Int, Int> = firstVisibleItemIndex to firstVisibleItemScrollOffset

/** One month. Every page has the same items, so a place in one is the same place in the others. */
@Composable
private fun StatsPage(
    page: StatsPageUi,
    kind: CategoryKind,
    selectedCategoryId: String?,
    hideAmounts: Boolean,
    listState: LazyListState,
    actions: StatsActions,
) {
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = MoneySize.PageSide, end = MoneySize.PageSide, top = CardGap, bottom = 16.dp - CardGap + LocalBarRoom.current),
    ) {
        // The gap belongs to each card, so a card that is missing leaves none.
        item(key = "budget") {
            page.budget?.let { budget ->
                BudgetStatsCard(budget = budget, hideAmounts = hideAmounts, onOpen = actions.onOpenBudgets, modifier = CardModifier)
            }
        }
        item(key = "categories") {
            CategoryBreakdownCard(
                kind = kind,
                month = page.month,
                totalSen = page.totalSen(kind),
                categories = page.categories,
                selectedCategoryId = selectedCategoryId,
                hideAmounts = hideAmounts,
                onSetKind = actions.onSetKind,
                onToggleCategory = actions.onToggleCategory,
                onOpenEntries = { actions.onOpenEntries(page.month, it) },
                modifier = CardModifier,
            )
        }
        item(key = "trend") {
            MonthlyTrendCard(
                trend = page.trend,
                selectedMonth = page.month,
                isLatest = page.trendIsLatest,
                hideAmounts = hideAmounts,
                onSelectMonth = actions.onSelectMonth,
                modifier = CardModifier,
            )
        }
        item(key = "pace") {
            page.pace?.let { SpendingPaceCard(pace = it, hideAmounts = hideAmounts, modifier = CardModifier) }
        }
        item(key = "footnote") {
            Text(
                text = stringResource(R.string.stats_footnote),
                style = MoneyTheme.type.rowMeta,
                color = MoneyTheme.colors.inkMuted,
                textAlign = TextAlign.Center,
                modifier = CardModifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
    }
}

@Composable
private fun StatsMonthSwitcher(
    month: YearMonth,
    isCurrentMonth: Boolean,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onThisMonth: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MoneyTheme.colors
    val jumpLabel = stringResource(R.string.stats_this_month_action)

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(
            onClick = onPreviousMonth,
            modifier = Modifier.size(MonthArrowTouchSize),
        ) {
            Icon(
                imageVector = MoneyIcons.ChevronLeft,
                contentDescription = stringResource(R.string.stats_prev_month_cd),
                tint = colors.inkSecondary,
                modifier = Modifier.size(MonthArrowIconSize),
            )
        }

        Box(
            modifier = Modifier
                .defaultMinSize(minHeight = MonthArrowTouchSize)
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
                contentDescription = stringResource(R.string.stats_next_month_cd),
                tint = colors.inkSecondary,
                modifier = Modifier
                    .size(MonthArrowIconSize)
                    .graphicsLayer { scaleX = -1f },
            )
        }
    }
}

@Preview(widthDp = 384, heightDp = 1280, showBackground = true)
@Composable
private fun StatsScreenPreview() {
    val dec = YearMonth.of(2026, 12)

    MoneyTheme {
        StatsScreen(
            state = StatsUiState(
                loading = false,
                summary = StatsMonthUi(dec, spentSen = 160_000L, incomeSen = 510_000L),
                isCurrentMonth = true,
                kind = CategoryKind.EXPENSE,
                categories = listOf(
                    StatsCategoryUi(
                        id = "expense.food",
                        name = "Food & Drinks",
                        iconKey = "food",
                        amountSen = 61_200L,
                        share = 0.3825f,
                        entries = 34,
                        children = listOf(
                            StatsSubcategoryUi("expense.food.meals", "Meals", 34_500L, 0.5637f, 20),
                            StatsSubcategoryUi("expense.food.drinks", "Drinks", 12_400L, 0.2026f, 8),
                            StatsSubcategoryUi("expense.food", null, 14_300L, 0.2337f, 6),
                        ),
                    ),
                    StatsCategoryUi("expense.home", "Home", "home", 38_000L, 0.2375f, 3, emptyList()),
                    StatsCategoryUi("expense.transport", "Transport", "transport", 24_500L, 0.1531f, 14, emptyList()),
                    StatsCategoryUi("expense.bills", "Bills & Subscriptions", "bills", 16_800L, 0.1050f, 5, emptyList()),
                    StatsCategoryUi("expense.shopping", "Shopping", "shopping", 11_200L, 0.0700f, 4, emptyList()),
                    StatsCategoryUi("expense.entertainment", "Entertainment", "entertainment", 7_500L, 0.0469f, 3, emptyList()),
                    StatsCategoryUi("expense.other", "Other", "other", 800L, 0.0050f, 1, emptyList()),
                ),
                selectedCategoryId = null,
                trend = listOf(
                    StatsMonthUi(YearMonth.of(2026, 7), spentSen = 142_000L, incomeSen = 480_000L),
                    StatsMonthUi(YearMonth.of(2026, 8), spentSen = 131_000L, incomeSen = 485_000L),
                    StatsMonthUi(YearMonth.of(2026, 9), spentSen = 158_000L, incomeSen = 480_000L),
                    StatsMonthUi(YearMonth.of(2026, 10), spentSen = 138_000L, incomeSen = 495_000L),
                    StatsMonthUi(YearMonth.of(2026, 11), spentSen = 176_000L, incomeSen = 480_000L),
                    StatsMonthUi(dec, spentSen = 160_000L, incomeSen = 510_000L),
                ),
                pace = StatsPaceUi(dec, 31, List(20) { (it + 1) * 8_000L }, List(31) { (it + 1) * 7_000L }),
                hideAmounts = false,
            ),
            actions = StatsActions(),
        )
    }
}

@Preview(widthDp = 384, heightDp = 832, showBackground = true)
@Composable
private fun StatsScreenEmptyPreview() {
    val jan = YearMonth.of(2027, 1)
    MoneyTheme {
        StatsScreen(
            state = StatsUiState(
                loading = false,
                summary = StatsMonthUi(jan),
                isCurrentMonth = false,
                kind = CategoryKind.EXPENSE,
                categories = emptyList(),
                selectedCategoryId = null,
                trend = (5 downTo 0).map { back -> StatsMonthUi(jan.minusMonths(back.toLong())) },
                hideAmounts = false,
            ),
            actions = StatsActions(),
        )
    }
}
