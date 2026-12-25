package com.itskxi.money.ui.budgets

import android.Manifest
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.itskxi.money.R

/** Callbacks of the Budgets screen; do-nothing defaults for previews and screenshot tests. */
@Immutable
data class BudgetsActions(
    val onBack: () -> Unit = {},
    /** Sets a new budget or changes one; categoryId is null for all spending. */
    val onSetBudget: (categoryId: String?, amountSen: Long) -> Unit = { _, _ -> },
    val onRemoveBudget: (categoryId: String?) -> Unit = {},
    val onSetAlerts: (Boolean) -> Unit = {},
)

/** The Budgets screen wired to its [BudgetsViewModel]. */
@Composable
fun BudgetsRoute(
    onClose: () -> Unit,
    onMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: BudgetsViewModel = viewModel(factory = BudgetsViewModel.Factory),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val close by rememberUpdatedState(onClose)
    val showMessage by rememberUpdatedState(onMessage)
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) viewModel.setAlerts(true) else showMessage(context.getString(R.string.budgets_msg_no_permission))
    }
    val actions = remember(viewModel, context) {
        BudgetsActions(
            onBack = { close() },
            onSetBudget = viewModel::setBudget,
            onRemoveBudget = viewModel::removeBudget,
            onSetAlerts = { on ->
                if (on && !BudgetAlerts.canNotify(context)) {
                    permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    viewModel.setAlerts(on)
                }
            },
        )
    }
    BackHandler(onBack = actions.onBack)
    BudgetsScreen(state = state, actions = actions, modifier = modifier)
}
