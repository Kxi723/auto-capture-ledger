package com.itskxi.money.ui.budgets

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itskxi.money.R
import com.itskxi.money.domain.Currencies
import com.itskxi.money.domain.amountInputText
import com.itskxi.money.domain.budgetProgress
import com.itskxi.money.domain.parseAmountSen
import com.itskxi.money.domain.symbolOf
import com.itskxi.money.ui.formatMoney
import com.itskxi.money.ui.theme.MoneyRadius
import com.itskxi.money.ui.theme.MoneyTheme
import java.time.LocalDate
import java.time.YearMonth

private const val TOTAL_CHOICE_KEY = "__all_spending__"

private val ChoiceChipMinHeight = 40.dp
private val HintMinHeight = 40.dp
private val SaveButtonHeight = 48.dp
private val RemoveButtonMinHeight = 40.dp

/**
 * Modal bottom sheet for creating a new monthly budget or editing an existing one.
 *
 * @param editing the budget being edited, or null when adding a new budget.
 * @param choices targets without a budget yet, offered as chips when [editing] is null.
 * @param hideAmounts hides the 3-month average hint while amounts are masked.
 * @param onSave called with the target category id (or null for all spending) and amount in sen.
 * @param onRemove called when Remove budget is tapped in edit mode.
 * @param onDismiss closes the sheet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BudgetEditSheet(
    editing: BudgetUi?,
    choices: List<BudgetChoiceUi>,
    hideAmounts: Boolean,
    onSave: (categoryId: String?, amountSen: Long) -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MoneyTheme.colors.bgSurface,
    ) {
        BudgetEditContent(
            editing = editing,
            choices = choices,
            hideAmounts = hideAmounts,
            onSave = { categoryId, amountSen ->
                onSave(categoryId, amountSen)
                onDismiss()
            },
            onRemove = {
                onRemove()
                onDismiss()
            },
        )
    }
}

/**
 * Scrollable form body shared by [BudgetEditSheet] and screenshot tests.
 *
 * @param editing the budget being edited, or null when creating a new budget.
 * @param choices selectable targets when adding a new budget; ignored in edit mode.
 * @param hideAmounts hides the 3-month average hint row when true.
 * @param onSave called when Save is tapped with a valid positive amount in sen.
 * @param onRemove called when Remove budget is tapped in edit mode.
 */
