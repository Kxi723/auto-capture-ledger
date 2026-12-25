package com.itskxi.money.ui.budgets

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itskxi.money.R
import com.itskxi.money.domain.BudgetStatus
import com.itskxi.money.domain.budgetProgress
import com.itskxi.money.ui.formatMoney
import com.itskxi.money.ui.icons.MoneyIcons
import com.itskxi.money.ui.theme.MoneyRadius
import com.itskxi.money.ui.theme.MoneyTheme
import java.time.LocalDate
import java.time.YearMonth

private val HeaderMinHeight = 52.dp
private val HeaderButtonSize = 48.dp
private val HeaderIconSize = 20.dp
private val CategoryIconCircleSize = 34.dp
private val CategoryIconSize = 18.dp
private val EmptyActionHeight = 44.dp
private val AlertsRowMinHeight = 56.dp

private sealed interface ActiveBudgetSheet {
    data object New : ActiveBudgetSheet
    data class Edit(val categoryId: String?) : ActiveBudgetSheet
}

/**
 * The monthly Budgets screen: top bar, overall spending budget card, per-category budgets card,
 * alert toggle card, empty state, and modal bottom sheet for adding or editing a budget.
 * Stateless with respect to persistence; see [BudgetsRoute].
 *
 * @param state current month's budgets, remaining choices, alert toggle and display preferences.
 * @param actions callbacks wired to [BudgetsViewModel] and back navigation.
 * @param modifier layout modifier from the navigation host.
 */
@Composable
fun BudgetsScreen(
    state: BudgetsUiState,
    actions: BudgetsActions,
    modifier: Modifier = Modifier,
) {
    val colors = MoneyTheme.colors
    var activeSheet by remember { mutableStateOf<ActiveBudgetSheet?>(null) }

    val hasBudgets = state.budgets.total != null || state.budgets.categories.isNotEmpty()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.bgCanvas),
    ) {
        BudgetsHeader(
            canAdd = state.choices.isNotEmpty(),
            onBack = actions.onBack,
            onAdd = { activeSheet = ActiveBudgetSheet.New },
        )

        when {
            state.loading -> Spacer(Modifier.weight(1f))
            !hasBudgets -> {
                BudgetsEmptyState(
                    canAdd = state.choices.isNotEmpty(),
                    onAdd = { activeSheet = ActiveBudgetSheet.New },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                )
            }
            else -> {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    state.budgets.total?.let { total ->
                        TotalBudgetCard(
                            budget = total,
                            hideAmounts = state.hideAmounts,
                            onClick = { activeSheet = ActiveBudgetSheet.Edit(null) },
                        )
                    }

                    if (state.budgets.categories.isNotEmpty()) {
                        CategoryBudgetsCard(
                            budgets = state.budgets.categories,
                            hideAmounts = state.hideAmounts,
                            onEdit = { budget -> activeSheet = ActiveBudgetSheet.Edit(budget.categoryId) },
                        )
                    }

                    BudgetAlertsCard(
                        alertsOn = state.alertsOn,
                        onToggle = actions.onSetAlerts,
                    )
                }
            }
        }
    }

    when (val sheet = activeSheet) {
        ActiveBudgetSheet.New -> {
            if (state.choices.isNotEmpty()) {
                BudgetEditSheet(
                    editing = null,
                    choices = state.choices,
                    hideAmounts = state.hideAmounts,
                    onSave = actions.onSetBudget,
                    onRemove = {},
                    onDismiss = { activeSheet = null },
                )
            }
        }
        is ActiveBudgetSheet.Edit -> {
            val editing = state.budgets.all.firstOrNull { it.categoryId == sheet.categoryId }
            if (editing != null) {
                BudgetEditSheet(
                    editing = editing,
                    choices = emptyList(),
                    hideAmounts = state.hideAmounts,
                    onSave = actions.onSetBudget,
                    onRemove = { actions.onRemoveBudget(editing.categoryId) },
                    onDismiss = { activeSheet = null },
                )
            }
        }
        null -> Unit
    }
}

