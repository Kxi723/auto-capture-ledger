package com.itskxi.money.ui.me

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.itskxi.money.R
import com.itskxi.money.ui.theme.MoneyTheme
import java.time.format.DateTimeFormatter
import java.util.Locale

private const val XLSX_TYPE = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
private val When: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE, d MMM yyyy, HH:mm", Locale.ENGLISH)

/** The import from Money Manager wired to [ImportViewModel]: the page to choose a file, then the steps to check it. */
@Composable
fun ImportRoute(
    onClose: () -> Unit,
    onMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ImportViewModel = viewModel(factory = ImportViewModel.Factory),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val resources = LocalResources.current
    val context = LocalContext.current
    val showMessage by rememberUpdatedState(onMessage)
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.open { context.contentResolver.openInputStream(uri) }
    }
    LaunchedEffect(viewModel) {
        viewModel.messages.collect { showMessage(it.text(resources)) }
    }
    val session = state.session
    if (session != null) {
        ImportScreen(
            session = session,
            busy = state.busy,
            actions = ImportActions(
                onBack = viewModel::back,
                onNext = viewModel::next,
                onConfirm = viewModel::confirm,
                onSetTarget = viewModel::setTarget,
                onSetArchived = viewModel::setArchived,
                onSetBalance = viewModel::setBalance,
                onSetCategory = viewModel::setCategory,
            ),
            modifier = modifier,
        )
    } else {
        BackHandler(onBack = onClose)
        ImportStartScreen(
            state = state,
            onBack = onClose,
            onChooseFile = { picker.launch(arrayOf(XLSX_TYPE, "application/octet-stream")) },
            onUndo = viewModel::undoLast,
            modifier = modifier,
        )
    }
}

/** What the import does, or what the last one brought in, with the button to choose a file. */
@Composable
fun ImportStartScreen(state: ImportUiState, onBack: () -> Unit, onChooseFile: () -> Unit, onUndo: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MoneyTheme.colors
    var askUndo by remember { mutableStateOf(false) }
    val last = state.lastImport
    Column(modifier.fillMaxSize().background(colors.bgCanvas)) {
        SettingsHeader(stringResource(R.string.import_title), onBack)
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (last != null) {
                Text(
                    pluralStringResource(R.plurals.import_last, last.entries, last.entries, last.importedAt.format(When)),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.inkPrimary,
                )
            }
            Text(stringResource(R.string.import_intro), fontSize = 14.sp, lineHeight = 20.sp, color = colors.inkSecondary)
            if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth(), color = colors.accent, trackColor = colors.bgSubtle)
            PrimaryButton(stringResource(R.string.import_choose_file), enabled = !state.busy, onClick = onChooseFile)
            if (last != null) {
                TextButton(onClick = { askUndo = true }, enabled = !state.busy, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                    Text(stringResource(R.string.import_undo), color = colors.inkSecondary)
                }
            }
        }
    }
    if (askUndo) {
        AlertDialog(
            onDismissRequest = { askUndo = false },
            containerColor = colors.bgSurface,
            title = { Text(stringResource(R.string.import_undo_title), color = colors.inkPrimary) },
            text = { Text(stringResource(R.string.import_undo_body), color = colors.inkSecondary) },
            dismissButton = {
                TextButton(onClick = { askUndo = false }) { Text(stringResource(R.string.accounts_dialog_cancel), color = colors.inkSecondary) }
            },
            confirmButton = {
                TextButton(onClick = { askUndo = false; onUndo() }) {
                    Text(stringResource(R.string.import_undo_confirm), color = colors.danger, fontWeight = FontWeight.Bold)
                }
            },
        )
    }
}

private fun ImportMessage.text(resources: android.content.res.Resources): String = when (this) {
    is ImportMessage.Imported -> when {
        added == 0 -> resources.getString(R.string.import_msg_nothing_new)
        alreadyThere > 0 -> resources.getQuantityString(R.plurals.import_msg_done_some, added, added, alreadyThere)
        else -> resources.getQuantityString(R.plurals.import_msg_done, added, added)
    }
    is ImportMessage.Undone -> resources.getString(R.string.import_msg_undone)
    ImportMessage.NotAnExport -> resources.getString(R.string.import_msg_not_export)
    is ImportMessage.Failed -> listOfNotNull(resources.getString(R.string.import_msg_failed), detail?.take(120)).joinToString(": ")
}

@Preview(widthDp = 384, heightDp = 832, showBackground = true)
@Composable
private fun ImportStartScreenPreview() {
    MoneyTheme { ImportStartScreen(ImportUiState(), {}, {}, {}) }
}