@Composable
fun BudgetEditContent(
    editing: BudgetUi?,
    choices: List<BudgetChoiceUi>,
    hideAmounts: Boolean,
    onSave: (categoryId: String?, amountSen: Long) -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MoneyTheme.colors
    val isEdit = editing != null
    val formKey = if (editing == null) "new" else "edit|${editing.categoryId ?: TOTAL_CHOICE_KEY}"

    val defaultChoiceKey = choices.firstOrNull()?.let { it.categoryId ?: TOTAL_CHOICE_KEY }
    var selectedChoiceKey by rememberSaveable(formKey) { mutableStateOf(defaultChoiceKey) }
    val selectedChoice = if (isEdit) {
        null
    } else {
        choices.firstOrNull { (it.categoryId ?: TOTAL_CHOICE_KEY) == selectedChoiceKey }
            ?: choices.firstOrNull()
    }

    var amountText by rememberSaveable(formKey) {
        mutableStateOf(editing?.progress?.limitSen?.let(::amountInputText).orEmpty())
    }

    val parsedAmountSen = parseAmountSen(amountText)?.takeIf { it > 0L }
    val amountError = amountText.isNotBlank() && parsedAmountSen == null
    val canSave = parsedAmountSen != null && (isEdit || selectedChoice != null)
    val averageSen = selectedChoice?.averageSen ?: 0L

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
            text = stringResource(if (isEdit) R.string.budgets_sheet_edit else R.string.budgets_sheet_new),
            style = MoneyTheme.type.pageTitle,
            color = colors.inkPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )

        if (editing != null) {
            val targetName = if (editing.categoryId == null) {
                stringResource(R.string.budgets_total)
            } else {
                editing.name
            }
            Text(
                text = targetName,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.inkSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        } else if (choices.isNotEmpty()) {
            BudgetChoiceRow(
                choices = choices,
                selectedChoice = selectedChoice,
                onSelect = { choice -> selectedChoiceKey = choice.categoryId ?: TOTAL_CHOICE_KEY },
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            OutlinedTextField(
                value = amountText,
                onValueChange = { amountText = it },
                label = { Text(stringResource(R.string.budgets_field_amount)) },
                prefix = {
                    Text(
                        text = symbolOf(Currencies.home),
                        modifier = Modifier.padding(end = 4.dp),
                    )
                },
                singleLine = true,
                isError = amountError,
                textStyle = MoneyTheme.type.rowAmount.copy(
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.inkPrimary,
                ),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth(),
            )

            if (!isEdit && averageSen > 0L && !hideAmounts) {
                Box(
                    modifier = Modifier
                        .defaultMinSize(minHeight = HintMinHeight)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(role = Role.Button) {
                            amountText = amountInputText(averageSen)
                        }
                        .padding(horizontal = 2.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Text(
                        text = stringResource(
                            R.string.budgets_last_3_months,
                            formatMoney(averageSen, hide = false),
                        ),
                        style = MoneyTheme.type.rowMeta.copy(
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium,
                            lineHeight = 16.sp,
                        ),
                        color = colors.accentInk,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        Button(
            onClick = {
                val amount = parsedAmountSen ?: return@Button
                val categoryId = if (editing != null) editing.categoryId else selectedChoice?.categoryId
                onSave(categoryId, amount)
            },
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
                text = stringResource(R.string.budgets_save),
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
            )
        }

        if (isEdit) {
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                TextButton(
                    onClick = onRemove,
                    modifier = Modifier.defaultMinSize(minHeight = RemoveButtonMinHeight),
                ) {
                    Text(
                        text = stringResource(R.string.budgets_remove),
                        color = colors.inkSecondary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

@Composable
private fun BudgetChoiceRow(
    choices: List<BudgetChoiceUi>,
    selectedChoice: BudgetChoiceUi?,
    onSelect: (BudgetChoiceUi) -> Unit,
) {
    val colors = MoneyTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        choices.forEach { choice ->
            val isSelected = selectedChoice?.categoryId == choice.categoryId
            val label = if (choice.categoryId == null) {
                stringResource(R.string.budgets_total)
            } else {
                choice.name
            }
            Box(
                modifier = Modifier
                    .defaultMinSize(minHeight = ChoiceChipMinHeight)
                    .clip(CircleShape)
                    .background(if (isSelected) colors.accent else colors.bgSubtle)
                    .border(
                        width = 1.dp,
                        color = if (isSelected) colors.accent else colors.borderHairline,
                        shape = CircleShape,
                    )
                    .semantics { selected = isSelected }
                    .clickable(role = Role.RadioButton) { onSelect(choice) }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    fontSize = 13.sp,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                    color = if (isSelected) colors.onAccent else colors.inkSecondary,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

@Preview(widthDp = 384, showBackground = true)
@Composable
private fun BudgetEditNewPreview() {
    MoneyTheme {
        Surface(color = MoneyTheme.colors.bgSurface) {
            BudgetEditContent(
                editing = null,
                choices = listOf(
                    BudgetChoiceUi(null, "", "bills", averageSen = 185_000L),
                    BudgetChoiceUi("expense.food", "Food & Drinks", "food", averageSen = 42_000L),
                    BudgetChoiceUi("expense.transport", "Transport", "transport", averageSen = 21_500L),
                    BudgetChoiceUi("expense.shopping", "Shopping", "shopping", averageSen = 18_000L),
                ),
                hideAmounts = false,
                onSave = { _, _ -> },
                onRemove = {},
                modifier = Modifier.padding(top = 16.dp),
            )
        }
    }
}

@Preview(widthDp = 384, showBackground = true)
@Composable
private fun BudgetEditExistingPreview() {
    val month = YearMonth.of(2026, 12)
    val today = LocalDate.of(2026, 12, 20)
    MoneyTheme {
        Surface(color = MoneyTheme.colors.bgSurface) {
            BudgetEditContent(
                editing = BudgetUi(
                    categoryId = "expense.food",
                    name = "Food & Drinks",
                    iconKey = "food",
                    progress = budgetProgress(60_000L, 42_000L, month, today),
                ),
                choices = emptyList(),
                hideAmounts = false,
                onSave = { _, _ -> },
                onRemove = {},
                modifier = Modifier.padding(top = 16.dp),
            )
        }
    }
}
