package com.itskxi.money.ui.me

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.activity.compose.LocalActivity
import androidx.compose.ui.graphics.vector.ImageVector
import com.itskxi.money.MoneyApplication
import com.itskxi.money.ui.MePage
import com.itskxi.money.ui.lock.DeviceAuth
import com.itskxi.money.R
import com.itskxi.money.data.FxState
import com.itskxi.money.domain.rateText
import com.itskxi.money.data.backup.BackupInfo
import com.itskxi.money.data.backup.BackupManager
import com.itskxi.money.data.backup.DriveFile
import androidx.compose.runtime.saveable.rememberSaveable
import com.itskxi.money.ui.export.ExportRoute
import com.itskxi.money.ui.icons.MoneyIcons
import com.itskxi.money.data.ai.AiResult
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import com.itskxi.money.ui.theme.MoneyRadius
import com.itskxi.money.ui.theme.MoneyTheme
import com.itskxi.money.ui.theme.ThemePalette
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private const val XLSX_TYPE = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
private val Section = RoundedCornerShape(MoneyRadius.Card)
private val When: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE, d MMM yyyy, HH:mm", Locale.ENGLISH)
private val RateDay: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)
private val Clock24: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH)

/** Callbacks of the Me screen; do-nothing defaults for previews. */
data class MeActions(
    val onConnect: () -> Unit = {},
    val onBackUpNow: () -> Unit = {},
    val onOpenDriveBackups: () -> Unit = {},
    val onCloseDriveBackups: () -> Unit = {},
    val onChooseDriveBackup: (String) -> Unit = {},
    val onExport: () -> Unit = {},
    val onImport: () -> Unit = {},
    val onConfirmRestore: () -> Unit = {},
    val onCancelRestore: () -> Unit = {},
    val onSetAutoBackup: (Boolean) -> Unit = {},
    val onDisconnect: () -> Unit = {},
    val onImportMoneyManager: () -> Unit = {},
    val onUndoImport: () -> Unit = {},
    val onOpenPage: (MePage) -> Unit = {},
    val onOpenExport: () -> Unit = {},
    val onSetAppLock: (Boolean) -> Unit = {},
    val onSetSingaporeMode: (Boolean) -> Unit = {},
    val onSetCountPending: (Boolean) -> Unit = {},
    val onSetPalette: (ThemePalette) -> Unit = {},
    val onOpenAiKey: () -> Unit = {},
)

/**
 * The Me tab wired to [BackupViewModel]: Google consent screen, system file pickers for export
 * and import, and snackbar messages.
 */
