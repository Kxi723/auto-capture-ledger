package com.itskxi.money.ui.capture

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itskxi.money.R
import com.itskxi.money.data.capture.CaptureApp
import com.itskxi.money.domain.Currencies
import com.itskxi.money.ui.add.AccountOption
import com.itskxi.money.ui.add.AccountPickerSheet
import com.itskxi.money.ui.icons.MoneyIcons
import com.itskxi.money.ui.me.PageRow
import com.itskxi.money.ui.me.SettingsGroup
import com.itskxi.money.ui.me.SettingsHeader
import com.itskxi.money.ui.me.SwitchRow
import com.itskxi.money.ui.theme.MoneyRadius
import com.itskxi.money.ui.theme.MoneyTheme

private val ActionButtonMinHeight = 40.dp
private val PrimaryButtonHeight = 46.dp

/**
 * The Auto-add payments page: whether notification access is on, and which account the payments of
 * each app and card go to. The payments themselves are only in the ledger.
 */
@Composable
fun CaptureScreen(state: CaptureUiState, actions: CaptureActions, modifier: Modifier = Modifier) {
    val colors = MoneyTheme.colors
    var editName by rememberSaveable { mutableStateOf(false) }
    var chooseBank by rememberSaveable { mutableStateOf(false) }
    var chooseAccountFor by rememberSaveable { mutableStateOf<String?>(null) }
    var addApp by rememberSaveable { mutableStateOf(false) }
    var removeApp by remember { mutableStateOf<CaptureApp?>(null) }
    Column(modifier.fillMaxSize().background(colors.bgCanvas)) {
        SettingsHeader(stringResource(R.string.capture_title), actions.onBack)
        if (!state.loading) {
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                CaptureStatusCard(state.allowed, state.hasRules, actions.onOpenAccessSettings)
                Apps(state.apps, onAdd = { addApp = true }, onRemove = { removeApp = it })
                // Without an app there is nothing to decide yet.
                if (state.apps.isNotEmpty()) SettingsGroup(stringResource(R.string.rules_group)) {
                    val unread = if (state.unread > 0) pluralStringResource(R.plurals.rules_unread_count, state.unread, state.unread) else null
                    val value = if (state.ruleLacksAccount) stringResource(R.string.rules_check) else unread ?: if (state.hasRules) null else stringResource(R.string.rules_none)
                    PageRow(MoneyIcons.Settings, stringResource(R.string.rules_title), value, alert = state.ruleLacksAccount, onClick = actions.onOpenRules)
                }
                if (state.accounts.isNotEmpty() && state.apps.isNotEmpty()) {
                    if (state.sources.isNotEmpty()) PaymentAccounts(state.accounts, state.sources, onChoose = { chooseAccountFor = it })
                    OwnTransfers(state, onEditName = { editName = true }, onChooseBank = { chooseBank = true })
                    Text(
                        stringResource(R.string.capture_accounts_hint),
                        fontSize = 12.5.sp,
                        lineHeight = 17.sp,
                        color = colors.inkMuted,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
                if (state.apps.isNotEmpty()) {
                    SettingsGroup(stringResource(R.string.payees_group)) {
                        SwitchRow(stringResource(R.string.prompt_title), stringResource(R.string.prompt_hint), state.asksAfterPaying, actions.onAskAfterPaying)
                        HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = colors.borderHairline)
                        SwitchRow(stringResource(R.string.payees_title), stringResource(R.string.payees_hint), state.notesPayees, actions.onNotesPayees)
                    }
                }
            }
        }
    }

    if (addApp) {
        AppPickerSheet(
            taken = state.apps.map { it.packageName }.toSet(),
            onPick = {
                addApp = false
                chooseAccountFor = actions.onAddApp(it)
            },
            onDismiss = { addApp = false },
        )
    }
    removeApp?.let { app ->
        AlertDialog(
            onDismissRequest = { removeApp = null },
            containerColor = colors.bgSurface,
            title = { Text(stringResource(R.string.apps_remove_title, app.label), color = colors.inkPrimary) },
            text = { Text(stringResource(R.string.apps_remove_text), color = colors.inkSecondary) },
            dismissButton = { TextButton(onClick = { removeApp = null }) { Text(stringResource(R.string.accounts_dialog_cancel), color = colors.inkSecondary) } },
            confirmButton = {
                TextButton(onClick = { removeApp = null; actions.onRemoveApp(app.packageName) }) {
                    Text(stringResource(R.string.apps_remove), color = colors.danger, fontWeight = FontWeight.Bold)
                }
            },
        )
    }
    if (editName) {
        OwnNameDialog(state.ownName, onSave = { editName = false; actions.onSetOwnName(it) }, onDismiss = { editName = false })
    }
    if (chooseBank) {
        AccountPickerSheet(
            title = stringResource(R.string.capture_own_bank),
            accounts = state.accounts.filter { it.currency == Currencies.home },
            selectedAccountId = state.ownBankId,
            onSelect = actions.onChooseOwnBank,
            onDismiss = { chooseBank = false },
        )
    }
    state.sources.firstOrNull { it.key == chooseAccountFor }?.let { source ->
        AccountPickerSheet(
            title = stringResource(R.string.capture_account_for, source.label),
            accounts = state.accounts,
            selectedAccountId = source.accountId,
            onSelect = { actions.onChooseAccount(source, it) },
            onDismiss = { chooseAccountFor = null },
        )
    }
}

