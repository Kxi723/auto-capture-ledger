package com.itskxi.money.ui.capture

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.itskxi.money.R
import com.itskxi.money.domain.BuiltInRule
import com.itskxi.money.domain.PaymentRule
import com.itskxi.money.domain.RuleResult
import com.itskxi.money.ui.icons.MoneyIcons
import com.itskxi.money.ui.me.RowDivider
import com.itskxi.money.ui.me.SettingsGroup
import com.itskxi.money.ui.me.SettingsHeader
import com.itskxi.money.ui.theme.MoneyTheme
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Callbacks of the Rules page; do-nothing defaults for previews and screenshot tests. */
@Immutable
data class RulesActions(
    val onBack: () -> Unit = {},
    val onAdd: () -> Unit = {},
    val onEdit: (PaymentRule) -> Unit = {},
    val onEditBuiltIn: (BuiltInRule) -> Unit = {},
    /** A notification no rule fits was tapped. */
    val onMakeFrom: (RuleSampleUi) -> Unit = {},
    val onClearUnread: () -> Unit = {},
)

/** The Rules page wired to its [RulesViewModel]. */
@Composable
internal fun RulesRoute(
    onClose: () -> Unit,
    onMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: RulesViewModel = viewModel(factory = RulesViewModel.Factory),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val close by rememberUpdatedState(onClose)
    RuleMessages(viewModel, onMessage)
    BackHandler(onBack = onClose)
    val actions = remember(viewModel) { RulesActions({ close() }, viewModel::newRule, viewModel::edit, viewModel::edit, viewModel::makeFrom, viewModel::clearUnread) }
    RulesScreen(state, actions, modifier)
    RuleSheet(viewModel, state)
}

/** "Change rule" in the details of [entryId], an entry made from a notification: only the sheet. */
@Composable
fun EntryRuleRoute(
    entryId: String,
    onClose: () -> Unit,
    onMessage: (String) -> Unit,
    viewModel: RulesViewModel = viewModel(factory = RulesViewModel.Factory),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(entryId) { viewModel.openEntry(entryId) }
    RuleMessages(viewModel, onMessage, onDone = onClose)
    RuleSheet(viewModel, state, onDismiss = onClose)
}

@Composable
private fun RuleMessages(viewModel: RulesViewModel, onMessage: (String) -> Unit, onDone: () -> Unit = {}) {
    val resources = LocalResources.current
    val showMessage by rememberUpdatedState(onMessage)
    val done by rememberUpdatedState(onDone)
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            showMessage(
                when (event) {
                    is RuleEvent.Saved ->
                        if (event.added == 0) resources.getString(R.string.rules_saved) else resources.getQuantityString(R.plurals.rules_saved_added, event.added, event.added)
                    RuleEvent.Deleted -> resources.getString(R.string.rules_deleted)
                    RuleEvent.NoMessage -> resources.getString(R.string.rules_no_message)
                },
            )
            done()
        }
    }
}

/** What a notification has to say to be added, and as what: the owner's rules, what none fits, and the built-in ones. */
@Composable
fun RulesScreen(state: RulesUiState, actions: RulesActions, modifier: Modifier = Modifier) {
    val colors = MoneyTheme.colors
    var all by rememberSaveable { mutableStateOf(false) }
    Column(modifier.fillMaxSize().background(colors.bgCanvas)) {
        SettingsHeader(stringResource(R.string.rules_title), actions.onBack)
        if (state.loading) return@Column
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            HintedGroup(R.string.rules_own, R.string.rules_own_hint) {
                state.rules.own.forEach { rule ->
                    RuleRow(rule.words, state.apps[rule.packageName].orEmpty(), stringResource(rule.outcome.result.label), muted = rule.outcome.result == RuleResult.IGNORE, lacksAccount = state.lacksAccount(rule.outcome)) { actions.onEdit(rule) }
                    RowDivider(start = false)
                }
                LinkRow(stringResource(R.string.rules_add), MoneyIcons.Plus, actions.onAdd)
            }
            if (state.unread.isNotEmpty()) {
                HintedGroup(R.string.rules_unread, R.string.rules_unread_hint) {
                    val shown = if (all) state.unread else state.unread.take(UNREAD_SHOWN)
                    shown.forEachIndexed { index, sample ->
                        if (index > 0) RowDivider(start = false)
                        RuleRow(sample.text.ifEmpty { sample.title }, "${state.apps[sample.packageName].orEmpty()} \u00B7 ${sample.at.format(WhenFormat)}", null, lines = 3) { actions.onMakeFrom(sample) }
                    }
                    RowDivider(start = false)
                    if (shown.size < state.unread.size) {
                        LinkRow(stringResource(R.string.rules_unread_all, state.unread.size)) { all = true }
                    } else {
                        LinkRow(stringResource(R.string.rules_unread_clear), onClick = actions.onClearUnread)
                    }
                }
            }
            val builtIn = BuiltInRule.entries.filter { it.app.packageName in state.apps }
            if (builtIn.isNotEmpty()) HintedGroup(R.string.rules_built_in, R.string.rules_built_in_hint) {
                builtIn.forEachIndexed { index, rule ->
                    if (index > 0) RowDivider(start = false)
                    val result = state.rules.changed[rule]?.result ?: rule.usual
                    RuleRow(stringResource(rule.label), state.rules.words[rule] ?: stringResource(rule.pattern), stringResource(result.label), muted = result == RuleResult.IGNORE, lacksAccount = state.rules.changed[rule]?.let(state::lacksAccount) == true) { actions.onEditBuiltIn(rule) }
                }
            }
        }
    }
}

