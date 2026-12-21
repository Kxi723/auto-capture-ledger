package com.itskxi.money.ui.accounts

import android.content.res.Resources
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.itskxi.money.R
import com.itskxi.money.domain.AccountDraft
import com.itskxi.money.ui.formatMoney

/**
 * Callbacks of the Accounts screen. Every one has a do-nothing default so previews and
 * screenshot tests can pass only what they need.
 */
@Immutable
data class AccountsActions(
    val onToggleHideAmounts: () -> Unit = {},
    /** Save a new account; [cover] is a photo picked in the editor, or null. */
    val onCreate: (draft: AccountDraft, openingBalanceSen: Long, cover: Uri?) -> Unit = { _, _, _ -> },
    val onUpdate: (accountId: String, draft: AccountDraft) -> Unit = { _, _ -> },
    val onArchive: (accountId: String) -> Unit = {},
    /** Set the balance to what the bank or wallet app shows. */
    val onAdjust: (accountId: String, actualSen: Long) -> Unit = { _, _ -> },
    val onChangeCover: (accountId: String, source: Uri) -> Unit = { _, _ -> },
    val onRemoveCover: (accountId: String) -> Unit = {},
    /** "Add" on the card back: open the add sheet with this account preselected. */
    val onAddEntry: (accountId: String) -> Unit = {},
    /** "Transfer" on the card back: open the add sheet in Transfer mode from this account. */
    val onTransfer: (accountId: String) -> Unit = {},
)

/**
 * The Accounts tab wired to its [AccountsViewModel].
 *
 * @param onMessage shows a one-line result (the app's snackbar).
 */
@Composable
fun AccountsRoute(
    onAddEntry: (accountId: String) -> Unit,
    onTransfer: (accountId: String) -> Unit,
    onMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: AccountsViewModel = viewModel(factory = AccountsViewModel.Factory),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val resources = LocalResources.current
    val showMessage by rememberUpdatedState(onMessage)
    val hide by rememberUpdatedState(state.hideAmounts)
    LaunchedEffect(viewModel) {
        viewModel.messages.collect { showMessage(it.text(resources, hide)) }
    }
    val actions = remember(viewModel, onAddEntry, onTransfer) {
        AccountsActions(
            onToggleHideAmounts = viewModel::toggleHideAmounts,
            onCreate = viewModel::create,
            onUpdate = viewModel::update,
            onArchive = viewModel::archive,
            onAdjust = viewModel::adjustBalance,
            onChangeCover = viewModel::changeCover,
            onRemoveCover = viewModel::removeCover,
            onAddEntry = onAddEntry,
            onTransfer = onTransfer,
        )
    }
    AccountsScreen(state = state, actions = actions, modifier = modifier)
}

private fun AccountsMessage.text(resources: Resources, hideAmounts: Boolean): String = when (this) {
    is AccountsMessage.Created -> resources.getString(R.string.accounts_msg_created, name)
    is AccountsMessage.Updated -> resources.getString(R.string.accounts_msg_updated, name)
    is AccountsMessage.Archived -> resources.getString(R.string.accounts_msg_archived, name)
    is AccountsMessage.Adjusted -> resources.getString(
        R.string.accounts_msg_adjusted,
        formatMoney(differenceSen, currency, hide = hideAmounts, signed = true),
    )
    AccountsMessage.AlreadyMatches -> resources.getString(R.string.accounts_msg_already_matches)
    AccountsMessage.CoverFailed -> resources.getString(R.string.accounts_msg_cover_failed)
}
