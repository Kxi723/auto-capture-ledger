package com.itskxi.money.ui.capture

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.itskxi.money.R
import com.itskxi.money.data.capture.CaptureApp
import com.itskxi.money.data.capture.PaymentNotificationListener
import com.itskxi.money.ui.budgets.BudgetAlerts

/** Callbacks of the Auto-add payments page; do-nothing defaults for previews and screenshot tests. */
@Immutable
data class CaptureActions(
    val onBack: () -> Unit = {},
    /** Opens the phone's page where notification access is allowed or taken back. */
    val onOpenAccessSettings: () -> Unit = {},
    /** Account that payments of a source are recorded in. */
    val onChooseAccount: (source: PaymentSourceUi, accountId: String) -> Unit = { _, _ -> },
    val onSetOwnName: (String) -> Unit = {},
    val onChooseOwnBank: (accountId: String) -> Unit = {},
    val onOpenRules: () -> Unit = {},
    /** Returns the source to choose an account for. */
    val onAddApp: (CaptureApp) -> String = { "" },
    val onRemoveApp: (packageName: String) -> Unit = {},
    val onNotesPayees: (Boolean) -> Unit = {},
    val onAskAfterPaying: (Boolean) -> Unit = {},
)

/** The Auto-add payments page wired to its [CaptureViewModel]. It takes the place of the Me tab's content. */
@Composable
fun CaptureRoute(
    onClose: () -> Unit,
    onMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: CaptureViewModel = viewModel(factory = CaptureViewModel.Factory),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val resources = LocalResources.current
    val close by rememberUpdatedState(onClose)
    val showMessage by rememberUpdatedState(onMessage)

    var rulesOpen by rememberSaveable { mutableStateOf(false) }

    var canNotify by remember { mutableStateOf(BudgetAlerts.canNotify(context)) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        canNotify = granted
        if (granted) viewModel.setAsksAfterPaying(true) else showMessage(resources.getString(R.string.prompt_no_permission))
    }

    LifecycleResumeEffect(viewModel) {
        viewModel.setAllowed(PaymentNotificationListener.isAllowed(context))
        canNotify = BudgetAlerts.canNotify(context)
        onPauseOrDispose { }
    }
    val actions = remember(viewModel, context, resources) {
        val added: (Int) -> Unit = { showMessage(resources.getQuantityString(R.plurals.capture_msg_added, it, it)) }
        CaptureActions(
            onBack = { close() },
            onOpenAccessSettings = { openAccessSettings(context) },
            onChooseAccount = { source, accountId -> viewModel.chooseAccount(source, accountId, added) },
            onSetOwnName = { viewModel.setOwnName(it, added) },
            onChooseOwnBank = { viewModel.chooseOwnBank(it, added) },
            onOpenRules = { rulesOpen = true },
            onAddApp = viewModel::addApp,
            onRemoveApp = viewModel::removeApp,
            onNotesPayees = viewModel::setNotesPayees,
            onAskAfterPaying = { on ->
                if (on && !BudgetAlerts.canNotify(context)) permission.launch(Manifest.permission.POST_NOTIFICATIONS) else viewModel.setAsksAfterPaying(on)
            },
        )
    }
    if (rulesOpen) {
        RulesRoute(onClose = { rulesOpen = false }, onMessage = onMessage, modifier = modifier)
        return
    }
    BackHandler(onBack = actions.onBack)
    CaptureScreen(state = state.copy(asksAfterPaying = state.asksAfterPaying && canNotify), actions = actions, modifier = modifier)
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
