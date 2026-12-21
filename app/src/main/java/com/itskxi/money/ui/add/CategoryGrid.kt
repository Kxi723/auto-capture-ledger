package com.itskxi.money.ui.add

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itskxi.money.ui.icons.MoneyIcons
import com.itskxi.money.ui.theme.MoneyRadius
import com.itskxi.money.ui.theme.MoneyTheme

private const val GridColumns = 4
private val GridGap = 7.dp
private val TileMinHeight = 58.dp
private val TileIconSize = 22.dp
private val SubcategoryGap = 6.dp
private val SubcategoryChipMinHeight = 32.dp

/**
 * Four-column top-level category grid with an optional horizontal row of sub-category chips
 * beneath it when a top-level category with children is selected.
 *
 * @param categories top-level categories in display order.
 * @param selectedTopCategoryId highlighted top-level category id, or null when none is selected.
 * @param selectedCategoryId active category id (either a top-level id or one of its children).
 * @param onSelectCategory called when any top-level tile or sub-category chip is tapped.
 */
@Composable
fun CategoryGrid(
    categories: List<CategoryOption>,
    selectedTopCategoryId: String?,
    selectedCategoryId: String?,
    onSelectCategory: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val selectedTop = categories.firstOrNull { it.id == selectedTopCategoryId }

    Column(modifier = modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(GridGap)) {
            categories.chunked(GridColumns).forEach { rowItems ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(GridGap),
                ) {
                    rowItems.forEach { category ->
                        CategoryTile(
                            category = category,
                            selected = category.id == selectedTopCategoryId,
                            onClick = { onSelectCategory(category.id) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    repeat(GridColumns - rowItems.size) {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        }

        if (selectedTop != null && selectedTop.children.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(SubcategoryGap),
            ) {
                selectedTop.children.forEach { child ->
                    SubcategoryChip(
                        name = child.name,
                        selected = child.id == selectedCategoryId,
                        onClick = { onSelectCategory(child.id) },
                    )
                }
            }
        }
    }
}

@Composable
private fun CategoryTile(
    category: CategoryOption,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MoneyTheme.colors
    val shape = RoundedCornerShape(MoneyRadius.Tile)
    val background = if (selected) colors.bgAccentSoft else colors.bgSurface
    val borderColor = if (selected) colors.accent else colors.borderHairline
    val borderWidth = if (selected) 1.5.dp else 1.dp
    val contentColor = if (selected) colors.accentInk else colors.inkSecondary

    Column(
        modifier = modifier
            .defaultMinSize(minHeight = TileMinHeight)
            .clip(shape)
            .background(background)
            .border(borderWidth, borderColor, shape)
            .semantics { this.selected = selected }
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
    ) {
        Icon(
            imageVector = MoneyIcons.byKey(category.iconKey),
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(TileIconSize),
        )
        Text(
            text = category.name,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            lineHeight = 13.sp,
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun SubcategoryChip(
    name: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = MoneyTheme.colors
    val background = if (selected) colors.accent else colors.bgSurface
    val borderColor = if (selected) colors.accent else colors.borderHairline
    val textColor = if (selected) colors.onAccent else colors.inkSecondary

    Box(
        modifier = Modifier
            .defaultMinSize(minHeight = SubcategoryChipMinHeight)
            .clip(CircleShape)
            .background(background)
            .border(1.dp, borderColor, CircleShape)
            .semantics { this.selected = selected }
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = name,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = textColor,
            maxLines = 1,
        )
    }
}

@Preview(widthDp = 356, showBackground = true)
@Composable
private fun CategoryGridPreview() {
    val sample = listOf(
        CategoryOption(
            id = "expense.food",
            name = "Food & Drinks",
            iconKey = "food",
            children = listOf(
                CategoryOption("expense.food.meals", "Meals", "food"),
                CategoryOption("expense.food.drinks", "Drinks", "food"),
                CategoryOption("expense.food.groceries", "Groceries", "food"),
            ),
        ),
        CategoryOption("expense.transport", "Transport", "transport"),
        CategoryOption("expense.home", "Home", "home"),
        CategoryOption("expense.bills", "Bills & Subscriptions", "bills"),
    )
    MoneyTheme {
        CategoryGrid(
            categories = sample,
            selectedTopCategoryId = "expense.food",
            selectedCategoryId = "expense.food.meals",
            onSelectCategory = {},
            modifier = Modifier
                .background(MoneyTheme.colors.bgCanvas)
                .padding(8.dp),
        )
    }
}
