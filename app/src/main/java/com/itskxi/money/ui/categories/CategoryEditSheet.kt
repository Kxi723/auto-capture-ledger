package com.itskxi.money.ui.categories

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itskxi.money.R
import com.itskxi.money.domain.CATEGORY_ICON_KEYS
import com.itskxi.money.domain.CATEGORY_NAME_MAX
import com.itskxi.money.domain.cleanCategoryName
import com.itskxi.money.ui.icons.MoneyIcons
import com.itskxi.money.ui.theme.MoneyRadius
import com.itskxi.money.ui.theme.MoneyTheme

private const val DEFAULT_ICON_KEY = "tag"
private const val ICON_GRID_COLUMNS = 6

private val IconCellSize = 44.dp
private val IconGlyphSize = 20.dp
private val SaveButtonHeight = 48.dp
private val ArchiveButtonMinHeight = 40.dp

/**
 * Modal bottom sheet for adding or editing a top-level category or subcategory.
 *
 * @param editing the category being edited, or null when creating a new one.
 * @param isSubcategory true for subcategories, which inherit their parent's icon and hide the icon grid.
 * @param onSave called with the entered name and chosen icon key when Save is tapped.
 * @param onArchive called when Archive is tapped in edit mode (only shown for active categories).
 * @param onDismiss closes the sheet.
 * @param mergeChoices the subcategories beside this one; empty hides Merge.
 * @param onMerge called with the one that takes over everything of this subcategory.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoryEditSheet(
    editing: CategoryItemUi?,
    isSubcategory: Boolean,
    onSave: (name: String, iconKey: String) -> Unit,
    onArchive: () -> Unit,
    onDismiss: () -> Unit,
    mergeChoices: List<CategoryItemUi> = emptyList(),
    onMerge: (intoId: String) -> Unit = {},
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MoneyTheme.colors.bgSurface,
    ) {
        CategoryEditContent(
            editing = editing,
            isSubcategory = isSubcategory,
            onSave = { name, iconKey ->
                onSave(name, iconKey)
                onDismiss()
            },
            onArchive = {
                onArchive()
                onDismiss()
            },
            mergeChoices = mergeChoices,
            onMerge = { into ->
                onMerge(into)
                onDismiss()
            },
        )
    }
}

/**
 * Scrollable sheet body shared by [CategoryEditSheet] and screenshot tests.
 *
 * @param editing the category being edited, or null when adding a new one.
 * @param isSubcategory true when adding or editing a subcategory (hides the icon picker).
 * @param onSave called when Save is tapped with a valid name.
 * @param onArchive called when Archive is tapped in edit mode for an active category.
 */
