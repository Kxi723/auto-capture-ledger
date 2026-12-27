package com.itskxi.money.ui.me

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.itskxi.money.ui.closeAfter
import com.itskxi.money.data.AccountRepository
import com.itskxi.money.data.CategoryRepository
import com.itskxi.money.data.db.MoneyDatabase
import com.itskxi.money.data.importer.MoneyManagerImporter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class ImportViewModelTest {

    private val clock: Clock = Clock.fixed(Instant.parse("2026-12-22T04:00:00Z"), ZoneOffset.ofHours(8))
    private lateinit var db: MoneyDatabase
    private lateinit var accounts: AccountRepository
    private lateinit var viewModel: ImportViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), MoneyDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        accounts = AccountRepository(db, clock)
        viewModel = ImportViewModel(MoneyManagerImporter(db, clock), accounts, CategoryRepository(db, clock))
    }

    @After
    fun tearDown() {
        db.closeAfter(viewModel)
        Dispatchers.resetMain()
    }

    @Test
    fun walksThroughAnImportAndUndoesIt() = runTest {
        CategoryRepository(db, clock).seedDefaultsIfEmpty()
        viewModel.open(export().let { bytes -> { ByteArrayInputStream(bytes) } })
        val opened = requireNotNull(viewModel.state.first { it.session != null && !it.busy }.session)
        // Last used three years before the newest entry.
        assertEquals(mapOf("Wallet" to false, "Old" to true), opened.accounts.associate { it.account.name to it.archived })

        viewModel.next()
        viewModel.setBalance("Wallet", "abc")
        assertEquals(false, viewModel.state.first { it.session?.accounts?.any { a -> a.balanceInvalid } == true }.session?.canContinue)
        viewModel.setBalance("Wallet", "100")
        viewModel.next()
        viewModel.confirm()

        assertEquals(ImportMessage.Imported(added = 2, alreadyThere = 0), viewModel.messages.first())
        val done = viewModel.state.first { it.lastImport != null && !it.busy }
        assertNull(done.session)
        val wallet = accounts.observeActive().first().single()
        assertEquals("Wallet", wallet.name)
        assertEquals(10000L, accounts.balances()[wallet.id])

        viewModel.undoLast()
        viewModel.messages.first()
        assertEquals(emptyList<Any>(), accounts.observeAll().first())
    }

    @Test
    fun otherFilesOnlyShowAMessage() = runTest {
        viewModel.open { ByteArrayInputStream("not a workbook".toByteArray()) }
        assertEquals(ImportMessage.NotAnExport, viewModel.messages.first())
        assertNull(viewModel.state.first { !it.busy }.session)
    }

    private fun export(): ByteArray {
        fun line(vararg cells: String) = cells.joinToString("", "<row>", "</row>") { "<c t=\"inlineStr\"><is><t>$it</t></is></c>" }
        val sheet = "<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\"><sheetData>" +
            line("Date", "Account", "Category", "Subcategory", "Income/Expense", "Amount") +
            line("46300.5", "Wallet", "Transport", "Parking", "Expense", "3") +
            line("45000.5", "Old", "Food", "Lunch", "Expense", "7.5") +
            "</sheetData></worksheet>"
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use {
            it.putNextEntry(ZipEntry("xl/worksheets/sheet1.xml"))
            it.write(sheet.toByteArray())
            it.closeEntry()
        }
        return out.toByteArray()
    }
}
