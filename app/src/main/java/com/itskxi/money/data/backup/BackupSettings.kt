package com.itskxi.money.data.backup

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.LocalDateTime

/** Backup state that must survive restarts (and is not itself part of a backup). */
interface BackupSettings {
    /** True after the owner connected Google Drive once. */
    val driveConnected: StateFlow<Boolean>

    /** True when the daily automatic backup is on. */
    val autoBackup: StateFlow<Boolean>

    /** When the last Drive backup finished, or null. */
    val lastBackupAt: StateFlow<LocalDateTime?>

    /** Why the last automatic backup failed, or null when it worked. */
    val lastError: StateFlow<String?>

    fun setDriveConnected(connected: Boolean)
    fun setAutoBackup(on: Boolean)
    fun recordSuccess(at: LocalDateTime)
    fun recordError(message: String?)
}

/** [BackupSettings] in a private SharedPreferences file. */
class SharedPrefsBackupSettings(context: Context) : BackupSettings {
    private val prefs = context.applicationContext.getSharedPreferences("backup_settings", Context.MODE_PRIVATE)
    private val connected = MutableStateFlow(prefs.getBoolean(KEY_CONNECTED, false))
    private val auto = MutableStateFlow(prefs.getBoolean(KEY_AUTO, true))
    private val last = MutableStateFlow(prefs.getString(KEY_LAST, null)?.let(LocalDateTime::parse))
    private val error = MutableStateFlow(prefs.getString(KEY_ERROR, null))

    override val driveConnected = connected.asStateFlow()
    override val autoBackup = auto.asStateFlow()
    override val lastBackupAt = last.asStateFlow()
    override val lastError = error.asStateFlow()

    override fun setDriveConnected(connected: Boolean) {
        prefs.edit { putBoolean(KEY_CONNECTED, connected) }
        this.connected.value = connected
    }

    override fun setAutoBackup(on: Boolean) {
        prefs.edit { putBoolean(KEY_AUTO, on) }
        auto.value = on
    }

    override fun recordSuccess(at: LocalDateTime) {
        prefs.edit { putString(KEY_LAST, at.toString()).remove(KEY_ERROR) }
        last.value = at
        error.value = null
    }

    override fun recordError(message: String?) {
        prefs.edit { if (message == null) remove(KEY_ERROR) else putString(KEY_ERROR, message) }
        error.value = message
    }

    private companion object {
        const val KEY_CONNECTED = "drive_connected"
        const val KEY_AUTO = "auto_backup"
        const val KEY_LAST = "last_backup_at"
        const val KEY_ERROR = "last_error"
    }
}

/** [BackupSettings] in memory; for tests and previews. */
class InMemoryBackupSettings(
    connected: Boolean = false,
    auto: Boolean = true,
    last: LocalDateTime? = null,
) : BackupSettings {
    private val c = MutableStateFlow(connected)
    private val a = MutableStateFlow(auto)
    private val l = MutableStateFlow(last)
    private val e = MutableStateFlow<String?>(null)
    override val driveConnected = c.asStateFlow()
    override val autoBackup = a.asStateFlow()
    override val lastBackupAt = l.asStateFlow()
    override val lastError = e.asStateFlow()
    override fun setDriveConnected(connected: Boolean) { c.value = connected }
    override fun setAutoBackup(on: Boolean) { a.value = on }
    override fun recordSuccess(at: LocalDateTime) { l.value = at; e.value = null }
    override fun recordError(message: String?) { e.value = message }
}
