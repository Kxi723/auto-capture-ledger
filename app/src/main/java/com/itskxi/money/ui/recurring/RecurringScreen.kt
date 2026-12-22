package com.itskxi.money.ui.recurring

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itskxi.money.R
import com.itskxi.money.domain.MYR
import com.itskxi.money.domain.RecurringDraft
import com.itskxi.money.domain.RepeatUnit
import com.itskxi.money.domain.TransactionType
import com.itskxi.money.ui.add.AccountOption
import com.itskxi.money.ui.formatMoney
import com.itskxi.money.ui.icons.MoneyIcons
import com.itskxi.money.ui.theme.MoneyRadius
import com.itskxi.money.ui.theme.MoneyTheme
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val SameYearDateFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)
private val OtherYearDateFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)

private val HeaderMinHeight = 52.dp
private val HeaderButtonSize = 48.dp
private val HeaderIconSize = 20.dp
private val RuleCardMinHeight = 64.dp
private val RuleIconCircleSize = 38.dp
private val RuleIconSize = 18.dp
private val StoppedRowMinHeight = 40.dp
private val EmptyActionHeight = 44.dp

private sealed interface ActiveRecurringSheet {
    data object New : ActiveRecurringSheet
    data class Edit(val ruleId: String) : ActiveRecurringSheet
}

/**
 * The Recurring entries screen: top bar, list of running rules, collapsible stopped section,
 * empty state and modal bottom sheet for creating or editing a rule. Stateless with respect to
 * persistence; see [RecurringRoute].
 *
 * @param state current rules, accounts, categories, today's date and display preferences.
 * @param actions callbacks wired to [RecurringViewModel] and back navigation.
 */
