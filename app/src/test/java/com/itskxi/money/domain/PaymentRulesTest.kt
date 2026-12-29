package com.itskxi.money.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Every message here is made up. */
class PaymentRulesTest {
    private fun rule(words: String, result: RuleResult, app: PaymentApp = PaymentApp.TNG) = PaymentRule(words, app.packageName, words, RuleOutcome(result))

    private fun read(text: String, vararg own: PaymentRule, title: String = "TnG", changed: Map<BuiltInRule, RuleOutcome> = emptyMap(), owner: String? = null) =
        readNotice(PaymentApp.TNG.packageName, title, text, PaymentRules(own.toList(), changed)) { it != null && it == owner }

    private fun kind(reading: NoticeReading) = (reading as NoticeReading.Payment).notice.kind

    @Test
    fun withoutRulesItReadsAsBefore() {
        val received = "TAN SAMPLE NAME has transferred RM 45.00 to you."
        assertEquals(BuiltInRule.TNG_PAID, (read("You have paid RM12.50 to KOPI STALL") as NoticeReading.Payment).rule)
        assertEquals(BuiltInRule.TNG_SENT, (read("RM 20.00 has been successfully transferred to TAN SAMPLE NAME.") as NoticeReading.Payment).rule)
        assertEquals(BuiltInRule.TNG_RECEIVED, (read(received) as NoticeReading.Payment).rule)
        val own = read(received, owner = "TAN SAMPLE NAME") as NoticeReading.Payment
        assertEquals(BuiltInRule.TNG_OWN to null, own.rule to own.notice.outcome)
        assertEquals(NoticeReading.Unread, read("Your payment of RM12.50 was refunded"))
        assertEquals(NoticeReading.Unread, read("Hello"))
        assertEquals(NoticeReading.Nothing, read(" ", title = ""))
    }

    @Test
    fun theOwnersRulesComeFirstAndTheOneWithMoreWordsWins() {
        val paid = "You have paid RM12.50 to KOPI STALL"
        assertEquals(NoticeReading.Ignored, read(paid, rule("kopi  stall", RuleResult.IGNORE)))
        assertEquals(PaymentKind.RECEIVED, kind(read(paid, rule("kopi", RuleResult.IGNORE), rule("KOPI STALL", RuleResult.INCOME))))
        assertEquals(PaymentKind.RECEIVED, kind(read("RM12.50 was refunded", rule("refunded", RuleResult.INCOME))))
        assertEquals(PaymentKind.PAID, kind(read(paid, rule("kopi", RuleResult.IGNORE, PaymentApp.SAMSUNG_WALLET), rule("ko", RuleResult.IGNORE))))
    }

    @Test
    fun codesAreNeverReadWhateverTheRules() {
        assertEquals(NoticeReading.Nothing, read("Your TAC to pay RM5.00 is 123456", rule("to pay", RuleResult.EXPENSE)))
        for (text in listOf("Your code for RM50.00 is 123456.", "123-456 is your login code, RM5.00", "Kod 9921 untuk RM10.00", "PIN 123456 RM8.90")) {
            assertEquals(text, NoticeReading.Nothing, read(text))
        }
        assertEquals(NoticeReading.Unread, read("Use code KOPI for RM5.00 off"))
        assertEquals(NoticeReading.Unread, read("You got RM1,234.50 cashback"))
        // Not even with a rule that fits.
        assertEquals(NoticeReading.Nothing, read("Use code 482910 to approve RM 150.00", rule("approve", RuleResult.EXPENSE)))
        assertEquals(PaymentKind.PAID, kind(read("You have paid RM12.50 to CODE 1234", rule("code", RuleResult.EXPENSE))))
        // Without an amount there is nothing to record, but it can be ignored.
        assertEquals(NoticeReading.Unread, read("Pay now", rule("pay now", RuleResult.EXPENSE)))
        assertEquals(NoticeReading.Ignored, read("Pay now", rule("pay now", RuleResult.IGNORE)))
    }

