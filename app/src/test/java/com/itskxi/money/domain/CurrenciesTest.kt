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
    fun readsAmountsInOtherScripts() {
        Currencies.use(CurrencyPair("CNY", "JPY"))
        for (text in listOf("\u652F\u4ED8\uFFE512.50\u7ED9\u5C0F\u5E97", "\u652F\u4ED812.50\u5143", "\u4EBA\u6C11\u5E01 12.50 \u5143", "\u4ED8\u6B3E12.50CNY\u6210\u529F", "\u4ED8RMB12.50\u7ED9")) assertEquals(text, 1250L to "CNY", amount(text))
        assertEquals(10_000L to "CNY", amount("\u6536\u6B3E100\u5143"))
        assertEquals(120_000L to "JPY", amount("1,200\u5186\u3092\u652F\u6255\u3044\u307E\u3057\u305F"))
        // Other money, and thousands of it.
        for (text in listOf("\u652F\u4ED812.50\u7F8E\u5143", "\u652F\u4ED8100\u7F8E\u5143", "\u4F59\u989D12.50\u4E07", "\u4F59\u989D\uFFE55\u4E07")) assertNull(text, amount(text))
        Currencies.use(CurrencyPair("KRW", "THB"))
        assertEquals(500_000L to "KRW", amount("5,000\uC6D0\uC744 \uBCF4\uB0C8\uC2B5\uB2C8\uB2E4"))
        assertEquals(15_000L to "THB", amount("\u0E08\u0E48\u0E32\u0E22 150 \u0E1A\u0E32\u0E17"))
        Currencies.use(Currencies.Usual)
        assertEquals(1250L to "MYR", amount("\u60A8\u5DF2\u652F\u4ED8RM12.50\u7ED9\u5C0F\u660E"))
        assertEquals(1250L to "MYR", amount("Paid RM\u00A012.50"))
        // Written the same way for several currencies, so it is the account's.
        assertEquals(1250L to null, amount("\u652F\u4ED812.50\u5143"))
    }

    /** Found in a review, most of them seldom seen. */
    @Test
    fun readsRareWaysToWriteAmounts() {
        fun check(home: String, travel: String, vararg cases: Pair<String, Pair<Long, String?>?>) {
            Currencies.use(CurrencyPair(home, travel))
            for ((text, wanted) in cases) assertEquals("$home $travel $text", wanted, amount(text))
        }
        check(
            "MYR", "SGD", "Card 4321 SGD $12.50" to (1250L to "SGD"), "Paid SG$50.00" to (5000L to "SGD"), "Refund SGD -12.50" to (1250L to "SGD"),
            "Refund EUR -12.50" to null, "\u20AC-12.50" to null, "US$-12.50" to null, "Paid ABC Corp 25.00" to (2500L to null), "Alert fraud 25.00" to (2500L to null),
            "Paid Rs. 50.00" to null, "Paid SEK 50.00" to null, "Paid 50.00 NOK" to null, "Paid $50.00 MXN" to null, "Paid MX $50.00" to null,
            "Paid SGD  12.50" to (1250L to "SGD"), "Amount SGD\n12.50" to (1250L to "SGD"), "Amount USD\n12.50" to null, "Left 50 RM\n100 points" to (5000L to "MYR"),
        )
        check("CNY", "USD", "\u5C3E\u53F74321\u4EBA\u6C11\u5E01\u00A535.00" to (3500L to "CNY"), "\u8D2D\u4E702\u5757\u86CB\u7CD5\uFF0C\u5B9E\u4ED8\u00A535.00" to (3500L to "CNY"), "\u6D88\u8D39EUR 50\u5143" to null, "\u6D88\u8D39\u00A350\u5143" to null)
        check("JPY", "CNY", "Paid RMB \u00A550.00" to (5000L to "CNY"), "Paid \u00A550.00 RMB" to (5000L to "CNY"), "Card 4321 JPY \u00A5500" to (50_000L to "JPY"))
        check("SGD", "USD", "Paid US $50.00" to (5000L to "USD"), "Paid $50.00" to (5000L to "SGD"), "Paid SG $50.00" to (5000L to "SGD"), "Card 4321 USD $12.50" to (1250L to "USD"))
        check("USD", "EUR", "Please confirm 25.00" to (2500L to null), "Paid $5, try again" to (500L to "USD"), "Get $5 try it" to (500L to "USD"), "Card 4321 EUR \u20AC12.50" to (1250L to "EUR"))
        check("MYR", "CNY", "Paid RMB 5.00" to (500L to "CNY"), "Paid RM 5.00" to (500L to "MYR"))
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