@Composable
private fun BudgetsHeader(
    canAdd: Boolean,
    onBack: () -> Unit,
    onAdd: () -> Unit,
) {
    val colors = MoneyTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.bgSurface),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = HeaderMinHeight)
                .padding(horizontal = 4.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.size(HeaderButtonSize),
            ) {
                Icon(
                    imageVector = MoneyIcons.ChevronLeft,
                    contentDescription = stringResource(R.string.budgets_back_cd),
                    tint = colors.inkPrimary,
                    modifier = Modifier.size(HeaderIconSize),
                )
            }
            Text(
                text = stringResource(R.string.budgets_title),
                style = MoneyTheme.type.pageTitle,
                color = colors.inkPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (canAdd) {
                IconButton(
                    onClick = onAdd,
                    modifier = Modifier.size(HeaderButtonSize),
                ) {
                    Icon(
                        imageVector = MoneyIcons.Plus,
                        contentDescription = stringResource(R.string.budgets_add_cd),
                        tint = colors.accentInk,
                        modifier = Modifier.size(HeaderIconSize),
                    )
                }
            }
        }
        HorizontalDivider(thickness = 1.dp, color = colors.borderHairline)
    }
}

@Composable
private fun BudgetsCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = MoneyTheme.colors
    val shape = RoundedCornerShape(MoneyRadius.Card)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .shadow(
                elevation = 1.dp,
                shape = shape,
                ambientColor = colors.inkPrimary.copy(alpha = 0.05f),
                spotColor = colors.inkPrimary.copy(alpha = 0.05f),
            )
            .clip(shape)
            .background(colors.bgSurface)
            .border(1.dp, colors.borderHairline, shape),
        content = content,
    )
}

@Composable
private fun TotalBudgetCard(
    budget: BudgetUi,
    hideAmounts: Boolean,
    onClick: () -> Unit,
) {
    val colors = MoneyTheme.colors
    val progress = budget.progress
    val isOver = progress.status == BudgetStatus.Over

    BudgetsCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button, onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 16.dp),
        ) {
            Text(
                text = stringResource(R.string.budgets_total),
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.inkSecondary,
                maxLines = 1,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = budgetRemainingText(progress, hideAmounts),
                style = MoneyTheme.type.assetsAmount,
                color = if (isOver) colors.accentPressed else colors.inkPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(10.dp))
            BudgetBar(
                progress = progress,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = stringResource(
                        R.string.budgets_of,
                        formatMoney(progress.spentSen, hide = hideAmounts),
                        formatMoney(progress.limitSen, hide = hideAmounts),
                    ),
                    style = MoneyTheme.type.rowMeta.copy(fontSize = 12.5.sp, lineHeight = 16.sp),
                    color = colors.inkMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                progress.perDaySen?.let { perDay ->
                    Text(
                        text = stringResource(
                            R.string.budgets_per_day,
                            formatMoney(perDay, hide = hideAmounts),
                        ),
                        style = MoneyTheme.type.rowMeta.copy(
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            lineHeight = 16.sp,
                        ),
                        color = colors.inkSecondary,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun CategoryBudgetsCard(
    budgets: List<BudgetUi>,
    hideAmounts: Boolean,
    onEdit: (BudgetUi) -> Unit,
) {
    val colors = MoneyTheme.colors
    BudgetsCard {
        budgets.forEachIndexed { index, budget ->
            CategoryBudgetRow(
                budget = budget,
                hideAmounts = hideAmounts,
                onClick = { onEdit(budget) },
            )
            if (index < budgets.lastIndex) {
                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    thickness = 1.dp,
                    color = colors.borderHairline,
                )
            }
        }
    }
}

@Composable
private fun CategoryBudgetRow(
    budget: BudgetUi,
    hideAmounts: Boolean,
    onClick: () -> Unit,
) {
    val colors = MoneyTheme.colors
    val progress = budget.progress
    val isOver = progress.status == BudgetStatus.Over

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 13.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(CategoryIconCircleSize)
                    .clip(CircleShape)
                    .background(colors.bgAccentSoft),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = MoneyIcons.byKey(budget.iconKey),
                    contentDescription = null,
                    tint = colors.accentInk,
                    modifier = Modifier.size(CategoryIconSize),
                )
            }
            Text(
                text = budget.name,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.inkPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = budgetRemainingText(progress, hideAmounts),
                style = MoneyTheme.type.rowAmount,
                color = if (isOver) colors.accentPressed else colors.inkPrimary,
                maxLines = 1,
            )
        }
        Spacer(Modifier.height(8.dp))
        BudgetBar(
            progress = progress,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = stringResource(
                R.string.budgets_of,
                formatMoney(progress.spentSen, hide = hideAmounts),
                formatMoney(progress.limitSen, hide = hideAmounts),
            ),
            style = MoneyTheme.type.rowMeta.copy(fontSize = 12.sp, lineHeight = 15.sp),
            color = colors.inkMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun BudgetAlertsCard(
    alertsOn: Boolean,
    onToggle: (Boolean) -> Unit,
) {
    val colors = MoneyTheme.colors
    BudgetsCard {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = AlertsRowMinHeight)
                .toggleable(
                    value = alertsOn,
                    role = Role.Switch,
                    onValueChange = onToggle,
                )
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.budgets_alerts_title),
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.inkPrimary,
                    maxLines = 1,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = stringResource(R.string.budgets_alerts_body),
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    color = colors.inkMuted,
                )
            }
            Switch(
                checked = alertsOn,
                onCheckedChange = null,
                colors = SwitchDefaults.colors(
                    checkedTrackColor = colors.accent,
                    checkedThumbColor = colors.onAccent,
                ),
            )
        }
    }
}

