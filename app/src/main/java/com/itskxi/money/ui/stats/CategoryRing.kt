package com.itskxi.money.ui.stats

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itskxi.money.R
import com.itskxi.money.domain.CategoryKind
import com.itskxi.money.ui.formatMoney
import com.itskxi.money.ui.icons.MoneyIcons
import com.itskxi.money.ui.theme.MoneyMotion
import com.itskxi.money.ui.theme.MoneyRadius
import com.itskxi.money.ui.theme.MoneyTheme
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.atan2
import kotlin.math.hypot

private val MonthNameFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("MMMM", Locale.ENGLISH)

private val RingSize = 168.dp
private val RingStrokeWidth = 18.dp
private val RingSelectedStrokeWidth = 22.dp
private val RingHitSlop = 8.dp
private const val RingSegmentGapDeg = 1.5f
private const val RingMinSegmentSweepDeg = 3.5f

private val KindToggleHeight = 40.dp
private val RankIconSize = 30.dp
private val RankIconGlyphSize = 16.dp
private val RankBarHeight = 5.dp
private val RankBarMinFillWidth = 3.dp
private val RankRowRadius = 12.dp
private val SubcategoryIndent = 48.dp

private data class RingSegment(
    val categoryId: String,
    val startAngle: Float,
    val sweepAngle: Float,
    val hitStartDeg: Float,
    val hitEndDeg: Float,
    val colorIndex: Int,
)

/**
 * Category breakdown card on the Stats screen: Spending / Income switch, centered interactive
 * donut ring, and the ranked list of categories with expandable subcategories.
 *
 * @param kind whether spending or income categories are shown.
 * @param month displayed month, used in the empty-state message.
 * @param totalSen month total for [kind], in sen.
 * @param categories top-level categories ranked largest first.
 * @param selectedCategoryId currently highlighted category id, or null.
 * @param hideAmounts true when every amount should show as "****".
 * @param onSetKind called when the user switches between Spending and Income.
 * @param onToggleCategory called when a ring segment or ranking row is tapped.
 */
@Composable
fun CategoryBreakdownCard(
    kind: CategoryKind,
    month: YearMonth,
    totalSen: Long,
    categories: List<StatsCategoryUi>,
    selectedCategoryId: String?,
    hideAmounts: Boolean,
    onSetKind: (CategoryKind) -> Unit,
    onToggleCategory: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MoneyTheme.colors
    val shape = RoundedCornerShape(MoneyRadius.Card)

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
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        KindToggle(
            kind = kind,
            onSetKind = onSetKind,
        )

        Spacer(Modifier.height(16.dp))

        CategoryRing(
            kind = kind,
            totalSen = totalSen,
            categories = categories,
            selectedCategoryId = selectedCategoryId,
            hideAmounts = hideAmounts,
            onToggleCategory = onToggleCategory,
        )

        Spacer(Modifier.height(16.dp))

        if (categories.isEmpty()) {
            val emptyRes = if (kind == CategoryKind.EXPENSE) {
                R.string.stats_empty_spending
            } else {
                R.string.stats_empty_income
            }
            Text(
                text = stringResource(emptyRes, month.format(MonthNameFormatter)),
                style = MoneyTheme.type.rowMeta.copy(fontSize = 12.5.sp, lineHeight = 16.sp),
                color = colors.inkMuted,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
            )
        } else {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                categories.forEachIndexed { index, category ->
                    val segmentColor = colors.chart[index % colors.chart.size]
                    CategoryRankingItem(
                        category = category,
                        segmentColor = segmentColor,
                        isSelected = category.id == selectedCategoryId,
                        hideAmounts = hideAmounts,
                        onToggle = { onToggleCategory(category.id) },
                    )
                }
            }
        }
    }
}

/**
 * Centered donut ring showing each category's share clockwise from 12 o'clock, with the total or
 * selected category details in the middle. Tapping a segment on the ring toggles that category.
 *
 * @param kind whether spending or income totals are displayed.
 * @param totalSen month total for [kind], in sen.
 * @param categories top-level categories in ranking order.
 * @param selectedCategoryId id of the selected category, or null.
 * @param hideAmounts true when amounts should render as "****".
 * @param onToggleCategory called with the tapped segment's category id.
 */
