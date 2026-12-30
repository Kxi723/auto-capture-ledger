package com.itskxi.money.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Every name here is made up. */
class PaymentNoticeTest {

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

}
