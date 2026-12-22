package com.itskxi.money.ui.stats

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.itskxi.money.R
import com.itskxi.money.ui.formatMoney
import com.itskxi.money.ui.icons.MoneyIcons
import com.itskxi.money.ui.theme.MoneyRadius
import com.itskxi.money.ui.theme.MoneyTheme
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private val BalanceMonthShortFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM", Locale.ENGLISH)
private val BalanceScrubDateFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)

private val BalanceChartHeight = 120.dp
private val ChartHorizontalInset = 4.dp
private val ChartVerticalPadding = 10.dp
private val BalanceLineStrokeWidth = 2.dp
private const val HoldScrubTimeoutMs = 220L

private class NormalizedBalance(
    /** Y positions in [0f, 1f], where 0f is top and 1f is bottom. */
    val yFractions: FloatArray,
    /** Normalized Y position of zero when any point is negative, else null. */
    val zeroFraction: Float?,
)

/**
 * Balance trend card showing either total assets or one selected account over the six-month window.
 * Holding or dragging horizontally across the line inspects any day's closing balance without
 * interfering with vertical list scrolling.
 *
 * @param accounts active accounts available in the selector dropdown.
 * @param balanceAccountId selected account id, or null for Total assets.
 * @param balance daily closing balances in chronological order; empty when nothing is available.
 * @param hideAmounts true when the displayed balance should render as "****".
 * @param onSetBalanceAccount called with the chosen account id, or null for Total assets.
 * @param currency currency of [balance].
 */
