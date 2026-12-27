package com.itskxi.money.ui.export

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.itskxi.money.R
import com.itskxi.money.ui.openToReplace

/** Callbacks of the Export sheet; do-nothing defaults for previews and screenshot tests. */
@Immutable
data class ExportActions(
    val onSetFormat: (ExportFormat) -> Unit = {},
    val onSetPeriod: (ExportPeriod) -> Unit = {},
    /** Asks where to save the file, then writes it. */
    val onExport: () -> Unit = {},
    val onDismiss: () -> Unit = {},
)

/** The Export sheet wired to its [ExportViewModel] and the phone's "save as" screen. */
@Composable
fun ExportRoute(
    onClose: () -> Unit,
    onMessage: (String) -> Unit,
    viewModel: ExportViewModel = viewModel(factory = ExportViewModel.Factory),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val close by rememberUpdatedState(onClose)
    val showMessage by rememberUpdatedState(onMessage)
    // Any type: the name already ends in .xlsx or .csv, and the type can change between two exports.
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { uri ->
        val out = uri?.let { runCatching { context.contentResolver.openToReplace(it) }.getOrNull() }
        if (out != null) {
            viewModel.export(out) { ok ->
                showMessage(context.getString(if (ok) R.string.export_msg_done else R.string.export_msg_failed))
                close()
            }
        } else if (uri != null) {
            showMessage(context.getString(R.string.export_msg_failed))
        }
    }
    ExportSheet(
        state = state,
        actions = ExportActions(
            onSetFormat = viewModel::setFormat,
            onSetPeriod = viewModel::setPeriod,
            onExport = { save.launch(viewModel.fileName()) },
            onDismiss = onClose,
        ),
    )
}
