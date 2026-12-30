package com.itskxi.money.ui.recurring

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itskxi.money.R
import com.itskxi.money.domain.ADD_SHEET_TYPES
import com.itskxi.money.domain.Currencies
import com.itskxi.money.domain.ENTRY_NOTE_MAX
import com.itskxi.money.domain.MYR
import com.itskxi.money.domain.REPEAT_EVERY_MAX
import com.itskxi.money.domain.RecurringDraft
import com.itskxi.money.domain.RepeatUnit
import com.itskxi.money.domain.TransactionType
import com.itskxi.money.domain.amountInputText
import com.itskxi.money.domain.nextRepeat
import com.itskxi.money.domain.parseAmountSen
import com.itskxi.money.domain.problems
import com.itskxi.money.domain.symbolOf
import com.itskxi.money.ui.add.AccountOption
import com.itskxi.money.ui.add.AccountPickerSheet
import com.itskxi.money.ui.add.CategoryGrid
import com.itskxi.money.ui.add.CategoryOption
import com.itskxi.money.ui.icons.MoneyIcons
import com.itskxi.money.ui.theme.MoneyRadius
import com.itskxi.money.ui.theme.MoneyTheme
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private const val MILLIS_PER_DAY = 86_400_000L
private val FormDateFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)

private val SegmentMinHeight = 40.dp
private val SelectorRowMinHeight = 48.dp
private val StepperButtonSize = 40.dp
private val ActionButtonMinHeight = 40.dp
private val SaveButtonHeight = 48.dp

private enum class ActiveAccountPicker { PRIMARY, TO }
private enum class ActiveDatePicker { START, END }

/**
 * Modal bottom sheet for creating a new recurring entry or editing an existing one.
 *
 * @param editing rule being edited, or null when creating a new rule.
 * @param accounts active accounts available in the account picker.
 * @param expenseCategories expense category tree for the category picker.
 * @param incomeCategories income category tree for the category picker.
 * @param today reference local date used as default start date and for the next-date preview.
 * @param onSave called with the edited rule id (or null) and validated [RecurringDraft].
 * @param onSetPaused pauses or resumes the edited rule.
 * @param onDelete deletes the edited rule directly (the route offers Undo).
 * @param onDismiss closes the sheet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecurringFormSheet(
    editing: RecurringRuleUi?,
    accounts: List<AccountOption>,
    expenseCategories: List<CategoryOption>,
    incomeCategories: List<CategoryOption>,
    today: LocalDate,
    onSave: (ruleId: String?, draft: RecurringDraft) -> Unit,
    onSetPaused: (ruleId: String, paused: Boolean) -> Unit,
    onDelete: (ruleId: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MoneyTheme.colors.bgSurface,
    ) {
        RecurringFormContent(
            editing = editing,
            accounts = accounts,
            expenseCategories = expenseCategories,
            incomeCategories = incomeCategories,
            today = today,
            onSave = { ruleId, draft ->
                onSave(ruleId, draft)
                onDismiss()
            },
            onSetPaused = { ruleId, paused ->
                onSetPaused(ruleId, paused)
                onDismiss()
            },
            onDelete = { ruleId ->
                onDelete(ruleId)
                onDismiss()
            },
        )
    }
}

/**
 * Scrollable form body shared by [RecurringFormSheet] and screenshot tests.
 *
 * @param editing rule being edited, or null when adding a new rule.
 * @param accounts active accounts offered in the picker.
 * @param expenseCategories expense category tree for the category picker.
 * @param incomeCategories income category tree for the category picker.
 * @param today reference local date for default start date and next-date preview.
 * @param onSave called when Save is tapped with a valid draft.
 * @param onSetPaused called when Pause or Resume is tapped in edit mode.
 * @param onDelete called when Delete is tapped in edit mode.
 */
