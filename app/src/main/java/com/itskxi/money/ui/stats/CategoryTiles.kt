package com.itskxi.money.ui.stats

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itskxi.money.R
import com.itskxi.money.domain.CategoryKind
import com.itskxi.money.ui.formatMoney
import com.itskxi.money.ui.icons.MoneyIcons
import com.itskxi.money.ui.theme.MoneyMotion
import com.itskxi.money.ui.theme.MoneyRadius
import com.itskxi.money.ui.theme.MoneyTheme
import com.itskxi.money.ui.theme.panel
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

private val MonthNameFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("MMMM", Locale.ENGLISH)

private val KindToggleHeight = 40.dp
private val TileGap = 6.dp
private val TileShape = RoundedCornerShape(12.dp)
private val PanelShape = RoundedCornerShape(12.dp)

/** Easy to read and to hit. */
private val PartMinHeight = 44.dp

/**
 * What the month went to, or came from: the Income / Spending switch, the total, and a tile for each category, the
 * larger and darker the more it is. Small categories share a last tile that opens a list. Tapping a tile shows its
 * parts below.
 *
 * @param kind whether spending or income categories are shown.
 * @param month displayed month, used in the empty-state message.
 * @param totalSen month total for [kind], in sen.
 * @param categories top-level categories ranked largest first.
 * @param selectedCategoryId the opened category, or null.
 * @param hideAmounts true when every amount should show as "RM ***".
 * @param onSetKind called when the user switches between Spending and Income.
 * @param onToggleCategory called when a category is tapped.
 * @param onOpenEntries called when a part of a category, or "See all", is tapped below the tiles.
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
    onOpenEntries: (StatsEntries) -> Unit = {},
) {
    val colors = MoneyTheme.colors
    val shape = RoundedCornerShape(MoneyRadius.Card)
    val (tiles, small) = remember(categories) { tileCategories(categories) }
    var smallOpen by rememberSaveable(month, kind) { mutableStateOf(false) }
    val selected = categories.firstOrNull { it.id == selectedCategoryId }
    val spending = kind == CategoryKind.EXPENSE

    Column(
        modifier = modifier
            .fillMaxWidth()
            .panel(shape)
            .padding(14.dp)
            .animateContentSize(tween(MoneyMotion.FAST_MILLIS, easing = MoneyMotion.Standard)),
    ) {
        KindToggle(kind = kind, onSetKind = onSetKind)

        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 2.dp, end = 2.dp, top = 14.dp, bottom = 10.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            Text(
                text = stringResource(if (spending) R.string.stats_total_spent else R.string.stats_total_income),
                style = MoneyTheme.type.rowMeta.copy(fontSize = 12.sp),
                color = colors.inkMuted,
                modifier = Modifier.weight(1f).padding(bottom = 3.dp),
            )
            Text(
                text = formatMoney(totalSen, hide = hideAmounts),
                style = MoneyTheme.type.rowAmount.copy(fontSize = 22.sp, lineHeight = 26.sp),
                color = colors.inkPrimary,
                maxLines = 1,
            )
        }

        if (categories.isEmpty()) {
            Text(
                text = stringResource(if (spending) R.string.stats_empty_spending else R.string.stats_empty_income, month.format(MonthNameFormatter)),
                style = MoneyTheme.type.rowMeta.copy(fontSize = 12.5.sp, lineHeight = 16.sp),
                color = colors.inkMuted,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().clip(TileShape).background(colors.bgSubtle).padding(vertical = 28.dp),
            )
            return@Column
        }

        val smallSen = small.sumOf { it.amountSen }
        val smallShare = small.sumOf { it.share.toDouble() }.toFloat()
        val weights = tiles.map { it.share } + if (small.isEmpty()) emptyList() else listOf(smallShare)
        val areaHeight = when (weights.size) {
            1 -> 104.dp
            2, 3 -> 170.dp
            else -> 276.dp
        }
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            // The tiles keep their gap on the right and below, so the area is one gap larger than the card.
            val width = maxWidth + TileGap
            val height = areaHeight + TileGap
            val places = remember(weights, width) { placeTiles(weights, width.value, height.value) }
            Box(Modifier.fillMaxWidth().height(areaHeight)) {
                places.forEachIndexed { index, place ->
                    val category = tiles.getOrNull(index)
                    val shade = tileShade(category?.share ?: 0f, tiles.first().share)
                    val tileWidth = width * place.width - TileGap
                    val tileHeight = height * place.height - TileGap
                    CategoryTile(
                        name = category?.name ?: stringResource(R.string.stats_more_categories, small.size),
                        icon = category?.let { MoneyIcons.byKey(it.iconKey) },
                        sen = category?.amountSen ?: smallSen,
                        share = category?.share ?: smallShare,
                        fill = if (category == null) colors.bgSubtle else colors.tiles[shade],
                        content = if (category != null && shade < colors.tilesOnAccent) colors.onAccent else colors.inkPrimary,
                        isSelected = if (category == null) smallOpen else category.id == selectedCategoryId,
                        hideAmounts = hideAmounts,
                        width = tileWidth,
                        height = tileHeight,
                        onClick = {
                            if (category == null) {
                                smallOpen = !smallOpen
                                if (selected != null) onToggleCategory(selected.id)
                            } else {
                                smallOpen = false
                                onToggleCategory(category.id)
                            }
                        },
                        modifier = Modifier.offset(width * place.left, height * place.top),
                    )
                }
            }
        }

        if (smallOpen && small.isNotEmpty()) {
            Panel {
                small.forEach { category ->
                    CategoryLine(category, hideAmounts, Modifier.clip(PanelShape).clickable(role = Role.Button) { onToggleCategory(category.id) }.padding(vertical = 7.dp))
                    if (category.id == selectedCategoryId) CategoryParts(category, kind, hideAmounts, onOpenEntries)
                }
            }
        } else if (selected != null) {
            // The last row has room of its own below its words.
            Panel(bottom = 0.dp) {
                CategoryLine(selected, hideAmounts, Modifier.padding(vertical = 5.dp), showShare = false)
                CategoryParts(selected, kind, hideAmounts, onOpenEntries)
            }
        }
    }
}

/** One category. What it shows depends on the room it has. */
@Composable
private fun CategoryTile(
    name: String,
    icon: ImageVector?,
    sen: Long,
    share: Float,
    fill: Color,
    content: Color,
    isSelected: Boolean,
    hideAmounts: Boolean,
    width: Dp,
    height: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MoneyTheme.colors
    val large = width >= 110.dp && height >= 96.dp
    val description = stringResource(R.string.stats_tile_cd, name, formatMoney(sen, hide = hideAmounts), percentText(share))
    Column(
        modifier = modifier
            .size(width, height)
            .glassTile(fill, depth = (2 + share.coerceIn(0f, 0.4f) * 8).dp)
            .then(if (isSelected) Modifier.border(2.dp, colors.inkPrimary, TileShape) else Modifier)
            .clearAndSetSemantics {
                role = Role.Button
                selected = isSelected
                contentDescription = description
                onClick { onClick(); true }
            }
            .clip(TileShape)
            .clickable(onClick = onClick)
            .padding(horizontal = if (large) 12.dp else 7.dp, vertical = if (large) 11.dp else 7.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            if (icon != null) Icon(icon, contentDescription = null, tint = content, modifier = Modifier.size(if (large) 20.dp else 15.dp)) else Spacer(Modifier.size(15.dp))
            Text(
                text = percentText(share),
                style = MoneyTheme.type.rowMeta.copy(fontSize = if (large) 12.sp else 10.5.sp, fontWeight = FontWeight.Medium),
                color = content.copy(alpha = 0.86f),
                maxLines = 1,
            )
        }
        Column {
            BasicText(
                text = name,
                style = MoneyTheme.type.rowTitle.copy(color = content),
                // A long word gets smaller instead of losing its end.
                autoSize = TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = if (large) 13.sp else 11.5.sp, stepSize = 0.5.sp),
                maxLines = if (' ' in name && height >= 84.dp) 2 else 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = wholeMoney(sen, hideAmounts),
                style = MoneyTheme.type.rowAmount.copy(fontSize = if (large) 17.sp else 12.sp, lineHeight = if (large) 21.sp else 15.sp),
                color = content,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * A slab of blue glass lit from the upper left: a little lighter on that side, a fine bright rim, a broad faint streak
 * across and a darker lower edge, which is higher the more [depth] it has.
 */
@Composable
internal fun Modifier.glassTile(fill: Color, depth: Dp, corner: Dp = 12.dp): Modifier {
    val colors = MoneyTheme.colors
    return drawWithCache {
        val radius = CornerRadius(corner.toPx())
        val line = 1.dp.toPx()
        val lit = lerp(fill, Color.White, if (colors.isDark) 0.10f else 0.02f)
        val far = if (colors.isDark) lerp(fill, Color.Black, 0.16f) else lerp(fill, Color.White, 0.16f)
        val body = Brush.linearGradient(listOf(lit, far), Offset.Zero, Offset(size.width * 0.8f, size.height))
        val streak = Brush.linearGradient(
            0.30f to Color.Transparent,
            0.44f to Color.White.copy(alpha = if (colors.isDark) 0.07f else 0.13f),
            0.58f to Color.Transparent,
            start = Offset.Zero,
            end = Offset(size.width, size.height * 0.45f),
        )
        val rim = Brush.linearGradient(listOf(colors.tileRim, colors.tileRim.copy(alpha = colors.tileRim.alpha * 0.25f)), Offset.Zero, Offset(size.width, size.height))
        val edge = Path().apply {
            val whole = Path().apply { addRoundRect(RoundRect(Rect(Offset.Zero, size), radius)) }
            val face = Path().apply { addRoundRect(RoundRect(Rect(0f, -radius.y * 2, size.width, size.height - depth.toPx()), radius)) }
            op(whole, face, PathOperation.Difference)
        }
        onDrawBehind {
            drawRoundRect(body, cornerRadius = radius)
            drawRoundRect(streak, cornerRadius = radius)
            drawPath(edge, colors.tileEdge)
            drawRoundRect(rim, Offset(line / 2, line / 2), Size(size.width - line, size.height - line), CornerRadius(radius.x - line / 2), style = Stroke(line))
        }
    }
}

/** The area below the tiles with what was tapped. */
@Composable
private fun Panel(bottom: Dp = 7.dp, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = TileGap).clip(PanelShape).background(MoneyTheme.colors.bgSubtle).padding(start = 12.dp, end = 12.dp, top = 7.dp, bottom = bottom)) { content() }
}

/** @param showShare false where the tile above says it already. */
@Composable
private fun CategoryLine(category: StatsCategoryUi, hideAmounts: Boolean, modifier: Modifier = Modifier, showShare: Boolean = true) {
    val colors = MoneyTheme.colors
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(MoneyIcons.byKey(category.iconKey), contentDescription = null, tint = colors.accentInk, modifier = Modifier.size(20.dp))
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(category.name, style = MoneyTheme.type.rowTitle.copy(fontSize = 14.sp), color = colors.inkPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
            if (showShare) Text(
                text = percentText(category.share) + " \u00B7 " + pluralStringResource(R.plurals.stats_entries, category.entries, category.entries),
                style = MoneyTheme.type.rowMeta.copy(fontSize = 12.5.sp),
                color = colors.inkMuted,
                maxLines = 1,
            )
        }
        Text(formatMoney(category.amountSen, hide = hideAmounts), style = MoneyTheme.type.rowAmount.copy(fontSize = 14.sp), color = colors.inkPrimary, maxLines = 1)
    }
}

