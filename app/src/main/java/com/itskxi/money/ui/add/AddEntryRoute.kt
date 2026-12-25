package com.itskxi.money.ui.add

import androidx.activity.compose.BackHandler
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
import com.itskxi.money.domain.TransactionType
import java.time.LocalDateTime

/**
 * Callbacks of the add sheet. Every one has a do-nothing default so previews and screenshot
 * tests can pass only what they need.
 */
@Immutable
data class AddEntryActions(
    /** Close without saving (the X button, back gesture or swipe down). */
    val onClose: () -> Unit = {},
    val onSelectType: (TransactionType) -> Unit = {},
    /** '0'..'9', '.', '+', AmountKeypad.BACKSPACE or AmountKeypad.CLEAR. */
    val onKey: (Char) -> Unit = {},
    /** A top-level tile or a sub-category chip was tapped. */
    val onSelectCategory: (categoryId: String) -> Unit = {},
    val onSelectAccount: (accountId: String) -> Unit = {},
    val onSelectToAccount: (accountId: String) -> Unit = {},
    val onSwapAccounts: () -> Unit = {},
    val onApplyShortcut: (TransferShortcutUi) -> Unit = {},
    val onSetFee: (feeSen: Long) -> Unit = {},
    val onSetOccurredAt: (LocalDateTime) -> Unit = {},
    val onSetNote: (String) -> Unit = {},
    /** The currency button beside the amount: RM to S$ and back. */
    val onToggleCurrency: () -> Unit = {},
    /** The bank's own rate for this entry (parseRateMicros); null goes back to the downloaded one. */
    val onSetRate: (rateMicros: Long?) -> Unit = {},
    val onSave: () -> Unit = {},
)

/**
 * The add sheet wired to its [AddEntryViewModel].
 *
 * @param session changes every time the sheet opens, so the form starts clean.
 * @param entryId entry to edit, or null to add a new one.
 * @param type kind of a new entry to start with.
 * @param accountId account of a new entry; null for the usual one.
 * @param toAccountId "To" account of a new transfer.
 * @param onClose hides the sheet.
 * @param onMessage shows a one-line result (the app's snackbar).
 */
@Composable
fun AddEntryRoute(
    session: Int,
    entryId: String?,
    onClose: () -> Unit,
    onMessage: (String) -> Unit,
    type: TransactionType = TransactionType.EXPENSE,
    accountId: String? = null,
    toAccountId: String? = null,
    modifier: Modifier = Modifier,
    viewModel: AddEntryViewModel = viewModel(factory = AddEntryViewModel.Factory),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val resources = LocalResources.current
    val close by rememberUpdatedState(onClose)
    val showMessage by rememberUpdatedState(onMessage)

    LaunchedEffect(session) { viewModel.open(session, entryId, type, accountId, toAccountId) }
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is AddEntryEvent.Saved -> {
                    showMessage(resources.getString(if (event.wasEdit) R.string.add_msg_updated else R.string.add_msg_saved))
                    close()
                }
            }
        }
    }
    BackHandler(onBack = onClose)

    val actions = remember(viewModel, onClose) {
        AddEntryActions(
            onClose = onClose,
            onSelectType = viewModel::selectType,
            onKey = viewModel::pressKey,
            onSelectCategory = viewModel::selectCategory,
            onSelectAccount = viewModel::selectAccount,
            onSelectToAccount = viewModel::selectToAccount,
            onSwapAccounts = viewModel::swapAccounts,
            onApplyShortcut = viewModel::applyShortcut,
            onSetFee = viewModel::setFee,
            onSetOccurredAt = viewModel::setOccurredAt,
            onSetNote = viewModel::setNote,
            onToggleCurrency = viewModel::toggleCurrency,
            onSetRate = viewModel::setRate,
            onSave = viewModel::save,
        )
    }
    AddEntryScreen(state = state, actions = actions, modifier = modifier)
}
