package com.itskxi.money.ui.me

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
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
import com.itskxi.money.data.backup.BackupInfo
import com.itskxi.money.data.backup.BackupManager
import com.itskxi.money.data.backup.DriveFile
import com.itskxi.money.ui.icons.MoneyIcons
import com.itskxi.money.ui.openToReplace
import com.itskxi.money.ui.theme.MoneyTheme
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val When: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE, d MMM yyyy, HH:mm", Locale.ENGLISH)
private val Clock24: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH)

/** Callbacks of the Backup and restore page; do-nothing defaults for previews. */
data class BackupActions(
    val onBack: () -> Unit = {},
    val onConnect: () -> Unit = {},
    val onBackUpNow: () -> Unit = {},
    val onOpenDriveBackups: () -> Unit = {},
    val onCloseDriveBackups: () -> Unit = {},
    val onChooseDriveBackup: (String) -> Unit = {},
    val onSaveFile: () -> Unit = {},
    val onRestoreFile: () -> Unit = {},
    val onConfirmRestore: () -> Unit = {},
    val onCancelRestore: () -> Unit = {},
    val onSetAutoBackup: (Boolean) -> Unit = {},
    val onDisconnect: () -> Unit = {},
    val onOpenImport: () -> Unit = {},
)

/** The Backup and restore page wired to [BackupViewModel], Google's consent screen and the system file pickers. */
@Composable
fun BackupRoute(
    onClose: () -> Unit,
    onOpenImport: () -> Unit,
    onMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: BackupViewModel = viewModel(factory = BackupViewModel.Factory),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val resources = LocalResources.current
    val context = LocalContext.current
    val showMessage by rememberUpdatedState(onMessage)

    val consent = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {
        viewModel.onConsentResult(it.data)
    }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(BackupManager.MIME_TYPE)) { uri ->
        if (uri != null) viewModel.exportTo { context.contentResolver.openToReplace(uri) }
    }
    val import = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.importFrom { context.contentResolver.openInputStream(uri) }
    }
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is BackupEvent.RequestConsent ->
                    consent.launch(IntentSenderRequest.Builder(event.intent.intentSender).build())
                is BackupEvent.Message -> showMessage(event.text(resources))
            }
        }
    }
    BackHandler(onBack = onClose)
    BackupScreen(
        state = state,
        actions = BackupActions(
            onBack = onClose,
            onConnect = viewModel::connect,
            onBackUpNow = viewModel::backUpNow,
            onOpenDriveBackups = viewModel::openDriveBackups,
            onCloseDriveBackups = viewModel::closeDriveBackups,
            onChooseDriveBackup = viewModel::chooseDriveBackup,
            onSaveFile = { export.launch(viewModel.suggestedFileName()) },
            onRestoreFile = { import.launch(arrayOf(BackupManager.MIME_TYPE, "application/octet-stream")) },
            onConfirmRestore = viewModel::confirmRestore,
            onCancelRestore = viewModel::cancelRestore,
            onSetAutoBackup = viewModel::setAutoBackup,
            onDisconnect = viewModel::disconnect,
            onOpenImport = onOpenImport,
        ),
        modifier = modifier,
    )
}

/** Google Drive first, then backup files the owner keeps, then bringing in entries from another app. */
@Composable
fun BackupScreen(state: BackupUiState, actions: BackupActions, modifier: Modifier = Modifier) {
    val colors = MoneyTheme.colors
    val idle = state.busy == null
    Column(modifier.fillMaxSize().background(colors.bgCanvas)) {
        SettingsHeader(stringResource(R.string.backup_title), actions.onBack)
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (!idle) LinearProgressIndicator(Modifier.fillMaxWidth(), color = colors.accent, trackColor = colors.bgSubtle)
            if (state.leftOut > 0) {
                Text(pluralStringResource(R.plurals.backup_left_out, state.leftOut, state.leftOut), fontSize = 13.sp, lineHeight = 18.sp, color = colors.inkSecondary)
            }
            SettingsGroup(stringResource(R.string.backup_drive)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(statusLine(state), fontSize = 13.sp, color = colors.inkSecondary)
                    state.lastError?.let { Text(it, fontSize = 12.5.sp, color = colors.danger) }
                    if (!state.driveConnected) {
                        PrimaryButton(stringResource(R.string.backup_connect), enabled = idle, onClick = actions.onConnect)
                    } else {
                        PrimaryButton(stringResource(R.string.backup_now), enabled = idle, onClick = actions.onBackUpNow)
                        SecondaryButton(stringResource(R.string.backup_restore_drive), enabled = idle, onClick = actions.onOpenDriveBackups)
                    }
                }
                if (state.driveConnected) {
                    RowDivider(start = false)
                    SwitchRow(
                        title = stringResource(R.string.backup_auto),
                        hint = stringResource(R.string.backup_auto_hint),
                        checked = state.autoBackup,
                        onChange = actions.onSetAutoBackup,
                    )
                    RowDivider(start = false)
                    TextButton(onClick = actions.onDisconnect, enabled = idle, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                        Text(stringResource(R.string.backup_disconnect), color = colors.inkSecondary)
                    }
                }
            }
            SettingsGroup(stringResource(R.string.backup_file)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(stringResource(R.string.backup_file_hint), fontSize = 13.sp, color = colors.inkSecondary)
                    SecondaryButton(stringResource(R.string.backup_export), enabled = idle, onClick = actions.onSaveFile)
                    SecondaryButton(stringResource(R.string.backup_import), enabled = idle, onClick = actions.onRestoreFile)
                }
            }
            SettingsGroup(stringResource(R.string.backup_other_apps)) {
                PageRow(MoneyIcons.Download, stringResource(R.string.import_title), onClick = actions.onOpenImport)
            }
        }
    }

    state.driveBackups?.let { files -> DriveBackupsSheet(files, actions) }
    state.restorePreview?.let { info -> RestoreDialog(info, actions) }
}

