package com.itskxi.money.ui.me

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itskxi.money.R
import com.itskxi.money.data.db.CategoryEntity
import com.itskxi.money.domain.Currencies
import com.itskxi.money.domain.MmCategoryKey
import com.itskxi.money.domain.MmSkipReason
import com.itskxi.money.domain.MmSkipped
import com.itskxi.money.domain.TransactionType
import com.itskxi.money.domain.formatSen
import com.itskxi.money.domain.symbolOf
import com.itskxi.money.ui.icons.MoneyIcons
import com.itskxi.money.ui.theme.MoneyRadius
import com.itskxi.money.ui.theme.MoneyTheme
import java.time.format.DateTimeFormatter
import java.util.Locale

private val CardShape = RoundedCornerShape(MoneyRadius.Card)
private val Day: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)

/** Callbacks of the import pages; do-nothing defaults for previews. */
data class ImportActions(
    val onBack: () -> Unit = {},
    val onNext: () -> Unit = {},
    val onConfirm: () -> Unit = {},
    val onSetTarget: (String, ImportTarget?) -> Unit = { _, _ -> },
    val onSetArchived: (String, Boolean) -> Unit = { _, _ -> },
    val onSetBalance: (String, String) -> Unit = { _, _ -> },
    val onSetCategory: (MmCategoryKey, String) -> Unit = { _, _ -> },
)

/** Import from Money Manager: overview, accounts, categories, then the import itself. */
@Composable
fun ImportScreen(session: ImportSession, busy: Boolean, actions: ImportActions, modifier: Modifier = Modifier) {
    val colors = MoneyTheme.colors
    var accountPicker by remember { mutableStateOf<String?>(null) }
    var categoryPicker by remember { mutableStateOf<MmCategoryKey?>(null) }
    val names = remember(session.choices) { categoryNames(session.choices) }
    BackHandler(onBack = actions.onBack)

    Column(modifier.fillMaxSize().background(colors.bgCanvas).imePadding()) {
        Row(Modifier.fillMaxWidth().padding(end = 16.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = actions.onBack, enabled = !busy) {
                Icon(MoneyIcons.ChevronLeft, stringResource(R.string.import_back), tint = colors.inkPrimary, modifier = Modifier.size(22.dp))
            }
            Text(
                stringResource(
                    when (session.step) {
                        ImportStep.Overview -> R.string.import_step_overview
                        ImportStep.Accounts -> R.string.import_step_accounts
                        ImportStep.Categories -> R.string.import_step_categories
                    },
                ),
                style = MoneyTheme.type.pageTitle,
                color = colors.inkPrimary,
                modifier = Modifier.weight(1f),
            )
            Text(
                stringResource(R.string.import_step_of, session.step.ordinal + 1, ImportStep.entries.size),
                fontSize = 13.sp,
                color = colors.inkMuted,
            )
        }
        // A fresh list per page, so each one starts at the top.
        key(session.step) {
            LazyColumn(
                Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                when (session.step) {
                    ImportStep.Overview -> overview(session)
                    ImportStep.Accounts -> accounts(session, actions, onPick = { accountPicker = it })
                    ImportStep.Categories -> categories(session, names, onPick = { categoryPicker = it })
                }
            }
        }
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth(), color = colors.accent, trackColor = colors.bgSubtle)
        Column(Modifier.background(colors.bgSurface).padding(horizontal = 16.dp, vertical = 10.dp)) {
            if (session.step == ImportStep.Categories) {
                PrimaryButton(
                    pluralStringResource(R.plurals.import_confirm, session.plan.entries.size, session.plan.entries.size),
                    enabled = !busy && session.plan.entries.isNotEmpty(),
                    onClick = actions.onConfirm,
                )
            } else {
                PrimaryButton(stringResource(R.string.import_next), enabled = !busy && session.canContinue, onClick = actions.onNext)
            }
        }
    }

    accountPicker?.let { name ->
        val row = session.accounts.first { it.account.name == name }
        PickerSheet(stringResource(R.string.import_put_into, name), onClose = { accountPicker = null }) {
            item {
                PickerRow(stringResource(R.string.import_new_account), selected = row.target == null) {
                    actions.onSetTarget(name, null)
                    accountPicker = null
                }
            }
            items(session.targets, key = { it.id }) { target ->
                PickerRow(target.name, selected = row.target == target) {
                    actions.onSetTarget(name, target)
                    accountPicker = null
                }
            }
        }
    }
    categoryPicker?.let { key ->
        val selected = session.categories.first { it.category.key == key }.categoryId
        val choices = remember(session.choices, key.kind) { inTreeOrder(session.choices.filter { it.kind == key.kind }) }
        PickerSheet(oldName(key), onClose = { categoryPicker = null }) {
            items(choices, key = { it.id }) { choice ->
                PickerRow(choice.name, selected = choice.id == selected, indented = choice.parentId != null) {
                    actions.onSetCategory(key, choice.id)
                    categoryPicker = null
                }
            }
        }
    }
}

