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
import androidx.compose.foundation.layout.offset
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
import androidx.compose.ui.graphics.drawscope.DrawScope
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
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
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
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

private val MonthNameFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("MMMM", Locale.ENGLISH)

private val RingSize = 216.dp
private val RingStrokeWidth = 30.dp
private val RingSelectedStrokeWidth = 36.dp

/** The ring with its badges around it. */
private val RingAreaSize = 296.dp
private val BadgeSize = 28.dp
private val BadgeIconSize = 15.dp

/** Middle of the ring to middle of a badge. */
private val BadgeDistance = (RingAreaSize - BadgeSize) / 2

/** Smaller slices have no badge; the list below names them. */
private const val BADGE_MIN_SHARE = 0.02f

/** Degrees between two badges, and how far one may move away from its slice. */
private const val BADGE_STEP = 13.5f
private const val BADGE_MAX_SHIFT = 20f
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
) {
    /** Clockwise from the top. */
    val middle: Float get() = startAngle + 90f + sweepAngle / 2f
}

/** The colour of each category, by id. */
@Composable
private fun rememberCategoryColors(categories: List<StatsCategoryUi>): Map<String, Color> {
    val colors = MoneyTheme.colors
    return remember(categories, colors) {
        categoryColorSlots(categories.map { it.id }, colors.chart.size).mapValues { (_, slot) -> slot?.let(colors.chart::get) ?: colors.chartOther }
    }
}

/**
 * Category breakdown card on the Stats screen: Income / Spending switch, centered interactive
 * donut ring, and the ranked list of categories with expandable subcategories.
 *
 * @param kind whether spending or income categories are shown.
 * @param month displayed month, used in the empty-state message.
 * @param totalSen month total for [kind], in sen.
 * @param categories top-level categories ranked largest first.
 * @param selectedCategoryId currently highlighted category id, or null.
 * @param hideAmounts true when every amount should show as "RM ***".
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
    val categoryColors = rememberCategoryColors(categories)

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
                categories.forEach { category ->
                    CategoryRankingItem(
                        category = category,
                        segmentColor = categoryColors.getValue(category.id),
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
 * selected category details in the middle, and the icon of every slice that is not tiny around it. Tapping a slice or
 * its icon toggles that category.
 *
 * @param kind whether spending or income totals are displayed.
 * @param totalSen month total for [kind], in sen.
 * @param categories top-level categories in ranking order.
 * @param selectedCategoryId id of the selected category, or null.
 * @param hideAmounts true when amounts should render as "RM ***".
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
    val categoryColors = rememberCategoryColors(categories)
    val segments = remember(categories) { computeRingSegments(categories) }
    val badges = remember(segments) {
        val shares = categories.associate { it.id to it.share }
        val shown = segments.filter { shares.getValue(it.categoryId) >= BADGE_MIN_SHARE }
        shown.zip(badgeAngles(shown.map { it.middle }))
    }
    val selectedCategory = remember(categories, selectedCategoryId) {
        selectedCategoryId?.let { id -> categories.firstOrNull { it.id == id } }
    }
    val currentOnToggle by rememberUpdatedState(onToggleCategory)
    val ringDescription = stringResource(R.string.stats_ring_cd)

    Box(
        modifier = modifier
            .size(RingAreaSize)
            .semantics { contentDescription = ringDescription }
            .pointerInput(segments, badges) {
                if (segments.isEmpty()) return@pointerInput
                detectTapGestures { offset ->
                    val centerX = size.width / 2f
                    val centerY = size.height / 2f
                    val dx = offset.x - centerX
                    val dy = offset.y - centerY
                    val distance = hypot(dx, dy)
                    val selectedStrokePx = RingSelectedStrokeWidth.toPx()
                    val badge = badges.minByOrNull { (_, angle) -> (offset - badgeCenter(angle)).getDistance() }
                    if (badge != null && (offset - badgeCenter(badge.second)).getDistance() <= BadgeSize.toPx() * 0.7f) {
                        currentOnToggle(badge.first.categoryId)
                        return@detectTapGestures
                    }
                    val ringRadius = (RingSize.toPx() - selectedStrokePx) / 2f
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
                val inset = (size.width - RingSize.toPx() + selectedStrokePx) / 2f
                val arcTopLeft = Offset(inset, inset)
                val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
                val ringEdge = (RingSize.toPx() - selectedStrokePx + normalStrokePx) / 2f
                val linePx = 1.5.dp.toPx()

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
                        for ((segment, angle) in badges) {
                            drawLine(categoryColors.getValue(segment.categoryId), onCircle(segment.middle, ringEdge), badgeCenter(angle), linePx)
                        }
                        for (segment in segments) {
                            val isSelected = segment.categoryId == selectedCategoryId
                            drawArc(
                                color = categoryColors.getValue(segment.categoryId),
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
        badges.forEach { (segment, angle) ->
            val category = categories.first { it.id == segment.categoryId }
            val color = categoryColors.getValue(category.id)
            Box(
                modifier = Modifier
                    .offset {
                        val center = onCircle(angle, BadgeDistance.toPx(), Offset.Zero)
                        IntOffset(center.x.roundToInt(), center.y.roundToInt())
                    }
                    .size(BadgeSize)
                    .clip(CircleShape)
                    .background(colors.bgSurface)
                    .background(color.copy(alpha = if (category.id == selectedCategoryId) 0.45f else BADGE_TINT))
                    .border(1.5.dp, color, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(MoneyIcons.byKey(category.iconKey), contentDescription = null, tint = colors.inkPrimary, modifier = Modifier.size(BadgeIconSize))
            }
        }

        Column(
            modifier = Modifier.width(RingSize - RingSelectedStrokeWidth * 2 - 16.dp),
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
                    style = MoneyTheme.type.rowAmount.copy(fontSize = 19.sp, lineHeight = 24.sp),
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
                    style = MoneyTheme.type.rowAmount.copy(fontSize = 18.sp, lineHeight = 23.sp),
                    color = colors.inkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(1.dp))
                Text(
                    text = percentText(selectedCategory.share),
                    style = MoneyTheme.type.dayHeader.copy(fontSize = 12.5.sp, lineHeight = 16.sp),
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
            label = stringResource(R.string.stats_kind_income),
            selected = kind == CategoryKind.INCOME,
            onClick = { onSetKind(CategoryKind.INCOME) },
            modifier = Modifier.weight(1f),
        )
        KindSegment(
            label = stringResource(R.string.stats_kind_spending),
            selected = kind == CategoryKind.EXPENSE,
            onClick = { onSetKind(CategoryKind.EXPENSE) },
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
                    .background(segmentColor.copy(alpha = BADGE_TINT)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = MoneyIcons.byKey(category.iconKey),
                    contentDescription = null,
                    tint = colors.inkPrimary,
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

/** How strong a category's colour is behind its icon. */
private const val BADGE_TINT = 0.20f

