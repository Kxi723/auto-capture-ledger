package com.itskxi.money.ui.add

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itskxi.money.R
import com.itskxi.money.ui.icons.MoneyIcons
import com.itskxi.money.ui.theme.MoneyTheme

private val TileHeight = 50.dp
private val BarHeight = 38.dp

/** A few categories fit in four columns, the twelve for spending need six. */
private const val FEW = 8

/**
 * Categories in as little room as they need: every top-level category in one block divided by lines, and below it the
 * parts of the chosen one. The row of parts keeps its place while there are none, so nothing moves on the first tap.
 */
@Composable
internal fun CategoryPad(categories: List<CategoryOption>, selectedTopId: String?, selectedId: String?, onSelect: (String) -> Unit, modifier: Modifier = Modifier) {
    val colors = MoneyTheme.colors
    val parts = categories.firstOrNull { it.id == selectedTopId }?.children.orEmpty()
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(7.dp)) {
        val columns = if (categories.size <= FEW) 4 else 6
        val shape = RoundedCornerShape(11.dp)
        // Two rows are always in sight; more categories scroll.
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = TileHeight * 2 + 1.dp + if (categories.size > columns * 2) 14.dp else 0.dp)
                .clip(shape)
                .background(colors.bgSurface)
                .border(1.dp, colors.borderHairline, shape)
                .verticalScroll(rememberScrollState()),
        ) {
            categories.chunked(columns).forEachIndexed { at, row ->
                if (at > 0) HorizontalDivider(thickness = 1.dp, color = colors.borderHairline)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    repeat(columns) { column ->
                        if (column > 0) Box(Modifier.width(1.dp).height(TileHeight).background(colors.borderHairline))
                        val category = row.getOrNull(column)
                        if (category == null) Spacer(Modifier.weight(1f)) else PadTile(category, category.id == selectedTopId, Modifier.weight(1f)) { onSelect(category.id) }
                    }
                }
            }
        }

        // Each category starts at the beginning of its own parts.
        key(selectedTopId) { PartsBar(parts, selectedId, onSelect) }
    }
}

/** The parts of a category in one bar with a line between them; it scrolls when they do not fit. */
@Composable
private fun PartsBar(parts: List<CategoryOption>, selectedId: String?, onSelect: (String) -> Unit) {
    val colors = MoneyTheme.colors
    val shape = RoundedCornerShape(11.dp)
    BoxWithConstraints(
        Modifier.fillMaxWidth().height(BarHeight).clip(shape).background(colors.bgSurface).border(1.dp, colors.borderHairline, shape),
        contentAlignment = Alignment.CenterStart,
    ) {
        if (parts.isEmpty()) {
            Text(stringResource(R.string.add_problem_category), fontSize = 12.5.sp, color = colors.inkMuted, modifier = Modifier.padding(horizontal = 12.dp))
            return@BoxWithConstraints
        }
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()).widthIn(min = maxWidth),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            parts.forEachIndexed { index, part ->
                if (index > 0) Box(Modifier.width(1.dp).height(15.dp).background(colors.borderStrong))
                val isSelected = part.id == selectedId
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .height(BarHeight)
                        .semantics { selected = isSelected }
                        .clickable(role = Role.Button) { onSelect(part.id) }
                        .padding(horizontal = 5.dp, vertical = 4.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (isSelected) colors.accent else Color.Transparent)
                        .padding(horizontal = 9.dp),
                ) {
                    Text(
                        part.name,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isSelected) colors.onAccent else colors.inkSecondary,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
    }
}

@Composable
private fun PadTile(category: CategoryOption, isSelected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val colors = MoneyTheme.colors
    val content = if (isSelected) colors.onAccent else colors.inkSecondary
    Column(
        modifier = modifier
            .height(TileHeight)
            .semantics {
                selected = isSelected
                contentDescription = category.name
            }
            .clickable(role = Role.Button, onClick = onClick)
            // The chosen one is filled like the chosen part below.
            .padding(4.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (isSelected) colors.accent else Color.Transparent),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
    ) {
        Icon(MoneyIcons.byKey(category.iconKey), contentDescription = null, tint = content, modifier = Modifier.size(19.dp))
        BasicText(
            text = ShortNames[category.name] ?: category.name,
            style = TextStyle(fontWeight = FontWeight.SemiBold, color = content, textAlign = TextAlign.Center),
            autoSize = TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = 10.5.sp, stepSize = 0.5.sp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth().height(14.dp),
        )
    }
}

/** Long built-in names as they fit on a small tile. A category the owner renamed keeps the owner's name. */
private val ShortNames = mapOf(
    "Food & Drinks" to "Food", "Bills & Subscriptions" to "Bills", "Entertainment" to "Fun", "Care & Health" to "Health",
    "Insurance & Finance" to "Finance", "Family Support" to "Family", "Interest & Returns" to "Interest",
    "Cashback & Rewards" to "Cashback", "Gifts & Angpau" to "Gifts", "Education Funding" to "Education", "Other Income" to "Other",
)