private fun LazyListScope.overview(session: ImportSession) {
    val plan = session.plan
    item {
        InfoCard {
            Text(
                pluralStringResource(R.plurals.import_entries, plan.entries.size, plan.entries.size),
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = MoneyTheme.colors.inkPrimary,
            )
            val from = plan.from
            val to = plan.to
            if (from != null && to != null) Hint(stringResource(R.string.import_range, from.format(Day), to.format(Day)))
            CountRow(R.string.import_count_expense, plan.count(TransactionType.EXPENSE))
            CountRow(R.string.import_count_income, plan.count(TransactionType.INCOME))
            CountRow(R.string.import_count_transfer, plan.count(TransactionType.TRANSFER))
            CountRow(R.string.import_count_lend, plan.count(TransactionType.LEND))
            CountRow(R.string.import_count_adjust, plan.count(TransactionType.ADJUST_UP, TransactionType.ADJUST_DOWN))
        }
    }
    item { Hint(stringResource(R.string.import_overview_hint)) }
    if (plan.skipped.isNotEmpty()) {
        item { Heading(stringResource(R.string.import_skipped, plan.skipped.size)) }
        items(plan.skipped, key = { it.line }) { SkippedRow(it) }
    }
}

private fun LazyListScope.accounts(session: ImportSession, actions: ImportActions, onPick: (String) -> Unit) {
    item { Hint(stringResource(R.string.import_accounts_hint)) }
    items(session.accounts, key = { it.account.name }) { row -> AccountRow(row, actions, onPick) }
}

private fun LazyListScope.categories(session: ImportSession, names: Map<String, String>, onPick: (MmCategoryKey) -> Unit) {
    val unchecked = session.categories.count { it.needsCheck }
    item {
        Hint(
            if (unchecked > 0) {
                pluralStringResource(R.plurals.import_categories_check, unchecked, unchecked)
            } else {
                stringResource(R.string.import_categories_hint)
            },
        )
    }
    items(session.categories, key = { it.category.key.toString() }) { row -> CategoryRow(row, names, onPick) }
}

@Composable
private fun AccountRow(row: ImportAccountRow, actions: ImportActions, onPick: (String) -> Unit) {
    val colors = MoneyTheme.colors
    val account = row.account
    InfoCard {
        Text(account.name, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = colors.inkPrimary)
        Hint(
            stringResource(
                R.string.import_account_used,
                pluralStringResource(R.plurals.import_entries, account.entries, account.entries),
                account.last.format(Day),
            ),
        )
        ChoiceField(row.target?.name ?: stringResource(R.string.import_new_account)) { onPick(account.name) }
        if (row.target == null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.import_archive), fontSize = 14.sp, color = colors.inkPrimary)
                    Hint(stringResource(R.string.import_archive_hint))
                }
                Switch(
                    checked = row.archived,
                    onCheckedChange = { actions.onSetArchived(account.name, it) },
                    colors = SwitchDefaults.colors(checkedTrackColor = colors.accent, checkedThumbColor = colors.onAccent),
                )
            }
        }
        if (!row.archived) {
            OutlinedTextField(
                value = row.balanceText,
                onValueChange = { actions.onSetBalance(account.name, it) },
                label = { Text(stringResource(R.string.import_balance_now)) },
                prefix = { Text("${symbolOf(Currencies.home)} ") },
                supportingText = {
                    Text(
                        if (row.balanceInvalid) {
                            stringResource(R.string.import_balance_invalid)
                        } else {
                            stringResource(R.string.import_balance_file, "${symbolOf(Currencies.home)} ${formatSen(account.balanceSen)}")
                        },
                    )
                },
                isError = row.balanceInvalid,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                shape = RoundedCornerShape(MoneyRadius.Tile),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = colors.accent,
                    unfocusedBorderColor = colors.borderStrong,
                    focusedLabelColor = colors.accentInk,
                    cursorColor = colors.accent,
                ),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun CategoryRow(row: ImportCategoryRow, names: Map<String, String>, onPick: (MmCategoryKey) -> Unit) {
    val colors = MoneyTheme.colors
    val count = row.category.entries
    InfoCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                oldName(row.category.key),
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.inkPrimary,
                modifier = Modifier.weight(1f),
            )
            if (row.needsCheck) {
                Text(
                    stringResource(R.string.import_check),
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.pendingInk,
                    modifier = Modifier
                        .padding(horizontal = 8.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(colors.pendingBadgeBg)
                        .padding(horizontal = 7.dp, vertical = 2.dp),
                )
            }
            Text(pluralStringResource(R.plurals.import_entries, count, count), fontSize = 12.5.sp, color = colors.inkMuted)
        }
        ChoiceField(names[row.categoryId] ?: row.categoryId) { onPick(row.category.key) }
    }
}

