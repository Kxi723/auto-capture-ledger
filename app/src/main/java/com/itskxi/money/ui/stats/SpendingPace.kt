package com.itskxi.money.ui.stats

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itskxi.money.R
import com.itskxi.money.ui.theme.MoneyRadius
import com.itskxi.money.ui.theme.MoneyTheme
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private val MonthFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM", Locale.ENGLISH)
private val DayFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)
private val ChartHeight = 116.dp
private val ChartPadding = 6.dp

/**
 * Spending day by day against the usual pace of the months before, with the difference in words. Holding the chart
 * shows any day of it.
 */
@Composable
fun SpendingPaceCard(pace: StatsPaceUi, hideAmounts: Boolean, modifier: Modifier = Modifier) {
    val colors = MoneyTheme.colors
    val shape = RoundedCornerShape(MoneyRadius.Card)
    var heldDay by remember(pace) { mutableStateOf<Int?>(null) }
    val day = heldDay ?: pace.spent.lastIndex
    val headline = paceHeadline(pace, hideAmounts)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .shadow(1.dp, shape, ambientColor = colors.shade.copy(alpha = 0.06f), spotColor = colors.shade.copy(alpha = 0.06f))
            .clip(shape)
            .background(colors.bgSurface)
            .border(1.dp, colors.borderHairline, shape)
            .padding(14.dp),
    ) {
        Text(
            text = stringResource(if (pace.spent.size == pace.days) R.string.stats_pace_title_over else R.string.stats_pace_title),
            style = MoneyTheme.type.rowTitle.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold, lineHeight = 18.sp),
            color = colors.inkPrimary,
        )
        Spacer(Modifier.height(3.dp))
        Text(
            text = headline,
            style = MoneyTheme.type.rowMeta.copy(fontSize = 12.5.sp, lineHeight = 17.sp),
            color = colors.inkSecondary,
        )
        Spacer(Modifier.height(10.dp))

        val dayLabel = heldDay?.let { pace.month.atDay(it + 1).format(DayFormatter) }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            PaceKey(
                label = dayLabel ?: pace.month.format(MonthFormatter),
                value = pace.spent.getOrNull(day)?.let { wholeMoney(it, hideAmounts) } ?: stringResource(R.string.stats_pace_not_yet),
                color = colors.accent,
                dashed = false,
            )
            pace.usual?.let {
                PaceKey(label = stringResource(R.string.stats_pace_usual), value = wholeMoney(it[day], hideAmounts), color = colors.inkMuted, dashed = true)
            }
        }
        Spacer(Modifier.height(6.dp))

        PaceChart(pace, heldDay = { heldDay }, onHold = { heldDay = it }, Modifier.semantics { contentDescription = headline })

        Row(Modifier.fillMaxWidth().padding(horizontal = 2.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            listOf(1, 15, pace.days).forEach {
                Text(it.toString(), style = MoneyTheme.type.rowMeta.copy(fontSize = 10.5.sp), color = colors.inkMuted)
            }
        }
        if (pace.usual != null) {
            Spacer(Modifier.height(6.dp))
            Text(stringResource(R.string.stats_pace_explained), style = MoneyTheme.type.rowMeta.copy(fontSize = 10.5.sp), color = colors.inkMuted)
        }
    }
}

@Composable
private fun paceHeadline(pace: StatsPaceUi, hideAmounts: Boolean): String {
    val difference = pace.differenceSen ?: return stringResource(R.string.stats_pace_no_usual)
    val amount = wholeMoney(abs(difference), hideAmounts)
    val monthIsOver = pace.spent.size == pace.days
    val text = when {
        abs(difference) < 100 -> stringResource(R.string.stats_pace_same)
        difference < 0 -> stringResource(R.string.stats_pace_less, amount)
        else -> stringResource(R.string.stats_pace_more, amount)
    }
    return if (monthIsOver) text else stringResource(R.string.stats_pace_by_day, text, pace.spent.size)
}

