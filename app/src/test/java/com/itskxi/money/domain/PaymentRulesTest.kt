package com.itskxi.money.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Every message here is made up. */
class PaymentRulesTest {
    private val app = "com.example.wallet"

    private fun rule(words: String, result: RuleResult, app: String = this.app) = PaymentRule(words, app, words, RuleOutcome(result))

    private fun read(text: String, vararg own: PaymentRule, title: String = "Wallet", owner: String? = null) =
        readNotice(app, title, text, PaymentRules(own.toList())) { it != null && it == owner }

    private fun notice(reading: NoticeReading) = (reading as NoticeReading.Payment).notice

    private fun kind(reading: NoticeReading) = notice(reading).kind

    @Test
    fun withoutARuleNothingIsKnown() {
        for (text in listOf("You have paid RM12.50 to KOPI STALL", "ALEX has transferred RM 45.00 to you.", "SHOP RM8.90", "Hello")) assertEquals(text, NoticeReading.Unread, read(text))
        assertEquals(NoticeReading.Nothing, read(" ", title = ""))
    }

    @Test
    fun theUpperRuleCounts() {
        val paid = "You have paid RM12.50 to KOPI STALL"
        val all = rule("You have paid", RuleResult.EXPENSE)
        val every = rule("", RuleResult.INCOME)
        assertEquals(PaymentKind.PAID, kind(read(paid, all)))
        // Made later, so it is the exception, although it has fewer words.
        assertEquals(NoticeReading.Ignored, read(paid, all, rule("kopi  stall", RuleResult.IGNORE)))
        assertEquals(PaymentKind.PAID, kind(read(paid, rule("kopi", RuleResult.IGNORE), all)))
        // One for everything only gets the rest, whenever it was made.
        assertEquals(PaymentKind.PAID, kind(read(paid, all, every)))
        assertEquals(PaymentKind.RECEIVED, kind(read("SHOP RM8.90", all, every)))
        assertEquals(NoticeReading.Unread, read("No amount", all, every))
        // Nothing to record, so a rule below can ignore it.
        assertEquals(NoticeReading.Ignored, read("Transfer failed", rule("failed", RuleResult.IGNORE), rule("transfer", RuleResult.EXPENSE)))
        // Of another app, or too short.
        assertEquals(NoticeReading.Unread, read(paid, rule("kopi", RuleResult.IGNORE, "com.example.other"), rule("ko", RuleResult.IGNORE)))
    }

    @Test
    fun codesAreNeverReadWhateverTheRules() {
        assertEquals(NoticeReading.Nothing, read("Your TAC to pay RM5.00 is 123456", rule("to pay", RuleResult.EXPENSE)))
        for (text in listOf(
            "Your code for RM50.00 is 123456.", "123-456 is your login code, RM5.00", "Kod 9921 untuk RM10.00", "PIN 123456 RM8.90",
            "\u60A8\u7684OTP\u662F123456", "\u9A8C\u8BC1\u7801123456\uFF0C\u4ED8\u6B3E\u00A512.50", "\u6821\u9A8C\u7801 1234", "\u53D6\u4EF6\u7801\uFF1A8 123456",
            "\u30EF\u30F3\u30BF\u30A4\u30E0\u30D1\u30B9\u30EF\u30FC\u30C9\u306F 482910 \u3067\u3059", "\u30ED\u30B0\u30A4\u30F3\u30B3\u30FC\u30C9: 482910", "\uBCF4\uC548\uCF54\uB4DC 482910", "\u0E23\u0E2B\u0E31\u0E2A 482910",
        )) {
            assertEquals(text, NoticeReading.Nothing, read(text, rule("", RuleResult.EXPENSE)))
        }
        assertEquals(NoticeReading.Unread, read("Use code KOPI for RM5.00 off"))
        assertEquals(NoticeReading.Nothing, read("Use code 482910 to approve RM 150.00", rule("approve", RuleResult.EXPENSE)))
        // A QR code is for paying, and so is "scan the code" in Chinese.
        for (text in listOf("QR code payment RM5.00, ref 12345678", "Paid RM5.00 via bar code with card 4321", "QR\u30B3\u30FC\u30C9 RM5.00 12345678", "\u0E23\u0E2B\u0E31\u0E2A\u0E2D\u0E49\u0E32\u0E07\u0E2D\u0E34\u0E07 12345678 RM5.00", "\u626B\u7801\u652F\u4ED8 RM5.00 \u8BA2\u5355 12345678", "\u4E8C\u7EF4\u7801\u6536\u6B3E RM5.00 12345678", "\u514D\u5BC6\u7801\u652F\u4ED8 RM5.00 12345678")) {
            assertEquals(text, 500L, notice(read(text, rule("", RuleResult.EXPENSE))).amountSen)
        }
        // Without an amount there is nothing to record, but it can be ignored.
        assertEquals(NoticeReading.Unread, read("Pay now", rule("pay now", RuleResult.EXPENSE)))
        assertEquals(NoticeReading.Ignored, read("Pay now", rule("pay now", RuleResult.IGNORE)))
    }