/** What a category is made of; each part, and all of them together, leads to its entries. */
@Composable
private fun CategoryParts(category: StatsCategoryUi, kind: CategoryKind, hideAmounts: Boolean, onOpenEntries: (StatsEntries) -> Unit) {
    val colors = MoneyTheme.colors
    Column(Modifier.padding(top = 2.dp)) {
        category.children.forEach { child ->
            HorizontalDivider(color = colors.borderHairline)
            SubcategoryRow(child, hideAmounts) { onOpenEntries(StatsEntries(kind, child.id, whole = false)) }
        }
        HorizontalDivider(color = colors.borderHairline)
        Row(
            Modifier.fillMaxWidth().clickable(role = Role.Button) { onOpenEntries(StatsEntries(kind, category.id, whole = true)) }.heightIn(min = PartMinHeight),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.stats_see_all),
                style = MoneyTheme.type.rowTitle.copy(fontSize = 13.sp),
                color = colors.accentInk,
                modifier = Modifier.weight(1f),
            )
            Forward(colors.accentInk)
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
private fun SubcategoryRow(child: StatsSubcategoryUi, hideAmounts: Boolean, onClick: () -> Unit) {
    val colors = MoneyTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).heightIn(min = PartMinHeight),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = child.name ?: stringResource(R.string.stats_subcategory_general),
            style = MoneyTheme.type.rowTitle.copy(fontSize = 13.sp),
            color = colors.inkPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = formatMoney(child.amountSen, hide = hideAmounts),
            style = MoneyTheme.type.rowAmount.copy(fontSize = 13.sp),
            color = colors.inkPrimary,
            maxLines = 1,
        )
        Forward(colors.inkMuted)
    }
}

/** Says that a row leads somewhere. */
@Composable
private fun Forward(tint: Color) =
    Icon(MoneyIcons.ChevronLeft, contentDescription = null, tint = tint, modifier = Modifier.padding(start = 6.dp).size(15.dp).graphicsLayer { scaleX = -1f })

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
