package com.itskxi.money.ui.ledger

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.itskxi.money.R
import com.itskxi.money.ui.formatMoney
import com.itskxi.money.ui.theme.MoneyMotion
import com.itskxi.money.ui.theme.MoneyRadius
import com.itskxi.money.ui.theme.MoneySize
import com.itskxi.money.ui.theme.MoneyTheme
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

private val CellDateFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMMM", Locale.ENGLISH)

private val CellGap = 3.dp
private val CellShape = RoundedCornerShape(11.dp)
private val CellBorderWidth = 1.5.dp
private val PendingDotSize = 6.5.dp
private val PendingDotRingWidth = 1.5.dp
private val PendingDotOuterSize = PendingDotSize + PendingDotRingWidth * 2
private val PendingDotInset = 3.5.dp
private val LegendSwatchSize = 11.dp
private val LegendSwatchShape = RoundedCornerShape(3.dp)
private val LegendPendingDotSize = 7.dp
private val HandleHeight = 18.dp
private val HandlePillClosedWidth = 30.dp
private val HandlePillOpenWidth = 36.dp
private val HandlePillHeight = 3.5.dp

private const val AmountAlpha = 0.88f

private val WeekdayStringRes = intArrayOf(
    R.string.ledger_cal_sun,
    R.string.ledger_cal_mon,
    R.string.ledger_cal_tue,
    R.string.ledger_cal_wed,
    R.string.ledger_cal_thu,
    R.string.ledger_cal_fri,
    R.string.ledger_cal_sat,
)

@Immutable
private data class PreparedCalendarCell(
    val date: LocalDate,
    val dayLabel: String,
    val amountLabel: String,
    val heat: Int,
    val hasPending: Boolean,
    val isToday: Boolean,
    val contentDescription: String,
)

@Immutable
private data class PreparedCalendar(
    val weeks: List<List<PreparedCalendarCell?>>,
    val hasAnyPending: Boolean,
)

/**
 * Pull-down monthly heat-map calendar for the Ledger header (docs/DESIGN.md section 5).
 * Shows a Sunday-to-Saturday grid where each day displays its date, compact spending total,
 * heat tint, today/selected outline, and optional pending dot, followed by a compact legend.
 *
 * @param calendar precomputed month layout and per-day spending/heat data.
 * @param selectedDay currently filtered day of the month, or null when showing the full month.
 * @param hideAmounts true when amounts should be hidden from cells and accessibility text.
 * @param onSelectDay called when the user taps a day cell.
 * @param modifier applied first to the outer container so reveal clipping includes outer padding.
 */
