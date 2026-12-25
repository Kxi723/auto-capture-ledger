package com.itskxi.money.ui.add

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itskxi.money.R
import com.itskxi.money.ui.icons.MoneyIcons
import com.itskxi.money.ui.theme.MoneyTheme

private val ChipHeight = 36.dp
private val ChipTouchHeight = 40.dp
private val ChipIconSize = 15.dp
private val ChipGap = 6.dp

/**
 * Horizontally scrollable row of suggested category pills shown directly above [CategoryGrid] on
 * the add-entry screen. Tapping the already-selected pill does nothing so it never deselects back
 * to a parent category.
 *
 * @param suggestions suggested categories in priority order.
 * @param selectedCategoryId active category id, or null when no category is selected.
 * @param onSelect called with the tapped category id when an unselected pill is tapped.
 * @param modifier optional modifier for the row container.
 */
@Composable
fun SuggestionRow(
    suggestions: List<CategoryOption>,
    selectedCategoryId: String?,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (suggestions.isEmpty()) return

    val rowDescription = stringResource(R.string.add_suggestions_cd)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .semantics { contentDescription = rowDescription }
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(ChipGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        suggestions.forEach { option ->
            val isSelected = option.id == selectedCategoryId
            SuggestionChip(
                option = option,
                selected = isSelected,
                onClick = {
                    if (!isSelected) onSelect(option.id)
                },
            )
        }
    }
}

@Composable
private fun SuggestionChip(
    option: CategoryOption,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = MoneyTheme.colors
    val background = if (selected) colors.accent else colors.bgAccentSoft
    val contentColor = if (selected) colors.onAccent else colors.accentInk

    Box(
        modifier = Modifier
            .defaultMinSize(minHeight = ChipTouchHeight)
            .clip(CircleShape)
            .semantics { this.selected = selected }
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .height(ChipHeight)
                .clip(CircleShape)
                .background(background)
                .padding(start = 10.dp, end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(
                imageVector = MoneyIcons.byKey(option.iconKey),
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(ChipIconSize),
            )
            Text(
                text = option.name,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = contentColor,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

@Preview(widthDp = 356, showBackground = true)
@Composable
private fun SuggestionRowPreview() {
    val sample = listOf(
        CategoryOption("expense.food.meals", "Meals", "food"),
        CategoryOption("expense.food.drinks", "Drinks", "food"),
        CategoryOption("expense.transport.parking", "Parking", "transport"),
        CategoryOption("expense.shopping.online", "Online", "shopping"),
    )
    MoneyTheme {
        SuggestionRow(
            suggestions = sample,
            selectedCategoryId = "expense.food.meals",
            onSelect = {},
            modifier = Modifier
                .background(MoneyTheme.colors.bgCanvas)
                .padding(8.dp),
        )
    }
}
