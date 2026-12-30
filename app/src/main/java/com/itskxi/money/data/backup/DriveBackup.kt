package com.itskxi.money.data.backup

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.CancellationException
import java.time.Clock
import java.time.Duration
import java.time.LocalDateTime

/** What the daily automatic backup did. */
enum class ScheduledBackupResult {
    /** Turned off, not connected, or a backup was made recently. */
    Skipped,
    Done,

    /** Drive needs the owner's approval again; the app shows "Reconnect" (no retry). */
    NeedsReconnect,

    /** Network or Drive trouble; try again later. */
    RetryLater,
}

/**
 * Backups to the owner's Google Drive: the folder "Kept" with one zip per backup, keeping
 * the newest [keep] files. The screen gets the token (it may need the consent screen); the
 * daily worker uses [runScheduled], which never shows anything.
 */
class DriveBackup(
    private val manager: BackupManager,
    private val auth: DriveAuth,
    private val files: DriveFiles,
    private val settings: BackupSettings,
    private val clock: Clock,
    private val keep: Int = KEEP_BACKUPS,
) {

    /** Uploads a backup of the ledger now and removes the oldest ones beyond [keep]. */
    suspend fun backUp(token: String): DriveFile {
        val bytes = ByteArrayOutputStream().also { manager.write(it) }.toByteArray()
        val folder = files.folderId(token)
        val uploaded = files.upload(token, folder, manager.fileName(), BackupManager.MIME_TYPE, bytes)
        files.list(token, folder)
            // The test app and the real one share the folder, but neither removes the backups of the other.
            .filter { manager.isOwn(it.name) }
            .sortedByDescending { it.createdAt }
            .drop(keep)
            .forEach { old -> runCatching { files.delete(token, old.id) } }
        settings.recordSuccess(LocalDateTime.now(clock))
        return uploaded
    }

    /** Backups in the Drive folder, newest first. */
    suspend fun list(token: String): List<DriveFile> =
        files.list(token, files.folderId(token)).filter { BackupManager.isBackup(it.name) }

    /** False while there is nothing worth a backup, as right after installing. */
    suspend fun hasSomething(): Boolean = !manager.isEmpty()

    /** Downloads and checks a backup; nothing changes until [BackupManager.restore]. */
    suspend fun fetch(token: String, fileId: String): ParsedBackup =
        manager.read(ByteArrayInputStream(files.download(token, fileId)))

    /** The daily background backup. Never shows a screen. */
    suspend fun runScheduled(): ScheduledBackupResult {
        if (!settings.driveConnected.value || !settings.autoBackup.value) return ScheduledBackupResult.Skipped
        val last = settings.lastBackupAt.value
        if (last != null && Duration.between(last, LocalDateTime.now(clock)) < MIN_GAP) return ScheduledBackupResult.Skipped
        if (!hasSomething()) return ScheduledBackupResult.Skipped
        val access = try {
            auth.authorize()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            DriveAccess.Failed(e.message ?: e.javaClass.simpleName)
        }
        return when (access) {
            is DriveAccess.NeedsConsent -> {
                settings.recordError(RECONNECT_MESSAGE)
                ScheduledBackupResult.NeedsReconnect
            }
            is DriveAccess.Failed -> {
                // Without a network it is not known whether Drive is connected again.
                if (settings.lastError.value != RECONNECT_MESSAGE) settings.recordError(access.message)
                ScheduledBackupResult.RetryLater
            }
            is DriveAccess.Granted -> try {
                backUp(access.token)
                ScheduledBackupResult.Done
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                settings.recordError(e.message ?: e.javaClass.simpleName)
                ScheduledBackupResult.RetryLater
            }
        }
    }

    companion object {
        /** How many backups stay in Drive (about a month of daily backups). */
        const val KEEP_BACKUPS = 30
        const val RECONNECT_MESSAGE = "Google Drive needs to be connected again"

        /** A manual backup within this time makes the daily one skip a day. */
        private val MIN_GAP: Duration = Duration.ofHours(20)
    }
}
