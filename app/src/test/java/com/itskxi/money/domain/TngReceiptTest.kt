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

    private val expected = TngReceipt(1890, PaymentKind.PAID, "Kopi Stall Sdn Bhd", LocalDateTime.of(2026, 12, 20, 13, 7), "T000011112222")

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
    fun readsDuitNowPaymentsWhateverTheLogoAdds() {
        // The logo beside the type carries the word DuitNow in small letters.
        val logo = OcrLine("DuitNow", 590, 405, 645, 420)
        assertEquals(TngResult.Payment(expected), readTngDetails(page(type = "DuitNow QR TNGD") + logo))
        assertEquals(TngResult.Payment(expected), readTngDetails(page(type = "DuitNow DuitNow QR TNGD")))
        assertEquals(TngResult.Payment(expected), readTngDetails(page() + logo))
        assertEquals(TngResult.OtherKind, readTngDetails(page(type = "DuitNow QR TNGD", amount = "+RM18.90")))
    }

    private fun received(amount: String = "+RM45.60", from: String? = "TAN SAMPLE NAME", type: String = "DuitNow Received") = buildList {
        add(OcrLine("Details", 140, 50, 300, 95))
        add(OcrLine(amount, 43, 205, 425, 275))
        add(OcrLine("0 points", 840, 225, 970, 258))
        add(label("Transaction Type", 396)); add(value(type, 396)); add(OcrLine("DuitNow", 600, 405, 655, 420))
        if (from != null) { add(label("Receive From", 523)); add(value(from, 523)) }
        add(label("Date/Time", 650)); add(value("21/12/2026 09:15:02", 650))
        add(label("Wallet Ref", 799)); add(value("2026122100000000000000000000", 776)); add(value("111", 822))
        add(label("Status", 949)); add(value("Successful", 949))
        add(label("Transaction No.", 1098)); add(value("20261221TESTMYKL0000QR1111", 1075)); add(value("2222", 1121))
        add(label("Remarks", 1247)); add(value("QR11112222", 1247))
        add(label("DuitNow Ref No.", 1396)); add(value("20261221TESTMYKL0000QR111", 1373)); add(value("12222", 1419))
        add(OcrLine("Want to earn points?", 250, 1560, 640, 1600))
        add(OcrLine("Ask your merchant for a DuitNow QR", 250, 1620, 860, 1660))
    }

    @Test
    fun readsMoneyReceivedWithItsSender() {
        val money = TngReceipt(4560, PaymentKind.RECEIVED, "TAN SAMPLE NAME", LocalDateTime.of(2026, 12, 21, 9, 15), "20261221TESTMYKL0000QR11112222")
        assertEquals(TngResult.Payment(money), readTngDetails(received()))
        assertEquals(TngResult.Payment(money), readTngDetails(received(amount = "RM45.60").shuffled()))
        assertEquals(TngResult.OtherKind, readTngDetails(received(amount = "-RM45.60")))
        assertEquals(TngResult.Unreadable, readTngDetails(received(from = null)))
    }

    /** Laid out by guess: only the amount, the time, the type and the status have to be there. */
    private fun transfer(type: String, amount: String, number: Boolean) = buildList {
        add(OcrLine(amount, 43, 205, 425, 275))
        add(label("Transaction Type", 396)); add(value(type, 396))
        add(label("Transfer To", 523)); add(value("TAN SAMPLE NAME", 523))
        add(label("Recipient Bank", 650)); add(value("Sample Bank", 650))
        add(label("Status", 777)); add(value("Successful", 777))
        add(label("Date/Time", 904)); add(value("21/12/2026 09:15:02", 904))
        if (number) { add(label("Transaction No.", 1031)); add(value("T000011112222", 1031)) }
    }

    @Test
    fun readsTransfersAndReloadsFromAmountAndTime() {
        val at = LocalDateTime.of(2026, 12, 21, 9, 15)
        for (type in listOf("Transfer to Wallet", "DuitNow Transfer", "Money Transferred")) {
            assertEquals(type, TngResult.Payment(TngReceipt(2_000, PaymentKind.SENT, null, at, "20261221091502A2000")), readTngDetails(transfer(type, "-RM20.00", number = false)))
        }
        assertEquals(TngResult.Payment(TngReceipt(2_000, PaymentKind.SENT, null, at, "T000011112222")), readTngDetails(transfer("DuitNow Transfer", "RM20.00", number = true)))
        assertEquals(TngResult.Payment(TngReceipt(5_000, PaymentKind.RELOAD, null, at, "20261221091502A5000")), readTngDetails(transfer("Quick Reload", "+RM50.00", number = false)))
    }

    @Test
    fun leavesOtherKindsAlone() {
        assertEquals(TngResult.OtherKind, readTngDetails(page(amount = "+RM18.90")))
        assertEquals(TngResult.OtherKind, readTngDetails(page(type = "Refund", amount = "+RM50.00")))
        assertEquals(TngResult.OtherKind, readTngDetails(page(type = "Transfer from Wallet", amount = "RM50.00")))
        assertEquals(TngResult.OtherKind, readTngDetails(page(type = "Transfer to Wallet", amount = "+RM50.00")))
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
