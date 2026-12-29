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

/** A payment, or money received, read from the eWallet's "Details" page. */
data class TngReceipt(
    val amountSen: Long,
    val kind: PaymentKind,
    /** Who the money came from, or the shop that was paid; null for every other kind. */
    val person: String?,
    val paidAt: LocalDateTime,
    /** The eWallet's own number for this payment: the same page always gives the same one. */
    val transactionNo: String,
)

/** What a picture turned out to be. */
sealed interface TngResult {
    data class Payment(val receipt: TngReceipt) : TngResult

    /** A Details page whose type is not known, e.g. a refund. */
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
 * Money is involved, so nothing is guessed: a page with a missing or odd amount, date or status is
 * [TngResult.Unreadable]. Transfers and reloads need nothing else; the other kinds also need their number.
 */
fun readTngDetails(lines: List<OcrLine>): TngResult {
    val rows = rowsByLabel(lines)
    val status = rows[Label.Status] ?: return TngResult.Unreadable
    val type = rows[Label.Type] ?: return TngResult.Unreadable
    val firstLabelTop = lines.filter { labelOf(it.text) != null }.minOf { it.top }
    val amounts = lines.filter { it.bottom <= firstLabelTop }.mapNotNull { AMOUNT.matchEntire(it.text.trim()) }
    val amount = amounts.singleOrNull() ?: return TngResult.Unreadable
    val number = rows[Label.Number]?.replace(" ", "")?.takeIf { it.length >= MIN_NUMBER_LENGTH && it.all(Char::isLetterOrDigit) }
    val paidAt = rows[Label.Time]?.let(::parseTime) ?: return TngResult.Unreadable

    if (!SUCCESSFUL.containsMatchIn(status)) return TngResult.NotSuccessful
    // The sign is easily lost in a picture, so the type decides; the opposite sign certainly rules it out.
    // The small DuitNow logo can add its own word before or after the type.
    val sign = amount.groupValues[1]
    val kind = when {
        RECEIVED_TYPE.containsMatchIn(type) && (sign == "+" || sign.isEmpty()) -> PaymentKind.RECEIVED
        PAYMENT_TYPE.containsMatchIn(type) && sign != "+" -> PaymentKind.PAID
        TRANSFER_TYPE.containsMatchIn(type) && sign != "+" && !INCOMING_WORD.containsMatchIn(type) -> PaymentKind.SENT
        RELOAD_TYPE.containsMatchIn(type) && sign == "+" -> PaymentKind.RELOAD
        else -> return TngResult.OtherKind
    }
    val person = if (kind == PaymentKind.RECEIVED) rows[Label.From]?.trim() ?: return TngResult.Unreadable else if (kind == PaymentKind.PAID) rows[Label.Merchant]?.trim() else null
    val sen = parseAmountSen(amount.groupValues[2])?.takeIf { it > 0 } ?: return TngResult.Unreadable
    val id = number?.uppercase() ?: when (kind) {
        // These pages are not known well, but the exact second and amount tell them apart just as surely.
        PaymentKind.SENT, PaymentKind.RELOAD -> "${paidAt.format(ID_TIME)}A$sen"
        PaymentKind.PAID, PaymentKind.RECEIVED -> return TngResult.Unreadable
    }
    return TngResult.Payment(TngReceipt(sen, kind, person, paidAt.truncatedTo(ChronoUnit.MINUTES), id))
}

private enum class Label(val text: String) {
    Type("Transaction Type"),
    Merchant("Merchant"),
    Details("Payment Details"),
    Method("Payment Method"),
    Time("Date/Time"),
    WalletRef("Wallet Ref"),
    Status("Status"),
    Number("Transaction No."),
    From("Receive From"),
    Remarks("Remarks"),
    DuitNowRef("DuitNow Ref No."),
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
    // Labels the app does not know still claim their own values, so those join no other row.
    val left = labelLines.minOf { it.left }
    val unknown = lines.filter { it !in labelLines && it.bottom > top && abs(it.left - left) <= reach / 4 }
    val anchors = labels + unknown.map { null to it }
    return lines.filter { it !in labelLines && it !in unknown && it.bottom > top }
        .mapNotNull { line ->
            val (label, at) = anchors.minBy { abs(it.second.centerY - line.centerY) }
            if (label != null && line.left > at.left && abs(at.centerY - line.centerY) <= reach) label to line else null
        }
        .groupBy({ it.first }, { it.second })
        .mapValues { (_, value) -> value.sortedBy { it.top }.joinToString(" ") { it.text.trim() } }
}

private fun parseTime(text: String): LocalDateTime? {
    val match = TIME.find(text) ?: return null
    return try {
        LocalDateTime.parse(match.groupValues.drop(1).joinToString(" "), TIME_FORMAT)
    } catch (_: DateTimeParseException) {
        null
    }
}

private val AMOUNT = Regex("""([-+\u2212\u2013\u2014]?)\s*RM\s*(\d{1,3}(?:,\d{3})*\.\d{2}|\d+\.\d{2})""")
private val TIME = Regex("""(\d{2}/\d{2}/\d{4})\s*(\d{2}:\d{2}:\d{2})""")
private val TIME_FORMAT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss", Locale.ENGLISH)
private val PAYMENT_TYPE = Regex("""^(DuitNow )?Payment( DuitNow)?$|\bDuitNow QR\b""", RegexOption.IGNORE_CASE)
private val TRANSFER_TYPE = Regex("""\btransfer(red)?\b""", RegexOption.IGNORE_CASE)
private val INCOMING_WORD = Regex("""\b(from|receive[ds]?|refund(ed)?|revers(al|ed))\b""", RegexOption.IGNORE_CASE)
private val RELOAD_TYPE = Regex("""\b(reload|top[ -]?up)\b""", RegexOption.IGNORE_CASE)
private val SUCCESSFUL = Regex("""\bsuccess(ful)?\b""", RegexOption.IGNORE_CASE)
private val ID_TIME = DateTimeFormatter.ofPattern("yyyyMMddHHmmss", Locale.ENGLISH)
private val RECEIVED_TYPE = Regex("""\bDuitNow Received\b""", RegexOption.IGNORE_CASE)
private const val MIN_NUMBER_LENGTH = 6