/** Whose notifications are read; each can be taken off again. */
@Composable
private fun Apps(apps: List<CaptureApp>, onAdd: () -> Unit, onRemove: (CaptureApp) -> Unit) {
    val colors = MoneyTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SettingsGroup(stringResource(R.string.apps_title)) {
            apps.forEach { app ->
                Row(
                    Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).padding(start = 16.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    AppIcon(app.packageName, size = 24)
                    Text(app.label, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = colors.inkPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    IconButton(onClick = { onRemove(app) }) {
                        Icon(MoneyIcons.X, stringResource(R.string.apps_remove_cd, app.label), tint = colors.inkMuted, modifier = Modifier.size(16.dp))
                    }
                }
                HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = colors.borderHairline)
            }
            LinkRow(stringResource(R.string.apps_add), MoneyIcons.Plus, onAdd)
        }
        Text(
            stringResource(if (apps.isEmpty()) R.string.apps_hint_empty else R.string.apps_hint),
            fontSize = 12.5.sp,
            lineHeight = 17.sp,
            color = colors.inkMuted,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
    }
}

/** Whose name on a transfer means the owner's own money, and which account it comes from. */
@Composable
private fun OwnTransfers(state: CaptureUiState, onEditName: () -> Unit, onChooseBank: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SettingsGroup(stringResource(R.string.capture_own_title)) {
            ValueRow(stringResource(R.string.capture_own_name), state.ownName.ifEmpty { null }, stringResource(R.string.capture_own_name_set), onEditName)
            if (state.ownName.isNotEmpty()) {
                HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MoneyTheme.colors.borderHairline)
                val bank = state.accounts.firstOrNull { it.id == state.ownBankId }?.name
                ValueRow(stringResource(R.string.capture_own_bank), bank, stringResource(R.string.capture_account_choose), onChooseBank)
            }
        }
        Text(
            stringResource(R.string.capture_own_hint),
            fontSize = 12.5.sp,
            lineHeight = 17.sp,
            color = MoneyTheme.colors.inkMuted,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
    }
}

@Composable
private fun ValueRow(label: String, value: String?, empty: String, onClick: () -> Unit) {
    val colors = MoneyTheme.colors
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).defaultMinSize(minHeight = 48.dp).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(label, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = colors.inkPrimary)
        Text(
            value ?: empty,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (value == null) colors.accentInk else colors.inkSecondary,
            textAlign = TextAlign.End,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun OwnNameDialog(name: String, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    val colors = MoneyTheme.colors
    var text by rememberSaveable { mutableStateOf(name) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.bgSurface,
        title = { Text(stringResource(R.string.capture_own_name), color = colors.inkPrimary) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it.take(80) },
                singleLine = true,
                supportingText = { Text(stringResource(R.string.capture_own_name_hint)) },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, autoCorrectEnabled = false),
            )
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.accounts_dialog_cancel), color = colors.inkSecondary) } },
        confirmButton = { TextButton(onClick = { onSave(text) }) { Text(stringResource(R.string.ai_key_save), color = colors.accentInk, fontWeight = FontWeight.Bold) } },
    )
}