@Composable
private fun HintedGroup(@StringRes title: Int, @StringRes hint: Int, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SettingsGroup(stringResource(title)) { content() }
        Text(
            stringResource(hint),
            fontSize = 12.5.sp,
            lineHeight = 17.sp,
            color = MoneyTheme.colors.inkMuted,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
    }
}

@Composable
private fun RuleRow(words: String, about: String, result: String?, muted: Boolean = false, lines: Int = 2, lacksAccount: Boolean = false, onClick: () -> Unit) {
    val colors = MoneyTheme.colors
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).defaultMinSize(minHeight = 52.dp).padding(horizontal = 16.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(words, fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold, color = colors.inkPrimary, maxLines = lines, overflow = TextOverflow.Ellipsis)
            if (lacksAccount) Text(stringResource(R.string.rules_account_gone), fontSize = 12.sp, lineHeight = 16.sp, color = colors.danger)
            Text(about, fontSize = 12.sp, lineHeight = 16.sp, color = colors.inkMuted, maxLines = 2)
        }
        if (result != null) {
            Text(result, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = if (muted) colors.inkMuted else colors.accentInk, maxLines = 1)
        }
    }
}

/** A row of blue words that does something. */
@Composable
internal fun LinkRow(text: String, icon: ImageVector? = null, onClick: () -> Unit) {
    val colors = MoneyTheme.colors
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).defaultMinSize(minHeight = 48.dp).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (icon != null) Icon(icon, contentDescription = null, tint = colors.accentInk, modifier = Modifier.size(16.dp))
        Text(text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = colors.accentInk)
    }
}

/** How many unread notifications are shown before "Show all". */
private const val UNREAD_SHOWN = 8

internal val WhenFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE, d MMM HH:mm", Locale.ENGLISH)

@get:StringRes
internal val RuleResult.label: Int
    get() = when (this) {
        RuleResult.EXPENSE -> R.string.rules_expense
        RuleResult.INCOME -> R.string.rules_income
        RuleResult.TRANSFER -> R.string.rules_transfer
        RuleResult.IGNORE -> R.string.rules_ignore
    }

@get:StringRes
internal val BuiltInRule.label: Int
    get() = when (this) {
        BuiltInRule.TNG_PAID -> R.string.rules_tng_paid
        BuiltInRule.TNG_SENT -> R.string.rules_tng_sent
        BuiltInRule.TNG_RECEIVED -> R.string.rules_tng_received
        BuiltInRule.TNG_OWN -> R.string.rules_tng_own
        BuiltInRule.WALLET_PAID -> R.string.rules_wallet_paid
    }

/** The message it knows, with dots for what differs. */
@get:StringRes
internal val BuiltInRule.pattern: Int
    get() = when (this) {
        BuiltInRule.TNG_PAID -> R.string.rules_tng_paid_pattern
        BuiltInRule.TNG_SENT -> R.string.rules_tng_sent_pattern
        BuiltInRule.TNG_RECEIVED -> R.string.rules_tng_received_pattern
        BuiltInRule.TNG_OWN -> R.string.rules_tng_own_pattern
        BuiltInRule.WALLET_PAID -> R.string.rules_wallet_paid_pattern
    }
