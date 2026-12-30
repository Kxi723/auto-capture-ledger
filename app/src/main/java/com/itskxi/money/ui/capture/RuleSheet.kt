package com.itskxi.money.ui.capture

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.itskxi.money.R
import com.itskxi.money.domain.NoticeAmount
import com.itskxi.money.domain.RULE_WORDS_MIN
import com.itskxi.money.domain.RULE_WORDS_MIN_DENSE
import com.itskxi.money.domain.RuleResult
import com.itskxi.money.domain.WordPlace
import com.itskxi.money.ui.add.AccountOption
import com.itskxi.money.ui.add.AccountPickerSheet
import com.itskxi.money.ui.add.CategoryOption
import com.itskxi.money.ui.formatMoney
import com.itskxi.money.ui.icons.MoneyIcons
import com.itskxi.money.ui.me.PrimaryButton
import com.itskxi.money.ui.me.SecondaryButton
import com.itskxi.money.ui.me.SwitchRow
import com.itskxi.money.ui.recurring.CategoryPickerSheet
import com.itskxi.money.ui.recurring.FormSelectorRow
import com.itskxi.money.ui.recurring.SegmentedRow
import com.itskxi.money.ui.theme.MoneyRadius
import com.itskxi.money.ui.theme.MoneyTheme

/** Callbacks of the rule sheet; do-nothing defaults for screenshot tests. */
@Immutable
data class RuleFormActions(
    val onApp: (packageName: String) -> Unit = {},
    val onWords: (String) -> Unit = {},
    val onResult: (RuleResult) -> Unit = {},
    val onAccount: (String?) -> Unit = {},
    val onToAccount: (String?) -> Unit = {},
    val onCategory: (String?) -> Unit = {},
    val onName: (WordPlace?) -> Unit = {},
    val onCard: (WordPlace?) -> Unit = {},
    val onEvery: (Boolean) -> Unit = {},
    /** Starts another rule from the same notification. */
    val onSeparate: () -> Unit = {},
    val onSave: () -> Unit = {},
    val onPutFirst: () -> Unit = {},
    /** Deletes the rule. */
    val onRemove: () -> Unit = {},
)

