package com.itskxi.money

import android.content.Context
import android.content.SharedPreferences
import androidx.room.Room
import com.itskxi.money.data.AccountRepository
import com.itskxi.money.data.BudgetRepository
import com.itskxi.money.data.CategoryRepository
import com.itskxi.money.data.CoverStore
import com.itskxi.money.data.CurrencySettings
import com.itskxi.money.data.FxRates
import com.itskxi.money.data.IouRepository
import com.itskxi.money.data.RecurringRepository
import com.itskxi.money.data.SharedPrefsUiPreferences
import com.itskxi.money.data.SplitRepository
import com.itskxi.money.data.TransactionRepository
import com.itskxi.money.data.UiPreferences
import com.itskxi.money.data.ai.AiKey
import com.itskxi.money.data.ai.AiModel
import com.itskxi.money.data.ai.AiReader
import com.itskxi.money.data.ai.GeminiClient
import com.itskxi.money.data.backup.BackupManager
import com.itskxi.money.data.backup.BackupSettings
import com.itskxi.money.data.backup.DriveAuth
import com.itskxi.money.data.backup.DriveBackup
import com.itskxi.money.data.backup.DriveFiles
import com.itskxi.money.data.backup.DriveRestClient
import com.itskxi.money.data.backup.GoogleDriveAuth
import com.itskxi.money.data.backup.SharedPrefsBackupSettings
import com.itskxi.money.data.capture.CaptureAccounts
import com.itskxi.money.data.capture.CaptureApps
import com.itskxi.money.data.capture.CaptureDatabase
import com.itskxi.money.data.capture.CaptureRepository
import com.itskxi.money.data.capture.EvidenceStore
import com.itskxi.money.data.capture.OnDeviceTextFinder
import com.itskxi.money.data.capture.PaymentRecorder
import com.itskxi.money.data.capture.PaymentRuleStore
import com.itskxi.money.data.capture.TextFinder
import com.itskxi.money.data.db.MoneyDatabase
import com.itskxi.money.data.capture.CaptureSettings
import com.itskxi.money.data.capture.HeardUntil
import com.itskxi.money.data.capture.PaymentNotificationListener
import com.itskxi.money.data.capture.ShopMemory
import com.itskxi.money.data.health.HealthCheck
import com.itskxi.money.data.importer.MoneyManagerImporter
import com.itskxi.money.data.update.AppUpdater
import com.itskxi.money.ui.budgets.BudgetAlerts
import com.itskxi.money.ui.capture.PaymentPrompts
import com.itskxi.money.ui.me.HealthNotices
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.SendChannel
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.File
import java.time.Clock
import java.util.Currency
import java.util.Locale

/**
 * Hand-written dependency container: one instance per app process, created in [MoneyApplication].
 * Tests build their own container around an in-memory database and a fixed clock.
 */