@Composable
fun MeRoute(
    onOpenPage: (MePage) -> Unit,
    onMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: BackupViewModel = viewModel(factory = BackupViewModel.Factory),
    importViewModel: ImportViewModel = viewModel(factory = ImportViewModel.Factory),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val importState by importViewModel.state.collectAsStateWithLifecycle()
    val resources = LocalResources.current
    val context = LocalContext.current
    val container = (context.applicationContext as MoneyApplication).container
    val fxRates = container.fxRates
    val appLock by container.appLock.enabled.collectAsStateWithLifecycle()
    val countPending by container.preferences.countPending.collectAsStateWithLifecycle()
    val paletteName by container.preferences.paletteName.collectAsStateWithLifecycle()
    val activity = LocalActivity.current
    val fx by fxRates.state.collectAsStateWithLifecycle()
    val showMessage by rememberUpdatedState(onMessage)

    val consent = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {
        viewModel.onConsentResult(it.data)
    }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(BackupManager.MIME_TYPE)) { uri ->
        uri?.let { context.contentResolver.openOutputStream(it) }?.let(viewModel::exportTo)
    }
    val import = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { context.contentResolver.openInputStream(it) }?.let(viewModel::importFrom)
    }

    val moneyManager = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { context.contentResolver.openInputStream(it) }?.let(importViewModel::open)
    }

    LaunchedEffect(importViewModel) {
        importViewModel.messages.collect { showMessage(it.text(resources)) }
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

    importState.session?.let { session ->
        ImportScreen(
            session = session,
            busy = importState.busy,
            actions = ImportActions(
                onBack = importViewModel::back,
                onNext = importViewModel::next,
                onConfirm = importViewModel::confirm,
                onSetTarget = importViewModel::setTarget,
                onSetArchived = importViewModel::setArchived,
                onSetBalance = importViewModel::setBalance,
                onSetCategory = importViewModel::setCategory,
            ),
            modifier = modifier,
        )
        return
    }

    val aiOn by container.aiKey.isSet.collectAsStateWithLifecycle()
    var editingAiKey by rememberSaveable { mutableStateOf(false) }
    var checkingAiKey by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val aiModel by container.aiKey.model.collectAsStateWithLifecycle()
    if (editingAiKey) {
        // Asked again each time the sheet opens, so the list is always Google's current one.
        val models by produceState(AiModelsUi(aiModel), aiOn) {
            if (aiOn) value = container.aiReader.models().let { AiModelsUi(aiModel, it, failed = it == null) }
        }
        AiKeySheet(
            isSet = aiOn,
            checking = checkingAiKey,
            models = models.copy(selectedId = aiModel),
            onSelectModel = container.aiKey::setModel,
            onSave = { key ->
                checkingAiKey = true
                scope.launch {
                    val text = when (container.aiReader.setKey(key)) {
                        AiResult.KeyRefused -> R.string.ai_key_msg_refused
                        AiResult.Nothing -> R.string.ai_key_msg_saved
                        else -> R.string.ai_key_msg_untested
                    }
                    checkingAiKey = false
                    editingAiKey = false
                    showMessage(resources.getString(text))
                }
            },
            onRemove = {
                container.aiReader.removeKey()
                editingAiKey = false
                showMessage(resources.getString(R.string.ai_key_msg_removed))
            },
            onDismiss = { editingAiKey = false },
        )
    }
    var exporting by rememberSaveable { mutableStateOf(false) }
    if (exporting) ExportRoute(onClose = { exporting = false }, onMessage = onMessage)

    MeScreen(
        state = state,
        importState = importState,
        fx = fx,
        appLock = appLock,
        countPending = countPending,
        palette = ThemePalette.of(paletteName),
        aiOn = aiOn,
        actions = MeActions(
            onConnect = viewModel::connect,
            onBackUpNow = viewModel::backUpNow,
            onOpenDriveBackups = viewModel::openDriveBackups,
            onCloseDriveBackups = viewModel::closeDriveBackups,
            onChooseDriveBackup = viewModel::chooseDriveBackup,
            onExport = { export.launch(viewModel.suggestedFileName()) },
            onImport = { import.launch(arrayOf(BackupManager.MIME_TYPE, "application/octet-stream")) },
            onConfirmRestore = viewModel::confirmRestore,
            onCancelRestore = viewModel::cancelRestore,
            onSetAutoBackup = viewModel::setAutoBackup,
            onDisconnect = viewModel::disconnect,
            onImportMoneyManager = { moneyManager.launch(arrayOf(XLSX_TYPE, "application/octet-stream")) },
            onUndoImport = importViewModel::undoLast,
            onOpenPage = onOpenPage,
            onOpenExport = { exporting = true },
            onSetAppLock = { on ->
                // Confirmed both ways: turning it on proves it works, turning it off proves it is the owner.
                if (activity == null || !DeviceAuth.isAvailable(activity)) {
                    showMessage(resources.getString(R.string.lock_msg_unavailable))
                } else {
                    val title = resources.getString(if (on) R.string.lock_prompt_on else R.string.lock_prompt_off)
                    DeviceAuth.ask(activity, title) { container.appLock.setEnabled(on) }
                }
            },
            onSetSingaporeMode = fxRates::setSingaporeMode,
            onSetCountPending = container.preferences::setCountPending,
            onOpenAiKey = { editingAiKey = true },
            onSetPalette = { container.preferences.setPaletteName(it.name) },
        ),
        modifier = modifier,
    )
}