@Composable
fun BalanceTrendCard(
    accounts: List<StatsAccountUi>,
    balanceAccountId: String?,
    balance: List<StatsBalancePoint>,
    hideAmounts: Boolean,
    onSetBalanceAccount: (String?) -> Unit,
    modifier: Modifier = Modifier,
    currency: String = "MYR",
) {
    val colors = MoneyTheme.colors
    val shape = RoundedCornerShape(MoneyRadius.Card)
    val totalAssetsLabel = stringResource(R.string.stats_balance_total_assets)
    val selectedAccountName = remember(accounts, balanceAccountId, totalAssetsLabel) {
        accounts.firstOrNull { it.id == balanceAccountId }?.name ?: totalAssetsLabel
    }

    var menuExpanded by remember { mutableStateOf(false) }
    var scrubbedIndex by remember(balance) { mutableStateOf<Int?>(null) }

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
            // The 40dp selector brings its own space above the title.
            .padding(start = 14.dp, end = 14.dp, top = 4.dp, bottom = 14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.stats_balance_title),
                style = MoneyTheme.type.rowTitle.copy(
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    lineHeight = 18.sp,
                ),
                color = colors.inkPrimary,
                maxLines = 1,
                modifier = Modifier.weight(1f),
            )

            Box {
                val selectorDescription = stringResource(R.string.stats_balance_account_cd, selectedAccountName)
                Box(
                    modifier = Modifier
                        .defaultMinSize(minHeight = 40.dp)
                        .clip(CircleShape)
                        .semantics { contentDescription = selectorDescription }
                        .clickable(role = Role.DropdownList, onClick = { menuExpanded = true }),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(colors.bgSubtle)
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = selectedAccountName,
                            style = MoneyTheme.type.dayHeader,
                            color = colors.accentInk,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Icon(
                            imageVector = MoneyIcons.ChevronDown,
                            contentDescription = null,
                            tint = colors.accentInk,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }

                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                    containerColor = colors.bgSurface,
                ) {
                    AccountMenuItem(
                        label = totalAssetsLabel,
                        selected = balanceAccountId == null,
                        onClick = {
                            menuExpanded = false
                            onSetBalanceAccount(null)
                        },
                    )
                    accounts.forEach { account ->
                        AccountMenuItem(
                            label = account.name,
                            selected = balanceAccountId == account.id,
                            onClick = {
                                menuExpanded = false
                                onSetBalanceAccount(account.id)
                            },
                        )
                    }
                }
            }
        }

        if (balance.isEmpty()) {
            Text(
                text = stringResource(R.string.stats_balance_empty),
                style = MoneyTheme.type.rowMeta.copy(fontSize = 12.5.sp, lineHeight = 16.sp),
                color = colors.inkMuted,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 24.dp),
            )
        } else {
            val activePoint = scrubbedIndex?.let { balance.getOrNull(it) } ?: balance.last()

            Spacer(Modifier.height(2.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = formatMoney(activePoint.balanceSen, currency, hide = hideAmounts),
                    style = MoneyTheme.type.rowAmount.copy(
                        fontSize = 20.sp,
                        lineHeight = 24.sp,
                        letterSpacing = (-0.015).em,
                    ),
                    color = colors.inkPrimary,
                    maxLines = 1,
                )
                if (scrubbedIndex != null) {
                    Text(
                        text = activePoint.date.format(BalanceScrubDateFormatter),
                        style = MoneyTheme.type.rowMeta.copy(fontSize = 11.5.sp),
                        color = colors.inkMuted,
                        maxLines = 1,
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            BalanceChartCanvas(
                balance = balance,
                accountLabel = selectedAccountName,
                scrubbedIndexProvider = { scrubbedIndex },
                onScrubIndexChange = { scrubbedIndex = it },
            )

            Spacer(Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = balance.first().date.format(BalanceMonthShortFormatter),
                    style = MoneyTheme.type.rowMeta,
                    color = colors.inkMuted,
                    maxLines = 1,
                )
                Text(
                    text = balance.last().date.format(BalanceMonthShortFormatter),
                    style = MoneyTheme.type.rowMeta,
                    color = colors.inkMuted,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun AccountMenuItem(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = MoneyTheme.colors

    DropdownMenuItem(
        text = {
            Text(
                text = label,
                style = MoneyTheme.type.rowTitle.copy(
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                ),
                color = if (selected) colors.accentInk else colors.inkPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        trailingIcon = if (selected) {
            {
                Icon(
                    imageVector = MoneyIcons.Check,
                    contentDescription = null,
                    tint = colors.accentInk,
                    modifier = Modifier.size(16.dp),
                )
            }
        } else {
            null
        },
        onClick = onClick,
    )
}

@Composable
private fun BalanceChartCanvas(
    balance: List<StatsBalancePoint>,
    accountLabel: String,
    scrubbedIndexProvider: () -> Int?,
    onScrubIndexChange: (Int?) -> Unit,
) {
    val colors = MoneyTheme.colors
    val normalized = remember(balance) { normalizeBalance(balance) }
    val currentOnScrubChange by rememberUpdatedState(onScrubIndexChange)
    val chartDescription = stringResource(R.string.stats_balance_chart_cd, accountLabel)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(BalanceChartHeight)
            .semantics { contentDescription = chartDescription }
            .pointerInput(balance) {
                if (balance.isEmpty()) return@pointerInput
                val touchSlop = viewConfiguration.touchSlop
                val padPx = ChartHorizontalInset.toPx()

                fun indexForX(x: Float): Int {
                    if (balance.size <= 1) return 0
                    val usableWidth = (size.width - padPx * 2f).coerceAtLeast(1f)
                    val fraction = ((x - padPx) / usableWidth).coerceIn(0f, 1f)
                    return (fraction * (balance.size - 1)).roundToInt().coerceIn(0, balance.lastIndex)
                }

                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val startX = down.position.x
                    val startY = down.position.y
                    var scrubbing = false
                    var decided = false

                    val dragDecision = withTimeoutOrNull(HoldScrubTimeoutMs) {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id }
                                ?: return@withTimeoutOrNull false
                            if (!change.pressed) {
                                decided = true
                                return@withTimeoutOrNull false
                            }
                            val dx = abs(change.position.x - startX)
                            val dy = abs(change.position.y - startY)
                            if (dx > touchSlop && dx >= dy) {
                                decided = true
                                scrubbing = true
                                change.consume()
                                currentOnScrubChange(indexForX(change.position.x))
                                return@withTimeoutOrNull true
                            }
                            if (dy > touchSlop && dy > dx) {
                                // Yield vertical drags to the parent LazyColumn.
                                decided = true
                                return@withTimeoutOrNull false
                            }
                        }
                    }

                    if (!decided && dragDecision == null) {
                        scrubbing = true
                        currentOnScrubChange(indexForX(startX))
                    }

                    if (scrubbing) {
                        try {
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) break
                                change.consume()
                                currentOnScrubChange(indexForX(change.position.x))
                            }
                        } finally {
                            currentOnScrubChange(null)
                        }
                    }
                }
            }
            .drawWithCache {
                val horizontalPad = ChartHorizontalInset.toPx()
                val verticalPad = ChartVerticalPadding.toPx()
                val usableWidth = (size.width - horizontalPad * 2f).coerceAtLeast(1f)
                val usableHeight = (size.height - verticalPad * 2f).coerceAtLeast(1f)
                val count = normalized.yFractions.size

                fun xForIndex(index: Int): Float =
                    if (count <= 1) {
                        size.width / 2f
                    } else {
                        horizontalPad + (index.toFloat() / (count - 1)) * usableWidth
                    }

                fun yForFraction(fraction: Float): Float = verticalPad + fraction * usableHeight

                val linePath = Path()
                val fillPath = Path()
                if (count >= 2) {
                    val firstX = xForIndex(0)
                    val firstY = yForFraction(normalized.yFractions[0])
                    linePath.moveTo(firstX, firstY)
                    fillPath.moveTo(firstX, firstY)
                    for (i in 1 until count) {
                        val x = xForIndex(i)
                        val y = yForFraction(normalized.yFractions[i])
                        linePath.lineTo(x, y)
                        fillPath.lineTo(x, y)
                    }
                    fillPath.lineTo(xForIndex(count - 1), size.height)
                    fillPath.lineTo(firstX, size.height)
                    fillPath.close()
                }

                val fillBrush = Brush.verticalGradient(
                    colors = listOf(
                        colors.accent.copy(alpha = 0.16f),
                        Color.Transparent,
                    ),
                    startY = verticalPad,
                    endY = size.height,
                )
                val lineStroke = Stroke(
                    width = BalanceLineStrokeWidth.toPx(),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                )
                val zeroY = normalized.zeroFraction?.let(::yForFraction)
                val hairlinePx = 1.dp.toPx()
                val dotOuterRadius = 5.dp.toPx()
                val dotInnerRadius = 3.5.dp.toPx()

                onDrawBehind {
                    if (zeroY != null) {
                        drawLine(
                            color = colors.borderStrong,
                            start = Offset(0f, zeroY),
                            end = Offset(size.width, zeroY),
                            strokeWidth = hairlinePx,
                        )
                    }

                    if (count >= 2) {
                        drawPath(path = fillPath, brush = fillBrush)
                        drawPath(path = linePath, color = colors.accent, style = lineStroke)
                    } else if (count == 1) {
                        val cx = xForIndex(0)
                        val cy = yForFraction(normalized.yFractions[0])
                        drawCircle(color = colors.accent, radius = dotInnerRadius, center = Offset(cx, cy))
                    }

                    val activeIndex = scrubbedIndexProvider()
                    if (activeIndex != null && activeIndex in 0 until count) {
                        val px = xForIndex(activeIndex)
                        val py = yForFraction(normalized.yFractions[activeIndex])
                        drawLine(
                            color = colors.borderStrong,
                            start = Offset(px, verticalPad),
                            end = Offset(px, size.height),
                            strokeWidth = hairlinePx,
                        )
                        drawCircle(
                            color = colors.bgSurface,
                            radius = dotOuterRadius,
                            center = Offset(px, py),
                        )
                        drawCircle(
                            color = colors.accent,
                            radius = dotInnerRadius,
                            center = Offset(px, py),
                        )
                    }
                }
            },
    )
}

private fun normalizeBalance(balance: List<StatsBalancePoint>): NormalizedBalance {
    if (balance.isEmpty()) return NormalizedBalance(FloatArray(0), null)
    val minSen = balance.minOf { it.balanceSen }
    val maxSen = balance.maxOf { it.balanceSen }
    if (minSen == maxSen) {
        val fractions = FloatArray(balance.size) { 0.5f }
        val zeroFrac = if (minSen < 0L) 0f else null
        return NormalizedBalance(fractions, zeroFrac)
    }
    val rangeMin = minSen.toDouble()
    val rangeMax = if (minSen < 0L && maxSen < 0L) 0.0 else maxSen.toDouble()
    val span = (rangeMax - rangeMin).coerceAtLeast(1.0)
    val fractions = FloatArray(balance.size) { i ->
        (1.0 - (balance[i].balanceSen.toDouble() - rangeMin) / span).toFloat().coerceIn(0f, 1f)
    }
    val zeroFrac = if (minSen < 0L) {
        (1.0 - (0.0 - rangeMin) / span).toFloat().coerceIn(0f, 1f)
    } else {
        null
    }
    return NormalizedBalance(fractions, zeroFrac)
}

@Preview(widthDp = 352, showBackground = true)
@Composable
private fun BalanceTrendCardPreview() {
    val start = LocalDate.of(2026, 7, 1)
    var running = 320_000L
    val points = List(173) { day ->
        val date = start.plusDays(day.toLong())
        running += when {
            date.dayOfMonth == 25 -> 320_000L
            date.dayOfMonth == 1 -> -120_000L
            else -> -5_200L
        }
        StatsBalancePoint(date, running)
    }

    MoneyTheme {
        BalanceTrendCard(
            accounts = listOf(
                StatsAccountUi("acc-savings", "Savings"),
                StatsAccountUi("acc-ewallet", "E-wallet"),
            ),
            balanceAccountId = null,
            balance = points,
            hideAmounts = false,
            onSetBalanceAccount = {},
        )
    }
}
