package com.itskxi.money.domain

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

@RunWith(AndroidJUnit4::class)
class AiEntryTest {
    private val now = LocalDateTime.of(2026, 12, 25, 14, 30, 20)
    private val choices = AiChoices(
        expense = listOf(AiChoice("food-id", "Food"), AiChoice("meals-id", "Food > Meals")),
        income = listOf(AiChoice("salary-id", "Salary")),
        accounts = listOf(AiChoice("wallet-id", "Wallet")),
    )

    private fun read(vararg rows: String) = parseAiAnswer("""{"entries":[${rows.joinToString(",")}]}""", choices, now).entries

    @Test
    fun readsEverythingGiven() {
        val entry = read(
            """{"type":"expense","amount":"1,012.50","currency":"SGD","category":"E2","account":"A1","date":"2026-12-24","time":"19:05","note":" Dinner "}""",
        ).single()
        assertEquals(
            AiEntry(TransactionType.EXPENSE, 101_250, SGD, "meals-id", "wallet-id", LocalDate.of(2026, 12, 24), LocalTime.of(19, 5), "Dinner"),
            entry,
        )
    }

    @Test
    fun missingPartsAreNotGuessed() {
        val entry = read("""{"type":"income","amount":"5","category":null,"note":null}""").single()
        assertEquals(AiEntry(TransactionType.INCOME, 500, MYR, null, null, null, null, null), entry)
    }

    @Test
    fun trustsNothingOdd() {
        assertEquals(emptyList<AiEntry>(), read("""{"type":"expense","amount":"-5.00"}""", """{"type":"expense","amount":"about 5"}""", """{"type":"expense","amount":"0"}""", """{"amount":"5"}"""))
        // A code of the other kind, or outside the list.
        assertEquals(listOf(null, null, null), read("""{"type":"expense","amount":"5","category":"I1"}""", """{"type":"expense","amount":"5","category":"E9"}""", """{"type":"expense","amount":"5","category":"meals-id"}""").map { it.categoryId })
        for (date in listOf("2027-01-02", "2019-01-01", "25/12/2026")) {
            val entry = read("""{"type":"expense","amount":"5","date":"$date","time":"08:00"}""").single()
            assertEquals(date, null to LocalTime.of(8, 0), entry.date to entry.time)
        }
        // Later today has not happened yet.
        val later = read("""{"type":"expense","amount":"5","date":"2026-12-25","time":"23:00"}""").single()
        assertEquals(LocalDate.of(2026, 12, 25) to null, later.date to later.time)
        for (answer in listOf("", "Sorry", "[]", """{"entries":{}}""")) assertEquals(emptyList<AiEntry>(), parseAiAnswer(answer, choices, now).entries)
        assertEquals(1, parseAiAnswer("```json\n{\"entries\":[{\"type\":\"expense\",\"amount\":\"5\"}]}\n```", choices, now).entries.size)
    }

    @Test
    fun amountsNobodyPaysAreLeftOut() {
        fun amounts(text: String) = parseAiAnswer("""{"entries":[{"type":"expense","amount":"$text"}]}""", choices, now).entries.map { it.amountSen }
        assertEquals(listOf(99_999_999_999L), amounts("999,999,999.99"))
        assertEquals(emptyList<Long>(), amounts("1,000,000,000.00") + amounts("100,000,000,000.00"))
    }

    @Test
    fun keepsWhatWasSaidAndWhy() {
        val answer = parseAiAnswer("""{"heard":" lunch twelve ringgit ","entries":[{"type":"expense","amount":"12","category":"E2","why":"lunch is a meal"}]}""", choices, now)
        assertEquals("lunch twelve ringgit" to "lunch is a meal", answer.heard to answer.entries.single().why)
        assertEquals(null, parseAiAnswer("""{"heard":null,"entries":[]}""", choices, now).heard)
        // It writes down what it was for before it picks the category.
        val question = aiPrompt(AiInput.Voice, choices, now)
        assertTrue(question.indexOf("\"note\"") < question.indexOf("\"category\"") && "closest one" in question)
        // No name that the owner may have changed or archived is taken for granted.
        assertFalse("is a meal" in question || "is a drink" in question)
    }

    @Test
    fun aTimeCountsOnlyWhenItIsPrinted() {
        fun printed(time: String, vararg lines: String) = isTimePrinted(LocalTime.parse(time), lines.toList())
        assertTrue(printed("13:05", "Bill 0042", "24/12/2026 13:05:33"))
        assertTrue(printed("13:05", "Time: 1:05 PM") && printed("13:05", "01:05:12pm") && printed("00:10", "12:10 AM"))
        assertFalse(printed("13:05", "13:06") || printed("13:05", "1:05 AM") || printed("13:05", "01:05"))
        // Part of a longer number, a price, or nothing at all.
        assertFalse(printed("13:05", "113:05") || printed("13:05", "RM 213.05") || printed("13:05", "13.051") || printed("13:05"))
    }

    @Test
    fun theQuestionHoldsNamesButNoIds() {
        val voice = aiPrompt(AiInput.Voice, choices, now)
        assertTrue("E2 expense: Food > Meals" in voice && "A1: Wallet" in voice)
        assertFalse("-id" in voice)
        assertFalse("Wallet" in aiPrompt(AiInput.Receipt, choices, now))
    }
}
