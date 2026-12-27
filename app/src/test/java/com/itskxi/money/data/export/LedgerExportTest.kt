package com.itskxi.money.data.export

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.itskxi.money.data.db.AccountEntity
import com.itskxi.money.data.db.CategoryEntity
import com.itskxi.money.data.db.PersonEntity
import com.itskxi.money.data.db.TransactionEntity
import com.itskxi.money.domain.AccountType
import com.itskxi.money.domain.CategoryKind
import com.itskxi.money.domain.TransactionStatus
import com.itskxi.money.domain.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.w3c.dom.Element
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.time.LocalDateTime
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory

@RunWith(AndroidJUnit4::class)
class LedgerExportTest {
    private val noon = LocalDateTime.of(2026, 12, 20, 12, 0)

    private fun account(id: String, name: String, currency: String = "MYR") =
        AccountEntity(id, name, AccountType.BANK, currency, "bank", createdAt = noon, updatedAt = noon)

    private fun category(id: String, name: String, parent: String? = null) =
        CategoryEntity(id, CategoryKind.EXPENSE, parent, id, name, "food", createdAt = noon, updatedAt = noon)

    private fun entry(id: String, type: TransactionType, sen: Long, at: LocalDateTime = noon, account: String = "a") =
        TransactionEntity(id, type, occurredAt = at, accountId = account, amountSen = sen, createdAt = noon, updatedAt = noon)

    private val rows = exportRows(
        entries = listOf(
            entry("2", TransactionType.EXPENSE, 123_450).copy(categoryId = "food.meals", note = "Rice, \"extra\" <egg> & tea"),
            entry("1", TransactionType.LEND, 500, noon.minusDays(1)).copy(personId = "p", note = "=1+1", status = TransactionStatus.PENDING),
            entry("3", TransactionType.TRANSFER, 1_000, noon.plusHours(6), "s").copy(toAccountId = "a", feeSen = 100, toAmountSen = 3_300),
        ),
        accounts = listOf(account("a", "Bank"), account("s", "Trip", "SGD")),
        categories = listOf(category("food", "Food"), category("food.meals", "Meals", "food")),
        persons = listOf(PersonEntity("p", "Alex", createdAt = noon, updatedAt = noon)),
        latestRate = 3_300_000,
    )

    @Test
    fun csvIsSafeAndComplete() {
        val text = ByteArrayOutputStream().also { writeCsv(rows, it) }.toByteArray().decodeToString()
        assertTrue(text.startsWith("\uFEFFDate,Type,"))
        assertEquals(
            listOf(
                "2026-12-19 12:00,Lent,,,Bank,,5.00,MYR,,5.00,,,Alex,'=1+1,To confirm,,",
                "2026-12-20 12:00,Expense,Food,Meals,Bank,,1234.50,MYR,,1234.50,,,,\"Rice, \"\"extra\"\" <egg> & tea\",Confirmed,,",
                "2026-12-20 18:00,Transfer,,,Trip,Bank,10.00,SGD,1.00,33.00,,,,,Confirmed,33.00,MYR",
            ),
            text.trimEnd().split("\r\n").drop(1),
        )
    }

    @Test
    fun xlsxHoldsRealDatesAndNumbers() {
        val bytes = ByteArrayOutputStream().also { writeXlsx(rows, it) }.toByteArray()
        val parts = mutableMapOf<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            while (true) parts[(zip.nextEntry ?: break).name] = zip.readBytes()
        }
        assertEquals(6, parts.size)
        // Every part must be well formed, or Excel refuses the file.
        val documents = parts.mapValues { DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(ByteArrayInputStream(it.value)) }
        val cells = documents.getValue("xl/worksheets/sheet1.xml").getElementsByTagName("c")
        val byPlace = (0 until cells.length).map { cells.item(it) as Element }.associate { it.getAttribute("r") to it.textContent }
        assertEquals("Date", byPlace["A1"])
        assertEquals("46376.5", byPlace["A3"])
        assertEquals("1234.50", byPlace["G3"])
        assertEquals("Rice, \"extra\" <egg> & tea", byPlace["N3"])
        assertEquals("=1+1", byPlace["N2"])
        System.getenv("MM_XLSX")?.let { java.io.File(it).writeBytes(bytes) }
    }

    @Test
    fun emptyLedgerStillMakesAFile() {
        assertTrue(ByteArrayOutputStream().also { writeXlsx(emptyList(), it) }.size() > 0)
        assertEquals(EXPORT_HEADER.size, 17)
        checkNotNull(ApplicationProvider.getApplicationContext())
    }
}
