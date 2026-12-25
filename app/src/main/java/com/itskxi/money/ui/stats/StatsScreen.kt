package com.itskxi.money.ui.stats

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itskxi.money.R
import com.itskxi.money.domain.CategoryKind
import com.itskxi.money.ui.formatMoney
import com.itskxi.money.ui.budgets.BudgetStatsCard
import com.itskxi.money.ui.icons.MoneyIcons
import com.itskxi.money.ui.theme.MoneyRadius
import com.itskxi.money.ui.theme.MoneyTheme
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

private val MonthYearFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH)

private val HeaderHorizontalPadding = 12.dp
private val MonthArrowTouchSize = 40.dp
private val MonthArrowIconSize = 20.dp

/**
 * The Stats tab (docs/DESIGN.md section 8). Keeps the month switcher fixed at the top above a
 * scrollable column containing the monthly summary strip, category breakdown ring and ranking,
 * six-month spending/income bars, account balance trend line, and footnote.
 * Stateless with respect to persistence; see [StatsRoute].
 *
 * @param state precomputed statistics, trend, balance points and display flags.
 * @param actions callbacks wired to [StatsViewModel].
 */
@Composable
fun StatsScreen(state: StatsUiState, actions: StatsActions, modifier: Modifier = Modifier) {
    val colors = MoneyTheme.colors

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.bgCanvas),
    ) {
        StatsMonthSwitcher(
            month = state.month,
            isCurrentMonth = state.isCurrentMonth,
            onPreviousMonth = actions.onPreviousMonth,
            onNextMonth = actions.onNextMonth,
            onThisMonth = actions.onThisMonth,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = HeaderHorizontalPadding, vertical = 4.dp),
        )

        if (state.loading) {
            Spacer(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item(key = "summary") {
                    StatsSummaryStrip(
                        summary = state.summary,
                        hideAmounts = state.hideAmounts,
                    )
                }

                state.budget?.let { budget ->
                    item(key = "budget") {
                        BudgetStatsCard(budget = budget, hideAmounts = state.hideAmounts, onOpen = actions.onOpenBudgets)
                    }
                }

                item(key = "categories") {
                    CategoryBreakdownCard(
                        kind = state.kind,
                        month = state.month,
                        totalSen = state.totalSen,
                        categories = state.categories,
                        selectedCategoryId = state.selectedCategoryId,
                        hideAmounts = state.hideAmounts,
                        onSetKind = actions.onSetKind,
                        onToggleCategory = actions.onToggleCategory,
                    )
                }

                item(key = "trend") {
                    MonthlyTrendCard(
                        trend = state.trend,
                        selectedMonth = state.month,
                        isCurrentMonth = state.isCurrentMonth,
                        hideAmounts = state.hideAmounts,
                        onSelectMonth = actions.onSelectMonth,
                    )
                }

                item(key = "balance") {
                    BalanceTrendCard(
                        accounts = state.accounts,
                        balanceAccountId = state.balanceAccountId,
                        balance = state.balance,
                        currency = state.balanceCurrency,
                        hideAmounts = state.hideAmounts,
                        onSetBalanceAccount = actions.onSetBalanceAccount,
                    )
                }

                item(key = "footnote") {
                    Text(
                        text = stringResource(R.string.stats_footnote),
                        style = MoneyTheme.type.rowMeta,
                        color = colors.inkMuted,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }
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

@Composable
private fun StatsSummaryStrip(
    summary: StatsMonthUi,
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
        StatsSummaryCell(
            label = stringResource(R.string.stats_summary_spent),
            value = formatMoney(summary.spentSen, hide = hideAmounts),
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
        StatsSummaryCell(
            label = stringResource(R.string.stats_summary_income),
            value = formatMoney(summary.incomeSen, hide = hideAmounts),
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
        StatsSummaryCell(
            label = stringResource(R.string.stats_summary_net),
            value = formatMoney(summary.netSen, hide = hideAmounts),
            valueColor = colors.inkPrimary,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun StatsSummaryCell(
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

@Preview(widthDp = 384, heightDp = 1280, showBackground = true)
@Composable
private fun StatsScreenPreview() {
    val dec = YearMonth.of(2026, 12)
    val start = LocalDate.of(2026, 7, 1)
    var running = 420_000L
    val balancePoints = List(173) { day ->
        val date = start.plusDays(day.toLong())
        running += when {
            date.dayOfMonth == 25 -> 480_000L
            date.dayOfMonth == 1 -> -120_000L
            else -> -10_500L
        }
        StatsBalancePoint(date, running)
    }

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
                accounts = listOf(
                    StatsAccountUi("acc-savings", "Savings"),
                    StatsAccountUi("acc-ewallet", "E-wallet"),
                ),
                balanceAccountId = null,
                balance = balancePoints,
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
                accounts = listOf(
                    StatsAccountUi("acc-savings", "Savings"),
                    StatsAccountUi("acc-ewallet", "E-wallet"),
                ),
                balanceAccountId = null,
                balance = emptyList(),
                hideAmounts = false,
            ),
            actions = StatsActions(),
        )
    }
}