    /** An app that shows the card as the title, then a shop and an amount. */
    @Test
    fun aRuleForEveryNotificationReadsShopAndCard() {
        val shop = WordPlace.of("Sample Card", "KOPI STALL RM8.90", false, 0, 1)
        val every = rule("", RuleResult.EXPENSE).copy(name = shop, card = WordPlace.of("Sample Card", "KOPI STALL RM8.90", true, 0, 1))
        assertEquals(PaymentNotice(PaymentKind.PAID, 1200, every.outcome, "TEH_HOUSE", "Other Card", MYR), notice(read("TEH_HOUSE RM12.00", every, title = "Other Card")))
    }

    @Test
    fun aRuleWorksInChinese() {
        val sample = "\u60A8\u5DF2\u6536\u5230\u5C0F\u660E\u7684\u8F6C\u8D26\uFFE588.50\uFF0C\u70B9\u51FB\u67E5\u770B"
        // Two characters are enough.
        val received = rule("\u8F6C\u8D26", RuleResult.INCOME).copy(name = WordPlace.of("", sample, false, 4, 5))
        assertFalse(ruleWordsFit("\u8D26"))
        Currencies.use(CurrencyPair("CNY", "USD"))
        try {
            assertEquals("\u5C0F\u660E" to 8850L, notice(read(sample, received)).let { it.person to it.amountSen })
            val other = "\u60A8\u5DF2\u6536\u5230\u738B\u5927\u4F1F\u7684\u8F6C\u8D26100\u5143"
            assertEquals("\u738B\u5927\u4F1F" to 10_000L, notice(read(other, received)).let { it.person to it.amountSen })
            assertEquals(PaymentKind.RELOAD, kind(read(other, received, owner = "\u738B\u5927\u4F1F")))
            assertEquals(listOf("\u70B9\u51FB\u67E5\u770B", "\u60A8\u5DF2\u6536\u5230\u5C0F\u660E\u7684\u8F6C\u8D26"), ruleWordChoices("", sample))
        } finally {
            Currencies.use(Currencies.Usual)
        }
    }

    @Test
    fun findsTheFirstAmount() {
        fun amount(text: String) = noticeAmount("", text)?.let { it.minor to it.currency }
        assertEquals(30L to MYR, amount("You got RM0.30 of RM50.00"))
        assertEquals(123_450L to MYR, amount("MYR 1,234.50 received"))
        assertEquals(500L to MYR, amount("Pay RM5, please."))
        assertEquals(1_250L to SGD, amount("You spent S$12.50 at KOPI STALL"))
        assertEquals(1_250L to SGD, amount("SGD 12.50 paid"))
        assertEquals(500L to SGD, amount("$5 to KOPI STALL"))
        assertEquals(1_250L to SGD, amount("Paid 12.50 SGD to KOPI STALL"))
        assertEquals(890L to MYR, amount("USD 2.00 is RM8.90"))
        // Numbers just before the currency are cards, dates and times.
        assertEquals(5_000L to MYR, amount("Card ending 4321 RM 50.00 at KOPI STALL"))
        assertEquals(5_000L to MYR, amount("Paid 15/12/2026 RM 50.00"))
        assertEquals(1_250L to SGD, amount("At 14:30 SGD 12.50"))
        assertEquals(5_000L to MYR, amount("Card 4321 RM 50 at KOPI STALL"))
        assertEquals(1_250L to SGD, amount("Paid 12.50 SGD 14:30"))
        assertEquals(1_250L to SGD, amount("Paid 12.50 SGD for 3 items"))
        assertEquals(1_250L to SGD, amount("Paid 12.50 SGD 3 items"))
        assertEquals(5_000L to MYR, amount("Paid 50 RM 2026-01-01"))
        assertEquals(123_450L to MYR, amount("Paid 1,234.50 RM."))
        assertEquals(5_000L to SGD, amount("Paid $50.00 to US Shop"))
        // No currency named, so it is the account's.
        assertEquals(1_250L to null, amount("Payment of 12.50 on 20/12/2026 at 13.05.10"))
        assertEquals(750L to SGD, noticeAmount("S$7.50", "Paid to KOPI STALL")?.let { it.minor to it.currency })
        for (text in listOf("RM12.505 or RM0.00", "USD 12.50", "12.50 EUR", "US$12.50", "US $12.50", "USD $12.50", "Paid $50.00 USD at SHOP", "$20 AUD", "Rp 12.50", "\u20AC12.50", "Save 12.50% now", "At 12:50", "Order 1250")) {
            assertNull(text, amount(text))
        }
    }

