package com.itskxi.money.ui.stats

import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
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

private val MonthLabelWidth = 32.dp
private val AmountWidth = 72.dp
private val BarHeight = 9.dp
private val MinBarWidth = 3.dp
private val BarLineHeight = 16.dp
private val LegendDotSize = 8.dp
private const val UnselectedBarAlpha = 0.6f

/**
 * Income and spending of six months, newest first, as lying bars with their amounts in whole ringgit. Tapping a month
 * selects it.
 *
 * @param trend six months of totals, oldest first.
 * @param selectedMonth currently active month on the Stats screen.
 * @param isLatest true when the last of them is the current month.
 * @param hideAmounts true when amounts should be masked.
 * @param onSelectMonth called with the tapped month.
 */
@Composable
fun MonthlyTrendCard(
    trend: List<StatsMonthUi>,
    selectedMonth: YearMonth,
    isLatest: Boolean,
    hideAmounts: Boolean,
    onSelectMonth: (YearMonth) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MoneyTheme.colors
    val shape = RoundedCornerShape(MoneyRadius.Card)
    val first = trend.firstOrNull()?.month
    val last = trend.lastOrNull()?.month
    val title = if (first == null || last == null || isLatest) {
        stringResource(R.string.stats_trend_title_last)
    } else {
        val start = if (first.year == last.year) MonthShortFormatter else MonthYearShortFormatter
        stringResource(R.string.stats_trend_title_range, first.format(start), last.format(MonthYearShortFormatter))
    }
    val chartDescription = stringResource(R.string.stats_trend_chart_cd)

    val maxSen = trend.maxOfOrNull { maxOf(it.spentSen, it.incomeSen) } ?: 0L

    Column(
        modifier = modifier
            .fillMaxWidth()
            .shadow(
                elevation = 1.dp,
                shape = shape,
                ambientColor = colors.shade.copy(alpha = 0.06f),
                spotColor = colors.shade.copy(alpha = 0.06f),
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
                    color = colors.bgAccentTint,
                    label = stringResource(R.string.stats_trend_legend_income),
                )
                LegendEntry(
                    color = colors.accent,
                    label = stringResource(R.string.stats_trend_legend_spent),
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        Column(Modifier.fillMaxWidth().semantics { contentDescription = chartDescription }) {
            trend.asReversed().forEach { item ->
                key(item.month) {
                    MonthRow(
                        item = item,
                        maxSen = maxSen,
                        isSelected = item.month == selectedMonth,
                        hideAmounts = hideAmounts,
                        onClick = { onSelectMonth(item.month) },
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
private fun MonthRow(item: StatsMonthUi, maxSen: Long, isSelected: Boolean, hideAmounts: Boolean, onClick: () -> Unit) {
    val colors = MoneyTheme.colors
    val barAlpha = if (isSelected) 1f else UnselectedBarAlpha
    val description = stringResource(
        R.string.stats_trend_bar_cd,
        item.month.format(MonthYearFullFormatter),
        formatMoney(item.spentSen, hide = hideAmounts),
        formatMoney(item.incomeSen, hide = hideAmounts),
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(if (isSelected) colors.bgAccentSoft.copy(alpha = 0.6f) else Color.Transparent)
            .clearAndSetSemantics {
                role = Role.Button
                selected = isSelected
                contentDescription = description
                onClick { onClick(); true }
            }
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = item.month.format(MonthShortFormatter),
            style = MoneyTheme.type.rowMeta.copy(fontSize = 12.sp, fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium),
            color = if (isSelected) colors.accentInk else colors.inkSecondary,
            maxLines = 1,
            modifier = Modifier.width(MonthLabelWidth),
        )
        Column(Modifier.weight(1f)) {
            MonthBar(item.incomeSen, maxSen, colors.bgAccentTint.copy(alpha = barAlpha), hideAmounts)
            MonthBar(item.spentSen, maxSen, colors.accent.copy(alpha = barAlpha), hideAmounts)
        }
    }
}

@Composable
private fun MonthBar(sen: Long, maxSen: Long, color: Color, hideAmounts: Boolean) {
    val fraction by animateFloatAsState(
        targetValue = if (maxSen <= 0L) 0f else (sen.toDouble() / maxSen).toFloat(),
        animationSpec = tween(MoneyMotion.MEDIUM_MILLIS, easing = MoneyMotion.Decelerate),
        label = "monthBar",
    )
    Row(Modifier.fillMaxWidth().height(BarLineHeight), verticalAlignment = Alignment.CenterVertically) {
        Spacer(
            Modifier
                .weight(1f)
                .height(BarHeight)
                .drawBehind {
                    if (fraction > 0f) {
                        val width = (size.width * fraction).coerceAtLeast(MinBarWidth.toPx())
                        drawRoundRect(color, size = Size(width, size.height), cornerRadius = CornerRadius(4.dp.toPx()))
                    }
                },
        )
        Text(
            text = wholeMoney(sen, hideAmounts),
            style = MoneyTheme.type.rowAmount.copy(fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, lineHeight = 14.sp),
            color = MoneyTheme.colors.inkPrimary,
            textAlign = TextAlign.End,
            maxLines = 1,
            modifier = Modifier.width(AmountWidth),
        )
    }
}

/** An amount to the nearest ringgit, "RM 4,800", where the sen would only be noise. */
internal fun wholeMoney(sen: Long, hide: Boolean = false): String =
    formatMoney(Math.floorDiv(sen + 50, 100L) * 100, hide = hide).removeSuffix(".00")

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
            isLatest = true,
            hideAmounts = false,
            onSelectMonth = {},
        )
    }
}