    @Test
    fun aChangedBuiltInRuleKeepsWhatWasRead() {
        val changed = mapOf(BuiltInRule.TNG_RECEIVED to RuleOutcome(RuleResult.EXPENSE), BuiltInRule.TNG_PAID to RuleOutcome(RuleResult.IGNORE))
        val received = read("TAN SAMPLE NAME has transferred RM 45.00 to you.", changed = changed) as NoticeReading.Payment
        assertEquals(PaymentKind.PAID to 4500L, received.notice.kind to received.notice.amountSen)
        assertEquals(NoticeReading.Ignored, read("You have paid RM12.50 to KOPI STALL", changed = changed))
        // Money from the owner has a rule of its own.
        assertNull((read("TAN SAMPLE NAME has transferred RM 45.00 to you.", changed = changed, owner = "TAN SAMPLE NAME") as NoticeReading.Payment).notice.outcome)
    }

    @Test
    fun aWalletRuleKeepsTheCard() {
        val reading = readNotice(PaymentApp.SAMSUNG_WALLET.packageName, "Sample Card", "SHOP RM8.90 refunded", PaymentRules(listOf(rule("refunded", RuleResult.INCOME, PaymentApp.SAMSUNG_WALLET))))
        assertEquals("Sample Card" to 890L, (reading as NoticeReading.Payment).notice.let { it.card to it.amountSen })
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
        for (words in ruleWordChoices("T", "Hi! You got RM5 cashback. Tap here")) {
            assertTrue(words, rule(words, RuleResult.INCOME).matches(PaymentApp.TNG.packageName, "T", "Hi! You got RM5 cashback. Tap here"))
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

    private fun reworded(text: String, words: Map<BuiltInRule, String>, title: String = "TnG", owner: String? = null) =
        readNotice(PaymentApp.TNG.packageName, title, text, PaymentRules(words = words)) { it != null && it == owner }

    @Test
    fun aBuiltInRuleCanGoByOtherWords() {
        val words = mapOf(BuiltInRule.TNG_PAID to "Payment made", BuiltInRule.TNG_RECEIVED to "sent you")
        val paid = reworded("Payment made: RM12.50 to KOPI STALL", words) as NoticeReading.Payment
        assertEquals(PaymentNotice(PaymentKind.PAID, 1250, "KOPI STALL"), paid.notice)
        assertEquals(BuiltInRule.TNG_PAID, paid.rule)
        assertEquals(PaymentNotice(PaymentKind.RECEIVED, 500, "ALEX TAN"), (reworded("ALEX TAN sent you RM 5.00", words) as NoticeReading.Payment).notice)
        assertEquals(BuiltInRule.TNG_OWN, (reworded("ALEX TAN sent you RM 5.00", words, owner = "ALEX TAN") as NoticeReading.Payment).rule)
        // The old sentence of those does not count any more, but that of the others does.
        assertEquals(NoticeReading.Unread, reworded("You have paid RM12.50 to KOPI STALL", words))
        assertEquals(PaymentKind.SENT, kind(reworded("RM 20.00 has been successfully transferred to ALEX.", words)))
        // Capital letters do not matter, and of two that fit the longer one counts.
        val two = mapOf(BuiltInRule.TNG_SENT to "transferred", BuiltInRule.TNG_RECEIVED to "Transferred To You")
        assertEquals(PaymentNotice(PaymentKind.RECEIVED, 5000, "ALEX"), (reworded("ALEX transferred to you RM 50.00", two) as NoticeReading.Payment).notice)
        assertEquals(PaymentKind.PAID, kind(reworded("You have paid RM12.50 to KOPI STALL", mapOf(BuiltInRule.TNG_PAID to " a "))))
        // Nothing else gets easier.
        assertEquals(NoticeReading.Unread, reworded("Payment made: RM12.50 to KOPI STALL was refunded", words))
        assertEquals(NoticeReading.Unread, reworded("Payment made", words))
        assertEquals(NoticeReading.Nothing, reworded("Payment made: RM12.50. Your code is 4821", words))
    }

    @Test
    fun onlyAPointedOutNameTurnsIncomeIntoOwnMoney() {
        val words = "ALEX TAN has transferred RM 45.00 to you."
        val rule = rule("has transferred", RuleResult.INCOME)
        assertEquals(PaymentKind.RECEIVED, kind(read(words, rule, owner = "ALEX TAN")))
        assertEquals(PaymentKind.RELOAD, kind(read(words, rule.copy(name = WordPlace(false, "", "has transferred")), owner = "ALEX TAN")))
        // Who was paid is not who sent it.
        assertNull((read("You have paid RM5.00 to KOPI STALL", rule("You have paid", RuleResult.INCOME)) as NoticeReading.Payment).notice.person)
    }
}
