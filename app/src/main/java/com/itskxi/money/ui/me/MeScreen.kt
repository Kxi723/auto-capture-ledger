package com.itskxi.money.ui.me

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.itskxi.money.MoneyApplication
import com.itskxi.money.R
import com.itskxi.money.data.FxState
import com.itskxi.money.data.ai.AiResult
import com.itskxi.money.data.capture.PaymentNotificationListener
import com.itskxi.money.domain.rateText
import com.itskxi.money.ui.MePage
import com.itskxi.money.ui.export.ExportRoute
import com.itskxi.money.ui.icons.MoneyIcons
import com.itskxi.money.ui.theme.MoneyTheme
import com.itskxi.money.ui.theme.ThemePalette
import com.itskxi.money.ui.trial.TrialSection
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private val ShortDay: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)
private val Clock24: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH)

/** Callbacks of the Me screen; do-nothing defaults for previews. */
data class MeActions(
    val onOpenPage: (MePage) -> Unit = {},
    val onOpenExport: () -> Unit = {},
    val onOpenAiKey: () -> Unit = {},
    val onSetPalette: (ThemePalette) -> Unit = {},
    val onSetCountPending: (Boolean) -> Unit = {},
    val onSetSingaporeMode: (Boolean) -> Unit = {},
)

/** What the Me screen shows beside each setting. */
data class MeUiState(
    val backup: BackupUiState = BackupUiState(),
    val fx: FxState = FxState(),
    val countPending: Boolean = true,
    val palette: ThemePalette = ThemePalette.Light,
    val aiOn: Boolean = false,
    /** Notification access is allowed, so payments are added by themselves. */
    val captureOn: Boolean = false,
)

/** The Me tab wired to the settings of the app, with the AI settings and export sheets it opens. */
@Composable
fun MeRoute(
    onOpenPage: (MePage) -> Unit,
    onMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
    backupViewModel: BackupViewModel = viewModel(factory = BackupViewModel.Factory),
) {
    val resources = LocalResources.current
    val context = LocalContext.current
    val container = (context.applicationContext as MoneyApplication).container
    val backup by backupViewModel.state.collectAsStateWithLifecycle()
    val countPending by container.preferences.countPending.collectAsStateWithLifecycle()
    val paletteName by container.preferences.paletteName.collectAsStateWithLifecycle()
    val fx by container.fxRates.state.collectAsStateWithLifecycle()
    val showMessage by rememberUpdatedState(onMessage)
    var captureOn by remember { mutableStateOf(PaymentNotificationListener.isAllowed(context)) }
    LifecycleResumeEffect(context) {
        captureOn = PaymentNotificationListener.isAllowed(context)
        onPauseOrDispose { }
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
        state = MeUiState(backup, fx, countPending, ThemePalette.of(paletteName), aiOn, captureOn),
        actions = MeActions(
            onOpenPage = onOpenPage,
            onOpenExport = { exporting = true },
            onOpenAiKey = { editingAiKey = true },
            onSetPalette = { container.preferences.setPaletteName(it.name) },
            onSetCountPending = container.preferences::setCountPending,
            onSetSingaporeMode = container.fxRates::setSingaporeMode,
        ),
        modifier = modifier,
        trial = { TrialSection(container.trial) },
    )
}

/** The Me tab: every setting on one line, in four groups. What needs more room opens as a page or sheet. */
@Composable
fun MeScreen(state: MeUiState, actions: MeActions, modifier: Modifier = Modifier, trial: @Composable () -> Unit = {}) {
    val colors = MoneyTheme.colors
    val on = stringResource(R.string.me_on)
    val off = stringResource(R.string.me_off)
    Column(
        modifier
            .fillMaxSize()
            .background(colors.bgCanvas)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(stringResource(R.string.me_title), style = MoneyTheme.type.pageTitle, color = colors.inkPrimary)
        trial()

        SettingsGroup(stringResource(R.string.me_section_tracking)) {
            PageRow(MoneyIcons.Tag, stringResource(R.string.me_categories)) { actions.onOpenPage(MePage.Categories) }
            RowDivider()
            PageRow(MoneyIcons.Wallet, stringResource(R.string.budgets_title)) { actions.onOpenPage(MePage.Budgets) }
            RowDivider()
            PageRow(MoneyIcons.Repeat, stringResource(R.string.me_recurring)) { actions.onOpenPage(MePage.Recurring) }
        }

        SettingsGroup(stringResource(R.string.me_section_automatic)) {
            PageRow(MoneyIcons.Bell, stringResource(R.string.me_captures), if (state.captureOn) on else off) { actions.onOpenPage(MePage.Captures) }
            RowDivider()
            PageRow(MoneyIcons.Sparkles, stringResource(R.string.ai_key_title), if (state.aiOn) on else off, onClick = actions.onOpenAiKey)
        }

        SettingsGroup(stringResource(R.string.me_section_general)) {
            ChoiceRow(
                icon = MoneyIcons.Image,
                title = stringResource(R.string.me_theme),
                choices = listOf(stringResource(R.string.me_theme_light), stringResource(R.string.me_theme_dark)),
                selected = state.palette.ordinal,
                onSelect = { actions.onSetPalette(ThemePalette.entries[it]) },
            )
            RowDivider()
            SwitchRow(
                icon = MoneyIcons.Clock,
                title = stringResource(R.string.me_count_pending),
                hint = stringResource(R.string.me_count_pending_hint),
                checked = state.countPending,
                onChange = actions.onSetCountPending,
            )
            RowDivider()
            SwitchRow(
                icon = MoneyIcons.Globe,
                title = stringResource(R.string.me_singapore),
                hint = singaporeHint(state.fx),
                checked = state.fx.singaporeMode,
                onChange = actions.onSetSingaporeMode,
            )
        }

        SettingsGroup(stringResource(R.string.me_section_data)) {
            PageRow(MoneyIcons.Cloud, stringResource(R.string.backup_title), backupValue(state.backup), alert = state.backup.lastError != null) {
                actions.onOpenPage(MePage.Backup)
            }
            RowDivider()
            PageRow(MoneyIcons.Receipt, stringResource(R.string.me_export), onClick = actions.onOpenExport)
            RowDivider()
            PageRow(MoneyIcons.Download, stringResource(R.string.import_title)) { actions.onOpenPage(MePage.Import) }
        }
    }
}

/** The rate is only of interest while it is used. */
@Composable
private fun singaporeHint(fx: FxState): String {
    if (!fx.singaporeMode) return stringResource(R.string.me_singapore_hint)
    val rate = fx.rateMicros ?: return stringResource(R.string.me_singapore_no_rate)
    return stringResource(R.string.me_singapore_rate, rateText(rate), fx.rateDate?.format(ShortDay).orEmpty())
}

/** When the last backup was made, or why there is none. */
@Composable
private fun backupValue(backup: BackupUiState): String {
    val last = backup.lastBackupAt
    val today = LocalDate.now()
    return when {
        backup.lastError != null -> stringResource(R.string.me_backup_failed)
        !backup.driveConnected -> stringResource(R.string.me_off)
        last == null -> stringResource(R.string.me_on)
        last.toLocalDate() == today -> last.format(Clock24)
        last.toLocalDate() == today.minusDays(1) -> stringResource(R.string.me_backup_yesterday)
        else -> last.format(ShortDay)
    }
}

@Preview(widthDp = 384, heightDp = 832, showBackground = true)
@Composable
private fun MeScreenPreview() {
    MoneyTheme {
        MeScreen(MeUiState(backup = BackupUiState(driveConnected = true, lastBackupAt = LocalDateTime.now().minusHours(3))), MeActions())
    }
}
