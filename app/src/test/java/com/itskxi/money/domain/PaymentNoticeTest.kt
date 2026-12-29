package com.itskxi.money.domain

import com.itskxi.money.domain.PaymentApp.SAMSUNG_WALLET
import com.itskxi.money.domain.PaymentApp.TNG
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Worded like the owner's samples; every name and amount is made up. */
class PaymentNoticeTest {

    @Test
    fun readsTheEwallet() {
        assertEquals(PaymentNotice(PaymentKind.PAID, 1250, "KOPI STALL SDN BHD 9"), readPaymentNotice(TNG, "DuitNow Payment", "You have paid RM12.50 to KOPI STALL SDN BHD 9"))
        assertEquals(PaymentNotice(PaymentKind.PAID, 123_400, "CINEMA"), readPaymentNotice(TNG, "Payment", "You have paid RM1,234.00 for CINEMA"))
        assertEquals(
            PaymentNotice(PaymentKind.SENT, 2000, "TAN SAMPLE NAME"),
            readPaymentNotice(TNG, "Transfer Successful.", "RM 20.00 has been successfully transferred to TAN SAMPLE NAME."),
        )
        assertEquals(
            PaymentNotice(PaymentKind.RECEIVED, 4500, "TAN SAMPLE NAME"),
            readPaymentNotice(TNG, "You\u2019ve received money!", "TAN SAMPLE NAME has transferred RM 45.00 to you. Tap here to check the\ntransaction details."),
        )
    }

    @Test
    fun readsCardPayments() {
        assertEquals(PaymentNotice(PaymentKind.PAID, 890, "SHOP_24_SAMPLE", "HLB Debit Card"), readPaymentNotice(SAMSUNG_WALLET, "HLB Debit Card", "SHOP_24_SAMPLE RM8.90"))
    }

    @Test
    fun aCardUsedInSingaporePaysInDollars() {
        for (text in listOf("SHOP S$8.90", "SHOP SGD 8.90", "SHOP $8.90")) {
            assertEquals(text, PaymentNotice(PaymentKind.PAID, 890, "SHOP", "HLB Debit Card", currency = SGD), readPaymentNotice(SAMSUNG_WALLET, "HLB Debit Card", text))
        }
    }

    @Test
    fun neverGuesses() {
        val unknown = listOf(
            Triple(TNG, "Promo", "Enjoy RM5.00 off when you pay today"),
            Triple(TNG, "Payment", "You have paid RM12 to KOPI STALL"),
            Triple(TNG, "Payment", "You have paid RM0.00 to KOPI STALL"),
            Triple(TNG, "Payment", "You have paid RM12.505 to KOPI STALL"),
            Triple(TNG, "Payment failed", "You have paid RM12.50 to KOPI STALL"),
            Triple(TNG, "Refund", "KOPI STALL has transferred RM 12.50 to you"),
            Triple(TNG, "Payment", "You have paid RM99.99 to KOPI STALL. Never share your TAC."),
            Triple(SAMSUNG_WALLET, "HLB Debit Card", "SHOP US$8.90"),
            Triple(SAMSUNG_WALLET, "HLB Debit Card", "SHOP -RM8.90"),
            Triple(SAMSUNG_WALLET, "HLB Debit Card", "SHOP - RM8.90"),
            Triple(SAMSUNG_WALLET, "HLB Debit Card", "SHOP RM8.90 cancelled"),
            Triple(SAMSUNG_WALLET, "", "SHOP RM8.90"),
        )
        unknown.forEach { (app, title, text) -> assertNull(text, readPaymentNotice(app, title, text)) }
    }

    @Test
    fun notesNameOnlyWhoSentMoney() {
        assertEquals("From Alex", paymentNote(PaymentKind.RECEIVED, "Alex"))
        assertNull(paymentNote(PaymentKind.SENT, "Alex"))
        assertNull(paymentNote(PaymentKind.PAID, "Shop"))
        assertNull(paymentNote(PaymentKind.RECEIVED, null))
    }

    @Test
    fun notesWhoWasPaidWhenTheOwnerWantsIt() {
        assertEquals("From Alex", paymentNote(PaymentKind.RECEIVED, "Alex", payees = true))
        assertEquals("To Alex", paymentNote(PaymentKind.SENT, "Alex", payees = true))
        assertEquals("Shop", paymentNote(PaymentKind.PAID, "Shop", payees = true))
        assertNull(paymentNote(PaymentKind.RELOAD, "Alex", payees = true))
    }

    @Test
    fun aShopsNameEndsWithItsSentence() {
        assertEquals("KOPI STALL SDN. BHD", readPaymentNotice(TNG, "Payment", "You have paid RM12.50 to KOPI STALL SDN. BHD. Tap here to see it.")?.person)
    }
}
