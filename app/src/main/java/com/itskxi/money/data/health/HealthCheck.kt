package com.itskxi.money.data.health

import android.content.SharedPreferences
import androidx.core.content.edit
import com.itskxi.money.data.backup.BackupSettings
import com.itskxi.money.data.backup.DriveBackup
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Clock
import java.time.Duration
import java.time.LocalDateTime

/** Something the app does by itself and does no longer. */
data class HealthIssue(val kind: Kind, val app: String = "") {
    enum class Kind {
        /** Notification access was taken away. */
        AccessOff,

        /** It is allowed, but Android hands nothing over. */
        NotListening,

        /** The last notifications of [app] with an amount fitted no rule. */
        Unrecognised,

        /** Google Drive has to be connected again. */
        BackupReconnect,

        /** No new backup for days. */
        BackupLate,
    }

    val key: String get() = "${kind.name}:$app"
}

/**
 * Notices when payments are no longer added or the backup no longer works, which would otherwise only show once
 * something is missing.
 *
 * @param isListening may take a while, see PaymentNotificationListener.
 * @param show tells the owner outside the app. @return false when it could not.
 */
class HealthCheck(
    private val prefs: SharedPreferences,
    private val captureWanted: () -> Boolean,
    private val isAllowed: () -> Boolean,
    private val isListening: suspend (waitMillis: Long) -> Boolean,
    private val appsMissingPayments: suspend () -> List<String>,
    private val backup: BackupSettings,
    private val clock: Clock,
    private val show: (HealthIssue) -> Boolean,
    private val hide: (key: String) -> Unit,
) {
    private val mutex = Mutex()
    private val current = MutableStateFlow(emptyList<HealthIssue>())

    /** As of the last [check]. */
    val issues: StateFlow<List<HealthIssue>> = current.asStateFlow()

    /** @param tell show each new issue once outside the app, until it is solved and comes back. */
    suspend fun check(tell: Boolean): List<HealthIssue> = mutex.withLock {
        val told = prefs.getStringSet(TOLD, null).orEmpty()
        val backup = listOfNotNull(backup())
        // Known at once, while the other may take a moment.
        current.value = current.value.filter { it.kind !in BACKUP } + backup
        val capture = capture(told, tell)
        val found = capture + backup
        current.value = found
        // Whether an app still misses payments is not known while nothing is heard at all.
        val unknown = if (capture.any { it.kind == HealthIssue.Kind.AccessOff || it.kind == HealthIssue.Kind.NotListening }) told.filter { it.startsWith(HealthIssue.Kind.Unrecognised.name) } else emptyList()
        val keys = (found.map { it.key } + unknown).toSet()
        (told - keys).forEach(hide)
        val shown = if (tell) found.filter { it.key !in told && show(it) }.map { it.key } else emptyList()
        prefs.edit { putStringSet(TOLD, (told intersect keys) + shown) }
        found
    }

    /** The owner has seen what to do about it. If it did not help, the next check in the background tells again. */
    suspend fun seen(issue: HealthIssue) = mutex.withLock {
        prefs.edit { putStringSet(TOLD, prefs.getStringSet(TOLD, null).orEmpty() - issue.key) }
        hide(issue.key)
        current.value -= issue
    }

    private suspend fun capture(told: Set<String>, inBackground: Boolean): List<HealthIssue> = when {
        !captureWanted() -> emptyList()
        !isAllowed() -> listOf(HealthIssue(HealthIssue.Kind.AccessOff))
        // Opening the app often starts it again for a while, but the cause is still there.
        !isListening(if (inBackground) LONG_WAIT else SHORT_WAIT) || !inBackground && NOT_LISTENING.key in told -> listOf(NOT_LISTENING)
        else -> appsMissingPayments().map { HealthIssue(HealthIssue.Kind.Unrecognised, it) }
    }

    private fun backup(): HealthIssue? {
        if (!backup.driveConnected.value || !backup.autoBackup.value) return null
        if (backup.lastError.value == DriveBackup.RECONNECT_MESSAGE) return HealthIssue(HealthIssue.Kind.BackupReconnect)
        // One failure is often only a missing network, and it is tried again.
        val last = backup.lastBackupAt.value ?: failingSince() ?: return null
        return HealthIssue(HealthIssue.Kind.BackupLate).takeIf { Duration.between(last, LocalDateTime.now(clock)) > LATE }
    }

    /** Since when it fails without one that ever worked; null when there was nothing to back up yet. */
    private fun failingSince(): LocalDateTime? {
        if (backup.lastError.value == null) return null
        prefs.getString(FAILING, null)?.let { return LocalDateTime.parse(it) }
        return LocalDateTime.now(clock).also { prefs.edit { putString(FAILING, it.toString()) } }
    }

    /** True the first time only: whether to ask for the permission to show notifications. */
    fun askOnce(): Boolean = !prefs.getBoolean(ASKED, false).also { asked -> if (!asked) prefs.edit { putBoolean(ASKED, true) } }

    companion object {
        const val LATE_DAYS = 3L
        private val LATE = Duration.ofDays(LATE_DAYS)
        private const val LONG_WAIT = 30_000L
        private const val SHORT_WAIT = 3_000L
        private val NOT_LISTENING = HealthIssue(HealthIssue.Kind.NotListening)
        private val BACKUP = setOf(HealthIssue.Kind.BackupReconnect, HealthIssue.Kind.BackupLate)
        private const val FAILING = "failing_since"
        private const val TOLD = "told"
        private const val ASKED = "asked"
    }
}
