package com.itskxi.money.ui.me

import android.app.PendingIntent
import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.itskxi.money.MoneyApplication
import com.itskxi.money.data.backup.BackupInfo
import com.itskxi.money.data.backup.BackupManager
import com.itskxi.money.data.backup.BackupSettings
import com.itskxi.money.data.backup.DriveAccess
import com.itskxi.money.data.backup.DriveAuth
import com.itskxi.money.data.backup.DriveBackup
import com.itskxi.money.data.backup.DriveFile
import com.itskxi.money.data.backup.DriveHttpException
import com.itskxi.money.data.backup.InvalidBackupException
import com.itskxi.money.data.backup.ParsedBackup
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.time.LocalDateTime

/** Long-running work the backup section is doing; the buttons are disabled meanwhile. */
enum class BackupBusy { Connecting, BackingUp, Loading, Restoring, Exporting, Reading }

/** Everything the Backup and restore section shows. */
data class BackupUiState(
    val driveConnected: Boolean = false,
    val autoBackup: Boolean = true,
    val lastBackupAt: LocalDateTime? = null,
    /** Why the last automatic backup failed (show it with a Reconnect hint), or null. */
    val lastError: String? = null,
    val busy: BackupBusy? = null,
    /** Backups in Drive while the restore list is open; null when it is closed. */
    val driveBackups: List<DriveFile>? = null,
    /** A checked backup waiting for the owner to confirm the restore; null otherwise. */
    val restorePreview: BackupInfo? = null,
    /** Entries to confirm whose photo, recording or open question is not in any backup. */
    val leftOut: Int = 0,
)

/** One-off results for the screen. */
sealed interface BackupEvent {
    /** Launch this consent screen (IntentSender) and pass the result to onConsentResult. */
    data class RequestConsent(val intent: PendingIntent) : BackupEvent

    data class Message(val kind: BackupMessage, val detail: String? = null) : BackupEvent
}

/** The results the section reports in a snackbar. */
enum class BackupMessage { Connected, ConnectedEmpty, BackedUp, Restored, Exported, NoBackups, NotABackup, Failed }

private data class Transient(
    val busy: BackupBusy? = null,
    val driveBackups: List<DriveFile>? = null,
    val pending: ParsedBackup? = null,
)

/**
 * State and actions behind Me, Backup and restore. Drive work needs a token; when Google asks the
 * owner to approve first, the action waits, [BackupEvent.RequestConsent] is sent, and the action
 * continues in [onConsentResult].
 */
