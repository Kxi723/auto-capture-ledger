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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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

private val TileHeight = 48.dp
private val TileGap = 5.dp
private val ChipHeight = 34.dp

/** A few categories fit in four columns, the twelve for spending need six. */
private const val FEW = 8

/**
 * Categories in as little room as they need: a row of chips, then every top-level category as a small tile.
 *
 * The chips are what the owner likely wants now. After tapping a tile they are the parts of that category, with a
 * way back.
 */
@Composable
internal fun CategoryPad(
    categories: List<CategoryOption>,
    suggestions: List<CategoryOption>,
    selectedTopId: String?,
    selectedId: String?,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    // A category that is not among the suggestions, such as that of an edited entry, shows its parts at once.
    var showsParts by remember(categories, suggestions.isEmpty()) { mutableStateOf(suggestions.isEmpty() || (selectedId != null && suggestions.none { it.id == selectedId })) }
    val parts = if (showsParts) categories.firstOrNull { it.id == selectedTopId }?.children else null

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(7.dp)) {
        key(parts != null) {
            Row(
                modifier = Modifier.fillMaxWidth().height(ChipHeight).horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (parts != null) {
                    if (suggestions.isNotEmpty()) BackChip { showsParts = false }
                    parts.forEach { PadChip(it.name, null, it.id == selectedId) { onSelect(it.id) } }
                } else {
                    suggestions.forEach { option ->
                        // Tapping the chosen one again must not turn it into its top-level category.
                        PadChip(option.name, option.iconKey, option.id == selectedId) { if (option.id != selectedId) onSelect(option.id) }
                    }
                }
            }
        }

        val columns = if (categories.size <= FEW) 4 else 6
        // Two rows are always in sight; more categories scroll.
        Column(
            Modifier.fillMaxWidth().heightIn(max = TileHeight * 2 + TileGap * 2 + 14.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(TileGap),
        ) {
            categories.chunked(columns).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(TileGap)) {
                    row.forEach { category ->
                        PadTile(category, category.id == selectedTopId, Modifier.weight(1f)) {
                            showsParts = true
                            onSelect(category.id)
                        }
                    }
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun PadTile(category: CategoryOption, isSelected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val colors = MoneyTheme.colors
    val shape = RoundedCornerShape(11.dp)
    val content = if (isSelected) colors.accentInk else colors.inkSecondary
    Column(
        modifier = modifier
            .height(TileHeight)
            .clip(shape)
            .background(if (isSelected) colors.bgAccentSoft else colors.bgSurface)
            .border(if (isSelected) 1.5.dp else 1.dp, if (isSelected) colors.accent else colors.borderHairline, shape)
            .semantics {
                selected = isSelected
                contentDescription = category.name
            }
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 2.dp),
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

@Composable
private fun PadChip(name: String, iconKey: String?, isSelected: Boolean, onClick: () -> Unit) {
    val colors = MoneyTheme.colors
    val content = if (isSelected) colors.onAccent else colors.accentInk
    Row(
        modifier = Modifier
            .height(ChipHeight)
            .clip(CircleShape)
            .background(if (isSelected) colors.accent else colors.bgAccentSoft)
            .semantics { selected = isSelected }
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        if (iconKey != null) Icon(MoneyIcons.byKey(iconKey), contentDescription = null, tint = content, modifier = Modifier.size(15.dp))
        Text(name, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = content, maxLines = 1, softWrap = false)
    }
}

/** From the parts of a category back to the suggestions. */
@Composable
private fun BackChip(onClick: () -> Unit) {
    val colors = MoneyTheme.colors
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.size(ChipHeight).clip(CircleShape).background(colors.bgSubtle).clickable(role = Role.Button, onClick = onClick),
    ) {
        Icon(MoneyIcons.ChevronLeft, stringResource(R.string.add_suggestions_back_cd), tint = colors.inkSecondary, modifier = Modifier.size(17.dp))
    }
}