/** The sheet of the rule being written, while there is one. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RuleSheet(viewModel: RulesViewModel, state: RulesUiState, onDismiss: () -> Unit = {}) {
    val form = viewModel.form.collectAsStateWithLifecycle().value ?: return
    val dismiss by rememberUpdatedState(onDismiss)
    val actions = remember(viewModel) {
        RuleFormActions(
            viewModel::setApp, viewModel::setWords, viewModel::setResult, viewModel::setAccount, viewModel::setToAccount,
            viewModel::setCategory, viewModel::setName, viewModel::setCard, viewModel::setEvery, viewModel::separate, viewModel::save, viewModel::putFirst, viewModel::remove,
        )
    }
    ModalBottomSheet(
        onDismissRequest = {
            viewModel.close()
            dismiss()
        },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MoneyTheme.colors.bgSurface,
    ) { RuleFormContent(form, state, actions) }
}

private enum class RulePicker { Account, ToAccount, Category, Name, Card }

/** Body of the rule sheet, without the sheet, so screenshot tests can show it. */
@Composable
fun RuleFormContent(form: RuleForm, state: RulesUiState, actions: RuleFormActions, modifier: Modifier = Modifier) {
    val colors = MoneyTheme.colors
    var picker by remember { mutableStateOf<RulePicker?>(null) }
    val result = form.outcome.result
    val categories = if (result == RuleResult.INCOME) state.incomeCategories else state.expenseCategories
    Column(
        modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .imePadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp)
            .padding(bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(stringResource(if (form.id != null) R.string.rules_edit_title else R.string.rules_new_title), fontSize = 17.sp, fontWeight = FontWeight.Bold, color = colors.inkPrimary)
        if (form.sample != null) {
            SampleBlock(form.sample, state.apps[form.sample.packageName].orEmpty(), form.sampleAmount)
        } else {
            FieldLabel(R.string.rules_app)
            Chips(state.apps.keys.toList(), form.packageName, { state.apps[it].orEmpty() }, actions.onApp)
        }
        if (!form.every) RuleWords(form, actions.onWords)
        val box = RoundedCornerShape(MoneyRadius.Tile)
        // It would not fit a notification without an amount.
        if (form.sample == null || form.sampleAmount != null || form.every) Column(Modifier.clip(box).background(colors.bgCanvas).border(1.dp, colors.borderHairline, box)) {
            SwitchRow(stringResource(R.string.rules_every), stringResource(R.string.rules_every_hint), form.every, actions.onEvery)
        }
        val others = state.unread.count { it.id != form.sample?.id && form.fits(it) }
        if (others > 0) Text(pluralStringResource(R.plurals.rules_fits_others, others, others), fontSize = 12.5.sp, lineHeight = 17.sp, color = colors.inkMuted)
        FieldLabel(R.string.rules_record_as)
        SegmentedRow(RuleResult.entries, result, { stringResource(it.label) }, actions.onResult)
        when (result) {
            RuleResult.IGNORE -> Unit
            RuleResult.TRANSFER -> {
                AccountRow(R.string.rules_from, form.outcome.accountId, state.accounts, R.string.capture_account_choose, onClear = null) { picker = RulePicker.Account }
                AccountRow(R.string.rules_to, form.outcome.toAccountId, state.accounts, R.string.capture_account_choose, onClear = null) { picker = RulePicker.ToAccount }
            }
            RuleResult.EXPENSE, RuleResult.INCOME -> {
                AccountRow(R.string.rules_account, form.outcome.accountId, state.accounts, R.string.rules_usual, { actions.onAccount(null) }) { picker = RulePicker.Account }
                val category = categories.named(form.outcome.categoryId)
                FormSelectorRow(
                    icon = category?.let { MoneyIcons.byKey(it.iconKey) } ?: MoneyIcons.Tag,
                    label = stringResource(R.string.rules_category),
                    value = category?.name ?: stringResource(R.string.rules_automatic),
                    isPlaceholder = category == null,
                    enabled = true,
                    onClick = { picker = RulePicker.Category },
                    trailingAction = category?.let { { ClearButton { actions.onCategory(null) } } },
                )
                PlaceRow(if (result == RuleResult.INCOME) R.string.rules_sender else R.string.rules_payee, form.name, form, { actions.onName(null) }) { picker = RulePicker.Name }
                if (result == RuleResult.EXPENSE && form.sample != null) {
                    Text(stringResource(R.string.rules_payee_hint), fontSize = 12.5.sp, lineHeight = 17.sp, color = colors.inkMuted)
                }
                if (form.asksCard) PlaceRow(R.string.rules_card, form.card, form, { actions.onCard(null) }) { picker = RulePicker.Card }
            }
        }
        if (form.lacksAmount) {
            Text(stringResource(R.string.rules_no_amount), fontSize = 12.5.sp, lineHeight = 17.sp, color = colors.danger)
        }
        if (form.entryId != null) {
            Text(stringResource(R.string.rules_entry_hint), fontSize = 12.5.sp, lineHeight = 17.sp, color = colors.inkMuted)
        }
        PrimaryButton(stringResource(R.string.rules_save), form.canSave, actions.onSave)
        if (form.id != null && form.entryId != null) SecondaryButton(stringResource(R.string.rules_separate), true, actions.onSeparate)
        // A rule for every notification always comes last.
        if (form.id != null && form.entryId == null && !form.every && state.rules.ranked.firstOrNull()?.id != form.id) SecondaryButton(stringResource(R.string.rules_put_first), form.canSave, actions.onPutFirst)
        if (form.id != null) SecondaryButton(stringResource(R.string.rules_delete), true, actions.onRemove)
    }

    when (picker) {
        RulePicker.Account, RulePicker.ToAccount -> {
            val to = picker == RulePicker.ToAccount
            val transfer = result == RuleResult.TRANSFER
            AccountPickerSheet(
                title = stringResource(if (!transfer) R.string.rules_account else if (to) R.string.rules_to else R.string.rules_from),
                accounts = state.accounts,
                selectedAccountId = if (to) form.outcome.toAccountId else form.outcome.accountId,
                onSelect = if (to) actions.onToAccount else actions.onAccount,
                onDismiss = { picker = null },
            )
        }
        RulePicker.Category -> CategoryPickerSheet(categories, form.outcome.categoryId, actions.onCategory, onDismiss = { picker = null })
        RulePicker.Name, RulePicker.Card -> form.sample?.let { sample ->
            val card = picker == RulePicker.Card
            WordPickerSheet(
                title = stringResource(if (card) R.string.rules_card else if (result == RuleResult.INCOME) R.string.rules_sender else R.string.rules_payee),
                sample = sample,
                onPick = { place ->
                    picker = null
                    if (card) actions.onCard(place) else actions.onName(place)
                },
                onDismiss = { picker = null },
            )
        }
        null -> Unit
    }
}