@Composable
fun LedgerCalendar(
    calendar: LedgerCalendarUi,
    selectedDay: LocalDate?,
    hideAmounts: Boolean,
    onSelectDay: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MoneyTheme.colors
    val resources = LocalResources.current
    val cardShape = remember { RoundedCornerShape(MoneyRadius.Tile) }

    val prepared = remember(calendar, hideAmounts, resources) {
        val blanks = calendar.leadingBlanks.coerceIn(0, 6)
        var anyPending = false
        val cells = ArrayList<PreparedCalendarCell?>(blanks + calendar.days.size + 6)
        repeat(blanks) { cells.add(null) }
        for (day in calendar.days) {
            if (day.hasPending) anyPending = true
            val dateText = day.date.format(CellDateFormatter)
            val baseDescription = when {
                hideAmounts -> dateText
                day.spentSen > 0L -> resources.getString(
                    R.string.ledger_cal_day_spent,
                    dateText,
                    formatMoney(day.spentSen),
                )
                else -> resources.getString(R.string.ledger_cal_day_no_spending, dateText)
            }
            val fullDescription = if (day.hasPending) {
                resources.getString(R.string.ledger_cal_day_pending, baseDescription)
            } else {
                baseDescription
            }
            cells.add(
                PreparedCalendarCell(
                    date = day.date,
                    dayLabel = day.date.dayOfMonth.toString(),
                    amountLabel = calendarAmountText(day.spentSen, hide = hideAmounts),
                    heat = day.heat,
                    hasPending = day.hasPending,
                    isToday = day.isToday,
                    contentDescription = fullDescription,
                ),
            )
        }
        val remainder = cells.size % 7
        if (remainder != 0) repeat(7 - remainder) { cells.add(null) }
        PreparedCalendar(weeks = cells.chunked(7), hasAnyPending = anyPending)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 2.dp, bottom = 8.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(
                    elevation = 1.dp,
                    shape = cardShape,
                    ambientColor = colors.inkPrimary.copy(alpha = 0.06f),
                    spotColor = colors.inkPrimary.copy(alpha = 0.06f),
                )
                .clip(cardShape)
                .background(colors.bgSurface)
                .border(1.dp, colors.borderHairline, cardShape)
                .padding(start = 4.dp, end = 4.dp, top = 8.dp, bottom = 10.dp),
        ) {
            WeekdayRow()

            Spacer(Modifier.height(6.dp))

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(CellGap),
            ) {
                prepared.weeks.forEach { week ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(CellGap),
                    ) {
                        week.forEach { cell ->
                            if (cell == null) {
                                Spacer(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(MoneySize.CalendarCell),
                                )
                            } else {
                                CalendarDayCell(
                                    cell = cell,
                                    isSelected = cell.date == selectedDay,
                                    onClick = { onSelectDay(cell.date) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            CalendarLegend(showPending = prepared.hasAnyPending)
        }
    }
}

@Composable
private fun WeekdayRow() {
    val colors = MoneyTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(CellGap),
    ) {
        WeekdayStringRes.forEach { labelRes ->
            Text(
                text = stringResource(labelRes),
                style = MoneyTheme.type.dayHeader,
                color = colors.inkMuted,
                textAlign = TextAlign.Center,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun CalendarDayCell(
    cell: PreparedCalendarCell,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MoneyTheme.colors
    val backgroundColor = if (cell.heat in 1..colors.heat.size) {
        colors.heat[cell.heat - 1]
    } else {
        Color.Unspecified
    }
    val textColor = if (cell.heat >= 4) colors.onAccent else colors.inkPrimary
    val borderColor = when {
        isSelected -> colors.inkPrimary
        cell.isToday -> colors.accent
        else -> Color.Unspecified
    }

    Box(
        modifier = modifier
            .height(MoneySize.CalendarCell)
            .clip(CellShape)
            .then(
                if (backgroundColor != Color.Unspecified) {
                    Modifier.background(backgroundColor)
                } else {
                    Modifier
                },
            )
            .then(
                if (borderColor != Color.Unspecified) {
                    Modifier.border(CellBorderWidth, borderColor, CellShape)
                } else {
                    Modifier
                },
            )
            .semantics {
                contentDescription = cell.contentDescription
                selected = isSelected
            }
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
        ) {
            Text(
                text = cell.dayLabel,
                style = MoneyTheme.type.calendarDay,
                color = textColor,
                maxLines = 1,
                softWrap = false,
            )
            Text(
                text = cell.amountLabel,
                style = MoneyTheme.type.calendarAmount,
                color = textColor.copy(alpha = AmountAlpha),
                minLines = 1,
                maxLines = 1,
                softWrap = false,
            )
        }

        if (cell.hasPending) {
            PendingDot(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = PendingDotInset, end = PendingDotInset),
            )
        }
    }
}

@Composable
private fun PendingDot(modifier: Modifier = Modifier) {
    val ringColor = MoneyTheme.colors.bgSurface
    val dotColor = MoneyTheme.colors.pendingAccent
    Canvas(modifier = modifier.size(PendingDotOuterSize)) {
        drawCircle(color = ringColor, radius = size.minDimension / 2f)
        drawCircle(color = dotColor, radius = (PendingDotSize / 2f).toPx())
    }
}

@Composable
private fun CalendarLegend(showPending: Boolean) {
    val colors = MoneyTheme.colors
    val labelStyle = MoneyTheme.type.navLabel.copy(fontWeight = FontWeight.Normal)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = stringResource(R.string.ledger_cal_legend_low),
                style = labelStyle,
                color = colors.inkMuted,
                maxLines = 1,
                softWrap = false,
            )
            colors.heat.forEach { swatch ->
                Box(
                    modifier = Modifier
                        .size(LegendSwatchSize)
                        .clip(LegendSwatchShape)
                        .background(swatch),
                )
            }
            Text(
                text = stringResource(R.string.ledger_cal_legend_high),
                style = labelStyle,
                color = colors.inkMuted,
                maxLines = 1,
                softWrap = false,
            )
        }

        if (showPending) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(LegendPendingDotSize)
                        .clip(CircleShape)
                        .background(colors.pendingAccent),
                )
                Text(
                    text = stringResource(R.string.ledger_cal_legend_pending),
                    style = labelStyle,
                    color = colors.inkMuted,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

/**
 * Centered pill handle beneath the pull-down calendar. Tapping anywhere on the row toggles
 * the calendar open or closed, and a first-use hint appears beside the pill while closed.
 *
 * @param open true when the calendar is expanded or settling open.
 * @param showHint true until the user has opened the calendar once.
 * @param onToggle called when the handle row is tapped.
 * @param modifier applied first to the outer handle row.
 */
@Composable
fun LedgerCalendarHandle(
    open: Boolean,
    showHint: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MoneyTheme.colors
    val pillWidth by animateDpAsState(
        targetValue = if (open) HandlePillOpenWidth else HandlePillClosedWidth,
        animationSpec = tween(MoneyMotion.FAST_MILLIS, easing = MoneyMotion.Standard),
        label = "calendarHandleWidth",
    )
    val pillColor by animateColorAsState(
        targetValue = if (open) colors.accent else colors.borderStrong,
        animationSpec = tween(MoneyMotion.FAST_MILLIS, easing = MoneyMotion.Standard),
        label = "calendarHandleColor",
    )
    val actionDescription = stringResource(
        if (open) R.string.ledger_cal_close_cd else R.string.ledger_cal_open_cd,
    )
    val interactionSource = remember { MutableInteractionSource() }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(HandleHeight)
            .semantics { contentDescription = actionDescription }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onToggle,
            ),
        horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .width(pillWidth)
                .height(HandlePillHeight)
                .clip(CircleShape)
                .background(pillColor),
        )
        if (showHint && !open) {
            Text(
                text = stringResource(R.string.ledger_cal_pull_hint),
                style = MoneyTheme.type.navLabel.copy(fontWeight = FontWeight.Medium),
                color = colors.inkMuted,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

@Preview(widthDp = 384, showBackground = true)
@Composable
private fun LedgerCalendarPreview() {
    val month = YearMonth.of(2026, 12)
    val spentByDay = mapOf(
        1 to (650L to 1),
        2 to (1_250L to 1),
        5 to (2_350L to 2),
        7 to (12_400L to 5),
        8 to (4_400L to 3),
        10 to (5_250L to 3),
        13 to (7_200L to 4),
        14 to (8_150L to 4),
        15 to (10_000L to 5),
        18 to (2_450L to 2),
        20 to (5_770L to 3),
    )
    val calendar = LedgerCalendarUi(
        leadingBlanks = month.atDay(1).dayOfWeek.value % 7,
        days = (1..month.lengthOfMonth()).map { day ->
            val date = month.atDay(day)
            val entry = spentByDay[day]
            LedgerCalendarDayUi(
                date = date,
                spentSen = entry?.first ?: 0L,
                heat = entry?.second ?: 0,
                hasPending = day == 15 || day == 20,
                isToday = day == 20,
            )
        },
    )

    MoneyTheme {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(MoneyTheme.colors.bgCanvas)
                .padding(horizontal = 12.dp, vertical = 4.dp),
        ) {
            LedgerCalendar(
                calendar = calendar,
                selectedDay = LocalDate.of(2026, 12, 13),
                hideAmounts = false,
                onSelectDay = {},
            )
        }
    }
}

@Preview(widthDp = 384, showBackground = true)
@Composable
private fun LedgerCalendarHandlePreview() {
    MoneyTheme {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(MoneyTheme.colors.bgCanvas)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            LedgerCalendarHandle(open = false, showHint = true, onToggle = {})
            LedgerCalendarHandle(open = false, showHint = false, onToggle = {})
            LedgerCalendarHandle(open = true, showHint = true, onToggle = {})
        }
    }
}