/** A line of the chart with its name and amount. */
@Composable
private fun PaceKey(label: String, value: String, color: Color, dashed: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Spacer(
            Modifier.width(14.dp).height(2.5.dp).drawBehind {
                val effect = if (dashed) dashes() else null
                drawLine(color, Offset(0f, center.y), Offset(size.width, center.y), size.height, StrokeCap.Butt, effect)
            },
        )
        Text(label, style = MoneyTheme.type.rowMeta.copy(fontSize = 11.5.sp), color = MoneyTheme.colors.inkMuted, maxLines = 1)
        Text(value, style = MoneyTheme.type.rowAmount.copy(fontSize = 12.5.sp), color = MoneyTheme.colors.inkPrimary, maxLines = 1)
    }
}

private fun Density.dashes() = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()))

/** @param heldDay index of the day under the finger, read only while drawing. */
@Composable
private fun PaceChart(pace: StatsPaceUi, heldDay: () -> Int?, onHold: (Int?) -> Unit, modifier: Modifier = Modifier) {
    val colors = MoneyTheme.colors
    Spacer(
        modifier
            .fillMaxWidth()
            .height(ChartHeight)
            .pointerInput(pace) {
                fun dayAt(x: Float): Int {
                    val pad = ChartPadding.toPx()
                    return ((x - pad) / (size.width - pad * 2f) * (pace.days - 1)).roundToInt().coerceIn(0, pace.days - 1)
                }
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    // Only a held finger counts, so scrolling the page over the chart stays free.
                    val held = awaitLongPressOrCancellation(down.id) ?: return@awaitEachGesture
                    onHold(dayAt(held.position.x))
                    try {
                        while (true) {
                            val change = awaitPointerEvent().changes.firstOrNull { it.id == held.id } ?: break
                            if (!change.pressed) break
                            change.consume()
                            onHold(dayAt(change.position.x))
                        }
                    } finally {
                        onHold(null)
                    }
                }
            }
            .drawWithCache {
                val pad = ChartPadding.toPx()
                val top = maxOf(pace.spent.last(), pace.usual?.last() ?: 0L, 1L)
                fun point(day: Int, sen: Long) = Offset(
                    pad + (size.width - pad * 2f) * day / (pace.days - 1),
                    size.height - pad - (size.height - pad * 2f) * (sen.toDouble() / top).toFloat(),
                )
                fun line(values: List<Long>) = Path().apply {
                    values.forEachIndexed { day, sen -> point(day, sen).let { if (day == 0) moveTo(it.x, it.y) else lineTo(it.x, it.y) } }
                }
                val spent = line(pace.spent)
                val usual = pace.usual?.let(::line)
                val under = line(pace.spent).apply {
                    lineTo(point(pace.spent.lastIndex, 0).x, size.height - pad)
                    lineTo(point(0, 0).x, size.height - pad)
                    close()
                }
                val solid = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                val dashed = Stroke(1.5.dp.toPx(), join = StrokeJoin.Round, pathEffect = dashes())
                val hairline = 1.dp.toPx()
                onDrawBehind {
                    drawLine(colors.borderHairline, Offset(0f, size.height - pad), Offset(size.width, size.height - pad), hairline)
                    drawPath(under, colors.accent.copy(alpha = 0.10f))
                    usual?.let { drawPath(it, colors.inkMuted, style = dashed) }
                    drawPath(spent, colors.accent, style = solid)
                    fun dot(day: Int, sen: Long, color: Color) = point(day, sen).let {
                        drawCircle(colors.bgSurface, 6.dp.toPx(), it)
                        drawCircle(color, 4.dp.toPx(), it)
                    }
                    val held = heldDay()
                    if (held == null) {
                        dot(pace.spent.lastIndex, pace.spent.last(), colors.accent)
                    } else {
                        val x = point(held, 0).x
                        drawLine(colors.borderStrong, Offset(x, 0f), Offset(x, size.height - pad), hairline)
                        pace.usual?.let { dot(held, it[held], colors.inkMuted) }
                        pace.spent.getOrNull(held)?.let { dot(held, it, colors.accent) }
                    }
                }
            },
    )
}
