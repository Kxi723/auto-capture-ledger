package com.itskxi.money.domain

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime

/** Pages are laid out like the real one (1023 px wide); every name and number is made up. */
class TngReceiptTest {

    private fun label(text: String, centerY: Int) = OcrLine(text, 41, centerY - 20, 41 + text.length * 17, centerY + 20)

    private fun value(text: String, centerY: Int) = OcrLine(text, 982 - text.length * 16, centerY - 20, 982, centerY + 20)

    private fun page(
        amount: String = "-RM18.90",
        type: String = "Payment",
        merchant: List<String> = listOf("Kopi Stall Sdn Bhd"),
        time: String = "20/12/2026 13:07:45",
        status: String = "Successful",
        number: String = "T000011112222",
    ): List<OcrLine> = buildList {
        add(OcrLine("Details", 140, 50, 300, 95))
        add(OcrLine("Split", 900, 55, 970, 90))
        add(OcrLine(amount, 43, 205, 425, 275))
        add(OcrLine("+18 points", 810, 225, 957, 258))
        add(label("Transaction Type", 396)); add(value(type, 396))
        add(label("Merchant", 523)); merchant.forEachIndexed { i, m -> add(value(m, 523 - (merchant.size - 1) * 23 + i * 46)) }
        add(label("Payment Details", 673)); add(value("Payment - Kopi Stall", 650)); add(value("Sdn Bhd", 696))
        add(label("Payment Method", 823)); add(value("eWallet Balance", 823))
        add(label("Date/Time", 950)); add(value(time, 950))
        add(label("Wallet Ref", 1100)); add(value("20261220000000000000TNGXXXX1", 1077)); add(value("00000000000", 1122))
        add(label("Status", 1249)); add(value(status, 1249))
        add(label("Transaction No.", 1376)); add(value(number, 1376))
    }

    private val expected = TngReceipt(1890, "Kopi Stall", LocalDateTime.of(2026, 12, 20, 13, 7), "T000011112222")

    @Test
    fun readsAPayment() {
        assertEquals(TngResult.Payment(expected), readTngDetails(page()))
        assertEquals(TngResult.Payment(expected), readTngDetails(page().shuffled()))
    }

    @Test
    fun copesWithWhatPicturesDoToText() {
        for (amount in listOf("RM18.90", "\u2212RM 18.90", "- RM18.90", "\u2014RM18.90")) {
            assertEquals(amount, TngResult.Payment(expected), readTngDetails(page(amount = amount)))
        }
        assertEquals(TngResult.Payment(expected.copy(amountSen = 123_456)), readTngDetails(page(amount = "-RM1,234.56")))
        assertEquals(TngResult.Payment(expected), readTngDetails(page(time = "20/12/202613:07:45", number = "T0000 11112222")))
        // Half the size, as from another phone.
        val small = page().map { OcrLine(it.text, it.left / 2, it.top / 2, it.right / 2, it.bottom / 2) }
        assertEquals(TngResult.Payment(expected), readTngDetails(small))
    }

    @Test
    fun joinsNamesOverTwoLines() {
        val result = readTngDetails(page(merchant = listOf("The Very Long Noodle", "House Sdn. Bhd.")))
        assertEquals("The Very Long Noodle House", (result as TngResult.Payment).receipt.merchant)
        assertEquals("Berhad Books", cleanMerchant("Berhad Books"))
        assertEquals("Corner Mart", cleanMerchant("Corner Mart (M) Bhd".replace(" (M)", "")))
    }

    @Test
    fun leavesOtherKindsAlone() {
        assertEquals(TngResult.OtherKind, readTngDetails(page(amount = "+RM18.90")))
        assertEquals(TngResult.OtherKind, readTngDetails(page(type = "Reload", amount = "+RM50.00")))
        assertEquals(TngResult.OtherKind, readTngDetails(page(type = "Transfer to Wallet")))
        assertEquals(TngResult.NotSuccessful, readTngDetails(page(status = "Failed")))
        assertEquals(TngResult.NotSuccessful, readTngDetails(page(status = "Unsuccessful")))
    }

    @Test
    fun neverGuesses() {
        val bad = listOf(
            emptyList(),
            listOf(OcrLine("-RM18.90", 0, 0, 100, 20)),
            page(amount = "-RM18.9O"),
            page(amount = "-RM18"),
            page(amount = "-RM0.00"),
            page(time = "20/13/2026 13:07:45"),
            page(time = "yesterday"),
            page(number = "T0*"),
            page().filter { it.text != "Successful" },
            page().filter { it.text != "Transaction No." },
            page() + OcrLine("-RM99.00", 43, 100, 425, 160),
        )
        bad.forEachIndexed { i, lines -> assertEquals("case $i", TngResult.Unreadable, readTngDetails(lines)) }
    }
}
