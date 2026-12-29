package com.itskxi.money.data.export

import com.itskxi.money.data.db.AccountEntity
import com.itskxi.money.data.db.CategoryEntity
import com.itskxi.money.data.db.PersonEntity
import com.itskxi.money.data.db.TransactionEntity
import com.itskxi.money.data.inMyr
import com.itskxi.money.domain.Currencies
import com.itskxi.money.domain.TransactionStatus
import com.itskxi.money.domain.TransactionType
import com.itskxi.money.domain.formatSen
import java.io.OutputStream
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** One cell of an exported table. */
sealed interface Cell {
    data class Words(val text: String) : Cell
    data class Money(val sen: Long) : Cell
    data class Time(val at: LocalDateTime) : Cell
    data object Empty : Cell
}

val EXPORT_HEADER: List<String> get() = listOf(
    "Date", "Type", "Category", "Subcategory", "Account", "To account", "Amount", "Currency", "Fee",
    "Amount in ${Currencies.home}", "Original amount", "Original currency", "Person", "Note", "Status", "Received amount", "Received currency",
)

/** The entries as table rows under [EXPORT_HEADER], oldest first. Amounts are positive; Type tells the direction. */
fun exportRows(
    entries: List<TransactionEntity>,
    accounts: List<AccountEntity>,
    categories: List<CategoryEntity>,
    persons: List<PersonEntity>,
    latestRate: Long?,
): List<List<Cell>> {
    val accountById = accounts.associateBy { it.id }
    val categoryById = categories.associateBy { it.id }
    val personById = persons.associateBy { it.id }
    return entries.sortedWith(compareBy({ it.occurredAt }, { it.createdAt }, { it.id })).map { entry ->
        val account = accountById[entry.accountId]
        val category = entry.categoryId?.let(categoryById::get)
        val top = category?.parentId?.let(categoryById::get)
        listOf(
            Cell.Time(entry.occurredAt),
            words(entry.type.label),
            words((top ?: category)?.name),
            words(category?.name.takeIf { top != null }),
            // Nothing moves in an account when a debt is written off.
            words(account?.name.takeIf { entry.type != TransactionType.WRITE_OFF }),
            words(entry.toAccountId?.let(accountById::get)?.name),
            Cell.Money(entry.amountSen),
            words(account?.currency),
            if (entry.feeSen > 0) Cell.Money(entry.feeSen) else Cell.Empty,
            Cell.Money(entry.inMyr(entry.amountSen, account?.currency, latestRate)),
            entry.originalAmountMinor?.let(Cell::Money) ?: Cell.Empty,
            words(entry.originalCurrency),
            words(entry.personId?.let(personById::get)?.name),
            words(entry.note),
            words(if (entry.status == TransactionStatus.PENDING) "To confirm" else "Confirmed"),
            // Only for transfers between currencies, where another amount arrives than the one that left.
            entry.toAmountSen?.let(Cell::Money) ?: Cell.Empty,
            words(entry.toAccountId?.takeIf { entry.toAmountSen != null }?.let(accountById::get)?.currency),
        )
    }
}

private fun words(text: String?): Cell = if (text.isNullOrEmpty()) Cell.Empty else Cell.Words(text)

private val TransactionType.label: String
    get() = when (this) {
        TransactionType.EXPENSE -> "Expense"
        TransactionType.INCOME -> "Income"
        TransactionType.TRANSFER -> "Transfer"
        TransactionType.ADJUST_UP -> "Balance up"
        TransactionType.ADJUST_DOWN -> "Balance down"
        TransactionType.LEND -> "Lent"
        TransactionType.COLLECT -> "Received"
        TransactionType.BORROW -> "Borrowed"
        TransactionType.REPAY -> "Paid back"
        TransactionType.WRITE_OFF -> "Written off"
    }

private val CsvTime: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")

/** Writes a CSV that Excel opens correctly (UTF-8 with its mark, CRLF line ends). */
fun writeCsv(rows: List<List<Cell>>, out: OutputStream) {
    val writer = out.bufferedWriter()
    writer.write("\uFEFF")
    (listOf(EXPORT_HEADER.map(Cell::Words)) + rows).forEach { row ->
        writer.write(row.joinToString(",", postfix = "\r\n", transform = ::csv))
    }
    writer.flush()
}

private fun csv(cell: Cell): String = when (cell) {
    is Cell.Words -> {
        // A note such as "=1+1" would run as a formula when a spreadsheet opens the file.
        val text = if (cell.text.first() in "=+-@\t\r") "'${cell.text}" else cell.text
        if (text.any { it in ",\"\r\n" }) "\"${text.replace("\"", "\"\"")}\"" else text
    }
    is Cell.Money -> plain(cell.sen)
    is Cell.Time -> cell.at.format(CsvTime)
    Cell.Empty -> ""
}

/** "1234.50", without thousands separators. */
private fun plain(sen: Long) = formatSen(sen).replace(",", "")

