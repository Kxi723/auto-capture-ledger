package com.itskxi.money.ui.me

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.itskxi.money.MoneyApplication
import com.itskxi.money.R
import com.itskxi.money.data.FxState
import com.itskxi.money.data.ai.AiResult
import com.itskxi.money.data.capture.PaymentNotificationListener
import com.itskxi.money.data.health.HealthIssue
import com.itskxi.money.data.update.CheckResult
import com.itskxi.money.data.update.UpdateState
import com.itskxi.money.domain.Currencies
import com.itskxi.money.domain.rateText
import com.itskxi.money.domain.symbolOf
import com.itskxi.money.ui.MePage
import com.itskxi.money.ui.budgets.MonthBudgets
import com.itskxi.money.ui.budgets.observeThisMonth
import com.itskxi.money.ui.export.ExportRoute
import com.itskxi.money.ui.icons.MoneyIcons
import com.itskxi.money.ui.stats.wholeMoney
import com.itskxi.money.ui.theme.LightStrength
import com.itskxi.money.ui.theme.LocalBarRoom
import com.itskxi.money.ui.theme.MoneyTheme
import com.itskxi.money.ui.theme.ThemePalette
import com.itskxi.money.ui.theme.blueLight
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

private val ShortDay: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)
private val Clock24: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH)

/** Callbacks of the Me screen; do-nothing defaults for previews. */
data class MeActions(
    val onOpenPage: (MePage) -> Unit = {},
    val onOpenExport: () -> Unit = {},
    val onOpenAiKey: () -> Unit = {},
    val onSetPalette: (ThemePalette) -> Unit = {},
    val onSetCountPending: (Boolean) -> Unit = {},
    val onSetTravelMode: (Boolean) -> Unit = {},
    val onOpenCurrencies: () -> Unit = {},
    /** The owner turned adding payments off on purpose. */
    val onDismissCaptureNotice: () -> Unit = {},
    /** The page of this app in the settings of the phone. */
    val onOpenAppSettings: () -> Unit = {},
    val onCheckForUpdate: () -> Unit = {},
    val onUpdate: () -> Unit = {},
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
    /** It was allowed before; when it is not any more, Android took it away. */
    val captureWanted: Boolean = false,
    /** What has stopped, as of the last check. */
    val issues: List<HealthIssue> = emptyList(),
    /** This month's budgets; null while they load. */
    val budgets: MonthBudgets? = null,
    /** The day the next repeating entry is added, or null when there is none. */
    val nextRepeat: LocalDate? = null,
    val hideAmounts: Boolean = false,
    val update: UpdateState = UpdateState(),
    /** Name and version of the installed app, for the bottom of the page. */
    val version: String = "",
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
        if (captureOn) container.preferences.setCaptureWanted(true)
        onPauseOrDispose { }
    }

    val captureWanted by container.preferences.captureWanted.collectAsStateWithLifecycle()
    val hideAmounts by container.preferences.hideAmounts.collectAsStateWithLifecycle()
    // Years of entries are added up for it, so not on the main thread.
    val budgets by remember(container) { container.observeThisMonth().flowOn(Dispatchers.Default) }.collectAsStateWithLifecycle(null)
    val nextRepeat by remember(container) {
        container.recurringRepository.observe().map { rules -> rules.filter { !it.paused }.mapNotNull { it.nextOn }.minOrNull() }
    }.collectAsStateWithLifecycle(null)

    val issues by container.health.issues.collectAsStateWithLifecycle()
    val updater = container.appUpdater
    val update by updater.state.collectAsStateWithLifecycle()
    val version = remember(context) {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        resources.getString(R.string.me_version, resources.getString(R.string.app_name), info.versionName.orEmpty())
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
    var choosingCurrencies by rememberSaveable { mutableStateOf(false) }
    if (choosingCurrencies) {
        val settings = container.currencySettings
        val locks by produceState<CurrencyLocks?>(null) { value = CurrencyLocks(home = !settings.canChangeHome(), travel = !settings.canChangeTravel()) }
        // A change starts the app's screens again, so the sheet needs no closing.
        CurrencySheet(
            Currencies.pair,
            locks,
            onHome = { container.applicationScope.launch { settings.setHome(it) } },
            onTravel = { container.applicationScope.launch { settings.setTravel(it) } },
            onDismiss = { choosingCurrencies = false },
        )
    }
    if (exporting) ExportRoute(onClose = { exporting = false }, onMessage = onMessage)

    MeScreen(
        state = MeUiState(backup, fx, countPending, ThemePalette.of(paletteName), aiOn, captureOn, captureWanted, issues, budgets, nextRepeat, hideAmounts, update, version),
        actions = MeActions(
            onOpenPage = onOpenPage,
            onOpenExport = { exporting = true },
            onOpenAiKey = { editingAiKey = true },
            onSetPalette = { container.preferences.setPaletteName(it.name) },
            onSetCountPending = container.preferences::setCountPending,
            onSetTravelMode = container.fxRates::setTravelMode,
            onOpenCurrencies = { choosingCurrencies = true },
            onCheckForUpdate = {
                scope.launch {
                    when (updater.check(force = true)) {
                        CheckResult.Found -> Unit
                        CheckResult.UpToDate -> showMessage(resources.getString(R.string.update_msg_latest))
                        CheckResult.Failed -> showMessage(resources.getString(R.string.update_msg_check_failed))
                    }
                }
            },
            onUpdate = {
                scope.launch {
                    // The download goes on when the owner looks at another tab; the installer opens only from here.
                    val file = container.applicationScope.async { updater.download() }.await()
                    if (file != null) context.startActivity(installIntent(context, file)) else showMessage(resources.getString(R.string.update_msg_download_failed))
                }
            },
            onDismissCaptureNotice = { container.preferences.setCaptureWanted(false) },
            onOpenAppSettings = {
                container.applicationScope.launch { container.health.seen(HealthIssue(HealthIssue.Kind.NotListening)) }
                context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
            },
        ),
        modifier = modifier,
    )
}

