package com.itskxi.money.ui.ious

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itskxi.money.R
import com.itskxi.money.domain.Currencies
import com.itskxi.money.domain.ENTRY_NOTE_MAX
import com.itskxi.money.domain.IOU_MONEY_TYPES
import com.itskxi.money.domain.IouDraft
import com.itskxi.money.domain.PERSON_NAME_MAX
import com.itskxi.money.domain.TransactionType
import com.itskxi.money.domain.amountInputText
import com.itskxi.money.domain.iouDelta
import com.itskxi.money.domain.iouFormOptions
import com.itskxi.money.domain.parseAmountSen
import com.itskxi.money.domain.problems
import com.itskxi.money.domain.settlingAmount
import com.itskxi.money.domain.symbolOf
import com.itskxi.money.ui.add.AccountOption
import com.itskxi.money.ui.add.AccountPickerSheet
import com.itskxi.money.ui.add.EntryDateTimePicker
import com.itskxi.money.ui.add.entryDateTimeLabel
import com.itskxi.money.ui.icons.MoneyIcons
import com.itskxi.money.ui.theme.MoneyRadius
import com.itskxi.money.ui.theme.MoneyTheme
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

private const val MAX_PERSON_SUGGESTIONS = 6
private val SegmentMinHeight = 40.dp
private val SelectorRowMinHeight = 48.dp
private val SaveButtonHeight = 48.dp
private val ChipMinHeight = 40.dp
private val FullAmountMinHeight = 44.dp