/** Writes a one-sheet .xlsx: real dates and numbers, a bold header that stays in view, and filters. */
fun writeXlsx(rows: List<List<Cell>>, out: OutputStream) {
    val zip = ZipOutputStream(out)
    fun part(name: String, write: (Appendable) -> Unit) {
        zip.putNextEntry(ZipEntry(name))
        val writer = zip.bufferedWriter()
        writer.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""").append('\n')
        write(writer)
        writer.flush()
        zip.closeEntry()
    }
    part("[Content_Types].xml") { it.append(CONTENT_TYPES) }
    part("_rels/.rels") { it.append(ROOT_RELS) }
    part("xl/workbook.xml") { it.append(WORKBOOK) }
    part("xl/_rels/workbook.xml.rels") { it.append(WORKBOOK_RELS) }
    part("xl/styles.xml") { it.append(STYLES) }
    part("xl/worksheets/sheet1.xml") { sheet(rows, it) }
    zip.finish()
}

private fun sheet(rows: List<List<Cell>>, out: Appendable) {
    val last = "${column(EXPORT_HEADER.lastIndex)}${rows.size + 1}"
    out.append("""<worksheet xmlns="$MAIN"><sheetViews><sheetView workbookViewId="0"><pane ySplit="1" topLeftCell="A2" activePane="bottomLeft" state="frozen"/></sheetView></sheetViews><cols>""")
    WIDTHS.forEachIndexed { i, width -> out.append("""<col min="${i + 1}" max="${i + 1}" width="$width" customWidth="1"/>""") }
    out.append("</cols><sheetData>")
    row(1, EXPORT_HEADER.map(Cell::Words), wordStyle = 1, out)
    rows.forEachIndexed { i, cells -> row(i + 2, cells, wordStyle = 0, out) }
    out.append("""</sheetData><autoFilter ref="A1:$last"/></worksheet>""")
}

private fun row(number: Int, cells: List<Cell>, wordStyle: Int, out: Appendable) {
    out.append("""<row r="$number">""")
    cells.forEachIndexed { i, cell ->
        val at = "${column(i)}$number"
        when (cell) {
            is Cell.Words ->
                out.append("""<c r="$at" s="$wordStyle" t="inlineStr"><is><t xml:space="preserve">${xml(cell.text)}</t></is></c>""")
            is Cell.Money -> out.append("""<c r="$at" s="2"><v>${plain(cell.sen)}</v></c>""")
            is Cell.Time -> out.append("""<c r="$at" s="3"><v>${serial(cell.at)}</v></c>""")
            Cell.Empty -> Unit
        }
    }
    out.append("</row>")
}

private fun column(index: Int) = ('A' + index).toString()

/** Days since 1899-12-30, which is how a spreadsheet stores time. */
private fun serial(at: LocalDateTime): String =
    (ChronoUnit.SECONDS.between(LocalDateTime.of(1899, 12, 30, 0, 0), at) / 86_400.0).toBigDecimal().toPlainString()

private fun xml(text: String) = buildString {
    for (c in text) {
        when {
            c == '&' -> append("&amp;")
            c == '<' -> append("&lt;")
            c == '>' -> append("&gt;")
            // Not allowed in XML at all.
            c < ' ' && c !in "\t\n\r" || c == '\uFFFE' || c == '\uFFFF' -> Unit
            else -> append(c)
        }
    }
}

private val WIDTHS = listOf(17, 12, 20, 20, 18, 18, 11, 9, 9, 14, 14, 15, 16, 32, 12, 15, 16)
private const val MAIN = "http://schemas.openxmlformats.org/spreadsheetml/2006/main"
private const val OFFICE = "http://schemas.openxmlformats.org/officeDocument/2006/relationships"
private const val PACKAGE = "http://schemas.openxmlformats.org/package/2006"
private const val TYPE = "application/vnd.openxmlformats-officedocument.spreadsheetml"
private const val CONTENT_TYPES =
    """<Types xmlns="$PACKAGE/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Override PartName="/xl/workbook.xml" ContentType="$TYPE.sheet.main+xml"/><Override PartName="/xl/worksheets/sheet1.xml" ContentType="$TYPE.worksheet+xml"/><Override PartName="/xl/styles.xml" ContentType="$TYPE.styles+xml"/></Types>"""
private const val ROOT_RELS =
    """<Relationships xmlns="$PACKAGE/relationships"><Relationship Id="rId1" Type="$OFFICE/officeDocument" Target="xl/workbook.xml"/></Relationships>"""
private const val WORKBOOK =
    """<workbook xmlns="$MAIN" xmlns:r="$OFFICE"><sheets><sheet name="Ledger" sheetId="1" r:id="rId1"/></sheets></workbook>"""
private const val WORKBOOK_RELS =
    """<Relationships xmlns="$PACKAGE/relationships"><Relationship Id="rId1" Type="$OFFICE/worksheet" Target="worksheets/sheet1.xml"/><Relationship Id="rId2" Type="$OFFICE/styles" Target="styles.xml"/></Relationships>"""

/** Cell styles by number: 0 plain, 1 header, 2 money, 3 date and time. */
private const val STYLES =
    """<styleSheet xmlns="$MAIN"><numFmts count="1"><numFmt numFmtId="164" formatCode="yyyy\-mm\-dd\ hh:mm"/></numFmts><fonts count="2"><font><sz val="11"/><name val="Calibri"/></font><font><b/><sz val="11"/><name val="Calibri"/></font></fonts><fills count="2"><fill><patternFill patternType="none"/></fill><fill><patternFill patternType="gray125"/></fill></fills><borders count="1"><border><left/><right/><top/><bottom/><diagonal/></border></borders><cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs><cellXfs count="4"><xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/><xf numFmtId="0" fontId="1" fillId="0" borderId="0" xfId="0" applyFont="1"/><xf numFmtId="4" fontId="0" fillId="0" borderId="0" xfId="0" applyNumberFormat="1"/><xf numFmtId="164" fontId="0" fillId="0" borderId="0" xfId="0" applyNumberFormat="1"/></cellXfs></styleSheet>"""