/** The Me tab: what needs attention, then every setting on one line, in four groups. What needs more room opens as a page or sheet. */
@Composable
fun MeScreen(state: MeUiState, actions: MeActions, modifier: Modifier = Modifier) {
    val colors = MoneyTheme.colors
    val on = stringResource(R.string.me_on)
    val off = stringResource(R.string.me_off)
    Column(
        Modifier
            .fillMaxSize()
            .blueLight(LightStrength.Quiet)
            .then(modifier)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .padding(bottom = LocalBarRoom.current),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(stringResource(R.string.me_title), style = MoneyTheme.type.pageTitle, color = colors.inkPrimary)

        if (state.captureWanted && !state.captureOn) {
            NoticeCard(
                title = stringResource(R.string.me_notice_capture),
                hint = stringResource(R.string.me_notice_capture_hint),
                onClick = { actions.onOpenPage(MePage.Captures) },
                onDismiss = actions.onDismissCaptureNotice,
            )
        }
        if (state.backup.lastError != null) {
            NoticeCard(
                title = stringResource(R.string.me_notice_backup),
                hint = stringResource(R.string.me_notice_backup_hint),
                onClick = { actions.onOpenPage(MePage.Backup) },
            )
        }

        state.issues.forEach { issue ->
            val open = when (issue.kind) {
                HealthIssue.Kind.NotListening -> actions.onOpenAppSettings
                HealthIssue.Kind.Unrecognised -> ({ actions.onOpenPage(MePage.Captures) })
                HealthIssue.Kind.BackupLate -> ({ actions.onOpenPage(MePage.Backup) }).takeIf { state.backup.lastError == null }
                // Shown above, as soon as it happens.
                HealthIssue.Kind.AccessOff, HealthIssue.Kind.BackupReconnect -> null
            }
            if (open != null) NoticeCard(issue.title(LocalResources.current), issue.hint(LocalResources.current), onClick = open)
        }

        state.update.update?.let { update ->
            val downloading = state.update.phase == UpdateState.Phase.Downloading
            NoticeCard(
                title = stringResource(R.string.update_ready, update.versionName),
                hint = when {
                    downloading -> stringResource(R.string.update_downloading, (state.update.progress * 100).roundToInt())
                    update.notes.isEmpty() -> stringResource(R.string.update_hint)
                    else -> update.notes + "\n" + stringResource(R.string.update_hint)
                },
                onClick = { if (state.update.phase == UpdateState.Phase.Idle) actions.onUpdate() },
                calm = true,
                progress = state.update.progress.takeIf { downloading },
            )
        }

        SettingsGroup(stringResource(R.string.me_section_tracking)) {
            PageRow(MoneyIcons.Tag, stringResource(R.string.me_categories)) { actions.onOpenPage(MePage.Categories) }
            RowDivider()
            PageRow(MoneyIcons.Wallet, stringResource(R.string.budgets_title), budgetValue(state.budgets, state.hideAmounts), alert = state.budgets.isOver()) {
                actions.onOpenPage(MePage.Budgets)
            }
            RowDivider()
            PageRow(
                MoneyIcons.Repeat,
                stringResource(R.string.me_recurring),
                state.nextRepeat?.let { stringResource(R.string.me_recurring_next, it.format(ShortDay)) },
            ) { actions.onOpenPage(MePage.Recurring) }
            RowDivider()
            SwitchRow(
                icon = MoneyIcons.Clock,
                title = stringResource(R.string.me_count_pending),
                hint = stringResource(R.string.me_count_pending_hint),
                checked = state.countPending,
                onChange = actions.onSetCountPending,
            )
            RowDivider()
            PageRow(
                MoneyIcons.Wallet,
                stringResource(R.string.currencies_title),
                stringResource(R.string.currencies_value, Currencies.home, Currencies.travel),
                onClick = actions.onOpenCurrencies,
            )
            RowDivider()
            SwitchRow(
                icon = MoneyIcons.Globe,
                title = stringResource(R.string.me_singapore, Currencies.of(Currencies.travel)?.plural.orEmpty()),
                hint = travelHint(state.fx),
                checked = state.fx.travelMode,
                onChange = actions.onSetTravelMode,
            )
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
        }

        SettingsGroup(stringResource(R.string.me_section_data)) {
            PageRow(MoneyIcons.Cloud, stringResource(R.string.backup_title), backupValue(state.backup), alert = state.backup.lastError != null) {
                actions.onOpenPage(MePage.Backup)
            }
            RowDivider()
            PageRow(MoneyIcons.Receipt, stringResource(R.string.me_export), onClick = actions.onOpenExport)
        }

        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(state.version, fontSize = 12.sp, color = colors.inkMuted)
            val checking = state.update.phase == UpdateState.Phase.Checking
            TextButton(onClick = actions.onCheckForUpdate, enabled = state.update.phase == UpdateState.Phase.Idle) {
                Text(
                    stringResource(if (checking) R.string.update_checking else R.string.update_check),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (checking) colors.inkMuted else colors.accentInk,
                )
            }
        }
    }
}