class BackupViewModel(
    private val drive: DriveBackup,
    private val auth: DriveAuth,
    private val manager: BackupManager,
    private val settings: BackupSettings,
    /** How many entries wait to be confirmed with something a backup leaves out. */
    leftOut: Flow<Int> = flowOf(0),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {

    private val transient = MutableStateFlow(Transient())
    private val eventChannel = Channel<BackupEvent>(Channel.BUFFERED)

    /** Results of the actions below, each delivered once. */
    val events: Flow<BackupEvent> = eventChannel.receiveAsFlow()

    /** The Drive action waiting for the consent screen, if any. */
    private var waitingForConsent: (suspend (String) -> Unit)? = null

    val state: StateFlow<BackupUiState> = combine(
        settings.driveConnected,
        settings.autoBackup,
        settings.lastBackupAt,
        settings.lastError,
        combine(transient, leftOut, ::Pair),
    ) { connected, auto, last, error, (t, left) ->
        BackupUiState(connected, auto, last, error, t.busy, t.driveBackups, t.pending?.info, left)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BackupUiState())

    /** Connects Google Drive and makes the first backup right away, unless there is nothing in the app yet. */
    fun connect() = withDrive(BackupBusy.Connecting) { token ->
        settings.setDriveConnected(true)
        if (drive.hasSomething()) {
            drive.backUp(token)
            send(BackupMessage.Connected)
        } else {
            // An empty backup on top of the list would only be mistaken for a real one.
            send(BackupMessage.ConnectedEmpty)
        }
    }

    fun backUpNow() = withDrive(BackupBusy.BackingUp) { token ->
        drive.backUp(token)
        send(BackupMessage.BackedUp)
    }

    /** Opens the list of backups in Drive. */
    fun openDriveBackups() = withDrive(BackupBusy.Loading) { token ->
        val list = drive.list(token)
        if (list.isEmpty()) send(BackupMessage.NoBackups) else transient.value = transient.value.copy(driveBackups = list)
    }

    fun closeDriveBackups() {
        transient.value = transient.value.copy(driveBackups = null)
    }

    /** Downloads and checks a Drive backup, then asks for confirmation ([BackupUiState.restorePreview]). */
    fun chooseDriveBackup(fileId: String) = withDrive(BackupBusy.Reading) { token ->
        val parsed = drive.fetch(token, fileId)
        transient.value = transient.value.copy(driveBackups = null, pending = parsed)
    }

    /** Writes a backup to a file the owner picked (system file picker; may be Google Drive too). [open] can fail. */
    fun exportTo(open: () -> OutputStream?) = run(BackupBusy.Exporting) {
        val out = withContext(ioDispatcher) { open() } ?: throw IOException()
        out.use { manager.write(it) }
        send(BackupMessage.Exported)
    }

    /** Reads a backup file the owner picked, then asks for confirmation. [open] can fail. */
    fun importFrom(open: () -> InputStream?) = run(BackupBusy.Reading) {
        val input = withContext(ioDispatcher) { open() } ?: throw IOException()
        val parsed = input.use { manager.read(it) }
        transient.value = transient.value.copy(pending = parsed)
    }

    /** Replaces the ledger with the previewed backup. */
    fun confirmRestore() {
        val parsed = transient.value.pending ?: return
        transient.value = transient.value.copy(pending = null)
        run(BackupBusy.Restoring) {
            manager.restore(parsed)
            send(BackupMessage.Restored)
        }
    }

    fun cancelRestore() {
        transient.value = transient.value.copy(pending = null)
    }

    fun setAutoBackup(on: Boolean) = settings.setAutoBackup(on)

    /** File name offered in the system "save as" picker. */
    fun suggestedFileName(): String = manager.fileName()

    /** Stops using Drive on this phone. The backups already in Drive stay there. */
    fun disconnect() {
        settings.setDriveConnected(false)
        settings.recordError(null)
    }

    /** Result of the consent screen from [BackupEvent.RequestConsent]. */
    fun onConsentResult(data: Intent?) {
        val action = waitingForConsent ?: return
        waitingForConsent = null
        when (val access = auth.resultOf(data)) {
            is DriveAccess.Granted -> runWithToken(access.token, action)
            is DriveAccess.NeedsConsent, is DriveAccess.Failed -> {
                setBusy(null)
                viewModelScope.launch { send(BackupMessage.Failed, (access as? DriveAccess.Failed)?.message) }
            }
        }
    }

    private fun withDrive(busy: BackupBusy, action: suspend (String) -> Unit) {
        if (transient.value.busy != null) return
        setBusy(busy)
        viewModelScope.launch {
            val access = try {
                auth.authorize()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                DriveAccess.Failed(e.message ?: e.javaClass.simpleName)
            }
            when (access) {
                is DriveAccess.Granted -> runWithToken(access.token, action)
                is DriveAccess.NeedsConsent -> {
                    waitingForConsent = action
                    eventChannel.send(BackupEvent.RequestConsent(access.intent))
                }
                is DriveAccess.Failed -> {
                    setBusy(null)
                    send(BackupMessage.Failed, access.message)
                }
            }
        }
    }

    private fun runWithToken(token: String, action: suspend (String) -> Unit) {
        viewModelScope.launch {
            try {
                try {
                    action(token)
                } catch (e: DriveHttpException) {
                    // An expired token: ask again once (no screen when access was granted before).
                    if (e.code != 401) throw e
                    val again = auth.authorize() as? DriveAccess.Granted ?: throw e
                    action(again.token)
                }
                settings.recordError(null)
            } catch (e: InvalidBackupException) {
                send(BackupMessage.NotABackup, e.message)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Any other failure (bad Drive reply, Play services trouble) is reported, never a crash.
                send(BackupMessage.Failed, e.message ?: e.javaClass.simpleName)
            } finally {
                setBusy(null)
            }
        }
    }

    private fun run(busy: BackupBusy, action: suspend () -> Unit) {
        if (transient.value.busy != null) return
        setBusy(busy)
        viewModelScope.launch {
            try {
                action()
            } catch (e: InvalidBackupException) {
                send(BackupMessage.NotABackup, e.message)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Any other failure (bad Drive reply, Play services trouble) is reported, never a crash.
                send(BackupMessage.Failed, e.message ?: e.javaClass.simpleName)
            } finally {
                setBusy(null)
            }
        }
    }

    private fun setBusy(busy: BackupBusy?) {
        transient.value = transient.value.copy(busy = busy)
    }

    private suspend fun send(kind: BackupMessage, detail: String? = null) =
        eventChannel.send(BackupEvent.Message(kind, detail))

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as MoneyApplication
                with(app.container) { BackupViewModel(driveBackup, driveAuth, backupManager, backupSettings, evidenceStore.observe().map { it.size }) }
            }
        }
    }
}
