package com.itskxi.money.data.backup

import android.content.Intent
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.itskxi.money.data.AccountRepository
import com.itskxi.money.data.db.MoneyDatabase
import com.itskxi.money.domain.AccountDraft
import com.itskxi.money.domain.AccountType
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import java.io.IOException
import java.time.Clock
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

/** In-memory stand-in for the owner's Drive. */
private class FakeDriveFiles : DriveFiles {
    val files = mutableListOf<Pair<DriveFile, ByteArray>>()
    var failUploads = false
    private var clockSeconds = 0L

    override suspend fun folderId(token: String) = "folder"

    override suspend fun upload(token: String, folderId: String, name: String, mimeType: String, bytes: ByteArray): DriveFile {
        if (failUploads) throw IOException("offline")
        clockSeconds += 60
        val file = DriveFile("id$clockSeconds", name, Instant.ofEpochSecond(clockSeconds), bytes.size.toLong())
        files += file to bytes
        return file
    }

    override suspend fun list(token: String, folderId: String) = files.map { it.first }.sortedByDescending { it.createdAt }

    override suspend fun download(token: String, fileId: String) = files.first { it.first.id == fileId }.second

    override suspend fun delete(token: String, fileId: String) {
        files.removeAll { it.first.id == fileId }
    }
}

private class FakeAuth(var access: DriveAccess) : DriveAuth {
    override suspend fun authorize() = access
    override fun resultOf(data: Intent?) = access
}

@RunWith(AndroidJUnit4::class)
class DriveBackupTest {

    @get:Rule
    val temp = TemporaryFolder()

    private val offset = ZoneOffset.ofHours(8)
    private var now = Instant.parse("2026-12-21T07:30:00Z")
    private val clock = object : Clock() {
        override fun getZone(): ZoneId = offset
        override fun withZone(zone: ZoneId?) = this
        override fun instant(): Instant = now
    }
    private lateinit var db: MoneyDatabase
    private val drive = FakeDriveFiles()
    private val auth = FakeAuth(DriveAccess.Granted("token"))
    private val settings = InMemoryBackupSettings(connected = true)
    private lateinit var backup: DriveBackup

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), MoneyDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        backup = DriveBackup(BackupManager(db, temp.newFolder("covers"), clock), auth, drive, settings, clock, keep = 2)
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun backUpUploadsAndKeepsOnlyTheNewest() = runTest {
        AccountRepository(db, clock).create(AccountDraft("Wallet", AccountType.EWALLET, "bank"), 1000)
        val fromTestApp = drive.upload("token", "folder", "money-backup-dev-20261220-0900.zip", "", byteArrayOf(1)).id
        // One from before the name got shorter counts like the others, so it goes when it is too old.
        drive.upload("token", "folder", "money-backup-20261220-1000.zip", "", byteArrayOf(1))
        assertEquals(2, backup.list("token").size)
        repeat(3) { backup.backUp("token") }
        // The other app's backup is offered, but neither counted nor removed.
        assertEquals(fromTestApp, backup.list("token").last().id)
        drive.delete("token", fromTestApp)
        assertEquals(2, drive.files.size)
        assertEquals(listOf("id300", "id240"), backup.list("token").map { it.id })
        assertTrue(drive.files.all { it.first.name.startsWith("backup-") })
        assertEquals(LocalDateTime.of(2026, 12, 21, 15, 30), settings.lastBackupAt.value)

        val parsed = backup.fetch("token", "id300")
        assertEquals(1, parsed.info.accounts)
    }

    @Test
    fun scheduledBackupSkipsWhenOffOrRecent() = runTest {
        settings.setAutoBackup(false)
        assertEquals(ScheduledBackupResult.Skipped, backup.runScheduled())
        settings.setAutoBackup(true)
        // Nothing in the app yet.
        assertEquals(ScheduledBackupResult.Skipped, backup.runScheduled())
        addAccount()

        assertEquals(ScheduledBackupResult.Done, backup.runScheduled())
        now = now.plusSeconds(3600)
        assertEquals(ScheduledBackupResult.Skipped, backup.runScheduled())
        now = now.plusSeconds(24 * 3600)
        assertEquals(ScheduledBackupResult.Done, backup.runScheduled())
        assertEquals(2, drive.files.size)

        settings.setDriveConnected(false)
        now = now.plusSeconds(24 * 3600)
        assertEquals(ScheduledBackupResult.Skipped, backup.runScheduled())
    }

    private suspend fun addAccount() = AccountRepository(db, clock).create(AccountDraft("Wallet", AccountType.EWALLET, "bank"), 1000)

    @Test
    fun scheduledBackupReportsReconnectAndNetworkTrouble() = runTest {
        addAccount()
        auth.access = DriveAccess.NeedsConsent(android.app.PendingIntent.getActivity(
            ApplicationProvider.getApplicationContext(), 0, Intent(), android.app.PendingIntent.FLAG_IMMUTABLE,
        ))
        assertEquals(ScheduledBackupResult.NeedsReconnect, backup.runScheduled())
        assertEquals(DriveBackup.RECONNECT_MESSAGE, settings.lastError.value)
        // A day without a network changes nothing about it.
        auth.access = DriveAccess.Failed("no network")
        assertEquals(ScheduledBackupResult.RetryLater, backup.runScheduled())
        assertEquals(DriveBackup.RECONNECT_MESSAGE, settings.lastError.value)

        auth.access = DriveAccess.Granted("token")
        drive.failUploads = true
        assertEquals(ScheduledBackupResult.RetryLater, backup.runScheduled())
        assertEquals("offline", settings.lastError.value)

        drive.failUploads = false
        assertEquals(ScheduledBackupResult.Done, backup.runScheduled())
        assertNull(settings.lastError.value)
    }
}
