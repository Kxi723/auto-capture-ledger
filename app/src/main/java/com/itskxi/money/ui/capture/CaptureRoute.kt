package com.itskxi.money.ui.capture

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.itskxi.money.R
import com.itskxi.money.data.capture.PaymentNotificationListener
import com.itskxi.money.data.capture.RecordResult

/** Callbacks of the Payment notifications screen; do-nothing defaults for previews and screenshot tests. */
@Immutable
data class CaptureActions(
    val onBack: () -> Unit = {},
    /** Opens the phone's page where notification access is allowed or taken back. */
    val onOpenAccessSettings: () -> Unit = {},
    /** Copies a sample as the owner edited it. */
    val onCopy: (text: String) -> Unit = {},
    val onDelete: (id: String) -> Unit = {},
    /** Deletes every captured notification; confirm first. */
    val onClear: () -> Unit = {},
    /** Account that payments of a source (see PaymentSourceUi) are recorded in. */
    val onChooseAccount: (sourceKey: String, accountId: String) -> Unit = { _, _ -> },
    /** Adds a notification that is not in the ledger yet. */
    val onAddToLedger: (id: String) -> Unit = {},
)

/** The Payment notifications screen wired to its [CaptureViewModel]. It takes the place of the Me tab's content. */
@Composable
fun CaptureRoute(
    onClose: () -> Unit,
    onMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: CaptureViewModel = viewModel(factory = CaptureViewModel.Factory),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val close by rememberUpdatedState(onClose)
    val showMessage by rememberUpdatedState(onMessage)

    LifecycleResumeEffect(viewModel) {
        viewModel.setAllowed(PaymentNotificationListener.isAllowed(context))
        onPauseOrDispose { }
    }
    val actions = remember(viewModel, context) {
        CaptureActions(
            onBack = { close() },
            onOpenAccessSettings = { openAccessSettings(context) },
            onCopy = { text ->
                context.getSystemService(ClipboardManager::class.java)
                    .setPrimaryClip(ClipData.newPlainText("Notification sample", text))
                // Newer phones show their own confirmation.
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) showMessage(context.getString(R.string.capture_msg_copied))
            },
            onDelete = viewModel::delete,
            onClear = viewModel::clear,
            onChooseAccount = viewModel::chooseAccount,
            onAddToLedger = { id ->
                viewModel.addToLedger(id) { result ->
                    val text = when (result) {
                        is RecordResult.Added -> if (result.maybeTwice) R.string.capture_msg_added_similar else R.string.capture_msg_added
                        is RecordResult.AlreadyThere -> R.string.share_already_there
                        RecordResult.NoAccount -> R.string.capture_msg_choose_account
                    }
                    showMessage(context.getString(text))
                }
            },
        )
    }
    BackHandler(onBack = actions.onBack)
    CaptureScreen(state = state, actions = actions, modifier = modifier)
}

/** This app's own switch when the phone has that page, else the list of all apps. */
private fun openAccessSettings(context: Context) {
    val own = Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS).putExtra(
        Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,
        PaymentNotificationListener.component(context).flattenToString(),
    )
    try {
        context.startActivity(own)
    } catch (_: ActivityNotFoundException) {
        context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
    }
}