    @Test
    fun offersPiecesOfTheMessage() {
        assertEquals(listOf("to KOPI STALL", "You have paid", "DuitNow Payment"), ruleWordChoices("DuitNow Payment", "You have paid RM12.50 to KOPI STALL."))
        assertEquals(listOf("SAMPLE_SHOP", "Sample Card"), ruleWordChoices("Sample Card", "SAMPLE_SHOP RM8.90"))
        assertEquals(listOf("Your order from the sample shop is now", "T sample"), ruleWordChoices("T sample", "Your order from the sample shop is now on its way to you today"))
        assertEquals(listOf("to KOPI", "You paid", "Bank"), ruleWordChoices("Bank", "You paid 12.50 to KOPI"))
        assertEquals(listOf("to KOPI", "Paid", "Bank"), ruleWordChoices("Bank", "Paid RM\u00A012.50 to KOPI"))
        for (words in ruleWordChoices("T", "Hi! You got RM5 cashback. Tap here")) {
            assertTrue(words, rule(words, RuleResult.INCOME).matches(app, "T", "Hi! You got RM5 cashback. Tap here"))
        }
    }

    @Test
    fun aTransferNeedsTwoAccounts() {
        assertFalse(RuleOutcome(RuleResult.TRANSFER, "a").isComplete)
        assertFalse(RuleOutcome(RuleResult.TRANSFER, "a", "a").isComplete)
        assertTrue(RuleOutcome(RuleResult.TRANSFER, "a", "b").isComplete)
        assertEquals(RuleOutcome(RuleResult.EXPENSE, "a", null, "c"), RuleOutcome(RuleResult.EXPENSE, "a", "b", "c").tidy())
        assertEquals(RuleOutcome(RuleResult.IGNORE), RuleOutcome(RuleResult.IGNORE, "a", "b", "c").tidy())
    }

    @Test
    fun beginsWithWordsThatComeBack() {
        val paid = "You have paid RM12.50 to KOPI STALL"
        // Alone, a name in capitals is the worse guess.
        assertEquals("You have paid", likelyRuleWords("Wallet", paid, emptyList()))
        assertEquals("Sample Card", likelyRuleWords("Sample Card", "SAMPLE_SHOP RM8.90", emptyList()))
        // What others say too is the better one, but the name of the app says nothing.
        val names = "Alex sent you RM5.00 from Sample Bank"
        assertEquals("from Sample Bank", likelyRuleWords("Wallet", names, listOf("Wallet" to "Mei sent money RM9.00 from Sample Bank", "Wallet" to names)))
        assertNull(likelyRuleWords("", "RM5.00", emptyList()))
    }

    @Test
    fun onlyAPointedOutNameTurnsIncomeIntoOwnMoney() {
        val words = "ALEX TAN has transferred RM 45.00 to you."
        val rule = rule("has transferred", RuleResult.INCOME)
        assertEquals(PaymentKind.RECEIVED, kind(read(words, rule, owner = "ALEX TAN")))
        assertEquals(PaymentKind.RELOAD, kind(read(words, rule.copy(name = WordPlace(false, "", "has transferred")), owner = "ALEX TAN")))
        // Nobody is named in a transfer.
        assertNull(notice(read("ALEX TAN moved RM5.00", rule("moved", RuleResult.TRANSFER).copy(name = WordPlace(false, "", "moved")))).person)
    }
}