@Composable
fun RecurringFormContent(
    editing: RecurringRuleUi?,
    accounts: List<AccountOption>,
    expenseCategories: List<CategoryOption>,
    incomeCategories: List<CategoryOption>,
    today: LocalDate,
    onSave: (ruleId: String?, draft: RecurringDraft) -> Unit,
    onSetPaused: (ruleId: String, paused: Boolean) -> Unit,
    onDelete: (ruleId: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MoneyTheme.colors
    val isEdit = editing != null
    val formKey = editing?.id ?: "new"

    var selectedTypeName by rememberSaveable(formKey) {
        mutableStateOf((editing?.draft?.type ?: TransactionType.EXPENSE).name)
    }
    val selectedType = remember(selectedTypeName) { TransactionType.valueOf(selectedTypeName) }
    val isTransfer = selectedType == TransactionType.TRANSFER

    var amountText by rememberSaveable(formKey) {
        mutableStateOf(editing?.draft?.amountSen?.let(::amountInputText).orEmpty())
    }
    var selectedCategoryId by rememberSaveable(formKey) {
        mutableStateOf(editing?.draft?.categoryId)
    }
    var selectedAccountId by rememberSaveable(formKey) {
        mutableStateOf(editing?.draft?.accountId ?: accounts.firstOrNull()?.id)
    }
    var selectedToAccountId by rememberSaveable(formKey) {
        mutableStateOf(editing?.draft?.toAccountId)
    }
    var unitName by rememberSaveable(formKey) {
        mutableStateOf((editing?.draft?.unit ?: RepeatUnit.MONTH).name)
    }
    val unit = remember(unitName) { RepeatUnit.valueOf(unitName) }

    var every by rememberSaveable(formKey) {
        mutableIntStateOf((editing?.draft?.every ?: 1).coerceIn(1, REPEAT_EVERY_MAX))
    }
    var startOnIso by rememberSaveable(formKey) {
        mutableStateOf((editing?.draft?.startOn ?: today).toString())
    }
    val startOn = remember(startOnIso) { LocalDate.parse(startOnIso) }

    var endOnIso by rememberSaveable(formKey) {
        mutableStateOf(editing?.draft?.endOn?.toString())
    }
    val endOn = remember(endOnIso) { endOnIso?.let(LocalDate::parse) }

    var note by rememberSaveable(formKey) {
        mutableStateOf(editing?.draft?.note.orEmpty())
    }
    var needsConfirm by rememberSaveable(formKey) {
        mutableStateOf(editing?.draft?.needsConfirm ?: false)
    }

    var showCategoryPicker by remember { mutableStateOf(false) }
    var activeAccountPicker by remember { mutableStateOf<ActiveAccountPicker?>(null) }
    var activeDatePicker by remember { mutableStateOf<ActiveDatePicker?>(null) }

    val categories = when (selectedType) {
        TransactionType.EXPENSE -> expenseCategories
        TransactionType.INCOME -> incomeCategories
        else -> emptyList()
    }
    val selectedCategory = remember(selectedCategoryId, categories) {
        selectedCategoryId?.let { id -> findCategory(id, categories) }
    }
    val categoryDisplayName = selectedCategory?.name
        ?: editing?.takeIf { !isTransfer && it.draft.categoryId == selectedCategoryId }
            ?.categoryName?.takeIf { it.isNotBlank() }
    val categoryIconKey = selectedCategory?.iconKey
        ?: editing?.takeIf { !isTransfer && it.draft.categoryId == selectedCategoryId }
            ?.categoryIconKey

    val isArchivedEditedAccount = editing != null &&
        selectedAccountId == editing.draft.accountId &&
        accounts.none { it.id == selectedAccountId }
    val effectiveAccountId = selectedAccountId?.takeIf { id ->
        accounts.any { it.id == id } || isArchivedEditedAccount
    }
    val selectedAccountOption = accounts.firstOrNull { it.id == effectiveAccountId }
    val accountDisplayName = selectedAccountOption?.name
        ?: editing?.takeIf { it.draft.accountId == effectiveAccountId }
            ?.accountName?.takeIf { it.isNotBlank() }

    val isArchivedEditedToAccount = editing != null &&
        selectedToAccountId == editing.draft.toAccountId &&
        accounts.none { it.id == selectedToAccountId }
    val effectiveToAccountId = selectedToAccountId?.takeIf { id ->
        accounts.any { it.id == id } || isArchivedEditedToAccount
    }
    val toAccountDisplayName = accounts.firstOrNull { it.id == effectiveToAccountId }?.name
        ?: editing?.takeIf { it.draft.toAccountId == effectiveToAccountId }
            ?.toAccountName?.takeIf { it.isNotBlank() }

    val activeCurrency = selectedAccountOption?.currency
        ?: editing?.takeIf { it.draft.accountId == effectiveAccountId }?.currency
        ?: Currencies.home
    val currencyPrefix = symbolOf(activeCurrency)

    val parsedAmountSen = parseAmountSen(amountText)?.takeIf { it > 0L }
    val amountError = amountText.isNotBlank() && parsedAmountSen == null

    val draft = RecurringDraft(
        type = selectedType,
        amountSen = parsedAmountSen ?: 0L,
        categoryId = if (isTransfer) null else selectedCategoryId,
        accountId = effectiveAccountId,
        toAccountId = if (isTransfer) effectiveToAccountId else null,
        note = note.trim().take(ENTRY_NOTE_MAX).ifEmpty { null },
        unit = unit,
        every = every,
        startOn = startOn,
        endOn = endOn,
        needsConfirm = needsConfirm,
    )
    val canSave = draft.problems().isEmpty()

    val fromAccountOptions = remember(accounts, effectiveToAccountId, isTransfer) {
        if (isTransfer) accounts.filter { it.id != effectiveToAccountId } else accounts
    }
    val toAccountOptions = remember(accounts, effectiveAccountId) {
        accounts.filter { it.id != effectiveAccountId }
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
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = stringResource(
                if (isEdit) R.string.recurring_form_title_edit else R.string.recurring_form_title_new,
            ),
            style = MoneyTheme.type.pageTitle,
            color = colors.inkPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )

        SegmentedRow(
            options = ADD_SHEET_TYPES,
            selected = selectedType,
            labelFor = { recurringTypeLabel(it) },
            onSelect = { newType ->
                if (newType != selectedType) {
                    selectedTypeName = newType.name
                    selectedCategoryId = null
                    if (newType == TransactionType.TRANSFER &&
                        (selectedToAccountId == null || selectedToAccountId == effectiveAccountId)
                    ) {
                        selectedToAccountId = accounts.firstOrNull { it.id != effectiveAccountId }?.id
                    }
                }
            },
        )

        OutlinedTextField(
            value = amountText,
            onValueChange = { amountText = it },
            label = { Text(stringResource(R.string.recurring_form_amount_label)) },
            prefix = { Text(currencyPrefix) },
            singleLine = true,
            isError = amountError,
            textStyle = MoneyTheme.type.rowAmount.copy(
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.inkPrimary,
            ),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.fillMaxWidth(),
        )

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!isTransfer) {
                FormSelectorRow(
                    icon = categoryIconKey?.let(MoneyIcons::byKey) ?: MoneyIcons.Tag,
                    iconTint = if (categoryDisplayName != null) colors.accentInk else colors.inkMuted,
                    label = stringResource(R.string.recurring_form_category),
                    value = categoryDisplayName ?: stringResource(R.string.recurring_form_choose_category),
                    isPlaceholder = categoryDisplayName == null,
                    enabled = categories.isNotEmpty(),
                    onClick = { showCategoryPicker = true },
                )
            }

            FormSelectorRow(
                icon = MoneyIcons.Card,
                label = stringResource(
                    if (isTransfer) R.string.recurring_form_from else R.string.recurring_form_account,
                ),
                value = accountDisplayName ?: stringResource(
                    if (accounts.isEmpty()) {
                        R.string.recurring_form_no_accounts
                    } else {
                        R.string.recurring_form_select_account
                    },
                ),
                isPlaceholder = accountDisplayName == null,
                enabled = fromAccountOptions.isNotEmpty(),
                onClick = { activeAccountPicker = ActiveAccountPicker.PRIMARY },
            )

            if (isTransfer) {
                FormSelectorRow(
                    icon = MoneyIcons.Card,
                    label = stringResource(R.string.recurring_form_to),
                    value = toAccountDisplayName ?: stringResource(
                        if (accounts.isEmpty()) {
                            R.string.recurring_form_no_accounts
                        } else {
                            R.string.recurring_form_select_account
                        },
                    ),
                    isPlaceholder = toAccountDisplayName == null,
                    enabled = toAccountOptions.isNotEmpty(),
                    onClick = { activeAccountPicker = ActiveAccountPicker.TO },
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            RepeatEveryRow(
                every = every,
                onDecrease = { every = (every - 1).coerceAtLeast(1) },
                onIncrease = { every = (every + 1).coerceAtMost(REPEAT_EVERY_MAX) },
            )
            SegmentedRow(
                options = RepeatUnit.entries,
                selected = unit,
                labelFor = { repeatUnitLabel(it) },
                onSelect = { unitName = it.name },
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            FormSelectorRow(
                icon = MoneyIcons.Calendar,
                label = stringResource(R.string.recurring_form_starts),
                value = startOn.format(FormDateFormatter),
                isPlaceholder = false,
                enabled = true,
                onClick = { activeDatePicker = ActiveDatePicker.START },
            )
            FormSelectorRow(
                icon = MoneyIcons.Calendar,
                label = stringResource(R.string.recurring_form_ends),
                value = endOn?.format(FormDateFormatter) ?: stringResource(R.string.recurring_form_never),
                isPlaceholder = endOn == null,
                enabled = true,
                onClick = { activeDatePicker = ActiveDatePicker.END },
                trailingAction = if (endOn != null) {
                    {
                        IconButton(
                            onClick = { endOnIso = null },
                            modifier = Modifier.size(StepperButtonSize),
                        ) {
                            Icon(
                                imageVector = MoneyIcons.X,
                                contentDescription = stringResource(R.string.recurring_form_clear_end_cd),
                                tint = colors.inkMuted,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                } else {
                    null
                },
            )
        }

        OutlinedTextField(
            value = note,
            onValueChange = { updated ->
                if (updated.length <= ENTRY_NOTE_MAX) note = updated
            },
            label = { Text(stringResource(R.string.recurring_form_note_label)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier.fillMaxWidth(),
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = SelectorRowMinHeight)
                .clip(RoundedCornerShape(MoneyRadius.Tile))
                .toggleable(
                    value = needsConfirm,
                    role = Role.Switch,
                    onValueChange = { needsConfirm = it },
                )
                .padding(vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.recurring_form_confirm_title),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.inkPrimary,
                )
                Text(
                    text = stringResource(R.string.recurring_form_confirm_body),
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    color = colors.inkMuted,
                )
            }
            Switch(
                checked = needsConfirm,
                onCheckedChange = null,
                colors = SwitchDefaults.colors(
                    checkedTrackColor = colors.accent,
                    checkedThumbColor = colors.onAccent,
                ),
            )
        }

        if (canSave) {
            val nextDate = nextRepeat(startOn, unit, every, endOn, today)
            Text(
                text = if (nextDate != null) {
                    stringResource(R.string.recurring_form_next, nextDate.format(FormDateFormatter))
                } else {
                    stringResource(R.string.recurring_form_no_dates_left)
                },
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Medium,
                color = colors.inkMuted,
            )
        }

        Button(
            onClick = { onSave(editing?.id, draft) },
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
                text = stringResource(R.string.recurring_form_save),
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
            )
        }

        if (editing != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (editing.nextOn != null) {
                    TextButton(
                        onClick = { onSetPaused(editing.id, !editing.paused) },
                        modifier = Modifier.defaultMinSize(minHeight = ActionButtonMinHeight),
                    ) {
                        Text(
                            text = stringResource(
                                if (editing.paused) R.string.recurring_form_resume else R.string.recurring_form_pause,
                            ),
                            color = colors.accentInk,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
                TextButton(
                    onClick = { onDelete(editing.id) },
                    modifier = Modifier.defaultMinSize(minHeight = ActionButtonMinHeight),
                ) {
                    Text(
                        text = stringResource(R.string.recurring_form_delete),
                        color = colors.danger,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }

    if (showCategoryPicker) {
        CategoryPickerSheet(
            categories = categories,
            selectedCategoryId = selectedCategoryId,
            onSelectCategory = { tappedId ->
                val isSelectedChild = selectedCategoryId == tappedId && categories.none { it.id == tappedId }
                selectedCategoryId = if (isSelectedChild) topCategoryIdOf(tappedId, categories) else tappedId
            },
            onDismiss = { showCategoryPicker = false },
        )
    }

    when (activeAccountPicker) {
        ActiveAccountPicker.PRIMARY -> {
            AccountPickerSheet(
                title = stringResource(
                    if (isTransfer) R.string.recurring_form_from else R.string.recurring_form_account,
                ),
                accounts = fromAccountOptions,
                selectedAccountId = effectiveAccountId,
                onSelect = { selectedAccountId = it },
                onDismiss = { activeAccountPicker = null },
            )
        }
        ActiveAccountPicker.TO -> {
            AccountPickerSheet(
                title = stringResource(R.string.recurring_form_to),
                accounts = toAccountOptions,
                selectedAccountId = effectiveToAccountId,
                onSelect = { selectedToAccountId = it },
                onDismiss = { activeAccountPicker = null },
            )
        }
        null -> Unit
    }

    when (activeDatePicker) {
        ActiveDatePicker.START -> {
            RecurringDatePickerDialog(
                initialDate = startOn,
                minDate = null,
                onConfirm = { picked ->
                    startOnIso = picked.toString()
                    activeDatePicker = null
                },
                onDismiss = { activeDatePicker = null },
            )
        }
        ActiveDatePicker.END -> {
            RecurringDatePickerDialog(
                initialDate = endOn?.takeIf { !it.isBefore(startOn) } ?: startOn,
                minDate = startOn,
                onConfirm = { picked ->
                    endOnIso = picked.toString()
                    activeDatePicker = null
                },
                onDismiss = { activeDatePicker = null },
            )
        }
        null -> Unit
    }
}

@Composable
internal fun <T> SegmentedRow(
    options: List<T>,
    selected: T,
    labelFor: @Composable (T) -> String,
    onSelect: (T) -> Unit,
) {
    val colors = MoneyTheme.colors
    val containerShape = RoundedCornerShape(MoneyRadius.Tile)
    val pillShape = RoundedCornerShape(10.dp)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(containerShape)
            .background(colors.bgSubtle)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        options.forEach { option ->
            val active = option == selected
            Box(
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = SegmentMinHeight)
                    .then(
                        if (active) {
                            Modifier.shadow(
                                elevation = 1.dp,
                                shape = pillShape,
                                ambientColor = colors.shade.copy(alpha = 0.08f),
                                spotColor = colors.shade.copy(alpha = 0.08f),
                            )
                        } else {
                            Modifier
                        },
                    )
                    .clip(pillShape)
                    .background(if (active) colors.bgSurface else colors.bgSubtle)
                    .semantics { this.selected = active }
                    .clickable(role = Role.Tab) { onSelect(option) }
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = labelFor(option),
                    fontSize = 13.sp,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold,
                    color = if (active) colors.accentInk else colors.inkSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun RepeatEveryRow(
    every: Int,
    onDecrease: () -> Unit,
    onIncrease: () -> Unit,
) {
    val colors = MoneyTheme.colors
    val shape = RoundedCornerShape(MoneyRadius.Tile)
    val canDecrease = every > 1
    val canIncrease = every < REPEAT_EVERY_MAX

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = SelectorRowMinHeight)
            .clip(shape)
            .background(colors.bgCanvas)
            .border(1.dp, colors.borderHairline, shape)
            .padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            imageVector = MoneyIcons.Repeat,
            contentDescription = null,
            tint = colors.inkMuted,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = stringResource(R.string.recurring_form_every),
            fontSize = 13.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = colors.inkSecondary,
            maxLines = 1,
            modifier = Modifier.weight(1f),
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            StepperButton(
                symbol = "\u2212",
                description = stringResource(R.string.recurring_every_decrease_cd),
                enabled = canDecrease,
                onClick = onDecrease,
            )
            Text(
                text = every.toString(),
                style = MoneyTheme.type.rowAmount.copy(fontSize = 15.sp),
                color = colors.inkPrimary,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(min = 32.dp),
            )
            StepperButton(
                symbol = "+",
                description = stringResource(R.string.recurring_every_increase_cd),
                enabled = canIncrease,
                onClick = onIncrease,
            )
        }
    }
}

@Composable
private fun StepperButton(
    symbol: String,
    description: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val colors = MoneyTheme.colors
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier = Modifier
            .size(StepperButtonSize)
            .clip(shape)
            .background(if (enabled) colors.bgSurface else colors.bgSubtle)
            .border(1.dp, colors.borderHairline, shape)
            .semantics { contentDescription = description }
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = symbol,
            fontSize = 18.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (enabled) colors.accentInk else colors.borderStrong,
            modifier = Modifier.clearAndSetSemantics {},
        )
    }
}

@Composable
internal fun FormSelectorRow(
    icon: ImageVector,
    label: String,
    value: String,
    isPlaceholder: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    iconTint: Color = MoneyTheme.colors.inkMuted,
    trailingAction: (@Composable () -> Unit)? = null,
) {
    val colors = MoneyTheme.colors
    val shape = RoundedCornerShape(MoneyRadius.Tile)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = SelectorRowMinHeight)
            .clip(shape)
            .background(colors.bgCanvas)
            .border(1.dp, colors.borderHairline, shape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(
                start = 14.dp,
                end = if (trailingAction != null) 4.dp else 14.dp,
                top = if (trailingAction != null) 4.dp else 10.dp,
                bottom = if (trailingAction != null) 4.dp else 10.dp,
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = label,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = colors.inkSecondary,
            maxLines = 1,
        )
        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.CenterEnd,
        ) {
            Text(
                text = value,
                style = MoneyTheme.type.rowTitle.copy(fontSize = 13.5.sp),
                color = if (isPlaceholder) colors.inkMuted else colors.inkPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (trailingAction != null) {
            trailingAction()
        } else if (enabled) {
            Icon(
                imageVector = MoneyIcons.ChevronLeft,
                contentDescription = null,
                tint = colors.inkMuted,
                modifier = Modifier
                    .size(16.dp)
                    .graphicsLayer { scaleX = -1f },
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CategoryPickerSheet(
    categories: List<CategoryOption>,
    selectedCategoryId: String?,
    onSelectCategory: (String) -> Unit,
    onDismiss: () -> Unit,
    doneLabel: String = stringResource(R.string.recurring_form_category_done),
    onDone: () -> Unit = onDismiss,
) {
    val colors = MoneyTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val selectedTopId = remember(selectedCategoryId, categories) {
        selectedCategoryId?.let { topCategoryIdOf(it, categories) }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.bgSurface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 20.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(R.string.recurring_form_category),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.inkPrimary,
                    modifier = Modifier.padding(start = 4.dp),
                )
                TextButton(
                    onClick = onDone,
                    modifier = Modifier.defaultMinSize(minHeight = ActionButtonMinHeight),
                ) {
                    Text(
                        text = doneLabel,
                        color = colors.accentInk,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            CategoryGrid(
                categories = categories,
                selectedTopCategoryId = selectedTopId,
                selectedCategoryId = selectedCategoryId,
                onSelectCategory = onSelectCategory,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RecurringDatePickerDialog(
    initialDate: LocalDate,
    minDate: LocalDate?,
    onConfirm: (LocalDate) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = MoneyTheme.colors
    val initialMillis = remember(initialDate) { initialDate.toEpochDay() * MILLIS_PER_DAY }
    val minEpochDay = remember(minDate) { minDate?.toEpochDay() }
    val datePickerState = rememberDatePickerState(
        initialSelectedDateMillis = initialMillis,
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long): Boolean =
                minEpochDay == null || Math.floorDiv(utcTimeMillis, MILLIS_PER_DAY) >= minEpochDay

            override fun isSelectableYear(year: Int): Boolean =
                minDate == null || year >= minDate.year
        },
    )

    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    val millis = datePickerState.selectedDateMillis
                    if (millis != null) {
                        onConfirm(LocalDate.ofEpochDay(Math.floorDiv(millis, MILLIS_PER_DAY)))
                    }
                },
                enabled = datePickerState.selectedDateMillis != null,
            ) {
                Text(
                    text = stringResource(R.string.recurring_dialog_ok),
                    color = if (datePickerState.selectedDateMillis != null) colors.accentInk else colors.inkMuted,
                    fontWeight = FontWeight.Bold,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    text = stringResource(R.string.recurring_dialog_cancel),
                    color = colors.inkSecondary,
                )
            }
        },
    ) {
        DatePicker(state = datePickerState)
    }
}

@Composable
private fun recurringTypeLabel(type: TransactionType): String = stringResource(
    when (type) {
        TransactionType.EXPENSE -> R.string.recurring_type_expense
        TransactionType.INCOME -> R.string.recurring_type_income
        TransactionType.TRANSFER -> R.string.recurring_type_transfer
        else -> R.string.recurring_type_expense
    },
)

@Composable
private fun repeatUnitLabel(unit: RepeatUnit): String = stringResource(
    when (unit) {
        RepeatUnit.WEEK -> R.string.recurring_unit_weeks
        RepeatUnit.MONTH -> R.string.recurring_unit_months
        RepeatUnit.YEAR -> R.string.recurring_unit_years
    },
)

private fun findCategory(id: String, tree: List<CategoryOption>): CategoryOption? {
    for (top in tree) {
        if (top.id == id) return top
        top.children.firstOrNull { it.id == id }?.let { return it }
    }
    return null
}

private fun topCategoryIdOf(id: String, tree: List<CategoryOption>): String? =
    tree.firstOrNull { top -> top.id == id || top.children.any { it.id == id } }?.id

@Preview(widthDp = 384, heightDp = 832, showBackground = true)
@Composable
private fun RecurringFormNewPreview() {
    MoneyTheme {
        Surface(color = MoneyTheme.colors.bgSurface) {
            RecurringFormContent(
                editing = null,
                accounts = listOf(
                    AccountOption("acc-savings", "Savings", MYR),
                    AccountOption("acc-ewallet", "E-wallet", MYR),
                ),
                expenseCategories = listOf(
                    CategoryOption(
                        id = "expense.home",
                        name = "Home",
                        iconKey = "home",
                        children = listOf(CategoryOption("expense.home.rent", "Rent", "home")),
                    ),
                    CategoryOption("expense.bills", "Bills & Subscriptions", "bills"),
                ),
                incomeCategories = listOf(
                    CategoryOption("income.salary", "Salary", "salary"),
                ),
                today = LocalDate.of(2026, 12, 20),
                onSave = { _, _ -> },
                onSetPaused = { _, _ -> },
                onDelete = {},
                modifier = Modifier.padding(top = 16.dp),
            )
        }
    }
}

@Preview(widthDp = 384, heightDp = 832, showBackground = true)
@Composable
private fun RecurringFormEditPreview() {
    val rent = RecurringRuleUi(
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
            endOn = null,
            needsConfirm = false,
        ),
        categoryName = "Rent",
        categoryIconKey = "home",
        accountName = "Savings",
        toAccountName = null,
        currency = MYR,
        nextOn = LocalDate.of(2027, 1, 1),
        paused = false,
    )
    MoneyTheme {
        Surface(color = MoneyTheme.colors.bgSurface) {
            RecurringFormContent(
                editing = rent,
                accounts = listOf(
                    AccountOption("acc-savings", "Savings", MYR),
                    AccountOption("acc-ewallet", "E-wallet", MYR),
                ),
                expenseCategories = listOf(
                    CategoryOption(
                        id = "expense.home",
                        name = "Home",
                        iconKey = "home",
                        children = listOf(CategoryOption("expense.home.rent", "Rent", "home")),
                    ),
                ),
                incomeCategories = emptyList(),
                today = LocalDate.of(2026, 12, 20),
                onSave = { _, _ -> },
                onSetPaused = { _, _ -> },
                onDelete = {},
                modifier = Modifier.padding(top = 16.dp),
            )
        }
    }
}
