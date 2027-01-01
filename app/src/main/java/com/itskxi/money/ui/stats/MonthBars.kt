package com.itskxi.money.ui.stats

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itskxi.money.R
import com.itskxi.money.ui.formatMoney
import com.itskxi.money.ui.theme.MoneyMotion
import com.itskxi.money.ui.theme.MoneyRadius
import com.itskxi.money.ui.theme.MoneyTheme
import com.itskxi.money.ui.theme.panel
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

private val MonthShortFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM", Locale.ENGLISH)
private val MonthYearShortFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM yyyy", Locale.ENGLISH)
private val MonthYearFullFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH)

private val BlocksHeight = 94.dp
private val BlockMinHeight = 4.dp
private val BlockGap = 8.dp

/**
 * The spending of six months as glass blocks side by side on one floor, with short amounts. What the shown month spent
 * and earned stands beside the title. Tapping a month selects it.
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

    val maxSen = trend.maxOfOrNull { it.spentSen } ?: 0L
    val shown = trend.firstOrNull { it.month == selectedMonth }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .panel(shape)
            .padding(14.dp),
    ) {
        // With large letters the amounts go on a line of their own.
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            itemVerticalAlignment = Alignment.CenterVertically,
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

            if (shown != null) Text(
                text = stringResource(R.string.stats_trend_out_in, wholeMoney(shown.spentSen, hideAmounts), wholeMoney(shown.incomeSen, hideAmounts)),
                style = MoneyTheme.type.rowMeta.copy(fontSize = 12.sp),
                color = colors.inkSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Spacer(Modifier.height(14.dp))

        Row(
            Modifier.fillMaxWidth().semantics { contentDescription = chartDescription },
            verticalAlignment = Alignment.Bottom,
        ) {
            trend.forEach { item ->
                key(item.month) {
                    MonthBlock(
                        item = item,
                        maxSen = maxSen,
                        isSelected = item.month == selectedMonth,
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
private fun MonthBlock(item: StatsMonthUi, maxSen: Long, isSelected: Boolean, hideAmounts: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val colors = MoneyTheme.colors
    val description = stringResource(
        R.string.stats_trend_bar_cd,
        item.month.format(MonthYearFullFormatter),
        formatMoney(item.spentSen, hide = hideAmounts),
        formatMoney(item.incomeSen, hide = hideAmounts),
    )
    val fraction = animateFloatAsState(
        targetValue = if (maxSen <= 0L) 0f else (item.spentSen.toDouble() / maxSen).toFloat().coerceIn(0f, 1f),
        animationSpec = tween(MoneyMotion.MEDIUM_MILLIS, easing = MoneyMotion.Decelerate),
        label = "monthBlock",
    )
    Column(
        modifier
            .selectable(isSelected, remember { MutableInteractionSource() }, indication = null, role = Role.Button, onClick = onClick)
            .clearAndSetSemantics { contentDescription = description }
            // The gaps belong to the blocks, so they can be tapped too.
            .padding(horizontal = BlockGap / 2),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val letters = with(LocalDensity.current) { 14.sp.toDp() }
        Column(Modifier.fillMaxWidth().height(BlocksHeight + 6.dp + letters), Arrangement.Bottom, Alignment.CenterHorizontally) {
            Text(
                text = if (hideAmounts) "***" else shortAmount(item.spentSen),
                style = MoneyTheme.type.rowAmount.copy(fontSize = 11.5.sp, fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold, lineHeight = 14.sp),
                color = if (isSelected) colors.inkPrimary else colors.inkSecondary,
                autoSize = TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = 11.5.sp, stepSize = 0.5.sp),
                maxLines = 1,
                softWrap = false,
            )
            Spacer(Modifier.height(6.dp))
            Spacer(
                Modifier
                    .fillMaxWidth()
                    .layout { measurable, constraints ->
                        val height = (BlocksHeight * fraction.value).coerceAtLeast(BlockMinHeight).roundToPx()
                        val block = measurable.measure(constraints.copy(minHeight = height, maxHeight = height))
                        layout(block.width, height) { block.place(0, 0) }
                    }
                    .glassTile(if (isSelected) colors.tiles[0] else colors.monthBlock, depth = if (isSelected) 3.dp else 2.dp, corner = 8.dp),
            )
        }
        Text(
            text = item.month.format(MonthShortFormatter),
            style = MoneyTheme.type.rowMeta.copy(fontSize = 12.sp, fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium),
            color = if (isSelected) colors.accentInk else colors.inkSecondary,
            autoSize = TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = 12.sp, stepSize = 0.5.sp),
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(top = 8.dp, bottom = 4.dp),
        )
    }
}

/** An amount that fits over a narrow block: "850", "1.6k", "12k", "1.2M". */
internal fun shortAmount(sen: Long): String {
    val units = Math.floorDiv(sen + 50, 100L)
    fun tenths(of: Long): String {
        val t = (units * 10 + of / 2) / of
        return if (t >= 100 || t % 10 == 0L) "${(units + of / 2) / of}" else "${t / 10}.${t % 10}"
    }
    return when {
        units < 1_000 -> "$units"
        units < 999_500 -> tenths(1_000) + "k"
        else -> tenths(1_000_000) + "M"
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
