package com.itskxi.money.ui.me

import android.content.Intent
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.itskxi.money.data.AccountRepository
import com.itskxi.money.data.backup.BackupManager
import com.itskxi.money.data.backup.DriveAccess
import com.itskxi.money.data.backup.DriveAuth
import com.itskxi.money.data.backup.DriveBackup
import com.itskxi.money.data.backup.DriveFile
import com.itskxi.money.data.backup.DriveFiles
import com.itskxi.money.data.backup.InMemoryBackupSettings
import com.itskxi.money.data.db.MoneyDatabase
import com.itskxi.money.domain.AccountDraft
import com.itskxi.money.domain.AccountType
import com.itskxi.money.ui.closeAfter
import com.itskxi.money.ui.openToReplace
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.FileNotFoundException
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class BackupViewModelTest {
    @get:Rule
    val temporary = TemporaryFolder()

    private val clock: Clock = Clock.fixed(Instant.parse("2026-12-21T07:30:00Z"), ZoneOffset.ofHours(8))
    private val uploaded = mutableListOf<String>()
    private lateinit var db: MoneyDatabase
    private lateinit var viewModel: BackupViewModel

    private val drive = object : DriveFiles {
        override suspend fun folderId(token: String) = "folder"
        override suspend fun upload(token: String, folderId: String, name: String, mimeType: String, bytes: ByteArray): DriveFile {
            uploaded += name
            return DriveFile("1", name, Instant.EPOCH, 1)
        }
        override suspend fun list(token: String, folderId: String) = emptyList<DriveFile>()
        override suspend fun download(token: String, fileId: String) = ByteArray(0)
        override suspend fun delete(token: String, fileId: String) = Unit
    }
    private val auth = object : DriveAuth {
        override suspend fun authorize() = DriveAccess.Granted("token")
        override fun resultOf(data: Intent?) = DriveAccess.Granted("token")
    }

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), MoneyDatabase::class.java).allowMainThreadQueries().build()
        val manager = BackupManager(db, temporary.root, clock)
        val settings = InMemoryBackupSettings()
        viewModel = BackupViewModel(DriveBackup(manager, auth, drive, settings, clock), auth, manager, settings, leftOut = flowOf(2))
    }

    @After
    fun tearDown() {
        db.closeAfter(viewModel)
        Dispatchers.resetMain()
    }

    private suspend fun message() = (viewModel.events.first() as BackupEvent.Message).kind

    private suspend fun idle() = viewModel.state.first { it.busy == null && it.leftOut == 2 }

    @Test
    fun connectingAnEmptyAppUploadsNothing() = runTest {
        viewModel.connect()
        assertEquals(BackupMessage.ConnectedEmpty, message())
        assertEquals(true, viewModel.state.first { it.driveConnected && it.busy == null }.driveConnected)
        assertEquals(emptyList<String>(), uploaded)
        AccountRepository(db, clock).create(AccountDraft("Wallet", AccountType.EWALLET, "bank"))
        viewModel.connect()
        assertEquals(BackupMessage.Connected, message())
        assertEquals(1, uploaded.size)
    }

    @Test
    fun cloudStorageThatCannotEmptyAFileIsUsedAnyway() {
        val file = ByteArrayOutputStream()
        val tried = mutableListOf<String>()
        fun open(mode: String): ByteArrayOutputStream {
            tried += mode
            if (mode == "wt") throw FileNotFoundException("mode") else return file
        }
        assertEquals(file, openToReplace(::open))
        assertEquals(listOf("wt", "w"), tried)
    }

    @Test
    fun aFileThatCannotBeOpenedIsReported() = runTest {
        viewModel.importFrom { throw FileNotFoundException("offline") }
        assertEquals(BackupMessage.Failed, message())
        idle()
        viewModel.importFrom { throw SecurityException("no longer allowed") }
        assertEquals(BackupMessage.Failed, message())
        idle()
        viewModel.exportTo { null }
        assertEquals(BackupMessage.Failed, message())
        idle()

        AccountRepository(db, clock).create(AccountDraft("Wallet", AccountType.EWALLET, "bank"))
        val file = ByteArrayOutputStream()
        viewModel.exportTo { file }
        assertEquals(BackupMessage.Exported, message())
        idle()
        viewModel.importFrom { ByteArrayInputStream(file.toByteArray()) }
        assertEquals(1, viewModel.state.first { it.restorePreview != null }.restorePreview!!.accounts)
    }
}