/**
 * Modal bottom sheet for adding a new IOU or editing an existing one.
 *
 * @param editing entry being edited, or null when creating a new entry.
 * @param fixedPerson preselected person (from a timeline, or the owner of [editing]); null when
 *   started from the people list.
 * @param initialType starting entry type; ignored when [editing] is non-null.
 * @param people existing people offered as quick-fill chips when [fixedPerson] is null.
 * @param accounts active accounts available in the account picker.
 * @param defaultAccountId account preselected for a new entry.
 * @param hideAmounts true when amounts are hidden; skips prefilling and hides "Full amount".
 * @param onSave called with the edited entry id (or null) and validated [IouDraft].
 * @param onDelete called directly when Delete is tapped in edit mode.
 * @param onDismiss closes the sheet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IouFormSheet(
    editing: IouEntryUi?,
    fixedPerson: IouPersonUi?,
    initialType: TransactionType,
    people: List<IouPersonUi>,
    accounts: List<AccountOption>,
    defaultAccountId: String?,
    hideAmounts: Boolean,
    onSave: (entryId: String?, draft: IouDraft) -> Unit,
    onDelete: (entryId: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MoneyTheme.colors.bgSurface,
    ) {
        IouFormContent(
            editing = editing,
            fixedPerson = fixedPerson,
            initialType = initialType,
            people = people,
            accounts = accounts,
            defaultAccountId = defaultAccountId,
            hideAmounts = hideAmounts,
            onSave = { entryId, draft ->
                onSave(entryId, draft)
                onDismiss()
            },
            onDelete = { entryId ->
                onDelete(entryId)
                onDismiss()
            },
        )
    }
}

/**
 * Scrollable form body shared by [IouFormSheet] and screenshot tests.
 *
 * @param editing entry being edited, or null when adding a new entry.
 * @param fixedPerson preselected person; hides the Name field when non-null.
 * @param initialType starting type for a new entry.
 * @param people existing people used for case-insensitive name suggestions.
 * @param accounts active accounts offered in the picker.
 * @param defaultAccountId default account for a new entry.
 * @param hideAmounts true while amounts are masked.
 * @param onSave called when Save is tapped with a valid draft.
 * @param onDelete called when Delete is tapped in edit mode.
 * @param initialOccurredAt optional fixed timestamp for previews and screenshot tests.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun IouFormContent(
    editing: IouEntryUi?,
    fixedPerson: IouPersonUi?,
    initialType: TransactionType,
    people: List<IouPersonUi>,
    accounts: List<AccountOption>,
    defaultAccountId: String?,
    hideAmounts: Boolean,
    onSave: (entryId: String?, draft: IouDraft) -> Unit,
    onDelete: (entryId: String) -> Unit,
    modifier: Modifier = Modifier,
    initialOccurredAt: LocalDateTime? = null,
) {
    val colors = MoneyTheme.colors
    val isEdit = editing != null
    val formKey = "${editing?.id.orEmpty()}|${fixedPerson?.id.orEmpty()}|${initialType.name}"

    val typeOptions = remember(isEdit, fixedPerson?.balanceSen) {
        when {
            editing?.type == TransactionType.WRITE_OFF -> listOf(TransactionType.COLLECT, TransactionType.WRITE_OFF)
            isEdit -> IOU_MONEY_TYPES
            fixedPerson != null -> iouFormOptions(fixedPerson.balanceSen)
            else -> listOf(TransactionType.LEND, TransactionType.BORROW)
        }
    }

    var selectedTypeName by rememberSaveable(formKey) {
        mutableStateOf((editing?.type ?: initialType).name)
    }
    val selectedType = remember(selectedTypeName) { TransactionType.valueOf(selectedTypeName) }

    var personName by rememberSaveable(formKey) { mutableStateOf("") }

    val initialAmountText = remember(formKey, hideAmounts) {
        when {
            editing != null -> amountInputText(editing.amountSen)
            fixedPerson != null && !hideAmounts &&
                (initialType == TransactionType.COLLECT || initialType == TransactionType.REPAY) ->
                settlingAmount(fixedPerson.balanceSen, initialType)?.let(::amountInputText).orEmpty()
            else -> ""
        }
    }
    var amountText by rememberSaveable(formKey) { mutableStateOf(initialAmountText) }

    var selectedAccountId by rememberSaveable(formKey) {
        mutableStateOf(editing?.accountId ?: defaultAccountId)
    }

    val startTime = remember(formKey, initialOccurredAt) {
        editing?.occurredAt ?: initialOccurredAt ?: LocalDateTime.now().truncatedTo(ChronoUnit.MINUTES)
    }
    var occurredAtIso by rememberSaveable(formKey) { mutableStateOf(startTime.toString()) }
    val occurredAt = remember(occurredAtIso) { LocalDateTime.parse(occurredAtIso) }

    var note by rememberSaveable(formKey) { mutableStateOf(editing?.note.orEmpty()) }

    var showAccountPicker by remember { mutableStateOf(false) }
    var showDateTimePicker by remember { mutableStateOf(false) }

    val parsedAmountSen = parseAmountSen(amountText)?.takeIf { it > 0L }
    val amountError = amountText.isNotBlank() && parsedAmountSen == null

    val settleSen: Long? = if (!isEdit && fixedPerson != null && !hideAmounts) {
        settlingAmount(fixedPerson.balanceSen, selectedType)
    } else {
        null
    }

    val isArchivedEditedAccount = editing != null &&
        selectedAccountId == editing.accountId &&
        accounts.none { it.id == selectedAccountId }
    val isWriteOff = selectedType == TransactionType.WRITE_OFF
    val effectiveAccountId = selectedAccountId?.takeIf { id ->
        accounts.any { it.id == id } || isArchivedEditedAccount
    }
    // Not more than is owed, or the person would seem to have lent money.
    val owedSen = (fixedPerson?.balanceSen ?: 0L) - (editing?.let { iouDelta(it.type, it.amountSen) } ?: 0L)
    val isTooMuch = isWriteOff && (parsedAmountSen ?: 0L) > owedSen
    val accountDisplayName = accounts.firstOrNull { it.id == effectiveAccountId }?.name
        ?: editing?.takeIf { it.accountId == effectiveAccountId }?.accountName?.takeIf { it.isNotBlank() }

    val draft = IouDraft(
        type = selectedType,
        personId = fixedPerson?.id,
        personName = if (fixedPerson == null) personName else "",
        amountSen = parsedAmountSen ?: 0L,
        // It moves nothing there; an entry only has to name one.
        accountId = if (isWriteOff) fixedPerson?.entries?.lastOrNull()?.accountId else effectiveAccountId,
        occurredAt = occurredAt,
        note = note.trim().take(ENTRY_NOTE_MAX).ifEmpty { null },
    )
    val canSave = draft.problems().isEmpty() && !isTooMuch

    val isMoneyOut = selectedType == TransactionType.LEND || selectedType == TransactionType.REPAY
    val accountLabel = stringResource(if (isMoneyOut) R.string.ious_form_from else R.string.ious_form_to)

    val title = when {
        isEdit -> stringResource(R.string.ious_form_title_edit)
        fixedPerson != null -> stringResource(R.string.ious_form_title_with, fixedPerson.name)
        else -> stringResource(R.string.ious_form_title_new)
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
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(
            text = title,
            style = MoneyTheme.type.pageTitle,
            color = colors.inkPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )

        TypeSelector(
            options = typeOptions,
            selectedType = selectedType,
            twoByTwo = typeOptions.size == 4,
            onSelect = { selectedTypeName = it.name },
        )

        if (!isEdit && fixedPerson == null) {
            val query = personName.trim()
            val suggestions = remember(people, query) {
                people
                    .filter { query.isEmpty() || it.name.contains(query, ignoreCase = true) }
                    .take(MAX_PERSON_SUGGESTIONS)
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = personName,
                    onValueChange = { updated ->
                        if (updated.length <= PERSON_NAME_MAX) personName = updated
                    },
                    label = { Text(stringResource(R.string.ious_form_name_label)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (suggestions.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        suggestions.forEach { person ->
                            val isSelected = person.name.equals(query, ignoreCase = true)
                            PersonSuggestionChip(
                                name = person.name,
                                selected = isSelected,
                                onClick = { personName = person.name },
                            )
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = amountText,
                onValueChange = { amountText = it },
                label = { Text(stringResource(R.string.ious_form_amount_label)) },
                prefix = { Text(symbolOf(Currencies.home)) },
                singleLine = true,
                isError = amountError || isTooMuch,
                textStyle = MoneyTheme.type.rowAmount.copy(
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.inkPrimary,
                ),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.weight(1f),
            )
            if (settleSen != null) {
                FullAmountChip(
                    onClick = { amountText = amountInputText(settleSen) },
                )
            }
        }

        if (isWriteOff) {
            Text(
                text = stringResource(if (isTooMuch) R.string.ious_write_off_too_much else R.string.ious_write_off_hint),
                fontSize = 13.sp,
                lineHeight = 18.sp,
                color = if (isTooMuch) colors.danger else colors.inkSecondary,
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!isWriteOff) {
                FormSelectorRow(
                    icon = MoneyIcons.Card,
                    label = accountLabel,
                    value = accountDisplayName ?: stringResource(R.string.ious_form_no_accounts),
                    isPlaceholder = accountDisplayName == null,
                    enabled = accounts.isNotEmpty(),
                    onClick = { showAccountPicker = true },
                )
            }
            FormSelectorRow(
                icon = MoneyIcons.Clock,
                label = stringResource(R.string.ious_form_time),
                value = entryDateTimeLabel(occurredAt),
                isPlaceholder = false,
                enabled = true,
                onClick = { showDateTimePicker = true },
            )
        }

        OutlinedTextField(
            value = note,
            onValueChange = { updated ->
                if (updated.length <= ENTRY_NOTE_MAX) note = updated
            },
            label = { Text(stringResource(R.string.ious_form_note_label)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier.fillMaxWidth(),
        )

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
                text = stringResource(R.string.ious_form_save),
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
            )
        }

        if (editing != null) {
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                TextButton(
                    onClick = { onDelete(editing.id) },
                    modifier = Modifier.defaultMinSize(minHeight = ChipMinHeight),
                ) {
                    Text(
                        text = stringResource(R.string.ious_form_delete),
                        color = colors.danger,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }

    if (showAccountPicker) {
        AccountPickerSheet(
            title = accountLabel,
            accounts = accounts,
            selectedAccountId = effectiveAccountId,
            onSelect = { selectedAccountId = it },
            onDismiss = { showAccountPicker = false },
        )
    }

    if (showDateTimePicker) {
        EntryDateTimePicker(
            initialDateTime = occurredAt,
            onConfirm = { chosen ->
                occurredAtIso = chosen.truncatedTo(ChronoUnit.MINUTES).toString()
                showDateTimePicker = false
            },
            onDismiss = { showDateTimePicker = false },
        )
    }
}

@Composable
private fun TypeSelector(
    options: List<TransactionType>,
    selectedType: TransactionType,
    twoByTwo: Boolean,
    onSelect: (TransactionType) -> Unit,
) {
    val colors = MoneyTheme.colors
    val containerShape = RoundedCornerShape(MoneyRadius.Tile)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(containerShape)
            .background(colors.bgSubtle)
            .padding(4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        val rows = if (twoByTwo) options.chunked(2) else listOf(options)
        rows.forEach { rowOptions ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                rowOptions.forEach { type ->
                    val active = type == selectedType
                    val pillShape = RoundedCornerShape(10.dp)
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
                            .semantics { selected = active }
                            .clickable(role = Role.Tab) { onSelect(type) }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = iouActionTypeLabel(type, options),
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
    }
}

@Composable
private fun PersonSuggestionChip(
    name: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = MoneyTheme.colors
    Box(
        modifier = Modifier
            .defaultMinSize(minHeight = ChipMinHeight)
            .clip(CircleShape)
            .background(if (selected) colors.bgAccentSoft else colors.bgSubtle)
            .border(
                width = 1.dp,
                color = if (selected) colors.accent else colors.borderHairline,
                shape = CircleShape,
            )
            .semantics { this.selected = selected }
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = name,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (selected) colors.accentInk else colors.inkPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun FullAmountChip(onClick: () -> Unit) {
    val colors = MoneyTheme.colors
    val shape = RoundedCornerShape(MoneyRadius.Tile)
    Box(
        modifier = Modifier
            .padding(top = 6.dp)
            .defaultMinSize(minHeight = FullAmountMinHeight)
            .clip(shape)
            .background(colors.bgAccentSoft)
            .border(1.dp, colors.borderStrong, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = stringResource(R.string.ious_form_full_amount),
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Bold,
            color = colors.accentInk,
            maxLines = 1,
        )
    }
}

@Composable
private fun FormSelectorRow(
    icon: ImageVector,
    label: String,
    value: String,
    isPlaceholder: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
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
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = colors.inkMuted,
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
        if (enabled) {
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

@Preview(widthDp = 384, heightDp = 700, showBackground = true)
@Composable
private fun IouFormNewPreview() {
    MoneyTheme {
        Surface(color = MoneyTheme.colors.bgSurface) {
            IouFormContent(
                editing = null,
                fixedPerson = null,
                initialType = TransactionType.LEND,
                people = listOf(
                    IouPersonUi("p1", "Alex", 2_576L, emptyList()),
                    IouPersonUi("p2", "Mei", -2_000L, emptyList()),
                    IouPersonUi("p3", "Sam", 0L, emptyList()),
                ),
                accounts = listOf(
                    AccountOption("acc-1", "Savings"),
                    AccountOption("acc-2", "E-wallet"),
                ),
                defaultAccountId = "acc-2",
                hideAmounts = false,
                onSave = { _, _ -> },
                onDelete = {},
                initialOccurredAt = LocalDateTime.of(2026, 12, 18, 12, 30),
                modifier = Modifier.padding(top = 16.dp),
            )
        }
    }
}

@Preview(widthDp = 384, heightDp = 640, showBackground = true)
@Composable
private fun IouFormRepayPreview() {
    val mei = IouPersonUi("p2", "Mei", -2_000L, emptyList())
    MoneyTheme {
        Surface(color = MoneyTheme.colors.bgSurface) {
            IouFormContent(
                editing = null,
                fixedPerson = mei,
                initialType = TransactionType.REPAY,
                people = listOf(mei),
                accounts = listOf(
                    AccountOption("acc-1", "Savings"),
                    AccountOption("acc-2", "E-wallet"),
                ),
                defaultAccountId = "acc-1",
                hideAmounts = false,
                onSave = { _, _ -> },
                onDelete = {},
                initialOccurredAt = LocalDateTime.of(2026, 12, 18, 12, 30),
                modifier = Modifier.padding(top = 16.dp),
            )
        }
    }
}

@Preview(widthDp = 384, heightDp = 700, showBackground = true)
@Composable
private fun IouFormEditPreview() {
    val entry = IouEntryUi(
        id = "e-1",
        type = TransactionType.LEND,
        occurredAt = LocalDateTime.of(2026, 12, 18, 12, 30),
        amountSen = 3_500L,
        accountId = "acc-2",
        accountName = "E-wallet",
        note = "Lunch split",
    )
    val alex = IouPersonUi("p1", "Alex", 2_576L, listOf(entry))
    MoneyTheme {
        Surface(color = MoneyTheme.colors.bgSurface) {
            IouFormContent(
                editing = entry,
                fixedPerson = alex,
                initialType = entry.type,
                people = listOf(alex),
                accounts = listOf(
                    AccountOption("acc-1", "Savings"),
                    AccountOption("acc-2", "E-wallet"),
                ),
                defaultAccountId = "acc-2",
                hideAmounts = false,
                onSave = { _, _ -> },
                onDelete = {},
                modifier = Modifier.padding(top = 16.dp),
            )
        }
    }
}
