package com.itskxi.money.domain

import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs

/** One line of text found in a picture, with its place in pixels. */
data class OcrLine(val text: String, val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val centerY: Float get() = (top + bottom) / 2f
}

/** A payment read from the eWallet's "Details" page. */
data class TngReceipt(
    val amountSen: Long,
    /** Shop name without company endings such as "Sdn Bhd"; empty when the page names none. */
    val merchant: String,
    val paidAt: LocalDateTime,
    /** The eWallet's own number for this payment: the same page always gives the same one. */
    val transactionNo: String,
)

/** What a picture turned out to be. */
sealed interface TngResult {
    data class Payment(val receipt: TngReceipt) : TngResult

    /** A Details page, but of a reload, a transfer or money received, which are not handled yet. */
    data object OtherKind : TngResult

    /** A Details page of a payment that did not go through. */
    data object NotSuccessful : TngResult

    /** Not a Details page, or something on it could not be read with certainty. */
    data object Unreadable : TngResult
}

/**
 * Reads the "Details" page: a large amount on top, then rows with a grey label on the left and its value
 * on the right. A value can take several lines, with the label centred beside them.
 *
 * Money is involved, so nothing is guessed: a page with a missing or odd amount, date, status or number
 * is [TngResult.Unreadable].
 */
fun readTngDetails(lines: List<OcrLine>): TngResult {
    val rows = rowsByLabel(lines)
    val status = rows[Label.Status] ?: return TngResult.Unreadable
    val type = rows[Label.Type] ?: return TngResult.Unreadable
    val firstLabelTop = lines.filter { labelOf(it.text) != null }.minOf { it.top }
    val amounts = lines.filter { it.bottom <= firstLabelTop }.mapNotNull { AMOUNT.matchEntire(it.text.trim()) }
    val amount = amounts.singleOrNull() ?: return TngResult.Unreadable
    val number = rows[Label.Number]?.replace(" ", "")?.takeIf { it.length >= MIN_NUMBER_LENGTH && it.all(Char::isLetterOrDigit) }
        ?: return TngResult.Unreadable
    val paidAt = rows[Label.Time]?.let(::parseTime) ?: return TngResult.Unreadable

    if (!status.startsWith("Success", ignoreCase = true)) return TngResult.NotSuccessful
    // The minus sign is easily lost in a picture, so the type decides; a plus is certainly not spending.
    if (!type.equals("Payment", ignoreCase = true) || amount.groupValues[1] == "+") return TngResult.OtherKind
    val sen = parseAmountSen(amount.groupValues[2])?.takeIf { it > 0 } ?: return TngResult.Unreadable
    return TngResult.Payment(TngReceipt(sen, cleanMerchant(rows[Label.Merchant].orEmpty()), paidAt, number.uppercase()))
}

/** A shop's everyday name: "Kopi Stall Sdn. Bhd." becomes "Kopi Stall". */
internal fun cleanMerchant(name: String): String =
    name.replace(COMPANY_ENDING, "").replace(Regex("\\s+"), " ").trim(' ', ',', '-', '.')

private enum class Label(val text: String) {
    Type("Transaction Type"),
    Merchant("Merchant"),
    Details("Payment Details"),
    Method("Payment Method"),
    Time("Date/Time"),
    WalletRef("Wallet Ref"),
    Status("Status"),
    Number("Transaction No."),
}

private fun labelOf(text: String): Label? {
    fun plain(s: String) = s.lowercase().filter { it.isLetter() }
    return Label.entries.firstOrNull { plain(it.text) == plain(text) }
}

/** Joins the value lines of each label, top to bottom. */
private fun rowsByLabel(lines: List<OcrLine>): Map<Label, String> {
    val labels = lines.mapNotNull { line -> labelOf(line.text)?.let { it to line } }
    // The same words twice (a value that reads "Merchant") would make the rows uncertain.
    if (labels.isEmpty() || labels.map { it.first }.distinct().size != labels.size) return emptyMap()
    val labelLines = labels.map { it.second }
    val top = labelLines.minOf { it.top }
    // Half the usual gap between rows; anything further away belongs to no label.
    val gaps = labelLines.sortedBy { it.centerY }.zipWithNext { a, b -> b.centerY - a.centerY }
    val reach = (gaps.minOrNull() ?: return emptyMap()) * 0.75f
    return lines.filter { it !in labelLines && it.bottom > top }
        .mapNotNull { line ->
            val (label, at) = labels.minBy { abs(it.second.centerY - line.centerY) }
            (label to line).takeIf { line.left > at.left && abs(at.centerY - line.centerY) <= reach }
        }
        .groupBy({ it.first }, { it.second })
        .mapValues { (_, value) -> value.sortedBy { it.top }.joinToString(" ") { it.text.trim() } }
}

private fun parseTime(text: String): LocalDateTime? {
    val match = TIME.find(text) ?: return null
    return try {
        LocalDateTime.parse(match.groupValues.drop(1).joinToString(" "), TIME_FORMAT).truncatedTo(ChronoUnit.MINUTES)
    } catch (_: DateTimeParseException) {
        null
    }
}

private val AMOUNT = Regex("""([-+\u2212\u2013\u2014]?)\s*RM\s*(\d{1,3}(?:,\d{3})*\.\d{2}|\d+\.\d{2})""")
private val TIME = Regex("""(\d{2}/\d{2}/\d{4})\s*(\d{2}:\d{2}:\d{2})""")
private val TIME_FORMAT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss", Locale.ENGLISH)
private val COMPANY_ENDING = Regex("""[\s,]*\(?\b(sdn\.?\s*bhd|berhad|bhd|plt|enterprise)\b\.?\)?\s*$""", RegexOption.IGNORE_CASE)
private const val MIN_NUMBER_LENGTH = 6