/** Android's own installer, which shows what it is about to install and asks first. */
private fun installIntent(context: Context, app: File): Intent = Intent(Intent.ACTION_VIEW)
    .setDataAndType(FileProvider.getUriForFile(context, "${context.packageName}.files", app), "application/vnd.android.package-archive")
    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)

private fun MonthBudgets?.isOver(): Boolean = this != null && (total ?: categories.firstOrNull())?.let { it.progress.leftSen < 0 } == true

/** What is left of the budget for all spending, or how many categories have one; null without any budget. */
@Composable
private fun budgetValue(budgets: MonthBudgets?, hide: Boolean): String? {
    if (budgets == null || budgets.all.isEmpty()) return null
    val left = budgets.total?.progress?.leftSen
    val over = budgets.categories.count { it.progress.leftSen < 0 }
    return when {
        left != null && left < 0 -> stringResource(R.string.me_budget_over, wholeMoney(-left, hide))
        left != null -> stringResource(R.string.me_budget_left, wholeMoney(left, hide))
        over > 0 -> stringResource(R.string.me_budgets_over, over)
        else -> stringResource(R.string.me_budgets_set, budgets.categories.size)
    }
}

/** The rate is only of interest while it is used. */
@Composable
private fun travelHint(fx: FxState): String {
    if (!fx.travelMode) return stringResource(R.string.me_singapore_hint, Currencies.travel)
    val rate = fx.rateMicros ?: return stringResource(R.string.me_singapore_no_rate)
    return stringResource(R.string.me_singapore_rate, Currencies.travel, symbolOf(Currencies.home), rateText(rate), fx.rateDate?.format(ShortDay).orEmpty())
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