private fun BackupEvent.Message.text(resources: android.content.res.Resources): String {
    val base = resources.getString(
        when (kind) {
            BackupMessage.Connected -> R.string.backup_msg_connected
            BackupMessage.ConnectedEmpty -> R.string.backup_msg_connected_empty
            BackupMessage.BackedUp -> R.string.backup_msg_backed_up
            BackupMessage.Restored -> R.string.backup_msg_restored
            BackupMessage.Exported -> R.string.backup_msg_exported
            BackupMessage.NoBackups -> R.string.backup_msg_no_backups
            BackupMessage.NotABackup -> R.string.backup_msg_not_a_backup
            BackupMessage.Failed -> R.string.backup_msg_failed
        },
    )
    return if (kind == BackupMessage.Failed && !detail.isNullOrBlank()) "$base: ${detail.take(120)}" else base
}

@Composable
private fun statusLine(state: BackupUiState): String {
    val last = state.lastBackupAt
    return when {
        !state.driveConnected -> stringResource(R.string.backup_status_off)
        last == null -> stringResource(R.string.backup_status_none)
        else -> stringResource(R.string.backup_status_last, relative(last))
    }
}

@Composable
private fun relative(at: LocalDateTime): String {
    val today = LocalDate.now()
    return when (at.toLocalDate()) {
        today -> stringResource(R.string.backup_today_at, at.format(Clock24))
        today.minusDays(1) -> stringResource(R.string.backup_yesterday_at, at.format(Clock24))
        else -> at.format(When)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DriveBackupsSheet(files: List<DriveFile>, actions: BackupActions) {
    val colors = MoneyTheme.colors
    ModalBottomSheet(
        onDismissRequest = actions.onCloseDriveBackups,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colors.bgSurface,
    ) {
        Text(
            stringResource(R.string.backup_choose),
            style = MoneyTheme.type.pageTitle,
            color = colors.inkPrimary,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
        )
        LazyColumn(Modifier.navigationBarsPadding().padding(bottom = 12.dp)) {
            items(files, key = { it.id }) { file ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { actions.onChooseDriveBackup(file.id) }
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        file.createdAt.atZone(ZoneId.systemDefault()).toLocalDateTime().format(When),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.inkPrimary,
                        modifier = Modifier.weight(1f),
                    )
                    if (BackupManager.isFromTestApp(file.name)) {
                        Text(stringResource(R.string.backup_from_test_app), fontSize = 12.5.sp, color = colors.inkMuted, modifier = Modifier.padding(end = 10.dp))
                    }
                    Text(sizeText(file.sizeBytes), fontSize = 12.5.sp, color = colors.inkMuted)
                }
            }
        }
    }
}

@Composable
private fun RestoreDialog(info: BackupInfo, actions: BackupActions) {
    val colors = MoneyTheme.colors
    AlertDialog(
        onDismissRequest = actions.onCancelRestore,
        containerColor = colors.bgSurface,
        title = { Text(stringResource(R.string.backup_restore_title), color = colors.inkPrimary) },
        text = {
            val rules = info.rules?.takeIf { it > 0 }?.let { "\n\n" + pluralStringResource(R.plurals.backup_restore_rules, it, it) }.orEmpty()
            Text(
                stringResource(R.string.backup_restore_body, info.createdAt.format(When), info.accounts, info.transactions) + rules,
                color = colors.inkSecondary,
            )
        },
        dismissButton = {
            TextButton(onClick = actions.onCancelRestore) { Text(stringResource(R.string.accounts_dialog_cancel), color = colors.inkSecondary) }
        },
        confirmButton = {
            TextButton(onClick = actions.onConfirmRestore) {
                Text(stringResource(R.string.backup_restore_confirm), color = colors.danger, fontWeight = FontWeight.Bold)
            }
        },
    )
}

private fun sizeText(bytes: Long): String = when {
    bytes >= 1_048_576 -> String.format(Locale.ENGLISH, "%.1f MB", bytes / 1_048_576.0)
    else -> String.format(Locale.ENGLISH, "%d KB", (bytes + 1023) / 1024)
}

@Preview(widthDp = 384, heightDp = 832, showBackground = true)
@Composable
private fun BackupScreenPreview() {
    MoneyTheme { BackupScreen(BackupUiState(driveConnected = true, lastBackupAt = LocalDateTime.now().minusHours(3)), BackupActions()) }
}