@Composable
fun RecurringScreen(
    state: RecurringUiState,
    actions: RecurringActions,
    modifier: Modifier = Modifier,
) {
    val colors = MoneyTheme.colors
    var stoppedExpanded by rememberSaveable { mutableStateOf(false) }
    var activeSheet by remember { mutableStateOf<ActiveRecurringSheet?>(null) }

    val hasRunning = state.running.isNotEmpty()
    val hasStopped = state.stopped.isNotEmpty()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.bgCanvas),
    ) {
        RecurringHeader(
            onBack = actions.onBack,
            onAdd = { activeSheet = ActiveRecurringSheet.New },
        )

        when {
            state.loading -> Spacer(Modifier.weight(1f))
            !hasRunning && !hasStopped -> {
                RecurringEmptyState(
                    onAdd = { activeSheet = ActiveRecurringSheet.New },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                )
            }
            else -> {
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(state.running, key = { it.id }) { rule ->
                        RecurringRuleCard(
                            rule = rule,
                            stopped = false,
                            today = state.today,
                            hideAmounts = state.hideAmounts,
                            onClick = { activeSheet = ActiveRecurringSheet.Edit(rule.id) },
                        )
                    }

                    if (hasStopped) {
                        item(key = "stopped-header") {
                            StoppedSectionHeader(
                                count = state.stopped.size,
                                expanded = stoppedExpanded,
                                onToggle = { stoppedExpanded = !stoppedExpanded },
                            )
                        }
                        if (stoppedExpanded) {
                            items(state.stopped, key = { it.id }) { rule ->
                                RecurringRuleCard(
                                    rule = rule,
                                    stopped = true,
                                    today = state.today,
                                    hideAmounts = state.hideAmounts,
                                    onClick = { activeSheet = ActiveRecurringSheet.Edit(rule.id) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    when (val sheet = activeSheet) {
        ActiveRecurringSheet.New -> {
            RecurringFormSheet(
                editing = null,
                accounts = state.accounts,
                expenseCategories = state.expenseCategories,
                incomeCategories = state.incomeCategories,
                today = state.today,
                onSave = actions.onSave,
                onSetPaused = actions.onSetPaused,
                onDelete = actions.onDelete,
                onDismiss = { activeSheet = null },
            )
        }
        is ActiveRecurringSheet.Edit -> {
            val rule = state.running.firstOrNull { it.id == sheet.ruleId }
                ?: state.stopped.firstOrNull { it.id == sheet.ruleId }
            if (rule != null) {
                RecurringFormSheet(
                    editing = rule,
                    accounts = state.accounts,
                    expenseCategories = state.expenseCategories,
                    incomeCategories = state.incomeCategories,
                    today = state.today,
                    onSave = actions.onSave,
                    onSetPaused = actions.onSetPaused,
                    onDelete = actions.onDelete,
                    onDismiss = { activeSheet = null },
                )
            }
        }
        null -> Unit
    }
}

@Composable
private fun RecurringHeader(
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
                    contentDescription = stringResource(R.string.recurring_back_cd),
                    tint = colors.inkPrimary,
                    modifier = Modifier.size(HeaderIconSize),
                )
            }
            Text(
                text = stringResource(R.string.recurring_title),
                style = MoneyTheme.type.pageTitle,
                color = colors.inkPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            IconButton(
                onClick = onAdd,
                modifier = Modifier.size(HeaderButtonSize),
            ) {
                Icon(
                    imageVector = MoneyIcons.Plus,
                    contentDescription = stringResource(R.string.recurring_add_cd),
                    tint = colors.accentInk,
                    modifier = Modifier.size(HeaderIconSize),
                )
            }
        }
        HorizontalDivider(thickness = 1.dp, color = colors.borderHairline)
    }
}

@Composable
private fun RecurringRuleCard(
    rule: RecurringRuleUi,
    stopped: Boolean,
    today: LocalDate,
    hideAmounts: Boolean,
    onClick: () -> Unit,
) {
    val colors = MoneyTheme.colors
    val shape = RoundedCornerShape(MoneyRadius.Card)
    val icon = if (rule.draft.type == TransactionType.TRANSFER) {
        MoneyIcons.Transfer
    } else {
        MoneyIcons.byKey(rule.categoryIconKey)
    }

    val title = recurringRuleTitle(rule)
    val subtitle = if (stopped) {
        stringResource(
            if (rule.nextOn == null) R.string.recurring_status_ended else R.string.recurring_status_paused,
        )
    } else {
        val repeatText = repeatScheduleLabel(rule.draft.unit, rule.draft.every)
        val nextOn = rule.nextOn
        if (nextOn != null) {
            stringResource(R.string.recurring_meta_sep, repeatText, nextDateLabel(nextOn, today))
        } else {
            repeatText
        }
    }

    val amountText = recurringAmountText(rule, hideAmounts)
    val amountColor = recurringAmountColor(rule.draft.type, stopped)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = RuleCardMinHeight)
            .shadow(
                elevation = 1.dp,
                shape = shape,
                ambientColor = colors.inkPrimary.copy(alpha = 0.05f),
                spotColor = colors.inkPrimary.copy(alpha = 0.05f),
            )
            .clip(shape)
            .background(colors.bgSurface)
            .border(1.dp, colors.borderHairline, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(RuleIconCircleSize)
                .clip(CircleShape)
                .background(if (stopped) colors.bgSubtle else colors.bgAccentSoft),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (stopped) colors.inkSecondary else colors.accentInk,
                modifier = Modifier.size(RuleIconSize),
            )
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = colors.inkPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MoneyTheme.type.rowMeta.copy(fontSize = 12.sp, lineHeight = 15.sp),
                color = colors.inkMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Text(
            text = amountText,
            style = MoneyTheme.type.rowAmount.copy(fontSize = 14.5.sp, lineHeight = 18.sp),
            color = amountColor,
            maxLines = 1,
        )
    }
}

@Composable
private fun StoppedSectionHeader(
    count: Int,
    expanded: Boolean,
    onToggle: () -> Unit,
) {
    val colors = MoneyTheme.colors
    val toggleLabel = stringResource(
        if (expanded) R.string.recurring_stopped_collapse_cd else R.string.recurring_stopped_expand_cd,
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = StoppedRowMinHeight)
            .clip(RoundedCornerShape(MoneyRadius.Tile))
            .clickable(
                role = Role.Button,
                onClickLabel = toggleLabel,
                onClick = onToggle,
            )
            .padding(horizontal = 4.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = stringResource(R.string.recurring_stopped_header, count),
            fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = colors.inkMuted,
            maxLines = 1,
        )
        Icon(
            imageVector = if (expanded) MoneyIcons.ChevronUp else MoneyIcons.ChevronDown,
            contentDescription = null,
            tint = colors.inkMuted,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
private fun RecurringEmptyState(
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
            text = stringResource(R.string.recurring_empty_title),
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            color = colors.inkSecondary,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = stringResource(R.string.recurring_empty_body),
            fontSize = 13.sp,
            color = colors.inkMuted,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(16.dp))
        Button(
            onClick = onAdd,
            shape = RoundedCornerShape(MoneyRadius.Tile),
            colors = ButtonDefaults.buttonColors(
                containerColor = colors.accent,
                contentColor = colors.onAccent,
            ),
            modifier = Modifier.height(EmptyActionHeight),
        ) {
            Text(
                text = stringResource(R.string.recurring_empty_action),
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun recurringRuleTitle(rule: RecurringRuleUi): String {
    val note = rule.draft.note?.trim().orEmpty()
    if (note.isNotEmpty()) return note
    return when (rule.draft.type) {
        TransactionType.TRANSFER -> {
            val from = rule.accountName
            val to = rule.toAccountName.orEmpty()
            if (from.isNotBlank() && to.isNotBlank()) {
                stringResource(R.string.recurring_transfer_title, from, to)
            } else {
                stringResource(R.string.recurring_type_transfer)
            }
        }
        TransactionType.INCOME -> rule.categoryName?.takeIf { it.isNotBlank() }
            ?: stringResource(R.string.recurring_type_income)
        else -> rule.categoryName?.takeIf { it.isNotBlank() }
            ?: stringResource(R.string.recurring_type_expense)
    }
}

@Composable
private fun repeatScheduleLabel(unit: RepeatUnit, every: Int): String = when (unit) {
    RepeatUnit.WEEK -> pluralStringResource(R.plurals.recurring_every_week, every, every)
    RepeatUnit.MONTH -> pluralStringResource(R.plurals.recurring_every_month, every, every)
    RepeatUnit.YEAR -> pluralStringResource(R.plurals.recurring_every_year, every, every)
}

private fun nextDateLabel(nextOn: LocalDate, today: LocalDate): String =
    nextOn.format(if (nextOn.year == today.year) SameYearDateFormatter else OtherYearDateFormatter)

private fun recurringAmountText(rule: RecurringRuleUi, hideAmounts: Boolean): String = when (rule.draft.type) {
    TransactionType.EXPENSE -> formatMoney(-rule.draft.amountSen, rule.currency, hide = hideAmounts)
    TransactionType.INCOME -> formatMoney(rule.draft.amountSen, rule.currency, hide = hideAmounts, signed = true)
    else -> formatMoney(rule.draft.amountSen, rule.currency, hide = hideAmounts)
}

@Composable
private fun recurringAmountColor(type: TransactionType, stopped: Boolean): Color {
    val colors = MoneyTheme.colors
    if (stopped) return colors.inkMuted
    return when (type) {
        TransactionType.EXPENSE -> colors.inkPrimary
        TransactionType.INCOME -> colors.accentInk
        else -> colors.inkSecondary
    }
}

@Preview(widthDp = 384, heightDp = 832, showBackground = true)
@Composable
private fun RecurringScreenPreview() {
    val today = LocalDate.of(2026, 12, 20)
    MoneyTheme {
        RecurringScreen(
            state = RecurringUiState(
                loading = false,
                today = today,
                accounts = listOf(
                    AccountOption("acc-savings", "Savings", MYR),
                    AccountOption("acc-ewallet", "E-wallet", MYR),
                ),
                running = listOf(
                    RecurringRuleUi(
                        id = "r-phone",
                        draft = RecurringDraft(
                            type = TransactionType.EXPENSE,
                            amountSen = 4_800L,
                            categoryId = "expense.bills.mobile",
                            accountId = "acc-ewallet",
                            note = "Phone bill",
                            unit = RepeatUnit.MONTH,
                            every = 1,
                            startOn = LocalDate.of(2026, 1, 25),
                        ),
                        categoryName = "Mobile Plan",
                        categoryIconKey = "bills",
                        accountName = "E-wallet",
                        toAccountName = null,
                        currency = MYR,
                        nextOn = LocalDate.of(2026, 12, 25),
                        paused = false,
                    ),
                    RecurringRuleUi(
                        id = "r-transfer",
                        draft = RecurringDraft(
                            type = TransactionType.TRANSFER,
                            amountSen = 30_000L,
                            categoryId = null,
                            accountId = "acc-savings",
                            toAccountId = "acc-ewallet",
                            note = null,
                            unit = RepeatUnit.MONTH,
                            every = 1,
                            startOn = LocalDate.of(2026, 1, 28),
                        ),
                        categoryName = null,
                        categoryIconKey = null,
                        accountName = "Savings",
                        toAccountName = "E-wallet",
                        currency = MYR,
                        nextOn = LocalDate.of(2026, 12, 28),
                        paused = false,
                    ),
                    RecurringRuleUi(
                        id = "r-rent",
                        draft = RecurringDraft(
                            type = TransactionType.EXPENSE,
                            amountSen = 80_000L,
                            categoryId = "expense.home.rent",
                            accountId = "acc-savings",
                            note = "Rent",
                            unit = RepeatUnit.MONTH,
                            every = 1,
                            startOn = LocalDate.of(2026, 1, 1),
                        ),
                        categoryName = "Rent",
                        categoryIconKey = "home",
                        accountName = "Savings",
                        toAccountName = null,
                        currency = MYR,
                        nextOn = LocalDate.of(2027, 1, 1),
                        paused = false,
                    ),
                    RecurringRuleUi(
                        id = "r-allowance",
                        draft = RecurringDraft(
                            type = TransactionType.INCOME,
                            amountSen = 120_000L,
                            categoryId = "income.salary.allowance",
                            accountId = "acc-savings",
                            note = "Allowance",
                            unit = RepeatUnit.MONTH,
                            every = 1,
                            startOn = LocalDate.of(2026, 1, 1),
                        ),
                        categoryName = "Allowance",
                        categoryIconKey = "salary",
                        accountName = "Savings",
                        toAccountName = null,
                        currency = MYR,
                        nextOn = LocalDate.of(2027, 1, 1),
                        paused = false,
                    ),
                ),
                stopped = listOf(
                    RecurringRuleUi(
                        id = "r-gym",
                        draft = RecurringDraft(
                            type = TransactionType.EXPENSE,
                            amountSen = 12_000L,
                            categoryId = "expense.health.fitness",
                            accountId = "acc-ewallet",
                            note = "Gym",
                            unit = RepeatUnit.MONTH,
                            every = 1,
                            startOn = LocalDate.of(2026, 3, 5),
                        ),
                        categoryName = "Fitness",
                        categoryIconKey = "health",
                        accountName = "E-wallet",
                        toAccountName = null,
                        currency = MYR,
                        nextOn = LocalDate.of(2027, 1, 5),
                        paused = true,
                    ),
                ),
            ),
            actions = RecurringActions(),
        )
    }
}

@Preview(widthDp = 384, heightDp = 832, showBackground = true)
@Composable
private fun RecurringScreenEmptyPreview() {
    MoneyTheme {
        RecurringScreen(
            state = RecurringUiState(
                loading = false,
                today = LocalDate.of(2026, 12, 20),
            ),
            actions = RecurringActions(),
        )
    }
}
