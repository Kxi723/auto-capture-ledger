package com.itskxi.money.data.importer

import com.itskxi.money.domain.Currencies
import com.itskxi.money.domain.MYR
import com.itskxi.money.domain.MmFile
import com.itskxi.money.domain.MmKind
import com.itskxi.money.domain.MmRow
import com.itskxi.money.domain.MmSkipReason
import com.itskxi.money.domain.MmSkipped
import org.xml.sax.Attributes
import org.xml.sax.InputSource
import org.xml.sax.SAXException
import org.xml.sax.helpers.DefaultHandler
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.io.StringReader
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDateTime
import java.util.zip.ZipEntry
import java.util.zip.ZipException
import java.util.zip.ZipFile
import javax.xml.parsers.SAXParserFactory

/** The file is not a Money Manager Excel export; nothing was changed. */
class InvalidMoneyManagerFileException(message: String, cause: Throwable? = null) : IOException(message, cause)

/**
 * Reads the .xlsx that Money Manager exports: one sheet with the columns Date, Account, Category,
 * Subcategory, Note, MYR, Income/Expense, Tag, Description, Amount, Currency, Account.
 *
 * An .xlsx is a zip of XML files, so this needs no spreadsheet library. Dates are Excel serial
 * numbers in local time. "Amount" is trusted over "MYR" (PLAN.md, section 2).
 */
object MoneyManagerFile {

    /** @throws InvalidMoneyManagerFileException when [input] is not such an export. */
    fun read(input: InputStream): MmFile {
        // Through a temporary file: Money Manager writes its zip in a way that only works with
        // random access (stored entries whose size comes after the data).
        val temp = File.createTempFile("money-manager", ".xlsx")
        try {
            temp.outputStream().use { input.copyLimited(it) }
            var strings: ByteArray? = null
            var sheet: ByteArray? = null
            ZipFile(temp).use { zip ->
                fun bytes(entry: ZipEntry) = ByteArrayOutputStream().also { out ->
                    zip.getInputStream(entry).use { it.copyLimited(out) }
                }.toByteArray()
                strings = zip.getEntry("xl/sharedStrings.xml")?.let(::bytes)
                sheet = zip.entries().asSequence().firstOrNull { SHEET.matches(it.name) }?.let(::bytes)
            }
            val shared = strings?.let { SharedStrings().also { handler -> parse(it, handler) }.values }.orEmpty()
            val cells = SheetRows(shared)
            parse(sheet ?: throw InvalidMoneyManagerFileException("No worksheet in the file"), cells)
            return toFile(cells.rows)
        } catch (e: SAXException) {
            throw InvalidMoneyManagerFileException("The worksheet cannot be read", e)
        } catch (e: ZipException) {
            throw InvalidMoneyManagerFileException("Not an Excel file", e)
        } finally {
            temp.delete()
        }
    }

    private fun toFile(rows: List<SheetRow>): MmFile {
        val headerAt = rows.indexOfFirst { row -> row.cells.values.containsAll(listOf("Date", "Income/Expense")) }
        if (headerAt < 0) throw InvalidMoneyManagerFileException("The Money Manager columns are missing")
        // "Account" appears twice; the first is the account name, the second only repeats the amount.
        val columns = HashMap<String, Int>()
        rows[headerAt].cells.toSortedMap().forEach { (column, title) -> columns.putIfAbsent(title.trim(), column) }
        val required = listOf("Date", "Account", "Category", "Income/Expense")
        if (!columns.keys.containsAll(required) || ("Amount" !in columns && Currencies.home !in columns)) {
            throw InvalidMoneyManagerFileException("The Money Manager columns are missing")
        }

        val good = ArrayList<MmRow>()
        val skipped = ArrayList<MmSkipped>()
        for (row in rows.drop(headerAt + 1)) {
            fun cell(title: String) = columns[title]?.let { row.cells[it] }?.trim().orEmpty()
            if (row.cells.values.all { it.isBlank() }) continue
            val at = excelDateTime(cell("Date"))
            val kind = when (cell("Income/Expense")) {
                "Expense" -> MmKind.EXPENSE
                "Income" -> MmKind.INCOME
                "Transfer-Out" -> MmKind.TRANSFER_OUT
                else -> null
            }
            val amount = amountSen(cell("Amount").ifEmpty { cell(Currencies.home) })
            val currency = cell("Currency").ifEmpty { Currencies.home }
            val reason = when {
                at == null || kind == null || amount == null || amount < 0 || cell("Account").isEmpty() -> MmSkipReason.Unreadable
                currency != Currencies.home -> MmSkipReason.OtherCurrency
                amount == 0L -> MmSkipReason.ZeroAmount
                else -> null
            }
            if (reason != null || at == null || kind == null || amount == null) {
                val label = listOf(cell("Category"), cell("Subcategory"), cell("Note"), cell("Description"))
                    .filter { it.isNotEmpty() }.joinToString(" · ")
                skipped += MmSkipped(row.number, reason ?: MmSkipReason.Unreadable, at, label, amount)
                continue
            }
            good += MmRow(
                line = row.number,
                at = at,
                account = cell("Account"),
                category = cell("Category"),
                subcategory = cell("Subcategory"),
                note = cell("Note"),
                description = cell("Description"),
                kind = kind,
                amountSen = amount,
            )
        }
        return MmFile(good, skipped)
    }