private fun BackupEvent.Message.text(resources: android.content.res.Resources): String {
    val base = resources.getString(
        when (kind) {
            BackupMessage.Connected -> R.string.backup_msg_connected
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

/** The Me tab: recurring entries, categories, Singapore mode, app lock, backup, and the import from Money Manager. Other settings join it later. */
@Composable
fun MeScreen(
    state: BackupUiState,
    actions: MeActions,
    modifier: Modifier = Modifier,
    importState: ImportUiState = ImportUiState(),
    fx: FxState = FxState(),
    appLock: Boolean = false,
    countPending: Boolean = true,
    palette: ThemePalette = ThemePalette.DustyBlue,
    aiOn: Boolean = false,
) {
    val colors = MoneyTheme.colors
    Column(
        modifier
            .fillMaxSize()
            .background(colors.bgCanvas)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(stringResource(R.string.me_title), style = MoneyTheme.type.pageTitle, color = colors.inkPrimary)
        PagesSection(actions)
        SettingsSection(fx, appLock, countPending, palette, aiOn, actions)
        BackupSection(state, actions)
        ImportSection(importState, actions)
    }

    state.driveBackups?.let { files -> DriveBackupsSheet(files, actions) }
    state.restorePreview?.let { info -> RestoreDialog(info, actions) }
}

@Composable
private fun PagesSection(actions: MeActions) {
    val colors = MoneyTheme.colors
    Column(
        Modifier
            .fillMaxWidth()
            .clip(Section)
            .background(colors.bgSurface)
            .border(1.dp, colors.borderHairline, Section),
    ) {
        PageRow(MoneyIcons.Repeat, stringResource(R.string.me_recurring)) { actions.onOpenPage(MePage.Recurring) }
        HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = colors.borderHairline)
        PageRow(MoneyIcons.Tag, stringResource(R.string.me_categories)) { actions.onOpenPage(MePage.Categories) }
        HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = colors.borderHairline)
        PageRow(MoneyIcons.byKey("bills"), stringResource(R.string.budgets_title)) { actions.onOpenPage(MePage.Budgets) }
        HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = colors.borderHairline)
        PageRow(MoneyIcons.Bell, stringResource(R.string.me_captures)) { actions.onOpenPage(MePage.Captures) }
    }
}

@Composable
private fun SettingsSection(fx: FxState, appLock: Boolean, countPending: Boolean, palette: ThemePalette, aiOn: Boolean, actions: MeActions) {
    val colors = MoneyTheme.colors
    var choosingTheme by rememberSaveable { mutableStateOf(false) }
    if (choosingTheme) ThemeSheet(palette, actions.onSetPalette, onDismiss = { choosingTheme = false })
    Column(
        Modifier
            .fillMaxWidth()
            .clip(Section)
            .background(colors.bgSurface)
            .border(1.dp, colors.borderHairline, Section),
    ) {
        PageRow(MoneyIcons.Image, stringResource(R.string.me_theme), value = palette.displayName) { choosingTheme = true }
        HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = colors.borderHairline)
        PageRow(
            MoneyIcons.Camera,
            stringResource(R.string.ai_key_title),
            value = stringResource(if (aiOn) R.string.ai_key_on else R.string.ai_key_off),
            onClick = actions.onOpenAiKey,
        )
        HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = colors.borderHairline)
        SwitchRow(
            icon = MoneyIcons.Clock,
            title = stringResource(R.string.me_count_pending),
            hint = stringResource(R.string.me_count_pending_hint),
            checked = countPending,
            onChange = actions.onSetCountPending,
        )
        HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = colors.borderHairline)
        SwitchRow(
            icon = MoneyIcons.Globe,
            title = stringResource(R.string.me_singapore),
            hint = fx.rateMicros?.let { rate ->
                stringResource(R.string.me_singapore_rate, rateText(rate), fx.rateDate?.format(RateDay).orEmpty())
            } ?: stringResource(R.string.me_singapore_no_rate),
            checked = fx.singaporeMode,
            onChange = actions.onSetSingaporeMode,
        )
        HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = colors.borderHairline)
        SwitchRow(
            icon = MoneyIcons.Lock,
            title = stringResource(R.string.me_app_lock),
            hint = stringResource(R.string.me_app_lock_hint),
            checked = appLock,
            onChange = actions.onSetAppLock,
        )
    }
}

