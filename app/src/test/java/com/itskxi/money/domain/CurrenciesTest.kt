package com.itskxi.money.domain

import com.itskxi.money.ui.formatMoney
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

/** The app in other currencies than ringgit and Singapore dollars. Every message here is made up. */
class CurrenciesTest {
    @After
    fun tearDown() = Currencies.use(Currencies.Usual)

    private fun amount(text: String) = noticeAmount("", text)?.let { it.minor to it.currency }

    @Test
    fun everyCurrencyIsListedOnceAndCanBeUsedWithAnyOther() {
        assertEquals(Currencies.all.size, Currencies.all.map { it.code }.toSet().size)
        for (home in Currencies.all) for (travel in Currencies.all) {
            if (home == travel) continue
            Currencies.use(CurrencyPair(home.code, travel.code))
            for (info in listOf(home, travel)) assertEquals("$home $travel", 1250L to info.code, amount("Paid ${info.code} 12.50 at SHOP"))
        }
        assertThrows(IllegalArgumentException::class.java) { CurrencyPair("USD", "USD") }
        assertThrows(IllegalArgumentException::class.java) { CurrencyPair("USD", "XXX") }
    }

    @Test
    fun aNewPhoneStartsWithTheCurrencyOfItsPlace() {
        assertEquals(CurrencyPair("MYR", "SGD"), Currencies.usualFor("MYR"))
        assertEquals(CurrencyPair("SGD", "MYR"), Currencies.usualFor("SGD"))
        assertEquals(CurrencyPair("EUR", "USD"), Currencies.usualFor("EUR"))
        assertEquals("USD", Currencies.usualFor("USD").home)
        assertEquals(Currencies.Usual, Currencies.usualFor("XXX"))
        assertEquals(Currencies.Usual, Currencies.usualFor(null))
    }

    @Test
    fun readsAmountsInTheCurrenciesInUse() {
        Currencies.use(CurrencyPair("USD", "EUR"))
        assertEquals(1250L to "USD", amount("You spent $12.50 at SHOP"))
        assertEquals(1250L to "USD", amount("You spent US $12.50 at SHOP"))
        assertEquals(1250L to "EUR", amount("You spent \u20AC12.50 at SHOP"))
        assertEquals(1250L to "EUR", amount("12.50 EUR at SHOP"))
        for (other in listOf("S$12.50", "RM 12.50", "SG $12.50", "GBP 12.50", "\u20AC12,50", "12.50 SGD", "$12.50 SGD")) assertNull(other, amount("Paid $other at SHOP"))

        Currencies.use(CurrencyPair("USD", "SGD"))
        assertEquals(1250L to "SGD", amount("Paid S$12.50"))
        assertEquals(1250L to "USD", amount("Paid $12.50"))

        // A sign that both use goes by the code beside it.
        for (text in listOf("Paid $12.50 SGD", "Paid SGD $12.50", "Paid SGD 12.50")) assertEquals(text, 1250L to "SGD", amount(text))
        assertEquals("SGD", readPaymentNotice(PaymentApp.SAMSUNG_WALLET, "Card", "SHOP SGD $12.50")?.currency)
        Currencies.use(CurrencyPair("CNY", "JPY"))
        for (text in listOf("Paid \u00A5500 JPY", "Paid JPY \u00A5500")) assertEquals(text, 50_000L to "JPY", amount(text))
        assertEquals(50_000L to "CNY", amount("Paid \u00A5500"))
        Currencies.use(CurrencyPair("MYR", "CNY"))
        assertNull(amount("Paid JPY \u00A5500"))
        assertEquals(50_000L to "CNY", amount("Paid \u00A5500"))

        Currencies.use(CurrencyPair("JPY", "IDR"))
        assertEquals(120_000L to "JPY", amount("Paid \u00A51,200 at SHOP"))
        // Dots between thousands are not guessed at.
        assertNull(amount("Paid Rp50.000 at SHOP"))
    }

    @Test
    fun knownAppsAreReadOnlyInTheirCurrency() {
        val paid = "You have paid RM12.50 to KOPI STALL"
        Currencies.use(CurrencyPair("USD", "EUR"))
        assertNull(readPaymentNotice(PaymentApp.TNG, "Payment", paid))
        assertEquals("USD", readPaymentNotice(PaymentApp.SAMSUNG_WALLET, "Card", "SHOP $8.90")?.currency)
        assertNull(readPaymentNotice(PaymentApp.SAMSUNG_WALLET, "Card", "SHOP RM8.90"))
        Currencies.use(CurrencyPair("SGD", "MYR"))
        assertEquals("MYR", readPaymentNotice(PaymentApp.TNG, "Payment", paid)?.currency)
    }

    @Test
    fun showsAmountsAndRates() {
        assertEquals("US$ 1,234.50", formatMoney(123_450, "USD"))
        assertEquals("\u00A5 1,200", formatMoney(120_000, "JPY"))
        assertEquals("\u00A5 1,200.50", formatMoney(120_050, "JPY"))
        assertEquals("RM 12.00", formatMoney(1200))
        Currencies.use(CurrencyPair("USD", "EUR"))
        assertEquals("US$ 12.00", formatMoney(1200))
        assertEquals("0.000281", rateText(281))
        assertEquals("12500.0000", rateText(12_500_000_000))
        assertEquals(12_500_000_000, parseRateMicros("12500"))
        assertNull(parseRateMicros("0"))
        Currencies.use(Currencies.Usual)
        assertNull(parseRateMicros("12"))
        assertEquals(29_500L, parseRateMicros("0.0295", CurrencyPair("MYR", "JPY")))
    }

    @Test
    fun convertsLargeAndSmallRates() {
        Currencies.use(CurrencyPair("IDR", "USD"))
        // 1,000,000 dollars at 16,000: too much for a Long on the way.
        assertEquals(1_600_000_000_000L, convertMoney(100_000_000, "USD", "IDR", 16_000_000_000))
        assertEquals(100_000_000L, convertMoney(1_600_000_000_000L, "IDR", "USD", 16_000_000_000))
        Currencies.use(CurrencyPair("MYR", "IDR"))
        assertEquals(1405L, convertMoney(5_000_000, "IDR", "MYR", 281))
        assertThrows(IllegalArgumentException::class.java) { convertMoney(100, "IDR", "SGD", 281) }
    }

    @Test
    fun theAiIsToldTheCurrenciesInUse() {
        val now = LocalDateTime.of(2026, 12, 20, 12, 0)
        val none = AiChoices(emptyList(), emptyList(), emptyList())
        val usual = aiPrompt(AiInput.Receipt, none, now)
        assertTrue(usual, "from Malaysia or Singapore" in usual && "SGD only when it clearly says Singapore dollars, else MYR." in usual && "day first" in usual)
        Currencies.use(CurrencyPair("USD", "EUR"))
        val other = aiPrompt(AiInput.Receipt, none, now)
        assertTrue(other, "Malaysia" !in other && "MYR" !in other && "EUR only when it clearly says euros, else USD." in other && "month first" in other)
    }
}