    private fun excelDateTime(text: String): LocalDateTime? {
        val serial = text.toDoubleOrNull()?.takeIf { it > 0 && it < 200_000 } ?: return null
        return ExcelEpoch.plusSeconds(Math.round(serial * 86_400))
    }

    private fun amountSen(text: String): Long? = try {
        BigDecimal(text.replace(",", "")).setScale(2, RoundingMode.HALF_UP).movePointRight(2).longValueExact()
    } catch (_: ArithmeticException) {
        null
    } catch (_: NumberFormatException) {
        null
    }

    private fun parse(bytes: ByteArray, handler: DefaultHandler) {
        val factory = SAXParserFactory.newInstance().apply { isNamespaceAware = true }
        factory.newSAXParser().parse(ByteArrayInputStream(bytes), handler)
    }

    private fun InputStream.copyLimited(out: OutputStream) {
        val buffer = ByteArray(16 * 1024)
        var total = 0L
        while (true) {
            val count = read(buffer)
            if (count < 0) return
            total += count
            if (total > MAX_BYTES) throw InvalidMoneyManagerFileException("The file is too large")
            out.write(buffer, 0, count)
        }
    }

    private class SheetRow(val number: Int, val cells: Map<Int, String>)

    /** Never fetches anything a document type declaration points to. */
    private abstract class SafeHandler : DefaultHandler() {
        override fun resolveEntity(publicId: String?, systemId: String?) = InputSource(StringReader(""))
    }

    private class SharedStrings : SafeHandler() {
        val values = ArrayList<String>()
        private val text = StringBuilder()
        private var inText = false
        private var inPhonetic = false

        override fun startElement(uri: String?, localName: String, qName: String?, attributes: Attributes) {
            when (localName) {
                "si" -> text.setLength(0)
                "rPh" -> inPhonetic = true
                "t" -> inText = !inPhonetic
            }
        }

        override fun characters(ch: CharArray, start: Int, length: Int) {
            if (inText) text.append(ch, start, length)
        }

        override fun endElement(uri: String?, localName: String, qName: String?) {
            when (localName) {
                "si" -> values += text.toString()
                "rPh" -> inPhonetic = false
                "t" -> inText = false
            }
        }
    }

    private class SheetRows(private val shared: List<String>) : SafeHandler() {
        val rows = ArrayList<SheetRow>()
        private var cells = HashMap<Int, String>()
        private var rowNumber = 0
        private var column = 0
        private var type: String? = null
        private val text = StringBuilder()
        private var inValue = false

        override fun startElement(uri: String?, localName: String, qName: String?, attributes: Attributes) {
            when (localName) {
                "row" -> {
                    cells = HashMap()
                    rowNumber = attributes.getValue("r")?.toIntOrNull() ?: (rowNumber + 1)
                    column = -1
                }
                "c" -> {
                    column = attributes.getValue("r")?.let(::columnOf) ?: (column + 1)
                    type = attributes.getValue("t")
                    text.setLength(0)
                }
                "v", "t" -> inValue = true
            }
        }

        override fun characters(ch: CharArray, start: Int, length: Int) {
            if (inValue) text.append(ch, start, length)
        }

        override fun endElement(uri: String?, localName: String, qName: String?) {
            when (localName) {
                "v", "t" -> inValue = false
                "c" -> {
                    val raw = text.toString()
                    cells[column] = if (type == "s") raw.toIntOrNull()?.let(shared::getOrNull).orEmpty() else raw
                }
                "row" -> rows += SheetRow(rowNumber, cells)
            }
        }

        /** "B12" is column 1. */
        private fun columnOf(reference: String): Int =
            reference.takeWhile { it in 'A'..'Z' }.fold(0) { sum, letter -> sum * 26 + (letter - 'A' + 1) } - 1
    }

    private val SHEET = Regex("""xl/worksheets/[^/]+\.xml""")
    private val ExcelEpoch: LocalDateTime = LocalDateTime.of(1899, 12, 30, 0, 0)
    private const val MAX_BYTES = 64L * 1024 * 1024
}