@Composable
private fun PageRow(icon: ImageVector, title: String, value: String? = null, onClick: () -> Unit) {
    val colors = MoneyTheme.colors
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = colors.accentInk, modifier = Modifier.size(20.dp))
        Spacer(Modifier.size(8.dp))
        Text(title, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = colors.inkPrimary, modifier = Modifier.weight(1f))
        if (value != null) Text(value, fontSize = 13.sp, color = colors.inkMuted, modifier = Modifier.padding(end = 6.dp))
        Icon(
            MoneyIcons.ChevronLeft,
            contentDescription = null,
            tint = colors.inkMuted,
            modifier = Modifier.size(18.dp).graphicsLayer { scaleX = -1f },
        )
    }
}

@Composable
private fun SwitchRow(icon: ImageVector, title: String, hint: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    val colors = MoneyTheme.colors
    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = colors.accentInk, modifier = Modifier.size(20.dp))
        Spacer(Modifier.size(8.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = colors.inkPrimary)
            Text(hint, fontSize = 12.sp, color = colors.inkMuted)
        }
        Spacer(Modifier.size(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(checkedTrackColor = colors.accent, checkedThumbColor = colors.onAccent),
        )
    }
}

@Composable
private fun BackupSection(state: BackupUiState, actions: MeActions) {
    val colors = MoneyTheme.colors
    val busy = state.busy != null
    Column(
        Modifier
            .fillMaxWidth()
            .clip(Section)
            .background(colors.bgSurface)
            .border(1.dp, colors.borderHairline, Section)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(MoneyIcons.Cloud, contentDescription = null, tint = colors.accentInk, modifier = Modifier.size(20.dp))
            Spacer(Modifier.size(8.dp))
            Text(stringResource(R.string.backup_title), fontSize = 15.sp, fontWeight = FontWeight.Bold, color = colors.inkPrimary)
        }

        Text(statusLine(state), fontSize = 13.sp, color = colors.inkSecondary)
        state.lastError?.let { Text(it, fontSize = 12.5.sp, color = colors.swipeDelete) }

        if (busy) {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth(),
                color = colors.accent,
                trackColor = colors.bgSubtle,
            )
        }

        if (!state.driveConnected) {
            PrimaryButton(stringResource(R.string.backup_connect), enabled = !busy, onClick = actions.onConnect)
        } else {
            PrimaryButton(stringResource(R.string.backup_now), enabled = !busy, onClick = actions.onBackUpNow)
            SecondaryButton(stringResource(R.string.backup_restore_drive), enabled = !busy, onClick = actions.onOpenDriveBackups)
            Row(
                Modifier.fillMaxWidth().padding(top = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.backup_auto), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = colors.inkPrimary)
                    Text(stringResource(R.string.backup_auto_hint), fontSize = 12.sp, color = colors.inkMuted)
                }
                Switch(
                    checked = state.autoBackup,
                    onCheckedChange = actions.onSetAutoBackup,
                    colors = SwitchDefaults.colors(checkedTrackColor = colors.accent, checkedThumbColor = colors.onAccent),
                )
            }
        }

        HorizontalDivider(color = colors.borderHairline)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SecondaryButton(stringResource(R.string.backup_export), enabled = !busy, onClick = actions.onExport, modifier = Modifier.weight(1f))
            SecondaryButton(stringResource(R.string.backup_import), enabled = !busy, onClick = actions.onImport, modifier = Modifier.weight(1f))
        }
        TextButton(onClick = actions.onOpenExport, enabled = !busy, modifier = Modifier.align(Alignment.CenterHorizontally)) {
            Text(stringResource(R.string.me_export), color = colors.accentInk)
        }
        if (state.driveConnected) {
            TextButton(onClick = actions.onDisconnect, enabled = !busy, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                Text(stringResource(R.string.backup_disconnect), color = colors.inkSecondary)
            }
        }
    }
}