/** Where the notification names someone or a card. Without a notification to tap in, it can only be cleared. */
@Composable
private fun PlaceRow(label: Int, place: WordPlace?, form: RuleForm, onClear: () -> Unit, onClick: () -> Unit) {
    if (place == null && form.sample == null) return
    val value = when {
        place == null -> stringResource(R.string.rules_place_none)
        form.sample == null -> stringResource(R.string.rules_place_set)
        else -> form.found(place) ?: stringResource(R.string.rules_place_missing)
    }
    FormSelectorRow(
        icon = if (label == R.string.rules_card) MoneyIcons.Card else MoneyIcons.Tag,
        label = stringResource(label),
        value = value,
        isPlaceholder = place == null,
        enabled = form.sample != null,
        onClick = onClick,
        trailingAction = place?.let { { ClearButton(onClear) } },
    )
}

/** The notification, word for word, and the amount that would be recorded. */
@Composable
private fun SampleBlock(sample: RuleSampleUi, app: String, amount: NoticeAmount?) {
    val colors = MoneyTheme.colors
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(MoneyRadius.Tile)).background(colors.bgSubtle).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Text("$app \u00B7 ${sample.at.format(WhenFormat)}", fontSize = 12.sp, color = colors.inkMuted)
        if (sample.title.isNotEmpty()) Text(sample.title, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = colors.inkPrimary)
        Text(sample.text, fontSize = 13.5.sp, lineHeight = 18.sp, color = colors.inkPrimary)
        if (amount != null) {
            val money = if (amount.currency == null) formatMoney(amount.minor).substringAfter(' ') else formatMoney(amount.minor, amount.currency)
            Text(stringResource(R.string.rules_amount, money), fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = colors.accentInk)
        }
    }
}

/** The words a notification must contain; tapping a piece of the sample fills them in. */
@Composable
private fun RuleWords(form: RuleForm, onWords: (String) -> Unit) {
    val colors = MoneyTheme.colors
    val wrong = form.wrongWords
    FieldLabel(R.string.rules_words)
    OutlinedTextField(
        value = form.words,
        onValueChange = onWords,
        maxLines = 3,
        isError = wrong,
        placeholder = { Text(stringResource(R.string.rules_words_example), color = colors.inkMuted) },
        supportingText = { Text(if (wrong) stringResource(R.string.rules_words_wrong) else stringResource(R.string.rules_words_hint, RULE_WORDS_MIN, RULE_WORDS_MIN_DENSE)) },
        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false),
        modifier = Modifier.fillMaxWidth(),
    )
    if (form.wordChoices.isNotEmpty()) Chips(form.wordChoices, form.words.trim(), { it }, onWords)
}

/** Choices that wrap onto more lines; the chosen one is filled. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Chips(choices: List<String>, chosen: String, labelFor: (String) -> String, onChoose: (String) -> Unit) {
    val colors = MoneyTheme.colors
    val shape = RoundedCornerShape(10.dp)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        choices.forEach { choice ->
            val on = choice.equals(chosen, ignoreCase = true)
            Text(
                labelFor(choice),
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (on) colors.onAccent else colors.accentInk,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .clip(shape)
                    .background(if (on) colors.accent else Color.Transparent)
                    .border(1.dp, if (on) colors.accent else colors.borderStrong, shape)
                    .semantics { selected = on }
                    .clickable(role = Role.Button) { onChoose(choice) }
                    .padding(horizontal = 12.dp, vertical = 9.dp),
            )
        }
    }
}

@Composable
private fun FieldLabel(text: Int) =
    Text(stringResource(text), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = MoneyTheme.colors.inkSecondary)

@Composable
private fun AccountRow(label: Int, id: String?, accounts: List<AccountOption>, empty: Int, onClear: (() -> Unit)?, onClick: () -> Unit) {
    val account = accounts.firstOrNull { it.id == id }
    FormSelectorRow(
        icon = MoneyIcons.Card,
        label = stringResource(label),
        value = account?.name ?: stringResource(empty),
        isPlaceholder = account == null,
        enabled = true,
        onClick = onClick,
        trailingAction = if (account != null && onClear != null) ({ ClearButton(onClear) }) else null,
    )
}

@Composable
private fun ClearButton(onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.size(40.dp)) {
        Icon(MoneyIcons.X, stringResource(R.string.rules_clear_cd), tint = MoneyTheme.colors.inkMuted, modifier = Modifier.size(16.dp))
    }
}

private fun List<CategoryOption>.named(id: String?): CategoryOption? =
    if (id == null) null else firstNotNullOfOrNull { top -> if (top.id == id) top else top.children.firstOrNull { it.id == id } }
