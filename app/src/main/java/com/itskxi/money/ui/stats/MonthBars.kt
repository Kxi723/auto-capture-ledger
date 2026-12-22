package com.itskxi.money.ui.stats

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itskxi.money.R
import com.itskxi.money.ui.formatMoney
import com.itskxi.money.ui.theme.MoneyMotion
import com.itskxi.money.ui.theme.MoneyRadius
import com.itskxi.money.ui.theme.MoneyTheme
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

private val MonthShortFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM", Locale.ENGLISH)
private val MonthYearShortFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM yyyy", Locale.ENGLISH)
private val MonthYearFullFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH)

private val BarChartHeight = 110.dp
private val MinBarHeight = 3.dp
private val BarWidth = 11.dp
private val BarPairGap = 3.dp
private val BarShape = RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp, bottomStart = 2.dp, bottomEnd = 2.dp)
private val LegendDotSize = 8.dp
private const val UnselectedBarAlpha = 0.55f

private data class MonthBarHeights(
    val spentHeight: Dp,
    val incomeHeight: Dp,
)

/**
 * Six-month trend card showing side-by-side spending and income bars for each month. Tapping a
 * month column selects that month.
 *
 * @param trend six months of totals, oldest first.
 * @param selectedMonth currently active month on the Stats screen.
 * @param isCurrentMonth true when [selectedMonth] is the current calendar month.
 * @param hideAmounts true when amounts in accessibility descriptions should be masked.
 * @param onSelectMonth called with the tapped month.
 */