/** The point [degrees] clockwise from the top, [radius] away from [center]. */
private fun onCircle(degrees: Float, radius: Float, center: Offset): Offset {
    val radians = Math.toRadians(degrees - 90.0)
    return center + Offset((cos(radians) * radius).toFloat(), (sin(radians) * radius).toFloat())
}

private fun DrawScope.onCircle(degrees: Float, radius: Float): Offset = onCircle(degrees, radius, center)

private fun Density.badgeCenter(degrees: Float): Offset {
    val middle = RingAreaSize.toPx() / 2f
    return onCircle(degrees, BadgeDistance.toPx(), Offset(middle, middle))
}

/**
 * Where the badges of slices with these [middles] go, in degrees clockwise: at their slice, or moved just enough to
 * keep [BADGE_STEP] between them. Slices come largest first, so when a badge would end up too far away, the last ones
 * lose theirs and the result is shorter than [middles].
 */
internal fun badgeAngles(middles: List<Float>): List<Float> {
    var count = middles.size
    while (count > 0) {
        val angles = middles.take(count).toFloatArray()
        for (i in 1 until count) angles[i] = maxOf(angles[i], angles[i - 1] + BADGE_STEP)
        angles[count - 1] = minOf(angles[count - 1], angles[0] + 360f - BADGE_STEP)
        for (i in count - 2 downTo 1) angles[i] = minOf(angles[i], angles[i + 1] - BADGE_STEP)
        if (angles.indices.all { abs(angles[it] - middles[it]) <= BADGE_MAX_SHIFT }) return angles.asList()
        count--
    }
    return emptyList()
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