/** Which account the payments of each source are recorded in; tap one to change it. */
@Composable
private fun PaymentAccounts(accounts: List<AccountOption>, sources: List<PaymentSourceUi>, onChoose: (sourceKey: String) -> Unit) {
    val colors = MoneyTheme.colors
    SettingsGroup(stringResource(R.string.capture_accounts)) {
        sources.forEachIndexed { index, source ->
            if (index > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = colors.borderHairline)
            val name = accounts.firstOrNull { it.id == source.accountId }?.name
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(role = Role.Button) { onChoose(source.key) }
                    .defaultMinSize(minHeight = 48.dp)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Column(Modifier.weight(1.2f)) {
                    Text(
                        text = source.label,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.inkPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (source.waiting > 0) {
                        Text(
                            text = pluralStringResource(R.plurals.capture_waiting, source.waiting, source.waiting),
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            color = colors.pendingInk,
                        )
                    }
                }
                Text(
                    text = name ?: stringResource(R.string.capture_account_choose),
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (name == null) colors.accentInk else colors.inkPrimary,
                    textAlign = TextAlign.End,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Icon(MoneyIcons.ChevronDown, contentDescription = null, tint = colors.inkMuted, modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
private fun CaptureStatusCard(
    allowed: Boolean,
    hasRules: Boolean,
    onOpenAccessSettings: () -> Unit,
) {
    val colors = MoneyTheme.colors
    val shape = RoundedCornerShape(MoneyRadius.Card)

    if (!allowed) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(
                    elevation = 1.dp,
                    shape = shape,
                    ambientColor = colors.shade.copy(alpha = 0.05f),
                    spotColor = colors.shade.copy(alpha = 0.05f),
                )
                .clip(shape)
                .background(colors.bgSurface)
                .border(1.dp, colors.borderHairline, shape)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(R.string.capture_status_off_title),
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                lineHeight = 20.sp,
                color = colors.inkPrimary,
            )
            Text(
                text = stringResource(R.string.capture_status_off_body),
                fontSize = 13.sp,
                lineHeight = 18.sp,
                color = colors.inkSecondary,
            )
            Spacer(Modifier.height(4.dp))
            Button(
                onClick = onOpenAccessSettings,
                shape = RoundedCornerShape(MoneyRadius.Tile),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.accent,
                    contentColor = colors.onAccent,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(PrimaryButtonHeight),
            ) {
                Text(
                    text = stringResource(R.string.capture_status_off_action),
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    } else {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(
                    elevation = 1.dp,
                    shape = shape,
                    ambientColor = colors.shade.copy(alpha = 0.05f),
                    spotColor = colors.shade.copy(alpha = 0.05f),
                )
                .clip(shape)
                .background(colors.bgSurface)
                .border(1.dp, colors.borderHairline, shape)
                .padding(start = 16.dp, top = 14.dp, end = 6.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = MoneyIcons.Check,
                        contentDescription = null,
                        tint = colors.accentInk,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = stringResource(if (hasRules) R.string.capture_status_on_title else R.string.capture_status_no_rules_title),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        lineHeight = 19.sp,
                        color = colors.inkPrimary,
                    )
                }
                Text(
                    text = stringResource(if (hasRules) R.string.capture_status_on_body else R.string.capture_status_no_rules_body),
                    fontSize = 12.5.sp,
                    lineHeight = 17.sp,
                    color = colors.inkSecondary,
                )
            }
            TextButton(
                onClick = onOpenAccessSettings,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                modifier = Modifier.defaultMinSize(minHeight = ActionButtonMinHeight),
            ) {
                Text(
                    text = stringResource(R.string.capture_status_on_action),
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.accentInk,
                    maxLines = 1,
                )
            }
        }
    }
}

@Preview(widthDp = 384, heightDp = 832, showBackground = true)
@Composable
private fun CaptureScreenPreview() {
    MoneyTheme {
        CaptureScreen(
            CaptureUiState(
                loading = false,
                allowed = true,
                accounts = listOf(AccountOption("a", "Sample Wallet")),
                sources = listOf(PaymentSourceUi("app:wallet", "Sample Wallet", "a"), PaymentSourceUi("app:bank:sample", "Sample Bank 4321", null, waiting = 2)),
            ),
            CaptureActions(),
        )
    }
}