class AppContainer(
    val database: MoneyDatabase,
    val coverStore: CoverStore,
    val preferences: UiPreferences,
    val fxRates: FxRates,
    captureDatabase: () -> CaptureDatabase,
    evidenceDirectory: File,
    val textFinder: TextFinder,
    captureSettings: SharedPreferences,
    /** Whether an older version of the app was on this phone. */
    isUpdate: Boolean = true,
    val budgetAlerts: BudgetAlerts,
    val aiKey: AiKey,
    aiModel: AiModel = GeminiClient(),
    val backupSettings: BackupSettings,
    val driveAuth: DriveAuth,
    val appUpdater: AppUpdater,
    backupPrefix: String = BackupManager.PREFIX,
    val driveFiles: DriveFiles = DriveRestClient(),
    currencyPrefs: SharedPreferences,
    /** The currency of the place the phone is set to. */
    regionCurrency: String? = null,
    /** Makes the check for what has stopped; it needs the phone. */
    healthCheck: (AppContainer) -> HealthCheck,
    private val shopMemory: ShopMemory? = null,
    /** Asks to confirm a payment that was just made; the person is who was paid or sent the money. */
    private val onPayment: suspend (AppContainer, entryId: String, person: String?) -> Unit = { _, _, _ -> },
    val clock: Clock = Clock.systemDefaultZone(),
    /** Lives as long as the process; for work that must not be cancelled with a screen. */
    val applicationScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
) {
    /** Not lazy: every amount needs it. */
    val currencySettings = CurrencySettings(currencyPrefs, database, isUpdate, regionCurrency) { fxRates.forget() }
    val categoryRepository by lazy { CategoryRepository(database, clock) }
    val accountRepository by lazy { AccountRepository(database, clock) }
    val transactionRepository by lazy { TransactionRepository(database, clock) }
    val iouRepository by lazy { IouRepository(database, clock) }
    val splitRepository by lazy { SplitRepository(database, clock) }
    val recurringRepository by lazy { RecurringRepository(database, fxRates, clock) }
    val aiReader by lazy { AiReader(database, aiKey, aiModel, clock) }
    val budgetRepository by lazy { BudgetRepository(database, clock) }
    val captureAccounts by lazy { CaptureAccounts(captureSettings) }
    val paymentRecorder by lazy { PaymentRecorder(database, transactionRepository, captureAccounts) { fxRates.state.value.rateMicros } }
    val captureApps by lazy { CaptureApps(captureSettings, isUpdate) }
    val paymentRules by lazy { PaymentRuleStore(captureSettings) }
    private val captures by lazy { captureDatabase() }
    val captureRepository by lazy { CaptureRepository(captures, paymentRecorder, transactionRepository, paymentRules, captureApps, clock, shopMemory) { entryId, person -> applicationScope.launch { onPayment(this@AppContainer, entryId, person) } } }
    private val autoAdd by lazy { CaptureSettings(captureSettings, captureApps, paymentRules, captureAccounts) }
    val heardUntil by lazy { HeardUntil(captureSettings) }

    /** Notifications to read, one after the other: a later one must not count as heard before an earlier one is kept. */
    val hearing: SendChannel<suspend () -> Unit> by lazy {
        Channel<suspend () -> Unit>(Channel.UNLIMITED).also { waiting ->
            applicationScope.launch { for (hear in waiting) runCatching { hear() } }
        }
    }
    val health by lazy { healthCheck(this) }
    val evidenceStore by lazy { EvidenceStore({ captures }, database.transactionDao(), evidenceDirectory) }
    val backupManager by lazy { BackupManager(database, coverStore.directory, clock, prefix = backupPrefix, useCurrencies = currencySettings::change, autoAdd = { autoAdd.save()?.put(WANTED, preferences.captureWanted.value) }, useAutoAdd = ::restoreAutoAdd) }
    val driveBackup by lazy { DriveBackup(backupManager, driveAuth, driveFiles, backupSettings, clock) }
    val moneyManagerImporter by lazy { MoneyManagerImporter(database, clock) }

    private fun restoreAutoAdd(saved: JSONObject) {
        autoAdd.restore(saved)
        // On a new phone the access is still missing, and the Me tab says so.
        if (captureApps.chosen.value.isNotEmpty() && saved.optBoolean(WANTED, true)) preferences.setCaptureWanted(true)
        applicationScope.launch { captureRepository.rulesReplaced() }
    }

    companion object {
        /** In the settings of a backup: automatic payments were in use, not turned off. */
        private const val WANTED = "wanted"

        /** Asked at the start of the app, before anything is written that only an older version would have left. */
        private fun hadOlderVersion(context: Context): Boolean =
            context.packageManager.getPackageInfo(context.packageName, 0).let { it.lastUpdateTime > it.firstInstallTime } ||
                context.applicationContext.getDatabasePath(MoneyDatabase.FILE_NAME).exists()

        /** Container backed by the on-device database file. */
        fun create(context: Context): AppContainer = AppContainer(
            database = Room.databaseBuilder(
                context.applicationContext,
                MoneyDatabase::class.java,
                MoneyDatabase.FILE_NAME,
            ).build(),
            coverStore = CoverStore(context),
            preferences = SharedPrefsUiPreferences(context),
            fxRates = FxRates.create(context),
            captureDatabase = { CaptureDatabase.create(context) },
            // Android leaves this folder out of every backup.
            evidenceDirectory = File(context.applicationContext.noBackupFilesDir, "evidence"),
            textFinder = OnDeviceTextFinder(context.applicationContext),
            captureSettings = context.applicationContext
                .getSharedPreferences(CaptureAccounts.FILE_NAME, Context.MODE_PRIVATE),
            isUpdate = hadOlderVersion(context),
            budgetAlerts = BudgetAlerts.create(context),
            aiKey = AiKey.create(context),
            backupSettings = SharedPrefsBackupSettings(context),
            driveAuth = GoogleDriveAuth(context),
            appUpdater = AppUpdater.create(context),
            backupPrefix = BackupManager.prefixFor(context.packageName),
            currencyPrefs = context.applicationContext.getSharedPreferences(CurrencySettings.FILE_NAME, Context.MODE_PRIVATE),
            healthCheck = { container ->
                val app = context.applicationContext
                HealthCheck(
                    prefs = app.getSharedPreferences("health", Context.MODE_PRIVATE),
                    captureWanted = { container.preferences.captureWanted.value },
                    isAllowed = { PaymentNotificationListener.isAllowed(app) },
                    isListening = { waitMillis -> PaymentNotificationListener.isListening(app, waitMillis) },
                    appsMissingPayments = { container.captureRepository.appsMissingPayments().map { it.label } },
                    backup = container.backupSettings,
                    clock = container.clock,
                    show = { HealthNotices.show(app, it) },
                    hide = { HealthNotices.hide(app, it) },
                )
            },
            shopMemory = ShopMemory(context.applicationContext.getSharedPreferences(ShopMemory.FILE_NAME, Context.MODE_PRIVATE)),
            onPayment = { container, entryId, person -> PaymentPrompts.show(context.applicationContext, container, entryId, person) },
            regionCurrency = runCatching { Currency.getInstance(Locale.getDefault())?.currencyCode }.getOrNull(),
        )
    }
}