@Composable
fun CategoryRing(
    kind: CategoryKind,
    totalSen: Long,
    categories: List<StatsCategoryUi>,
    selectedCategoryId: String?,
    hideAmounts: Boolean,
    onToggleCategory: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MoneyTheme.colors
    val segments = remember(categories) { computeRingSegments(categories) }
    val selectedCategory = remember(categories, selectedCategoryId) {
        selectedCategoryId?.let { id -> categories.firstOrNull { it.id == id } }
    }
    val currentOnToggle by rememberUpdatedState(onToggleCategory)
    val ringDescription = stringResource(R.string.stats_ring_cd)

    Box(
        modifier = modifier
            .size(RingSize)
            .semantics { contentDescription = ringDescription }
            .pointerInput(segments) {
                if (segments.isEmpty()) return@pointerInput
                detectTapGestures { offset ->
                    val centerX = size.width / 2f
                    val centerY = size.height / 2f
                    val dx = offset.x - centerX
                    val dy = offset.y - centerY
                    val distance = hypot(dx, dy)
                    val selectedStrokePx = RingSelectedStrokeWidth.toPx()
                    val ringRadius = minOf(size.width, size.height) / 2f - selectedStrokePx / 2f
                    val halfBand = selectedStrokePx / 2f + RingHitSlop.toPx()
                    if (distance < ringRadius - halfBand || distance > ringRadius + halfBand) {
                        return@detectTapGestures
                    }

                    var angleDeg = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat() + 90f
                    if (angleDeg < 0f) angleDeg += 360f
                    val hit = segments.firstOrNull { angleDeg >= it.hitStartDeg && angleDeg < it.hitEndDeg }
                        ?: segments.lastOrNull()
                    if (hit != null) {
                        currentOnToggle(hit.categoryId)
                    }
                }
            }
            .drawWithCache {
                val normalStrokePx = RingStrokeWidth.toPx()
                val selectedStrokePx = RingSelectedStrokeWidth.toPx()
                val normalStroke = Stroke(width = normalStrokePx, cap = StrokeCap.Butt)
                val selectedStroke = Stroke(width = selectedStrokePx, cap = StrokeCap.Butt)
                val inset = selectedStrokePx / 2f
                val arcTopLeft = Offset(inset, inset)
                val arcSize = Size(size.width - selectedStrokePx, size.height - selectedStrokePx)

                onDrawBehind {
                    if (segments.isEmpty()) {
                        drawArc(
                            color = colors.bgSubtle,
                            startAngle = 0f,
                            sweepAngle = 360f,
                            useCenter = false,
                            topLeft = arcTopLeft,
                            size = arcSize,
                            style = normalStroke,
                        )
                    } else {
                        for (segment in segments) {
                            val isSelected = segment.categoryId == selectedCategoryId
                            drawArc(
                                color = colors.chart[segment.colorIndex % colors.chart.size],
                                startAngle = segment.startAngle,
                                sweepAngle = segment.sweepAngle,
                                useCenter = false,
                                topLeft = arcTopLeft,
                                size = arcSize,
                                style = if (isSelected) selectedStroke else normalStroke,
                            )
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (selectedCategory == null) {
                val labelRes = if (kind == CategoryKind.EXPENSE) {
                    R.string.stats_total_spent
                } else {
                    R.string.stats_total_income
                }
                Text(
                    text = stringResource(labelRes),
                    style = MoneyTheme.type.rowMeta,
                    color = colors.inkMuted,
                    maxLines = 1,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = formatMoney(totalSen, hide = hideAmounts),
                    style = MoneyTheme.type.rowAmount.copy(fontSize = 15.sp, lineHeight = 19.sp),
                    color = colors.inkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
            } else {
                Text(
                    text = selectedCategory.name,
                    style = MoneyTheme.type.rowMeta.copy(
                        fontWeight = FontWeight.Medium,
                        lineHeight = 13.5.sp,
                    ),
                    color = colors.inkMuted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = formatMoney(selectedCategory.amountSen, hide = hideAmounts),
                    style = MoneyTheme.type.rowAmount.copy(fontSize = 14.5.sp, lineHeight = 18.sp),
                    color = colors.inkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(1.dp))
                Text(
                    text = percentText(selectedCategory.share),
                    style = MoneyTheme.type.dayHeader.copy(fontSize = 11.sp, lineHeight = 13.sp),
                    color = colors.accentInk,
                    maxLines = 1,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun KindToggle(
    kind: CategoryKind,
    onSetKind: (CategoryKind) -> Unit,
) {
    val colors = MoneyTheme.colors

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(KindToggleHeight)
            .clip(CircleShape)
            .background(colors.bgSubtle),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        KindSegment(
            label = stringResource(R.string.stats_kind_spending),
            selected = kind == CategoryKind.EXPENSE,
            onClick = { onSetKind(CategoryKind.EXPENSE) },
            modifier = Modifier.weight(1f),
        )
        KindSegment(
            label = stringResource(R.string.stats_kind_income),
            selected = kind == CategoryKind.INCOME,
            onClick = { onSetKind(CategoryKind.INCOME) },
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun KindSegment(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MoneyTheme.colors

    Box(
        modifier = modifier
            .fillMaxHeight()
            .semantics { this.selected = selected }
            .clickable(role = Role.Tab, onClick = onClick)
            .padding(3.dp)
            .clip(CircleShape)
            .background(if (selected) colors.accent else Color.Transparent),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MoneyTheme.type.rowTitle,
            color = if (selected) colors.onAccent else colors.inkSecondary,
            maxLines = 1,
        )
    }
}

@Composable
private fun CategoryRankingItem(
    category: StatsCategoryUi,
    segmentColor: Color,
    isSelected: Boolean,
    hideAmounts: Boolean,
    onToggle: () -> Unit,
) {
    val colors = MoneyTheme.colors
    val barTrackColor = if (isSelected) colors.bgSurface else colors.bgSubtle

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 44.dp)
                .clip(RoundedCornerShape(RankRowRadius))
                .background(if (isSelected) colors.bgAccentSoft else Color.Transparent)
                .semantics { selected = isSelected }
                .clickable(role = Role.Button, onClick = onToggle)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(RankIconSize)
                    .clip(CircleShape)
                    .background(colors.bgSubtle),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = MoneyIcons.byKey(category.iconKey),
                    contentDescription = null,
                    tint = colors.accentInk,
                    modifier = Modifier.size(RankIconGlyphSize),
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Text(
                            text = category.name,
                            style = MoneyTheme.type.rowTitle.copy(fontSize = 12.5.sp),
                            color = colors.inkPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        Text(
                            text = percentText(category.share),
                            style = MoneyTheme.type.rowMeta.copy(
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium,
                            ),
                            color = colors.inkMuted,
                            maxLines = 1,
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = formatMoney(category.amountSen, hide = hideAmounts),
                        style = MoneyTheme.type.rowAmount.copy(fontSize = 12.5.sp),
                        color = colors.inkPrimary,
                        maxLines = 1,
                    )
                }

                Spacer(Modifier.height(5.dp))

                Spacer(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(RankBarHeight)
                        .drawBehind {
                            val radius = size.height / 2f
                            val corner = CornerRadius(radius, radius)
                            drawRoundRect(
                                color = barTrackColor,
                                cornerRadius = corner,
                            )
                            val share = category.share.coerceIn(0f, 1f)
                            if (share > 0f) {
                                val fillWidth = (size.width * share)
                                    .coerceAtLeast(RankBarMinFillWidth.toPx())
                                    .coerceAtMost(size.width)
                                drawRoundRect(
                                    color = segmentColor,
                                    size = Size(fillWidth, size.height),
                                    cornerRadius = corner,
                                )
                            }
                        },
                )
            }
        }

        AnimatedVisibility(
            visible = isSelected && category.children.isNotEmpty(),
            enter = expandVertically(
                animationSpec = tween(MoneyMotion.FAST_MILLIS, easing = MoneyMotion.Standard),
            ) + fadeIn(tween(MoneyMotion.FAST_MILLIS)),
            exit = shrinkVertically(
                animationSpec = tween(MoneyMotion.FAST_MILLIS, easing = MoneyMotion.Standard),
            ) + fadeOut(tween(MoneyMotion.FAST_MILLIS)),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = SubcategoryIndent, end = 8.dp, top = 6.dp, bottom = 6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                category.children.forEach { child ->
                    SubcategoryRow(
                        child = child,
                        hideAmounts = hideAmounts,
                    )
                }
            }
        }
    }
}

@Composable
private fun SubcategoryRow(
    child: StatsSubcategoryUi,
    hideAmounts: Boolean,
) {
    val colors = MoneyTheme.colors
    val label = child.name ?: stringResource(R.string.stats_subcategory_general)

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Text(
                text = label,
                style = MoneyTheme.type.rowMeta.copy(
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium,
                    lineHeight = 14.sp,
                ),
                color = colors.inkSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            Text(
                text = percentText(child.share),
                style = MoneyTheme.type.rowMeta.copy(fontSize = 11.sp),
                color = colors.inkMuted,
                maxLines = 1,
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text = formatMoney(child.amountSen, hide = hideAmounts),
            style = MoneyTheme.type.rowAmount.copy(
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                lineHeight = 14.sp,
            ),
            color = colors.inkSecondary,
            maxLines = 1,
        )
    }
}

/**
 * Computes clockwise arc geometry starting from 12 o'clock (-90°), guaranteeing tiny slices remain
 * visible while the sum of arcs and gaps never exceeds 360°.
 */
private fun computeRingSegments(categories: List<StatsCategoryUi>): List<RingSegment> {
    val count = categories.size
    if (count == 0) return emptyList()
    if (count == 1) {
        return listOf(
            RingSegment(
                categoryId = categories[0].id,
                startAngle = -90f,
                sweepAngle = 360f,
                hitStartDeg = 0f,
                hitEndDeg = 360f,
                colorIndex = 0,
            ),
        )
    }

    val gap = minOf(RingSegmentGapDeg, 180f / count)
    val totalSweep = 360f - count * gap
    val minSweep = minOf(RingMinSegmentSweepDeg, totalSweep / count)
    val rawSum = categories.sumOf { it.share.coerceAtLeast(0f).toDouble() }
    val sweeps = FloatArray(count) { i ->
        if (rawSum > 0.0) {
            ((categories[i].share.coerceAtLeast(0f) / rawSum) * totalSweep).toFloat()
        } else {
            totalSweep / count
        }
    }

    val locked = BooleanArray(count)
    while (true) {
        var deficit = 0f
        var freeSum = 0f
        for (i in 0 until count) {
            if (!locked[i] && sweeps[i] < minSweep) {
                deficit += minSweep - sweeps[i]
                sweeps[i] = minSweep
                locked[i] = true
            } else if (!locked[i]) {
                freeSum += sweeps[i]
            }
        }
        if (deficit <= 0f || freeSum <= 0f) break
        val scale = ((freeSum - deficit) / freeSum).coerceAtLeast(0f)
        for (i in 0 until count) {
            if (!locked[i]) sweeps[i] *= scale
        }
    }

    var cursor = 0f
    return List(count) { i ->
        val sweep = sweeps[i]
        val start = -90f + cursor + gap / 2f
        val hitStart = cursor
        val hitEnd = cursor + sweep + gap
        cursor = hitEnd
        RingSegment(
            categoryId = categories[i].id,
            startAngle = start,
            sweepAngle = sweep,
            hitStartDeg = hitStart,
            hitEndDeg = hitEnd,
            colorIndex = i,
        )
    }
}

@Preview(widthDp = 352, showBackground = true)
@Composable
private fun CategoryBreakdownCardPreview() {
    val sampleCategories = listOf(
        StatsCategoryUi(
            id = "expense.food",
            name = "Food & Drinks",
            iconKey = "food",
            amountSen = 61_200L,
            share = 0.51f,
            entries = 24,
            children = listOf(
                StatsSubcategoryUi("expense.food.meals", "Meals", 42_000L, 0.686f, 16),
                StatsSubcategoryUi("expense.food.drinks", "Drinks", 14_200L, 0.232f, 6),
                StatsSubcategoryUi("expense.food", null, 5_000L, 0.082f, 2),
            ),
        ),
        StatsCategoryUi(
            id = "expense.transport",
            name = "Transport",
            iconKey = "transport",
            amountSen = 58_000L,
            share = 0.483f,
            entries = 10,
            children = emptyList(),
        ),
        StatsCategoryUi(
            id = "expense.other",
            name = "Other",
            iconKey = "other",
            amountSen = 800L,
            share = 0.007f,
            entries = 1,
            children = emptyList(),
        ),
    )

    MoneyTheme {
        CategoryBreakdownCard(
            kind = CategoryKind.EXPENSE,
            month = YearMonth.of(2026, 12),
            totalSen = 120_000L,
            categories = sampleCategories,
            selectedCategoryId = "expense.food",
            hideAmounts = false,
            onSetKind = {},
            onToggleCategory = {},
        )
    }
}