@Composable
private fun ImportSection(state: ImportUiState, actions: MeActions) {
    val colors = MoneyTheme.colors
    var askUndo by remember { mutableStateOf(false) }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(Section)
            .background(colors.bgSurface)
            .border(1.dp, colors.borderHairline, Section)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(MoneyIcons.Download, contentDescription = null, tint = colors.accentInk, modifier = Modifier.size(20.dp))
            Spacer(Modifier.size(8.dp))
            Text(stringResource(R.string.import_title), fontSize = 15.sp, fontWeight = FontWeight.Bold, color = colors.inkPrimary)
        }
        val last = state.lastImport
        Text(
            if (last == null) {
                stringResource(R.string.import_intro)
            } else {
                pluralStringResource(R.plurals.import_last, last.entries, last.entries, last.importedAt.format(When))
            },
            fontSize = 13.sp,
            color = colors.inkSecondary,
        )
        if (state.busy) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = colors.accent, trackColor = colors.bgSubtle)
        }
        SecondaryButton(stringResource(R.string.import_choose_file), enabled = !state.busy, onClick = actions.onImportMoneyManager)
        if (last != null) {
            TextButton(onClick = { askUndo = true }, enabled = !state.busy, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                Text(stringResource(R.string.import_undo), color = colors.inkSecondary)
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
                TextButton(onClick = { askUndo = false; actions.onUndoImport() }) {
                    Text(stringResource(R.string.import_undo_confirm), color = colors.swipeDelete, fontWeight = FontWeight.Bold)
                }
            },
        )
    }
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
private fun DriveBackupsSheet(files: List<DriveFile>, actions: MeActions) {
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
                    Text(sizeText(file.sizeBytes), fontSize = 12.5.sp, color = colors.inkMuted)
                }
            }
        }
    }
}

@Composable
private fun RestoreDialog(info: BackupInfo, actions: MeActions) {
    val colors = MoneyTheme.colors
    AlertDialog(
        onDismissRequest = actions.onCancelRestore,
        containerColor = colors.bgSurface,
        title = { Text(stringResource(R.string.backup_restore_title), color = colors.inkPrimary) },
        text = {
            Text(
                stringResource(R.string.backup_restore_body, info.createdAt.format(When), info.accounts, info.transactions),
                color = colors.inkSecondary,
            )
        },
        dismissButton = {
            TextButton(onClick = actions.onCancelRestore) { Text(stringResource(R.string.accounts_dialog_cancel), color = colors.inkSecondary) }
        },
        confirmButton = {
            TextButton(onClick = actions.onConfirmRestore) {
                Text(stringResource(R.string.backup_restore_confirm), color = colors.swipeDelete, fontWeight = FontWeight.Bold)
            }
        },
    )
}

@Composable
internal fun PrimaryButton(text: String, enabled: Boolean, onClick: () -> Unit) {
    val colors = MoneyTheme.colors
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(MoneyRadius.Tile),
        colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent),
        modifier = Modifier.fillMaxWidth().height(46.dp),
    ) { Text(text, fontWeight = FontWeight.Bold) }
}

@Composable
private fun SecondaryButton(text: String, enabled: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier.fillMaxWidth()) {
    val colors = MoneyTheme.colors
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(MoneyRadius.Tile),
        border = androidx.compose.foundation.BorderStroke(1.dp, colors.borderStrong),
        modifier = modifier.height(44.dp),
    ) { Text(text, color = colors.accentInk, fontWeight = FontWeight.SemiBold) }
}

private fun sizeText(bytes: Long): String = when {
    bytes >= 1_048_576 -> String.format(Locale.ENGLISH, "%.1f MB", bytes / 1_048_576.0)
    else -> String.format(Locale.ENGLISH, "%d KB", (bytes + 1023) / 1024)
}

@Preview(widthDp = 384, heightDp = 760, showBackground = true)
@Composable
private fun MeScreenPreview() {
    MoneyTheme {
        MeScreen(
            state = BackupUiState(driveConnected = true, lastBackupAt = LocalDateTime.now().minusHours(3)),
            actions = MeActions(),
        )
    }
}