@Composable
fun CategoryEditContent(
    editing: CategoryItemUi?,
    isSubcategory: Boolean,
    onSave: (name: String, iconKey: String) -> Unit,
    onArchive: () -> Unit,
    modifier: Modifier = Modifier,
    mergeChoices: List<CategoryItemUi> = emptyList(),
    onMerge: (intoId: String) -> Unit = {},
) {
    val colors = MoneyTheme.colors
    val formKey = "${editing?.id ?: "new"}|$isSubcategory"

    var name by rememberSaveable(formKey) { mutableStateOf(editing?.name.orEmpty()) }
    var selectedIconKey by rememberSaveable(formKey) {
        mutableStateOf(editing?.iconKey ?: DEFAULT_ICON_KEY)
    }

    var merging by rememberSaveable(formKey) { mutableStateOf(false) }
    if (merging && editing != null) {
        MergeDialog(editing.name, mergeChoices, onMerge = { merging = false; onMerge(it) }, onDismiss = { merging = false })
    }

    val canSave = cleanCategoryName(name) != null
    val titleRes = when {
        editing == null && !isSubcategory -> R.string.categories_sheet_new_category
        editing == null -> R.string.categories_sheet_new_subcategory
        !isSubcategory -> R.string.categories_sheet_edit_category
        else -> R.string.categories_sheet_edit_subcategory
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            // Before the scroll, so the visible area ends at the keyboard and Save can be reached.
            .imePadding()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(horizontal = 20.dp)
            .padding(bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = stringResource(titleRes),
            style = MoneyTheme.type.pageTitle,
            color = colors.inkPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )

        OutlinedTextField(
            value = name,
            onValueChange = { updated ->
                if (updated.length <= CATEGORY_NAME_MAX) name = updated
            },
            label = { Text(stringResource(R.string.categories_field_name)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
            modifier = Modifier.fillMaxWidth(),
        )

        if (!isSubcategory) {
            CategoryIconGrid(
                selectedKey = selectedIconKey,
                onSelect = { selectedIconKey = it },
            )
        }

        Button(
            onClick = { onSave(name, selectedIconKey) },
            enabled = canSave,
            shape = RoundedCornerShape(MoneyRadius.Tile),
            colors = ButtonDefaults.buttonColors(
                containerColor = colors.accent,
                contentColor = colors.onAccent,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(SaveButtonHeight),
        ) {
            Text(
                text = stringResource(R.string.categories_save),
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
            )
        }

        if (editing != null && !editing.archived) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                if (mergeChoices.isNotEmpty()) {
                    TextButton(onClick = { merging = true }, modifier = Modifier.defaultMinSize(minHeight = ArchiveButtonMinHeight)) {
                        Text(
                            text = stringResource(R.string.categories_merge),
                            color = colors.accentInk,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
                TextButton(
                    onClick = onArchive,
                    modifier = Modifier.defaultMinSize(minHeight = ArchiveButtonMinHeight),
                ) {
                    Text(
                        text = stringResource(R.string.categories_archive),
                        color = colors.inkSecondary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Text(
                    text = stringResource(R.string.categories_archive_hint),
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    color = colors.inkMuted,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

/** Asks which of [choices] takes over the entries of [name]. */
@Composable
internal fun MergeDialog(name: String, choices: List<CategoryItemUi>, onMerge: (intoId: String) -> Unit, onDismiss: () -> Unit) {
    val colors = MoneyTheme.colors
    var intoId by rememberSaveable { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.bgSurface,
        title = { Text(stringResource(R.string.categories_merge_title, name), style = MoneyTheme.type.pageTitle, color = colors.inkPrimary) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(R.string.categories_merge_body, name), fontSize = 13.sp, lineHeight = 18.sp, color = colors.inkSecondary)
                Spacer(Modifier.height(4.dp))
                Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    choices.forEach { choice ->
                        val chosen = choice.id == intoId
                        Text(
                            text = choice.name,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (chosen) colors.onAccent else colors.inkPrimary,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(MoneyRadius.Tile))
                                .background(if (chosen) colors.accent else colors.bgSubtle)
                                .selectable(selected = chosen, role = Role.RadioButton) { intoId = choice.id }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                        )
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.accounts_dialog_cancel), color = colors.inkSecondary) }
        },
        confirmButton = {
            TextButton(onClick = { intoId?.let(onMerge) }, enabled = intoId != null) {
                Text(
                    stringResource(R.string.categories_merge_confirm),
                    color = if (intoId != null) colors.accentInk else colors.inkMuted,
                    fontWeight = FontWeight.Bold,
                )
            }
        },
    )
}

@Composable
private fun CategoryIconGrid(
    selectedKey: String,
    onSelect: (String) -> Unit,
) {
    val colors = MoneyTheme.colors
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        CATEGORY_ICON_KEYS.chunked(ICON_GRID_COLUMNS).forEach { rowKeys ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                rowKeys.forEach { key ->
                    val isSelected = selectedKey == key
                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(IconCellSize)
                                .clip(CircleShape)
                                .background(if (isSelected) colors.accent else colors.bgSubtle)
                                .semantics {
                                    contentDescription = key
                                    selected = isSelected
                                }
                                .clickable(role = Role.RadioButton) { onSelect(key) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = MoneyIcons.byKey(key),
                                contentDescription = null,
                                tint = if (isSelected) colors.onAccent else colors.inkSecondary,
                                modifier = Modifier.size(IconGlyphSize),
                            )
                        }
                    }
                }
                repeat(ICON_GRID_COLUMNS - rowKeys.size) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Preview(widthDp = 384, heightDp = 620, showBackground = true)
@Composable
private fun CategoryEditNewPreview() {
    MoneyTheme {
        Surface(color = MoneyTheme.colors.bgSurface) {
            CategoryEditContent(
                editing = null,
                isSubcategory = false,
                onSave = { _, _ -> },
                onArchive = {},
                modifier = Modifier.padding(top = 16.dp),
            )
        }
    }
}

@Preview(widthDp = 384, heightDp = 680, showBackground = true)
@Composable
private fun CategoryEditCategoryPreview() {
    MoneyTheme {
        Surface(color = MoneyTheme.colors.bgSurface) {
            CategoryEditContent(
                editing = CategoryItemUi(id = "expense.food", name = "Food & Drinks", iconKey = "food"),
                isSubcategory = false,
                onSave = { _, _ -> },
                onArchive = {},
                modifier = Modifier.padding(top = 16.dp),
            )
        }
    }
}

@Preview(widthDp = 384, heightDp = 360, showBackground = true)
@Composable
private fun CategoryEditSubcategoryPreview() {
    MoneyTheme {
        Surface(color = MoneyTheme.colors.bgSurface) {
            CategoryEditContent(
                editing = CategoryItemUi(id = "expense.food.meals", name = "Meals", iconKey = "food"),
                isSubcategory = true,
                onSave = { _, _ -> },
                onArchive = {},
                modifier = Modifier.padding(top = 16.dp),
            )
        }
    }
}