@Composable
private fun SkippedRow(skipped: MmSkipped) {
    val colors = MoneyTheme.colors
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(
                skipped.label.ifEmpty { stringResource(R.string.import_row, skipped.line) },
                fontSize = 13.5.sp,
                color = colors.inkPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val reason = stringResource(
                when (skipped.reason) {
                    MmSkipReason.ZeroAmount -> R.string.import_skip_zero
                    MmSkipReason.FutureDate -> R.string.import_skip_future
                    MmSkipReason.SameAccount -> R.string.import_skip_same
                    MmSkipReason.OtherCurrency -> R.string.import_skip_currency
                    MmSkipReason.Unreadable -> R.string.import_skip_unreadable
                },
            )
            Hint(listOfNotNull(skipped.at?.format(Day), reason).joinToString(" · "))
        }
        skipped.amountSen?.let { Text(formatSen(it), fontSize = 13.5.sp, color = colors.inkSecondary) }
    }
}

@Composable
private fun InfoCard(content: @Composable ColumnScope.() -> Unit) {
    val colors = MoneyTheme.colors
    Column(
        Modifier
            .fillMaxWidth()
            .clip(CardShape)
            .background(colors.bgSurface)
            .border(1.dp, colors.borderHairline, CardShape)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        content = content,
    )
}

@Composable
private fun CountRow(label: Int, count: Int) {
    if (count == 0) return
    Row(Modifier.fillMaxWidth()) {
        Text(stringResource(label), fontSize = 14.sp, color = MoneyTheme.colors.inkSecondary, modifier = Modifier.weight(1f))
        Text(String.format(Locale.ENGLISH, "%,d", count), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = MoneyTheme.colors.inkPrimary)
    }
}

/** A tappable field that opens a picker. */
@Composable
private fun ChoiceField(text: String, onClick: () -> Unit) {
    val colors = MoneyTheme.colors
    val shape = RoundedCornerShape(MoneyRadius.Tile)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.bgAccentSoft)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = colors.accentInk, modifier = Modifier.weight(1f))
        Icon(MoneyIcons.ChevronDown, contentDescription = null, tint = colors.accentInk, modifier = Modifier.size(16.dp))
    }
}

@Composable
private fun Heading(text: String) =
    Text(text, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = MoneyTheme.colors.inkPrimary, modifier = Modifier.padding(top = 6.dp))

@Composable
private fun Hint(text: String) = Text(text, fontSize = 12.5.sp, lineHeight = 17.sp, color = MoneyTheme.colors.inkMuted)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PickerSheet(title: String, onClose: () -> Unit, content: LazyListScope.() -> Unit) {
    val colors = MoneyTheme.colors
    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colors.bgSurface,
    ) {
        Text(
            title,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
            color = colors.inkPrimary,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
        )
        LazyColumn(Modifier.navigationBarsPadding().padding(bottom = 12.dp), content = content)
    }
}

@Composable
private fun PickerRow(text: String, selected: Boolean, indented: Boolean = false, onClick: () -> Unit) {
    val colors = MoneyTheme.colors
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = if (indented) 40.dp else 20.dp, end = 20.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text,
            fontSize = 14.5.sp,
            fontWeight = if (indented) FontWeight.Normal else FontWeight.SemiBold,
            color = if (selected) colors.accentInk else colors.inkPrimary,
            modifier = Modifier.weight(1f),
        )
        if (selected) Icon(MoneyIcons.Check, contentDescription = null, tint = colors.accentInk, modifier = Modifier.size(18.dp))
    }
}

private fun oldName(key: MmCategoryKey): String =
    listOf(key.category, key.subcategory).filter { it.isNotEmpty() }.joinToString(" › ")

/** Category id to "Parent › Child". */
private fun categoryNames(categories: List<CategoryEntity>): Map<String, String> {
    val byId = categories.associateBy { it.id }
    return categories.associate { it.id to listOfNotNull(byId[it.parentId]?.name, it.name).joinToString(" › ") }
}

/** Each top-level category followed by its own subcategories. */
private fun inTreeOrder(categories: List<CategoryEntity>): List<CategoryEntity> {
    val children = categories.groupBy { it.parentId }
    return children[null].orEmpty().flatMap { listOf(it) + children[it.id].orEmpty() }
}