@Composable
private fun BudgetsEmptyState(
    canAdd: Boolean,
    onAdd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MoneyTheme.colors
    Column(
        modifier = modifier.padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = stringResource(R.string.budgets_empty_body),
            fontSize = 14.5.sp,
            lineHeight = 20.sp,
            color = colors.inkSecondary,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(16.dp))
        Button(
            onClick = onAdd,
            enabled = canAdd,
            shape = RoundedCornerShape(MoneyRadius.Tile),
            colors = ButtonDefaults.buttonColors(
                containerColor = colors.accent,
                contentColor = colors.onAccent,
            ),
            modifier = Modifier.height(EmptyActionHeight),
        ) {
            Text(
                text = stringResource(R.string.budgets_empty_action),
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Preview(widthDp = 384, heightDp = 832, showBackground = true)
@Composable
private fun BudgetsScreenPreview() {
    val month = YearMonth.of(2026, 12)
    val today = LocalDate.of(2026, 12, 20)
    MoneyTheme {
        BudgetsScreen(
            state = BudgetsUiState(
                loading = false,
                budgets = MonthBudgets(
                    month = month,
                    spentSen = 124_050L,
                    total = BudgetUi(
                        categoryId = null,
                        name = "",
                        iconKey = "bills",
                        progress = budgetProgress(200_000L, 124_050L, month, today),
                    ),
                    categories = listOf(
                        BudgetUi(
                            categoryId = "expense.transport",
                            name = "Transport",
                            iconKey = "transport",
                            progress = budgetProgress(25_000L, 26_200L, month, today),
                        ),
                        BudgetUi(
                            categoryId = "expense.food",
                            name = "Food & Drinks",
                            iconKey = "food",
                            progress = budgetProgress(60_000L, 46_000L, month, today),
                        ),
                        BudgetUi(
                            categoryId = "expense.shopping",
                            name = "Shopping",
                            iconKey = "shopping",
                            progress = budgetProgress(30_000L, 14_500L, month, today),
                        ),
                    ),
                ),
                choices = listOf(
                    BudgetChoiceUi("expense.entertainment", "Entertainment", "entertainment", 15_000L),
                ),
                alertsOn = true,
            ),
            actions = BudgetsActions(),
        )
    }
}

@Preview(widthDp = 384, heightDp = 832, showBackground = true)
@Composable
private fun BudgetsScreenEmptyPreview() {
    MoneyTheme {
        BudgetsScreen(
            state = BudgetsUiState(
                loading = false,
                budgets = MonthBudgets(YearMonth.of(2026, 12)),
                choices = listOf(
                    BudgetChoiceUi(null, "", "bills", 185_000L),
                    BudgetChoiceUi("expense.food", "Food & Drinks", "food", 42_000L),
                ),
            ),
            actions = BudgetsActions(),
        )
    }
}