@Composable
fun MonthlyTrendCard(
    trend: List<StatsMonthUi>,
    selectedMonth: YearMonth,
    isCurrentMonth: Boolean,
    hideAmounts: Boolean,
    onSelectMonth: (YearMonth) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MoneyTheme.colors
    val shape = RoundedCornerShape(MoneyRadius.Card)
    val lastTrendMonth = trend.lastOrNull()?.month
    val title = if (lastTrendMonth == null || isCurrentMonth || lastTrendMonth != selectedMonth) {
        stringResource(R.string.stats_trend_title_last)
    } else {
        stringResource(R.string.stats_trend_title_to, lastTrendMonth.format(MonthYearShortFormatter))
    }
    val chartDescription = stringResource(R.string.stats_trend_chart_cd)

    val heights = remember(trend) {
        val maxSen = trend.maxOfOrNull { maxOf(it.spentSen, it.incomeSen) } ?: 0L
        trend.map { item ->
            MonthBarHeights(
                spentHeight = barHeightDp(item.spentSen, maxSen),
                incomeHeight = barHeightDp(item.incomeSen, maxSen),
            )
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .shadow(
                elevation = 1.dp,
                shape = shape,
                ambientColor = colors.inkPrimary.copy(alpha = 0.06f),
                spotColor = colors.inkPrimary.copy(alpha = 0.06f),
            )
            .clip(shape)
            .background(colors.bgSurface)
            .border(1.dp, colors.borderHairline, shape)
            .padding(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                style = MoneyTheme.type.rowTitle.copy(
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    lineHeight = 18.sp,
                ),
                color = colors.inkPrimary,
                maxLines = 1,
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                LegendEntry(
                    color = colors.accent,
                    label = stringResource(R.string.stats_trend_legend_spent),
                )
                LegendEntry(
                    color = colors.bgAccentTint,
                    label = stringResource(R.string.stats_trend_legend_income),
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .semantics { contentDescription = chartDescription },
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Bottom,
            ) {
                trend.forEachIndexed { index, item ->
                    val isSelected = item.month == selectedMonth
                    val barHeights = heights[index]
                    MonthBarColumn(
                        item = item,
                        targetSpentHeight = barHeights.spentHeight,
                        targetIncomeHeight = barHeights.incomeHeight,
                        isSelected = isSelected,
                        hideAmounts = hideAmounts,
                        onClick = { onSelectMonth(item.month) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun LegendEntry(
    color: Color,
    label: String,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(
            modifier = Modifier
                .size(LegendDotSize)
                .clip(RoundedCornerShape(2.5.dp))
                .background(color),
        )
        Text(
            text = label,
            style = MoneyTheme.type.rowMeta,
            color = MoneyTheme.colors.inkMuted,
            maxLines = 1,
        )
    }
}

@Composable
private fun MonthBarColumn(
    item: StatsMonthUi,
    targetSpentHeight: Dp,
    targetIncomeHeight: Dp,
    isSelected: Boolean,
    hideAmounts: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MoneyTheme.colors
    val alpha = if (isSelected) 1f else UnselectedBarAlpha
    val spentHeight by animateDpAsState(
        targetValue = targetSpentHeight,
        animationSpec = tween(MoneyMotion.MEDIUM_MILLIS, easing = MoneyMotion.Decelerate),
        label = "spentBarHeight",
    )
    val incomeHeight by animateDpAsState(
        targetValue = targetIncomeHeight,
        animationSpec = tween(MoneyMotion.MEDIUM_MILLIS, easing = MoneyMotion.Decelerate),
        label = "incomeBarHeight",
    )
    val columnDescription = stringResource(
        R.string.stats_trend_bar_cd,
        item.month.format(MonthYearFullFormatter),
        formatMoney(item.spentSen, hide = hideAmounts),
        formatMoney(item.incomeSen, hide = hideAmounts),
    )

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .semantics(mergeDescendants = true) {
                selected = isSelected
                contentDescription = columnDescription
            }
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(BarChartHeight),
            contentAlignment = Alignment.BottomCenter,
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(BarPairGap),
                verticalAlignment = Alignment.Bottom,
            ) {
                Box(
                    modifier = Modifier
                        .width(BarWidth)
                        .height(spentHeight)
                        .clip(BarShape)
                        .background(colors.accent.copy(alpha = alpha)),
                )
                Box(
                    modifier = Modifier
                        .width(BarWidth)
                        .height(incomeHeight)
                        .clip(BarShape)
                        .background(colors.bgAccentTint.copy(alpha = alpha)),
                )
            }
        }

        HorizontalDivider(thickness = 1.dp, color = colors.borderHairline)

        Spacer(Modifier.height(6.dp))

        Text(
            text = item.month.format(MonthShortFormatter),
            style = MoneyTheme.type.rowMeta.copy(
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
            ),
            color = if (isSelected) colors.accentInk else colors.inkMuted,
            maxLines = 1,
        )
    }
}

private fun barHeightDp(amountSen: Long, maxSen: Long): Dp {
    if (amountSen <= 0L || maxSen <= 0L) return 0.dp
    val ratio = (amountSen.toDouble() / maxSen.toDouble()).toFloat().coerceIn(0f, 1f)
    return (BarChartHeight.value * ratio).dp.coerceAtLeast(MinBarHeight)
}

@Preview(widthDp = 352, showBackground = true)
@Composable
private fun MonthlyTrendCardPreview() {
    val sampleTrend = listOf(
        StatsMonthUi(YearMonth.of(2026, 7), spentSen = 142_000L, incomeSen = 480_000L),
        StatsMonthUi(YearMonth.of(2026, 8), spentSen = 131_000L, incomeSen = 485_000L),
        StatsMonthUi(YearMonth.of(2026, 9), spentSen = 158_000L, incomeSen = 480_000L),
        StatsMonthUi(YearMonth.of(2026, 10), spentSen = 138_000L, incomeSen = 495_000L),
        StatsMonthUi(YearMonth.of(2026, 11), spentSen = 176_000L, incomeSen = 480_000L),
        StatsMonthUi(YearMonth.of(2026, 12), spentSen = 160_000L, incomeSen = 510_000L),
    )

    MoneyTheme {
        MonthlyTrendCard(
            trend = sampleTrend,
            selectedMonth = YearMonth.of(2026, 12),
            isCurrentMonth = true,
            hideAmounts = false,
            onSelectMonth = {},
        )
    }
}
